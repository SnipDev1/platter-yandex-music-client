from __future__ import annotations

import asyncio
import json
import logging
import os
import re
import time
from typing import Any

import asyncpg
import httpx

from app.lyrics_service import ASR_QUEUE_DIR, clean_whisper_segments, validate_job_id

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s [whisper-worker] %(message)s")
log = logging.getLogger("whisper-worker")

GROQ_API_URL = os.environ.get("GROQ_API_URL", "https://api.groq.com/openai/v1/audio/transcriptions").strip()
GROQ_WHISPER_MODEL = os.environ.get("GROQ_WHISPER_MODEL", "whisper-large-v3-turbo").strip() or "whisper-large-v3-turbo"
TMP_DIR = os.environ.get("WHISPER_TMP_DIR", "/tmp")
FFMPEG_TIMEOUT_SEC = 60.0
GROQ_TIMEOUT_SEC = 120.0
MAX_AUDIO_SECONDS = 720
MAX_MP3_BYTES = 24 * 1024 * 1024
POLL_INTERVAL_SEC = 2.0


def load_groq_api_keys(single_key: str | None = None, multi_keys: str | None = None) -> list[str]:
    """Load Groq API keys from GROQ_API_KEY and GROQ_API_KEYS, deduplicated in order."""
    single = os.environ.get("GROQ_API_KEY", "") if single_key is None else single_key
    multi = os.environ.get("GROQ_API_KEYS", "") if multi_keys is None else multi_keys
    seen: set[str] = set()
    keys: list[str] = []
    for source in (single, multi):
        for raw in re.split(r"[\s,;]+", source):
            val = raw.strip()
            if val and val not in seen:
                seen.add(val)
                keys.append(val)
    return keys


class _GroqKeyPool:
    def __init__(self, keys: list[str]) -> None:
        self.keys = list(keys)
        self.cooldown_until = [0.0] * len(self.keys)
        self.active_idx = 0

    def next_candidates(self, now: float) -> list[int]:
        n = len(self.keys)
        if n == 0:
            return []
        ordered = [(self.active_idx + offset) % n for offset in range(n)]
        return [idx for idx in ordered if self.cooldown_until[idx] <= now]

    def mark_success(self, idx: int) -> None:
        self.active_idx = idx
        self.cooldown_until[idx] = 0.0

    def mark_rate_limited(self, idx: int, now: float, retry_after_raw: str) -> float:
        try:
            delay = max(5.0, min(86400.0, float(retry_after_raw)))
        except ValueError:
            delay = 60.0
        self.cooldown_until[idx] = now + delay
        self.active_idx = (idx + 1) % len(self.keys)
        return delay

    def mark_auth_failed(self, idx: int, now: float) -> None:
        self.cooldown_until[idx] = now + 3600.0
        self.active_idx = (idx + 1) % len(self.keys)

    def min_wait_seconds(self, now: float) -> float:
        if not self.cooldown_until:
            return 0.0
        return max(0.0, min(self.cooldown_until) - now)


_KEY_POOL = _GroqKeyPool(load_groq_api_keys())


def _unlink_quiet(path: str | None) -> None:
    if not path:
        return
    try:
        if os.path.exists(path):
            os.unlink(path)
    except OSError:
        pass


def parse_groq_transcription_response(data: dict[str, Any]) -> tuple[list[dict[str, object]], str | None]:
    """Parse Groq verbose_json response into cleaned timestamped lyric lines and language."""
    lang = str(data.get("language") or "").strip()[:32] or None
    raw_segments: list[tuple[int, str]] = []
    for seg in data.get("segments") or []:
        if not isinstance(seg, dict):
            continue
        try:
            start_ms = max(0, int(round(float(seg.get("start") or 0.0) * 1000.0)))
        except (TypeError, ValueError):
            start_ms = 0
        text = str(seg.get("text") or "")
        raw_segments.append((start_ms, text))
    if not raw_segments:
        top_text = str(data.get("text") or "").strip()
        if top_text:
            raw_segments.append((0, top_text))
    cleaned = clean_whisper_segments(raw_segments)
    return [line.model_dump() for line in cleaned], lang


