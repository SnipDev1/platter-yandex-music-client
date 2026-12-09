from __future__ import annotations

from collections import deque
from contextlib import asynccontextmanager
import time

import asyncpg
import httpx
from fastapi import Depends, FastAPI, Header, HTTPException, Path, Query, Request, WebSocket, WebSocketDisconnect
from fastapi.responses import HTMLResponse, PlainTextResponse
from starlette.websockets import WebSocketState

from app.auth import (
    client_ip,
    decode_jwt,
    extract_yandex_oauth_token,
    get_jwt_secret,
    issue_jwt,
    require_uid,
    verify_yandex_oauth,
)
from app.db import (
    clear_account_stats,
    create_db_pool,
    delete_wave_preset,
    insert_platter_events,
    list_wave_presets,
    load_playback_state,
    load_user_summary,
    remove_track_stats,
    sync_user_snapshot,
    touch_user,
    upsert_playback_state,
    upsert_wave_preset,
)
from app.models import (
    AuthResponse,
    IngestAckResponse,
    IngestEventsRequest,
    PlaybackStateAckResponse,
    PlaybackStateResponse,
    PlaybackStateUpsertRequest,
    RoomCreateRequest,
    RoomCreateResponse,
    RoomInfoResponse,
    StatsSummaryResponse,
    SyncAckResponse,
    SyncSnapshotRequest,
    WavePresetIn,
    WavePresetsResponse,
)
from app.rate_limit import (
    auth_ip_limiter,
    public_ip_limiter,
    read_uid_limiter,
    write_ip_limiter,
    write_uid_limiter,
    ws_connect_ip_limiter,
)
from app.playback_sync import UserPlaybackSyncHub
from app.rooms import RoomManager, render_room_landing_html
from app.rzt_service import RztLookupResponse, lookup_rzt


def _get_rooms(app_obj: FastAPI) -> RoomManager:
    rooms: RoomManager | None = getattr(app_obj.state, "rooms", None)
    if rooms is None:
        rooms = RoomManager()
        app_obj.state.rooms = rooms
    return rooms


def _get_sync_hub(app_obj: FastAPI) -> UserPlaybackSyncHub:
    hub: UserPlaybackSyncHub | None = getattr(app_obj.state, "sync_hub", None)
    if hub is None:
        hub = UserPlaybackSyncHub()
        app_obj.state.sync_hub = hub
    return hub


def _extract_ws_uid(websocket: WebSocket, query_token: str | None) -> int | None:
    auth_header = websocket.headers.get("authorization") or ""
    token = ""
    if auth_header.lower().startswith("bearer "):
        token = auth_header[7:].strip()
    elif query_token:
        token = query_token.strip()
    if not token:
        return None
    try:
        return decode_jwt(token)
    except HTTPException:
        return None


@asynccontextmanager
async def lifespan(app: FastAPI):
    get_jwt_secret()  # Fail fast if JWT secret is missing or weak
    pool = await create_db_pool()
    http_client = httpx.AsyncClient()
    rooms = getattr(app.state, "rooms", None) or RoomManager()
    app.state.pool = pool
    app.state.http = http_client
    app.state.rooms = rooms
    try:
        yield
    finally:
        await rooms.close_all()
        sync_hub: UserPlaybackSyncHub | None = getattr(app.state, "sync_hub", None)
        if sync_hub is not None:
            await sync_hub.close_all()
        await http_client.aclose()
        await pool.close()


app = FastAPI(
    title="Platter Stats API",
    version="1.0.0",
    docs_url=None,
    redoc_url=None,
    openapi_url=None,
    lifespan=lifespan,
)


@app.get("/health")
async def health(request: Request) -> dict[str, str]:
    public_ip_limiter.check(client_ip(request))
    pool: asyncpg.Pool = request.app.state.pool
    async with pool.acquire() as conn:
        await conn.fetchval("SELECT 1")
    return {"status": "ok"}


@app.post("/v1/auth/yandex", response_model=AuthResponse)
async def auth_yandex(
    request: Request,
    authorization: str | None = Header(default=None),
) -> AuthResponse:
    auth_ip_limiter.check(client_ip(request))
    yandex_token = extract_yandex_oauth_token(authorization)
    uid, login = await verify_yandex_oauth(yandex_token, request.app.state.http)
    await touch_user(request.app.state.pool, uid, login)
    access_token, expires_at_ms = issue_jwt(uid)
    return AuthResponse(access_token=access_token, uid=uid, expires_at_ms=expires_at_ms)


@app.post("/v1/stats/events", response_model=IngestAckResponse)
async def ingest_events(
    request: Request,
    body: IngestEventsRequest,
    uid: int = Depends(require_uid),
) -> IngestAckResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    accepted = await insert_platter_events(request.app.state.pool, uid, body.events)
    return IngestAckResponse(accepted=accepted)


