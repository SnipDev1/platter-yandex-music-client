from __future__ import annotations

import hashlib
from contextlib import asynccontextmanager
from typing import Any

from fastapi.testclient import TestClient

from app.auth import issue_jwt
from app.main import app
from app.rate_limit import public_ip_limiter, read_uid_limiter, write_ip_limiter, write_uid_limiter


class _FakeTx:
    async def __aenter__(self) -> None:
        return None

    async def __aexit__(self, *args: object) -> bool:
        return False


class _FakeConn:
    def __init__(self, db: "_FakeMediaDb") -> None:
        self.db = db

    def transaction(self) -> _FakeTx:
        return _FakeTx()

    async def execute(self, sql: str, *args: Any) -> str:
        s = " ".join(sql.split())
        if s.startswith("INSERT INTO users"):
            return "INSERT 0 1"
        if s.startswith("INSERT INTO uploaded_track_uploads"):
            (
                upload_id,
                owner_uid,
                sha256,
                title,
                artists,
                album_title,
                duration_ms,
                total_chunks,
                total_bytes,
                staging_path,
                created_at_ms,
            ) = args
            self.db.uploads[upload_id] = {
                "upload_id": upload_id,
                "owner_uid": owner_uid,
                "sha256": sha256,
                "title": title,
                "artists": artists,
                "album_title": album_title,
                "duration_ms": duration_ms,
                "total_chunks": total_chunks,
                "received_chunks": 0,
                "total_bytes": total_bytes,
                "staging_path": staging_path,
                "cover_staging_path": None,
                "cover_ext": None,
                "created_at_ms": created_at_ms,
                "updated_at_ms": created_at_ms,
            }
            return "INSERT 0 1"
        if s.startswith("UPDATE uploaded_track_uploads SET received_chunks"):
            upload_id, recv, updated_ms = args
            self.db.uploads[upload_id]["received_chunks"] = recv
            self.db.uploads[upload_id]["updated_at_ms"] = updated_ms
            return "UPDATE 1"
        if s.startswith("UPDATE uploaded_track_uploads SET cover_staging_path"):
            upload_id, path, ext, updated_ms = args
            self.db.uploads[upload_id]["cover_staging_path"] = path
            self.db.uploads[upload_id]["cover_ext"] = ext
            self.db.uploads[upload_id]["updated_at_ms"] = updated_ms
            return "UPDATE 1"
        if s.startswith("DELETE FROM uploaded_track_uploads WHERE upload_id"):
            self.db.uploads.pop(args[0], None)
            return "DELETE 1"
        if s.startswith("UPDATE playlist_uploaded_tracks SET position = position + 1"):
            pkey, pos, tid = args
            for (k, t), row in self.db.playlist_tracks.items():
                if k == pkey and row["position"] >= pos and t != tid:
                    row["position"] += 1
            return "UPDATE"
        if s.startswith("INSERT INTO playlist_uploaded_tracks"):
            pkey, owner_uid, tid, pos, added_at_ms = args
            self.db.playlist_tracks[(pkey, tid)] = {
                "playlist_key": pkey,
                "owner_uid": owner_uid,
                "track_id": tid,
                "position": pos,
                "added_at_ms": added_at_ms,
            }
            return "INSERT 0 1"
        if s.startswith("DELETE FROM playlist_uploaded_tracks WHERE playlist_key = $1 AND track_id = $2"):
            self.db.playlist_tracks.pop((args[0], args[1]), None)
            return "DELETE 1"
        if s.startswith("UPDATE playlist_uploaded_tracks SET position = $3"):
            pkey, tid, pos = args
            row = self.db.playlist_tracks.get((pkey, tid))
            if row:
                row["position"] = pos
            return "UPDATE 1"
        return "OK"

    async def fetchval(self, sql: str, *args: Any) -> Any:
        s = " ".join(sql.split())
        if s.startswith("SELECT 1 FROM uploaded_tracks"):
            return 1 if args[0] in self.db.tracks else None
        if s.startswith("SELECT owner_uid FROM playlist_uploaded_tracks"):
            for (k, _), row in self.db.playlist_tracks.items():
                if k == args[0]:
                    return row["owner_uid"]
            return None
        return None

    async def fetchrow(self, sql: str, *args: Any) -> dict[str, Any] | None:
        s = " ".join(sql.split())
        if "FROM uploaded_tracks WHERE owner_uid = $1 AND sha256 = $2" in s:
            uid, sha = args
            for row in self.db.tracks.values():
                if row["owner_uid"] == uid and row["sha256"] == sha:
                    return row
            return None
        if "COUNT(*) AS cnt" in s and "FROM uploaded_tracks" in s:
            uid = args[0]
            owned = [r for r in self.db.tracks.values() if r["owner_uid"] == uid]
            return {"cnt": len(owned), "bytes": sum(r["size_bytes"] for r in owned)}
        if "FROM uploaded_track_uploads WHERE upload_id = $1" in s:
            return self.db.uploads.get(args[0])
        if s.startswith("INSERT INTO uploaded_tracks"):
            (
                track_id,
                owner_uid,
                sha256,
                title,
                artists,
                album_title,
                duration_ms,
                codec,
                mime_type,
                size_bytes,
                audio_path,
                cover_path,
                cover_mime,
                created_at_ms,
            ) = args
            row = {
                "track_id": track_id,
                "owner_uid": owner_uid,
                "sha256": sha256,
                "title": title,
                "artists": artists,
                "album_title": album_title,
                "duration_ms": duration_ms,
                "codec": codec,
                "mime_type": mime_type,
                "size_bytes": size_bytes,
                "audio_path": audio_path,
                "cover_path": cover_path,
                "cover_mime": cover_mime,
                "created_at_ms": created_at_ms,
            }
            self.db.tracks[track_id] = row
            return row
        if "FROM uploaded_tracks WHERE track_id = $1" in s:
            return self.db.tracks.get(args[0])
        if "SELECT owner_uid FROM playlist_uploaded_tracks WHERE playlist_key = $1 AND track_id = $2" in s:
            return self.db.playlist_tracks.get((args[0], args[1]))
        return None

    async def fetch(self, sql: str, *args: Any) -> list[dict[str, Any]]:
        s = " ".join(sql.split())
        if s.startswith("DELETE FROM uploaded_track_uploads"):
            return []
        if "FROM uploaded_tracks WHERE track_id = ANY" in s:
            wanted = set(args[0])
            return [r for tid, r in self.db.tracks.items() if tid in wanted]
        if "FROM playlist_uploaded_tracks p" in s:
            pkey = args[0]
            rows = []
            for (k, tid), p_row in self.db.playlist_tracks.items():
                if k == pkey and tid in self.db.tracks:
                    t = self.db.tracks[tid]
                    rows.append({**t, "position": p_row["position"], "added_at_ms": p_row["added_at_ms"]})
            rows.sort(key=lambda r: (r["position"], -r["added_at_ms"]))
            return rows
        return []


