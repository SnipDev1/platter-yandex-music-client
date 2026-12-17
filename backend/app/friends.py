from __future__ import annotations

from collections import defaultdict
import html
import json
import math
import secrets
import time
from typing import Any

import asyncpg
from fastapi import HTTPException

from app.db import _acquire_conn, invalidate_summary_cache, load_user_summary
from app.models import (
    ArtistStatsOut,
    CommonTrackOut,
    FRIEND_CODE_RE,
    FriendDetailProfileResponse,
    FriendInboxItemOut,
    FriendInboxResponse,
    FriendNowPlayingOut,
    FriendPlaylistOut,
    FriendPrivacyModel,
    FriendProfileUpdateRequest,
    FriendReactRequest,
    FriendRequestOut,
    FriendRoomInviteRequest,
    FriendSearchResultOut,
    FriendSelfProfileResponse,
    FriendShareTrackRequest,
    FriendsOverviewResponse,
    FriendSummaryOut,
    FriendTopTrackOut,
    HANDLE_RE,
    PlaybackTrackIn,
    TrackCommentCreateRequest,
    TrackCommentOut,
    TrackCommentsResponse,
    UserPublicProfileResponse,
)
from app.playback_sync import UserPlaybackSyncHub
from app.rooms import CODE_ALPHABET, RoomManager, clean_nickname, public_base_url

MAX_FRIENDS_AND_REQUESTS = 200
MAX_INBOX_ITEMS = 100
NOW_PLAYING_DB_STALE_MS = 15 * 60 * 1000


def _now_ms() -> int:
    return int(time.time() * 1000)


def _pair_key(u1: int, u2: int) -> tuple[int, int]:
    return (u1, u2) if u1 < u2 else (u2, u1)


def _parse_privacy(raw: Any) -> FriendPrivacyModel:
    if isinstance(raw, FriendPrivacyModel):
        return raw
    if isinstance(raw, str):
        try:
            raw = json.loads(raw)
        except ValueError:
            raw = {}
    if not isinstance(raw, dict):
        return FriendPrivacyModel()
    try:
        return FriendPrivacyModel.model_validate(raw)
    except Exception:
        return FriendPrivacyModel()


def _parse_playlists(raw: Any) -> list[FriendPlaylistOut]:
    if isinstance(raw, str):
        try:
            raw = json.loads(raw)
        except ValueError:
            raw = []
    if not isinstance(raw, list):
        return []
    out: list[FriendPlaylistOut] = []
    for item in raw:
        if not isinstance(item, dict):
            continue
        try:
            out.append(FriendPlaylistOut.model_validate(item))
        except Exception:
            continue
    return out


def filter_friend_playlists(
    playlists: list[FriendPlaylistOut],
    privacy: FriendPrivacyModel,
) -> list[FriendPlaylistOut]:
    if not privacy.show_playlists:
        return []
    hidden = set(privacy.hidden_playlist_kinds)
    return [pl for pl in playlists if pl.kind not in hidden]


def build_friend_wave_seeds(
    friend_uid: int,
    privacy: FriendPrivacyModel,
    top_artists: list[ArtistStatsOut],
    top_track_ids: list[str],
    playlists: list[FriendPlaylistOut],
) -> list[str]:
    if not privacy.allow_wave:
        return []
    hidden = set(privacy.hidden_playlist_kinds)
    seeds: list[str] = []
    seen: set[str] = set()

    def add(seed: str) -> None:
        if seed and seed not in seen and len(seeds) < 9:
            seen.add(seed)
            seeds.append(seed)

    has_likes_playlist = any(pl.is_likes or pl.kind == 3 for pl in playlists)
    if (has_likes_playlist or 3 not in hidden) and 3 not in hidden:
        add(f"playlist:{friend_uid}_3")

    for artist in top_artists[:4]:
        if artist.artist_id > 0:
            add(f"artist:{artist.artist_id}")

    for tid in top_track_ids[:4]:
        if tid and not tid.startswith("local_"):
            add(f"track:{tid}")

    if not seeds:
        add(f"playlist:{friend_uid}_3")
    return seeds


def compute_taste_compatibility(
    my_artists: list[ArtistStatsOut],
    friend_artists: list[ArtistStatsOut],
    my_track_ids: set[str],
    friend_track_ids: set[str],
) -> tuple[int, list[ArtistStatsOut], int]:
    my_vec = {a.artist_id: max(0.0, float(a.weighted_streams)) for a in my_artists if a.artist_id > 0}
    fr_vec = {a.artist_id: max(0.0, float(a.weighted_streams)) for a in friend_artists if a.artist_id > 0}
    common_tracks = len(my_track_ids & friend_track_ids)

    common_ids = [aid for aid in fr_vec if aid in my_vec]
    common_artists = [a for a in friend_artists if a.artist_id in my_vec]
    common_artists.sort(key=lambda a: min(my_vec.get(a.artist_id, 0.0), float(a.weighted_streams)), reverse=True)

    dot = sum(my_vec[aid] * fr_vec[aid] for aid in common_ids)
    norm_a = math.sqrt(sum(v * v for v in my_vec.values()))
    norm_b = math.sqrt(sum(v * v for v in fr_vec.values()))
    if norm_a <= 1e-6 or norm_b <= 1e-6:
        artist_score = 0.0
    else:
        cosine = max(0.0, min(1.0, dot / (norm_a * norm_b)))
        artist_score = (cosine ** 0.72) * 84.0
    track_bonus = min(16.0, common_tracks * 2.5)
    total = int(round(max(0.0, min(100.0, artist_score + track_bonus))))
    return total, common_artists[:6], common_tracks


