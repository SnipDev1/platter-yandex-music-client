from __future__ import annotations

import os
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
from app.lyrics_service import (
    clean_whisper_segments,
    is_valid_audio_header,
    sanitize_lyrics_text,
)
from app.main import app
from app.rate_limit import (
    asr_ip_limiter,
    asr_uid_limiter,
    lyrics_publish_limiter,
    read_uid_limiter,
    write_ip_limiter,
    write_uid_limiter,
)


class _FakeTx:
    async def __aenter__(self) -> _FakeTx:
        return self

    async def __aexit__(self, exc_type, exc, tb) -> None:
        return None


class _FakeLyricsConn:
    def __init__(self, state: dict[str, Any]) -> None:
        self.s = state

    def transaction(self) -> _FakeTx:
        return _FakeTx()

    async def fetchval(self, sql: str, *args: Any) -> Any:
        if "COUNT(*) FROM custom_lyrics_entries" in sql:
            return sum(1 for e in self.s["custom"].values() if e["track_id"] == args[0])
        if "SELECT custom_entry_id FROM user_track_lyrics" in sql:
            row = self.s["user"].get((args[0], args[1]))
            return row["custom_entry_id"] if row and row["mode"] == "custom_ref" else None
        if "COUNT(*) FROM lyrics_asr_jobs WHERE owner_uid" in sql:
            return sum(
                1
                for j in self.s["jobs"].values()
                if j["owner_uid"] == args[0] and j["status"] in ("uploading", "queued", "processing")
            )
        if "COUNT(*) FROM lyrics_asr_jobs WHERE status IN" in sql:
            return sum(1 for j in self.s["jobs"].values() if j["status"] in ("queued", "processing"))
        return None

    async def fetch(self, sql: str, *args: Any) -> list[dict[str, Any]]:
        if "FROM lyrics_asr_jobs" in sql and "DELETE" in sql:
            return []
        if "FROM custom_lyrics_entries c" in sql:
            tid, uid = args[0], args[1]
            rows = []
            for e in self.s["custom"].values():
                if e["track_id"] != tid:
                    continue
                v = self.s["votes"].get((e["id"], uid), 0)
                rows.append(
                    {
                        **e,
                        "display_name": f"User{e['author_uid']}",
                        "login": f"u{e['author_uid']}",
                        "handle": f"h{e['author_uid']}",
                        "avatar_url": None,
                        "my_vote": v,
                    },
                )
            rows.sort(key=lambda r: (r["score"], r["upvotes"], r["updated_at_ms"]), reverse=True)
            return rows
        if "FROM lyrics_asr_jobs" in sql and "duration_ms, processing_ms" in sql:
            return []
        if "SELECT status, duration_ms, progress_pct" in sql:
            return []
        return []

    async def fetchrow(self, sql: str, *args: Any) -> dict[str, Any] | None:
        if "FROM shared_track_lyrics" in sql:
            return self.s["shared"].get(str(args[0]))
        if "FROM user_track_lyrics u" in sql:
            uid, tid = args[0], args[1]
            row = self.s["user"].get((uid, tid))
            if not row:
                return None
            c = self.s["custom"].get(row["custom_entry_id"]) if row["custom_entry_id"] else None
            return {
                **row,
                "c_is_synced": c["is_synced"] if c else None,
                "c_lines_text": c["lines_text"] if c else None,
                "c_full_text": c["full_text"] if c else None,
                "c_updated_at_ms": c["updated_at_ms"] if c else None,
                "c_author_uid": c["author_uid"] if c else None,
                "display_name": f"User{c['author_uid']}" if c else None,
                "login": f"u{c['author_uid']}" if c else None,
                "handle": f"h{c['author_uid']}" if c else None,
            }
        if "INSERT INTO custom_lyrics_entries" in sql:
            tid, author_uid, is_synced, lines_json, full_text, note, now_ms = args
            for e in self.s["custom"].values():
                if e["track_id"] == tid and e["author_uid"] == author_uid:
                    e.update(
                        is_synced=is_synced,
                        lines_text=lines_json,
                        full_text=full_text,
                        note=note,
                        updated_at_ms=now_ms,
                    )
                    return e
            eid = self.s["next_id"]
            self.s["next_id"] += 1
            e = {
                "id": eid,
                "track_id": tid,
                "author_uid": author_uid,
                "is_synced": is_synced,
                "lines_text": lines_json,
                "full_text": full_text,
                "note": note,
                "upvotes": 0,
                "downvotes": 0,
                "score": 0,
                "created_at_ms": now_ms,
                "updated_at_ms": now_ms,
            }
            self.s["custom"][eid] = e
            return e
        if "SELECT display_name, login, handle, avatar_url FROM users" in sql:
            uid = args[0]
            return {"display_name": f"User{uid}", "login": f"u{uid}", "handle": f"h{uid}", "avatar_url": None}
        if "FROM custom_lyrics_entries c" in sql and "WHERE c.id = $1 AND c.track_id = $2" in sql:
            e = self.s["custom"].get(args[0])
            if not e or e["track_id"] != args[1]:
                return None
            return {
                **e,
                "display_name": f"User{e['author_uid']}",
                "login": f"u{e['author_uid']}",
                "handle": f"h{e['author_uid']}",
            }
        if "SELECT id, author_uid FROM custom_lyrics_entries WHERE id = $1" in sql:
            e = self.s["custom"].get(args[0])
            if not e:
                return None
            if len(args) > 1 and e["track_id"] != args[1]:
                return None
            return e
        if "COUNT(*) FILTER (WHERE vote = 1)" in sql:
            eid = args[0]
            up = sum(1 for (id_, _), v in self.s["votes"].items() if id_ == eid and v == 1)
            dn = sum(1 for (id_, _), v in self.s["votes"].items() if id_ == eid and v == -1)
            return {"up_cnt": up, "down_cnt": dn}
        if "INSERT INTO lyrics_asr_jobs" in sql:
            job_id, tid, uid, is_private, audio_path, dur_ms, total_chunks, total_bytes, now_ms = args
            j = {
                "job_id": job_id,
                "track_id": tid,
                "owner_uid": uid,
                "is_private": is_private,
                "status": "uploading",
                "audio_path": audio_path,
                "duration_ms": dur_ms,
                "total_chunks": total_chunks,
                "received_chunks": 0,
                "total_bytes": total_bytes,
                "progress_pct": 0,
                "error_message": None,
                "result_lines_text": "[]",
                "result_language": None,
                "created_at_ms": now_ms,
                "updated_at_ms": now_ms,
            }
            self.s["jobs"][job_id] = j
            return j
        if "FROM lyrics_asr_jobs" in sql and "WHERE track_id = $1" in sql:
            return None
        if "FROM lyrics_asr_jobs" in sql and "WHERE job_id = $1" in sql:
            return self.s["jobs"].get(args[0])
        if "UPDATE lyrics_asr_jobs" in sql and "SET status = 'queued'" in sql:
            j = self.s["jobs"][args[0]]
            j["status"] = "queued"
            j["updated_at_ms"] = args[1]
            return j
        if "SELECT COUNT(*) AS cnt FROM lyrics_asr_jobs" in sql:
            return {"cnt": sum(1 for j in self.s["jobs"].values() if j["status"] in ("queued", "processing"))}
        return None

    async def execute(self, sql: str, *args: Any) -> str:
        if "INSERT INTO shared_track_lyrics" in sql:
            tid, is_synced, lines_json, full_text, source, model, language, uid, now_ms = args
            self.s["shared"][str(tid)] = {
                "track_id": str(tid),
                "is_synced": bool(is_synced),
                "lines_text": lines_json,
                "full_text": full_text,
                "source": source,
                "model": model,
                "language": language,
                "contributor_uid": uid,
                "updated_at_ms": now_ms,
            }
        elif "INSERT INTO user_track_lyrics" in sql and "'custom_ref'" in sql:
            uid, tid, entry_id, now_ms = args
            self.s["user"][(uid, tid)] = {
                "mode": "custom_ref",
                "custom_entry_id": entry_id,
                "is_synced": False,
                "lines_text": "[]",
                "full_text": "",
                "updated_at_ms": now_ms,
            }
        elif "INSERT INTO user_track_lyrics" in sql:
            uid, tid, is_synced, lines_json, full_text, now_ms = args
            self.s["user"][(uid, tid)] = {
                "mode": "personal",
                "custom_entry_id": None,
                "is_synced": is_synced,
                "lines_text": lines_json,
                "full_text": full_text,
                "updated_at_ms": now_ms,
            }
        elif "DELETE FROM user_track_lyrics" in sql:
            self.s["user"].pop((args[0], args[1]), None)
        elif "DELETE FROM custom_lyrics_entries" in sql:
            self.s["custom"].pop(args[0], None)
        elif "INSERT INTO custom_lyrics_votes" in sql:
            eid, uid, vote, _ = args
            self.s["votes"][(eid, uid)] = vote
        elif "DELETE FROM custom_lyrics_votes" in sql:
            self.s["votes"].pop((args[0], args[1]), None)
        elif "UPDATE custom_lyrics_entries" in sql:
            eid, up, dn, score = args
            self.s["custom"][eid].update(upvotes=up, downvotes=dn, score=score)
        elif "SET received_chunks" in sql:
            j = self.s["jobs"][args[0]]
            j["received_chunks"] = args[1]
            j["updated_at_ms"] = args[2]
        elif "SET status = 'cancelled'" in sql:
            j = self.s["jobs"][args[0]]
            j["status"] = "cancelled"
            j["audio_path"] = None
        return "OK"


