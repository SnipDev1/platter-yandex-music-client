from __future__ import annotations

import json
import secrets
import time
from typing import Any

import asyncpg
from fastapi import HTTPException

from app.db import _acquire_conn
from app.friends import _display_name_from_row, _to_self_profile, are_friends, ensure_user_profile_row
from app.models import (
    ChatAttachmentModel,
    ChatImageUploadResponse,
    ChatMemberOut,
    ChatMessageOut,
    ChatMessagesPageResponse,
    ChatReactionOut,
    ChatReplyPreviewOut,
    ChatSummaryOut,
    FriendSelfProfileResponse,
)
from app.playback_sync import UserPlaybackSyncHub
from app.rooms import public_base_url

MAX_AVATAR_BYTES = 512 * 1024
MAX_CHAT_IMAGE_BYTES = 1_500_000


def _now_ms() -> int:
    return int(time.time() * 1000)


async def get_user_brief(pool: asyncpg.Pool, uid: int) -> tuple[str, str | None]:
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT uid, login, display_name, avatar_url FROM users WHERE uid = $1",
            uid,
        )
    if row is None:
        return str(uid), None
    return _display_name_from_row(row), (row.get("avatar_url") or None)


def detect_image_mime(data: bytes, max_bytes: int = MAX_AVATAR_BYTES) -> str | None:
    if len(data) < 12 or len(data) > max_bytes:
        return None
    if data[:3] == b"\xff\xd8\xff":
        return "image/jpeg"
    if data[:8] == b"\x89PNG\r\n\x1a\n":
        return "image/png"
    if data[:4] == b"RIFF" and data[8:12] == b"WEBP":
        return "image/webp"
    return None


async def save_user_avatar(
    pool: asyncpg.Pool,
    uid: int,
    data: bytes,
) -> FriendSelfProfileResponse:
    mime = detect_image_mime(data)
    if mime is None:
        if len(data) > MAX_AVATAR_BYTES:
            raise HTTPException(status_code=413, detail="avatar_too_large")
        raise HTTPException(status_code=400, detail="invalid_image_format")
    now_ms = _now_ms()
    avatar_url = f"{public_base_url()}/v1/avatars/{uid}?v={now_ms}"
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await ensure_user_profile_row(conn, uid)
            await conn.execute(
                """
                INSERT INTO user_avatars (uid, content_type, data, updated_at_ms)
                VALUES ($1, $2, $3, $4)
                ON CONFLICT (uid) DO UPDATE SET
                    content_type = EXCLUDED.content_type,
                    data = EXCLUDED.data,
                    updated_at_ms = EXCLUDED.updated_at_ms
                """,
                uid,
                mime,
                data,
                now_ms,
            )
            row = await conn.fetchrow(
                """
                UPDATE users
                SET avatar_url = $2, last_seen_at_ms = $3
                WHERE uid = $1
                RETURNING uid, login, display_name, handle, friend_code, avatar_url,
                          privacy_json::text AS privacy_text, playlists_json::text AS playlists_text,
                          last_seen_at_ms
                """,
                uid,
                avatar_url,
                now_ms,
            )
    assert row is not None
    return _to_self_profile(row)


async def delete_user_avatar(
    pool: asyncpg.Pool,
    uid: int,
    fallback_avatar_url: str | None = None,
) -> FriendSelfProfileResponse:
    now_ms = _now_ms()
    clean_fallback = (fallback_avatar_url or "").strip() or None
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await ensure_user_profile_row(conn, uid)
            await conn.execute("DELETE FROM user_avatars WHERE uid = $1", uid)
            row = await conn.fetchrow(
                """
                UPDATE users
                SET avatar_url = $2, last_seen_at_ms = $3
                WHERE uid = $1
                RETURNING uid, login, display_name, handle, friend_code, avatar_url,
                          privacy_json::text AS privacy_text, playlists_json::text AS playlists_text,
                          last_seen_at_ms
                """,
                uid,
                clean_fallback,
                now_ms,
            )
    assert row is not None
    return _to_self_profile(row)


async def load_user_avatar(pool: asyncpg.Pool, uid: int) -> tuple[bytes, str, int] | None:
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT content_type, data, updated_at_ms FROM user_avatars WHERE uid = $1",
            uid,
        )
    if row is None:
        return None
    return bytes(row["data"]), str(row["content_type"]), int(row["updated_at_ms"])


async def load_chat_avatar(pool: asyncpg.Pool, chat_id: int) -> tuple[bytes, str, int] | None:
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT content_type, data, updated_at_ms FROM chat_avatars WHERE chat_id = $1",
            chat_id,
        )
    if row is None:
        return None
    return bytes(row["data"]), str(row["content_type"]), int(row["updated_at_ms"])


