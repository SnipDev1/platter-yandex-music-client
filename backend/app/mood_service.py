from __future__ import annotations

import json
import logging
import os
import re
import time
from typing import Any

import asyncpg
import httpx

from app.lyrics_service import validate_track_id
from app.models import TrackMoodRequest, TrackMoodResponse
from app.whisper_worker import _GroqKeyPool, load_groq_api_keys

log = logging.getLogger("mood-service")

GROQ_CHAT_URL = os.environ.get("GROQ_CHAT_URL", "https://api.groq.com/openai/v1/chat/completions").strip()
GROQ_MOOD_TIMEOUT_SEC = 12.0
MAX_LYRICS_CHARS = 1200

VALID_MOODS: tuple[str, ...] = (
    "melancholic_rain",
    "golden_hour",
    "euphoric_electric",
    "dark_rage",
    "cosmic_ambient",
    "city_bokeh",
    "tender_blossom",
    "stormy_drama",
    "cozy_hearth",
    "mystic_aurora",
)
VALID_MOOD_SET = frozenset(VALID_MOODS)

# Per-model fallback chain (independent Groq free-tier rate-limit buckets).
DEFAULT_MOOD_MODELS: tuple[tuple[str, bool], ...] = (
    ("openai/gpt-oss-20b", True),
    ("qwen/qwen3.8-27b", False),
    ("openai/gpt-oss-120b", True),
)

_MOOD_KEYWORDS: dict[str, tuple[str, ...]] = {
    "melancholic_rain": (
        "дожд", "слез", "слёз", "груст", "один", "тоск", "окн", "боль", "холодн", "уход", "пуст",
        "rain", "tear", "sad", "alone", "lonely", "cry", "window", "empty", "miss", "cold", "grief",
    ),
    "golden_hour": (
        "закат", "память", "вспомн", "лето", "тепл", "солнц", "прошл", "юност", "пленк", "вчера",
        "sunset", "memory", "remember", "summer", "gold", "warm", "yesterday", "nostalg", "youth",
    ),
    "euphoric_electric": (
        "танц", "ритм", "свобод", "счаст", "эйфор", "сияй", "вверх", "клуб", "свет", "пульс", "лети",
        "dance", "free", "party", "euphor", "electric", "alive", "tonight", "jump", "club", "glow", "high",
    ),
    "dark_rage": (
        "ярост", "гнев", "огон", "пепл", "крик", "удар", "кров", "хаос", "ад", "войн", "злост", "рвать",
        "rage", "anger", "fire", "burn", "ash", "scream", "blood", "chaos", "hell", "war", "hate", "kill", "riot",
    ),
    "cosmic_ambient": (
        "космос", "звезд", "звёзд", "орбит", "тишин", "бесконеч", "луна", "небо", "сон", "вселен",
        "space", "star", "orbit", "silence", "infinit", "moon", "galaxy", "cosmos", "float", "drift", "universe",
    ),
    "city_bokeh": (
        "город", "неон", "ночь", "машин", "дорог", "улиц", "трасс", "фар", "такси", "крыш", "фонар",
        "city", "neon", "midnight", "street", "drive", "car", "highway", "taxi", "lights", "traffic", "downtown",
    ),
    "tender_blossom": (
        "любов", "нежно", "сердц", "цвет", "весн", "обним", "поцелу", "родн", "дыш", "рассвет", "сакура",
        "love", "tender", "heart", "bloom", "flower", "spring", "kiss", "hold", "sweet", "gentle", "petal",
    ),
    "stormy_drama": (
        "гроз", "гром", "молни", "буря", "шторм", "преда", "битв", "страх", "разрыв", "ветер", "туч",
        "storm", "thunder", "lightning", "tempest", "betray", "fight", "fear", "hurricane", "crash", "dark sky",
    ),
    "cozy_hearth": (
        "дом", "костер", "костёр", "уют", "камин", "чай", "вечер", "рядом", "покой", "тихий", "мягк",
        "home", "cozy", "hearth", "campfire", "tea", "warmth", "peace", "cabin", "safe", "fireplace", "coffee",
    ),
    "mystic_aurora": (
        "туман", "тайн", "эхо", "призрак", "лес", "тень", "мист", "зеркал", "северн", "сияни", "шепот",
        "fog", "mist", "mystery", "echo", "ghost", "forest", "shadow", "magic", "aurora", "whisper", "haunt",
    ),
}

