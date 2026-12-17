from __future__ import annotations

from datetime import datetime, timezone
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

import pytest
from fastapi.testclient import TestClient
from pydantic import ValidationError

from app.auth import issue_jwt
from app.friends import (
    build_friend_wave_seeds,
    compute_taste_compatibility,
    filter_friend_playlists,
    render_friend_landing_html,
)
from app.main import app
from app.models import (
    ArtistStatsOut,
    FriendPlaylistOut,
    FriendPrivacyModel,
    FriendProfileUpdateRequest,
    FriendReactRequest,
)
from app.rate_limit import auth_ip_limiter, public_ip_limiter, read_uid_limiter, write_ip_limiter, write_uid_limiter
from app.rooms import RoomManager


class _FakeUniqueViolationError(Exception):
    sqlstate = "23505"


_FakeUniqueViolationError.__name__ = "UniqueViolationError"


class _FakeTx:
    async def __aenter__(self) -> _FakeTx:
        return self

    async def __aexit__(self, exc_type, exc, tb) -> None:
        return None


class _FakeConn:
    def __init__(self, db: _FakeFriendsDb) -> None:
        self.db = db

    def transaction(self) -> _FakeTx:
        return _FakeTx()

    async def execute(self, sql: str, *args: Any) -> str:
        s = " ".join(sql.split())
        if s.startswith("INSERT INTO users (uid, login"):
            uid, now_ms = int(args[0]), int(args[1])
            if uid not in self.db.users:
                self.db.users[uid] = {
                    "uid": uid,
                    "login": "",
                    "display_name": "",
                    "handle": None,
                    "friend_code": "",
                    "avatar_url": None,
                    "privacy_json": "{}",
                    "playlists_json": "[]",
                    "last_seen_at_ms": now_ms,
                }
            return "INSERT 0 1"
        if s.startswith("INSERT INTO friendships"):
            a, b, req, now_ms = int(args[0]), int(args[1]), int(args[2]), int(args[3])
            self.db.friendships[(a, b)] = {
                "uid_a": a,
                "uid_b": b,
                "status": "pending",
                "requester_uid": req,
                "created_at_ms": now_ms,
                "updated_at_ms": now_ms,
            }
            return "INSERT 0 1"
        if s.startswith("UPDATE friendships SET status = 'accepted'"):
            a, b, now_ms = int(args[0]), int(args[1]), int(args[2])
            if (a, b) in self.db.friendships:
                self.db.friendships[(a, b)]["status"] = "accepted"
                self.db.friendships[(a, b)]["updated_at_ms"] = now_ms
            return "UPDATE 1"
        if s.startswith("DELETE FROM friendships WHERE uid_a = $1 AND uid_b = $2 AND status = 'pending'"):
            a, b = int(args[0]), int(args[1])
            row = self.db.friendships.get((a, b))
            if row and row["status"] == "pending":
                del self.db.friendships[(a, b)]
            return "DELETE"
        if s.startswith("DELETE FROM friendships WHERE uid_a = $1 AND uid_b = $2"):
            self.db.friendships.pop((int(args[0]), int(args[1])), None)
            return "DELETE"
        if s.startswith("DELETE FROM friend_inbox_items"):
            return "DELETE 0"
        if s.startswith("UPDATE friend_inbox_items SET read_at_ms"):
            to_uid, now_ms = int(args[0]), int(args[1])
            for item in self.db.inbox:
                if item["to_uid"] == to_uid and item["read_at_ms"] is None:
                    item["read_at_ms"] = now_ms
            return "UPDATE"
        if s.startswith("DELETE FROM track_comments WHERE id = $1"):
            cid = int(args[0])
            self.db.comments = [c for c in self.db.comments if c["id"] != cid]
            return "DELETE"
        raise AssertionError(f"Unhandled execute SQL in fake DB: {s}")

    async def fetchrow(self, sql: str, *args: Any) -> dict[str, Any] | None:
        s = " ".join(sql.split())
        if "FROM users WHERE uid = $1" in s:
            return self._user_row(self.db.users.get(int(args[0])))
        if "UPDATE users SET friend_code = COALESCE" in s:
            uid, code, default_name = int(args[0]), str(args[1]), str(args[2])
            u = self.db.users[uid]
            if not u["friend_code"]:
                u["friend_code"] = code
            if u["display_name"] == "":
                u["display_name"] = default_name
            return self._user_row(u)
        if "UPDATE users SET display_name = $2" in s:
            uid, name, handle, avatar, privacy, playlists, now_ms = args
            uid = int(uid)
            if handle is not None:
                for other_uid, u in self.db.users.items():
                    if other_uid != uid and u["handle"] and u["handle"].lower() == str(handle).lower():
                        raise _FakeUniqueViolationError("duplicate handle")
            u = self.db.users[uid]
            u["display_name"] = str(name)
            u["handle"] = handle
            u["avatar_url"] = avatar
            u["privacy_json"] = str(privacy)
            u["playlists_json"] = str(playlists)
            u["last_seen_at_ms"] = int(now_ms)
            return self._user_row(u)
        if "FROM users WHERE friend_code = $1" in s and "uid <>" not in s:
            code = str(args[0])
            for u in self.db.users.values():
                if u["friend_code"] == code:
                    return dict(u)
            return None
        if "FROM users WHERE friend_code = $1 AND uid <> $2" in s:
            code, my_uid = str(args[0]), int(args[1])
            for u in self.db.users.values():
                if u["friend_code"] == code and u["uid"] != my_uid:
                    return dict(u)
            return None
        if "SELECT uid FROM users WHERE uid <> $1" in s and "friend_code = $2" in s:
            my_uid, code_q, handle_q = int(args[0]), str(args[1]), str(args[2])
            for u in self.db.users.values():
                if u["uid"] == my_uid:
                    continue
                if u["friend_code"] == code_q:
                    return {"uid": u["uid"]}
                priv = json.loads(u["privacy_json"] or "{}")
                if u["handle"] and u["handle"].lower() == handle_q and priv.get("searchable_by_handle", True):
                    return {"uid": u["uid"]}
            return None
        if "SELECT status, requester_uid FROM friendships" in s:
            return self.db.friendships.get((int(args[0]), int(args[1])))
        if "UPDATE friendships SET status = 'accepted'" in s:
            a, b, req, now_ms = int(args[0]), int(args[1]), int(args[2]), int(args[3])
            row = self.db.friendships.get((a, b))
            if row and row["status"] == "pending" and row["requester_uid"] == req:
                row["status"] = "accepted"
                row["updated_at_ms"] = now_ms
                return {"status": "accepted"}
            return None
        if "FROM playback_states WHERE uid = $1" in s:
            return None
        if "SELECT author_uid FROM track_comments" in s:
            cid, tid = int(args[0]), str(args[1])
            for c in self.db.comments:
                if c["id"] == cid and c["track_id"] == tid:
                    return {"author_uid": c["author_uid"]}
            return None
        raise AssertionError(f"Unhandled fetchrow SQL in fake DB: {s}")

    async def fetchval(self, sql: str, *args: Any) -> Any:
        s = " ".join(sql.split())
        if s.startswith("SELECT 1 FROM users WHERE friend_code"):
            code = str(args[0])
            return 1 if any(u["friend_code"] == code for u in self.db.users.values()) else None
        if s.startswith("SELECT 1 FROM users WHERE uid = $1"):
            return 1 if int(args[0]) in self.db.users else None
        if s.startswith("SELECT status FROM friendships WHERE uid_a = $1 AND uid_b = $2"):
            row = self.db.friendships.get((int(args[0]), int(args[1])))
            return row["status"] if row else None
        if s.startswith("SELECT COUNT(*) FROM friendships"):
            uid = int(args[0])
            return sum(1 for a, b in self.db.friendships if a == uid or b == uid)
        if s.startswith("SELECT COUNT(*) FROM friend_inbox_items"):
            uid = int(args[0])
            return sum(1 for i in self.db.inbox if i["to_uid"] == uid and i["read_at_ms"] is None)
        if s.startswith("SELECT privacy_json::text FROM users WHERE uid = $1"):
            u = self.db.users.get(int(args[0]))
            return u["privacy_json"] if u else "{}"
        if s.startswith("INSERT INTO friend_inbox_items"):
            from_uid, to_uid, kind, payload_json, created_at_ms = args
            self.db.inbox_seq += 1
            item = {
                "id": self.db.inbox_seq,
                "from_uid": int(from_uid),
                "to_uid": int(to_uid),
                "kind": str(kind),
                "payload_text": str(payload_json),
                "created_at_ms": int(created_at_ms),
                "read_at_ms": None,
            }
            self.db.inbox.insert(0, item)
            return item["id"]
        if s.startswith("INSERT INTO track_comments"):
            tid, author_uid, body, track_title, track_artists, cover_uri, created_at_ms = args
            self.db.comment_seq += 1
            item = {
                "id": self.db.comment_seq,
                "track_id": str(tid),
                "author_uid": int(author_uid),
                "body": str(body),
                "track_title": str(track_title),
                "track_artists": str(track_artists),
                "cover_uri": cover_uri,
                "created_at_ms": int(created_at_ms),
            }
            self.db.comments.insert(0, item)
            return item["id"]
        raise AssertionError(f"Unhandled fetchval SQL in fake DB: {s}")

    async def fetch(self, sql: str, *args: Any) -> list[dict[str, Any]]:
        s = " ".join(sql.split())
        if "AS friend_uid FROM friendships" in s:
            my_uid = int(args[0])
            out = []
            for (a, b), row in self.db.friendships.items():
                if row["status"] == "accepted" and (a == my_uid or b == my_uid):
                    out.append({"friend_uid": b if a == my_uid else a})
            return out
        if "LOWER(handle) LIKE $2" in s:
            my_uid, like_pat = int(args[0]), str(args[1])
            prefix = like_pat[:-1].replace("\\%", "%").replace("\\_", "_").replace("\\\\", "\\")
            out = []
            for u in self.db.users.values():
                if u["uid"] == my_uid or not u["handle"]:
                    continue
                priv = json.loads(u["privacy_json"] or "{}")
                if not priv.get("searchable_by_handle", True):
                    continue
                if u["handle"].lower().startswith(prefix):
                    out.append(dict(u))
            return out
        if "FROM friendships WHERE (uid_a = $1 AND uid_b = ANY" in s:
            my_uid, others = int(args[0]), set(int(x) for x in args[1])
            out = []
            for (a, b), row in self.db.friendships.items():
                if (a == my_uid and b in others) or (b == my_uid and a in others):
                    out.append(dict(row))
            return out
        if "FROM friendships f JOIN users u" in s:
            my_uid = int(args[0])
            out = []
            for (a, b), row in self.db.friendships.items():
                if a != my_uid and b != my_uid:
                    continue
                other_uid = b if a == my_uid else a
                u = self._user_row(self.db.users[other_uid])
                assert u is not None
                out.append({**row, **u})
            return out
        if "FROM playback_states WHERE uid = ANY" in s:
            return []
        if "FROM friend_inbox_items i JOIN users u" in s:
            uid = int(args[0])
            out = []
            for item in self.db.inbox:
                if item["to_uid"] != uid:
                    continue
                u = self.db.users[item["from_uid"]]
                out.append(
                    {
                        **item,
                        "login": u["login"],
                        "display_name": u["display_name"],
                        "handle": u["handle"],
                        "avatar_url": u["avatar_url"],
                    }
                )
            return out
        if "FROM track_comments c JOIN users u" in s:
            tid = str(args[0])
            visible = set(int(x) for x in args[1])
            out = []
            for c in self.db.comments:
                if c["track_id"] != tid or c["author_uid"] not in visible:
                    continue
                u = self.db.users[c["author_uid"]]
                out.append(
                    {
                        **c,
                        "login": u["login"],
                        "display_name": u["display_name"],
                        "handle": u["handle"],
                        "avatar_url": u["avatar_url"],
                    }
                )
            return out
        raise AssertionError(f"Unhandled fetch SQL in fake DB: {s}")

    @staticmethod
    def _user_row(u: dict[str, Any] | None) -> dict[str, Any] | None:
        if u is None:
            return None
        return {
            **u,
            "privacy_text": u["privacy_json"],
            "playlists_text": u["playlists_json"],
        }


