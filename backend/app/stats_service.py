from __future__ import annotations

import math
from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from app.models import (
    AlbumStatsOut,
    ArtistStatsOut,
    MonthlyBucketOut,
    PeriodAnalyticsOut,
    StatsSummaryResponse,
    TrackStatsOut,
)

MONTH_NAMES_RU = (
    "Январь",
    "Февраль",
    "Март",
    "Апрель",
    "Май",
    "Июнь",
    "Июль",
    "Август",
    "Сентябрь",
    "Октябрь",
    "Ноябрь",
    "Декабрь",
)

MONTH_GENITIVE_RU = (
    "января",
    "февраля",
    "марта",
    "апреля",
    "мая",
    "июня",
    "июля",
    "августа",
    "сентября",
    "октября",
    "ноября",
    "декабря",
)


@dataclass(frozen=True)
class StoredArtistRef:
    id: int
    name: str


@dataclass(frozen=True)
class StoredPlayEvent:
    track_id: str
    played_at_ms: int
    source: str  # "platter" or "yandex_history"
    artists: tuple[StoredArtistRef, ...] = ()
    cover_uri: str | None = None
    album_id: str | None = None
    listened_ms: int = 0


_SESSION_GAP_MS = 30 * 60 * 1000
_SKIP_LIST_THRESHOLD_MS = 25_000


def _streak_metrics(active_dates: set[date], today: date) -> tuple[int, int]:
    if not active_dates:
        return 0, 0
    sorted_days = sorted(active_dates)
    longest = 1
    run = 1
    for i in range(1, len(sorted_days)):
        if (sorted_days[i] - sorted_days[i - 1]).days == 1:
            run += 1
            if run > longest:
                longest = run
        else:
            run = 1

    # Current streak counts backwards from today if active today, else yesterday if active yesterday.
    anchor = today if today in active_dates else (today - timedelta(days=1))
    current = 0
    while anchor in active_dates:
        current += 1
        anchor -= timedelta(days=1)
    return current, longest


def _compute_period_analytics(
    visible_events: list[tuple[StoredPlayEvent, datetime]],
    cutoff: date | None,
    prev_cutoff: date | None,
    today: date,
) -> PeriodAnalyticsOut:
    hourly = [0] * 24
    weekday = [0] * 7
    active_dates: set[date] = set()
    period_evs: list[StoredPlayEvent] = []
    total_listened_ms = 0
    skip_count = 0
    prev_period_plays = 0
    album_plays: dict[str, int] = {}
    album_covers: dict[str, str] = {}

    for ev, local_dt in visible_events:
        d = local_dt.date()
        if d > today:
            continue
        if cutoff is not None and d < cutoff:
            if prev_cutoff is not None and prev_cutoff <= d < cutoff:
                prev_period_plays += 1
            continue
        period_evs.append(ev)
        active_dates.add(d)
        hourly[local_dt.hour] += 1
        weekday[d.weekday()] += 1
        if ev.listened_ms > 0:
            total_listened_ms += ev.listened_ms
            if ev.listened_ms < _SKIP_LIST_THRESHOLD_MS:
                skip_count += 1
        if ev.album_id:
            album_plays[ev.album_id] = album_plays.get(ev.album_id, 0) + 1
            if ev.cover_uri and ev.album_id not in album_covers:
                album_covers[ev.album_id] = ev.cover_uri

    period_evs.sort(key=lambda e: e.played_at_ms)
    session_count = 0
    longest_session_ms = 0
    if period_evs:
        session_count = 1
        sess_start = period_evs[0].played_at_ms
        sess_end = period_evs[0].played_at_ms + max(period_evs[0].listened_ms, 0)
        for ev in period_evs[1:]:
            if ev.played_at_ms - sess_end > _SESSION_GAP_MS:
                longest_session_ms = max(longest_session_ms, max(0, sess_end - sess_start))
                session_count += 1
                sess_start = ev.played_at_ms
                sess_end = ev.played_at_ms + max(ev.listened_ms, 0)
            else:
                sess_end = max(sess_end, ev.played_at_ms + max(ev.listened_ms, 0))
        longest_session_ms = max(longest_session_ms, max(0, sess_end - sess_start))

    current_streak, longest_streak = _streak_metrics(active_dates, today)
    top_albums = [
        AlbumStatsOut(album_id=aid, cover_uri=album_covers.get(aid), plays=cnt)
        for aid, cnt in sorted(album_plays.items(), key=lambda x: (-x[1], x[0]))[:12]
    ]
    return PeriodAnalyticsOut(
        total_listened_ms=total_listened_ms,
        current_streak_days=current_streak,
        longest_streak_days=longest_streak,
        active_days=len(active_dates),
        hourly_counts=hourly,
        weekday_counts=weekday,
        skip_count=skip_count,
        session_count=session_count,
        longest_session_ms=longest_session_ms,
        prev_period_plays=prev_period_plays,
        top_albums=top_albums,
    )


