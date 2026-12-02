package com.platter.music.data.api

import com.platter.music.domain.model.AudioQuality
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class YandexMusicApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: YandexMusicApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = YandexMusicApi(
            tokenProvider = { "test_oauth_token" },
            baseUrl = server.url("/").toString(),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `getAccountStatus sends OAuth header and parses user with Plus`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": {
                    "account": {"uid": 777001, "login": "vinyl_fan", "displayName": "Дмитрий"},
                    "plus": {"hasPlus": true}
                  }
                }
                """.trimIndent(),
            ),
        )

        val account = api.getAccountStatus()
        val req = server.takeRequest()
        assertEquals("OAuth test_oauth_token", req.getHeader("Authorization"))
        assertEquals("/account/status", req.path)
        assertEquals(777001L, account.uid)
        assertEquals("Дмитрий", account.displayName)
        assertTrue(account.hasPlus)
    }

    @Test
    fun `resolveStreamSource uses Desktop client header and signed get-file-info`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": {
                    "downloadInfo": {
                      "trackId": "4242",
                      "quality": "lossless",
                      "codec": "flac-mp4",
                      "bitrate": 0,
                      "transport": "raw",
                      "url": "https://cdn.example/track.flac.mp4"
                    }
                  }
                }
                """.trimIndent(),
            ),
        )

        val source = api.resolveStreamSource("4242", AudioQuality.LOSSLESS)
        val req = server.takeRequest()
        assertEquals(YandexSigner.DESKTOP_CLIENT, req.getHeader("X-Yandex-Music-Client"))
        assertTrue(req.path!!.startsWith("/get-file-info?"))
        assertTrue(req.requestUrl!!.queryParameter("sign")!!.isNotBlank())
        assertEquals("flac-mp4", source.codec)
        assertEquals("https://cdn.example/track.flac.mp4", source.url)
    }

    @Test
    fun `startRotorSession and sendRotorFeedback post expected JSON payloads`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": {
                    "radioSessionId": "sess-99",
                    "batchId": "batch-1",
                    "sequence": [
                      {
                        "type": "track",
                        "liked": true,
                        "track": {
                          "id": "555",
                          "title": "Ночной винил",
                          "durationMs": 210000,
                          "artists": [{"id": 1, "name": "Тест"}],
                          "albums": [{"id": 88, "title": "LP"}]
                        }
                      }
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )
        server.enqueue(MockResponse().setBody("""{"result": {"ok": true}}"""))

        val batch = api.startRotorSession(listOf("user:onyourwave", "settingMoodEnergy:active"))
        assertEquals("sess-99", batch.sessionId)
        assertEquals(1, batch.tracks.size)
        assertTrue(batch.tracks.first().isLiked)

        api.sendRotorFeedback("sess-99", "trackStarted", "555:88", batchId = "batch-1")

        val sessionReq = server.takeRequest()
        assertEquals("/rotor/session/new", sessionReq.path)
        assertTrue(sessionReq.body.readUtf8().contains("settingMoodEnergy:active"))

        val fbReq = server.takeRequest()
        assertEquals("/rotor/session/sess-99/feedback", fbReq.path)
        val fbBody = fbReq.body.readUtf8()
        assertTrue(fbBody.contains("\"type\":\"trackStarted\""))
        assertTrue(fbBody.contains("\"trackId\":\"555:88\""))
    }

    @Test
    fun `likeTrack and dislikeTrack use add-multiple endpoints`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result": {"revision": 12}}"""))
        server.enqueue(MockResponse().setBody("""{"result": {"revision": 13}}"""))
        server.enqueue(MockResponse().setBody("""{"result": {"revision": 14}}"""))

        api.likeTrack(uid = 1001L, compositeId = "555:88")
        api.dislikeTrack(uid = 1001L, compositeId = "555:88")
        api.unlikeTrack(uid = 1001L, compositeId = "555:88")

        assertEquals("/users/1001/likes/tracks/add-multiple", server.takeRequest().path)
        assertEquals("/users/1001/dislikes/tracks/add-multiple", server.takeRequest().path)
        assertEquals("/users/1001/likes/tracks/remove", server.takeRequest().path)
    }

    @Test
    fun `getArtistBriefInfo parses popular tracks, albums, and similar artists`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": {
                    "artist": {"id": 42, "name": "Тестовый Артист"},
                    "albums": [{"id": 900, "title": "Дебют", "year": 2024, "trackCount": 10}],
                    "popularTracks": [{"id": "77", "title": "Хит", "durationMs": 180000, "artists": [{"id": 42, "name": "Тестовый Артист"}]}],
                    "similarArtists": [{"id": 43, "name": "Похожий"}]
                  }
                }
                """.trimIndent(),
            ),
        )

        val info = api.getArtistBriefInfo(42L)
        assertEquals("/artists/42/brief-info", server.takeRequest().path)
        assertEquals("Тестовый Артист", info.name)
        assertEquals(1, info.albums.size)
        assertEquals(1, info.popularTracks.size)
        assertEquals(42L, info.popularTracks.first().artistRefs.first().id)
        assertEquals(1, info.similarArtists.size)
    }
}
