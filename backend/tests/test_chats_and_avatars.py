from __future__ import annotations

import json
import sys
import types
from typing import Any

if "asyncpg" not in sys.modules:
    _mock_asyncpg = types.ModuleType("asyncpg")
    _mock_asyncpg.Pool = object  # type: ignore[attr-defined]
    _mock_asyncpg.Connection = object  # type: ignore[attr-defined]
    _mock_asyncpg.Record = dict  # type: ignore[attr-defined]
    sys.modules["asyncpg"] = _mock_asyncpg

from fastapi.testclient import TestClient

from app.auth import issue_jwt
from app.chats import detect_image_mime
from app.fcm import FcmClient
from app.main import app
from app.playback_sync import UserPlaybackSyncHub
from app.rate_limit import auth_ip_limiter, public_ip_limiter, read_uid_limiter, write_ip_limiter, write_uid_limiter
from app.rooms import RoomManager


class _FakeTx:
    async def __aenter__(self) -> _FakeTx:
        return self

    async def __aexit__(self, exc_type, exc, tb) -> None:
        return None


class _FakeChatDb:
    def __init__(self) -> None:
        self.users: dict[int, dict[str, Any]] = {}
        self.friendships: dict[tuple[int, int], dict[str, Any]] = {}
        self.avatars: dict[int, dict[str, Any]] = {}
        self.chat_avatars: dict[int, dict[str, Any]] = {}
        self.chat_images: dict[tuple[int, str], dict[str, Any]] = {}
        self.push_tokens: dict[tuple[int, str], dict[str, Any]] = {}
        self.chats: dict[int, dict[str, Any]] = {}
        self.chat_members: dict[tuple[int, int], dict[str, Any]] = {}
        self.chat_messages: list[dict[str, Any]] = []
        self.msg_reactions: list[dict[str, Any]] = []
        self.play_events: list[tuple[int, str]] = []
        self.next_chat_id = 1
        self.next_msg_id = 1

    def seed_user(self, uid: int, name: str, handle: str | None = None) -> None:
        self.users[uid] = {
            "uid": uid,
            "login": name.lower(),
            "display_name": name,
            "handle": handle,
            "friend_code": f"CODE{uid:04d}"[:8],
            "avatar_url": None,
            "privacy_json": "{}",
            "playlists_json": "[]",
            "last_seen_at_ms": 1_000,
        }

    def befriend(self, a: int, b: int) -> None:
        lo, hi = (a, b) if a < b else (b, a)
        self.friendships[(lo, hi)] = {
            "uid_a": lo,
            "uid_b": hi,
            "status": "accepted",
            "requester_uid": lo,
            "created_at_ms": 1_000,
            "updated_at_ms": 1_000,
        }


