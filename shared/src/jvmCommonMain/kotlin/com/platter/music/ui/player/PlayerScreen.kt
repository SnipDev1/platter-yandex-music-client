package com.platter.music.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PersonalTopCalculator
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveTuning
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.playback.ListeningRoomState
import com.platter.music.playback.PlayerState
import com.platter.music.ui.components.ArtistPickerDialog
import com.platter.music.ui.components.CrossedHeartIcon
import com.platter.music.ui.components.FireStyle
import com.platter.music.ui.components.FloatingHeartsOverlay
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.resolveFireStyle
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.liquidGlass
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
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
    roomState: ListeningRoomState = ListeningRoomState(),
    onOpenRoom: () -> Unit = {},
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
    onOpenTrackMenu: (Track) -> Unit = onLongPressTrack,
    volume: Float = 1f,
    onVolumeChange: (Float) -> Unit = {},
    onToggleMute: () -> Unit = {},
    onTakeOverRemotePlayback: () -> Unit = {},
    bottomNavClearance: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val haptics = LocalHapticFeedback.current
    var showLyrics by remember { mutableStateOf(false) }
    var showArtistPickerFor by remember { mutableStateOf<List<ArtistRef>?>(null) }

    val blurDp by animateDpAsState(targetValue = if (showLyrics) 10.dp else 0.dp, label = "deckBlur")
    val playbackLocked = !roomState.canControlPlayback
    val skipLocked = !roomState.canSkipTracks
    val sourceLocked = !roomState.canChangeSource
    val isGuestLocked = playbackLocked && skipLocked && sourceLocked && !roomState.canEnqueueTracks && !roomState.canEditQueue
    val track = playerState.currentTrack
    val activeCrate = playerState.activeCrate
    val isTrackLiked = track != null && likedTrackIds.contains(track.id)
    val effectivePersonalTopIds = remember(activeCrate?.id, activeCrate?.type, playerState.queue, personalTopTrackIds, playScores) {
        if (activeCrate?.type == CrateType.ALBUM) {
            PersonalTopCalculator.computeAlbumTop(playerState.queue.map { it.id }, playScores, maxCount = 2)
        } else {
            personalTopTrackIds
        }
    }
    val currentFireStyle = if (track != null) {
        resolveFireStyle(
            isPopular = track.isPopular,
            isPersonalTop = effectivePersonalTopIds.contains(track.id),
        )
    } else {
        null
    }

    val playingSourceTitle = activeCrate?.let { strings.crateTitle(it) }?.trim()?.takeIf { it.isNotBlank() }
    val trackOriginTitle = track?.albumTitle?.trim()?.takeIf { it.isNotBlank() }
    val sourceHeader = when {
        playingSourceTitle != null &&
            trackOriginTitle != null &&
            !playingSourceTitle.equals(trackOriginTitle, ignoreCase = true) -> {
            "$playingSourceTitle · $trackOriginTitle"
        }
        playingSourceTitle != null -> playingSourceTitle
        trackOriginTitle != null -> trackOriginTitle
        else -> strings.startMyWaveCta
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
            onStartWave(listOf("user:onyourwave"), strings.myWaveTitle, playerState.waveTuning)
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
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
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
                    controlsLocked = playbackLocked,
                    skipLocked = skipLocked,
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
                    onCenterCoverClick = { track?.let(onOpenTrackMenu) },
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
                            personalTopTrackIds = effectivePersonalTopIds,
                            playStatsPeriod = playStatsPeriod,
                            listeningStats = listeningStats,
                            audioEnergyProvider = audioEnergyProvider,
                            onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                            onOpenTrackStats = onOpenTrackStats,
                            onOpenWaveTuner = onOpenWaveTuner,
                            onOpenRoom = onOpenRoom,
                            roomState = roomState,
                            controlsLocked = sourceLocked,
                            upcomingLocked = skipLocked,
                            onOpenSearch = onOpenSearch,
                            onSelectUpcomingIndex = onSelectQueueIndex,
                            onExpand = expandQueueOrWave,
                            coverTint = playerState.coverPrimaryArgb?.let(::Color) ?: Color.Transparent,
                            compact = compactLandscape,
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(if (compactLandscape) 2.dp else 6.dp),
                        ) {
                            AnimatedVisibility(visible = playerState.isRemoteMirror && track != null) {
                                RemoteMirrorBanner(
                                    deviceName = playerState.remoteDeviceName ?: strings.otherDeviceFallback,
                                    deviceType = playerState.remoteDeviceType,
                                    isRemotePlaying = playerState.isRemotePlaying,
                                    compact = compactLandscape,
                                    onTakeOver = onTakeOverRemotePlayback,
                                )
                            }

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
                                controlsLocked = playbackLocked,
                                showRoomLockBadge = isGuestLocked,
                                onSeekToMs = onSeekToMs,
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(if (compactLandscape) 4.dp else 6.dp),
                        ) {
                            PlayerTransportRow(
                                track = track,
                                playerState = playerState,
                                showLyrics = showLyrics,
                                compact = compactLandscape,
                                playbackLocked = playbackLocked,
                                skipLocked = skipLocked,
                                onOpenActions = { track?.let(onOpenTrackMenu) },
                                onPrev = onPrev,
                                onTogglePlayPause = onTogglePlayPause,
                                onNext = onNext,
                                onToggleLyrics = { showLyrics = !showLyrics },
                            )
                            if (uiActions.isDesktop) {
                                DesktopVolumeBar(
                                    volume = volume,
                                    compact = compactLandscape,
                                    onVolumeChange = onVolumeChange,
                                    onToggleMute = onToggleMute,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(bottom = bottomNavClearance)
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TopQueueBar(
                    crate = activeCrate,
                    sourceHeader = sourceHeader,
                    currentIndex = playerState.currentIndex,
                    totalCount = playerState.queue.size,
                    upcoming = upcoming,
                    personalTopTrackIds = effectivePersonalTopIds,
                    playStatsPeriod = playStatsPeriod,
                    listeningStats = listeningStats,
                    audioEnergyProvider = audioEnergyProvider,
                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                    onOpenTrackStats = onOpenTrackStats,
                    onOpenWaveTuner = onOpenWaveTuner,
                    onOpenRoom = onOpenRoom,
                    roomState = roomState,
                    controlsLocked = sourceLocked,
                    upcomingLocked = skipLocked,
                    onOpenSearch = onOpenSearch,
                    onSelectUpcomingIndex = onSelectQueueIndex,
                    onExpand = expandQueueOrWave,
                    coverTint = playerState.coverPrimaryArgb?.let(::Color) ?: Color.Transparent,
                    compact = false,
                )

                AnimatedVisibility(visible = playerState.isRemoteMirror && track != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    RemoteMirrorBanner(
                        deviceName = playerState.remoteDeviceName ?: strings.otherDeviceFallback,
                        deviceType = playerState.remoteDeviceType,
                        isRemotePlaying = playerState.isRemotePlaying,
                        compact = false,
                        onTakeOver = onTakeOverRemotePlayback,
                    )
                }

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
                    controlsLocked = playbackLocked,
                    skipLocked = skipLocked,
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
                    onCenterCoverClick = { track?.let(onOpenTrackMenu) },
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
                    controlsLocked = playbackLocked,
                    showRoomLockBadge = isGuestLocked,
                    onSeekToMs = onSeekToMs,
                )

                PlayerTransportRow(
                    track = track,
                    playerState = playerState,
                    showLyrics = showLyrics,
                    compact = false,
                    playbackLocked = playbackLocked,
                    skipLocked = skipLocked,
                    onOpenActions = { track?.let(onOpenTrackMenu) },
                    onPrev = onPrev,
                    onTogglePlayPause = onTogglePlayPause,
                    onNext = onNext,
                    onToggleLyrics = { showLyrics = !showLyrics },
                )

                if (uiActions.isDesktop) {
                    Spacer(modifier = Modifier.height(4.dp))
                    DesktopVolumeBar(
                        volume = volume,
                        compact = false,
                        onVolumeChange = onVolumeChange,
                        onToggleMute = onToggleMute,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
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
    controlsLocked: Boolean,
    skipLocked: Boolean,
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
    onCenterCoverClick: () -> Unit,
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
                isPlaying = playerState.isVisuallyPlaying,
                isTonearmOnRecord = playerState.isVisuallyTonearmOnRecord,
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
                hasNextTrack = !skipLocked && playerState.hasNextTrack,
                hasPrevTrack = !skipLocked && playerState.hasPrevTrack,
                controlsLocked = controlsLocked,
                skipLocked = skipLocked,
                onCenterCoverClick = onCenterCoverClick,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (blurDp > 0.dp) {
                            Modifier.blur(blurDp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                        } else {
                            Modifier
                        },
                    )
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
    val strings = LocalPlatterStrings.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = track?.title ?: strings.chooseTrack,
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
                text = track?.artists ?: strings.openCollectionOrWave,
                fontSize = if (compact) 13.sp else 14.sp,
                color = if (refs.isNotEmpty()) colorScheme.primary else colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = refs.isNotEmpty()) { onOpenArtists(refs) }
                    .basicMarquee(iterations = Int.MAX_VALUE),
            )

            val iconBtnSize = if (compact) 38.dp else 44.dp
            Spacer(modifier = Modifier.width(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val canInteract = track != null && !track.id.startsWith("local_")
                Box(
                    modifier = Modifier
                        .size(iconBtnSize)
                        .clip(CircleShape)
                        .clickable(enabled = canInteract, role = Role.Button, onClick = onToggleDislike),
                    contentAlignment = Alignment.Center,
                ) {
                    CrossedHeartIcon(
                        isDisliked = track?.isDisliked == true,
                        tint = if (track?.isDisliked == true) colorScheme.error else colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(if (compact) 21.dp else 23.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(iconBtnSize)
                        .clip(CircleShape)
                        .clickable(enabled = canInteract, role = Role.Button, onClick = onToggleLike),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isTrackLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = strings.likeDesc,
                        tint = if (isTrackLiked) LikedPink else colorScheme.onBackground,
                        modifier = Modifier.size(if (compact) 21.dp else 23.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerSeekSection(
    track: Track?,
    playerState: PlayerState,
    positionMsFlow: StateFlow<Long>,
    controlsLocked: Boolean,
    showRoomLockBadge: Boolean,
    onSeekToMs: (Long) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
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
            enabled = !controlsLocked && track != null && playerState.durationMs > 0L,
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

            if (showRoomLockBadge || playerState.isShuffleEnabled || playerState.repeatMode != RepeatMode.OFF) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showRoomLockBadge) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = strings.roomGuestControlledBadge,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = strings.roomGuestControlledBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.primary,
                        )
                    }
                    if (playerState.isShuffleEnabled) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = strings.shuffleOnDesc,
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
                            contentDescription = strings.repeatOnDesc,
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
    playbackLocked: Boolean,
    skipLocked: Boolean,
    onOpenActions: () -> Unit,
    onPrev: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleLyrics: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val sideBtnSize = if (compact) 44.dp else 48.dp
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
        GlassCircleButton(
            onClick = onOpenActions,
            enabled = track != null,
            size = sideBtnSize,
            useContentBackdrop = false,
        ) {
            Icon(
                Icons.Rounded.MoreHoriz,
                contentDescription = strings.trackActionsDesc,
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
                enabled = !skipLocked && track != null,
                modifier = Modifier
                    .size(sideBtnSize)
                    .alpha(if (skipLocked) 0.42f else 1f),
            ) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    contentDescription = strings.prevTrackDesc,
                    tint = colorScheme.onBackground,
                    modifier = Modifier.size(skipIconSize),
                )
            }

            Surface(
                onClick = onTogglePlayPause,
                enabled = !playbackLocked,
                shape = CircleShape,
                color = colorScheme.primary,
                shadowElevation = if (playbackLocked) 0.dp else 6.dp,
                modifier = Modifier
                    .size(playSize)
                    .alpha(if (playbackLocked) 0.42f else 1f),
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
                            contentDescription = if (playerState.isPlaying) strings.pauseDesc else strings.playDesc,
                            tint = colorScheme.onPrimary,
                            modifier = Modifier.size(playIconSize),
                        )
                    }
                }
            }

            IconButton(
                onClick = onNext,
                enabled = !skipLocked && playerState.hasNextTrack,
                modifier = Modifier
                    .size(sideBtnSize)
                    .alpha(if (skipLocked) 0.42f else 1f),
            ) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = strings.nextTrackDesc,
                    tint = if (!skipLocked && playerState.hasNextTrack) {
                        colorScheme.onBackground
                    } else {
                        colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    },
                    modifier = Modifier.size(skipIconSize),
                )
            }
        }

        GlassCircleButton(
            onClick = onToggleLyrics,
            size = sideBtnSize,
            tint = if (showLyrics) colorScheme.primary else Color.Transparent,
            useContentBackdrop = false,
        ) {
            Icon(
                Icons.Rounded.Lyrics,
                contentDescription = strings.lyricsDesc,
                tint = if (showLyrics) colorScheme.primary else colorScheme.onSurfaceVariant,
            )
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
    onOpenRoom: () -> Unit,
    roomState: ListeningRoomState,
    controlsLocked: Boolean,
    upcomingLocked: Boolean,
    onOpenSearch: () -> Unit,
    onSelectUpcomingIndex: (Int) -> Unit,
    onExpand: () -> Unit,
    coverTint: Color = Color.Transparent,
    compact: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val barHeight = if (compact) 38.dp else 44.dp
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
            GlassCircleButton(
                onClick = onOpenWaveTuner,
                enabled = !controlsLocked,
                size = barHeight,
                tint = coverTint,
                useContentBackdrop = false,
                modifier = Modifier.alpha(if (controlsLocked) 0.42f else 1f),
            ) {
                Icon(
                    Icons.Rounded.Waves,
                    contentDescription = strings.waveSettingsDesc,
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
                    .height(barHeight)
                    .liquidGlass(
                        cornerRadius = barHeight / 2,
                        isDark = deckColors.isDark,
                        tint = coverTint,
                        useContentBackdrop = false,
                        blurRadius = 0.dp,
                        refractionThickness = 16.dp,
                        dispersion = 4.4f,
                        shapeOverride = CircleShape,
                    )
                    .clickable { onExpand() },
                shape = CircleShape,
                color = Color.Transparent,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Spacer(modifier = Modifier.size(if (compact) 18.dp else 20.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (crate != null) sourceHeader else strings.startMyWaveCta,
                            fontSize = if (compact) 11.sp else 11.5.sp,
                            lineHeight = if (compact) 12.5.sp else 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = if (crate != null && totalCount > 0) {
                                strings.queuePositionSubline(currentIndex, totalCount)
                            } else {
                                strings.tapToEnableRecs
                            },
                            fontSize = if (compact) 9.sp else 9.5.sp,
                            lineHeight = if (compact) 10.sp else 11.sp,
                            color = colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = strings.openQueueDesc,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                    )
                }
            }

            GlassCircleButton(
                onClick = onOpenRoom,
                size = barHeight,
                tint = if (roomState.isActive) colorScheme.primary else coverTint,
                useContentBackdrop = false,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Groups,
                        contentDescription = strings.roomTitle,
                        tint = if (roomState.isActive) colorScheme.primary else colorScheme.onBackground,
                        modifier = Modifier.size(if (compact) 19.dp else 21.dp),
                    )
                    if (roomState.isActive && roomState.onlineCount > 1) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(1.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colorScheme.primary),
                        )
                    }
                }
            }

            GlassCircleButton(
                onClick = onOpenSearch,
                size = barHeight,
                tint = coverTint,
                useContentBackdrop = false,
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = strings.searchDesc,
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
                            .clickable(enabled = !upcomingLocked) { onSelectUpcomingIndex(idx) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (deckColors.isDark) {
                                        Color.Black.copy(alpha = 0.48f)
                                    } else {
                                        Color.White.copy(alpha = 0.68f)
                                    },
                                )
                                .padding(horizontal = 4.dp, vertical = if (compact) 1.5.dp else 2.dp),
                        ) {
                            Text(
                                text = nextTrack.title,
                                fontSize = if (compact) 8.sp else 9.sp,
                                lineHeight = if (compact) 10.sp else 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurface,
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
                            showCornerRibbon = false,
                            onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                            onLongPressPlayStats = { onOpenTrackStats(nextTrack) },
                            audioEnergyProvider = audioEnergyProvider,
                            animateEffects = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteMirrorBanner(
    deviceName: String,
    deviceType: String?,
    isRemotePlaying: Boolean,
    compact: Boolean,
    onTakeOver: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val isDesktopDevice = deviceType?.contains("DESKTOP", ignoreCase = true) == true
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                cornerRadius = 50.dp,
                isDark = deckColors.isDark,
                tint = colorScheme.primary.copy(alpha = 0.25f),
                useContentBackdrop = false,
                blurRadius = 0.dp,
                refractionThickness = 14.dp,
                shapeOverride = CircleShape,
            )
            .clickable(onClick = onTakeOver),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 5.dp else 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isRemotePlaying) Color(0xFF4CD964) else colorScheme.onSurfaceVariant.copy(alpha = 0.55f)),
            )
            Icon(
                imageVector = if (isDesktopDevice) Icons.Rounded.Computer else Icons.Rounded.Smartphone,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(if (compact) 15.dp else 17.dp),
            )
            Text(
                text = if (isRemotePlaying) {
                    strings.playingOnDeviceLabel(deviceName)
                } else {
                    strings.pausedOnDeviceLabel(deviceName)
                },
                fontSize = if (compact) 11.sp else 12.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = CircleShape,
                color = colorScheme.primary.copy(alpha = 0.16f),
            ) {
                Text(
                    text = strings.playHereAction,
                    fontSize = if (compact) 10.5.sp else 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.primary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun DesktopVolumeBar(
    volume: Float,
    compact: Boolean,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val clamped = volume.coerceIn(0f, 1f)
    val latestVol by rememberUpdatedState(clamped)
    val latestOnChange by rememberUpdatedState(onVolumeChange)
    val icon = when {
        clamped <= 0.005f -> Icons.AutoMirrored.Rounded.VolumeOff
        clamped < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
        else -> Icons.AutoMirrored.Rounded.VolumeUp
    }
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                cornerRadius = 50.dp,
                isDark = deckColors.isDark,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                refractionThickness = 12.dp,
                shapeOverride = CircleShape,
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Scroll) {
                            val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                            if (scrollY != 0f) {
                                latestOnChange((latestVol - scrollY * 0.04f).coerceIn(0f, 1f))
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = if (compact) 2.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.size(if (compact) 28.dp else 32.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = if (clamped <= 0.005f) strings.unmuteLabel else strings.muteLabel,
                    tint = if (clamped <= 0.005f) colorScheme.onSurfaceVariant else colorScheme.primary,
                    modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                )
            }
            Slider(
                value = clamped,
                onValueChange = { onVolumeChange(it.coerceIn(0f, 1f)) },
                valueRange = 0f..1f,
                modifier = Modifier
                    .weight(1f)
                    .height(if (compact) 22.dp else 26.dp),
                colors = SliderDefaults.colors(
                    thumbColor = colorScheme.primary,
                    activeTrackColor = colorScheme.primary,
                    inactiveTrackColor = colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                ),
            )
            Text(
                text = "${(clamped * 100f).roundToInt()}%",
                fontSize = if (compact) 10.5.sp else 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(if (compact) 34.dp else 38.dp),
            )
        }
    }
}
