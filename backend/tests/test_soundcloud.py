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

import httpx
import pytest
from fastapi.testclient import TestClient

os.environ.setdefault("JWT_SECRET", "platter-test-secret-0123456789abcdef0123456789abcdef")

from app.auth import SC_UID_BASE, issue_jwt, sign_relay_url, verify_relay_url
from app.main import app
from app.models import ArtistRefIn, PlayEventIn
from app.rate_limit import (
    auth_ip_limiter,
    public_ip_limiter,
    read_uid_limiter,
    sc_image_limiter,
    sc_media_ip_limiter,
    sc_proxy_uid_limiter,
    write_ip_limiter,
    write_uid_limiter,
)
from app.soundcloud_relay import _safe_sc_headers, is_allowed_soundcloud_url, rewrite_hls_playlist


class _FakeTx:
    async def __aenter__(self) -> _FakeTx:
        return self

    async def __aexit__(self, exc_type, exc, tb) -> None:
        return None


class _FakeIdentityConn:
    def __init__(self, db: _FakeIdentityDb) -> None:
        self.db = db

    def transaction(self) -> _FakeTx:
        return _FakeTx()

    async def execute(self, sql: str, *args: Any) -> str:
        s = " ".join(sql.split())
        if s.startswith("INSERT INTO users "):
            uid, login, now_ms = int(args[0]), str(args[1]), int(args[2])
            existing = self.db.users.get(uid)
            if existing is None:
                self.db.users[uid] = {"uid": uid, "login": login, "last_seen_at_ms": now_ms}
            else:
                if login:
                    existing["login"] = login
                existing["last_seen_at_ms"] = now_ms
            return "INSERT 0 1"
        if s.startswith("INSERT INTO provider_identities "):
            prov, puid, platter_uid, login, now_ms = (
                str(args[0]),
                str(args[1]),
                int(args[2]),
                args[3],
                int(args[4]),
            )
            key = (prov, puid)
            cur = self.db.identities.get(key)
            if cur is None:
                self.db.identities[key] = {
                    "provider": prov,
                    "provider_uid": puid,
                    "platter_uid": platter_uid,
                    "login": login,
                    "linked_at_ms": now_ms,
                }
            elif cur["platter_uid"] == platter_uid and login:
                cur["login"] = login
            return "INSERT 0 1"
        if s.startswith("DELETE FROM provider_identities WHERE platter_uid = $1 AND provider = $2"):
            platter_uid, prov = int(args[0]), str(args[1])
            for k in [k for k, v in self.db.identities.items() if v["platter_uid"] == platter_uid and k[0] == prov]:
                del self.db.identities[k]
            return "DELETE 1"
        raise AssertionError(f"Unhandled execute SQL: {s}")

    async def fetchval(self, sql: str, *args: Any) -> Any:
        s = " ".join(sql.split())
        if s.startswith("SELECT platter_uid FROM provider_identities"):
            row = self.db.identities.get((str(args[0]), str(args[1])))
            return row["platter_uid"] if row else None
        raise AssertionError(f"Unhandled fetchval SQL: {s}")

    async def fetch(self, sql: str, *args: Any) -> list[dict[str, Any]]:
        s = " ".join(sql.split())
        if "FROM provider_identities WHERE platter_uid = $1" in s:
            platter_uid = int(args[0])
            rows = [v for v in self.db.identities.values() if v["platter_uid"] == platter_uid]
            rows.sort(key=lambda r: (r["linked_at_ms"], r["provider"]))
            return rows
        raise AssertionError(f"Unhandled fetch SQL: {s}")


class _FakeAcquireCtx:
    def __init__(self, db: _FakeIdentityDb) -> None:
        self.db = db

    async def __aenter__(self) -> _FakeIdentityConn:
        return _FakeIdentityConn(self.db)

    async def __aexit__(self, exc_type, exc, tb) -> None:
        return None


class _FakeIdentityDb:
    def __init__(self) -> None:
        self.users: dict[int, dict[str, Any]] = {}
        self.identities: dict[tuple[str, str], dict[str, Any]] = {}

    def acquire(self, timeout: float | None = None) -> _FakeAcquireCtx:
        return _FakeAcquireCtx(self)


def _reset_limiters() -> None:
    for lim in (
        auth_ip_limiter,
        public_ip_limiter,
        read_uid_limiter,
        sc_image_limiter,
        sc_media_ip_limiter,
        sc_proxy_uid_limiter,
        write_ip_limiter,
        write_uid_limiter,
    ):
        lim._hits.clear()  # type: ignore[attr-defined]