class _FakeChatConn:
    def __init__(self, db: _FakeChatDb) -> None:
        self.db = db

    def transaction(self) -> _FakeTx:
        return _FakeTx()

    def _self_row(self, u: dict[str, Any]) -> dict[str, Any]:
        return {
            "uid": u["uid"],
            "login": u["login"],
            "display_name": u["display_name"],
            "handle": u["handle"],
            "friend_code": u["friend_code"],
            "avatar_url": u["avatar_url"],
            "privacy_text": u["privacy_json"],
            "playlists_text": u["playlists_json"],
            "last_seen_at_ms": u["last_seen_at_ms"],
        }

    def _message_row(self, m: dict[str, Any]) -> dict[str, Any]:
        u = self.db.users.get(m["sender_uid"], {})
        return {
            "id": m["id"],
            "chat_id": m["chat_id"],
            "sender_uid": m["sender_uid"],
            "kind": m["kind"],
            "text": m["text"],
            "attachment_text": m["attachment_json"],
            "reply_to_message_id": m.get("reply_to_message_id"),
            "created_at_ms": m["created_at_ms"],
            "sender_login": u.get("login", ""),
            "sender_display_name": u.get("display_name", ""),
            "sender_avatar_url": u.get("avatar_url"),
        }

    async def execute(self, sql: str, *args: Any) -> str:
        s = " ".join(sql.split())
        if s.startswith("INSERT INTO users (uid, login"):
            uid, now_ms = int(args[0]), int(args[1])
            if uid not in self.db.users:
                self.db.seed_user(uid, f"User {uid}")
                self.db.users[uid]["last_seen_at_ms"] = now_ms
            return "INSERT 0 1"
        if s.startswith("INSERT INTO user_avatars"):
            uid, mime, data, now_ms = int(args[0]), str(args[1]), bytes(args[2]), int(args[3])
            self.db.avatars[uid] = {"content_type": mime, "data": data, "updated_at_ms": now_ms}
            return "INSERT 0 1"
        if s.startswith("DELETE FROM user_avatars WHERE uid = $1"):
            self.db.avatars.pop(int(args[0]), None)
            return "DELETE"
        if s.startswith("DELETE FROM device_push_tokens WHERE fcm_token = $1"):
            tok, keep_uid, keep_dev = str(args[0]), int(args[1]), str(args[2])
            for k in [k for k, v in self.db.push_tokens.items() if v["fcm_token"] == tok and k != (keep_uid, keep_dev)]:
                del self.db.push_tokens[k]
            return "DELETE"
        if s.startswith("INSERT INTO device_push_tokens"):
            uid, dev_id, tok, plat, now_ms = int(args[0]), str(args[1]), str(args[2]), str(args[3]), int(args[4])
            self.db.push_tokens[(uid, dev_id)] = {
                "uid": uid,
                "device_id": dev_id,
                "fcm_token": tok,
                "platform": plat,
                "updated_at_ms": now_ms,
            }
            return "INSERT 0 1"
        if s.startswith("DELETE FROM device_push_tokens WHERE uid = $1 AND device_id = $2"):
            self.db.push_tokens.pop((int(args[0]), str(args[1])), None)
            return "DELETE"
        if s.startswith("DELETE FROM device_push_tokens WHERE uid = $1"):
            uid = int(args[0])
            for k in [k for k in self.db.push_tokens if k[0] == uid]:
                del self.db.push_tokens[k]
            return "DELETE"
        if s.startswith("INSERT INTO chat_members"):
            chat_id, uid = int(args[0]), int(args[1])
            now_ms = int(args[2])
            role = "owner" if "'owner'" in s else "member"
            if (chat_id, uid) not in self.db.chat_members:
                self.db.chat_members[(chat_id, uid)] = {
                    "chat_id": chat_id,
                    "uid": uid,
                    "role": role,
                    "joined_at_ms": now_ms,
                    "last_read_message_id": 0,
                }
            return "INSERT 0 1"
        if s.startswith("UPDATE chats SET updated_at_ms = $2 WHERE id = $1"):
            chat_id, now_ms = int(args[0]), int(args[1])
            if chat_id in self.db.chats:
                self.db.chats[chat_id]["updated_at_ms"] = now_ms
            return "UPDATE 1"
        if s.startswith("UPDATE chat_members SET last_read_message_id = GREATEST"):
            chat_id, uid, msg_id = int(args[0]), int(args[1]), int(args[2])
            m = self.db.chat_members.get((chat_id, uid))
            if not m:
                return "UPDATE 0"
            m["last_read_message_id"] = max(int(m["last_read_message_id"]), msg_id)
            return "UPDATE 1"
        if s.startswith("DELETE FROM chat_members WHERE chat_id = $1 AND uid = $2"):
            self.db.chat_members.pop((int(args[0]), int(args[1])), None)
            return "DELETE 1"
        if s.startswith("UPDATE chats SET active_room_code = NULL WHERE id = $1"):
            cid = int(args[0])
            if cid in self.db.chats:
                self.db.chats[cid]["active_room_code"] = None
            return "UPDATE 1"
        if s.startswith("UPDATE chats SET active_room_code = $2"):
            cid, code, now_ms = int(args[0]), args[1], int(args[2])
            if cid in self.db.chats:
                self.db.chats[cid]["active_room_code"] = code
                self.db.chats[cid]["updated_at_ms"] = now_ms
            return "UPDATE 1"
        if s.startswith("UPDATE chats SET avatar_url = $2"):
            cid, url, now_ms = int(args[0]), args[1], int(args[2])
            if cid in self.db.chats:
                self.db.chats[cid]["avatar_url"] = url
                self.db.chats[cid]["updated_at_ms"] = now_ms
            return "UPDATE 1"
        if s.startswith("UPDATE chats SET title = $2"):
            cid, title, now_ms = int(args[0]), str(args[1]), int(args[2])
            if cid in self.db.chats:
                self.db.chats[cid]["title"] = title
                self.db.chats[cid]["updated_at_ms"] = now_ms
            return "UPDATE 1"
        if s.startswith("INSERT INTO chat_avatars"):
            cid, mime, data, now_ms = int(args[0]), str(args[1]), bytes(args[2]), int(args[3])
            self.db.chat_avatars[cid] = {"content_type": mime, "data": data, "updated_at_ms": now_ms}
            return "INSERT 0 1"
        if s.startswith("INSERT INTO chat_images"):
            image_id, cid, up_uid, mime, data, now_ms = str(args[0]), int(args[1]), int(args[2]), str(args[3]), bytes(args[4]), int(args[5])
            self.db.chat_images[(cid, image_id)] = {"content_type": mime, "data": data, "uploader_uid": up_uid, "created_at_ms": now_ms}
            return "INSERT 0 1"
        if s.startswith("UPDATE chat_members SET role = $3"):
            cid, tuid, role = int(args[0]), int(args[1]), str(args[2])
            m = self.db.chat_members.get((cid, tuid))
            if not m or m["role"] == "owner":
                return "UPDATE 0"
            m["role"] = role
            return "UPDATE 1"
        if s.startswith("UPDATE chat_messages SET reply_to_message_id = NULL"):
            cid, mid = int(args[0]), int(args[1])
            for m in self.db.chat_messages:
                if m["chat_id"] == cid and m.get("reply_to_message_id") == mid:
                    m["reply_to_message_id"] = None
            return "UPDATE"
        if s.startswith("DELETE FROM chat_messages WHERE id = $1 AND chat_id = $2"):
            mid, cid = int(args[0]), int(args[1])
            self.db.chat_messages = [m for m in self.db.chat_messages if not (m["id"] == mid and m["chat_id"] == cid)]
            self.db.msg_reactions = [r for r in self.db.msg_reactions if r["message_id"] != mid]
            return "DELETE 1"
        if s.startswith("DELETE FROM chat_message_reactions WHERE message_id = $1 AND uid = $2 AND emoji = $3"):
            mid, ruid, emoji = int(args[0]), int(args[1]), str(args[2])
            before = len(self.db.msg_reactions)
            self.db.msg_reactions = [
                r for r in self.db.msg_reactions
                if not (r["message_id"] == mid and r["uid"] == ruid and r["emoji"] == emoji)
            ]
            return "DELETE 0" if len(self.db.msg_reactions) == before else "DELETE 1"
        if s.startswith("INSERT INTO chat_message_reactions"):
            mid, ruid, emoji, now_ms = int(args[0]), int(args[1]), str(args[2]), int(args[3])
            if not any(r["message_id"] == mid and r["uid"] == ruid and r["emoji"] == emoji for r in self.db.msg_reactions):
                self.db.msg_reactions.append({"message_id": mid, "uid": ruid, "emoji": emoji, "created_at_ms": now_ms})
            return "INSERT 0 1"
        raise AssertionError(f"Unhandled execute SQL: {s}")

    async def fetchrow(self, sql: str, *args: Any) -> dict[str, Any] | None:
        s = " ".join(sql.split())
        if s.startswith("UPDATE users SET avatar_url = $2"):
            uid, avatar_url, now_ms = int(args[0]), args[1], int(args[2])
            u = self.db.users[uid]
            u["avatar_url"] = avatar_url
            u["last_seen_at_ms"] = now_ms
            return self._self_row(u)
        if s.startswith("UPDATE users SET friend_code = COALESCE"):
            return self._self_row(self.db.users[int(args[0])])
        if "FROM user_avatars WHERE uid = $1" in s:
            return self.db.avatars.get(int(args[0]))
        if "FROM chat_avatars WHERE chat_id = $1" in s:
            return self.db.chat_avatars.get(int(args[0]))
        if "FROM chat_images WHERE chat_id = $1 AND image_id = $2" in s:
            return self.db.chat_images.get((int(args[0]), str(args[1])))
        if "FROM chats WHERE id = $1" in s and "active_room_code" in s:
            return self.db.chats.get(int(args[0]))
        if "FROM chats c LEFT JOIN chat_members cm" in s:
            cid, uid = int(args[0]), int(args[1])
            c = self.db.chats.get(cid)
            if not c:
                return None
            m = self.db.chat_members.get((cid, uid))
            return {"kind": c["kind"], "role": m["role"] if m else None}
        if s.startswith("SELECT m.id, m.sender_uid, m.text"):
            rep_id, cid = int(args[0]), int(args[1])
            m = next((x for x in self.db.chat_messages if x["id"] == rep_id and x["chat_id"] == cid), None)
            return self._message_row(m) if m else None
        if s.startswith("SELECT id, sender_uid FROM chat_messages WHERE id = $1 AND chat_id = $2"):
            mid, cid = int(args[0]), int(args[1])
            m = next((x for x in self.db.chat_messages if x["id"] == mid and x["chat_id"] == cid), None)
            return {"id": m["id"], "sender_uid": m["sender_uid"]} if m else None
        if "FROM chat_messages m JOIN users u ON u.uid = m.sender_uid WHERE m.chat_id = $1 ORDER BY m.id DESC LIMIT 1" in s:
            chat_id = int(args[0])
            msgs = [m for m in self.db.chat_messages if m["chat_id"] == chat_id]
            return self._message_row(max(msgs, key=lambda x: x["id"])) if msgs else None
        if s.startswith("SELECT uid, login, display_name, avatar_url FROM users WHERE uid = $1"):
            u = self.db.users.get(int(args[0]))
            return dict(u) if u else None
        if "FROM users WHERE uid = $1" in s:
            u = self.db.users.get(int(args[0]))
            return self._self_row(u) if u else None
        raise AssertionError(f"Unhandled fetchrow SQL: {s}")

    async def fetchval(self, sql: str, *args: Any) -> Any:
        s = " ".join(sql.split())
        if s.startswith("SELECT status FROM friendships WHERE uid_a = $1 AND uid_b = $2"):
            row = self.db.friendships.get((int(args[0]), int(args[1])))
            return row["status"] if row else None
        if s.startswith("SELECT id FROM chats WHERE dm_pair_key = $1"):
            key = str(args[0])
            for c in self.db.chats.values():
                if c.get("dm_pair_key") == key:
                    return c["id"]
            return None
        if s.startswith("INSERT INTO chats (kind, title, dm_pair_key"):
            if "VALUES ('dm'" in s:
                pair_key, creator_uid, now_ms = str(args[0]), int(args[1]), int(args[2])
                for c in self.db.chats.values():
                    if c.get("dm_pair_key") == pair_key:
                        return c["id"]
                cid = self.db.next_chat_id
                self.db.next_chat_id += 1
                self.db.chats[cid] = {
                    "id": cid,
                    "kind": "dm",
                    "title": "",
                    "avatar_url": None,
                    "active_room_code": None,
                    "dm_pair_key": pair_key,
                    "creator_uid": creator_uid,
                    "created_at_ms": now_ms,
                    "updated_at_ms": now_ms,
                }
                return cid
            title, creator_uid, now_ms = str(args[0]), int(args[1]), int(args[2])
            cid = self.db.next_chat_id
            self.db.next_chat_id += 1
            self.db.chats[cid] = {
                "id": cid,
                "kind": "group",
                "title": title,
                "avatar_url": None,
                "active_room_code": None,
                "dm_pair_key": None,
                "creator_uid": creator_uid,
                "created_at_ms": now_ms,
                "updated_at_ms": now_ms,
            }
            return cid
        if s.startswith("SELECT COUNT(*) FROM chat_messages WHERE chat_id = $1 AND id > $2 AND sender_uid <> $3"):
            chat_id, last_read, uid = int(args[0]), int(args[1]), int(args[2])
            return sum(
                1
                for m in self.db.chat_messages
                if m["chat_id"] == chat_id and m["id"] > last_read and m["sender_uid"] != uid
            )
        if s.startswith("SELECT 1 FROM chat_members WHERE chat_id = $1 AND uid = $2"):
            return 1 if (int(args[0]), int(args[1])) in self.db.chat_members else None
        if s.startswith("SELECT role FROM chat_members WHERE chat_id = $1 AND uid = $2"):
            m = self.db.chat_members.get((int(args[0]), int(args[1])))
            return m["role"] if m else None
        if s.startswith("SELECT 1 FROM chat_messages WHERE id = $1 AND chat_id = $2"):
            mid, cid = int(args[0]), int(args[1])
            return 1 if any(m["id"] == mid and m["chat_id"] == cid for m in self.db.chat_messages) else None
        if s.startswith("INSERT INTO chat_messages"):
            chat_id, uid, kind, clean_text, att_json, rep_id, now_ms = (
                int(args[0]),
                int(args[1]),
                str(args[2]),
                str(args[3]),
                args[4],
                args[5],
                int(args[6]),
            )
            mid = self.db.next_msg_id
            self.db.next_msg_id += 1
            self.db.chat_messages.append(
                {
                    "id": mid,
                    "chat_id": chat_id,
                    "sender_uid": uid,
                    "kind": kind,
                    "text": clean_text,
                    "attachment_json": att_json,
                    "reply_to_message_id": int(rep_id) if rep_id is not None else None,
                    "created_at_ms": now_ms,
                }
            )
            return mid
        if s.startswith("SELECT kind FROM chats WHERE id = $1"):
            c = self.db.chats.get(int(args[0]))
            return c["kind"] if c else None
        raise AssertionError(f"Unhandled fetchval SQL: {s}")

    async def fetch(self, sql: str, *args: Any) -> list[dict[str, Any]]:
        s = " ".join(sql.split())
        if "FROM chat_members cm JOIN users u ON u.uid = cm.uid WHERE cm.chat_id = $1" in s:
            chat_id = int(args[0])
            rows = []
            for (cid, uid), m in self.db.chat_members.items():
                if cid == chat_id:
                    u = self.db.users[uid]
                    rows.append(
                        {
                            "uid": uid,
                            "role": m["role"],
                            "last_read_message_id": m["last_read_message_id"],
                            "login": u["login"],
                            "display_name": u["display_name"],
                            "handle": u["handle"],
                            "avatar_url": u["avatar_url"],
                        }
                    )
            return rows
        if s.startswith("SELECT c.id FROM chat_members cm JOIN chats c ON c.id = cm.chat_id WHERE cm.uid = $1"):
            uid = int(args[0])
            cids = [cid for (cid, m_uid) in self.db.chat_members if m_uid == uid]
            cids.sort(key=lambda cid: (self.db.chats[cid]["updated_at_ms"], cid), reverse=True)
            return [{"id": cid} for cid in cids]
        if "FROM chat_messages m JOIN users u ON u.uid = m.sender_uid" in s and "WHERE m.id = ANY" in s:
            rep_ids = set(int(x) for x in args[0])
            return [self._message_row(m) for m in self.db.chat_messages if m["id"] in rep_ids]
        if "FROM chat_message_reactions" in s:
            mids = set(int(x) for x in args[0])
            return [r for r in self.db.msg_reactions if r["message_id"] in mids]
        if "FROM play_events" in s:
            muids, tids = set(int(x) for x in args[0]), set(str(x) for x in args[1])
            return [{"uid": u, "track_id": t} for (u, t) in self.db.play_events if u in muids and t in tids]
        if "FROM chat_messages m JOIN users u ON u.uid = m.sender_uid" in s:
            chat_id = int(args[0])
            if "AND m.id < $2" in s:
                before_id, limit = int(args[1]), int(args[2])
                msgs = [m for m in self.db.chat_messages if m["chat_id"] == chat_id and m["id"] < before_id]
            else:
                limit = int(args[1])
                msgs = [m for m in self.db.chat_messages if m["chat_id"] == chat_id]
            msgs.sort(key=lambda x: x["id"], reverse=True)
            return [self._message_row(m) for m in msgs[:limit]]
        if s.startswith("SELECT uid FROM chat_members WHERE chat_id = $1 AND uid <> $2"):
            chat_id, my_uid = int(args[0]), int(args[1])
            return [{"uid": m_uid} for (cid, m_uid) in self.db.chat_members if cid == chat_id and m_uid != my_uid]
        if "AS friend_uid FROM friendships" in s:
            uid = int(args[0])
            out = []
            for (a, b), row in self.db.friendships.items():
                if row["status"] == "accepted" and (a == uid or b == uid):
                    out.append({"friend_uid": b if a == uid else a})
            return out
        raise AssertionError(f"Unhandled fetch SQL: {s}")