@dataclass(frozen=True)
class HiddenEntry:
    removed_at_ms: int
    removed_date: str | None = None


def resolve_zone(tz_name: str | None) -> ZoneInfo | timezone:
    if tz_name:
        try:
            return ZoneInfo(tz_name.strip())
        except (ZoneInfoNotFoundError, ValueError):
            pass
    return timezone.utc


def compute_personal_top(
    play_scores: dict[str, int],
    top_percent: float = 0.10,
    min_plays: int = 2,
    max_count: int = 50,
) -> list[str]:
    eligible = [(tid, score) for tid, score in play_scores.items() if score >= min_plays]
    if not eligible:
        return []
    eligible.sort(key=lambda item: (-item[1], item[0]))
    take_count = min(max(math.ceil(len(eligible) * top_percent), 1), max_count)
    return [tid for tid, _ in eligible[:take_count]]


def compute_stats_summary(
    uid: int,
    events: list[StoredPlayEvent],
    baselines: dict[str, int],
    artist_avatars: dict[int, str],
    artist_names_lookup: dict[int, str],
    hidden_map: dict[str, HiddenEntry],
    tz_name: str | None = "UTC",
    now_dt: datetime | None = None,
) -> StatsSummaryResponse:
    tz = resolve_zone(tz_name)
    now = now_dt.astimezone(tz) if now_dt is not None else datetime.now(tz)
    today: date = now.date()
    year = today.year
    visible_months = min(max(today.month, 1), 12)
    week_cutoff = today - timedelta(days=6)
    month_cutoff = today - timedelta(days=30)
    window_90_cutoff = today - timedelta(days=90)

    # Dedupe same calendar day between local "platter" plays and "yandex_history" sync records
    platter_by_day: dict[tuple[str, date], int] = {}
    yandex_by_day: dict[tuple[str, date], int] = {}
    day_artists: dict[tuple[str, date], tuple[StoredArtistRef, ...]] = {}
    latest_play_by_track: dict[str, int] = {}
    first_play_by_track: dict[str, int] = {}
    listened_ms_by_track: dict[str, int] = {}
    visible_events: list[tuple[StoredPlayEvent, datetime]] = []
    inferred_avatars: dict[int, str] = dict(artist_avatars)
    artist_names: dict[int, str] = dict(artist_names_lookup)
    unhidden_tracks: set[str] = set()

    for ev in events:
        hidden = hidden_map.get(ev.track_id)
        local_dt = datetime.fromtimestamp(ev.played_at_ms / 1000.0, tz=timezone.utc).astimezone(tz)
        ev_date = local_dt.date()
        ev_date_str = ev_date.isoformat()

        if hidden is not None:
            if ev.source == "yandex_history":
                cutoff_str = hidden.removed_date or datetime.fromtimestamp(
                    hidden.removed_at_ms / 1000.0, tz=timezone.utc
                ).astimezone(tz).date().isoformat()
                if ev_date_str <= cutoff_str:
                    continue
            elif ev.played_at_ms <= hidden.removed_at_ms:
                continue

        unhidden_tracks.add(ev.track_id)
        visible_events.append((ev, local_dt))
        key = (ev.track_id, ev_date)
        if ev.source == "yandex_history":
            yandex_by_day[key] = yandex_by_day.get(key, 0) + 1
        else:
            platter_by_day[key] = platter_by_day.get(key, 0) + 1

        if ev.artists and key not in day_artists:
            day_artists[key] = ev.artists
        for a in ev.artists:
            artist_names.setdefault(a.id, a.name)

        prev_latest = latest_play_by_track.get(ev.track_id, 0)
        if ev.played_at_ms > prev_latest:
            latest_play_by_track[ev.track_id] = ev.played_at_ms
        prev_first = first_play_by_track.get(ev.track_id)
        if prev_first is None or ev.played_at_ms < prev_first:
            first_play_by_track[ev.track_id] = ev.played_at_ms
        if ev.listened_ms > 0:
            listened_ms_by_track[ev.track_id] = listened_ms_by_track.get(ev.track_id, 0) + ev.listened_ms

    all_keys = set(platter_by_day.keys()) | set(yandex_by_day.keys())

    track_week: dict[str, int] = {}
    track_month: dict[str, int] = {}
    track_year: dict[str, int] = {}
    track_all_dated: dict[str, int] = {}
    track_window_90: dict[str, int] = {}
    track_monthly: dict[str, list[int]] = {}

    artist_weighted: dict[int, float] = {}
    artist_monthly: dict[int, list[float]] = {}

    for key in all_keys:
        tid, d = key
        if d > today:
            continue
        day_count = max(platter_by_day.get(key, 0), yandex_by_day.get(key, 0))
        if day_count <= 0:
            continue

        track_all_dated[tid] = track_all_dated.get(tid, 0) + day_count
        if d >= week_cutoff:
            track_week[tid] = track_week.get(tid, 0) + day_count
        if d >= month_cutoff:
            track_month[tid] = track_month.get(tid, 0) + day_count
        if d >= window_90_cutoff:
            track_window_90[tid] = track_window_90.get(tid, 0) + day_count
        if d.year == year and 1 <= d.month <= visible_months and d <= today:
            track_year[tid] = track_year.get(tid, 0) + day_count
            arr = track_monthly.setdefault(tid, [0] * visible_months)
            arr[d.month - 1] += day_count

        refs = day_artists.get(key, ())
        if refs:
            n = len(refs)
            for idx, ref in enumerate(refs):
                if n == 1:
                    share = 1.0
                elif idx == 0:
                    share = 0.7
                else:
                    share = 0.3 / (n - 1)
                weighted = day_count * share
                artist_names[ref.id] = ref.name
                artist_weighted[ref.id] = artist_weighted.get(ref.id, 0.0) + weighted
                if d.year == year and 1 <= d.month <= visible_months and d <= today:
                    a_arr = artist_monthly.setdefault(ref.id, [0.0] * visible_months)
                    a_arr[d.month - 1] += weighted

    effective_baselines: dict[str, int] = {}
    for tid, cnt in baselines.items():
        if cnt <= 0:
            continue
        if tid in hidden_map and tid not in unhidden_tracks:
            continue
        effective_baselines[tid] = cnt

    all_track_ids = set(track_all_dated.keys()) | set(effective_baselines.keys())
    track_stats: dict[str, TrackStatsOut] = {}
    play_scores: dict[str, int] = {}

    for tid in all_track_ids:
        arr = track_monthly.get(tid) or [0] * visible_months
        buckets = [
            MonthlyBucketOut(
                month_index=i + 1,
                month_name=MONTH_NAMES_RU[i],
                count=float(arr[i]),
            )
            for i in range(visible_months)
        ]
        dated_all = track_all_dated.get(tid, 0)
        base_cnt = effective_baselines.get(tid, 0)
        track_stats[tid] = TrackStatsOut(
            track_id=tid,
            week_count=track_week.get(tid, 0),
            month_count=track_month.get(tid, 0),
            year_count=track_year.get(tid, 0),
            all_time_count=max(dated_all, base_cnt),
            monthly_buckets=buckets,
            total_listened_ms=listened_ms_by_track.get(tid, 0),
            first_played_at_ms=first_play_by_track.get(tid, 0),
            last_played_at_ms=latest_play_by_track.get(tid, 0),
        )
        score = max(track_window_90.get(tid, 0), base_cnt)
        if score > 0:
            play_scores[tid] = score

    sorted_artists = sorted(
        ((aid, total) for aid, total in artist_weighted.items() if total > 0.0),
        key=lambda item: (-item[1], artist_names.get(item[0], "")),
    )[:50]

    top_artists: list[ArtistStatsOut] = []
    for aid, total in sorted_artists:
        a_arr = artist_monthly.get(aid) or [0.0] * visible_months
        buckets = [
            MonthlyBucketOut(
                month_index=i + 1,
                month_name=MONTH_NAMES_RU[i],
                count=round(a_arr[i], 3),
            )
            for i in range(visible_months)
        ]
        top_artists.append(
            ArtistStatsOut(
                artist_id=aid,
                name=artist_names.get(aid, "Исполнитель"),
                cover_uri=inferred_avatars.get(aid),
                weighted_streams=round(total, 3),
                monthly_buckets=buckets,
            )
        )

    personal_top = compute_personal_top(play_scores)
    recent_track_ids = [
        tid
        for tid, _ in sorted(latest_play_by_track.items(), key=lambda x: -x[1])[:100]
    ]
    range_label = f"1 января — {today.day} {MONTH_GENITIVE_RU[today.month - 1]}"
    year_start = date(year, 1, 1)
    prev_year_start = date(year - 1, 1, 1)
    period_analytics = {
        "WEEK": _compute_period_analytics(visible_events, week_cutoff, week_cutoff - timedelta(days=7), today),
        "MONTH": _compute_period_analytics(visible_events, month_cutoff, month_cutoff - timedelta(days=30), today),
        "YEAR": _compute_period_analytics(visible_events, year_start, prev_year_start, today),
        "ALL_TIME": _compute_period_analytics(visible_events, None, None, today),
    }

    return StatsSummaryResponse(
        uid=uid,
        generated_at_ms=int(now.timestamp() * 1000),
        period_range_label=range_label,
        track_stats=track_stats,
        top_artists=top_artists,
        play_scores=play_scores,
        personal_top_track_ids=personal_top,
        recent_track_ids=recent_track_ids,
        period_analytics=period_analytics,
    )
