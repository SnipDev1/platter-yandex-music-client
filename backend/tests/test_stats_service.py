from __future__ import annotations

from datetime import datetime, timezone

import pytest
from fastapi import HTTPException
from pydantic import ValidationError

from app.auth import decode_jwt, extract_yandex_oauth_token, issue_jwt
from app.models import PlayEventIn
from app.rate_limit import SlidingWindowLimiter
from app.stats_service import HiddenEntry, StoredArtistRef, StoredPlayEvent, compute_stats_summary


def _ms(year: int, month: int, day: int, hour: int = 12) -> int:
    return int(datetime(year, month, day, hour, 0, tzinfo=timezone.utc).timestamp() * 1000)


def test_stats_summary_dedupes_platter_and_yandex_history_same_day() -> None:
    now = datetime(2026, 11, 15, 14, 0, tzinfo=timezone.utc)
    solo = (StoredArtistRef(id=1, name="Ariana Grande"),)
    events = [
        StoredPlayEvent("t1", _ms(2026, 11, 10, 10), "platter", solo, "cov1"),
        StoredPlayEvent("t1", _ms(2026, 11, 10, 18), "platter", solo, "cov1"),
        StoredPlayEvent("t1", _ms(2026, 8, 5, 12), "platter", solo, "cov1"),
        # Same day Nov 10 also synced from yandex_history (max(2, 1) = 2), plus Jun 3 history
        StoredPlayEvent("t1", _ms(2026, 11, 10, 12), "yandex_history", solo, "cov1"),
        StoredPlayEvent("t1", _ms(2026, 6, 3, 12), "yandex_history", solo, "cov1"),
    ]
    summary = compute_stats_summary(
        uid=12345,
        events=events,
        baselines={"t1": 12},
        artist_avatars={1: "art_cov"},
        artist_names_lookup={1: "Ariana Grande"},
        hidden_map={},
        tz_name="UTC",
        now_dt=now,
    )
    st = summary.track_stats["t1"]
    assert st.month_count == 2
    assert st.year_count == 4
    assert st.all_time_count == 12
    assert len(st.monthly_buckets) == 11
    assert st.monthly_buckets[5].count == 1.0  # June
    assert st.monthly_buckets[7].count == 1.0  # August
    assert st.monthly_buckets[10].count == 2.0  # November
    assert summary.play_scores["t1"] == 12
    assert "t1" in summary.personal_top_track_ids
    assert summary.period_range_label == "1 января — 15 ноября"


def test_weighted_artist_streams_and_hidden_track_resurrection() -> None:
    now = datetime(2026, 12, 3, 12, 0, tzinfo=timezone.utc)
    duo = (StoredArtistRef(10, "Primary"), StoredArtistRef(20, "Featured"))
    events = [
        # t_del was removed at Dec 2 15:00 -> old event & Dec 2 yandex_history are masked
        StoredPlayEvent("t_del", _ms(2026, 12, 1, 12), "platter", duo, "album_cov_should_not_leak"),
        StoredPlayEvent("t_del", _ms(2026, 12, 2, 12), "yandex_history", duo, "album_cov_should_not_leak"),
        # Played again legitimately Dec 3 after removal -> counted fresh!
        StoredPlayEvent("t_del", _ms(2026, 12, 3, 10), "platter", duo, "album_cov_should_not_leak"),
    ]
    hidden_map = {"t_del": HiddenEntry(removed_at_ms=_ms(2026, 12, 2, 15), removed_date="2026-12-02")}
    summary = compute_stats_summary(
        uid=777,
        events=events,
        baselines={"t_hidden_only": 9},
        artist_avatars={20: "artist_profile_20"},
        artist_names_lookup={},
        hidden_map={**hidden_map, "t_hidden_only": HiddenEntry(removed_at_ms=_ms(2026, 12, 2, 15), removed_date="2026-12-02")},
        tz_name="UTC",
        now_dt=now,
    )
    assert "t_hidden_only" not in summary.track_stats
    assert summary.track_stats["t_del"].all_time_count == 1
    by_id = {a.artist_id: a for a in summary.top_artists}
    assert by_id[10].weighted_streams == pytest.approx(0.7)
    assert by_id[20].weighted_streams == pytest.approx(0.3)
    assert by_id[10].cover_uri is None  # never fall back to track/album cover
    assert by_id[20].cover_uri == "artist_profile_20"


