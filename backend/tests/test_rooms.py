from __future__ import annotations

import asyncio
import sys
import types
from datetime import datetime, timezone

if "asyncpg" not in sys.modules:
    _mock_asyncpg = types.ModuleType("asyncpg")
    _mock_asyncpg.Pool = object  # type: ignore[attr-defined]
    sys.modules["asyncpg"] = _mock_asyncpg

import pytest
from fastapi.testclient import TestClient
from pydantic import ValidationError
from starlette.websockets import WebSocketDisconnect

from app.auth import issue_jwt
from app.main import app
from app.models import PlaybackTrackIn, RoomCreateRequest, RoomPlaybackSnapshotIn
from app.rate_limit import auth_ip_limiter, read_uid_limiter, write_ip_limiter, write_uid_limiter
from app.rooms import RoomManager


def _track(tid: str = "1001", title: str = "Song A") -> PlaybackTrackIn:
    return PlaybackTrackIn(id=tid, album_id="5001", title=title, artists="Artist", duration_ms=180_000)


def _jwt(uid: int) -> str:
    now_sec = int(datetime.now(timezone.utc).timestamp())
    tok, _ = issue_jwt(uid, secret="s" * 64, now_sec=now_sec)
    return tok


def _clear_limiters() -> None:
    for lim in (auth_ip_limiter, write_ip_limiter, write_uid_limiter, read_uid_limiter):
        lim._hits.clear()


class _DummyPool:
    async def close(self) -> None:
        pass


@pytest.fixture
def room_client(monkeypatch: pytest.MonkeyPatch):
    monkeypatch.setenv("JWT_SECRET", "s" * 64)
    _clear_limiters()

    async def _fake_pool():
        return _DummyPool()

    monkeypatch.setattr("app.main.create_db_pool", _fake_pool)
    app.state.rooms = RoomManager(host_disconnect_grace_sec=0.15, barrier_timeout_ms=80, guest_disconnect_grace_sec=0.1)
    with TestClient(app) as client:
        yield client


def _recv_until(ws, predicate, limit: int = 8) -> dict:
    for _ in range(limit):
        data = ws.receive_json()
        if predicate(data):
            return data
    raise AssertionError("did not receive expected websocket message")


def test_local_tracks_rejected_in_room_snapshot() -> None:
    with pytest.raises(ValidationError):
        RoomPlaybackSnapshotIn(queue=[PlaybackTrackIn(id="local_42", title="Local File")])


def test_long_track_and_artist_metadata_accepted_without_length_error() -> None:
    long_title = "T" * 700
    long_artists = "A" * 700
    tr = PlaybackTrackIn(
        id="99999",
        title=long_title,
        artists=long_artists,
        album_title="B" * 700,
        artist_refs=[{"id": i + 1, "name": "N" * 300} for i in range(30)],  # type: ignore[arg-type]
    )
    assert len(tr.title) == 512
    assert len(tr.artists) == 512
    assert len(tr.album_title or "") == 512
    assert len(tr.artist_refs) == 25
    assert len(tr.artist_refs[0].name) == 240


