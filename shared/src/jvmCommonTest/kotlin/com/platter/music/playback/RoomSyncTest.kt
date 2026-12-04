package com.platter.music.playback

import com.platter.music.data.api.RoomStateWireResponse
import com.platter.music.domain.model.Track
import com.platter.music.ui.components.RoomQrCodec
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomSyncTest {
    private fun track(id: String, durationMs: Long = 180_000L) = Track(
        id = id,
        title = "Track $id",
        artists = "Artist",
        durationMs = durationMs,
    )

    @Test
    fun parseRoomCodeInput_handlesRawCodesDeepLinksAndShareText() {
        assertEquals("AB23CD", RoomSyncRules.parseRoomCodeInput("ab23cd"))
        assertEquals("ZX78QP", RoomSyncRules.parseRoomCodeInput("  platter://room/zx78qp?ref=share "))
        assertEquals("MK45TN", RoomSyncRules.parseRoomCodeInput("https://platter.dmitry.dprits.ru:8443/r/mk45tn"))
        assertEquals(
            "HN92WR",
            RoomSyncRules.parseRoomCodeInput("Заходи в комнату https://platter.dmitry.dprits.ru:8443/r/hn92wr"),
        )
        assertNull(RoomSyncRules.parseRoomCodeInput("short"))
        assertNull(RoomSyncRules.parseRoomCodeInput(""))
    }

    @Test
    fun clockSyncTracker_ignoresSpikesAndComputesExpectedPosition() {
        val tracker = ClockSyncTracker()
        // RTT = 40ms, midpoint = 1020, server = 6020 -> offset = +5000ms
        assertEquals(5_000L, tracker.recordSample(clientSendMs = 1_000L, clientRecvMs = 1_040L, serverNowMs = 6_020L))
        assertEquals(5_000L, tracker.recordSample(clientSendMs = 2_000L, clientRecvMs = 2_040L, serverNowMs = 7_020L))
        // Outlier RTT 1800ms should be ignored cleanly
        assertEquals(5_000L, tracker.recordSample(clientSendMs = 3_000L, clientRecvMs = 4_800L, serverNowMs = 12_000L))
        assertEquals(15_000L, tracker.serverToLocalTimeMs(20_000L))

        val expected = RoomSyncRules.expectedPositionMs(
            anchorPosMs = 30_000L,
            anchorServerMs = 15_000L,
            status = RoomPlaybackStatus.PLAYING,
            isPlaying = true,
            durationMs = 180_000L,
            localNowMs = 12_500L, // + offset 5000 = 17_500 server ms -> +2500ms elapsed
            clockOffsetMs = tracker.offsetMs,
        )
        assertEquals(32_500L, expected)
    }

    @Test
    fun evaluateDriftAction_respectsThresholdsAndHysteresis() {
        assertEquals(
            DriftAction.Normal,
            RoomSyncRules.evaluateDriftAction(expectedPosMs = 10_000L, actualPosMs = 9_850L, currentSpeed = 1.0f),
        )
        assertEquals(
            DriftAction.AdjustSpeed(RoomSyncRules.SPEED_CATCH_UP),
            RoomSyncRules.evaluateDriftAction(expectedPosMs = 10_000L, actualPosMs = 9_700L, currentSpeed = 1.0f),
        )
        assertEquals(
            DriftAction.AdjustSpeed(RoomSyncRules.SPEED_SLOW_DOWN),
            RoomSyncRules.evaluateDriftAction(expectedPosMs = 10_000L, actualPosMs = 10_320L, currentSpeed = 1.0f),
        )
        // Hysteresis keeps adjusting until inside 90ms window
        assertEquals(
            DriftAction.AdjustSpeed(RoomSyncRules.SPEED_CATCH_UP),
            RoomSyncRules.evaluateDriftAction(expectedPosMs = 10_000L, actualPosMs = 9_860L, currentSpeed = 1.03f),
        )
        assertEquals(
            DriftAction.Normal,
            RoomSyncRules.evaluateDriftAction(expectedPosMs = 10_000L, actualPosMs = 9_950L, currentSpeed = 1.03f),
        )
        assertEquals(
            DriftAction.HardSeek(10_000L),
            RoomSyncRules.evaluateDriftAction(expectedPosMs = 10_000L, actualPosMs = 8_000L, currentSpeed = 1.0f),
        )
    }

    @Test
    fun localTracksFilteredAndLargeQueuesWindowed() {
        assertFalse(RoomSyncRules.isSupportedTrack(track("local_99")))
        assertTrue(RoomSyncRules.isSupportedTrack(track("38222696")))

        val mixed = listOf(track("local_1"), track("101"), track("local_2"), track("102"), track("103"))
        val (filtered, mappedIdx) = RoomSyncRules.windowRoomQueue(mixed, currentIndex = 3, maxSize = 100)
        assertEquals(listOf("101", "102", "103"), filtered.map { it.id })
        assertEquals(1, mappedIdx)

        val large = (1..250).map { track(it.toString()) }
        val (window, winIdx) = RoomSyncRules.windowRoomQueue(large, currentIndex = 120, maxSize = 100)
        assertEquals(100, window.size)
        assertEquals("121", window[winIdx].id)
    }

    @Test
    fun roomPermissions_respectDeviceIdentityAndGuestQueueSwitch() {
        val guestLocked = ListeningRoomState(
            isActive = true,
            myDeviceId = "dev-guest",
            hostDeviceId = "dev-host",
            allowGuestsQueue = false,
        )
        assertFalse(guestLocked.isHost)
        assertFalse(guestLocked.canControlPlayback)
        assertFalse(guestLocked.canEnqueueTracks)

        val guestCanQueue = guestLocked.copy(allowGuestsQueue = true)
        assertFalse(guestCanQueue.canControlPlayback)
        assertTrue(guestCanQueue.canEnqueueTracks)

        val transferredHost = guestLocked.copy(hostDeviceId = "dev-guest")
        assertTrue(transferredHost.isHost)
        assertTrue(transferredHost.canControlPlayback)
        assertTrue(transferredHost.canEnqueueTracks)
        assertTrue(transferredHost.canSkipTracks)
        assertTrue(transferredHost.canEditQueue)
        assertTrue(transferredHost.canChangeSource)
    }

    @Test
    fun roomPermissions_resolveTriStateOverridesAndWireDefaults() {
        val rawJson = """
            {
              "type": "room_state",
              "code": "AB12CD",
              "seq": 4,
              "host_device_id": "dev-host",
              "allow_guests_queue": true,
              "guest_permissions": {
                "enqueue": true,
                "playback": false,
                "skip": false,
                "edit_queue": false,
                "change_source": false
              },
              "participants": [
                {
                  "device_id": "dev-host",
                  "uid": 1,
                  "nickname": "Host",
                  "is_host": true,
                  "is_online": true
                },
                {
                  "device_id": "dev-lena",
                  "uid": 2,
                  "nickname": "Lena",
                  "is_host": false,
                  "is_online": true,
                  "overrides": {
                    "enqueue": false,
                    "playback": true,
                    "skip": true
                  },
                  "permissions": {
                    "enqueue": false,
                    "playback": true,
                    "skip": true,
                    "edit_queue": false,
                    "change_source": false
                  }
                }
              ]
            }
        """.trimIndent()
        val json = Json { ignoreUnknownKeys = true }
        val wire = json.decodeFromString<RoomStateWireResponse>(rawJson)
        val defaults = wire.resolvedGuestPermissions()
        assertTrue(defaults.enqueue)
        assertFalse(defaults.playback)

        val lenaUi = wire.participants.first { it.deviceId == "dev-lena" }.toUi(defaults)
        val stateAsLena = ListeningRoomState(
            isActive = true,
            myDeviceId = "dev-lena",
            hostDeviceId = wire.hostDeviceId,
            allowGuestsQueue = wire.allowGuestsQueue,
            guestPermissions = defaults,
            participants = wire.participants.map { it.toUi(defaults) },
        )
        assertFalse(stateAsLena.canEnqueueTracks) // explicit deny overrides room default allow
        assertTrue(stateAsLena.canControlPlayback) // explicit allow overrides room default deny
        assertTrue(stateAsLena.canSkipTracks)
        assertFalse(stateAsLena.canEditQueue)
        assertFalse(stateAsLena.canChangeSource)
        assertEquals(false, lenaUi.overrides.enqueue)
        assertNull(lenaUi.overrides.editQueue)
    }

    @Test
    fun roomQrCodec_encodesAndDecodesRoomInviteArgbRoundTrip() {
        val url = "https://platter.dmitry.dprits.ru:8443/r/k7m2qp"
        val qr = RoomQrCodec.encode(url)
        assertNotNull(qr)
        qr!!

        val scale = 6
        val quiet = 4 * scale
        val dim = qr.size * scale + quiet * 2
        val pixels = IntArray(dim * dim) { 0xFFFFFFFF.toInt() }
        for (my in 0 until qr.size) {
            for (mx in 0 until qr.size) {
                if (qr.darkBits[my * qr.size + mx]) {
                    val startX = quiet + mx * scale
                    val startY = quiet + my * scale
                    for (py in startY until startY + scale) {
                        val row = py * dim
                        for (px in startX until startX + scale) {
                            pixels[row + px] = 0xFF000000.toInt()
                        }
                    }
                }
            }
        }

        val decoded = RoomQrCodec.decodeFromArgb(dim, dim, pixels)
        assertEquals(url, decoded)
        assertEquals("K7M2QP", RoomSyncRules.parseRoomCodeInput(decoded!!))
    }
}
