from __future__ import annotations

import asyncio
from collections import deque
from contextlib import asynccontextmanager
import logging
import time
from typing import Any
from urllib.parse import urlparse

import asyncpg
import httpx
from fastapi import Depends, FastAPI, Header, HTTPException, Path, Query, Request, Response, WebSocket, WebSocketDisconnect
from fastapi.responses import HTMLResponse, PlainTextResponse, StreamingResponse
from starlette.websockets import WebSocketState

from app.auth import (
    SC_UID_BASE,
    client_ip,
    decode_jwt,
    extract_yandex_oauth_token,
    get_jwt_secret,
    issue_jwt,
    require_uid,
    verify_relay_url,
    verify_soundcloud_oauth,
    verify_yandex_oauth,
)
from app.db import (
    clear_account_stats,
    create_db_pool,
    delete_wave_preset,
    get_user_providers,
    insert_platter_events,
    link_provider_identity,
    list_wave_presets,
    load_playback_state,
    load_user_summary,
    remove_track_stats,
    resolve_platter_uid,
    sync_user_snapshot,
    touch_user,
    unlink_provider_identity,
    upsert_playback_state,
    upsert_provider_identity,
    upsert_wave_preset,
)
from app.chats import (
    add_group_members,
    bind_group_room,
    create_group_chat,
    delete_chat_message,
    delete_user_avatar,
    get_chat_messages,
    get_or_create_dm_chat,
    get_user_brief,
    kick_group_member,
    leave_chat,
    list_user_chats,
    load_chat_avatar,
    load_chat_image,
    load_user_avatar,
    mark_chat_read,
    register_push_token,
    save_chat_avatar,
    save_chat_image,
    save_user_avatar,
    send_chat_message,
    toggle_chat_message_reaction,
    unregister_push_token,
    update_group_chat,
    update_group_member_role,
)
from app.fcm import fcm_client
from app.friends import (
    accept_friend_request,
    build_friend_detail_profile,
    build_user_public_profile,
    create_friend_inbox_item,
    create_track_comment,
    decline_or_cancel_request,
    delete_track_comment,
    get_accepted_friend_uids,
    get_self_profile,
    list_friend_inbox,
    list_friends_overview,
    list_track_comments,
    lookup_friend_invite_by_code,
    mark_inbox_read,
    remove_friend,
    render_friend_landing_html,
    search_users,
    send_friend_request,
    update_self_profile,
)
from app.models import (
    AuthResponse,
    ChatAddMembersRequest,
    ChatAttachmentModel,
    ChatCreateDmRequest,
    ChatCreateGroupRequest,
    ChatImageUploadResponse,
    ChatMemberRoleRequest,
    ChatMessageOut,
    ChatMessageReactRequest,
    ChatMessagesPageResponse,
    ChatReactionOut,
    ChatReadRequest,
    ChatRoomBindRequest,
    ChatSendMessageRequest,
    ChatSummaryOut,
    ChatUpdateGroupRequest,
    FriendDetailProfileResponse,
    FriendInboxResponse,
    FriendProfileUpdateRequest,
    FriendReactRequest,
    FriendRequestCreateRequest,
    FriendRoomInviteRequest,
    FriendSearchResultOut,
    FriendSelfProfileResponse,
    FriendShareTrackRequest,
    FriendsOverviewResponse,
    IngestAckResponse,
    IngestEventsRequest,
    LinkProviderRequest,
    PlaybackStateAckResponse,
    PlaybackStateResponse,
    PlaybackStateUpsertRequest,
    ProviderIdentityOut,
    ProvidersResponse,
    PushTokenRegisterRequest,
    RoomCreateRequest,
    RoomCreateResponse,
    RoomInfoResponse,
    ScProxyRequest,
    ScProxyResponse,
    SoundCloudAuthRequest,
    StatsSummaryResponse,
    SyncAckResponse,
    SyncSnapshotRequest,
    TrackCommentCreateRequest,
    TrackCommentOut,
    TrackCommentsResponse,
    UserPublicProfileResponse,
    WavePresetIn,
    WavePresetsResponse,
)
from app.rate_limit import (
    auth_ip_limiter,
    public_ip_limiter,
    read_uid_limiter,
    sc_image_limiter,
    sc_media_ip_limiter,
    sc_proxy_uid_limiter,
    write_ip_limiter,
    write_uid_limiter,
    ws_connect_ip_limiter,
)
from app.playback_sync import UserPlaybackSyncHub
from app.rooms import RoomManager, public_base_url, render_room_landing_html
from app.rzt_service import RztLookupResponse, lookup_rzt
from app.soundcloud_relay import (
    build_signed_relay_endpoint_url,
    create_sc_http_client,
    fetch_allowlisted_sc_response,
    is_allowed_soundcloud_url,
    rewrite_hls_playlist,
)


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
    pool: asyncpg.Pool | None = getattr(app_obj.state, "pool", None)
    if pool is not None and hub._friend_uids_resolver is None:
        hub.set_friend_uids_resolver(lambda uid: get_accepted_friend_uids(pool, uid))
    if hub._room_online_checker is None:
        hub.set_room_online_checker(lambda check_uid: _get_rooms(app_obj).is_uid_online(check_uid))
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
    sc_http_client = create_sc_http_client()
    rooms = getattr(app.state, "rooms", None) or RoomManager()
    app.state.pool = pool
    app.state.http = http_client
    app.state.sc_http = sc_http_client
    app.state.rooms = rooms
    _get_sync_hub(app)
    try:
        yield
    finally:
        await rooms.close_all()
        sync_hub: UserPlaybackSyncHub | None = getattr(app.state, "sync_hub", None)
        if sync_hub is not None:
            await sync_hub.close_all()
        await sc_http_client.aclose()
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


