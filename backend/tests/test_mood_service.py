from __future__ import annotations

import asyncio
import json
import unittest
from typing import Any

import httpx

from app import mood_service
from app.models import TrackMoodRequest
from app.whisper_worker import _GroqKeyPool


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


if __name__ == "__main__":
    unittest.main()
