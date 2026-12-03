from __future__ import annotations

import re
import time
from typing import Literal

from pydantic import BaseModel, Field, field_validator

MIN_VALID_TS_MS = 1_262_304_000_000  # 2010-01-01T00:00:00Z
MAX_FUTURE_DRIFT_MS = 5 * 60 * 1000
ID_RE = re.compile(r"^[A-Za-z0-9:_-]{1,64}$")
PLAY_ID_RE = re.compile(r"^[A-Za-z0-9:._-]{1,120}$")
DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")


def _check_ts_ms(value: int) -> int:
    now_ms = int(time.time() * 1000)
    if value < MIN_VALID_TS_MS or value > now_ms + MAX_FUTURE_DRIFT_MS:
        raise ValueError("played_at_ms is out of allowed range")
    return value


class ArtistRefIn(BaseModel):
    id: int = Field(ge=1)
    name: str = Field(min_length=1, max_length=160)


class PlayEventIn(BaseModel):
    play_id: str = Field(min_length=1, max_length=120)
    track_id: str = Field(min_length=1, max_length=64)
    album_id: str | None = Field(default=None, max_length=64)
    played_at_ms: int
    listened_ms: int = Field(default=0, ge=0, le=86_400_000)
    artists: list[ArtistRefIn] = Field(default_factory=list, max_length=25)
    cover_uri: str | None = Field(default=None, max_length=320)

    @field_validator("play_id")
    @classmethod
    def validate_play_id(cls, v: str) -> str:
        s = v.strip()
        if not PLAY_ID_RE.match(s):
            raise ValueError("invalid play_id format")
        return s

    @field_validator("track_id")
    @classmethod
    def validate_track_id(cls, v: str) -> str:
        s = v.strip()
        if not ID_RE.match(s):
            raise ValueError("invalid track_id format")
        return s

    @field_validator("album_id")
    @classmethod
    def validate_album_id(cls, v: str | None) -> str | None:
        if v is None:
            return None
        s = v.strip()
        if not s:
            return None
        if not ID_RE.match(s):
            raise ValueError("invalid album_id format")
        return s

    @field_validator("played_at_ms")
    @classmethod
    def validate_played_at(cls, v: int) -> int:
        return _check_ts_ms(v)


class IngestEventsRequest(BaseModel):
    events: list[PlayEventIn] = Field(min_length=1, max_length=200)


class HistoryRecordIn(BaseModel):
    track_id: str = Field(min_length=1, max_length=64)
    album_id: str | None = Field(default=None, max_length=64)
    date: str
    ordinal: int = Field(ge=0, le=500)
    played_at_ms: int
    artists: list[ArtistRefIn] = Field(default_factory=list, max_length=25)
    cover_uri: str | None = Field(default=None, max_length=320)

    @field_validator("track_id")
    @classmethod
    def validate_track_id(cls, v: str) -> str:
        s = v.strip()
        if not ID_RE.match(s):
            raise ValueError("invalid track_id format")
        return s

    @field_validator("date")
    @classmethod
    def validate_date(cls, v: str) -> str:
        if not DATE_RE.match(v):
            raise ValueError("date must be YYYY-MM-DD")
        return v

    @field_validator("played_at_ms")
    @classmethod
    def validate_played_at(cls, v: int) -> int:
        return _check_ts_ms(v)


class BaselineCountIn(BaseModel):
    track_id: str = Field(min_length=1, max_length=64)
    count: int = Field(ge=1, le=1_000_000)

    @field_validator("track_id")
    @classmethod
    def validate_track_id(cls, v: str) -> str:
        s = v.strip()
        if not ID_RE.match(s):
            raise ValueError("invalid track_id format")
        return s


class ArtistAvatarIn(BaseModel):
    artist_id: int = Field(ge=1)
    name: str = Field(min_length=1, max_length=160)
    cover_uri: str = Field(min_length=1, max_length=320)


class HiddenTrackIn(BaseModel):
    track_id: str = Field(min_length=1, max_length=64)
    removed_at_ms: int
    removed_date: str | None = None

    @field_validator("track_id")
    @classmethod
    def validate_track_id(cls, v: str) -> str:
        s = v.strip()
        if not ID_RE.match(s):
            raise ValueError("invalid track_id format")
        return s

    @field_validator("removed_at_ms")
    @classmethod
    def validate_removed_at(cls, v: int) -> int:
        return _check_ts_ms(v)

    @field_validator("removed_date")
    @classmethod
    def validate_removed_date(cls, v: str | None) -> str | None:
        if v is not None and not DATE_RE.match(v):
            raise ValueError("removed_date must be YYYY-MM-DD")
        return v


class SyncSnapshotRequest(BaseModel):
    history_records: list[HistoryRecordIn] = Field(default_factory=list, max_length=1500)
    likes_baselines: list[BaselineCountIn] = Field(default_factory=list, max_length=2000)
    artist_avatars: list[ArtistAvatarIn] = Field(default_factory=list, max_length=500)
    hidden_tracks: list[HiddenTrackIn] = Field(default_factory=list, max_length=1000)


class AuthResponse(BaseModel):
    access_token: str
    token_type: Literal["Bearer"] = "Bearer"
    uid: int
    expires_at_ms: int


class IngestAckResponse(BaseModel):
    accepted: int


class SyncAckResponse(BaseModel):
    history_upserted: int
    baselines_upserted: int


class MonthlyBucketOut(BaseModel):
    month_index: int
    month_name: str
    count: float


class TrackStatsOut(BaseModel):
    track_id: str
    month_count: int
    year_count: int
    all_time_count: int
    monthly_buckets: list[MonthlyBucketOut]


class ArtistStatsOut(BaseModel):
    artist_id: int
    name: str
    cover_uri: str | None = None
    weighted_streams: float
    monthly_buckets: list[MonthlyBucketOut]


class StatsSummaryResponse(BaseModel):
    uid: int
    generated_at_ms: int
    period_range_label: str
    track_stats: dict[str, TrackStatsOut]
    top_artists: list[ArtistStatsOut]
    play_scores: dict[str, int]
    personal_top_track_ids: list[str]
    recent_track_ids: list[str]
