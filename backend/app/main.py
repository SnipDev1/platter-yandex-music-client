from __future__ import annotations

import asyncio
from collections import deque
from contextlib import asynccontextmanager
import os
import re
import time
from typing import Any

import asyncpg
import httpx
from fastapi import Depends, FastAPI, Header, HTTPException, Path, Query, Request, Response, WebSocket, WebSocketDisconnect
from fastapi.responses import FileResponse, HTMLResponse, PlainTextResponse, StreamingResponse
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
    get_shared_track_lyrics,
    insert_platter_events,
    list_wave_presets,
    load_playback_state,
    load_user_summary,
    remove_track_stats,
    sync_user_snapshot,
    touch_user,
    upsert_playback_state,
    upsert_shared_track_lyrics,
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
from app.lyrics_service import (
    MAX_ASR_CHUNK_BYTES,
    cancel_asr_job,
    commit_asr_job,
    delete_custom_lyrics,
    delete_user_track_lyrics,
    get_asr_job_status,
    get_effective_track_lyrics,
    init_asr_job,
    list_custom_lyrics,
    publish_custom_lyrics,
    sanitize_lyrics_lines,
    sanitize_lyrics_text,
    save_user_track_lyrics,
    vote_custom_lyrics,
    write_asr_chunk,
)
from app.media_service import (
    MAX_COVER_BYTES,
    MAX_MEDIA_CHUNK_BYTES,
    attach_uploaded_track_to_playlist,
    commit_media_upload,
    detach_uploaded_track_from_playlist,
    get_uploaded_track_stream_info,
    get_uploaded_tracks_batch,
    init_media_upload,
    list_playlist_uploaded_tracks,
    reorder_playlist_uploaded_tracks,
    resolve_audio_file_for_stream,
    resolve_cover_file,
    verify_media_stream,
    write_media_chunk,
    write_media_cover,
)
from app.models import (
    AsrJobInitRequest,
    AsrJobStatusResponse,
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
    CustomLyricsEntryOut,
    CustomLyricsListResponse,
    CustomLyricsPublishRequest,
    CustomLyricsVoteRequest,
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
    MediaStreamUrlResponse,
    MediaUploadInitRequest,
    MediaUploadInitResponse,
    PlaybackStateAckResponse,
    PlaybackStateResponse,
    PlaybackStateUpsertRequest,
    PlaylistUploadedTrackAttachRequest,
    PlaylistUploadedTracksReorderRequest,
    PlaylistUploadedTracksResponse,
    PushTokenRegisterRequest,
    RoomCreateRequest,
    RoomCreateResponse,
    RoomInfoResponse,
    SharedLyricsResponse,
    SharedLyricsUpsertRequest,
    StatsSummaryResponse,
    SyncAckResponse,
    SyncSnapshotRequest,
    TrackCommentCreateRequest,
    TrackCommentOut,
    TrackCommentsResponse,
    TrackMoodBatchRequest,
    TrackMoodBatchResponse,
    TrackMoodRequest,
    TrackMoodResponse,
    UploadedTrackOut,
    UploadedTracksBatchRequest,
    UploadedTracksBatchResponse,
    UserLyricsUpsertRequest,
    UserPublicProfileResponse,
    WavePresetIn,
    WavePresetsResponse,
)
from app.rate_limit import (
    asr_ip_limiter,
    asr_uid_limiter,
    auth_ip_limiter,
    lyrics_publish_limiter,
    mood_batch_uid_limiter,
    mood_ip_limiter,
    mood_uid_limiter,
    public_ip_limiter,
    read_uid_limiter,
    write_ip_limiter,
    write_uid_limiter,
    ws_connect_ip_limiter,
)
from app.mood_service import analyze_track_mood, analyze_track_moods_batch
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
    rooms = getattr(app.state, "rooms", None) or RoomManager()
    app.state.pool = pool
    app.state.http = http_client
    app.state.rooms = rooms
    _get_sync_hub(app)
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


