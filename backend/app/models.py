from __future__ import annotations

import re
import time
from typing import Any, Literal

from pydantic import BaseModel, Field, field_validator, model_validator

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


def _clip_nonempty(v: object, limit: int, fallback: str) -> str:
    s = str(v).strip() if v is not None else ""
    return s[:limit] if s else fallback


def _clip_opt(v: object, limit: int) -> str | None:
    if v is None:
        return None
    s = str(v).strip()
    return s[:limit] if s else None


class ArtistRefIn(BaseModel):
    id: int = Field(ge=1)
    name: str = Field(min_length=1, max_length=240)

    @field_validator("name", mode="before")
    @classmethod
    def clip_name(cls, v: object) -> str:
        return _clip_nonempty(v, 240, "Artist")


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

    @field_validator("name", mode="before")
    @classmethod
    def clip_name(cls, v: object) -> str:
        return _clip_nonempty(v, 160, "Artist")

    @field_validator("cover_uri", mode="before")
    @classmethod
    def clip_cover_uri(cls, v: object) -> str:
        s = str(v).strip() if v is not None else ""
        return s[:320]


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
    week_count: int = 0
    month_count: int
    year_count: int
    all_time_count: int
    monthly_buckets: list[MonthlyBucketOut]
    total_listened_ms: int = 0
    first_played_at_ms: int = 0
    last_played_at_ms: int = 0


class ArtistStatsOut(BaseModel):
    artist_id: int
    name: str
    cover_uri: str | None = None
    weighted_streams: float
    monthly_buckets: list[MonthlyBucketOut]


class AlbumStatsOut(BaseModel):
    album_id: str
    cover_uri: str | None = None
    plays: int = 0


class PeriodAnalyticsOut(BaseModel):
    total_listened_ms: int = 0
    current_streak_days: int = 0
    longest_streak_days: int = 0
    active_days: int = 0
    hourly_counts: list[int] = Field(default_factory=list)
    weekday_counts: list[int] = Field(default_factory=list)
    skip_count: int = 0
    session_count: int = 0
    longest_session_ms: int = 0
    prev_period_plays: int = 0
    top_albums: list[AlbumStatsOut] = Field(default_factory=list)


class StatsSummaryResponse(BaseModel):
    uid: int
    generated_at_ms: int
    period_range_label: str
    track_stats: dict[str, TrackStatsOut]
    top_artists: list[ArtistStatsOut]
    play_scores: dict[str, int]
    personal_top_track_ids: list[str]
    recent_track_ids: list[str]
    period_analytics: dict[str, PeriodAnalyticsOut] = Field(default_factory=dict)


class PlaybackCrateIn(BaseModel):
    id: str = Field(min_length=1, max_length=120)
    type: Literal[
        "MY_WAVE",
        "LIKES",
        "HISTORY",
        "SMART_PLAYLIST",
        "USER_PLAYLIST",
        "ALBUM",
        "ARTIST",
        "OFFLINE",
        "SEARCH",
        "CUSTOM_WAVE",
    ]
    title: str = Field(min_length=1, max_length=512)
    subtitle: str = Field(default="", max_length=512)
    cover_uri: str | None = Field(default=None, max_length=512)
    track_count: int = Field(default=0, ge=0, le=1_000_000)
    owner_uid: int | None = None
    kind: int | None = None
    revision: int = Field(default=1, ge=0, le=1_000_000_000)
    seeds: list[str] = Field(default_factory=list, max_length=30)
    is_popular: bool = False
    is_liked: bool = False

    @field_validator("id", mode="before")
    @classmethod
    def clip_crate_id(cls, v: object) -> str:
        return _clip_nonempty(v, 120, "crate")

    @field_validator("title", mode="before")
    @classmethod
    def clip_crate_title(cls, v: object) -> str:
        return _clip_nonempty(v, 512, "Playlist")

    @field_validator("subtitle", mode="before")
    @classmethod
    def clip_crate_subtitle(cls, v: object) -> str:
        return (str(v).strip() if v is not None else "")[:512]

    @field_validator("cover_uri", mode="before")
    @classmethod
    def clip_crate_cover(cls, v: object) -> str | None:
        return _clip_opt(v, 512)

    @field_validator("seeds", mode="before")
    @classmethod
    def clip_seeds(cls, v: object) -> list[str]:
        if not isinstance(v, list):
            return []
        return [str(s)[:240] for s in v[:30] if s is not None]