def _get_sc_http(request: Request) -> httpx.AsyncClient:
    return getattr(request.app.state, "sc_http", None) or request.app.state.http


def _relay_public_base(request: Request) -> str:
    xf_proto = (request.headers.get("x-forwarded-proto") or "").split(",")[0].strip()
    xf_host = (request.headers.get("x-forwarded-host") or "").split(",")[0].strip()
    if xf_proto and xf_host:
        return f"{xf_proto}://{xf_host}".rstrip("/")
    host = (request.headers.get("host") or "").strip()
    if host and host not in ("testserver",):
        return f"{request.url.scheme}://{host}".rstrip("/")
    if host == "testserver":
        return "http://testserver"
    return public_base_url()


@app.post("/v1/auth/yandex", response_model=AuthResponse)
async def auth_yandex(
    request: Request,
    authorization: str | None = Header(default=None),
) -> AuthResponse:
    auth_ip_limiter.check(client_ip(request))
    yandex_token = extract_yandex_oauth_token(authorization)
    ym_uid, login = await verify_yandex_oauth(yandex_token, request.app.state.http)
    pool: asyncpg.Pool = request.app.state.pool
    platter_uid = await resolve_platter_uid(pool, "yandex", str(ym_uid))
    if platter_uid is None:
        platter_uid = ym_uid
    await touch_user(pool, platter_uid, login)
    await upsert_provider_identity(pool, "yandex", str(ym_uid), platter_uid, login)
    access_token, expires_at_ms = issue_jwt(platter_uid)
    return AuthResponse(access_token=access_token, uid=platter_uid, expires_at_ms=expires_at_ms)


@app.post("/v1/auth/soundcloud", response_model=AuthResponse)
async def auth_soundcloud(
    request: Request,
    body: SoundCloudAuthRequest,
) -> AuthResponse:
    auth_ip_limiter.check(client_ip(request))
    sc = await verify_soundcloud_oauth(body.token, _get_sc_http(request))
    pool: asyncpg.Pool = request.app.state.pool
    platter_uid = await resolve_platter_uid(pool, "soundcloud", str(sc.sc_user_id))
    if platter_uid is None:
        platter_uid = SC_UID_BASE + sc.sc_user_id
    await touch_user(pool, platter_uid, sc.username)
    await upsert_provider_identity(pool, "soundcloud", str(sc.sc_user_id), platter_uid, sc.username)
    access_token, expires_at_ms = issue_jwt(platter_uid)
    return AuthResponse(access_token=access_token, uid=platter_uid, expires_at_ms=expires_at_ms)


@app.get("/v1/auth/providers", response_model=ProvidersResponse)
async def auth_providers(
    request: Request,
    uid: int = Depends(require_uid),
) -> ProvidersResponse:
    read_uid_limiter.check(str(uid))
    providers = await get_user_providers(request.app.state.pool, uid)
    return ProvidersResponse(providers=providers)


@app.post("/v1/auth/link/soundcloud", response_model=ProvidersResponse)
async def link_soundcloud(
    request: Request,
    body: LinkProviderRequest,
    uid: int = Depends(require_uid),
) -> ProvidersResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    sc = await verify_soundcloud_oauth(body.token, _get_sc_http(request))
    pool: asyncpg.Pool = request.app.state.pool
    await touch_user(pool, uid, "")
    if uid < SC_UID_BASE:
        await upsert_provider_identity(pool, "yandex", str(uid), uid, None)
    try:
        await link_provider_identity(pool, uid, "soundcloud", str(sc.sc_user_id), sc.username)
    except PermissionError as exc:
        raise HTTPException(status_code=409, detail=str(exc)) from exc
    providers = await get_user_providers(pool, uid)
    return ProvidersResponse(providers=providers)


@app.post("/v1/auth/link/yandex", response_model=ProvidersResponse)
async def link_yandex(
    request: Request,
    body: LinkProviderRequest,
    uid: int = Depends(require_uid),
) -> ProvidersResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    ym_uid, login = await verify_yandex_oauth(body.token, request.app.state.http)
    pool: asyncpg.Pool = request.app.state.pool
    await touch_user(pool, uid, "")
    if uid >= SC_UID_BASE:
        await upsert_provider_identity(pool, "soundcloud", str(uid - SC_UID_BASE), uid, None)
    try:
        await link_provider_identity(pool, uid, "yandex", str(ym_uid), login)
    except PermissionError as exc:
        raise HTTPException(status_code=409, detail=str(exc)) from exc
    providers = await get_user_providers(pool, uid)
    return ProvidersResponse(providers=providers)


@app.delete("/v1/auth/link/{provider}", response_model=ProvidersResponse)
async def unlink_provider(
    request: Request,
    provider: str = Path(pattern=r"^(yandex|soundcloud)$"),
    uid: int = Depends(require_uid),
) -> ProvidersResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    pool: asyncpg.Pool = request.app.state.pool
    try:
        await unlink_provider_identity(pool, uid, provider)
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    providers = await get_user_providers(pool, uid)
    return ProvidersResponse(providers=providers)


