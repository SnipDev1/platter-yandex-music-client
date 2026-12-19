from __future__ import annotations

import json
import os
import re
import statistics
import time
import uuid
from typing import Any

import asyncpg
from fastapi import HTTPException

from app.models import (
    AsrJobStatusResponse,
    CustomLyricsEntryOut,
    CustomLyricsListResponse,
    CustomLyricsPublishRequest,
    SharedLyricLineModel,
    SharedLyricsResponse,
    UserLyricsUpsertRequest,
)

TRACK_ID_RE = re.compile(r"^[A-Za-z0-9:_-]{1,64}$")
JOB_ID_RE = re.compile(r"^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
_CONTROL_AND_BIDI_RE = re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f\u200e\u200f\u202a-\u202e\u2066-\u2069]")
_BRACKET_NOISE_RE = re.compile(r"(\[[^]]*]|\([^)]*\)|♪|♫|♩|♬)")
_MULTI_SPACE_RE = re.compile(r"\s+")

ASR_QUEUE_DIR = os.environ.get("ASR_QUEUE_DIR", "/var/lib/platter-whisper")
MAX_ASR_CHUNK_BYTES = 1_500_000
MAX_ASR_TOTAL_BYTES = 20 * 1024 * 1024
MAX_ASR_CHUNKS = 20
MAX_ACTIVE_ASR_PER_USER = 2
MAX_GLOBAL_ASR_QUEUE = 30
DEFAULT_RTF = 0.06
UPLOAD_STALE_MS = 15 * 60 * 1000


def _acquire_conn(pool: asyncpg.Pool) -> Any:
    try:
        return pool.acquire(timeout=5.0)
    except TypeError:
        return pool.acquire()


def validate_track_id(track_id: str) -> str:
    val = (track_id or "").strip()
    if not TRACK_ID_RE.match(val):
        raise HTTPException(status_code=400, detail="Invalid track_id")
    return val


def validate_job_id(job_id: str) -> str:
    val = (job_id or "").strip().lower()
    if not JOB_ID_RE.match(val):
        raise HTTPException(status_code=400, detail="Invalid job_id")
    return val


def sanitize_lyrics_text(text: str) -> str:
    cleaned = _CONTROL_AND_BIDI_RE.sub("", str(text or ""))
    return cleaned.replace("\r\n", "\n").replace("\r", "\n")


def sanitize_lyrics_lines(lines: list[SharedLyricLineModel]) -> list[SharedLyricLineModel]:
    out: list[SharedLyricLineModel] = []
    prev_ms = 0
    for item in lines[:1500]:
        txt = sanitize_lyrics_text(item.text).replace("\n", " ").strip()[:300]
        if not txt:
            continue
        t_ms = max(prev_ms, min(86_400_000, max(0, int(item.time_ms))))
        prev_ms = t_ms
        out.append(SharedLyricLineModel(time_ms=t_ms, text=txt))
    return out


def is_valid_audio_header(chunk0: bytes) -> bool:
    if len(chunk0) < 4:
        return False
    # MP3 with ID3v2 tag
    if chunk0[:3] == b"ID3":
        return True
    # FLAC
    if chunk0[:4] == b"fLaC":
        return True
    # OGG
    if chunk0[:4] == b"OggS":
        return True
    # WAV (RIFF....WAVE)
    if len(chunk0) >= 12 and chunk0[:4] == b"RIFF" and chunk0[8:12] == b"WAVE":
        return True
    # MP4 / M4A (ftyp at offset 4)
    if len(chunk0) >= 8 and chunk0[4:8] == b"ftyp":
        return True
    # Matroska / WebM
    if chunk0[:4] == b"\x1a\x45\xdf\xa3":
        return True
    # MP3 / ADTS AAC frame sync (11+ set bits)
    if chunk0[0] == 0xFF and (chunk0[1] & 0xE0) == 0xE0:
        return True
    return False


def clean_whisper_segments(raw_segments: list[tuple[int, str]]) -> list[SharedLyricLineModel]:
    result: list[SharedLyricLineModel] = []
    last_norm = ""
    repeat_count = 0
    prev_ms = 0
    ignore_exact = {
        "музыка",
        "music",
        "applause",
        "аплодисменты",
        "субтитры сделал dimatorzok",
        "подписывайтесь на канал",
    }
    for raw_ms, raw_text in raw_segments:
        stripped = sanitize_lyrics_text(raw_text)
        stripped = _BRACKET_NOISE_RE.sub(" ", stripped)
        stripped = _MULTI_SPACE_RE.sub(" ", stripped).strip()[:300]
        if not stripped:
            continue
        norm = stripped.lower()
        if norm in ignore_exact:
            continue
        if norm == last_norm:
            repeat_count += 1
            if repeat_count >= 3:
                continue
        else:
            last_norm = norm
            repeat_count = 1
        t_ms = max(prev_ms, max(0, int(raw_ms)))
        prev_ms = t_ms
        result.append(SharedLyricLineModel(time_ms=t_ms, text=stripped))
    return result


