package com.platter.music.data.api

import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.Track
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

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
        api.unlikeTrack(uid = 1001L, trackId = "555:88")

        assertEquals("/users/1001/likes/tracks/add-multiple", server.takeRequest().path)
        assertEquals("/users/1001/dislikes/tracks/add-multiple", server.takeRequest().path)
        val unlikeReq = server.takeRequest()
        assertEquals("/users/1001/likes/tracks/remove", unlikeReq.path)
        assertEquals("track-ids=555", unlikeReq.body.readUtf8())
    }

    @Test
    fun `getArtistBriefInfo parses popular tracks, albums, and similar artists`() = runTest {
        val recordedPaths = CopyOnWriteArrayList<String>()
        val briefJson = """
            {
              "result": {
                "artist": {"id": 42, "name": "Тестовый Артист"},
                "albums": [{"id": 900, "title": "Дебют", "year": 2024, "trackCount": 10}],
                "popularTracks": [{"id": "77", "title": "Хит", "durationMs": 180000, "artists": [{"id": 42, "name": "Тестовый Артист"}]}],
                "similarArtists": [{"id": 43, "name": "Похожий"}]
              }
            }
        """.trimIndent()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                recordedPaths.add(path)
                return when {
                    path.startsWith("/artists/42/brief-info") -> MockResponse().setBody(briefJson)
                    path.startsWith("/artists/42/direct-albums") -> MockResponse().setBody("""{"result": {"albums": []}}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val info = api.getArtistBriefInfo(42L)
        assertTrue(recordedPaths.any { it.startsWith("/artists/42/brief-info") })
        assertEquals("Тестовый Артист", info.name)
        assertEquals(1, info.albums.size)
        assertEquals(1, info.popularTracks.size)
        assertEquals(42L, info.popularTracks.first().artistRefs.first().id)
        assertEquals(1, info.similarArtists.size)
    }

    @Test
    fun `getAlbumWithTracks marks best tracks and album popularity from likesCount`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": {
                    "id": 500,
                    "title": "Популярный LP",
                    "likesCount": 12400,
                    "bests": [102],
                    "volumes": [[
                      {"id": "101", "title": "Intro", "durationMs": 90000},
                      {"id": "102", "title": "Hit Single", "durationMs": 200000}
                    ]]
                  }
                }
                """.trimIndent(),
            ),
        )

        val (crate, tracks) = api.getAlbumWithTracks(500L)
        assertEquals("/albums/500/with-tracks", server.takeRequest().path)
        assertTrue(crate.isPopular)
        assertEquals(2, tracks.size)
        assertFalse(tracks[0].isPopular)
        assertTrue(tracks[1].isPopular)
    }

    @Test
    fun `getPlaylistTracks preserves per-track playCount from API`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": {
                    "uid": 777,
                    "kind": 3,
                    "title": "Любимое",
                    "tracks": [
                      {
                        "id": 11,
                        "albumId": 22,
                        "playCount": 42,
                        "track": {"id": "11", "title": "Track A", "durationMs": 150000}
                      }
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )

        val (_, tracks) = api.getPlaylistTracks(777L, 3)
        assertEquals(1, tracks.size)
        assertEquals(42, tracks[0].playCount)
    }

    @Test
    fun `likeAlbum and unlikeAlbum hit expected endpoints`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result": "ok"}"""))
        server.enqueue(MockResponse().setBody("""{"result": "ok"}"""))

        api.likeAlbum(uid = 1001L, albumId = 500L)
        api.unlikeAlbum(uid = 1001L, albumId = 500L)

        val likeReq = server.takeRequest()
        assertEquals("/users/1001/likes/albums/add-multiple", likeReq.path)
        assertTrue(likeReq.body.readUtf8().contains("album-ids=500"))

        val unlikeReq = server.takeRequest()
        assertEquals("/users/1001/likes/albums/remove", unlikeReq.path)
        assertTrue(unlikeReq.body.readUtf8().contains("album-ids=500"))
    }

    @Test
    fun `reportPlayAudio sends POST plays batch and legacy play-audio with millis timestamp`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result": "ok"}"""))
        server.enqueue(MockResponse().setBody("""{"result": "ok"}"""))
        val track = Track(id = "555", albumId = "88", title = "Song", artists = "Artist", durationMs = 200_000L)

        api.reportPlayAudio(
            track = track,
            uid = 1001L,
            totalPlayedSeconds = 64.25,
            endPositionSeconds = 64.25,
            playId = "session-uuid-123",
        )

        val playsReq = server.takeRequest()
        assertTrue("Expected /plays?clientNow=..., got ${playsReq.path}", playsReq.path?.startsWith("/plays?clientNow=") == true)
        val playsBody = playsReq.body.readUtf8()
        assertTrue(playsBody.contains(""""playId":"session-uuid-123""""))
        assertTrue(playsBody.contains(""""trackId":"555""""))
        assertTrue(playsBody.contains(""""albumId":"88""""))
        assertTrue(playsBody.contains(""""from":"mobile-home""""))
        assertTrue(playsBody.contains(""""fromCache":false"""))
        assertTrue(Regex("""\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z""").containsMatchIn(playsBody))

        val legacyReq = server.takeRequest()
        assertEquals("/play-audio", legacyReq.path)
        val body = legacyReq.body.readUtf8()
        assertTrue(body.contains("play-id=session-uuid-123"))
        assertTrue(body.contains("from=mobile-home"))
        assertTrue(body.contains("album-id=88"))
        assertTrue(body.contains("total-played-seconds=64.3"))
        assertTrue(body.contains("end-position-seconds=64.3"))
    }

    @Test
    fun `reportPlayAudio omits blank albumId and uses custom context`() = runTest {
        server.enqueue(MockResponse().setBody("""{"result": "ok"}"""))
        server.enqueue(MockResponse().setBody("""{"result": "ok"}"""))
        val track = Track(id = "777", albumId = null, title = "Single", artists = "Artist", durationMs = 120_000L)

        api.reportPlayAudio(
            track = track,
            uid = 1001L,
            totalPlayedSeconds = 30.0,
            endPositionSeconds = 30.0,
            playId = "p2",
            from = "mobile-radio",
        )

        val playsBody = server.takeRequest().body.readUtf8()
        assertTrue(playsBody.contains(""""from":"mobile-radio""""))
        assertTrue(!playsBody.contains(""""albumId""""))

        val legacyBody = server.takeRequest().body.readUtf8()
        assertTrue(legacyBody.contains("from=mobile-radio"))
        assertTrue(!legacyBody.contains("album-id="))
    }

    @Test
    fun `getListeningHistory parses embedded models and hydrates missing tracks in order`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": {
                    "historyTabs": [
                      {
                        "date": "2026-12-03",
                        "items": [
                          {
                            "tracks": [
                              {
                                "type": "track",
                                "data": {
                                  "itemId": {"trackId": "10", "albumId": "100"},
                                  "fullModel": {"id": "10", "title": "First", "durationMs": 120000}
                                }
                              },
                              {
                                "type": "track",
                                "data": {
                                  "itemId": {"trackId": "20", "albumId": "200"}
                                }
                              },
                              {
                                "type": "track",
                                "data": {
                                  "itemId": {"trackId": "10", "albumId": "100"}
                                }
                              }
                            ]
                          }
                        ]
                      }
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": [
                    {"id": "20", "title": "Second", "durationMs": 150000}
                  ]
                }
                """.trimIndent(),
            ),
        )

        val (history, counts) = api.getListeningHistoryWithCounts(50)
        assertEquals("/music-history?fullModelsCount=50", server.takeRequest().path)
        val hydrateReq = server.takeRequest()
        assertEquals("/tracks", hydrateReq.path)
        assertTrue(hydrateReq.body.readUtf8().contains("20%3A200"))
        assertEquals(listOf("10", "20"), history.map { it.id })
        assertEquals(2, counts["10"])
        assertEquals(1, counts["20"])
    }

    @Test
    fun `getPlaylistTracks handles string composite ids, realId mapping, and bare trackId retry`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": {
                    "uid": 777,
                    "kind": 12,
                    "title": "Сборник",
                    "trackCount": 3,
                    "tracks": [
                      {"id": "101", "albumId": "501", "playCount": 3},
                      {"id": "102:502", "playCount": 7},
                      {"id": 103, "albumId": 999, "playCount": 2}
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )
        // First /tracks request returns canonical id "888" with realId="101", track 102, and omits 103:999
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": [
                    {"id": "888", "realId": "101", "title": "First Remapped", "durationMs": 140000},
                    {"id": "102", "title": "Composite ID Track", "durationMs": 160000}
                  ]
                }
                """.trimIndent(),
            ),
        )
        // Bare retry for 103 succeeds
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": [
                    {"id": "103", "title": "Bare Retry Track", "durationMs": 180000}
                  ]
                }
                """.trimIndent(),
            ),
        )

        val (crate, tracks) = api.getPlaylistTracks(777L, 12)
        assertEquals(3, crate.trackCount)
        assertEquals(listOf("888", "102", "103"), tracks.map { it.id })
        assertEquals(listOf(3, 7, 2), tracks.map { it.playCount })
    }

    @Test
    fun `getPlaylistTracks falls back from failed rich-tracks and survives poisoned track chunk`() = runTest {
        // rich-tracks=true fails with 500
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":{"name":"internal"}}"""))
        // rich-tracks=false succeeds with 3 track stubs
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": {
                    "uid": 555,
                    "kind": 9,
                    "title": "Большой плейлист",
                    "trackCount": 3,
                    "tracks": [
                      {"id": "1", "playCount": 1},
                      {"id": "99999999", "playCount": 0},
                      {"id": "2", "playCount": 4}
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )
        // Batch /tracks of [1, 99999999, 2] fails -> splits down to single-ID requests cleanly!
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"name":"validate"}}"""))
        server.enqueue(MockResponse().setBody("""{"result": [{"id": "1", "title": "Good One", "durationMs": 120000}]}"""))
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"name":"not-found"}}"""))
        server.enqueue(MockResponse().setBody("""{"result": [{"id": "2", "title": "Good Two", "durationMs": 130000}]}"""))

        val (_, tracks) = api.getPlaylistTracks(555L, 9)
        assertEquals(listOf("1", "2"), tracks.map { it.id })
        assertEquals(listOf(1, 4), tracks.map { it.playCount })
    }

    @Test
    fun `getLikedPlaylists parses third-party owner uid and uuid`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": [
                    {
                      "playlist": {
                        "uid": 0,
                        "kind": 1003,
                        "playlistUuid": "abc-uuid-9",
                        "title": "Редакционный микс",
                        "trackCount": 25,
                        "owner": {"uid": 41001234, "name": "Яндекс Музыка"}
                      }
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )

        val liked = api.getLikedPlaylists(777L)
        assertEquals("/users/777/likes/playlists", server.takeRequest().path)
        assertEquals(1, liked.size)
        assertEquals(41001234L, liked.first().ownerUid)
        assertEquals(1003, liked.first().kind)
        assertTrue(liked.first().seeds.contains("uuid:abc-uuid-9"))
    }

    @Test
    fun `getArtistAvatars reads artist page portrait and ignores album covers`() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/artists/42/brief-info" -> MockResponse().setBody(
                    """
                    {
                      "result": {
                        "artist": {"id": 42, "name": "Тестовый Артист", "cover": {"uri": "avatars.yandex.net/get-music-content/42/portrait/%%"}},
                        "albums": [{"id": 900, "title": "Альбом", "coverUri": "wrong.album.cover/%%"}]
                      }
                    }
                    """.trimIndent(),
                )
                "/artists/43/brief-info" -> MockResponse().setBody(
                    """
                    {
                      "result": {
                        "artist": {"id": 43, "name": "Без Аватарки"},
                        "albums": [{"id": 901, "title": "Чужой альбом", "coverUri": "should.never.be.used/%%"}]
                      }
                    }
                    """.trimIndent(),
                )
                else -> MockResponse().setResponseCode(404)
            }
        }

        val avatars = api.getArtistAvatars(listOf(42L, 43L))
        assertEquals(1, avatars.size)
        assertEquals("Тестовый Артист", avatars[42L]?.first)
        assertEquals("avatars.yandex.net/get-music-content/42/portrait/%%", avatars[42L]?.second)
        assertFalse(avatars.containsKey(43L))
    }

    @Test
    fun `formatTitleWithVersion appends version cleanly and parses album track versions`() = runTest {
        assertEquals("petal", formatTitleWithVersion("petal", null, "Без названия"))
        assertEquals("petal (angry live version)", formatTitleWithVersion("petal", "angry live version", "Без названия"))
        assertEquals("petal (a cappella)", formatTitleWithVersion("petal (a cappella)", "a cappella", "Без названия"))

        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": {
                    "id": 999,
                    "title": "petal",
                    "version": "Deluxe",
                    "artists": [{"id": 1, "name": "Ariana Grande"}],
                    "volumes": [[
                      {"id": "10", "title": "petal", "durationMs": 184000, "artists": [{"id": 1, "name": "Ariana Grande"}], "albums": [{"id": 999, "title": "petal"}]},
                      {"id": "11", "title": "petal", "version": "angry live version", "durationMs": 205000, "artists": [{"id": 1, "name": "Ariana Grande"}], "albums": [{"id": 999, "title": "petal"}]}
                    ]]
                  }
                }
                """.trimIndent(),
            ),
        )

        val (crate, tracks) = api.getAlbumWithTracks(999L)
        assertEquals("petal (Deluxe)", crate.title)
        assertEquals(listOf("petal", "petal (angry live version)"), tracks.map { it.title })
    }

    @Test
    fun `playlist insert and delete serialize explicit op field in diff json`() = runTest {
        val playlistBody = """{"result":{"kind":5,"title":"My Mix","revision":3,"trackCount":1,"tracks":[]}}"""
        server.enqueue(MockResponse().setBody(playlistBody))
        server.enqueue(MockResponse().setBody(playlistBody))

        api.insertTrackToPlaylist(uid = 100L, kind = 5, revision = 2, trackId = "38222696", albumId = "4875040", at = 0)
        val insertBody = java.net.URLDecoder.decode(server.takeRequest().body.readUtf8(), "UTF-8")
        assertTrue(insertBody.contains("\"op\":\"insert\""))
        assertTrue(insertBody.contains("\"at\":0"))
        assertTrue(insertBody.contains("\"id\":\"38222696\""))

        api.removeTrackFromPlaylist(uid = 100L, kind = 5, revision = 3, index = 0)
        val deleteBody = java.net.URLDecoder.decode(server.takeRequest().body.readUtf8(), "UTF-8")
        assertTrue(deleteBody.contains("\"op\":\"delete\""))
        assertTrue(deleteBody.contains("\"from\":0"))
        assertTrue(deleteBody.contains("\"to\":1"))
    }

    @Test
    fun `moveTrackInPlaylist sends delete plus insert diff and uploadPlaylistCover posts multipart`() = runTest {
        val movedPlaylist = """{"result":{"kind":5,"title":"My Mix","revision":4,"trackCount":2,"tracks":[]}}"""
        val coverPlaylist = """{"result":{"kind":5,"title":"My Mix","revision":5,"cover":{"uri":"avatars.yandex.net/custom/%%"}}}"""
        server.enqueue(MockResponse().setBody(movedPlaylist))
        server.enqueue(MockResponse().setBody(coverPlaylist))

        val moved = api.moveTrackInPlaylist(
            uid = 100L,
            kind = 5,
            revision = 3,
            trackId = "38222696",
            albumId = "4875040",
            fromIndex = 2,
            toIndex = 0,
        )
        assertEquals(4, moved.revision)
        val moveReq = server.takeRequest()
        assertEquals("/users/100/playlists/5/change", moveReq.path)
        val moveBody = java.net.URLDecoder.decode(moveReq.body.readUtf8(), "UTF-8")
        assertTrue(moveBody.contains("\"op\":\"delete\""))
        assertTrue(moveBody.contains("\"from\":2"))
        assertTrue(moveBody.contains("\"to\":3"))
        assertTrue(moveBody.contains("\"op\":\"insert\""))
        assertTrue(moveBody.contains("\"at\":0"))

        val updated = api.uploadPlaylistCover(uid = 100L, kind = 5, imageBytes = byteArrayOf(1, 2, 3, 4))
        val coverReq = server.takeRequest()
        assertEquals("/users/100/playlists/5/cover/upload", coverReq.path)
        assertTrue(coverReq.getHeader("Content-Type")?.startsWith("multipart/form-data") == true)
        assertEquals("avatars.yandex.net/custom/%%", updated?.coverUri)
    }

    @Test
    fun `getArtistBriefInfo merges direct-albums singles excludes alsoAlbums and uncredited compilations and sorts newest first`() = runTest {
        val briefJson = """
            {
              "result": {
                "artist": {"id": 55, "name": "Artist"},
                "albums": [
                  {"id": 1, "title": "Old", "year": 2018, "releaseDate": "2018-05-01T00:00:00+03:00"},
                  {"id": 2, "title": "Newest", "year": 2025, "releaseDate": "2025-11-20T00:00:00+03:00"},
                  {"id": 3, "title": "ArtistCompilation", "type": "compilation", "year": 2025, "releaseDate": "2025-02-10T00:00:00+03:00", "artists": [{"id": 55, "name": "Artist"}]},
                  {"id": 4, "title": "RandomCompilation", "type": "compilation", "year": 2026, "artists": [{"id": 999, "name": "Various Artists"}]}
                ],
                "alsoAlbums": [
                  {"id": 5, "title": "AppearsOnRandom", "year": 2026, "releaseDate": "2026-01-10T00:00:00+03:00"}
                ],
                "popularTracks": [],
                "similarArtists": []
              }
            }
        """.trimIndent()
        val directAlbumsJson = """
            {
              "result": {
                "albums": [
                  {"id": 6, "title": "FreshSingle", "type": "single", "year": 2026, "releaseDate": "2026-03-01T00:00:00+03:00"},
                  {"id": 2, "title": "Newest", "year": 2025, "releaseDate": "2025-11-20T00:00:00+03:00"}
                ]
              }
            }
        """.trimIndent()
        val recordedPaths = CopyOnWriteArrayList<String>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                recordedPaths.add(path)
                return when {
                    path.startsWith("/artists/55/brief-info") -> MockResponse().setBody(briefJson)
                    path.startsWith("/artists/55/direct-albums") -> MockResponse().setBody(directAlbumsJson)
                    path == "/users/100/likes/artists/add-multiple" -> MockResponse().setBody("""{"result": true}""")
                    path == "/users/100/dislikes/artists" -> MockResponse().setBody("""{"result": [{"id": 99, "name": "Disliked"}]}""")
                    path == "/users/100/dislikes/artists/add-multiple" -> MockResponse().setBody("""{"result": true}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val page = api.getArtistBriefInfo(55L)
        assertEquals(listOf("alb_6", "alb_2", "alb_3", "alb_1"), page.albums.map { it.id })
        assertTrue(recordedPaths.any { it.startsWith("/artists/55/direct-albums") })

        api.likeArtist(uid = 100L, artistId = 55L)
        assertTrue(recordedPaths.contains("/users/100/likes/artists/add-multiple"))
        assertEquals(setOf(99L), api.getDislikedArtistIds(100L))
        api.dislikeArtist(uid = 100L, artistId = 88L)
        assertTrue(recordedPaths.contains("/users/100/dislikes/artists"))
        assertTrue(recordedPaths.contains("/users/100/dislikes/artists/add-multiple"))
    }

    @Test
    fun `getLikedArtists handles library object, nested artist objects, and flat artist arrays`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"result": {"library": {"uid": 100, "artists": [{"artist": {"id": 11, "name": "Wrapped"}}, {"id": 22, "name": "Flat"}]}}}""",
            ),
        )
        val firstBatch = api.getLikedArtists(100L)
        val req = server.takeRequest()
        assertEquals("/users/100/likes/artists?rich=true", req.path)
        assertEquals(listOf(11L, 22L), firstBatch.mapNotNull { it.ownerUid })
        assertTrue(firstBatch.all { it.isLiked })
        assertEquals(listOf("Wrapped", "Flat"), firstBatch.map { it.title })

        server.enqueue(
            MockResponse().setBody(
                """{"result": [{"artist": {"id": 33, "name": "RichArray"}}, {"id": 44, "name": "FlatInArray"}]}""",
            ),
        )
        val secondBatch = api.getLikedArtists(100L)
        assertEquals(listOf(33L, 44L), secondBatch.mapNotNull { it.ownerUid })
    }

    @Test
    fun `getArtistTracksPage sends languageProvider param and filters unavailable tracks with fallback`() = runTest {
        api.languageProvider = { "ru" }
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": {
                    "tracks": [
                      {"id": "1", "title": "Доступный", "available": true, "durationMs": 120000, "artists": [{"id": 9, "name": "Art"}]},
                      {"id": "2", "title": "Недоступный", "available": false, "durationMs": 120000, "artists": [{"id": 9, "name": "Art"}]}
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )
        val filtered = api.getArtistTracksPage(artistId = 9L, page = 0, pageSize = 20)
        val req = server.takeRequest()
        assertTrue(req.path.orEmpty().contains("language=ru"))
        assertEquals("ru", req.getHeader("Accept-Language"))
        assertEquals(listOf("1"), filtered.map { it.id })

        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "result": {
                    "tracks": [
                      {"id": "3", "title": "AllFlaggedUnavailable", "available": false, "durationMs": 120000, "artists": [{"id": 9, "name": "Art"}]}
                    ]
                  }
                }
                """.trimIndent(),
            ),
        )
        val fallback = api.getArtistTracksPage(artistId = 9L, page = 1, pageSize = 20)
        assertEquals(listOf("3"), fallback.map { it.id })
    }
}
