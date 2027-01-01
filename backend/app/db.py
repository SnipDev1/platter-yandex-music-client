from __future__ import annotations

import asyncio
from collections import OrderedDict
import json
import os
import time
from datetime import datetime, timezone
from typing import Any

import asyncpg

from app.models import (
    ArtistAvatarIn,
    BaselineCountIn,
    HiddenTrackIn,
    HistoryRecordIn,
    PlayEventIn,
    PlaybackCrateIn,
    PlaybackStateResponse,
    PlaybackStateUpsertRequest,
    PlaybackTrackIn,
    SharedLyricLineModel,
    SharedLyricsResponse,
    SharedLyricsUpsertRequest,
    StatsSummaryResponse,
    WavePresetIn,
    WavePresetOut,
)
from app.stats_service import (
    HiddenEntry,
    StoredArtistRef,
    StoredPlayEvent,
    compute_stats_summary,
    resolve_zone,
)

SUMMARY_CACHE_TTL_SEC = 60.0
SUMMARY_CACHE_MAX_ENTRIES = 512


class _SummaryCache:
    """Bounded LRU+TTL cache for per-user stats summaries, invalidated on any stats write."""

    def __init__(self, ttl_sec: float = SUMMARY_CACHE_TTL_SEC, max_entries: int = SUMMARY_CACHE_MAX_ENTRIES) -> None:
        self.ttl_sec = ttl_sec
        self.max_entries = max_entries
        self._entries: OrderedDict[tuple[int, int, str, str], tuple[float, StatsSummaryResponse]] = OrderedDict()

    def get(self, key: tuple[int, int, str, str]) -> StatsSummaryResponse | None:
        entry = self._entries.get(key)
        if entry is None:
            return None
        expires_at, summary = entry
        if time.monotonic() >= expires_at:
            self._entries.pop(key, None)
            return None
        self._entries.move_to_end(key)
        return summary

    def put(self, key: tuple[int, int, str, str], summary: StatsSummaryResponse) -> None:
        self._entries[key] = (time.monotonic() + self.ttl_sec, summary)
        self._entries.move_to_end(key)
        while len(self._entries) > self.max_entries:
            self._entries.popitem(last=False)

    def invalidate_uid(self, uid: int) -> None:
        stale = [k for k in self._entries if k[1] == uid]
        for k in stale:
            self._entries.pop(k, None)

    def clear(self) -> None:
        self._entries.clear()


_summary_cache = _SummaryCache()


def invalidate_summary_cache(uid: int) -> None:
    _summary_cache.invalidate_uid(uid)


def clear_summary_cache() -> None:
    _summary_cache.clear()