@app.middleware("http")
async def _security_headers_middleware(request: Request, call_next):
    resp = await call_next(request)
    resp.headers.setdefault("X-Content-Type-Options", "nosniff")
    path = request.url.path
    if path.startswith("/v1/auth/") or path.startswith("/v1/lyrics/"):
        resp.headers["Cache-Control"] = "no-store"
    return resp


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


@app.post("/v1/lyrics/asr/jobs/init", response_model=AsrJobStatusResponse)
async def post_asr_job_init(
    request: Request,
    body: AsrJobInitRequest,
    uid: int = Depends(require_uid),
) -> AsrJobStatusResponse:
    asr_ip_limiter.check(client_ip(request))
    asr_uid_limiter.check(str(uid))
    return await init_asr_job(
        request.app.state.pool,
        uid,
        body.track_id,
        body.duration_ms,
        body.total_chunks,
        body.total_bytes,
    )


@app.put("/v1/lyrics/asr/jobs/{job_id}/chunks/{chunk_index}")
async def put_asr_job_chunk(
    request: Request,
    job_id: str = Path(min_length=32, max_length=64),
    chunk_index: int = Path(ge=0, le=19),
    uid: int = Depends(require_uid),
) -> dict[str, Any]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    buf = bytearray()
    async for piece in request.stream():
        if len(buf) + len(piece) > MAX_ASR_CHUNK_BYTES:
            raise HTTPException(status_code=413, detail="Chunk exceeds 1.5 MB limit")
        buf.extend(piece)
    return await write_asr_chunk(request.app.state.pool, uid, job_id, chunk_index, bytes(buf))


@app.post("/v1/lyrics/asr/jobs/{job_id}/commit", response_model=AsrJobStatusResponse)
async def post_asr_job_commit(
    request: Request,
    job_id: str = Path(min_length=32, max_length=64),
    uid: int = Depends(require_uid),
) -> AsrJobStatusResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    return await commit_asr_job(request.app.state.pool, uid, job_id)


@app.get("/v1/lyrics/asr/jobs/{job_id}", response_model=AsrJobStatusResponse)
async def get_asr_job(
    request: Request,
    job_id: str = Path(min_length=32, max_length=64),
    uid: int = Depends(require_uid),
) -> AsrJobStatusResponse:
    read_uid_limiter.check(str(uid))
    return await get_asr_job_status(request.app.state.pool, uid, job_id)


@app.delete("/v1/lyrics/asr/jobs/{job_id}")
async def delete_asr_job(
    request: Request,
    job_id: str = Path(min_length=32, max_length=64),
    uid: int = Depends(require_uid),
) -> dict[str, str]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    return await cancel_asr_job(request.app.state.pool, uid, job_id)


@app.post("/v1/tracks/{track_id}/mood", response_model=TrackMoodResponse)
async def post_track_mood(
    request: Request,
    body: TrackMoodRequest,
    track_id: str = Path(min_length=1, max_length=64),
    uid: int = Depends(require_uid),
) -> TrackMoodResponse:
    mood_ip_limiter.check(client_ip(request))
    mood_uid_limiter.check(str(uid))
    return await analyze_track_mood(request.app.state.pool, track_id, body)


@app.post("/v1/tracks/moods/batch", response_model=TrackMoodBatchResponse)
async def post_track_moods_batch(
    request: Request,
    body: TrackMoodBatchRequest,
    uid: int = Depends(require_uid),
) -> TrackMoodBatchResponse:
    mood_ip_limiter.check(client_ip(request))
    mood_batch_uid_limiter.check(str(uid))
    return await analyze_track_moods_batch(request.app.state.pool, body.tracks, max_analyze=body.max_analyze)


_RANGE_RE = re.compile(r"^bytes=(\d*)-(\d*)$")


def _parse_byte_range(range_header: str, file_size: int) -> tuple[int, int] | None:
    if file_size <= 0:
        return None
    m = _RANGE_RE.match(range_header.strip())
    if not m:
        return None
    start_s, end_s = m.group(1), m.group(2)
    if not start_s and not end_s:
        return None
    if not start_s:
        suffix = int(end_s)
        if suffix <= 0:
            return None
        start = max(0, file_size - suffix)
        end = file_size - 1
        return start, end
    start = int(start_s)
    end = int(end_s) if end_s else file_size - 1
    if start >= file_size or start < 0 or end < start:
        return None
    return start, min(end, file_size - 1)