class _FakeAcquireCtx:
    def __init__(self, db: _FakeChatDb) -> None:
        self.db = db

    async def __aenter__(self) -> _FakeChatConn:
        return _FakeChatConn(self.db)

    async def __aexit__(self, exc_type, exc, tb) -> None:
        return None


class _FakeChatPool:
    def __init__(self, db: _FakeChatDb) -> None:
        self.db = db

    def acquire(self) -> _FakeAcquireCtx:
        return _FakeAcquireCtx(self.db)


def _reset_limiters() -> None:
    for lim in (auth_ip_limiter, public_ip_limiter, read_uid_limiter, write_ip_limiter, write_uid_limiter):
        lim._hits.clear()


def test_detect_image_mime_magic_bytes() -> None:
    assert detect_image_mime(b"\xff\xd8\xff\xe0" + b"0" * 32) == "image/jpeg"
    assert detect_image_mime(b"\x89PNG\r\n\x1a\n" + b"0" * 32) == "image/png"
    assert detect_image_mime(b"RIFF\x00\x00\x00\x00WEBP" + b"0" * 32) == "image/webp"
    assert detect_image_mime(b"<html>not image</html>") is None
    assert detect_image_mime(b"short") is None


def test_fcm_unconfigured_is_graceful_noop(monkeypatch) -> None:
    monkeypatch.delenv("FIREBASE_SERVICE_ACCOUNT_JSON", raising=False)
    monkeypatch.delenv("FIREBASE_SERVICE_ACCOUNT_FILE", raising=False)
    client = FcmClient()
    assert client.is_configured is False


