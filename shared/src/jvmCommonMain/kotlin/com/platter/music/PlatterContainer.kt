package com.platter.music

import com.platter.music.data.api.CloudPlaybackSyncClient
import com.platter.music.data.api.FriendsApi
import com.platter.music.data.api.LrclibApi
import com.platter.music.data.api.PlatterStatsApi
import com.platter.music.data.api.RoomSyncClient
import com.platter.music.data.api.RztClient
import com.platter.music.data.api.YandexMusicApi
import com.platter.music.data.api.YnisonSyncClient
import com.platter.music.data.local.AppPreferences
import com.platter.music.data.local.OfflineDownloadManager
import com.platter.music.data.local.PlatterDatabase
import com.platter.music.data.local.WhisperModelManager
import com.platter.music.data.repository.FckCensorRepository
import com.platter.music.data.repository.MusicRepository
import com.platter.music.playback.FriendsController
import com.platter.music.playback.PlaybackController
import com.platter.music.playback.ScrubAudioBuffer
import com.platter.music.playback.VinylSoundEngine
import com.platter.music.platform.CoverAccentExtractor
import com.platter.music.platform.KeyValueStore
import com.platter.music.platform.LocalAudioProvider
import com.platter.music.platform.NoOpWhisperTranscriber
import com.platter.music.platform.PlatformPaths
import com.platter.music.platform.PlatformUiActions
import com.platter.music.platform.PlaybackBackend
import com.platter.music.platform.SecureTokenStore
import com.platter.music.platform.VinylAudioOutput
import com.platter.music.platform.WhisperTranscriber
import com.platter.music.ui.theme.resolveStrings
import okhttp3.OkHttpClient

class PlatterContainer(
    val paths: PlatformPaths,
    val tokenStore: SecureTokenStore,
    keyValueStore: KeyValueStore,
    val database: PlatterDatabase,
    localAudioProvider: LocalAudioProvider,
    vinylAudioOutput: VinylAudioOutput,
    playbackBackend: PlaybackBackend,
    coverAccentExtractor: CoverAccentExtractor,
    val uiActions: PlatformUiActions,
    val scrubAudioBuffer: ScrubAudioBuffer = ScrubAudioBuffer(),
    val preferences: AppPreferences = AppPreferences(keyValueStore, blobDir = paths.filesDir),
    httpClient: OkHttpClient? = null,
    val whisperTranscriber: WhisperTranscriber = NoOpWhisperTranscriber,
) {
    val api = YandexMusicApi(
        tokenProvider = { tokenStore.getToken() },
        client = httpClient,
    )
    val statsApi = PlatterStatsApi(httpClient = api.httpClient)
    val lrclibApi = LrclibApi(httpClient = api.httpClient)
    val whisperModelManager = WhisperModelManager(paths = paths, httpClient = api.httpClient)
    val rztClient = RztClient(
        httpClient = api.httpClient,
        jwtProvider = { force -> repository.getOrRefreshStatsJwt(force) },
    )
    val ynisonClient = YnisonSyncClient(
        httpClient = api.httpClient,
        tokenProvider = { tokenStore.getToken() },
        deviceIdProvider = { preferences.getOrCreateDeviceId() },
        deviceTitleProvider = { uiActions.deviceDisplayName },
        deviceTypeProvider = { if (uiActions.isDesktop) "WEB" else "ANDROID" },
    )
    val fckCensor = FckCensorRepository(
        paths = paths,
        httpClient = api.httpClient,
        prefs = preferences,
    )
    val offlineManager = OfflineDownloadManager(
        paths = paths,
        api = api,
        dao = database.dao(),
        prefs = preferences,
        fckCensor = fckCensor,
    )
    private var trackListenedCallback: (String) -> Unit = {}
    val repository = MusicRepository(
        paths = paths,
        localAudioProvider = localAudioProvider,
        api = api,
        dao = database.dao(),
        tokenStore = tokenStore,
        prefs = preferences,
        offlineManager = offlineManager,
        statsApi = statsApi,
        fckCensor = fckCensor,
        lrclibApi = lrclibApi,
        whisperModelManager = whisperModelManager,
        whisperTranscriber = whisperTranscriber,
        onClearOAuthSession = uiActions::clearOAuthSession,
        onTrackListened = { trackId -> trackListenedCallback(trackId) },
    )
    val roomClient = RoomSyncClient(
        httpClient = api.httpClient,
        jwtProvider = { force -> repository.getOrRefreshStatsJwt(force) },
        deviceIdProvider = { preferences.getOrCreateDeviceId() },
        nicknameProvider = {
            val info = preferences.settings.value.accountInfo
            preferences.getRoomNickname(
                preferences.getPreferredNickname(info?.uid, info?.displayName ?: info?.login),
            )
        },
    )
    val cloudSyncClient = CloudPlaybackSyncClient(
        httpClient = api.httpClient,
        jwtProvider = { force -> repository.getOrRefreshStatsJwt(force) },
        deviceIdProvider = { preferences.getOrCreateDeviceId() },
        deviceNameProvider = { uiActions.deviceDisplayName },
        deviceTypeProvider = { if (uiActions.isDesktop) "DESKTOP" else "ANDROID" },
    )
    val friendsApi = FriendsApi(
        httpClient = api.httpClient,
        jwtProvider = { force -> repository.getOrRefreshStatsJwt(force) },
    )
    private var logicalVolumeProvider: () -> Float = { 1f }
    val vinylSound = VinylSoundEngine(
        audioOutput = vinylAudioOutput,
        volumeProvider = { logicalVolumeProvider() },
    )
    val playbackController = PlaybackController(
        backend = playbackBackend,
        repository = repository,
        prefs = preferences,
        vinylSound = vinylSound,
        scrubAudioBuffer = scrubAudioBuffer,
        ynisonClient = ynisonClient,
        roomClient = roomClient,
        coverAccentExtractor = coverAccentExtractor,
        cloudSyncClient = cloudSyncClient,
        whisperModelManager = whisperModelManager,
        isDesktop = uiActions.isDesktop,
    ).also { controller ->
        logicalVolumeProvider = { if (uiActions.isDesktop) controller.volumeFlow.value else 1f }
    }
    val friendsController = FriendsController(
        friendsApi = friendsApi,
        yandexApi = api,
        cloudSyncClient = cloudSyncClient,
        uiActions = uiActions,
        prefs = preferences,
        deviceIdProvider = { preferences.getOrCreateDeviceId() },
        isAppInForeground = { playbackController.isAppInForeground },
        stringsProvider = { resolveStrings(preferences.settings.value.appLanguage) },
        crateTrackIdsProvider = { crate -> repository.getSyncedTrackIdsForCrate(crate) },
    ).also { controller ->
        trackListenedCallback = { trackId -> controller.markTrackListenedLocally(trackId) }
    }
}