def test_same_uid_two_devices_barrier_and_guest_queue(room_client: TestClient) -> None:
    uid = 777123
    hdr = {"Authorization": f"Bearer {_jwt(uid)}"}
    res = room_client.post(
        "/v1/rooms",
        headers=hdr,
        json=RoomCreateRequest(
            device_id="dev-host",
            nickname="HostPhone",
            allow_guests_queue=False,
            initial_playback=RoomPlaybackSnapshotIn(queue=[_track("101", "Intro")], current_index=0, is_playing=False),
        ).model_dump(),
    )
    assert res.status_code == 200
    body = res.json()
    code = body["code"]
    assert body["deep_link"] == f"platter://room/{code}"

    page = room_client.get(f"/r/{code}")
    assert page.status_code == 200
    assert f"platter://room/{code}" in page.text

    with (
        room_client.websocket_connect(f"/v1/rooms/{code}/ws?device_id=dev-host&nickname=HostPhone", headers=hdr) as ws_host,
        room_client.websocket_connect(f"/v1/rooms/{code}/ws?device_id=dev-guest&nickname=Tablet", headers=hdr) as ws_guest,
    ):
        state = _recv_until(ws_host, lambda d: d.get("type") == "room_state" and len(d.get("participants", [])) == 2)
        _recv_until(ws_guest, lambda d: d.get("type") == "room_state" and len(d.get("participants", [])) == 2)
        ids = {p["device_id"]: p for p in state["participants"]}
        assert ids["dev-host"]["is_host"] is True
        assert ids["dev-guest"]["is_host"] is False

        # Ping/pong clock sync
        ws_guest.send_json({"type": "ping", "client_send_ms": 12345})
        pong = _recv_until(ws_guest, lambda d: d.get("type") == "pong")
        assert pong["client_send_ms"] == 12345
        assert pong["server_now_ms"] > 0

        # Non-host cannot trigger playback or enqueue before host enables it
        ws_guest.send_json({"type": "host_state", "is_playing": True})
        err = _recv_until(ws_guest, lambda d: d.get("type") == "error")
        assert err["code"] == "not_host"

        ws_guest.send_json({"type": "guest_enqueue", "track": _track("202", "NextSong").model_dump(), "mode": "next"})
        err_q = _recv_until(ws_guest, lambda d: d.get("type") == "error")
        assert err_q["code"] == "queue_forbidden"

        # Enable guest queue & enqueue track
        ws_host.send_json({"type": "set_allow_guests_queue", "enabled": True})
        _recv_until(ws_guest, lambda d: d.get("type") == "room_state" and d.get("allow_guests_queue") is True)
        ws_guest.send_json({"type": "guest_enqueue", "track": _track("202", "NextSong").model_dump(), "mode": "next"})
        q_state = _recv_until(ws_host, lambda d: d.get("type") == "room_state" and len(d.get("queue", [])) == 2)
        assert [t["id"] for t in q_state["queue"]] == ["101", "202"]

        # Wait-ready barrier: host plays with barrier=True -> PREPARING -> both ready -> PLAYING
        ws_host.send_json({"type": "host_state", "current_index": 1, "position_ms": 0, "is_playing": True, "barrier": True})
        prep_host = _recv_until(ws_host, lambda d: d.get("type") == "room_state" and d.get("status") == "PREPARING")
        prep_guest = _recv_until(ws_guest, lambda d: d.get("type") == "room_state" and d.get("status") == "PREPARING")
        s_seq = prep_host["sync_seq"]
        assert prep_guest["sync_seq"] == s_seq
        assert prep_host["is_playing"] is False

        ws_host.send_json({"type": "client_ready", "sync_seq": s_seq})
        ws_guest.send_json({"type": "client_ready", "sync_seq": s_seq})
        started = _recv_until(ws_guest, lambda d: d.get("type") == "room_state" and d.get("event") == "start_playback")
        assert started["status"] == "PLAYING"
        assert started["is_playing"] is True
        assert started["current_index"] == 1