def _iter_file_range(path: str, start: int, length: int, chunk_size: int = 65536):
    remaining = length
    with open(path, "rb") as fh:
        fh.seek(start)
        while remaining > 0:
            chunk = fh.read(min(chunk_size, remaining))
            if not chunk:
                break
            remaining -= len(chunk)
            yield chunk


@app.post("/v1/media/uploads/init", response_model=MediaUploadInitResponse)
async def post_media_upload_init(
    request: Request,
    body: MediaUploadInitRequest,
    uid: int = Depends(require_uid),
) -> MediaUploadInitResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    return await init_media_upload(request.app.state.pool, uid, body)


@app.put("/v1/media/uploads/{upload_id}/chunks/{chunk_index}")
async def put_media_upload_chunk(
    request: Request,
    upload_id: str = Path(min_length=32, max_length=64),
    chunk_index: int = Path(ge=0, le=31),
    uid: int = Depends(require_uid),
) -> dict[str, Any]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    buf = bytearray()
    async for piece in request.stream():
        if len(buf) + len(piece) > MAX_MEDIA_CHUNK_BYTES:
            raise HTTPException(status_code=413, detail="Chunk exceeds 1.5 MB limit")
        buf.extend(piece)
    return await write_media_chunk(request.app.state.pool, uid, upload_id, chunk_index, bytes(buf))


@app.put("/v1/media/uploads/{upload_id}/cover")
async def put_media_upload_cover(
    request: Request,
    upload_id: str = Path(min_length=32, max_length=64),
    uid: int = Depends(require_uid),
) -> dict[str, str]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    buf = bytearray()
    async for piece in request.stream():
        if len(buf) + len(piece) > MAX_COVER_BYTES:
            raise HTTPException(status_code=413, detail="Cover exceeds 1.2 MB limit")
        buf.extend(piece)
    return await write_media_cover(request.app.state.pool, uid, upload_id, bytes(buf))


@app.post("/v1/media/uploads/{upload_id}/commit", response_model=UploadedTrackOut)
async def post_media_upload_commit(
    request: Request,
    upload_id: str = Path(min_length=32, max_length=64),
    uid: int = Depends(require_uid),
) -> UploadedTrackOut:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    return await commit_media_upload(request.app.state.pool, uid, upload_id)


@app.post("/v1/media/tracks/batch", response_model=UploadedTracksBatchResponse)
async def post_media_tracks_batch(
    request: Request,
    body: UploadedTracksBatchRequest,
    uid: int = Depends(require_uid),
) -> UploadedTracksBatchResponse:
    read_uid_limiter.check(str(uid))
    tracks = await get_uploaded_tracks_batch(request.app.state.pool, body.track_ids)
    return UploadedTracksBatchResponse(tracks=tracks)


@app.get("/v1/media/tracks/{track_id}/stream-url", response_model=MediaStreamUrlResponse)
async def get_media_track_stream_url(
    request: Request,
    track_id: str = Path(min_length=4, max_length=64),
    uid: int = Depends(require_uid),
) -> MediaStreamUrlResponse:
    read_uid_limiter.check(str(uid))
    return await get_uploaded_track_stream_info(request.app.state.pool, track_id)


@app.get("/v1/media/tracks/{track_id}/audio")
async def get_media_track_audio(
    request: Request,
    track_id: str = Path(min_length=4, max_length=64),
    exp: int = Query(ge=1),
    sig: str = Query(min_length=64, max_length=64),
):
    public_ip_limiter.check(client_ip(request))
    if not verify_media_stream(track_id, exp, sig):
        raise HTTPException(status_code=403, detail="Invalid or expired stream signature")
    file_path, mime_type = await resolve_audio_file_for_stream(request.app.state.pool, track_id)
    file_size = os.path.getsize(file_path)
    range_header = request.headers.get("range", "").strip()
    if range_header:
        parsed = _parse_byte_range(range_header, file_size)
        if parsed is None:
            return Response(status_code=416, headers={"Content-Range": f"bytes */{file_size}"})
        start, end = parsed
        length = end - start + 1
        return StreamingResponse(
            _iter_file_range(file_path, start, length),
            status_code=206,
            media_type=mime_type,
            headers={
                "Accept-Ranges": "bytes",
                "Content-Range": f"bytes {start}-{end}/{file_size}",
                "Content-Length": str(length),
                "Cache-Control": "private, max-age=3600",
            },
        )
    return StreamingResponse(
        _iter_file_range(file_path, 0, file_size),
        status_code=200,
        media_type=mime_type,
        headers={
            "Accept-Ranges": "bytes",
            "Content-Length": str(file_size),
            "Cache-Control": "private, max-age=3600",
        },
    )