SCHEMA_SQL = """
CREATE TABLE IF NOT EXISTS users (
    uid BIGINT PRIMARY KEY,
    login TEXT NOT NULL DEFAULT '',
    created_at_ms BIGINT NOT NULL,
    last_seen_at_ms BIGINT NOT NULL
);

ALTER TABLE users ADD COLUMN IF NOT EXISTS display_name TEXT NOT NULL DEFAULT '';
ALTER TABLE users ADD COLUMN IF NOT EXISTS handle TEXT;
ALTER TABLE users ADD COLUMN IF NOT EXISTS friend_code TEXT;
ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_url TEXT;
ALTER TABLE users ADD COLUMN IF NOT EXISTS privacy_json JSONB NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE users ADD COLUMN IF NOT EXISTS playlists_json JSONB NOT NULL DEFAULT '[]'::jsonb;

CREATE UNIQUE INDEX IF NOT EXISTS idx_users_handle_lower
    ON users (LOWER(handle))
    WHERE handle IS NOT NULL AND handle <> '';

CREATE UNIQUE INDEX IF NOT EXISTS idx_users_friend_code
    ON users (friend_code)
    WHERE friend_code IS NOT NULL AND friend_code <> '';

CREATE TABLE IF NOT EXISTS friendships (
    uid_a BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    uid_b BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    status TEXT NOT NULL,
    requester_uid BIGINT NOT NULL,
    created_at_ms BIGINT NOT NULL,
    updated_at_ms BIGINT NOT NULL,
    PRIMARY KEY (uid_a, uid_b),
    CHECK (uid_a < uid_b)
);

CREATE INDEX IF NOT EXISTS idx_friendships_a_status ON friendships (uid_a, status);
CREATE INDEX IF NOT EXISTS idx_friendships_b_status ON friendships (uid_b, status);

CREATE TABLE IF NOT EXISTS friend_inbox_items (
    id BIGSERIAL PRIMARY KEY,
    from_uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    to_uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    kind TEXT NOT NULL,
    payload_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at_ms BIGINT NOT NULL,
    read_at_ms BIGINT
);

CREATE INDEX IF NOT EXISTS idx_friend_inbox_to_created ON friend_inbox_items (to_uid, created_at_ms DESC);

CREATE TABLE IF NOT EXISTS user_avatars (
    uid BIGINT PRIMARY KEY REFERENCES users(uid) ON DELETE CASCADE,
    content_type TEXT NOT NULL,
    data BYTEA NOT NULL,
    updated_at_ms BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS device_push_tokens (
    uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    device_id TEXT NOT NULL,
    fcm_token TEXT NOT NULL,
    platform TEXT NOT NULL DEFAULT 'android',
    updated_at_ms BIGINT NOT NULL,
    PRIMARY KEY (uid, device_id)
);

CREATE INDEX IF NOT EXISTS idx_device_push_tokens_uid ON device_push_tokens (uid);

CREATE TABLE IF NOT EXISTS chats (
    id BIGSERIAL PRIMARY KEY,
    kind TEXT NOT NULL,
    title TEXT NOT NULL DEFAULT '',
    dm_pair_key TEXT UNIQUE,
    creator_uid BIGINT NOT NULL,
    created_at_ms BIGINT NOT NULL,
    updated_at_ms BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS chat_members (
    chat_id BIGINT NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
    uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    role TEXT NOT NULL DEFAULT 'member',
    joined_at_ms BIGINT NOT NULL,
    last_read_message_id BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (chat_id, uid)
);

CREATE INDEX IF NOT EXISTS idx_chat_members_uid ON chat_members (uid);

CREATE TABLE IF NOT EXISTS chat_messages (
    id BIGSERIAL PRIMARY KEY,
    chat_id BIGINT NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
    sender_uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    kind TEXT NOT NULL,
    text TEXT NOT NULL DEFAULT '',
    attachment_json JSONB,
    created_at_ms BIGINT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_chat_messages_chat_id_id ON chat_messages (chat_id, id DESC);

ALTER TABLE chats ADD COLUMN IF NOT EXISTS avatar_url TEXT;
ALTER TABLE chats ADD COLUMN IF NOT EXISTS active_room_code TEXT;
ALTER TABLE chat_messages ADD COLUMN IF NOT EXISTS reply_to_message_id BIGINT;

CREATE TABLE IF NOT EXISTS chat_message_reactions (
    message_id BIGINT NOT NULL REFERENCES chat_messages(id) ON DELETE CASCADE,
    uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    emoji TEXT NOT NULL,
    created_at_ms BIGINT NOT NULL,
    PRIMARY KEY (message_id, uid, emoji)
);

CREATE INDEX IF NOT EXISTS idx_chat_msg_reactions_msg ON chat_message_reactions (message_id);

CREATE TABLE IF NOT EXISTS chat_avatars (
    chat_id BIGINT PRIMARY KEY REFERENCES chats(id) ON DELETE CASCADE,
    content_type TEXT NOT NULL,
    data BYTEA NOT NULL,
    updated_at_ms BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS chat_images (
    image_id TEXT PRIMARY KEY,
    chat_id BIGINT NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
    uploader_uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    content_type TEXT NOT NULL,
    data BYTEA NOT NULL,
    width INTEGER NOT NULL DEFAULT 0,
    height INTEGER NOT NULL DEFAULT 0,
    created_at_ms BIGINT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_chat_images_chat ON chat_images (chat_id, created_at_ms DESC);

CREATE TABLE IF NOT EXISTS track_comments (
    id BIGSERIAL PRIMARY KEY,
    track_id TEXT NOT NULL,
    author_uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    body TEXT NOT NULL,
    track_title TEXT NOT NULL DEFAULT '',
    track_artists TEXT NOT NULL DEFAULT '',
    cover_uri TEXT,
    created_at_ms BIGINT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_track_comments_track_created ON track_comments (track_id, created_at_ms DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_track_comments_author ON track_comments (author_uid, created_at_ms DESC);

CREATE TABLE IF NOT EXISTS play_events (
    id BIGSERIAL PRIMARY KEY,
    uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    play_id TEXT NOT NULL,
    track_id TEXT NOT NULL,
    album_id TEXT,
    played_at_ms BIGINT NOT NULL,
    listened_ms INTEGER NOT NULL DEFAULT 0,
    source TEXT NOT NULL,
    artists_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    cover_uri TEXT,
    UNIQUE (uid, play_id)
);

CREATE INDEX IF NOT EXISTS idx_play_events_uid_track ON play_events (uid, track_id);
CREATE INDEX IF NOT EXISTS idx_play_events_uid_played ON play_events (uid, played_at_ms DESC);

CREATE TABLE IF NOT EXISTS track_baselines (
    uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    track_id TEXT NOT NULL,
    baseline_count INTEGER NOT NULL DEFAULT 0,
    updated_at_ms BIGINT NOT NULL,
    PRIMARY KEY (uid, track_id)
);

CREATE TABLE IF NOT EXISTS hidden_tracks (
    uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    track_id TEXT NOT NULL,
    removed_at_ms BIGINT NOT NULL,
    removed_date TEXT NOT NULL DEFAULT '',
    PRIMARY KEY (uid, track_id)
);

CREATE TABLE IF NOT EXISTS playback_states (
    uid BIGINT PRIMARY KEY REFERENCES users(uid) ON DELETE CASCADE,
    device_id TEXT NOT NULL DEFAULT '',
    updated_at_ms BIGINT NOT NULL,
    position_ms BIGINT NOT NULL DEFAULT 0,
    current_index INTEGER NOT NULL DEFAULT 0,
    repeat_mode TEXT NOT NULL DEFAULT 'OFF',
    is_shuffle BOOLEAN NOT NULL DEFAULT FALSE,
    state_json JSONB NOT NULL
);

CREATE TABLE IF NOT EXISTS artist_meta (
    uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    artist_id BIGINT NOT NULL,
    name TEXT NOT NULL,
    cover_uri TEXT,
    updated_at_ms BIGINT NOT NULL,
    PRIMARY KEY (uid, artist_id)
);

CREATE TABLE IF NOT EXISTS wave_presets (
    uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    preset_id TEXT NOT NULL,
    name TEXT NOT NULL,
    mood_energy TEXT,
    diversity TEXT,
    language TEXT,
    updated_at_ms BIGINT NOT NULL,
    PRIMARY KEY (uid, preset_id)
);

CREATE INDEX IF NOT EXISTS idx_wave_presets_uid_updated ON wave_presets (uid, updated_at_ms DESC, preset_id ASC);

CREATE TABLE IF NOT EXISTS shared_track_lyrics (
    track_id TEXT PRIMARY KEY,
    is_synced BOOLEAN NOT NULL,
    lines_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    full_text TEXT NOT NULL DEFAULT '',
    source TEXT NOT NULL,
    model TEXT,
    language TEXT,
    contributor_uid BIGINT REFERENCES users(uid) ON DELETE SET NULL,
    updated_at_ms BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS custom_lyrics_entries (
    id BIGSERIAL PRIMARY KEY,
    track_id TEXT NOT NULL,
    author_uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    is_synced BOOLEAN NOT NULL,
    lines_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    full_text TEXT NOT NULL DEFAULT '',
    note TEXT NOT NULL DEFAULT '',
    upvotes INTEGER NOT NULL DEFAULT 0,
    downvotes INTEGER NOT NULL DEFAULT 0,
    score INTEGER NOT NULL DEFAULT 0,
    created_at_ms BIGINT NOT NULL,
    updated_at_ms BIGINT NOT NULL,
    UNIQUE (track_id, author_uid)
);

CREATE INDEX IF NOT EXISTS idx_custom_lyrics_track_score ON custom_lyrics_entries (track_id, score DESC, updated_at_ms DESC);

CREATE TABLE IF NOT EXISTS custom_lyrics_votes (
    entry_id BIGINT NOT NULL REFERENCES custom_lyrics_entries(id) ON DELETE CASCADE,
    uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    vote SMALLINT NOT NULL CHECK (vote IN (-1, 1)),
    updated_at_ms BIGINT NOT NULL,
    PRIMARY KEY (entry_id, uid)
);

CREATE TABLE IF NOT EXISTS user_track_lyrics (
    uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    track_id TEXT NOT NULL,
    mode TEXT NOT NULL CHECK (mode IN ('personal', 'custom_ref')),
    custom_entry_id BIGINT REFERENCES custom_lyrics_entries(id) ON DELETE SET NULL,
    is_synced BOOLEAN NOT NULL DEFAULT FALSE,
    lines_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    full_text TEXT NOT NULL DEFAULT '',
    updated_at_ms BIGINT NOT NULL,
    PRIMARY KEY (uid, track_id)
);

CREATE TABLE IF NOT EXISTS lyrics_asr_jobs (
    job_id TEXT PRIMARY KEY,
    track_id TEXT NOT NULL,
    owner_uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    is_private BOOLEAN NOT NULL DEFAULT FALSE,
    status TEXT NOT NULL,
    audio_path TEXT,
    duration_ms INTEGER NOT NULL DEFAULT 0,
    total_chunks INTEGER NOT NULL DEFAULT 0,
    received_chunks INTEGER NOT NULL DEFAULT 0,
    total_bytes BIGINT NOT NULL DEFAULT 0,
    progress_pct INTEGER NOT NULL DEFAULT 0,
    processing_ms INTEGER,
    error_message TEXT,
    result_lines_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    result_language TEXT,
    created_at_ms BIGINT NOT NULL,
    updated_at_ms BIGINT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_asr_jobs_status_created ON lyrics_asr_jobs (status, created_at_ms ASC);
CREATE INDEX IF NOT EXISTS idx_asr_jobs_track_status ON lyrics_asr_jobs (track_id, status);
CREATE INDEX IF NOT EXISTS idx_asr_jobs_owner_status ON lyrics_asr_jobs (owner_uid, status);

CREATE TABLE IF NOT EXISTS uploaded_tracks (
    track_id TEXT PRIMARY KEY,
    owner_uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    sha256 TEXT NOT NULL,
    title TEXT NOT NULL,
    artists TEXT NOT NULL,
    album_title TEXT,
    duration_ms INTEGER NOT NULL DEFAULT 0,
    codec TEXT NOT NULL DEFAULT 'mp3',
    mime_type TEXT NOT NULL DEFAULT 'audio/mpeg',
    size_bytes BIGINT NOT NULL DEFAULT 0,
    audio_path TEXT NOT NULL,
    cover_path TEXT,
    cover_mime TEXT,
    created_at_ms BIGINT NOT NULL,
    UNIQUE (owner_uid, sha256)
);

CREATE TABLE IF NOT EXISTS uploaded_track_uploads (
    upload_id TEXT PRIMARY KEY,
    owner_uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    sha256 TEXT NOT NULL,
    title TEXT NOT NULL,
    artists TEXT NOT NULL,
    album_title TEXT,
    duration_ms INTEGER NOT NULL DEFAULT 0,
    total_chunks INTEGER NOT NULL DEFAULT 0,
    received_chunks INTEGER NOT NULL DEFAULT 0,
    total_bytes BIGINT NOT NULL DEFAULT 0,
    staging_path TEXT NOT NULL,
    cover_staging_path TEXT,
    cover_ext TEXT,
    created_at_ms BIGINT NOT NULL,
    updated_at_ms BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS playlist_uploaded_tracks (
    playlist_key TEXT NOT NULL,
    owner_uid BIGINT NOT NULL REFERENCES users(uid) ON DELETE CASCADE,
    track_id TEXT NOT NULL REFERENCES uploaded_tracks(track_id) ON DELETE CASCADE,
    position INTEGER NOT NULL DEFAULT 0,
    added_at_ms BIGINT NOT NULL,
    PRIMARY KEY (playlist_key, track_id)
);

CREATE INDEX IF NOT EXISTS idx_playlist_uploaded_tracks_key_pos ON playlist_uploaded_tracks (playlist_key, position ASC);

CREATE TABLE IF NOT EXISTS track_moods (
    track_id TEXT PRIMARY KEY,
    mood TEXT NOT NULL,
    confidence REAL NOT NULL DEFAULT 0.7,
    valence REAL NOT NULL DEFAULT 0.0,
    arousal REAL NOT NULL DEFAULT 0.0,
    source TEXT NOT NULL,
    model TEXT,
    updated_at_ms BIGINT NOT NULL
);
"""