async def save_chat_image(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    data: bytes,
) -> ChatImageUploadResponse:
    mime = detect_image_mime(data, max_bytes=MAX_CHAT_IMAGE_BYTES)
    if mime is None:
        if len(data) > MAX_CHAT_IMAGE_BYTES:
            raise HTTPException(status_code=413, detail="image_too_large")
        raise HTTPException(status_code=400, detail="invalid_image_format")
    now_ms = _now_ms()
    image_id = secrets.token_urlsafe(18)
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            is_member = await conn.fetchval(
                "SELECT 1 FROM chat_members WHERE chat_id = $1 AND uid = $2",
                chat_id,
                uid,
            )
            if not is_member:
                raise HTTPException(status_code=403, detail="not_chat_member")
            await conn.execute(
                """
                INSERT INTO chat_images (image_id, chat_id, uploader_uid, content_type, data, width, height, created_at_ms)
                VALUES ($1, $2, $3, $4, $5, 0, 0, $6)
                """,
                image_id,
                chat_id,
                uid,
                mime,
                data,
                now_ms,
            )
    return ChatImageUploadResponse(
        image_id=image_id,
        image_url=f"{public_base_url()}/v1/chats/{chat_id}/images/{image_id}",
        content_type=mime,
        size_bytes=len(data),
    )


async def load_chat_image(pool: asyncpg.Pool, chat_id: int, image_id: str) -> tuple[bytes, str] | None:
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT content_type, data FROM chat_images WHERE chat_id = $1 AND image_id = $2",
            chat_id,
            image_id,
        )
    if row is None:
        return None
    return bytes(row["data"]), str(row["content_type"])


async def register_push_token(
    pool: asyncpg.Pool,
    uid: int,
    device_id: str,
    fcm_token: str,
    platform: str = "android",
) -> None:
    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await ensure_user_profile_row(conn, uid)
            await conn.execute(
                "DELETE FROM device_push_tokens WHERE fcm_token = $1 AND NOT (uid = $2 AND device_id = $3)",
                fcm_token,
                uid,
                device_id,
            )
            await conn.execute(
                """
                INSERT INTO device_push_tokens (uid, device_id, fcm_token, platform, updated_at_ms)
                VALUES ($1, $2, $3, $4, $5)
                ON CONFLICT (uid, device_id) DO UPDATE SET
                    fcm_token = EXCLUDED.fcm_token,
                    platform = EXCLUDED.platform,
                    updated_at_ms = EXCLUDED.updated_at_ms
                """,
                uid,
                device_id,
                fcm_token,
                platform[:24],
                now_ms,
            )


async def unregister_push_token(pool: asyncpg.Pool, uid: int, device_id: str | None = None) -> None:
    async with _acquire_conn(pool) as conn:
        if device_id:
            await conn.execute(
                "DELETE FROM device_push_tokens WHERE uid = $1 AND device_id = $2",
                uid,
                device_id,
            )
        else:
            await conn.execute("DELETE FROM device_push_tokens WHERE uid = $1", uid)


def _parse_attachment(raw: Any) -> ChatAttachmentModel | None:
    if raw is None:
        return None
    if isinstance(raw, str):
        try:
            raw = json.loads(raw)
        except ValueError:
            return None
    if not isinstance(raw, dict) or not raw:
        return None
    try:
        return ChatAttachmentModel.model_validate(raw)
    except Exception:
        return None


def _row_to_reply_preview(row: dict[str, Any] | asyncpg.Record) -> ChatReplyPreviewOut:
    att = _parse_attachment(row.get("attachment_text"))
    att_title = ""
    if att is not None:
        att_title = att.title or ("Фото" if att.type == "image" else "")
    return ChatReplyPreviewOut(
        id=int(row["id"]),
        sender_uid=int(row["sender_uid"]),
        sender_name=_display_name_from_row(
            {
                "uid": int(row["sender_uid"]),
                "display_name": row.get("sender_display_name"),
                "login": row.get("sender_login"),
            }
        ),
        text=str(row.get("text") or ""),
        attachment_title=att_title,
    )


def _row_to_message(
    row: dict[str, Any] | asyncpg.Record,
    *,
    reply_to: ChatReplyPreviewOut | None = None,
    reactions: list[ChatReactionOut] | None = None,
    listened: bool | None = None,
    listened_by_uids: list[int] | None = None,
) -> ChatMessageOut:
    return ChatMessageOut(
        id=int(row["id"]),
        chat_id=int(row["chat_id"]),
        sender_uid=int(row["sender_uid"]),
        sender_name=_display_name_from_row(
            {
                "uid": int(row["sender_uid"]),
                "display_name": row.get("sender_display_name"),
                "login": row.get("sender_login"),
            }
        ),
        sender_avatar_url=row.get("sender_avatar_url") or None,
        kind=str(row.get("kind") or "text"),
        text=str(row.get("text") or ""),
        attachment=_parse_attachment(row.get("attachment_text")),
        reply_to=reply_to,
        reactions=reactions or [],
        listened=listened,
        listened_by_uids=listened_by_uids or [],
        created_at_ms=int(row.get("created_at_ms") or 0),
    )


def _norm_role(raw: Any) -> str:
    val = str(raw or "member")
    return val if val in ("owner", "admin", "member") else "member"