def test_host_transfer_and_no_auto_handoff_on_leave(room_client: TestClient) -> None:
    client = room_client

    h_hdr = {"Authorization": f"Bearer {_jwt(111)}"}
    g_hdr = {"Authorization": f"Bearer {_jwt(222)}"}
    code = client.post(
        "/v1/rooms",
        headers=h_hdr,
        json={"device_id": "d-host", "nickname": "Dima"},
    ).json()["code"]

    with (
        client.websocket_connect(f"/v1/rooms/{code}/ws?device_id=d-host&nickname=Dima", headers=h_hdr) as ws_host,
        client.websocket_connect(f"/v1/rooms/{code}/ws?device_id=d-guest&nickname=Max", headers=g_hdr) as ws_guest,
    ):
        _recv_until(ws_host, lambda d: d.get("type") == "room_state" and len(d.get("participants", [])) == 2)
        _recv_until(ws_guest, lambda d: d.get("type") == "room_state" and len(d.get("participants", [])) == 2)

        # Manual host transfer -> d-guest becomes host, d-host leaves cleanly without closing room
        ws_host.send_json({"type": "transfer_host", "target_device_id": "d-guest"})
        transferred = _recv_until(ws_guest, lambda d: d.get("type") == "room_state" and d.get("host_device_id") == "d-guest")
        assert transferred["event"] == "host_transferred"

        ws_host.send_json({"type": "leave"})
        _recv_until(ws_guest, lambda d: d.get("type") == "room_state" and len(d.get("participants", [])) == 1)
        assert app.state.rooms.get_room(code) is not None

        # New host explicitly leaves -> room immediately closes for everyone
        ws_guest.send_json({"type": "leave"})
        closed = _recv_until(ws_guest, lambda d: d.get("type") == "room_closed")
        assert closed["reason"] == "host_left"
        assert app.state.rooms.get_room(code) is None
        assert client.get(f"/r/{code}").status_code == 404


@pytest.mark.asyncio
async def test_host_disconnect_grace_timeout_closes_room_without_auto_handoff() -> None:
    mgr = RoomManager(host_disconnect_grace_sec=0.05, barrier_timeout_ms=40)
    res = await mgr.create_room(
        100,
        RoomCreateRequest(
            device_id="host-dev",
            nickname="Host",
            initial_playback=RoomPlaybackSnapshotIn(queue=[_track("1", "T1")], is_playing=True),
        ),
    )
    code = res.code

    class _DummyWs:
        def __init__(self) -> None:
            self.sent: list[str] = []
            self.closed: tuple[int, str] | None = None

        async def send_text(self, text: str) -> None:
            self.sent.append(text)

        async def close(self, code: int = 1000, reason: str = "") -> None:
            self.closed = (code, reason)

    ws_host = _DummyWs()
    ws_guest = _DummyWs()
    await mgr.connect_participant(code, 100, "host-dev", "Host", ws_host)  # type: ignore[arg-type]
    await mgr.connect_participant(code, 200, "guest-dev", "Guest", ws_guest)  # type: ignore[arg-type]

    # Unexpected host disconnect pauses playback & starts short 50ms grace countdown
    await mgr.disconnect_participant(code, "host-dev", ws_host)  # type: ignore[arg-type]
    room = mgr.get_room(code)
    assert room is not None
    assert room.host_offline is True
    assert room.is_playing is False
    assert room.host_device_id == "host-dev"

    await asyncio.sleep(0.1)
    assert mgr.get_room(code) is None
    assert ws_guest.closed is not None and ws_guest.closed[0] == 4410


@pytest.mark.asyncio
async def test_barrier_timeout_starts_playback_without_hanging() -> None:
    mgr = RoomManager(host_disconnect_grace_sec=1.0, barrier_timeout_ms=50)
    res = await mgr.create_room(
        100,
        RoomCreateRequest(
            device_id="host-dev",
            nickname="Host",
            initial_playback=RoomPlaybackSnapshotIn(queue=[_track("1", "T1")], is_playing=False),
        ),
    )
    code = res.code

    class _DummyWs:
        def __init__(self) -> None:
            self.sent: list[str] = []

        async def send_text(self, text: str) -> None:
            self.sent.append(text)

        async def close(self, code: int = 1000, reason: str = "") -> None:
            pass

    ws_host = _DummyWs()
    ws_guest = _DummyWs()
    await mgr.connect_participant(code, 100, "host-dev", "Host", ws_host)  # type: ignore[arg-type]
    await mgr.connect_participant(code, 200, "guest-dev", "Guest", ws_guest)  # type: ignore[arg-type]

    # Host triggers barrier playback, neither/only host acks -> deadline releases playback anyway
    await mgr.handle_ws_message(
        code,
        "host-dev",
        ws_host,  # type: ignore[arg-type]
        '{"type":"host_state","position_ms":0,"is_playing":true,"barrier":true}',
    )
    room = mgr.get_room(code)
    assert room is not None
    assert room.status == "PREPARING"
    await asyncio.sleep(0.1)
    assert room.status == "PLAYING"
    assert room.is_playing is True
    assert any('"event":"start_playback"' in msg for msg in ws_guest.sent)
    await mgr.close_all()