def _acquire_conn(pool: asyncpg.Pool) -> Any:
    try:
        return pool.acquire(timeout=5.0)
    except TypeError:
        return pool.acquire()


async def create_db_pool() -> asyncpg.Pool:
    dsn = os.environ.get("DATABASE_URL", "").strip()
    if not dsn:
        raise RuntimeError("DATABASE_URL must be configured")
    pool = await asyncpg.create_pool(dsn=dsn, min_size=2, max_size=12, command_timeout=15)
    async with _acquire_conn(pool) as conn:
        await conn.execute(SCHEMA_SQL)
    return pool


async def touch_user(pool: asyncpg.Pool, uid: int, login: str = "") -> None:
    now_ms = int(time.time() * 1000)
    async with _acquire_conn(pool) as conn:
        await conn.execute(
            """
            INSERT INTO users (uid, login, created_at_ms, last_seen_at_ms)
            VALUES ($1, $2, $3, $3)
            ON CONFLICT (uid) DO UPDATE SET
                login = CASE WHEN EXCLUDED.login <> '' THEN EXCLUDED.login ELSE users.login END,
                last_seen_at_ms = EXCLUDED.last_seen_at_ms
            """,
            uid,
            login,
            now_ms,
        )


def _artists_json_str(artists: list) -> str:
    return json.dumps([{"id": a.id, "name": a.name} for a in artists], ensure_ascii=False)


