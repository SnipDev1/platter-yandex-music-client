from __future__ import annotations

import asyncio
from collections import deque
import html
import json
import os
import random
import secrets
import time
from dataclasses import dataclass, field
from typing import Any, Literal

from fastapi import WebSocket
from pydantic import BaseModel, Field, ValidationError

from app.models import (
    MAX_ROOM_QUEUE,
    ParticipantPermissionOverridesModel,
    PlaybackCrateIn,
    PlaybackTrackIn,
    RoomCreateRequest,
    RoomCreateResponse,
    RoomInfoResponse,
    RoomPermissionsModel,
    is_local_track_id,
    normalize_room_code,
)

CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
MAX_ACTIVE_ROOMS = 5000
MAX_ROOMS_PER_UID = 3
MAX_ROOM_IDLE_SEC = 4 * 3600
MAX_PARTICIPANTS = 32
DEFAULT_PUBLIC_BASE_URL = "https://platter.dmitry.dprits.ru:8443"

RoomStatus = Literal["IDLE", "PREPARING", "PLAYING", "PAUSED"]


def now_ms() -> int:
    return int(time.time() * 1000)


def public_base_url() -> str:
    return os.getenv("PUBLIC_BASE_URL", DEFAULT_PUBLIC_BASE_URL).strip().rstrip("/") or DEFAULT_PUBLIC_BASE_URL


def clean_nickname(raw: str | None, uid: int) -> str:
    if raw:
        cleaned = "".join(ch for ch in raw if ch >= " " and ch != "\x7f").strip()
        if cleaned:
            return cleaned[:40]
    suffix = str(uid)[-4:] if uid > 0 else "0000"
    return f"Listener {suffix}"


def _clean_device_id(raw: str) -> str:
    cleaned = raw.strip()
    if not cleaned or len(cleaned) > 120:
        raise ValueError("invalid device_id")
    return cleaned


def _cancel_other_task(task: asyncio.Task[None] | None) -> None:
    if task is not None and task is not asyncio.current_task():
        task.cancel()


class HostStatePayload(BaseModel):
    crate: PlaybackCrateIn | None = None
    include_crate: bool = False
    queue: list[PlaybackTrackIn] | None = Field(default=None, max_length=MAX_ROOM_QUEUE)
    current_index: int | None = Field(default=None, ge=0, le=MAX_ROOM_QUEUE - 1)
    repeat_mode: Literal["OFF", "ALL", "ONE"] | None = None
    is_shuffle: bool | None = None
    position_ms: int | None = Field(default=None, ge=0, le=86_400_000)
    is_playing: bool | None = None
    barrier: bool = False


class GuestEnqueuePayload(BaseModel):
    track: PlaybackTrackIn
    mode: Literal["next", "end"] = "end"


class SetGuestPermissionsPayload(BaseModel):
    guest_permissions: RoomPermissionsModel


class SetParticipantPermissionsPayload(BaseModel):
    target_device_id: str = Field(min_length=1, max_length=120)
    overrides: ParticipantPermissionOverridesModel


class RoomActionPayload(BaseModel):
    action: Literal[
        "play",
        "pause",
        "seek",
        "skip_next",
        "skip_prev",
        "select_index",
        "move_queue",
        "remove_queue",
        "toggle_shuffle",
        "shuffle_queue",
        "reverse_queue",
        "cycle_repeat",
        "set_source",
    ]
    position_ms: int | None = Field(default=None, ge=0, le=86_400_000)
    index: int | None = Field(default=None, ge=0, le=MAX_ROOM_QUEUE - 1)
    from_index: int | None = Field(default=None, ge=0, le=MAX_ROOM_QUEUE - 1)
    to_index: int | None = Field(default=None, ge=0, le=MAX_ROOM_QUEUE - 1)
    crate: PlaybackCrateIn | None = None
    queue: list[PlaybackTrackIn] | None = Field(default=None, max_length=MAX_ROOM_QUEUE)
    current_index: int | None = Field(default=None, ge=0, le=MAX_ROOM_QUEUE - 1)
    repeat_mode: Literal["OFF", "ALL", "ONE"] | None = None
    is_shuffle: bool | None = None


PERMISSION_KEYS = ("enqueue", "playback", "skip", "edit_queue", "change_source")


@dataclass
class RoomParticipant:
    device_id: str
    uid: int
    nickname: str
    joined_at_ms: int
    is_online: bool = False
    ready_sync_seq: int = 0
    ws: WebSocket | None = None
    offline_prune_task: asyncio.Task[None] | None = None


