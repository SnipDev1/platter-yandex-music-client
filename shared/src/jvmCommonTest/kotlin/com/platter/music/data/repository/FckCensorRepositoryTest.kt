package com.platter.music.data.repository

import com.platter.music.data.api.ArtistPageData
import com.platter.music.data.api.GlobalSearchResults
import com.platter.music.data.local.AppPreferences
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.Track
import com.platter.music.platform.KeyValueStore
import com.platter.music.platform.PlatformPaths
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FckCensorRepositoryTest {
    private fun memoryKv(): KeyValueStore = object : KeyValueStore {
        private val map = HashMap<String, Any>()
        override fun getString(key: String, defaultValue: String?) = map[key] as? String ?: defaultValue
        override fun putString(key: String, value: String) { map[key] = value }
        override fun getBoolean(key: String, defaultValue: Boolean) = map[key] as? Boolean ?: defaultValue
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun getLong(key: String, defaultValue: Long) = map[key] as? Long ?: defaultValue
        override fun putLong(key: String, value: Long) { map[key] = value }
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defaultValue: Set<String>) = map[key] as? Set<String> ?: defaultValue
        override fun putStringSet(key: String, value: Set<String>) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    @Test
    fun `parser handles storages priority, version filtering, metadata and album inheritance`() {
        val raw = """
            {
              "sources": [
                {
                  "tracksStorages": [
                    {
                      "urlTemplate": "cdn.example.com/old/%%",
                      "trackIds": [101, {"id": 102, "v": 7, "durationMs": 185000}]
                    }
                  ],
                  "tracks": {
                    "101": {
                      "title": "Restored Song",
                      "artists": [{"id": 55, "name": "Artist One"}],
                      "__fckCensor": {"lyrics": "cdn.example.com/lyrics/101.lrc?v=2"}
                    },
                    "102": {
                      "title": "Override Track"
                    }
                  },
                  "albums": {
                    "2001": {
                      "title": "Deleted LP",
                      "coverUri": "cdn.example.com/covers/2001.png",
                      "releaseDate": "2019-05-01T00:00:00+03:00",
                      "artists": [{"id": 55, "name": "Artist One"}],
                      "volumes": [[{"id": "101"}, {"id": "102"}]]
                    }
                  },
                  "artists": {
                    "55": {"__fckCensor": {"popular": ["102", "101"]}}
                  },
                  "artistsInsertions": {
                    "55": {
                      "tracks": [{"releaseId": "101", "index": 0}],
                      "albums": [{"releaseId": "2001", "index": 0}]
                    }
                  }
                },
                {
                  "tracksStorages": [
                    {
                      "urlTemplate": "cdn.example.com/new/%%",
                      "trackIds": [],
                      "tracks": {
                        "101": {"url": "cdn.example.com/explicit/101.mp3", "v": "9"}
                      }
                    }
                  ]
                },
                {
                  "supportedVersions": {"min": "99.0.0"},
                  "tracks": {"999": {"title": "Ignored Future Track"}}
                }
              ]
            }
        """.trimIndent()

        val catalog = FckCensorParser.parse(raw)
        assertNull(catalog.tracksById["999"])
        assertEquals("https://cdn.example.com/explicit/101.mp3?v=9", catalog.audioByTrackId["101"]?.url)
        assertEquals("https://cdn.example.com/old/102?v=7", catalog.audioByTrackId["102"]?.url)
        assertEquals(185_000L, catalog.tracksById["102"]?.durationMs)
        assertEquals("cdn.example.com/covers/2001.png", catalog.tracksById["101"]?.coverUri)
        assertEquals("2001", catalog.tracksById["101"]?.albumId)
        assertEquals("https://cdn.example.com/lyrics/101.lrc?v=2", catalog.tracksById["101"]?.lyricsUrl)
        assertEquals(listOf("102", "101"), catalog.artistsById["55"]?.popularTrackIds)
        assertTrue("2001" in catalog.albumIdsByArtistId[55L].orEmpty())
    }

    @Test
    fun `repository refreshes catalog with etag, patches tracks, lyrics, albums, search and artist pages`() = runBlocking {
        val root = Files.createTempDirectory("fc-test-root").toFile()
        val cache = Files.createTempDirectory("fc-test-cache").toFile()
        val server = MockWebServer()
        server.start()
        try {
            val lrcUrl = server.url("/lyrics/500.lrc").toString()
            val listJson = """
                {
                  "sources": [
                    {
                      "tracksStorages": [
                        {
                          "urlTemplate": "${server.url("/audio/%%")}",
                          "trackIds": [{"id": "500", "v": "1", "durationMs": 210000}]
                        }
                      ],
                      "tracks": {
                        "500": {
                          "title": "Uncensored Track",
                          "artists": [{"id": 77, "name": "Free Artist"}],
                          "__fckCensor": {"lyrics": "$lrcUrl"}
                        }
                      },
                      "albums": {
                        "9001": {
                          "title": "Restored Album",
                          "coverUri": "cdn.example.com/9001.png",
                          "year": 2020,
                          "artists": [{"id": 77, "name": "Free Artist"}],
                          "volumes": [[{"id": "500"}]]
                        }
                      },
                      "artists": {
                        "77": {"__fckCensor": {"popular": ["500"]}}
                      }
                    }
                  ]
                }
            """.trimIndent()

            var listCalls = 0
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    return when (request.path) {
                        "/list_v2.json" -> {
                            listCalls++
                            if (request.getHeader("If-None-Match") == "\"fc-v1\"") {
                                MockResponse().setResponseCode(304)
                            } else {
                                MockResponse()
                                    .setResponseCode(200)
                                    .addHeader("ETag", "\"fc-v1\"")
                                    .setBody(listJson)
                            }
                        }
                        "/lyrics/500.lrc" -> MockResponse()
                            .setResponseCode(200)
                            .setBody("[00:01.50]Clean line")
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }

            val paths = object : PlatformPaths {
                override val filesDir: File = root
                override val cacheDir: File = cache
            }
            val prefs = AppPreferences(memoryKv(), blobDir = root)
            prefs.setFckCensorMirrorUrl(server.url("/list_v2.json").toString())

            val repo = FckCensorRepository(
                paths = paths,
                httpClient = OkHttpClient(),
                prefs = prefs,
                autoRefreshOnInit = false,
            )

            // Explicit refresh gets 200 and parses catalog
            val res = repo.forceRefresh().getOrThrow()
            assertEquals(1, res.tracksCount)
            assertEquals(1, res.albumsCount)
            assertEquals(1, res.replacementsCount)
            assertTrue(repo.isTrackAffected("500"))
            assertNotNull(repo.resolveAudioStreamSource("500"))

            // Conditional ensureFresh gets 304 and retains loaded catalog
            repo.ensureFresh(minIntervalMs = 0L)
            assertEquals(2, listCalls)
            assertTrue(repo.isTrackAffected("500"))

            // Patch unavailable Yandex track
            val patched = repo.patchTrack(
                Track(id = "500", title = "Censored ***", artists = "", available = false),
            )
            assertEquals("Uncensored Track", patched.title)
            assertEquals("Free Artist", patched.artists)
            assertTrue(patched.available)
            assertEquals(210_000L, patched.durationMs)

            // Restore missing/deleted album
            val (albCrate, albTracks) = repo.mergeAlbumWithTracks(9001L, null, emptyList())!!
            assertEquals("Restored Album", albCrate.title)
            assertEquals(1, albTracks.size)
            assertEquals("Uncensored Track", albTracks.first().title)

            // Augment search & artist page
            val augmentedSearch = repo.augmentSearchResults(
                query = "Uncensored",
                type = "all",
                current = GlobalSearchResults(emptyList(), emptyList(), emptyList(), emptyList()),
            )
            assertEquals(1, augmentedSearch.tracks.size)

            val artistPage = repo.applyArtistPagePatches(
                artistId = 77L,
                data = ArtistPageData(77L, "Free Artist", null, emptyList(), emptyList(), emptyList()),
                hydrateTracks = { emptyList() },
            )
            assertEquals(1, artistPage.popularTracks.size)
            assertEquals(1, artistPage.albums.size)

            // Fetch synced lyrics
            val lyrics = repo.fetchLyrics("500")
            assertTrue(lyrics is LyricsResult.Synced)
            assertEquals("Clean line", (lyrics as LyricsResult.Synced).lines.first().text)

            // Toggling disabled hides patches without deleting disk cache
            prefs.setFckCensorEnabled(false)
            assertFalse(repo.isTrackAffected("500"))
            assertNull(repo.resolveAudioStreamSource("500"))
        } finally {
            server.shutdown()
            root.deleteRecursively()
            cache.deleteRecursively()
        }
    }
}
