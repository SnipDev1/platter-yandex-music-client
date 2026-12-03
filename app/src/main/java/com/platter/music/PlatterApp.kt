package com.platter.music

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.platter.music.data.api.PlatterStatsApi
import com.platter.music.data.api.RoomSyncClient
import com.platter.music.data.api.YandexMusicApi
import com.platter.music.data.api.YnisonSyncClient
import com.platter.music.data.local.AppPreferences
import com.platter.music.data.local.OfflineDownloadManager
import com.platter.music.data.local.PlatterDatabase
import com.platter.music.data.local.SecureTokenStore
import com.platter.music.data.repository.MusicRepository
import com.platter.music.playback.PlaybackController
import com.platter.music.playback.ScrubAudioBuffer
import com.platter.music.playback.VinylSoundEngine

class PlatterApp : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(128L * 1024L * 1024L)
                    .build()
            }
            .crossfade(false)
            .build()

    lateinit var tokenStore: SecureTokenStore
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var database: PlatterDatabase
        private set
    lateinit var api: YandexMusicApi
        private set
    lateinit var statsApi: PlatterStatsApi
        private set
    lateinit var ynisonClient: YnisonSyncClient
        private set
    lateinit var roomClient: RoomSyncClient
        private set
    lateinit var offlineManager: OfflineDownloadManager
        private set
    lateinit var repository: MusicRepository
        private set
    lateinit var scrubAudioBuffer: ScrubAudioBuffer
        private set
    lateinit var vinylSound: VinylSoundEngine
        private set
    lateinit var playbackController: PlaybackController
        private set

    /**
     * Live callback set by [com.platter.music.playback.PlatterPlaybackService] so
     * [PlaybackController] can sync lockscreen notification buttons and PCM timeline cursor.
     */
    @Volatile
    var onServiceSyncTrackState: ((isLiked: Boolean, isDisliked: Boolean, hasNext: Boolean, hasPrev: Boolean) -> Unit)? = null

    @Volatile
    var onServiceTimelineReset: ((positionMs: Long) -> Unit)? = null

    @Volatile
    var onServiceAutoTransition: ((mediaId: String) -> Unit)? = null

    override fun onCreate() {
        super.onCreate()
        tokenStore = SecureTokenStore(this)
        preferences = AppPreferences(this)
        database = PlatterDatabase.create(this)
        api = YandexMusicApi(tokenProvider = { tokenStore.getToken() })
        statsApi = PlatterStatsApi(httpClient = api.httpClient)
        ynisonClient = YnisonSyncClient(
            httpClient = api.httpClient,
            tokenProvider = { tokenStore.getToken() },
        )
        offlineManager = OfflineDownloadManager(
            context = this,
            api = api,
            dao = database.dao(),
            prefs = preferences,
        )
        repository = MusicRepository(
            context = this,
            api = api,
            dao = database.dao(),
            tokenStore = tokenStore,
            prefs = preferences,
            offlineManager = offlineManager,
            statsApi = statsApi,
        )
        roomClient = RoomSyncClient(
            httpClient = api.httpClient,
            jwtProvider = { force -> repository.getOrRefreshStatsJwt(force) },
            deviceIdProvider = { preferences.getOrCreateDeviceId() },
            nicknameProvider = {
                val info = preferences.settings.value.accountInfo
                preferences.getRoomNickname(info?.displayName ?: info?.login)
            },
        )
        scrubAudioBuffer = ScrubAudioBuffer()
        vinylSound = VinylSoundEngine()
        playbackController = PlaybackController(
            app = this,
            repository = repository,
            prefs = preferences,
            vinylSound = vinylSound,
            scrubAudioBuffer = scrubAudioBuffer,
            ynisonClient = ynisonClient,
            roomClient = roomClient,
        )
    }
}