class _AcquireCtx:
    def __init__(self, db: _FakeFriendsDb) -> None:
        self.db = db

    async def __aenter__(self) -> _FakeConn:
        return _FakeConn(self.db)

    async def __aexit__(self, exc_type, exc, tb) -> None:
        return None


class _FakeFriendsDb:
    def __init__(self) -> None:
        self.users: dict[int, dict[str, Any]] = {}
        self.friendships: dict[tuple[int, int], dict[str, Any]] = {}
        self.inbox: list[dict[str, Any]] = []
        self.inbox_seq = 0
        self.comments: list[dict[str, Any]] = []
        self.comment_seq = 0

    def acquire(self) -> _AcquireCtx:
        return _AcquireCtx(self)

    async def close(self) -> None:
        pass


def _jwt(uid: int) -> str:
    now_sec = int(datetime.now(timezone.utc).timestamp())
    tok, _ = issue_jwt(uid, secret="s" * 64, now_sec=now_sec)
    return tok


def _auth(uid: int) -> dict[str, str]:
    return {"Authorization": f"Bearer {_jwt(uid)}"}


@pytest.fixture
def friends_env(monkeypatch: pytest.MonkeyPatch):
    monkeypatch.setenv("JWT_SECRET", "s" * 64)
    for lim in (auth_ip_limiter, write_ip_limiter, write_uid_limiter, read_uid_limiter, public_ip_limiter):
        lim._hits.clear()
    db = _FakeFriendsDb()

    async def _fake_pool():
        return db

    async def _empty_summary(pool, uid: int, tz_name=None):
        return None

    monkeypatch.setattr("app.main.create_db_pool", _fake_pool)
    monkeypatch.setattr("app.friends.load_user_summary", _empty_summary)
    app.state.rooms = RoomManager()
    with TestClient(app) as client:
        yield client, db