class _Acquire:
    def __init__(self, state: dict[str, Any]) -> None:
        self._state = state

    async def __aenter__(self) -> _FakeLyricsConn:
        return _FakeLyricsConn(self._state)

    async def __aexit__(self, exc_type, exc, tb) -> None:
        return None


class _FakePool:
    def __init__(self) -> None:
        self.state: dict[str, Any] = {
            "shared": {},
            "user": {},
            "custom": {},
            "votes": {},
            "jobs": {},
            "next_id": 1,
        }

    def acquire(self, timeout: float = 5.0) -> _Acquire:
        return _Acquire(self.state)


def _reset_limiters() -> None:
    for lim in (
        read_uid_limiter,
        write_ip_limiter,
        write_uid_limiter,
        asr_ip_limiter,
        asr_uid_limiter,
        lyrics_publish_limiter,
    ):
        lim._hits.clear()


def _auth(uid: int) -> dict[str, str]:
    tok, _ = issue_jwt(uid)
    return {"Authorization": f"Bearer {tok}"}


def test_sanitization_and_audio_header_validation() -> None:
    dirty = "hi\x00\u202eevil\x07\nthere"
    assert sanitize_lyrics_text(dirty) == "hievil\nthere"
    assert is_valid_audio_header(b"ID3\x03\x00\x00\x00\x00")
    assert is_valid_audio_header(b"fLaC\x00\x00\x00\x22")
    assert is_valid_audio_header(b"\x00\x00\x00\x18ftypM4A ")
    assert not is_valid_audio_header(b"<html>not audio</html>")
    cleaned = clean_whisper_segments([(0, "[музыка]"), (1000, "la"), (2000, "la"), (3000, "la"), (4000, "ok")])
    assert [c.text for c in cleaned] == ["la", "la", "ok"]