def _parse_lines_json(raw_text: str | None) -> list[SharedLyricLineModel]:
    if not raw_text:
        return []
    try:
        parsed = json.loads(raw_text)
    except (ValueError, TypeError):
        return []
    out: list[SharedLyricLineModel] = []
    if isinstance(parsed, list):
        for item in parsed[:1500]:
            try:
                out.append(SharedLyricLineModel.model_validate(item))
            except Exception:
                continue
    return out


def _display_name_from_row(row: Any) -> str:
    dn = str(row.get("display_name") or "").strip() if hasattr(row, "get") else str(row["display_name"] or "").strip()
    if dn:
        return dn
    login = str(row.get("login") or "").strip() if hasattr(row, "get") else str(row["login"] or "").strip()
    return login or f"User {row['author_uid']}"


def _resolve_audio_path(job_id: str) -> str:
    safe_id = validate_job_id(job_id)
    base = os.path.realpath(ASR_QUEUE_DIR)
    candidate = os.path.realpath(os.path.join(base, f"{safe_id}.bin"))
    if os.path.dirname(candidate) != base:
        raise HTTPException(status_code=400, detail="Invalid audio path")
    return candidate


async def _safe_unlink(path: str | None) -> None:
    if not path:
        return
    try:
        if os.path.exists(path):
            os.unlink(path)
    except OSError:
        pass


async def _estimate_rtf(conn: asyncpg.Connection) -> float:
    rows = await conn.fetch(
        """
        SELECT duration_ms, processing_ms
        FROM lyrics_asr_jobs
        WHERE status = 'completed' AND duration_ms > 1000 AND processing_ms > 100
        ORDER BY updated_at_ms DESC
        LIMIT 20
        """,
    )
    ratios: list[float] = []
    for r in rows:
        dur = float(r["duration_ms"] or 0)
        proc = float(r["processing_ms"] or 0)
        if dur > 0 and proc > 0:
            ratios.append(max(0.02, min(4.0, proc / dur)))
    if not ratios:
        return DEFAULT_RTF
    return max(0.02, min(4.0, float(statistics.median(ratios))))


async def _build_asr_status(
    conn: asyncpg.Connection,
    row: Any,
    *,
    include_lyrics: bool = True,
) -> AsrJobStatusResponse:
    status = str(row["status"])
    job_id = str(row["job_id"])
    dur_ms = int(row["duration_ms"] or 180_000)
    queue_pos = 0
    queue_total = 0
    eta_sec = 0
    if status in ("queued", "processing"):
        rtf = await _estimate_rtf(conn)
        own_est_sec = max(4, int((min(dur_ms, 720_000) / 1000.0) * rtf))
        total_row = await conn.fetchrow(
            "SELECT COUNT(*) AS cnt FROM lyrics_asr_jobs WHERE status IN ('queued', 'processing')",
        )
        queue_total = int(total_row["cnt"] or 0) if total_row else 0
        if status == "processing":
            queue_pos = 1
            pct = max(0, min(99, int(row["progress_pct"] or 0)))
            eta_sec = max(3, int(own_est_sec * (1.0 - pct / 100.0)))
        else:
            ahead_rows = await conn.fetch(
                """
                SELECT status, duration_ms, progress_pct
                FROM lyrics_asr_jobs
                WHERE (status = 'processing')
                   OR (status = 'queued' AND created_at_ms < $1)
                   OR (status = 'queued' AND created_at_ms = $1 AND job_id < $2)
                """,
                int(row["created_at_ms"]),
                job_id,
            )
            queue_pos = len(ahead_rows) + 1
            ahead_sec = 0.0
            for ar in ahead_rows:
                a_dur = min(int(ar["duration_ms"] or 180_000), 720_000) / 1000.0
                a_est = max(5.0, a_dur * rtf)
                if ar["status"] == "processing":
                    a_pct = max(0, min(99, int(ar["progress_pct"] or 0)))
                    ahead_sec += a_est * (1.0 - a_pct / 100.0)
                else:
                    ahead_sec += a_est
            eta_sec = max(5, int(ahead_sec + own_est_sec))

    lines: list[SharedLyricLineModel] = []
    if include_lyrics and status == "completed":
        lines = _parse_lines_json(row["result_lines_text"])

    return AsrJobStatusResponse(
        job_id=job_id,
        track_id=str(row["track_id"]),
        status=status,
        is_private=bool(row["is_private"]),
        received_chunks=int(row["received_chunks"] or 0),
        total_chunks=int(row["total_chunks"] or 0),
        progress_pct=max(0, min(100, int(row["progress_pct"] or 0))),
        queue_position=queue_pos,
        queue_total=queue_total,
        eta_seconds=eta_sec,
        error_message=row["error_message"],
        lines=lines,
        language=row["result_language"],
    )