class PlaybackTrackIn(BaseModel):
    id: str = Field(min_length=1, max_length=64)
    album_id: str | None = Field(default=None, max_length=64)
    title: str = Field(min_length=1, max_length=512)
    artists: str = Field(default="", max_length=512)
    artist_refs: list[ArtistRefIn] = Field(default_factory=list, max_length=25)
    album_title: str | None = Field(default=None, max_length=512)
    duration_ms: int = Field(default=0, ge=0, le=86_400_000)
    cover_uri: str | None = Field(default=None, max_length=512)
    is_liked: bool = False
    is_disliked: bool = False
    is_popular: bool = False
    play_count: int = Field(default=0, ge=0, le=10_000_000)

    @field_validator("title", mode="before")
    @classmethod
    def clip_track_title(cls, v: object) -> str:
        return _clip_nonempty(v, 512, "Track")

    @field_validator("artists", mode="before")
    @classmethod
    def clip_track_artists(cls, v: object) -> str:
        return (str(v).strip() if v is not None else "")[:512]

    @field_validator("album_title", mode="before")
    @classmethod
    def clip_album_title(cls, v: object) -> str | None:
        return _clip_opt(v, 512)

    @field_validator("cover_uri", mode="before")
    @classmethod
    def clip_track_cover(cls, v: object) -> str | None:
        return _clip_opt(v, 512)

    @field_validator("artist_refs", mode="before")
    @classmethod
    def clip_artist_refs(cls, v: object) -> list[Any]:
        if not isinstance(v, list):
            return []
        return v[:25]

    @field_validator("id")
    @classmethod
    def validate_id(cls, v: str) -> str:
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


class PlaybackStateUpsertRequest(BaseModel):
    device_id: str = Field(min_length=1, max_length=120)
    updated_at_ms: int
    position_ms: int = Field(default=0, ge=0, le=86_400_000)
    current_index: int = Field(default=0, ge=0, le=79)
    repeat_mode: Literal["OFF", "ALL", "ONE"] = "OFF"
    is_shuffle: bool = False
    crate: PlaybackCrateIn
    queue: list[PlaybackTrackIn] = Field(min_length=1, max_length=80)

    @field_validator("updated_at_ms")
    @classmethod
    def validate_updated_at(cls, v: int) -> int:
        return _check_ts_ms(v)

    @model_validator(mode="after")
    def validate_index_bounds(self) -> "PlaybackStateUpsertRequest":
        if self.current_index >= len(self.queue):
            raise ValueError("current_index out of queue bounds")
        return self


class PlaybackStateAckResponse(BaseModel):
    status: Literal["ok"] = "ok"
    updated_at_ms: int
    applied: bool


class PlaybackStateResponse(BaseModel):
    exists: bool
    uid: int
    device_id: str = ""
    updated_at_ms: int = 0
    position_ms: int = 0
    current_index: int = 0
    repeat_mode: str = "OFF"
    is_shuffle: bool = False
    crate: PlaybackCrateIn | None = None
    queue: list[PlaybackTrackIn] = Field(default_factory=list)


MAX_ROOM_QUEUE = 100
ROOM_CODE_RE = re.compile(r"^[A-Za-z0-9]{6}$")


def normalize_room_code(code: str) -> str:
    return code.strip().upper()


def is_local_track_id(track_id: str) -> bool:
    return track_id.strip().lower().startswith("local_")


class RoomPlaybackSnapshotIn(BaseModel):
    crate: PlaybackCrateIn | None = None
    queue: list[PlaybackTrackIn] = Field(default_factory=list, max_length=MAX_ROOM_QUEUE)
    current_index: int = Field(default=0, ge=0, le=MAX_ROOM_QUEUE - 1)
    repeat_mode: Literal["OFF", "ALL", "ONE"] = "OFF"
    is_shuffle: bool = False
    position_ms: int = Field(default=0, ge=0, le=86_400_000)
    is_playing: bool = False

    @model_validator(mode="after")
    def validate_room_queue(self) -> "RoomPlaybackSnapshotIn":
        for tr in self.queue:
            if is_local_track_id(tr.id):
                raise ValueError("local tracks are not supported in listening rooms")
        if self.queue and self.current_index >= len(self.queue):
            raise ValueError("current_index out of queue bounds")
        if not self.queue:
            self.current_index = 0
        return self