async def _startup_sweep(pool: asyncpg.Pool) -> None:
    now_ms = int(time.time() * 1000)
    stale_ms = now_ms - 15 * 60 * 1000
    async with pool.acquire() as conn:
        await conn.execute(
            """
            UPDATE lyrics_asr_jobs
            SET status = CASE WHEN audio_path IS NOT NULL THEN 'queued' ELSE 'failed' END,
                error_message = CASE WHEN audio_path IS NOT NULL THEN NULL ELSE 'Worker restarted' END,
                updated_at_ms = $1
            WHERE status = 'processing'
            """,
            now_ms,
        )
        expired = await conn.fetch(
            "DELETE FROM lyrics_asr_jobs WHERE status = 'uploading' AND updated_at_ms < $1 RETURNING audio_path",
            stale_ms,
        )
        for r in expired:
            _unlink_quiet(r["audio_path"])
        active_files = {
            os.path.basename(r["audio_path"])
            for r in await conn.fetch(
                "SELECT audio_path FROM lyrics_asr_jobs WHERE audio_path IS NOT NULL AND status IN ('uploading', 'queued', 'processing')",
            )
            if r["audio_path"]
        }
    if os.path.isdir(ASR_QUEUE_DIR):
        for entry in os.listdir(ASR_QUEUE_DIR):
            if entry not in active_files:
                _unlink_quiet(os.path.join(ASR_QUEUE_DIR, entry))


async def _claim_next_job(pool: asyncpg.Pool) -> asyncpg.Record | None:
    now_ms = int(time.time() * 1000)
    async with pool.acquire() as conn:
        async with conn.transaction():
            row = await conn.fetchrow(
                """
                SELECT job_id, track_id, owner_uid, is_private, audio_path, duration_ms
                FROM lyrics_asr_jobs
                WHERE status = 'queued'
                ORDER BY created_at_ms ASC, job_id ASC
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """,
            )
            if row is None:
                return None
            await conn.execute(
                "UPDATE lyrics_asr_jobs SET status = 'processing', progress_pct = 10, updated_at_ms = $2 WHERE job_id = $1",
                row["job_id"],
                now_ms,
            )
            return row


async def _update_progress(pool: asyncpg.Pool, job_id: str, pct: int) -> None:
    now_ms = int(time.time() * 1000)
    async with pool.acquire() as conn:
        await conn.execute(
            "UPDATE lyrics_asr_jobs SET progress_pct = $2, updated_at_ms = $3 WHERE job_id = $1 AND status = 'processing'",
            job_id,
            max(0, min(99, int(pct))),
            now_ms,
        )


async def _fail_job(pool: asyncpg.Pool, job_id: str, message: str) -> None:
    now_ms = int(time.time() * 1000)
    async with pool.acquire() as conn:
        await conn.execute(
            """
            UPDATE lyrics_asr_jobs
            SET status = 'failed', audio_path = NULL, error_message = $2, updated_at_ms = $3
            WHERE job_id = $1
            """,
            job_id,
            message[:240],
            now_ms,
        )


async def _complete_job(
    pool: asyncpg.Pool,
    job: asyncpg.Record,
    lines_dicts: list[dict[str, object]],
    language: str | None,
    processing_ms: int,
) -> None:
    now_ms = int(time.time() * 1000)
    job_id = str(job["job_id"])
    track_id = str(job["track_id"])
    owner_uid = int(job["owner_uid"])
    is_private = bool(job["is_private"])
    lines_json = json.dumps(lines_dicts, ensure_ascii=False)
    model_tag = f"groq:{GROQ_WHISPER_MODEL}"[:64]
    async with pool.acquire() as conn:
        async with conn.transaction():
            await conn.execute(
                """
                UPDATE lyrics_asr_jobs
                SET status = 'completed', audio_path = NULL, progress_pct = 100,
                    processing_ms = $2, result_lines_json = $3::jsonb,
                    result_language = $4, error_message = NULL, updated_at_ms = $5
                WHERE job_id = $1
                """,
                job_id,
                max(0, int(processing_ms)),
                lines_json,
                language,
                now_ms,
            )
            if not is_private and lines_dicts:
                await conn.execute(
                    """
                    INSERT INTO shared_track_lyrics (
                        track_id, is_synced, lines_json, full_text,
                        source, model, language, contributor_uid, updated_at_ms
                    )
                    VALUES ($1, TRUE, $2::jsonb, '', 'whisper', $3, $4, $5, $6)
                    ON CONFLICT (track_id) DO UPDATE SET
                        is_synced = EXCLUDED.is_synced,
                        lines_json = EXCLUDED.lines_json,
                        full_text = EXCLUDED.full_text,
                        source = EXCLUDED.source,
                        model = EXCLUDED.model,
                        language = EXCLUDED.language,
                        contributor_uid = EXCLUDED.contributor_uid,
                        updated_at_ms = EXCLUDED.updated_at_ms
                    WHERE shared_track_lyrics.source NOT IN ('yandex', 'fckcensor', 'lrclib')
                    """,
                    track_id,
                    lines_json,
                    model_tag,
                    language,
                    owner_uid,
                    now_ms,
                )


