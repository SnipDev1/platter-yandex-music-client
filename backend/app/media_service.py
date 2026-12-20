from __future__ import annotations

import hashlib
import hmac
import os
import re
import shutil
import time
import uuid
from typing import Any

import asyncpg
from fastapi import HTTPException

from app.auth import get_jwt_secret
from app.lyrics_service import is_valid_audio_header, sanitize_lyrics_text
from app.models import (
    MediaStreamUrlResponse,
    MediaUploadInitRequest,
    MediaUploadInitResponse,
    PlaylistTrackPositionIn,
    PlaylistUploadedTrackOut,
    PlaylistUploadedTracksResponse,
    UploadedTrackOut,
)

MEDIA_STORAGE_DIR = os.environ.get("MEDIA_STORAGE_DIR", "/var/lib/platter-media")
MAX_MEDIA_CHUNK_BYTES = 1_500_000
MAX_MEDIA_TOTAL_BYTES = 35 * 1024 * 1024
MAX_MEDIA_CHUNKS = 32
MAX_COVER_BYTES = 1_200_000
MAX_TRACKS_PER_USER = 500
MAX_BYTES_PER_USER = 10 * 1024 * 1024 * 1024
STREAM_URL_TTL_SEC = 12 * 3600
STAGING_STALE_MS = 30 * 60 * 1000