async def _fetch_chat_summary(
    conn: asyncpg.Connection,
    uid: int,
    chat_id: int,
    hub: UserPlaybackSyncHub,
    room_manager: Any = None,
) -> ChatSummaryOut:
    chat_row = await conn.fetchrow(
        """
        SELECT id, kind, title, avatar_url, active_room_code, created_at_ms, updated_at_ms
        FROM chats
        WHERE id = $1
        """,
        chat_id,
    )
    if chat_row is None:
        raise HTTPException(status_code=404, detail="chat_not_found")
    members = await conn.fetch(
        """
        SELECT cm.uid, cm.role, cm.last_read_message_id,
               u.login, u.display_name, u.avatar_url
        FROM chat_members cm
        JOIN users u ON u.uid = cm.uid
        WHERE cm.chat_id = $1
        ORDER BY cm.joined_at_ms ASC
        """,
        chat_id,
    )
    my_member = next((m for m in members if int(m["uid"]) == uid), None)
    if my_member is None:
        raise HTTPException(status_code=403, detail="not_chat_member")
    last_read = int(my_member["last_read_message_id"] or 0)
    unread_count = await conn.fetchval(
        """
        SELECT COUNT(*) FROM chat_messages
        WHERE chat_id = $1 AND id > $2 AND sender_uid <> $3
        """,
        chat_id,
        last_read,
        uid,
    )
    last_msg_row = await conn.fetchrow(
        """
        SELECT m.id, m.chat_id, m.sender_uid, m.kind, m.text,
               m.attachment_json::text AS attachment_text, m.reply_to_message_id, m.created_at_ms,
               u.login AS sender_login, u.display_name AS sender_display_name,
               u.avatar_url AS sender_avatar_url
        FROM chat_messages m
        JOIN users u ON u.uid = m.sender_uid
        WHERE m.chat_id = $1
        ORDER BY m.id DESC
        LIMIT 1
        """,
        chat_id,
    )
    kind = str(chat_row["kind"])
    other = next((m for m in members if int(m["uid"]) != uid), None)
    if kind == "dm" and other is not None:
        title = _display_name_from_row(other)
        avatar_url = other["avatar_url"] or None
        other_uid = int(other["uid"])
        is_online = hub.is_uid_online(other_uid)
    else:
        title = str(chat_row["title"] or "Чат")
        avatar_url = (chat_row.get("avatar_url") or None)
        other_uid = None
        is_online = any(
            hub.is_uid_online(int(m["uid"])) for m in members if int(m["uid"]) != uid
        )

    active_room_code = (chat_row.get("active_room_code") or "").strip().upper() or None
    if active_room_code and room_manager is not None and room_manager.get_room(active_room_code) is None:
        active_room_code = None
        await conn.execute("UPDATE chats SET active_room_code = NULL WHERE id = $1", chat_id)

    return ChatSummaryOut(
        id=int(chat_row["id"]),
        kind="dm" if kind == "dm" else "group",
        title=title,
        avatar_url=avatar_url,
        other_uid=other_uid,
        is_online=is_online,
        members_count=len(members),
        unread_count=int(unread_count or 0),
        active_room_code=active_room_code,
        my_role=_norm_role(my_member.get("role")),  # type: ignore[arg-type]
        last_message=_row_to_message(last_msg_row) if last_msg_row is not None else None,
        updated_at_ms=int(chat_row["updated_at_ms"] or chat_row["created_at_ms"] or 0),
    )


async def _fetch_reactions_for_messages(
    conn: asyncpg.Connection,
    viewer_uid: int,
    message_ids: list[int],
) -> dict[int, list[ChatReactionOut]]:
    if not message_ids:
        return {}
    rows = await conn.fetch(
        """
        SELECT message_id, uid, emoji
        FROM chat_message_reactions
        WHERE message_id = ANY($1::bigint[])
        ORDER BY created_at_ms ASC
        """,
        message_ids,
    )
    by_msg: dict[int, dict[str, list[int]]] = {}
    for r in rows:
        mid = int(r["message_id"])
        emoji = str(r["emoji"])
        r_uid = int(r["uid"])
        emoji_map = by_msg.setdefault(mid, {})
        uids = emoji_map.setdefault(emoji, [])
        if r_uid not in uids:
            uids.append(r_uid)
    out: dict[int, list[ChatReactionOut]] = {}
    for mid, emoji_map in by_msg.items():
        out[mid] = [
            ChatReactionOut(
                emoji=emoji,
                count=len(uids),
                reacted_by_me=(viewer_uid in uids),
                uids=uids,
            )
            for emoji, uids in emoji_map.items()
        ]
    return out


