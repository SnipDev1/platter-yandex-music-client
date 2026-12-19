from __future__ import annotations

import asyncio
import json
import logging
import os
import time

import asyncpg

from app.lyrics_service import ASR_QUEUE_DIR, clean_whisper_segments, validate_job_id

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s [whisper-worker] %(message)s")
log = logging.getLogger("whisper-worker")

WHISPER_BIN = os.environ.get("WHISPER_BIN", "/usr/local/bin/whisper-cli")
WHISPER_MODEL = os.environ.get("WHISPER_MODEL", "/opt/whisper/ggml-base-q5_1.bin")
WHISPER_THREADS = max(1, min(4, int(os.environ.get("WHISPER_THREADS", "2"))))
TMP_DIR = os.environ.get("WHISPER_TMP_DIR", "/tmp")
FFMPEG_TIMEOUT_SEC = 60.0
WHISPER_TIMEOUT_SEC = 900.0
MAX_AUDIO_SECONDS = 720
POLL_INTERVAL_SEC = 2.0


def _unlink_quiet(path: str | None) -> None:
    if not path:
        return
    try:
        if os.path.exists(path):
            os.unlink(path)
    except OSError:
        pass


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
                "UPDATE lyrics_asr_jobs SET status = 'processing', progress_pct = 5, updated_at_ms = $2 WHERE job_id = $1",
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
                    VALUES ($1, TRUE, $2::jsonb, '', 'whisper', 'base-q5_1', $3, $4, $5)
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


async def _process_job(pool: asyncpg.Pool, job: asyncpg.Record) -> None:
    job_id = validate_job_id(str(job["job_id"]))
    src_path = str(job["audio_path"] or "")
    dur_ms = max(1_000, min(int(job["duration_ms"] or 180_000), MAX_AUDIO_SECONDS * 1000))
    wav_path = os.path.join(TMP_DIR, f"{job_id}.wav")
    out_prefix = os.path.join(TMP_DIR, f"{job_id}_out")
    out_json = f"{out_prefix}.json"
    t0 = time.monotonic()

    try:
        if not src_path or not os.path.isfile(src_path):
            await _fail_job(pool, job_id, "Uploaded audio file not found")
            return

        log.info("Decoding job=%s track=%s dur=%dms", job_id, job["track_id"], dur_ms)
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
                "pcm_s16le",
                wav_path,
            ],
            timeout_sec=FFMPEG_TIMEOUT_SEC,
        )
        # Immediately remove raw user upload once decoded
        _unlink_quiet(src_path)
        if rc != 0 or not os.path.isfile(wav_path) or os.path.getsize(wav_path) < 128:
            log.warning("ffmpeg failed job=%s rc=%s err=%s", job_id, rc, err)
            await _fail_job(pool, job_id, "Audio decoding failed")
            return

        await _update_progress(pool, job_id, 20)
        est_sec = max(15.0, (dur_ms / 1000.0) * 1.2)
        stop_ticker = asyncio.Event()

        async def _ticker() -> None:
            started = time.monotonic()
            while not stop_ticker.is_set():
                try:
                    await asyncio.wait_for(stop_ticker.wait(), timeout=5.0)
                    return
                except asyncio.TimeoutError:
                    elapsed = time.monotonic() - started
                    pct = 20 + int(min(74.0, (elapsed / est_sec) * 74.0))
                    await _update_progress(pool, job_id, pct)

        tick_task = asyncio.create_task(_ticker())
        try:
            rc, err = await _run_process(
                [
                    WHISPER_BIN,
                    "-m",
                    WHISPER_MODEL,
                    "-f",
                    wav_path,
                    "-l",
                    "auto",
                    "-t",
                    str(WHISPER_THREADS),
                    "-oj",
                    "-of",
                    out_prefix,
                ],
                timeout_sec=WHISPER_TIMEOUT_SEC,
            )
        finally:
            stop_ticker.set()
            tick_task.cancel()
            try:
                await tick_task
            except asyncio.CancelledError:
                pass

        if rc != 0 or not os.path.isfile(out_json):
            log.warning("whisper-cli failed job=%s rc=%s err=%s", job_id, rc, err)
            await _fail_job(pool, job_id, "Speech recognition failed")
            return

        with open(out_json, "r", encoding="utf-8", errors="replace") as f:
            data = json.load(f)
        lang = str((data.get("result") or {}).get("language") or "").strip()[:32] or None
        raw_segments: list[tuple[int, str]] = []
        for seg in data.get("transcription") or []:
            offsets = seg.get("offsets") or {}
            start_ms = int(offsets.get("from") or 0)
            text = str(seg.get("text") or "")
            raw_segments.append((start_ms, text))
        cleaned = clean_whisper_segments(raw_segments)
        lines_dicts = [line.model_dump() for line in cleaned]
        elapsed_ms = int((time.monotonic() - t0) * 1000)
        if not lines_dicts:
            await _fail_job(pool, job_id, "No speech detected")
            return
        await _complete_job(pool, job, lines_dicts, lang, elapsed_ms)
        log.info("Completed job=%s lines=%d elapsed=%dms", job_id, len(lines_dicts), elapsed_ms)
    except Exception as exc:
        log.exception("Job failed job=%s: %s", job_id, exc)
        await _fail_job(pool, job_id, str(exc) or "Recognition failed")
    finally:
        _unlink_quiet(src_path)
        _unlink_quiet(wav_path)
        _unlink_quiet(out_json)


async def main() -> None:
    dsn = os.environ.get("DATABASE_URL", "").strip()
    if not dsn:
        raise RuntimeError("DATABASE_URL must be configured")
    os.makedirs(ASR_QUEUE_DIR, exist_ok=True)
    pool = await asyncpg.create_pool(dsn=dsn, min_size=1, max_size=4, command_timeout=30)
    try:
        await _startup_sweep(pool)
        log.info("Whisper worker ready (bin=%s model=%s threads=%d)", WHISPER_BIN, WHISPER_MODEL, WHISPER_THREADS)
        while True:
            job = await _claim_next_job(pool)
            if job is None:
                await asyncio.sleep(POLL_INTERVAL_SEC)
                continue
            await _process_job(pool, job)
    finally:
        await pool.close()


if __name__ == "__main__":
    asyncio.run(main())
