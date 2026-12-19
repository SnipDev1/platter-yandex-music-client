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
from app.main import app
from app.rate_limit import read_uid_limiter, write_ip_limiter, write_uid_limiter


class _FakeTx:
    async def __aenter__(self) -> _FakeTx:
        return self

    async def __aexit__(self, exc_type, exc, tb) -> None:
        return None


class _FakeLyricsConn:
    def __init__(self, rows: dict[str, dict[str, Any]]) -> None:
        self._rows = rows

    def transaction(self) -> _FakeTx:
        return _FakeTx()

    async def fetchrow(self, sql: str, *args: Any) -> dict[str, Any] | None:
        if "FROM shared_track_lyrics" in sql:
            return self._rows.get(str(args[0]))
        return None

    async def execute(self, sql: str, *args: Any) -> str:
        if "INSERT INTO shared_track_lyrics" in sql:
            (
                track_id,
                is_synced,
                lines_json,
                full_text,
                source,
                model,
                language,
                contributor_uid,
                updated_at_ms,
            ) = args
            self._rows[str(track_id)] = {
                "track_id": str(track_id),
                "is_synced": bool(is_synced),
                "lines_text": lines_json,
                "full_text": full_text,
                "source": source,
                "model": model,
                "language": language,
                "contributor_uid": contributor_uid,
                "updated_at_ms": updated_at_ms,
            }
        return "OK"


class _Acquire:
    def __init__(self, conn: _FakeLyricsConn) -> None:
        self._conn = conn

    async def __aenter__(self) -> _FakeLyricsConn:
        return self._conn

    async def __aexit__(self, exc_type, exc, tb) -> None:
        return None


class _FakeLyricsPool:
    def __init__(self) -> None:
        self.rows: dict[str, dict[str, Any]] = {}

    def acquire(self, timeout: float = 5.0) -> _Acquire:
        return _Acquire(_FakeLyricsConn(self.rows))


def _auth_header(uid: int = 1001) -> dict[str, str]:
    token, _ = issue_jwt(uid)
    return {"Authorization": f"Bearer {token}"}


def test_shared_lyrics_rejects_local_and_enforces_priority(monkeypatch) -> None:
    read_uid_limiter._hits.clear()
    write_ip_limiter._hits.clear()
    write_uid_limiter._hits.clear()
    monkeypatch.setenv("JWT_SECRET", "test-secret-key-for-lyrics-123456")
    pool = _FakeLyricsPool()
    app.state.pool = pool

    client = TestClient(app, raise_server_exceptions=True)
    if True:
        headers = _auth_header(1001)

        # GET local_* always returns exists=False without hitting DB
        r_local_get = client.get("/v1/lyrics/local_12345", headers=headers)
        assert r_local_get.status_code == 200
        assert r_local_get.json()["exists"] is False

        # PUT local_* is rejected
        r_local_put = client.put(
            "/v1/lyrics/local_12345",
            headers=headers,
            json={"is_synced": False, "full_text": "hello", "source": "whisper"},
        )
        assert r_local_put.status_code == 400

        # Empty lyrics rejected with 422
        r_empty = client.put(
            "/v1/lyrics/999",
            headers=headers,
            json={"is_synced": True, "lines": [], "full_text": "", "source": "whisper"},
        )
        assert r_empty.status_code == 422

        # Upload whisper lyrics
        r1 = client.put(
            "/v1/lyrics/999",
            headers=headers,
            json={
                "is_synced": True,
                "lines": [{"time_ms": 1000, "text": "whisper line"}],
                "full_text": "",
                "source": "whisper",
                "model": "small",
            },
        )
        assert r1.status_code == 200
        assert r1.json()["source"] == "whisper"

        # Upgrade to lrclib
        r2 = client.put(
            "/v1/lyrics/999",
            headers=headers,
            json={
                "is_synced": True,
                "lines": [{"time_ms": 1000, "text": "lrclib line"}],
                "full_text": "",
                "source": "lrclib",
            },
        )
        assert r2.status_code == 200
        assert r2.json()["source"] == "lrclib"
        assert r2.json()["lines"][0]["text"] == "lrclib line"

        # Whisper must NOT overwrite lrclib
        r3 = client.put(
            "/v1/lyrics/999",
            headers=headers,
            json={
                "is_synced": True,
                "lines": [{"time_ms": 1000, "text": "worse whisper"}],
                "full_text": "",
                "source": "whisper",
            },
        )
        assert r3.status_code == 200
        assert r3.json()["source"] == "lrclib"
        assert r3.json()["lines"][0]["text"] == "lrclib line"

        # GET returns the stored lrclib entry
        r_get = client.get("/v1/lyrics/999", headers=headers)
        assert r_get.status_code == 200
        body = r_get.json()
        assert body["exists"] is True
        assert body["source"] == "lrclib"
        assert json.loads(pool.rows["999"]["lines_text"])[0]["text"] == "lrclib line"
