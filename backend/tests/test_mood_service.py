from __future__ import annotations

import asyncio
import json
import unittest
from typing import Any

import httpx

from app import mood_service
from app.models import TrackMoodBatchItem, TrackMoodRequest
from app.whisper_worker import _GroqKeyPool


class _FakeConn:
    def __init__(self, rows: dict[str, dict[str, Any]], lyrics: dict[str, dict[str, Any]] | None = None) -> None:
        self.rows = rows
        self.lyrics = lyrics or {}

    async def fetch(self, query: str, ids: list[str]) -> list[dict[str, Any]]:
        if "FROM track_moods" in query:
            return [v for k, v in self.rows.items() if k in ids and v.get("source") in ("groq", "groq_meta")]
        if "FROM shared_track_lyrics" in query:
            return [v for k, v in self.lyrics.items() if k in ids]
        return []

    async def execute(self, query: str, *args: Any) -> None:
        if "INSERT INTO track_moods" in query:
            tid, mood, conf, val, aro, src, model, _ts = args
            self.rows[tid] = {
                "track_id": tid,
                "mood": mood,
                "confidence": conf,
                "valence": val,
                "arousal": aro,
                "source": src,
                "model": model,
            }


class _FakeAcquireCtx:
    def __init__(self, conn: _FakeConn) -> None:
        self._conn = conn

    async def __aenter__(self) -> _FakeConn:
        return self._conn

    async def __aexit__(self, *args: Any) -> None:
        return None


class _FakePool:
    def __init__(self, conn: _FakeConn) -> None:
        self._conn = conn

    def acquire(self) -> _FakeAcquireCtx:
        return _FakeAcquireCtx(self._conn)


class _FakeResponse:
    def __init__(self, status_code: int, body: dict[str, Any] | None = None, headers: dict[str, str] | None = None) -> None:
        self.status_code = status_code
        self._body = body or {}
        self.headers = headers or {}

    def json(self) -> dict[str, Any]:
        return self._body


class _FakeClient:
    def __init__(self, responses: list[_FakeResponse]) -> None:
        self._responses = list(responses)
        self.models_called: list[str] = []

    async def post(self, url: str, headers: dict[str, str], json: dict[str, Any]) -> _FakeResponse:
        self.models_called.append(str(json.get("model")))
        return self._responses.pop(0)

    async def aclose(self) -> None:
        return None


