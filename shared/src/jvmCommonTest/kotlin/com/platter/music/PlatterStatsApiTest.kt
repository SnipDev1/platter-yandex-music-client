package com.platter.music.data.api

import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.WavePreset
import com.platter.music.domain.model.WaveTuning
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatterStatsApiTest {

    @Test
    fun `authenticate, ingest, and summary parse cloud payload into domain snapshot`() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                """{"access_token":"jwt.abc.def","token_type":"Bearer","uid":777,"expires_at_ms":2000000000000}""",
            ),
        )
        server.enqueue(MockResponse().setBody("""{"accepted":1}"""))
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "uid": 777,
                  "generated_at_ms": 1796280000000,
                  "period_range_label": "1 января — 3 декабря",
                  "track_stats": {
                    "42": {
                      "track_id": "42",
                      "month_count": 5,
                      "year_count": 14,
                      "all_time_count": 30,
                      "monthly_buckets": [
                        {"month_index": 1, "month_name": "Январь", "count": 9.0},
                        {"month_index": 12, "month_name": "Декабрь", "count": 5.0}
                      ]
                    }
                  },
                  "top_artists": [
                    {
                      "artist_id": 100,
                      "name": "Ariana Grande",
                      "cover_uri": "avatars.yandex.net/get-music/%%",
                      "weighted_streams": 516.0,
                      "monthly_buckets": [
                        {"month_index": 8, "month_name": "Август", "count": 460.0}
                      ]
                    }
                  ],
                  "play_scores": {"42": 14},
                  "personal_top_track_ids": ["42"],
                  "recent_track_ids": ["42"]
                }
                """.trimIndent(),
            ),
        )
        server.start()
        try {
            val api = PlatterStatsApi(OkHttpClient(), baseUrl = server.url("/").toString())
            val auth = api.authenticateWithYandexToken("y0_test_oauth_token_123456")
            assertEquals(777L, auth.uid)
            assertEquals("jwt.abc.def", auth.accessToken)

            val ack = api.ingestEvents(
                jwt = auth.accessToken,
                events = listOf(
                    CloudPlayEventDto(
                        playId = "play-1",
                        trackId = "42",
                        playedAtMs = 1796280000000L,
                        listenedMs = 31_000L,
                    ),
                ),
            )
            assertEquals(1, ack.accepted)

            val summary = api.getSummary(auth.accessToken, "Asia/Novosibirsk")
            val snap = summary.toListeningStatsSnapshot()
            assertEquals("1 января — 3 декабря", snap.periodRangeLabel)
            assertEquals(5, snap.countFor("42", PlayStatsPeriod.MONTH))
            assertEquals(14, snap.countFor("42", PlayStatsPeriod.YEAR))
            assertEquals(30, snap.countFor("42", PlayStatsPeriod.ALL_TIME))
            assertEquals("Ariana Grande", snap.topArtists.single().name)
            assertEquals(516.0, snap.topArtists.single().weightedStreams, 0.001)
            assertTrue(summary.personalTopTrackIds.contains("42"))

            val req1 = server.takeRequest()
            assertEquals("/v1/auth/yandex", req1.path)
            assertEquals("OAuth y0_test_oauth_token_123456", req1.getHeader("Authorization"))

            val req2 = server.takeRequest()
            assertEquals("/v1/stats/events", req2.path)
            assertEquals("Bearer jwt.abc.def", req2.getHeader("Authorization"))

            val req3 = server.takeRequest()
            assertTrue(req3.path!!.startsWith("/v1/stats/summary?tz="))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `put and get playback state round-trips crate, queue, and resume position`() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"status":"ok","updated_at_ms":1796285000000,"applied":true}"""))
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "exists": true,
                  "uid": 777,
                  "device_id": "platter-dev-1",
                  "updated_at_ms": 1796285000000,
                  "position_ms": 94500,
                  "current_index": 1,
                  "repeat_mode": "ALL",
                  "is_shuffle": true,
                  "crate": {
                    "id": "alb_55",
                    "type": "ALBUM",
                    "title": "1989 (Taylor's Version)",
                    "subtitle": "Taylor Swift",
                    "track_count": 2
                  },
                  "queue": [
                    {"id": "10", "album_id": "55", "title": "Welcome To New York", "artists": "Taylor Swift", "duration_ms": 212000},
                    {"id": "20", "album_id": "55", "title": "Blank Space", "artists": "Taylor Swift", "duration_ms": 231000}
                  ]
                }
                """.trimIndent(),
            ),
        )
        server.start()
        try {
            val api = PlatterStatsApi(OkHttpClient(), baseUrl = server.url("/").toString())
            val ack = api.putPlaybackState(
                jwt = "jwt.abc",
                payload = CloudPlaybackStateUpsertRequest(
                    deviceId = "platter-dev-1",
                    updatedAtMs = 1796285000000L,
                    positionMs = 94500L,
                    currentIndex = 1,
                    repeatMode = "ALL",
                    isShuffle = true,
                    crate = CloudPlaybackCrateDto(id = "alb_55", type = "ALBUM", title = "1989 (Taylor's Version)"),
                    queue = listOf(
                        CloudPlaybackTrackDto(id = "10", title = "Welcome To New York"),
                        CloudPlaybackTrackDto(id = "20", title = "Blank Space"),
                    ),
                ),
            )
            assertTrue(ack.applied)
            val remote = api.getPlaybackState("jwt.abc")
            assertTrue(remote.exists)
            assertEquals(94500L, remote.positionMs)
            assertEquals(1, remote.currentIndex)
            assertEquals("Blank Space", remote.queue[1].title)
            assertEquals("PUT", server.takeRequest().method)
            assertEquals("/v1/playback/state", server.takeRequest().path)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `wave presets roundtrip through cloud API cleanly`() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setBody(
                """{"presets":[{"preset_id":"p1","name":"Night","mood_energy":"calm","diversity":"discover","language":"russian","updated_at_ms":1700000000000}]}""",
            ),
        )
        server.enqueue(MockResponse().setBody("""{"presets":[]}"""))
        server.start()
        try {
            val api = PlatterStatsApi(OkHttpClient(), baseUrl = server.url("/").toString())
            val preset = WavePreset(
                id = "p1",
                name = "Night",
                tuning = WaveTuning(moodEnergy = "calm", diversity = "discover", language = "russian"),
                updatedAtMs = 1700000000000L,
            )
            val saved = api.putWavePreset("jwt.abc", preset.toCloudDto())
            assertEquals(1, saved.presets.size)
            assertEquals(preset, saved.presets.first().toDomain())
            assertEquals("PUT", server.takeRequest().method)

            val deleted = api.deleteWavePreset("jwt.abc", "p1")
            assertTrue(deleted.presets.isEmpty())
            val delReq = server.takeRequest()
            assertEquals("DELETE", delReq.method)
            assertEquals("/v1/wave/presets/p1", delReq.path)
        } finally {
            server.shutdown()
        }
    }
}