async def get_effective_track_lyrics(pool: asyncpg.Pool, uid: int, track_id: str) -> SharedLyricsResponse:
    tid = validate_track_id(track_id)
    is_local = tid.startswith("local_")
    async with _acquire_conn(pool) as conn:
        custom_count = 0
        if not is_local:
            cnt = await conn.fetchval(
                "SELECT COUNT(*) FROM custom_lyrics_entries WHERE track_id = $1",
                tid,
            )
            custom_count = int(cnt or 0)

        user_row = await conn.fetchrow(
            """
            SELECT u.mode, u.custom_entry_id, u.is_synced, u.lines_json::text AS lines_text,
                   u.full_text, u.updated_at_ms,
                   c.is_synced AS c_is_synced, c.lines_json::text AS c_lines_text,
                   c.full_text AS c_full_text, c.updated_at_ms AS c_updated_at_ms,
                   c.author_uid AS c_author_uid,
                   usr.display_name, usr.login, usr.handle
            FROM user_track_lyrics u
            LEFT JOIN custom_lyrics_entries c ON c.id = u.custom_entry_id
            LEFT JOIN users usr ON usr.uid = c.author_uid
            WHERE u.uid = $1 AND u.track_id = $2
            """,
            uid,
            tid,
        )
        if user_row is not None:
            mode = str(user_row["mode"] or "personal")
            if mode == "custom_ref" and user_row["custom_entry_id"] is not None and user_row["c_author_uid"] is not None:
                c_synced = bool(user_row["c_is_synced"])
                c_lines = _parse_lines_json(user_row["c_lines_text"])
                author_name = str(user_row["display_name"] or user_row["login"] or "").strip() or f"User {user_row['c_author_uid']}"
                return SharedLyricsResponse(
                    exists=True,
                    track_id=tid,
                    is_synced=c_synced,
                    lines=c_lines,
                    full_text=str(user_row["c_full_text"] or ""),
                    source="custom",
                    origin="custom",
                    custom_entry_id=int(user_row["custom_entry_id"]),
                    author_name=author_name,
                    author_handle=user_row["handle"],
                    custom_count=custom_count,
                    updated_at_ms=int(user_row["c_updated_at_ms"] or user_row["updated_at_ms"]),
                )
            if mode == "personal":
                return SharedLyricsResponse(
                    exists=True,
                    track_id=tid,
                    is_synced=bool(user_row["is_synced"]),
                    lines=_parse_lines_json(user_row["lines_text"]),
                    full_text=str(user_row["full_text"] or ""),
                    source="personal",
                    origin="personal",
                    custom_count=custom_count,
                    updated_at_ms=int(user_row["updated_at_ms"]),
                )

        if is_local:
            return SharedLyricsResponse(exists=False, track_id=tid, custom_count=0)

        shared_row = await conn.fetchrow(
            """
            SELECT track_id, is_synced, lines_json::text AS lines_text, full_text,
                   source, model, language, updated_at_ms
            FROM shared_track_lyrics
            WHERE track_id = $1
            """,
            tid,
        )
        if shared_row is None:
            return SharedLyricsResponse(exists=False, track_id=tid, custom_count=custom_count)
        src = str(shared_row["source"] or "whisper")
        return SharedLyricsResponse(
            exists=True,
            track_id=tid,
            is_synced=bool(shared_row["is_synced"]),
            lines=_parse_lines_json(shared_row["lines_text"]),
            full_text=str(shared_row["full_text"] or ""),
            source=src,
            origin="shared",
            model=shared_row["model"],
            language=shared_row["language"],
            custom_count=custom_count,
            updated_at_ms=int(shared_row["updated_at_ms"]),
        )