class RoomPermissionsModel(BaseModel):
    enqueue: bool = False
    playback: bool = False
    skip: bool = False
    edit_queue: bool = False
    change_source: bool = False


class ParticipantPermissionOverridesModel(BaseModel):
    enqueue: bool | None = None
    playback: bool | None = None
    skip: bool | None = None
    edit_queue: bool | None = None
    change_source: bool | None = None


class RoomCreateRequest(BaseModel):
    device_id: str = Field(min_length=1, max_length=120)
    nickname: str = Field(default="", max_length=40)
    allow_guests_queue: bool = False
    guest_permissions: RoomPermissionsModel | None = None
    initial_playback: RoomPlaybackSnapshotIn | None = None

    @model_validator(mode="after")
    def sync_permissions(self) -> "RoomCreateRequest":
        if self.guest_permissions is None:
            self.guest_permissions = RoomPermissionsModel(enqueue=self.allow_guests_queue)
        else:
            self.allow_guests_queue = self.guest_permissions.enqueue
        return self


class RoomCreateResponse(BaseModel):
    code: str
    share_url: str
    deep_link: str
    host_device_id: str
    allow_guests_queue: bool
    guest_permissions: RoomPermissionsModel = Field(default_factory=RoomPermissionsModel)


class RoomInfoResponse(BaseModel):
    exists: bool
    code: str
    participant_count: int = 0
    host_nickname: str = ""
    allow_guests_queue: bool = False
    guest_permissions: RoomPermissionsModel = Field(default_factory=RoomPermissionsModel)
    host_offline: bool = False


PRESET_ID_RE = re.compile(r"^[A-Za-z0-9_-]{1,64}$")


class WavePresetIn(BaseModel):
    preset_id: str = Field(min_length=1, max_length=64)
    name: str = Field(min_length=1, max_length=60)
    mood_energy: str | None = Field(default=None, max_length=32)
    diversity: str | None = Field(default=None, max_length=32)
    language: str | None = Field(default=None, max_length=32)
    updated_at_ms: int | None = None

    @field_validator("preset_id")
    @classmethod
    def validate_preset_id(cls, v: str) -> str:
        s = v.strip()
        if not PRESET_ID_RE.match(s):
            raise ValueError("invalid preset_id format")
        return s

    @field_validator("name", mode="before")
    @classmethod
    def clip_preset_name(cls, v: object) -> str:
        return _clip_nonempty(v, 60, "Preset")

    @field_validator("mood_energy", "diversity", "language", mode="before")
    @classmethod
    def clip_preset_tuning(cls, v: object) -> str | None:
        return _clip_opt(v, 32)

    @field_validator("updated_at_ms")
    @classmethod
    def validate_preset_updated(cls, v: int | None) -> int | None:
        return _check_ts_ms(v) if v is not None else None


class WavePresetOut(BaseModel):
    preset_id: str
    name: str
    mood_energy: str | None = None
    diversity: str | None = None
    language: str | None = None
    updated_at_ms: int = 0


class WavePresetsResponse(BaseModel):
    presets: list[WavePresetOut] = Field(default_factory=list)


HANDLE_RE = re.compile(r"^[A-Za-z0-9_]{3,24}$")
FRIEND_CODE_RE = re.compile(r"^[A-Za-z0-9]{6,12}$")
ALLOWED_FRIEND_REACTIONS = (
    "🔥", "❤️", "🎧", "✨", "👏", "😭", "🤘", "💎",
    "🤯", "⚡", "😂", "😮", "🎉", "👍", "👎", "🙏", "🥳", "💜",
)


class FriendPrivacyModel(BaseModel):
    show_now_playing: bool = True
    show_stats: bool = True
    show_playlists: bool = True
    allow_wave: bool = True
    allow_room_invites: bool = True
    searchable_by_handle: bool = True
    hidden_playlist_kinds: list[int] = Field(default_factory=list, max_length=200)

    @field_validator("hidden_playlist_kinds", mode="before")
    @classmethod
    def clean_hidden_kinds(cls, v: object) -> list[int]:
        if not isinstance(v, list):
            return []
        seen: set[int] = set()
        out: list[int] = []
        for item in v[:200]:
            try:
                k = int(item)
            except (TypeError, ValueError):
                continue
            if k > 0 and k not in seen:
                seen.add(k)
                out.append(k)
        return out