def _display_name_from_row(row: dict[str, Any] | asyncpg.Record) -> str:
    dn = str(row.get("display_name") or "").strip()
    if dn:
        return dn
    login = str(row.get("login") or "").strip()
    if login:
        return login
    uid = int(row["uid"])
    return clean_nickname(None, uid)


def _resolve_now_playing(
    uid: int,
    privacy: FriendPrivacyModel,
    hub: UserPlaybackSyncHub,
    db_playback_row: asyncpg.Record | None,
    now_ms: int,
) -> FriendNowPlayingOut | None:
    if not privacy.show_now_playing:
        return None
    live = hub.get_latest_playback(uid)
    if live is not None and live.queue:
        idx = max(0, min(live.current_index, len(live.queue) - 1))
        tr = live.queue[idx]
        tid = str(tr.get("id") or "").strip()
        if tid:
            return FriendNowPlayingOut(
                track_id=tid,
                album_id=tr.get("album_id"),
                title=str(tr.get("title") or "Track"),
                artists=str(tr.get("artists") or ""),
                cover_uri=tr.get("cover_uri"),
                paused=bool(live.paused),
                updated_at_ms=int(live.published_server_ms),
            )
    if db_playback_row is not None:
        updated_ms = int(db_playback_row["updated_at_ms"] or 0)
        if now_ms - updated_ms <= NOW_PLAYING_DB_STALE_MS:
            try:
                parsed = json.loads(db_playback_row["state_text"] or "{}")
                q = parsed.get("queue") or []
                idx = max(0, min(int(db_playback_row["current_index"] or 0), len(q) - 1)) if q else -1
                if 0 <= idx < len(q):
                    tr = q[idx]
                    tid = str(tr.get("id") or "").strip()
                    if tid:
                        return FriendNowPlayingOut(
                            track_id=tid,
                            album_id=tr.get("album_id"),
                            title=str(tr.get("title") or "Track"),
                            artists=str(tr.get("artists") or ""),
                            cover_uri=tr.get("cover_uri"),
                            paused=True,
                            updated_at_ms=updated_ms,
                        )
            except Exception:
                pass
    return None


async def _generate_unique_friend_code(conn: asyncpg.Connection) -> str:
    for _ in range(24):
        code = "".join(secrets.choice(CODE_ALPHABET) for _ in range(8))
        exists = await conn.fetchval("SELECT 1 FROM users WHERE friend_code = $1", code)
        if not exists:
            return code
    raise RuntimeError("unable to allocate unique friend code")


async def ensure_user_profile_row(conn: asyncpg.Connection, uid: int) -> asyncpg.Record:
    now_ms = _now_ms()
    await conn.execute(
        """
        INSERT INTO users (uid, login, created_at_ms, last_seen_at_ms)
        VALUES ($1, '', $2, $2)
        ON CONFLICT (uid) DO NOTHING
        """,
        uid,
        now_ms,
    )
    row = await conn.fetchrow(
        """
        SELECT uid, login, display_name, handle, friend_code, avatar_url,
               privacy_json::text AS privacy_text, playlists_json::text AS playlists_text,
               last_seen_at_ms
        FROM users WHERE uid = $1
        """,
        uid,
    )
    assert row is not None
    if not row["friend_code"]:
        code = await _generate_unique_friend_code(conn)
        default_name = (row["display_name"] or row["login"] or "").strip()
        row = await conn.fetchrow(
            """
            UPDATE users
            SET friend_code = COALESCE(NULLIF(friend_code, ''), $2),
                display_name = CASE WHEN display_name = '' THEN $3 ELSE display_name END
            WHERE uid = $1
            RETURNING uid, login, display_name, handle, friend_code, avatar_url,
                      privacy_json::text AS privacy_text, playlists_json::text AS playlists_text,
                      last_seen_at_ms
            """,
            uid,
            code,
            default_name,
        )
        assert row is not None
    return row


def _to_self_profile(row: asyncpg.Record) -> FriendSelfProfileResponse:
    privacy = _parse_privacy(row["privacy_text"])
    playlists = _parse_playlists(row["playlists_text"])
    code = str(row["friend_code"] or "")
    base = public_base_url()
    return FriendSelfProfileResponse(
        uid=int(row["uid"]),
        display_name=_display_name_from_row(row),
        handle=(row["handle"] or None),
        friend_code=code,
        share_url=f"{base}/f/{code}" if code else base,
        deep_link=f"platter://friend/{code}" if code else "platter://open",
        avatar_url=(row["avatar_url"] or None),
        privacy=privacy,
        playlists_count=len(playlists),
        hidden_playlist_kinds=list(privacy.hidden_playlist_kinds),
    )


async def get_self_profile(pool: asyncpg.Pool, uid: int) -> FriendSelfProfileResponse:
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            row = await ensure_user_profile_row(conn, uid)
    return _to_self_profile(row)