async def insert_platter_events(
    pool: asyncpg.Pool,
    uid: int,
    events: list[PlayEventIn],
) -> int:
    now_ms = int(time.time() * 1000)
    accepted = 0
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await conn.execute(
                """
                INSERT INTO users (uid, login, created_at_ms, last_seen_at_ms)
                VALUES ($1, '', $2, $2)
                ON CONFLICT (uid) DO UPDATE SET last_seen_at_ms = EXCLUDED.last_seen_at_ms
                """,
                uid,
                now_ms,
            )

            hidden_rows = await conn.fetch(
                "SELECT track_id, removed_at_ms FROM hidden_tracks WHERE uid = $1 AND track_id = ANY($2::text[])",
                uid,
                list({e.track_id for e in events}),
            )
            hidden_map = {r["track_id"]: r["removed_at_ms"] for r in hidden_rows}

            unhide_ids: set[str] = set()
            to_insert: list[tuple] = []
            artist_pairs: dict[int, tuple[str, str | None]] = {}

            for ev in events:
                removed_ms = hidden_map.get(ev.track_id)
                if removed_ms is not None:
                    if ev.played_at_ms <= removed_ms:
                        continue
                    unhide_ids.add(ev.track_id)

                artists_str = _artists_json_str(ev.artists)
                to_insert.append(
                    (
                        uid,
                        ev.play_id,
                        ev.track_id,
                        ev.album_id,
                        ev.played_at_ms,
                        ev.listened_ms,
                        "platter",
                        artists_str,
                        ev.cover_uri,
                    )
                )
                for a in ev.artists:
                    prev = artist_pairs.get(a.id)
                    artist_pairs[a.id] = (a.name, prev[1] if prev else None)

            if unhide_ids:
                await conn.execute(
                    "DELETE FROM hidden_tracks WHERE uid = $1 AND track_id = ANY($2::text[])",
                    uid,
                    sorted(unhide_ids),
                )

            if to_insert:
                to_insert.sort(key=lambda r: r[1])
                await conn.executemany(
                    """
                    INSERT INTO play_events (
                        uid, play_id, track_id, album_id, played_at_ms, listened_ms, source, artists_json, cover_uri
                    )
                    VALUES ($1, $2, $3, $4, $5, $6, $7, $8::jsonb, $9)
                    ON CONFLICT (uid, play_id) DO UPDATE SET
                        listened_ms = GREATEST(play_events.listened_ms, EXCLUDED.listened_ms)
                    """,
                    to_insert,
                )
                accepted = len(to_insert)

            if artist_pairs:
                await conn.executemany(
                    """
                    INSERT INTO artist_meta (uid, artist_id, name, cover_uri, updated_at_ms)
                    VALUES ($1, $2, $3, $4, $5)
                    ON CONFLICT (uid, artist_id) DO UPDATE SET
                        name = EXCLUDED.name,
                        cover_uri = COALESCE(EXCLUDED.cover_uri, artist_meta.cover_uri),
                        updated_at_ms = EXCLUDED.updated_at_ms
                    """,
                    [(uid, aid, nm, cov, now_ms) for aid, (nm, cov) in sorted(artist_pairs.items())],
                )
    invalidate_summary_cache(uid)
    return accepted