class SyncedPlaylistIn(BaseModel):
    kind: int = Field(ge=1)
    owner_uid: int = Field(ge=1)
    title: str = Field(min_length=1, max_length=240)
    cover_uri: str | None = Field(default=None, max_length=512)
    track_count: int = Field(default=0, ge=0, le=1_000_000)
    is_likes: bool = False
    playlist_uuid: str | None = Field(default=None, max_length=128)
    track_ids: list[str] = Field(default_factory=list, max_length=400)

    @field_validator("title", mode="before")
    @classmethod
    def clip_title(cls, v: object) -> str:
        return _clip_nonempty(v, 240, "Playlist")

    @field_validator("cover_uri", mode="before")
    @classmethod
    def clip_cover(cls, v: object) -> str | None:
        return _clip_opt(v, 512)

    @field_validator("playlist_uuid", mode="before")
    @classmethod
    def clip_playlist_uuid(cls, v: object) -> str | None:
        return _clip_opt(v, 128)

    @field_validator("track_ids", mode="before")
    @classmethod
    def clean_track_ids(cls, v: object) -> list[str]:
        if not isinstance(v, list):
            return []
        seen: set[str] = set()
        out: list[str] = []
        for item in v[:400]:
            s = str(item or "").strip()[:64]
            if s and ID_RE.match(s) and s not in seen:
                seen.add(s)
                out.append(s)
        return out


class FriendPlaylistOut(BaseModel):
    kind: int
    owner_uid: int
    title: str
    cover_uri: str | None = None
    track_count: int = 0
    is_likes: bool = False
    playlist_uuid: str | None = None
    track_ids: list[str] = Field(default_factory=list)


class FriendProfileUpdateRequest(BaseModel):
    display_name: str | None = Field(default=None, max_length=60)
    handle: str | None = Field(default=None, max_length=32)
    avatar_url: str | None = Field(default=None, max_length=512)
    privacy: FriendPrivacyModel | None = None
    playlists: list[SyncedPlaylistIn] | None = Field(default=None, max_length=200)

    @field_validator("display_name", mode="before")
    @classmethod
    def clip_display_name(cls, v: object) -> str | None:
        if v is None:
            return None
        s = "".join(ch for ch in str(v) if ch >= " " and ch != "\x7f").strip()
        return s[:60]

    @field_validator("handle", mode="before")
    @classmethod
    def validate_handle(cls, v: object) -> str | None:
        if v is None:
            return None
        s = str(v).strip()
        if s.startswith("@"):
            s = s[1:].strip()
        if not s:
            return ""
        if not HANDLE_RE.match(s):
            raise ValueError("handle must be 3-24 letters, digits, or underscore")
        return s.lower()

    @field_validator("avatar_url", mode="before")
    @classmethod
    def clip_avatar(cls, v: object) -> str | None:
        return _clip_opt(v, 512)


class FriendNowPlayingOut(BaseModel):
    track_id: str
    album_id: str | None = None
    title: str
    artists: str = ""
    cover_uri: str | None = None
    paused: bool = False
    updated_at_ms: int = 0


class FriendSelfProfileResponse(BaseModel):
    uid: int
    display_name: str
    handle: str | None = None
    friend_code: str
    share_url: str
    deep_link: str
    avatar_url: str | None = None
    privacy: FriendPrivacyModel = Field(default_factory=FriendPrivacyModel)
    playlists_count: int = 0
    hidden_playlist_kinds: list[int] = Field(default_factory=list)


class FriendSummaryOut(BaseModel):
    uid: int
    display_name: str
    handle: str | None = None
    avatar_url: str | None = None
    is_online: bool = False
    last_seen_at_ms: int = 0
    now_playing: FriendNowPlayingOut | None = None
    active_room_code: str | None = None
    allow_room_invites: bool = True
    allow_wave: bool = True
    show_stats: bool = True
    show_playlists: bool = True


class FriendRequestOut(BaseModel):
    uid: int
    display_name: str
    handle: str | None = None
    avatar_url: str | None = None
    direction: Literal["incoming", "outgoing"]
    created_at_ms: int = 0