def test_friend_pure_helpers_and_validators() -> None:
    # Handle & emoji validators
    upd = FriendProfileUpdateRequest(display_name=" Alice ", handle="@alice_99")
    assert upd.display_name == "Alice"
    assert upd.handle == "alice_99"
    with pytest.raises(ValidationError):
        FriendProfileUpdateRequest(handle="ab")  # too short
    with pytest.raises(ValidationError):
        FriendReactRequest(emoji="💩", track_title="Test")
    ok_react = FriendReactRequest(emoji="🔥", track_title="Track")
    assert ok_react.emoji == "🔥"

    # Taste compatibility
    my_artists = [ArtistStatsOut(artist_id=1, name="A", weighted_streams=10.0, monthly_buckets=[])]
    fr_artists = [
        ArtistStatsOut(artist_id=1, name="A", weighted_streams=8.0, monthly_buckets=[]),
        ArtistStatsOut(artist_id=2, name="B", weighted_streams=6.0, monthly_buckets=[]),
    ]
    pct, common, common_tracks = compute_taste_compatibility(
        my_artists, fr_artists, {"t1", "t2"}, {"t2", "t3"}
    )
    assert pct > 50
    assert [a.artist_id for a in common] == [1]
    assert common_tracks == 1

    # Playlist filtering & friend wave seeds respecting hidden_playlist_kinds
    playlists = [
        FriendPlaylistOut(kind=3, owner_uid=20, title="Likes", is_likes=True),
        FriendPlaylistOut(kind=1001, owner_uid=20, title="Night"),
    ]
    priv = FriendPrivacyModel(show_playlists=True, hidden_playlist_kinds=[3])
    visible = filter_friend_playlists(playlists, priv)
    assert [p.kind for p in visible] == [1001]

    seeds = build_friend_wave_seeds(20, priv, fr_artists, ["t9"], playlists)
    assert "playlist:20_3" not in seeds
    assert "artist:1" in seeds
    assert "track:t9" in seeds
    assert build_friend_wave_seeds(20, FriendPrivacyModel(allow_wave=False), fr_artists, ["t9"], playlists) == []

    # HTML escape on /f/{code} landing page
    html_body = render_friend_landing_html("AB12CD34", True, '<script>alert("x")</script>', "evil<h>")
    assert '<script>alert("x")</script>' not in html_body
    assert "&lt;script&gt;alert" in html_body
    assert "evil&lt;h&gt;" in html_body