@dataclass
class Room:
    code: str
    host_device_id: str
    owner_uid: int = 0
    allow_guests_queue: bool = False
    guest_permissions: RoomPermissionsModel = field(default_factory=RoomPermissionsModel)
    participant_overrides: dict[str, ParticipantPermissionOverridesModel] = field(default_factory=dict)
    seq: int = 1
    sync_seq: int = 0
    status: RoomStatus = "IDLE"
    is_playing: bool = False
    anchor_position_ms: int = 0
    anchor_server_ms: int = field(default_factory=now_ms)
    barrier_deadline_ms: int | None = None
    host_offline: bool = False
    host_close_deadline_ms: int | None = None
    crate: PlaybackCrateIn | None = None
    queue: list[PlaybackTrackIn] = field(default_factory=list)
    pre_shuffle_track_ids: list[str] = field(default_factory=list)
    current_index: int = 0
    repeat_mode: Literal["OFF", "ALL", "ONE"] = "OFF"
    is_shuffle: bool = False
    participants: dict[str, RoomParticipant] = field(default_factory=dict)
    barrier_task: asyncio.Task[None] | None = None
    host_grace_task: asyncio.Task[None] | None = None
    last_activity_ms: int = field(default_factory=now_ms)
    lock: asyncio.Lock = field(default_factory=asyncio.Lock)

    def resolve_permissions(self, device_id: str) -> RoomPermissionsModel:
        if device_id == self.host_device_id:
            return RoomPermissionsModel(
                enqueue=True,
                playback=True,
                skip=True,
                edit_queue=True,
                change_source=True,
            )
        ov = self.participant_overrides.get(device_id)
        resolved = {}
        for key in PERMISSION_KEYS:
            override_val = getattr(ov, key) if ov is not None else None
            resolved[key] = getattr(self.guest_permissions, key) if override_val is None else override_val
        return RoomPermissionsModel(**resolved)

    def current_position_ms(self, at_server_ms: int | None = None) -> int:
        ref = now_ms() if at_server_ms is None else at_server_ms
        if self.status == "PLAYING" and self.is_playing:
            elapsed = max(0, ref - self.anchor_server_ms)
            pos = self.anchor_position_ms + elapsed
            if 0 <= self.current_index < len(self.queue):
                dur = self.queue[self.current_index].duration_ms
                if dur > 0:
                    return min(pos, dur)
            return pos
        return max(0, self.anchor_position_ms)

    def online_participants(self) -> list[RoomParticipant]:
        return [p for p in self.participants.values() if p.is_online]

    def snapshot_dict(
        self,
        *,
        event: str | None = None,
        event_actor: str | None = None,
        event_actor_device_id: str | None = None,
        event_target_device_id: str | None = None,
        event_detail: str | None = None,
    ) -> dict[str, Any]:
        ts = now_ms()
        return {
            "type": "room_state",
            "server_now_ms": ts,
            "code": self.code,
            "seq": self.seq,
            "sync_seq": self.sync_seq,
            "host_device_id": self.host_device_id,
            "allow_guests_queue": self.guest_permissions.enqueue,
            "guest_permissions": self.guest_permissions.model_dump(),
            "host_offline": self.host_offline,
            "host_close_deadline_ms": self.host_close_deadline_ms,
            "status": self.status,
            "is_playing": self.is_playing,
            "anchor_position_ms": self.anchor_position_ms,
            "anchor_server_ms": self.anchor_server_ms,
            "barrier_deadline_ms": self.barrier_deadline_ms,
            "crate": self.crate.model_dump() if self.crate is not None else None,
            "queue": [tr.model_dump() for tr in self.queue],
            "current_index": self.current_index,
            "repeat_mode": self.repeat_mode,
            "is_shuffle": self.is_shuffle,
            "participants": [
                {
                    "device_id": p.device_id,
                    "uid": p.uid,
                    "nickname": p.nickname,
                    "is_host": p.device_id == self.host_device_id,
                    "is_online": p.is_online,
                    "overrides": (
                        ParticipantPermissionOverridesModel().model_dump()
                        if p.device_id == self.host_device_id
                        else (
                            self.participant_overrides.get(
                                p.device_id,
                                ParticipantPermissionOverridesModel(),
                            ).model_dump()
                        )
                    ),
                    "permissions": self.resolve_permissions(p.device_id).model_dump(),
                }
                for p in sorted(self.participants.values(), key=lambda x: (x.device_id != self.host_device_id, x.joined_at_ms))
            ],
            "event": event,
            "event_actor": event_actor,
            "event_actor_device_id": event_actor_device_id,
            "event_target_device_id": event_target_device_id,
            "event_detail": event_detail,
        }