async def save_user_track_lyrics(
    pool: asyncpg.Pool,
    uid: int,
    track_id: str,
    req: UserLyricsUpsertRequest,
) -> SharedLyricsResponse:
    tid = validate_track_id(track_id)
    now_ms = int(time.time() * 1000)
    async with _acquire_conn(pool) as conn:
        if req.custom_entry_id is not None:
            entry = await conn.fetchrow(
                """
                SELECT c.id, c.track_id, c.is_synced, c.lines_json::text AS lines_text,
                       c.full_text, c.updated_at_ms, c.author_uid,
                       usr.display_name, usr.login, usr.handle
                FROM custom_lyrics_entries c
                LEFT JOIN users usr ON usr.uid = c.author_uid
                WHERE c.id = $1 AND c.track_id = $2
                """,
                req.custom_entry_id,
                tid,
            )
            if entry is None:
                raise HTTPException(status_code=404, detail="Custom lyrics entry not found for track")
            await conn.execute(
                """
                INSERT INTO user_track_lyrics (uid, track_id, mode, custom_entry_id, is_synced, lines_json, full_text, updated_at_ms)
                VALUES ($1, $2, 'custom_ref', $3, FALSE, '[]'::jsonb, '', $4)
                ON CONFLICT (uid, track_id) DO UPDATE SET
                    mode = 'custom_ref',
                    custom_entry_id = EXCLUDED.custom_entry_id,
                    is_synced = FALSE,
                    lines_json = '[]'::jsonb,
                    full_text = '',
                    updated_at_ms = EXCLUDED.updated_at_ms
                """,
                uid,
                tid,
                int(entry["id"]),
                now_ms,
            )
            author_name = str(entry["display_name"] or entry["login"] or "").strip() or f"User {entry['author_uid']}"
            return SharedLyricsResponse(
                exists=True,
                track_id=tid,
                is_synced=bool(entry["is_synced"]),
                lines=_parse_lines_json(entry["lines_text"]),
                full_text=str(entry["full_text"] or ""),
                source="custom",
                origin="custom",
                custom_entry_id=int(entry["id"]),
                author_name=author_name,
                author_handle=entry["handle"],
                updated_at_ms=now_ms,
            )

        clean_lines = sanitize_lyrics_lines(req.lines) if req.is_synced else []
        clean_text = "" if req.is_synced else sanitize_lyrics_text(req.full_text).strip()[:32_000]
        if req.is_synced and not clean_lines:
            raise HTTPException(status_code=422, detail="Synced lyrics must contain at least one line")
        if not req.is_synced and not clean_text:
            raise HTTPException(status_code=422, detail="Plain lyrics cannot be empty")
        lines_json = json.dumps([l.model_dump() for l in clean_lines], ensure_ascii=False)
        await conn.execute(
            """
            INSERT INTO user_track_lyrics (uid, track_id, mode, custom_entry_id, is_synced, lines_json, full_text, updated_at_ms)
            VALUES ($1, $2, 'personal', NULL, $3, $4::jsonb, $5, $6)
            ON CONFLICT (uid, track_id) DO UPDATE SET
                mode = 'personal',
                custom_entry_id = NULL,
                is_synced = EXCLUDED.is_synced,
                lines_json = EXCLUDED.lines_json,
                full_text = EXCLUDED.full_text,
                updated_at_ms = EXCLUDED.updated_at_ms
            """,
            uid,
            tid,
            bool(req.is_synced),
            lines_json,
            clean_text,
            now_ms,
        )
        return SharedLyricsResponse(
            exists=True,
            track_id=tid,
            is_synced=bool(req.is_synced),
            lines=clean_lines,
            full_text=clean_text,
            source="personal",
            origin="personal",
            updated_at_ms=now_ms,
        )


async def delete_user_track_lyrics(pool: asyncpg.Pool, uid: int, track_id: str) -> None:
    tid = validate_track_id(track_id)
    async with _acquire_conn(pool) as conn:
        await conn.execute(
            "DELETE FROM user_track_lyrics WHERE uid = $1 AND track_id = $2",
            uid,
            tid,
        )