async def _hydrate_messages(
    conn: asyncpg.Connection,
    viewer_uid: int,
    msg_rows: list[Any],
    member_uids: list[int],
) -> list[ChatMessageOut]:
    if not msg_rows:
        return []
    msg_ids = [int(r["id"]) for r in msg_rows]
    reactions_by_msg = await _fetch_reactions_for_messages(conn, viewer_uid, msg_ids)

    reply_ids = sorted(
        {
            int(r["reply_to_message_id"])
            for r in msg_rows
            if r.get("reply_to_message_id") is not None
        }
    )
    reply_map: dict[int, ChatReplyPreviewOut] = {}
    if reply_ids:
        rep_rows = await conn.fetch(
            """
            SELECT m.id, m.sender_uid, m.text, m.attachment_json::text AS attachment_text,
                   u.login AS sender_login, u.display_name AS sender_display_name
            FROM chat_messages m
            JOIN users u ON u.uid = m.sender_uid
            WHERE m.id = ANY($1::bigint[])
            """,
            reply_ids,
        )
        for rr in rep_rows:
            reply_map[int(rr["id"])] = _row_to_reply_preview(rr)

    parsed_atts: dict[int, ChatAttachmentModel | None] = {}
    track_lookup_ids: set[str] = set()
    for r in msg_rows:
        mid = int(r["id"])
        att = _parse_attachment(r.get("attachment_text"))
        parsed_atts[mid] = att
        if att is not None and att.type == "track":
            raw_tid = att.id.strip()
            if raw_tid:
                track_lookup_ids.add(raw_tid)
                track_lookup_ids.add(raw_tid.split(":")[0])

    played_by_track: dict[str, set[int]] = {}
    if track_lookup_ids and member_uids:
        pe_rows = await conn.fetch(
            """
            SELECT DISTINCT uid, track_id
            FROM play_events
            WHERE uid = ANY($1::bigint[]) AND track_id = ANY($2::text[])
            """,
            member_uids,
            sorted(track_lookup_ids),
        )
        for pr in pe_rows:
            bare = str(pr["track_id"]).split(":")[0]
            played_by_track.setdefault(str(pr["track_id"]), set()).add(int(pr["uid"]))
            played_by_track.setdefault(bare, set()).add(int(pr["uid"]))

    result: list[ChatMessageOut] = []
    for r in msg_rows:
        mid = int(r["id"])
        sender_uid = int(r["sender_uid"])
        rep_id = r.get("reply_to_message_id")
        att = parsed_atts[mid]
        listened: bool | None = None
        listened_by: list[int] = []
        if att is not None and att.type == "track":
            raw_tid = att.id.strip()
            listeners = (
                played_by_track.get(raw_tid, set())
                | played_by_track.get(raw_tid.split(":")[0], set())
            )
            listened_by = sorted(u for u in listeners if u != sender_uid)
            if sender_uid == viewer_uid:
                listened = len(listened_by) > 0
            else:
                listened = viewer_uid in listeners
        result.append(
            _row_to_message(
                r,
                reply_to=reply_map.get(int(rep_id)) if rep_id is not None else None,
                reactions=reactions_by_msg.get(mid, []),
                listened=listened,
                listened_by_uids=listened_by,
            )
        )
    return result


async def get_or_create_dm_chat(
    pool: asyncpg.Pool,
    uid: int,
    friend_uid: int,
    hub: UserPlaybackSyncHub,
    room_manager: Any = None,
) -> ChatSummaryOut:
    if not await are_friends(pool, uid, friend_uid):
        raise HTTPException(status_code=403, detail="not_friends")
    a, b = (uid, friend_uid) if uid < friend_uid else (friend_uid, uid)
    pair_key = f"{a}:{b}"
    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await ensure_user_profile_row(conn, uid)
            await ensure_user_profile_row(conn, friend_uid)
            chat_id = await conn.fetchval(
                "SELECT id FROM chats WHERE dm_pair_key = $1",
                pair_key,
            )
            if chat_id is None:
                chat_id = await conn.fetchval(
                    """
                    INSERT INTO chats (kind, title, dm_pair_key, creator_uid, created_at_ms, updated_at_ms)
                    VALUES ('dm', '', $1, $2, $3, $3)
                    ON CONFLICT (dm_pair_key) DO UPDATE SET updated_at_ms = chats.updated_at_ms
                    RETURNING id
                    """,
                    pair_key,
                    uid,
                    now_ms,
                )
            for member_uid in (uid, friend_uid):
                await conn.execute(
                    """
                    INSERT INTO chat_members (chat_id, uid, role, joined_at_ms, last_read_message_id)
                    VALUES ($1, $2, 'member', $3, 0)
                    ON CONFLICT (chat_id, uid) DO NOTHING
                    """,
                    int(chat_id),
                    member_uid,
                    now_ms,
                )
            return await _fetch_chat_summary(conn, uid, int(chat_id), hub, room_manager)