_SYSTEM_PROMPT = (
    "You classify a song's atmosphere into exactly one mood slug. "
    "Return JSON only with keys: mood, valence, arousal, confidence. "
    "mood MUST be one of: "
    + ", ".join(VALID_MOODS)
    + ". valence is -1.0..1.0 (sad to euphoric), arousal is -1.0..1.0 (calm to intense), confidence is 0.0..1.0."
)

_JSON_SCHEMA: dict[str, Any] = {
    "name": "track_mood",
    "strict": True,
    "schema": {
        "type": "object",
        "additionalProperties": False,
        "properties": {
            "mood": {"type": "string", "enum": list(VALID_MOODS)},
            "valence": {"type": "number"},
            "arousal": {"type": "number"},
            "confidence": {"type": "number"},
        },
        "required": ["mood", "valence", "arousal", "confidence"],
    },
}

_KEY_POOL = _GroqKeyPool(load_groq_api_keys())
_MODEL_COOLDOWNS: dict[str, float] = {}


def _clamp(value: float, lo: float, hi: float) -> float:
    return max(lo, min(hi, float(value)))


def _safe_float(raw: Any, default: float) -> float:
    try:
        v = float(raw)
        return default if v != v else v
    except (TypeError, ValueError):
        return default


def _sanitize_snippet(text: str | None) -> str:
    if not text:
        return ""
    cleaned = re.sub(r"\s+", " ", text).strip()
    return cleaned[:MAX_LYRICS_CHARS]


def _extract_shared_lyrics_snippet(is_synced: bool, lines_json: Any, full_text: str | None) -> str:
    if is_synced and lines_json:
        try:
            parsed = json.loads(lines_json) if isinstance(lines_json, str) else lines_json
            if isinstance(parsed, list):
                joined = " ".join(str(item.get("text") or "").strip() for item in parsed if isinstance(item, dict))
                return _sanitize_snippet(joined)
        except (TypeError, ValueError, json.JSONDecodeError):
            pass
    return _sanitize_snippet(full_text)


def classify_mood_heuristic(req: TrackMoodRequest, lyrics_snippet: str = "") -> tuple[str, float, float, float]:
    """Deterministic multilingual keyword + DSP Russell-plane classifier (zero external calls)."""
    haystack = f"{req.title} {req.artists} {lyrics_snippet}".lower()
    scores: dict[str, float] = {m: 0.0 for m in VALID_MOODS}
    if haystack.strip():
        for mood, kws in _MOOD_KEYWORDS.items():
            hits = sum(1 for kw in kws if kw in haystack)
            if hits:
                scores[mood] += min(3.6, hits * 1.15)

    bpm = req.bpm if (req.bpm is not None and req.bpm > 30.0) else None
    energy = req.energy
    bass = req.bass_energy
    high = req.high_energy
    dynamism = req.dynamism

    arousal = 0.0
    if energy is not None or bpm is not None:
        e_norm = (energy if energy is not None else 0.45) * 2.0 - 1.0
        b_norm = _clamp(((bpm or 100.0) - 96.0) / 48.0, -1.0, 1.0)
        d_norm = ((dynamism if dynamism is not None else (energy or 0.45)) * 2.0 - 1.0)
        arousal = _clamp(e_norm * 0.48 + b_norm * 0.34 + d_norm * 0.18, -1.0, 1.0)
        if arousal > 0.45:
            scores["euphoric_electric"] += 1.4
            scores["dark_rage"] += 1.1 + (0.9 if (bass or 0.0) > 0.62 else 0.0)
            scores["stormy_drama"] += 0.9 if (dynamism or 0.0) > 0.60 else 0.4
        elif arousal < -0.45:
            scores["cosmic_ambient"] += 1.3
            scores["melancholic_rain"] += 1.0
            scores["tender_blossom"] += 0.9
            scores["golden_hour"] += 0.7
        else:
            scores["city_bokeh"] += 0.9
            scores["cozy_hearth"] += 0.8
            scores["mystic_aurora"] += 0.75
        if (high or 0.0) > 0.45 and (bpm or 0.0) >= 115.0:
            scores["euphoric_electric"] += 0.8
        if (bass or 0.0) > 0.68 and (energy or 0.0) > 0.68:
            scores["dark_rage"] += 1.2

    best_mood = max(VALID_MOODS, key=lambda m: scores[m])
    best_score = scores[best_mood]
    if best_score <= 0.05:
        best_mood = "city_bokeh"

    valence_defaults = {
        "melancholic_rain": -0.65,
        "golden_hour": 0.38,
        "euphoric_electric": 0.82,
        "dark_rage": -0.78,
        "cosmic_ambient": 0.12,
        "city_bokeh": -0.10,
        "tender_blossom": 0.74,
        "stormy_drama": -0.60,
        "cozy_hearth": 0.60,
        "mystic_aurora": -0.22,
    }
    arousal_defaults = {
        "melancholic_rain": -0.35,
        "golden_hour": -0.40,
        "euphoric_electric": 0.85,
        "dark_rage": 0.90,
        "cosmic_ambient": -0.72,
        "city_bokeh": -0.22,
        "tender_blossom": -0.50,
        "stormy_drama": 0.65,
        "cozy_hearth": -0.18,
        "mystic_aurora": 0.10,
    }
    final_valence = valence_defaults[best_mood]
    final_arousal = arousal if (energy is not None or bpm is not None) else arousal_defaults[best_mood]
    confidence = _clamp(0.42 + best_score * 0.14, 0.35, 0.82)
    return best_mood, final_valence, final_arousal, confidence


