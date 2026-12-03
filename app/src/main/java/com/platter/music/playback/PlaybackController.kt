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
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.platter.music.PlatterApp
import com.platter.music.data.api.YnisonRemoteState
import com.platter.music.data.api.YnisonSyncClient
import com.platter.music.data.local.AppPreferences
import com.platter.music.data.repository.MusicRepository
import com.platter.music.domain.ListeningStatsCalculator
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveTuning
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

    val hasNextTrack: Boolean
        get() = queue.isNotEmpty() && (currentIndex + 1 < queue.size || (repeatMode == RepeatMode.ALL && queue.size > 1))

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
    private val imageLoader = ImageLoader(context)

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMsFlow: StateFlow<Long> = _positionMs.asStateFlow()

    private fun livePositionMs(): Long = mediaController?.currentPosition?.coerceAtLeast(0L) ?: _positionMs.value

    private var mediaController: MediaController? = null
    private val controllerReady = CompletableDeferred<MediaController>()
    private var loadJob: Job? = null
    private var lyricsJob: Job? = null
    private var paletteJob: Job? = null
    private var prefetchJob: Job? = null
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
                val dur = mediaController?.duration ?: 0L
                if (dur > 0L) {
                    _state.update { it.copy(durationMs = dur) }
                }
            } else if (playbackState == Player.STATE_ENDED) {
                handleTrackCompleted()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Ошибка воспроизведения: ${error.localizedMessage ?: error.errorCodeName}",
                )
            }
            updateCracklePlayback()
        }
    }

    init {
        connectService()
        startPositionTicker()
        observeSettingsForCrackle()
        observeAuthoritativeLikes()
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
        val token = SessionToken(context, ComponentName(context, PlatterPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    if (!controllerReady.isCompleted) {
                        controllerReady.complete(controller)
                    }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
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
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it > 0L } ?: track.durationMs
                    if (pos != _positionMs.value) {
                        _positionMs.value = pos
                    }
                    if (dur != s.durationMs) {
                        _state.update { it.copy(durationMs = dur) }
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
                            val fromCache = s.streamBadge.startsWith("Офлайн")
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
        if (_state.value.currentTrack == null) {
            scope.launch {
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
                title = targetTrack.albumTitle?.takeIf { it.isNotBlank() } ?: "Яндекс Музыка",
                subtitle = "Синхронизировано",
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
        title: String = "Моя волна",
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
        loadJob = scope.launch {
            _state.update { it.copy(isBuffering = true, errorMessage = null, waveTuning = tuning) }
            runPlaybackCatching {
                val batch = repository.startWave(combinedSeeds)
                val waveCrate = Crate(
                    id = if (baseSeed == "user:onyourwave") MusicRepository.MY_WAVE_CRATE_ID else "wave_$baseSeed",
                    type = if (baseSeed == "user:onyourwave") CrateType.MY_WAVE else CrateType.CUSTOM_WAVE,
                    title = title,
                    subtitle = "Персональные рекомендации",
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
                    _state.update { it.copy(isBuffering = false, errorMessage = "Не удалось подобрать треки для волны") }
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isBuffering = false,
                        errorMessage = err.localizedMessage ?: "Ошибка запуска Моей волны",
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
            val controller = controllerReady.await()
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
                        fromCache = s.streamBadge.startsWith("Офлайн"),
                        crate = s.activeCrate,
                        playId = pid,
                    )
                }
            }
            controller.pause()
            _positionMs.value = livePos
            _state.update { it.copy(positionMs = livePos, isTonearmOnRecord = false, isPlaying = false) }
            updateCracklePlayback()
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
        if (nextIdx == null || nextIdx !in s.queue.indices) return

        reportCurrentFinishedOrSkipped(skipped = true)
        loadAndPlayIndex(nextIdx, playNeedleDrop = true, direction = 1, animateSwap = true)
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
        val nextIdx = s.nextTrackIndex() ?: return

        reportCurrentFinishedOrSkipped(skipped = true)
        loadAndPlayIndex(nextIdx, playNeedleDrop = true, direction = 1, animateSwap = false)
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
        }
    }

    fun toggleShuffle() {
        val s = _state.value
        if (s.queue.size <= 1) {
            _state.update { it.copy(isShuffleEnabled = !it.isShuffleEnabled) }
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
        val updatedState = _state.value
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
                    fromCache = s.streamBadge.startsWith("Офлайн"),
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

    private fun loadAndPlayIndex(
        index: Int,
        playNeedleDrop: Boolean,
        direction: Int = 1,
        animateSwap: Boolean = true,
        initialPositionMs: Long = 0L,
    ) {
        val s = _state.value
        val track = s.queue.getOrNull(index) ?: return
        lastLocalActionTsMs = System.currentTimeMillis()
        val prevCover = s.currentTrack?.coverUrl(600)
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

            val sourceResult = runPlaybackCatching { repository.resolvePlayableSource(track) }
            sourceResult.onSuccess { source ->
                val controller = controllerReady.await()
                val mediaItem = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(source.url)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.title)
                            .setArtist(track.artists)
                            .setAlbumTitle(track.albumTitle)
                            .setArtworkUri(track.coverUrl(600)?.let(Uri::parse))
                            .build(),
                    )
                    .build()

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
                _state.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = false,
                        isTonearmOnRecord = false,
                        errorMessage = err.localizedMessage ?: "Не удалось загрузить аудиопоток",
                    )
                }
            }
        }
    }

    private fun maybePrefetchWave(currentIndex: Int) {
        val s = _state.value
        val sid = s.waveSessionId ?: return
        if (s.queue.size - currentIndex > 3) return
        if (prefetchJob?.isActive == true) return

        prefetchJob = scope.launch {
            runPlaybackCatching {
                val playedIds = (_state.value.queue.map { it.compositeId } + excludedWaveIds).distinct()
                val batch = repository.nextWaveTracks(sid, playedIds)
                if (!batch.unknownSession && batch.tracks.isNotEmpty()) {
                    _state.update { cur ->
                        val existingIds = cur.queue.mapTo(HashSet()) { it.id }
                        val fresh = batch.tracks.filter {
                            !excludedWaveIds.contains(it.compositeId) && existingIds.add(it.id)
                        }
                        cur.copy(
                            queue = cur.queue + fresh,
                            waveBatchId = batch.batchId ?: cur.waveBatchId,
                        )
                    }
                }
            }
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
                    val result = imageLoader.execute(req) as? SuccessResult ?: return@runCatching null
                    val bitmap: Bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@runCatching null
                    val palette = Palette.from(bitmap).generate()
                    val primary = palette.getVibrantColor(
                        palette.getLightVibrantColor(
                            palette.getDominantColor(0),
                        ),
                    ).takeIf { it != 0 }
                    val secondary = palette.getDarkVibrantColor(
                        palette.getMutedColor(
                            palette.getDarkMutedColor(primary ?: 0),
                        ),
                    ).takeIf { it != 0 }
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
        if (codec.equals("local", ignoreCase = true)) return "Локальный"
        val prefix = if (isOffline) "Офлайн · " else ""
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