def test_shared_lyrics_anti_poisoning_and_custom_lyrics_flow(monkeypatch) -> None:
    _reset_limiters()
    monkeypatch.setenv("JWT_SECRET", "test-secret-key-for-lyrics-123456")
    app.state.pool = _FakePool()
    client = TestClient(app, raise_server_exceptions=True)

    h1 = _auth(1001)
    h2 = _auth(2002)

    # Anti-poisoning: PUT /v1/lyrics rejects whisper/yandex
    r_bad_src = client.put(
        "/v1/lyrics/999",
        headers=h1,
        json={"is_synced": False, "full_text": "spoof", "source": "whisper"},
    )
    assert r_bad_src.status_code == 422

    # Valid lrclib cache works
    r_lrc = client.put(
        "/v1/lyrics/999",
        headers=h1,
        json={"is_synced": True, "lines": [{"time_ms": 1000, "text": "lrclib line"}], "source": "lrclib"},
    )
    assert r_lrc.status_code == 200
    assert r_lrc.json()["source"] == "lrclib"

    # Publish custom lyrics by user 1001
    r_pub = client.post(
        "/v1/lyrics/999/custom",
        headers=h1,
        json={
            "is_synced": True,
            "lines": [{"time_ms": 500, "text": "custom\u202e v1"}],
            "note": "Fixed chorus",
        },
    )
    assert r_pub.status_code == 200
    eid = r_pub.json()["id"]
    assert "\u202e" not in r_pub.json()["lines"][0]["text"]

    # Self-vote rejected
    assert client.post(f"/v1/lyrics/custom/{eid}/vote", headers=h1, json={"vote": 1}).status_code == 400

    # User 2002 upvotes and applies entry
    r_vote = client.post(f"/v1/lyrics/custom/{eid}/vote", headers=h2, json={"vote": 1})
    assert r_vote.status_code == 200
    assert r_vote.json()["score"] == 1

    r_apply = client.put("/v1/lyrics/me/999", headers=h2, json={"custom_entry_id": eid})
    assert r_apply.status_code == 200
    assert r_apply.json()["origin"] == "custom"

    # Effective GET for user 2002 returns custom entry
    r_eff = client.get("/v1/lyrics/999", headers=h2)
    assert r_eff.status_code == 200
    assert r_eff.json()["origin"] == "custom"
    assert r_eff.json()["custom_count"] == 1

    # User 2002 cannot delete user 1001's entry
    assert client.delete(f"/v1/lyrics/999/custom/{eid}", headers=h2).status_code == 403

    # User 2002 resets to original (lrclib)
    assert client.delete("/v1/lyrics/me/999", headers=h2).status_code == 200
    assert client.get("/v1/lyrics/999", headers=h2).json()["origin"] == "shared"

    # Local tracks cannot be published
    r_local_pub = client.post(
        "/v1/lyrics/local_abc/custom",
        headers=h1,
        json={"is_synced": False, "full_text": "nope"},
    )
    assert r_local_pub.status_code == 400