async def create_group_chat(
    pool: asyncpg.Pool,
    creator_uid: int,
    title: str,
    member_uids: list[int],
    hub: UserPlaybackSyncHub,
    room_manager: Any = None,
) -> ChatSummaryOut:
    other_uids = sorted({int(m) for m in member_uids if int(m) > 0 and int(m) != creator_uid})
    if not other_uids:
        raise HTTPException(status_code=400, detail="group_requires_friends")
    for friend_uid in other_uids:
        if not await are_friends(pool, creator_uid, friend_uid):
            raise HTTPException(status_code=403, detail="not_friends")
    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await ensure_user_profile_row(conn, creator_uid)
            chat_id = await conn.fetchval(
                """
                INSERT INTO chats (kind, title, dm_pair_key, creator_uid, created_at_ms, updated_at_ms)
                VALUES ('group', $1, NULL, $2, $3, $3)
                RETURNING id
                """,
                title[:60],
                creator_uid,
                now_ms,
            )
            await conn.execute(
                """
                INSERT INTO chat_members (chat_id, uid, role, joined_at_ms, last_read_message_id)
                VALUES ($1, $2, 'owner', $3, 0)
                """,
                int(chat_id),
                creator_uid,
                now_ms,
            )
            for m_uid in other_uids:
                await ensure_user_profile_row(conn, m_uid)
                await conn.execute(
                    """
                    INSERT INTO chat_members (chat_id, uid, role, joined_at_ms, last_read_message_id)
                    VALUES ($1, $2, 'member', $3, 0)
                    """,
                    int(chat_id),
                    m_uid,
                    now_ms,
                )
            return await _fetch_chat_summary(conn, creator_uid, int(chat_id), hub, room_manager)


async def list_user_chats(
    pool: asyncpg.Pool,
    uid: int,
    hub: UserPlaybackSyncHub,
    room_manager: Any = None,
) -> list[ChatSummaryOut]:
    async with _acquire_conn(pool) as conn:
        chat_rows = await conn.fetch(
            """
            SELECT c.id
            FROM chat_members cm
            JOIN chats c ON c.id = cm.chat_id
            WHERE cm.uid = $1
            ORDER BY c.updated_at_ms DESC, c.id DESC
            LIMIT 80
            """,
            uid,
        )
        out: list[ChatSummaryOut] = []
        for r in chat_rows:
            out.append(await _fetch_chat_summary(conn, uid, int(r["id"]), hub, room_manager))
    return out


async def get_chat_messages(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    hub: UserPlaybackSyncHub,
    before_id: int | None = None,
    limit: int = 50,
    room_manager: Any = None,
) -> ChatMessagesPageResponse:
    clamped_limit = max(1, min(limit, 100))
    async with _acquire_conn(pool) as conn:
        summary = await _fetch_chat_summary(conn, uid, chat_id, hub, room_manager)
        member_rows = await conn.fetch(
            """
            SELECT cm.uid, cm.role, u.login, u.display_name, u.handle, u.avatar_url
            FROM chat_members cm
            JOIN users u ON u.uid = cm.uid
            WHERE cm.chat_id = $1
            ORDER BY cm.joined_at_ms ASC
            """,
            chat_id,
        )
        members = [
            ChatMemberOut(
                uid=int(r["uid"]),
                display_name=_display_name_from_row(r),
                handle=r["handle"] or None,
                avatar_url=r["avatar_url"] or None,
                is_online=hub.is_uid_online(int(r["uid"])),
                role=_norm_role(r.get("role")),
            )
            for r in member_rows
        ]
        if before_id is not None and before_id > 0:
            msg_rows = await conn.fetch(
                """
                SELECT m.id, m.chat_id, m.sender_uid, m.kind, m.text,
                       m.attachment_json::text AS attachment_text, m.reply_to_message_id, m.created_at_ms,
                       u.login AS sender_login, u.display_name AS sender_display_name,
                       u.avatar_url AS sender_avatar_url
                FROM chat_messages m
                JOIN users u ON u.uid = m.sender_uid
                WHERE m.chat_id = $1 AND m.id < $2
                ORDER BY m.id DESC
                LIMIT $3
                """,
                chat_id,
                before_id,
                clamped_limit,
            )
        else:
            msg_rows = await conn.fetch(
                """
                SELECT m.id, m.chat_id, m.sender_uid, m.kind, m.text,
                       m.attachment_json::text AS attachment_text, m.reply_to_message_id, m.created_at_ms,
                       u.login AS sender_login, u.display_name AS sender_display_name,
                       u.avatar_url AS sender_avatar_url
                FROM chat_messages m
                JOIN users u ON u.uid = m.sender_uid
                WHERE m.chat_id = $1
                ORDER BY m.id DESC
                LIMIT $2
                """,
                chat_id,
                clamped_limit,
            )
        messages = await _hydrate_messages(
            conn,
            uid,
            msg_rows,
            [m.uid for m in members],
        )
    return ChatMessagesPageResponse(chat=summary, members=members, messages=messages)