async def list_custom_lyrics(pool: asyncpg.Pool, uid: int, track_id: str) -> CustomLyricsListResponse:
    tid = validate_track_id(track_id)
    if tid.startswith("local_"):
        return CustomLyricsListResponse(track_id=tid, entries=[], selected_entry_id=None)
    async with _acquire_conn(pool) as conn:
        selected_id = await conn.fetchval(
            """
            SELECT custom_entry_id FROM user_track_lyrics
            WHERE uid = $1 AND track_id = $2 AND mode = 'custom_ref'
            """,
            uid,
            tid,
        )
        rows = await conn.fetch(
            """
            SELECT c.id, c.track_id, c.author_uid, c.is_synced, c.lines_json::text AS lines_text,
                   c.full_text, c.note, c.upvotes, c.downvotes, c.score,
                   c.created_at_ms, c.updated_at_ms,
                   usr.display_name, usr.login, usr.handle, usr.avatar_url,
                   v.vote AS my_vote
            FROM custom_lyrics_entries c
            LEFT JOIN users usr ON usr.uid = c.author_uid
            LEFT JOIN custom_lyrics_votes v ON v.entry_id = c.id AND v.uid = $2
            WHERE c.track_id = $1
            ORDER BY c.score DESC, c.upvotes DESC, c.updated_at_ms DESC
            LIMIT 50
            """,
            tid,
            uid,
        )
    entries = [
        CustomLyricsEntryOut(
            id=int(r["id"]),
            track_id=str(r["track_id"]),
            author_uid=int(r["author_uid"]),
            author_name=_display_name_from_row(r),
            author_handle=r["handle"],
            author_avatar_url=r["avatar_url"],
            is_synced=bool(r["is_synced"]),
            lines=_parse_lines_json(r["lines_text"]),
            full_text=str(r["full_text"] or ""),
            note=str(r["note"] or ""),
            upvotes=int(r["upvotes"] or 0),
            downvotes=int(r["downvotes"] or 0),
            score=int(r["score"] or 0),
            my_vote=int(r["my_vote"] or 0),
            is_mine=(int(r["author_uid"]) == uid),
            is_selected=(selected_id is not None and int(r["id"]) == int(selected_id)),
            created_at_ms=int(r["created_at_ms"]),
            updated_at_ms=int(r["updated_at_ms"]),
        )
        for r in rows
    ]
    return CustomLyricsListResponse(
        track_id=tid,
        entries=entries,
        selected_entry_id=int(selected_id) if selected_id is not None else None,
    )


async def publish_custom_lyrics(
    pool: asyncpg.Pool,
    uid: int,
    track_id: str,
    req: CustomLyricsPublishRequest,
) -> CustomLyricsEntryOut:
    tid = validate_track_id(track_id)
    if tid.startswith("local_"):
        raise HTTPException(status_code=400, detail="Local tracks cannot be published to Custom Lyrics")
    clean_lines = sanitize_lyrics_lines(req.lines) if req.is_synced else []
    clean_text = "" if req.is_synced else sanitize_lyrics_text(req.full_text).strip()[:32_000]
    clean_note = sanitize_lyrics_text(req.note).replace("\n", " ").strip()[:160]
    if req.is_synced and not clean_lines:
        raise HTTPException(status_code=422, detail="Synced lyrics must contain at least one line")
    if not req.is_synced and not clean_text:
        raise HTTPException(status_code=422, detail="Plain lyrics cannot be empty")
    now_ms = int(time.time() * 1000)
    lines_json = json.dumps([l.model_dump() for l in clean_lines], ensure_ascii=False)
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            """
            INSERT INTO custom_lyrics_entries (
                track_id, author_uid, is_synced, lines_json, full_text, note,
                upvotes, downvotes, score, created_at_ms, updated_at_ms
            )
            VALUES ($1, $2, $3, $4::jsonb, $5, $6, 0, 0, 0, $7, $7)
            ON CONFLICT (track_id, author_uid) DO UPDATE SET
                is_synced = EXCLUDED.is_synced,
                lines_json = EXCLUDED.lines_json,
                full_text = EXCLUDED.full_text,
                note = EXCLUDED.note,
                updated_at_ms = EXCLUDED.updated_at_ms
            RETURNING id, track_id, author_uid, is_synced, lines_json::text AS lines_text,
                      full_text, note, upvotes, downvotes, score, created_at_ms, updated_at_ms
            """,
            tid,
            uid,
            bool(req.is_synced),
            lines_json,
            clean_text,
            clean_note,
            now_ms,
        )
        usr = await conn.fetchrow(
            "SELECT display_name, login, handle, avatar_url FROM users WHERE uid = $1",
            uid,
        )
    author_name = (
        str((usr["display_name"] or usr["login"]) if usr else "").strip()
        or f"User {uid}"
    )
    return CustomLyricsEntryOut(
        id=int(row["id"]),
        track_id=tid,
        author_uid=uid,
        author_name=author_name,
        author_handle=usr["handle"] if usr else None,
        author_avatar_url=usr["avatar_url"] if usr else None,
        is_synced=bool(row["is_synced"]),
        lines=_parse_lines_json(row["lines_text"]),
        full_text=str(row["full_text"] or ""),
        note=str(row["note"] or ""),
        upvotes=int(row["upvotes"] or 0),
        downvotes=int(row["downvotes"] or 0),
        score=int(row["score"] or 0),
        my_vote=0,
        is_mine=True,
        is_selected=False,
        created_at_ms=int(row["created_at_ms"]),
        updated_at_ms=int(row["updated_at_ms"]),
    )