def test_granular_permissions_overrides_persist_and_remote_actions(room_client: TestClient) -> None:
    h_hdr = {"Authorization": f"Bearer {_jwt(101)}"}
    g_hdr = {"Authorization": f"Bearer {_jwt(202)}"}
    res = room_client.post(
        "/v1/rooms",
        headers=h_hdr,
        json={
            "device_id": "d-host",
            "nickname": "Host",
            "guest_permissions": {
                "enqueue": True,
                "playback": False,
                "skip": False,
                "edit_queue": False,
                "change_source": False,
            },
            "initial_playback": RoomPlaybackSnapshotIn(
                queue=[_track("1", "One"), _track("2", "Two"), _track("3", "Three")],
                current_index=0,
                is_playing=False,
            ).model_dump(),
        },
    )
    assert res.status_code == 200
    body = res.json()
    code = body["code"]
    assert body["allow_guests_queue"] is True
    assert body["guest_permissions"]["enqueue"] is True

    with (
        room_client.websocket_connect(f"/v1/rooms/{code}/ws?device_id=d-host&nickname=Host", headers=h_hdr) as ws_host,
        room_client.websocket_connect(f"/v1/rooms/{code}/ws?device_id=d-guest&nickname=Lena", headers=g_hdr) as ws_guest,
    ):
        _recv_until(ws_host, lambda d: d.get("type") == "room_state" and len(d.get("participants", [])) == 2)
        _recv_until(ws_guest, lambda d: d.get("type") == "room_state" and len(d.get("participants", [])) == 2)

        # Missing playback permission -> denied
        ws_guest.send_json({"type": "room_action", "action": "play"})
        err = _recv_until(ws_guest, lambda d: d.get("type") == "error")
        assert err["code"] == "permission_denied"

        # Non-host cannot modify room or participant permissions
        ws_guest.send_json({
            "type": "set_guest_permissions",
            "guest_permissions": {"enqueue": True, "playback": True, "skip": True, "edit_queue": True, "change_source": True},
        })
        err2 = _recv_until(ws_guest, lambda d: d.get("type") == "error")
        assert err2["code"] == "not_host"

        # Host grants Lena playback/skip/edit_queue/change_source while explicitly denying enqueue (overriding room default!)
        ws_host.send_json({
            "type": "set_participant_permissions",
            "target_device_id": "d-guest",
            "overrides": {
                "enqueue": False,
                "playback": True,
                "skip": True,
                "edit_queue": True,
                "change_source": True,
            },
        })
        upd = _recv_until(
            ws_guest,
            lambda d: d.get("type") == "room_state" and d.get("event") == "participant_permissions_updated",
        )
        assert upd["event_target_device_id"] == "d-guest"
        guest_entry = next(p for p in upd["participants"] if p["device_id"] == "d-guest")
        assert guest_entry["permissions"] == {
            "enqueue": False,
            "playback": True,
            "skip": True,
            "edit_queue": True,
            "change_source": True,
        }

        # Denied enqueue override blocks guest_enqueue despite room default allow_guests_queue=True
        ws_guest.send_json({"type": "guest_enqueue", "track": _track("9", "Blocked").model_dump(), "mode": "end"})
        q_err = _recv_until(ws_guest, lambda d: d.get("type") == "error")
        assert q_err["code"] == "queue_forbidden"

        # Playback, seek, move_queue, skip, repeat, source change all work for authorized guest
        ws_guest.send_json({"type": "room_action", "action": "play"})
        st_play = _recv_until(ws_host, lambda d: d.get("type") == "room_state" and d.get("event") == "remote_playback")
        assert st_play["is_playing"] is True
        assert st_play["event_actor_device_id"] == "d-guest"

        ws_guest.send_json({"type": "room_action", "action": "seek", "position_ms": 42000})
        st_seek = _recv_until(ws_host, lambda d: d.get("type") == "room_state" and d.get("anchor_position_ms") == 42000)
        assert st_seek["is_playing"] is True

        ws_guest.send_json({"type": "room_action", "action": "move_queue", "from_index": 2, "to_index": 1})
        st_mv = _recv_until(ws_host, lambda d: d.get("type") == "room_state" and d.get("event") == "remote_queue_edited")
        assert [t["id"] for t in st_mv["queue"]] == ["1", "3", "2"]

        ws_guest.send_json({"type": "room_action", "action": "skip_next"})
        st_skip = _recv_until(ws_guest, lambda d: d.get("type") == "room_state" and d.get("event") == "remote_skip")
        assert st_skip["current_index"] == 1

        ws_guest.send_json({
            "type": "room_action",
            "action": "set_source",
            "crate": {"id": "alb_77", "type": "ALBUM", "title": "Guest Album", "subtitle": "Band", "track_count": 1},
            "queue": [_track("777", "Fresh Track").model_dump()],
            "current_index": 0,
        })
        st_src = _recv_until(ws_host, lambda d: d.get("type") == "room_state" and d.get("event") == "source_changed")
        assert st_src["event_detail"] == "Guest Album"
        assert [t["id"] for t in st_src["queue"]] == ["777"]

    # Rejoin with same device_id: overrides persist for the lifetime of the room
    with room_client.websocket_connect(f"/v1/rooms/{code}/ws?device_id=d-guest&nickname=Lena", headers=g_hdr) as ws_rejoin:
        st_rejoin = _recv_until(ws_rejoin, lambda d: d.get("type") == "room_state")
        guest_after = next(p for p in st_rejoin["participants"] if p["device_id"] == "d-guest")
        assert guest_after["overrides"]["enqueue"] is False
        assert guest_after["permissions"]["playback"] is True