def test_friends_end_to_end_requests_privacy_search_and_inbox(friends_env) -> None:
    client, db = friends_env

    # Create Alice (101) & Bob (202)
    r_alice = client.patch(
        "/v1/friends/me",
        headers=_auth(101),
        json={"display_name": "Alice", "handle": "@alice_music"},
    )
    assert r_alice.status_code == 200
    alice_code = r_alice.json()["friend_code"]

    r_bob = client.patch(
        "/v1/friends/me",
        headers=_auth(202),
        json={
            "display_name": "Bob",
            "handle": "bob_vinyl",
            "playlists": [
                {"kind": 3, "owner_uid": 202, "title": "Bob Likes", "is_likes": True},
                {"kind": 1002, "owner_uid": 202, "title": "Bob Jazz", "is_likes": False},
            ],
        },
    )
    assert r_bob.status_code == 200
    bob_code = r_bob.json()["friend_code"]

    # Handle uniqueness -> 409 handle_taken
    r_conflict = client.patch(
        "/v1/friends/me",
        headers=_auth(202),
        json={"handle": "ALICE_MUSIC"},
    )
    assert r_conflict.status_code == 409
    assert r_conflict.json()["detail"] == "handle_taken"

    # Search privacy: disable searchable_by_handle on Bob -> handle hidden, friend_code still works
    assert client.patch(
        "/v1/friends/me",
        headers=_auth(202),
        json={"privacy": {"searchable_by_handle": False}},
    ).status_code == 200
    assert client.get("/v1/friends/search?q=bob_vinyl", headers=_auth(101)).json() == []
    code_hits = client.get(f"/v1/friends/search?q={bob_code}", headers=_auth(101)).json()
    assert len(code_hits) == 1 and code_hits[0]["uid"] == 202

    # Send request & test mutual auto-accept with Charlie (303)
    client.get("/v1/friends/me", headers=_auth(303))
    # Cannot add self
    assert client.post(
        "/v1/friends/requests", headers=_auth(101), json={"target_uid": 101}
    ).status_code == 400
    assert alice_code != bob_code
    r_req = client.post("/v1/friends/requests", headers=_auth(101), json={"query": bob_code})
    assert r_req.status_code == 200 and r_req.json()["status"] == "pending"

    # Mutual request auto-accepts without manual /accept
    r_mutual = client.post("/v1/friends/requests", headers=_auth(202), json={"query": "@alice_music"})
    assert r_mutual.status_code == 200 and r_mutual.json()["status"] == "accepted"

    # Bob updates privacy: hides playlists & dislikes room invites & hides kind 3
    assert client.patch(
        "/v1/friends/me",
        headers=_auth(202),
        json={
            "privacy": {
                "show_now_playing": False,
                "show_stats": False,
                "show_playlists": True,
                "allow_wave": False,
                "allow_room_invites": False,
                "searchable_by_handle": False,
                "hidden_playlist_kinds": [3],
            }
        },
    ).status_code == 200

    prof = client.get("/v1/friends/202/profile", headers=_auth(101)).json()
    assert prof["can_see_stats"] is False
    assert prof["can_play_wave"] is False
    assert prof["can_invite_room"] is False
    assert [p["kind"] for p in prof["playlists"]] == [1002]
    assert prof["wave_seeds"] == []

    # Room invite blocked (403) when allow_room_invites is False
    r_inv_blocked = client.post(
        "/v1/friends/202/invite-room",
        headers=_auth(101),
        json={"room_code": "ROOM12"},
    )
    assert r_inv_blocked.status_code == 403

    # Track share + reaction -> inbox + read
    assert client.post(
        "/v1/friends/202/share-track",
        headers=_auth(101),
        json={"track": {"id": "777", "title": "Song", "artists": "Artist"}, "message": "Check this"},
    ).status_code == 200
    assert client.post(
        "/v1/friends/202/react",
        headers=_auth(101),
        json={"emoji": "🔥", "track_id": "777", "track_title": "Song"},
    ).status_code == 200

    inbox = client.get("/v1/friends/inbox", headers=_auth(202)).json()
    assert inbox["unread_count"] == 2
    assert len(inbox["items"]) == 2
    assert client.post("/v1/friends/inbox/read", headers=_auth(202)).status_code == 200
    assert client.get("/v1/friends/inbox", headers=_auth(202)).json()["unread_count"] == 0

    # Landing page /f/{code} returns 200 when found and 404 when missing
    assert client.get(f"/f/{alice_code}").status_code == 200
    assert client.get("/f/ZZZZ9999").status_code == 404

    # Remove friend deletes friendship
    assert client.delete("/v1/friends/202", headers=_auth(101)).status_code == 200
    assert client.get("/v1/friends", headers=_auth(101)).json()["friends"] == []