class MoodServiceTests(unittest.TestCase):
    def setUp(self) -> None:
        mood_service._MODEL_COOLDOWNS.clear()

    def test_parse_mood_json_valid_and_clamped(self) -> None:
        raw = '```json\n{"mood":"melancholic_rain","valence":-2.5,"arousal":-0.4,"confidence":1.7}\n```'
        parsed = mood_service.parse_mood_llm_json(raw)
        self.assertEqual(parsed, ("melancholic_rain", -1.0, -0.4, 1.0))

    def test_parse_mood_json_rejects_unknown_mood(self) -> None:
        self.assertIsNone(mood_service.parse_mood_llm_json('{"mood":"banana","valence":0,"arousal":0,"confidence":0.9}'))
        self.assertIsNone(mood_service.parse_mood_llm_json("not json"))

    def test_heuristic_ru_and_en_and_dsp_fallback(self) -> None:
        rain_req = TrackMoodRequest(title="Окно", artists="Test", bpm=74, energy=0.25)
        self.assertEqual(mood_service.classify_mood_heuristic(rain_req, "дождь и слёзы за окном один")[0], "melancholic_rain")

        rage_req = TrackMoodRequest(title="Riot", artists="Test", bpm=144, energy=0.95, bass_energy=0.82)
        self.assertEqual(mood_service.classify_mood_heuristic(rage_req, "fire burn scream chaos")[0], "dark_rage")

        aurora_req = TrackMoodRequest(title="Echo", artists="Test", bpm=100, energy=0.45)
        self.assertEqual(mood_service.classify_mood_heuristic(aurora_req, "fog mist forest ghost echo")[0], "mystic_aurora")

        empty_req = TrackMoodRequest(title="Track", artists="Artist")
        self.assertIn(mood_service.classify_mood_heuristic(empty_req, "")[0], mood_service.VALID_MOOD_SET)

    def test_groq_model_failover_on_429(self) -> None:
        pool = _GroqKeyPool(["gsk_test_fake_1"])
        fake = _FakeClient([
            _FakeResponse(429, headers={"Retry-After": "120"}),
            _FakeResponse(
                200,
                body={
                    "choices": [
                        {"message": {"content": json.dumps({"mood": "cosmic_ambient", "valence": 0.1, "arousal": -0.7, "confidence": 0.9})}}
                    ]
                },
            ),
        ])
        req = TrackMoodRequest(title="Orbit", artists="Artist", bpm=64, energy=0.2)
        res = asyncio.run(
            mood_service.call_groq_mood(
                req,
                "floating across stars and infinite silence in orbit tonight",
                key_pool=pool,
                http_client=fake,  # type: ignore[arg-type]
            )
        )
        self.assertIsNotNone(res)
        assert res is not None
        self.assertEqual(res[0], "cosmic_ambient")
        self.assertEqual(res[4], "qwen/qwen3.8-27b")
        self.assertEqual(fake.models_called, ["openai/gpt-oss-20b", "qwen/qwen3.8-27b"])

    def test_groq_returns_none_without_keys_or_short_lyrics(self) -> None:
        empty_pool = _GroqKeyPool([])
        req = TrackMoodRequest(title="X", artists="Y")
        self.assertIsNone(asyncio.run(mood_service.call_groq_mood(req, "long enough lyrics text for mood analysis test", key_pool=empty_pool)))
        one_pool = _GroqKeyPool(["gsk_test_fake_1"])
        self.assertIsNone(asyncio.run(mood_service.call_groq_mood(req, "too short", key_pool=one_pool)))

    def test_batch_returns_cached_and_respects_max_analyze_and_upgrade(self) -> None:
        conn = _FakeConn(
            rows={
                "101": {
                    "track_id": "101",
                    "mood": "golden_hour",
                    "valence": 0.6,
                    "arousal": 0.1,
                    "confidence": 0.9,
                    "source": "groq",
                    "model": "openai/gpt-oss-20b",
                },
                "102": {
                    "track_id": "102",
                    "mood": "city_bokeh",
                    "valence": 0.2,
                    "arousal": 0.1,
                    "confidence": 0.65,
                    "source": "groq_meta",
                    "model": "openai/gpt-oss-20b",
                },
            },
            lyrics={
                "102": {
                    "track_id": "102",
                    "is_synced": False,
                    "lines_json": None,
                    "full_text": "rain falling down on the cold window crying alone tonight forever",
                }
            },
        )
        pool = _FakePool(conn)
        guard = mood_service._GroqBudgetGuard(max_per_minute=5)
        key_pool = _GroqKeyPool(["gsk_test_fake_1"])
        fake = _FakeClient([
            _FakeResponse(
                200,
                body={
                    "choices": [
                        {"message": {"content": json.dumps({"mood": "melancholic_rain", "valence": -0.7, "arousal": -0.4, "confidence": 0.91})}}
                    ]
                },
            ),
            _FakeResponse(
                200,
                body={
                    "choices": [
                        {"message": {"content": json.dumps({"mood": "dark_rage", "valence": -0.8, "arousal": 0.9, "confidence": 0.8})}}
                    ]
                },
            ),
        ])
        items = [
            TrackMoodBatchItem(track_id="101", title="Sun", artists="A"),
            TrackMoodBatchItem(track_id="102", title="Window", artists="B"),
            TrackMoodBatchItem(track_id="103", title="Riot", artists="C"),
            TrackMoodBatchItem(track_id="104", title="Calm", artists="D"),
        ]
        # max_analyze=0 returns only cached moods with zero Groq calls
        r0 = asyncio.run(
            mood_service.analyze_track_moods_batch(pool, items, max_analyze=0, budget_guard=guard, key_pool=key_pool, http_client=fake)  # type: ignore[arg-type]
        )
        self.assertEqual(len(fake.models_called), 0)
        self.assertEqual({x.track_id for x in r0.results}, {"101", "102"})
        self.assertEqual(r0.pending_count, 2)

        # max_analyze=2 upgrades 102 (has server lyrics -> groq) and analyzes 103 (meta only -> groq_meta)
        r1 = asyncio.run(
            mood_service.analyze_track_moods_batch(pool, items, max_analyze=2, budget_guard=guard, key_pool=key_pool, http_client=fake)  # type: ignore[arg-type]
        )
        by_id = {x.track_id: x for x in r1.results}
        self.assertEqual(by_id["101"].source, "groq")
        self.assertEqual(by_id["102"].source, "groq")
        self.assertEqual(by_id["102"].mood, "melancholic_rain")
        self.assertEqual(by_id["103"].source, "groq_meta")
        self.assertEqual(by_id["103"].mood, "dark_rage")
        self.assertEqual(r1.pending_count, 1)
        self.assertFalse(r1.rate_limited)

    def test_batch_budget_guard_stops_cleanly(self) -> None:
        conn = _FakeConn(rows={})
        pool = _FakePool(conn)
        guard = mood_service._GroqBudgetGuard(max_per_minute=0)
        items = [TrackMoodBatchItem(track_id="201", title="Test", artists="Artist")]
        res = asyncio.run(
            mood_service.analyze_track_moods_batch(pool, items, max_analyze=2, budget_guard=guard, key_pool=_GroqKeyPool(["gsk_fake"]))  # type: ignore[arg-type]
        )
        self.assertTrue(res.rate_limited)
        self.assertEqual(res.pending_count, 1)
        self.assertEqual(res.results, [])


if __name__ == "__main__":
    unittest.main()
