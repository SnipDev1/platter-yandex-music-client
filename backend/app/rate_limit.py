from __future__ import annotations

import time
from collections import deque
from threading import Lock

from fastapi import HTTPException

MAX_TRACKED_KEYS = 20_000


class SlidingWindowLimiter:
    """In-memory per-key sliding window rate limiter with bounded memory."""

    def __init__(self, limit: int, window_sec: float = 60.0) -> None:
        self.limit = limit
        self.window_sec = window_sec
        self._hits: dict[str, deque[float]] = {}
        self._lock = Lock()

    def check(self, key: str) -> None:
        now = time.monotonic()
        cutoff = now - self.window_sec
        with self._lock:
            if len(self._hits) >= MAX_TRACKED_KEYS and key not in self._hits:
                self._prune_locked(cutoff)
            dq = self._hits.get(key)
            if dq is None:
                dq = deque()
                self._hits[key] = dq
            while dq and dq[0] <= cutoff:
                dq.popleft()
            if len(dq) >= self.limit:
                raise HTTPException(status_code=429, detail="Rate limit exceeded")
            dq.append(now)

    def _prune_locked(self, cutoff: float) -> None:
        stale = [k for k, dq in self._hits.items() if not dq or dq[-1] <= cutoff]
        for k in stale:
            del self._hits[k]
        if len(self._hits) >= MAX_TRACKED_KEYS:
            # Drop oldest least-recently-seen quarter if flooded by distinct keys
            drop_count = len(self._hits) // 4
            oldest_keys = sorted(
                self._hits.keys(),
                key=lambda k: self._hits[k][-1] if self._hits[k] else 0.0,
            )[:drop_count]
            for k in oldest_keys:
                del self._hits[k]


auth_ip_limiter = SlidingWindowLimiter(limit=12, window_sec=60.0)
write_ip_limiter = SlidingWindowLimiter(limit=120, window_sec=60.0)
write_uid_limiter = SlidingWindowLimiter(limit=60, window_sec=60.0)
read_uid_limiter = SlidingWindowLimiter(limit=90, window_sec=60.0)
ws_connect_ip_limiter = SlidingWindowLimiter(limit=60, window_sec=60.0)
public_ip_limiter = SlidingWindowLimiter(limit=60, window_sec=60.0)
asr_uid_limiter = SlidingWindowLimiter(limit=6, window_sec=600.0)
asr_ip_limiter = SlidingWindowLimiter(limit=12, window_sec=600.0)
lyrics_publish_limiter = SlidingWindowLimiter(limit=10, window_sec=3600.0)
mood_uid_limiter = SlidingWindowLimiter(limit=30, window_sec=60.0)
mood_ip_limiter = SlidingWindowLimiter(limit=60, window_sec=60.0)
mood_batch_uid_limiter = SlidingWindowLimiter(limit=16, window_sec=60.0)