async def _run_process(args: list[str], timeout_sec: float) -> tuple[int, str]:
    proc = await asyncio.create_subprocess_exec(
        *args,
        stdout=asyncio.subprocess.PIPE,
        stderr=asyncio.subprocess.PIPE,
    )
    try:
        _, stderr_bytes = await asyncio.wait_for(proc.communicate(), timeout=timeout_sec)
        return proc.returncode or 0, stderr_bytes.decode("utf-8", errors="replace")[-500:]
    except asyncio.TimeoutError:
        proc.kill()
        await proc.wait()
        raise TimeoutError(f"Process timed out after {timeout_sec}s")


def _post_groq_sync(mp3_path: str, api_key: str) -> tuple[int, dict[str, Any] | None, str]:
    headers = {
        "Authorization": f"Bearer {api_key}",
        "User-Agent": "PlatterWorker/1.0",
    }
    data_fields = {
        "model": GROQ_WHISPER_MODEL,
        "response_format": "verbose_json",
        "timestamp_granularities[]": "segment",
        "temperature": "0",
    }
    with open(mp3_path, "rb") as audio_file:
        audio_bytes = audio_file.read()
    with httpx.Client(timeout=GROQ_TIMEOUT_SEC) as client:
        resp = client.post(
            GROQ_API_URL,
            headers=headers,
            data=data_fields,
            files={"file": ("audio.mp3", audio_bytes, "audio/mpeg")},
        )
    if resp.status_code == 200:
        return 200, resp.json(), ""
    return resp.status_code, None, resp.headers.get("Retry-After", "").strip()


async def _call_groq_transcribe(
    http_client: httpx.AsyncClient | None,
    mp3_path: str,
    key_pool: _GroqKeyPool | None = None,
) -> dict[str, Any]:
    pool = key_pool if key_pool is not None else _KEY_POOL
    if not pool.keys:
        raise RuntimeError("GROQ_API_KEY / GROQ_API_KEYS is not configured")
    waited = False
    last_status: int | None = None
    for _ in range(2):
        now = time.monotonic()
        candidates = pool.next_candidates(now)
        if not candidates:
            wait_sec = pool.min_wait_seconds(now)
            if not waited and wait_sec <= 60.0:
                waited = True
                log.warning("All %d Groq keys on cooldown; waiting %.1fs", len(pool.keys), wait_sec)
                await asyncio.sleep(max(1.0, wait_sec))
                candidates = pool.next_candidates(time.monotonic())
                if not candidates:
                    candidates = [min(range(len(pool.keys)), key=lambda i: pool.cooldown_until[i])]
            else:
                if last_status in (401, 403):
                    raise RuntimeError(f"Groq auth error ({last_status})")
                raise RuntimeError("Groq transcription rate limited (all keys exhausted)")
        for idx in candidates:
            status_code, payload, raw_retry = await asyncio.to_thread(_post_groq_sync, mp3_path, pool.keys[idx])
            if status_code == 200 and payload is not None:
                pool.mark_success(idx)
                return payload
            last_status = status_code
            if status_code == 429:
                delay = pool.mark_rate_limited(idx, time.monotonic(), raw_retry)
                log.warning(
                    "Groq key #%d/%d rate limited (429), cooldown %.1fs; failing over",
                    idx + 1,
                    len(pool.keys),
                    delay,
                )
                continue
            if status_code in (401, 403):
                pool.mark_auth_failed(idx, time.monotonic())
                log.warning("Groq key #%d/%d auth error (%d); failing over", idx + 1, len(pool.keys), status_code)
                continue
            if status_code >= 500:
                log.warning("Groq key #%d/%d server error (%d)", idx + 1, len(pool.keys), status_code)
                await asyncio.sleep(2.0)
                continue
            raise RuntimeError(f"Groq transcription error (HTTP {status_code})")
    if last_status in (401, 403):
        raise RuntimeError(f"Groq auth error ({last_status})")
    if last_status == 429:
        raise RuntimeError("Groq transcription rate limited (all keys exhausted)")
    raise RuntimeError(f"Groq transcription error (HTTP {last_status or 0})")