UPLOAD_ID_RE = re.compile(r"^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
UPLOADED_TRACK_ID_RE = re.compile(r"^up_[0-9a-f]{16}$")
PLAYLIST_KEY_RE = re.compile(r"^(ym|pl):[A-Za-z0-9:_-]{1,80}$")
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")


def _acquire_conn(pool: asyncpg.Pool) -> Any:
    try:
        return pool.acquire(timeout=5.0)
    except TypeError:
        return pool.acquire()


def _media_subdirs() -> tuple[str, str, str]:
    base = os.path.realpath(MEDIA_STORAGE_DIR)
    staging = os.path.join(base, "staging")
    audio = os.path.join(base, "audio")
    covers = os.path.join(base, "covers")
    os.makedirs(staging, exist_ok=True)
    os.makedirs(audio, exist_ok=True)
    os.makedirs(covers, exist_ok=True)
    return staging, audio, covers


def _confined_path(root_dir: str, rel_name: str) -> str:
    root = os.path.realpath(root_dir)
    candidate = os.path.realpath(os.path.join(root, os.path.basename(rel_name)))
    if os.path.commonpath([root, candidate]) != root or candidate == root:
        raise HTTPException(status_code=400, detail="Invalid media path")
    return candidate


def _unlink_quiet(path: str | None) -> None:
    if not path:
        return
    try:
        if os.path.isfile(path):
            os.unlink(path)
    except OSError:
        pass


def _clean_text(value: str | None, limit: int, fallback: str = "") -> str:
    cleaned = sanitize_lyrics_text(value or "").replace("\n", " ").strip()[:limit]
    return cleaned or fallback


def validate_upload_id(upload_id: str) -> str:
    val = (upload_id or "").strip().lower()
    if not UPLOAD_ID_RE.match(val):
        raise HTTPException(status_code=400, detail="Invalid upload_id")
    return val


def validate_uploaded_track_id(track_id: str) -> str:
    val = (track_id or "").strip().lower()
    if not UPLOADED_TRACK_ID_RE.match(val):
        raise HTTPException(status_code=400, detail="Invalid uploaded track_id")
    return val


def validate_playlist_key(playlist_key: str) -> str:
    val = (playlist_key or "").strip()
    if not PLAYLIST_KEY_RE.match(val):
        raise HTTPException(status_code=400, detail="Invalid playlist_key")
    return val


def _assert_playlist_owner(uid: int, playlist_key: str) -> None:
    if playlist_key.startswith("ym:"):
        parts = playlist_key.split(":", 2)
        if len(parts) != 3 or parts[1] != str(uid):
            raise HTTPException(status_code=403, detail="Not playlist owner")


def detect_audio_format(header: bytes) -> tuple[str, str, str]:
    """Return (codec, ext, mime_type) from audio magic bytes."""
    if len(header) >= 4 and header[:4] == b"fLaC":
        return "flac", "flac", "audio/flac"
    if len(header) >= 4 and header[:4] == b"OggS":
        return "ogg", "ogg", "audio/ogg"
    if len(header) >= 12 and header[:4] == b"RIFF" and header[8:12] == b"WAVE":
        return "wav", "wav", "audio/wav"
    if len(header) >= 8 and header[4:8] == b"ftyp":
        return "aac", "m4a", "audio/mp4"
    if len(header) >= 4 and header[:4] == b"\x1a\x45\xdf\xa3":
        return "webm", "webm", "audio/webm"
    return "mp3", "mp3", "audio/mpeg"


def detect_image_format(header: bytes) -> tuple[str, str] | None:
    """Return (ext, mime_type) from image magic bytes, or None if invalid."""
    if len(header) >= 3 and header[:3] == b"\xff\xd8\xff":
        return "jpg", "image/jpeg"
    if len(header) >= 8 and header[:8] == b"\x89PNG\r\n\x1a\n":
        return "png", "image/png"
    if len(header) >= 12 and header[:4] == b"RIFF" and header[8:12] == b"WEBP":
        return "webp", "image/webp"
    return None


def sign_media_stream(track_id: str, exp: int) -> str:
    secret = get_jwt_secret().encode("utf-8")
    msg = f"media:{track_id}:{exp}".encode("utf-8")
    return hmac.new(secret, msg, hashlib.sha256).hexdigest()


def verify_media_stream(track_id: str, exp: int, sig: str) -> bool:
    if not UPLOADED_TRACK_ID_RE.match((track_id or "").strip().lower()):
        return False
    if int(exp) < int(time.time()):
        return False
    expected = sign_media_stream(track_id, int(exp))
    return hmac.compare_digest(expected, (sig or "").strip().lower())


def _cover_url_for_row(row: Any) -> str | None:
    if row["cover_path"]:
        return f"/v1/media/tracks/{row['track_id']}/cover"
    return None


def _row_to_uploaded_track(row: Any) -> UploadedTrackOut:
    return UploadedTrackOut(
        track_id=str(row["track_id"]),
        owner_uid=int(row["owner_uid"]),
        title=str(row["title"]),
        artists=str(row["artists"]),
        album_title=row["album_title"],
        duration_ms=int(row["duration_ms"] or 0),
        codec=str(row["codec"] or "mp3"),
        size_bytes=int(row["size_bytes"] or 0),
        cover_url=_cover_url_for_row(row),
        created_at_ms=int(row["created_at_ms"] or 0),
    )


async def _cleanup_stale_uploads(conn: Any, uid: int, now_ms: int) -> None:
    stale_ms = now_ms - STAGING_STALE_MS
    rows = await conn.fetch(
        "DELETE FROM uploaded_track_uploads WHERE owner_uid = $1 AND updated_at_ms < $2 RETURNING staging_path, cover_staging_path",
        uid,
        stale_ms,
    )
    for row in rows:
        _unlink_quiet(row["staging_path"])
        _unlink_quiet(row["cover_staging_path"])


async def init_media_upload(
    pool: asyncpg.Pool,
    uid: int,
    body: MediaUploadInitRequest,
) -> MediaUploadInitResponse:
    now_ms = int(time.time() * 1000)
    sha256_hex = (body.sha256 or "").strip().lower()
    if not SHA256_RE.match(sha256_hex):
        raise HTTPException(status_code=400, detail="Invalid sha256 digest")
    if body.total_bytes < 16 or body.total_bytes > MAX_MEDIA_TOTAL_BYTES:
        raise HTTPException(status_code=413, detail="Audio exceeds 35 MB limit")
    if body.total_chunks < 1 or body.total_chunks > MAX_MEDIA_CHUNKS:
        raise HTTPException(status_code=400, detail="Invalid total_chunks")

    title = _clean_text(body.title, 200, "Track")
    artists = _clean_text(body.artists, 200, "Unknown Artist")
    album_title = _clean_text(body.album_title, 200) or None
    duration_ms = max(0, min(int(body.duration_ms), 3_600_000))
    staging_dir, _, _ = _media_subdirs()

    async with _acquire_conn(pool) as conn:
        await _cleanup_stale_uploads(conn, uid, now_ms)

        existing = await conn.fetchrow(
            """
            SELECT track_id, owner_uid, title, artists, album_title, duration_ms,
                   codec, size_bytes, audio_path, cover_path, created_at_ms
            FROM uploaded_tracks
            WHERE owner_uid = $1 AND sha256 = $2
            LIMIT 1
            """,
            uid,
            sha256_hex,
        )
        if existing is not None and existing["audio_path"] and os.path.isfile(existing["audio_path"]):
            return MediaUploadInitResponse(
                upload_id="",
                status="already_exists",
                track=_row_to_uploaded_track(existing),
            )

        stats = await conn.fetchrow(
            "SELECT COUNT(*) AS cnt, COALESCE(SUM(size_bytes), 0) AS bytes FROM uploaded_tracks WHERE owner_uid = $1",
            uid,
        )
        cnt = int(stats["cnt"] or 0) if stats else 0
        used_bytes = int(stats["bytes"] or 0) if stats else 0
        if cnt >= MAX_TRACKS_PER_USER or used_bytes + body.total_bytes > MAX_BYTES_PER_USER:
            raise HTTPException(status_code=429, detail="Uploaded media quota exceeded")

        upload_id = str(uuid.uuid4())
        staging_path = _confined_path(staging_dir, f"{upload_id}.bin")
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
                INSERT INTO uploaded_track_uploads (
                    upload_id, owner_uid, sha256, title, artists, album_title,
                    duration_ms, total_chunks, received_chunks, total_bytes,
                    staging_path, cover_staging_path, cover_ext, created_at_ms, updated_at_ms
                )
                VALUES ($1, $2, $3, $4, $5, $6, $7, $8, 0, $9, $10, NULL, NULL, $11, $11)
                """,
                upload_id,
                uid,
                sha256_hex,
                title,
                artists,
                album_title,
                duration_ms,
                body.total_chunks,
                body.total_bytes,
                staging_path,
                now_ms,
            )
        return MediaUploadInitResponse(upload_id=upload_id, status="uploading")


async def write_media_chunk(
    pool: asyncpg.Pool,
    uid: int,
    upload_id: str,
    chunk_index: int,
    data: bytes,
) -> dict[str, Any]:
    uid_clean = validate_upload_id(upload_id)
    if not data or len(data) > MAX_MEDIA_CHUNK_BYTES:
        raise HTTPException(status_code=413, detail="Invalid chunk size")
    if chunk_index < 0 or chunk_index >= MAX_MEDIA_CHUNKS:
        raise HTTPException(status_code=400, detail="Invalid chunk_index")

    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            """
            SELECT upload_id, owner_uid, total_chunks, received_chunks, total_bytes, staging_path
            FROM uploaded_track_uploads
            WHERE upload_id = $1
            """,
            uid_clean,
        )
        if row is None or int(row["owner_uid"]) != uid:
            raise HTTPException(status_code=404, detail="Upload not found")
        if chunk_index >= int(row["total_chunks"]):
            raise HTTPException(status_code=400, detail="chunk_index out of range")
        if chunk_index != int(row["received_chunks"]):
            raise HTTPException(status_code=409, detail="Unexpected chunk order")
        if chunk_index == 0 and not is_valid_audio_header(data):
            raise HTTPException(status_code=415, detail="Unsupported audio format")

        staging_path = str(row["staging_path"])
        current_size = os.path.getsize(staging_path) if os.path.isfile(staging_path) else 0
        if current_size + len(data) > MAX_MEDIA_TOTAL_BYTES:
            raise HTTPException(status_code=413, detail="Upload exceeds 35 MB limit")

        mode = "wb" if chunk_index == 0 else "ab"
        with open(staging_path, mode) as fh:
            fh.write(data)

        next_received = chunk_index + 1
        now_ms = int(time.time() * 1000)
        await conn.execute(
            "UPDATE uploaded_track_uploads SET received_chunks = $2, updated_at_ms = $3 WHERE upload_id = $1",
            uid_clean,
            next_received,
            now_ms,
        )
        return {"upload_id": uid_clean, "received_chunks": next_received}


async def write_media_cover(
    pool: asyncpg.Pool,
    uid: int,
    upload_id: str,
    data: bytes,
) -> dict[str, str]:
    uid_clean = validate_upload_id(upload_id)
    if not data or len(data) > MAX_COVER_BYTES:
        raise HTTPException(status_code=413, detail="Cover exceeds 1.2 MB limit")
    detected = detect_image_format(data)
    if detected is None:
        raise HTTPException(status_code=415, detail="Unsupported cover image format")
    ext, _ = detected
    staging_dir, _, _ = _media_subdirs()

    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT owner_uid, cover_staging_path FROM uploaded_track_uploads WHERE upload_id = $1",
            uid_clean,
        )
        if row is None or int(row["owner_uid"]) != uid:
            raise HTTPException(status_code=404, detail="Upload not found")
        if row["cover_staging_path"]:
            _unlink_quiet(str(row["cover_staging_path"]))
        cover_path = _confined_path(staging_dir, f"{uid_clean}.cover.{ext}")
        with open(cover_path, "wb") as fh:
            fh.write(data)
        await conn.execute(
            "UPDATE uploaded_track_uploads SET cover_staging_path = $2, cover_ext = $3, updated_at_ms = $4 WHERE upload_id = $1",
            uid_clean,
            cover_path,
            ext,
            int(time.time() * 1000),
        )
    return {"status": "ok"}


def _sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        while True:
            buf = fh.read(65536)
            if not buf:
                break
            h.update(buf)
    return h.hexdigest()


async def commit_media_upload(
    pool: asyncpg.Pool,
    uid: int,
    upload_id: str,
) -> UploadedTrackOut:
    uid_clean = validate_upload_id(upload_id)
    _, audio_dir, covers_dir = _media_subdirs()
    now_ms = int(time.time() * 1000)

    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            """
            SELECT upload_id, owner_uid, sha256, title, artists, album_title,
                   duration_ms, total_chunks, received_chunks, total_bytes,
                   staging_path, cover_staging_path, cover_ext
            FROM uploaded_track_uploads
            WHERE upload_id = $1
            """,
            uid_clean,
        )
        if row is None or int(row["owner_uid"]) != uid:
            raise HTTPException(status_code=404, detail="Upload not found")
        if int(row["received_chunks"]) < int(row["total_chunks"]):
            raise HTTPException(status_code=400, detail="Upload is incomplete")

        staging_path = str(row["staging_path"])
        cover_staging_path = row["cover_staging_path"]
        if not os.path.isfile(staging_path):
            raise HTTPException(status_code=400, detail="Uploaded audio file missing")

        actual_size = os.path.getsize(staging_path)
        if actual_size < 16 or actual_size > MAX_MEDIA_TOTAL_BYTES:
            _unlink_quiet(staging_path)
            _unlink_quiet(cover_staging_path)
            await conn.execute("DELETE FROM uploaded_track_uploads WHERE upload_id = $1", uid_clean)
            raise HTTPException(status_code=400, detail="Invalid uploaded audio size")

        with open(staging_path, "rb") as fh:
            header = fh.read(16)
        if not is_valid_audio_header(header):
            _unlink_quiet(staging_path)
            _unlink_quiet(cover_staging_path)
            await conn.execute("DELETE FROM uploaded_track_uploads WHERE upload_id = $1", uid_clean)
            raise HTTPException(status_code=415, detail="Unsupported audio format")
        codec, ext, mime_type = detect_audio_format(header)
        real_sha = _sha256_file(staging_path)

        existing = await conn.fetchrow(
            """
            SELECT track_id, owner_uid, title, artists, album_title, duration_ms,
                   codec, size_bytes, audio_path, cover_path, created_at_ms
            FROM uploaded_tracks
            WHERE owner_uid = $1 AND sha256 = $2
            LIMIT 1
            """,
            uid,
            real_sha,
        )
        if existing is not None and existing["audio_path"] and os.path.isfile(existing["audio_path"]):
            _unlink_quiet(staging_path)
            _unlink_quiet(cover_staging_path)
            await conn.execute("DELETE FROM uploaded_track_uploads WHERE upload_id = $1", uid_clean)
            return _row_to_uploaded_track(existing)

        track_id = f"up_{uuid.uuid4().hex[:16]}"
        final_audio_path = _confined_path(audio_dir, f"{track_id}.{ext}")
        shutil.move(staging_path, final_audio_path)

        final_cover_path: str | None = None
        cover_mime: str | None = None
        if cover_staging_path and os.path.isfile(str(cover_staging_path)):
            cover_ext = str(row["cover_ext"] or "jpg")
            cover_mime = {"jpg": "image/jpeg", "png": "image/png", "webp": "image/webp"}.get(cover_ext, "image/jpeg")
            final_cover_path = _confined_path(covers_dir, f"{track_id}.{cover_ext}")
            shutil.move(str(cover_staging_path), final_cover_path)

        try:
            async with conn.transaction():
                inserted = await conn.fetchrow(
                    """
                    INSERT INTO uploaded_tracks (
                        track_id, owner_uid, sha256, title, artists, album_title,
                        duration_ms, codec, mime_type, size_bytes, audio_path,
                        cover_path, cover_mime, created_at_ms
                    )
                    VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14)
                    RETURNING track_id, owner_uid, title, artists, album_title, duration_ms,
                              codec, size_bytes, cover_path, created_at_ms
                    """,
                    track_id,
                    uid,
                    real_sha,
                    row["title"],
                    row["artists"],
                    row["album_title"],
                    int(row["duration_ms"] or 0),
                    codec,
                    mime_type,
                    actual_size,
                    final_audio_path,
                    final_cover_path,
                    cover_mime,
                    now_ms,
                )
                await conn.execute("DELETE FROM uploaded_track_uploads WHERE upload_id = $1", uid_clean)
        except Exception:
            _unlink_quiet(final_audio_path)
            _unlink_quiet(final_cover_path)
            raise

        return _row_to_uploaded_track(inserted)


async def get_uploaded_tracks_batch(
    pool: asyncpg.Pool,
    track_ids: list[str],
) -> list[UploadedTrackOut]:
    valid_ids: list[str] = []
    seen: set[str] = set()
    for raw in track_ids[:200]:
        val = (raw or "").strip().lower()
        if UPLOADED_TRACK_ID_RE.match(val) and val not in seen:
            seen.add(val)
            valid_ids.append(val)
    if not valid_ids:
        return []
    async with _acquire_conn(pool) as conn:
        rows = await conn.fetch(
            """
            SELECT track_id, owner_uid, title, artists, album_title, duration_ms,
                   codec, size_bytes, cover_path, created_at_ms
            FROM uploaded_tracks
            WHERE track_id = ANY($1::text[])
            """,
            valid_ids,
        )
    by_id = {str(r["track_id"]): _row_to_uploaded_track(r) for r in rows}
    return [by_id[tid] for tid in valid_ids if tid in by_id]


async def get_uploaded_track_stream_info(
    pool: asyncpg.Pool,
    track_id: str,
) -> MediaStreamUrlResponse:
    tid = validate_uploaded_track_id(track_id)
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT track_id, codec, mime_type, size_bytes, audio_path FROM uploaded_tracks WHERE track_id = $1",
            tid,
        )
    if row is None or not row["audio_path"] or not os.path.isfile(str(row["audio_path"])):
        raise HTTPException(status_code=404, detail="Uploaded track not found")
    exp = int(time.time()) + STREAM_URL_TTL_SEC
    sig = sign_media_stream(tid, exp)
    return MediaStreamUrlResponse(
        track_id=tid,
        url=f"/v1/media/tracks/{tid}/audio?exp={exp}&sig={sig}",
        codec=str(row["codec"] or "mp3"),
        mime_type=str(row["mime_type"] or "audio/mpeg"),
        size_bytes=int(row["size_bytes"] or 0),
        expires_at=exp,
    )


async def resolve_audio_file_for_stream(
    pool: asyncpg.Pool,
    track_id: str,
) -> tuple[str, str]:
    tid = validate_uploaded_track_id(track_id)
    _, audio_dir, _ = _media_subdirs()
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT audio_path, mime_type FROM uploaded_tracks WHERE track_id = $1",
            tid,
        )
    if row is None or not row["audio_path"]:
        raise HTTPException(status_code=404, detail="Audio not found")
    path = _confined_path(audio_dir, str(row["audio_path"]))
    if not os.path.isfile(path):
        raise HTTPException(status_code=404, detail="Audio file missing")
    return path, str(row["mime_type"] or "audio/mpeg")


async def resolve_cover_file(
    pool: asyncpg.Pool,
    track_id: str,
) -> tuple[str, str]:
    tid = validate_uploaded_track_id(track_id)
    _, _, covers_dir = _media_subdirs()
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT cover_path, cover_mime FROM uploaded_tracks WHERE track_id = $1",
            tid,
        )
    if row is None or not row["cover_path"]:
        raise HTTPException(status_code=404, detail="Cover not found")
    path = _confined_path(covers_dir, str(row["cover_path"]))
    if not os.path.isfile(path):
        raise HTTPException(status_code=404, detail="Cover file missing")
    return path, str(row["cover_mime"] or "image/jpeg")


async def list_playlist_uploaded_tracks(
    pool: asyncpg.Pool,
    playlist_key: str,
) -> PlaylistUploadedTracksResponse:
    pkey = validate_playlist_key(playlist_key)
    async with _acquire_conn(pool) as conn:
        rows = await conn.fetch(
            """
            SELECT p.position, p.added_at_ms,
                   t.track_id, t.owner_uid, t.title, t.artists, t.album_title,
                   t.duration_ms, t.codec, t.size_bytes, t.cover_path, t.created_at_ms
            FROM playlist_uploaded_tracks p
            JOIN uploaded_tracks t ON t.track_id = p.track_id
            WHERE p.playlist_key = $1
            ORDER BY p.position ASC, p.added_at_ms DESC
            """,
            pkey,
        )
    return PlaylistUploadedTracksResponse(
        playlist_key=pkey,
        items=[
            PlaylistUploadedTrackOut(
                position=int(r["position"] or 0),
                added_at_ms=int(r["added_at_ms"] or 0),
                track=_row_to_uploaded_track(r),
            )
            for r in rows
        ],
    )


async def attach_uploaded_track_to_playlist(
    pool: asyncpg.Pool,
    uid: int,
    playlist_key: str,
    track_id: str,
    position: int = 0,
) -> PlaylistUploadedTracksResponse:
    pkey = validate_playlist_key(playlist_key)
    _assert_playlist_owner(uid, pkey)
    tid = validate_uploaded_track_id(track_id)
    pos = max(0, min(int(position), 5000))
    now_ms = int(time.time() * 1000)
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            exists = await conn.fetchval("SELECT 1 FROM uploaded_tracks WHERE track_id = $1", tid)
            if not exists:
                raise HTTPException(status_code=404, detail="Uploaded track not found")
            if pkey.startswith("pl:"):
                existing_owner = await conn.fetchval(
                    "SELECT owner_uid FROM playlist_uploaded_tracks WHERE playlist_key = $1 LIMIT 1",
                    pkey,
                )
                if existing_owner is not None and int(existing_owner) != uid:
                    raise HTTPException(status_code=403, detail="Not playlist owner")
            await conn.execute(
                """
                UPDATE playlist_uploaded_tracks
                SET position = position + 1
                WHERE playlist_key = $1 AND position >= $2 AND track_id <> $3
                """,
                pkey,
                pos,
                tid,
            )
            await conn.execute(
                """
                INSERT INTO playlist_uploaded_tracks (playlist_key, owner_uid, track_id, position, added_at_ms)
                VALUES ($1, $2, $3, $4, $5)
                ON CONFLICT (playlist_key, track_id) DO UPDATE SET
                    position = EXCLUDED.position,
                    added_at_ms = EXCLUDED.added_at_ms
                """,
                pkey,
                uid,
                tid,
                pos,
                now_ms,
            )
    return await list_playlist_uploaded_tracks(pool, pkey)


async def detach_uploaded_track_from_playlist(
    pool: asyncpg.Pool,
    uid: int,
    playlist_key: str,
    track_id: str,
) -> PlaylistUploadedTracksResponse:
    pkey = validate_playlist_key(playlist_key)
    _assert_playlist_owner(uid, pkey)
    tid = validate_uploaded_track_id(track_id)
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT owner_uid FROM playlist_uploaded_tracks WHERE playlist_key = $1 AND track_id = $2",
            pkey,
            tid,
        )
        if row is not None and int(row["owner_uid"]) != uid:
            raise HTTPException(status_code=403, detail="Not playlist owner")
        await conn.execute(
            "DELETE FROM playlist_uploaded_tracks WHERE playlist_key = $1 AND track_id = $2",
            pkey,
            tid,
        )
    return await list_playlist_uploaded_tracks(pool, pkey)


async def reorder_playlist_uploaded_tracks(
    pool: asyncpg.Pool,
    uid: int,
    playlist_key: str,
    items: list[PlaylistTrackPositionIn],
) -> PlaylistUploadedTracksResponse:
    pkey = validate_playlist_key(playlist_key)
    _assert_playlist_owner(uid, pkey)
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            owner_check = await conn.fetchval(
                "SELECT owner_uid FROM playlist_uploaded_tracks WHERE playlist_key = $1 LIMIT 1",
                pkey,
            )
            if owner_check is not None and int(owner_check) != uid:
                raise HTTPException(status_code=403, detail="Not playlist owner")
            for item in items[:500]:
                tid = validate_uploaded_track_id(item.track_id)
                pos = max(0, min(int(item.position), 5000))
                await conn.execute(
                    "UPDATE playlist_uploaded_tracks SET position = $3 WHERE playlist_key = $1 AND track_id = $2",
                    pkey,
                    tid,
                    pos,
                )
    return await list_playlist_uploaded_tracks(pool, pkey)