async def sync_user_snapshot(
    pool: asyncpg.Pool,
    uid: int,
    history_records: list[HistoryRecordIn],
    likes_baselines: list[BaselineCountIn],
    artist_avatars: list[ArtistAvatarIn],
    hidden_tracks: list[HiddenTrackIn],
    tz_name: str | None = "UTC",
) -> tuple[int, int]:
    now_ms = int(time.time() * 1000)
    tz = resolve_zone(tz_name)
    hist_upserts = 0
    base_upserts = 0

    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await conn.execute(
                """
                INSERT INTO users (uid, login, created_at_ms, last_seen_at_ms)
                VALUES ($1, '', $2, $2)
                ON CONFLICT (uid) DO UPDATE SET last_seen_at_ms = EXCLUDED.last_seen_at_ms
                """,
                uid,
                now_ms,
            )

            # Apply any locally deleted tracks sent from client first
            if hidden_tracks:
                hidden_params: list[tuple] = []
                del_event_params: list[tuple] = []
                del_baseline_ids: list[str] = []
                for h in hidden_tracks:
                    r_date = h.removed_date or datetime.fromtimestamp(
                        h.removed_at_ms / 1000.0, tz=timezone.utc
                    ).astimezone(tz).date().isoformat()
                    hidden_params.append((uid, h.track_id, h.removed_at_ms, r_date))
                    del_event_params.append((uid, h.track_id, h.removed_at_ms))
                    del_baseline_ids.append(h.track_id)

                hidden_params.sort(key=lambda r: r[1])
                del_event_params.sort(key=lambda r: r[1])
                del_baseline_ids.sort()
                await conn.executemany(
                    """
                    INSERT INTO hidden_tracks (uid, track_id, removed_at_ms, removed_date)
                    VALUES ($1, $2, $3, $4)
                    ON CONFLICT (uid, track_id) DO UPDATE SET
                        removed_at_ms = GREATEST(hidden_tracks.removed_at_ms, EXCLUDED.removed_at_ms),
                        removed_date = GREATEST(hidden_tracks.removed_date, EXCLUDED.removed_date)
                    """,
                    hidden_params,
                )
                await conn.executemany(
                    "DELETE FROM play_events WHERE uid = $1 AND track_id = $2 AND played_at_ms <= $3",
                    del_event_params,
                )
                await conn.execute(
                    "DELETE FROM track_baselines WHERE uid = $1 AND track_id = ANY($2::text[])",
                    uid,
                    del_baseline_ids,
                )

            hidden_rows = await conn.fetch(
                "SELECT track_id, removed_at_ms, removed_date FROM hidden_tracks WHERE uid = $1",
                uid,
            )
            hidden_map = {
                r["track_id"]: HiddenEntry(r["removed_at_ms"], r["removed_date"] or None)
                for r in hidden_rows
            }

            hist_params: list[tuple] = []
            artist_pairs: dict[int, tuple[str, str | None]] = {}
            unhide_ids: set[str] = set()

            for rec in history_records:
                h_entry = hidden_map.get(rec.track_id)
                if h_entry is not None:
                    cutoff_date = h_entry.removed_date or datetime.fromtimestamp(
                        h_entry.removed_at_ms / 1000.0, tz=timezone.utc
                    ).astimezone(tz).date().isoformat()
                    if rec.date <= cutoff_date:
                        continue
                    unhide_ids.add(rec.track_id)

                play_id = f"yh:{rec.date}:{rec.track_id}:{rec.ordinal}"
                hist_params.append(
                    (
                        uid,
                        play_id,
                        rec.track_id,
                        rec.album_id,
                        rec.played_at_ms,
                        0,
                        "yandex_history",
                        _artists_json_str(rec.artists),
                        rec.cover_uri,
                    )
                )
                for a in rec.artists:
                    prev = artist_pairs.get(a.id)
                    artist_pairs[a.id] = (a.name, prev[1] if prev else None)

            if unhide_ids:
                await conn.execute(
                    "DELETE FROM hidden_tracks WHERE uid = $1 AND track_id = ANY($2::text[])",
                    uid,
                    sorted(unhide_ids),
                )
                for tid in unhide_ids:
                    hidden_map.pop(tid, None)

            if hist_params:
                hist_params.sort(key=lambda r: r[1])
                await conn.executemany(
                    """
                    INSERT INTO play_events (
                        uid, play_id, track_id, album_id, played_at_ms, listened_ms, source, artists_json, cover_uri
                    )
                    VALUES ($1, $2, $3, $4, $5, $6, $7, $8::jsonb, $9)
                    ON CONFLICT (uid, play_id) DO UPDATE SET
                        artists_json = CASE
                            WHEN jsonb_array_length(EXCLUDED.artists_json) > 0 THEN EXCLUDED.artists_json
                            ELSE play_events.artists_json
                        END,
                        cover_uri = COALESCE(EXCLUDED.cover_uri, play_events.cover_uri)
                    """,
                    hist_params,
                )
                hist_upserts = len(hist_params)

            base_params: list[tuple] = []
            for item in likes_baselines:
                if item.track_id in hidden_map:
                    continue
                base_params.append((uid, item.track_id, item.count, now_ms))
            if base_params:
                base_params.sort(key=lambda r: r[1])
                await conn.executemany(
                    """
                    INSERT INTO track_baselines (uid, track_id, baseline_count, updated_at_ms)
                    VALUES ($1, $2, $3, $4)
                    ON CONFLICT (uid, track_id) DO UPDATE SET
                        baseline_count = GREATEST(track_baselines.baseline_count, EXCLUDED.baseline_count),
                        updated_at_ms = EXCLUDED.updated_at_ms
                    """,
                    base_params,
                )
                base_upserts = len(base_params)

            for av in artist_avatars:
                artist_pairs[av.artist_id] = (av.name, av.cover_uri)

            if artist_pairs:
                await conn.executemany(
                    """
                    INSERT INTO artist_meta (uid, artist_id, name, cover_uri, updated_at_ms)
                    VALUES ($1, $2, $3, $4, $5)
                    ON CONFLICT (uid, artist_id) DO UPDATE SET
                        name = EXCLUDED.name,
                        cover_uri = COALESCE(EXCLUDED.cover_uri, artist_meta.cover_uri),
                        updated_at_ms = EXCLUDED.updated_at_ms
                    """,
                    [(uid, aid, nm, cov, now_ms) for aid, (nm, cov) in sorted(artist_pairs.items())],
                )

    invalidate_summary_cache(uid)
    return hist_upserts, base_upserts


