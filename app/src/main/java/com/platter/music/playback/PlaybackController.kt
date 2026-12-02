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
import com.platter.music.data.local.AppPreferences
import com.platter.music.data.repository.MusicRepository
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveTuning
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
) {
    val displayedPositionMs: Long
        get() = if (isScrubbing) scrubPositionMs else positionMs

    val progress: Float
        get() = if (durationMs > 0L) {
            (displayedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val nextCoverUrl: String?
        get() = queue.getOrNull(currentIndex + 1)?.coverUrl(600)

    val prevQueueCoverUrl: String?
        get() = queue.getOrNull(currentIndex - 1)?.coverUrl(600)
}

class PlaybackController(
    private val app: PlatterApp,
    private val repository: MusicRepository,
    private val prefs: AppPreferences,
    private val vinylSound: VinylSoundEngine,
    private val scrubAudioBuffer: ScrubAudioBuffer,
) {
    private val context = app
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val imageLoader = ImageLoader(context)

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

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

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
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
                if (controller != null && !s.isScrubbing && s.currentTrack != null) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it > 0L } ?: s.currentTrack.durationMs
                    if (pos != s.positionMs || dur != s.durationMs) {
                        _state.update { it.copy(positionMs = pos, durationMs = dur) }
                    }
                }
                delay(100L)
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun playCrate(crate: Crate, tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        _state.update {
            it.copy(
                activeCrate = crate,
                queue = tracks,
                currentIndex = safeIdx,
                waveSessionId = null,
                waveBatchId = null,
                errorMessage = null,
            )
        }
        loadAndPlayIndex(safeIdx, playNeedleDrop = true)
        scope.launch { repository.syncQueue(crate, tracks, safeIdx) }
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
        val baseSeed = seeds.firstOrNull() ?: "user:onyourwave"
        val combinedSeeds = if (baseSeed == "user:onyourwave") {
            tuning.toSeeds(baseSeed)
        } else {
            seeds
        }
        loadJob?.cancel()
        loadJob = scope.launch {
            _state.update { it.copy(isBuffering = true, errorMessage = null, waveTuning = tuning) }
            runCatching {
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
                _state.update {
                    it.copy(
                        activeCrate = waveCrate,
                        queue = batch.tracks,
                        currentIndex = 0,
                        waveSessionId = batch.sessionId,
                        waveBatchId = batch.batchId,
                    )
                }
                repository.sendWaveFeedback(batch.sessionId, "radioStarted", batchId = batch.batchId)
                if (batch.tracks.isNotEmpty()) {
                    loadAndPlayIndex(0, playNeedleDrop = true)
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
            val s = _state.value
            val track = s.currentTrack ?: return@launch
            val controller = controllerReady.await()
            val shouldClick = !s.isTonearmOnRecord || !s.isPlaying
            if (shouldClick && prefs.settings.value.needleSoundEnabled) {
                vinylSound.playNeedleDrop()
            }
            if (progress != null) {
                val dur = controller.duration.takeIf { it > 0L } ?: s.durationMs.takeIf { it > 0L } ?: track.durationMs
                val targetMs = (dur * progress.coerceIn(0f, 1f)).toLong()
                controller.seekTo(targetMs)
                _state.update { it.copy(positionMs = targetMs) }
            }
            _state.update { it.copy(isTonearmOnRecord = true) }
            controller.play()
        }
    }

    /**
     * Lifts the tonearm onto the rest post and pauses playback.
     */
    fun liftTonearm() {
        scope.launch {
            val s = _state.value
            val controller = mediaController ?: return@launch
            if ((s.isTonearmOnRecord || s.isPlaying) && prefs.settings.value.needleSoundEnabled) {
                vinylSound.playNeedleLift()
            }
            controller.pause()
            _state.update { it.copy(isTonearmOnRecord = false, isPlaying = false) }
            updateCracklePlayback()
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
        val s = _state.value
        val dur = s.durationMs.takeIf { it > 0L } ?: s.currentTrack?.durationMs ?: return
        val clamped = positionMs.coerceIn(0L, dur)
        app.onServiceTimelineReset?.invoke(clamped)
        mediaController?.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun beginPlatterScrub() {
        val controller = mediaController ?: return
        val s = _state.value
        if (s.currentTrack == null) return
        grainBurstJob?.cancel()
        wasPlayingBeforeScrub = controller.isPlaying
        volumeBeforeScrub = controller.volume
        lastOutOfBufferSeekAtMs = 0L
        lastScrubVelocityDegPerSec = 0f
        if (wasPlayingBeforeScrub) {
            controller.volume = 0f
            controller.pause()
        }
        _state.update {
            it.copy(
                isScrubbing = true,
                scrubPositionMs = s.positionMs,
            )
        }
        if (prefs.settings.value.needleSoundEnabled) {
            vinylSound.startScrubAudio(scrubAudioBuffer, s.positionMs)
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
    }

    fun skipNext() {
        val s = _state.value
        val nextIdx = s.currentIndex + 1
        if (nextIdx >= s.queue.size) return

        reportCurrentFinishedOrSkipped(skipped = true)
        loadAndPlayIndex(nextIdx, playNeedleDrop = true, direction = 1, animateSwap = true)
    }

    fun skipPrevious() {
        val s = _state.value
        if (s.positionMs > 4_000L || s.currentIndex <= 0) {
            seekToMs(0L)
            return
        }
        reportCurrentFinishedOrSkipped(skipped = true)
        loadAndPlayIndex(s.currentIndex - 1, playNeedleDrop = true, direction = -1, animateSwap = true)
    }

    fun commitLiveSwipeNext() {
        val s = _state.value
        val nextIdx = s.currentIndex + 1
        if (nextIdx >= s.queue.size) return

        reportCurrentFinishedOrSkipped(skipped = true)
        loadAndPlayIndex(nextIdx, playNeedleDrop = true, direction = 1, animateSwap = false)
    }

    fun commitLiveSwipePrev() {
        val s = _state.value
        val prevIdx = s.currentIndex - 1
        if (prevIdx < 0) return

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
        val dir = if (index < s.currentIndex) -1 else 1
        loadAndPlayIndex(index, playNeedleDrop = true, direction = dir)
    }

    fun toggleLikeCurrent() {
        val track = _state.value.currentTrack ?: return
        toggleLikeTrack(track)
    }

    fun toggleLikeTrack(track: Track) {
        scope.launch {
            runCatching {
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
            runCatching {
                val updated = repository.toggleDislike(track)
                replaceTrackInQueue(updated)
                val sid = _state.value.waveSessionId
                if (sid != null) {
                    repository.sendWaveFeedback(
                        sessionId = sid,
                        type = if (updated.isDisliked) "dislike" else "undislike",
                        trackCompositeId = updated.compositeId,
                        totalPlayedSeconds = _state.value.positionMs / 1000.0,
                        batchId = _state.value.waveBatchId,
                    )
                }
                if (updated.isDisliked && _state.value.currentIndex + 1 < _state.value.queue.size) {
                    loadAndPlayIndex(_state.value.currentIndex + 1, playNeedleDrop = true)
                }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.localizedMessage) }
            }
        }
    }

    private fun replaceTrackInQueue(updated: Track) {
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
            s.currentIndex + 1 < s.queue.size,
            s.queue.isNotEmpty(),
        )
    }

    private fun handleTrackCompleted() {
        reportCurrentFinishedOrSkipped(skipped = false)
        val s = _state.value
        val nextIdx = s.currentIndex + 1
        if (nextIdx < s.queue.size) {
            loadAndPlayIndex(nextIdx, playNeedleDrop = false)
        } else {
            _state.update { it.copy(isPlaying = false, isTonearmOnRecord = false) }
            updateCracklePlayback()
        }
    }

    private fun reportCurrentFinishedOrSkipped(skipped: Boolean) {
        val s = _state.value
        val track = s.currentTrack ?: return
        val playedSec = s.positionMs / 1000.0
        val sid = s.waveSessionId
        val batchId = s.waveBatchId
        scope.launch {
            repository.reportPlayAudio(
                track = track,
                totalPlayedSeconds = playedSec,
                endPositionSeconds = playedSec,
                fromCache = s.streamBadge.startsWith("Офлайн"),
                crate = s.activeCrate,
            )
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
    ) {
        val s = _state.value
        val track = s.queue.getOrNull(index) ?: return
        val prevCover = s.currentTrack?.coverUrl(600)
        grainBurstJob?.cancel()
        vinylSound.stopScrubAudio()
        scrubAudioBuffer.reset(track.id)
        app.onServiceTimelineReset?.invoke(0L)
        loadJob?.cancel()
        loadJob = scope.launch {
            _state.update {
                it.copy(
                    currentIndex = index,
                    currentTrack = track,
                    positionMs = 0L,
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

            fetchLyricsForTrack(track.id)
            extractCoverAccent(track.coverUrl(300))
            maybePrefetchWave(index)

            val sourceResult = runCatching { repository.resolvePlayableSource(track) }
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
                controller.prepare()
                controller.play()

                val badge = formatStreamBadge(source.codec, source.bitrate, source.isOffline)
                _state.update { it.copy(streamBadge = badge) }
                syncServiceTrackState()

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
            runCatching {
                val playedIds = _state.value.queue.map { it.compositeId }
                val batch = repository.nextWaveTracks(sid, playedIds)
                if (!batch.unknownSession && batch.tracks.isNotEmpty()) {
                    _state.update { cur ->
                        val existingIds = cur.queue.mapTo(HashSet()) { it.id }
                        val fresh = batch.tracks.filter { existingIds.add(it.id) }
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