def test_jwt_roundtrip_and_input_validation() -> None:
    secret = "a" * 64
    tok, _ = issue_jwt(424242, secret=secret, now_sec=int(datetime.now(timezone.utc).timestamp()))
    assert decode_jwt(tok, secret=secret) == 424242
    with pytest.raises(HTTPException):
        decode_jwt(tok, secret="b" * 64)
    assert extract_yandex_oauth_token("OAuth valid_token_1234567890") == "valid_token_1234567890"
    with pytest.raises(HTTPException):
        extract_yandex_oauth_token("Basic abc")

    # Future timestamp spoof rejected
    with pytest.raises(ValidationError):
        PlayEventIn(play_id="p1", track_id="123", played_at_ms=9_999_999_999_999)


def test_rate_limiter_blocks_excess_requests() -> None:
    limiter = SlidingWindowLimiter(limit=2, window_sec=60.0)
    limiter.check("ip1")
    limiter.check("ip1")
    with pytest.raises(HTTPException) as exc:
        limiter.check("ip1")
    assert exc.value.status_code == 429
    # Independent key unaffected
    limiter.check("ip2")


def test_sync_ack_response_uses_expected_field_names() -> None:
    from app.models import SyncAckResponse

    ack = SyncAckResponse(history_upserted=5, baselines_upserted=3)
    dumped = ack.model_dump()
    assert dumped == {"history_upserted": 5, "baselines_upserted": 3}

    import inspect
    from app import main as app_main

    src = inspect.getsource(app_main.sync_snapshot)
    assert "history_upserted=" in src
    assert "baselines_upserted=" in src


def test_stats_summary_ignores_next_month_clock_skew_without_index_error() -> None:
    from app.models import ArtistAvatarIn

    now = datetime(2026, 11, 30, 23, 58, tzinfo=timezone.utc)
    solo = (StoredArtistRef(id=1, name="Artist"),)
    events = [
        # +4 min clock skew pushes event to Dec 1 while server "now" is still Nov 30 (visible_months = 11)
        StoredPlayEvent("t1", _ms(2026, 12, 1, 0), "platter", solo, "cov1"),
        StoredPlayEvent("t1", _ms(2026, 11, 30, 20), "platter", solo, "cov1"),
    ]
    summary = compute_stats_summary(
        uid=1,
        events=events,
        baselines={},
        artist_avatars={},
        artist_names_lookup={},
        hidden_map={},
        tz_name="UTC",
        now_dt=now,
    )
    assert summary.track_stats["t1"].year_count == 1
    assert len(summary.track_stats["t1"].monthly_buckets) == 11

    av = ArtistAvatarIn(artist_id=42, name="A" * 250, cover_uri="avatars.yandex.net/get-music-content/1/2/%%")
    assert len(av.name) == 160


def test_wave_preset_validation_and_routes(monkeypatch: pytest.MonkeyPatch) -> None:
    import sys
    import types
    if "asyncpg" not in sys.modules:
        _mock = types.ModuleType("asyncpg")
        _mock.Pool = object  # type: ignore[attr-defined]
        sys.modules["asyncpg"] = _mock

    from fastapi.testclient import TestClient
    from app.main import app
    from app.models import WavePresetIn, WavePresetOut
    from app.rate_limit import read_uid_limiter, write_ip_limiter, write_uid_limiter

    preset = WavePresetIn(preset_id="chill_99", name="  Calm Vibes  ", mood_energy="calm", diversity="discover")
    assert preset.preset_id == "chill_99"
    assert preset.name == "Calm Vibes"

    with pytest.raises(ValidationError):
        WavePresetIn(preset_id="../bad", name="X")

    monkeypatch.setenv("JWT_SECRET", "s" * 64)
    for lim in (read_uid_limiter, write_ip_limiter, write_uid_limiter):
        lim._hits.clear()

    store: list[WavePresetOut] = []

    async def _fake_pool():
        return types.SimpleNamespace(close=lambda: __import__("asyncio").sleep(0))

    async def _fake_list(pool, uid: int):
        return list(store)

    async def _fake_upsert(pool, uid: int, body: WavePresetIn):
        store[:] = [p for p in store if p.preset_id != body.preset_id]
        store.insert(0, WavePresetOut(preset_id=body.preset_id, name=body.name, mood_energy=body.mood_energy, diversity=body.diversity, language=body.language, updated_at_ms=100))
        return list(store)

    async def _fake_delete(pool, uid: int, pid: str):
        store[:] = [p for p in store if p.preset_id != pid]
        return list(store)

    monkeypatch.setattr("app.main.create_db_pool", _fake_pool)
    monkeypatch.setattr("app.main.list_wave_presets", _fake_list)
    monkeypatch.setattr("app.main.upsert_wave_preset", _fake_upsert)
    monkeypatch.setattr("app.main.delete_wave_preset", _fake_delete)

    now_sec = int(datetime.now(timezone.utc).timestamp())
    jwt, _ = issue_jwt(55123, secret="s" * 64, now_sec=now_sec)
    headers = {"Authorization": f"Bearer {jwt}"}

    with TestClient(app) as client:
        assert client.get("/v1/wave/presets", headers=headers).json() == {"presets": []}
        put_res = client.put("/v1/wave/presets", headers=headers, json={"preset_id": "night_run", "name": "Night Run", "mood_energy": "active"})
        assert put_res.status_code == 200
        assert put_res.json()["presets"][0]["name"] == "Night Run"
        del_res = client.delete("/v1/wave/presets/night_run", headers=headers)
        assert del_res.status_code == 200
        assert del_res.json() == {"presets": []}