def test_asr_chunk_magic_bytes_and_privacy(monkeypatch, tmp_path) -> None:
    _reset_limiters()
    monkeypatch.setenv("JWT_SECRET", "test-secret-key-for-lyrics-123456")
    monkeypatch.setattr("app.lyrics_service.ASR_QUEUE_DIR", str(tmp_path))
    app.state.pool = _FakePool()
    client = TestClient(app, raise_server_exceptions=True)

    h1 = _auth(1001)
    h2 = _auth(2002)

    r_init = client.post(
        "/v1/lyrics/asr/jobs/init",
        headers=h1,
        json={"track_id": "local_demo1", "duration_ms": 120000, "total_chunks": 1, "total_bytes": 32},
    )
    assert r_init.status_code == 200
    jid = r_init.json()["job_id"]
    assert r_init.json()["is_private"] is True

    # Non-audio payload rejected
    r_bad = client.put(f"/v1/lyrics/asr/jobs/{jid}/chunks/0", headers=h1, content=b"<html>evil</html>000000000000000")
    assert r_bad.status_code == 415

    # Valid MP3 header accepted and committed
    r_ok = client.put(f"/v1/lyrics/asr/jobs/{jid}/chunks/0", headers=h1, content=b"ID3\x03\x00\x00\x00" + b"\x00" * 25)
    assert r_ok.status_code == 200
    r_commit = client.post(f"/v1/lyrics/asr/jobs/{jid}/commit", headers=h1)
    assert r_commit.status_code == 200
    assert r_commit.json()["status"] == "queued"
    assert r_commit.json()["eta_seconds"] > 0

    # Other user cannot inspect private local_* job
    assert client.get(f"/v1/lyrics/asr/jobs/{jid}", headers=h2).status_code == 404
    assert client.get(f"/v1/lyrics/asr/jobs/{jid}", headers=h1).status_code == 200

    # Cancel cleans up file
    assert client.delete(f"/v1/lyrics/asr/jobs/{jid}", headers=h1).status_code == 200
    assert not os.path.exists(tmp_path / f"{jid}.bin")