def test_common_liked_tracks_and_playlist_uuid_in_friend_profile(friends_env: tuple[TestClient, _FakeFriendsDb]) -> None:
    client, _db = friends_env
    client.get("/v1/friends/me", headers=_auth(101))
    # Seed playlists with Likes (kind=3) + custom playlist UUID & track_ids
    alice_prof = client.patch(
        "/v1/friends/me",
        headers=_auth(101),
        json={
            "display_name": "Alice",
            "playlists": [
                {"kind": 3, "owner_uid": 101, "title": "Мне нравится", "is_likes": True, "track_ids": ["11", "22", "33"]},
            ],
        },
    )
    assert alice_prof.status_code == 200
    bob_prof = client.patch(
        "/v1/friends/me",
        headers=_auth(202),
        json={
            "display_name": "Bob",
            "playlists": [
                {"kind": 3, "owner_uid": 202, "title": "Мне нравится", "is_likes": True, "track_ids": ["22", "44", "11"]},
                {
                    "kind": 1005,
                    "owner_uid": 202,
                    "title": "Synth",
                    "playlist_uuid": "uuid-synth-1",
                    "track_ids": ["77", "88"],
                },
            ],
        },
    )
    assert bob_prof.status_code == 200
    bob_code = bob_prof.json()["friend_code"]
    assert client.post("/v1/friends/requests", headers=_auth(101), json={"query": bob_code}).status_code == 200
    assert client.post("/v1/friends/requests/101/accept", headers=_auth(202)).status_code == 200

    prof = client.get("/v1/friends/202/profile", headers=_auth(101)).json()
    assert [c["track_id"] for c in prof["common_tracks"]] == ["11", "22"]
    assert all(c["reason"] == "liked" for c in prof["common_tracks"])
    synth = next(p for p in prof["playlists"] if p["kind"] == 1005)
    assert synth["playlist_uuid"] == "uuid-synth-1"
    assert synth["track_ids"] == ["77", "88"]