@app.get("/v1/media/tracks/{track_id}/cover")
async def get_media_track_cover(
    request: Request,
    track_id: str = Path(min_length=4, max_length=64),
):
    public_ip_limiter.check(client_ip(request))
    file_path, mime_type = await resolve_cover_file(request.app.state.pool, track_id)
    return FileResponse(
        file_path,
        media_type=mime_type,
        headers={"Cache-Control": "public, max-age=31536000, immutable"},
    )


@app.get("/v1/media/playlists/{playlist_key}/tracks", response_model=PlaylistUploadedTracksResponse)
async def get_playlist_media_tracks(
    request: Request,
    playlist_key: str = Path(min_length=4, max_length=96),
    uid: int = Depends(require_uid),
) -> PlaylistUploadedTracksResponse:
    read_uid_limiter.check(str(uid))
    return await list_playlist_uploaded_tracks(request.app.state.pool, playlist_key)


@app.post("/v1/media/playlists/{playlist_key}/tracks", response_model=PlaylistUploadedTracksResponse)
async def post_playlist_media_track(
    request: Request,
    body: PlaylistUploadedTrackAttachRequest,
    playlist_key: str = Path(min_length=4, max_length=96),
    uid: int = Depends(require_uid),
) -> PlaylistUploadedTracksResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    return await attach_uploaded_track_to_playlist(
        request.app.state.pool,
        uid,
        playlist_key,
        body.track_id,
        body.position,
    )


@app.delete("/v1/media/playlists/{playlist_key}/tracks/{track_id}", response_model=PlaylistUploadedTracksResponse)
async def delete_playlist_media_track(
    request: Request,
    playlist_key: str = Path(min_length=4, max_length=96),
    track_id: str = Path(min_length=4, max_length=64),
    uid: int = Depends(require_uid),
) -> PlaylistUploadedTracksResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    return await detach_uploaded_track_from_playlist(request.app.state.pool, uid, playlist_key, track_id)


@app.put("/v1/media/playlists/{playlist_key}/tracks/order", response_model=PlaylistUploadedTracksResponse)
async def put_playlist_media_tracks_order(
    request: Request,
    body: PlaylistUploadedTracksReorderRequest,
    playlist_key: str = Path(min_length=4, max_length=96),
    uid: int = Depends(require_uid),
) -> PlaylistUploadedTracksResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    return await reorder_playlist_uploaded_tracks(request.app.state.pool, uid, playlist_key, body.items)


@app.put("/v1/lyrics/me/{track_id}", response_model=SharedLyricsResponse)
async def put_my_track_lyrics(
    request: Request,
    body: UserLyricsUpsertRequest,
    track_id: str = Path(pattern=r"^[A-Za-z0-9:_-]{1,64}$"),
    uid: int = Depends(require_uid),
) -> SharedLyricsResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    saved = await save_user_track_lyrics(request.app.state.pool, uid, track_id, body)
    await _get_sync_hub(request.app).notify_uids(
        [uid],
        {"type": "lyrics_updated", "track_id": track_id},
    )
    return saved


@app.delete("/v1/lyrics/me/{track_id}")
async def delete_my_track_lyrics(
    request: Request,
    track_id: str = Path(pattern=r"^[A-Za-z0-9:_-]{1,64}$"),
    uid: int = Depends(require_uid),
) -> dict[str, str]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    await delete_user_track_lyrics(request.app.state.pool, uid, track_id)
    await _get_sync_hub(request.app).notify_uids(
        [uid],
        {"type": "lyrics_updated", "track_id": track_id},
    )
    return {"status": "deleted"}