@app.post("/v1/sc/proxy", response_model=ScProxyResponse)
async def soundcloud_proxy(
    request: Request,
    body: ScProxyRequest,
    uid: int = Depends(require_uid),
) -> ScProxyResponse:
    sc_proxy_uid_limiter.check(f"sc_proxy:{uid}")
    if not is_allowed_soundcloud_url(body.url):
        raise HTTPException(status_code=400, detail="Disallowed target SoundCloud host")
    if body.sign_media_url:
        exp_ms = int(time.time() * 1000) + 20 * 60 * 1000
        lower = body.url.lower()
        is_hls = ".m3u8" in lower or "/hls" in lower
        endpoint = "/v1/sc/hls" if is_hls else "/v1/sc/stream"
        signed = build_signed_relay_endpoint_url(
            endpoint_path=endpoint,
            target_url=body.url.strip(),
            public_base_url=_relay_public_base(request),
            exp_ms=exp_ms,
        )
        return ScProxyResponse(status_code=200, content_type="text/plain", body="", signed_url=signed)

    upstream = await fetch_allowlisted_sc_response(
        client=_get_sc_http(request),
        method=body.method,
        url=body.url,
        sc_oauth_token=body.sc_token,
        json_body=body.body,
    )
    try:
        ctype = upstream.headers.get("content-type", "")
        text = upstream.text
        if upstream.status_code >= 400:
            parsed = urlparse(body.url)
            logging.getLogger("uvicorn.error").warning(
                "sc_proxy upstream status=%s method=%s host=%s path=%s has_sc_token=%s",
                upstream.status_code,
                body.method,
                parsed.hostname or "",
                parsed.path or "",
                bool(body.sc_token and body.sc_token.strip()),
            )
        return ScProxyResponse(status_code=upstream.status_code, content_type=ctype, body=text)
    finally:
        await upstream.aclose()


def _authorize_relay_media_request(
    request: Request,
    url: str,
    exp: int | None,
    sig: str | None,
    authorization: str | None,
) -> None:
    if not is_allowed_soundcloud_url(url):
        raise HTTPException(status_code=400, detail="Disallowed target SoundCloud host")
    if exp is not None and sig is not None and verify_relay_url(url, exp, sig):
        return
    if authorization and authorization.lower().startswith("bearer "):
        decode_jwt(authorization[7:].strip())
        return
    raise HTTPException(status_code=401, detail="Invalid or expired relay signature")


@app.get("/v1/sc/hls")
async def soundcloud_relay_hls(
    request: Request,
    url: str = Query(min_length=8, max_length=2048),
    exp: int | None = Query(default=None),
    sig: str | None = Query(default=None),
    authorization: str | None = Header(default=None),
) -> Response:
    sc_media_ip_limiter.check(client_ip(request))
    _authorize_relay_media_request(request, url, exp, sig, authorization)
    upstream = await fetch_allowlisted_sc_response(
        client=_get_sc_http(request),
        method="GET",
        url=url,
    )
    try:
        if upstream.status_code >= 400:
            return Response(status_code=upstream.status_code, content=upstream.content)
        exp_ms = int(time.time() * 1000) + 20 * 60 * 1000
        rewritten = rewrite_hls_playlist(
            playlist_text=upstream.text,
            base_url=str(upstream.url),
            public_base_url=_relay_public_base(request),
            exp_ms=exp_ms,
        )
        return Response(
            content=rewritten,
            media_type="application/vnd.apple.mpegurl",
            headers={"Cache-Control": "no-store"},
        )
    finally:
        await upstream.aclose()


@app.get("/v1/sc/stream")
async def soundcloud_relay_stream(
    request: Request,
    url: str = Query(min_length=8, max_length=2048),
    exp: int | None = Query(default=None),
    sig: str | None = Query(default=None),
    authorization: str | None = Header(default=None),
) -> Response:
    sc_media_ip_limiter.check(client_ip(request))
    _authorize_relay_media_request(request, url, exp, sig, authorization)
    extra_headers: dict[str, str] = {}
    range_header = request.headers.get("range")
    if range_header:
        extra_headers["Range"] = range_header

    sc_http = _get_sc_http(request)
    upstream = await fetch_allowlisted_sc_response(
        client=sc_http,
        method="GET",
        url=url,
        extra_headers=extra_headers,
        stream=True,
    )
    if upstream.status_code >= 400:
        data = await upstream.aread()
        await upstream.aclose()
        return Response(status_code=upstream.status_code, content=data)
    resp_headers: dict[str, str] = {}
    for h in ("content-length", "content-range", "accept-ranges"):
        if h in upstream.headers:
            resp_headers[h.title()] = upstream.headers[h]
    media_type = upstream.headers.get("content-type", "application/octet-stream")

    async def _iter_chunks():
        try:
            async for chunk in upstream.aiter_bytes(65536):
                yield chunk
        finally:
            await upstream.aclose()

    return StreamingResponse(
        _iter_chunks(),
        status_code=upstream.status_code,
        media_type=media_type,
        headers=resp_headers,
    )


_MAX_SC_IMAGE_BYTES = 10 * 1024 * 1024


@app.get("/v1/sc/image")
async def soundcloud_relay_image(
    request: Request,
    url: str = Query(min_length=8, max_length=2048),
    uid: int = Depends(require_uid),
) -> Response:
    sc_image_limiter.check(f"sc_img:{uid}")
    clean_url = url.strip()
    host = (urlparse(clean_url).hostname or "").rstrip(".").lower()
    if not is_allowed_soundcloud_url(clean_url) or not host.endswith(".sndcdn.com"):
        raise HTTPException(status_code=400, detail="Disallowed SoundCloud image host")
    sc_http = _get_sc_http(request)
    upstream = await fetch_allowlisted_sc_response(
        client=sc_http,
        method="GET",
        url=clean_url,
        extra_headers={"Accept": "image/avif,image/webp,image/*,*/*;q=0.8"},
        stream=False,
    )
    if upstream.status_code >= 400:
        raise HTTPException(status_code=upstream.status_code if upstream.status_code == 404 else 502, detail=f"Image upstream HTTP {upstream.status_code}")
    raw_ct = upstream.headers.get("content-type", "").split(";", 1)[0].strip().lower()
    if not raw_ct.startswith("image/"):
        raise HTTPException(status_code=502, detail="Upstream response is not an image")
    if len(upstream.content) > _MAX_SC_IMAGE_BYTES:
        raise HTTPException(status_code=502, detail="Image too large")
    return Response(
        content=upstream.content,
        media_type=raw_ct,
        headers={"Cache-Control": "public, max-age=86400"},
    )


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