async def send_chat_message(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    text: str,
    attachment: ChatAttachmentModel | None,
    reply_to_message_id: int | None = None,
) -> tuple[ChatMessageOut, list[int]]:
    clean_text = text.strip()[:1000]
    if not clean_text and attachment is None:
        raise HTTPException(status_code=400, detail="empty_message")
    kind = attachment.type if attachment is not None else "text"
    now_ms = _now_ms()
    att_json = json.dumps(attachment.model_dump(mode="json"), ensure_ascii=False) if attachment else None
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            is_member = await conn.fetchval(
                "SELECT 1 FROM chat_members WHERE chat_id = $1 AND uid = $2",
                chat_id,
                uid,
            )
            if not is_member:
                raise HTTPException(status_code=403, detail="not_chat_member")
            reply_preview: ChatReplyPreviewOut | None = None
            if reply_to_message_id is not None:
                rep_row = await conn.fetchrow(
                    """
                    SELECT m.id, m.sender_uid, m.text, m.attachment_json::text AS attachment_text,
                           u.login AS sender_login, u.display_name AS sender_display_name
                    FROM chat_messages m
                    JOIN users u ON u.uid = m.sender_uid
                    WHERE m.id = $1 AND m.chat_id = $2
                    """,
                    reply_to_message_id,
                    chat_id,
                )
                if rep_row is None:
                    raise HTTPException(status_code=404, detail="reply_target_not_found")
                reply_preview = _row_to_reply_preview(rep_row)
            msg_id = await conn.fetchval(
                """
                INSERT INTO chat_messages (chat_id, sender_uid, kind, text, attachment_json, reply_to_message_id, created_at_ms)
                VALUES ($1, $2, $3, $4, $5::jsonb, $6, $7)
                RETURNING id
                """,
                chat_id,
                uid,
                kind,
                clean_text,
                att_json,
                reply_to_message_id,
                now_ms,
            )
            await conn.execute(
                "UPDATE chats SET updated_at_ms = $2 WHERE id = $1",
                chat_id,
                now_ms,
            )
            await conn.execute(
                """
                UPDATE chat_members
                SET last_read_message_id = GREATEST(last_read_message_id, $3)
                WHERE chat_id = $1 AND uid = $2
                """,
                chat_id,
                uid,
                int(msg_id),
            )
            sender_row = await conn.fetchrow(
                "SELECT uid, login, display_name, avatar_url FROM users WHERE uid = $1",
                uid,
            )
            member_rows = await conn.fetch(
                "SELECT uid FROM chat_members WHERE chat_id = $1 AND uid <> $2",
                chat_id,
                uid,
            )
    sender_name = _display_name_from_row(sender_row) if sender_row else str(uid)
    sender_avatar = (sender_row["avatar_url"] or None) if sender_row else None
    recipients = [int(r["uid"]) for r in member_rows]
    msg_out = ChatMessageOut(
        id=int(msg_id),
        chat_id=chat_id,
        sender_uid=uid,
        sender_name=sender_name,
        sender_avatar_url=sender_avatar,
        kind=kind,
        text=clean_text,
        attachment=attachment,
        reply_to=reply_preview,
        reactions=[],
        listened=False if attachment is not None and attachment.type == "track" else None,
        listened_by_uids=[],
        created_at_ms=now_ms,
    )
    return msg_out, recipients


async def delete_chat_message(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    message_id: int,
) -> list[int]:
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            role = await conn.fetchval(
                "SELECT role FROM chat_members WHERE chat_id = $1 AND uid = $2",
                chat_id,
                uid,
            )
            if role is None:
                raise HTTPException(status_code=403, detail="not_chat_member")
            msg_row = await conn.fetchrow(
                "SELECT id, sender_uid FROM chat_messages WHERE id = $1 AND chat_id = $2",
                message_id,
                chat_id,
            )
            if msg_row is None:
                raise HTTPException(status_code=404, detail="message_not_found")
            if int(msg_row["sender_uid"]) != uid and _norm_role(role) not in ("owner", "admin"):
                raise HTTPException(status_code=403, detail="forbidden_delete_message")
            await conn.execute(
                "UPDATE chat_messages SET reply_to_message_id = NULL WHERE chat_id = $1 AND reply_to_message_id = $2",
                chat_id,
                message_id,
            )
            await conn.execute(
                "DELETE FROM chat_messages WHERE id = $1 AND chat_id = $2",
                message_id,
                chat_id,
            )
            member_rows = await conn.fetch(
                "SELECT uid FROM chat_members WHERE chat_id = $1 AND uid <> $2",
                chat_id,
                uid,
            )
    return [int(r["uid"]) for r in member_rows]


async def toggle_chat_message_reaction(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    message_id: int,
    emoji: str,
) -> tuple[list[ChatReactionOut], list[int]]:
    clean_emoji = emoji.strip()[:12]
    if not clean_emoji:
        raise HTTPException(status_code=400, detail="emoji_required")
    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            is_member = await conn.fetchval(
                "SELECT 1 FROM chat_members WHERE chat_id = $1 AND uid = $2",
                chat_id,
                uid,
            )
            if not is_member:
                raise HTTPException(status_code=403, detail="not_chat_member")
            msg_exists = await conn.fetchval(
                "SELECT 1 FROM chat_messages WHERE id = $1 AND chat_id = $2",
                message_id,
                chat_id,
            )
            if not msg_exists:
                raise HTTPException(status_code=404, detail="message_not_found")
            del_res = await conn.execute(
                "DELETE FROM chat_message_reactions WHERE message_id = $1 AND uid = $2 AND emoji = $3",
                message_id,
                uid,
                clean_emoji,
            )
            if del_res == "DELETE 0":
                await conn.execute(
                    """
                    INSERT INTO chat_message_reactions (message_id, uid, emoji, created_at_ms)
                    VALUES ($1, $2, $3, $4)
                    ON CONFLICT (message_id, uid, emoji) DO NOTHING
                    """,
                    message_id,
                    uid,
                    clean_emoji,
                    now_ms,
                )
            reactions = (await _fetch_reactions_for_messages(conn, uid, [message_id])).get(message_id, [])
            member_rows = await conn.fetch(
                "SELECT uid FROM chat_members WHERE chat_id = $1 AND uid <> $2",
                chat_id,
                uid,
            )
    return reactions, [int(r["uid"]) for r in member_rows]