class FriendsOverviewResponse(BaseModel):
    me: FriendSelfProfileResponse
    friends: list[FriendSummaryOut] = Field(default_factory=list)
    incoming: list[FriendRequestOut] = Field(default_factory=list)
    outgoing: list[FriendRequestOut] = Field(default_factory=list)
    unread_inbox_count: int = 0


class FriendSearchResultOut(BaseModel):
    uid: int
    display_name: str
    handle: str | None = None
    avatar_url: str | None = None
    relation: Literal["none", "friend", "incoming", "outgoing"] = "none"


class FriendRequestCreateRequest(BaseModel):
    target_uid: int | None = Field(default=None, ge=1)
    query: str | None = Field(default=None, max_length=120)


class FriendTopTrackOut(BaseModel):
    track_id: str
    album_id: str | None = None
    title: str = ""
    artists: str = ""
    cover_uri: str | None = None
    plays: int = 0


class CommonTrackOut(BaseModel):
    track_id: str
    reason: Literal["liked", "listened"] = "liked"
    my_plays: int = 0
    friend_plays: int = 0


class FriendDetailProfileResponse(BaseModel):
    uid: int
    display_name: str
    handle: str | None = None
    avatar_url: str | None = None
    is_online: bool = False
    last_seen_at_ms: int = 0
    now_playing: FriendNowPlayingOut | None = None
    active_room_code: str | None = None
    can_see_stats: bool = True
    can_see_playlists: bool = True
    can_play_wave: bool = True
    can_invite_room: bool = True
    taste_match_percent: int | None = None
    common_artists: list[ArtistStatsOut] = Field(default_factory=list)
    common_tracks_count: int = 0
    total_plays: int = 0
    current_streak_days: int = 0
    top_artists: list[ArtistStatsOut] = Field(default_factory=list)
    top_tracks: list[FriendTopTrackOut] = Field(default_factory=list)
    top_albums: list[AlbumStatsOut] = Field(default_factory=list)
    common_tracks: list[CommonTrackOut] = Field(default_factory=list)
    playlists: list[FriendPlaylistOut] = Field(default_factory=list)
    wave_seeds: list[str] = Field(default_factory=list)


class UserPublicProfileResponse(BaseModel):
    uid: int
    display_name: str
    handle: str | None = None
    avatar_url: str | None = None
    is_online: bool = False
    last_seen_at_ms: int = 0
    friendship_status: Literal["self", "accepted", "incoming", "outgoing", "none"] = "none"


class FriendShareTrackRequest(BaseModel):
    track: PlaybackTrackIn
    message: str = Field(default="", max_length=160)

    @field_validator("message", mode="before")
    @classmethod
    def clean_message(cls, v: object) -> str:
        if v is None:
            return ""
        return "".join(ch for ch in str(v) if ch >= " " and ch != "\x7f").strip()[:160]


class FriendReactRequest(BaseModel):
    emoji: str = Field(min_length=1, max_length=12)
    track_id: str | None = Field(default=None, max_length=64)
    track_title: str = Field(default="", max_length=200)

    @field_validator("emoji")
    @classmethod
    def validate_emoji(cls, v: str) -> str:
        s = v.strip()
        if s not in ALLOWED_FRIEND_REACTIONS:
            raise ValueError("unsupported reaction emoji")
        return s

    @field_validator("track_title", mode="before")
    @classmethod
    def clip_track_title(cls, v: object) -> str:
        return (str(v).strip() if v is not None else "")[:200]


class FriendRoomInviteRequest(BaseModel):
    room_code: str = Field(min_length=6, max_length=12)

    @field_validator("room_code")
    @classmethod
    def validate_room_code(cls, v: str) -> str:
        norm = normalize_room_code(v)
        if not ROOM_CODE_RE.match(norm):
            raise ValueError("invalid room_code")
        return norm


class FriendInboxItemOut(BaseModel):
    id: int
    kind: Literal["track_share", "reaction", "room_invite", "track_comment"]
    from_uid: int
    from_display_name: str
    from_handle: str | None = None
    from_avatar_url: str | None = None
    created_at_ms: int
    is_read: bool = False
    track: PlaybackTrackIn | None = None
    track_id: str | None = None
    message: str = ""
    emoji: str | None = None
    track_title: str = ""
    room_code: str | None = None


class FriendInboxResponse(BaseModel):
    items: list[FriendInboxItemOut] = Field(default_factory=list)
    unread_count: int = 0