async def update_self_profile(
    pool: asyncpg.Pool,
    uid: int,
    body: FriendProfileUpdateRequest,
) -> FriendSelfProfileResponse:
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            cur = await ensure_user_profile_row(conn, uid)
            next_name = body.display_name if body.display_name is not None else cur["display_name"]
            if body.handle is None:
                next_handle = cur["handle"]
            elif body.handle == "":
                next_handle = None
            else:
                next_handle = body.handle
            next_avatar = body.avatar_url if body.avatar_url is not None else cur["avatar_url"]
            next_privacy = (
                json.dumps(body.privacy.model_dump(mode="json"), ensure_ascii=False)
                if body.privacy is not None
                else cur["privacy_text"]
            )
            next_playlists = (
                json.dumps([p.model_dump(mode="json") for p in body.playlists], ensure_ascii=False)
                if body.playlists is not None
                else cur["playlists_text"]
            )
            try:
                updated = await conn.fetchrow(
                    """
                    UPDATE users
                    SET display_name = $2,
                        handle = $3,
                        avatar_url = $4,
                        privacy_json = $5::jsonb,
                        playlists_json = $6::jsonb,
                        last_seen_at_ms = $7
                    WHERE uid = $1
                    RETURNING uid, login, display_name, handle, friend_code, avatar_url,
                              privacy_json::text AS privacy_text, playlists_json::text AS playlists_text,
                              last_seen_at_ms
                    """,
                    uid,
                    next_name or "",
                    next_handle,
                    next_avatar,
                    next_privacy or "{}",
                    next_playlists or "[]",
                    _now_ms(),
                )
            except Exception as exc:
                if type(exc).__name__ == "UniqueViolationError" or getattr(exc, "sqlstate", None) == "23505":
                    raise HTTPException(status_code=409, detail="handle_taken") from exc
                raise
    assert updated is not None
    return _to_self_profile(updated)


async def get_accepted_friend_uids(pool: asyncpg.Pool, uid: int) -> list[int]:
    async with _acquire_conn(pool) as conn:
        rows = await conn.fetch(
            """
            SELECT CASE WHEN uid_a = $1 THEN uid_b ELSE uid_a END AS friend_uid
            FROM friendships
            WHERE (uid_a = $1 OR uid_b = $1) AND status = 'accepted'
            """,
            uid,
        )
    return [int(r["friend_uid"]) for r in rows]


async def are_friends(pool: asyncpg.Pool, uid1: int, uid2: int) -> bool:
    if uid1 == uid2:
        return False
    a, b = _pair_key(uid1, uid2)
    async with _acquire_conn(pool) as conn:
        status = await conn.fetchval(
            "SELECT status FROM friendships WHERE uid_a = $1 AND uid_b = $2",
            a,
            b,
        )
    return status == "accepted"


async def search_users(
    pool: asyncpg.Pool,
    uid: int,
    raw_query: str,
) -> list[FriendSearchResultOut]:
    q = raw_query.strip()
    if not q:
        return []
    handle_q = q[1:].strip() if q.startswith("@") else q
    code_q = q.upper()
    async with _acquire_conn(pool) as conn:
        rows: list[asyncpg.Record] = []
        if FRIEND_CODE_RE.match(code_q):
            code_row = await conn.fetchrow(
                """
                SELECT uid, login, display_name, handle, avatar_url
                FROM users
                WHERE friend_code = $1 AND uid <> $2
                """,
                code_q,
                uid,
            )
            if code_row is not None:
                rows.append(code_row)
        if len(handle_q) >= 2 and HANDLE_RE.match(handle_q.ljust(3, "a")):
            escaped_q = handle_q.lower().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            like_pattern = escaped_q + "%"
            handle_rows = await conn.fetch(
                """
                SELECT uid, login, display_name, handle, avatar_url
                FROM users
                WHERE uid <> $1
                  AND handle IS NOT NULL
                  AND LOWER(handle) LIKE $2 ESCAPE '\\'
                  AND COALESCE((privacy_json->>'searchable_by_handle')::boolean, TRUE) = TRUE
                ORDER BY (LOWER(handle) = $3) DESC, LOWER(handle) ASC
                LIMIT 15
                """,
                uid,
                like_pattern,
                handle_q.lower(),
            )
            seen_uids = {int(r["uid"]) for r in rows}
            for r in handle_rows:
                if int(r["uid"]) not in seen_uids:
                    rows.append(r)

        if not rows:
            return []

        other_uids = [int(r["uid"]) for r in rows]
        rel_rows = await conn.fetch(
            """
            SELECT uid_a, uid_b, status, requester_uid
            FROM friendships
            WHERE (uid_a = $1 AND uid_b = ANY($2::bigint[]))
               OR (uid_b = $1 AND uid_a = ANY($2::bigint[]))
            """,
            uid,
            other_uids,
        )
    rel_map: dict[int, str] = {}
    for rr in rel_rows:
        other = int(rr["uid_b"] if rr["uid_a"] == uid else rr["uid_a"])
        if rr["status"] == "accepted":
            rel_map[other] = "friend"
        elif rr["status"] == "pending":
            rel_map[other] = "outgoing" if int(rr["requester_uid"]) == uid else "incoming"

    return [
        FriendSearchResultOut(
            uid=int(r["uid"]),
            display_name=_display_name_from_row(r),
            handle=r["handle"] or None,
            avatar_url=r["avatar_url"] or None,
            relation=rel_map.get(int(r["uid"]), "none"),  # type: ignore[arg-type]
        )
        for r in rows
    ]


