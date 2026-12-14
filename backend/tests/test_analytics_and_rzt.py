from __future__ import annotations

from datetime import datetime, timezone

import httpx
import pytest

from app.rzt_service import (
    clear_rzt_cache,
    detect_smartcaptcha,
    extract_next_data_json,
    lookup_rzt,
    normalize_query,
    parse_release_from_next_data,
)
from app.stats_service import StoredArtistRef, StoredPlayEvent, compute_stats_summary


def _ms(year: int, month: int, day: int, hour: int = 12) -> int:
    return int(datetime(year, month, day, hour, 0, tzinfo=timezone.utc).timestamp() * 1000)


def test_stats_summary_computes_week_streaks_skips_sessions_and_top_albums() -> None:
    now = datetime(2026, 12, 10, 18, 0, tzinfo=timezone.utc)
    artist = (StoredArtistRef(id=1, name="Artist"),)
    events = [
        # Dec 8, Dec 9, Dec 10 = 3-day active & current streak
        StoredPlayEvent("t1", _ms(2026, 12, 8, 10), "platter", artist, "cov1", album_id="alb10", listened_ms=180_000),
        StoredPlayEvent("t1", _ms(2026, 12, 9, 10), "platter", artist, "cov1", album_id="alb10", listened_ms=12_000),  # quick skip
        StoredPlayEvent("t1", _ms(2026, 12, 10, 14), "platter", artist, "cov1", album_id="alb10", listened_ms=210_000),
        # Previous week (Dec 2): 1 play -> +200% delta vs week's 3 plays
        StoredPlayEvent("t1", _ms(2026, 12, 2, 12), "platter", artist, "cov1", album_id="alb10", listened_ms=190_000),
    ]
    summary = compute_stats_summary(
        uid=99,
        events=events,
        baselines={},
        artist_avatars={},
        artist_names_lookup={1: "Artist"},
        hidden_map={},
        tz_name="UTC",
        now_dt=now,
    )
    st = summary.track_stats["t1"]
    assert st.week_count == 3
    assert st.month_count == 4
    assert st.total_listened_ms == 592_000
    assert st.first_played_at_ms == _ms(2026, 12, 2, 12)
    assert st.last_played_at_ms == _ms(2026, 12, 10, 14)

    week_pa = summary.period_analytics["WEEK"]
    assert week_pa.current_streak_days == 3
    assert week_pa.longest_streak_days == 3
    assert week_pa.active_days == 3
    assert week_pa.skip_count == 1
    assert week_pa.session_count == 3
    assert week_pa.prev_period_plays == 1
    assert week_pa.top_albums[0].album_id == "alb10"
    assert week_pa.top_albums[0].plays == 3


def test_stats_summary_keeps_up_to_50_top_albums() -> None:
    now = datetime(2026, 12, 10, 18, 0, tzinfo=timezone.utc)
    artist = (StoredArtistRef(id=1, name="Artist"),)
    events = [
        StoredPlayEvent(f"t{i}", _ms(2026, 12, 10, 12), "platter", artist, f"cov{i}", album_id=f"alb{i}", listened_ms=120_000)
        for i in range(30)
    ]
    summary = compute_stats_summary(
        uid=99,
        events=events,
        baselines={},
        artist_avatars={},
        artist_names_lookup={1: "Artist"},
        hidden_map={},
        tz_name="UTC",
        now_dt=now,
    )
    assert len(summary.period_analytics["ALL_TIME"].top_albums) == 30


def test_rzt_helpers_detect_captcha_and_parse_release() -> None:
    assert normalize_query("Test Artist (feat. Someone) - Song!") == "test artist song"
    assert detect_smartcaptcha(302, "https://risazatvorchestvo.com/tmgrdfrend/showcaptcha", {}, "")
    assert detect_smartcaptcha(200, "https://risazatvorchestvo.com", {"x-yandex-captcha": "captcha"}, "")
    assert not detect_smartcaptcha(200, "https://risazatvorchestvo.com/release/1", {}, "<html></html>")

    html = (
        '<script id="__NEXT_DATA__" type="application/json">'
        '{"props":{"pageProps":{"release":{"title":"Track X","artist":"Artist Y",'
        '"slug":"track-x","totalScore":81,"scores":{"rhymes":9,"structure":9},'
        '"reviews":[{"author":"User","score":80,"text":"Great track"}]}}}}'
        "</script>"
    )
    data = extract_next_data_json(html)
    assert data is not None
    parsed = parse_release_from_next_data(data, "https://risazatvorchestvo.com")
    assert parsed is not None
    assert parsed.title == "Track X"
    assert parsed.total_score == 81
    assert len(parsed.criteria) == 2
    assert parsed.reviews[0].author == "User"


@pytest.mark.anyio
async def test_lookup_rzt_returns_captcha_required_on_smartcaptcha_without_bypass() -> None:
    clear_rzt_cache()

    def handler(request: httpx.Request) -> httpx.Response:
        return httpx.Response(
            status_code=200,
            headers={"x-yandex-captcha": "captcha"},
            text="<html>SmartCaptcha check</html>",
        )

    transport = httpx.MockTransport(handler)
    async with httpx.AsyncClient(transport=transport) as client:
        res = await lookup_rzt(client, artist="A", title="B")
        assert res.status == "captcha_required"