@app.post("/v1/stats/sync", response_model=SyncAckResponse)
async def sync_snapshot(
    request: Request,
    body: SyncSnapshotRequest,
    tz: str = Query(default="UTC", max_length=64),
    uid: int = Depends(require_uid),
) -> SyncAckResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    hist_upserts, base_upserts = await sync_user_snapshot(
        pool=request.app.state.pool,
        uid=uid,
        history_records=body.history_records,
        likes_baselines=body.likes_baselines,
        artist_avatars=body.artist_avatars,
        hidden_tracks=body.hidden_tracks,
        tz_name=tz,
    )
    return SyncAckResponse(history_upserted=hist_upserts, baselines_upserted=base_upserts)


@app.get("/v1/stats/summary", response_model=StatsSummaryResponse)
async def stats_summary(
    request: Request,
    tz: str = Query(default="UTC", max_length=64),
    uid: int = Depends(require_uid),
) -> StatsSummaryResponse:
    read_uid_limiter.check(str(uid))
    return await load_user_summary(request.app.state.pool, uid, tz_name=tz)


@app.delete("/v1/stats/tracks/{track_id}", response_model=StatsSummaryResponse)
async def delete_track_stats(
    request: Request,
    track_id: str = Path(pattern=r"^[A-Za-z0-9:_-]{1,64}$"),
    tz: str = Query(default="UTC", max_length=64),
    uid: int = Depends(require_uid),
) -> StatsSummaryResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    return await remove_track_stats(request.app.state.pool, uid, track_id, tz_name=tz)


@app.delete("/v1/stats/account")
async def delete_account_stats(
    request: Request,
    uid: int = Depends(require_uid),
) -> dict[str, str]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    await clear_account_stats(request.app.state.pool, uid)
    return {"status": "cleared"}


@app.get("/v1/rzt/lookup", response_model=RztLookupResponse)
async def rzt_lookup(
    request: Request,
    artist: str = Query(default="", max_length=200),
    title: str = Query(default="", max_length=200),
    album: str | None = Query(default=None, max_length=200),
    uid: int = Depends(require_uid),
) -> RztLookupResponse:
    read_uid_limiter.check(str(uid))
    return await lookup_rzt(request.app.state.http, artist=artist, title=title, album=album)


@app.get("/v1/playback/state", response_model=PlaybackStateResponse)
async def get_playback_state(
    request: Request,
    uid: int = Depends(require_uid),
) -> PlaybackStateResponse:
    read_uid_limiter.check(str(uid))
    return await load_playback_state(request.app.state.pool, uid)


@app.put("/v1/playback/state", response_model=PlaybackStateAckResponse)
async def put_playback_state(
    request: Request,
    body: PlaybackStateUpsertRequest,
    uid: int = Depends(require_uid),
) -> PlaybackStateAckResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    stored_ts, applied = await upsert_playback_state(request.app.state.pool, uid, body)
    return PlaybackStateAckResponse(updated_at_ms=stored_ts, applied=applied)


@app.get("/v1/wave/presets", response_model=WavePresetsResponse)
async def get_wave_presets(
    request: Request,
    uid: int = Depends(require_uid),
) -> WavePresetsResponse:
    read_uid_limiter.check(str(uid))
    presets = await list_wave_presets(request.app.state.pool, uid)
    return WavePresetsResponse(presets=presets)


@app.put("/v1/wave/presets", response_model=WavePresetsResponse)
async def put_wave_preset(
    request: Request,
    body: WavePresetIn,
    uid: int = Depends(require_uid),
) -> WavePresetsResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    presets = await upsert_wave_preset(request.app.state.pool, uid, body)
    return WavePresetsResponse(presets=presets)


@app.delete("/v1/wave/presets/{preset_id}", response_model=WavePresetsResponse)
async def remove_wave_preset(
    request: Request,
    preset_id: str = Path(pattern=r"^[A-Za-z0-9_-]{1,64}$"),
    uid: int = Depends(require_uid),
) -> WavePresetsResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    presets = await delete_wave_preset(request.app.state.pool, uid, preset_id)
    return WavePresetsResponse(presets=presets)


@app.post("/v1/rooms", response_model=RoomCreateResponse)
async def create_room(
    request: Request,
    body: RoomCreateRequest,
    uid: int = Depends(require_uid),
) -> RoomCreateResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    rooms = _get_rooms(request.app)
    try:
        return await rooms.create_room(uid, body)
    except OverflowError:
        raise HTTPException(status_code=503, detail="too many active rooms")