@app.get("/v1/friends/me", response_model=FriendSelfProfileResponse)
async def get_friends_me(
    request: Request,
    uid: int = Depends(require_uid),
) -> FriendSelfProfileResponse:
    read_uid_limiter.check(str(uid))
    return await get_self_profile(request.app.state.pool, uid)


@app.patch("/v1/friends/me", response_model=FriendSelfProfileResponse)
async def patch_friends_me(
    request: Request,
    body: FriendProfileUpdateRequest,
    uid: int = Depends(require_uid),
) -> FriendSelfProfileResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    res = await update_self_profile(request.app.state.pool, uid, body)
    friend_uids = await get_accepted_friend_uids(request.app.state.pool, uid)
    if friend_uids:
        hub = _get_sync_hub(request.app)
        await hub.notify_uids(
            friend_uids,
            {"type": "friend_event", "event": "presence", "uid": uid, "online": hub.is_uid_online(uid)},
        )
    return res


@app.get("/v1/friends", response_model=FriendsOverviewResponse)
async def get_friends_list(
    request: Request,
    uid: int = Depends(require_uid),
) -> FriendsOverviewResponse:
    read_uid_limiter.check(str(uid))
    return await list_friends_overview(
        request.app.state.pool,
        uid,
        _get_sync_hub(request.app),
        _get_rooms(request.app),
    )


@app.get("/v1/friends/search", response_model=list[FriendSearchResultOut])
async def search_friends(
    request: Request,
    q: str = Query(min_length=1, max_length=64),
    uid: int = Depends(require_uid),
) -> list[FriendSearchResultOut]:
    read_uid_limiter.check(str(uid))
    return await search_users(request.app.state.pool, uid, q)


def _schedule_fcm(
    pool: asyncpg.Pool,
    target_uids: list[int],
    *,
    title: str,
    body: str,
    channel_id: str,
    data: dict[str, str] | None = None,
) -> None:
    if not target_uids or not fcm_client.is_configured:
        return

    async def _runner() -> None:
        try:
            await fcm_client.send_push_to_uids(
                pool,
                target_uids,
                title=title,
                body=body,
                channel_id=channel_id,
                data=data,
            )
        except Exception:
            pass

    asyncio.create_task(_runner())


@app.post("/v1/friends/requests")
async def post_friend_request(
    request: Request,
    body: FriendRequestCreateRequest,
    uid: int = Depends(require_uid),
) -> dict[str, Any]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    target_uid, status = await send_friend_request(
        request.app.state.pool,
        uid,
        body.target_uid,
        body.query,
    )
    hub = _get_sync_hub(request.app)
    if status == "accepted":
        hub.invalidate_friend_cache(uid, target_uid)
    sender_name, sender_avatar = await get_user_brief(request.app.state.pool, uid)
    req_event_id = f"req:{uid}:{target_uid}:{status}"
    await hub.notify_uids(
        [target_uid],
        {
            "type": "friend_event",
            "event": status,
            "uid": uid,
            "event_id": req_event_id,
            "from_name": sender_name,
            "from_avatar_url": sender_avatar,
        },
    )
    if status == "pending":
        _schedule_fcm(
            request.app.state.pool,
            [target_uid],
            title="Новая заявка в друзья",
            body=f"{sender_name} хочет добавить вас в друзья",
            channel_id="platter_social",
            data={
                "deep_link": "platter://friend/requests",
                "kind": "request",
                "requester_uid": str(uid),
                "event_id": req_event_id,
            },
        )
    elif status == "accepted":
        _schedule_fcm(
            request.app.state.pool,
            [target_uid],
            title="Теперь вы друзья",
            body=f"{sender_name} принял(а) вашу заявку",
            channel_id="platter_social",
            data={"deep_link": "platter://friend/requests", "kind": "accepted", "event_id": req_event_id},
        )
    return {"status": status, "target_uid": target_uid}


@app.post("/v1/friends/requests/{requester_uid}/accept")
async def post_accept_friend(
    request: Request,
    requester_uid: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, str]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    await accept_friend_request(request.app.state.pool, uid, requester_uid)
    hub = _get_sync_hub(request.app)
    hub.invalidate_friend_cache(uid, requester_uid)
    await hub.notify_uids(
        [requester_uid],
        {"type": "friend_event", "event": "accepted", "uid": uid},
    )
    return {"status": "accepted"}


@app.post("/v1/friends/requests/{other_uid}/decline")
async def post_decline_friend(
    request: Request,
    other_uid: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, str]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    await decline_or_cancel_request(request.app.state.pool, uid, other_uid)
    await _get_sync_hub(request.app).notify_uids(
        [other_uid],
        {"type": "friend_event", "event": "request", "uid": uid},
    )
    return {"status": "declined"}


@app.delete("/v1/friends/{friend_uid}")
async def delete_friend(
    request: Request,
    friend_uid: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, str]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    await remove_friend(request.app.state.pool, uid, friend_uid)
    hub = _get_sync_hub(request.app)
    hub.invalidate_friend_cache(uid, friend_uid)
    await hub.notify_uids(
        [friend_uid],
        {"type": "friend_event", "event": "removed", "uid": uid},
    )
    return {"status": "removed"}


@app.get("/v1/friends/inbox", response_model=FriendInboxResponse)
async def get_friends_inbox(
    request: Request,
    uid: int = Depends(require_uid),
) -> FriendInboxResponse:
    read_uid_limiter.check(str(uid))
    return await list_friend_inbox(request.app.state.pool, uid)


@app.post("/v1/friends/inbox/read")
async def post_friends_inbox_read(
    request: Request,
    uid: int = Depends(require_uid),
) -> dict[str, str]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    await mark_inbox_read(request.app.state.pool, uid)
    return {"status": "ok"}