class _FakeMediaDb:
    def __init__(self) -> None:
        self.uploads: dict[str, dict[str, Any]] = {}
        self.tracks: dict[str, dict[str, Any]] = {}
        self.playlist_tracks: dict[tuple[str, str], dict[str, Any]] = {}

    @asynccontextmanager
    async def acquire(self, timeout: float = 5.0):
        yield _FakeConn(self)


def _reset_limiters() -> None:
    for lim in (public_ip_limiter, read_uid_limiter, write_ip_limiter, write_uid_limiter):
        lim._hits.clear()


def _auth(uid: int) -> dict[str, str]:
    token, _ = issue_jwt(uid)
    return {"Authorization": f"Bearer {token}"}


def test_media_upload_dedup_range_stream_and_playlist_overlay(monkeypatch, tmp_path) -> None:
    _reset_limiters()
    monkeypatch.setenv("JWT_SECRET", "test-secret-key-for-media-uploads-123456")
    monkeypatch.setattr("app.media_service.MEDIA_STORAGE_DIR", str(tmp_path))
    app.state.pool = _FakeMediaDb()
    client = TestClient(app, raise_server_exceptions=True)

    h1 = _auth(1001)
    h2 = _auth(2002)

    mp3_bytes = b"ID3\x03\x00\x00\x00\x00\x00\x00" + b"\xaa\xbb\xcc\xdd" * 20
    sha = hashlib.sha256(mp3_bytes).hexdigest()
    jpg_bytes = b"\xff\xd8\xff\xe0\x00\x10JFIF" + b"\x00" * 32

    r_init = client.post(
        "/v1/media/uploads/init",
        headers=h1,
        json={
            "sha256": sha,
            "title": "My Track",
            "artists": "Me",
            "duration_ms": 180000,
            "total_chunks": 1,
            "total_bytes": len(mp3_bytes),
        },
    )
    assert r_init.status_code == 200
    upload_id = r_init.json()["upload_id"]

    # Reject non-audio chunk 0
    bad_chunk = client.put(f"/v1/media/uploads/{upload_id}/chunks/0", headers=h1, content=b"<html>nope</html>" + b"0" * 20)
    assert bad_chunk.status_code == 415

    # Upload real audio + cover
    ok_chunk = client.put(f"/v1/media/uploads/{upload_id}/chunks/0", headers=h1, content=mp3_bytes)
    assert ok_chunk.status_code == 200
    ok_cover = client.put(f"/v1/media/uploads/{upload_id}/cover", headers=h1, content=jpg_bytes)
    assert ok_cover.status_code == 200

    r_commit = client.post(f"/v1/media/uploads/{upload_id}/commit", headers=h1)
    assert r_commit.status_code == 200
    track = r_commit.json()
    tid = track["track_id"]
    assert tid.startswith("up_")
    assert track["cover_url"] == f"/v1/media/tracks/{tid}/cover"

    # Dedup on identical sha256 for same owner
    r_dup = client.post(
        "/v1/media/uploads/init",
        headers=h1,
        json={
            "sha256": sha,
            "title": "My Track Copy",
            "artists": "Me",
            "duration_ms": 180000,
            "total_chunks": 1,
            "total_bytes": len(mp3_bytes),
        },
    )
    assert r_dup.status_code == 200
    assert r_dup.json()["status"] == "already_exists"
    assert r_dup.json()["track"]["track_id"] == tid

    # Friend (uid 2002) can hydrate metadata, fetch signed stream URL, and Range-stream audio
    r_batch = client.post("/v1/media/tracks/batch", headers=h2, json={"track_ids": [tid]})
    assert r_batch.status_code == 200
    assert len(r_batch.json()["tracks"]) == 1

    r_stream_info = client.get(f"/v1/media/tracks/{tid}/stream-url", headers=h2)
    assert r_stream_info.status_code == 200
    stream_url = r_stream_info.json()["url"]

    # Bad sig rejected
    assert client.get(f"/v1/media/tracks/{tid}/audio?exp=9999999999&sig={'0'*64}").status_code == 403

    # Range 206 streaming
    r_range = client.get(stream_url, headers={"Range": "bytes=0-15"})
    assert r_range.status_code == 206
    assert r_range.headers["content-range"] == f"bytes 0-15/{len(mp3_bytes)}"
    assert r_range.content == mp3_bytes[:16]

    # Full stream 200
    r_full = client.get(stream_url)
    assert r_full.status_code == 200
    assert r_full.content == mp3_bytes

    # Cover endpoint
    r_cov = client.get(f"/v1/media/tracks/{tid}/cover")
    assert r_cov.status_code == 200
    assert r_cov.content == jpg_bytes

    # Playlist overlay attach / list / reorder / detach + owner guard
    pkey = "ym:1001:1005"
    assert client.post(f"/v1/media/playlists/{pkey}/tracks", headers=h2, json={"track_id": tid, "position": 0}).status_code == 403
    r_att = client.post(f"/v1/media/playlists/{pkey}/tracks", headers=h1, json={"track_id": tid, "position": 2})
    assert r_att.status_code == 200
    assert len(r_att.json()["items"]) == 1
    assert r_att.json()["items"][0]["position"] == 2

    r_list = client.get(f"/v1/media/playlists/{pkey}/tracks", headers=h2)
    assert r_list.status_code == 200
    assert r_list.json()["items"][0]["track"]["track_id"] == tid

    r_ord = client.put(f"/v1/media/playlists/{pkey}/tracks/order", headers=h1, json={"items": [{"track_id": tid, "position": 0}]})
    assert r_ord.status_code == 200
    assert r_ord.json()["items"][0]["position"] == 0

    r_del = client.delete(f"/v1/media/playlists/{pkey}/tracks/{tid}", headers=h1)
    assert r_del.status_code == 200
    assert r_del.json()["items"] == []