def test_parse_groq_transcription_response() -> None:
    from app.whisper_worker import parse_groq_transcription_response

    lines, lang = parse_groq_transcription_response(
        {
            "language": "Russian",
            "segments": [
                {"start": 0.0, "text": " [музыка] "},
                {"start": 1.25, "text": " Привет\u202e мир "},
                {"start": 3.5, "text": "Вторая строка"},
            ],
        },
    )
    assert lang == "Russian"
    assert lines == [
        {"time_ms": 1250, "text": "Привет мир"},
        {"time_ms": 3500, "text": "Вторая строка"},
    ]

    plain_lines, plain_lang = parse_groq_transcription_response({"language": "en", "text": "Hello world"})
    assert plain_lang == "en"
    assert plain_lines == [{"time_ms": 0, "text": "Hello world"}]


def test_load_groq_api_keys_dedup_and_order() -> None:
    from app.whisper_worker import load_groq_api_keys

    keys = load_groq_api_keys("k1", "k2, k1; k3\n k2  k4")
    assert keys == ["k1", "k2", "k3", "k4"]
    assert load_groq_api_keys("", " , ; ") == []


def test_groq_key_failover_on_429_and_stickiness(monkeypatch) -> None:
    import asyncio
    from app import whisper_worker

    calls: list[str] = []

    def fake_post(mp3_path: str, api_key: str):
        calls.append(api_key)
        if api_key == "key1":
            return 429, None, "1800"
        return 200, {"text": "ok", "segments": []}, ""

    async def fail_sleep(_delay: float) -> None:
        raise AssertionError("Should not sleep when failover key succeeds")

    monkeypatch.setattr(whisper_worker, "_post_groq_sync", fake_post)
    monkeypatch.setattr(whisper_worker.asyncio, "sleep", fail_sleep)
    pool = whisper_worker._GroqKeyPool(["key1", "key2"])

    res1 = asyncio.run(whisper_worker._call_groq_transcribe(None, "dummy.mp3", key_pool=pool))
    assert res1 == {"text": "ok", "segments": []}
    assert calls == ["key1", "key2"]

    calls.clear()
    res2 = asyncio.run(whisper_worker._call_groq_transcribe(None, "dummy.mp3", key_pool=pool))
    assert res2 == {"text": "ok", "segments": []}
    assert calls == ["key2"]


def test_groq_key_failover_all_exhausted_long_cooldown(monkeypatch) -> None:
    import asyncio
    import pytest
    from app import whisper_worker

    def fake_post(mp3_path: str, api_key: str):
        return 429, None, "3600"

    async def fail_sleep(_delay: float) -> None:
        raise AssertionError("Should not sleep on long cooldown")

    monkeypatch.setattr(whisper_worker, "_post_groq_sync", fake_post)
    monkeypatch.setattr(whisper_worker.asyncio, "sleep", fail_sleep)
    pool = whisper_worker._GroqKeyPool(["key1", "key2"])

    with pytest.raises(RuntimeError, match="all keys exhausted"):
        asyncio.run(whisper_worker._call_groq_transcribe(None, "dummy.mp3", key_pool=pool))


def test_groq_key_failover_on_401(monkeypatch) -> None:
    import asyncio
    from app import whisper_worker

    calls: list[str] = []

    def fake_post(mp3_path: str, api_key: str):
        calls.append(api_key)
        if api_key == "key1":
            return 401, None, ""
        return 200, {"text": "ok", "segments": []}, ""

    monkeypatch.setattr(whisper_worker, "_post_groq_sync", fake_post)
    pool = whisper_worker._GroqKeyPool(["key1", "key2"])

    res = asyncio.run(whisper_worker._call_groq_transcribe(None, "dummy.mp3", key_pool=pool))
    assert res == {"text": "ok", "segments": []}
    assert calls == ["key1", "key2"]