async def send_friend_request(
    pool: asyncpg.Pool,
    uid: int,
    target_uid: int | None,
    raw_query: str | None,
) -> tuple[int, str]:
    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await ensure_user_profile_row(conn, uid)
            resolved_target = target_uid
            if resolved_target is None and raw_query:
                q = raw_query.strip()
                clean_handle = (q[1:].strip() if q.startswith("@") else q).lower()
                code_q = q.upper()
                row = await conn.fetchrow(
                    """
                    SELECT uid FROM users
                    WHERE uid <> $1
                      AND (
                          friend_code = $2
                          OR (
                              LOWER(handle) = $3
                              AND COALESCE((privacy_json->>'searchable_by_handle')::boolean, TRUE) = TRUE
                          )
                      )
                    LIMIT 1
                    """,
                    uid,
                    code_q,
                    clean_handle,
                )
                if row is not None:
                    resolved_target = int(row["uid"])
            if resolved_target is None:
                raise HTTPException(status_code=404, detail="user_not_found")
            if resolved_target == uid:
                raise HTTPException(status_code=400, detail="cannot_add_self")

            exists_target = await conn.fetchval("SELECT 1 FROM users WHERE uid = $1", resolved_target)
            if not exists_target:
                raise HTTPException(status_code=404, detail="user_not_found")

            cnt = await conn.fetchval(
                "SELECT COUNT(*) FROM friendships WHERE uid_a = $1 OR uid_b = $1",
                uid,
            )
            if int(cnt or 0) >= MAX_FRIENDS_AND_REQUESTS:
                raise HTTPException(status_code=400, detail="friend_limit_reached")

            a, b = _pair_key(uid, resolved_target)
            existing = await conn.fetchrow(
                "SELECT status, requester_uid FROM friendships WHERE uid_a = $1 AND uid_b = $2",
                a,
                b,
            )
            if existing is not None:
                if existing["status"] == "accepted":
                    return resolved_target, "accepted"
                if existing["status"] == "pending":
                    if int(existing["requester_uid"]) != uid:
                        await conn.execute(
                            "UPDATE friendships SET status = 'accepted', updated_at_ms = $3 WHERE uid_a = $1 AND uid_b = $2",
                            a,
                            b,
                            now_ms,
                        )
                        return resolved_target, "accepted"
                    return resolved_target, "pending"

            await conn.execute(
                """
                INSERT INTO friendships (uid_a, uid_b, status, requester_uid, created_at_ms, updated_at_ms)
                VALUES ($1, $2, 'pending', $3, $4, $4)
                ON CONFLICT (uid_a, uid_b) DO UPDATE SET
                    status = 'pending',
                    requester_uid = EXCLUDED.requester_uid,
                    updated_at_ms = EXCLUDED.updated_at_ms
                """,
                a,
                b,
                uid,
                now_ms,
            )
            return resolved_target, "pending"


async def accept_friend_request(pool: asyncpg.Pool, uid: int, requester_uid: int) -> None:
    a, b = _pair_key(uid, requester_uid)
    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            """
            UPDATE friendships
            SET status = 'accepted', updated_at_ms = $4
            WHERE uid_a = $1 AND uid_b = $2 AND status = 'pending' AND requester_uid = $3
            RETURNING status
            """,
            a,
            b,
            requester_uid,
            now_ms,
        )
    if row is None:
        raise HTTPException(status_code=404, detail="request_not_found")


async def decline_or_cancel_request(pool: asyncpg.Pool, uid: int, other_uid: int) -> None:
    a, b = _pair_key(uid, other_uid)
    async with _acquire_conn(pool) as conn:
        await conn.execute(
            "DELETE FROM friendships WHERE uid_a = $1 AND uid_b = $2 AND status = 'pending'",
            a,
            b,
        )


async def remove_friend(pool: asyncpg.Pool, uid: int, friend_uid: int) -> None:
    a, b = _pair_key(uid, friend_uid)
    async with _acquire_conn(pool) as conn:
        await conn.execute(
            "DELETE FROM friendships WHERE uid_a = $1 AND uid_b = $2",
            a,
            b,
        )