class RoomManager:
    def __init__(
        self,
        host_disconnect_grace_sec: float = 30.0,
        barrier_timeout_ms: int = 2500,
        guest_disconnect_grace_sec: float = 15.0,
    ) -> None:
        self.host_disconnect_grace_sec = host_disconnect_grace_sec
        self.barrier_timeout_ms = barrier_timeout_ms
        self.guest_disconnect_grace_sec = guest_disconnect_grace_sec
        self._rooms: dict[str, Room] = {}

    def active_room_count(self) -> int:
        return len(self._rooms)

    def is_uid_online(self, uid: int) -> bool:
        return any(
            p.uid == uid and p.is_online
            for room in self._rooms.values()
            for p in room.participants.values()
        )

    def get_room(self, code: str) -> Room | None:
        return self._rooms.get(normalize_room_code(code))

    def find_room_for_uid(self, uid: int) -> str | None:
        for room in self._rooms.values():
            if room.host_offline:
                continue
            if room.owner_uid == uid:
                return room.code
            for p in room.participants.values():
                if p.uid == uid and p.is_online:
                    return room.code
        return None

    def get_room_info(self, code: str) -> RoomInfoResponse:
        norm = normalize_room_code(code)
        room = self._rooms.get(norm)
        if room is None:
            return RoomInfoResponse(exists=False, code=norm)
        host = room.participants.get(room.host_device_id)
        return RoomInfoResponse(
            exists=True,
            code=norm,
            participant_count=len(room.participants),
            host_nickname=host.nickname if host else "",
            allow_guests_queue=room.guest_permissions.enqueue,
            guest_permissions=room.guest_permissions.model_copy(),
            host_offline=room.host_offline,
        )

    def _generate_code(self) -> str:
        for _ in range(32):
            code = "".join(secrets.choice(CODE_ALPHABET) for _ in range(6))
            if code not in self._rooms:
                return code
        raise RuntimeError("unable to allocate unique room code")

    async def create_room(self, uid: int, req: RoomCreateRequest) -> RoomCreateResponse:
        ts = now_ms()
        idle_cutoff_ms = ts - MAX_ROOM_IDLE_SEC * 1000
        stale_codes = [c for c, r in self._rooms.items() if r.last_activity_ms < idle_cutoff_ms]
        for stale_code in stale_codes:
            await self.close_room(stale_code, reason="idle_timeout")
        if len(self._rooms) >= MAX_ACTIVE_ROOMS:
            raise OverflowError("too many active rooms")
        user_rooms = sum(
            1
            for r in self._rooms.values()
            if r.owner_uid == uid or ((host := r.participants.get(r.host_device_id)) is not None and host.uid == uid)
        )
        if user_rooms >= MAX_ROOMS_PER_UID:
            raise OverflowError("too many active rooms for user")
        device_id = _clean_device_id(req.device_id)
        nickname = clean_nickname(req.nickname, uid)
        code = self._generate_code()
        snap = req.initial_playback
        has_queue = bool(snap and snap.queue)
        initially_playing = bool(has_queue and snap and snap.is_playing)
        deadline_ms = ts + int(self.host_disconnect_grace_sec * 1000)
        guest_perms = (
            req.guest_permissions.model_copy()
            if req.guest_permissions is not None
            else RoomPermissionsModel(enqueue=req.allow_guests_queue)
        )
        room = Room(
            code=code,
            host_device_id=device_id,
            owner_uid=uid,
            allow_guests_queue=guest_perms.enqueue,
            guest_permissions=guest_perms,
            status=("PLAYING" if initially_playing else ("PAUSED" if has_queue else "IDLE")),
            is_playing=initially_playing,
            anchor_position_ms=(snap.position_ms if snap else 0),
            anchor_server_ms=ts,
            crate=(snap.crate if snap else None),
            queue=(list(snap.queue) if snap else []),
            current_index=(snap.current_index if snap else 0),
            repeat_mode=(snap.repeat_mode if snap else "OFF"),
            is_shuffle=(snap.is_shuffle if snap else False),
            last_activity_ms=ts,
        )
        room.participants[device_id] = RoomParticipant(
            device_id=device_id,
            uid=uid,
            nickname=nickname,
            joined_at_ms=ts,
            is_online=False,
        )
        # Grace cleanup if creator never finishes opening the WebSocket.
        room.host_offline = False
        room.host_close_deadline_ms = deadline_ms
        self._rooms[code] = room
        room.host_grace_task = asyncio.create_task(self._run_host_grace(code, deadline_ms))
        base = public_base_url()
        return RoomCreateResponse(
            code=code,
            share_url=f"{base}/r/{code}",
            deep_link=f"platter://room/{code}",
            host_device_id=device_id,
            allow_guests_queue=room.guest_permissions.enqueue,
            guest_permissions=room.guest_permissions.model_copy(),
        )

    async def close_all(self) -> None:
        codes = list(self._rooms.keys())
        for code in codes:
            await self.close_room(code, reason="server_shutdown")

    async def _safe_send_json(self, ws: WebSocket, payload: dict[str, Any]) -> None:
        try:
            await asyncio.wait_for(ws.send_text(json.dumps(payload, separators=(",", ":"))), timeout=2.0)
        except Exception:
            pass

    async def _safe_close_ws(self, ws: WebSocket, code: int = 1000, reason: str = "") -> None:
        try:
            await asyncio.wait_for(ws.close(code=code, reason=reason[:120]), timeout=2.0)
        except Exception:
            pass

    async def _broadcast_sockets(self, sockets: list[WebSocket], payload: dict[str, Any]) -> None:
        if not sockets:
            return
        raw = json.dumps(payload, separators=(",", ":"))
        async def _send(ws: WebSocket) -> None:
            try:
                await asyncio.wait_for(ws.send_text(raw), timeout=2.0)
            except Exception:
                pass
        await asyncio.gather(*(_send(ws) for ws in sockets), return_exceptions=True)

    async def close_room(self, code: str, *, reason: str) -> None:
        room = self._rooms.pop(normalize_room_code(code), None)
        if room is None:
            return
        sockets: list[WebSocket] = []
        async with room.lock:
            _cancel_other_task(room.barrier_task)
            room.barrier_task = None
            _cancel_other_task(room.host_grace_task)
            room.host_grace_task = None
            for p in room.participants.values():
                _cancel_other_task(p.offline_prune_task)
                p.offline_prune_task = None
                if p.ws is not None:
                    sockets.append(p.ws)
                    p.ws = None
                p.is_online = False
        payload = {"type": "room_closed", "code": room.code, "reason": reason, "server_now_ms": now_ms()}
        await self._broadcast_sockets(sockets, payload)
        await asyncio.gather(*(self._safe_close_ws(ws, code=4410, reason=reason) for ws in sockets), return_exceptions=True)

    async def connect_participant(
        self,
        code: str,
        uid: int,
        raw_device_id: str,
        raw_nickname: str | None,
        ws: WebSocket,
    ) -> RoomParticipant | None:
        room = self.get_room(code)
        if room is None:
            return None
        try:
            device_id = _clean_device_id(raw_device_id)
        except ValueError:
            return None
        nickname = clean_nickname(raw_nickname, uid)
        old_ws: WebSocket | None = None
        sockets: list[WebSocket] = []
        snapshot: dict[str, Any] = {}
        async with room.lock:
            if self._rooms.get(room.code) is not room:
                return None
            if device_id not in room.participants and len(room.participants) >= MAX_PARTICIPANTS:
                return None
            existing = room.participants.get(device_id)
            if existing is not None:
                if existing.uid != uid:
                    return None
                if existing.offline_prune_task is not None:
                    existing.offline_prune_task.cancel()
                    existing.offline_prune_task = None
                old_ws = existing.ws
                existing.ws = ws
                if raw_nickname and raw_nickname.strip():
                    existing.nickname = nickname
                existing.is_online = True
                participant = existing
            else:
                participant = RoomParticipant(
                    device_id=device_id,
                    uid=uid,
                    nickname=nickname,
                    joined_at_ms=now_ms(),
                    is_online=True,
                    ws=ws,
                )
                room.participants[device_id] = participant

            is_host = device_id == room.host_device_id
            if is_host:
                if room.host_grace_task is not None:
                    room.host_grace_task.cancel()
                    room.host_grace_task = None
                room.host_offline = False
                room.host_close_deadline_ms = None
            room.last_activity_ms = now_ms()
            room.seq += 1
            snapshot = room.snapshot_dict(event="participant_joined", event_actor=participant.nickname)
            sockets = [p.ws for p in room.participants.values() if p.is_online and p.ws is not None]

        if old_ws is not None and old_ws is not ws:
            await self._safe_close_ws(old_ws, code=4409, reason="replaced")
        await self._broadcast_sockets(sockets, snapshot)
        return participant

    async def disconnect_participant(self, code: str, device_id: str, ws: WebSocket) -> None:
        room = self.get_room(code)
        if room is None:
            return
        sockets: list[WebSocket] = []
        snapshot: dict[str, Any] | None = None
        barrier_release_sockets: list[WebSocket] = []
        barrier_release_snapshot: dict[str, Any] | None = None
        async with room.lock:
            participant = room.participants.get(device_id)
            if participant is None or participant.ws is not ws:
                return
            participant.ws = None
            participant.is_online = False
            ts = now_ms()
            room.last_activity_ms = ts
            if device_id == room.host_device_id:
                if room.status in ("PLAYING", "PREPARING"):
                    if room.barrier_task is not None:
                        room.barrier_task.cancel()
                        room.barrier_task = None
                    room.anchor_position_ms = room.current_position_ms(ts)
                    room.anchor_server_ms = ts
                    room.barrier_deadline_ms = None
                    room.is_playing = False
                    room.status = "PAUSED" if room.queue else "IDLE"
                room.host_offline = True
                room.host_close_deadline_ms = ts + int(self.host_disconnect_grace_sec * 1000)
                if room.host_grace_task is not None:
                    room.host_grace_task.cancel()
                room.host_grace_task = asyncio.create_task(self._run_host_grace(room.code, room.host_close_deadline_ms))
            else:
                if participant.offline_prune_task is not None:
                    participant.offline_prune_task.cancel()
                participant.offline_prune_task = asyncio.create_task(self._prune_offline_guest(room.code, device_id))
                barrier_release_snapshot, barrier_release_sockets = self._maybe_release_barrier_locked(room)

            if barrier_release_snapshot is None:
                room.seq += 1
                snapshot = room.snapshot_dict(event="participant_offline", event_actor=participant.nickname)
                sockets = [p.ws for p in room.participants.values() if p.is_online and p.ws is not None]

        if barrier_release_snapshot is not None:
            await self._broadcast_sockets(barrier_release_sockets, barrier_release_snapshot)
        elif snapshot is not None:
            await self._broadcast_sockets(sockets, snapshot)

    async def _run_host_grace(self, code: str, expected_deadline_ms: int) -> None:
        try:
            await asyncio.sleep(self.host_disconnect_grace_sec)
        except asyncio.CancelledError:
            return
        room = self.get_room(code)
        if room is None:
            return
        should_close = False
        async with room.lock:
            host = room.participants.get(room.host_device_id)
            if room.host_close_deadline_ms == expected_deadline_ms and (host is None or not host.is_online):
                should_close = True
        if should_close:
            await self.close_room(code, reason="host_timeout")

    async def _prune_offline_guest(self, code: str, device_id: str) -> None:
        try:
            await asyncio.sleep(self.guest_disconnect_grace_sec)
        except asyncio.CancelledError:
            return
        room = self.get_room(code)
        if room is None:
            return
        sockets: list[WebSocket] = []
        snapshot: dict[str, Any] | None = None
        async with room.lock:
            participant = room.participants.get(device_id)
            if participant is None or participant.is_online or device_id == room.host_device_id:
                return
            room.participants.pop(device_id, None)
            room.participant_overrides.pop(device_id, None)
            room.seq += 1
            snapshot = room.snapshot_dict(event="participant_left", event_actor=participant.nickname)
            sockets = [p.ws for p in room.participants.values() if p.is_online and p.ws is not None]
        if snapshot is not None:
            await self._broadcast_sockets(sockets, snapshot)

    async def _run_barrier_timeout(self, code: str, expected_sync_seq: int) -> None:
        try:
            await asyncio.sleep(self.barrier_timeout_ms / 1000.0)
        except asyncio.CancelledError:
            return
        room = self.get_room(code)
        if room is None:
            return
        sockets: list[WebSocket] = []
        snapshot: dict[str, Any] | None = None
        async with room.lock:
            if room.status == "PREPARING" and room.sync_seq == expected_sync_seq:
                snapshot, sockets = self._release_barrier_locked(room, lead_in_ms=120)
        if snapshot is not None:
            await self._broadcast_sockets(sockets, snapshot)

    def _release_barrier_locked(self, room: Room, *, lead_in_ms: int) -> tuple[dict[str, Any], list[WebSocket]]:
        _cancel_other_task(room.barrier_task)
        room.barrier_task = None
        ts = now_ms()
        room.status = "PLAYING"
        room.is_playing = True
        room.anchor_server_ms = ts + lead_in_ms
        room.barrier_deadline_ms = None
        room.seq += 1
        snapshot = room.snapshot_dict(event="start_playback")
        sockets = [p.ws for p in room.participants.values() if p.is_online and p.ws is not None]
        return snapshot, sockets

    def _maybe_release_barrier_locked(self, room: Room) -> tuple[dict[str, Any] | None, list[WebSocket]]:
        if room.status != "PREPARING":
            return None, []
        online = room.online_participants()
        if not online:
            return None, []
        if all(p.ready_sync_seq >= room.sync_seq for p in online):
            return self._release_barrier_locked(room, lead_in_ms=180)
        return None, []

    async def handle_ws_message(self, code: str, device_id: str, ws: WebSocket, raw_text: str) -> None:
        if len(raw_text) > 256_000:
            await self._safe_send_json(ws, {"type": "error", "code": "payload_too_large", "message": "frame too large"})
            return
        room = self.get_room(code)
        if room is None:
            return
        try:
            msg = json.loads(raw_text)
        except json.JSONDecodeError:
            await self._safe_send_json(ws, {"type": "error", "code": "bad_json", "message": "invalid json"})
            return
        if not isinstance(msg, dict):
            await self._safe_send_json(ws, {"type": "error", "code": "bad_request", "message": "object expected"})
            return

        mtype = msg.get("type")
        if mtype == "ping":
            await self._safe_send_json(
                ws,
                {
                    "type": "pong",
                    "client_send_ms": msg.get("client_send_ms", 0),
                    "server_now_ms": now_ms(),
                },
            )
            return

        if mtype == "close_room":
            not_host = False
            should_close = False
            async with room.lock:
                participant = room.participants.get(device_id)
                if participant is None or participant.ws is not ws:
                    return
                if device_id != room.host_device_id:
                    not_host = True
                else:
                    should_close = True
            if not_host:
                await self._safe_send_json(ws, {"type": "error", "code": "not_host", "message": "only host can close room"})
            elif should_close:
                await self.close_room(code, reason="host_closed")
            return

        if mtype == "leave":
            host_left = False
            sockets: list[WebSocket] = []
            snapshot: dict[str, Any] | None = None
            async with room.lock:
                participant = room.participants.get(device_id)
                if participant is None or participant.ws is not ws:
                    return
                if device_id == room.host_device_id:
                    host_left = True
                else:
                    removed = room.participants.pop(device_id, None)
                    room.participant_overrides.pop(device_id, None)
                    if removed is None:
                        return
                    if removed.offline_prune_task is not None:
                        removed.offline_prune_task.cancel()
                        removed.offline_prune_task = None
                    room.last_activity_ms = now_ms()
                    snapshot, sockets = self._maybe_release_barrier_locked(room)
                    if snapshot is None:
                        room.seq += 1
                        snapshot = room.snapshot_dict(event="participant_left", event_actor=removed.nickname)
                        sockets = [p.ws for p in room.participants.values() if p.is_online and p.ws is not None]
            if host_left:
                await self.close_room(code, reason="host_left")
                return
            if snapshot is not None:
                await self._broadcast_sockets(sockets, snapshot)
            await self._safe_close_ws(ws, code=1000, reason="left")
            return

        error_payload: dict[str, Any] | None = None
        sockets = []
        snapshot = None

        async with room.lock:
            participant = room.participants.get(device_id)
            if participant is None or participant.ws is not ws:
                return
            room.last_activity_ms = now_ms()
            is_host = device_id == room.host_device_id

            if mtype == "update_nickname":
                participant.nickname = clean_nickname(str(msg.get("nickname", "")), participant.uid)
                room.seq += 1
                snapshot = room.snapshot_dict(event="nickname_updated", event_actor=participant.nickname)

            elif mtype == "set_allow_guests_queue":
                if not is_host:
                    error_payload = {"type": "error", "code": "not_host", "message": "only host can change settings"}
                else:
                    enabled = bool(msg.get("enabled", False))
                    room.guest_permissions.enqueue = enabled
                    room.allow_guests_queue = enabled
                    room.seq += 1
                    snapshot = room.snapshot_dict(
                        event="settings_updated",
                        event_actor=participant.nickname,
                        event_actor_device_id=device_id,
                    )

            elif mtype == "set_guest_permissions":
                if not is_host:
                    error_payload = {"type": "error", "code": "not_host", "message": "only host can change settings"}
                else:
                    try:
                        req = SetGuestPermissionsPayload.model_validate(msg)
                    except ValidationError as exc:
                        error_payload = {"type": "error", "code": "bad_request", "message": str(exc)}
                    else:
                        room.guest_permissions = req.guest_permissions.model_copy()
                        room.allow_guests_queue = room.guest_permissions.enqueue
                        room.seq += 1
                        snapshot = room.snapshot_dict(
                            event="settings_updated",
                            event_actor=participant.nickname,
                            event_actor_device_id=device_id,
                        )

            elif mtype == "set_participant_permissions":
                if not is_host:
                    error_payload = {"type": "error", "code": "not_host", "message": "only host can change participant rights"}
                else:
                    try:
                        req = SetParticipantPermissionsPayload.model_validate(msg)
                    except ValidationError as exc:
                        error_payload = {"type": "error", "code": "bad_request", "message": str(exc)}
                    else:
                        target_id = req.target_device_id.strip()
                        if target_id == room.host_device_id or (
                            target_id not in room.participants and target_id not in room.participant_overrides
                        ):
                            error_payload = {"type": "error", "code": "target_unavailable", "message": "target participant not found"}
                        else:
                            if all(getattr(req.overrides, key) is None for key in PERMISSION_KEYS):
                                room.participant_overrides.pop(target_id, None)
                            else:
                                if target_id not in room.participant_overrides and len(room.participant_overrides) >= MAX_PARTICIPANTS * 2:
                                    stale_ids = [tid for tid in room.participant_overrides if tid not in room.participants]
                                    for tid in stale_ids:
                                        room.participant_overrides.pop(tid, None)
                                if target_id in room.participant_overrides or len(room.participant_overrides) < MAX_PARTICIPANTS * 2:
                                    room.participant_overrides[target_id] = req.overrides.model_copy()
                            room.seq += 1
                            target_p = room.participants.get(target_id)
                            snapshot = room.snapshot_dict(
                                event="participant_permissions_updated",
                                event_actor=participant.nickname,
                                event_actor_device_id=device_id,
                                event_target_device_id=target_id,
                                event_detail=target_p.nickname if target_p is not None else None,
                            )

            elif mtype == "transfer_host":
                if not is_host:
                    error_payload = {"type": "error", "code": "not_host", "message": "only host can transfer rights"}
                else:
                    target_id = str(msg.get("target_device_id", "")).strip()
                    target = room.participants.get(target_id)
                    if target is None or not target.is_online:
                        error_payload = {"type": "error", "code": "target_unavailable", "message": "target participant must be online"}
                    else:
                        room.host_device_id = target_id
                        room.participant_overrides.pop(target_id, None)
                        room.host_offline = False
                        room.host_close_deadline_ms = None
                        if room.host_grace_task is not None:
                            room.host_grace_task.cancel()
                            room.host_grace_task = None
                        room.seq += 1
                        snapshot = room.snapshot_dict(
                            event="host_transferred",
                            event_actor=target.nickname,
                            event_actor_device_id=device_id,
                            event_target_device_id=target_id,
                        )

            elif mtype == "client_ready":
                try:
                    ready_seq = int(msg.get("sync_seq", 0))
                except (TypeError, ValueError):
                    ready_seq = 0
                if ready_seq > participant.ready_sync_seq:
                    participant.ready_sync_seq = ready_seq
                snapshot, sockets = self._maybe_release_barrier_locked(room)

            elif mtype == "guest_enqueue":
                effective = room.resolve_permissions(device_id)
                if not is_host and not effective.enqueue:
                    error_payload = {"type": "error", "code": "queue_forbidden", "message": "host disabled guest queueing"}
                else:
                    try:
                        req = GuestEnqueuePayload.model_validate(msg)
                    except ValidationError as exc:
                        error_payload = {"type": "error", "code": "bad_request", "message": str(exc)}
                    else:
                        if is_local_track_id(req.track.id):
                            error_payload = {"type": "error", "code": "local_track_forbidden", "message": "local tracks cannot be shared"}
                        elif len(room.queue) >= MAX_ROOM_QUEUE:
                            error_payload = {"type": "error", "code": "queue_full", "message": "room queue is full"}
                        else:
                            if not room.queue:
                                room.queue.append(req.track)
                                room.current_index = 0
                            elif req.mode == "next":
                                insert_idx = min(room.current_index + 1, len(room.queue))
                                room.queue.insert(insert_idx, req.track)
                            else:
                                room.queue.append(req.track)
                            room.seq += 1
                            snapshot = room.snapshot_dict(
                                event="guest_enqueued",
                                event_actor=participant.nickname,
                                event_actor_device_id=device_id,
                                event_detail=req.track.title,
                            )

            elif mtype == "room_action":
                try:
                    action_req = RoomActionPayload.model_validate(msg)
                except ValidationError as exc:
                    error_payload = {"type": "error", "code": "bad_request", "message": str(exc)}
                else:
                    snapshot, error_payload = self._apply_room_action_locked(
                        room=room,
                        participant=participant,
                        action_req=action_req,
                    )

            elif mtype == "host_state":
                if not is_host:
                    error_payload = {"type": "error", "code": "not_host", "message": "only host controls playback"}
                else:
                    try:
                        payload = HostStatePayload.model_validate(msg)
                    except ValidationError as exc:
                        error_payload = {"type": "error", "code": "bad_request", "message": str(exc)}
                    else:
                        if payload.queue is not None and any(is_local_track_id(tr.id) for tr in payload.queue):
                            error_payload = {"type": "error", "code": "local_track_forbidden", "message": "local tracks cannot be shared"}
                        else:
                            if payload.queue is not None and payload.is_shuffle is False:
                                room.pre_shuffle_track_ids = [tr.id for tr in payload.queue]
                            self._apply_host_state_locked(room, payload)
                            snapshot = room.snapshot_dict(
                                event="host_updated",
                                event_actor=participant.nickname,
                                event_actor_device_id=device_id,
                            )

            else:
                error_payload = {"type": "error", "code": "unknown_type", "message": f"unsupported message type: {mtype}"}

            if snapshot is not None and not sockets:
                sockets = [p.ws for p in room.participants.values() if p.is_online and p.ws is not None]

        if error_payload is not None:
            await self._safe_send_json(ws, error_payload)
        elif snapshot is not None:
            await self._broadcast_sockets(sockets, snapshot)

    _ACTION_PERMISSION_MAP: dict[str, str] = {
        "play": "playback",
        "pause": "playback",
        "seek": "playback",
        "skip_next": "skip",
        "skip_prev": "skip",
        "select_index": "skip",
        "move_queue": "edit_queue",
        "remove_queue": "edit_queue",
        "toggle_shuffle": "edit_queue",
        "shuffle_queue": "edit_queue",
        "reverse_queue": "edit_queue",
        "cycle_repeat": "edit_queue",
        "set_source": "change_source",
    }

    def _apply_room_action_locked(
        self,
        *,
        room: Room,
        participant: RoomParticipant,
        action_req: RoomActionPayload,
    ) -> tuple[dict[str, Any] | None, dict[str, Any] | None]:
        perm_key = self._ACTION_PERMISSION_MAP[action_req.action]
        effective = room.resolve_permissions(participant.device_id)
        if not getattr(effective, perm_key):
            return None, {
                "type": "error",
                "code": "permission_denied",
                "message": f"missing permission: {perm_key}",
            }

        action = action_req.action
        actor_name = participant.nickname
        actor_dev = participant.device_id

        if action == "set_source":
            if not action_req.queue:
                return None, {"type": "error", "code": "bad_request", "message": "queue must not be empty"}
            if any(is_local_track_id(tr.id) for tr in action_req.queue):
                return None, {"type": "error", "code": "local_track_forbidden", "message": "local tracks cannot be shared"}
            idx = 0 if action_req.current_index is None else min(action_req.current_index, len(action_req.queue) - 1)
            room.pre_shuffle_track_ids = [tr.id for tr in action_req.queue]
            self._apply_host_state_locked(
                room,
                HostStatePayload(
                    crate=action_req.crate,
                    include_crate=True,
                    queue=action_req.queue,
                    current_index=idx,
                    repeat_mode=action_req.repeat_mode,
                    is_shuffle=(False if action_req.is_shuffle is None else action_req.is_shuffle),
                    position_ms=(0 if action_req.position_ms is None else action_req.position_ms),
                    is_playing=True,
                    barrier=True,
                ),
            )
            detail = (
                action_req.crate.title
                if action_req.crate is not None and action_req.crate.title
                else action_req.queue[idx].title
            )
            return (
                room.snapshot_dict(
                    event="source_changed",
                    event_actor=actor_name,
                    event_actor_device_id=actor_dev,
                    event_detail=detail,
                ),
                None,
            )

        if not room.queue and action != "cycle_repeat":
            return None, None

        if action in ("play", "pause", "seek"):
            if action == "play":
                payload = HostStatePayload(position_ms=action_req.position_ms, is_playing=True, barrier=False)
            elif action == "pause":
                payload = HostStatePayload(position_ms=action_req.position_ms, is_playing=False, barrier=False)
            else:
                if action_req.position_ms is None:
                    return None, None
                dur = room.queue[room.current_index].duration_ms if 0 <= room.current_index < len(room.queue) else 0
                clamped = min(action_req.position_ms, dur) if dur > 0 else action_req.position_ms
                payload = HostStatePayload(position_ms=clamped)
            self._apply_host_state_locked(room, payload)
            return (
                room.snapshot_dict(
                    event="remote_playback",
                    event_actor=actor_name,
                    event_actor_device_id=actor_dev,
                ),
                None,
            )

        if action in ("skip_next", "skip_prev", "select_index"):
            target_idx: int | None = None
            need_track_load = True
            if action == "skip_next":
                if room.current_index + 1 < len(room.queue):
                    target_idx = room.current_index + 1
                elif room.repeat_mode == "ALL":
                    target_idx = 0
                else:
                    return None, None
            elif action == "skip_prev":
                if room.current_position_ms() > 3000:
                    target_idx = room.current_index
                    need_track_load = False
                elif room.current_index > 0:
                    target_idx = room.current_index - 1
                elif room.repeat_mode == "ALL":
                    target_idx = len(room.queue) - 1
                else:
                    target_idx = 0
                    need_track_load = (room.current_index != 0)
            else:
                if action_req.index is None or not (0 <= action_req.index < len(room.queue)):
                    return None, None
                target_idx = action_req.index

            self._apply_host_state_locked(
                room,
                HostStatePayload(
                    current_index=target_idx,
                    position_ms=0,
                    is_playing=True,
                    barrier=need_track_load,
                ),
            )
            return (
                room.snapshot_dict(
                    event="remote_skip",
                    event_actor=actor_name,
                    event_actor_device_id=actor_dev,
                ),
                None,
            )

        if action == "move_queue":
            f, t = action_req.from_index, action_req.to_index
            if f is None or t is None or f == t or not (0 <= f < len(room.queue) and 0 <= t < len(room.queue)):
                return None, None
            item = room.queue.pop(f)
            room.queue.insert(t, item)
            cur = room.current_index
            if cur == f:
                room.current_index = t
            elif f < cur <= t:
                room.current_index = cur - 1
            elif t <= cur < f:
                room.current_index = cur + 1
            if not room.is_shuffle:
                room.pre_shuffle_track_ids = [tr.id for tr in room.queue]
            room.seq += 1
        elif action == "remove_queue":
            idx = action_req.index
            if idx is None or not (0 <= idx < len(room.queue)):
                return None, None
            removed = room.queue.pop(idx)
            if removed.id in room.pre_shuffle_track_ids:
                room.pre_shuffle_track_ids.remove(removed.id)
            if not room.queue:
                self._apply_host_state_locked(room, HostStatePayload(queue=[]))
            elif idx < room.current_index:
                room.current_index -= 1
                room.seq += 1
            elif idx == room.current_index:
                next_idx = min(idx, len(room.queue) - 1)
                self._apply_host_state_locked(
                    room,
                    HostStatePayload(
                        current_index=next_idx,
                        position_ms=0,
                        is_playing=room.is_playing,
                        barrier=room.is_playing,
                    ),
                )
            else:
                room.seq += 1
        elif action == "toggle_shuffle":
            if len(room.queue) <= 1:
                room.is_shuffle = not room.is_shuffle
            elif not room.is_shuffle:
                room.pre_shuffle_track_ids = [tr.id for tr in room.queue]
                cur_tr = room.queue[room.current_index]
                rest = [tr for i, tr in enumerate(room.queue) if i != room.current_index]
                random.shuffle(rest)
                room.queue = [cur_tr] + rest
                room.current_index = 0
                room.is_shuffle = True
            else:
                cur_tr = room.queue[room.current_index]
                if room.pre_shuffle_track_ids:
                    by_id: dict[str, deque[PlaybackTrackIn]] = {}
                    for tr in room.queue:
                        by_id.setdefault(tr.id, deque()).append(tr)
                    restored: list[PlaybackTrackIn] = []
                    for tid in room.pre_shuffle_track_ids:
                        dq = by_id.get(tid)
                        if dq:
                            restored.append(dq.popleft())
                    for dq in by_id.values():
                        restored.extend(dq)
                    room.queue = restored
                    room.current_index = next(
                        (i for i, tr in enumerate(room.queue) if tr is cur_tr),
                        next((i for i, tr in enumerate(room.queue) if tr.id == cur_tr.id), 0),
                    )
                room.is_shuffle = False
            room.seq += 1
        elif action == "shuffle_queue":
            if len(room.queue) > 1:
                if not room.is_shuffle:
                    room.pre_shuffle_track_ids = [tr.id for tr in room.queue]
                cur_tr = room.queue[room.current_index]
                rest = [tr for i, tr in enumerate(room.queue) if i != room.current_index]
                random.shuffle(rest)
                room.queue = [cur_tr] + rest
                room.current_index = 0
            room.is_shuffle = True
            room.seq += 1
        elif action == "reverse_queue":
            if len(room.queue) > 1:
                room.queue = list(reversed(room.queue))
                room.current_index = len(room.queue) - 1 - room.current_index
                if not room.is_shuffle and room.pre_shuffle_track_ids:
                    room.pre_shuffle_track_ids = list(reversed(room.pre_shuffle_track_ids))
            room.seq += 1
        elif action == "cycle_repeat":
            if action_req.repeat_mode is not None:
                room.repeat_mode = action_req.repeat_mode
            else:
                next_mode: dict[str, Literal["OFF", "ALL", "ONE"]] = {
                    "OFF": "ALL",
                    "ALL": "ONE",
                    "ONE": "OFF",
                }
                room.repeat_mode = next_mode.get(room.repeat_mode, "OFF")
            room.seq += 1

        return (
            room.snapshot_dict(
                event="remote_queue_edited",
                event_actor=actor_name,
                event_actor_device_id=actor_dev,
            ),
            None,
        )

    def _apply_host_state_locked(self, room: Room, payload: HostStatePayload) -> None:
        ts = now_ms()
        if payload.include_crate or payload.crate is not None:
            room.crate = payload.crate
        if payload.queue is not None:
            room.queue = list(payload.queue)
            if not room.queue:
                room.current_index = 0
            elif room.current_index >= len(room.queue):
                room.current_index = len(room.queue) - 1
        if payload.current_index is not None:
            if not room.queue:
                room.current_index = 0
            else:
                room.current_index = min(payload.current_index, len(room.queue) - 1)
        if payload.repeat_mode is not None:
            room.repeat_mode = payload.repeat_mode
        if payload.is_shuffle is not None:
            room.is_shuffle = payload.is_shuffle

        if not room.queue:
            if room.barrier_task is not None:
                room.barrier_task.cancel()
                room.barrier_task = None
            room.status = "IDLE"
            room.is_playing = False
            room.anchor_position_ms = 0
            room.anchor_server_ms = ts
            room.barrier_deadline_ms = None
            room.seq += 1
            return

        if payload.is_playing is False:
            if room.barrier_task is not None:
                room.barrier_task.cancel()
                room.barrier_task = None
            if payload.position_ms is not None:
                room.anchor_position_ms = payload.position_ms
            else:
                room.anchor_position_ms = room.current_position_ms(ts)
            room.anchor_server_ms = ts
            room.barrier_deadline_ms = None
            room.is_playing = False
            room.status = "PAUSED"
        elif payload.is_playing is True:
            pos = payload.position_ms if payload.position_ms is not None else room.current_position_ms(ts)
            online_count = len(room.online_participants())
            if payload.barrier and online_count > 1:
                if room.barrier_task is not None:
                    room.barrier_task.cancel()
                room.sync_seq += 1
                room.status = "PREPARING"
                room.is_playing = False
                room.anchor_position_ms = pos
                room.barrier_deadline_ms = ts + self.barrier_timeout_ms
                room.anchor_server_ms = room.barrier_deadline_ms
                for p in room.participants.values():
                    p.ready_sync_seq = 0
                room.barrier_task = asyncio.create_task(self._run_barrier_timeout(room.code, room.sync_seq))
            else:
                if room.barrier_task is not None:
                    room.barrier_task.cancel()
                    room.barrier_task = None
                room.sync_seq += 1
                room.status = "PLAYING"
                room.is_playing = True
                room.anchor_position_ms = pos
                room.anchor_server_ms = ts
                room.barrier_deadline_ms = None
        elif payload.position_ms is not None:
            room.anchor_position_ms = payload.position_ms
            room.anchor_server_ms = ts

        room.seq += 1


