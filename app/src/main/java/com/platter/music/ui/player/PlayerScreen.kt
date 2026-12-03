package com.platter.music.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveTuning
import com.platter.music.playback.PlayerState
import com.platter.music.ui.components.CrossedHeartIcon
import com.platter.music.ui.components.DownloadedTrayIconVector
import com.platter.music.ui.components.FireStyle
import com.platter.music.ui.components.FloatingHeartsOverlay
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.theme.formatDurationMs
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.flow.StateFlow

internal enum class VerticalSwipeAction {
    IGNORE_HORIZONTAL,
    WAIT_FOR_SLOP,
    TRACK_DOWN,
    TRIGGER_OPEN,
}

internal fun evaluateDownwardQueueSwipe(
    dx: Float,
    dy: Float,
    touchSlopPx: Float,
    triggerDistancePx: Float,
): VerticalSwipeAction {
    if (hypot(dx, dy) <= touchSlopPx) return VerticalSwipeAction.WAIT_FOR_SLOP
    if (dy <= 0f || abs(dy) <= abs(dx) * 1.15f) return VerticalSwipeAction.IGNORE_HORIZONTAL
    return if (dy >= triggerDistancePx) VerticalSwipeAction.TRIGGER_OPEN else VerticalSwipeAction.TRACK_DOWN
}