def test_ssrf_allowlist_and_relay_signing() -> None:
    assert is_allowed_soundcloud_url("https://api-v2.soundcloud.com/me")
    assert is_allowed_soundcloud_url("https://cf-hls-media.sndcdn.com/playlist/abc.m3u8")
    assert is_allowed_soundcloud_url("https://playback.media-streaming.soundcloud.cloud/media/test.m3u8")
    assert is_allowed_soundcloud_url("https://on.soundcloud.com/xyz")
    sc_hdrs = _safe_sc_headers("tok123", target_url="https://api-v2.soundcloud.com/users/1/track_likes/2")
    assert sc_hdrs["Origin"] == "https://soundcloud.com"
    assert sc_hdrs["Referer"] == "https://soundcloud.com/"
    assert sc_hdrs["Authorization"] == "OAuth tok123"
    assert not is_allowed_soundcloud_url("http://api-v2.soundcloud.com/me")
    assert not is_allowed_soundcloud_url("https://127.0.0.1/admin")
    assert not is_allowed_soundcloud_url("https://localhost:8080/health")
    assert not is_allowed_soundcloud_url("https://sndcdn.com.evil.com/track.mp3")
    assert not is_allowed_soundcloud_url("https://user:pass@api-v2.soundcloud.com/me")
    assert not is_allowed_soundcloud_url("https://api-v2.soundcloud.com:8443/me")

    exp = 4_102_444_800_000  # 2100-01-01
    sig = sign_relay_url("https://cf-media.sndcdn.com/a.mp3", exp, secret="secret-key")
    assert verify_relay_url("https://cf-media.sndcdn.com/a.mp3", exp, sig, secret="secret-key", now_ms=1_700_000_000_000)
    assert not verify_relay_url("https://cf-media.sndcdn.com/b.mp3", exp, sig, secret="secret-key", now_ms=1_700_000_000_000)
    assert not verify_relay_url("https://cf-media.sndcdn.com/a.mp3", exp, sig, secret="secret-key", now_ms=exp + 1)


def test_hls_playlist_rewrite_with_init_map() -> None:
    raw = (
        "#EXTM3U\n"
        "#EXT-X-VERSION:7\n"
        '#EXT-X-MAP:URI="https://cf-hls-media.sndcdn.com/media/init.mp4"\n'
        "#EXTINF:5.0,\n"
        "/media/seg1.m4s\n"
        "#EXT-X-ENDLIST\n"
    )
    rewritten = rewrite_hls_playlist(
        playlist_text=raw,
        base_url="https://cf-hls-media.sndcdn.com/media/playlist.m3u8",
        public_base_url="https://platter.example.com",
        exp_ms=4_102_444_800_000,
        secret="secret-key",
    )
    assert 'URI="https://platter.example.com/v1/sc/stream?' in rewritten
    assert "https%3A%2F%2Fcf-hls-media.sndcdn.com%2Fmedia%2Fseg1.m4s" in rewritten
    assert "&sig=" in rewritten


def test_soundcloud_track_id_and_artist_id_models() -> None:
    ev = PlayEventIn(
        play_id="p-sc-1",
        track_id="sc_1948273612",
        played_at_ms=1_700_000_000_000,
        listened_ms=120_000,
        artists=[ArtistRefIn(id=10_000_000_000_000 + 4211, name="SC Producer")],
    )
    assert ev.track_id == "sc_1948273612"
    assert ev.artists[0].id == 10_000_000_004_211