def test_friend_reactions_expanded_and_public_user_profile(friends_env: tuple[TestClient, _FakeFriendsDb]) -> None:
    client, _db = friends_env
    me_101 = client.get("/v1/friends/me", headers=_auth(101)).json()
    me_202 = client.get("/v1/friends/me", headers=_auth(202)).json()
    assert me_101["uid"] == 101 and me_202["uid"] == 202

    # Before friendship, /v1/users/202/profile succeeds and exposes status='none'
    pub = client.get("/v1/users/202/profile", headers=_auth(101))
    assert pub.status_code == 200
    assert pub.json()["friendship_status"] == "none"

    # Send request -> outgoing for 101, incoming for 202
    assert client.post("/v1/friends/requests", headers=_auth(101), json={"query": me_202["friend_code"]}).status_code == 200
    assert client.get("/v1/users/202/profile", headers=_auth(101)).json()["friendship_status"] == "outgoing"
    assert client.get("/v1/users/101/profile", headers=_auth(202)).json()["friendship_status"] == "incoming"

    # Accept -> accepted & newly allowed emojis (e.g. 🤯, ⚡) work
    assert client.post("/v1/friends/requests/101/accept", headers=_auth(202)).status_code == 200
    assert client.get("/v1/users/202/profile", headers=_auth(101)).json()["friendship_status"] == "accepted"
    assert client.post("/v1/friends/202/react", headers=_auth(101), json={"emoji": "🤯", "track_id": "1"}).status_code == 200
    assert client.post("/v1/friends/202/react", headers=_auth(101), json={"emoji": "⚡", "track_id": "1"}).status_code == 200

    # Profile also includes top_albums list field
    prof = client.get("/v1/friends/202/profile", headers=_auth(101))
    assert prof.status_code == 200
    assert "top_albums" in prof.json()


