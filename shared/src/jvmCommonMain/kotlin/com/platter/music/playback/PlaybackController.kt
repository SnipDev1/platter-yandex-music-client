package com.platter.music.playback

import com.platter.music.data.api.CloudPlaybackSyncClient
import com.platter.music.data.api.CloudRemotePlaybackState
import com.platter.music.data.api.FriendsLinkRules
import com.platter.music.data.api.HostStateWireRequest
import com.platter.music.data.api.RoomActionWireRequest
import com.platter.music.data.api.RoomClientEvent
import com.platter.music.data.api.RoomPlaybackSnapshotWire
import com.platter.music.data.api.RoomStateWireResponse
import com.platter.music.data.api.RoomSyncClient
import com.platter.music.data.api.YandexMusicLinkParser
import com.platter.music.data.api.YnisonRemoteState
import com.platter.music.data.api.YnisonSyncClient
import com.platter.music.data.api.toCloudPlaybackDto
import com.platter.music.data.local.AppPreferences
import com.platter.music.data.local.OfflineDownloadManager
import com.platter.music.data.local.PlaybackResumeSnapshot
import com.platter.music.data.repository.MusicRepository
import com.platter.music.domain.ListeningStatsCalculator
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.StreamSource
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveTuning
import com.platter.music.platform.AppConfig
import com.platter.music.platform.CoverAccentExtractor
import com.platter.music.platform.CoverThemePalette
import com.platter.music.platform.PlaybackBackend
import com.platter.music.ui.theme.PlatterStrings
import com.platter.music.ui.theme.resolveStrings
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.withTimeoutOrNull

@Immutable
sealed interface ServerAsrState {
    data object Idle : ServerAsrState
    data class Preparing(val trackId: String) : ServerAsrState
    data class Uploading(val trackId: String, val progressPct: Int) : ServerAsrState
    data class Queued(
        val trackId: String,
        val jobId: String,
        val position: Int,
        val queueTotal: Int,
        val etaSeconds: Int,
    ) : ServerAsrState
    data class Processing(
        val trackId: String,
        val jobId: String,
        val progressPct: Int,
        val etaSeconds: Int,
    ) : ServerAsrState
    data class Error(val trackId: String, val message: String) : ServerAsrState
}

@Immutable
data class PlayerState(
    val activeCrate: Crate? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val durationMs: Long = 0L,
    val streamBadge: String = "",
    val isTonearmOnRecord: Boolean = false,
    val isScrubbing: Boolean = false,
    val waveSessionId: String? = null,
    val waveBatchId: String? = null,
    val waveTuning: WaveTuning = WaveTuning(),
    val lyricsResult: LyricsResult = LyricsResult.Unavailable,
    val isLyricsLoading: Boolean = false,
    val serverAsrState: ServerAsrState = ServerAsrState.Idle,
    val coverPrimaryArgb: Int? = null,
    val coverSecondaryArgb: Int? = null,
    val coverIsLight: Boolean? = null,
    val coverWhiteness: Float = 0f,
    val nextCoverPrimaryArgb: Int? = null,
    val nextCoverSecondaryArgb: Int? = null,
    val nextCoverIsLight: Boolean? = null,
    val nextCoverWhiteness: Float = 0f,
    val prevCoverPrimaryArgb: Int? = null,
    val prevCoverSecondaryArgb: Int? = null,
    val prevCoverIsLight: Boolean? = null,
    val prevCoverWhiteness: Float = 0f,
    val errorMessage: String? = null,
    val recordSwapEpoch: Int = 0,
    val previousCoverUrl: String? = null,
    val recordSwapDirection: Int = 1,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isShuffleEnabled: Boolean = false,
    val isReverseOrderEnabled: Boolean = false,
    val isRemoteMirror: Boolean = false,
    val isRemotePlaying: Boolean = false,
    val remoteDeviceName: String? = null,
    val remoteDeviceType: String? = null,
) {
    val isVisuallyPlaying: Boolean
        get() = isPlaying || (isRemoteMirror && isRemotePlaying)

    val isVisuallyTonearmOnRecord: Boolean
        get() = isTonearmOnRecord || (isRemoteMirror && isRemotePlaying)

    val isWaveMode: Boolean
        get() = isWaveCrate(activeCrate)

    val hasNextTrack: Boolean
        get() = queue.isNotEmpty()

    val hasPrevTrack: Boolean
        get() = queue.isNotEmpty() && (currentIndex > 0 || (repeatMode == RepeatMode.ALL && queue.size > 1))

    val nextCoverUrl: String?
        get() = nextTrackIndex()?.let { queue.getOrNull(it)?.coverUrl(600) }

    val prevQueueCoverUrl: String?
        get() = prevTrackIndex()?.let { queue.getOrNull(it)?.coverUrl(600) }

    fun nextTrackIndex(): Int? {
        if (queue.isEmpty()) return null
        return when {
            currentIndex + 1 < queue.size -> currentIndex + 1
            repeatMode == RepeatMode.ALL && queue.size > 1 -> 0
            else -> null
        }
    }

    fun prevTrackIndex(): Int? {
        if (queue.isEmpty()) return null
        return when {
            currentIndex > 0 -> currentIndex - 1
            repeatMode == RepeatMode.ALL && queue.size > 1 -> queue.lastIndex
            else -> null
        }
    }

    fun upcomingTracks(maxCount: Int = 5): List<Pair<Int, Track>> {
        if (queue.isEmpty() || currentIndex !in queue.indices || maxCount <= 0) return emptyList()
        val result = ArrayList<Pair<Int, Track>>(maxCount.coerceAtMost(queue.size))
        for (offset in 1..maxCount) {
            val rawIdx = currentIndex + offset
            val idx = when {
                rawIdx < queue.size -> rawIdx
                repeatMode == RepeatMode.ALL && queue.size > 1 -> rawIdx % queue.size
                else -> break
            }
            if (idx == currentIndex) break
            result += idx to queue[idx]
        }
        return result
    }
}

data class SleepTimerState(
    val remainingMs: Long? = null,
    val untilTrackEnd: Boolean = false,
) {
    val isActive: Boolean get() = untilTrackEnd || (remainingMs != null && remainingMs > 0L)
}