class PushTokenRegisterRequest(BaseModel):
    device_id: str = Field(min_length=1, max_length=128)
    fcm_token: str = Field(min_length=12, max_length=4096)
    platform: str = Field(default="android", max_length=24)

    @field_validator("device_id", "fcm_token", mode="before")
    @classmethod
    def strip_required(cls, v: Any) -> str:
        return str(v or "").strip()


class ChatAttachmentModel(BaseModel):
    type: Literal["track", "playlist", "album", "room_invite", "image"]
    id: str = Field(min_length=1, max_length=128)
    title: str = Field(min_length=1, max_length=200)
    subtitle: str = Field(default="", max_length=240)
    cover_uri: str | None = Field(default=None, max_length=512)
    owner_uid: int | None = None
    kind: int | None = None
    album_id: str | None = Field(default=None, max_length=128)
    track_count: int = Field(default=0, ge=0, le=50000)
    duration_ms: int = Field(default=0, ge=0, le=86_400_000)
    room_code: str | None = Field(default=None, max_length=16)
    image_url: str | None = Field(default=None, max_length=600)
    width: int | None = Field(default=None, ge=0, le=16384)
    height: int | None = Field(default=None, ge=0, le=16384)


class ChatImageUploadResponse(BaseModel):
    image_id: str
    image_url: str
    content_type: str
    size_bytes: int


class ChatCreateDmRequest(BaseModel):
    friend_uid: int = Field(ge=1)


class ChatCreateGroupRequest(BaseModel):
    title: str = Field(min_length=1, max_length=60)
    member_uids: list[int] = Field(min_length=1, max_length=30)

    @field_validator("title", mode="before")
    @classmethod
    def clean_title(cls, v: Any) -> str:
        val = str(v or "").strip()
        if not val:
            raise ValueError("title is required")
        return val[:60]


class ChatSendMessageRequest(BaseModel):
    text: str = Field(default="", max_length=1000)
    attachment: ChatAttachmentModel | None = None
    reply_to_message_id: int | None = Field(default=None, ge=1)

    @field_validator("text", mode="before")
    @classmethod
    def clean_text(cls, v: Any) -> str:
        return str(v or "").strip()[:1000]


class ChatMessageReactRequest(BaseModel):
    emoji: str = Field(min_length=1, max_length=16)

    @field_validator("emoji", mode="before")
    @classmethod
    def clean_emoji(cls, v: Any) -> str:
        val = str(v or "").strip()
        if not val:
            raise ValueError("emoji is required")
        return val[:16]


class ChatUpdateGroupRequest(BaseModel):
    title: str | None = Field(default=None, min_length=1, max_length=60)

    @field_validator("title", mode="before")
    @classmethod
    def clean_group_title(cls, v: Any) -> str | None:
        if v is None:
            return None
        val = str(v).strip()
        if not val:
            raise ValueError("title cannot be empty")
        return val[:60]


class ChatMemberRoleRequest(BaseModel):
    role: Literal["admin", "member"]


class ChatAddMembersRequest(BaseModel):
    member_uids: list[int] = Field(min_length=1, max_length=30)


class ChatRoomBindRequest(BaseModel):
    room_code: str | None = Field(default=None, max_length=16)

    @field_validator("room_code", mode="before")
    @classmethod
    def clean_room_code(cls, v: Any) -> str | None:
        if v is None:
            return None
        val = str(v).strip().upper()
        return val[:16] if val else None


class ChatReadRequest(BaseModel):
    last_read_message_id: int = Field(ge=0)


class ChatMemberOut(BaseModel):
    uid: int
    display_name: str
    handle: str | None = None
    avatar_url: str | None = None
    is_online: bool = False
    role: str = "member"


class ChatReplyPreviewOut(BaseModel):
    id: int
    sender_uid: int
    sender_name: str
    text: str = ""
    attachment_title: str = ""


class ChatReactionOut(BaseModel):
    emoji: str
    count: int
    reacted_by_me: bool = False
    uids: list[int] = Field(default_factory=list)


class ChatMessageOut(BaseModel):
    id: int
    chat_id: int
    sender_uid: int
    sender_name: str
    sender_avatar_url: str | None = None
    kind: str
    text: str = ""
    attachment: ChatAttachmentModel | None = None
    reply_to: ChatReplyPreviewOut | None = None
    reactions: list[ChatReactionOut] = Field(default_factory=list)
    listened: bool | None = None
    listened_by_uids: list[int] = Field(default_factory=list)
    created_at_ms: int


