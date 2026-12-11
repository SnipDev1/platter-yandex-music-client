from __future__ import annotations

import json
import time
from typing import Any

import asyncpg
from fastapi import HTTPException

from app.db import _acquire_conn
from app.friends import are_friends, ensure_user_profile_row
from app.models import (
    ChatAttachmentModel,
    ChatMemberOut,
    ChatMessageOut,
    ChatMessagesPageResponse,
    ChatSummaryOut,
    FriendSelfProfileResponse,
)
from app.friends import _to_self_profile, _display_name_from_row
from app.playback_sync import UserPlaybackSyncHub
from app.rooms import public_base_url

MAX_AVATAR_BYTES = 512 * 1024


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


def detect_image_mime(data: bytes) -> str | None:
    if len(data) < 12 or len(data) > MAX_AVATAR_BYTES:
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


def _row_to_message(row: dict[str, Any] | asyncpg.Record) -> ChatMessageOut:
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
        created_at_ms=int(row.get("created_at_ms") or 0),
    )


async def _fetch_chat_summary(
    conn: asyncpg.Connection,
    uid: int,
    chat_id: int,
    hub: UserPlaybackSyncHub,
) -> ChatSummaryOut:
    chat_row = await conn.fetchrow(
        "SELECT id, kind, title, created_at_ms, updated_at_ms FROM chats WHERE id = $1",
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
               m.attachment_json::text AS attachment_text, m.created_at_ms,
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
        avatar_url = None
        other_uid = None
        is_online = any(
            hub.is_uid_online(int(m["uid"])) for m in members if int(m["uid"]) != uid
        )

    return ChatSummaryOut(
        id=int(chat_row["id"]),
        kind="dm" if kind == "dm" else "group",
        title=title,
        avatar_url=avatar_url,
        other_uid=other_uid,
        is_online=is_online,
        members_count=len(members),
        unread_count=int(unread_count or 0),
        last_message=_row_to_message(last_msg_row) if last_msg_row is not None else None,
        updated_at_ms=int(chat_row["updated_at_ms"] or chat_row["created_at_ms"] or 0),
    )


async def get_or_create_dm_chat(
    pool: asyncpg.Pool,
    uid: int,
    friend_uid: int,
    hub: UserPlaybackSyncHub,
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
            return await _fetch_chat_summary(conn, uid, int(chat_id), hub)


async def create_group_chat(
    pool: asyncpg.Pool,
    creator_uid: int,
    title: str,
    member_uids: list[int],
    hub: UserPlaybackSyncHub,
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
            return await _fetch_chat_summary(conn, creator_uid, int(chat_id), hub)


async def list_user_chats(
    pool: asyncpg.Pool,
    uid: int,
    hub: UserPlaybackSyncHub,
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
            out.append(await _fetch_chat_summary(conn, uid, int(r["id"]), hub))
    return out


async def get_chat_messages(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    hub: UserPlaybackSyncHub,
    before_id: int | None = None,
    limit: int = 50,
) -> ChatMessagesPageResponse:
    clamped_limit = max(1, min(limit, 100))
    async with _acquire_conn(pool) as conn:
        summary = await _fetch_chat_summary(conn, uid, chat_id, hub)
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
                role=str(r["role"] or "member"),
            )
            for r in member_rows
        ]
        if before_id is not None and before_id > 0:
            msg_rows = await conn.fetch(
                """
                SELECT m.id, m.chat_id, m.sender_uid, m.kind, m.text,
                       m.attachment_json::text AS attachment_text, m.created_at_ms,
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
                       m.attachment_json::text AS attachment_text, m.created_at_ms,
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
    messages = [_row_to_message(r) for r in msg_rows]
    return ChatMessagesPageResponse(chat=summary, members=members, messages=messages)


async def send_chat_message(
    pool: asyncpg.Pool,
    uid: int,
    chat_id: int,
    text: str,
    attachment: ChatAttachmentModel | None,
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
            msg_id = await conn.fetchval(
                """
                INSERT INTO chat_messages (chat_id, sender_uid, kind, text, attachment_json, created_at_ms)
                VALUES ($1, $2, $3, $4, $5::jsonb, $6)
                RETURNING id
                """,
                chat_id,
                uid,
                kind,
                clean_text,
                att_json,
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
        created_at_ms=now_ms,
    )
    return msg_out, recipients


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