def test_avatar_upload_fetch_and_delete(monkeypatch) -> None:
    _reset_limiters()
    monkeypatch.setenv("JWT_SECRET", "test-jwt-secret-key-for-platter-backend-tests-12345")
    db = _FakeChatDb()
    db.seed_user(101, "Dmitry", "dmitry")
    prev_pool = getattr(app.state, "pool", None)
    app.state.pool = _FakeChatPool(db)
    token = issue_jwt(101)[0]
    headers = {"Authorization": f"Bearer {token}"}
    try:
        client = TestClient(app)
        bad = client.post("/v1/friends/me/avatar", content=b"<html>nope</html>", headers=headers)
        assert bad.status_code == 400

        jpeg = b"\xff\xd8\xff\xe0" + b"\x00" * 64
        up = client.post("/v1/friends/me/avatar", content=jpeg, headers=headers)
        assert up.status_code == 200
        avatar_url = up.json()["avatar_url"]
        assert "/v1/avatars/101" in avatar_url

        got = client.get("/v1/avatars/101")
        assert got.status_code == 200
        assert got.headers["content-type"].startswith("image/jpeg")
        assert got.headers["x-content-type-options"] == "nosniff"
        assert got.content == jpeg

        deleted = client.delete("/v1/friends/me/avatar?fallback_url=https://avatars.yandex.net/test", headers=headers)
        assert deleted.status_code == 200
        assert deleted.json()["avatar_url"] == "https://avatars.yandex.net/test"
        assert client.get("/v1/avatars/101").status_code == 404
    finally:
        app.state.pool = prev_pool