@app.get("/v1/friends/{friend_uid}/profile", response_model=FriendDetailProfileResponse)
async def get_friend_detail_profile(
    request: Request,
    friend_uid: int = Path(ge=1),
    tz: str = Query(default="UTC", max_length=64),
    uid: int = Depends(require_uid),
) -> FriendDetailProfileResponse:
    read_uid_limiter.check(str(uid))
    return await build_friend_detail_profile(
        request.app.state.pool,
        uid,
        friend_uid,
        tz,
        _get_sync_hub(request.app),
        _get_rooms(request.app),
    )


@app.get("/v1/users/{target_uid}/profile", response_model=UserPublicProfileResponse)
async def get_user_public_profile(
    request: Request,
    target_uid: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> UserPublicProfileResponse:
    read_uid_limiter.check(str(uid))
    return await build_user_public_profile(
        request.app.state.pool,
        uid,
        target_uid,
        _get_sync_hub(request.app),
    )


@app.post("/v1/friends/{friend_uid}/share-track")
async def post_share_track_to_friend(
    request: Request,
    body: FriendShareTrackRequest,
    friend_uid: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, int]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    item_id = await create_friend_inbox_item(
        request.app.state.pool,
        uid,
        friend_uid,
        "track_share",
        {"track": body.track.model_dump(mode="json"), "message": body.message},
    )
    hub = _get_sync_hub(request.app)
    sender_name, sender_avatar = await get_user_brief(request.app.state.pool, uid)
    chat_id_for_link = 0
    msg_event_id = f"inbox:{item_id}"
    try:
        dm = await get_or_create_dm_chat(request.app.state.pool, uid, friend_uid, hub)
        att = ChatAttachmentModel(
            type="track",
            id=body.track.id,
            title=body.track.title,
            subtitle=body.track.artists,
            cover_uri=body.track.cover_uri,
            album_id=body.track.album_id,
            duration_ms=body.track.duration_ms,
        )
        msg_out, recipients = await send_chat_message(
            request.app.state.pool,
            uid,
            dm.id,
            body.message,
            att,
        )
        chat_id_for_link = dm.id
        msg_event_id = f"chat:{dm.id}:{msg_out.id}"
        if recipients:
            await hub.notify_uids(
                recipients,
                {
                    "type": "friend_event",
                    "event": "chat_message",
                    "uid": uid,
                    "chat_id": dm.id,
                    "message_id": msg_out.id,
                    "event_id": msg_event_id,
                    "from_name": sender_name,
                    "from_avatar_url": sender_avatar,
                    "preview": f"♪ {body.track.title}",
                },
            )
    except Exception:
        pass
    await hub.notify_uids(
        [friend_uid],
        {
            "type": "friend_event",
            "event": "inbox",
            "uid": uid,
            "event_id": msg_event_id,
            "from_name": sender_name,
            "from_avatar_url": sender_avatar,
            "track_title": body.track.title,
        },
    )
    _schedule_fcm(
        request.app.state.pool,
        [friend_uid],
        title=sender_name,
        body=f"Отправил(а) трек: {body.track.title}",
        channel_id="platter_chat",
        data={
            "deep_link": f"platter://chat/{chat_id_for_link}" if chat_id_for_link > 0 else "platter://friend/inbox",
            "kind": "track_share",
            "chat_id": str(chat_id_for_link),
            "event_id": msg_event_id,
        },
    )
    return {"id": item_id}


@app.post("/v1/friends/{friend_uid}/react")
async def post_react_to_friend(
    request: Request,
    body: FriendReactRequest,
    friend_uid: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, int]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    item_id = await create_friend_inbox_item(
        request.app.state.pool,
        uid,
        friend_uid,
        "reaction",
        {"emoji": body.emoji, "track_id": body.track_id, "track_title": body.track_title},
    )
    sender_name, sender_avatar = await get_user_brief(request.app.state.pool, uid)
    react_event_id = f"react:{item_id}"
    await _get_sync_hub(request.app).notify_uids(
        [friend_uid],
        {
            "type": "friend_event",
            "event": "reaction",
            "uid": uid,
            "event_id": react_event_id,
            "from_name": sender_name,
            "from_avatar_url": sender_avatar,
            "emoji": body.emoji,
            "track_title": body.track_title,
        },
    )
    return {"id": item_id}


@app.post("/v1/friends/{friend_uid}/invite-room")
async def post_invite_friend_to_room(
    request: Request,
    body: FriendRoomInviteRequest,
    friend_uid: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, int]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    item_id = await create_friend_inbox_item(
        request.app.state.pool,
        uid,
        friend_uid,
        "room_invite",
        {"room_code": body.room_code},
        require_room_invite_allowed=True,
    )
    sender_name, sender_avatar = await get_user_brief(request.app.state.pool, uid)
    inv_event_id = f"room_inv:{item_id}"
    await _get_sync_hub(request.app).notify_uids(
        [friend_uid],
        {
            "type": "friend_event",
            "event": "inbox",
            "uid": uid,
            "event_id": inv_event_id,
            "from_name": sender_name,
            "from_avatar_url": sender_avatar,
            "room_code": body.room_code,
        },
    )
    _schedule_fcm(
        request.app.state.pool,
        [friend_uid],
        title="Приглашение в комнату",
        body=f"{sender_name} зовёт слушать вместе ({body.room_code})",
        channel_id="platter_social",
        data={
            "deep_link": f"platter://room/{body.room_code}",
            "kind": "room_invite",
            "room_code": body.room_code,
            "event_id": inv_event_id,
        },
    )
    return {"id": item_id}


@app.get("/v1/tracks/{track_id}/comments", response_model=TrackCommentsResponse)
async def get_track_comments(
    request: Request,
    track_id: str = Path(min_length=1, max_length=160),
    uid: int = Depends(require_uid),
) -> TrackCommentsResponse:
    read_uid_limiter.check(str(uid))
    return await list_track_comments(request.app.state.pool, uid, track_id)


@app.post("/v1/tracks/{track_id}/comments", response_model=TrackCommentOut)
async def post_track_comment(
    request: Request,
    body: TrackCommentCreateRequest,
    track_id: str = Path(min_length=1, max_length=160),
    uid: int = Depends(require_uid),
) -> TrackCommentOut:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    comment, friend_uids = await create_track_comment(request.app.state.pool, uid, track_id, body)
    if friend_uids:
        await _get_sync_hub(request.app).notify_uids(
            friend_uids,
            {
                "type": "friend_event",
                "event": "track_comment",
                "uid": uid,
                "track_id": comment.track_id,
                "track_title": body.track_title,
                "from_name": comment.author_name,
                "from_avatar_url": comment.author_avatar_url,
                "preview": comment.body[:140],
                "event_id": f"tcomment:{comment.id}",
            },
        )
    return comment


@app.delete("/v1/tracks/{track_id}/comments/{comment_id}")
async def remove_track_comment(
    request: Request,
    track_id: str = Path(min_length=1, max_length=160),
    comment_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, str]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    await delete_track_comment(request.app.state.pool, uid, track_id, comment_id)
    return {"status": "deleted"}


@app.post("/v1/friends/me/avatar", response_model=FriendSelfProfileResponse)
async def post_upload_my_avatar(
    request: Request,
    uid: int = Depends(require_uid),
) -> FriendSelfProfileResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    body_bytes = await request.body()
    res = await save_user_avatar(request.app.state.pool, uid, body_bytes)
    friend_uids = await get_accepted_friend_uids(request.app.state.pool, uid)
    if friend_uids:
        hub = _get_sync_hub(request.app)
        await hub.notify_uids(
            friend_uids,
            {"type": "friend_event", "event": "presence", "uid": uid, "online": hub.is_uid_online(uid)},
        )
    return res


@app.delete("/v1/friends/me/avatar", response_model=FriendSelfProfileResponse)
async def delete_my_avatar(
    request: Request,
    fallback_url: str | None = Query(default=None, max_length=512),
    uid: int = Depends(require_uid),
) -> FriendSelfProfileResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    res = await delete_user_avatar(request.app.state.pool, uid, fallback_url)
    friend_uids = await get_accepted_friend_uids(request.app.state.pool, uid)
    if friend_uids:
        hub = _get_sync_hub(request.app)
        await hub.notify_uids(
            friend_uids,
            {"type": "friend_event", "event": "presence", "uid": uid, "online": hub.is_uid_online(uid)},
        )
    return res


@app.get("/v1/avatars/{uid}")
async def get_public_avatar(
    request: Request,
    uid: int = Path(ge=1),
) -> Response:
    public_ip_limiter.check(client_ip(request))
    loaded = await load_user_avatar(request.app.state.pool, uid)
    if loaded is None:
        raise HTTPException(status_code=404, detail="avatar_not_found")
    raw, mime, updated_at = loaded
    return Response(
        content=raw,
        media_type=mime,
        headers={
            "Cache-Control": "public, max-age=86400",
            "ETag": f'"{uid}-{updated_at}"',
            "X-Content-Type-Options": "nosniff",
        },
    )


@app.post("/v1/push/register")
async def post_register_push_token(
    request: Request,
    body: PushTokenRegisterRequest,
    uid: int = Depends(require_uid),
) -> dict[str, bool]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    await register_push_token(request.app.state.pool, uid, body.device_id, body.fcm_token, body.platform)
    return {"ok": True}


@app.delete("/v1/push/register")
async def delete_register_push_token(
    request: Request,
    device_id: str | None = Query(default=None, max_length=128),
    uid: int = Depends(require_uid),
) -> dict[str, bool]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    await unregister_push_token(request.app.state.pool, uid, device_id)
    return {"ok": True}


@app.get("/v1/chats", response_model=list[ChatSummaryOut])
async def get_my_chats(
    request: Request,
    uid: int = Depends(require_uid),
) -> list[ChatSummaryOut]:
    read_uid_limiter.check(str(uid))
    return await list_user_chats(
        request.app.state.pool,
        uid,
        _get_sync_hub(request.app),
        _get_rooms(request.app),
    )


@app.post("/v1/chats/dm", response_model=ChatSummaryOut)
async def post_open_dm_chat(
    request: Request,
    body: ChatCreateDmRequest,
    uid: int = Depends(require_uid),
) -> ChatSummaryOut:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    return await get_or_create_dm_chat(
        request.app.state.pool,
        uid,
        body.friend_uid,
        _get_sync_hub(request.app),
        _get_rooms(request.app),
    )


@app.post("/v1/chats/group", response_model=ChatSummaryOut)
async def post_create_group_chat(
    request: Request,
    body: ChatCreateGroupRequest,
    uid: int = Depends(require_uid),
) -> ChatSummaryOut:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    summary = await create_group_chat(
        request.app.state.pool,
        uid,
        body.title,
        body.member_uids,
        _get_sync_hub(request.app),
        _get_rooms(request.app),
    )
    sender_name, sender_avatar = await get_user_brief(request.app.state.pool, uid)
    other_uids = [int(m) for m in body.member_uids if int(m) != uid]
    if other_uids:
        grp_event_id = f"chat_group:{summary.id}"
        await _get_sync_hub(request.app).notify_uids(
            other_uids,
            {
                "type": "friend_event",
                "event": "chat_message",
                "uid": uid,
                "chat_id": summary.id,
                "event_id": grp_event_id,
                "from_name": sender_name,
                "from_avatar_url": sender_avatar,
                "preview": f"Создан чат «{summary.title}»",
            },
        )
        _schedule_fcm(
            request.app.state.pool,
            other_uids,
            title=summary.title,
            body=f"{sender_name} добавил(а) вас в групповой чат",
            channel_id="platter_chat",
            data={
                "deep_link": f"platter://chat/{summary.id}",
                "kind": "chat_group",
                "chat_id": str(summary.id),
                "event_id": grp_event_id,
            },
        )
    return summary


@app.get("/v1/chats/{chat_id}/messages", response_model=ChatMessagesPageResponse)
async def get_chat_history(
    request: Request,
    chat_id: int = Path(ge=1),
    before_id: int | None = Query(default=None, ge=1),
    limit: int = Query(default=50, ge=1, le=100),
    uid: int = Depends(require_uid),
) -> ChatMessagesPageResponse:
    read_uid_limiter.check(str(uid))
    return await get_chat_messages(
        request.app.state.pool,
        uid,
        chat_id,
        _get_sync_hub(request.app),
        before_id=before_id,
        limit=limit,
        room_manager=_get_rooms(request.app),
    )


@app.post("/v1/chats/{chat_id}/messages", response_model=ChatMessageOut)
async def post_chat_message(
    request: Request,
    body: ChatSendMessageRequest,
    chat_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> ChatMessageOut:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    msg_out, recipients = await send_chat_message(
        request.app.state.pool,
        uid,
        chat_id,
        body.text,
        body.attachment,
        reply_to_message_id=body.reply_to_message_id,
    )
    if body.attachment is not None:
        if body.attachment.type == "image":
            preview = body.text or "📷 Фото"
        else:
            preview = body.text or f"♪ {body.attachment.title}"
    else:
        preview = body.text
    if recipients:
        chat_event_id = f"chat:{chat_id}:{msg_out.id}"
        await _get_sync_hub(request.app).notify_uids(
            recipients,
            {
                "type": "friend_event",
                "event": "chat_message",
                "uid": uid,
                "chat_id": chat_id,
                "message_id": msg_out.id,
                "event_id": chat_event_id,
                "from_name": msg_out.sender_name,
                "from_avatar_url": msg_out.sender_avatar_url,
                "preview": preview[:140],
            },
        )
        _schedule_fcm(
            request.app.state.pool,
            recipients,
            title=msg_out.sender_name,
            body=preview[:200],
            channel_id="platter_chat",
            data={
                "deep_link": f"platter://chat/{chat_id}",
                "kind": "chat_message",
                "chat_id": str(chat_id),
                "message_id": str(msg_out.id),
                "sender_name": msg_out.sender_name,
                "event_id": chat_event_id,
            },
        )
    return msg_out


@app.post("/v1/chats/{chat_id}/images", response_model=ChatImageUploadResponse)
async def post_upload_chat_image(
    request: Request,
    chat_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> ChatImageUploadResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    body_bytes = await request.body()
    return await save_chat_image(request.app.state.pool, uid, chat_id, body_bytes)


@app.get("/v1/chats/{chat_id}/images/{image_id}")
async def get_chat_image(
    request: Request,
    chat_id: int = Path(ge=1),
    image_id: str = Path(pattern=r"^[A-Za-z0-9_-]{8,64}$"),
) -> Response:
    public_ip_limiter.check(client_ip(request))
    loaded = await load_chat_image(request.app.state.pool, chat_id, image_id)
    if loaded is None:
        raise HTTPException(status_code=404, detail="image_not_found")
    raw, mime = loaded
    return Response(
        content=raw,
        media_type=mime,
        headers={
            "Cache-Control": "public, max-age=604800",
            "X-Content-Type-Options": "nosniff",
        },
    )


@app.delete("/v1/chats/{chat_id}/messages/{message_id}")
async def delete_chat_message_route(
    request: Request,
    chat_id: int = Path(ge=1),
    message_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, bool]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    recipients = await delete_chat_message(request.app.state.pool, uid, chat_id, message_id)
    if recipients:
        await _get_sync_hub(request.app).notify_uids(
            recipients,
            {
                "type": "friend_event",
                "event": "chat_message_deleted",
                "uid": uid,
                "chat_id": chat_id,
                "message_id": message_id,
            },
        )
    return {"ok": True}


@app.post("/v1/chats/{chat_id}/messages/{message_id}/react", response_model=list[ChatReactionOut])
async def post_chat_message_react(
    request: Request,
    body: ChatMessageReactRequest,
    chat_id: int = Path(ge=1),
    message_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> list[ChatReactionOut]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    reactions, recipients = await toggle_chat_message_reaction(
        request.app.state.pool,
        uid,
        chat_id,
        message_id,
        body.emoji,
    )
    if recipients:
        await _get_sync_hub(request.app).notify_uids(
            recipients,
            {
                "type": "friend_event",
                "event": "chat_reaction",
                "uid": uid,
                "chat_id": chat_id,
                "message_id": message_id,
                "emoji": body.emoji,
            },
        )
    return reactions


@app.post("/v1/chats/{chat_id}/avatar", response_model=ChatSummaryOut)
async def post_upload_chat_avatar(
    request: Request,
    chat_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> ChatSummaryOut:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    body_bytes = await request.body()
    summary, recipients = await save_chat_avatar(
        request.app.state.pool,
        uid,
        chat_id,
        body_bytes,
        _get_sync_hub(request.app),
        _get_rooms(request.app),
    )
    if recipients:
        await _get_sync_hub(request.app).notify_uids(
            recipients,
            {"type": "friend_event", "event": "chat_updated", "uid": uid, "chat_id": chat_id},
        )
    return summary


@app.get("/v1/chats/{chat_id}/avatar")
async def get_public_chat_avatar(
    request: Request,
    chat_id: int = Path(ge=1),
) -> Response:
    public_ip_limiter.check(client_ip(request))
    loaded = await load_chat_avatar(request.app.state.pool, chat_id)
    if loaded is None:
        raise HTTPException(status_code=404, detail="avatar_not_found")
    raw, mime, updated_at = loaded
    return Response(
        content=raw,
        media_type=mime,
        headers={
            "Cache-Control": "public, max-age=86400",
            "ETag": f'"chat-{chat_id}-{updated_at}"',
            "X-Content-Type-Options": "nosniff",
        },
    )


@app.patch("/v1/chats/{chat_id}", response_model=ChatSummaryOut)
async def patch_group_chat(
    request: Request,
    body: ChatUpdateGroupRequest,
    chat_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> ChatSummaryOut:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    summary, recipients = await update_group_chat(
        request.app.state.pool,
        uid,
        chat_id,
        body.title,
        _get_sync_hub(request.app),
        _get_rooms(request.app),
    )
    if recipients:
        await _get_sync_hub(request.app).notify_uids(
            recipients,
            {"type": "friend_event", "event": "chat_updated", "uid": uid, "chat_id": chat_id},
        )
    return summary


@app.post("/v1/chats/{chat_id}/members", response_model=ChatSummaryOut)
async def post_add_group_members(
    request: Request,
    body: ChatAddMembersRequest,
    chat_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> ChatSummaryOut:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    summary, recipients = await add_group_members(
        request.app.state.pool,
        uid,
        chat_id,
        body.member_uids,
        _get_sync_hub(request.app),
        _get_rooms(request.app),
    )
    if recipients:
        await _get_sync_hub(request.app).notify_uids(
            recipients,
            {"type": "friend_event", "event": "chat_updated", "uid": uid, "chat_id": chat_id},
        )
    return summary


@app.patch("/v1/chats/{chat_id}/members/{target_uid}/role")
async def patch_group_member_role(
    request: Request,
    body: ChatMemberRoleRequest,
    chat_id: int = Path(ge=1),
    target_uid: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, bool]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    recipients = await update_group_member_role(request.app.state.pool, uid, chat_id, target_uid, body.role)
    if recipients:
        await _get_sync_hub(request.app).notify_uids(
            recipients,
            {"type": "friend_event", "event": "chat_updated", "uid": uid, "chat_id": chat_id},
        )
    return {"ok": True}


@app.delete("/v1/chats/{chat_id}/members/{target_uid}")
async def delete_group_member(
    request: Request,
    chat_id: int = Path(ge=1),
    target_uid: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, bool]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    recipients = await kick_group_member(request.app.state.pool, uid, chat_id, target_uid)
    if recipients:
        await _get_sync_hub(request.app).notify_uids(
            recipients,
            {"type": "friend_event", "event": "chat_updated", "uid": uid, "chat_id": chat_id},
        )
    return {"ok": True}


@app.post("/v1/chats/{chat_id}/room", response_model=ChatSummaryOut)
async def post_bind_group_room(
    request: Request,
    body: ChatRoomBindRequest,
    chat_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> ChatSummaryOut:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    summary, msg_out, recipients = await bind_group_room(
        request.app.state.pool,
        uid,
        chat_id,
        body.room_code,
        _get_sync_hub(request.app),
        _get_rooms(request.app),
    )
    if recipients:
        room_event_id = f"chat:{chat_id}:{msg_out.id}" if msg_out is not None else f"chat_upd:{chat_id}"
        await _get_sync_hub(request.app).notify_uids(
            recipients,
            {
                "type": "friend_event",
                "event": "chat_message" if msg_out is not None else "chat_updated",
                "uid": uid,
                "chat_id": chat_id,
                "message_id": msg_out.id if msg_out is not None else 0,
                "event_id": room_event_id,
                "from_name": msg_out.sender_name if msg_out is not None else "",
                "room_code": body.room_code or "",
                "preview": f"Комната {body.room_code}" if body.room_code else "",
            },
        )
        if body.room_code and msg_out is not None:
            _schedule_fcm(
                request.app.state.pool,
                recipients,
                title=summary.title,
                body=f"{msg_out.sender_name} запустил(а) комнату {body.room_code}",
                channel_id="platter_chat",
                data={
                    "deep_link": f"platter://chat/{chat_id}",
                    "kind": "room_invite",
                    "chat_id": str(chat_id),
                    "event_id": room_event_id,
                },
            )
    return summary


@app.post("/v1/chats/{chat_id}/read")
async def post_chat_read(
    request: Request,
    body: ChatReadRequest,
    chat_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, bool]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    await mark_chat_read(request.app.state.pool, uid, chat_id, body.last_read_message_id)
    return {"ok": True}


@app.post("/v1/chats/{chat_id}/leave")
async def post_leave_chat(
    request: Request,
    chat_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, bool]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    await leave_chat(request.app.state.pool, uid, chat_id)
    return {"ok": True}


@app.get("/f/{code}", response_class=HTMLResponse)
async def friend_landing_page(
    request: Request,
    code: str = Path(pattern=r"^[A-Za-z0-9]{1,12}$"),
) -> HTMLResponse:
    public_ip_limiter.check(client_ip(request))
    exists, display_name, handle = await lookup_friend_invite_by_code(request.app.state.pool, code)
    return HTMLResponse(
        content=render_friend_landing_html(code, exists, display_name, handle),
        status_code=200 if exists else 404,
    )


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
            text = await asyncio.wait_for(websocket.receive_text(), timeout=55.0)
            if not _allow_ws_message(msg_times):
                await websocket.close(code=4429, reason="message_rate_limited")
                break
            await hub.handle_message(uid, device_id, device_name, device_type, websocket, text)
    except asyncio.TimeoutError:
        try:
            await websocket.close(code=4408, reason="ping_timeout")
        except Exception:
            pass
    except (WebSocketDisconnect, RuntimeError):
        pass
    finally:
        await hub.disconnect(uid, device_id, websocket)