def render_room_landing_html(code: str, info: RoomInfoResponse) -> str:
    safe_code = html.escape(normalize_room_code(code))
    deep_link = f"platter://room/{safe_code}"
    if info.exists:
        host = html.escape(info.host_nickname or "Host")
        headline = f"Комната {safe_code}"
        sub = f"Хост: {host} • Слушают: {info.participant_count}"
        cta = f'<a class="btn" href="{deep_link}">Открыть в Platter</a>'
    else:
        headline = f"Комната {safe_code} не найдена"
        sub = "Возможно, хост уже завершил совместное прослушивание или код введён с ошибкой."
        cta = '<a class="btn muted" href="platter://open">Открыть Platter</a>'

    return f"""<!doctype html>
<html lang="ru">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>Platter — {headline}</title>
  <style>
    :root {{ color-scheme: dark; }}
    body {{
      margin: 0; min-height: 100vh; display: flex; align-items: center; justify-content: center;
      background: radial-gradient(circle at top, #351b14 0%, #100e0d 65%);
      color: #f7efe8; font-family: system-ui, -apple-system, sans-serif; padding: 24px;
    }}
    .card {{
      width: 100%; max-width: 390px; padding: 28px 24px; border-radius: 28px;
      background: rgba(255,255,255,0.08); border: 1px solid rgba(255,255,255,0.16);
      backdrop-filter: blur(22px); text-align: center; box-shadow: 0 24px 60px rgba(0,0,0,0.45);
    }}
    .badge {{ display:inline-block; padding:6px 12px; border-radius:999px; font-size:12px;
      letter-spacing:0.08em; text-transform:uppercase; background:rgba(255,140,82,0.18); color:#ffb286; }}
    h1 {{ margin: 14px 0 8px; font-size: 26px; font-weight: 700; }}
    p {{ margin: 0 0 20px; color: rgba(247,239,232,0.74); font-size: 15px; line-height: 1.45; }}
    .code {{ font-family: ui-monospace, monospace; font-size: 30px; font-weight: 800; letter-spacing: 0.22em;
      padding: 14px 16px; border-radius: 18px; background: rgba(0,0,0,0.28); margin-bottom: 20px; }}
    .btn {{ display:block; padding: 14px 18px; border-radius: 16px; background: #ff7a45; color: #160c07;
      font-weight: 700; font-size: 16px; text-decoration: none; }}
    .btn.muted {{ background: rgba(255,255,255,0.14); color: #f7efe8; }}
  </style>
</head>
<body>
  <div class="card">
    <div class="badge">Platter Listening Room</div>
    <h1>{headline}</h1>
    <p>{sub}</p>
    <div class="code">{safe_code}</div>
    {cta}
  </div>
  <script>
    {"setTimeout(function(){ window.location.href = '" + deep_link + "'; }, 120);" if info.exists else ""}
  </script>
</body>
</html>"""