def parse_mood_llm_json(raw_content: str) -> tuple[str, float, float, float] | None:
    text = (raw_content or "").strip()
    if not text:
        return None
    if text.startswith("```"):
        text = re.sub(r"^```(?:json)?\s*|\s*```$", "", text, flags=re.IGNORECASE | re.DOTALL).strip()
    try:
        data = json.loads(text)
    except json.JSONDecodeError:
        return None
    if not isinstance(data, dict):
        return None
    mood = str(data.get("mood") or "").strip().lower()
    if mood not in VALID_MOOD_SET:
        return None
    valence = _clamp(_safe_float(data.get("valence"), 0.0), -1.0, 1.0)
    arousal = _clamp(_safe_float(data.get("arousal"), 0.0), -1.0, 1.0)
    confidence = _clamp(_safe_float(data.get("confidence"), 0.72), 0.1, 1.0)
    return mood, valence, arousal, confidence


async def call_groq_mood(
    req: TrackMoodRequest,
    lyrics_snippet: str,
    key_pool: _GroqKeyPool | None = None,
    models: tuple[tuple[str, bool], ...] = DEFAULT_MOOD_MODELS,
    http_client: httpx.AsyncClient | None = None,
) -> tuple[str, float, float, float, str] | None:
    pool = key_pool if key_pool is not None else _KEY_POOL
    if not pool.keys or len(lyrics_snippet) < 30:
        return None

    audio_parts = []
    if req.bpm and req.bpm > 30:
        audio_parts.append(f"bpm={req.bpm:.0f}")
    if req.energy is not None:
        audio_parts.append(f"energy={req.energy:.2f}")
    if req.bass_energy is not None:
        audio_parts.append(f"bass={req.bass_energy:.2f}")
    if req.dynamism is not None:
        audio_parts.append(f"dynamism={req.dynamism:.2f}")
    user_msg = (
        f"Title: {req.title[:120]}\n"
        f"Artist: {req.artists[:120]}\n"
        f"Audio: {', '.join(audio_parts) if audio_parts else 'unknown'}\n"
        f"Lyrics: {lyrics_snippet}"
    )

    owns_client = http_client is None
    client = http_client or httpx.AsyncClient(timeout=GROQ_MOOD_TIMEOUT_SEC)
    try:
        for model_id, supports_schema in models:
            now = time.monotonic()
            if _MODEL_COOLDOWNS.get(model_id, 0.0) > now:
                continue
            candidates = pool.next_candidates(now)
            if not candidates:
                break
            body: dict[str, Any] = {
                "model": model_id,
                "temperature": 0,
                "max_tokens": 160,
                "messages": [
                    {"role": "system", "content": _SYSTEM_PROMPT},
                    {"role": "user", "content": user_msg},
                ],
                "response_format": (
                    {"type": "json_schema", "json_schema": _JSON_SCHEMA}
                    if supports_schema
                    else {"type": "json_object"}
                ),
            }
            for idx in candidates:
                headers = {
                    "Authorization": f"Bearer {pool.keys[idx]}",
                    "User-Agent": "PlatterApi/1.0",
                }
                try:
                    resp = await client.post(GROQ_CHAT_URL, headers=headers, json=body)
                except Exception as exc:
                    msg = type(exc).__name__
                    log.warning("Groq mood request failed model=%s err=%s", model_id, msg)
                    continue
                if resp.status_code == 200:
                    pool.mark_success(idx)
                    try:
                        payload = resp.json()
                        content = payload["choices"][0]["message"]["content"]
                    except Exception:
                        break
                    parsed = parse_mood_llm_json(str(content))
                    if parsed is not None:
                        return (*parsed, model_id)
                    break
                if resp.status_code == 429:
                    raw_retry = resp.headers.get("Retry-After", "").strip()
                    try:
                        delay = max(10.0, min(3600.0, float(raw_retry)))
                    except ValueError:
                        delay = 60.0
                    _MODEL_COOLDOWNS[model_id] = time.monotonic() + delay
                    log.warning("Groq mood 429 model=%s cooldown=%.0fs; switching model", model_id, delay)
                    break
                if resp.status_code in (401, 403):
                    pool.mark_auth_failed(idx, time.monotonic())
                    log.warning("Groq mood auth error (%d) key#%d", resp.status_code, idx + 1)
                    continue
                if resp.status_code in (400, 404):
                    _MODEL_COOLDOWNS[model_id] = time.monotonic() + 300.0
                    log.warning("Groq mood model unavailable status=%d model=%s", resp.status_code, model_id)
                    break
                log.warning("Groq mood unexpected status=%d model=%s", resp.status_code, model_id)
                break
        return None
    finally:
        if owns_client:
            await client.aclose()