async def delete_custom_lyrics(pool: asyncpg.Pool, uid: int, track_id: str, entry_id: int) -> None:
    tid = validate_track_id(track_id)
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT id, author_uid FROM custom_lyrics_entries WHERE id = $1 AND track_id = $2",
            entry_id,
            tid,
        )
        if row is None:
            raise HTTPException(status_code=404, detail="Custom lyrics entry not found")
        if int(row["author_uid"]) != uid:
            raise HTTPException(status_code=403, detail="Only the author can delete this entry")
        await conn.execute("DELETE FROM custom_lyrics_entries WHERE id = $1", entry_id)


async def vote_custom_lyrics(pool: asyncpg.Pool, uid: int, entry_id: int, vote: int) -> dict[str, int]:
    if vote not in (-1, 0, 1):
        raise HTTPException(status_code=422, detail="Vote must be -1, 0, or 1")
    now_ms = int(time.time() * 1000)
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            entry = await conn.fetchrow(
                "SELECT id, author_uid FROM custom_lyrics_entries WHERE id = $1 FOR UPDATE",
                entry_id,
            )
            if entry is None:
                raise HTTPException(status_code=404, detail="Custom lyrics entry not found")
            if int(entry["author_uid"]) == uid:
                raise HTTPException(status_code=400, detail="Cannot vote on your own lyrics")
            if vote == 0:
                await conn.execute(
                    "DELETE FROM custom_lyrics_votes WHERE entry_id = $1 AND uid = $2",
                    entry_id,
                    uid,
                )
            else:
                await conn.execute(
                    """
                    INSERT INTO custom_lyrics_votes (entry_id, uid, vote, updated_at_ms)
                    VALUES ($1, $2, $3, $4)
                    ON CONFLICT (entry_id, uid) DO UPDATE SET
                        vote = EXCLUDED.vote,
                        updated_at_ms = EXCLUDED.updated_at_ms
                    """,
                    entry_id,
                    uid,
                    vote,
                    now_ms,
                )
            counts = await conn.fetchrow(
                """
                SELECT
                    COUNT(*) FILTER (WHERE vote = 1) AS up_cnt,
                    COUNT(*) FILTER (WHERE vote = -1) AS down_cnt
                FROM custom_lyrics_votes
                WHERE entry_id = $1
                """,
                entry_id,
            )
            up_cnt = int(counts["up_cnt"] or 0)
            down_cnt = int(counts["down_cnt"] or 0)
            score = up_cnt - down_cnt
            await conn.execute(
                """
                UPDATE custom_lyrics_entries
                SET upvotes = $2, downvotes = $3, score = $4
                WHERE id = $1
                """,
                entry_id,
                up_cnt,
                down_cnt,
                score,
            )
    return {"entry_id": entry_id, "upvotes": up_cnt, "downvotes": down_cnt, "score": score, "my_vote": vote}