class ChatSummaryOut(BaseModel):
    id: int
    kind: Literal["dm", "group"]
    title: str
    avatar_url: str | None = None
    other_uid: int | None = None
    is_online: bool = False
    members_count: int = 2
    unread_count: int = 0
    active_room_code: str | None = None
    my_role: Literal["owner", "admin", "member"] = "member"
    last_message: ChatMessageOut | None = None
    updated_at_ms: int = 0


class ChatMessagesPageResponse(BaseModel):
    chat: ChatSummaryOut
    members: list[ChatMemberOut] = Field(default_factory=list)
    messages: list[ChatMessageOut] = Field(default_factory=list)


class TrackCommentCreateRequest(BaseModel):
    body: str = Field(min_length=1, max_length=400)
    track_title: str = Field(default="", max_length=200)
    track_artists: str = Field(default="", max_length=200)
    cover_uri: str | None = Field(default=None, max_length=512)

    @field_validator("body", "track_title", "track_artists", mode="before")
    @classmethod
    def strip_text(cls, v: Any) -> str:
        return str(v or "").strip()

    @field_validator("cover_uri", mode="before")
    @classmethod
    def clean_cover_uri(cls, v: Any) -> str | None:
        val = str(v or "").strip()
        return val[:512] if val else None


class TrackCommentOut(BaseModel):
    id: int
    track_id: str
    author_uid: int
    author_name: str
    author_handle: str | None = None
    author_avatar_url: str | None = None
    body: str
    created_at_ms: int
    can_delete: bool = False


class TrackCommentsResponse(BaseModel):
    track_id: str
    comments: list[TrackCommentOut] = Field(default_factory=list)


class SharedLyricLineModel(BaseModel):
    time_ms: int = Field(ge=0, le=86_400_000)
    text: str = Field(max_length=300)


class SharedLyricsUpsertRequest(BaseModel):
    is_synced: bool
    lines: list[SharedLyricLineModel] = Field(default_factory=list, max_length=1500)
    full_text: str = Field(default="", max_length=32_000)
    source: Literal["lrclib"]
    model: str | None = Field(default=None, max_length=64)
    language: str | None = Field(default=None, max_length=32)


class SharedLyricsResponse(BaseModel):
    exists: bool = False
    track_id: str
    is_synced: bool = False
    lines: list[SharedLyricLineModel] = Field(default_factory=list)
    full_text: str = ""
    source: str | None = None
    origin: str | None = None
    custom_entry_id: int | None = None
    author_name: str | None = None
    author_handle: str | None = None
    custom_count: int = 0
    model: str | None = None
    language: str | None = None
    updated_at_ms: int = 0


class UserLyricsUpsertRequest(BaseModel):
    is_synced: bool = False
    lines: list[SharedLyricLineModel] = Field(default_factory=list, max_length=1500)
    full_text: str = Field(default="", max_length=32_000)
    custom_entry_id: int | None = Field(default=None, ge=1)


class CustomLyricsPublishRequest(BaseModel):
    is_synced: bool
    lines: list[SharedLyricLineModel] = Field(default_factory=list, max_length=1500)
    full_text: str = Field(default="", max_length=32_000)
    note: str = Field(default="", max_length=160)


class CustomLyricsEntryOut(BaseModel):
    id: int
    track_id: str
    author_uid: int
    author_name: str
    author_handle: str | None = None
    author_avatar_url: str | None = None
    is_synced: bool
    lines: list[SharedLyricLineModel] = Field(default_factory=list)
    full_text: str = ""
    note: str = ""
    upvotes: int = 0
    downvotes: int = 0
    score: int = 0
    my_vote: int = 0
    is_mine: bool = False
    is_selected: bool = False
    created_at_ms: int = 0
    updated_at_ms: int = 0


class CustomLyricsListResponse(BaseModel):
    track_id: str
    entries: list[CustomLyricsEntryOut] = Field(default_factory=list)
    selected_entry_id: int | None = None


class CustomLyricsVoteRequest(BaseModel):
    vote: Literal[-1, 0, 1]