def test_track_comments_friends_visibility_and_no_reaction_fcm(
    friends_env: tuple[TestClient, _FakeFriendsDb],
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    client, _db = friends_env
    me_202 = client.get("/v1/friends/me", headers=_auth(202)).json()
    client.patch("/v1/friends/me", headers=_auth(101), json={"display_name": "Alice"})
    client.patch("/v1/friends/me", headers=_auth(202), json={"display_name": "Bob"})
    client.patch("/v1/friends/me", headers=_auth(303), json={"display_name": "Stranger"})
    assert client.post("/v1/friends/requests", headers=_auth(101), json={"query": me_202["friend_code"]}).status_code == 200
    assert client.post("/v1/friends/requests/101/accept", headers=_auth(202)).status_code == 200

    fcm_calls: list[dict[str, Any]] = []
    monkeypatch.setattr("app.main._schedule_fcm", lambda *args, **kwargs: fcm_calls.append({"args": args, "kwargs": kwargs}))

    # Reaction goes to inbox without FCM shade push
    assert client.post(
        "/v1/friends/202/react",
        headers=_auth(101),
        json={"emoji": "🔥", "track_id": "tr_9", "track_title": "Winter"},
    ).status_code == 200
    assert fcm_calls == []

    # Friend posts comment -> friend sees it & receives inbox entry; stranger does NOT see it
    r_post = client.post(
        "/v1/tracks/tr_9/comments",
        headers=_auth(101),
        json={"body": "Классный бит!", "track_title": "Winter", "track_artists": "Band"},
    )
    assert r_post.status_code == 200
    cid = r_post.json()["id"]
    assert fcm_calls == []

    bob_comments = client.get("/v1/tracks/tr_9/comments", headers=_auth(202)).json()["comments"]
    assert len(bob_comments) == 1 and bob_comments[0]["body"] == "Классный бит!" and bob_comments[0]["can_delete"] is False
    stranger_comments = client.get("/v1/tracks/tr_9/comments", headers=_auth(303)).json()["comments"]
    assert stranger_comments == []

    bob_inbox = client.get("/v1/friends/inbox", headers=_auth(202)).json()["items"]
    assert any(it["kind"] == "track_comment" and it["track_id"] == "tr_9" and it["message"] == "Классный бит!" for it in bob_inbox)

    # Non-author cannot delete; author can delete
    assert client.delete(f"/v1/tracks/tr_9/comments/{cid}", headers=_auth(202)).status_code == 403
    assert client.delete(f"/v1/tracks/tr_9/comments/{cid}", headers=_auth(101)).status_code == 200
    assert client.get("/v1/tracks/tr_9/comments", headers=_auth(202)).json()["comments"] == []
