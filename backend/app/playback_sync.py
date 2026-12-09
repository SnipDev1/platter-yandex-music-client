from __future__ import annotations

import asyncio
import json
import time
from dataclasses import dataclass

from fastapi import WebSocket


def _now_ms() -> int:
    return int(time.time() * 1000)


@dataclass
class _ConnectedDevice:
    device_id: str
    device_name: str
    device_type: str
    websocket: WebSocket


@dataclass
class _LatestUserPlayback:
    device_id: str
    device_name: str
    device_type: str
    paused: bool
    progress_ms: int
    duration_ms: int
    current_index: int
    repeat_mode: str
    crate: dict
    queue: list
    published_server_ms: int


class UserPlaybackSyncHub:
    """Real-time per-UID WebSocket broadcast hub for cross-device silent playback mirroring."""

    STALE_MS = 15 * 60 * 1000
    MAX_FRAME_CHARS = 256_000
    MAX_LATEST_USERS = 5_000
    MAX_DEVICES_PER_UID = 8
    WS_TIMEOUT_SEC = 2.0

    def __init__(self) -> None:
        self._lock = asyncio.Lock()
        self._connections: dict[int, dict[str, _ConnectedDevice]] = {}
        self._latest: dict[int, _LatestUserPlayback] = {}

    def _prune_stale_locked(self, now_ms: int) -> None:
        cutoff = now_ms - self.STALE_MS
        stale_uids = [uid for uid, entry in self._latest.items() if entry.published_server_ms < cutoff]
        for uid in stale_uids:
            self._latest.pop(uid, None)
        if len(self._latest) > self.MAX_LATEST_USERS:
            overflow = len(self._latest) - self.MAX_LATEST_USERS
            oldest = sorted(self._latest.items(), key=lambda kv: kv[1].published_server_ms)[:overflow]
            for uid, _ in oldest:
                self._latest.pop(uid, None)

    async def close_all(self) -> None:
        async with self._lock:
            sockets = [
                conn.websocket
                for user_map in self._connections.values()
                for conn in user_map.values()
            ]
            self._connections.clear()
        for ws in sockets:
            try:
                await asyncio.wait_for(ws.close(code=1001, reason="server_shutdown"), timeout=self.WS_TIMEOUT_SEC)
            except Exception:
                pass

    @staticmethod
    def _sanitize_crate(raw: dict) -> dict | None:
        raw_id = raw.get("id")
        if raw_id is None:
            return None
        crate_id = str(raw_id).strip()[:120]
        if not crate_id:
            return None
        sanitized: dict = {"id": crate_id}
        for key in ("type", "title", "subtitle", "cover_uri"):
            val = raw.get(key)
            if isinstance(val, str):
                sanitized[key] = val[:512]
        for key in ("track_count", "owner_uid", "kind", "revision"):
            val = raw.get(key)
            if isinstance(val, int) and not isinstance(val, bool):
                sanitized[key] = val
        for key in ("is_popular", "is_liked"):
            val = raw.get(key)
            if isinstance(val, bool):
                sanitized[key] = val
        seeds = raw.get("seeds")
        if isinstance(seeds, list):
            sanitized["seeds"] = [str(s)[:240] for s in seeds[:30] if s is not None]
        return sanitized

    @staticmethod
    def _sanitize_track(raw: object) -> dict | None:
        if not isinstance(raw, dict):
            return None
        raw_id = raw.get("id")
        if raw_id is None:
            return None
        tid = str(raw_id).strip()[:64]
        if not tid:
            return None
        sanitized: dict = {"id": tid}
        for key in ("album_id", "title", "artists", "album_title", "cover_uri"):
            val = raw.get(key)
            if isinstance(val, str):
                sanitized[key] = val[:512]
        for key in ("duration_ms", "play_count"):
            val = raw.get(key)
            if isinstance(val, int) and not isinstance(val, bool):
                sanitized[key] = val
        for key in ("is_liked", "is_disliked", "is_popular"):
            val = raw.get(key)
            if isinstance(val, bool):
                sanitized[key] = val
        refs = raw.get("artist_refs")
        if isinstance(refs, list):
            clean_refs = []
            for r in refs[:25]:
                if isinstance(r, dict) and isinstance(r.get("id"), int) and r.get("name"):
                    clean_refs.append({"id": r["id"], "name": str(r["name"])[:240]})
            sanitized["artist_refs"] = clean_refs
        return sanitized

    async def connect(
        self,
        uid: int,
        device_id: str,
        device_name: str,
        device_type: str,
        websocket: WebSocket,
    ) -> bool:
        stale_ws: WebSocket | None = None
        snapshot_to_send: dict | None = None
        rejected = False
        async with self._lock:
            now = _now_ms()
            self._prune_stale_locked(now)
            user_map = self._connections.setdefault(uid, {})
            prev = user_map.get(device_id)
            if prev is None and len(user_map) >= self.MAX_DEVICES_PER_UID:
                rejected = True
            else:
                if prev is not None and prev.websocket is not websocket:
                    stale_ws = prev.websocket
                user_map[device_id] = _ConnectedDevice(
                    device_id=device_id,
                    device_name=device_name[:64] or "Device",
                    device_type=device_type[:24] or "ANDROID",
                    websocket=websocket,
                )
                latest = self._latest.get(uid)
                if (
                    latest is not None
                    and latest.device_id != device_id
                    and latest.queue
                    and (now - latest.published_server_ms) <= self.STALE_MS
                ):
                    elapsed = 0 if latest.paused else max(0, now - latest.published_server_ms)
                    snapshot_to_send = self._build_remote_frame(latest, elapsed_ms=elapsed)

        if rejected:
            try:
                await asyncio.wait_for(websocket.close(code=4429, reason="too_many_devices"), timeout=self.WS_TIMEOUT_SEC)
            except Exception:
                pass
            return False

        if stale_ws is not None:
            try:
                await asyncio.wait_for(stale_ws.close(code=1000, reason="replaced"), timeout=self.WS_TIMEOUT_SEC)
            except Exception:
                pass
        if snapshot_to_send is not None:
            try:
                await asyncio.wait_for(websocket.send_text(json.dumps(snapshot_to_send)), timeout=self.WS_TIMEOUT_SEC)
            except Exception:
                pass
        return True

    async def disconnect(self, uid: int, device_id: str, websocket: WebSocket) -> None:
        async with self._lock:
            user_map = self._connections.get(uid)
            if not user_map:
                return
            current = user_map.get(device_id)
            if current is not None and current.websocket is websocket:
                user_map.pop(device_id, None)
            if not user_map:
                self._connections.pop(uid, None)

    async def handle_message(
        self,
        uid: int,
        device_id: str,
        device_name: str,
        device_type: str,
        websocket: WebSocket,
        raw_text: str,
    ) -> None:
        if len(raw_text) > self.MAX_FRAME_CHARS:
            return
        try:
            data = json.loads(raw_text)
        except Exception:
            return
        if not isinstance(data, dict):
            return
        msg_type = data.get("type")
        if msg_type == "ping":
            try:
                await websocket.send_text(json.dumps({"type": "pong", "server_ms": _now_ms()}))
            except Exception:
                pass
            return
        if msg_type != "publish":
            return

        queue = data.get("queue")
        crate_raw = data.get("crate")
        if not isinstance(queue, list) or not isinstance(crate_raw, dict) or not queue:
            return
        crate = self._sanitize_crate(crate_raw)
        if crate is None:
            return
        trimmed_queue = [t for t in (self._sanitize_track(item) for item in queue[:80]) if t is not None]
        if not trimmed_queue:
            return
        try:
            progress_ms = max(0, int(data.get("progress_ms", 0)))
            duration_ms = max(0, int(data.get("duration_ms", 0)))
            raw_idx = int(data.get("current_index", 0))
        except (TypeError, ValueError):
            return
        now = _now_ms()
        entry = _LatestUserPlayback(
            device_id=device_id,
            device_name=(str(data.get("device_name") or device_name)[:64] or "Device"),
            device_type=(str(data.get("device_type") or device_type)[:24] or "ANDROID"),
            paused=bool(data.get("paused", False)),
            progress_ms=progress_ms,
            duration_ms=duration_ms,
            current_index=max(0, min(len(trimmed_queue) - 1, raw_idx)),
            repeat_mode=str(data.get("repeat_mode") or "OFF")[:16],
            crate=crate,
            queue=trimmed_queue,
            published_server_ms=now,
        )
        frame = json.dumps(self._build_remote_frame(entry, elapsed_ms=0))
        async with self._lock:
            current = self._connections.get(uid, {}).get(device_id)
            if current is None or current.websocket is not websocket:
                return
            self._prune_stale_locked(now)
            self._latest[uid] = entry
            targets = [
                conn.websocket
                for dev_id, conn in self._connections.get(uid, {}).items()
                if dev_id != device_id
            ]
        if targets:
            await asyncio.gather(*(self._safe_send(ws, frame) for ws in targets), return_exceptions=True)

    @classmethod
    async def _safe_send(cls, ws: WebSocket, text: str) -> None:
        try:
            await asyncio.wait_for(ws.send_text(text), timeout=cls.WS_TIMEOUT_SEC)
        except Exception:
            pass

    @staticmethod
    def _build_remote_frame(entry: _LatestUserPlayback, elapsed_ms: int) -> dict:
        return {
            "type": "remote_state",
            "device_id": entry.device_id,
            "device_name": entry.device_name,
            "device_type": entry.device_type,
            "paused": entry.paused,
            "progress_ms": entry.progress_ms,
            "elapsed_ms": elapsed_ms,
            "duration_ms": entry.duration_ms,
            "current_index": entry.current_index,
            "repeat_mode": entry.repeat_mode,
            "crate": entry.crate,
            "queue": entry.queue,
            "server_ms": entry.published_server_ms,
        }