@app.post("/v1/lyrics/custom/{entry_id}/vote")
async def post_vote_custom_lyrics(
    request: Request,
    body: CustomLyricsVoteRequest,
    entry_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, int]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    return await vote_custom_lyrics(request.app.state.pool, uid, entry_id, body.vote)


@app.get("/v1/lyrics/{track_id}/custom", response_model=CustomLyricsListResponse)
async def get_custom_lyrics_list(
    request: Request,
    track_id: str = Path(pattern=r"^[A-Za-z0-9:_-]{1,64}$"),
    uid: int = Depends(require_uid),
) -> CustomLyricsListResponse:
    read_uid_limiter.check(str(uid))
    return await list_custom_lyrics(request.app.state.pool, uid, track_id)


@app.post("/v1/lyrics/{track_id}/custom", response_model=CustomLyricsEntryOut)
async def post_publish_custom_lyrics(
    request: Request,
    body: CustomLyricsPublishRequest,
    track_id: str = Path(pattern=r"^[A-Za-z0-9:_-]{1,64}$"),
    uid: int = Depends(require_uid),
) -> CustomLyricsEntryOut:
    write_ip_limiter.check(client_ip(request))
    lyrics_publish_limiter.check(str(uid))
    return await publish_custom_lyrics(request.app.state.pool, uid, track_id, body)


@app.delete("/v1/lyrics/{track_id}/custom/{entry_id}")
async def delete_custom_lyrics_entry(
    request: Request,
    track_id: str = Path(pattern=r"^[A-Za-z0-9:_-]{1,64}$"),
    entry_id: int = Path(ge=1),
    uid: int = Depends(require_uid),
) -> dict[str, str]:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    await delete_custom_lyrics(request.app.state.pool, uid, track_id, entry_id)
    return {"status": "deleted"}


@app.get("/v1/lyrics/{track_id}", response_model=SharedLyricsResponse)
async def get_shared_lyrics(
    request: Request,
    track_id: str = Path(pattern=r"^[A-Za-z0-9:_-]{1,64}$"),
    uid: int = Depends(require_uid),
) -> SharedLyricsResponse:
    read_uid_limiter.check(str(uid))
    return await get_effective_track_lyrics(request.app.state.pool, uid, track_id)


@app.put("/v1/lyrics/{track_id}", response_model=SharedLyricsResponse)
async def put_shared_lyrics(
    request: Request,
    body: SharedLyricsUpsertRequest,
    track_id: str = Path(pattern=r"^[A-Za-z0-9:_-]{1,64}$"),
    uid: int = Depends(require_uid),
) -> SharedLyricsResponse:
    write_ip_limiter.check(client_ip(request))
    write_uid_limiter.check(str(uid))
    if track_id.startswith("local_"):
        raise HTTPException(status_code=400, detail="Local tracks cannot be uploaded to shared lyrics cache")
    clean_lines = sanitize_lyrics_lines(body.lines) if body.is_synced else []
    clean_text = "" if body.is_synced else sanitize_lyrics_text(body.full_text).strip()[:32_000]
    if (body.is_synced and not clean_lines) or (not body.is_synced and not clean_text):
        raise HTTPException(status_code=422, detail="Lyrics payload is empty")
    sanitized = body.model_copy(update={"lines": clean_lines, "full_text": clean_text})
    stored, _ = await upsert_shared_track_lyrics(request.app.state.pool, track_id, sanitized, uid)
    return stored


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
    hub = _get_sync_hub(request.app)
    await hub.notify_uids(
        [uid],
        {
            "type": "friend_event",
            "event": "chat_read",
            "chat_id": chat_id,
            "message_id": body.last_read_message_id,
        },
    )
    _schedule_fcm(
        request.app.state.pool,
        [uid],
        title="",
        body="",
        channel_id="platter_chat",
        data={
            "kind": "chat_read",
            "chat_id": str(chat_id),
            "message_id": str(body.last_read_message_id),
        },
    )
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