internal fun shouldCommitLockedDownwardSwipe(
    dy: Float,
    vyPxPerSec: Float,
    triggerDistancePx: Float,
    minFlingDistancePx: Float,
): Boolean = dy >= triggerDistancePx || (vyPxPerSec >= 650f && dy >= minFlingDistancePx)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    playerState: PlayerState,
    positionMsFlow: StateFlow<Long>,
    hapticsEnabled: Boolean,
    userPlaylists: List<Crate>,
    likedTrackIds: Set<String>,
    likedAlbumIds: Set<String>,
    personalTopTrackIds: Set<String> = emptySet(),
    playScores: Map<String, Int> = emptyMap(),
    playStatsPeriod: PlayStatsPeriod = PlayStatsPeriod.MONTH,
    listeningStats: ListeningStatsSnapshot = ListeningStatsSnapshot.EMPTY,
    offlineTrackIds: Set<String>,
    downloadProgress: Map<String, Float>,
    lastAnimatedSwapEpoch: Int,
    onSwapEpochAnimated: (Int) -> Unit,
    onCyclePlayStatsPeriod: () -> Unit = {},
    onOpenTrackStats: (Track) -> Unit = {},
    onOpenRecap: () -> Unit = {},
    onOpenWaveTuner: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    audioEnergyProvider: () -> Float = { 0f },
    beatPulseProvider: () -> Float = { 0f },
    onTogglePlayPause: () -> Unit,
    onBeginScrub: () -> Unit,
    onScrubPosition: (Long) -> Unit,
    onEndScrub: (Long) -> Unit,
    onScrubVelocity: (Float) -> Unit,
    onCommitLiveSwipeNext: () -> Unit,
    onCommitLiveSwipePrev: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleLikeTrack: (Track) -> Unit,
    onToggleLikeAlbum: (Crate) -> Unit,
    onToggleDislike: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onOpenQueue: () -> Unit = {},
    onStartWave: (List<String>, String, WaveTuning) -> Unit,
    onAddToPlaylist: (Crate, Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onDownloadCrate: (List<Track>) -> Unit,
    onStartWaveFromCrate: (Crate) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onOpenAlbum: (Track) -> Unit,
    onLongPressTrack: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    var showLyrics by remember { mutableStateOf(false) }
    var showTrackActions by remember { mutableStateOf(false) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var showArtistPickerFor by remember { mutableStateOf<List<ArtistRef>?>(null) }

    val blurDp by animateDpAsState(targetValue = if (showLyrics) 10.dp else 0.dp, label = "deckBlur")
    val track = playerState.currentTrack
    val activeCrate = playerState.activeCrate
    val isTrackLiked = track != null && likedTrackIds.contains(track.id)
    val currentFireStyle = when {
        track != null && personalTopTrackIds.contains(track.id) -> FireStyle.PERSONAL_BLUE
        track?.isPopular == true -> FireStyle.POPULAR_RED
        else -> null
    }

    val sourceHeader = when {
        activeCrate?.type == CrateType.MY_WAVE || activeCrate?.type == CrateType.CUSTOM_WAVE -> activeCrate.title
        !track?.albumTitle.isNullOrBlank() -> track!!.albumTitle!!
        activeCrate != null -> activeCrate.title
        else -> "Плеер"
    }

    val upcoming = remember(playerState.queue, playerState.currentIndex, playerState.repeatMode) {
        playerState.upcomingTracks(4)
    }

    val openTrackArtist: (List<ArtistRef>) -> Unit = { refs ->
        if (refs.size == 1) {
            onOpenArtist(refs[0].id, refs[0].name)
        } else if (refs.size > 1) {
            showArtistPickerFor = refs
        }
    }

    val expandQueueOrWave: () -> Unit = {
        if (activeCrate != null) {
            onOpenQueue()
        } else {
            onStartWave(listOf("user:onyourwave"), "Моя волна", playerState.waveTuning)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(showLyrics, activeCrate, playerState.waveTuning, hapticsEnabled) {
                if (showLyrics) return@pointerInput
                val triggerPx = 52.dp.toPx()
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    var lockedDown = false
                    var lastY = down.position.y
                    var lastTimeMs = down.uptimeMillis
                    var vy = 0f
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (
                                lockedDown &&
                                shouldCommitLockedDownwardSwipe(
                                    dy = change.position.y - down.position.y,
                                    vyPxPerSec = vy,
                                    triggerDistancePx = triggerPx,
                                    minFlingDistancePx = slop * 1.8f,
                                )
                            ) {
                                if (hapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                expandQueueOrWave()
                            }
                            break
                        }
                        if (!lockedDown && change.isConsumed) break
                        val dtSec = ((change.uptimeMillis - lastTimeMs).coerceAtLeast(1L)) / 1000f
                        vy = vy * 0.4f + ((change.position.y - lastY) / dtSec) * 0.6f
                        lastY = change.position.y
                        lastTimeMs = change.uptimeMillis

                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (!lockedDown) {
                            when (evaluateDownwardQueueSwipe(dx, dy, slop, triggerPx)) {
                                VerticalSwipeAction.IGNORE_HORIZONTAL -> break
                                VerticalSwipeAction.WAIT_FOR_SLOP -> Unit
                                VerticalSwipeAction.TRACK_DOWN -> {
                                    lockedDown = true
                                    change.consume()
                                }
                                VerticalSwipeAction.TRIGGER_OPEN -> {
                                    change.consume()
                                    if (hapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    expandQueueOrWave()
                                    break
                                }
                            }
                        } else {
                            change.consume()
                            if (dy >= triggerPx) {
                                if (hapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                expandQueueOrWave()
                                break
                            }
                        }
                    }
                }
            },
    ) {
        val isLandscape = maxWidth > maxHeight && maxWidth >= 520.dp
        val compactLandscape = isLandscape && maxHeight < 430.dp

        if (isTrackLiked) {
            FloatingHeartsOverlay(
                modifier = Modifier.fillMaxSize(),
                heartCount = if (isLandscape) 10 else 8,
                intensity = 0.72f,
                beatProvider = beatPulseProvider,
            )
        }

        if (isLandscape) {
            val leftWeight = if (maxWidth >= 820.dp) 0.48f else 0.46f
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = if (compactLandscape) 10.dp else 20.dp,
                        vertical = if (compactLandscape) 4.dp else 12.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(if (compactLandscape) 14.dp else 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerDeckStage(
                    track = track,
                    playerState = playerState,
                    positionMsFlow = positionMsFlow,
                    currentFireStyle = currentFireStyle,
                    playStatsPeriod = playStatsPeriod,
                    listeningStats = listeningStats,
                    audioEnergyProvider = audioEnergyProvider,
                    beatPulseProvider = beatPulseProvider,
                    lastAnimatedSwapEpoch = lastAnimatedSwapEpoch,
                    onSwapEpochAnimated = onSwapEpochAnimated,
                    hapticsEnabled = hapticsEnabled,
                    blurDp = blurDp,
                    showLyrics = showLyrics,
                    onTogglePlayPause = onTogglePlayPause,
                    onBeginScrub = onBeginScrub,
                    onScrubPosition = onScrubPosition,
                    onEndScrub = onEndScrub,
                    onScrubVelocity = onScrubVelocity,
                    onCommitLiveSwipeNext = onCommitLiveSwipeNext,
                    onCommitLiveSwipePrev = onCommitLiveSwipePrev,
                    onSeekToMs = onSeekToMs,
                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                    onOpenTrackStats = onOpenTrackStats,
                    modifier = Modifier
                        .weight(leftWeight)
                        .fillMaxHeight(),
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f - leftWeight)
                        .fillMaxHeight(),
                ) {
                    val needsScroll = maxHeight < 285.dp
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (needsScroll) {
                                    Modifier.verticalScroll(rememberScrollState())
                                } else {
                                    Modifier.fillMaxHeight()
                                },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = if (needsScroll) Arrangement.spacedBy(6.dp) else Arrangement.SpaceBetween,
                    ) {
                        TopQueueBar(
                            crate = activeCrate,
                            sourceHeader = sourceHeader,
                            currentIndex = playerState.currentIndex,
                            totalCount = playerState.queue.size,
                            upcoming = upcoming,
                            personalTopTrackIds = personalTopTrackIds,
                            playStatsPeriod = playStatsPeriod,
                            listeningStats = listeningStats,
                            audioEnergyProvider = audioEnergyProvider,
                            onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                            onOpenTrackStats = onOpenTrackStats,
                            onOpenWaveTuner = onOpenWaveTuner,
                            onOpenSearch = onOpenSearch,
                            onSelectUpcomingIndex = onSelectQueueIndex,
                            onExpand = expandQueueOrWave,
                            compact = compactLandscape,
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(if (compactLandscape) 2.dp else 6.dp),
                        ) {
                            PlayerTrackHeader(
                                track = track,
                                isTrackLiked = isTrackLiked,
                                compact = compactLandscape,
                                onOpenAlbum = { track?.let(onOpenAlbum) },
                                onOpenArtists = openTrackArtist,
                                onToggleDislike = onToggleDislike,
                                onToggleLike = onToggleLike,
                            )

                            PlayerSeekSection(
                                track = track,
                                playerState = playerState,
                                positionMsFlow = positionMsFlow,
                                onSeekToMs = onSeekToMs,
                            )
                        }

                        PlayerTransportRow(
                            track = track,
                            playerState = playerState,
                            showLyrics = showLyrics,
                            compact = compactLandscape,
                            onOpenActions = { showTrackActions = true },
                            onPrev = onPrev,
                            onTogglePlayPause = onTogglePlayPause,
                            onNext = onNext,
                            onToggleLyrics = { showLyrics = !showLyrics },
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TopQueueBar(
                    crate = activeCrate,
                    sourceHeader = sourceHeader,
                    currentIndex = playerState.currentIndex,
                    totalCount = playerState.queue.size,
                    upcoming = upcoming,
                    personalTopTrackIds = personalTopTrackIds,
                    playStatsPeriod = playStatsPeriod,
                    listeningStats = listeningStats,
                    audioEnergyProvider = audioEnergyProvider,
                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                    onOpenTrackStats = onOpenTrackStats,
                    onOpenWaveTuner = onOpenWaveTuner,
                    onOpenSearch = onOpenSearch,
                    onSelectUpcomingIndex = onSelectQueueIndex,
                    onExpand = expandQueueOrWave,
                    compact = false,
                )

                PlayerDeckStage(
                    track = track,
                    playerState = playerState,
                    positionMsFlow = positionMsFlow,
                    currentFireStyle = currentFireStyle,
                    playStatsPeriod = playStatsPeriod,
                    listeningStats = listeningStats,
                    audioEnergyProvider = audioEnergyProvider,
                    beatPulseProvider = beatPulseProvider,
                    lastAnimatedSwapEpoch = lastAnimatedSwapEpoch,
                    onSwapEpochAnimated = onSwapEpochAnimated,
                    hapticsEnabled = hapticsEnabled,
                    blurDp = blurDp,
                    showLyrics = showLyrics,
                    onTogglePlayPause = onTogglePlayPause,
                    onBeginScrub = onBeginScrub,
                    onScrubPosition = onScrubPosition,
                    onEndScrub = onEndScrub,
                    onScrubVelocity = onScrubVelocity,
                    onCommitLiveSwipeNext = onCommitLiveSwipeNext,
                    onCommitLiveSwipePrev = onCommitLiveSwipePrev,
                    onSeekToMs = onSeekToMs,
                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                    onOpenTrackStats = onOpenTrackStats,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                )

                PlayerTrackHeader(
                    track = track,
                    isTrackLiked = isTrackLiked,
                    compact = false,
                    onOpenAlbum = { track?.let(onOpenAlbum) },
                    onOpenArtists = openTrackArtist,
                    onToggleDislike = onToggleDislike,
                    onToggleLike = onToggleLike,
                )

                PlayerSeekSection(
                    track = track,
                    playerState = playerState,
                    positionMsFlow = positionMsFlow,
                    onSeekToMs = onSeekToMs,
                )

                PlayerTransportRow(
                    track = track,
                    playerState = playerState,
                    showLyrics = showLyrics,
                    compact = false,
                    onOpenActions = { showTrackActions = true },
                    onPrev = onPrev,
                    onTogglePlayPause = onTogglePlayPause,
                    onNext = onNext,
                    onToggleLyrics = { showLyrics = !showLyrics },
                )

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    if (showTrackActions && track != null) {
        TrackActionsSheet(
            track = track,
            isShuffleEnabled = playerState.isShuffleEnabled,
            repeatMode = playerState.repeatMode,
            isOffline = offlineTrackIds.contains(track.id),
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat,
            onOpenAlbum = {
                showTrackActions = false
                onOpenAlbum(track)
            },
            onOpenArtists = {
                showTrackActions = false
                openTrackArtist(track.artistRefs)
            },
            onStartWave = {
                showTrackActions = false
                onStartWave(listOf("track:${track.id}"), "Волна: ${track.title}", playerState.waveTuning)
            },
            onAddToPlaylist = {
                showTrackActions = false
                showAddToPlaylistDialog = true
            },
            onDownload = {
                showTrackActions = false
                onDownloadTrack(track)
            },
            onOpenRecap = {
                showTrackActions = false
                onOpenRecap()
            },
            onDismiss = { showTrackActions = false },
        )
    }

    if (showAddToPlaylistDialog && track != null) {
        AddToPlaylistSheet(
            track = track,
            playlists = userPlaylists,
            onPickPlaylist = { playlist ->
                showAddToPlaylistDialog = false
                onAddToPlaylist(playlist, track)
            },
            onDismiss = { showAddToPlaylistDialog = false },
        )
    }

    showArtistPickerFor?.let { artists ->
        ArtistPickerDialog(
            artists = artists,
            onSelectArtist = { ref ->
                showArtistPickerFor = null
                onOpenArtist(ref.id, ref.name)
            },
            onDismiss = { showArtistPickerFor = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerDeckStage(
    track: Track?,
    playerState: PlayerState,
    positionMsFlow: StateFlow<Long>,
    currentFireStyle: FireStyle?,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    audioEnergyProvider: () -> Float,
    beatPulseProvider: () -> Float,
    lastAnimatedSwapEpoch: Int,
    onSwapEpochAnimated: (Int) -> Unit,
    hapticsEnabled: Boolean,
    blurDp: androidx.compose.ui.unit.Dp,
    showLyrics: Boolean,
    onTogglePlayPause: () -> Unit,
    onBeginScrub: () -> Unit,
    onScrubPosition: (Long) -> Unit,
    onEndScrub: (Long) -> Unit,
    onScrubVelocity: (Float) -> Unit,
    onCommitLiveSwipeNext: () -> Unit,
    onCommitLiveSwipePrev: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val deckSize = minOf(maxWidth, maxHeight)
        Box(
            modifier = Modifier.size(deckSize),
            contentAlignment = Alignment.Center,
        ) {
            TurntableDeck(
                coverUrl = track?.coverUrl(600),
                previousCoverUrl = playerState.previousCoverUrl,
                nextCoverUrl = playerState.nextCoverUrl,
                prevQueueCoverUrl = playerState.prevQueueCoverUrl,
                recordSwapDirection = playerState.recordSwapDirection,
                streamBadge = playerState.streamBadge,
                accentColor = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary,
                isPlaying = playerState.isPlaying,
                isTonearmOnRecord = playerState.isTonearmOnRecord,
                fireStyle = currentFireStyle,
                playCount = if (track != null) listeningStats.countFor(track.id, playStatsPeriod, track.playCount) else 0,
                playStatsPeriod = playStatsPeriod,
                onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                onLongPressPlayStats = { track?.let(onOpenTrackStats) },
                audioEnergyProvider = audioEnergyProvider,
                beatPulseProvider = beatPulseProvider,
                progressProvider = {
                    val dur = playerState.durationMs
                    val pos = if (playerState.isScrubbing) playerState.scrubPositionMs else positionMsFlow.value
                    if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
                },
                durationMs = playerState.durationMs,
                positionMsProvider = {
                    if (playerState.isScrubbing) playerState.scrubPositionMs else positionMsFlow.value
                },
                recordSwapEpoch = playerState.recordSwapEpoch,
                lastAnimatedSwapEpoch = lastAnimatedSwapEpoch,
                onSwapEpochAnimated = onSwapEpochAnimated,
                hapticsEnabled = hapticsEnabled,
                onToggleTonearm = onTogglePlayPause,
                onBeginScrub = onBeginScrub,
                onScrubPosition = onScrubPosition,
                onEndScrub = onEndScrub,
                onScrubVelocity = onScrubVelocity,
                onCommitLiveSwipeNext = onCommitLiveSwipeNext,
                onCommitLiveSwipePrev = onCommitLiveSwipePrev,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(blurDp)
                    .alpha(if (showLyrics) 0.42f else 1f),
            )

            AnimatedVisibility(
                visible = showLyrics,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                val livePositionMs by positionMsFlow.collectAsStateWithLifecycle()
                LyricsOverlay(
                    lyricsResult = playerState.lyricsResult,
                    isLoading = playerState.isLyricsLoading,
                    positionMs = if (playerState.isScrubbing) playerState.scrubPositionMs else livePositionMs,
                    onSeekToMs = onSeekToMs,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerTrackHeader(
    track: Track?,
    isTrackLiked: Boolean,
    compact: Boolean,
    onOpenAlbum: () -> Unit,
    onOpenArtists: (List<ArtistRef>) -> Unit,
    onToggleDislike: () -> Unit,
    onToggleLike: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = track?.title ?: "Выберите трек",
            fontSize = if (compact) 18.sp else 20.sp,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onBackground,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (compact) 0.dp else 4.dp)
                .clickable(enabled = !track?.albumId.isNullOrBlank()) { onOpenAlbum() }
                .basicMarquee(iterations = Int.MAX_VALUE),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val refs = track?.artistRefs.orEmpty()
            Text(
                text = track?.artists ?: "Откройте коллекцию или запустите Мою волну",
                fontSize = if (compact) 13.sp else 14.sp,
                color = if (refs.isNotEmpty()) colorScheme.primary else colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = refs.isNotEmpty()) { onOpenArtists(refs) }
                    .basicMarquee(iterations = Int.MAX_VALUE),
            )

            val iconBtnSize = if (compact) 40.dp else 48.dp
            IconButton(
                onClick = onToggleDislike,
                enabled = track != null && !track.id.startsWith("local_"),
                modifier = Modifier.size(iconBtnSize),
            ) {
                CrossedHeartIcon(
                    isDisliked = track?.isDisliked == true,
                    tint = if (track?.isDisliked == true) colorScheme.error else colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(if (compact) 21.dp else 24.dp),
                )
            }

            IconButton(
                onClick = onToggleLike,
                enabled = track != null && !track.id.startsWith("local_"),
                modifier = Modifier.size(iconBtnSize),
            ) {
                Icon(
                    imageVector = if (isTrackLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Мне нравится",
                    tint = if (isTrackLiked) LikedPink else colorScheme.onBackground,
                    modifier = Modifier.size(if (compact) 21.dp else 24.dp),
                )
            }
        }
    }
}

@Composable
private fun PlayerSeekSection(
    track: Track?,
    playerState: PlayerState,
    positionMsFlow: StateFlow<Long>,
    onSeekToMs: (Long) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val livePositionMs by positionMsFlow.collectAsStateWithLifecycle()
    var sliderDragProgress by remember { mutableFloatStateOf(-1f) }
    val resolvedPosMs = if (playerState.isScrubbing) playerState.scrubPositionMs else livePositionMs
    val displayPositionMs = if (sliderDragProgress >= 0f && playerState.durationMs > 0L) {
        (playerState.durationMs * sliderDragProgress).toLong()
    } else {
        resolvedPosMs
    }
    val displayProgress = if (sliderDragProgress >= 0f) {
        sliderDragProgress
    } else if (playerState.durationMs > 0L) {
        (resolvedPosMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = displayProgress,
            onValueChange = { sliderDragProgress = it },
            onValueChangeFinished = {
                if (sliderDragProgress >= 0f && playerState.durationMs > 0L) {
                    onSeekToMs((playerState.durationMs * sliderDragProgress).toLong())
                }
                sliderDragProgress = -1f
            },
            enabled = track != null && playerState.durationMs > 0L,
            colors = SliderDefaults.colors(
                thumbColor = colorScheme.primary,
                activeTrackColor = colorScheme.primary,
                inactiveTrackColor = colorScheme.outline,
            ),
            modifier = Modifier.height(22.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatDurationMs(displayPositionMs),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
            )

            if (playerState.isShuffleEnabled || playerState.repeatMode != RepeatMode.OFF) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (playerState.isShuffleEnabled) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = "Перемешивание включено",
                            tint = colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (playerState.repeatMode != RepeatMode.OFF) {
                        Icon(
                            imageVector = if (playerState.repeatMode == RepeatMode.ONE) {
                                Icons.Rounded.RepeatOne
                            } else {
                                Icons.Rounded.Repeat
                            },
                            contentDescription = "Повтор включён",
                            tint = colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            Text(
                text = formatDurationMs(playerState.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlayerTransportRow(
    track: Track?,
    playerState: PlayerState,
    showLyrics: Boolean,
    compact: Boolean,
    onOpenActions: () -> Unit,
    onPrev: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleLyrics: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val sideBtnSize = if (compact) 42.dp else 48.dp
    val playSize = if (compact) 58.dp else 72.dp
    val playIconSize = if (compact) 30.dp else 36.dp
    val skipIconSize = if (compact) 28.dp else 32.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (compact) 2.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(
            onClick = onOpenActions,
            enabled = track != null,
            modifier = Modifier.size(sideBtnSize),
        ) {
            Icon(
                Icons.Rounded.MoreHoriz,
                contentDescription = "Действия с треком и очередью",
                tint = if (playerState.isShuffleEnabled || playerState.repeatMode != RepeatMode.OFF) {
                    colorScheme.primary
                } else {
                    colorScheme.onSurfaceVariant
                },
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
        ) {
            IconButton(
                onClick = onPrev,
                enabled = track != null,
                modifier = Modifier.size(sideBtnSize),
            ) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    contentDescription = "Предыдущий трек",
                    tint = colorScheme.onBackground,
                    modifier = Modifier.size(skipIconSize),
                )
            }

            Surface(
                onClick = onTogglePlayPause,
                shape = CircleShape,
                color = colorScheme.primary,
                shadowElevation = 6.dp,
                modifier = Modifier.size(playSize),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (playerState.isBuffering && !playerState.isPlaying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(playIconSize * 0.78f),
                            color = colorScheme.onPrimary,
                            strokeWidth = 2.6.dp,
                        )
                    } else {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playerState.isPlaying) "Пауза" else "Воспроизвести",
                            tint = colorScheme.onPrimary,
                            modifier = Modifier.size(playIconSize),
                        )
                    }
                }
            }

            IconButton(
                onClick = onNext,
                enabled = playerState.hasNextTrack,
                modifier = Modifier.size(sideBtnSize),
            ) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = "Следующий трек",
                    tint = if (playerState.hasNextTrack) {
                        colorScheme.onBackground
                    } else {
                        colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    },
                    modifier = Modifier.size(skipIconSize),
                )
            }
        }

        IconButton(
            onClick = onToggleLyrics,
            modifier = Modifier.size(sideBtnSize),
        ) {
            Icon(
                Icons.Rounded.Lyrics,
                contentDescription = "Текст песни",
                tint = if (showLyrics) colorScheme.primary else colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackActionsSheet(
    track: Track,
    isShuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    isOffline: Boolean,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenArtists: () -> Unit,
    onStartWave: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownload: () -> Unit,
    onOpenRecap: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colorScheme.surface,
        contentColor = colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Track preview header card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceVariant.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier.size(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = colorScheme.surfaceVariant,
                    ) {
                        val url = track.coverUrl(200)
                        if (url != null) {
                            AsyncImage(
                                model = url,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Album, contentDescription = null, tint = colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artists,
                            fontSize = 13.sp,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Modern 2-column Shuffle & Repeat toggle pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ModeTogglePill(
                    icon = Icons.Rounded.Shuffle,
                    label = if (isShuffleEnabled) "Перемешать: Вкл" else "Перемешать",
                    active = isShuffleEnabled,
                    onClick = onToggleShuffle,
                    modifier = Modifier.weight(1f),
                )
                val repeatLabel = when (repeatMode) {
                    RepeatMode.OFF -> "Повтор: Выкл"
                    RepeatMode.ALL -> "Повтор: Всё"
                    RepeatMode.ONE -> "Повтор: Трек"
                }
                ModeTogglePill(
                    icon = if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    label = repeatLabel,
                    active = repeatMode != RepeatMode.OFF,
                    onClick = onCycleRepeat,
                    modifier = Modifier.weight(1f),
                )
            }

            // Action tiles
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    if (!track.albumId.isNullOrBlank()) {
                        ActionSheetRow(
                            icon = Icons.Rounded.Album,
                            title = "Открыть альбом",
                            subtitle = track.albumTitle,
                            onClick = onOpenAlbum,
                        )
                    }
                    if (track.artistRefs.isNotEmpty()) {
                        ActionSheetRow(
                            icon = Icons.Rounded.Person,
                            title = if (track.artistRefs.size > 1) "Исполнители" else "К исполнителю",
                            subtitle = track.artists,
                            onClick = onOpenArtists,
                        )
                    }
                    ActionSheetRow(
                        icon = Icons.Rounded.Radio,
                        title = "Волна по треку",
                        accentTint = true,
                        onClick = onStartWave,
                    )
                    ActionSheetRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        title = "Добавить в плейлист",
                        onClick = onAddToPlaylist,
                    )
                    ActionSheetRow(
                        icon = if (isOffline) DownloadedTrayIconVector else Icons.Rounded.Download,
                        title = if (isOffline) "Уже скачан на устройство" else "Скачать офлайн",
                        accentTint = isOffline,
                        onClick = onDownload,
                    )
                    ActionSheetRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Итоги прослушиваний",
                        accentTint = true,
                        onClick = onOpenRecap,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ModeTogglePill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (active) colorScheme.primary.copy(alpha = 0.16f) else colorScheme.surfaceVariant,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) colorScheme.primary else colorScheme.outline,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) colorScheme.primary else colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ActionSheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    accentTint: Boolean = false,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (accentTint) colorScheme.primary else colorScheme.onSurface,
            modifier = Modifier.size(21.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopQueueBar(
    crate: Crate?,
    sourceHeader: String,
    currentIndex: Int,
    totalCount: Int,
    upcoming: List<Pair<Int, Track>>,
    personalTopTrackIds: Set<String>,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    audioEnergyProvider: () -> Float,
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    onOpenWaveTuner: () -> Unit,
    onOpenSearch: () -> Unit,
    onSelectUpcomingIndex: (Int) -> Unit,
    onExpand: () -> Unit,
    compact: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (compact) 0.dp else 2.dp, bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onOpenWaveTuner,
                modifier = Modifier.size(if (compact) 32.dp else 36.dp),
            ) {
                Icon(
                    Icons.Rounded.Waves,
                    contentDescription = "Настройки Моей волны",
                    tint = if (crate?.type == CrateType.MY_WAVE || crate?.type == CrateType.CUSTOM_WAVE) {
                        colorScheme.primary
                    } else {
                        colorScheme.onBackground
                    },
                    modifier = Modifier.size(if (compact) 19.dp else 21.dp),
                )
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onExpand() },
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surface.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.85f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = if (compact) 5.dp else 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (crate != null) "Очередь · $sourceHeader" else "Запустить Мою волну",
                            fontSize = if (compact) 11.5.sp else 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (crate != null && totalCount > 0) {
                                "Трек ${(currentIndex + 1).coerceAtLeast(1)} из $totalCount · потяните вниз"
                            } else {
                                "Нажмите, чтобы включить рекомендации"
                            },
                            fontSize = if (compact) 9.5.sp else 10.sp,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Открыть очередь",
                        tint = colorScheme.primary,
                        modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                    )
                }
            }

            IconButton(
                onClick = onOpenSearch,
                modifier = Modifier.size(if (compact) 32.dp else 36.dp),
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = "Поиск",
                    tint = colorScheme.onBackground,
                    modifier = Modifier.size(if (compact) 19.dp else 21.dp),
                )
            }
        }

        if (upcoming.isNotEmpty()) {
            Spacer(modifier = Modifier.height(if (compact) 4.dp else 6.dp))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp, Alignment.CenterHorizontally),
                contentPadding = PaddingValues(horizontal = 6.dp),
                userScrollEnabled = false,
            ) {
                items(
                    items = upcoming,
                    key = { (idx, track) -> "${idx}_${track.id}" },
                ) { (idx, nextTrack) ->
                    Column(
                        modifier = Modifier
                            .width(if (compact) 56.dp else 66.dp)
                            .animateItem(
                                fadeInSpec = tween(240),
                                fadeOutSpec = tween(200),
                                placementSpec = spring(
                                    dampingRatio = 0.82f,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                            .clickable { onSelectUpcomingIndex(idx) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color.Black.copy(alpha = 0.72f))
                                .padding(horizontal = 4.dp, vertical = if (compact) 1.5.dp else 2.dp),
                        ) {
                            Text(
                                text = nextTrack.title,
                                fontSize = if (compact) 8.sp else 9.sp,
                                lineHeight = if (compact) 10.sp else 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                maxLines = 1,
                                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                            )
                        }
                        Spacer(modifier = Modifier.height(if (compact) 2.dp else 3.dp))
                        VinylTrackCover(
                            coverUrl = nextTrack.coverUrl(200),
                            size = if (compact) 32.dp else 40.dp,
                            isPopular = nextTrack.isPopular,
                            isPersonalTop = personalTopTrackIds.contains(nextTrack.id),
                            playCount = listeningStats.countFor(nextTrack.id, playStatsPeriod, nextTrack.playCount),
                            playStatsPeriod = playStatsPeriod,
                            showCornerRibbon = true,
                            onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                            onLongPressPlayStats = { onOpenTrackStats(nextTrack) },
                            audioEnergyProvider = audioEnergyProvider,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ArtistPickerDialog(
    artists: List<ArtistRef>,
    onSelectArtist: (ArtistRef) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surface,
        title = { Text("Исполнители", color = colorScheme.onSurface) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                artists.forEach { ref ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectArtist(ref) },
                        shape = RoundedCornerShape(10.dp),
                        color = colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, colorScheme.outline),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Person,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = ref.name,
                                color = colorScheme.onSurface,
                                fontSize = 15.sp,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = colorScheme.primary)
            }
        },
    )
}

@Composable
private fun AddToPlaylistSheet(
    track: Track,
    playlists: List<Crate>,
    onPickPlaylist: (Crate) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surface,
        title = {
            Text(
                text = "Добавить «${track.title}» в плейлист",
                color = colorScheme.onSurface,
                fontSize = 17.sp,
            )
        },
        text = {
            if (playlists.isEmpty()) {
                Text(
                    text = "Сначала создайте плейлист во вкладке «Коллекция».",
                    color = colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    playlists.forEach { playlist ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPickPlaylist(playlist) },
                            shape = RoundedCornerShape(10.dp),
                            color = colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, colorScheme.outline),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(playlist.title, color = colorScheme.onSurface, fontSize = 14.sp)
                                Text(
                                    "${playlist.trackCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = colorScheme.primary)
            }
        },
    )
}