async def list_friends_overview(
    pool: asyncpg.Pool,
    uid: int,
    hub: UserPlaybackSyncHub,
    rooms: RoomManager,
) -> FriendsOverviewResponse:
    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            me_row = await ensure_user_profile_row(conn, uid)
        rel_rows = await conn.fetch(
            """
            SELECT f.uid_a, f.uid_b, f.status, f.requester_uid, f.created_at_ms,
                   u.uid, u.login, u.display_name, u.handle, u.avatar_url,
                   u.privacy_json::text AS privacy_text, u.last_seen_at_ms
            FROM friendships f
            JOIN users u ON u.uid = CASE WHEN f.uid_a = $1 THEN f.uid_b ELSE f.uid_a END
            WHERE f.uid_a = $1 OR f.uid_b = $1
            ORDER BY f.updated_at_ms DESC
            """,
            uid,
        )
        accepted_uids = [int(r["uid"]) for r in rel_rows if r["status"] == "accepted"]
        pb_map: dict[int, asyncpg.Record] = {}
        if accepted_uids:
            pb_rows = await conn.fetch(
                """
                SELECT uid, updated_at_ms, current_index, state_json::text AS state_text
                FROM playback_states
                WHERE uid = ANY($1::bigint[])
                """,
                accepted_uids,
            )
            pb_map = {int(r["uid"]): r for r in pb_rows}
        unread_count = await conn.fetchval(
            "SELECT COUNT(*) FROM friend_inbox_items WHERE to_uid = $1 AND read_at_ms IS NULL",
            uid,
        )

    friends: list[FriendSummaryOut] = []
    incoming: list[FriendRequestOut] = []
    outgoing: list[FriendRequestOut] = []

    for r in rel_rows:
        other_uid = int(r["uid"])
        dn = _display_name_from_row(r)
        handle = r["handle"] or None
        av = r["avatar_url"] or None
        if r["status"] == "accepted":
            privacy = _parse_privacy(r["privacy_text"])
            is_online = hub.is_uid_online(other_uid)
            now_playing = _resolve_now_playing(other_uid, privacy, hub, pb_map.get(other_uid), now_ms)
            room_code = rooms.find_room_for_uid(other_uid) if privacy.allow_room_invites else None
            friends.append(
                FriendSummaryOut(
                    uid=other_uid,
                    display_name=dn,
                    handle=handle,
                    avatar_url=av,
                    is_online=is_online,
                    last_seen_at_ms=int(r["last_seen_at_ms"] or 0),
                    now_playing=now_playing,
                    active_room_code=room_code,
                    allow_room_invites=privacy.allow_room_invites,
                    allow_wave=privacy.allow_wave,
                    show_stats=privacy.show_stats,
                    show_playlists=privacy.show_playlists,
                )
            )
        elif r["status"] == "pending":
            is_out = int(r["requester_uid"]) == uid
            req_out = FriendRequestOut(
                uid=other_uid,
                display_name=dn,
                handle=handle,
                avatar_url=av,
                direction="outgoing" if is_out else "incoming",
                created_at_ms=int(r["created_at_ms"] or 0),
            )
            if is_out:
                outgoing.append(req_out)
            else:
                incoming.append(req_out)

    friends.sort(key=lambda f: (not f.is_online, f.now_playing is None, f.display_name.lower()))
    return FriendsOverviewResponse(
        me=_to_self_profile(me_row),
        friends=friends,
        incoming=incoming,
        outgoing=outgoing,
        unread_inbox_count=int(unread_count or 0),
    )


