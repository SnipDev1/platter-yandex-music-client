package com.platter.music.playback

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.platter.music.PlatterApp
import com.platter.music.data.api.YnisonRemoteState
import com.platter.music.data.api.YnisonSyncClient
import com.platter.music.data.local.AppPreferences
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
import com.platter.music.ui.theme.EnglishStrings
import com.platter.music.ui.theme.PlatterStrings
import com.platter.music.ui.theme.RussianStrings
import com.platter.music.ui.theme.resolveEffectiveRussian
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlayerState(
    val activeCrate: Crate? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val streamBadge: String = "",
    val isTonearmOnRecord: Boolean = false,
    val isScrubbing: Boolean = false,
    val scrubPositionMs: Long = 0L,
    val waveSessionId: String? = null,
    val waveBatchId: String? = null,
    val waveTuning: WaveTuning = WaveTuning(),
    val lyricsResult: LyricsResult = LyricsResult.Unavailable,
    val isLyricsLoading: Boolean = false,
    val coverPrimaryArgb: Int? = null,
    val coverSecondaryArgb: Int? = null,
    val errorMessage: String? = null,
    val recordSwapEpoch: Int = 0,
    val previousCoverUrl: String? = null,
    val recordSwapDirection: Int = 1,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val isShuffleEnabled: Boolean = false,
) {
    val displayedPositionMs: Long
        get() = if (isScrubbing) scrubPositionMs else positionMs

    val progress: Float
        get() = if (durationMs > 0L) {
            (displayedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val isWaveMode: Boolean
        get() = isWaveCrate(activeCrate)

    val hasNextTrack: Boolean
        get() = queue.isNotEmpty() && (
            currentIndex + 1 < queue.size ||
                (repeatMode == RepeatMode.ALL && queue.size > 1) ||
                isWaveMode
            )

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

data class QueueRemovalResult(
    val queue: List<Track>,
    val newCurrentIndex: Int,
    val removedWasCurrent: Boolean,
)

fun computeQueueAfterRemoval(
    queue: List<Track>,
    currentIndex: Int,
    removeIndex: Int,
): QueueRemovalResult? {
    if (removeIndex !in queue.indices) return null
    val updated = queue.toMutableList().apply { removeAt(removeIndex) }
    if (updated.isEmpty()) {
        return QueueRemovalResult(
            queue = emptyList(),
            newCurrentIndex = -1,
            removedWasCurrent = removeIndex == currentIndex,
        )
    }
    val removedCurrent = removeIndex == currentIndex
    val nextCurrent = when {
        removeIndex < currentIndex -> currentIndex - 1
        removedCurrent -> removeIndex.coerceAtMost(updated.lastIndex)
        else -> currentIndex
    }
    return QueueRemovalResult(
        queue = updated,
        newCurrentIndex = nextCurrent,
        removedWasCurrent = removedCurrent,
    )
}

fun computeQueueWithPlayNext(
    queue: List<Track>,
    currentIndex: Int,
    track: Track,
): Pair<List<Track>, Int> {
    if (queue.isEmpty() || currentIndex !in queue.indices) {
        return listOf(track) to 0
    }
    val insertAt = (currentIndex + 1).coerceIn(0, queue.size)
    val updated = queue.toMutableList().apply { add(insertAt, track) }
    return updated to currentIndex
}

fun computeQueueWithAddToQueue(
    queue: List<Track>,
    currentIndex: Int,
    track: Track,
): Pair<List<Track>, Int> {
    if (queue.isEmpty() || currentIndex !in queue.indices) {
        return listOf(track) to 0
    }
    return (queue + track) to currentIndex
}

fun computeQueueWithMovedIndex(
    queue: List<Track>,
    currentIndex: Int,
    fromIndex: Int,
    toIndex: Int,
): Pair<List<Track>, Int> {
    if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) {
        return queue to currentIndex
    }
    val updated = queue.toMutableList().apply {
        val moved = removeAt(fromIndex)
        add(toIndex, moved)
    }
    val newCurrentIndex = when {
        currentIndex == fromIndex -> toIndex
        fromIndex < currentIndex && toIndex >= currentIndex -> currentIndex - 1
        fromIndex > currentIndex && toIndex <= currentIndex -> currentIndex + 1
        else -> currentIndex
    }
    return updated to newCurrentIndex
}

internal fun isWaveCrate(crate: Crate?): Boolean =
    crate?.type == CrateType.MY_WAVE || crate?.type == CrateType.CUSTOM_WAVE

internal fun buildWavePlayedIds(
    queue: List<Track>,
    excludedCompositeIds: Set<String>,
    maxCount: Int = 30,
): List<String> = (excludedCompositeIds + queue.map { it.compositeId })
    .distinct()
    .takeLast(maxCount)

internal fun filterFreshWaveTracks(
    incoming: List<Track>,
    existingQueue: List<Track>,
    excludedCompositeIds: Set<String>,
): List<Track> {
    val seenIds = existingQueue.mapTo(HashSet()) { it.id }
    return incoming.filter { track ->
        !excludedCompositeIds.contains(track.compositeId) && seenIds.add(track.id)
    }
}

internal fun buildWaveRecoveryAttempts(
    primarySeeds: List<String>,
    playedIds: List<String>,
    currentTrackCompositeId: String?,
    fallbackWaveSeeds: List<String>,
): List<Pair<List<String>, List<String>>> {
    val cleanPrimary = primarySeeds.ifEmpty { listOf("user:onyourwave") }
    val cleanFallback = fallbackWaveSeeds.ifEmpty { listOf("user:onyourwave") }
    val attempts = ArrayList<Pair<List<String>, List<String>>>(5)
    fun addUnique(seeds: List<String>, queue: List<String>) {
        val pair = seeds to queue
        if (pair !in attempts) attempts += pair
    }
    addUnique(cleanPrimary, playedIds)
    if (playedIds.isNotEmpty()) {
        addUnique(cleanPrimary, emptyList())
    }
    if (!currentTrackCompositeId.isNullOrBlank()) {
        val trackSeeds = listOf("track:$currentTrackCompositeId")
        if (trackSeeds != cleanPrimary) {
            addUnique(trackSeeds, playedIds)
        }
    }
    if (cleanFallback != cleanPrimary) {
        addUnique(cleanFallback, playedIds)
    }
    addUnique(cleanFallback, emptyList())
    return attempts
}

class PlaybackController(
    private val app: PlatterApp,
    private val repository: MusicRepository,
    private val prefs: AppPreferences,
    private val vinylSound: VinylSoundEngine,
    private val scrubAudioBuffer: ScrubAudioBuffer,
    private val ynisonClient: YnisonSyncClient,
) {
    private val context = app
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMsFlow: StateFlow<Long> = _positionMs.asStateFlow()

    private fun livePositionMs(): Long {
        val controller = mediaController
        val track = _state.value.currentTrack
        if (controller != null && track != null && controller.currentMediaItem?.mediaId == track.id) {
            return controller.currentPosition.coerceAtLeast(0L)
        }
        return _positionMs.value
    }

    private var mediaController: MediaController? = null
    private var controllerReady = CompletableDeferred<MediaController>()
    private var isConnectingService: Boolean = false
    private var loadJob: Job? = null
    private var lyricsJob: Job? = null
    private var paletteJob: Job? = null
    private var prefetchJob: Job? = null
    private var prefetchNextJob: Job? = null
    private var waveAdvanceJob: Job? = null
    private var retryPlaybackJob: Job? = null
    private var autoRetryCount: Int = 0
    private val prefetchedSources = LinkedHashMap<String, StreamSource>()
    private var volumeBeforeScrub: Float = 1f
    private var wasPlayingBeforeScrub: Boolean = false
    private var lastOutOfBufferSeekAtMs: Long = 0L
    private var lastScrubVelocityDegPerSec: Float = 0f
    private var grainBurstJob: Job? = null

    private var originalQueue: List<Track> = emptyList()
    private val excludedWaveIds = HashSet<String>()
    private var currentPlayId: String? = null
    private var milestoneScrobbleSent: Boolean = false
    private var accumulatedPlayedMs: Long = 0L
    private var lastPlayingTickMs: Long = 0L
    private var lastFlushedPlayedMs: Long = 0L
    private var cloudQueueId: String? = null
    private var lastAppliedRemoteSignature: String? = null
    private var remoteSyncJob: Job? = null

    @Volatile
    private var lastLocalActionTsMs: Long = 0L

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

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val now = SystemClock.elapsedRealtime()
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
                current.copy(
                    isPlaying = isPlaying,
                    isTonearmOnRecord = if (isPlaying) true else current.isTonearmOnRecord,
                )
            }
            updateCracklePlayback()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _state.update { it.copy(isBuffering = buffering) }
            if (playbackState == Player.STATE_READY) {
                if (mediaController?.isPlaying == true) {
                    autoRetryCount = 0
                }
                val dur = mediaController?.duration ?: 0L
                if (dur > 0L) {
                    _state.update { it.copy(durationMs = dur) }
                }
            } else if (playbackState == Player.STATE_ENDED) {
                handleTrackCompleted()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val s = currentStrings()
            val cur = _state.value
            val curTrack = cur.currentTrack
            if (curTrack != null && cur.isTonearmOnRecord && cur.currentIndex in cur.queue.indices && autoRetryCount < 2) {
                prefetchedSources.remove(curTrack.id)
                val attempt = ++autoRetryCount
                val resumePos = livePositionMs()
                val idx = cur.currentIndex
                retryPlaybackJob?.cancel()
                retryPlaybackJob = scope.launch {
                    delay(1_200L * attempt)
                    val latest = _state.value
                    if (latest.isTonearmOnRecord && latest.currentIndex == idx && latest.currentTrack?.id == curTrack.id) {
                        loadAndPlayIndex(
                            index = idx,
                            playNeedleDrop = false,
                            animateSwap = false,
                            initialPositionMs = resumePos,
                            keepRetryCount = true,
                        )
                    }
                }
                return
            }
            val prefix = if (s.isRussian) "Ошибка воспроизведения" else "Playback error"
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "$prefix: ${error.localizedMessage ?: error.errorCodeName}",
                )
            }
            updateCracklePlayback()
        }
    }

    private fun currentStrings(): PlatterStrings =
        if (resolveEffectiveRussian(prefs.settings.value.appLanguage)) RussianStrings else EnglishStrings

    fun persistLocalSnapshotNow() {
        persistPlaybackSnapshot(pushRemote = false)
    }

    init {
        app.onServiceAutoTransition = { mediaId ->
            scope.launch { handleAutoTransitionToTrack(mediaId) }
        }
        connectService()
        restoreLocalSnapshotOnBoot()
        startPositionTicker()
        observeSettingsForCrackle()
        observeAuthoritativeLikes()
    }

    private fun restoreLocalSnapshotOnBoot() {
        scope.launch {
            val snap = runPlaybackCatching { repository.getLocalPlaybackSnapshot() }.getOrNull() ?: return@launch
            if (_state.value.currentTrack == null) {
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
        originalQueue = snap.queue
        _positionMs.value = pos
        _state.update { s ->
            s.copy(
                activeCrate = snap.crate,
                queue = snap.queue,
                currentIndex = snap.currentIndex,
                currentTrack = targetTrack,
                positionMs = pos,
                durationMs = dur,
                isPlaying = false,
                isTonearmOnRecord = false,
                isBuffering = false,
                isScrubbing = false,
                previousCoverUrl = null,
                errorMessage = null,
                repeatMode = snap.repeatMode,
                isShuffleEnabled = snap.isShuffle,
            )
        }
        syncServiceTrackState()
        extractCoverAccent(targetTrack.coverUrl(300))
        if (!targetTrack.id.startsWith("local_")) {
            fetchLyricsForTrack(targetTrack.id)
        }
    }

    private fun persistPlaybackSnapshot(pushRemote: Boolean) {
        val s = _state.value
        val crate = s.activeCrate ?: return
        if (s.queue.isEmpty() || s.currentIndex !in s.queue.indices) return
        val pos = livePositionMs()
        val nowWall = System.currentTimeMillis()
        latestKnownSnapshotAtMs = maxOf(latestKnownSnapshotAtMs, nowWall)
        val clockNow = SystemClock.elapsedRealtime()
        lastLocalPersistClockMs = clockNow
        if (pushRemote) {
            lastRemotePersistClockMs = clockNow
        }
        scope.launch {
            runCatching {
                repository.savePlaybackState(
                    crate = crate,
                    queue = s.queue,
                    currentIndex = s.currentIndex,
                    positionMs = pos,
                    repeatMode = s.repeatMode,
                    isShuffle = s.isShuffleEnabled,
                    pushRemote = pushRemote,
                )
            }
        }
    }

    private fun observeAuthoritativeLikes() {
        scope.launch {
            repository.likedIdsFlow.collect { likedIds ->
                _state.update { s ->
                    val updatedQueue = s.queue.map { t ->
                        val shouldLike = likedIds.contains(t.id)
                        if (t.isLiked == shouldLike) t else t.copy(isLiked = shouldLike)
                    }
                    val updatedCurrent = s.currentTrack?.let { cur ->
                        val shouldLike = likedIds.contains(cur.id)
                        if (cur.isLiked == shouldLike) cur else cur.copy(isLiked = shouldLike)
                    }
                    s.copy(queue = updatedQueue, currentTrack = updatedCurrent)
                }
                syncServiceTrackState()
            }
        }
    }

    private fun connectService() {
        if (isConnectingService) return
        isConnectingService = true
        val token = SessionToken(context, ComponentName(context, PlatterPlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(
                object : MediaController.Listener {
                    override fun onDisconnected(controller: MediaController) {
                        if (mediaController === controller) {
                            mediaController = null
                            if (controllerReady.isCompleted) {
                                controllerReady = CompletableDeferred()
                            }
                            connectService()
                        }
                    }
                },
            )
            .buildAsync()
        future.addListener(
            {
                isConnectingService = false
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    if (!controllerReady.isCompleted) {
                        controllerReady.complete(controller)
                    }
                }.onFailure {
                    if (controllerReady.isCompleted) {
                        controllerReady = CompletableDeferred()
                    }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private suspend fun awaitController(): MediaController {
        val current = mediaController
        if (current != null && current.isConnected) return current
        if (controllerReady.isCompleted) {
            controllerReady = CompletableDeferred()
        }
        connectService()
        return controllerReady.await()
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
            while (isActive) {
                val controller = mediaController
                val s = _state.value
                val track = s.currentTrack
                if (controller != null && !s.isScrubbing && track != null) {
                    val isBoundToCurrent = controller.currentMediaItem?.mediaId == track.id
                    val pos = if (isBoundToCurrent) controller.currentPosition.coerceAtLeast(0L) else _positionMs.value
                    val dur = (if (isBoundToCurrent) controller.duration.takeIf { it > 0L } else null) ?: track.durationMs
                    if (isBoundToCurrent && pos != _positionMs.value) {
                        _positionMs.value = pos
                    }
                    if (dur != s.durationMs) {
                        _state.update { it.copy(durationMs = dur) }
                    }
                    if (s.isPlaying) {
                        val clockNow = SystemClock.elapsedRealtime()
                        val shouldRemote = clockNow - lastRemotePersistClockMs >= 20_000L
                        val shouldLocal = shouldRemote || (clockNow - lastLocalPersistClockMs >= 10_000L)
                        if (shouldLocal) {
                            persistPlaybackSnapshot(pushRemote = shouldRemote)
                        }
                    }
                    if (s.isPlaying && !milestoneScrobbleSent && !track.id.startsWith("local_")) {
                        val liveRun = if (lastPlayingTickMs > 0L) {
                            (SystemClock.elapsedRealtime() - lastPlayingTickMs).coerceAtLeast(0L)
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
                delay(50L)
            }
        }
    }

    fun startRemoteSync() {
        ynisonClient.start { remote ->
            scope.launch {
                applyRemoteYnisonState(remote)
            }
        }
        scope.launch {
            if (_state.value.currentTrack == null) {
                restoreLocalSnapshotOnBoot()
            }
            val serverSnap = runPlaybackCatching { repository.fetchCloudPlaybackState() }.getOrNull()
            if (serverSnap != null && !_state.value.isPlaying &&
                (_state.value.currentTrack == null || serverSnap.updatedAtMs > latestKnownSnapshotAtMs)
            ) {
                applyPlaybackSnapshot(serverSnap)
                return@launch
            }
            delay(450L)
            if (_state.value.currentTrack != null) return@launch
            val cloud = runPlaybackCatching { repository.fetchLatestCloudQueue() }.getOrNull() ?: return@launch
            if (_state.value.currentTrack != null) return@launch
            val (crate, safeIdx, hydrated) = cloud
            val targetTrack = hydrated[safeIdx]
            originalQueue = hydrated
            _positionMs.value = 0L
            _state.update { s ->
                s.copy(
                    activeCrate = crate,
                    queue = hydrated,
                    currentIndex = safeIdx,
                    currentTrack = targetTrack,
                    positionMs = 0L,
                    durationMs = targetTrack.durationMs,
                    isPlaying = false,
                    isTonearmOnRecord = false,
                    isBuffering = false,
                    previousCoverUrl = null,
                    errorMessage = null,
                )
            }
            syncServiceTrackState()
            extractCoverAccent(targetTrack.coverUrl(300))
            if (!targetTrack.id.startsWith("local_")) {
                fetchLyricsForTrack(targetTrack.id)
            }
        }
    }

    fun stopRemoteSync() {
        remoteSyncJob?.cancel()
        lastAppliedRemoteSignature = null
        ynisonClient.stop()
    }

    private fun applyRemoteYnisonState(remote: YnisonRemoteState) {
        val localDeviceId = ynisonClient.currentDeviceId()
        if (localDeviceId != null && (remote.activeDeviceId == localDeviceId || remote.statusDeviceId == localDeviceId)) {
            return
        }
        val refs = remote.playableList
        if (refs.isEmpty()) return
        val remoteIdx = remote.currentPlayableIndex.coerceIn(0, refs.lastIndex)
        val remoteCurRef = refs[remoteIdx]
        val remoteCurId = remoteCurRef.id

        val curState = _state.value
        val remoteTs = maxOf(remote.statusTimestampMs, remote.queueTimestampMs)
        if (curState.currentTrack != null && remoteTs > 0L && remoteTs < lastLocalActionTsMs - 1_000L) {
            return
        }

        // If another Yandex client just started playing while Platter was active, pause Platter synchronously first.
        var wasLocallyPlaying = curState.isPlaying
        if (!remote.paused && (curState.isPlaying || curState.isTonearmOnRecord)) {
            mediaController?.pause()
            scrubAudioBuffer.updateAudioMetrics(0f, 0f)
            _state.update { it.copy(isPlaying = false, isTonearmOnRecord = false) }
            updateCracklePlayback()
            wasLocallyPlaying = false
        }

        // Same track, already loaded in Platter and paused -> keep progress/duration synced smoothly in real time.
        val sameTrack = curState.currentTrack?.id == remoteCurId
        val sig = "${remote.activeDeviceId}|${remote.statusDeviceId}|$remoteCurId|$remoteIdx|${remote.paused}|${remote.progressMs / 1000L}"
        if (sig == lastAppliedRemoteSignature) return
        lastAppliedRemoteSignature = sig

        if (sameTrack && !wasLocallyPlaying) {
            val remotePos = remote.progressMs.coerceAtMost(
                (curState.durationMs.takeIf { it > 0L } ?: remote.durationMs).coerceAtLeast(remote.progressMs),
            )
            _positionMs.value = remotePos
            _state.update { s ->
                s.copy(
                    positionMs = remotePos,
                    durationMs = s.durationMs.takeIf { it > 0L } ?: remote.durationMs,
                )
            }
            return
        }

        // Don't clobber active local playback if Platter wasn't paused above (i.e. remote is itself paused elsewhere).
        if (wasLocallyPlaying && curState.currentTrack != null) return

        remoteSyncJob?.cancel()
        remoteSyncJob = scope.launch {
            // Window up to 40 tracks centered around remoteIdx so current track is always hydrated.
            val startIdx = (remoteIdx - 10).coerceAtLeast(0)
            val endIdx = (startIdx + 40).coerceAtMost(refs.size)
            val windowRefs = refs.subList(startIdx, endIdx)
            val idsToFetch = windowRefs.map { ref ->
                if (!ref.albumId.isNullOrBlank()) "${ref.id}:${ref.albumId}" else ref.id
            }
            val hydrated = repository.hydrateTrackIds(idsToFetch)
            if (hydrated.isEmpty()) return@launch

            val safeIdx = hydrated.indexOfFirst { it.id == remoteCurId }.takeIf { it >= 0 }
                ?: (remoteIdx - startIdx).coerceIn(0, hydrated.lastIndex)
            val targetTrack = hydrated[safeIdx]
            val targetCrate = Crate(
                id = "ynison_${remote.entityId ?: "remote"}",
                type = when (remote.entityType?.uppercase()) {
                    "ALBUM" -> CrateType.ALBUM
                    "ARTIST" -> CrateType.ARTIST
                    "RADIO" -> CrateType.MY_WAVE
                    else -> CrateType.USER_PLAYLIST
                },
                title = targetTrack.albumTitle?.takeIf { it.isNotBlank() } ?: currentStrings().yandexMusic,
                subtitle = currentStrings().synced,
                coverUri = targetTrack.coverUri,
                trackCount = hydrated.size,
            )

            originalQueue = hydrated
            excludedWaveIds.clear()
            val dur = targetTrack.durationMs.takeIf { it > 0L } ?: remote.durationMs
            val targetPos = if (remote.progressMs > 0L) remote.progressMs.coerceAtMost(dur.coerceAtLeast(remote.progressMs)) else 0L
            _positionMs.value = targetPos
            _state.update { s ->
                s.copy(
                    activeCrate = targetCrate,
                    queue = hydrated,
                    currentIndex = safeIdx,
                    currentTrack = targetTrack,
                    positionMs = targetPos,
                    durationMs = dur,
                    isPlaying = false,
                    isTonearmOnRecord = false,
                    isBuffering = false,
                    previousCoverUrl = null,
                    errorMessage = null,
                )
            }
            syncServiceTrackState()
            extractCoverAccent(targetTrack.coverUrl(300))
            if (!targetTrack.id.startsWith("local_")) {
                fetchLyricsForTrack(targetTrack.id)
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun playCrate(crate: Crate, tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        if (_state.value.currentTrack != null) {
            reportCurrentFinishedOrSkipped(skipped = true)
        }
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        originalQueue = tracks
        excludedWaveIds.clear()
        val activeList = if (_state.value.isShuffleEnabled && tracks.size > 1) {
            val picked = tracks[safeIdx]
            listOf(picked) + tracks.filterIndexed { idx, _ -> idx != safeIdx }.shuffled()
        } else {
            tracks
        }
        val effectiveIdx = if (_state.value.isShuffleEnabled && tracks.size > 1) 0 else safeIdx
        _state.update {
            it.copy(
                activeCrate = crate,
                queue = activeList,
                currentIndex = effectiveIdx,
                waveSessionId = null,
                waveBatchId = null,
                errorMessage = null,
            )
        }
        loadAndPlayIndex(effectiveIdx, playNeedleDrop = true)
        scope.launch {
            cloudQueueId = repository.syncQueue(crate, activeList, effectiveIdx)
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
        if (_state.value.currentTrack != null) {
            reportCurrentFinishedOrSkipped(skipped = true)
        }
        val baseSeed = seeds.firstOrNull() ?: "user:onyourwave"
        val combinedSeeds = if (baseSeed == "user:onyourwave") {
            tuning.toSeeds(baseSeed)
        } else {
            seeds
        }
        loadJob?.cancel()
        waveAdvanceJob?.cancel()
        loadJob = scope.launch {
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
                originalQueue = batch.tracks
                excludedWaveIds.clear()
                _state.update {
                    it.copy(
                        activeCrate = waveCrate,
                        queue = batch.tracks,
                        currentIndex = 0,
                        isShuffleEnabled = false,
                        waveSessionId = batch.sessionId,
                        waveBatchId = batch.batchId,
                    )
                }
                repository.sendWaveFeedback(batch.sessionId, "radioStarted", batchId = batch.batchId)
                if (batch.tracks.isNotEmpty()) {
                    loadAndPlayIndex(0, playNeedleDrop = true)
                    cloudQueueId = repository.syncQueue(waveCrate, batch.tracks, 0)
                } else {
                    val emptyMsg = if (s.isRussian) "Не удалось подобрать треки для волны" else "Could not find tracks for My Vibe"
                    _state.update { it.copy(isBuffering = false, errorMessage = emptyMsg) }
                }
            }.onFailure { err ->
                val s = currentStrings()
                val failMsg = if (s.isRussian) "Ошибка запуска Моей волны" else "Failed to start My Vibe"
                _state.update {
                    it.copy(
                        isBuffering = false,
                        errorMessage = err.localizedMessage ?: failMsg,
                    )
                }
            }
        }
    }

    /**
     * Drops the tonearm onto the record (optionally seeking to [progress] 0..1) and resumes playback.
     */
    fun dropTonearm(progress: Float? = null) {
        scope.launch {
            lastLocalActionTsMs = System.currentTimeMillis()
            val s = _state.value
            val track = s.currentTrack ?: return@launch
            val controller = awaitController()
            if (controller.currentMediaItem?.mediaId != track.id && s.currentIndex in s.queue.indices) {
                val dur = s.durationMs.takeIf { it > 0L } ?: track.durationMs
                val startMs = if (progress != null) {
                    (dur * progress.coerceIn(0f, 1f)).toLong()
                } else {
                    livePositionMs()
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
                val dur = controller.duration.takeIf { it > 0L } ?: s.durationMs.takeIf { it > 0L } ?: track.durationMs
                val targetMs = (dur * progress.coerceIn(0f, 1f)).toLong()
                controller.seekTo(targetMs)
                _positionMs.value = targetMs
                _state.update { it.copy(positionMs = targetMs) }
                targetMs
            } else {
                livePositionMs()
            }
            _state.update { it.copy(isTonearmOnRecord = true) }
            controller.play()
            if (!track.id.startsWith("local_")) {
                ynisonClient.publishFullState(
                    crate = s.activeCrate,
                    queue = s.queue,
                    currentIndex = s.currentIndex,
                    positionMs = finalPosMs,
                    durationMs = s.durationMs.takeIf { it > 0L } ?: track.durationMs,
                    paused = false,
                    repeatMode = s.repeatMode,
                )
            }
        }
    }

    /**
     * Lifts the tonearm onto the rest post and pauses playback.
     */
    fun liftTonearm(notifyYnison: Boolean = true) {
        scope.launch {
            if (notifyYnison) lastLocalActionTsMs = System.currentTimeMillis()
            val s = _state.value
            val controller = mediaController ?: return@launch
            if ((s.isTonearmOnRecord || s.isPlaying) && prefs.settings.value.needleSoundEnabled) {
                vinylSound.playNeedleLift()
            }
            if (lastPlayingTickMs > 0L) {
                accumulatedPlayedMs += (SystemClock.elapsedRealtime() - lastPlayingTickMs).coerceAtLeast(0L)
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
            controller.pause()
            _positionMs.value = livePos
            _state.update { it.copy(positionMs = livePos, isTonearmOnRecord = false, isPlaying = false) }
            updateCracklePlayback()
            persistPlaybackSnapshot(pushRemote = true)
            if (notifyYnison && track != null && !track.id.startsWith("local_")) {
                ynisonClient.publishPlayingStatus(
                    positionMs = livePos,
                    durationMs = s.durationMs.takeIf { it > 0L } ?: track.durationMs,
                    paused = true,
                )
            }
        }
    }

    fun togglePlayPause() {
        val s = _state.value
        if (s.currentTrack == null) {
            playWave()
            return
        }
        if (s.isPlaying) {
            liftTonearm()
        } else {
            dropTonearm(progress = null)
        }
    }

    fun seekToMs(positionMs: Long) {
        lastLocalActionTsMs = System.currentTimeMillis()
        val s = _state.value
        val dur = s.durationMs.takeIf { it > 0L } ?: s.currentTrack?.durationMs ?: return
        val clamped = positionMs.coerceIn(0L, dur)
        app.onServiceTimelineReset?.invoke(clamped)
        mediaController?.seekTo(clamped)
        _positionMs.value = clamped
        _state.update { it.copy(positionMs = clamped) }
        persistPlaybackSnapshot(pushRemote = true)
        if (s.currentTrack != null && !s.currentTrack.id.startsWith("local_")) {
            ynisonClient.publishPlayingStatus(positionMs = clamped, durationMs = dur, paused = !s.isPlaying)
        }
    }

    fun beginPlatterScrub() {
        val controller = mediaController ?: return
        val s = _state.value
        if (s.currentTrack == null) return
        val curPos = livePositionMs()
        grainBurstJob?.cancel()
        wasPlayingBeforeScrub = controller.isPlaying
        volumeBeforeScrub = controller.volume
        lastOutOfBufferSeekAtMs = 0L
        lastScrubVelocityDegPerSec = 0f
        if (wasPlayingBeforeScrub) {
            controller.volume = 0f
            controller.pause()
        }
        _positionMs.value = curPos
        _state.update {
            it.copy(
                isScrubbing = true,
                scrubPositionMs = curPos,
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
        _state.update { it.copy(scrubPositionMs = clamped) }
        if (prefs.settings.value.needleSoundEnabled) {
            vinylSound.updateScrubState(clamped, lastScrubVelocityDegPerSec)
            maybePreviewOutOfBufferGrain(clamped, lastScrubVelocityDegPerSec)
        }
    }

    fun updateScrubVelocity(degPerSec: Float) {
        lastScrubVelocityDegPerSec = degPerSec
        if (prefs.settings.value.needleSoundEnabled) {
            vinylSound.updateScrubState(_state.value.scrubPositionMs, degPerSec)
        }
    }

    private fun maybePreviewOutOfBufferGrain(positionMs: Long, velocityDegPerSec: Float) {
        val controller = mediaController ?: return
        if (kotlin.math.abs(velocityDegPerSec) < 30f) return
        if (scrubAudioBuffer.hasAudioNear(positionMs)) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastOutOfBufferSeekAtMs < 220L) return
        lastOutOfBufferSeekAtMs = now

        grainBurstJob?.cancel()
        grainBurstJob = scope.launch {
            app.onServiceTimelineReset?.invoke(positionMs)
            controller.seekTo(positionMs)
            controller.playbackParameters = PlaybackParameters(1.45f, 1.25f)
            controller.volume = (volumeBeforeScrub * 0.55f).coerceIn(0.15f, 0.7f)
            controller.play()
            delay(130L)
            if (_state.value.isScrubbing) {
                controller.pause()
                controller.volume = 0f
            }
        }
    }

    fun endPlatterScrub(finalPositionMs: Long) {
        grainBurstJob?.cancel()
        vinylSound.stopScrubAudio()
        val controller = mediaController ?: return
        val s = _state.value
        val dur = s.durationMs.takeIf { it > 0L } ?: s.currentTrack?.durationMs ?: 0L
        val clamped = finalPositionMs.coerceIn(0L, dur.coerceAtLeast(0L))
        controller.playbackParameters = PlaybackParameters.DEFAULT
        app.onServiceTimelineReset?.invoke(clamped)
        controller.seekTo(clamped)
        controller.volume = volumeBeforeScrub
        _positionMs.value = clamped
        _state.update {
            it.copy(
                isScrubbing = false,
                positionMs = clamped,
                scrubPositionMs = clamped,
            )
        }
        if (wasPlayingBeforeScrub || s.isTonearmOnRecord) {
            controller.play()
        }
        updateCracklePlayback()
        persistPlaybackSnapshot(pushRemote = true)
        if (s.currentTrack != null && !s.currentTrack.id.startsWith("local_")) {
            ynisonClient.publishPlayingStatus(
                positionMs = clamped,
                durationMs = dur,
                paused = !(wasPlayingBeforeScrub || s.isTonearmOnRecord),
            )
        }
    }

    fun skipNext() {
        val s = _state.value
        val nextIdx = if (s.repeatMode == RepeatMode.ONE) s.nextTrackIndex() ?: s.currentIndex else s.nextTrackIndex()
        if (nextIdx != null && nextIdx in s.queue.indices) {
            reportCurrentFinishedOrSkipped(skipped = true)
            loadAndPlayIndex(nextIdx, playNeedleDrop = true, direction = 1, animateSwap = true)
            return
        }
        if (isWaveCrate(s.activeCrate)) {
            reportCurrentFinishedOrSkipped(skipped = true)
            advanceOrFetchWaveNext(playNeedleDrop = true, animateSwap = true)
        }
    }

    fun skipPrevious() {
        val s = _state.value
        val prevIdx = s.prevTrackIndex()
        if (livePositionMs() > 4_000L || prevIdx == null) {
            seekToMs(0L)
            return
        }
        reportCurrentFinishedOrSkipped(skipped = true)
        loadAndPlayIndex(prevIdx, playNeedleDrop = true, direction = -1, animateSwap = true)
    }

    fun commitLiveSwipeNext() {
        val s = _state.value
        val nextIdx = s.nextTrackIndex()
        if (nextIdx != null) {
            reportCurrentFinishedOrSkipped(skipped = true)
            loadAndPlayIndex(nextIdx, playNeedleDrop = true, direction = 1, animateSwap = false)
            return
        }
        if (isWaveCrate(s.activeCrate)) {
            reportCurrentFinishedOrSkipped(skipped = true)
            advanceOrFetchWaveNext(playNeedleDrop = true, animateSwap = false)
        }
    }

    fun commitLiveSwipePrev() {
        val s = _state.value
        val prevIdx = s.prevTrackIndex() ?: return

        reportCurrentFinishedOrSkipped(skipped = true)
        loadAndPlayIndex(prevIdx, playNeedleDrop = true, direction = -1, animateSwap = false)
    }

    fun selectQueueIndex(index: Int) {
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
        val s = _state.value
        val res = computeQueueAfterRemoval(s.queue, s.currentIndex, index) ?: return
        val removedTrack = s.queue[index]
        lastLocalActionTsMs = System.currentTimeMillis()
        excludedWaveIds.add(removedTrack.compositeId)
        val origIdx = originalQueue.indexOfFirst { it.id == removedTrack.id }
        if (origIdx >= 0) {
            originalQueue = originalQueue.toMutableList().apply { removeAt(origIdx) }
        }
        if (res.queue.isEmpty()) {
            reportCurrentFinishedOrSkipped(skipped = true)
            mediaController?.pause()
            mediaController?.stop()
            _positionMs.value = 0L
            _state.update { cur ->
                cur.copy(
                    queue = emptyList(),
                    currentIndex = -1,
                    currentTrack = null,
                    isPlaying = false,
                    isTonearmOnRecord = false,
                    isBuffering = false,
                    positionMs = 0L,
                    durationMs = 0L,
                )
            }
            syncServiceTrackState()
            updateCracklePlayback()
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
            syncServiceTrackState()
            maybePrefetchWave(res.newCurrentIndex)
            syncUpcomingExoPlayerItem()
            val curTrack = s.currentTrack
            if (curTrack != null && !curTrack.id.startsWith("local_")) {
                ynisonClient.publishFullState(
                    crate = s.activeCrate,
                    queue = res.queue,
                    currentIndex = res.newCurrentIndex,
                    positionMs = livePositionMs(),
                    durationMs = s.durationMs.takeIf { it > 0L } ?: curTrack.durationMs,
                    paused = !s.isPlaying,
                    repeatMode = s.repeatMode,
                )
            }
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

    fun moveQueueTrack(fromIndex: Int, toIndex: Int) {
        val s = _state.value
        if (fromIndex !in s.queue.indices || toIndex !in s.queue.indices || fromIndex == toIndex) return
        val (updatedQueue, newCurrentIndex) = computeQueueWithMovedIndex(
            queue = s.queue,
            currentIndex = s.currentIndex,
            fromIndex = fromIndex,
            toIndex = toIndex,
        )
        if (!s.isShuffleEnabled) {
            originalQueue = updatedQueue
        }
        lastLocalActionTsMs = System.currentTimeMillis()
        _state.update { cur ->
            cur.copy(queue = updatedQueue, currentIndex = newCurrentIndex)
        }
        syncServiceTrackState()
        maybePrefetchWave(newCurrentIndex)
        syncUpcomingExoPlayerItem()
        val curTrack = _state.value.currentTrack
        if (curTrack != null && !curTrack.id.startsWith("local_")) {
            ynisonClient.publishFullState(
                crate = s.activeCrate,
                queue = updatedQueue,
                currentIndex = newCurrentIndex,
                positionMs = livePositionMs(),
                durationMs = s.durationMs.takeIf { it > 0L } ?: curTrack.durationMs,
                paused = !s.isPlaying,
                repeatMode = s.repeatMode,
            )
        }
        scope.launch {
            s.activeCrate?.let { c -> cloudQueueId = repository.syncQueue(c, updatedQueue, newCurrentIndex) }
        }
        persistPlaybackSnapshot(pushRemote = true)
    }

    private fun mutateQueueWithTrack(track: Track, insertNext: Boolean) {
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
        syncServiceTrackState()
        maybePrefetchWave(idx)
        syncUpcomingExoPlayerItem()
        persistPlaybackSnapshot(pushRemote = true)
        s.activeCrate?.let { crate ->
            scope.launch {
                cloudQueueId = repository.syncQueue(crate, updatedQueue, idx)
            }
        }
    }

    fun toggleShuffle() {
        val s = _state.value
        if (s.queue.size <= 1) {
            _state.update { it.copy(isShuffleEnabled = !it.isShuffleEnabled) }
            persistPlaybackSnapshot(pushRemote = true)
            return
        }
        val targetShuffle = !s.isShuffleEnabled
        val current = s.currentTrack
        if (targetShuffle) {
            originalQueue = s.queue
            val rest = s.queue.filterIndexed { idx, _ -> idx != s.currentIndex }.shuffled()
            val shuffled = if (current != null) listOf(current) + rest else s.queue.shuffled()
            _state.update {
                it.copy(
                    isShuffleEnabled = true,
                    queue = shuffled,
                    currentIndex = 0,
                )
            }
        } else {
            val byId = s.queue.associateBy { it.id }
            val restored = (if (originalQueue.isNotEmpty()) originalQueue else s.queue).map { t ->
                byId[t.id] ?: t
            }
            val newIdx = current?.let { cur -> restored.indexOfFirst { it.id == cur.id } }
                ?.takeIf { it >= 0 } ?: 0
            _state.update {
                it.copy(
                    isShuffleEnabled = false,
                    queue = restored,
                    currentIndex = newIdx,
                )
            }
        }
        syncServiceTrackState()
        maybePrefetchWave(_state.value.currentIndex)
        syncUpcomingExoPlayerItem()
        val updatedState = _state.value
        persistPlaybackSnapshot(pushRemote = true)
        updatedState.activeCrate?.let { crate ->
            scope.launch {
                cloudQueueId = repository.syncQueue(crate, updatedState.queue, updatedState.currentIndex)
            }
        }
    }

    fun cycleRepeatMode() {
        _state.update { cur ->
            val next = when (cur.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            cur.copy(repeatMode = next)
        }
        syncServiceTrackState()
        syncUpcomingExoPlayerItem()
        persistPlaybackSnapshot(pushRemote = true)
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
                if (updated.isDisliked) {
                    val nextIdx = _state.value.nextTrackIndex()
                    if (nextIdx != null) {
                        loadAndPlayIndex(nextIdx, playNeedleDrop = true)
                    }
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
        app.onServiceSyncTrackState?.invoke(
            t?.isLiked == true,
            t?.isDisliked == true,
            s.hasNextTrack,
            s.queue.isNotEmpty(),
        )
    }

    private fun handleTrackCompleted() {
        reportCurrentFinishedOrSkipped(skipped = false)
        val s = _state.value
        when {
            s.repeatMode == RepeatMode.ONE && s.currentIndex in s.queue.indices -> {
                loadAndPlayIndex(s.currentIndex, playNeedleDrop = false, animateSwap = false)
            }
            else -> {
                val nextIdx = s.nextTrackIndex()
                if (nextIdx != null) {
                    loadAndPlayIndex(nextIdx, playNeedleDrop = false)
                } else if (isWaveCrate(s.activeCrate)) {
                    advanceOrFetchWaveNext(playNeedleDrop = false, animateSwap = true)
                } else {
                    _state.update { it.copy(isPlaying = false, isTonearmOnRecord = false) }
                    updateCracklePlayback()
                }
            }
        }
    }

    private fun reportCurrentFinishedOrSkipped(skipped: Boolean) {
        val s = _state.value
        val track = s.currentTrack ?: return
        val now = SystemClock.elapsedRealtime()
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

    private fun buildMediaItem(track: Track, url: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artists)
                    .setAlbumTitle(track.albumTitle)
                    .setArtworkUri(track.coverUrl(600)?.let(Uri::parse))
                    .build(),
            )
            .build()

    private fun cachePrefetchedSource(trackId: String, source: StreamSource) {
        prefetchedSources.remove(trackId)
        prefetchedSources[trackId] = source
        if (prefetchedSources.size > 4) {
            val eldest = prefetchedSources.keys.firstOrNull()
            if (eldest != null) prefetchedSources.remove(eldest)
        }
    }

    private suspend fun resolvePlayableSourceWithRetry(track: Track): StreamSource {
        prefetchedSources[track.id]?.let { return it }
        return try {
            repository.resolvePlayableSource(track)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            delay(900L)
            repository.resolvePlayableSource(track)
        }
    }

    private fun trimControllerUpcomingItems(controller: MediaController) {
        val curIdx = controller.currentMediaItemIndex
        val count = controller.mediaItemCount
        if (curIdx >= 0 && count > curIdx + 1) {
            controller.removeMediaItems(curIdx + 1, count)
        }
    }

    private fun syncUpcomingExoPlayerItem() {
        val controller = mediaController
        val curTrack = _state.value.currentTrack
        if (controller != null && controller.isConnected && curTrack != null && controller.currentMediaItem?.mediaId == curTrack.id) {
            trimControllerUpcomingItems(controller)
        }
        schedulePrefetchNextTrack()
    }

    private fun schedulePrefetchNextTrack() {
        prefetchNextJob?.cancel()
        val snapshot = _state.value
        val curTrack = snapshot.currentTrack ?: return
        val nextIdx = snapshot.nextTrackIndex()
        if (snapshot.repeatMode == RepeatMode.ONE || nextIdx == null || nextIdx == snapshot.currentIndex) return
        val nextTrack = snapshot.queue.getOrNull(nextIdx) ?: return
        val expectedCurId = curTrack.id

        prefetchNextJob = scope.launch {
            delay(1_500L)
            val source = runPlaybackCatching {
                prefetchedSources[nextTrack.id] ?: repository.resolvePlayableSource(nextTrack).also {
                    cachePrefetchedSource(nextTrack.id, it)
                }
            }.getOrNull() ?: return@launch

            val liveState = _state.value
            if (liveState.currentTrack?.id != expectedCurId ||
                liveState.repeatMode == RepeatMode.ONE ||
                liveState.nextTrackIndex() != nextIdx
            ) {
                return@launch
            }
            val controller = mediaController?.takeIf { it.isConnected } ?: return@launch
            if (controller.currentMediaItem?.mediaId != expectedCurId) return@launch
            trimControllerUpcomingItems(controller)
            controller.addMediaItem(buildMediaItem(nextTrack, source.url))
        }
    }

    private fun handleAutoTransitionToTrack(mediaId: String) {
        val s = _state.value
        val prevTrack = s.currentTrack
        if (prevTrack != null && prevTrack.id == mediaId && s.repeatMode != RepeatMode.ONE) return
        val expectedNext = s.nextTrackIndex()
        val targetIdx = when {
            expectedNext != null && s.queue.getOrNull(expectedNext)?.id == mediaId -> expectedNext
            else -> s.queue.indexOfFirst { it.id == mediaId }
        }
        if (targetIdx !in s.queue.indices) return

        val controller = mediaController
        if (controller != null && controller.isConnected && controller.currentMediaItemIndex > 0) {
            controller.removeMediaItems(0, controller.currentMediaItemIndex)
        }

        reportCurrentFinishedOrSkipped(skipped = false)
        val nextTrack = s.queue[targetIdx]
        val cachedSource = prefetchedSources[nextTrack.id]
        autoRetryCount = 0
        currentPlayId = UUID.randomUUID().toString()
        milestoneScrobbleSent = false
        accumulatedPlayedMs = 0L
        lastPlayingTickMs = SystemClock.elapsedRealtime()
        lastFlushedPlayedMs = 0L

        grainBurstJob?.cancel()
        vinylSound.stopScrubAudio()
        val prevCover = prevTrack?.coverUrl(600)
        _positionMs.value = 0L
        _state.update {
            it.copy(
                currentIndex = targetIdx,
                currentTrack = nextTrack,
                positionMs = 0L,
                durationMs = nextTrack.durationMs,
                isBuffering = false,
                isScrubbing = false,
                isTonearmOnRecord = true,
                isPlaying = controller?.isPlaying ?: true,
                errorMessage = null,
                previousCoverUrl = prevCover,
                recordSwapDirection = 1,
                recordSwapEpoch = it.recordSwapEpoch + 1,
                streamBadge = cachedSource?.let { src -> formatStreamBadge(src.codec, src.bitrate, src.isOffline) } ?: "",
            )
        }
        syncServiceTrackState()
        if (!nextTrack.id.startsWith("local_")) {
            fetchLyricsForTrack(nextTrack.id)
        } else {
            _state.update { it.copy(isLyricsLoading = false, lyricsResult = LyricsResult.Unavailable) }
        }
        extractCoverAccent(nextTrack.coverUrl(300))
        maybePrefetchWave(targetIdx)
        persistPlaybackSnapshot(pushRemote = true)
        cloudQueueId?.let { qid -> scope.launch { repository.updateQueuePosition(qid, targetIdx) } }
        if (!nextTrack.id.startsWith("local_")) {
            val curState = _state.value
            ynisonClient.publishFullState(
                crate = curState.activeCrate,
                queue = curState.queue,
                currentIndex = targetIdx,
                positionMs = 0L,
                durationMs = curState.durationMs.takeIf { it > 0L } ?: nextTrack.durationMs,
                paused = false,
                repeatMode = curState.repeatMode,
            )
        }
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
    ) {
        val s = _state.value
        val track = s.queue.getOrNull(index) ?: return
        lastLocalActionTsMs = System.currentTimeMillis()
        val prevCover = s.currentTrack?.coverUrl(600)
        if (!keepRetryCount) {
            autoRetryCount = 0
        }
        retryPlaybackJob?.cancel()
        prefetchNextJob?.cancel()
        currentPlayId = UUID.randomUUID().toString()
        milestoneScrobbleSent = false
        accumulatedPlayedMs = 0L
        lastPlayingTickMs = 0L
        lastFlushedPlayedMs = 0L

        grainBurstJob?.cancel()
        vinylSound.stopScrubAudio()
        scrubAudioBuffer.reset(track.id)
        app.onServiceTimelineReset?.invoke(0L)
        loadJob?.cancel()
        loadJob = scope.launch {
            cloudQueueId?.let { qid ->
                launch { repository.updateQueuePosition(qid, index) }
            }
            _positionMs.value = initialPositionMs.coerceAtLeast(0L)
            _state.update {
                it.copy(
                    currentIndex = index,
                    currentTrack = track,
                    positionMs = initialPositionMs.coerceAtLeast(0L),
                    durationMs = track.durationMs,
                    isBuffering = true,
                    isScrubbing = false,
                    isTonearmOnRecord = true,
                    errorMessage = null,
                    previousCoverUrl = prevCover,
                    recordSwapDirection = direction,
                    recordSwapEpoch = if (animateSwap) it.recordSwapEpoch + 1 else it.recordSwapEpoch,
                )
            }
            syncServiceTrackState()

            if (playNeedleDrop && prefs.settings.value.needleSoundEnabled) {
                vinylSound.playNeedleDrop()
            }

            if (!track.id.startsWith("local_")) {
                fetchLyricsForTrack(track.id)
            } else {
                _state.update { it.copy(isLyricsLoading = false, lyricsResult = LyricsResult.Unavailable) }
            }
            extractCoverAccent(track.coverUrl(300))
            maybePrefetchWave(index)
            persistPlaybackSnapshot(pushRemote = true)

            val sourceResult = runPlaybackCatching { resolvePlayableSourceWithRetry(track) }
            sourceResult.onSuccess { source ->
                val controller = awaitController()
                val mediaItem = buildMediaItem(track, source.url)

                controller.playbackParameters = PlaybackParameters.DEFAULT
                controller.setMediaItem(mediaItem)
                if (initialPositionMs > 0L) {
                    controller.seekTo(initialPositionMs)
                }
                controller.prepare()
                controller.play()

                val badge = formatStreamBadge(source.codec, source.bitrate, source.isOffline)
                _state.update { it.copy(streamBadge = badge) }
                syncServiceTrackState()
                schedulePrefetchNextTrack()

                if (!track.id.startsWith("local_")) {
                    val curState = _state.value
                    ynisonClient.publishFullState(
                        crate = curState.activeCrate,
                        queue = curState.queue,
                        currentIndex = curState.currentIndex,
                        positionMs = initialPositionMs,
                        durationMs = curState.durationMs.takeIf { it > 0L } ?: track.durationMs,
                        paused = false,
                        repeatMode = curState.repeatMode,
                    )
                }

                val sid = _state.value.waveSessionId
                if (sid != null) {
                    repository.sendWaveFeedback(
                        sessionId = sid,
                        type = "trackStarted",
                        trackCompositeId = track.compositeId,
                        batchId = _state.value.waveBatchId,
                    )
                }
            }.onFailure { err ->
                val failMsg = if (currentStrings().isRussian) "Не удалось загрузить аудиопоток" else "Failed to load audio stream"
                _state.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = false,
                        isTonearmOnRecord = false,
                        errorMessage = err.localizedMessage ?: failMsg,
                    )
                }
            }
        }
    }

    private fun advanceOrFetchWaveNext(playNeedleDrop: Boolean, animateSwap: Boolean) {
        if (waveAdvanceJob?.isActive == true) return
        waveAdvanceJob = scope.launch {
            _state.update { it.copy(isBuffering = true, errorMessage = null) }
            prefetchJob?.join()
            if (_state.value.nextTrackIndex() == null) {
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

    private suspend fun fetchAndAppendWaveTracks(): Int {
        val snapshot = _state.value
        val crate = snapshot.activeCrate
        if (!isWaveCrate(crate)) return 0
        val seeds = crate?.seeds?.takeIf { it.isNotEmpty() } ?: snapshot.waveTuning.toSeeds("user:onyourwave")
        val playedIds = buildWavePlayedIds(snapshot.queue, excludedWaveIds, maxCount = 30)

        val initialBatch = snapshot.waveSessionId?.let { sid ->
            runPlaybackCatching { repository.nextWaveTracks(sid, playedIds) }.getOrNull()
        }
        val initialFresh = initialBatch?.let {
            filterFreshWaveTracks(it.tracks, _state.value.queue, excludedWaveIds)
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
                val candidateFresh = filterFreshWaveTracks(candidate.tracks, _state.value.queue, excludedWaveIds)
                    .ifEmpty {
                        candidate.tracks.filterNot { excludedWaveIds.contains(it.compositeId) }.distinctBy { it.id }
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

        val liveState = _state.value
        val fresh = filterFreshWaveTracks(finalBatch.tracks, liveState.queue, excludedWaveIds)
            .ifEmpty {
                finalBatch.tracks.filterNot { excludedWaveIds.contains(it.compositeId) }.distinctBy { it.id }
            }
        if (fresh.isEmpty()) {
            _state.update {
                it.copy(
                    waveSessionId = finalBatch.sessionId,
                    waveBatchId = finalBatch.batchId ?: it.waveBatchId,
                )
            }
            return 0
        }

        val existingOrigIds = originalQueue.mapTo(HashSet()) { it.id }
        originalQueue = originalQueue + fresh.filter { existingOrigIds.add(it.id) }
        _state.update { cur ->
            val merged = cur.queue + fresh
            cur.copy(
                queue = merged,
                activeCrate = cur.activeCrate?.copy(trackCount = merged.size),
                waveSessionId = finalBatch.sessionId,
                waveBatchId = finalBatch.batchId ?: cur.waveBatchId,
            )
        }
        syncServiceTrackState()
        syncUpcomingExoPlayerItem()
        return fresh.size
    }

    private fun maybePrefetchWave(currentIndex: Int) {
        val s = _state.value
        if (!isWaveCrate(s.activeCrate)) return
        if (s.queue.size - currentIndex > 5) return
        if (prefetchJob?.isActive == true) return

        prefetchJob = scope.launch {
            runPlaybackCatching { fetchAndAppendWaveTracks() }
        }
    }

    private fun fetchLyricsForTrack(trackId: String) {
        lyricsJob?.cancel()
        lyricsJob = scope.launch {
            _state.update { it.copy(isLyricsLoading = true, lyricsResult = LyricsResult.Unavailable) }
            val result = runCatching { repository.fetchLyrics(trackId) }.getOrDefault(LyricsResult.Unavailable)
            _state.update { it.copy(isLyricsLoading = false, lyricsResult = result) }
        }
    }

    private fun extractCoverAccent(coverUrl: String?) {
        paletteJob?.cancel()
        if (coverUrl == null) {
            _state.update { it.copy(coverPrimaryArgb = null, coverSecondaryArgb = null) }
            return
        }
        paletteJob = scope.launch {
            val colors = withContext(Dispatchers.IO) {
                runCatching {
                    val req = ImageRequest.Builder(context)
                        .data(coverUrl)
                        .allowHardware(false)
                        .build()
                    val result = Coil.imageLoader(context).execute(req) as? SuccessResult ?: return@runCatching null
                    val bitmap: Bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                    val palette = Palette.from(bitmap).generate()
                    val rawPrimary = (
                        palette.vibrantSwatch?.rgb
                            ?: palette.lightVibrantSwatch?.rgb
                            ?: palette.darkVibrantSwatch?.rgb
                            ?: palette.dominantSwatch?.rgb
                        )?.takeIf { it != 0 }
                    val primary = rawPrimary?.let {
                        boostCoverColorRgb(
                            argb = it,
                            saturationBoost = 1.38f,
                            minSaturation = 0.60f,
                            lightnessMin = 0.38f,
                            lightnessMax = 0.60f,
                        )
                    }
                    val rawSecondary = (
                        palette.darkVibrantSwatch?.rgb
                            ?: palette.vibrantSwatch?.rgb
                            ?: palette.lightVibrantSwatch?.rgb
                            ?: palette.mutedSwatch?.rgb
                            ?: rawPrimary
                        )?.takeIf { it != 0 }
                    val secondary = rawSecondary?.let {
                        boostCoverColorRgb(
                            argb = it,
                            saturationBoost = 1.32f,
                            minSaturation = 0.50f,
                            lightnessMin = 0.28f,
                            lightnessMax = 0.48f,
                        )
                    }
                    primary to secondary
                }.getOrNull()
            }
            _state.update {
                it.copy(
                    coverPrimaryArgb = colors?.first,
                    coverSecondaryArgb = colors?.second,
                )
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
}

/**
 * Pure RGB->HSL->RGB saturation/lightness booster for album cover backdrops.
 * Keeps achromatic (near-grayscale) covers neutral instead of inventing random hues.
 */
internal fun boostCoverColorRgb(
    argb: Int,
    saturationBoost: Float = 1.35f,
    minSaturation: Float = 0.55f,
    lightnessMin: Float = 0.35f,
    lightnessMax: Float = 0.60f,
): Int {
    val alpha = (argb ushr 24) and 0xFF
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f

    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val l = (max + min) * 0.5f

    if (delta < 0.001f) {
        val clampedL = l.coerceIn(lightnessMin, lightnessMax)
        val gray = (clampedL * 255f).toInt().coerceIn(0, 255)
        return (alpha shl 24) or (gray shl 16) or (gray shl 8) or gray
    }

    val sat = if (l > 0.5f) delta / (2f - max - min) else delta / (max + min)
    val hue = when (max) {
        r -> ((g - b) / delta + (if (g < b) 6f else 0f)) / 6f
        g -> ((b - r) / delta + 2f) / 6f
        else -> ((r - g) / delta + 4f) / 6f
    }

    val newSat = if (sat < 0.06f) {
        sat
    } else {
        maxOf(sat * saturationBoost, minSaturation).coerceIn(0f, 1f)
    }
    val newL = l.coerceIn(lightnessMin, lightnessMax)

    fun hueToRgb(p: Float, q: Float, tRaw: Float): Float {
        var t = tRaw
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 0.5f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }

    val q = if (newL < 0.5f) newL * (1f + newSat) else newL + newSat - newL * newSat
    val p = 2f * newL - q
    val nr = (hueToRgb(p, q, hue + 1f / 3f) * 255f).toInt().coerceIn(0, 255)
    val ng = (hueToRgb(p, q, hue) * 255f).toInt().coerceIn(0, 255)
    val nb = (hueToRgb(p, q, hue - 1f / 3f) * 255f).toInt().coerceIn(0, 255)
    return (alpha shl 24) or (nr shl 16) or (ng shl 8) or nb
}