def _build_summary_sync(
    uid: int,
    event_rows: list[Any],
    baseline_rows: list[Any],
    hidden_rows: list[Any],
    artist_rows: list[Any],
    tz_name: str | None,
) -> StatsSummaryResponse:
    events: list[StoredPlayEvent] = []
    for r in event_rows:
        raw_artists = json.loads(r["artists_json"] or "[]")
        refs = tuple(
            StoredArtistRef(id=int(a["id"]), name=str(a["name"]))
            for a in raw_artists
            if isinstance(a, dict) and a.get("id") and a.get("name")
        )
        events.append(
            StoredPlayEvent(
                track_id=r["track_id"],
                played_at_ms=int(r["played_at_ms"]),
                source=r["source"],
                artists=refs,
                cover_uri=r["cover_uri"],
                album_id=r.get("album_id"),
                listened_ms=int(r.get("listened_ms") or 0),
            )
        )

    baselines = {r["track_id"]: int(r["baseline_count"]) for r in baseline_rows}
    hidden_map = {
        r["track_id"]: HiddenEntry(int(r["removed_at_ms"]), r["removed_date"] or None)
        for r in hidden_rows
    }
    artist_avatars = {int(r["artist_id"]): r["cover_uri"] for r in artist_rows if r["cover_uri"]}
    artist_names = {int(r["artist_id"]): r["name"] for r in artist_rows if r["name"]}

    return compute_stats_summary(
        uid=uid,
        events=events,
        baselines=baselines,
        artist_avatars=artist_avatars,
        artist_names_lookup=artist_names,
        hidden_map=hidden_map,
        tz_name=tz_name,
    )


async def load_user_summary(
    pool: asyncpg.Pool,
    uid: int,
    tz_name: str | None = "UTC",
) -> StatsSummaryResponse:
    tz_key = (tz_name or "UTC").strip() or "UTC"
    day_key = datetime.now(resolve_zone(tz_key)).date().isoformat()
    cache_key = (id(pool), uid, tz_key, day_key)
    cached = _summary_cache.get(cache_key)
    if cached is not None:
        return cached

    async with _acquire_conn(pool) as conn:
        event_rows = await conn.fetch(
            "SELECT track_id, album_id, played_at_ms, listened_ms, source, artists_json::text, cover_uri FROM play_events WHERE uid = $1",
            uid,
        )
        baseline_rows = await conn.fetch(
            "SELECT track_id, baseline_count FROM track_baselines WHERE uid = $1",
            uid,
        )
        hidden_rows = await conn.fetch(
            "SELECT track_id, removed_at_ms, removed_date FROM hidden_tracks WHERE uid = $1",
            uid,
        )
        artist_rows = await conn.fetch(
            "SELECT artist_id, name, cover_uri FROM artist_meta WHERE uid = $1",
            uid,
        )

    summary = await asyncio.to_thread(
        _build_summary_sync,
        uid,
        event_rows,
        baseline_rows,
        hidden_rows,
        artist_rows,
        tz_name,
    )
    _summary_cache.put(cache_key, summary)
    return summary


async def remove_track_stats(
    pool: asyncpg.Pool,
    uid: int,
    track_id: str,
    tz_name: str | None = "UTC",
) -> StatsSummaryResponse:
    now_ms = int(time.time() * 1000)
    tz = resolve_zone(tz_name)
    today_str = datetime.now(tz).date().isoformat()

    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await conn.execute(
                "DELETE FROM play_events WHERE uid = $1 AND track_id = $2",
                uid,
                track_id,
            )
            await conn.execute(
                "DELETE FROM track_baselines WHERE uid = $1 AND track_id = $2",
                uid,
                track_id,
            )
            await conn.execute(
                """
                INSERT INTO users (uid, login, created_at_ms, last_seen_at_ms)
                VALUES ($1, '', $2, $2)
                ON CONFLICT (uid) DO NOTHING
                """,
                uid,
                now_ms,
            )
            await conn.execute(
                """
                INSERT INTO hidden_tracks (uid, track_id, removed_at_ms, removed_date)
                VALUES ($1, $2, $3, $4)
                ON CONFLICT (uid, track_id) DO UPDATE SET
                    removed_at_ms = EXCLUDED.removed_at_ms,
                    removed_date = EXCLUDED.removed_date
                """,
                uid,
                track_id,
                now_ms,
                today_str,
            )

    invalidate_summary_cache(uid)
    return await load_user_summary(pool, uid, tz_name)


async def clear_account_stats(pool: asyncpg.Pool, uid: int) -> None:
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await conn.execute("DELETE FROM play_events WHERE uid = $1", uid)
            await conn.execute("DELETE FROM track_baselines WHERE uid = $1", uid)
            await conn.execute("DELETE FROM hidden_tracks WHERE uid = $1", uid)
            await conn.execute("DELETE FROM artist_meta WHERE uid = $1", uid)
            await conn.execute("DELETE FROM wave_presets WHERE uid = $1", uid)
    invalidate_summary_cache(uid)