async def _require_group_role(
    conn: asyncpg.Connection,
    chat_id: int,
    uid: int,
    *,
    allowed_roles: tuple[str, ...],
) -> str:
    row = await conn.fetchrow(
        """
        SELECT c.kind, cm.role
        FROM chats c
        LEFT JOIN chat_members cm ON cm.chat_id = c.id AND cm.uid = $2
        WHERE c.id = $1
        """,
        chat_id,
        uid,
    )
    if row is None:
        raise HTTPException(status_code=404, detail="chat_not_found")
    if str(row["kind"]) != "group":
        raise HTTPException(status_code=400, detail="not_group_chat")
    if row["role"] is None:
        raise HTTPException(status_code=403, detail="not_chat_member")
    role = _norm_role(row["role"])
    if role not in allowed_roles:
        raise HTTPException(status_code=403, detail="insufficient_role")
    return role


async def save_chat_avatar(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    data: bytes,
    hub: UserPlaybackSyncHub,
    room_manager: Any = None,
) -> tuple[ChatSummaryOut, list[int]]:
    mime = detect_image_mime(data)
    if mime is None:
        if len(data) > MAX_AVATAR_BYTES:
            raise HTTPException(status_code=413, detail="avatar_too_large")
        raise HTTPException(status_code=400, detail="invalid_image_format")
    now_ms = _now_ms()
    avatar_url = f"{public_base_url()}/v1/chats/{chat_id}/avatar?v={now_ms}"
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await _require_group_role(conn, chat_id, uid, allowed_roles=("owner", "admin"))
            await conn.execute(
                """
                INSERT INTO chat_avatars (chat_id, content_type, data, updated_at_ms)
                VALUES ($1, $2, $3, $4)
                ON CONFLICT (chat_id) DO UPDATE SET
                    content_type = EXCLUDED.content_type,
                    data = EXCLUDED.data,
                    updated_at_ms = EXCLUDED.updated_at_ms
                """,
                chat_id,
                mime,
                data,
                now_ms,
            )
            await conn.execute(
                "UPDATE chats SET avatar_url = $2, updated_at_ms = $3 WHERE id = $1",
                chat_id,
                avatar_url,
                now_ms,
            )
            summary = await _fetch_chat_summary(conn, uid, chat_id, hub, room_manager)
            member_rows = await conn.fetch("SELECT uid FROM chat_members WHERE chat_id = $1 AND uid <> $2", chat_id, uid)
    return summary, [int(r["uid"]) for r in member_rows]


async def update_group_chat(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    title: str | None,
    hub: UserPlaybackSyncHub,
    room_manager: Any = None,
) -> tuple[ChatSummaryOut, list[int]]:
    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await _require_group_role(conn, chat_id, uid, allowed_roles=("owner", "admin"))
            if title is not None:
                await conn.execute(
                    "UPDATE chats SET title = $2, updated_at_ms = $3 WHERE id = $1",
                    chat_id,
                    title.strip()[:60],
                    now_ms,
                )
            summary = await _fetch_chat_summary(conn, uid, chat_id, hub, room_manager)
            member_rows = await conn.fetch("SELECT uid FROM chat_members WHERE chat_id = $1 AND uid <> $2", chat_id, uid)
    return summary, [int(r["uid"]) for r in member_rows]


async def add_group_members(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    member_uids: list[int],
    hub: UserPlaybackSyncHub,
    room_manager: Any = None,
) -> tuple[ChatSummaryOut, list[int]]:
    candidate_uids = sorted({int(m) for m in member_uids if int(m) > 0 and int(m) != uid})
    if not candidate_uids:
        raise HTTPException(status_code=400, detail="no_members_specified")
    for friend_uid in candidate_uids:
        if not await are_friends(pool, uid, friend_uid):
            raise HTTPException(status_code=403, detail="not_friends")
    now_ms = _now_ms()
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await _require_group_role(conn, chat_id, uid, allowed_roles=("owner", "admin"))
            for m_uid in candidate_uids:
                await ensure_user_profile_row(conn, m_uid)
                await conn.execute(
                    """
                    INSERT INTO chat_members (chat_id, uid, role, joined_at_ms, last_read_message_id)
                    VALUES ($1, $2, 'member', $3, 0)
                    ON CONFLICT (chat_id, uid) DO NOTHING
                    """,
                    chat_id,
                    m_uid,
                    now_ms,
                )
            await conn.execute("UPDATE chats SET updated_at_ms = $2 WHERE id = $1", chat_id, now_ms)
            summary = await _fetch_chat_summary(conn, uid, chat_id, hub, room_manager)
            member_rows = await conn.fetch("SELECT uid FROM chat_members WHERE chat_id = $1 AND uid <> $2", chat_id, uid)
    return summary, [int(r["uid"]) for r in member_rows]