async def build_friend_detail_profile(
    pool: asyncpg.Pool,
    uid: int,
    friend_uid: int,
    tz_name: str | None,
    hub: UserPlaybackSyncHub,
    rooms: RoomManager,
) -> FriendDetailProfileResponse:
    if not await are_friends(pool, uid, friend_uid):
        raise HTTPException(status_code=403, detail="not_friends")

    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        user_row = await conn.fetchrow(
            """
            SELECT uid, login, display_name, handle, avatar_url,
                   privacy_json::text AS privacy_text, playlists_json::text AS playlists_text,
                   last_seen_at_ms
            FROM users WHERE uid = $1
            """,
            friend_uid,
        )
        if user_row is None:
            raise HTTPException(status_code=404, detail="user_not_found")
        my_playlists_row = await conn.fetchrow(
            "SELECT uid, playlists_json::text AS playlists_text FROM users WHERE uid = $1",
            uid,
        )
        pb_row = await conn.fetchrow(
            """
            SELECT uid, updated_at_ms, current_index, state_json::text AS state_text
            FROM playback_states WHERE uid = $1
            """,
            friend_uid,
        )

    privacy = _parse_privacy(user_row["privacy_text"])
    playlists = _parse_playlists(user_row["playlists_text"])
    my_playlists = _parse_playlists(my_playlists_row["playlists_text"] if my_playlists_row else "[]")
    is_online = hub.is_uid_online(friend_uid)
    now_playing = _resolve_now_playing(friend_uid, privacy, hub, pb_row, now_ms)
    room_code = rooms.find_room_for_uid(friend_uid) if privacy.allow_room_invites else None

    taste_match: int | None = None
    common_artists: list[ArtistStatsOut] = []
    common_tracks_count = 0
    total_plays = 0
    streak_days = 0
    top_artists: list[ArtistStatsOut] = []
    top_tracks: list[FriendTopTrackOut] = []
    top_albums: list[AlbumStatsOut] = []
    common_tracks_out: list[CommonTrackOut] = []
    wave_seeds: list[str] = []

    if privacy.show_stats or privacy.allow_wave:
        friend_summary = await load_user_summary(pool, friend_uid, tz_name=tz_name)
    else:
        friend_summary = None

    # Lookup track metadata from friend's latest playback state if available
    queue_meta: dict[str, dict[str, Any]] = {}
    live_pb = hub.get_latest_playback(friend_uid)
    if live_pb and live_pb.queue:
        for t in live_pb.queue:
            if isinstance(t, dict) and t.get("id"):
                queue_meta[str(t["id"])] = t
    elif pb_row is not None:
        try:
            parsed = json.loads(pb_row["state_text"] or "{}")
            for t in parsed.get("queue") or []:
                if isinstance(t, dict) and t.get("id"):
                    queue_meta[str(t["id"])] = t
        except Exception:
            pass

    my_summary = None
    if friend_summary is not None:
        sorted_track_stats = sorted(
            friend_summary.track_stats.items(),
            key=lambda kv: (kv[1].all_time_count, kv[1].last_played_at_ms),
            reverse=True,
        )
        if privacy.show_stats:
            my_summary = await load_user_summary(pool, uid, tz_name=tz_name)
            taste_match, common_artists, common_tracks_count = compute_taste_compatibility(
                my_artists=my_summary.top_artists,
                friend_artists=friend_summary.top_artists,
                my_track_ids=set(my_summary.track_stats.keys()),
                friend_track_ids=set(friend_summary.track_stats.keys()),
            )
            top_artists = friend_summary.top_artists[:25]
            total_plays = sum(ts.all_time_count for ts in friend_summary.track_stats.values())
            all_period = friend_summary.period_analytics.get("ALL_TIME") or friend_summary.period_analytics.get("MONTH")
            if all_period is not None:
                streak_days = all_period.current_streak_days
                top_albums = list(all_period.top_albums[:50])
            for tid, ts in sorted_track_stats[:50]:
                meta = queue_meta.get(tid) or {}
                top_tracks.append(
                    FriendTopTrackOut(
                        track_id=tid,
                        album_id=meta.get("album_id"),
                        title=str(meta.get("title") or ""),
                        artists=str(meta.get("artists") or ""),
                        cover_uri=meta.get("cover_uri"),
                        plays=ts.all_time_count,
                    )
                )
        if privacy.allow_wave:
            wave_seeds = build_friend_wave_seeds(
                friend_uid=friend_uid,
                privacy=privacy,
                top_artists=friend_summary.top_artists,
                top_track_ids=[tid for tid, _ in sorted_track_stats],
                playlists=playlists,
            )

    visible_playlists = filter_friend_playlists(playlists, privacy)

    # Compute common tracks: mutually liked tracks first, then commonly listened tracks up to 25.
    seen_common_ids: set[str] = set()
    my_likes_pl = next((pl for pl in my_playlists if pl.is_likes or pl.kind == 3), None)
    friend_likes_pl = next((pl for pl in visible_playlists if pl.is_likes or pl.kind == 3), None)
    if my_likes_pl is not None and friend_likes_pl is not None and my_likes_pl.track_ids and friend_likes_pl.track_ids:
        friend_liked_set = set(friend_likes_pl.track_ids)
        for tid in my_likes_pl.track_ids:
            if tid in friend_liked_set and tid not in seen_common_ids:
                seen_common_ids.add(tid)
                my_p = my_summary.track_stats[tid].all_time_count if (my_summary and tid in my_summary.track_stats) else 0
                fr_p = friend_summary.track_stats[tid].all_time_count if (friend_summary and tid in friend_summary.track_stats) else 0
                common_tracks_out.append(CommonTrackOut(track_id=tid, reason="liked", my_plays=my_p, friend_plays=fr_p))
                if len(common_tracks_out) >= 25:
                    break

    if len(common_tracks_out) < 25 and privacy.show_stats and my_summary is not None and friend_summary is not None:
        shared_played = [
            (tid, my_summary.track_stats[tid].all_time_count, friend_summary.track_stats[tid].all_time_count)
            for tid in friend_summary.track_stats
            if tid in my_summary.track_stats and tid not in seen_common_ids
        ]
        shared_played.sort(key=lambda item: (min(item[1], item[2]), item[1] + item[2]), reverse=True)
        for tid, my_p, fr_p in shared_played[: 25 - len(common_tracks_out)]:
            seen_common_ids.add(tid)
            common_tracks_out.append(CommonTrackOut(track_id=tid, reason="listened", my_plays=my_p, friend_plays=fr_p))

    return FriendDetailProfileResponse(
        uid=friend_uid,
        display_name=_display_name_from_row(user_row),
        handle=user_row["handle"] or None,
        avatar_url=user_row["avatar_url"] or None,
        is_online=is_online,
        last_seen_at_ms=int(user_row["last_seen_at_ms"] or 0),
        now_playing=now_playing,
        active_room_code=room_code,
        can_see_stats=privacy.show_stats,
        can_see_playlists=privacy.show_playlists,
        can_play_wave=privacy.allow_wave,
        can_invite_room=privacy.allow_room_invites,
        taste_match_percent=taste_match,
        common_artists=common_artists,
        common_tracks_count=max(common_tracks_count, len(common_tracks_out)),
        total_plays=total_plays,
        current_streak_days=streak_days,
        top_artists=top_artists,
        top_tracks=top_tracks,
        top_albums=top_albums,
        common_tracks=common_tracks_out,
        playlists=visible_playlists,
        wave_seeds=wave_seeds,
    )


async def build_user_public_profile(
    pool: asyncpg.Pool,
    viewer_uid: int,
    target_uid: int,
    hub: UserPlaybackSyncHub,
) -> UserPublicProfileResponse:
    async with _acquire_conn(pool) as conn:
        user_row = await conn.fetchrow(
            """
            SELECT uid, login, display_name, handle, avatar_url, last_seen_at_ms
            FROM users WHERE uid = $1
            """,
            target_uid,
        )
        if user_row is None:
            raise HTTPException(status_code=404, detail="user_not_found")
        if viewer_uid == target_uid:
            status = "self"
        else:
            a, b = _pair_key(viewer_uid, target_uid)
            rel_row = await conn.fetchrow(
                "SELECT status, requester_uid FROM friendships WHERE uid_a = $1 AND uid_b = $2",
                a,
                b,
            )
            if rel_row is None:
                status = "none"
            elif rel_row["status"] == "accepted":
                status = "accepted"
            elif int(rel_row["requester_uid"] or 0) == viewer_uid:
                status = "outgoing"
            else:
                status = "incoming"
    return UserPublicProfileResponse(
        uid=target_uid,
        display_name=_display_name_from_row(user_row),
        handle=user_row["handle"] or None,
        avatar_url=user_row["avatar_url"] or None,
        is_online=hub.is_uid_online(target_uid),
        last_seen_at_ms=int(user_row["last_seen_at_ms"] or 0),
        friendship_status=status,
    )