async def list_wave_presets(pool: asyncpg.Pool, uid: int) -> list[WavePresetOut]:
    async with _acquire_conn(pool) as conn:
        rows = await conn.fetch(
            """
            SELECT preset_id, name, mood_energy, diversity, language, updated_at_ms
            FROM wave_presets
            WHERE uid = $1
            ORDER BY updated_at_ms DESC, preset_id ASC
            LIMIT 24
            """,
            uid,
        )
    return [
        WavePresetOut(
            preset_id=r["preset_id"],
            name=r["name"],
            mood_energy=r["mood_energy"],
            diversity=r["diversity"],
            language=r["language"],
            updated_at_ms=int(r["updated_at_ms"]),
        )
        for r in rows
    ]


async def upsert_wave_preset(
    pool: asyncpg.Pool,
    uid: int,
    preset: WavePresetIn,
) -> list[WavePresetOut]:
    now_ms = int(time.time() * 1000)
    updated_ms = preset.updated_at_ms if preset.updated_at_ms is not None else now_ms
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await conn.execute(
                """
                INSERT INTO users (uid, login, created_at_ms, last_seen_at_ms)
                VALUES ($1, '', $2, $2)
                ON CONFLICT (uid) DO UPDATE SET last_seen_at_ms = EXCLUDED.last_seen_at_ms
                """,
                uid,
                now_ms,
            )
            await conn.execute(
                """
                INSERT INTO wave_presets (
                    uid, preset_id, name, mood_energy, diversity, language, updated_at_ms
                )
                VALUES ($1, $2, $3, $4, $5, $6, $7)
                ON CONFLICT (uid, preset_id) DO UPDATE SET
                    name = EXCLUDED.name,
                    mood_energy = EXCLUDED.mood_energy,
                    diversity = EXCLUDED.diversity,
                    language = EXCLUDED.language,
                    updated_at_ms = EXCLUDED.updated_at_ms
                WHERE EXCLUDED.updated_at_ms >= wave_presets.updated_at_ms
                """,
                uid,
                preset.preset_id,
                preset.name,
                preset.mood_energy,
                preset.diversity,
                preset.language,
                updated_ms,
            )
            await conn.execute(
                """
                DELETE FROM wave_presets
                WHERE uid = $1 AND preset_id NOT IN (
                    SELECT preset_id FROM wave_presets
                    WHERE uid = $1
                    ORDER BY updated_at_ms DESC, preset_id ASC
                    LIMIT 24
                )
                """,
                uid,
            )
    return await list_wave_presets(pool, uid)


async def delete_wave_preset(
    pool: asyncpg.Pool,
    uid: int,
    preset_id: str,
) -> list[WavePresetOut]:
    async with _acquire_conn(pool) as conn:
        await conn.execute(
            "DELETE FROM wave_presets WHERE uid = $1 AND preset_id = $2",
            uid,
            preset_id,
        )
    return await list_wave_presets(pool, uid)


async def upsert_playback_state(
    pool: asyncpg.Pool,
    uid: int,
    state: PlaybackStateUpsertRequest,
) -> tuple[int, bool]:
    now_ms = int(time.time() * 1000)
    payload_json = json.dumps(
        {
            "crate": state.crate.model_dump(mode="json"),
            "queue": [t.model_dump(mode="json") for t in state.queue],
        },
        ensure_ascii=False,
    )
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            await conn.execute(
                """
                INSERT INTO users (uid, login, created_at_ms, last_seen_at_ms)
                VALUES ($1, '', $2, $2)
                ON CONFLICT (uid) DO UPDATE SET last_seen_at_ms = EXCLUDED.last_seen_at_ms
                """,
                uid,
                now_ms,
            )
            row = await conn.fetchrow(
                """
                INSERT INTO playback_states (
                    uid, device_id, updated_at_ms, position_ms, current_index, repeat_mode, is_shuffle, state_json
                )
                VALUES ($1, $2, $3, $4, $5, $6, $7, $8::jsonb)
                ON CONFLICT (uid) DO UPDATE SET
                    device_id = EXCLUDED.device_id,
                    updated_at_ms = EXCLUDED.updated_at_ms,
                    position_ms = EXCLUDED.position_ms,
                    current_index = EXCLUDED.current_index,
                    repeat_mode = EXCLUDED.repeat_mode,
                    is_shuffle = EXCLUDED.is_shuffle,
                    state_json = EXCLUDED.state_json
                WHERE EXCLUDED.updated_at_ms >= playback_states.updated_at_ms
                RETURNING updated_at_ms
                """,
                uid,
                state.device_id,
                state.updated_at_ms,
                state.position_ms,
                state.current_index,
                state.repeat_mode,
                state.is_shuffle,
                payload_json,
            )
            if row is not None:
                return int(row["updated_at_ms"]), True
            cur = await conn.fetchval(
                "SELECT updated_at_ms FROM playback_states WHERE uid = $1",
                uid,
            )
            return int(cur or state.updated_at_ms), False