def test_push_tokens_and_dm_group_chat_lifecycle(monkeypatch) -> None:
    _reset_limiters()
    monkeypatch.setenv("JWT_SECRET", "test-jwt-secret-key-for-platter-backend-tests-12345")
    db = _FakeChatDb()
    db.seed_user(101, "Alice", "alice")
    db.seed_user(202, "Bob", "bob")
    db.seed_user(303, "Charlie", "charlie")
    db.befriend(101, 202)
    # Note: 101 and 303 are NOT friends; 202 and 303 not needed here.
    prev_pool = getattr(app.state, "pool", None)
    app.state.pool = _FakeChatPool(db)
    h101 = {"Authorization": f"Bearer {issue_jwt(101)[0]}"}
    h202 = {"Authorization": f"Bearer {issue_jwt(202)[0]}"}
    try:
        client = TestClient(app)
        # Push token register & unregister
        reg = client.post(
            "/v1/push/register",
            json={"device_id": "dev-1", "fcm_token": "tok-" + "a" * 24, "platform": "android"},
            headers=h101,
        )
        assert reg.status_code == 200
        assert (101, "dev-1") in db.push_tokens
        unreg = client.request("DELETE", "/v1/push/register?device_id=dev-1", headers=h101)
        assert unreg.status_code == 200
        assert (101, "dev-1") not in db.push_tokens

        # DM requires friendship
        non_friend = client.post("/v1/chats/dm", json={"friend_uid": 303}, headers=h101)
        assert non_friend.status_code == 403

        # DM creation is idempotent
        dm1 = client.post("/v1/chats/dm", json={"friend_uid": 202}, headers=h101)
        assert dm1.status_code == 200
        dm_id = dm1.json()["id"]
        dm2 = client.post("/v1/chats/dm", json={"friend_uid": 101}, headers=h202)
        assert dm2.status_code == 200
        assert dm2.json()["id"] == dm_id

        # Send track attachment & text message from 101 -> unread count for 202 is 2
        m1 = client.post(
            f"/v1/chats/{dm_id}/messages",
            json={
                "text": "Зацени трек",
                "attachment": {
                    "type": "track",
                    "id": "track-99",
                    "title": "Supercut",
                    "subtitle": "Lorde",
                    "duration_ms": 277000,
                },
            },
            headers=h101,
        )
        assert m1.status_code == 200
        m2 = client.post(
            f"/v1/chats/{dm_id}/messages",
            json={
                "text": "",
                "attachment": {
                    "type": "playlist",
                    "id": "101_5",
                    "title": "Night Drive",
                    "owner_uid": 101,
                    "kind": 5,
                    "track_count": 14,
                },
            },
            headers=h101,
        )
        assert m2.status_code == 200
        last_mid = m2.json()["id"]

        bob_chats = client.get("/v1/chats", headers=h202).json()
        assert bob_chats[0]["unread_count"] == 2
        assert bob_chats[0]["last_message"]["attachment"]["type"] == "playlist"

        page = client.get(f"/v1/chats/{dm_id}/messages", headers=h202).json()
        assert len(page["messages"]) == 2
        assert client.post(
            f"/v1/chats/{dm_id}/read",
            json={"last_read_message_id": last_mid},
            headers=h202,
        ).status_code == 200
        assert client.get("/v1/chats", headers=h202).json()[0]["unread_count"] == 0

        # Group chat create & leave
        grp = client.post(
            "/v1/chats/group",
            json={"title": "Винил клуб", "member_uids": [202]},
            headers=h101,
        )
        assert grp.status_code == 200
        grp_id = grp.json()["id"]
        assert grp.json()["kind"] == "group"
        assert client.post(f"/v1/chats/{grp_id}/leave", headers=h202).status_code == 200
        assert client.post(f"/v1/chats/{dm_id}/leave", headers=h202).status_code == 400
    finally:
        app.state.pool = prev_pool