def test_playback_ws_relay_and_late_join(room_client: TestClient) -> None:
    hdr = {"Authorization": f"Bearer {_jwt(888111)}"}
    with (
        room_client.websocket_connect(
            "/v1/playback/ws?device_id=dev-phone&device_name=Pixel&device_type=ANDROID",
            headers=hdr,
        ) as ws_phone,
        room_client.websocket_connect(
            "/v1/playback/ws?device_id=dev-desktop&device_name=LinuxBox&device_type=DESKTOP",
            headers=hdr,
        ) as ws_desktop,
    ):
        ws_phone.send_json({
            "type": "publish",
            "paused": False,
            "progress_ms": 15000,
            "duration_ms": 180000,
            "current_index": 0,
            "repeat_mode": "ALL",
            "crate": {"id": "pl_1_3", "type": "USER_PLAYLIST", "title": "Mix"},
            "queue": [_track("501", "First").model_dump()],
        })

        relayed = ws_desktop.receive_json()
        assert relayed["type"] == "remote_state"
        assert relayed["device_id"] == "dev-phone"
        assert relayed["device_name"] == "Pixel"
        assert relayed["paused"] is False
        assert relayed["progress_ms"] == 15000
        assert relayed["current_index"] == 0
        assert [t["id"] for t in relayed["queue"]] == ["501"]

        # Publisher must not receive its own broadcast echo; ping replies directly with pong
        ws_phone.send_json({"type": "ping"})
        pong = ws_phone.receive_json()
        assert pong["type"] == "pong"

    # Late-joining third device receives cached active playback snapshot on connect
    with room_client.websocket_connect(
        "/v1/playback/ws?device_id=dev-tablet&device_name=Tab&device_type=ANDROID",
        headers=hdr,
    ) as ws_tablet:
        snap = ws_tablet.receive_json()
        assert snap["type"] == "remote_state"
        assert snap["device_id"] == "dev-phone"
        assert snap["elapsed_ms"] >= 0
        assert snap["crate"]["id"] == "pl_1_3"
        assert snap["queue"][0]["id"] == "501"