async def load_playback_state(pool: asyncpg.Pool, uid: int) -> PlaybackStateResponse:
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            """
            SELECT device_id, updated_at_ms, position_ms, current_index, repeat_mode, is_shuffle, state_json::text AS state_text
            FROM playback_states
            WHERE uid = $1
            """,
            uid,
        )
    if row is None:
        return PlaybackStateResponse(exists=False, uid=uid)
    parsed = json.loads(row["state_text"] or "{}")
    crate_raw = parsed.get("crate")
    queue_raw = parsed.get("queue") or []
    if not crate_raw or not queue_raw:
        return PlaybackStateResponse(exists=False, uid=uid)
    crate = PlaybackCrateIn.model_validate(crate_raw)
    queue = [PlaybackTrackIn.model_validate(item) for item in queue_raw]
    safe_idx = max(0, min(int(row["current_index"]), len(queue) - 1))
    return PlaybackStateResponse(
        exists=True,
        uid=uid,
        device_id=row["device_id"] or "",
        updated_at_ms=int(row["updated_at_ms"]),
        position_ms=int(row["position_ms"]),
        current_index=safe_idx,
        repeat_mode=row["repeat_mode"] or "OFF",
        is_shuffle=bool(row["is_shuffle"]),
        crate=crate,
        queue=queue,
    )


_LYRICS_SOURCE_PRIORITY: dict[str, int] = {
    "yandex": 3,
    "fckcensor": 3,
    "lrclib": 2,
    "whisper": 1,
}


async def get_shared_track_lyrics(pool: asyncpg.Pool, track_id: str) -> SharedLyricsResponse:
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            """
            SELECT track_id, is_synced, lines_json::text AS lines_text, full_text,
                   source, model, language, updated_at_ms
            FROM shared_track_lyrics
            WHERE track_id = $1
            """,
            track_id,
        )
    if row is None:
        return SharedLyricsResponse(exists=False, track_id=track_id)
    raw_lines = json.loads(row["lines_text"] or "[]")
    lines = [SharedLyricLineModel.model_validate(item) for item in raw_lines]
    return SharedLyricsResponse(
        exists=True,
        track_id=row["track_id"],
        is_synced=bool(row["is_synced"]),
        lines=lines,
        full_text=row["full_text"] or "",
        source=row["source"] or "whisper",
        model=row["model"],
        language=row["language"],
        updated_at_ms=int(row["updated_at_ms"]),
    )


async def upsert_shared_track_lyrics(
    pool: asyncpg.Pool,
    track_id: str,
    payload: SharedLyricsUpsertRequest,
    contributor_uid: int,
) -> tuple[SharedLyricsResponse, bool]:
    now_ms = int(time.time() * 1000)
    incoming_prio = _LYRICS_SOURCE_PRIORITY.get(payload.source, 1)
    lines_json = json.dumps([line.model_dump() for line in payload.lines], ensure_ascii=False)
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            existing = await conn.fetchrow(
                """
                SELECT track_id, is_synced, lines_json::text AS lines_text, full_text,
                       source, model, language, updated_at_ms
                FROM shared_track_lyrics
                WHERE track_id = $1
                FOR UPDATE
                """,
                track_id,
            )
            if existing is not None:
                existing_prio = _LYRICS_SOURCE_PRIORITY.get(str(existing["source"] or ""), 0)
                if incoming_prio < existing_prio:
                    raw_lines = json.loads(existing["lines_text"] or "[]")
                    return (
                        SharedLyricsResponse(
                            exists=True,
                            track_id=existing["track_id"],
                            is_synced=bool(existing["is_synced"]),
                            lines=[SharedLyricLineModel.model_validate(item) for item in raw_lines],
                            full_text=existing["full_text"] or "",
                            source=existing["source"] or "whisper",
                            model=existing["model"],
                            language=existing["language"],
                            updated_at_ms=int(existing["updated_at_ms"]),
                        ),
                        False,
                    )
                if (
                    incoming_prio == existing_prio
                    and bool(existing["is_synced"])
                    and not payload.is_synced
                ):
                    raw_lines = json.loads(existing["lines_text"] or "[]")
                    return (
                        SharedLyricsResponse(
                            exists=True,
                            track_id=existing["track_id"],
                            is_synced=True,
                            lines=[SharedLyricLineModel.model_validate(item) for item in raw_lines],
                            full_text=existing["full_text"] or "",
                            source=existing["source"] or "whisper",
                            model=existing["model"],
                            language=existing["language"],
                            updated_at_ms=int(existing["updated_at_ms"]),
                        ),
                        False,
                    )
            await conn.execute(
                """
                INSERT INTO shared_track_lyrics (
                    track_id, is_synced, lines_json, full_text,
                    source, model, language, contributor_uid, updated_at_ms
                )
                VALUES ($1, $2, $3::jsonb, $4, $5, $6, $7, $8, $9)
                ON CONFLICT (track_id) DO UPDATE SET
                    is_synced = EXCLUDED.is_synced,
                    lines_json = EXCLUDED.lines_json,
                    full_text = EXCLUDED.full_text,
                    source = EXCLUDED.source,
                    model = EXCLUDED.model,
                    language = EXCLUDED.language,
                    contributor_uid = EXCLUDED.contributor_uid,
                    updated_at_ms = EXCLUDED.updated_at_ms
                """,
                track_id,
                payload.is_synced,
                lines_json,
                payload.full_text,
                payload.source,
                payload.model,
                payload.language,
                contributor_uid,
                now_ms,
            )
    return (
        SharedLyricsResponse(
            exists=True,
            track_id=track_id,
            is_synced=payload.is_synced,
            lines=payload.lines,
            full_text=payload.full_text,
            source=payload.source,
            model=payload.model,
            language=payload.language,
            updated_at_ms=now_ms,
        ),
        True,
    )