async def analyze_track_mood(
    pool: asyncpg.Pool,
    track_id: str,
    req: TrackMoodRequest,
) -> TrackMoodResponse:
    tid = validate_track_id(track_id)
    async with pool.acquire() as conn:
        cached = await conn.fetchrow(
            "SELECT mood, valence, arousal, confidence, source, model FROM track_moods WHERE track_id = $1",
            tid,
        )
        if cached is not None and cached["mood"] in VALID_MOOD_SET and cached["source"] == "groq":
            return TrackMoodResponse(
                track_id=tid,
                mood=cached["mood"],
                valence=float(cached["valence"]),
                arousal=float(cached["arousal"]),
                confidence=float(cached["confidence"]),
                source="groq",
                model=cached["model"],
            )
        lyrics_snippet = _sanitize_snippet(req.lyrics_snippet)
        if len(lyrics_snippet) < 30:
            row = await conn.fetchrow(
                "SELECT is_synced, lines_json, full_text FROM shared_track_lyrics WHERE track_id = $1",
                tid,
            )
            if row is not None:
                lyrics_snippet = _extract_shared_lyrics_snippet(
                    bool(row["is_synced"]),
                    row["lines_json"],
                    row["full_text"],
                )

    llm_res = await call_groq_mood(req, lyrics_snippet)
    if llm_res is not None:
        mood, valence, arousal, confidence, model_id = llm_res
        now_ms = int(time.time() * 1000)
        async with pool.acquire() as conn:
            await conn.execute(
                """
                INSERT INTO track_moods (track_id, mood, confidence, valence, arousal, source, model, updated_at_ms)
                VALUES ($1, $2, $3, $4, $5, 'groq', $6, $7)
                ON CONFLICT (track_id) DO UPDATE SET
                    mood = EXCLUDED.mood,
                    confidence = EXCLUDED.confidence,
                    valence = EXCLUDED.valence,
                    arousal = EXCLUDED.arousal,
                    source = EXCLUDED.source,
                    model = EXCLUDED.model,
                    updated_at_ms = EXCLUDED.updated_at_ms
                """,
                tid,
                mood,
                confidence,
                valence,
                arousal,
                model_id[:64],
                now_ms,
            )
        return TrackMoodResponse(
            track_id=tid,
            mood=mood,
            valence=valence,
            arousal=arousal,
            confidence=confidence,
            source="groq",
            model=model_id,
        )

    mood, valence, arousal, confidence = classify_mood_heuristic(req, lyrics_snippet)
    return TrackMoodResponse(
        track_id=tid,
        mood=mood,
        valence=valence,
        arousal=arousal,
        confidence=confidence,
        source="heuristic",
        model=None,
    )