def test_different_uid_cannot_hijack_host_device_id(room_client: TestClient) -> None:
    host_hdr = {"Authorization": f"Bearer {_jwt(1111)}"}
    attacker_hdr = {"Authorization": f"Bearer {_jwt(9999)}"}
    code = room_client.post(
        "/v1/rooms",
        headers=host_hdr,
        json={"device_id": "host-dev", "nickname": "Owner"},
    ).json()["code"]

    with room_client.websocket_connect(f"/v1/rooms/{code}/ws?device_id=host-dev&nickname=Owner", headers=host_hdr) as ws_host:
        _recv_until(ws_host, lambda d: d.get("type") == "room_state")
        with pytest.raises(WebSocketDisconnect) as exc_info:
            with room_client.websocket_connect(
                f"/v1/rooms/{code}/ws?device_id=host-dev&nickname=Attacker",
                headers=attacker_hdr,
            ) as ws_attacker:
                ws_attacker.receive_json()
        assert exc_info.value.code == 4403
        # Original host remains connected and controls the room
        ws_host.send_json({"type": "ping", "client_send_ms": 55})
        pong = _recv_until(ws_host, lambda d: d.get("type") == "pong")
        assert pong["client_send_ms"] == 55


@pytest.mark.asyncio
async def test_playback_sync_hub_validates_bounds_and_prunes_stale(monkeypatch: pytest.MonkeyPatch) -> None:
    from app.playback_sync import UserPlaybackSyncHub

    hub = UserPlaybackSyncHub()

    class _DummyWs:
        def __init__(self) -> None:
            self.sent: list[str] = []

        async def send_text(self, text: str) -> None:
            self.sent.append(text)

        async def close(self, code: int = 1000, reason: str = "") -> None:
            pass

    ws_a = _DummyWs()
    ws_b = _DummyWs()
    await hub.connect(1, "dev-a", "A", "ANDROID", ws_a)  # type: ignore[arg-type]
    await hub.connect(1, "dev-b", "B", "DESKTOP", ws_b)  # type: ignore[arg-type]

    # Malformed int should be ignored without crashing
    await hub.handle_message(
        1,
        "dev-a",
        "A",
        "ANDROID",
        ws_a,  # type: ignore[arg-type]
        '{"type":"publish","progress_ms":"not-an-int","crate":{"id":"c1"},"queue":[{"id":"1"}]}',
    )
    assert ws_b.sent == []

    # Queue > 80 items should clamp current_index to <= 79 after truncation
    big_queue = [{"id": str(i)} for i in range(95)]
    await hub.handle_message(
        1,
        "dev-a",
        "A",
        "ANDROID",
        ws_a,  # type: ignore[arg-type]
        '{"type":"publish","progress_ms":100,"duration_ms":200,"current_index":90,"crate":{"id":"c1"},"queue":'
        + __import__("json").dumps(big_queue)
        + "}",
    )
    assert len(ws_b.sent) == 1
    relayed = __import__("json").loads(ws_b.sent[0])
    assert len(relayed["queue"]) == 80
    assert relayed["current_index"] == 79

    # Stale _latest entries older than STALE_MS are pruned on subsequent publish/connect
    hub._latest[1].published_server_ms = 1
    ws_c = _DummyWs()
    await hub.connect(2, "dev-c", "C", "ANDROID", ws_c)  # type: ignore[arg-type]
    assert 1 not in hub._latest