def test_chat_replies_reactions_listened_delete_and_group_admin(monkeypatch) -> None:
    _reset_limiters()
    monkeypatch.setenv("JWT_SECRET", "test-jwt-secret-key-for-platter-backend-tests-12345")
    db = _FakeChatDb()
    db.seed_user(101, "Alice", "alice")
    db.seed_user(202, "Bob", "bob")
    db.seed_user(303, "Charlie", "charlie")
    db.befriend(101, 202)
    db.befriend(101, 303)
    prev_pool = getattr(app.state, "pool", None)
    prev_rooms = getattr(app.state, "rooms", None)
    app.state.pool = _FakeChatPool(db)
    rooms = RoomManager()
    app.state.rooms = rooms
    h101 = {"Authorization": f"Bearer {issue_jwt(101)[0]}"}
    h202 = {"Authorization": f"Bearer {issue_jwt(202)[0]}"}
    try:
        client = TestClient(app)
        dm = client.post("/v1/chats/dm", json={"friend_uid": 202}, headers=h101).json()
        dm_id = dm["id"]

        # Track share initially unlistened; becomes listened after Bob has play_events row
        m_track = client.post(
            f"/v1/chats/{dm_id}/messages",
            json={
                "text": "",
                "attachment": {"type": "track", "id": "track-77", "title": "Green Light", "subtitle": "Lorde"},
            },
            headers=h101,
        ).json()
        page_before = client.get(f"/v1/chats/{dm_id}/messages", headers=h101).json()
        assert page_before["messages"][0]["listened"] is False

        db.play_events.append((202, "track-77"))
        page_after = client.get(f"/v1/chats/{dm_id}/messages", headers=h101).json()
        assert page_after["messages"][0]["listened"] is True
        assert page_after["messages"][0]["listened_by_uids"] == [202]

        # Reply & reactions & delete
        m_reply = client.post(
            f"/v1/chats/{dm_id}/messages",
            json={"text": "Топ!", "reply_to_message_id": m_track["id"]},
            headers=h202,
        )
        assert m_reply.status_code == 200
        assert m_reply.json()["reply_to"]["id"] == m_track["id"]

        react1 = client.post(
            f"/v1/chats/{dm_id}/messages/{m_track['id']}/react",
            json={"emoji": "🔥"},
            headers=h202,
        )
        assert react1.status_code == 200
        assert react1.json()[0]["emoji"] == "🔥"
        assert react1.json()[0]["reacted_by_me"] is True

        # Toggle off
        react2 = client.post(
            f"/v1/chats/{dm_id}/messages/{m_track['id']}/react",
            json={"emoji": "🔥"},
            headers=h202,
        )
        assert react2.status_code == 200
        assert react2.json() == []

        # Bob cannot delete Alice's DM message
        assert client.delete(f"/v1/chats/{dm_id}/messages/{m_track['id']}", headers=h202).status_code == 403
        # Alice deletes her message; reply preview cleanly detaches
        assert client.delete(f"/v1/chats/{dm_id}/messages/{m_track['id']}", headers=h101).status_code == 200
        remaining = client.get(f"/v1/chats/{dm_id}/messages", headers=h202).json()["messages"]
        assert len(remaining) == 1
        assert remaining[0]["reply_to"] is None

        # Group avatar, rename, add member, promote admin, kick member, room bind
        grp = client.post(
            "/v1/chats/group",
            json={"title": "Старое имя", "member_uids": [202]},
            headers=h101,
        ).json()
        gid = grp["id"]
        assert grp["my_role"] == "owner"

        png = b"\x89PNG\r\n\x1a\n" + b"\x00" * 32
        up_av = client.post(f"/v1/chats/{gid}/avatar", content=png, headers=h101)
        assert up_av.status_code == 200
        assert f"/v1/chats/{gid}/avatar" in up_av.json()["avatar_url"]
        got_av = client.get(f"/v1/chats/{gid}/avatar")
        assert got_av.status_code == 200 and got_av.content == png

        renamed = client.patch(f"/v1/chats/{gid}", json={"title": "Винил 2.0"}, headers=h101)
        assert renamed.status_code == 200 and renamed.json()["title"] == "Винил 2.0"

        added = client.post(f"/v1/chats/{gid}/members", json={"member_uids": [303]}, headers=h101)
        assert added.status_code == 200 and added.json()["members_count"] == 3

        assert client.patch(f"/v1/chats/{gid}/members/202/role", json={"role": "admin"}, headers=h101).status_code == 200
        assert client.delete(f"/v1/chats/{gid}/members/303", headers=h202).status_code == 200

        room_res = client.post(
            "/v1/rooms",
            json={"device_id": "d101", "nickname": "Alice"},
            headers=h101,
        ).json()
        bound = client.post(
            f"/v1/chats/{gid}/room",
            json={"room_code": room_res["code"]},
            headers=h202,
        )
        assert bound.status_code == 200
        assert bound.json()["active_room_code"] == room_res["code"]

        # Chat image upload, fetch & message sending + reply fallback
        img_up = client.post(f"/v1/chats/{dm_id}/images", content=png, headers=h101)
        assert img_up.status_code == 200
        up_json = img_up.json()
        assert up_json["content_type"] == "image/png"
        img_got = client.get(f"/v1/chats/{dm_id}/images/{up_json['image_id']}")
        assert img_got.status_code == 200 and img_got.content == png
        img_msg = client.post(
            f"/v1/chats/{dm_id}/messages",
            json={
                "text": "",
                "attachment": {
                    "type": "image",
                    "id": up_json["image_id"],
                    "title": "Фото",
                    "image_url": up_json["image_url"],
                },
            },
            headers=h101,
        )
        assert img_msg.status_code == 200
        assert img_msg.json()["kind"] == "image"
        assert img_msg.json()["attachment"]["image_url"] == up_json["image_url"]

        # Register push token deduplication across device_id changes
        tok = "fcm_tok_shared_123456"
        assert client.post("/v1/push/register", json={"device_id": "d_old", "fcm_token": tok}, headers=h101).status_code == 200
        assert client.post("/v1/push/register", json={"device_id": "d_new", "fcm_token": tok}, headers=h101).status_code == 200
        matching = [k for k, v in db.push_tokens.items() if v["fcm_token"] == tok]
        assert matching == [(101, "d_new")]
    finally:
        app.state.pool = prev_pool
        app.state.rooms = prev_rooms


