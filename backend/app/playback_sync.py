from __future__ import annotations

import asyncio
import json
import time
from dataclasses import dataclass, field
from typing import Awaitable, Callable

from fastapi import WebSocket


def _now_ms() -> int:
    return int(time.time() * 1000)


@dataclass
class _ConnectedDevice:
    device_id: str
    device_name: str
    device_type: str
    websocket: WebSocket
    last_seen_mono: float = field(default_factory=time.monotonic)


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
    ONLINE_STALE_SEC = 70.0
    MAX_FRAME_CHARS = 256_000
    MAX_LATEST_USERS = 5_000
    MAX_DEVICES_PER_UID = 8
    WS_TIMEOUT_SEC = 2.0

    def __init__(self) -> None:
        self._lock = asyncio.Lock()
        self._connections: dict[int, dict[str, _ConnectedDevice]] = {}
        self._latest: dict[int, _LatestUserPlayback] = {}
        self._friend_uids_resolver: Callable[[int], Awaitable[list[int]]] | None = None
        self._room_online_checker: Callable[[int], bool] | None = None
        self._friend_cache: dict[int, tuple[float, list[int]]] = {}
        self._last_friend_notify: dict[int, tuple[float, str, bool]] = {}

    def set_friend_uids_resolver(
        self,
        resolver: Callable[[int], Awaitable[list[int]]] | None,
    ) -> None:
        self._friend_uids_resolver = resolver

    def set_room_online_checker(
        self,
        checker: Callable[[int], bool] | None,
    ) -> None:
        self._room_online_checker = checker

    def invalidate_friend_cache(self, *uids: int) -> None:
        if not uids:
            self._friend_cache.clear()
            return
        for u in uids:
            self._friend_cache.pop(u, None)

    def is_uid_online(self, uid: int) -> bool:
        user_map = self._connections.get(uid)
        if user_map:
            now_m = time.monotonic()
            if any((now_m - dev.last_seen_mono) <= self.ONLINE_STALE_SEC for dev in user_map.values()):
                return True
        return bool(self._room_online_checker and self._room_online_checker(uid))

    async def _notify_friend_presence(self, uid: int, online: bool) -> None:
        if self._friend_uids_resolver is None:
            return
        try:
            friend_uids = await self._get_friend_uids(uid)
            if friend_uids:
                await self.notify_uids(
                    friend_uids,
                    {"type": "friend_event", "event": "presence", "uid": uid, "online": online},
                )
        except Exception:
            pass

    def get_latest_playback(self, uid: int) -> _LatestUserPlayback | None:
        entry = self._latest.get(uid)
        if entry is None:
            return None
        if (_now_ms() - entry.published_server_ms) > self.STALE_MS:
            return None
        return entry

    async def notify_uids(self, uids: list[int], payload: dict) -> None:
        if not uids:
            return
        raw = json.dumps(payload, separators=(",", ":"), ensure_ascii=False)
        async with self._lock:
            targets = [
                conn.websocket
                for target_uid in set(uids)
                for conn in self._connections.get(target_uid, {}).values()
            ]
        if targets:
            await asyncio.gather(*(self._safe_send(ws, raw) for ws in targets), return_exceptions=True)

    async def _get_friend_uids(self, uid: int) -> list[int]:
        resolver = self._friend_uids_resolver
        if resolver is None:
            return []
        now_m = time.monotonic()
        cached = self._friend_cache.get(uid)
        if cached is not None and (now_m - cached[0]) < 15.0:
            return cached[1]
        try:
            res = await resolver(uid)
        except Exception:
            return []
        self._friend_cache[uid] = (now_m, res)
        return res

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
        became_online = False
        async with self._lock:
            now = _now_ms()
            self._prune_stale_locked(now)
            user_map = self._connections.setdefault(uid, {})
            was_online = bool(user_map)
            prev = user_map.get(device_id)
            if prev is None and len(user_map) >= self.MAX_DEVICES_PER_UID:
                rejected = True
            else:
                became_online = not was_online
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
        if became_online:
            asyncio.create_task(self._notify_friend_presence(uid, True))
        return True

    async def disconnect(self, uid: int, device_id: str, websocket: WebSocket) -> None:
        went_offline = False
        async with self._lock:
            user_map = self._connections.get(uid)
            if not user_map:
                return
            current = user_map.get(device_id)
            if current is not None and current.websocket is websocket:
                user_map.pop(device_id, None)
            if not user_map:
                self._connections.pop(uid, None)
                went_offline = True
        if went_offline and not self.is_uid_online(uid):
            asyncio.create_task(self._notify_friend_presence(uid, False))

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
        conn_dev = self._connections.get(uid, {}).get(device_id)
        if conn_dev is not None and conn_dev.websocket is websocket:
            conn_dev.last_seen_mono = time.monotonic()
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

        # Notify connected friends about meaningful track/pause changes at most every 6s
        cur_track_id = str(trimmed_queue[entry.current_index].get("id") or "")
        mono_now = time.monotonic()
        prev_notify = self._last_friend_notify.get(uid)
        should_notify = (
            prev_notify is None
            or prev_notify[1] != cur_track_id
            or prev_notify[2] != entry.paused
            or (mono_now - prev_notify[0]) >= 6.0
        )
        if should_notify and self._friend_uids_resolver is not None:
            self._last_friend_notify[uid] = (mono_now, cur_track_id, entry.paused)
            friend_uids = await self._get_friend_uids(uid)
            if friend_uids:
                await self.notify_uids(
                    friend_uids,
                    {"type": "friend_event", "event": "presence", "uid": uid, "online": True},
                )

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