async def create_friend_inbox_item(
    pool: asyncpg.Pool,
    from_uid: int,
    to_uid: int,
    kind: str,
    payload: dict[str, Any],
    *,
    require_room_invite_allowed: bool = False,
) -> int:
    if not await are_friends(pool, from_uid, to_uid):
        raise HTTPException(status_code=403, detail="not_friends")
    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            if require_room_invite_allowed:
                priv_text = await conn.fetchval(
                    "SELECT privacy_json::text FROM users WHERE uid = $1",
                    to_uid,
                )
                privacy = _parse_privacy(priv_text)
                if not privacy.allow_room_invites:
                    raise HTTPException(status_code=403, detail="room_invites_disabled")
            item_id = await conn.fetchval(
                """
                INSERT INTO friend_inbox_items (from_uid, to_uid, kind, payload_json, created_at_ms)
                VALUES ($1, $2, $3, $4::jsonb, $5)
                RETURNING id
                """,
                from_uid,
                to_uid,
                kind,
                json.dumps(payload, ensure_ascii=False),
                now_ms,
            )
            await conn.execute(
                """
                DELETE FROM friend_inbox_items
                WHERE to_uid = $1 AND id NOT IN (
                    SELECT id FROM friend_inbox_items
                    WHERE to_uid = $1
                    ORDER BY created_at_ms DESC, id DESC
                    LIMIT $2
                )
                """,
                to_uid,
                MAX_INBOX_ITEMS,
            )
    return int(item_id or 0)


async def list_friend_inbox(pool: asyncpg.Pool, uid: int) -> FriendInboxResponse:
    async with _acquire_conn(pool) as conn:
        rows = await conn.fetch(
            """
            SELECT i.id, i.kind, i.from_uid, i.payload_json::text AS payload_text,
                   i.created_at_ms, i.read_at_ms,
                   u.login, u.display_name, u.handle, u.avatar_url
            FROM friend_inbox_items i
            JOIN users u ON u.uid = i.from_uid
            WHERE i.to_uid = $1
            ORDER BY i.created_at_ms DESC, i.id DESC
            LIMIT $2
            """,
            uid,
            MAX_INBOX_ITEMS,
        )
    items: list[FriendInboxItemOut] = []
    unread = 0
    for r in rows:
        is_read = r["read_at_ms"] is not None
        if not is_read:
            unread += 1
        try:
            payload = json.loads(r["payload_text"] or "{}")
        except ValueError:
            payload = {}
        tr = None
        if isinstance(payload.get("track"), dict):
            try:
                tr = PlaybackTrackIn.model_validate(payload["track"])
            except Exception:
                tr = None
        items.append(
            FriendInboxItemOut(
                id=int(r["id"]),
                kind=r["kind"],
                from_uid=int(r["from_uid"]),
                from_display_name=_display_name_from_row({"uid": r["from_uid"], **dict(r)}),
                from_handle=r["handle"] or None,
                from_avatar_url=r["avatar_url"] or None,
                created_at_ms=int(r["created_at_ms"]),
                is_read=is_read,
                track=tr,
                track_id=payload.get("track_id") or (tr.id if tr else None),
                message=str(payload.get("message") or payload.get("comment_body") or ""),
                emoji=payload.get("emoji"),
                track_title=str(payload.get("track_title") or ""),
                room_code=payload.get("room_code"),
            )
        )
    return FriendInboxResponse(items=items, unread_count=unread)


async def mark_inbox_read(pool: asyncpg.Pool, uid: int) -> None:
    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        await conn.execute(
            "UPDATE friend_inbox_items SET read_at_ms = $2 WHERE to_uid = $1 AND read_at_ms IS NULL",
            uid,
            now_ms,
        )


async def list_track_comments(
    pool: asyncpg.Pool,
    uid: int,
    track_id: str,
) -> TrackCommentsResponse:
    clean_tid = track_id.strip()
    if not clean_tid:
        return TrackCommentsResponse(track_id="", comments=[])
    friend_uids = await get_accepted_friend_uids(pool, uid)
    visible_uids = sorted(set(friend_uids) | {int(uid)})
    async with _acquire_conn(pool) as conn:
        rows = await conn.fetch(
            """
            SELECT c.id, c.track_id, c.author_uid, c.body, c.created_at_ms,
                   u.login, u.display_name, u.handle, u.avatar_url
            FROM track_comments c
            JOIN users u ON u.uid = c.author_uid
            WHERE c.track_id = $1 AND c.author_uid = ANY($2::bigint[])
            ORDER BY c.created_at_ms DESC, c.id DESC
            LIMIT 100
            """,
            clean_tid,
            visible_uids,
        )
    comments = [
        TrackCommentOut(
            id=int(r["id"]),
            track_id=str(r["track_id"]),
            author_uid=int(r["author_uid"]),
            author_name=_display_name_from_row({"uid": r["author_uid"], **dict(r)}),
            author_handle=r["handle"] or None,
            author_avatar_url=r["avatar_url"] or None,
            body=str(r["body"]),
            created_at_ms=int(r["created_at_ms"]),
            can_delete=(int(r["author_uid"]) == uid),
        )
        for r in rows
    ]
    return TrackCommentsResponse(track_id=clean_tid, comments=comments)