def test_sync_hub_room_online_unification() -> None:
    hub = UserPlaybackSyncHub()
    in_room = {777}
    hub.set_room_online_checker(lambda uid: uid in in_room)
    assert hub.is_uid_online(777) is True
    assert hub.is_uid_online(888) is False


def test_fcm_data_only_payload_and_token_dedup(monkeypatch: Any) -> None:
    import asyncio
    from app import fcm as fcm_mod

    monkeypatch.setenv(
        "FIREBASE_SERVICE_ACCOUNT_JSON",
        json.dumps({"project_id": "proj1", "client_email": "a@b.c", "private_key": "k"}),
    )
    client_inst = FcmClient()
    captured: list[dict[str, Any]] = []

    class _FakeResp:
        status_code = 200
        text = "{}"

    class _FakeAsyncClient:
        async def __aenter__(self) -> "_FakeAsyncClient":
            return self

        async def __aexit__(self, exc_type, exc, tb) -> None:
            return None

        async def post(self, url: str, json: dict[str, Any] | None = None, headers: Any = None, timeout: float = 0.0):
            if json is not None:
                captured.append(json)
            return _FakeResp()

    async def _fake_tok(self, c):
        return "tok123"

    class _FakeFcmConn:
        async def fetch(self, sql: str, *args: Any):
            assert "DISTINCT ON (fcm_token)" in sql
            return [{"device_id": "d1", "fcm_token": "tok_dup_123456"}]

        async def execute(self, sql: str, *args: Any):
            return "DELETE 0"

    class _FakeFcmCtx:
        async def __aenter__(self):
            return _FakeFcmConn()

        async def __aexit__(self, exc_type, exc, tb):
            return None

    class _FakeFcmPool:
        def acquire(self, timeout: float = 5.0):
            return _FakeFcmCtx()

    monkeypatch.setattr(fcm_mod.httpx, "AsyncClient", _FakeAsyncClient)
    monkeypatch.setattr(FcmClient, "_get_access_token", _fake_tok)

    sent = asyncio.run(
        client_inst.send_push_to_uids(
            _FakeFcmPool(),  # type: ignore[arg-type]
            [101],
            title="Alice",
            body="Привет",
            channel_id="platter_chat",
            data={"deep_link": "platter://chat/5", "event_id": "chat:5:99"},
        )
    )
    assert sent == 1
    assert len(captured) == 1
    msg = captured[0]["message"]
    assert "notification" not in msg
    assert "notification" not in msg["android"]
    assert msg["android"]["priority"] == "HIGH"
    assert msg["data"]["deep_link"] == "platter://chat/5"
    assert msg["data"]["event_id"] == "chat:5:99"
    assert msg["data"]["title"] == "Alice"