def test_future_dated_events_excluded_from_summary() -> None:
    from datetime import timedelta
    from app.stats_service import StoredArtistRef, StoredPlayEvent, compute_stats_summary

    now = datetime.now(timezone.utc)
    future_ms = int((now + timedelta(days=3)).timestamp() * 1000)
    today_ms = int(now.timestamp() * 1000)
    summary = compute_stats_summary(
        uid=1,
        events=[
            StoredPlayEvent(
                track_id="t_future",
                played_at_ms=future_ms,
                source="platter",
                artists=(StoredArtistRef(10, "Future"),),
            ),
            StoredPlayEvent(
                track_id="t_today",
                played_at_ms=today_ms,
                source="platter",
                artists=(StoredArtistRef(11, "Today"),),
            ),
        ],
        baselines={},
        artist_avatars={},
        artist_names_lookup={10: "Future", 11: "Today"},
        hidden_map={},
        tz_name="UTC",
    )
    assert "t_future" not in summary.track_stats
    assert summary.track_stats["t_today"].all_time_count == 1
    assert summary.play_scores == {"t_today": 1}


def test_rate_limiter_evicts_oldest_seen_not_first_inserted(monkeypatch) -> None:
    import app.rate_limit as rl

    now = [100.0]
    monkeypatch.setattr(rl.time, "monotonic", lambda: now[0])
    monkeypatch.setattr(rl, "MAX_TRACKED_KEYS", 4)
    limiter = rl.SlidingWindowLimiter(limit=5, window_sec=60.0)
    for idx, key in enumerate(["k0", "k1", "k2", "k3"]):
        now[0] = 100.0 + idx
        limiter.check(key)
    # Refresh k0 so k1 is now the least recently seen key
    now[0] = 105.0
    limiter.check("k0")
    now[0] = 106.0
    limiter.check("k4")
    assert "k0" in limiter._hits
    assert "k1" not in limiter._hits


def test_load_user_summary_caches_and_invalidates_on_write(monkeypatch) -> None:
    import asyncio
    import sys
    import types

    if "asyncpg" not in sys.modules:
        _mock_asyncpg = types.ModuleType("asyncpg")
        _mock_asyncpg.Pool = object  # type: ignore[attr-defined]
        sys.modules["asyncpg"] = _mock_asyncpg

    import app.db as db_mod

    db_mod.clear_summary_cache()
    now = [1000.0]
    monkeypatch.setattr(db_mod.time, "monotonic", lambda: now[0])

    fetch_calls = 0

    class _FakeTx:
        async def __aenter__(self):
            return self

        async def __aexit__(self, *args):
            return False

    class _FakeConn:
        def transaction(self):
            return _FakeTx()

        async def fetch(self, _sql: str, *_args):
            nonlocal fetch_calls
            fetch_calls += 1
            return []

        async def execute(self, _sql: str, *_args):
            return "OK"

    class _FakeAcquire:
        async def __aenter__(self):
            return _FakeConn()

        async def __aexit__(self, *args):
            return False

    class _FakePool:
        def acquire(self):
            return _FakeAcquire()

    async def _run() -> None:
        pool = _FakePool()
        s1 = await db_mod.load_user_summary(pool, 42, "UTC")  # type: ignore[arg-type]
        assert fetch_calls == 4
        s2 = await db_mod.load_user_summary(pool, 42, "UTC")  # type: ignore[arg-type]
        assert s1 == s2
        assert fetch_calls == 4  # served from cache

        # Write invalidates cached summary for uid=42
        await db_mod.clear_account_stats(pool, 42)  # type: ignore[arg-type]
        await db_mod.load_user_summary(pool, 42, "UTC")  # type: ignore[arg-type]
        assert fetch_calls == 8

        # TTL expiration triggers fresh DB load
        now[0] += db_mod.SUMMARY_CACHE_TTL_SEC + 1.0
        await db_mod.load_user_summary(pool, 42, "UTC")  # type: ignore[arg-type]
        assert fetch_calls == 12

    asyncio.run(_run())
    db_mod.clear_summary_cache()