async def update_group_member_role(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    target_uid: int,
    new_role: str,
) -> list[int]:
    if target_uid == uid:
        raise HTTPException(status_code=400, detail="cannot_change_own_role")
    clean_role = "admin" if new_role == "admin" else "member"
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await _require_group_role(conn, chat_id, uid, allowed_roles=("owner",))
            res = await conn.execute(
                """
                UPDATE chat_members
                SET role = $3
                WHERE chat_id = $1 AND uid = $2 AND role <> 'owner'
                """,
                chat_id,
                target_uid,
                clean_role,
            )
            if res == "UPDATE 0":
                raise HTTPException(status_code=404, detail="member_not_found")
            member_rows = await conn.fetch("SELECT uid FROM chat_members WHERE chat_id = $1 AND uid <> $2", chat_id, uid)
    return [int(r["uid"]) for r in member_rows]


async def kick_group_member(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    target_uid: int,
) -> list[int]:
    if target_uid == uid:
        raise HTTPException(status_code=400, detail="use_leave_endpoint")
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            caller_role = await _require_group_role(conn, chat_id, uid, allowed_roles=("owner", "admin"))
            target_role_raw = await conn.fetchval(
                "SELECT role FROM chat_members WHERE chat_id = $1 AND uid = $2",
                chat_id,
                target_uid,
            )
            if target_role_raw is None:
                raise HTTPException(status_code=404, detail="member_not_found")
            target_role = _norm_role(target_role_raw)
            if target_role == "owner" or (caller_role == "admin" and target_role != "member"):
                raise HTTPException(status_code=403, detail="insufficient_role")
            await conn.execute(
                "DELETE FROM chat_members WHERE chat_id = $1 AND uid = $2",
                chat_id,
                target_uid,
            )
            member_rows = await conn.fetch("SELECT uid FROM chat_members WHERE chat_id = $1 AND uid <> $2", chat_id, uid)
    return sorted({*[int(r["uid"]) for r in member_rows], target_uid})


async def bind_group_room(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    room_code: str | None,
    hub: UserPlaybackSyncHub,
    room_manager: Any = None,
) -> tuple[ChatSummaryOut, ChatMessageOut | None, list[int]]:
    clean_code = (room_code or "").strip().upper() or None
    if clean_code and room_manager is not None and room_manager.get_room(clean_code) is None:
        raise HTTPException(status_code=404, detail="room_not_found")
    now_ms = _now_ms()
    msg_out: ChatMessageOut | None = None
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await _require_group_role(conn, chat_id, uid, allowed_roles=("owner", "admin", "member"))
            await conn.execute(
                "UPDATE chats SET active_room_code = $2, updated_at_ms = $3 WHERE id = $1",
                chat_id,
                clean_code,
                now_ms,
            )
            summary = await _fetch_chat_summary(conn, uid, chat_id, hub, room_manager)
            member_rows = await conn.fetch("SELECT uid FROM chat_members WHERE chat_id = $1 AND uid <> $2", chat_id, uid)
            recipients = [int(r["uid"]) for r in member_rows]
    if clean_code:
        att = ChatAttachmentModel(
            type="room_invite",
            id=clean_code,
            title=summary.title or f"Комната {clean_code}",
            subtitle=clean_code,
            room_code=clean_code,
        )
        msg_out, recipients = await send_chat_message(pool, uid, chat_id, "", att, None)
    return summary, msg_out, recipients


async def mark_chat_read(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    last_read_message_id: int,
) -> None:
    async with _acquire_conn(pool) as conn:
        res = await conn.execute(
            """
            UPDATE chat_members
            SET last_read_message_id = GREATEST(last_read_message_id, $3)
            WHERE chat_id = $1 AND uid = $2
            """,
            chat_id,
            uid,
            max(0, int(last_read_message_id)),
        )
    if res == "UPDATE 0":
        raise HTTPException(status_code=403, detail="not_chat_member")


async def leave_chat(pool: asyncpg.Pool, uid: int, chat_id: int) -> None:
    async with _acquire_conn(pool) as conn:
        chat_kind = await conn.fetchval("SELECT kind FROM chats WHERE id = $1", chat_id)
        if chat_kind is None:
            raise HTTPException(status_code=404, detail="chat_not_found")
        if chat_kind != "group":
            raise HTTPException(status_code=400, detail="cannot_leave_dm")
        await conn.execute(
            "DELETE FROM chat_members WHERE chat_id = $1 AND uid = $2",
            chat_id,
            uid,
        )
