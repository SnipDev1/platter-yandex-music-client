package com.platter.music.data.api

import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YnisonSyncClientTest {

    @Test
    fun `buildHandshakeProtocolHeader formats Bearer v2 with encoded nested device json`() {
        val header = YnisonSyncClient.buildHandshakeProtocolHeader(
            deviceId = "abc123def456",
            redirectTicket = "ticket-9",
            sessionId = "777",
        )
        assertTrue(header.startsWith("Bearer, v2, "))
        assertFalse("Percent-encoding should use %20 instead of +", header.contains("+"))
        val encodedPart = header.removePrefix("Bearer, v2, ")
        assertTrue(encodedPart.contains("Ynison-Device-Id"))
        assertTrue(encodedPart.contains("Ynison-Redirect-Ticket"))
        assertTrue(encodedPart.contains("Ynison-Session-Id"))
    }

    @Test
    fun `buildFullStatePayloadJson emits valid update_full_state with queue and capabilities`() {
        val crate = Crate(id = "pl_1_3", type = CrateType.USER_PLAYLIST, title = "Mix", ownerUid = 1L, kind = 3)
        val queue = listOf(
            Track(id = "101", albumId = "11", title = "One", artists = "A", durationMs = 180_000L),
            Track(id = "local_9", albumId = null, title = "Local", artists = "B", durationMs = 120_000L),
            Track(id = "102", albumId = "12", title = "Two", artists = "C", durationMs = 200_000L),
        )

        val payload = YnisonSyncClient.buildFullStatePayloadJson(
            deviceId = "dev001",
            crate = crate,
            queue = queue,
            currentIndex = 2,
            positionMs = 45_000L,
            durationMs = 200_000L,
            paused = false,
            repeatMode = RepeatMode.ALL,
            versionNumber = 42L,
        )

        assertTrue(payload.contains(""""update_full_state""""))
        assertTrue(payload.contains(""""can_be_player":true"""))
        assertTrue(payload.contains(""""is_currently_active":true"""))
        assertTrue(payload.contains(""""current_playable_index":1""")) // local_9 filtered out -> track 102 is idx 1
        assertTrue(payload.contains(""""playable_id":"102""""))
        assertTrue(payload.contains(""""repeat_mode":"ALL""""))
        assertTrue(payload.contains(""""activity_interception_type":"INTERCEPT_EAGER""""))

        val initPayload = YnisonSyncClient.buildFullStatePayloadJson(
            deviceId = "dev001",
            crate = null,
            queue = emptyList(),
            currentIndex = -1,
            positionMs = 0L,
            durationMs = 0L,
            paused = true,
            repeatMode = RepeatMode.OFF,
            versionNumber = 0L,
            versionTimestampMs = 0L,
            isCurrentlyActive = false,
        )
        assertTrue(initPayload.contains(""""timestamp_ms":0"""))
        assertTrue(initPayload.contains(""""is_currently_active":false"""))
    }

    @Test
    fun `parseIncomingStateFrame decodes state frame and classifies terminal errors`() {
        val stateJson = """
            {
              "active_device_id_optional": "desktop99",
              "player_state": {
                "status": {
                  "paused": false,
                  "progress_ms": 32100,
                  "duration_ms": 210000,
                  "version": {"device_id": "desktop99", "version": 5, "timestamp_ms": 1000}
                },
                "player_queue": {
                  "entity_id": "100:3",
                  "entity_type": "PLAYLIST",
                  "current_playable_index": 0,
                  "playable_list": [
                    {"playable_id": "5001", "album_id_optional": "9001", "title": "Track A"}
                  ]
                }
              }
            }
        """.trimIndent()

        val parsed = YnisonSyncClient.parseIncomingStateFrame(stateJson) as YnisonParsedFrame.State
        assertEquals("desktop99", parsed.state.activeDeviceId)
        assertFalse(parsed.state.paused)
        assertEquals(32100L, parsed.state.progressMs)
        assertEquals(1000L, parsed.state.statusTimestampMs)
        assertEquals(1, parsed.state.playableList.size)
        assertEquals("5001", parsed.state.playableList[0].id)
        assertEquals("9001", parsed.state.playableList[0].albumId)

        val displacedJson = """
            {
              "error": {
                "grpc_code": 9,
                "http_code": 400,
                "message": "Displaced",
                "details": {"ynison-error-code": "400090001", "ynison-go-away-for-seconds": "3600"}
              }
            }
        """.trimIndent()
        val err = YnisonSyncClient.parseIncomingStateFrame(displacedJson) as YnisonParsedFrame.ServerError
        assertTrue(err.terminal)

        val tempGoAwayJson = """
            {
              "error": {
                "grpc_code": 14,
                "http_code": 503,
                "message": "Try again later",
                "details": {"ynison-go-away-for-seconds": "45"}
              }
            }
        """.trimIndent()
        val tempErr = YnisonSyncClient.parseIncomingStateFrame(tempGoAwayJson) as YnisonParsedFrame.ServerError
        assertFalse(tempErr.terminal)
        assertEquals(45_000L, tempErr.backoffMs)
    }

    @Test
    fun `deviceIdProvider differentiates Android and Desktop sharing one OAuth token and parses device names`() {
        val sharedToken = "y0_same_user_token"
        val androidClient = YnisonSyncClient(
            httpClient = okhttp3.OkHttpClient(),
            tokenProvider = { sharedToken },
            deviceIdProvider = { "platter-android-111" },
            deviceTitleProvider = { "Pixel 9" },
            deviceTypeProvider = { "ANDROID" },
        )
        val desktopClient = YnisonSyncClient(
            httpClient = okhttp3.OkHttpClient(),
            tokenProvider = { sharedToken },
            deviceIdProvider = { "platter-desktop-222" },
            deviceTitleProvider = { "dmitry-linux" },
            deviceTypeProvider = { "DESKTOP" },
        )
        assertEquals("platter-android-111", androidClient.currentDeviceId())
        assertEquals("platter-desktop-222", desktopClient.currentDeviceId())
        assertTrue(androidClient.currentDeviceId() != desktopClient.currentDeviceId())

        val multiDeviceFrame = """
            {
              "active_device_id_optional": "platter-android-111",
              "devices": [
                {"info": {"device_id": "platter-android-111", "title": "Pixel 9", "type": "ANDROID"}},
                {"info": {"device_id": "platter-desktop-222", "title": "dmitry-linux", "type": "DESKTOP"}}
              ],
              "player_state": {
                "status": {
                  "paused": false,
                  "progress_ms": 12500,
                  "duration_ms": 210000,
                  "version": {"device_id": "platter-android-111", "timestamp_ms": 5000}
                },
                "player_queue": {
                  "entity_id": "pl1",
                  "entity_type": "PLAYLIST",
                  "current_playable_index": 0,
                  "playable_list": [{"playable_id": "777", "title": "Song"}]
                }
              }
            }
        """.trimIndent()
        val parsed = YnisonSyncClient.parseIncomingStateFrame(multiDeviceFrame) as YnisonParsedFrame.State
        assertEquals("Pixel 9", parsed.state.activeDeviceTitle)
        assertEquals("ANDROID", parsed.state.activeDeviceType)
        assertEquals("Pixel 9", parsed.state.statusDeviceTitle)
    }

    @Test
    fun `parseIncomingFrame decodes CloudPlaybackSyncClient remote_state and ignores non-remote frames`() {
        val client = CloudPlaybackSyncClient(
            httpClient = OkHttpClient(),
            jwtProvider = { null },
            deviceIdProvider = { "platter-desktop-222" },
            deviceNameProvider = { "Linux" },
            deviceTypeProvider = { "DESKTOP" },
        )

        val remoteFrame = """
            {
              "type": "remote_state",
              "device_id": "platter-android-111",
              "device_name": "Pixel 9",
              "device_type": "ANDROID",
              "paused": false,
              "progress_ms": 12345,
              "elapsed_ms": 250,
              "duration_ms": 200000,
              "current_index": 0,
              "repeat_mode": "ONE",
              "crate": {"id": "pl_1_3", "type": "USER_PLAYLIST", "title": "Mix"},
              "queue": [
                {"id": "501", "album_id": "5001", "title": "Song", "artists": "Artist", "duration_ms": 200000}
              ],
              "server_ms": 1700000000000
            }
        """.trimIndent()

        val parsed = client.parseIncomingFrame(remoteFrame)
        assertNotNull(parsed)
        parsed!!
        assertEquals("platter-android-111", parsed.deviceId)
        assertEquals("Pixel 9", parsed.deviceName)
        assertEquals("ANDROID", parsed.deviceType)
        assertFalse(parsed.paused)
        assertEquals(12345L, parsed.progressMs)
        assertEquals(250L, parsed.elapsedMs)
        assertEquals(RepeatMode.ONE, parsed.repeatMode)
        assertEquals("Mix", parsed.crate.title)
        assertEquals(listOf("501"), parsed.queue.map { it.id })

        assertNull(client.parseIncomingFrame("""{"type":"pong","server_ms":123}"""))
        assertNull(client.parseIncomingFrame("""{"type":"remote_state","device_id":"a","queue":[]}"""))
        assertNull(client.parseIncomingFrame("not-json"))
    }
}
