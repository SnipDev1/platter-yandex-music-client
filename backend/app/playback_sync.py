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

    def __init__(self) -> None:
        self._lock = asyncio.Lock()
        self._connections: dict[int, dict[str, _ConnectedDevice]] = {}
        self._latest: dict[int, _LatestUserPlayback] = {}

    async def connect(
        self,
        uid: int,
        device_id: str,
        device_name: str,
        device_type: str,
        websocket: WebSocket,
    ) -> None:
        stale_ws: WebSocket | None = None
        snapshot_to_send: dict | None = None
        async with self._lock:
            user_map = self._connections.setdefault(uid, {})
            prev = user_map.get(device_id)
            if prev is not None and prev.websocket is not websocket:
                stale_ws = prev.websocket
            user_map[device_id] = _ConnectedDevice(
                device_id=device_id,
                device_name=device_name[:64] or "Device",
                device_type=device_type[:24] or "ANDROID",
                websocket=websocket,
            )
            latest = self._latest.get(uid)
            now = _now_ms()
            if (
                latest is not None
                and latest.device_id != device_id
                and latest.queue
                and (now - latest.published_server_ms) <= self.STALE_MS
            ):
                elapsed = 0 if latest.paused else max(0, now - latest.published_server_ms)
                snapshot_to_send = self._build_remote_frame(latest, elapsed_ms=elapsed)

        if stale_ws is not None:
            try:
                await stale_ws.close(code=1000, reason="replaced")
            except Exception:
                pass
        if snapshot_to_send is not None:
            try:
                await websocket.send_text(json.dumps(snapshot_to_send))
            except Exception:
                pass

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
        crate = data.get("crate")
        if not isinstance(queue, list) or not isinstance(crate, dict) or not queue:
            return
        now = _now_ms()
        entry = _LatestUserPlayback(
            device_id=device_id,
            device_name=(str(data.get("device_name") or device_name)[:64] or "Device"),
            device_type=(str(data.get("device_type") or device_type)[:24] or "ANDROID"),
            paused=bool(data.get("paused", False)),
            progress_ms=max(0, int(data.get("progress_ms", 0))),
            duration_ms=max(0, int(data.get("duration_ms", 0))),
            current_index=max(0, min(len(queue) - 1, int(data.get("current_index", 0)))),
            repeat_mode=str(data.get("repeat_mode") or "OFF"),
            crate=crate,
            queue=queue[:80],
            published_server_ms=now,
        )
        frame = json.dumps(self._build_remote_frame(entry, elapsed_ms=0))
        async with self._lock:
            self._latest[uid] = entry
            targets = [
                conn.websocket
                for dev_id, conn in self._connections.get(uid, {}).items()
                if dev_id != device_id
            ]
        if targets:
            await asyncio.gather(*(self._safe_send(ws, frame) for ws in targets), return_exceptions=True)

    @staticmethod
    async def _safe_send(ws: WebSocket, text: str) -> None:
        try:
            await ws.send_text(text)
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