def test_room_shuffle_queue_and_reverse_queue_actions(room_client: TestClient) -> None:
    uid = 888999
    headers = {"Authorization": f"Bearer {_jwt(uid)}"}
    init_snap = RoomPlaybackSnapshotIn(
        queue=[_track("1", "A"), _track("2", "B"), _track("3", "C"), _track("4", "D")],
        current_index=1,
    )
    resp = room_client.post(
        "/v1/rooms",
        headers=headers,
        json={
            "device_id": "host-dev",
            "nickname": "Host",
            "guest_permissions": {"edit_queue": True},
            "initial_playback": init_snap.model_dump(mode="json"),
        },
    )
    assert resp.status_code == 200
    code = resp.json()["code"]

    with room_client.websocket_connect(
        f"/v1/rooms/{code}/ws?device_id=guest-1&nickname=Guest",
        headers=headers,
    ) as ws:
        _recv_until(ws, lambda m: m.get("type") == "room_state")
        ws.send_json({"type": "room_action", "action": "reverse_queue"})
        rev_msg = _recv_until(ws, lambda m: m.get("type") == "room_state" and m.get("event") == "remote_queue_edited")
        assert [t["id"] for t in rev_msg["queue"]] == ["4", "3", "2", "1"]
        assert rev_msg["current_index"] == 2  # len - 1 - 1 == 2 ("2")

        ws.send_json({"type": "room_action", "action": "shuffle_queue"})
        shuf_msg = _recv_until(ws, lambda m: m.get("type") == "room_state" and m.get("event") == "remote_queue_edited")
        assert shuf_msg["is_shuffle"] is True
        assert shuf_msg["current_index"] == 0
        assert shuf_msg["queue"][0]["id"] == "2"
        assert sorted(t["id"] for t in shuf_msg["queue"]) == ["1", "2", "3", "4"]


def test_clean_nickname_and_duplicate_unshuffle(room_client: TestClient) -> None:
    from app.rooms import clean_nickname

    assert clean_nickname("Dima  Petrov\x00", 1234) == "Dima  Petrov"

    uid = 889001
    headers = {"Authorization": f"Bearer {_jwt(uid)}"}
    init_snap = RoomPlaybackSnapshotIn(
        queue=[_track("1", "A1"), _track("2", "B"), _track("1", "A2")],
        current_index=0,
    )
    resp = room_client.post(
        "/v1/rooms",
        headers=headers,
        json={
            "device_id": "host-dev",
            "nickname": "Host",
            "initial_playback": init_snap.model_dump(mode="json"),
        },
    )
    assert resp.status_code == 200
    code = resp.json()["code"]
    with room_client.websocket_connect(
        f"/v1/rooms/{code}/ws?device_id=host-dev&nickname=Host",
        headers=headers,
    ) as ws:
        _recv_until(ws, lambda m: m.get("type") == "room_state")
        ws.send_json({"type": "room_action", "action": "toggle_shuffle"})
        _recv_until(ws, lambda m: m.get("type") == "room_state" and m.get("is_shuffle") is True)
        ws.send_json({"type": "room_action", "action": "toggle_shuffle"})
        unshuffled = _recv_until(
            ws, lambda m: m.get("type") == "room_state" and m.get("event") == "remote_queue_edited" and m.get("is_shuffle") is False
        )
        assert [t["id"] for t in unshuffled["queue"]] == ["1", "2", "1"]


def test_ws_rejects_unauthenticated_and_rate_limited_before_accept(
    room_client: TestClient,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    from starlette.testclient import WebSocketDenialResponse
    import app.main as main_mod

    with pytest.raises(WebSocketDenialResponse) as exc_unauth:
        with room_client.websocket_connect("/v1/playback/ws?device_id=dev-1"):
            pass
    assert exc_unauth.value.status_code == 401

    with pytest.raises(WebSocketDenialResponse) as exc_room_unauth:
        with room_client.websocket_connect("/v1/rooms/ABCDEF/ws?device_id=dev-1"):
            pass
    assert exc_room_unauth.value.status_code == 401

    monkeypatch.setattr(main_mod, "_check_ws_rate_limit", lambda _ws: False)
    hdr = {"Authorization": f"Bearer {_jwt(777001)}"}
    with pytest.raises(WebSocketDenialResponse) as exc_rl:
        with room_client.websocket_connect("/v1/playback/ws?device_id=dev-1", headers=hdr):
            pass
    assert exc_rl.value.status_code == 429