async def init_asr_job(
    pool: asyncpg.Pool,
    uid: int,
    track_id: str,
    duration_ms: int,
    total_chunks: int,
    total_bytes: int,
) -> AsrJobStatusResponse:
    tid = validate_track_id(track_id)
    is_private = tid.startswith("local_")
    if total_chunks < 1 or total_chunks > MAX_ASR_CHUNKS:
        raise HTTPException(status_code=422, detail=f"total_chunks must be between 1 and {MAX_ASR_CHUNKS}")
    if total_bytes < 16 or total_bytes > MAX_ASR_TOTAL_BYTES:
        raise HTTPException(status_code=413, detail="Audio exceeds 20 MB limit")
    safe_dur = max(1_000, min(int(duration_ms), 30 * 60 * 1000))
    now_ms = int(time.time() * 1000)
    stale_before = now_ms - UPLOAD_STALE_MS

    async with _acquire_conn(pool) as conn:
        # Clean up stale uploading jobs belonging to anyone
        stale_rows = await conn.fetch(
            "DELETE FROM lyrics_asr_jobs WHERE status = 'uploading' AND updated_at_ms < $1 RETURNING audio_path",
            stale_before,
        )
        for sr in stale_rows:
            await _safe_unlink(sr["audio_path"])

        if not is_private:
            cached = await conn.fetchrow(
                """
                SELECT track_id, is_synced, lines_json::text AS lines_text, language
                FROM shared_track_lyrics
                WHERE track_id = $1 AND source IN ('whisper', 'lrclib', 'yandex', 'fckcensor')
                """,
                tid,
            )
            if cached is not None:
                return AsrJobStatusResponse(
                    job_id="",
                    track_id=tid,
                    status="already_cached",
                    is_private=False,
                    progress_pct=100,
                    lines=_parse_lines_json(cached["lines_text"]),
                    language=cached["language"],
                )
            existing = await conn.fetchrow(
                """
                SELECT job_id, track_id, owner_uid, is_private, status, audio_path,
                       duration_ms, total_chunks, received_chunks, total_bytes, progress_pct,
                       error_message, result_lines_json::text AS result_lines_text,
                       result_language, created_at_ms, updated_at_ms
                FROM lyrics_asr_jobs
                WHERE track_id = $1 AND is_private = FALSE AND status IN ('queued', 'processing')
                ORDER BY created_at_ms ASC
                LIMIT 1
                """,
                tid,
            )
            if existing is not None:
                return await _build_asr_status(conn, existing, include_lyrics=False)

        user_active = int(
            await conn.fetchval(
                "SELECT COUNT(*) FROM lyrics_asr_jobs WHERE owner_uid = $1 AND status IN ('uploading', 'queued', 'processing')",
                uid,
            )
            or 0
        )
        if user_active >= MAX_ACTIVE_ASR_PER_USER:
            raise HTTPException(status_code=429, detail="You already have active recognition jobs")

        global_active = int(
            await conn.fetchval(
                "SELECT COUNT(*) FROM lyrics_asr_jobs WHERE status IN ('queued', 'processing')",
            )
            or 0
        )
        if global_active >= MAX_GLOBAL_ASR_QUEUE:
            raise HTTPException(status_code=429, detail="Recognition queue is currently full")

        job_id = str(uuid.uuid4())
        audio_path = _resolve_audio_path(job_id)
        os.makedirs(ASR_QUEUE_DIR, exist_ok=True)
        row = await conn.fetchrow(
            """
            INSERT INTO lyrics_asr_jobs (
                job_id, track_id, owner_uid, is_private, status, audio_path,
                duration_ms, total_chunks, received_chunks, total_bytes, progress_pct,
                created_at_ms, updated_at_ms
            )
            VALUES ($1, $2, $3, $4, 'uploading', $5, $6, $7, 0, $8, 0, $9, $9)
            RETURNING job_id, track_id, owner_uid, is_private, status, audio_path,
                      duration_ms, total_chunks, received_chunks, total_bytes, progress_pct,
                      error_message, result_lines_json::text AS result_lines_text,
                      result_language, created_at_ms, updated_at_ms
            """,
            job_id,
            tid,
            uid,
            is_private,
            audio_path,
            safe_dur,
            total_chunks,
            total_bytes,
            now_ms,
        )
        return await _build_asr_status(conn, row, include_lyrics=False)


async def write_asr_chunk(
    pool: asyncpg.Pool,
    uid: int,
    job_id: str,
    chunk_index: int,
    data: bytes,
) -> dict[str, Any]:
    jid = validate_job_id(job_id)
    if len(data) == 0 or len(data) > MAX_ASR_CHUNK_BYTES:
        raise HTTPException(status_code=413, detail="Invalid chunk size")
    now_ms = int(time.time() * 1000)
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            row = await conn.fetchrow(
                """
                SELECT job_id, owner_uid, status, audio_path, received_chunks, total_chunks, total_bytes
                FROM lyrics_asr_jobs
                WHERE job_id = $1
                FOR UPDATE
                """,
                jid,
            )
            if row is None or int(row["owner_uid"]) != uid:
                raise HTTPException(status_code=404, detail="Job not found")
            if str(row["status"]) != "uploading":
                raise HTTPException(status_code=409, detail="Job is no longer accepting chunks")
            expected_idx = int(row["received_chunks"] or 0)
            total_chunks = int(row["total_chunks"] or 0)
            if chunk_index != expected_idx or chunk_index < 0 or chunk_index >= total_chunks:
                raise HTTPException(status_code=409, detail=f"Expected chunk index {expected_idx}")
            if chunk_index == 0 and not is_valid_audio_header(data):
                raise HTTPException(status_code=415, detail="Unsupported or invalid audio file header")
            audio_path = _resolve_audio_path(jid)
            cur_size = os.path.getsize(audio_path) if os.path.exists(audio_path) else 0
            if cur_size + len(data) > MAX_ASR_TOTAL_BYTES:
                raise HTTPException(status_code=413, detail="Audio exceeds 20 MB limit")
            os.makedirs(os.path.dirname(audio_path), exist_ok=True)
            mode = "wb" if chunk_index == 0 else "ab"
            with open(audio_path, mode) as f:
                f.write(data)
            next_received = expected_idx + 1
            await conn.execute(
                "UPDATE lyrics_asr_jobs SET received_chunks = $2, updated_at_ms = $3 WHERE job_id = $1",
                jid,
                next_received,
                now_ms,
            )
    return {"job_id": jid, "received_chunks": next_received, "total_chunks": total_chunks}