async def create_track_comment(
    pool: asyncpg.Pool,
    uid: int,
    track_id: str,
    req: TrackCommentCreateRequest,
) -> tuple[TrackCommentOut, list[int]]:
    clean_tid = track_id.strip()
    clean_body = req.body.strip()
    if not clean_tid or not clean_body:
        raise HTTPException(status_code=400, detail="empty_comment")
    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            author_row = await ensure_user_profile_row(conn, uid)
            comment_id = await conn.fetchval(
                """
                INSERT INTO track_comments (track_id, author_uid, body, track_title, track_artists, cover_uri, created_at_ms)
                VALUES ($1, $2, $3, $4, $5, $6, $7)
                RETURNING id
                """,
                clean_tid,
                uid,
                clean_body,
                req.track_title[:200],
                req.track_artists[:200],
                req.cover_uri,
                now_ms,
            )
    friend_uids = await get_accepted_friend_uids(pool, uid)
    payload = {
        "track_id": clean_tid,
        "track_title": req.track_title[:200],
        "comment_body": clean_body[:240],
        "track": {
            "id": clean_tid,
            "title": req.track_title[:200] or clean_tid,
            "artists": req.track_artists[:200],
            "cover_uri": req.cover_uri,
        },
    }
    for f_uid in friend_uids:
        try:
            await create_friend_inbox_item(pool, uid, f_uid, "track_comment", payload)
        except Exception:
            continue
    out = TrackCommentOut(
        id=int(comment_id or 0),
        track_id=clean_tid,
        author_uid=int(uid),
        author_name=_display_name_from_row(author_row),
        author_handle=author_row["handle"] or None,
        author_avatar_url=author_row["avatar_url"] or None,
        body=clean_body,
        created_at_ms=now_ms,
        can_delete=True,
    )
    return out, friend_uids


async def delete_track_comment(
    pool: asyncpg.Pool,
    uid: int,
    track_id: str,
    comment_id: int,
) -> None:
    clean_tid = track_id.strip()
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT author_uid FROM track_comments WHERE id = $1 AND track_id = $2",
            comment_id,
            clean_tid,
        )
        if row is None:
            raise HTTPException(status_code=404, detail="comment_not_found")
        if int(row["author_uid"]) != uid:
            raise HTTPException(status_code=403, detail="forbidden")
        await conn.execute("DELETE FROM track_comments WHERE id = $1", comment_id)


async def lookup_friend_invite_by_code(pool: asyncpg.Pool, code: str) -> tuple[bool, str, str | None]:
    norm = code.strip().upper()
    if not FRIEND_CODE_RE.match(norm):
        return False, "", None
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT uid, login, display_name, handle FROM users WHERE friend_code = $1",
            norm,
        )
    if row is None:
        return False, "", None
    return True, _display_name_from_row(row), (row["handle"] or None)


def render_friend_landing_html(code: str, exists: bool, display_name: str, handle: str | None) -> str:
    safe_code = html.escape(code.strip().upper())
    deep_link = f"platter://friend/{safe_code}"
    if exists:
        safe_name = html.escape(display_name or "Listener")
        safe_handle = f"@{html.escape(handle)}" if handle else ""
        headline = safe_name
        sub = f"Приглашает в друзья в Platter{' • ' + safe_handle if safe_handle else ''}"
        cta = f'<a class="btn" href="{deep_link}">Добавить в Platter</a>'
    else:
        headline = f"Код {safe_code} не найден"
        sub = "Проверь ссылку приглашения или попроси друга прислать новый код."
        cta = '<a class="btn muted" href="platter://open">Открыть Platter</a>'

    return f"""<!doctype html>
<html lang="ru">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>Platter — {headline}</title>
  <style>
    :root {{ color-scheme: dark; }}
    body {{
      margin: 0; min-height: 100vh; display: flex; align-items: center; justify-content: center;
      background: radial-gradient(circle at top, #1b2845 0%, #0d1018 65%);
      color: #f3f6fc; font-family: system-ui, -apple-system, sans-serif; padding: 24px;
    }}
    .card {{
      width: 100%; max-width: 390px; padding: 28px 24px; border-radius: 28px;
      background: rgba(255,255,255,0.08); border: 1px solid rgba(255,255,255,0.16);
      backdrop-filter: blur(22px); text-align: center; box-shadow: 0 24px 60px rgba(0,0,0,0.45);
    }}
    .badge {{ display:inline-block; padding:6px 12px; border-radius:999px; font-size:12px;
      letter-spacing:0.08em; text-transform:uppercase; background:rgba(138,180,248,0.18); color:#aecbfa; }}
    h1 {{ margin: 14px 0 8px; font-size: 26px; font-weight: 700; }}
    p {{ margin: 0 0 20px; color: rgba(243,246,252,0.74); font-size: 15px; line-height: 1.45; }}
    .code {{ font-family: ui-monospace, monospace; font-size: 28px; font-weight: 800; letter-spacing: 0.18em;
      padding: 14px 16px; border-radius: 18px; background: rgba(0,0,0,0.28); margin-bottom: 20px; }}
    .btn {{ display:block; padding: 14px 18px; border-radius: 16px; background: #8ab4f8; color: #0b1424;
      font-weight: 700; font-size: 16px; text-decoration: none; }}
    .btn.muted {{ background: rgba(255,255,255,0.14); color: #f3f6fc; }}
  </style>
</head>
<body>
  <div class="card">
    <div class="badge">Platter Friends</div>
    <h1>{headline}</h1>
    <p>{sub}</p>
    <div class="code">{safe_code}</div>
    {cta}
  </div>
  <script>
    {"setTimeout(function(){ window.location.href = '" + deep_link + "'; }, 120);" if exists else ""}
  </script>
</body>
</html>"""