def test_sc_and_ym_multi_provider_auth_and_linking() -> None:
    _reset_limiters()
    fake_db = _FakeIdentityDb()

    async def handler(req: httpx.Request) -> httpx.Response:
        if "music.yandex" in str(req.url):
            auth = req.headers.get("authorization", "")
            uid = 1001 if "ym-1" in auth else 1002
            return httpx.Response(200, json={"result": {"account": {"uid": uid, "login": f"ym_user_{uid}"}}})
        if "soundcloud" in str(req.url):
            auth = req.headers.get("authorization", "")
            sc_id = 777 if "sc-1" in auth else 888
            return httpx.Response(200, json={"id": sc_id, "username": f"sc_user_{sc_id}"})
        if "cf-media.sndcdn.com" in str(req.url):
            return httpx.Response(200, content=b"MP3BYTES", headers={"content-type": "audio/mpeg", "accept-ranges": "bytes"})
        if "i1.sndcdn.com" in str(req.url):
            return httpx.Response(200, content=b"JPEGIMG", headers={"content-type": "image/jpeg"})
        return httpx.Response(404)

    mock_http = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    app.state.pool = fake_db
    app.state.http = mock_http
    app.state.sc_http = mock_http

    client = TestClient(app, raise_server_exceptions=True)

    # 1. Existing YM user signs in -> preserves exact YM uid
    r1 = client.post("/v1/auth/yandex", headers={"Authorization": "OAuth ym-token-ym-1-1234567890"})
    assert r1.status_code == 200
    assert r1.json()["uid"] == 1001
    ym_jwt = r1.json()["access_token"]

    # 2. YM user links SC -> same platter uid 1001, now 2 providers
    r2 = client.post(
        "/v1/auth/link/soundcloud",
        headers={"Authorization": f"Bearer {ym_jwt}"},
        json={"token": "sc-1-oauth-token-12345678"},
    )
    assert r2.status_code == 200
    provs = [p["provider"] for p in r2.json()["providers"]]
    assert sorted(provs) == ["soundcloud", "yandex"]

    # 3. Logging in with that linked SC token later resolves back to platter_uid 1001
    r3 = client.post("/v1/auth/soundcloud", json={"token": "sc-1-oauth-token-12345678"})
    assert r3.status_code == 200
    assert r3.json()["uid"] == 1001

    # 4. Brand-new SC-only user gets SC_UID_BASE + sc_id
    r4 = client.post("/v1/auth/soundcloud", json={"token": "sc-2-oauth-token-12345678"})
    assert r4.status_code == 200
    assert r4.json()["uid"] == SC_UID_BASE + 888
    sc2_jwt = r4.json()["access_token"]

    # 5. Another user cannot steal already-linked SC-1 identity -> 409
    r5 = client.post(
        "/v1/auth/link/soundcloud",
        headers={"Authorization": f"Bearer {sc2_jwt}"},
        json={"token": "sc-1-oauth-token-12345678"},
    )
    assert r5.status_code == 409

    # 6. SC-2 cannot unlink its last remaining provider -> 400
    r6 = client.delete("/v1/auth/link/soundcloud", headers={"Authorization": f"Bearer {sc2_jwt}"})
    assert r6.status_code == 400

    # 7. YM user can unlink SC when 2 providers exist
    r7 = client.delete("/v1/auth/link/soundcloud", headers={"Authorization": f"Bearer {ym_jwt}"})
    assert r7.status_code == 200
    assert [p["provider"] for p in r7.json()["providers"]] == ["yandex"]

    # 8. Relay SSRF block + signed media stream
    r8 = client.post(
        "/v1/sc/proxy",
        headers={"Authorization": f"Bearer {sc2_jwt}"},
        json={"url": "https://127.0.0.1/secret"},
    )
    assert r8.status_code == 400

    r9 = client.post(
        "/v1/sc/proxy",
        headers={"Authorization": f"Bearer {sc2_jwt}"},
        json={"url": "https://cf-media.sndcdn.com/audio.mp3", "sign_media_url": True},
    )
    assert r9.status_code == 200
    signed_url = r9.json()["signed_url"]
    assert "/v1/sc/stream?" in signed_url
    from urllib.parse import urlparse

    parsed = urlparse(signed_url)
    r10 = client.get(f"{parsed.path}?{parsed.query}")
    assert r10.status_code == 200
    assert r10.content == b"MP3BYTES"

    # 9. Long JWT (>1024 chars) and "OAuth " prefix are normalized cleanly
    long_jwt_sc1 = "OAuth " + ("sc-1." + ("a" * 1400))
    r11 = client.post("/v1/auth/soundcloud", json={"token": long_jwt_sc1})
    assert r11.status_code == 200
    assert r11.json()["uid"] == SC_UID_BASE + 777

    # 10. SoundCloud cover image relay
    img_ok = client.get(
        "/v1/sc/image",
        params={"url": "https://i1.sndcdn.com/artworks-1-t500x500.jpg"},
        headers={"Authorization": f"Bearer {sc2_jwt}"},
    )
    assert img_ok.status_code == 200
    assert img_ok.headers["content-type"].startswith("image/jpeg")
    assert img_ok.content == b"JPEGIMG"

    img_bad_host = client.get(
        "/v1/sc/image",
        params={"url": "https://api-v2.soundcloud.com/me"},
        headers={"Authorization": f"Bearer {sc2_jwt}"},
    )
    assert img_bad_host.status_code == 400

    img_ssrf = client.get(
        "/v1/sc/image",
        params={"url": "https://127.0.0.1/x.jpg"},
        headers={"Authorization": f"Bearer {sc2_jwt}"},
    )
    assert img_ssrf.status_code == 400

    img_unauth = client.get(
        "/v1/sc/image",
        params={"url": "https://i1.sndcdn.com/artworks-1-t500x500.jpg"},
    )
    assert img_unauth.status_code == 401
