from __future__ import annotations

import math
from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from app.models import (
    ArtistStatsOut,
    MonthlyBucketOut,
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
    month_cutoff = today - timedelta(days=30)
    window_90_cutoff = today - timedelta(days=90)

    # Dedupe same calendar day between local "platter" plays and "yandex_history" sync records
    platter_by_day: dict[tuple[str, date], int] = {}
    yandex_by_day: dict[tuple[str, date], int] = {}
    day_artists: dict[tuple[str, date], tuple[StoredArtistRef, ...]] = {}
    latest_play_by_track: dict[str, int] = {}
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

    all_keys = set(platter_by_day.keys()) | set(yandex_by_day.keys())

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
            month_count=track_month.get(tid, 0),
            year_count=track_year.get(tid, 0),
            all_time_count=max(dated_all, base_cnt),
            monthly_buckets=buckets,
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

    return StatsSummaryResponse(
        uid=uid,
        generated_at_ms=int(now.timestamp() * 1000),
        period_range_label=range_label,
        track_stats=track_stats,
        top_artists=top_artists,
        play_scores=play_scores,
        personal_top_track_ids=personal_top,
        recent_track_ids=recent_track_ids,
    )