@app.get("/v1/rooms/{code}", response_model=RoomInfoResponse)
async def get_room_info(
    request: Request,
    code: str = Path(pattern=r"^[A-Za-z0-9]{6}$"),
    uid: int = Depends(require_uid),
) -> RoomInfoResponse:
    read_uid_limiter.check(str(uid))
    return _get_rooms(request.app).get_room_info(code)


@app.get("/r/{code}", response_class=HTMLResponse)
async def room_landing_page(
    request: Request,
    code: str = Path(pattern=r"^[A-Za-z0-9]{1,12}$"),
) -> HTMLResponse:
    public_ip_limiter.check(client_ip(request))
    info = _get_rooms(request.app).get_room_info(code)
    status = 200 if info.exists else 404
    return HTMLResponse(content=render_room_landing_html(code, info), status_code=status)


def _check_ws_rate_limit(websocket: WebSocket) -> bool:
    host = websocket.client.host if websocket.client and websocket.client.host else "unknown"
    try:
        ws_connect_ip_limiter.check(host)
        return True
    except HTTPException:
        return False


def _allow_ws_message(msg_times: deque[float], limit: int = 90, window_sec: float = 10.0) -> bool:
    now = time.monotonic()
    cutoff = now - window_sec
    while msg_times and msg_times[0] <= cutoff:
        msg_times.popleft()
    if len(msg_times) >= limit:
        return False
    msg_times.append(now)
    return True


async def _reject_ws_pre_accept(
    websocket: WebSocket,
    status_code: int,
    ws_code: int,
    reason: str,
) -> None:
    # Reject before WebSocket handshake when ASGI supports websocket.http.response (uvicorn/Starlette).
    if "websocket.http.response" in websocket.scope.get("extensions", {}):
        await websocket.send_denial_response(PlainTextResponse(reason, status_code=status_code))
        return
    await websocket.accept()
    await websocket.close(code=ws_code, reason=reason)


@app.websocket("/v1/rooms/{code}/ws")
async def room_websocket(
    websocket: WebSocket,
    code: str,
    device_id: str = Query(min_length=1, max_length=120),
    nickname: str = Query(default="", max_length=40),
    token: str | None = Query(default=None),
) -> None:
    if not _check_ws_rate_limit(websocket):
        await _reject_ws_pre_accept(websocket, status_code=429, ws_code=4429, reason="rate_limited")
        return
    uid = _extract_ws_uid(websocket, token)
    if uid is None:
        await _reject_ws_pre_accept(websocket, status_code=401, ws_code=4401, reason="unauthorized")
        return
    await websocket.accept()
    rooms = _get_rooms(websocket.app)
    if rooms.get_room(code) is None:
        await websocket.close(code=4404, reason="room_not_found")
        return
    participant = await rooms.connect_participant(code, uid, device_id, nickname, websocket)
    if participant is None:
        await websocket.close(code=4403, reason="room_unavailable")
        return
    msg_times: deque[float] = deque()
    try:
        while websocket.application_state == WebSocketState.CONNECTED:
            text = await websocket.receive_text()
            if not _allow_ws_message(msg_times):
                await websocket.close(code=4429, reason="message_rate_limited")
                break
            await rooms.handle_ws_message(code, participant.device_id, websocket, text)
    except (WebSocketDisconnect, RuntimeError):
        pass
    finally:
        await rooms.disconnect_participant(code, participant.device_id, websocket)


@app.websocket("/v1/playback/ws")
async def playback_sync_websocket(
    websocket: WebSocket,
    device_id: str = Query(min_length=1, max_length=120),
    device_name: str = Query(default="", max_length=64),
    device_type: str = Query(default="ANDROID", max_length=24),
    token: str | None = Query(default=None),
) -> None:
    if not _check_ws_rate_limit(websocket):
        await _reject_ws_pre_accept(websocket, status_code=429, ws_code=4429, reason="rate_limited")
        return
    uid = _extract_ws_uid(websocket, token)
    if uid is None:
        await _reject_ws_pre_accept(websocket, status_code=401, ws_code=4401, reason="unauthorized")
        return
    await websocket.accept()
    hub = _get_sync_hub(websocket.app)
    if not await hub.connect(uid, device_id, device_name, device_type, websocket):
        return
    msg_times: deque[float] = deque()
    try:
        while websocket.application_state == WebSocketState.CONNECTED:
            text = await websocket.receive_text()
            if not _allow_ws_message(msg_times):
                await websocket.close(code=4429, reason="message_rate_limited")
                break
            await hub.handle_message(uid, device_id, device_name, device_type, websocket, text)
    except (WebSocketDisconnect, RuntimeError):
        pass
    finally:
        await hub.disconnect(uid, device_id, websocket)