class PlaybackController(
    private val backend: PlaybackBackend,
    private val repository: MusicRepository,
    private val prefs: AppPreferences,
    private val vinylSound: VinylSoundEngine,
    private val scrubAudioBuffer: ScrubAudioBuffer,
    private val ynisonClient: YnisonSyncClient,
    private val roomClient: RoomSyncClient,
    private val coverAccentExtractor: CoverAccentExtractor,
    private val cloudSyncClient: CloudPlaybackSyncClient? = null,
    private val isDesktop: Boolean = false,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun monotonicMs(): Long = System.nanoTime() / 1_000_000L

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMsFlow: StateFlow<Long> = _positionMs.asStateFlow()

    private val _volume = MutableStateFlow(if (isDesktop) prefs.getDesktopVolume() else 1f)
    val volumeFlow: StateFlow<Float> = _volume.asStateFlow()
    private var volumeBeforeMute: Float = _volume.value.takeIf { it > 0.02f } ?: 1f

    private val _sleepTimer = MutableStateFlow(SleepTimerState())
    val sleepTimerFlow: StateFlow<SleepTimerState> = _sleepTimer.asStateFlow()

    private data class PendingAutoWave(
        val sourceTrackId: String,
        val waveCrate: Crate,
        val sessionId: String,
        val batchId: String?,
        val tracks: List<Track>,
        val firstTrack: Track,
        val resolvedSource: StreamSource,
    )

    private var pendingAutoWave: PendingAutoWave? = null
    private var lastYnisonHeartbeatClockMs: Long = 0L
    private var lastLocalTakeoverClockMs: Long = 0L
    private var lastLocalTakeoverWallMs: Long = 0L
    private var lastCloudSyncAppliedMonoMs: Long = 0L
    private var remoteAnchorPosMs: Long = 0L
    private var remoteAnchorMonoMs: Long = 0L
    private var remoteHydratingKey: String? = null
    private var latestRemoteSnapshotForHydration: YnisonRemoteState? = null
    @Volatile
    private var latestLikedIds: Set<String> = emptySet()
    @Volatile
    private var latestDislikedIds: Set<String> = emptySet()
    @Volatile
    private var hasLoadedAuthoritativeLikes: Boolean = false

    private val _roomState = MutableStateFlow(
        ListeningRoomState(
            myDeviceId = prefs.getOrCreateDeviceId(),
            myNickname = defaultRoomNickname(),
        ),
    )
    val roomState: StateFlow<ListeningRoomState> = _roomState.asStateFlow()

    private val _roomNotices = MutableSharedFlow<RoomNoticeEvent>(extraBufferCapacity = 16)
    val roomNotices: SharedFlow<RoomNoticeEvent> = _roomNotices.asSharedFlow()

    private val _pendingRoomJoinCode = MutableStateFlow<String?>(null)
    val pendingRoomJoinCode: StateFlow<String?> = _pendingRoomJoinCode.asStateFlow()

    private val _pendingFriendInviteCode = MutableStateFlow<String?>(null)
    val pendingFriendInviteCode: StateFlow<String?> = _pendingFriendInviteCode.asStateFlow()

    private val _pendingOpenChatId = MutableStateFlow<Long?>(null)
    val pendingOpenChatId: StateFlow<Long?> = _pendingOpenChatId.asStateFlow()

    private val _pendingOpenFriendsHub = MutableStateFlow(false)
    val pendingOpenFriendsHub: StateFlow<Boolean> = _pendingOpenFriendsHub.asStateFlow()

    private val _pendingYandexLink = MutableStateFlow<String?>(null)
    val pendingYandexLink: StateFlow<String?> = _pendingYandexLink.asStateFlow()

    val isAppInForeground: Boolean
        get() = appInForeground

    val isRoomHost: Boolean
        get() = _roomState.value.let { it.isActive && it.isHost }

    val isRoomParticipant: Boolean
        get() = _roomState.value.let { it.isActive && !it.isHost }

    private var lastRoomWire: RoomStateWireResponse? = null
    private var lastReadySentSyncSeq: Long = 0L
    private var lastHostBarrierSyncSeq: Long = 0L
    private var pendingHostBarrierPlay: Boolean = false
    private var pendingRemoteBarrierSyncSeq: Long = 0L
    private var roomStartJob: Job? = null
    private var guestLoadJob: Job? = null
    private var guestLoadingTrackId: String? = null
    private var lastDriftCheckClockMs: Long = 0L
    private var readyWaiter: Pair<String, CompletableDeferred<Unit>>? = null

    private fun livePositionMs(): Long {
        val s = _state.value
        val track = s.currentTrack
        if (!s.isRemoteMirror && track != null && backend.currentMediaId == track.id) {
            return backend.currentPositionMs.coerceAtLeast(0L)
        }
        if (s.isRemoteMirror && s.isRemotePlaying) {
            val dur = (s.durationMs.takeIf { it > 0L } ?: track?.durationMs ?: 0L).coerceAtLeast(remoteAnchorPosMs)
            return (remoteAnchorPosMs + (monotonicMs() - remoteAnchorMonoMs).coerceAtLeast(0L)).coerceIn(0L, dur)
        }
        return _positionMs.value
    }

    private var loadJob: Job? = null
    private var dropTonearmJob: Job? = null
    private var waveStartJob: Job? = null
    private var bootRestoreJob: Job? = null
    private var volumePersistJob: Job? = null
    private var lyricsJob: Job? = null
    private var asrJob: Job? = null
    @Volatile
    private var activeAsrJobId: String? = null
    private var paletteJob: Job? = null
    private var prefetchJob: Job? = null
    private var prefetchNextJob: Job? = null
    private var preloadUpcomingJob: Job? = null
    private var neighborPaletteJob: Job? = null
    private var waveAdvanceJob: Job? = null
    private val paletteCacheLock = Any()
    private val coverPaletteCache = object : LinkedHashMap<String, CoverThemePalette>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CoverThemePalette>?): Boolean =
            size > 64
    }
    private var retryPlaybackJob: Job? = null
    private var autoRetryCount: Int = 0
    private var lastSyncedServiceTuple: List<Any?>? = null
    @Volatile
    private var appInForeground: Boolean = true
    private var pausedSyncsForBackground: Boolean = false
    private data class CachedStreamSource(
        val source: StreamSource,
        val cachedAtMs: Long,
    )
    private val prefetchedSources = LinkedHashMap<String, CachedStreamSource>()
    @Volatile
    private var userPlaybackInitiated = false
    @Volatile
    private var pendingHostBarrierTrackId: String? = null
    private var volumeBeforeScrub: Float = 1f
    private var wasPlayingBeforeScrub: Boolean = false
    private var lastOutOfBufferSeekAtMs: Long = 0L
    private var lastScrubVelocityDegPerSec: Float = 0f
    private var grainBurstJob: Job? = null
    private var sleepTimerJob: Job? = null

    private data class RecapSoundtrackSnapshot(
        val activeCrate: Crate?,
        val queue: List<Track>,
        val originalQueue: List<Track>,
        val currentIndex: Int,
        val currentTrack: Track?,
        val positionMs: Long,
        val wasPlaying: Boolean,
        val repeatMode: RepeatMode,
        val isShuffleEnabled: Boolean,
        val isReverseOrderEnabled: Boolean,
        val waveSessionId: String?,
        val waveBatchId: String?,
    )

    private var recapSoundtrackSnapshot: RecapSoundtrackSnapshot? = null
    @Volatile
    private var isRecapSoundtrackMode: Boolean = false
    @Volatile
    private var keepRecapPlayingUiState: Boolean = false
    private var recapFadeJob: Job? = null

    private var originalQueue: List<Track> = emptyList()
    private val excludedWaveIds = HashSet<String>()
    private var currentPlayId: String? = null
    private var milestoneScrobbleSent: Boolean = false
    private var accumulatedPlayedMs: Long = 0L
    private var lastPlayingTickMs: Long = 0L
    private var lastFlushedPlayedMs: Long = 0L
    private var cloudQueueId: String? = null
    private var remoteSyncJob: Job? = null
    private var persistJob: Job? = null
    private var pendingPersistRemote: Boolean = false

    private var lastLocalPersistClockMs: Long = 0L
    private var lastRemotePersistClockMs: Long = 0L
    private var latestKnownSnapshotAtMs: Long = 0L

    private inline fun <T> runPlaybackCatching(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

    private val playerListener = object : PlaybackBackend.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            scope.launch {
                val now = monotonicMs()
                if (isPlaying) {
                    lastPlayingTickMs = now
                } else {
                    if (lastPlayingTickMs > 0L) {
                        accumulatedPlayedMs += (now - lastPlayingTickMs).coerceAtLeast(0L)
                        lastPlayingTickMs = 0L
                    }
                    scrubAudioBuffer.updateAudioMetrics(0f, 0f)
                }
                _state.update { current ->
                    val effectivePlaying = if (!isPlaying && isRecapSoundtrackMode && keepRecapPlayingUiState && current.isBuffering) {
                        true
                    } else {
                        isPlaying
                    }
                    current.copy(
                        isPlaying = effectivePlaying,
                        isTonearmOnRecord = if (effectivePlaying) true else current.isTonearmOnRecord,
                    )
                }
                updateCracklePlayback()
                if (!isPlaying) maybeStopSyncsForBackground()
            }
        }

        override fun onPlaybackStateChanged(isBuffering: Boolean, isReady: Boolean, isEnded: Boolean) {
            if (isReady) {
                val curMediaId = backend.currentMediaId
                val waiter = readyWaiter
                if (waiter != null && waiter.first == curMediaId && !waiter.second.isCompleted) {
                    waiter.second.complete(Unit)
                }
            }
            scope.launch {
                val dur = if (isReady) backend.durationMs else 0L
                if (isReady && backend.isPlaying) {
                    autoRetryCount = 0
                }
                _state.update { cur ->
                    cur.copy(
                        isBuffering = isBuffering,
                        durationMs = if (dur > 0L) dur else cur.durationMs,
                    )
                }
                if (isReady) {
                    syncServiceTrackState()
                } else if (isEnded) {
                    handleTrackCompleted()
                }
            }
        }

        override fun onAutoTransition(mediaId: String) {
            scope.launch { handleAutoTransitionToTrack(mediaId) }
        }

        override fun onPlayerError(message: String) {
            scope.launch {
                val s = currentStrings()
                val cur = _state.value
                val curTrack = cur.currentTrack
                if (curTrack != null && cur.isTonearmOnRecord && cur.currentIndex in cur.queue.indices && autoRetryCount < 3) {
                    val activeMediaId = backend.currentMediaId
                    val mismatchedIdx = if (activeMediaId != null && activeMediaId != curTrack.id) {
                        cur.queue.indexOfFirst { it.id == activeMediaId }.takeIf { it in cur.queue.indices }
                    } else {
                        null
                    }
                    val targetIdx = mismatchedIdx ?: cur.currentIndex
                    val targetTrack = cur.queue[targetIdx]
                    if (repository.isFckCensorAudioActive(targetTrack.id)) {
                        repository.markFckCensorStreamFailed(targetTrack.id)
                    }
                    prefetchedSources.remove("${targetTrack.id}:${prefs.settings.value.audioQuality.apiValue}")
                    prefetchedSources.remove("${targetTrack.id}:${prefs.settings.value.audioQuality.apiValue}:fc")
                    backend.clearUpcomingMediaItems()
                    val attempt = ++autoRetryCount
                    val delayMs = when (attempt) {
                        1 -> 800L
                        2 -> 2_000L
                        else -> 4_000L
                    }
                    val resumePos = if (mismatchedIdx != null) 0L else livePositionMs()
                    retryPlaybackJob?.cancel()
                    retryPlaybackJob = scope.launch {
                        delay(delayMs)
                        val latest = _state.value
                        if (latest.isTonearmOnRecord && targetIdx in latest.queue.indices && latest.queue[targetIdx].id == targetTrack.id) {
                            if (isRoomParticipant) {
                                val latestWire = lastRoomWire
                                if (latestWire != null && _roomState.value.isActive) {
                                    loadSyncedRoomTrack(targetTrack, targetIdx, latestWire)
                                }
                            } else {
                                loadAndPlayIndex(
                                    index = targetIdx,
                                    playNeedleDrop = false,
                                    animateSwap = false,
                                    initialPositionMs = resumePos,
                                    keepRetryCount = true,
                                )
                            }
                        }
                    }
                    return@launch
                }
                val prefix = s.playbackErrorPrefix
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "$prefix: $message",
                    )
                }
                updateCracklePlayback()
            }
        }
    }

    private fun currentStrings(): PlatterStrings =
        resolveStrings(prefs.settings.value.appLanguage)

    fun persistLocalSnapshotNow() {
        persistPlaybackSnapshot(pushRemote = false)
    }

    fun persistLocalSnapshotBlocking() {
        if (isRoomParticipant) return
        val s = _state.value
        val crate = s.activeCrate ?: return
        if (s.queue.isEmpty() || s.currentIndex !in s.queue.indices) return
        val pos = livePositionMs()
        persistJob?.cancel()
        volumePersistJob?.cancel()
        if (isDesktop) {
            prefs.setDesktopVolume(_volume.value)
        }
        runCatching {
            kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(1_500L) {
                    repository.savePlaybackState(
                        crate = crate,
                        queue = s.queue,
                        currentIndex = s.currentIndex,
                        positionMs = pos,
                        repeatMode = s.repeatMode,
                        isShuffle = s.isShuffleEnabled,
                        isReverseOrder = s.isReverseOrderEnabled,
                        pushRemote = false,
                    )
                }
            }
        }
    }

    init {
        if (isDesktop) {
            backend.volume = _volume.value
        }
        backend.addListener(playerListener)
        roomClient.setEventListener { ev ->
            scope.launch { handleRoomClientEvent(ev) }
        }
        restoreLocalSnapshotOnBoot()
        startPositionTicker()
        observeSettingsForCrackle()
        cloudSyncClient?.let { sync ->
            scope.launch {
                sync.lyricsUpdatedTrackIds.collect { updatedTrackId ->
                    val cur = _state.value.currentTrack
                    if (cur != null && cur.id == updatedTrackId) {
                        fetchLyricsForTrack(cur, resetFirst = false)
                    }
                }
            }
        }
        observeAudioQualityChanges()
        observeAuthoritativeLikes()
    }

    private fun observeAudioQualityChanges() {
        scope.launch {
            prefs.settings
                .map { it.audioQuality }
                .distinctUntilChanged()
                .collect {
                    if (prefetchedSources.isNotEmpty()) {
                        prefetchedSources.clear()
                    }
                    syncUpcomingExoPlayerItem()
                }
        }
    }

    private fun maybeStopSyncsForBackground() {
        if (appInForeground) return
        val s = _state.value
        if (!_roomState.value.isActive && !s.isPlaying && !s.isBuffering) {
            pausedSyncsForBackground = true
            ynisonClient.stop()
            cloudSyncClient?.stop()
        }
    }

    fun setAppInForeground(inForeground: Boolean) {
        if (appInForeground == inForeground) return
        appInForeground = inForeground
        if (!inForeground) {
            maybeStopSyncsForBackground()
        } else if (pausedSyncsForBackground) {
            pausedSyncsForBackground = false
            if (prefs.settings.value.accountInfo != null) {
                startRemoteSync()
            }
        }
    }

    fun resetForLogout() {
        persistJob?.cancel()
        loadJob?.cancel()
        dropTonearmJob?.cancel()
        waveStartJob?.cancel()
        waveAdvanceJob?.cancel()
        prefetchJob?.cancel()
        prefetchNextJob?.cancel()
        preloadUpcomingJob?.cancel()
        neighborPaletteJob?.cancel()
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        recapFadeJob?.cancel()
        grainBurstJob?.cancel()
        volumePersistJob?.cancel()
        retryPlaybackJob?.cancel()
        lyricsJob?.cancel()
        paletteJob?.cancel()
        roomStartJob?.cancel()
        guestLoadJob?.cancel()
        remoteSyncJob?.cancel()
        bootRestoreJob?.cancel()
        abortScrubIfActive()
        stopRemoteSync()
        roomClient.disconnect(sendLeave = true)
        if (backend.isConnected) {
            backend.setPlaybackParams(1.0f, 1.0f)
            backend.pause()
            backend.stop()
            backend.clearMediaItems()
        }
        vinylSound.setCrackleActive(false)
        prefetchedSources.clear()
        synchronized(coverPaletteCache) { coverPaletteCache.clear() }
        excludedWaveIds.clear()
        originalQueue = emptyList()
        pendingAutoWave = null
        currentPlayId = null
        milestoneScrobbleSent = false
        accumulatedPlayedMs = 0L
        lastPlayingTickMs = 0L
        lastFlushedPlayedMs = 0L
        lastSyncedServiceTuple = null
        latestKnownSnapshotAtMs = 0L
        latestLikedIds = emptySet()
        hasLoadedAuthoritativeLikes = false
        userPlaybackInitiated = false
        _sleepTimer.value = SleepTimerState()
        _positionMs.value = 0L
        _state.value = PlayerState()
        _roomState.value = ListeningRoomState()
    }

    private fun restoreLocalSnapshotOnBoot() {
        bootRestoreJob?.cancel()
        bootRestoreJob = scope.launch {
            val snap = runPlaybackCatching { repository.getLocalPlaybackSnapshot() }.getOrNull() ?: return@launch
            if (!userPlaybackInitiated && _state.value.currentTrack == null) {
                applyPlaybackSnapshot(snap)
            }
        }
    }

    private fun applyPlaybackSnapshot(snap: PlaybackResumeSnapshot) {
        if (snap.queue.isEmpty() || snap.currentIndex !in snap.queue.indices) return
        val targetTrack = snap.queue[snap.currentIndex]
        val dur = targetTrack.durationMs.takeIf { it > 0L } ?: 0L
        val pos = snap.positionMs.coerceIn(0L, dur.coerceAtLeast(snap.positionMs))
        latestKnownSnapshotAtMs = maxOf(latestKnownSnapshotAtMs, snap.updatedAtMs)
        originalQueue = if (snap.isReverseOrder && !snap.isShuffle) snap.queue.asReversed() else snap.queue
        _positionMs.value = pos
        _state.update { s ->
            s.copy(
                activeCrate = snap.crate,
                queue = snap.queue.map(::applyAuthoritativeReactions),
                currentIndex = snap.currentIndex,
                currentTrack = applyAuthoritativeReactions(targetTrack),
                durationMs = dur,
                isPlaying = false,
                isTonearmOnRecord = false,
                isBuffering = false,
                isScrubbing = false,
                isRemoteMirror = false,
                isRemotePlaying = false,
                remoteDeviceName = null,
                remoteDeviceType = null,
                previousCoverUrl = null,
                errorMessage = null,
                repeatMode = snap.repeatMode,
                isShuffleEnabled = snap.isShuffle,
                isReverseOrderEnabled = snap.isReverseOrder && !snap.isShuffle,
            )
        }
        syncServiceTrackState()
        extractCoverAccent(targetTrack.coverUrl(300))
        warmImmediateNeighborCovers()
        fetchLyricsForTrack(targetTrack)
    }

    private fun persistPlaybackSnapshot(pushRemote: Boolean, debounceMs: Long = 0L) {
        if (isRoomParticipant || isRecapSoundtrackMode) return
        val s = _state.value
        val crate = s.activeCrate ?: return
        if (s.queue.isEmpty() || s.currentIndex !in s.queue.indices) return
        val pos = livePositionMs()
        val nowWall = System.currentTimeMillis()
        latestKnownSnapshotAtMs = maxOf(latestKnownSnapshotAtMs, nowWall)
        val clockNow = monotonicMs()
        lastLocalPersistClockMs = clockNow
        if (pushRemote) {
            lastRemotePersistClockMs = clockNow
            pendingPersistRemote = true
        }
        val effectivePushRemote = pendingPersistRemote
        persistJob?.cancel()
        persistJob = scope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            pendingPersistRemote = false
            val latest = _state.value
            val latestCrate = latest.activeCrate ?: crate
            val latestQueue = latest.queue.takeIf { it.isNotEmpty() && latest.currentIndex in it.indices } ?: s.queue
            val latestIdx = if (latestQueue === latest.queue) latest.currentIndex else s.currentIndex
            runPlaybackCatching {
                repository.savePlaybackState(
                    crate = latestCrate,
                    queue = latestQueue,
                    currentIndex = latestIdx,
                    positionMs = livePositionMs().takeIf { latestQueue === latest.queue } ?: pos,
                    repeatMode = latest.repeatMode,
                    isShuffle = latest.isShuffleEnabled,
                    isReverseOrder = latest.isReverseOrderEnabled,
                    pushRemote = effectivePushRemote,
                )
            }
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        if (clamped > 0.02f) volumeBeforeMute = clamped
        _volume.value = clamped
        if (!_state.value.isScrubbing) {
            backend.volume = clamped
        } else {
            volumeBeforeScrub = clamped
        }
        if (isDesktop) {
            volumePersistJob?.cancel()
            volumePersistJob = scope.launch {
                delay(300L)
                prefs.setDesktopVolume(clamped)
            }
        }
    }

    fun toggleMute() {
        if (_volume.value > 0.005f) {
            volumeBeforeMute = _volume.value
            setVolume(0f)
        } else {
            setVolume(volumeBeforeMute.coerceAtLeast(0.25f))
        }
    }

    private fun applyAuthoritativeReactions(track: Track): Track {
        if (track.id.startsWith("local_")) return track
        val liked = if (hasLoadedAuthoritativeLikes) latestLikedIds.contains(track.id) else track.isLiked
        val disliked = latestDislikedIds.contains(track.id) || track.isDisliked
        return if (liked == track.isLiked && disliked == track.isDisliked) {
            track
        } else {
            track.copy(isLiked = liked, isDisliked = disliked)
        }
    }

    private fun observeAuthoritativeLikes() {
        scope.launch {
            var hasSeenDislikes = false
            combine(
                repository.likedIdsFlow,
                repository.dislikedIdsFlow,
                repository.hasSyncedLikesFlow,
            ) { liked, disliked, syncedLikes ->
                Triple(liked, disliked, syncedLikes)
            }
                .distinctUntilChanged()
                .collect { (likedIds, dislikedIds, syncedLikes) ->
                if (syncedLikes || likedIds.isNotEmpty()) {
                    hasLoadedAuthoritativeLikes = true
                }
                latestLikedIds = likedIds
                latestDislikedIds = dislikedIds
                hasSeenDislikes = true
                _state.update { s ->
                    val updatedQueue = s.queue.map { t ->
                        if (t.id.startsWith("local_")) t else {
                            val shouldLike = if (hasLoadedAuthoritativeLikes) likedIds.contains(t.id) else t.isLiked
                            val shouldDislike = if (hasSeenDislikes) dislikedIds.contains(t.id) else t.isDisliked
                            if (t.isLiked == shouldLike && t.isDisliked == shouldDislike) t
                            else t.copy(isLiked = shouldLike, isDisliked = shouldDislike)
                        }
                    }
                    val updatedCurrent = s.currentTrack?.let { cur ->
                        if (cur.id.startsWith("local_")) cur else {
                            val shouldLike = if (hasLoadedAuthoritativeLikes) likedIds.contains(cur.id) else cur.isLiked
                            val shouldDislike = if (hasSeenDislikes) dislikedIds.contains(cur.id) else cur.isDisliked
                            if (cur.isLiked == shouldLike && cur.isDisliked == shouldDislike) cur
                            else cur.copy(isLiked = shouldLike, isDisliked = shouldDislike)
                        }
                    }
                    s.copy(queue = updatedQueue, currentTrack = updatedCurrent)
                }
                syncServiceTrackState()
            }
        }
    }

    private suspend fun awaitController(): PlaybackBackend {
        backend.awaitReady()
        return backend
    }

    private fun observeSettingsForCrackle() {
        scope.launch {
            prefs.settings.collect { updateCracklePlayback() }
        }
    }

    private fun updateCracklePlayback() {
        val s = _state.value
        val active = prefs.settings.value.vinylCrackleEnabled && s.isPlaying && !s.isScrubbing
        vinylSound.setCrackleActive(active)
    }

    private fun startPositionTicker() {
        scope.launch {
            _state
                .map { it.isPlaying || (it.isRemoteMirror && it.isRemotePlaying) }
                .distinctUntilChanged()
                .collectLatest { active ->
                    do {
                        val s = _state.value
                        val track = s.currentTrack
                        if (!s.isScrubbing && track != null && s.isRemoteMirror && !s.isPlaying) {
                            if (s.isRemotePlaying) {
                                val dur = (s.durationMs.takeIf { it > 0L } ?: track.durationMs).coerceAtLeast(remoteAnchorPosMs)
                                val elapsed = (monotonicMs() - remoteAnchorMonoMs).coerceAtLeast(0L)
                                val liveMirrorPos = (remoteAnchorPosMs + elapsed).let { p ->
                                    if (dur > 0L) p.coerceIn(0L, dur) else p
                                }
                                if (liveMirrorPos != _positionMs.value) {
                                    _positionMs.value = liveMirrorPos
                                }
                            }
                        } else if (backend.isConnected && !s.isScrubbing && track != null) {
                            val isBoundToCurrent = backend.currentMediaId == track.id
                            val pos = if (isBoundToCurrent) backend.currentPositionMs.coerceAtLeast(0L) else _positionMs.value
                            val dur = (if (isBoundToCurrent) backend.durationMs.takeIf { it > 0L } else null) ?: track.durationMs
                            if (isBoundToCurrent && pos != _positionMs.value) {
                                _positionMs.value = pos
                            }
                            if (dur != s.durationMs) {
                                _state.update { it.copy(durationMs = dur) }
                            }
                            if (isBoundToCurrent && isRoomParticipant && s.isPlaying) {
                                val clockNow = monotonicMs()
                                if (clockNow - lastDriftCheckClockMs >= 750L) {
                                    lastDriftCheckClockMs = clockNow
                                    correctGuestPlaybackDrift(pos, dur)
                                }
                            }
                            if (s.isPlaying && !isRecapSoundtrackMode) {
                                val clockNow = monotonicMs()
                                val remoteFallbackMs = if (cloudSyncClient?.isConnected == true) Long.MAX_VALUE else 60_000L
                                val shouldRemote = clockNow - lastRemotePersistClockMs >= remoteFallbackMs
                                val shouldLocal = shouldRemote || (clockNow - lastLocalPersistClockMs >= 30_000L)
                                if (shouldLocal) {
                                    persistPlaybackSnapshot(pushRemote = shouldRemote)
                                }
                                if (!_roomState.value.isActive &&
                                    isBoundToCurrent &&
                                    clockNow - lastYnisonHeartbeatClockMs >= 8_000L
                                ) {
                                    lastYnisonHeartbeatClockMs = clockNow
                                    publishPlaybackToRemotes(
                                        fullQueue = false,
                                        positionMsOverride = pos,
                                        pausedOverride = false,
                                    )
                                }
                            }
                            if (s.isPlaying && !isRecapSoundtrackMode && !milestoneScrobbleSent && !track.id.startsWith("local_")) {
                                val liveRun = if (lastPlayingTickMs > 0L) {
                                    (monotonicMs() - lastPlayingTickMs).coerceAtLeast(0L)
                                } else {
                                    0L
                                }
                                val totalPlayedMs = accumulatedPlayedMs + liveRun
                                val thresholdMs = ListeningStatsCalculator.playCountThresholdMs(dur)
                                if (totalPlayedMs >= thresholdMs) {
                                    milestoneScrobbleSent = true
                                    lastFlushedPlayedMs = totalPlayedMs
                                    val pid = currentPlayId ?: UUID.randomUUID().toString().also { currentPlayId = it }
                                    val crate = s.activeCrate
                                    val fromCache = s.streamBadge.startsWith("Offline") || s.streamBadge.startsWith("Офлайн")
                                    launch {
                                        repository.recordPlayedInHistory(
                                            track = track,
                                            playId = pid,
                                            listenedMs = totalPlayedMs,
                                        )
                                    }
                                    launch {
                                        repository.reportPlayAudio(
                                            track = track,
                                            totalPlayedSeconds = totalPlayedMs / 1000.0,
                                            endPositionSeconds = pos / 1000.0,
                                            fromCache = fromCache,
                                            crate = crate,
                                            playId = pid,
                                        )
                                    }
                                }
                            }
                        }
                        if (active) {
                            val tickMs = when {
                                !appInForeground -> if (isRoomParticipant) 750L else 2_000L
                                _positionMs.subscriptionCount.value > 0 -> 150L
                                else -> 1_000L
                            }
                            delay(tickMs)
                        }
                    } while (isActive && active)
                }
        }
    }

    private fun publishPlaybackToRemotes(
        fullQueue: Boolean,
        positionMsOverride: Long? = null,
        pausedOverride: Boolean? = null,
    ) {
        if (_roomState.value.isActive || isRecapSoundtrackMode) return
        val s = _state.value
        if (s.isRemoteMirror) return
        val track = s.currentTrack ?: return
        val crate = s.activeCrate ?: return
        val pos = (positionMsOverride ?: livePositionMs()).coerceAtLeast(0L)
        val dur = s.durationMs.takeIf { it > 0L } ?: track.durationMs
        val paused = pausedOverride ?: !s.isPlaying
        if (!paused) {
            lastLocalTakeoverWallMs = maxOf(lastLocalTakeoverWallMs, System.currentTimeMillis())
        }
        if (!track.id.startsWith("local_") && prefs.settings.value.autoSyncAcrossDevices) {
            if (fullQueue) {
                ynisonClient.publishFullState(
                    crate = crate,
                    queue = s.queue,
                    currentIndex = s.currentIndex,
                    positionMs = pos,
                    durationMs = dur,
                    paused = paused,
                    repeatMode = s.repeatMode,
                    isCurrentlyActive = !paused,
                )
            } else {
                ynisonClient.publishPlayingStatus(
                    positionMs = pos,
                    durationMs = dur,
                    paused = paused,
                )
            }
        }
        cloudSyncClient?.publish(
            crate = crate,
            queue = s.queue,
            currentIndex = s.currentIndex,
            positionMs = pos,
            durationMs = dur,
            paused = paused,
            repeatMode = s.repeatMode,
        )
    }

    fun startRemoteSync() {
        val autoSync = prefs.settings.value.autoSyncAcrossDevices
        val onConnectedRepublish: () -> Unit = {
            scope.launch {
                val cur = _state.value
                if (!_roomState.value.isActive && !cur.isRemoteMirror && cur.isPlaying && cur.currentTrack != null) {
                    publishPlaybackToRemotes(fullQueue = true, pausedOverride = false)
                }
            }
        }
        if (autoSync && !_roomState.value.isActive) {
            ynisonClient.start(onConnected = onConnectedRepublish) { remote ->
                scope.launch {
                    applyRemoteYnisonState(remote)
                }
            }
        } else {
            ynisonClient.stop()
        }
        cloudSyncClient?.start(onConnected = onConnectedRepublish) { remote ->
            scope.launch {
                applyCloudSyncPlaybackState(remote)
            }
        }
        if (!autoSync || _roomState.value.isActive) return
        scope.launch {
            bootRestoreJob?.join()
            if (!userPlaybackInitiated && _state.value.currentTrack == null) {
                val snap = runPlaybackCatching { repository.getLocalPlaybackSnapshot() }.getOrNull()
                if (snap != null && !userPlaybackInitiated && _state.value.currentTrack == null) {
                    applyPlaybackSnapshot(snap)
                }
            }
            val serverSnap = runPlaybackCatching { repository.fetchCloudPlaybackState() }.getOrNull()
            if (serverSnap != null &&
                !userPlaybackInitiated &&
                _pendingYandexLink.value == null &&
                !_state.value.isRemoteMirror &&
                !_state.value.isPlaying &&
                !_state.value.isBuffering &&
                !_state.value.isTonearmOnRecord &&
                (_state.value.currentTrack == null || serverSnap.updatedAtMs > latestKnownSnapshotAtMs)
            ) {
                applyPlaybackSnapshot(serverSnap)
                return@launch
            }
            delay(450L)
            if (userPlaybackInitiated || _state.value.currentTrack != null || _state.value.isRemoteMirror || _pendingYandexLink.value != null) return@launch
            val cloud = runPlaybackCatching { repository.fetchLatestCloudQueue() }.getOrNull() ?: return@launch
            if (userPlaybackInitiated || _state.value.currentTrack != null || _state.value.isRemoteMirror) return@launch
            val (crate, safeIdx, hydrated) = cloud
            val enriched = hydrated.map(::applyAuthoritativeReactions)
            val targetTrack = enriched[safeIdx]
            originalQueue = enriched
            _positionMs.value = 0L
            _state.update { s ->
                s.copy(
                    activeCrate = crate,
                    queue = enriched,
                    currentIndex = safeIdx,
                    currentTrack = targetTrack,
                    durationMs = targetTrack.durationMs,
                    isPlaying = false,
                    isTonearmOnRecord = false,
                    isBuffering = false,
                    isRemoteMirror = false,
                    isRemotePlaying = false,
                    remoteDeviceName = null,
                    remoteDeviceType = null,
                    previousCoverUrl = null,
                    errorMessage = null,
                    isShuffleEnabled = false,
                    isReverseOrderEnabled = false,
                )
            }
            syncServiceTrackState()
            extractCoverAccent(targetTrack.coverUrl(300))
            fetchLyricsForTrack(targetTrack)
        }
    }

    fun stopRemoteSync() {
        remoteSyncJob?.cancel()
        remoteHydratingKey = null
        latestRemoteSnapshotForHydration = null
        ynisonClient.stop()
        cloudSyncClient?.stop()
        clearRemoteMirrorState()
    }

    fun clearRemoteMirrorState() {
        remoteAnchorPosMs = 0L
        remoteAnchorMonoMs = 0L
        if (_state.value.isRemoteMirror) {
            _state.update {
                it.copy(
                    isRemoteMirror = false,
                    isRemotePlaying = false,
                    remoteDeviceName = null,
                    remoteDeviceType = null,
                )
            }
        }
    }

    private fun markLocalTakeoverAndClearMirror() {
        userPlaybackInitiated = true
        bootRestoreJob?.cancel()
        lastLocalTakeoverClockMs = monotonicMs()
        lastLocalTakeoverWallMs = System.currentTimeMillis()
        remoteSyncJob?.cancel()
        remoteHydratingKey = null
        latestRemoteSnapshotForHydration = null
        clearRemoteMirrorState()
    }

    fun takeOverRemotePlayback() {
        val s = _state.value
        if (s.currentTrack == null) return
        val resumeAt = livePositionMs()
        markLocalTakeoverAndClearMirror()
        _positionMs.value = resumeAt
        dropTonearm(progress = null)
    }

    private fun computeSyncedRemotePositionMs(remote: YnisonRemoteState, durationMs: Long): Long {
        val nowWall = System.currentTimeMillis()
        val elapsedSinceStatus = if (!remote.paused && remote.statusTimestampMs > 0L) {
            val delta = nowWall - remote.statusTimestampMs
            if (delta in 0L..120_000L) delta else 0L
        } else {
            0L
        }
        val base = (remote.progressMs.coerceAtLeast(0L) + elapsedSinceStatus).coerceAtLeast(0L)
        return if (durationMs > 0L) base.coerceIn(0L, durationMs) else base
    }

    private fun applyCloudSyncPlaybackState(remote: CloudRemotePlaybackState) {
        if (!prefs.settings.value.autoSyncAcrossDevices || _roomState.value.isActive) return
        val localDevId = cloudSyncClient?.currentDeviceId() ?: prefs.getOrCreateDeviceId()
        if (remote.deviceId == localDevId || remote.queue.isEmpty()) return

        val curState = _state.value
        val inLocalTakeoverCooldown = (monotonicMs() - lastLocalTakeoverClockMs) < 2_500L
        val isStaleRemote = (curState.isPlaying || curState.isTonearmOnRecord) &&
            (remote.serverMs <= 0L || (lastLocalTakeoverWallMs > 0L && remote.serverMs <= lastLocalTakeoverWallMs))
        if (isStaleRemote || (inLocalTakeoverCooldown && (curState.isPlaying || curState.isTonearmOnRecord || remote.paused))) {
            return
        }

        var wasLocallyPlaying = curState.isPlaying
        if (!remote.paused && (curState.isPlaying || curState.isTonearmOnRecord)) {
            pendingAutoWave = null
            loadJob?.cancel()
            prefetchNextJob?.cancel()
            backend.pause()
            scrubAudioBuffer.updateAudioMetrics(0f, 0f)
            _state.update { it.copy(isPlaying = false, isTonearmOnRecord = false) }
            updateCracklePlayback()
            wasLocallyPlaying = false
        }
        if (wasLocallyPlaying && curState.currentTrack != null && remote.paused) {
            return
        }

        lastCloudSyncAppliedMonoMs = monotonicMs()
        val enrichedQueue = remote.queue.map { applyAuthoritativeReactions(it.copy(playCount = 0)) }
        val safeIdx = remote.currentIndex.coerceIn(0, enrichedQueue.lastIndex)
        val targetTrack = enrichedQueue[safeIdx]
        val dur = (targetTrack.durationMs.takeIf { it > 0L } ?: remote.durationMs).coerceAtLeast(remote.progressMs)
        val syncedPos = (remote.progressMs + if (!remote.paused) remote.elapsedMs else 0L)
            .let { p -> if (dur > 0L) p.coerceIn(0L, dur) else p.coerceAtLeast(0L) }

        val sameTrack = curState.currentTrack?.id == targetTrack.id
        val currentLivePos = if (sameTrack && curState.isRemoteMirror && curState.isRemotePlaying && !remote.paused) {
            livePositionMs()
        } else {
            syncedPos
        }
        val drift = abs(currentLivePos - syncedPos)
        val shouldSnapAnchor = !sameTrack || !curState.isRemoteMirror || !curState.isRemotePlaying || remote.paused || drift >= 1_500L
        val anchorPos = if (shouldSnapAnchor) syncedPos else currentLivePos
        remoteAnchorPosMs = anchorPos
        remoteAnchorMonoMs = monotonicMs()
        _positionMs.value = anchorPos

        if (!sameTrack) {
            originalQueue = enrichedQueue
            excludedWaveIds.clear()
            pendingAutoWave = null
            extractCoverAccent(targetTrack.coverUrl(300))
            fetchLyricsForTrack(targetTrack)
        }
        val prevCover = curState.currentTrack?.coverUrl(600)
        _state.update { s ->
            s.copy(
                activeCrate = remote.crate.copy(trackCount = enrichedQueue.size),
                queue = enrichedQueue,
                currentIndex = safeIdx,
                currentTrack = targetTrack,
                durationMs = dur,
                repeatMode = remote.repeatMode,
                isShuffleEnabled = if (!sameTrack) false else s.isShuffleEnabled,
                isReverseOrderEnabled = if (!sameTrack) false else s.isReverseOrderEnabled,
                isPlaying = false,
                isTonearmOnRecord = false,
                isBuffering = false,
                isRemoteMirror = true,
                isRemotePlaying = !remote.paused,
                remoteDeviceName = remote.deviceName,
                remoteDeviceType = remote.deviceType,
                previousCoverUrl = if (!sameTrack) prevCover else s.previousCoverUrl,
                recordSwapDirection = if (!sameTrack) 1 else s.recordSwapDirection,
                recordSwapEpoch = if (!sameTrack && s.currentTrack != null) s.recordSwapEpoch + 1 else s.recordSwapEpoch,
                errorMessage = null,
            )
        }
        if (!sameTrack) {
            syncServiceTrackState()
        }
    }

    private fun applyRemoteYnisonState(remote: YnisonRemoteState) {
        if (!prefs.settings.value.autoSyncAcrossDevices || _roomState.value.isActive) return
        val localDeviceId = ynisonClient.currentDeviceId()
        val sourceDeviceId = remote.activeDeviceId ?: remote.statusDeviceId
        if (sourceDeviceId == null || (localDeviceId != null && (remote.activeDeviceId == localDeviceId || remote.statusDeviceId == localDeviceId))) {
            return
        }
        val refs = remote.playableList
        if (refs.isEmpty()) return
        val remoteIdx = remote.currentPlayableIndex.coerceIn(0, refs.lastIndex)
        val remoteCurRef = refs[remoteIdx]
        val remoteCurId = remoteCurRef.id

        val curState = _state.value
        if ((monotonicMs() - lastCloudSyncAppliedMonoMs) < 3_500L && curState.isRemoteMirror && curState.currentTrack?.id == remoteCurId) {
            return
        }
        val inLocalTakeoverCooldown = (monotonicMs() - lastLocalTakeoverClockMs) < 2_500L
        val isStaleRemote = (curState.isPlaying || curState.isTonearmOnRecord) &&
            (remote.statusTimestampMs <= 0L || (lastLocalTakeoverWallMs > 0L && remote.statusTimestampMs <= lastLocalTakeoverWallMs))
        if (isStaleRemote || (inLocalTakeoverCooldown && (curState.isPlaying || curState.isTonearmOnRecord || remote.paused))) {
            return
        }

        // If the other device started playing while Platter was playing locally, yield cleanly and mirror silently.
        var wasLocallyPlaying = curState.isPlaying
        if (!remote.paused && (curState.isPlaying || curState.isTonearmOnRecord)) {
            pendingAutoWave = null
            loadJob?.cancel()
            prefetchNextJob?.cancel()
            backend.pause()
            scrubAudioBuffer.updateAudioMetrics(0f, 0f)
            _state.update { it.copy(isPlaying = false, isTonearmOnRecord = false) }
            updateCracklePlayback()
            wasLocallyPlaying = false
        }
        if (wasLocallyPlaying && curState.currentTrack != null && remote.paused) {
            return
        }

        val remoteDeviceName = remote.activeDeviceTitle
            ?: remote.statusDeviceTitle
            ?: currentStrings().otherDeviceFallback
        val remoteDeviceType = remote.activeDeviceType ?: remote.statusDeviceType
        val curTrack = curState.currentTrack
        val sameEntity = remote.entityId == null || curState.activeCrate?.id == "ynison_${remote.entityId}"
        val cachedIdx = if (curState.isRemoteMirror && sameEntity) {
            curState.queue.indexOfFirst { it.id == remoteCurId }.takeIf { it >= 0 }
        } else {
            null
        }

        if (curTrack?.id == remoteCurId || cachedIdx != null) {
            val resolvedTrack = if (curTrack?.id == remoteCurId) curTrack else curState.queue[cachedIdx!!]
            val dur = (resolvedTrack.durationMs.takeIf { it > 0L } ?: remote.durationMs).coerceAtLeast(remote.progressMs)
            val syncedPos = computeSyncedRemotePositionMs(remote, dur)
            val currentLivePos = if (curState.isRemoteMirror && curState.isRemotePlaying && !remote.paused && curTrack?.id == remoteCurId) {
                livePositionMs()
            } else {
                syncedPos
            }
            val drift = abs(currentLivePos - syncedPos)
            val shouldSnapAnchor = curTrack?.id != remoteCurId || !curState.isRemoteMirror || !curState.isRemotePlaying || remote.paused || drift >= 1_500L
            val anchorPos = if (shouldSnapAnchor) syncedPos else currentLivePos
            remoteAnchorPosMs = anchorPos
            remoteAnchorMonoMs = monotonicMs()
            _positionMs.value = anchorPos
            if (curTrack?.id != remoteCurId) {
                extractCoverAccent(resolvedTrack.coverUrl(300))
                fetchLyricsForTrack(resolvedTrack)
            }
            _state.update { s ->
                val trackSwitched = curTrack?.id != remoteCurId
                s.copy(
                    currentIndex = cachedIdx ?: s.currentIndex,
                    currentTrack = resolvedTrack,
                    durationMs = dur,
                    isPlaying = false,
                    isTonearmOnRecord = false,
                    isBuffering = false,
                    isRemoteMirror = true,
                    isRemotePlaying = !remote.paused,
                    remoteDeviceName = remoteDeviceName,
                    remoteDeviceType = remoteDeviceType,
                    previousCoverUrl = if (trackSwitched) curTrack?.coverUrl(600) else s.previousCoverUrl,
                    recordSwapDirection = if (trackSwitched) 1 else s.recordSwapDirection,
                    recordSwapEpoch = if (trackSwitched) s.recordSwapEpoch + 1 else s.recordSwapEpoch,
                    errorMessage = null,
                )
            }
            if (curTrack?.id != remoteCurId) {
                syncServiceTrackState()
            }
            latestRemoteSnapshotForHydration = remote
            return
        }

        val hydrationKey = "${remote.entityId}|$remoteCurId|${refs.size}"
        latestRemoteSnapshotForHydration = remote
        if (remoteHydratingKey == hydrationKey && remoteSyncJob?.isActive == true) {
            return
        }
        remoteHydratingKey = hydrationKey
        remoteSyncJob?.cancel()
        remoteSyncJob = scope.launch {
            val startIdx = (remoteIdx - 10).coerceAtLeast(0)
            val endIdx = (startIdx + 40).coerceAtMost(refs.size)
            val windowRefs = refs.subList(startIdx, endIdx)
            val idsToFetch = windowRefs.map { ref ->
                if (!ref.albumId.isNullOrBlank()) "${ref.id}:${ref.albumId}" else ref.id
            }
            val hydrated = repository.hydrateTrackIds(idsToFetch).map(::applyAuthoritativeReactions)
            if (hydrated.isEmpty()) {
                if (remoteHydratingKey == hydrationKey) remoteHydratingKey = null
                return@launch
            }
            val latestRemote = latestRemoteSnapshotForHydration ?: remote
            val latestIdx = latestRemote.currentPlayableIndex.coerceIn(0, latestRemote.playableList.lastIndex)
            val latestCurId = latestRemote.playableList[latestIdx].id
            val resolvedName = latestRemote.activeDeviceTitle
                ?: latestRemote.statusDeviceTitle
                ?: currentStrings().otherDeviceFallback
            val resolvedType = latestRemote.activeDeviceType ?: latestRemote.statusDeviceType

            val safeIdx = hydrated.indexOfFirst { it.id == latestCurId }.takeIf { it >= 0 }
                ?: (remoteIdx - startIdx).coerceIn(0, hydrated.lastIndex)
            val targetTrack = hydrated[safeIdx]
            val targetCrate = Crate(
                id = "ynison_${latestRemote.entityId ?: "remote"}",
                type = when (latestRemote.entityType?.uppercase()) {
                    "ALBUM" -> CrateType.ALBUM
                    "ARTIST" -> CrateType.ARTIST
                    "RADIO" -> CrateType.MY_WAVE
                    else -> CrateType.USER_PLAYLIST
                },
                title = targetTrack.albumTitle?.takeIf { it.isNotBlank() } ?: currentStrings().yandexMusic,
                subtitle = resolvedName,
                coverUri = targetTrack.coverUri,
                trackCount = hydrated.size,
            )

            if (!_state.value.isPlaying && !_state.value.isTonearmOnRecord) {
                originalQueue = hydrated
                excludedWaveIds.clear()
                pendingAutoWave = null
                val dur = (targetTrack.durationMs.takeIf { it > 0L } ?: latestRemote.durationMs)
                    .coerceAtLeast(latestRemote.progressMs)
                val targetPos = computeSyncedRemotePositionMs(latestRemote, dur)
                remoteAnchorPosMs = targetPos
                remoteAnchorMonoMs = monotonicMs()
                _positionMs.value = targetPos
                _state.update { s ->
                    s.copy(
                        activeCrate = targetCrate,
                        queue = hydrated,
                        currentIndex = safeIdx,
                        currentTrack = targetTrack,
                        durationMs = dur,
                        isPlaying = false,
                        isTonearmOnRecord = false,
                        isBuffering = false,
                        isRemoteMirror = true,
                        isRemotePlaying = !latestRemote.paused,
                        remoteDeviceName = resolvedName,
                        remoteDeviceType = resolvedType,
                        previousCoverUrl = s.currentTrack?.coverUrl(600),
                        recordSwapEpoch = if (s.currentTrack != null) s.recordSwapEpoch + 1 else s.recordSwapEpoch,
                        errorMessage = null,
                    )
                }
                syncServiceTrackState()
                extractCoverAccent(targetTrack.coverUrl(300))
                fetchLyricsForTrack(targetTrack)
            }
            if (remoteHydratingKey == hydrationKey) remoteHydratingKey = null
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun playCrate(crate: Crate, tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        if (!guardRoomPermission(RoomPermission.CHANGE_SOURCE)) return
        clearRecapSoundtrackStateForHandoff()
        val (filteredTracks, filteredStart) = filterTracksIfInRoom(tracks, startIndex)
        if (filteredTracks.isEmpty()) return
        if (isRoomParticipant) {
            val (windowQueue, mappedIdx) = RoomSyncRules.windowRoomQueue(filteredTracks, filteredStart)
            if (windowQueue.isEmpty()) return
            roomClient.sendRoomAction(
                RoomActionWireRequest(
                    action = "set_source",
                    crate = crate.copy(trackCount = windowQueue.size).toCloudPlaybackDto(),
                    queue = windowQueue.map { it.toCloudPlaybackDto() },
                    currentIndex = mappedIdx,
                    isShuffle = false,
                ),
            )
            return
        }
        if (_state.value.currentTrack != null) {
            reportCurrentFinishedOrSkipped(skipped = true)
        }
        val safeIdx = filteredStart.coerceIn(0, filteredTracks.lastIndex)
        val pickedOriginal = filteredTracks[safeIdx]
        val uniqueTracks = filteredTracks.distinctBy { it.id }.map(::applyAuthoritativeReactions)
        val uniqueSafeIdx = uniqueTracks.indexOfFirst { it.id == pickedOriginal.id }
            .takeIf { it >= 0 } ?: 0
        pendingAutoWave = null
        dropTonearmJob?.cancel()
        loadJob?.cancel()
        waveStartJob?.cancel()
        waveAdvanceJob?.cancel()
        prefetchJob?.cancel()
        prefetchNextJob?.cancel()
        abortScrubIfActive()
        if (backend.isConnected && backend.isPlaying) {
            backend.pause()
        }
        markLocalTakeoverAndClearMirror()
        originalQueue = uniqueTracks
        excludedWaveIds.clear()
        _state.update {
            it.copy(
                activeCrate = crate,
                queue = uniqueTracks,
                currentIndex = uniqueSafeIdx,
                isShuffleEnabled = false,
                isReverseOrderEnabled = false,
                waveSessionId = null,
                waveBatchId = null,
                errorMessage = null,
            )
        }
        loadAndPlayIndex(uniqueSafeIdx, playNeedleDrop = true)
        scope.launch {
            cloudQueueId = repository.syncQueue(crate, uniqueTracks, uniqueSafeIdx)
        }
    }

    fun playSingleTrack(track: Track, sourceCrate: Crate? = null) {
        val crate = sourceCrate ?: Crate(
            id = "crate_single_${track.id}",
            type = CrateType.SEARCH,
            title = track.title,
            subtitle = track.artists,
            coverUri = track.coverUri,
            trackCount = 1,
        )
        playCrate(crate, listOf(track), 0)
    }

    fun playWave(
        seeds: List<String> = listOf("user:onyourwave"),
        title: String = currentStrings().myWaveTitle,
        tuning: WaveTuning = _state.value.waveTuning,
    ) {
        if (!guardRoomPermission(RoomPermission.CHANGE_SOURCE)) return
        clearRecapSoundtrackStateForHandoff()
        if (!isRoomParticipant && _state.value.currentTrack != null) {
            reportCurrentFinishedOrSkipped(skipped = true)
        }
        val baseSeed = seeds.firstOrNull() ?: "user:onyourwave"
        val combinedSeeds = if (baseSeed == "user:onyourwave") {
            tuning.toSeeds(baseSeed)
        } else {
            seeds
        }
        userPlaybackInitiated = true
        bootRestoreJob?.cancel()
        dropTonearmJob?.cancel()
        waveStartJob?.cancel()
        loadJob?.cancel()
        waveAdvanceJob?.cancel()
        prefetchJob?.cancel()
        prefetchNextJob?.cancel()
        abortScrubIfActive()
        if (!isRoomParticipant && backend.isConnected) {
            backend.pause()
        }
        waveStartJob = scope.launch {
            _state.update { it.copy(isBuffering = true, errorMessage = null, waveTuning = tuning) }
            runPlaybackCatching {
                val s = currentStrings()
                val batch = repository.startWave(combinedSeeds)
                val waveCrate = Crate(
                    id = if (baseSeed == "user:onyourwave") MusicRepository.MY_WAVE_CRATE_ID else "wave_$baseSeed",
                    type = if (baseSeed == "user:onyourwave") CrateType.MY_WAVE else CrateType.CUSTOM_WAVE,
                    title = title,
                    subtitle = s.myWavePersonalSubtitle,
                    coverUri = batch.tracks.firstOrNull()?.coverUri,
                    trackCount = batch.tracks.size,
                    seeds = combinedSeeds,
                )
                repository.sendWaveFeedback(batch.sessionId, "radioStarted", batchId = batch.batchId)
                if (isRoomParticipant) {
                    val (filtered, mapped) = RoomSyncRules.windowRoomQueue(batch.tracks, 0)
                    _state.update { it.copy(isBuffering = false) }
                    if (filtered.isNotEmpty()) {
                        roomClient.sendRoomAction(
                            RoomActionWireRequest(
                                action = "set_source",
                                crate = waveCrate.copy(trackCount = filtered.size).toCloudPlaybackDto(),
                                queue = filtered.map { it.toCloudPlaybackDto() },
                                currentIndex = mapped,
                                isShuffle = false,
                            ),
                        )
                    } else {
                        _state.update { it.copy(errorMessage = s.waveFindFailedMsg) }
                    }
                    return@runPlaybackCatching
                }
                originalQueue = batch.tracks.distinctBy { it.id }.map(::applyAuthoritativeReactions)
                excludedWaveIds.clear()
                pendingAutoWave = null
                markLocalTakeoverAndClearMirror()
                _state.update {
                    it.copy(
                        activeCrate = waveCrate.copy(trackCount = originalQueue.size),
                        queue = originalQueue,
                        currentIndex = 0,
                        isShuffleEnabled = false,
                        isReverseOrderEnabled = false,
                        waveSessionId = batch.sessionId,
                        waveBatchId = batch.batchId,
                    )
                }
                if (batch.tracks.isNotEmpty()) {
                    loadAndPlayIndex(0, playNeedleDrop = true)
                    cloudQueueId = repository.syncQueue(waveCrate, batch.tracks, 0)
                } else {
                    _state.update { it.copy(isBuffering = false, errorMessage = s.waveFindFailedMsg) }
                }
            }.onFailure { err ->
                val s = currentStrings()
                _state.update {
                    it.copy(
                        isBuffering = false,
                        errorMessage = err.localizedMessage ?: s.waveStartFailedMsg,
                    )
                }
            }
        }
    }

    /**
     * Drops the tonearm onto the record (optionally seeking to [progress] 0..1) and resumes playback.
     */
    fun dropTonearm(progress: Float? = null) {
        if (!guardRoomPermission(RoomPermission.PLAYBACK)) return
        if (isRoomParticipant) {
            val s = _state.value
            val dur = s.durationMs.takeIf { it > 0L } ?: s.currentTrack?.durationMs ?: 0L
            val targetMs = progress?.let { (dur * it.coerceIn(0f, 1f)).toLong() }
            if (prefs.settings.value.needleSoundEnabled && (!s.isTonearmOnRecord || !s.isPlaying)) {
                vinylSound.playNeedleDrop()
            }
            roomClient.sendRoomAction(
                RoomActionWireRequest(action = "play", positionMs = targetMs),
            )
            return
        }
        val mirrorSnapshotPos = if (_state.value.isRemoteMirror && progress == null) livePositionMs() else null
        markLocalTakeoverAndClearMirror()
        dropTonearmJob?.cancel()
        dropTonearmJob = scope.launch {
            val s = _state.value
            val track = s.currentTrack ?: return@launch
            val controller = awaitController()
            if (controller.currentMediaId != track.id && s.currentIndex in s.queue.indices) {
                val dur = s.durationMs.takeIf { it > 0L } ?: track.durationMs
                val startMs = if (progress != null) {
                    (dur * progress.coerceIn(0f, 1f)).toLong()
                } else {
                    mirrorSnapshotPos ?: livePositionMs()
                }
                loadAndPlayIndex(
                    index = s.currentIndex,
                    playNeedleDrop = true,
                    animateSwap = false,
                    initialPositionMs = startMs,
                )
                return@launch
            }
            val shouldClick = !s.isTonearmOnRecord || !s.isPlaying
            if (shouldClick && prefs.settings.value.needleSoundEnabled) {
                vinylSound.playNeedleDrop()
            }
            val finalPosMs = if (progress != null) {
                val dur = controller.durationMs.takeIf { it > 0L } ?: s.durationMs.takeIf { it > 0L } ?: track.durationMs
                val targetMs = (dur * progress.coerceIn(0f, 1f)).toLong()
                controller.seekTo(targetMs)
                _positionMs.value = targetMs
                targetMs
            } else {
                livePositionMs()
            }
            _state.update { it.copy(isTonearmOnRecord = true) }
            controller.play()
            schedulePrefetchNextTrack()
            broadcastHostRoomUpdate(positionMs = finalPosMs, isPlaying = true, barrier = false)
            publishPlaybackToRemotes(
                fullQueue = true,
                positionMsOverride = finalPosMs,
                pausedOverride = false,
            )
        }
    }

    /**
     * Lifts the tonearm onto the rest post and pauses playback.
     */
    fun liftTonearm(notifyYnison: Boolean = true) {
        if (notifyYnison && !guardRoomPermission(RoomPermission.PLAYBACK)) return
        if (notifyYnison && isRoomParticipant) {
            val s = _state.value
            if ((s.isTonearmOnRecord || s.isPlaying) && prefs.settings.value.needleSoundEnabled) {
                vinylSound.playNeedleLift()
            }
            roomClient.sendRoomAction(
                RoomActionWireRequest(action = "pause", positionMs = livePositionMs()),
            )
            return
        }
        dropTonearmJob?.cancel()
        loadJob?.cancel()
        abortScrubIfActive()
        scope.launch {
            val s = _state.value
            if (!backend.isConnected) return@launch
            if ((s.isTonearmOnRecord || s.isPlaying) && prefs.settings.value.needleSoundEnabled) {
                vinylSound.playNeedleLift()
            }
            if (lastPlayingTickMs > 0L) {
                accumulatedPlayedMs += (monotonicMs() - lastPlayingTickMs).coerceAtLeast(0L)
                lastPlayingTickMs = 0L
            }
            scrubAudioBuffer.updateAudioMetrics(0f, 0f)
            val track = s.currentTrack
            val livePos = livePositionMs()
            if (track != null && !track.id.startsWith("local_") && accumulatedPlayedMs - lastFlushedPlayedMs >= 15_000L) {
                lastFlushedPlayedMs = accumulatedPlayedMs
                val pid = currentPlayId ?: UUID.randomUUID().toString().also { currentPlayId = it }
                val posSec = livePos / 1000.0
                val playedSec = accumulatedPlayedMs / 1000.0
                launch {
                    if (milestoneScrobbleSent) {
                        repository.updatePlayEventListenedMs(pid, accumulatedPlayedMs)
                    }
                    repository.reportPlayAudio(
                        track = track,
                        totalPlayedSeconds = playedSec,
                        endPositionSeconds = posSec,
                        fromCache = s.streamBadge.startsWith("Offline") || s.streamBadge.startsWith("Офлайн"),
                        crate = s.activeCrate,
                        playId = pid,
                    )
                }
            }
            backend.pause()
            pendingHostBarrierPlay = false
            _positionMs.value = livePos
            _state.update { it.copy(isTonearmOnRecord = false, isPlaying = false) }
            updateCracklePlayback()
            maybeStopSyncsForBackground()
            persistPlaybackSnapshot(pushRemote = true, debounceMs = 600L)
            if (notifyYnison) {
                broadcastHostRoomUpdate(positionMs = livePos, isPlaying = false, barrier = false)
                publishPlaybackToRemotes(
                    fullQueue = false,
                    positionMsOverride = livePos,
                    pausedOverride = true,
                )
            }
        }
    }

    private fun abortScrubIfActive() {
        grainBurstJob?.cancel()
        if (_state.value.isScrubbing) {
            vinylSound.stopScrubAudio()
            if (backend.isConnected) {
                backend.setPlaybackParams(1.0f, 1.0f)
                backend.volume = volumeBeforeScrub
            }
            _state.update { it.copy(isScrubbing = false) }
            updateCracklePlayback()
        }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        val clampedMin = minutes.coerceAtLeast(0)
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        val wasTrackEnd = _sleepTimer.value.untilTrackEnd
        if (backend.isConnected && !_state.value.isScrubbing) {
            backend.volume = _volume.value
        }
        if (clampedMin <= 0) {
            _sleepTimer.value = SleepTimerState()
            if (wasTrackEnd) schedulePrefetchNextTrack()
            return
        }
        val totalMs = clampedMin.toLong() * 60_000L
        val targetEndMs = monotonicMs() + totalMs
        _sleepTimer.value = SleepTimerState(remainingMs = totalMs, untilTrackEnd = false)
        if (wasTrackEnd) schedulePrefetchNextTrack()
        sleepTimerJob = scope.launch {
            var lastEmittedSec = -1L
            while (true) {
                val rem = (targetEndMs - monotonicMs()).coerceAtLeast(0L)
                val secBucket = (rem + 999L) / 1_000L
                if (secBucket != lastEmittedSec || rem == 0L) {
                    lastEmittedSec = secBucket
                    _sleepTimer.value = SleepTimerState(remainingMs = rem, untilTrackEnd = false)
                }
                if (rem in 1L..3_000L && backend.isConnected && _state.value.isPlaying && !_state.value.isScrubbing) {
                    backend.volume = (_volume.value * (rem / 3_000f)).coerceIn(0f, 1f)
                } else if (rem > 3_000L && backend.isConnected && !_state.value.isScrubbing) {
                    backend.volume = _volume.value
                }
                if (rem <= 0L) {
                    finishSleepTimerPause()
                    break
                }
                delay(if (rem <= 3_500L) 80L else minOf(1_000L, (rem - 3_500L).coerceAtLeast(250L)))
            }
        }
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (backend.isConnected && !_state.value.isScrubbing) {
            backend.volume = _volume.value
        }
        _sleepTimer.value = SleepTimerState(remainingMs = null, untilTrackEnd = true)
        prefetchNextJob?.cancel()
        pendingAutoWave = null
        if (backend.isConnected) {
            backend.clearUpcomingMediaItems()
        }
        sleepTimerJob = scope.launch {
            while (_sleepTimer.value.untilTrackEnd) {
                val cur = _state.value
                val dur = cur.durationMs.takeIf { it > 0L } ?: cur.currentTrack?.durationMs ?: 0L
                var nextDelayMs = 1_000L
                if (cur.isPlaying && dur > 0L && backend.isConnected && !cur.isScrubbing) {
                    val rem = (dur - livePositionMs()).coerceAtLeast(0L)
                    if (rem in 1L..3_000L) {
                        backend.volume = (_volume.value * (rem / 3_000f)).coerceIn(0f, 1f)
                        nextDelayMs = 120L
                    } else if (rem > 3_000L) {
                        backend.volume = _volume.value
                        nextDelayMs = minOf(1_000L, (rem - 3_500L).coerceAtLeast(120L))
                    }
                }
                delay(nextDelayMs)
            }
        }
    }

    fun cancelSleepTimer() {
        val wasTrackEnd = _sleepTimer.value.untilTrackEnd
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimer.value = SleepTimerState()
        if (backend.isConnected && !_state.value.isScrubbing) {
            backend.volume = _volume.value
        }
        if (wasTrackEnd) schedulePrefetchNextTrack()
    }

    private fun finishSleepTimerPause() {
        sleepTimerJob = null
        _sleepTimer.value = SleepTimerState()
        val s = _state.value
        if (s.isPlaying || s.isTonearmOnRecord) {
            liftTonearm(notifyYnison = true)
        }
        scope.launch {
            delay(80L)
            if (backend.isConnected && !_state.value.isScrubbing) {
                backend.volume = _volume.value
            }
        }
    }

    fun togglePlayPause() {
        val s = _state.value
        if (s.currentTrack == null) {
            playWave()
            return
        }
        if (!guardRoomPermission(RoomPermission.PLAYBACK)) return
        if (s.isPlaying) {
            liftTonearm()
        } else {
            dropTonearm(progress = null)
        }
    }

    fun seekToMs(positionMs: Long) {
        if (!guardRoomPermission(RoomPermission.PLAYBACK)) return
        abortScrubIfActive()
        val s = _state.value
        val dur = s.durationMs.takeIf { it > 0L } ?: s.currentTrack?.durationMs ?: return
        val clamped = positionMs.coerceIn(0L, dur)
        if (s.isRemoteMirror && dur > 0L) {
            dropTonearm(progress = clamped.toFloat() / dur.toFloat())
            return
        }
        if (isRoomParticipant) {
            roomClient.sendRoomAction(
                RoomActionWireRequest(action = "seek", positionMs = clamped),
            )
            return
        }
        lastLocalTakeoverWallMs = maxOf(lastLocalTakeoverWallMs, System.currentTimeMillis())
        if (!s.isRemoteMirror && !isRoomParticipant && clamped <= 2_000L && milestoneScrobbleSent) {
            flushAndResetPlaySessionForRestart(s)
        }
        backend.resetTimeline(clamped)
        backend.seekTo(clamped)
        _positionMs.value = clamped
        persistPlaybackSnapshot(pushRemote = true, debounceMs = 600L)
        broadcastHostRoomUpdate(positionMs = clamped, isPlaying = s.isPlaying, barrier = false)
        publishPlaybackToRemotes(
            fullQueue = false,
            positionMsOverride = clamped,
            pausedOverride = !s.isPlaying,
        )
    }

    private var lastScrubPositionMs = 0L

    fun beginSilentHoldSeek(): Boolean {
        if (!guardRoomPermission(RoomPermission.PLAYBACK)) return false
        if (!backend.isConnected) return false
        if (_state.value.currentTrack == null) return false
        val curPos = livePositionMs()
        grainBurstJob?.cancel()
        vinylSound.stopScrubAudio()
        wasPlayingBeforeScrub = backend.isPlaying
        volumeBeforeScrub = backend.volume
        lastScrubPositionMs = curPos
        if (wasPlayingBeforeScrub) {
            backend.volume = 0f
            backend.pause()
        }
        _positionMs.value = curPos
        _state.update { it.copy(isScrubbing = true) }
        updateCracklePlayback()
        return true
    }

    fun stepSilentHoldSeek(deltaMs: Long): Long {
        val s = _state.value
        val dur = s.durationMs.takeIf { it > 0L } ?: s.currentTrack?.durationMs ?: 0L
        val next = (lastScrubPositionMs + deltaMs).coerceIn(0L, dur.coerceAtLeast(0L))
        lastScrubPositionMs = next
        _positionMs.value = next
        return next
    }

    fun endSilentHoldSeek() {
        endPlatterScrub(lastScrubPositionMs)
    }

    fun beginPlatterScrub() {
        if (!guardRoomPermission(RoomPermission.PLAYBACK)) return
        if (!backend.isConnected) return
        val s = _state.value
        if (s.currentTrack == null) return
        val curPos = livePositionMs()
        grainBurstJob?.cancel()
        wasPlayingBeforeScrub = backend.isPlaying
        volumeBeforeScrub = backend.volume
        lastScrubPositionMs = curPos
        lastOutOfBufferSeekAtMs = 0L
        lastScrubVelocityDegPerSec = 0f
        if (wasPlayingBeforeScrub) {
            backend.volume = 0f
            backend.pause()
        }
        _positionMs.value = curPos
        _state.update {
            it.copy(
                isScrubbing = true,
            )
        }
        if (prefs.settings.value.needleSoundEnabled) {
            vinylSound.startScrubAudio(scrubAudioBuffer, curPos)
        }
        updateCracklePlayback()
    }

    fun updateScrubPosition(positionMs: Long) {
        val s = _state.value
        val dur = s.durationMs.takeIf { it > 0L } ?: s.currentTrack?.durationMs ?: 0L
        val clamped = positionMs.coerceIn(0L, dur.coerceAtLeast(0L))
        lastScrubPositionMs = clamped
        _positionMs.value = clamped
        if (prefs.settings.value.needleSoundEnabled) {
            vinylSound.updateScrubState(clamped, lastScrubVelocityDegPerSec)
            maybePreviewOutOfBufferGrain(clamped, lastScrubVelocityDegPerSec)
        }
    }

    fun updateScrubVelocity(degPerSec: Float) {
        lastScrubVelocityDegPerSec = degPerSec
        if (prefs.settings.value.needleSoundEnabled) {
            vinylSound.updateScrubState(lastScrubPositionMs, degPerSec)
        }
    }

    private fun maybePreviewOutOfBufferGrain(positionMs: Long, velocityDegPerSec: Float) {
        if (!backend.isConnected) return
        if (kotlin.math.abs(velocityDegPerSec) < 30f) return
        if (scrubAudioBuffer.hasAudioNear(positionMs)) return

        val now = monotonicMs()
        if (now - lastOutOfBufferSeekAtMs < 220L) return
        lastOutOfBufferSeekAtMs = now

        grainBurstJob?.cancel()
        grainBurstJob = scope.launch {
            backend.resetTimeline(positionMs)
            backend.seekTo(positionMs)
            backend.setPlaybackParams(1.45f, 1.25f)
            backend.volume = (volumeBeforeScrub * 0.55f).coerceIn(0.15f, 0.7f)
            backend.play()
            delay(130L)
            if (_state.value.isScrubbing) {
                backend.pause()
                backend.volume = 0f
            }
        }
    }

    fun endPlatterScrub(finalPositionMs: Long) {
        if (!_state.value.isScrubbing) return
        grainBurstJob?.cancel()
        vinylSound.stopScrubAudio()
        if (!backend.isConnected) return
        val s = _state.value
        val dur = s.durationMs.takeIf { it > 0L } ?: s.currentTrack?.durationMs ?: 0L
        val clamped = finalPositionMs.coerceIn(0L, dur.coerceAtLeast(0L))
        backend.setPlaybackParams(1.0f, 1.0f)
        if (wasPlayingBeforeScrub || s.isTonearmOnRecord) {
            lastLocalTakeoverWallMs = maxOf(lastLocalTakeoverWallMs, System.currentTimeMillis())
        }
        backend.resetTimeline(clamped)
        backend.seekTo(clamped)
        backend.volume = volumeBeforeScrub
        _positionMs.value = clamped
        _state.update {
            it.copy(
                isScrubbing = false,
            )
        }
        if (wasPlayingBeforeScrub || s.isTonearmOnRecord) {
            backend.play()
        }
        updateCracklePlayback()
        if (isRoomParticipant) {
            roomClient.sendRoomAction(
                RoomActionWireRequest(action = "seek", positionMs = clamped),
            )
            return
        }
        persistPlaybackSnapshot(pushRemote = true)
        broadcastHostRoomUpdate(
            positionMs = clamped,
            isPlaying = wasPlayingBeforeScrub || s.isTonearmOnRecord,
            barrier = false,
        )
        publishPlaybackToRemotes(
            fullQueue = false,
            positionMsOverride = clamped,
            pausedOverride = !(wasPlayingBeforeScrub || s.isTonearmOnRecord),
        )
    }

    fun skipNext() {
        if (!guardRoomPermission(RoomPermission.SKIP)) return
        if (isRoomParticipant) {
            roomClient.sendRoomAction(RoomActionWireRequest(action = "skip_next"))
            return
        }
        markLocalTakeoverAndClearMirror()
        val s = _state.value
        val nextIdx = if (s.repeatMode == RepeatMode.ONE) s.nextTrackIndex() ?: s.currentIndex else s.nextTrackIndex()
        if (nextIdx != null && nextIdx in s.queue.indices) {
            reportCurrentFinishedOrSkipped(skipped = true)
            loadAndPlayIndex(nextIdx, playNeedleDrop = true, direction = 1, animateSwap = true)
            return
        }
        if (s.queue.isNotEmpty()) {
            reportCurrentFinishedOrSkipped(skipped = true)
            advanceOrFetchWaveNext(playNeedleDrop = true, animateSwap = true)
        }
    }

    private fun flushAndResetPlaySessionForRestart(s: PlayerState = _state.value) {
        val track = s.currentTrack ?: return
        val liveRun = if (lastPlayingTickMs > 0L) {
            (monotonicMs() - lastPlayingTickMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val dur = s.durationMs.takeIf { it > 0L } ?: track.durationMs
        val countsAsFinishedPlay = ListeningStatsCalculator.shouldCountPreviousPlayBeforeRestart(
            durationMs = dur,
            accumulatedPlayedMs = accumulatedPlayedMs + liveRun,
            milestoneScrobbleSent = milestoneScrobbleSent,
        )
        reportCurrentFinishedOrSkipped(skipped = !countsAsFinishedPlay)
        if (s.isPlaying) {
            currentPlayId = UUID.randomUUID().toString()
            lastPlayingTickMs = monotonicMs()
        }
    }

    fun skipPrevious() {
        if (!guardRoomPermission(RoomPermission.SKIP)) return
        if (isRoomParticipant) {
            roomClient.sendRoomAction(RoomActionWireRequest(action = "skip_prev"))
            return
        }
        markLocalTakeoverAndClearMirror()
        val s = _state.value
        val prevIdx = s.prevTrackIndex()
        if (livePositionMs() > 4_000L || prevIdx == null) {
            flushAndResetPlaySessionForRestart(s)
            seekToMs(0L)
            return
        }
        reportCurrentFinishedOrSkipped(skipped = true)
        loadAndPlayIndex(prevIdx, playNeedleDrop = true, direction = -1, animateSwap = true)
    }

    fun commitLiveSwipeNext() {
        if (!guardRoomPermission(RoomPermission.SKIP)) return
        if (isRoomParticipant) {
            roomClient.sendRoomAction(RoomActionWireRequest(action = "skip_next"))
            return
        }
        markLocalTakeoverAndClearMirror()
        val s = _state.value
        val nextIdx = s.nextTrackIndex()
        if (nextIdx != null) {
            reportCurrentFinishedOrSkipped(skipped = true)
            loadAndPlayIndex(nextIdx, playNeedleDrop = true, direction = 1, animateSwap = false)
            return
        }
        if (s.repeatMode == RepeatMode.ONE && s.currentIndex in s.queue.indices) {
            reportCurrentFinishedOrSkipped(skipped = true)
            loadAndPlayIndex(s.currentIndex, playNeedleDrop = true, direction = 1, animateSwap = false)
            return
        }
        if (s.queue.isNotEmpty()) {
            reportCurrentFinishedOrSkipped(skipped = true)
            advanceOrFetchWaveNext(playNeedleDrop = true, animateSwap = false)
        }
    }

    fun commitLiveSwipePrev() {
        if (!guardRoomPermission(RoomPermission.SKIP)) return
        if (isRoomParticipant) {
            roomClient.sendRoomAction(RoomActionWireRequest(action = "skip_prev"))
            return
        }
        markLocalTakeoverAndClearMirror()
        val s = _state.value
        val prevIdx = s.prevTrackIndex() ?: return

        reportCurrentFinishedOrSkipped(skipped = true)
        loadAndPlayIndex(prevIdx, playNeedleDrop = true, direction = -1, animateSwap = false)
    }

    fun selectQueueIndex(index: Int) {
        if (!guardRoomPermission(RoomPermission.SKIP)) return
        if (isRoomParticipant) {
            val s = _state.value
            if (index !in s.queue.indices) return
            if (index == s.currentIndex) {
                if (!s.isPlaying) dropTonearm(null)
            } else {
                roomClient.sendRoomAction(RoomActionWireRequest(action = "select_index", index = index))
            }
            return
        }
        val s = _state.value
        if (index !in s.queue.indices) return
        if (index == s.currentIndex) {
            if (!s.isPlaying) dropTonearm(null)
            return
        }
        reportCurrentFinishedOrSkipped(skipped = true)
        val dir = if (index < s.currentIndex) -1 else 1
        loadAndPlayIndex(index, playNeedleDrop = true, direction = dir)
    }

    fun removeQueueIndex(index: Int) {
        if (!guardRoomPermission(RoomPermission.EDIT_QUEUE)) return
        if (isRoomParticipant) {
            roomClient.sendRoomAction(RoomActionWireRequest(action = "remove_queue", index = index))
            return
        }
        val s = _state.value
        val res = computeQueueAfterRemoval(s.queue, s.currentIndex, index) ?: return
        val removedTrack = s.queue[index]
        excludedWaveIds.add(removedTrack.compositeId)
        val origIdx = originalQueue.indexOfFirst { it.id == removedTrack.id }
        if (origIdx >= 0) {
            originalQueue = originalQueue.toMutableList().apply { removeAt(origIdx) }
        }
        if (res.queue.isEmpty()) {
            reportCurrentFinishedOrSkipped(skipped = true)
            backend.pause()
            backend.stop()
            _positionMs.value = 0L
            _state.update { cur ->
                cur.copy(
                    queue = emptyList(),
                    currentIndex = -1,
                    currentTrack = null,
                    isPlaying = false,
                    isTonearmOnRecord = false,
                    isBuffering = false,
                    durationMs = 0L,
                )
            }
            syncNeighborPalettesIntoState()
            syncServiceTrackState()
            updateCracklePlayback()
            broadcastHostRoomUpdate(includeCrate = true, includeQueue = true, positionMs = 0L, isPlaying = false)
        } else if (res.removedWasCurrent) {
            reportCurrentFinishedOrSkipped(skipped = true)
            _state.update { cur ->
                cur.copy(
                    queue = res.queue,
                    currentIndex = res.newCurrentIndex,
                )
            }
            loadAndPlayIndex(
                index = res.newCurrentIndex,
                playNeedleDrop = true,
                direction = 1,
                animateSwap = true,
            )
            scope.launch {
                s.activeCrate?.let { c -> cloudQueueId = repository.syncQueue(c, res.queue, res.newCurrentIndex) }
            }
        } else {
            _state.update { cur ->
                cur.copy(
                    queue = res.queue,
                    currentIndex = res.newCurrentIndex,
                )
            }
            syncNeighborPalettesIntoState()
            warmImmediateNeighborCovers()
            syncServiceTrackState()
            maybePrefetchWave(res.newCurrentIndex)
            syncUpcomingExoPlayerItem()
            broadcastHostRoomUpdate(includeQueue = true)
            publishPlaybackToRemotes(fullQueue = true)
            scope.launch {
                s.activeCrate?.let { c -> cloudQueueId = repository.syncQueue(c, res.queue, res.newCurrentIndex) }
            }
            persistPlaybackSnapshot(pushRemote = true)
        }
    }

    fun playNext(track: Track) {
        mutateQueueWithTrack(track, insertNext = true)
    }

    fun addToQueue(track: Track) {
        mutateQueueWithTrack(track, insertNext = false)
    }

    fun addAllToQueue(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        if (tracks.size == 1) {
            mutateQueueWithTrack(tracks.first(), insertNext = false)
            return
        }
        val filtered = if (_roomState.value.isActive) {
            tracks.filter { RoomSyncRules.isSupportedTrack(it) }.also {
                if (it.size < tracks.size) emitRoomNotice(RoomNoticeType.LOCAL_TRACK_BLOCKED)
            }
        } else {
            tracks
        }
        if (filtered.isEmpty()) return
        if (isRoomParticipant) {
            if (!guardRoomPermission(RoomPermission.ENQUEUE)) return
            filtered.forEach { tr ->
                roomClient.sendGuestEnqueue(tr.toCloudPlaybackDto(), insertNext = false)
            }
            return
        }
        val s = _state.value
        if (s.queue.isEmpty() || s.currentTrack == null) {
            val first = filtered.first()
            val crate = Crate(
                id = "queue_adhoc",
                type = CrateType.USER_PLAYLIST,
                title = first.albumTitle?.takeIf { it.isNotBlank() } ?: first.title,
                subtitle = first.artists,
                coverUri = first.coverUri,
                trackCount = filtered.size,
            )
            playCrate(crate, filtered, startIndex = 0)
            return
        }
        val normalized = filtered.map(::applyAuthoritativeReactions)
        val updatedQueue = s.queue + normalized
        originalQueue = originalQueue.ifEmpty { s.queue } + normalized
        _state.update { cur -> cur.copy(queue = updatedQueue) }
        syncNeighborPalettesIntoState()
        warmImmediateNeighborCovers()
        syncServiceTrackState()
        maybePrefetchWave(s.currentIndex)
        syncUpcomingExoPlayerItem()
        persistPlaybackSnapshot(pushRemote = true)
        broadcastHostRoomUpdate(includeQueue = true)
        s.activeCrate?.let { crate ->
            scope.launch {
                cloudQueueId = repository.syncQueue(crate, updatedQueue, s.currentIndex)
            }
        }
    }

    fun moveQueueTrack(fromIndex: Int, toIndex: Int) {
        if (!guardRoomPermission(RoomPermission.EDIT_QUEUE)) return
        val s = _state.value
        if (fromIndex !in s.queue.indices || toIndex !in s.queue.indices || fromIndex == toIndex) return
        if (isRoomParticipant) {
            roomClient.sendRoomAction(
                RoomActionWireRequest(action = "move_queue", fromIndex = fromIndex, toIndex = toIndex),
            )
            return
        }
        val (updatedQueue, newCurrentIndex) = computeQueueWithMovedIndex(
            queue = s.queue,
            currentIndex = s.currentIndex,
            fromIndex = fromIndex,
            toIndex = toIndex,
        )
        if (!s.isShuffleEnabled && !s.isReverseOrderEnabled) {
            originalQueue = updatedQueue
        }
        _state.update { cur ->
            cur.copy(queue = updatedQueue, currentIndex = newCurrentIndex)
        }
        syncNeighborPalettesIntoState()
        warmImmediateNeighborCovers()
        syncServiceTrackState()
        maybePrefetchWave(newCurrentIndex)
        syncUpcomingExoPlayerItem()
        broadcastHostRoomUpdate(includeQueue = true)
        publishPlaybackToRemotes(fullQueue = true)
        scope.launch {
            s.activeCrate?.let { c -> cloudQueueId = repository.syncQueue(c, updatedQueue, newCurrentIndex) }
        }
        persistPlaybackSnapshot(pushRemote = true)
    }

    private fun mutateQueueWithTrack(track: Track, insertNext: Boolean) {
        if (_roomState.value.isActive && !RoomSyncRules.isSupportedTrack(track)) {
            emitRoomNotice(RoomNoticeType.LOCAL_TRACK_BLOCKED)
            return
        }
        if (isRoomParticipant) {
            if (!guardRoomPermission(RoomPermission.ENQUEUE)) return
            roomClient.sendGuestEnqueue(track.toCloudPlaybackDto(), insertNext = insertNext)
            return
        }
        val s = _state.value
        if (s.queue.isEmpty() || s.currentTrack == null) {
            val crate = Crate(
                id = "queue_adhoc",
                type = CrateType.USER_PLAYLIST,
                title = track.albumTitle?.takeIf { it.isNotBlank() } ?: track.title,
                subtitle = track.artists,
                coverUri = track.coverUri,
                trackCount = 1,
            )
            playCrate(crate, listOf(track), startIndex = 0)
            return
        }
        val (updatedQueue, idx) = if (insertNext) {
            computeQueueWithPlayNext(s.queue, s.currentIndex, track)
        } else {
            computeQueueWithAddToQueue(s.queue, s.currentIndex, track)
        }
        originalQueue = if (insertNext) {
            computeQueueWithPlayNext(originalQueue.ifEmpty { s.queue }, s.currentIndex, track).first
        } else {
            originalQueue.ifEmpty { s.queue } + track
        }
        _state.update { cur -> cur.copy(queue = updatedQueue, currentIndex = idx) }
        syncNeighborPalettesIntoState()
        warmImmediateNeighborCovers()
        syncServiceTrackState()
        maybePrefetchWave(idx)
        syncUpcomingExoPlayerItem()
        persistPlaybackSnapshot(pushRemote = true)
        broadcastHostRoomUpdate(includeQueue = true)
        s.activeCrate?.let { crate ->
            scope.launch {
                cloudQueueId = repository.syncQueue(crate, updatedQueue, idx)
            }
        }
    }

    fun toggleShuffle() {
        applyQueueOrderAction(QueueOrderAction.TOGGLE_SHUFFLE, roomAction = "toggle_shuffle")
    }

    fun cycleRepeatMode() {
        if (!guardRoomPermission(RoomPermission.EDIT_QUEUE)) return
        if (isRoomParticipant) {
            roomClient.sendRoomAction(RoomActionWireRequest(action = "cycle_repeat"))
            return
        }
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        setRepeatMode(next)
    }

    fun setRepeatMode(mode: RepeatMode) {
        if (!guardRoomPermission(RoomPermission.EDIT_QUEUE)) return
        if (isRoomParticipant) {
            roomClient.sendRoomAction(
                RoomActionWireRequest(
                    action = "cycle_repeat",
                    repeatMode = mode.name,
                ),
            )
            return
        }
        _state.update { it.copy(repeatMode = mode) }
        syncNeighborPalettesIntoState()
        warmImmediateNeighborCovers()
        syncServiceTrackState()
        syncUpcomingExoPlayerItem()
        persistPlaybackSnapshot(pushRemote = true)
        broadcastHostRoomUpdate()
    }

    fun shuffleQueue() {
        applyQueueOrderAction(QueueOrderAction.TOGGLE_SHUFFLE, roomAction = "toggle_shuffle")
    }

    fun reverseQueue() {
        applyQueueOrderAction(QueueOrderAction.TOGGLE_REVERSE, roomAction = "reverse_queue")
    }

    private fun applyQueueOrderAction(action: QueueOrderAction, roomAction: String) {
        if (!guardRoomPermission(RoomPermission.EDIT_QUEUE)) return
        if (isRoomParticipant) {
            roomClient.sendRoomAction(RoomActionWireRequest(action = roomAction))
            return
        }
        val s = _state.value
        val transition = computeQueueOrderTransition(
            queue = s.queue,
            originalQueue = originalQueue,
            currentIndex = s.currentIndex,
            isShuffleEnabled = s.isShuffleEnabled,
            isReverseOrderEnabled = s.isReverseOrderEnabled,
            action = action,
        )
        originalQueue = transition.originalQueue
        _state.update {
            it.copy(
                isShuffleEnabled = transition.isShuffleEnabled,
                isReverseOrderEnabled = transition.isReverseOrderEnabled,
                queue = transition.queue,
                currentIndex = transition.currentIndex,
            )
        }
        syncNeighborPalettesIntoState()
        if (transition.queue.isNotEmpty() && transition.currentIndex in transition.queue.indices) {
            warmImmediateNeighborCovers()
            syncServiceTrackState()
            maybePrefetchWave(transition.currentIndex)
            syncUpcomingExoPlayerItem()
            val updatedState = _state.value
            persistPlaybackSnapshot(pushRemote = true)
            broadcastHostRoomUpdate(includeQueue = true)
            updatedState.activeCrate?.let { crate ->
                scope.launch {
                    cloudQueueId = repository.syncQueue(crate, updatedState.queue, updatedState.currentIndex)
                }
            }
        } else {
            persistPlaybackSnapshot(pushRemote = true)
            broadcastHostRoomUpdate(includeQueue = true)
        }
    }

    fun toggleLikeCurrent() {
        val track = _state.value.currentTrack ?: return
        toggleLikeTrack(track)
    }

    fun toggleLikeTrack(track: Track) {
        scope.launch {
            runPlaybackCatching {
                val updated = repository.toggleLike(track)
                replaceTrackInQueue(updated)
                val sid = _state.value.waveSessionId
                if (sid != null) {
                    repository.sendWaveFeedback(
                        sessionId = sid,
                        type = if (updated.isLiked) "like" else "unlike",
                        trackCompositeId = updated.compositeId,
                        batchId = _state.value.waveBatchId,
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.localizedMessage) }
            }
        }
    }

    fun toggleDislikeCurrent() {
        val track = _state.value.currentTrack ?: return
        scope.launch {
            runPlaybackCatching {
                val updated = repository.toggleDislike(track)
                replaceTrackInQueue(updated)
                val sid = _state.value.waveSessionId
                if (sid != null) {
                    repository.sendWaveFeedback(
                        sessionId = sid,
                        type = if (updated.isDisliked) "dislike" else "undislike",
                        trackCompositeId = updated.compositeId,
                        totalPlayedSeconds = livePositionMs() / 1000.0,
                        batchId = _state.value.waveBatchId,
                    )
                }
                if (updated.isDisliked && _roomState.value.canSkipTracks) {
                    skipNext()
                }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.localizedMessage) }
            }
        }
    }

    private fun replaceTrackInQueue(updated: Track) {
        originalQueue = originalQueue.map { if (it.id == updated.id) updated else it }
        _state.update { s ->
            val newQueue = s.queue.map { if (it.id == updated.id) updated else it }
            val newCurrent = if (s.currentTrack?.id == updated.id) updated else s.currentTrack
            s.copy(queue = newQueue, currentTrack = newCurrent)
        }
        syncServiceTrackState()
    }

    private fun syncServiceTrackState() {
        val s = _state.value
        val t = s.currentTrack
        val key = listOf(
            t?.id,
            t?.isLiked == true,
            t?.isDisliked == true,
            s.hasNextTrack,
            s.queue.isNotEmpty(),
        )
        if (lastSyncedServiceTuple == key) return
        lastSyncedServiceTuple = key
        backend.syncTrackState(
            t?.isLiked == true,
            t?.isDisliked == true,
            s.hasNextTrack,
            s.queue.isNotEmpty(),
        )
    }

    private fun handleTrackCompleted() {
        if (_sleepTimer.value.untilTrackEnd) {
            reportCurrentFinishedOrSkipped(skipped = false)
            finishSleepTimerPause()
            return
        }
        reportCurrentFinishedOrSkipped(skipped = false)
        if (isRoomParticipant) {
            _state.update { it.copy(isPlaying = false, isTonearmOnRecord = true) }
            updateCracklePlayback()
            return
        }
        val s = _state.value
        when {
            s.repeatMode == RepeatMode.ONE && s.currentIndex in s.queue.indices -> {
                val curTrack = s.currentTrack
                if (curTrack != null && backend.isConnected && backend.currentMediaId == curTrack.id) {
                    currentPlayId = UUID.randomUUID().toString()
                    milestoneScrobbleSent = false
                    accumulatedPlayedMs = 0L
                    lastPlayingTickMs = monotonicMs()
                    lastFlushedPlayedMs = 0L
                    backend.resetTimeline(0L)
                    backend.seekTo(0L)
                    _positionMs.value = 0L
                    backend.play()
                    _state.update { it.copy(isPlaying = true, isTonearmOnRecord = true, isBuffering = false) }
                    updateCracklePlayback()
                } else {
                    loadAndPlayIndex(s.currentIndex, playNeedleDrop = false, animateSwap = false)
                }
            }
            else -> {
                val nextIdx = s.nextTrackIndex()
                if (nextIdx != null) {
                    loadAndPlayIndex(nextIdx, playNeedleDrop = false)
                } else if (s.queue.isNotEmpty()) {
                    advanceOrFetchWaveNext(playNeedleDrop = false, animateSwap = true)
                } else {
                    _state.update { it.copy(isPlaying = false, isTonearmOnRecord = false) }
                    updateCracklePlayback()
                    broadcastHostRoomUpdate(positionMs = s.durationMs, isPlaying = false)
                }
            }
        }
    }

    private fun reportCurrentFinishedOrSkipped(skipped: Boolean) {
        if (isRecapSoundtrackMode) {
            lastPlayingTickMs = 0L
            accumulatedPlayedMs = 0L
            lastFlushedPlayedMs = 0L
            currentPlayId = null
            milestoneScrobbleSent = false
            return
        }
        val s = _state.value
        val track = s.currentTrack ?: return
        val now = monotonicMs()
        if (lastPlayingTickMs > 0L) {
            accumulatedPlayedMs += (now - lastPlayingTickMs).coerceAtLeast(0L)
            lastPlayingTickMs = 0L
        }
        val actualPlayedMs = accumulatedPlayedMs.coerceAtLeast(0L)
        val playedSec = actualPlayedMs / 1000.0
        val endSec = livePositionMs() / 1000.0
        val dur = s.durationMs.takeIf { it > 0L } ?: track.durationMs
        val thresholdMs = ListeningStatsCalculator.playCountThresholdMs(dur)
        val wasMilestoneSent = milestoneScrobbleSent
        val qualifiesAsPlay = !track.id.startsWith("local_") &&
            (actualPlayedMs >= thresholdMs || (!skipped && actualPlayedMs >= minOf(5_000L, dur.takeIf { it > 0L } ?: 5_000L)))

        val pid = currentPlayId ?: UUID.randomUUID().toString()
        currentPlayId = null
        milestoneScrobbleSent = false
        val prevFlushedMs = lastFlushedPlayedMs
        accumulatedPlayedMs = 0L
        lastFlushedPlayedMs = 0L

        val sid = s.waveSessionId
        val batchId = s.waveBatchId
        scope.launch {
            if (!wasMilestoneSent && qualifiesAsPlay) {
                repository.recordPlayedInHistory(
                    track = track,
                    playId = pid,
                    listenedMs = actualPlayedMs,
                )
            } else if (wasMilestoneSent && actualPlayedMs > prevFlushedMs && !track.id.startsWith("local_")) {
                repository.updatePlayEventListenedMs(pid, actualPlayedMs)
            }
            if (wasMilestoneSent || qualifiesAsPlay) {
                repository.reportPlayAudio(
                    track = track,
                    totalPlayedSeconds = playedSec,
                    endPositionSeconds = endSec,
                    fromCache = s.streamBadge.startsWith("Offline") || s.streamBadge.startsWith("Офлайн"),
                    crate = s.activeCrate,
                    playId = pid,
                )
            }
            if (sid != null) {
                repository.sendWaveFeedback(
                    sessionId = sid,
                    type = if (skipped) "skip" else "trackFinished",
                    trackCompositeId = track.compositeId,
                    totalPlayedSeconds = playedSec,
                    batchId = batchId,
                )
            }
        }
    }

    private fun streamCacheKeyFor(track: Track): String {
        val fcSuffix = if (repository.isFckCensorAudioActive(track.id)) ":fc" else ""
        return "${track.id}:${prefs.settings.value.audioQuality.apiValue}$fcSuffix"
    }

    private fun cachePrefetchedSource(track: Track, source: StreamSource) {
        val nowMs = monotonicMs()
        val key = streamCacheKeyFor(track)
        prefetchedSources.entries.removeIf { (_, entry) -> nowMs - entry.cachedAtMs > PREFETCH_SOURCE_TTL_MS }
        prefetchedSources.remove(key)
        prefetchedSources[key] = CachedStreamSource(source = source, cachedAtMs = nowMs)
        if (prefetchedSources.size > 4) {
            val eldest = prefetchedSources.keys.firstOrNull()
            if (eldest != null) prefetchedSources.remove(eldest)
        }
    }

    private fun getValidPrefetchedSource(track: Track): StreamSource? {
        val key = streamCacheKeyFor(track)
        val entry = prefetchedSources[key] ?: return null
        if (monotonicMs() - entry.cachedAtMs > PREFETCH_SOURCE_TTL_MS) {
            prefetchedSources.remove(key)
            return null
        }
        return entry.source
    }

    private suspend fun resolvePlayableSourceWithRetry(track: Track): StreamSource {
        getValidPrefetchedSource(track)?.let { return it }
        return try {
            repository.resolvePlayableSource(track)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            delay(900L)
            repository.resolvePlayableSource(track)
        }
    }

    private fun syncUpcomingExoPlayerItem() {
        pendingAutoWave = null
        val curTrack = _state.value.currentTrack
        if (backend.isConnected && curTrack != null && backend.currentMediaId == curTrack.id) {
            backend.clearUpcomingMediaItems()
        }
        schedulePrefetchNextTrack()
    }

    private fun schedulePrefetchNextTrack() {
        prefetchNextJob?.cancel()
        preloadUpcomingJob?.cancel()
        val snapshot = _state.value
        val curTrack = snapshot.currentTrack ?: return
        if (isRoomParticipant || snapshot.isRemoteMirror) return
        val expectedCurId = curTrack.id
        schedulePreloadUpcomingQueue(snapshot, expectedCurId)
        if (snapshot.repeatMode == RepeatMode.ONE || _sleepTimer.value.untilTrackEnd) return
        val nextIdx = snapshot.nextTrackIndex()
        if (nextIdx != null && nextIdx != snapshot.currentIndex) {
            pendingAutoWave = null
            val nextTrack = snapshot.queue.getOrNull(nextIdx) ?: return
            prefetchNextJob = scope.launch {
                delay(1_500L)
                val source = runPlaybackCatching {
                    getValidPrefetchedSource(nextTrack) ?: repository.resolvePlayableSource(nextTrack).also {
                        cachePrefetchedSource(nextTrack, it)
                    }
                }.getOrNull() ?: return@launch

                val liveState = _state.value
                if (isRoomParticipant ||
                    liveState.isRemoteMirror ||
                    liveState.currentTrack?.id != expectedCurId ||
                    liveState.repeatMode == RepeatMode.ONE ||
                    liveState.nextTrackIndex() != nextIdx
                ) {
                    return@launch
                }
                if (!backend.isConnected || backend.currentMediaId != expectedCurId) return@launch
                backend.setNextMediaItem(
                    mediaId = nextTrack.id,
                    url = source.url,
                    title = nextTrack.title,
                    artist = nextTrack.artists,
                    album = nextTrack.albumTitle,
                    artworkUrl = nextTrack.coverUrl(200),
                    cacheKey = streamCacheKeyFor(nextTrack),
                )
            }
            return
        }

        if (snapshot.repeatMode != RepeatMode.OFF || snapshot.queue.isEmpty()) return
        prefetchNextJob = scope.launch {
            delay(1_200L)
            val live0 = _state.value
            if (isRoomParticipant ||
                live0.isRemoteMirror ||
                live0.currentTrack?.id != expectedCurId ||
                live0.repeatMode != RepeatMode.OFF ||
                live0.nextTrackIndex() != null
            ) {
                return@launch
            }
            val batch = runPlaybackCatching { fetchNextWaveBatchForState(live0) }.getOrNull() ?: return@launch
            val firstTrack = batch.freshTracks.firstOrNull() ?: return@launch
            val source = runPlaybackCatching { resolvePlayableSourceWithRetry(firstTrack) }.getOrNull()
                ?: return@launch

            val live1 = _state.value
            if (isRoomParticipant ||
                live1.isRemoteMirror ||
                live1.currentTrack?.id != expectedCurId ||
                live1.repeatMode != RepeatMode.OFF ||
                live1.nextTrackIndex() != null
            ) {
                return@launch
            }
            if (!backend.isConnected || backend.currentMediaId != expectedCurId) return@launch
            val updatedCrate = if (batch.keepExistingSession) {
                live1.activeCrate?.copy(trackCount = live1.queue.size + batch.freshTracks.size) ?: batch.waveCrate
            } else {
                batch.waveCrate.copy(trackCount = live1.queue.size + batch.freshTracks.size)
            }
            val pending = PendingAutoWave(
                sourceTrackId = expectedCurId,
                waveCrate = updatedCrate,
                sessionId = batch.sessionId,
                batchId = batch.batchId,
                tracks = batch.freshTracks,
                firstTrack = firstTrack,
                resolvedSource = source,
            )
            pendingAutoWave = pending
            cachePrefetchedSource(firstTrack, source)
            repository.warmTrackCover(firstTrack)
            backend.setNextMediaItem(
                mediaId = firstTrack.id,
                url = source.url,
                title = firstTrack.title,
                artist = firstTrack.artists,
                album = firstTrack.albumTitle,
                artworkUrl = firstTrack.coverUrl(200),
                cacheKey = streamCacheKeyFor(firstTrack),
            )
            // Warm auto-wave covers & palettes and prebuffer first tracks into rolling stream cache.
            val wavePreload = pending.tracks.take(prefs.settings.value.autoPreloadTrackCount.coerceIn(1, 10))
            withContext(Dispatchers.IO) {
                for (t in wavePreload) {
                    if (t.id != firstTrack.id) {
                        repository.warmTrackCover(t)
                    }
                    getOrExtractCoverPalette(t.coverUrl(300))
                }
            }
            if (prefs.settings.value.autoPreloadQueueEnabled &&
                (!prefs.settings.value.autoPreloadWifiOnly || !backend.isMeteredConnection())
            ) {
                runPlaybackCatching { backend.preloadAudioStream(source.url, streamCacheKeyFor(firstTrack)) }
            }
        }
    }

    private fun schedulePreloadUpcomingQueue(snapshot: PlayerState, expectedCurId: String) {
        preloadUpcomingJob?.cancel()
        val preloadCount = prefs.settings.value.autoPreloadTrackCount.coerceIn(1, 15)
        val upcoming = snapshot.upcomingTracks(maxCount = preloadCount).map { it.second }
        val prevTrack = snapshot.prevTrackIndex()?.let { snapshot.queue.getOrNull(it) }
        val neighborsToWarm = buildList {
            if (prevTrack != null) add(prevTrack)
            addAll(upcoming)
        }.distinctBy { it.id }

        if (neighborsToWarm.isEmpty()) return
        preloadUpcomingJob = scope.launch {
            // 1. Always pre-warm covers (200/300/600) & extract cover color palettes ahead of swipes.
            for (tr in neighborsToWarm.take(4)) {
                repository.warmTrackCover(tr)
            }
            withContext(Dispatchers.IO) {
                for (tr in neighborsToWarm) {
                    if (_state.value.currentTrack?.id != expectedCurId) return@withContext
                    getOrExtractCoverPalette(tr.coverUrl(300))
                }
            }
            syncNeighborPalettesIntoState()

            // 2. Sequentially preload audio streams into rolling media cache for signal-free metro rides.
            val settings = prefs.settings.value
            if (!settings.autoPreloadQueueEnabled || _state.value.currentTrack?.id != expectedCurId) return@launch
            if (settings.autoPreloadWifiOnly && backend.isMeteredConnection()) return@launch
            delay(1_100L)
            for (tr in upcoming) {
                val live = _state.value
                if (isRoomParticipant || live.isRemoteMirror || live.currentTrack?.id != expectedCurId) break
                if (tr.id.startsWith("local_") || !tr.localUri.isNullOrBlank()) continue
                val src = runPlaybackCatching {
                    getValidPrefetchedSource(tr) ?: repository.resolvePlayableSource(tr).also {
                        cachePrefetchedSource(tr, it)
                    }
                }.getOrNull() ?: continue
                if (!src.isOffline && (src.url.startsWith("http://") || src.url.startsWith("https://"))) {
                    runPlaybackCatching {
                        backend.preloadAudioStream(src.url, streamCacheKeyFor(tr))
                    }
                }
            }
        }
    }

    private fun handleAutoTransitionToTrack(mediaId: String) {
        if (isRoomParticipant) return
        if (_sleepTimer.value.untilTrackEnd) {
            if (backend.isConnected) {
                backend.pause()
                backend.seekTo(0L)
            }
            reportCurrentFinishedOrSkipped(skipped = false)
            finishSleepTimerPause()
            return
        }
        val s = _state.value
        val prevTrack = s.currentTrack
        if (prevTrack != null && prevTrack.id == mediaId && s.repeatMode != RepeatMode.ONE) return

        val pendingWave = pendingAutoWave
        val isPendingWaveHit = pendingWave != null &&
            pendingWave.firstTrack.id == mediaId &&
            (prevTrack == null || pendingWave.sourceTrackId == prevTrack.id)

        val expectedNext = s.nextTrackIndex()
        val workingQueue: List<Track>
        val targetIdx: Int
        val promotedCrate: Crate?
        val promotedSessionId: String?
        val promotedBatchId: String?

        if (expectedNext != null && s.queue.getOrNull(expectedNext)?.id == mediaId) {
            workingQueue = s.queue
            targetIdx = expectedNext
            promotedCrate = s.activeCrate
            promotedSessionId = s.waveSessionId
            promotedBatchId = s.waveBatchId
        } else {
            val queueIdx = s.queue.indexOfFirst { it.id == mediaId }
            if (queueIdx in s.queue.indices) {
                workingQueue = s.queue
                targetIdx = queueIdx
                promotedCrate = s.activeCrate
                promotedSessionId = s.waveSessionId
                promotedBatchId = s.waveBatchId
            } else if (isPendingWaveHit) {
                val pending = checkNotNull(pendingWave)
                val existingIds = s.queue.mapTo(HashSet()) { it.id }
                val freshEnriched = pending.tracks
                    .filter { existingIds.add(it.id) }
                    .map(::applyAuthoritativeReactions)
                val existingOrigIds = originalQueue.mapTo(HashSet()) { it.id }
                originalQueue = originalQueue + freshEnriched.filter { existingOrigIds.add(it.id) }
                workingQueue = s.queue + freshEnriched
                targetIdx = workingQueue.indexOfFirst { it.id == mediaId }
                promotedCrate = pending.waveCrate.copy(trackCount = workingQueue.size)
                promotedSessionId = pending.sessionId
                promotedBatchId = pending.batchId ?: s.waveBatchId
                pendingAutoWave = null
                if (s.waveSessionId != promotedSessionId) {
                    scope.launch {
                        runPlaybackCatching {
                            repository.sendWaveFeedback(promotedSessionId, "radioStarted", batchId = promotedBatchId)
                        }
                    }
                }
            } else {
                return
            }
        }
        if (targetIdx !in workingQueue.indices || (targetIdx == s.currentIndex && prevTrack?.id == workingQueue[targetIdx].id)) return

        reportCurrentFinishedOrSkipped(skipped = false)
        abortScrubIfActive()
        val (trimmedQueue, finalIdx) = if (isWaveCrate(promotedCrate)) {
            trimWaveQueueHead(workingQueue, targetIdx)
        } else {
            workingQueue to targetIdx
        }
        val nextTrack = applyAuthoritativeReactions(trimmedQueue[finalIdx])
        val cachedSource = getValidPrefetchedSource(nextTrack)
        autoRetryCount = 0
        currentPlayId = UUID.randomUUID().toString()
        milestoneScrobbleSent = false
        accumulatedPlayedMs = 0L
        lastPlayingTickMs = monotonicMs()
        lastYnisonHeartbeatClockMs = lastPlayingTickMs
        lastLocalTakeoverWallMs = maxOf(lastLocalTakeoverWallMs, System.currentTimeMillis())
        lastFlushedPlayedMs = 0L

        val prevCover = prevTrack?.coverUrl(600)
        val cachedCurPalette = getCachedCoverPalette(nextTrack.coverUrl(300))
        _positionMs.value = 0L
        _state.update {
            it.copy(
                activeCrate = promotedCrate,
                queue = trimmedQueue.mapIndexed { idx, tr -> if (idx == finalIdx) nextTrack else applyAuthoritativeReactions(tr) },
                currentIndex = finalIdx,
                currentTrack = nextTrack,
                waveSessionId = promotedSessionId,
                waveBatchId = promotedBatchId,
                durationMs = nextTrack.durationMs,
                isBuffering = false,
                isScrubbing = false,
                isTonearmOnRecord = true,
                isPlaying = backend.isPlaying,
                isRemoteMirror = false,
                isRemotePlaying = false,
                remoteDeviceName = null,
                remoteDeviceType = null,
                errorMessage = null,
                previousCoverUrl = prevCover,
                coverPrimaryArgb = cachedCurPalette?.primaryArgb ?: it.coverPrimaryArgb,
                coverSecondaryArgb = cachedCurPalette?.secondaryArgb ?: it.coverSecondaryArgb,
                coverIsLight = cachedCurPalette?.isLightCover ?: it.coverIsLight,
                coverWhiteness = cachedCurPalette?.coverWhiteness ?: it.coverWhiteness,
                recordSwapDirection = 1,
                recordSwapEpoch = it.recordSwapEpoch + 1,
                streamBadge = cachedSource?.let { src -> formatStreamBadge(src.codec, src.bitrate, src.isOffline) } ?: "",
            )
        }
        syncNeighborPalettesIntoState()
        syncServiceTrackState()
        repository.warmTrackCover(nextTrack)
        warmImmediateNeighborCovers()
        fetchLyricsForTrack(nextTrack)
        extractCoverAccent(nextTrack.coverUrl(300))
        maybePrefetchWave(finalIdx)
        persistPlaybackSnapshot(pushRemote = true, debounceMs = 600L)
        cloudQueueId?.let { qid -> scope.launch { repository.updateQueuePosition(qid, finalIdx) } }
        broadcastHostRoomUpdate(
            includeCrate = true,
            includeQueue = true,
            positionMs = 0L,
            isPlaying = true,
            barrier = false,
        )
        publishPlaybackToRemotes(
            fullQueue = true,
            positionMsOverride = 0L,
            pausedOverride = false,
        )
        val sid = _state.value.waveSessionId
        if (sid != null) {
            scope.launch {
                repository.sendWaveFeedback(
                    sessionId = sid,
                    type = "trackStarted",
                    trackCompositeId = nextTrack.compositeId,
                    batchId = _state.value.waveBatchId,
                )
            }
        }
        schedulePrefetchNextTrack()
    }

    private fun loadAndPlayIndex(
        index: Int,
        playNeedleDrop: Boolean,
        direction: Int = 1,
        animateSwap: Boolean = true,
        initialPositionMs: Long = 0L,
        keepRetryCount: Boolean = false,
        keepPlayingUiState: Boolean = false,
    ) {
        val s = _state.value
        val (trimmedQueue, safeLoadIdx) = if (s.isWaveMode) {
            trimWaveQueueHead(s.queue, index)
        } else {
            s.queue to index
        }
        val track = trimmedQueue.getOrNull(safeLoadIdx)?.let(::applyAuthoritativeReactions) ?: return
        if (isRoomHost && !RoomSyncRules.isSupportedTrack(track)) {
            emitRoomNotice(RoomNoticeType.LOCAL_TRACK_BLOCKED)
            return
        }
        pendingAutoWave = null
        dropTonearmJob?.cancel()
        waveStartJob?.cancel()
        markLocalTakeoverAndClearMirror()
        lastYnisonHeartbeatClockMs = monotonicMs()
        val prevCover = s.currentTrack?.coverUrl(600)
        if (!keepRetryCount) {
            autoRetryCount = 0
        }
        retryPlaybackJob?.cancel()
        prefetchNextJob?.cancel()
        preloadUpcomingJob?.cancel()
        lyricsJob?.cancel()
        val switchStartedMs = monotonicMs()
        currentPlayId = UUID.randomUUID().toString()
        milestoneScrobbleSent = false
        accumulatedPlayedMs = 0L
        lastPlayingTickMs = 0L
        lastFlushedPlayedMs = 0L

        val deferMediaIpcForLiveSwipe = !animateSwap && !isRecapSoundtrackMode
        abortScrubIfActive()
        if (!deferMediaIpcForLiveSwipe) {
            if (backend.isConnected && backend.isPlaying) {
                backend.pause()
            }
            backend.resetTimeline(0L)
        }
        scrubAudioBuffer.reset(track.id)
        _positionMs.value = initialPositionMs.coerceAtLeast(0L)
        val cachedCurPalette = getCachedCoverPalette(track.coverUrl(300))
        val hasLyricsCandidate = true
        _state.update {
            val baseUpdated = it.copy(
                queue = trimmedQueue,
                currentIndex = safeLoadIdx,
                currentTrack = track,
                durationMs = track.durationMs,
                isBuffering = true,
                isPlaying = keepPlayingUiState,
                isScrubbing = false,
                isTonearmOnRecord = true,
                isLyricsLoading = hasLyricsCandidate,
                lyricsResult = LyricsResult.Unavailable,
                isRemoteMirror = false,
                isRemotePlaying = false,
                remoteDeviceName = null,
                remoteDeviceType = null,
                errorMessage = null,
                previousCoverUrl = prevCover,
                coverPrimaryArgb = cachedCurPalette?.primaryArgb ?: it.coverPrimaryArgb,
                coverSecondaryArgb = cachedCurPalette?.secondaryArgb ?: it.coverSecondaryArgb,
                coverIsLight = cachedCurPalette?.isLightCover ?: it.coverIsLight,
                coverWhiteness = cachedCurPalette?.coverWhiteness ?: it.coverWhiteness,
                recordSwapDirection = direction,
                recordSwapEpoch = if (animateSwap) it.recordSwapEpoch + 1 else it.recordSwapEpoch,
            )
            val cachedPrev = baseUpdated.prevTrackIndex()?.let { idx ->
                getCachedCoverPalette(baseUpdated.queue.getOrNull(idx)?.coverUrl(300))
            }
            val cachedNext = baseUpdated.nextTrackIndex()?.let { idx ->
                getCachedCoverPalette(baseUpdated.queue.getOrNull(idx)?.coverUrl(300))
            }
            // Preserve outgoing track's palette when cache missed so reverse swipe settle crossfades seamlessly.
            val prevPal = cachedPrev ?: if (direction > 0 && it.coverPrimaryArgb != null) {
                CoverThemePalette(
                    primaryArgb = it.coverPrimaryArgb,
                    secondaryArgb = it.coverSecondaryArgb ?: it.coverPrimaryArgb,
                    isLightCover = it.coverIsLight ?: false,
                    coverWhiteness = it.coverWhiteness,
                )
            } else {
                null
            }
            val nextPal = cachedNext ?: if (direction < 0 && it.coverPrimaryArgb != null) {
                CoverThemePalette(
                    primaryArgb = it.coverPrimaryArgb,
                    secondaryArgb = it.coverSecondaryArgb ?: it.coverPrimaryArgb,
                    isLightCover = it.coverIsLight ?: false,
                    coverWhiteness = it.coverWhiteness,
                )
            } else {
                null
            }
            baseUpdated.copy(
                nextCoverPrimaryArgb = nextPal?.primaryArgb,
                nextCoverSecondaryArgb = nextPal?.secondaryArgb,
                nextCoverIsLight = nextPal?.isLightCover,
                nextCoverWhiteness = nextPal?.coverWhiteness ?: 0f,
                prevCoverPrimaryArgb = prevPal?.primaryArgb,
                prevCoverSecondaryArgb = prevPal?.secondaryArgb,
                prevCoverIsLight = prevPal?.isLightCover,
                prevCoverWhiteness = prevPal?.coverWhiteness ?: 0f,
            )
        }
        if (!deferMediaIpcForLiveSwipe) {
            syncServiceTrackState()
            repository.warmTrackCover(track)
            warmImmediateNeighborCovers()
        }

        loadJob?.cancel()
        loadJob = scope.launch {
            if (deferMediaIpcForLiveSwipe) {
                // Yield first so touch-release spring settle starts on frame 0 before Media3 Binder IPC runs.
                kotlinx.coroutines.yield()
                if (backend.isConnected && backend.isPlaying) {
                    backend.pause()
                }
                backend.resetTimeline(0L)
                syncServiceTrackState()
                repository.warmTrackCover(track)
                warmImmediateNeighborCovers()
            }
            if (cachedCurPalette == null) {
                launch {
                    val palette = withContext(Dispatchers.IO) {
                        getOrExtractCoverPalette(track.coverUrl(300))
                    }
                    if (matchesTrackCoverUrl(_state.value.currentTrack, track.coverUrl(300))) {
                        _state.update {
                            it.copy(
                                coverPrimaryArgb = palette?.primaryArgb,
                                coverSecondaryArgb = palette?.secondaryArgb,
                                coverIsLight = palette?.isLightCover,
                                coverWhiteness = palette?.coverWhiteness ?: 0f,
                            )
                        }
                    }
                }
            }
            if (!isRecapSoundtrackMode) {
                cloudQueueId?.let { qid ->
                    launch { repository.updateQueuePosition(qid, safeLoadIdx) }
                }
            }

            if (playNeedleDrop && prefs.settings.value.needleSoundEnabled) {
                vinylSound.playNeedleDrop()
            }

            val useBarrier = isRoomHost && _roomState.value.onlineCount > 1
            if (isRoomHost) {
                pendingHostBarrierPlay = useBarrier
                pendingHostBarrierTrackId = if (useBarrier) track.id else null
                lastHostBarrierSyncSeq = _roomState.value.syncSeq
                broadcastHostRoomUpdate(
                    includeCrate = true,
                    includeQueue = true,
                    positionMs = initialPositionMs.coerceAtLeast(0L),
                    isPlaying = true,
                    barrier = useBarrier,
                )
            } else {
                pendingHostBarrierTrackId = null
            }

            val sourceResult = runPlaybackCatching { resolvePlayableSourceWithRetry(track) }
            sourceResult.onSuccess { source ->
                val controller = awaitController()
                controller.setPlaybackParams(1.0f, 1.0f)
                if (isDesktop && !isRecapSoundtrackMode) {
                    controller.volume = _volume.value
                }
                controller.setPlayWhenReady(!useBarrier)
                controller.setMediaItem(
                    mediaId = track.id,
                    url = source.url,
                    title = track.title,
                    artist = track.artists,
                    album = track.albumTitle,
                    artworkUrl = track.coverUrl(200),
                    cacheKey = streamCacheKeyFor(track),
                )
                if (initialPositionMs > 0L) {
                    controller.seekTo(initialPositionMs)
                }
                controller.prepare()

                val badge = formatStreamBadge(source.codec, source.bitrate, source.isOffline)

                if (useBarrier && isRoomHost) {
                    awaitMediaControllerReady(track.id)
                    val liveRoom = _roomState.value
                    val liveWire = lastRoomWire
                    val barrierTrackMatches = liveWire?.queue?.getOrNull(liveWire.currentIndex)?.id == track.id &&
                        liveRoom.syncSeq >= lastHostBarrierSyncSeq
                    if (liveRoom.status == RoomPlaybackStatus.PLAYING &&
                        pendingHostBarrierPlay &&
                        pendingHostBarrierTrackId == track.id &&
                        barrierTrackMatches
                    ) {
                        pendingHostBarrierPlay = false
                        pendingHostBarrierTrackId = null
                        if (liveWire.isPlaying) {
                            val expected = RoomSyncRules.expectedPositionMs(
                                anchorPosMs = liveWire.anchorPositionMs,
                                anchorServerMs = liveWire.anchorServerMs,
                                status = RoomPlaybackStatus.PLAYING,
                                isPlaying = true,
                                durationMs = track.durationMs,
                                localNowMs = System.currentTimeMillis(),
                                clockOffsetMs = roomClient.clockTracker.offsetMs,
                            )
                            controller.seekTo(expected)
                        }
                        controller.play()
                    } else if (liveRoom.status == RoomPlaybackStatus.PREPARING &&
                        pendingHostBarrierPlay &&
                        pendingHostBarrierTrackId == track.id &&
                        controller.isReady
                    ) {
                        roomClient.sendClientReady(liveRoom.syncSeq)
                    }
                } else {
                    controller.play()
                }

                publishPlaybackToRemotes(
                    fullQueue = true,
                    positionMsOverride = initialPositionMs,
                    pausedOverride = false,
                )

                val sid = _state.value.waveSessionId
                if (sid != null) {
                    repository.sendWaveFeedback(
                        sessionId = sid,
                        type = "trackStarted",
                        trackCompositeId = track.compositeId,
                        batchId = _state.value.waveBatchId,
                    )
                }

                // Wait out the disc swipe/swap settle window before launching background chores so
                // SQLite/Coil/palette/UI recompositions never collide with the final landing frames.
                val settleGuardMs = if (!animateSwap) 300L else 220L
                val remainingSettleMs = settleGuardMs - (monotonicMs() - switchStartedMs)
                if (remainingSettleMs > 0L) {
                    delay(remainingSettleMs)
                }
                if (_state.value.streamBadge != badge) {
                    _state.update { it.copy(streamBadge = badge) }
                    syncServiceTrackState()
                }
                schedulePrefetchNextTrack()
            }.onFailure { err ->
                pendingHostBarrierPlay = false
                keepRecapPlayingUiState = false
                _state.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = false,
                        isTonearmOnRecord = false,
                        errorMessage = err.localizedMessage ?: currentStrings().streamLoadFailedMsg,
                    )
                }
            }

            if (_state.value.currentTrack?.id == track.id) {
                val settleGuardMs = if (!animateSwap) 300L else 220L
                val remainingSettleMs = settleGuardMs - (monotonicMs() - switchStartedMs)
                if (remainingSettleMs > 0L) {
                    delay(remainingSettleMs)
                }
                if (hasLyricsCandidate) {
                    fetchLyricsForTrack(track, resetFirst = false)
                }
                maybePrefetchWave(safeLoadIdx)
                persistPlaybackSnapshot(pushRemote = true, debounceMs = 600L)
            }
        }
    }

    private data class PreparedWaveBatch(
        val keepExistingSession: Boolean,
        val waveCrate: Crate,
        val sessionId: String,
        val batchId: String?,
        val freshTracks: List<Track>,
    )

    private fun advanceOrFetchWaveNext(playNeedleDrop: Boolean, animateSwap: Boolean) {
        if (waveAdvanceJob?.isActive == true) return
        waveAdvanceJob = scope.launch {
            _state.update { it.copy(isBuffering = true, errorMessage = null) }
            prefetchJob?.join()
            val cur = _state.value
            val cachedAuto = pendingAutoWave
            if (cur.nextTrackIndex() == null &&
                cachedAuto != null &&
                cachedAuto.sourceTrackId == cur.currentTrack?.id &&
                cachedAuto.tracks.isNotEmpty()
            ) {
                pendingAutoWave = null
                val existingOrigIds = originalQueue.mapTo(HashSet()) { it.id }
                val freshEnriched = cachedAuto.tracks.map(::applyAuthoritativeReactions)
                originalQueue = originalQueue + freshEnriched.filter { existingOrigIds.add(it.id) }
                _state.update { stateNow ->
                    val merged = stateNow.queue + freshEnriched
                    stateNow.copy(
                        queue = merged,
                        activeCrate = cachedAuto.waveCrate.copy(trackCount = merged.size),
                        waveSessionId = cachedAuto.sessionId,
                        waveBatchId = cachedAuto.batchId ?: stateNow.waveBatchId,
                    )
                }
            } else if (_state.value.nextTrackIndex() == null) {
                prefetchJob = launch {
                    runPlaybackCatching { fetchAndAppendWaveTracks() }
                }
                prefetchJob?.join()
            }
            val targetIdx = _state.value.nextTrackIndex()
            if (targetIdx != null && targetIdx in _state.value.queue.indices) {
                loadAndPlayIndex(
                    index = targetIdx,
                    playNeedleDrop = playNeedleDrop,
                    direction = 1,
                    animateSwap = animateSwap,
                )
            } else {
                _state.update { it.copy(isBuffering = false, isPlaying = false, isTonearmOnRecord = false) }
                updateCracklePlayback()
            }
        }
    }

    private suspend fun startWaveBatchWithRetry(
        seeds: List<String>,
        playedIds: List<String>,
    ) = try {
        repository.startWave(seeds, playedIds)
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        delay(450L)
        repository.startWave(seeds, playedIds)
    }

    private suspend fun fetchNextWaveBatchForState(snapshot: PlayerState): PreparedWaveBatch? {
        val strings = currentStrings()
        val spec = resolveWaveContinuationSpec(
            crate = snapshot.activeCrate,
            queue = snapshot.queue,
            currentTrack = snapshot.currentTrack,
            waveTuning = snapshot.waveTuning,
            waveTitlePrefix = strings.vibeWavePrefix,
            waveSubtitle = strings.myWavePersonalSubtitle,
        ) ?: return null
        val seeds = spec.seeds
        val playedIds = buildWavePlayedIds(snapshot.queue, excludedWaveIds, maxCount = 30)

        val initialBatch = if (spec.keepExistingSession) {
            snapshot.waveSessionId?.let { sid ->
                runPlaybackCatching { repository.nextWaveTracks(sid, playedIds) }.getOrNull()
            }
        } else {
            null
        }
        val initialFresh = initialBatch?.let {
            filterFreshWaveTracks(it.tracks, snapshot.queue, excludedWaveIds)
        }.orEmpty()

        val finalBatch = if (
            initialBatch != null &&
            !initialBatch.unknownSession &&
            !initialBatch.terminated &&
            initialFresh.isNotEmpty()
        ) {
            initialBatch
        } else {
            val attempts = buildWaveRecoveryAttempts(
                primarySeeds = seeds,
                playedIds = playedIds,
                currentTrackCompositeId = snapshot.currentTrack?.compositeId,
                fallbackWaveSeeds = snapshot.waveTuning.toSeeds("user:onyourwave"),
            )
            var recoveredBatch: com.platter.music.data.api.RotorBatch? = null
            var lastThrowable: Throwable? = null
            for ((attemptSeeds, attemptQueue) in attempts) {
                val candidate = try {
                    startWaveBatchWithRetry(attemptSeeds, attemptQueue)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    lastThrowable = t
                    continue
                }
                recoveredBatch = candidate
                val candidateFresh = filterFreshWaveTracks(candidate.tracks, snapshot.queue, excludedWaveIds)
                    .ifEmpty {
                        candidate.tracks.filterNot {
                            excludedWaveIds.contains(it.compositeId) || it.id == snapshot.currentTrack?.id
                        }.distinctBy { it.id }
                    }
                if (candidateFresh.isNotEmpty()) {
                    runPlaybackCatching {
                        repository.sendWaveFeedback(candidate.sessionId, "radioStarted", batchId = candidate.batchId)
                    }
                    break
                }
            }
            recoveredBatch ?: throw (lastThrowable ?: IllegalStateException("Wave recovery failed"))
        }

        val fresh = filterFreshWaveTracks(finalBatch.tracks, snapshot.queue, excludedWaveIds)
            .ifEmpty {
                finalBatch.tracks.filterNot {
                    excludedWaveIds.contains(it.compositeId) || it.id == snapshot.currentTrack?.id
                }.distinctBy { it.id }
            }
            .map(::applyAuthoritativeReactions)
        return PreparedWaveBatch(
            keepExistingSession = spec.keepExistingSession,
            waveCrate = spec.waveCrate,
            sessionId = finalBatch.sessionId,
            batchId = finalBatch.batchId,
            freshTracks = fresh,
        )
    }

    private suspend fun fetchAndAppendWaveTracks(): Int {
        val snapshot = _state.value
        val prepared = fetchNextWaveBatchForState(snapshot) ?: return 0
        if (prepared.freshTracks.isEmpty()) {
            _state.update {
                it.copy(
                    waveSessionId = prepared.sessionId,
                    waveBatchId = prepared.batchId ?: it.waveBatchId,
                )
            }
            return 0
        }

        val existingOrigIds = originalQueue.mapTo(HashSet()) { it.id }
        originalQueue = originalQueue + prepared.freshTracks.filter { existingOrigIds.add(it.id) }
        _state.update { cur ->
            val existingQueueIds = cur.queue.mapTo(HashSet()) { it.id }
            val uniqueFresh = prepared.freshTracks.filter { existingQueueIds.add(it.id) }
            val merged = cur.queue + uniqueFresh
            val updatedCrate = if (prepared.keepExistingSession) {
                cur.activeCrate?.copy(trackCount = merged.size)
            } else {
                prepared.waveCrate.copy(trackCount = merged.size)
            }
            cur.copy(
                queue = merged,
                activeCrate = updatedCrate,
                waveSessionId = prepared.sessionId,
                waveBatchId = prepared.batchId ?: cur.waveBatchId,
            )
        }
        syncNeighborPalettesIntoState()
        warmImmediateNeighborCovers()
        syncServiceTrackState()
        syncUpcomingExoPlayerItem()
        if (isRoomHost) {
            broadcastHostRoomUpdate(includeCrate = true, includeQueue = true)
        }
        return prepared.freshTracks.size
    }

    private fun maybePrefetchWave(currentIndex: Int) {
        if (isRoomParticipant) return
        val s = _state.value
        if (!isWaveCrate(s.activeCrate)) return
        if (s.queue.size - currentIndex > 5) return
        if (prefetchJob?.isActive == true) return

        prefetchJob = scope.launch {
            runPlaybackCatching { fetchAndAppendWaveTracks() }
        }
    }

    private fun cancelActiveAsrJob() {
        val jid = activeAsrJobId
        activeAsrJobId = null
        asrJob?.cancel()
        asrJob = null
        if (!jid.isNullOrBlank()) {
            scope.launch { repository.cancelServerAsrJob(jid) }
        }
    }

    private fun fetchLyricsForTrack(
        track: Track,
        resetFirst: Boolean = true,
    ) {
        lyricsJob?.cancel()
        if (resetFirst) {
            cancelActiveAsrJob()
            _state.update { it.copy(serverAsrState = ServerAsrState.Idle) }
        }
        val trackId = track.id
        lyricsJob = scope.launch {
            if (resetFirst) {
                _state.update { it.copy(isLyricsLoading = true, lyricsResult = LyricsResult.Unavailable) }
            }
            val result = runPlaybackCatching { repository.fetchLyrics(track) }
                .getOrDefault(LyricsResult.Unavailable)
            if (_state.value.currentTrack?.id == trackId) {
                _state.update { it.copy(isLyricsLoading = false, lyricsResult = result) }
            }
        }
    }

    fun applyLyricsLocally(trackId: String, result: LyricsResult) {
        if (_state.value.currentTrack?.id == trackId) {
            _state.update { it.copy(lyricsResult = result, isLyricsLoading = false, serverAsrState = ServerAsrState.Idle) }
        }
    }

    fun refreshCurrentTrackLyrics() {
        val cur = _state.value.currentTrack ?: return
        fetchLyricsForTrack(cur, resetFirst = false)
    }

    fun recognizeCurrentTrackLyrics() {
        val track = _state.value.currentTrack ?: return
        cancelActiveAsrJob()
        var currentJob: Job? = null
        currentJob = scope.launch {
            try {
                val result = repository.recognizeTrackLyricsOnServer(
                    track = track,
                    onPreparing = {
                        if (asrJob === currentJob && _state.value.currentTrack?.id == track.id) {
                            _state.update { it.copy(serverAsrState = ServerAsrState.Preparing(track.id)) }
                        }
                    },
                    onUploading = { pct ->
                        if (asrJob === currentJob && _state.value.currentTrack?.id == track.id) {
                            _state.update { it.copy(serverAsrState = ServerAsrState.Uploading(track.id, pct)) }
                        }
                    },
                    onQueued = { jobId, pos, total, eta ->
                        if (asrJob === currentJob) activeAsrJobId = jobId
                        if (asrJob === currentJob && _state.value.currentTrack?.id == track.id) {
                            _state.update {
                                it.copy(serverAsrState = ServerAsrState.Queued(track.id, jobId, pos, total, eta))
                            }
                        }
                    },
                    onProcessing = { jobId, pct, eta ->
                        if (asrJob === currentJob) activeAsrJobId = jobId
                        if (asrJob === currentJob && _state.value.currentTrack?.id == track.id) {
                            _state.update {
                                it.copy(serverAsrState = ServerAsrState.Processing(track.id, jobId, pct, eta))
                            }
                        }
                    },
                )
                if (asrJob === currentJob) activeAsrJobId = null
                if (asrJob === currentJob && _state.value.currentTrack?.id == track.id) {
                    _state.update {
                        it.copy(
                            lyricsResult = if (result !is LyricsResult.Unavailable) result else it.lyricsResult,
                            isLyricsLoading = false,
                            serverAsrState = if (result is LyricsResult.Unavailable) {
                                ServerAsrState.Error(track.id, "No speech detected")
                            } else {
                                ServerAsrState.Idle
                            },
                        )
                    }
                }
            } catch (ce: CancellationException) {
                if (asrJob === currentJob && _state.value.currentTrack?.id == track.id) {
                    _state.update { it.copy(serverAsrState = ServerAsrState.Idle) }
                }
                throw ce
            } catch (t: Throwable) {
                if (asrJob === currentJob) activeAsrJobId = null
                if (asrJob === currentJob && _state.value.currentTrack?.id == track.id) {
                    _state.update {
                        it.copy(
                            serverAsrState = ServerAsrState.Error(
                                track.id,
                                t.localizedMessage ?: t.message ?: "Recognition failed",
                            ),
                        )
                    }
                }
            }
        }
        asrJob = currentJob
    }

    fun cancelLyricsRecognition() {
        cancelActiveAsrJob()
        _state.update { it.copy(serverAsrState = ServerAsrState.Idle) }
    }

    private fun paletteCacheKey(coverUrl: String): String =
        OfflineDownloadManager.canonicalCoverKey(coverUrl) ?: coverUrl

    private fun getCachedCoverPalette(coverUrl: String?): CoverThemePalette? {
        if (coverUrl.isNullOrBlank()) return null
        val key = paletteCacheKey(coverUrl)
        return synchronized(paletteCacheLock) { coverPaletteCache[key] }
    }

    private suspend fun getOrExtractCoverPalette(coverUrl: String?): CoverThemePalette? {
        if (coverUrl.isNullOrBlank()) return null
        getCachedCoverPalette(coverUrl)?.let { return it }
        val extracted = runPlaybackCatching { coverAccentExtractor.extractPalette(coverUrl) }.getOrNull()
        if (extracted != null) {
            val key = paletteCacheKey(coverUrl)
            synchronized(paletteCacheLock) {
                coverPaletteCache[key] = extracted
            }
        }
        return extracted
    }

    private fun warmImmediateNeighborCovers(state: PlayerState = _state.value) {
        val nextTrack = state.nextTrackIndex()?.let { state.queue.getOrNull(it) }
        val prevTrack = state.prevTrackIndex()?.let { state.queue.getOrNull(it) }
        nextTrack?.let { repository.warmTrackCover(it) }
        if (prevTrack != null && prevTrack.id != nextTrack?.id) {
            repository.warmTrackCover(prevTrack)
        }
    }

    private fun syncNeighborPalettesIntoState() {
        val snap = _state.value
        val nextUrl = snap.nextTrackIndex()?.let { snap.queue.getOrNull(it)?.coverUrl(300) }
        val prevUrl = snap.prevTrackIndex()?.let { snap.queue.getOrNull(it)?.coverUrl(300) }
        val nextPal = getCachedCoverPalette(nextUrl)
        val prevPal = getCachedCoverPalette(prevUrl)
        val nextPrimary = nextPal?.primaryArgb
        val nextSecondary = nextPal?.secondaryArgb
        val nextIsLight = nextPal?.isLightCover
        val nextWhiteness = nextPal?.coverWhiteness ?: 0f
        val prevPrimary = prevPal?.primaryArgb
        val prevSecondary = prevPal?.secondaryArgb
        val prevIsLight = prevPal?.isLightCover
        val prevWhiteness = prevPal?.coverWhiteness ?: 0f
        if (snap.nextCoverPrimaryArgb == nextPrimary &&
            snap.nextCoverSecondaryArgb == nextSecondary &&
            snap.nextCoverIsLight == nextIsLight &&
            snap.nextCoverWhiteness == nextWhiteness &&
            snap.prevCoverPrimaryArgb == prevPrimary &&
            snap.prevCoverSecondaryArgb == prevSecondary &&
            snap.prevCoverIsLight == prevIsLight &&
            snap.prevCoverWhiteness == prevWhiteness
        ) {
            return
        }
        _state.update {
            it.copy(
                nextCoverPrimaryArgb = nextPrimary,
                nextCoverSecondaryArgb = nextSecondary,
                nextCoverIsLight = nextIsLight,
                nextCoverWhiteness = nextWhiteness,
                prevCoverPrimaryArgb = prevPrimary,
                prevCoverSecondaryArgb = prevSecondary,
                prevCoverIsLight = prevIsLight,
                prevCoverWhiteness = prevWhiteness,
            )
        }
    }

    private fun clearRecapSoundtrackStateForHandoff() {
        if (!isRecapSoundtrackMode) return
        recapFadeJob?.cancel()
        recapFadeJob = null
        isRecapSoundtrackMode = false
        keepRecapPlayingUiState = false
        recapSoundtrackSnapshot = null
        if (backend.isConnected && !_state.value.isScrubbing) {
            backend.volume = _volume.value
        }
    }

    private fun fadeRecapVolumeIn(durationMs: Long = 420L) {
        recapFadeJob?.cancel()
        recapFadeJob = scope.launch {
            val targetVol = _volume.value
            if (targetVol <= 0.005f) {
                if (backend.isConnected) backend.volume = 0f
                return@launch
            }
            if (backend.isConnected) {
                backend.volume = (targetVol * 0.08f).coerceIn(0f, 1f)
            }
            var waitedMs = 0L
            while (isRecapSoundtrackMode && backend.isConnected && !backend.isPlaying && waitedMs < 1_200L) {
                delay(40L)
                waitedMs += 40L
            }
            val steps = 12
            val stepDelay = (durationMs / steps).coerceAtLeast(16L)
            for (step in 1..steps) {
                if (!isRecapSoundtrackMode) return@launch
                val liveTarget = _volume.value
                if (liveTarget <= 0.005f) {
                    if (backend.isConnected) backend.volume = 0f
                    return@launch
                }
                val frac = step.toFloat() / steps.toFloat()
                if (backend.isConnected && !_state.value.isScrubbing) {
                    backend.volume = (liveTarget * (0.08f + 0.92f * frac)).coerceIn(0f, 1f)
                }
                if (step < steps) delay(stepDelay)
            }
        }
    }

    /** Starts or updates background favorite-track playback during Year-in-Review without polluting history or remotes. */
    fun beginRecapSoundtrack(
        tracks: List<Track>,
        startTrack: Track? = null,
        startPositionMs: Long = 0L,
    ): Boolean {
        if (_roomState.value.isActive || tracks.isEmpty()) return false
        val uniqueTracks = tracks.distinctBy { it.id }.map(::applyAuthoritativeReactions)
        if (uniqueTracks.isEmpty()) return false

        if (!isRecapSoundtrackMode) {
            val prevState = _state.value
            recapSoundtrackSnapshot = RecapSoundtrackSnapshot(
                activeCrate = prevState.activeCrate,
                queue = prevState.queue,
                originalQueue = originalQueue,
                currentIndex = prevState.currentIndex,
                currentTrack = prevState.currentTrack,
                positionMs = livePositionMs(),
                wasPlaying = prevState.isPlaying,
                repeatMode = prevState.repeatMode,
                isShuffleEnabled = prevState.isShuffleEnabled,
                isReverseOrderEnabled = prevState.isReverseOrderEnabled,
                waveSessionId = prevState.waveSessionId,
                waveBatchId = prevState.waveBatchId,
            )
            lastPlayingTickMs = 0L
            accumulatedPlayedMs = 0L
            lastFlushedPlayedMs = 0L
            currentPlayId = null
            milestoneScrobbleSent = false
            isRecapSoundtrackMode = true
        }

        val targetIdx = startTrack?.let { target ->
            uniqueTracks.indexOfFirst { it.id == target.id }.takeIf { it >= 0 }
        } ?: 0

        pendingAutoWave = null
        dropTonearmJob?.cancel()
        loadJob?.cancel()
        waveStartJob?.cancel()
        waveAdvanceJob?.cancel()
        prefetchJob?.cancel()
        prefetchNextJob?.cancel()
        abortScrubIfActive()

        val soundtrackCrate = Crate(
            id = "crate_recap_2026_soundtrack",
            type = CrateType.HISTORY,
            title = "Итоги 2026 · Любимые треки",
            subtitle = "Саундтрек года",
            coverUri = uniqueTracks.getOrNull(targetIdx)?.coverUri ?: uniqueTracks.firstOrNull()?.coverUri,
            trackCount = uniqueTracks.size,
        )
        originalQueue = uniqueTracks
        _state.update {
            it.copy(
                activeCrate = soundtrackCrate,
                queue = uniqueTracks,
                currentIndex = targetIdx,
                repeatMode = RepeatMode.ALL,
                isShuffleEnabled = false,
                isReverseOrderEnabled = false,
                waveSessionId = null,
                waveBatchId = null,
                errorMessage = null,
            )
        }
        keepRecapPlayingUiState = true
        loadAndPlayIndex(
            index = targetIdx,
            playNeedleDrop = false,
            animateSwap = false,
            initialPositionMs = startPositionMs.coerceAtLeast(0L),
            keepPlayingUiState = true,
        )
        fadeRecapVolumeIn()

        scope.launch {
            for (tr in uniqueTracks.take(6)) {
                if (!isRecapSoundtrackMode) return@launch
                repository.warmTrackCover(tr)
                withContext(Dispatchers.IO) {
                    getOrExtractCoverPalette(tr.coverUrl(300))
                }
            }
            if (isRecapSoundtrackMode) syncNeighborPalettesIntoState()
        }
        return true
    }

    /** Switches the Recap background soundtrack to [track] unless it is already the active track. */
    fun switchRecapSoundtrackTrack(
        track: Track,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
    ) {
        if (_roomState.value.isActive) return
        if (!isRecapSoundtrackMode) {
            if (autoPlay) beginRecapSoundtrack(listOf(track), track, startPositionMs)
            return
        }
        val s = _state.value
        if (s.currentTrack?.id == track.id) {
            if (autoPlay && !s.isPlaying && !s.isBuffering) {
                if (backend.isConnected && backend.currentMediaId == track.id) {
                    backend.volume = _volume.value
                    backend.play()
                    _state.update { it.copy(isPlaying = true, isTonearmOnRecord = true) }
                    updateCracklePlayback()
                } else if (s.currentIndex in s.queue.indices) {
                    keepRecapPlayingUiState = true
                    loadAndPlayIndex(
                        index = s.currentIndex,
                        playNeedleDrop = false,
                        animateSwap = false,
                        initialPositionMs = startPositionMs.coerceAtLeast(0L),
                        keepPlayingUiState = true,
                    )
                    fadeRecapVolumeIn()
                }
            }
            return
        }
        val existingIdx = s.queue.indexOfFirst { it.id == track.id }
        val targetQueue: List<Track>
        val targetIdx: Int
        if (existingIdx in s.queue.indices) {
            targetQueue = s.queue
            targetIdx = existingIdx
        } else {
            val enriched = applyAuthoritativeReactions(track)
            targetQueue = s.queue + enriched
            originalQueue = originalQueue + enriched
            targetIdx = targetQueue.lastIndex
            _state.update { it.copy(queue = targetQueue) }
        }
        if (autoPlay) {
            keepRecapPlayingUiState = true
            loadAndPlayIndex(
                index = targetIdx,
                playNeedleDrop = false,
                animateSwap = false,
                initialPositionMs = startPositionMs.coerceAtLeast(0L),
                keepPlayingUiState = true,
            )
            fadeRecapVolumeIn()
        }
    }

    /** Toggles Recap soundtrack playback quietly without vinyl needle-drop clicks or remote state writes. */
    fun toggleRecapSoundtrackPlayPause() {
        if (_roomState.value.isActive) return
        val s = _state.value
        if (s.isPlaying) {
            keepRecapPlayingUiState = false
            recapFadeJob?.cancel()
            loadJob?.cancel()
            if (backend.isConnected) backend.pause()
            scrubAudioBuffer.updateAudioMetrics(0f, 0f)
            _state.update { it.copy(isPlaying = false, isBuffering = false, isTonearmOnRecord = false) }
            updateCracklePlayback()
        } else if (backend.isConnected && s.currentTrack != null && backend.currentMediaId == s.currentTrack.id) {
            keepRecapPlayingUiState = true
            backend.volume = _volume.value
            backend.play()
            _state.update { it.copy(isPlaying = true, isTonearmOnRecord = true) }
            updateCracklePlayback()
        } else if (s.currentIndex in s.queue.indices) {
            keepRecapPlayingUiState = true
            loadAndPlayIndex(
                index = s.currentIndex,
                playNeedleDrop = false,
                animateSwap = false,
                initialPositionMs = livePositionMs(),
                keepPlayingUiState = true,
            )
            fadeRecapVolumeIn()
        }
    }

    /** Exits Recap soundtrack mode and optionally restores the pre-recap queue, position, and play state. */
    fun endRecapSoundtrack(restorePrevious: Boolean) {
        if (!isRecapSoundtrackMode) return
        recapFadeJob?.cancel()
        recapFadeJob = null
        isRecapSoundtrackMode = false
        keepRecapPlayingUiState = false
        val snap = recapSoundtrackSnapshot
        recapSoundtrackSnapshot = null
        if (backend.isConnected && !_state.value.isScrubbing) {
            backend.volume = _volume.value
        }
        if (!restorePrevious || snap == null) return

        dropTonearmJob?.cancel()
        loadJob?.cancel()
        prefetchNextJob?.cancel()
        preloadUpcomingJob?.cancel()
        abortScrubIfActive()
        if (backend.isConnected) backend.pause()
        scrubAudioBuffer.updateAudioMetrics(0f, 0f)

        originalQueue = snap.originalQueue
        _positionMs.value = snap.positionMs
        val cached = snap.currentTrack?.coverUrl(300)?.let(::getCachedCoverPalette)
        _state.update {
            it.copy(
                activeCrate = snap.activeCrate,
                queue = snap.queue,
                currentIndex = snap.currentIndex,
                currentTrack = snap.currentTrack,
                durationMs = snap.currentTrack?.durationMs ?: 0L,
                isPlaying = false,
                isBuffering = false,
                isTonearmOnRecord = snap.wasPlaying,
                repeatMode = snap.repeatMode,
                isShuffleEnabled = snap.isShuffleEnabled,
                isReverseOrderEnabled = snap.isReverseOrderEnabled,
                waveSessionId = snap.waveSessionId,
                waveBatchId = snap.waveBatchId,
                coverPrimaryArgb = cached?.primaryArgb ?: it.coverPrimaryArgb,
                coverSecondaryArgb = cached?.secondaryArgb ?: it.coverSecondaryArgb,
                coverIsLight = cached?.isLightCover ?: it.coverIsLight,
                coverWhiteness = cached?.coverWhiteness ?: it.coverWhiteness,
                errorMessage = null,
            )
        }
        syncNeighborPalettesIntoState()
        syncServiceTrackState()

        if (snap.wasPlaying && snap.currentIndex in snap.queue.indices) {
            loadAndPlayIndex(
                index = snap.currentIndex,
                playNeedleDrop = false,
                animateSwap = false,
                initialPositionMs = snap.positionMs,
            )
        } else {
            updateCracklePlayback()
        }
    }

    private fun extractCoverAccent(coverUrl: String?) {
        paletteJob?.cancel()
        neighborPaletteJob?.cancel()
        if (coverUrl == null) {
            _state.update { it.copy(coverPrimaryArgb = null, coverSecondaryArgb = null, coverIsLight = null, coverWhiteness = 0f) }
            syncNeighborPalettesIntoState()
            return
        }
        getCachedCoverPalette(coverUrl)?.let { cached ->
            _state.update {
                it.copy(
                    coverPrimaryArgb = cached.primaryArgb,
                    coverSecondaryArgb = cached.secondaryArgb,
                    coverIsLight = cached.isLightCover,
                    coverWhiteness = cached.coverWhiteness,
                )
            }
            syncNeighborPalettesIntoState()
            return
        }
        paletteJob = scope.launch {
            val palette = withContext(Dispatchers.IO) {
                getOrExtractCoverPalette(coverUrl)
            }
            if (matchesTrackCoverUrl(_state.value.currentTrack, coverUrl)) {
                _state.update {
                    it.copy(
                        coverPrimaryArgb = palette?.primaryArgb,
                        coverSecondaryArgb = palette?.secondaryArgb,
                        coverIsLight = palette?.isLightCover,
                        coverWhiteness = palette?.coverWhiteness ?: 0f,
                    )
                }
            }
            // Ensure immediate neighbor palettes are extracted promptly so live swipe gradients match right away.
            val snap = _state.value
            val nextTrack = snap.nextTrackIndex()?.let { snap.queue.getOrNull(it) }
            val prevTrack = snap.prevTrackIndex()?.let { snap.queue.getOrNull(it) }
            if (nextTrack != null || prevTrack != null) {
                neighborPaletteJob = scope.launch {
                    withContext(Dispatchers.IO) {
                        nextTrack?.let {
                            repository.warmTrackCover(it)
                            getOrExtractCoverPalette(it.coverUrl(300))
                        }
                        prevTrack?.let {
                            repository.warmTrackCover(it)
                            getOrExtractCoverPalette(it.coverUrl(300))
                        }
                    }
                    syncNeighborPalettesIntoState()
                }
            }
        }
    }

    fun queuePendingExternalLink(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.equals("platter://open", ignoreCase = true)) {
            return
        }
        if (YandexMusicLinkParser.parse(trimmed) != null) {
            _pendingYandexLink.value = trimmed
            return
        }
        FriendsLinkRules.parseChatIdInput(trimmed)?.let { cid ->
            _pendingOpenChatId.value = cid
            return
        }
        if (FriendsLinkRules.isFriendHubLink(trimmed)) {
            _pendingOpenFriendsHub.value = true
            return
        }
        FriendsLinkRules.parseFriendCodeInput(trimmed)?.let { friendCode ->
            _pendingFriendInviteCode.value = friendCode
            return
        }
        queuePendingRoomJoinCode(trimmed)
    }

    fun consumePendingOpenChatId(): Long? =
        _pendingOpenChatId.value.also { _pendingOpenChatId.value = null }

    fun consumePendingOpenFriendsHub(): Boolean =
        _pendingOpenFriendsHub.value.also { _pendingOpenFriendsHub.value = false }

    fun consumePendingFriendInviteCode(): String? =
        _pendingFriendInviteCode.value.also { _pendingFriendInviteCode.value = null }

    fun consumePendingYandexLink(): String? =
        _pendingYandexLink.value.also { _pendingYandexLink.value = null }

    fun queuePendingRoomJoinCode(rawCode: String) {
        RoomSyncRules.parseRoomCodeInput(rawCode)?.let {
            _pendingRoomJoinCode.value = it
        }
    }

    fun consumePendingRoomJoinCode(): String? =
        _pendingRoomJoinCode.value.also { _pendingRoomJoinCode.value = null }

    fun defaultRoomNickname(): String {
        val info = prefs.settings.value.accountInfo
        return prefs.getRoomNickname(
            prefs.getPreferredNickname(info?.uid, info?.displayName ?: info?.login),
        )
    }

    fun updateRoomNickname(nickname: String) {
        val cleaned = nickname.trim().take(40)
        if (cleaned.isEmpty()) return
        prefs.setRoomNickname(cleaned)
        _roomState.update { it.copy(myNickname = cleaned) }
        if (_roomState.value.isActive) {
            roomClient.sendUpdateNickname(cleaned)
        }
    }

    suspend fun createListeningRoom(
        guestPermissions: RoomPermissions = RoomPermissions(),
    ): Result<ListeningRoomState> {
        val s = _state.value
        val curTrack = s.currentTrack
        val hadUnsupported = s.queue.any { !RoomSyncRules.isSupportedTrack(it) }
        val (filteredQueue, mappedIdx) = RoomSyncRules.windowRoomQueue(s.queue, s.currentIndex)
        val initialPlayback = if (filteredQueue.isNotEmpty()) {
            RoomPlaybackSnapshotWire(
                crate = s.activeCrate?.toCloudPlaybackDto(),
                queue = filteredQueue.map { it.toCloudPlaybackDto() },
                currentIndex = mappedIdx,
                repeatMode = s.repeatMode.name,
                isShuffle = s.isShuffleEnabled,
                positionMs = livePositionMs(),
                isPlaying = s.isPlaying,
            )
        } else {
            null
        }
        val result = roomClient.createRoom(guestPermissions, initialPlayback)
        return result.map { created ->
            if (hadUnsupported) {
                emitRoomNotice(RoomNoticeType.LOCAL_TRACK_BLOCKED)
                if (curTrack != null && !RoomSyncRules.isSupportedTrack(curTrack) && filteredQueue.isEmpty()) {
                    backend.pause()
                    _positionMs.value = 0L
                    _state.update {
                        it.copy(
                            queue = emptyList(),
                            currentIndex = -1,
                            currentTrack = null,
                            isPlaying = false,
                            isTonearmOnRecord = false,
                        )
                    }
                }
            }
            enterRoomConnection(
                code = created.code,
                shareUrl = created.shareUrl,
                deepLink = created.deepLink,
                isHost = true,
                guestPermissions = created.resolvedGuestPermissions(),
            )
            _roomState.value
        }
    }

    suspend fun joinListeningRoom(codeOrLink: String): Result<ListeningRoomState> {
        val code = RoomSyncRules.parseRoomCodeInput(codeOrLink)
            ?: return Result.failure(IllegalArgumentException("invalid_code"))
        val infoResult = roomClient.fetchRoomInfo(code)
        val info = infoResult.getOrElse { return Result.failure(it) }
        if (!info.exists) {
            emitRoomNotice(RoomNoticeType.ROOM_NOT_FOUND)
            return Result.failure(IllegalStateException("room_not_found"))
        }
        enterRoomConnection(
            code = info.code,
            shareUrl = "${AppConfig.STATS_SERVER_URL.trimEnd('/')}/r/${info.code}",
            deepLink = "platter://room/${info.code}",
            isHost = false,
            guestPermissions = info.resolvedGuestPermissions(),
        )
        return Result.success(_roomState.value)
    }

    fun leaveOrCloseListeningRoom() {
        val rs = _roomState.value
        if (!rs.isActive) return
        val wasHost = rs.isHost
        if (wasHost) {
            roomClient.disconnect(sendLeave = false, closeRoom = true)
        } else {
            roomClient.disconnect(sendLeave = true)
        }
        teardownLocalRoomState(pauseAudio = !wasHost)
    }

    fun transferRoomHost(targetDeviceId: String) {
        if (!isRoomHost) return
        roomClient.sendTransferHost(targetDeviceId)
    }

    fun setRoomGuestPermissions(permissions: RoomPermissions) {
        if (!isRoomHost) return
        _roomState.update {
            it.copy(
                guestPermissions = permissions,
                allowGuestsQueue = permissions.enqueue,
            )
        }
        roomClient.sendSetGuestPermissions(permissions)
    }

    fun setRoomParticipantPermissions(
        targetDeviceId: String,
        overrides: ParticipantPermissionOverrides,
    ) {
        if (!isRoomHost) return
        _roomState.update { cur ->
            val updatedParticipants = cur.participants.map { p ->
                if (p.deviceId == targetDeviceId) p.copy(overrides = overrides) else p
            }
            cur.copy(participants = updatedParticipants)
        }
        roomClient.sendSetParticipantPermissions(targetDeviceId, overrides)
    }

    private fun enterRoomConnection(
        code: String,
        shareUrl: String,
        deepLink: String,
        isHost: Boolean,
        guestPermissions: RoomPermissions,
    ) {
        val devId = prefs.getOrCreateDeviceId()
        val nick = defaultRoomNickname()
        ynisonClient.stop()
        lastRoomWire = null
        lastReadySentSyncSeq = 0L
        lastHostBarrierSyncSeq = 0L
        pendingHostBarrierPlay = false
        pendingRemoteBarrierSyncSeq = 0L
        roomStartJob?.cancel()
        guestLoadJob?.cancel()
        guestLoadingTrackId = null
        _roomState.value = ListeningRoomState(
            isActive = true,
            code = code,
            shareUrl = shareUrl,
            deepLink = deepLink,
            myDeviceId = devId,
            myNickname = nick,
            hostDeviceId = if (isHost) devId else "",
            allowGuestsQueue = guestPermissions.enqueue,
            guestPermissions = guestPermissions,
            connectionState = RoomConnectionState.CONNECTING,
        )
        roomClient.connect(code)
    }

    private fun teardownLocalRoomState(pauseAudio: Boolean) {
        roomStartJob?.cancel()
        guestLoadJob?.cancel()
        guestLoadingTrackId = null
        pendingHostBarrierPlay = false
        pendingHostBarrierTrackId = null
        pendingRemoteBarrierSyncSeq = 0L
        lastRoomWire = null
        lastReadySentSyncSeq = 0L
        lastHostBarrierSyncSeq = 0L
        pendingAutoWave = null
        if (backend.isConnected) {
            backend.setPlaybackParams(1.0f, 1.0f)
        }
        if (pauseAudio) {
            backend.pause()
            scrubAudioBuffer.updateAudioMetrics(0f, 0f)
            _state.update { it.copy(isPlaying = false, isTonearmOnRecord = false, isBuffering = false) }
            updateCracklePlayback()
        }
        _roomState.value = ListeningRoomState(
            myDeviceId = prefs.getOrCreateDeviceId(),
            myNickname = defaultRoomNickname(),
        )
        if (prefs.settings.value.accountInfo != null && appInForeground) {
            startRemoteSync()
        }
    }

    private fun guardRoomPermission(permission: RoomPermission): Boolean {
        val rs = _roomState.value
        if (!rs.isActive || rs.isHost) return true
        if (rs.myEffectivePermissions.isAllowed(permission)) return true
        val notice = when (permission) {
            RoomPermission.ENQUEUE -> RoomNoticeType.GUEST_QUEUE_DISABLED
            RoomPermission.PLAYBACK -> RoomNoticeType.GUEST_CONTROLS_LOCKED
            else -> RoomNoticeType.PERMISSION_DENIED
        }
        emitRoomNotice(notice)
        return false
    }

    private fun filterTracksIfInRoom(tracks: List<Track>, startIndex: Int): Pair<List<Track>, Int> {
        if (!_roomState.value.isActive) return tracks to startIndex
        val filteredWithIdx = tracks.withIndex().filter { RoomSyncRules.isSupportedTrack(it.value) }
        if (filteredWithIdx.size < tracks.size) {
            emitRoomNotice(RoomNoticeType.LOCAL_TRACK_BLOCKED)
        }
        if (filteredWithIdx.isEmpty()) return emptyList<Track>() to 0
        val newStart = filteredWithIdx.indexOfFirst { it.index == startIndex }.takeIf { it >= 0 }
            ?: filteredWithIdx.indexOfFirst { it.index > startIndex }.takeIf { it >= 0 }
            ?: 0
        return filteredWithIdx.map { it.value } to newStart
    }

    private fun emitRoomNotice(type: RoomNoticeType, actor: String? = null, detail: String? = null) {
        _roomNotices.tryEmit(RoomNoticeEvent(type = type, actor = actor, detail = detail))
    }

    private fun broadcastHostRoomUpdate(
        includeCrate: Boolean = false,
        includeQueue: Boolean = false,
        positionMs: Long? = null,
        isPlaying: Boolean? = null,
        barrier: Boolean = false,
    ) {
        if (!isRoomHost) return
        val s = _state.value
        val (windowQueue, mappedIdx) = if (includeQueue) {
            RoomSyncRules.windowRoomQueue(s.queue, s.currentIndex)
        } else {
            emptyList<Track>() to s.currentIndex
        }
        roomClient.sendHostState(
            HostStateWireRequest(
                crate = if (includeCrate) s.activeCrate?.toCloudPlaybackDto() else null,
                includeCrate = includeCrate,
                queue = if (includeQueue) windowQueue.map { it.toCloudPlaybackDto() } else null,
                currentIndex = if (includeQueue) mappedIdx.coerceAtLeast(0) else null,
                repeatMode = s.repeatMode.name,
                isShuffle = s.isShuffleEnabled,
                positionMs = positionMs,
                isPlaying = isPlaying,
                barrier = barrier,
            ),
        )
    }

    private suspend fun awaitMediaControllerReady(expectedTrackId: String) {
        if (backend.currentMediaId == expectedTrackId && backend.isReady) {
            return
        }
        val signal = CompletableDeferred<Unit>()
        readyWaiter = expectedTrackId to signal
        withTimeoutOrNull(4_000L) {
            signal.await()
        }
        if (readyWaiter?.second === signal) {
            readyWaiter = null
        }
    }

    private fun handleRoomClientEvent(event: RoomClientEvent) {
        when (event) {
            is RoomClientEvent.ConnectionChanged -> {
                _roomState.update { it.copy(connectionState = event.state) }
                if (event.state == RoomConnectionState.CONNECTED && isRoomHost && _state.value.currentTrack != null) {
                    broadcastHostRoomUpdate(
                        includeCrate = true,
                        includeQueue = true,
                        positionMs = livePositionMs(),
                        isPlaying = _state.value.isPlaying,
                        barrier = false,
                    )
                }
            }

            is RoomClientEvent.ClockOffsetUpdated -> Unit

            is RoomClientEvent.ErrorNotice -> {
                val mapped = when (event.code) {
                    "local_track_forbidden" -> RoomNoticeType.LOCAL_TRACK_BLOCKED
                    "queue_forbidden" -> RoomNoticeType.GUEST_QUEUE_DISABLED
                    "not_host" -> RoomNoticeType.GUEST_CONTROLS_LOCKED
                    "permission_denied" -> RoomNoticeType.PERMISSION_DENIED
                    else -> RoomNoticeType.ERROR
                }
                emitRoomNotice(mapped, detail = event.message)
            }

            is RoomClientEvent.RoomClosed -> {
                val wasParticipant = isRoomParticipant
                roomClient.disconnect(sendLeave = false)
                teardownLocalRoomState(pauseAudio = wasParticipant)
                val noticeType = when (event.reason) {
                    "host_timeout" -> RoomNoticeType.ROOM_CLOSED_HOST_TIMEOUT
                    "room_not_found" -> RoomNoticeType.ROOM_NOT_FOUND
                    "room_unavailable" -> RoomNoticeType.ROOM_UNAVAILABLE
                    else -> RoomNoticeType.ROOM_CLOSED_HOST_LEFT
                }
                emitRoomNotice(noticeType)
            }

            is RoomClientEvent.StateUpdated -> {
                applyRoomServerSnapshot(event.wire)
            }
        }
    }

    private fun applyRoomServerSnapshot(wire: RoomStateWireResponse) {
        val prevRoom = _roomState.value
        if (!prevRoom.isActive) return
        val myDev = prevRoom.myDeviceId
        val amHost = wire.hostDeviceId == myDev
        lastRoomWire = wire

        val resolvedStatus = wire.playbackStatus()
        val resolvedDefaults = wire.resolvedGuestPermissions()
        val mappedParticipants = wire.participants.map { it.toUi(resolvedDefaults) }
        val prevPerms = prevRoom.myEffectivePermissions

        _roomState.update { cur ->
            cur.copy(
                code = wire.code.ifBlank { cur.code },
                hostDeviceId = wire.hostDeviceId,
                allowGuestsQueue = resolvedDefaults.enqueue,
                guestPermissions = resolvedDefaults,
                hostOffline = wire.hostOffline,
                hostCloseDeadlineMs = wire.hostCloseDeadlineMs,
                connectionState = if (cur.connectionState == RoomConnectionState.DISCONNECTED) {
                    RoomConnectionState.CONNECTED
                } else {
                    cur.connectionState
                },
                status = resolvedStatus,
                participants = mappedParticipants,
                syncSeq = wire.syncSeq,
                seq = wire.seq,
            )
        }
        val newPerms = _roomState.value.myEffectivePermissions

        if (prevRoom.seq > 0L) {
            when (wire.event) {
                "guest_enqueued" -> emitRoomNotice(RoomNoticeType.GUEST_ENQUEUED, actor = wire.eventActor, detail = wire.eventDetail)
                "source_changed" -> if (wire.eventActorDeviceId != myDev) {
                    emitRoomNotice(RoomNoticeType.REMOTE_SOURCE_CHANGED, actor = wire.eventActor, detail = wire.eventDetail)
                }
                "participant_permissions_updated" -> if (!amHost && wire.eventTargetDeviceId == myDev && newPerms != prevPerms) {
                    emitRoomNotice(
                        RoomNoticeType.PERMISSIONS_UPDATED,
                        detail = RoomPermission.entries.filter { newPerms.isAllowed(it) }.joinToString(",") { it.name },
                    )
                }
                "settings_updated" -> if (!amHost && newPerms != prevPerms) {
                    emitRoomNotice(
                        RoomNoticeType.PERMISSIONS_UPDATED,
                        detail = RoomPermission.entries.filter { newPerms.isAllowed(it) }.joinToString(",") { it.name },
                    )
                }
                "host_transferred" -> emitRoomNotice(RoomNoticeType.HOST_TRANSFERRED, actor = wire.eventActor)
            }
        }

        if (amHost) {
            if (!prevRoom.isHost) {
                guestLoadJob?.cancel()
                guestLoadingTrackId = null
                roomStartJob?.cancel()
                backend.setPlaybackParams(1.0f, 1.0f)
                pendingHostBarrierPlay = false
                pendingRemoteBarrierSyncSeq = 0L
            }
            if (wire.event == "guest_enqueued") {
                val remoteQueue = wire.queue.map { applyAuthoritativeReactions(it.toDomain().copy(playCount = 0)) }
                if (remoteQueue.isNotEmpty()) {
                    val curState = _state.value
                    val curQueue = curState.queue
                    if (curQueue.size <= 100) {
                        val idx = wire.currentIndex.coerceIn(0, remoteQueue.lastIndex)
                        originalQueue = remoteQueue
                        _state.update { it.copy(queue = remoteQueue, currentIndex = idx) }
                    } else {
                        val existingIds = curQueue.mapTo(HashSet()) { it.id }
                        val additions = remoteQueue.filter { existingIds.add(it.id) }
                        if (additions.isNotEmpty()) {
                            val spliced = if (wire.eventDetail == "next" && curState.currentIndex in curQueue.indices) {
                                curQueue.toMutableList().apply { addAll(curState.currentIndex + 1, additions) }
                            } else {
                                curQueue + additions
                            }
                            originalQueue = if (!curState.isShuffleEnabled && !curState.isReverseOrderEnabled) spliced else originalQueue + additions
                            _state.update { it.copy(queue = spliced) }
                        }
                    }
                    syncNeighborPalettesIntoState()
                    warmImmediateNeighborCovers()
                    syncServiceTrackState()
                    maybePrefetchWave(_state.value.currentIndex)
                    syncUpcomingExoPlayerItem()
                }
                return
            }
            if (wire.event == "source_changed" && wire.eventActorDeviceId != myDev) {
                excludedWaveIds.clear()
                _state.update { it.copy(waveSessionId = null, waveBatchId = null) }
                pendingHostBarrierPlay = false
                pendingRemoteBarrierSyncSeq = if (resolvedStatus == RoomPlaybackStatus.PREPARING) wire.syncSeq else 0L
                applyRoomSynchronizedWire(wire)
                return
            }
            if (wire.event in REMOTE_MUTATION_EVENTS && wire.eventActorDeviceId != myDev) {
                if (resolvedStatus == RoomPlaybackStatus.PREPARING) {
                    pendingHostBarrierPlay = false
                    pendingRemoteBarrierSyncSeq = wire.syncSeq
                }
                applyRoomSynchronizedWire(wire)
                return
            }
            if (wire.event == "start_playback" && pendingRemoteBarrierSyncSeq == wire.syncSeq) {
                pendingRemoteBarrierSyncSeq = 0L
                applyRoomSynchronizedWire(wire)
                return
            }
            if (pendingHostBarrierPlay && resolvedStatus == RoomPlaybackStatus.PREPARING) {
                val curTrack = _state.value.currentTrack
                if (curTrack != null && backend.isConnected &&
                    backend.currentMediaId == curTrack.id &&
                    backend.isReady
                ) {
                    roomClient.sendClientReady(wire.syncSeq)
                }
            } else if (pendingHostBarrierPlay &&
                resolvedStatus == RoomPlaybackStatus.PLAYING &&
                (
                    pendingHostBarrierTrackId == null ||
                        wire.queue.getOrNull(wire.currentIndex)?.id == pendingHostBarrierTrackId
                    )
            ) {
                pendingHostBarrierPlay = false
                pendingHostBarrierTrackId = null
                roomStartJob?.cancel()
                roomStartJob = scope.launch {
                    val controller = awaitController()
                    val waitMs = (roomClient.clockTracker.serverToLocalTimeMs(wire.anchorServerMs) - System.currentTimeMillis())
                        .coerceIn(0L, 400L)
                    if (waitMs > 12L) delay(waitMs)
                    controller.setPlaybackParams(1.0f, 1.0f)
                    controller.play()
                }
            }
            return
        }

        // Participant synchronization path
        applyRoomSynchronizedWire(wire)
    }

    private fun applyRoomSynchronizedWire(wire: RoomStateWireResponse) {
        val remoteQueue = wire.queue.map { applyAuthoritativeReactions(it.toDomain().copy(playCount = 0)) }
        val remoteCrate = wire.crate?.toDomain()
        val remoteIdx = if (remoteQueue.isEmpty()) -1 else wire.currentIndex.coerceIn(0, remoteQueue.lastIndex)
        val remoteTrack = remoteQueue.getOrNull(remoteIdx)
        val remoteRepeat = runCatching { RepeatMode.valueOf(wire.repeatMode.uppercase()) }.getOrDefault(RepeatMode.OFF)

        if (!wire.isShuffle) {
            originalQueue = remoteQueue
        }
        _state.update { s ->
            s.copy(
                activeCrate = remoteCrate,
                queue = remoteQueue,
                currentIndex = remoteIdx,
                repeatMode = remoteRepeat,
                isShuffleEnabled = wire.isShuffle,
                isReverseOrderEnabled = false,
            )
        }
        if (isRoomHost && remoteIdx >= 0) {
            maybePrefetchWave(remoteIdx)
        }

        val status = wire.playbackStatus()
        userPlaybackInitiated = true
        bootRestoreJob?.cancel()

        if (remoteTrack == null || status == RoomPlaybackStatus.IDLE) {
            roomStartJob?.cancel()
            guestLoadJob?.cancel()
            guestLoadingTrackId = null
            if (backend.isConnected) {
                backend.setPlaybackParams(1.0f, 1.0f)
                backend.pause()
                backend.clearMediaItems()
            }
            _positionMs.value = 0L
            _state.update {
                it.copy(
                    currentTrack = null,
                    isPlaying = false,
                    isTonearmOnRecord = false,
                    isBuffering = false,
                    durationMs = 0L,
                )
            }
            syncServiceTrackState()
            updateCracklePlayback()
            return
        }

        val currentLoadedId = _state.value.currentTrack?.id
        val controllerBoundId = if (backend.isConnected) backend.currentMediaId else null
        val needsTrackLoad = currentLoadedId != remoteTrack.id ||
            (controllerBoundId != remoteTrack.id && guestLoadingTrackId != remoteTrack.id)

        if (needsTrackLoad) {
            loadSyncedRoomTrack(remoteTrack, remoteIdx, wire)
            return
        }

        if (guestLoadingTrackId == remoteTrack.id) {
            return
        }

        syncServiceTrackState()
        if (isRoomHost) {
            syncUpcomingExoPlayerItem()
        }
        if (!backend.isConnected) return

        when (status) {
            RoomPlaybackStatus.PREPARING -> {
                roomStartJob?.cancel()
                backend.setPlaybackParams(1.0f, 1.0f)
                backend.setPlayWhenReady(false)
                backend.pause()
                val targetPos = wire.anchorPositionMs.coerceAtLeast(0L)
                backend.seekTo(targetPos)
                _positionMs.value = targetPos
                _state.update {
                    it.copy(
                        isTonearmOnRecord = true,
                        isPlaying = false,
                    )
                }
                updateCracklePlayback()
                if (backend.isReady && wire.syncSeq > lastReadySentSyncSeq) {
                    lastReadySentSyncSeq = wire.syncSeq
                    roomClient.sendClientReady(wire.syncSeq)
                }
            }

            RoomPlaybackStatus.PAUSED -> {
                roomStartJob?.cancel()
                backend.setPlaybackParams(1.0f, 1.0f)
                backend.setPlayWhenReady(false)
                backend.pause()
                val targetPos = wire.anchorPositionMs.coerceAtLeast(0L)
                backend.seekTo(targetPos)
                _positionMs.value = targetPos
                _state.update {
                    it.copy(
                        isTonearmOnRecord = false,
                        isPlaying = false,
                        isBuffering = false,
                    )
                }
                updateCracklePlayback()
            }

            RoomPlaybackStatus.PLAYING -> {
                if (!wire.isPlaying) return
                scheduleSyncedPlaybackStart(remoteTrack.durationMs, wire)
            }

            RoomPlaybackStatus.IDLE -> Unit
        }
    }

    private fun loadSyncedRoomTrack(track: Track, index: Int, wire: RoomStateWireResponse) {
        roomStartJob?.cancel()
        guestLoadJob?.cancel()
        abortScrubIfActive()
        reportCurrentFinishedOrSkipped(skipped = true)
        currentPlayId = UUID.randomUUID().toString()
        milestoneScrobbleSent = false
        accumulatedPlayedMs = 0L
        lastPlayingTickMs = 0L
        lastFlushedPlayedMs = 0L
        autoRetryCount = 0
        guestLoadingTrackId = track.id
        val prevCover = _state.value.currentTrack?.coverUrl(600)
        val initialExpected = RoomSyncRules.expectedPositionMs(
            anchorPosMs = wire.anchorPositionMs,
            anchorServerMs = wire.anchorServerMs,
            status = wire.playbackStatus(),
            isPlaying = wire.isPlaying,
            durationMs = track.durationMs,
            localNowMs = System.currentTimeMillis(),
            clockOffsetMs = roomClient.clockTracker.offsetMs,
        )
        _positionMs.value = initialExpected
        _state.update {
            it.copy(
                currentIndex = index,
                currentTrack = track,
                durationMs = track.durationMs,
                isBuffering = true,
                isPlaying = false,
                isScrubbing = false,
                isTonearmOnRecord = true,
                errorMessage = null,
                previousCoverUrl = prevCover,
                recordSwapDirection = 1,
                recordSwapEpoch = it.recordSwapEpoch + 1,
            )
        }
        syncServiceTrackState()
        fetchLyricsForTrack(track)
        extractCoverAccent(track.coverUrl(300))

        guestLoadJob = scope.launch {
            val sourceResult = runPlaybackCatching { resolvePlayableSourceWithRetry(track) }
            sourceResult.onSuccess { source ->
                val latestWire = lastRoomWire ?: wire
                val latestTrackId = latestWire.queue.getOrNull(latestWire.currentIndex)?.id
                if (latestTrackId != track.id || !_roomState.value.isActive) {
                    if (guestLoadingTrackId == track.id) guestLoadingTrackId = null
                    return@onSuccess
                }
                val controller = awaitController()
                val prepExpected = RoomSyncRules.expectedPositionMs(
                    anchorPosMs = latestWire.anchorPositionMs,
                    anchorServerMs = latestWire.anchorServerMs,
                    status = latestWire.playbackStatus(),
                    isPlaying = latestWire.isPlaying,
                    durationMs = track.durationMs,
                    localNowMs = System.currentTimeMillis(),
                    clockOffsetMs = roomClient.clockTracker.offsetMs,
                )
                controller.setPlaybackParams(1.0f, 1.0f)
                controller.setPlayWhenReady(false)
                controller.setMediaItem(
                    mediaId = track.id,
                    url = source.url,
                    title = track.title,
                    artist = track.artists,
                    album = track.albumTitle,
                    artworkUrl = track.coverUrl(200),
                    cacheKey = streamCacheKeyFor(track),
                )
                controller.seekTo(prepExpected)
                controller.prepare()
                awaitMediaControllerReady(track.id)
                if (guestLoadingTrackId == track.id) guestLoadingTrackId = null

                val badge = formatStreamBadge(source.codec, source.bitrate, source.isOffline)
                _state.update { it.copy(streamBadge = badge, isBuffering = false) }
                syncServiceTrackState()
                schedulePrefetchNextTrack()

                val postWire = lastRoomWire ?: latestWire
                when (postWire.playbackStatus()) {
                    RoomPlaybackStatus.PREPARING -> {
                        if (postWire.syncSeq > lastReadySentSyncSeq) {
                            lastReadySentSyncSeq = postWire.syncSeq
                            roomClient.sendClientReady(postWire.syncSeq)
                        }
                    }
                    RoomPlaybackStatus.PLAYING -> if (postWire.isPlaying) {
                        scheduleSyncedPlaybackStart(track.durationMs, postWire)
                    }
                    else -> {
                        controller.pause()
                        controller.seekTo(postWire.anchorPositionMs.coerceAtLeast(0L))
                    }
                }
            }.onFailure { err ->
                if (guestLoadingTrackId == track.id) guestLoadingTrackId = null
                _state.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = false,
                        errorMessage = err.localizedMessage ?: currentStrings().streamLoadFailedMsg,
                    )
                }
            }
        }
    }

    private fun scheduleSyncedPlaybackStart(
        durationMs: Long,
        wire: RoomStateWireResponse,
    ) {
        roomStartJob?.cancel()
        val localStartAt = roomClient.clockTracker.serverToLocalTimeMs(wire.anchorServerMs)
        val waitMs = localStartAt - System.currentTimeMillis()
        if (waitMs > 15L) {
            backend.pause()
            backend.setPlaybackParams(1.0f, 1.0f)
            backend.seekTo(wire.anchorPositionMs.coerceAtLeast(0L))
            roomStartJob = scope.launch {
                delay(waitMs.coerceAtMost(3_000L))
                val latest = lastRoomWire ?: wire
                if (!_roomState.value.isActive || latest.playbackStatus() != RoomPlaybackStatus.PLAYING || !latest.isPlaying) return@launch
                backend.setPlaybackParams(1.0f, 1.0f)
                backend.seekTo(latest.anchorPositionMs.coerceAtLeast(0L))
                backend.play()
                _state.update { it.copy(isTonearmOnRecord = true, isBuffering = false) }
                updateCracklePlayback()
            }
        } else {
            val expected = RoomSyncRules.expectedPositionMs(
                anchorPosMs = wire.anchorPositionMs,
                anchorServerMs = wire.anchorServerMs,
                status = RoomPlaybackStatus.PLAYING,
                isPlaying = true,
                durationMs = durationMs,
                localNowMs = System.currentTimeMillis(),
                clockOffsetMs = roomClient.clockTracker.offsetMs,
            )
            backend.setPlaybackParams(1.0f, 1.0f)
            val snapTolerance = if (wire.event == "remote_playback") 150L else 450L
            if (abs(backend.currentPositionMs.coerceAtLeast(0L) - expected) > snapTolerance || !backend.isPlaying) {
                backend.seekTo(expected)
            }
            backend.play()
            _state.update { it.copy(isTonearmOnRecord = true, isBuffering = false) }
            updateCracklePlayback()
        }
    }

    private fun correctGuestPlaybackDrift(actualPosMs: Long, durationMs: Long) {
        val wire = lastRoomWire ?: return
        if (guestLoadingTrackId != null || roomStartJob?.isActive == true) return
        if (wire.playbackStatus() != RoomPlaybackStatus.PLAYING || !wire.isPlaying) return
        if (!backend.isReady) return
        val expectedPosMs = RoomSyncRules.expectedPositionMs(
            anchorPosMs = wire.anchorPositionMs,
            anchorServerMs = wire.anchorServerMs,
            status = RoomPlaybackStatus.PLAYING,
            isPlaying = true,
            durationMs = durationMs,
            localNowMs = System.currentTimeMillis(),
            clockOffsetMs = roomClient.clockTracker.offsetMs,
        )
        if (durationMs > 0L && expectedPosMs >= durationMs - 200L) return
        val currentSpeed = backend.playbackSpeed
        when (val action = RoomSyncRules.evaluateDriftAction(expectedPosMs, actualPosMs, currentSpeed)) {
            DriftAction.Normal -> {
                if (abs(currentSpeed - 1.0f) > 0.005f) {
                    backend.setPlaybackParams(1.0f, 1.0f)
                }
            }
            is DriftAction.AdjustSpeed -> {
                if (abs(currentSpeed - action.speed) > 0.005f) {
                    backend.setPlaybackParams(action.speed, 1.0f)
                }
            }
            is DriftAction.HardSeek -> {
                backend.setPlaybackParams(1.0f, 1.0f)
                backend.seekTo(action.targetPosMs)
            }
        }
    }

    private fun formatStreamBadge(codec: String, bitrate: Int, isOffline: Boolean): String {
        val s = currentStrings()
        if (codec.equals("local", ignoreCase = true)) return s.localBadge
        val prefix = if (isOffline) s.offlineBadgePrefix else ""
        val label = when {
            codec.contains("flac", ignoreCase = true) -> "FLAC"
            codec.contains("aac", ignoreCase = true) -> "AAC"
            codec.contains("mp3", ignoreCase = true) -> "MP3"
            else -> codec.uppercase()
        }
        val kbps = if (bitrate > 0) " $bitrate" else ""
        return "$prefix$label$kbps"
    }

    private companion object {
        const val PREFETCH_SOURCE_TTL_MS = 10L * 60_000L
        val REMOTE_MUTATION_EVENTS = setOf(
            "remote_playback",
            "remote_skip",
            "remote_queue_edited",
        )
    }
}