async def commit_asr_job(pool: asyncpg.Pool, uid: int, job_id: str) -> AsrJobStatusResponse:
    jid = validate_job_id(job_id)
    now_ms = int(time.time() * 1000)
    async with _acquire_conn(pool) as conn:
        async with conn.transaction():
            row = await conn.fetchrow(
                """
                SELECT job_id, owner_uid, status, audio_path, received_chunks, total_chunks
                FROM lyrics_asr_jobs
                WHERE job_id = $1
                FOR UPDATE
                """,
                jid,
            )
            if row is None or int(row["owner_uid"]) != uid:
                raise HTTPException(status_code=404, detail="Job not found")
            if str(row["status"]) != "uploading":
                full = await conn.fetchrow(
                    """
                    SELECT job_id, track_id, owner_uid, is_private, status, audio_path,
                           duration_ms, total_chunks, received_chunks, total_bytes, progress_pct,
                           error_message, result_lines_json::text AS result_lines_text,
                           result_language, created_at_ms, updated_at_ms
                    FROM lyrics_asr_jobs
                    WHERE job_id = $1
                    """,
                    jid,
                )
                return await _build_asr_status(conn, full)
            if int(row["received_chunks"] or 0) != int(row["total_chunks"] or 0):
                raise HTTPException(status_code=409, detail="Not all audio chunks have been uploaded")
            audio_path = _resolve_audio_path(jid)
            if not os.path.isfile(audio_path) or os.path.getsize(audio_path) < 16:
                raise HTTPException(status_code=422, detail="Uploaded audio file is missing or empty")
            updated = await conn.fetchrow(
                """
                UPDATE lyrics_asr_jobs
                SET status = 'queued', progress_pct = 0, updated_at_ms = $2
                WHERE job_id = $1
                RETURNING job_id, track_id, owner_uid, is_private, status, audio_path,
                          duration_ms, total_chunks, received_chunks, total_bytes, progress_pct,
                          error_message, result_lines_json::text AS result_lines_text,
                          result_language, created_at_ms, updated_at_ms
                """,
                jid,
                now_ms,
            )
            return await _build_asr_status(conn, updated, include_lyrics=False)


async def get_asr_job_status(pool: asyncpg.Pool, uid: int, job_id: str) -> AsrJobStatusResponse:
    jid = validate_job_id(job_id)
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            """
            SELECT job_id, track_id, owner_uid, is_private, status, audio_path,
                   duration_ms, total_chunks, received_chunks, total_bytes, progress_pct,
                   error_message, result_lines_json::text AS result_lines_text,
                   result_language, created_at_ms, updated_at_ms
            FROM lyrics_asr_jobs
            WHERE job_id = $1
            """,
            jid,
        )
        if row is None:
            raise HTTPException(status_code=404, detail="Job not found")
        if bool(row["is_private"]) and int(row["owner_uid"]) != uid:
            raise HTTPException(status_code=404, detail="Job not found")
        return await _build_asr_status(conn, row, include_lyrics=True)


async def cancel_asr_job(pool: asyncpg.Pool, uid: int, job_id: str) -> dict[str, str]:
    jid = validate_job_id(job_id)
    now_ms = int(time.time() * 1000)
    audio_path: str | None = None
    async with _acquire_conn(pool) as conn:
        row = await conn.fetchrow(
            "SELECT job_id, owner_uid, status, audio_path FROM lyrics_asr_jobs WHERE job_id = $1",
            jid,
        )
        if row is None or int(row["owner_uid"]) != uid:
            raise HTTPException(status_code=404, detail="Job not found")
        if str(row["status"]) in ("uploading", "queued"):
            audio_path = row["audio_path"]
            await conn.execute(
                "UPDATE lyrics_asr_jobs SET status = 'cancelled', audio_path = NULL, updated_at_ms = $2 WHERE job_id = $1",
                jid,
                now_ms,
            )
    await _safe_unlink(audio_path)
    return {"status": "cancelled"}
