package com.platter.music.playback

import com.platter.music.data.api.RoomSyncClient
import com.platter.music.data.api.YandexMusicApi
import com.platter.music.data.api.YnisonSyncClient
import com.platter.music.data.local.AppPreferences
import com.platter.music.data.local.OfflineDownloadManager
import com.platter.music.data.local.PlatterDao
import com.platter.music.data.repository.MusicRepository
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.platform.CoverAccentExtractor
import com.platter.music.platform.CoverThemePalette
import com.platter.music.platform.KeyValueStore
import com.platter.music.platform.LocalAudioProvider
import com.platter.music.platform.PlaybackBackend
import com.platter.music.platform.PlatformPaths
import com.platter.music.platform.SecureTokenStore
import com.platter.music.platform.VinylAudioOutput
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import java.nio.file.Files
import java.util.Collections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackNeighborTest {
    private lateinit var tempDir: File
    private lateinit var dummyAudioFile: File
    private lateinit var controller: PlaybackController
    private val warmedUrls = Collections.synchronizedList(mutableListOf<String>())

    private val paletteById = mapOf(
        "1" to CoverThemePalette(0xFF110000.toInt(), 0xFF111100.toInt(), isLightCover = false, coverWhiteness = 0.05f),
        "2" to CoverThemePalette(0xFF220000.toInt(), 0xFF222200.toInt(), isLightCover = false, coverWhiteness = 0.10f),
        "3" to CoverThemePalette(0xFF330000.toInt(), 0xFF333300.toInt(), isLightCover = false, coverWhiteness = 0.15f),
        "4" to CoverThemePalette(0xFF440000.toInt(), 0xFF444400.toInt(), isLightCover = false, coverWhiteness = 0.20f),
        "5" to CoverThemePalette(0xFF550000.toInt(), 0xFF555500.toInt(), isLightCover = false, coverWhiteness = 0.25f),
        "6" to CoverThemePalette(0xFF660000.toInt(), 0xFF666600.toInt(), isLightCover = false, coverWhiteness = 0.30f),
    )

    private fun track(num: Int): Track = Track(
        id = "t_$num",
        title = "Track $num",
        artists = "Artist $num",
        coverUri = "avatars.yandex.net/get-music-content/100/$num/%%",
        durationMs = 180_000L,
        localUri = dummyAudioFile.absolutePath,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        tempDir = Files.createTempDirectory("platter-neighbor-test").toFile()
        dummyAudioFile = File(tempDir, "dummy.mp3").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        warmedUrls.clear()

        val kv = object : KeyValueStore {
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
        val prefs = AppPreferences(kv, blobDir = tempDir)
        val paths = object : PlatformPaths {
            override val filesDir: File = File(tempDir, "files").apply { mkdirs() }
            override val cacheDir: File = File(tempDir, "cache").apply { mkdirs() }
        }
        val dao = Proxy.newProxyInstance(
            PlatterDao::class.java.classLoader,
            arrayOf(PlatterDao::class.java),
        ) { _, method, _ ->
            when {
                method.returnType == kotlinx.coroutines.flow.Flow::class.java -> emptyFlow<Any>()
                method.returnType == Boolean::class.javaPrimitiveType -> false
                method.returnType == Int::class.javaPrimitiveType -> 0
                method.returnType == Long::class.javaPrimitiveType -> 0L
                method.returnType == List::class.java -> emptyList<Any>()
                else -> null
            }
        } as PlatterDao

        val offlineClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { throw IOException("offline test client") })
            .build()
        val api = YandexMusicApi(tokenProvider = { null }, baseUrl = "http://127.0.0.1:1", client = offlineClient)
        val offlineManager = OfflineDownloadManager(paths = paths, api = api, dao = dao, prefs = prefs)
        val localAudioProvider = object : LocalAudioProvider {
            override fun hasPermission(): Boolean = false
            override fun scanDeviceAudio(): List<Track> = emptyList()
        }
        val tokenStore = object : SecureTokenStore {
            override fun saveToken(token: String) = Unit
            override fun getToken(): String? = null
            override fun clearToken() = Unit
            override fun saveStatsSession(uid: Long, jwt: String) = Unit
            override fun getStatsJwt(expectedUid: Long): String? = null
            override fun clearStatsSession() = Unit
        }
        val repository = MusicRepository(
            paths = paths,
            localAudioProvider = localAudioProvider,
            api = api,
            dao = dao,
            tokenStore = tokenStore,
            prefs = prefs,
            offlineManager = offlineManager,
        ).apply {
            onWarmCoverUrls = { urls -> warmedUrls.addAll(urls) }
        }

        val backend = object : PlaybackBackend {
            override val isConnected: Boolean = true
            override val isPlaying: Boolean = false
            override val isReady: Boolean = true
            override val isBuffering: Boolean = false
            override var currentMediaId: String? = null
            override val currentPositionMs: Long = 0L
            override val durationMs: Long = 180_000L
            override var volume: Float = 1f
            override var playbackSpeed: Float = 1f
            override var playbackPitch: Float = 1f

            override fun addListener(listener: PlaybackBackend.Listener) = Unit
            override fun removeListener(listener: PlaybackBackend.Listener) = Unit
            override suspend fun awaitReady() = Unit
            override fun setMediaItem(mediaId: String, url: String, title: String, artist: String, album: String?, artworkUrl: String?, cacheKey: String?) {
                currentMediaId = mediaId
            }
            override fun prepare() = Unit
            override fun play() = Unit
            override fun pause() = Unit
            override fun stop() = Unit
            override fun seekTo(positionMs: Long) = Unit
            override fun setPlayWhenReady(playWhenReady: Boolean) = Unit
            override fun clearMediaItems() = Unit
            override fun setNextMediaItem(mediaId: String, url: String, title: String, artist: String, album: String?, artworkUrl: String?, cacheKey: String?) = Unit
            override fun clearUpcomingMediaItems() = Unit
            override fun syncTrackState(isLiked: Boolean, isDisliked: Boolean, hasNext: Boolean, hasPrev: Boolean) = Unit
            override fun resetTimeline(positionMs: Long) = Unit
            override fun setPlaybackParams(speed: Float, pitch: Float) = Unit
        }

        val audioOutput = object : VinylAudioOutput {
            override fun playOneShot(samples: ShortArray, sampleRate: Int, gain: Float) = Unit
            override fun startCrackleLoop(samples: ShortArray, sampleRate: Int, volume: Float) = Unit
            override fun stopCrackleLoop() = Unit
            override fun openScrubStream(sampleRate: Int): VinylAudioOutput.ScrubStream? = null
        }

        val extractor = object : CoverAccentExtractor {
            override suspend fun extractColors(coverUrl: String?): Pair<Int?, Int?> = null to null
            override suspend fun extractPalette(coverUrl: String?): CoverThemePalette {
                val id = paletteById.keys.firstOrNull { coverUrl?.contains("/100/$it/") == true }
                return paletteById[id] ?: CoverThemePalette(null, null, null)
            }
        }

        controller = PlaybackController(
            backend = backend,
            repository = repository,
            prefs = prefs,
            vinylSound = VinylSoundEngine(audioOutput),
            scrubAudioBuffer = ScrubAudioBuffer(),
            ynisonClient = YnisonSyncClient(offlineClient, tokenProvider = { null }),
            roomClient = RoomSyncClient(offlineClient, jwtProvider = { null }, deviceIdProvider = { "dev" }, nicknameProvider = { "test" }),
            coverAccentExtractor = extractor,
            cloudSyncClient = null,
            isDesktop = true,
        )
    }

    @After
    fun tearDown() {
        controller.resetForLogout()
        Dispatchers.resetMain()
        tempDir.deleteRecursively()
    }

    private suspend fun awaitState(predicate: (PlayerState) -> Boolean) {
        repeat(200) {
            if (predicate(controller.state.value)) return
            delay(10L)
        }
        assertTrue("Timed out waiting for expected PlayerState: ${controller.state.value}", predicate(controller.state.value))
    }

    private fun expectedPrimaryFor(track: Track?): Int? {
        val id = track?.id?.removePrefix("t_") ?: return null
        return paletteById[id]?.primaryArgb
    }

    private fun assertNeighborCoversAndPalettesMatchState(state: PlayerState = controller.state.value) {
        val nextTrack = state.nextTrackIndex()?.let { state.queue.getOrNull(it) }
        val prevTrack = state.prevTrackIndex()?.let { state.queue.getOrNull(it) }
        assertEquals(nextTrack?.coverUrl(600), state.nextCoverUrl)
        assertEquals(prevTrack?.coverUrl(600), state.prevQueueCoverUrl)
        assertEquals(expectedPrimaryFor(nextTrack), state.nextCoverPrimaryArgb)
        assertEquals(expectedPrimaryFor(prevTrack), state.prevCoverPrimaryArgb)
    }

    @Test
    fun `playerState nextCoverUrl and prevQueueCoverUrl respect repeat boundaries`() {
        val q = listOf(track(1), track(2), track(3))
        val atStartOff = PlayerState(queue = q, currentIndex = 0, repeatMode = RepeatMode.OFF)
        assertNull(atStartOff.prevQueueCoverUrl)
        assertEquals(q[1].coverUrl(600), atStartOff.nextCoverUrl)

        val atEndOff = PlayerState(queue = q, currentIndex = 2, repeatMode = RepeatMode.OFF)
        assertEquals(q[1].coverUrl(600), atEndOff.prevQueueCoverUrl)
        assertNull(atEndOff.nextCoverUrl)

        val atStartAll = atStartOff.copy(repeatMode = RepeatMode.ALL)
        assertEquals(q[2].coverUrl(600), atStartAll.prevQueueCoverUrl)
        assertEquals(q[1].coverUrl(600), atStartAll.nextCoverUrl)

        val atEndAll = atEndOff.copy(repeatMode = RepeatMode.ALL)
        assertEquals(q[1].coverUrl(600), atEndAll.prevQueueCoverUrl)
        assertEquals(q[0].coverUrl(600), atEndAll.nextCoverUrl)
    }

    @Test
    fun `playbackController syncs neighbor covers, palettes, and warming across queue mutations`() = runBlocking {
        val t1 = track(1)
        val t2 = track(2)
        val t3 = track(3)
        val t4 = track(4)
        val crate = Crate(id = "alb_1", type = CrateType.ALBUM, title = "Album")

        controller.playCrate(crate, listOf(t1, t2, t3, t4), startIndex = 0)
        // Warm all 4 tracks' palettes into controller's palette cache, then settle on index 1 (t2)
        for (idx in listOf(0, 1, 2, 3, 1)) {
            controller.selectQueueIndex(idx)
            val expected = expectedPrimaryFor(controller.state.value.queue[idx])
            awaitState { it.currentIndex == idx && it.coverPrimaryArgb == expected }
        }
        assertNeighborCoversAndPalettesMatchState()

        // 1. setRepeatMode wraps/unwraps prev/next covers and palettes at queue ends
        controller.selectQueueIndex(0)
        awaitState { it.currentIndex == 0 && it.coverPrimaryArgb == expectedPrimaryFor(t1) }
        warmedUrls.clear()
        controller.setRepeatMode(RepeatMode.ALL)
        assertEquals(t4.coverUrl(600), controller.state.value.prevQueueCoverUrl)
        assertEquals(expectedPrimaryFor(t4), controller.state.value.prevCoverPrimaryArgb)
        assertTrue(warmedUrls.contains(t4.coverUrl(600)!!))

        controller.setRepeatMode(RepeatMode.OFF)
        assertNull(controller.state.value.prevQueueCoverUrl)
        assertNull(controller.state.value.prevCoverPrimaryArgb)

        // 2. toggleShuffle on & off keeps neighbor covers and palettes in sync
        controller.selectQueueIndex(1)
        awaitState { it.currentIndex == 1 && it.coverPrimaryArgb == expectedPrimaryFor(t2) }
        warmedUrls.clear()
        controller.toggleShuffle()
        assertNeighborCoversAndPalettesMatchState()
        controller.state.value.nextCoverUrl?.let { assertTrue(warmedUrls.contains(it)) }
        controller.toggleShuffle()
        assertNeighborCoversAndPalettesMatchState()

        // 3. reverseQueue on & off keeps neighbor covers and palettes in sync
        warmedUrls.clear()
        controller.reverseQueue()
        assertNeighborCoversAndPalettesMatchState()
        controller.state.value.nextCoverUrl?.let { assertTrue(warmedUrls.contains(it)) }
        controller.state.value.prevQueueCoverUrl?.let { assertTrue(warmedUrls.contains(it)) }
        controller.reverseQueue()
        assertNeighborCoversAndPalettesMatchState()

        // 4. moveQueueTrack moves t4 right after currentIndex (1 -> index 2)
        // Queue is [t1, t2(cur), t3, t4] -> move index 3 to 2 -> [t1, t2(cur), t4, t3]
        warmedUrls.clear()
        controller.moveQueueTrack(fromIndex = 3, toIndex = 2)
        assertEquals(t4.coverUrl(600), controller.state.value.nextCoverUrl)
        assertNeighborCoversAndPalettesMatchState()
        assertTrue(warmedUrls.contains(t4.coverUrl(600)!!))

        // 5. removeQueueIndex removes next track t4 (index 2) -> next becomes t3
        warmedUrls.clear()
        controller.removeQueueIndex(2)
        assertEquals(t3.coverUrl(600), controller.state.value.nextCoverUrl)
        assertNeighborCoversAndPalettesMatchState()
        assertTrue(warmedUrls.contains(t3.coverUrl(600)!!))

        // 6. playNext inserts t5 immediately after currentIndex (1) -> next becomes t5
        val t5 = track(5)
        warmedUrls.clear()
        controller.playNext(t5)
        assertEquals(t5.coverUrl(600), controller.state.value.nextCoverUrl)
        assertTrue(warmedUrls.contains(t5.coverUrl(600)!!))

        // 7. addAllToQueue when at last track populates nextCoverUrl and warms first appended track
        val lastIdx = controller.state.value.queue.lastIndex
        controller.selectQueueIndex(lastIdx)
        awaitState { it.currentIndex == lastIdx }
        assertNull(controller.state.value.nextCoverUrl)
        val t6 = track(6)
        val t7 = track(7)
        warmedUrls.clear()
        controller.addAllToQueue(listOf(t6, t7))
        assertEquals(t6.coverUrl(600), controller.state.value.nextCoverUrl)
        assertTrue(warmedUrls.contains(t6.coverUrl(600)!!))
    }
}