async def _process_job(pool: asyncpg.Pool, http_client: httpx.AsyncClient, job: asyncpg.Record) -> None:
    job_id = validate_job_id(str(job["job_id"]))
    src_path = str(job["audio_path"] or "")
    dur_ms = max(1_000, min(int(job["duration_ms"] or 180_000), MAX_AUDIO_SECONDS * 1000))
    mp3_path = os.path.join(TMP_DIR, f"{job_id}.mp3")
    t0 = time.monotonic()

    try:
        if not src_path or not os.path.isfile(src_path):
            await _fail_job(pool, job_id, "Uploaded audio file not found")
            return

        log.info("Transcoding job=%s track=%s dur=%dms", job_id, job["track_id"], dur_ms)
        rc, err = await _run_process(
            [
                "ffmpeg",
                "-nostdin",
                "-y",
                "-protocol_whitelist",
                "file",
                "-i",
                src_path,
                "-t",
                str(MAX_AUDIO_SECONDS),
                "-ar",
                "16000",
                "-ac",
                "1",
                "-c:a",
                "libmp3lame",
                "-b:a",
                "64k",
                mp3_path,
            ],
            timeout_sec=FFMPEG_TIMEOUT_SEC,
        )
        # Immediately remove raw user upload once transcoded
        _unlink_quiet(src_path)
        if rc != 0 or not os.path.isfile(mp3_path) or os.path.getsize(mp3_path) < 128:
            log.warning("ffmpeg failed job=%s rc=%s err=%s", job_id, rc, err)
            await _fail_job(pool, job_id, "Audio decoding failed")
            return
        if os.path.getsize(mp3_path) > MAX_MP3_BYTES:
            await _fail_job(pool, job_id, "Transcoded audio exceeds provider size limit")
            return

        await _update_progress(pool, job_id, 40)
        payload = await _call_groq_transcribe(http_client, mp3_path)
        await _update_progress(pool, job_id, 90)
        lines_dicts, lang = parse_groq_transcription_response(payload)
        elapsed_ms = int((time.monotonic() - t0) * 1000)
        if not lines_dicts:
            await _fail_job(pool, job_id, "No speech detected")
            return
        await _complete_job(pool, job, lines_dicts, lang, elapsed_ms)
        log.info("Completed job=%s model=%s lines=%d elapsed=%dms", job_id, GROQ_WHISPER_MODEL, len(lines_dicts), elapsed_ms)
    except Exception as exc:
        # Never expose raw request headers or tokens
        msg = str(exc) or "Recognition failed"
        if "gsk_" in msg:
            msg = "Speech recognition failed"
        log.warning("Job failed job=%s: %s", job_id, msg)
        await _fail_job(pool, job_id, msg)
    finally:
        _unlink_quiet(src_path)
        _unlink_quiet(mp3_path)


async def main() -> None:
    dsn = os.environ.get("DATABASE_URL", "").strip()
    if not dsn:
        raise RuntimeError("DATABASE_URL must be configured")
    if not _KEY_POOL.keys:
        raise RuntimeError("GROQ_API_KEY / GROQ_API_KEYS must be configured")
    os.makedirs(ASR_QUEUE_DIR, exist_ok=True)
    pool = await asyncpg.create_pool(dsn=dsn, min_size=1, max_size=4, command_timeout=30)
    try:
        await _startup_sweep(pool)
        log.info("Whisper worker ready (provider=groq model=%s keys=%d)", GROQ_WHISPER_MODEL, len(_KEY_POOL.keys))
        async with httpx.AsyncClient(timeout=GROQ_TIMEOUT_SEC) as http_client:
            while True:
                job = await _claim_next_job(pool)
                if job is None:
                    await asyncio.sleep(POLL_INTERVAL_SEC)
                    continue
                await _process_job(pool, http_client, job)
    finally:
        await pool.close()


if __name__ == "__main__":
    asyncio.run(main())