class AsrJobInitRequest(BaseModel):
    track_id: str = Field(min_length=1, max_length=64)
    duration_ms: int = Field(ge=1000, le=1_800_000)
    total_chunks: int = Field(ge=1, le=20)
    total_bytes: int = Field(ge=16, le=20 * 1024 * 1024)


class AsrJobStatusResponse(BaseModel):
    job_id: str
    track_id: str
    status: str
    is_private: bool = False
    received_chunks: int = 0
    total_chunks: int = 0
    progress_pct: int = 0
    queue_position: int = 0
    queue_total: int = 0
    eta_seconds: int = 0
    error_message: str | None = None
    lines: list[SharedLyricLineModel] = Field(default_factory=list)
    language: str | None = None


class UploadedTrackOut(BaseModel):
    track_id: str
    owner_uid: int
    title: str
    artists: str
    album_title: str | None = None
    duration_ms: int = 0
    codec: str = "mp3"
    size_bytes: int = 0
    cover_url: str | None = None
    created_at_ms: int = 0


class MediaUploadInitRequest(BaseModel):
    sha256: str = Field(min_length=64, max_length=64)
    title: str = Field(min_length=1, max_length=200)
    artists: str = Field(default="Unknown Artist", max_length=200)
    album_title: str | None = Field(default=None, max_length=200)
    duration_ms: int = Field(default=0, ge=0, le=3_600_000)
    total_chunks: int = Field(ge=1, le=32)
    total_bytes: int = Field(ge=16, le=35 * 1024 * 1024)


class MediaUploadInitResponse(BaseModel):
    upload_id: str = ""
    status: str = "uploading"
    track: UploadedTrackOut | None = None


class UploadedTracksBatchRequest(BaseModel):
    track_ids: list[str] = Field(default_factory=list, max_length=200)


class UploadedTracksBatchResponse(BaseModel):
    tracks: list[UploadedTrackOut] = Field(default_factory=list)


class MediaStreamUrlResponse(BaseModel):
    track_id: str
    url: str
    codec: str
    mime_type: str
    size_bytes: int
    expires_at: int


class PlaylistUploadedTrackOut(BaseModel):
    position: int
    added_at_ms: int
    track: UploadedTrackOut


class PlaylistUploadedTracksResponse(BaseModel):
    playlist_key: str
    items: list[PlaylistUploadedTrackOut] = Field(default_factory=list)


class PlaylistUploadedTrackAttachRequest(BaseModel):
    track_id: str = Field(min_length=1, max_length=64)
    position: int = Field(default=0, ge=0, le=5000)


class PlaylistTrackPositionIn(BaseModel):
    track_id: str = Field(min_length=1, max_length=64)
    position: int = Field(ge=0, le=5000)


class PlaylistUploadedTracksReorderRequest(BaseModel):
    items: list[PlaylistTrackPositionIn] = Field(default_factory=list, max_length=500)


class TrackMoodRequest(BaseModel):
    title: str = Field(default="", max_length=200)
    artists: str = Field(default="", max_length=200)
    lyrics_snippet: str | None = Field(default=None, max_length=2400)
    bpm: float | None = Field(default=None, ge=0.0, le=300.0)
    energy: float | None = Field(default=None, ge=0.0, le=1.0)
    bass_energy: float | None = Field(default=None, ge=0.0, le=1.0)
    mid_energy: float | None = Field(default=None, ge=0.0, le=1.0)
    high_energy: float | None = Field(default=None, ge=0.0, le=1.0)
    dynamism: float | None = Field(default=None, ge=0.0, le=1.0)


class TrackMoodResponse(BaseModel):
    track_id: str
    mood: str
    valence: float = 0.0
    arousal: float = 0.0
    confidence: float = 0.5
    source: str = "heuristic"
    model: str | None = None


class TrackMoodBatchItem(BaseModel):
    track_id: str = Field(min_length=1, max_length=64)
    title: str = Field(default="", max_length=200)
    artists: str = Field(default="", max_length=200)
    lyrics_snippet: str | None = Field(default=None, max_length=2400)


class TrackMoodBatchRequest(BaseModel):
    tracks: list[TrackMoodBatchItem] = Field(default_factory=list, max_length=60)
    max_analyze: int = Field(default=2, ge=0, le=5)


class TrackMoodBatchResponse(BaseModel):
    results: list[TrackMoodResponse] = Field(default_factory=list)
    pending_count: int = 0
    rate_limited: bool = False
