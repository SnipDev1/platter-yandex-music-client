package com.platter.music.data.api

import com.platter.music.data.local.AppPreferences
import com.platter.music.data.local.OfflineDownloadManager
import com.platter.music.data.local.SoundCloudCoverCoilInterceptor
import com.platter.music.data.repository.MusicRepository
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.SearchSourceFilter
import com.platter.music.domain.model.SoundCloudRoutingMode
import com.platter.music.domain.model.Track
import com.platter.music.platform.KeyValueStore
import com.platter.music.ui.theme.EnglishStrings
import com.platter.music.ui.theme.RussianStrings
import com.platter.music.domain.model.TrackProvider
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.domain.model.fromSoundCloudArtistId
import com.platter.music.domain.model.fromSoundCloudTrackId
import com.platter.music.domain.model.isSoundCloudArtistId
import com.platter.music.domain.model.isSoundCloudTrackId
import com.platter.music.domain.model.toSoundCloudArtistId
import com.platter.music.domain.model.toSoundCloudTrackId
import com.platter.music.ui.auth.cleanAndroidWebViewUserAgent
import com.platter.music.ui.auth.extractSoundCloudTokenFromAuthHeader
import com.platter.music.ui.auth.extractSoundCloudTokenFromCookies
import com.platter.music.ui.auth.extractSoundCloudTokenFromUrl
import com.platter.music.ui.auth.normalizeSoundCloudToken
import java.net.Proxy
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SoundCloudSupportTest {
    @Test
    fun idMappingAndCoverSizingPreserveYandexBehavior() {
        val scTrackId = toSoundCloudTrackId(1948273612L)
        assertEquals("sc_1948273612", scTrackId)
        assertTrue(isSoundCloudTrackId(scTrackId))
        assertEquals(1948273612L, fromSoundCloudTrackId(scTrackId))
        assertFalse(isSoundCloudTrackId("38222696"))
        assertNull(fromSoundCloudTrackId("38222696"))

        val scArtistId = toSoundCloudArtistId(4211L)
        assertTrue(isSoundCloudArtistId(scArtistId))
        assertEquals(4211L, fromSoundCloudArtistId(scArtistId))
        assertFalse(isSoundCloudArtistId(41052L))

        val tr = Track(id = scTrackId, title = "Wave", artists = "Artist")
        assertEquals(TrackProvider.SOUNDCLOUD, tr.provider)

        assertEquals(
            "https://avatars.yandex.net/get-music-content/1/abc/600x600",
            formatYandexCoverUrl("avatars.yandex.net/get-music-content/1/abc/%%", 600),
        )
        assertEquals(
            "https://i1.sndcdn.com/artworks-0001-t500x500.jpg",
            formatYandexCoverUrl("https://i1.sndcdn.com/artworks-0001-large.jpg", 600),
        )
        assertEquals(
            "https://i1.sndcdn.com/avatars-0001-t300x300.png",
            formatYandexCoverUrl("https://i1.sndcdn.com/avatars-0001-t50x50.png", 200),
        )
    }

    @Test
    fun parsesHlsMediaAndMasterPlaylists() {
        val mediaM3u8 = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-MAP:URI="/media/init.mp4"
            #EXTINF:5.0,
            /media/seg1.m4s
            #EXTINF:5.0,
            https://cf-hls-media.sndcdn.com/media/seg2.m4s
            #EXT-X-ENDLIST
        """.trimIndent()
        val parsed = SoundCloudHlsParser.parse(mediaM3u8, "https://cf-hls-media.sndcdn.com/playlist/p.m3u8")
        assertFalse(parsed.isMasterPlaylist)
        assertEquals("https://cf-hls-media.sndcdn.com/media/init.mp4", parsed.initSegmentUrl)
        assertEquals(
            listOf(
                "https://cf-hls-media.sndcdn.com/media/seg1.m4s",
                "https://cf-hls-media.sndcdn.com/media/seg2.m4s",
            ),
            parsed.segmentUrls,
        )

        val masterM3u8 = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=128000
            variant/128.m3u8
        """.trimIndent()
        val master = SoundCloudHlsParser.parse(masterM3u8, "https://cf-hls-media.sndcdn.com/playlist/master.m3u8")
        assertTrue(master.isMasterPlaylist)
        assertEquals(listOf("https://cf-hls-media.sndcdn.com/playlist/variant/128.m3u8"), master.variantUrls)
    }

    @Test
    fun parsesProxySpecsAndMatchesSoundCloudHostsOnly() {
        val socks = SoundCloudProxySupport.parseProxySpec("socks5://user:pass@127.0.0.1:10808")!!
        assertEquals(Proxy.Type.SOCKS, socks.type)
        assertEquals("127.0.0.1", socks.host)
        assertEquals(10808, socks.port)
        assertEquals("user", socks.username)
        assertEquals("pass", socks.password)

        val httpBare = SoundCloudProxySupport.parseProxySpec("10.0.0.2:8080")!!
        assertEquals(Proxy.Type.HTTP, httpBare.type)
        assertEquals("10.0.0.2", httpBare.host)
        assertEquals(8080, httpBare.port)

        assertNull(SoundCloudProxySupport.parseProxySpec("   "))
        assertTrue(SoundCloudProxySupport.isSoundCloudHost("api-v2.soundcloud.com"))
        assertTrue(SoundCloudProxySupport.isSoundCloudHost("cf-media.sndcdn.com"))
        assertFalse(SoundCloudProxySupport.isSoundCloudHost("api.music.yandex.net"))
        assertFalse(SoundCloudProxySupport.isSoundCloudHost("89.189.177.216"))
    }

    @Test
    fun goPlusFallbackMatcherAcceptsExactFullMatchAndRejectsPreviewOrMismatch() {
        val src = Track(
            id = "sc_100",
            title = "Night Drive (Official Audio)",
            artists = "Artist One",
            durationMs = 200_000L,
        )
        val good = Track(
            id = "ym_555",
            title = "Night Drive",
            artists = "Artist One",
            durationMs = 202_000L,
        )
        val preview = Track(
            id = "sc_101",
            title = "Night Drive",
            artists = "Artist One",
            durationMs = 30_000L,
        )
        val wrongArtist = Track(
            id = "ym_999",
            title = "Night Drive",
            artists = "Completely Different",
            durationMs = 200_000L,
        )
        assertTrue(SoundCloudFallbackMatcher.isStrongMatch(src, good))
        assertFalse(SoundCloudFallbackMatcher.isStrongMatch(src, src))
        assertFalse(SoundCloudFallbackMatcher.isStrongMatch(src, preview))
        assertFalse(SoundCloudFallbackMatcher.isStrongMatch(src, wrongArtist))
    }

    @Test
    fun parsesSoundCloudDeepLinksAndIgnoresSignIn() {
        assertEquals(
            YandexMusicDeepLink.SoundCloudUrl("https://soundcloud.com/artist/track-name"),
            YandexMusicLinkParser.parse("https://soundcloud.com/artist/track-name?si=abc"),
        )
        assertEquals(
            YandexMusicDeepLink.SoundCloudUrl("https://on.soundcloud.com/xyz123"),
            YandexMusicLinkParser.parse("https://on.soundcloud.com/xyz123"),
        )
        assertEquals(
            YandexMusicDeepLink.SoundCloudUrl("https://soundcloud.com/artist/sets/album"),
            YandexMusicLinkParser.parse("soundcloud://artist/sets/album"),
        )
        assertNull(YandexMusicLinkParser.parse("https://soundcloud.com/signin"))
    }

    @Test
    fun extractsSoundCloudTokensFromCookiesHeadersUrlsAndCleansWebViewUa() {
        val sampleJwt = "2-298471-99887766-" + ("x".repeat(1200))
        assertEquals(sampleJwt, normalizeSoundCloudToken("  \"OAuth $sampleJwt\"  "))
        assertEquals("abc123456", normalizeSoundCloudToken("bearer%20abc123456".replace("bearer%20", "Bearer ")))
        assertNull(normalizeSoundCloudToken("short"))
        assertNull(normalizeSoundCloudToken("has space inside token"))

        assertEquals(
            sampleJwt,
            extractSoundCloudTokenFromCookies("sc_anonymous_id=123; oauth_token=\"$sampleJwt\"; other=1"),
        )
        assertNull(extractSoundCloudTokenFromCookies("sc_anonymous_id=123"))

        assertEquals(sampleJwt, extractSoundCloudTokenFromAuthHeader("OAuth $sampleJwt"))
        assertEquals(sampleJwt, extractSoundCloudTokenFromAuthHeader("bearer $sampleJwt"))
        assertNull(extractSoundCloudTokenFromAuthHeader("Basic dXNlcjpwYXNz"))

        assertEquals(
            sampleJwt,
            extractSoundCloudTokenFromUrl("https://m.soundcloud.com/signin/callback#oauth_token=$sampleJwt&state=1"),
        )
        assertEquals(
            sampleJwt,
            extractSoundCloudTokenFromUrl("https://secure.soundcloud.com/callback?access_token=$sampleJwt"),
        )
        assertNull(extractSoundCloudTokenFromUrl("https://evil.example.com/callback#oauth_token=$sampleJwt"))

        val cleanedUa = cleanAndroidWebViewUserAgent(
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UP1A; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.200 Mobile Safari/537.36",
        )
        assertFalse("; wv" in cleanedUa)
        assertFalse("Version/4.0" in cleanedUa)
        assertTrue("Chrome/131.0.6778.200" in cleanedUa)
    }

    @Test
    fun soundCloudCoverInterceptorHelpersAndOfflineCanonicalKeysWorkAcrossSizes() {
        assertTrue(SoundCloudCoverCoilInterceptor.isSndcdnImageUrl("https://i1.sndcdn.com/artworks-abc-t500x500.jpg"))
        assertTrue(SoundCloudCoverCoilInterceptor.isSndcdnImageUrl("https://a1.sndcdn.com/images/default_avatar_large.png"))
        assertFalse(SoundCloudCoverCoilInterceptor.isSndcdnImageUrl("https://avatars.yandex.net/get-music-content/1/2/600x600"))
        assertFalse(SoundCloudCoverCoilInterceptor.isSndcdnImageUrl("content://media/external/audio/albumart/9"))

        assertEquals(
            "https://i1.sndcdn.com/artworks-abc-large.jpg",
            SoundCloudCoverCoilInterceptor.toLargeFallbackUrl("https://i1.sndcdn.com/artworks-abc-t500x500.jpg"),
        )
        assertEquals(
            "https://i1.sndcdn.com/avatars-xyz-large.png",
            SoundCloudCoverCoilInterceptor.toLargeFallbackUrl("https://i1.sndcdn.com/avatars-xyz-t300x300.png"),
        )
        assertNull(SoundCloudCoverCoilInterceptor.toLargeFallbackUrl("https://i1.sndcdn.com/artworks-abc-large.jpg"))

        val kLarge = OfflineDownloadManager.canonicalCoverKey("https://i1.sndcdn.com/artworks-abc-large.jpg")
        val k300 = OfflineDownloadManager.canonicalCoverKey("https://i1.sndcdn.com/artworks-abc-t300x300.jpg")
        val k500 = OfflineDownloadManager.canonicalCoverKey("https://i1.sndcdn.com/artworks-abc-t500x500.jpg")
        assertTrue(kLarge != null && kLarge == k300 && k300 == k500)
    }

    @Test
    fun rejectsEncryptedDrmTranscodingsAndAllowsSoundCloudCloudHost() {
        assertTrue(SoundCloudProxySupport.isSoundCloudHost("playback.media-streaming.soundcloud.cloud"))

        val drmOnly = listOf(
            ScTranscodingDto(
                url = "https://api-v2.soundcloud.com/media/1/stream/cbc-encrypted-hls",
                format = ScTranscodingFormatDto(protocol = "cbc-encrypted-hls", mimeType = "audio/mp4"),
            ),
            ScTranscodingDto(
                url = "https://api-v2.soundcloud.com/media/1/stream/ctr-encrypted-hls",
                format = ScTranscodingFormatDto(protocol = "ctr-encrypted-hls", mimeType = "audio/mp4"),
            ),
        )
        assertNull(SoundCloudApi.chooseBestTranscoding(drmOnly))

        val openHls = ScTranscodingDto(
            url = "https://api-v2.soundcloud.com/media/2/stream/hls",
            snipped = false,
            format = ScTranscodingFormatDto(protocol = "hls", mimeType = "audio/mp4; codecs=\"mp4a.40.2\""),
        )
        val picked = SoundCloudApi.chooseBestTranscoding(drmOnly + openHls)
        assertEquals(openHls.url, picked?.url)
    }

    @Test
    fun formatsLikesCrateTitlesWithoutMiddleDotAndPersistsSourceFilters() {
        val allLikes = Crate(id = MusicRepository.ALL_LIKES_CRATE_ID, type = CrateType.LIKES, title = "Мне нравится")
        val ymLikesDual = Crate(id = MusicRepository.LIKES_CRATE_ID, type = CrateType.LIKES, title = "Мне нравится YM")
        val ymLikesSingle = Crate(id = MusicRepository.LIKES_CRATE_ID, type = CrateType.LIKES, title = "Мне нравится")
        val scLikesDual = Crate(id = MusicRepository.SC_LIKES_CRATE_ID, type = CrateType.LIKES, title = "Мне нравится SC")
        val scLikesSingle = Crate(id = MusicRepository.SC_LIKES_CRATE_ID, type = CrateType.LIKES, title = "Мне нравится")

        assertEquals("Likes", EnglishStrings.crateTitle(allLikes))
        assertEquals("Likes YM", EnglishStrings.crateTitle(ymLikesDual))
        assertEquals("Likes", EnglishStrings.crateTitle(ymLikesSingle))
        assertEquals("Likes SC", EnglishStrings.crateTitle(scLikesDual))
        assertEquals("Likes", EnglishStrings.crateTitle(scLikesSingle))

        assertEquals("Мне нравится", RussianStrings.crateTitle(allLikes))
        assertEquals("Мне нравится YM", RussianStrings.crateTitle(ymLikesDual))
        assertEquals("Мне нравится SC", RussianStrings.crateTitle(scLikesDual))
        assertFalse("·" in RussianStrings.crateTitle(scLikesDual))

        val memStore = newMemStore()
        val prefs1 = AppPreferences(memStore)
        prefs1.setCollectionSourceFilter(SearchSourceFilter.SOUNDCLOUD)
        prefs1.setSearchSourceFilter(SearchSourceFilter.YANDEX)
        val prefs2 = AppPreferences(memStore)
        assertEquals(SearchSourceFilter.SOUNDCLOUD, prefs2.settings.value.collectionSourceFilter)
        assertEquals(SearchSourceFilter.YANDEX, prefs2.settings.value.searchSourceFilter)
    }

    @Test
    fun soundCloudSearchOmitsAuthRetriesAnonymouslyAndPropagatesAllFailures() = runBlocking {
        val seenAuthByPath = mutableListOf<Pair<String, String?>>()
        var failSearch = false
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                seenAuthByPath += path to req.header("Authorization")

                val (code, jsonBody) = when {
                    failSearch && path.startsWith("/search/") -> 503 to """{"errors":[{"error_message":"Service Unavailable"}]}"""
                    path == "/search/tracks" -> 200 to """{"collection":[{"id":101,"title":"Found Track","duration":180000,"user":{"id":10,"username":"ArtistA"}}]}"""
                    path == "/search/users" -> 200 to """{"collection":[{"id":20,"username":"Found Artist"}]}"""
                    path == "/search/playlists" -> 200 to """{"collection":[{"id":301,"title":"Found Mix","track_count":4,"is_album":false}]}"""
                    path == "/search/albums" -> 200 to """{"collection":[{"id":401,"title":"Found Album","track_count":8,"is_album":true}]}"""
                    path == "/tracks" -> {
                        if (req.header("Authorization") != null) {
                            401 to """{"error":"invalid_token"}"""
                        } else {
                            200 to """[{"id":555,"title":"Public Retry Track","duration":120000,"user":{"id":5,"username":"ArtistB"}}]"""
                        }
                    }
                    else -> 404 to "{}"
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("OK")
                    .body(jsonBody.toResponseBody("application/json; charset=utf-8".toMediaType()))
                    .build()
            }
            .build()

        val prefs = AppPreferences(newMemStore()).apply {
            setSoundCloudRoutingMode(SoundCloudRoutingMode.DIRECT)
            saveCachedSoundCloudClientId("AbCdEfGhIjKlMnOpQrStUvWxYz123456")
        }
        val scApi = SoundCloudApi(
            tokenProvider = { "expired-oauth-token-12345" },
            prefs = prefs,
            statsApi = PlatterStatsApi(baseUrl = "https://127.0.0.1:9", httpClient = mockClient),
            statsJwtProvider = { null },
            baseClient = mockClient,
        )

        val searchRes = scApi.search("daft punk", "all")
        assertEquals(1, searchRes.tracks.size)
        assertEquals("sc_101", searchRes.tracks.first().id)
        assertEquals(1, searchRes.artists.size)
        assertEquals(1, searchRes.playlists.size)
        assertEquals(1, searchRes.albums.size)
        val searchCalls = seenAuthByPath.filter { it.first.startsWith("/search/") }
        assertEquals(4, searchCalls.size)
        assertTrue(searchCalls.all { it.second == null })

        // Public non-search endpoint retries anonymously after 401 with bad token
        seenAuthByPath.clear()
        val tracks = scApi.getTracksByIds(listOf(555L))
        assertEquals(1, tracks.size)
        assertEquals("sc_555", tracks.first().id)
        assertEquals(listOf("/tracks" to "OAuth expired-oauth-token-12345", "/tracks" to null), seenAuthByPath)

        // When all requested search endpoints fail, search() throws instead of returning empty
        failSearch = true
        try {
            scApi.search("daft punk", "all")
            fail("Expected SoundCloudApiException when all search sections fail")
        } catch (expected: SoundCloudApiException) {
            assertEquals(503, expected.statusCode)
        }
    }

    private fun newMemStore(): KeyValueStore = object : KeyValueStore {
        private val map = HashMap<String, String>()
        private val sets = HashMap<String, Set<String>>()
        override fun getString(key: String, defaultValue: String?): String? = map[key] ?: defaultValue
        override fun putString(key: String, value: String) { map[key] = value }
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = map[key]?.toBooleanStrictOrNull() ?: defaultValue
        override fun putBoolean(key: String, value: Boolean) { map[key] = value.toString() }
        override fun getLong(key: String, defaultValue: Long): Long = map[key]?.toLongOrNull() ?: defaultValue
        override fun putLong(key: String, value: Long) { map[key] = value.toString() }
        override fun getStringSet(key: String, defaultValue: Set<String>): Set<String> = sets[key] ?: defaultValue
        override fun putStringSet(key: String, value: Set<String>) { sets[key] = value }
        override fun remove(key: String) { map.remove(key); sets.remove(key) }
    }
}
