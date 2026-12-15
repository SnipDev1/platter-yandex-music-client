package com.platter.music.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveTuning
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.playback.ListeningRoomState
import com.platter.music.playback.PlayerState
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatterHaptic
import com.platter.music.platform.supportsAmbientImageBlur
import com.platter.music.ui.components.ArtistPickerDialog
import com.platter.music.ui.components.CrossedHeartIcon
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.components.FckCensorBadge
import com.platter.music.ui.components.FloatingHeartsOverlay
import com.platter.music.ui.components.HoldReactionButton
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.LocalIsFckCensorTrack
import com.platter.music.ui.components.LocalPopularTrackIds
import com.platter.music.ui.components.OrbitalSpectrumHalo
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.medalMetallicBrush
import com.platter.music.ui.components.resolveDiscMedalStyle
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.liquidGlass
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal enum class VerticalSwipeAction {
    IGNORE_HORIZONTAL,
    WAIT_FOR_SLOP,
    TRACK_DOWN,
    TRIGGER_OPEN,
}

internal enum class PlayerVerticalSwipeAction {
    IGNORE_HORIZONTAL,
    WAIT_FOR_SLOP,
    TRACK_DOWN,
    TRIGGER_DOWN,
    TRACK_UP,
    TRIGGER_UP,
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

internal fun evaluatePlayerVerticalSwipe(
    dx: Float,
    dy: Float,
    touchSlopPx: Float,
    triggerDistancePx: Float,
): PlayerVerticalSwipeAction {
    if (hypot(dx, dy) <= touchSlopPx) return PlayerVerticalSwipeAction.WAIT_FOR_SLOP
    if (abs(dy) <= abs(dx) * 1.15f) return PlayerVerticalSwipeAction.IGNORE_HORIZONTAL
    return when {
        dy >= triggerDistancePx -> PlayerVerticalSwipeAction.TRIGGER_DOWN
        dy > 0f -> PlayerVerticalSwipeAction.TRACK_DOWN
        -dy >= triggerDistancePx -> PlayerVerticalSwipeAction.TRIGGER_UP
        else -> PlayerVerticalSwipeAction.TRACK_UP
    }
}

internal fun shouldCommitLockedUpwardSwipe(
    dy: Float,
    vyPxPerSec: Float,
    triggerDistancePx: Float,
    minFlingDistancePx: Float,
): Boolean = -dy >= triggerDistancePx || (vyPxPerSec <= -650f && -dy >= minFlingDistancePx)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    playerState: PlayerState,
    positionMsFlow: StateFlow<Long>,
    hapticsEnabled: Boolean,
    tiltLightingEnabled: Boolean = true,
    bpmDiscSpeedEnabled: Boolean = true,
    likedTrackIds: Set<String>,
    personalTopTrackIds: Set<String> = emptySet(),
    playScores: Map<String, Int> = emptyMap(),
    playStatsPeriod: PlayStatsPeriod = PlayStatsPeriod.MONTH,
    listeningStats: ListeningStatsSnapshot = ListeningStatsSnapshot.EMPTY,
    lastAnimatedSwapEpoch: Int,
    onSwapEpochAnimated: (Int) -> Unit,
    onCyclePlayStatsPeriod: () -> Unit = {},
    onOpenTrackStats: (Track) -> Unit = {},
    showLyrics: Boolean = false,
    onToggleLyrics: () -> Unit = {},
    artistAvatarUrl: String? = null,
    onCycleRepeat: () -> Unit = {},
    onSetRepeatMode: (RepeatMode) -> Unit = {},
    onShuffleQueue: () -> Unit = {},
    onReverseQueue: () -> Unit = {},
    onFireworkBurst: (isLike: Boolean) -> Unit = {},
    roomState: ListeningRoomState = ListeningRoomState(),
    friendBadgeCount: Int = 0,
    onOpenRoom: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    audioEnergyProvider: () -> Float = { 0f },
    beatPulseProvider: () -> Float = { 0f },
    rhythmProvider: () -> AudioRhythmSnapshot = { AudioRhythmSnapshot.ZERO },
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
    onToggleDislike: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueTrack: (Int, Int) -> Unit = { _, _ -> },
    onRemoveQueueIndex: (Int) -> Unit = {},
    onOpenQueueTrackMenu: (Int, Track) -> Unit = { _, _ -> },
    onDismissQueue: () -> Unit = {},
    isQueueOpen: Boolean = false,
    onOpenQueue: () -> Unit = {},
    onBeginHoldSeek: () -> Boolean = { false },
    onStepHoldSeek: (Long) -> Long = { 0L },
    onEndHoldSeek: () -> Unit = {},
    swipeFractionState: MutableFloatState? = null,
    onStartWave: (List<String>, String, WaveTuning) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onOpenAlbum: (Track) -> Unit,
    onLongPressTrack: (Track) -> Unit,
    onOpenTrackMenu: (Track) -> Unit = onLongPressTrack,
    volume: Float = 1f,
    onVolumeChange: (Float) -> Unit = {},
    onToggleMute: () -> Unit = {},
    onTakeOverRemotePlayback: () -> Unit = {},
    hideTopQueueCapsule: Boolean = false,
    queueOpenFractionProvider: () -> Float = { 0f },
    isMenuFlipping: Boolean = false,
    menuFlipProgressProvider: () -> Float = { 0f },
    onQueueCapsuleBoundsChanged: ((Rect) -> Unit)? = null,
    onDeckCenterChanged: ((Offset) -> Unit)? = null,
    bottomNavClearance: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val haptics = LocalHapticFeedback.current
    var showArtistPickerFor by remember { mutableStateOf<List<ArtistRef>?>(null) }

    val playbackLocked = !roomState.canControlPlayback
    val skipLocked = !roomState.canSkipTracks
    val sourceLocked = !roomState.canChangeSource
    val queueEditLocked = !roomState.canEditQueue
    val isGuestLocked = playbackLocked && skipLocked && sourceLocked && !roomState.canEnqueueTracks && !roomState.canEditQueue
    val track = playerState.currentTrack
    val activeCrate = playerState.activeCrate
    var seekPreviewMs by remember(track?.id) { mutableStateOf<Long?>(null) }
    val holdSeekDirectionState = remember(track?.id) { mutableIntStateOf(0) }
    val isTrackLiked = track != null && likedTrackIds.contains(track.id)
    val popularTrackIds = LocalPopularTrackIds.current
    val currentMedalStyle = if (track != null) {
        resolveDiscMedalStyle(
            isPopular = track.isPopular || popularTrackIds.contains(track.id),
            isPersonalTop = personalTopTrackIds.contains(track.id),
        )
    } else {
        null
    }
    val currentTrackAllTimePlays = track?.let {
        listeningStats.countFor(it.id, PlayStatsPeriod.ALL_TIME, 0)
    } ?: 0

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
        playerState.upcomingTracks(60)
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
    val latestExpandQueueOrWave by rememberUpdatedState(expandQueueOrWave)
    val latestTrack by rememberUpdatedState(track)
    val latestOnOpenTrackMenu by rememberUpdatedState(onOpenTrackMenu)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(showLyrics) {
                if (showLyrics) return@pointerInput
                val triggerPx = 52.dp.toPx()
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    var lockedDir = 0 // 1 = downward queue, -1 = upward track menu
                    val velocityTracker = VelocityTracker().apply {
                        addPosition(down.uptimeMillis, down.position)
                    }
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            val vy = velocityTracker.calculateVelocity().y
                            val dy = change.position.y - down.position.y
                            when (lockedDir) {
                                1 -> if (
                                    shouldCommitLockedDownwardSwipe(
                                        dy = dy,
                                        vyPxPerSec = vy,
                                        triggerDistancePx = triggerPx,
                                        minFlingDistancePx = slop * 1.8f,
                                    )
                                ) {
                                    if (latestHapticsEnabled) {
                                        uiActions.triggerHaptic(PlatterHaptic.TICK)
                                    }
                                    latestExpandQueueOrWave()
                                }
                                -1 -> if (
                                    shouldCommitLockedUpwardSwipe(
                                        dy = dy,
                                        vyPxPerSec = vy,
                                        triggerDistancePx = triggerPx,
                                        minFlingDistancePx = slop * 1.8f,
                                    )
                                ) {
                                    val menuTrack = latestTrack
                                    if (menuTrack != null) {
                                        if (latestHapticsEnabled) {
                                            uiActions.triggerHaptic(PlatterHaptic.HEAVY_THUD)
                                        }
                                        latestOnOpenTrackMenu(menuTrack)
                                    }
                                }
                            }
                            break
                        }
                        if (lockedDir == 0 && change.isConsumed) break
                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        when (lockedDir) {
                            0 -> when (evaluatePlayerVerticalSwipe(dx, dy, slop, triggerPx)) {
                                PlayerVerticalSwipeAction.IGNORE_HORIZONTAL -> break
                                PlayerVerticalSwipeAction.WAIT_FOR_SLOP -> Unit
                                PlayerVerticalSwipeAction.TRACK_DOWN -> {
                                    lockedDir = 1
                                    change.consume()
                                }
                                PlayerVerticalSwipeAction.TRACK_UP -> {
                                    if (latestTrack != null) {
                                        lockedDir = -1
                                        change.consume()
                                    } else {
                                        break
                                    }
                                }
                                PlayerVerticalSwipeAction.TRIGGER_DOWN -> {
                                    change.consume()
                                    if (latestHapticsEnabled) {
                                        uiActions.triggerHaptic(PlatterHaptic.TICK)
                                    }
                                    latestExpandQueueOrWave()
                                    break
                                }
                                PlayerVerticalSwipeAction.TRIGGER_UP -> {
                                    val menuTrack = latestTrack
                                    if (menuTrack != null) {
                                        change.consume()
                                        if (latestHapticsEnabled) {
                                            uiActions.triggerHaptic(PlatterHaptic.HEAVY_THUD)
                                        }
                                        latestOnOpenTrackMenu(menuTrack)
                                    }
                                    break
                                }
                            }
                            1 -> {
                                change.consume()
                                if (dy >= triggerPx) {
                                    if (latestHapticsEnabled) {
                                        uiActions.triggerHaptic(PlatterHaptic.TICK)
                                    }
                                    latestExpandQueueOrWave()
                                    break
                                }
                            }
                            -1 -> {
                                change.consume()
                                if (-dy >= triggerPx) {
                                    val menuTrack = latestTrack
                                    if (menuTrack != null) {
                                        if (latestHapticsEnabled) {
                                            uiActions.triggerHaptic(PlatterHaptic.HEAVY_THUD)
                                        }
                                        latestOnOpenTrackMenu(menuTrack)
                                    }
                                    break
                                }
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
                intensity = 0.88f,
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
                    currentMedalStyle = currentMedalStyle,
                    totalAllTimePlays = currentTrackAllTimePlays,
                    tiltLightingEnabled = tiltLightingEnabled,
                    bpmDiscSpeedEnabled = bpmDiscSpeedEnabled,
                    playStatsPeriod = playStatsPeriod,
                    listeningStats = listeningStats,
                    audioEnergyProvider = audioEnergyProvider,
                    beatPulseProvider = beatPulseProvider,
                    rhythmProvider = rhythmProvider,
                    lastAnimatedSwapEpoch = lastAnimatedSwapEpoch,
                    onSwapEpochAnimated = onSwapEpochAnimated,
                    hapticsEnabled = hapticsEnabled,
                    showLyrics = showLyrics,
                    isMenuFlipping = isMenuFlipping,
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
                    onDeckCenterChanged = onDeckCenterChanged,
                    menuFlipProgressProvider = menuFlipProgressProvider,
                    swipeFractionState = swipeFractionState,
                    holdSeekDirectionProvider = { holdSeekDirectionState.intValue },
                    modifier = Modifier
                        .weight(leftWeight)
                        .fillMaxHeight(),
                )

                val desktopInlineMode = uiActions.isDesktop
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f - leftWeight)
                        .fillMaxHeight(),
                ) {
                    val needsScroll = maxHeight < 310.dp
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
                            crateId = activeCrate?.id,
                            sourceHeader = sourceHeader,
                            currentIndex = playerState.currentIndex,
                            totalCount = playerState.queue.size,
                            upcoming = upcoming,
                            personalTopTrackIds = personalTopTrackIds,
                            playStatsPeriod = playStatsPeriod,
                            listeningStats = listeningStats,
                            isReverseOrderEnabled = playerState.isReverseOrderEnabled,
                            isShuffleEnabled = playerState.isShuffleEnabled,
                            hapticsEnabled = hapticsEnabled,
                            audioEnergyProvider = audioEnergyProvider,
                            onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                            onOpenTrackStats = onOpenTrackStats,
                            onOpenRoom = onOpenRoom,
                            roomState = roomState,
                            friendBadgeCount = friendBadgeCount,
                            upcomingLocked = skipLocked,
                            queueEditLocked = queueEditLocked,
                            onOpenSearch = onOpenSearch,
                            onSelectUpcomingIndex = onSelectQueueIndex,
                            onMoveQueueTrack = onMoveQueueTrack,
                            onExpand = expandQueueOrWave,
                            coverTint = colorScheme.primary,
                            compact = compactLandscape,
                            headerHorizontalPadding = 0.dp,
                            edgeToEdgeStrip = false,
                            hideCapsule = hideTopQueueCapsule && !desktopInlineMode,
                            queueOpenFractionProvider = if (desktopInlineMode) { { 0f } } else queueOpenFractionProvider,
                            onCapsuleBoundsChanged = onQueueCapsuleBoundsChanged,
                        )

                        if (desktopInlineMode) {
                            // Desktop right column: inline Lyrics live between mini-albums and seekbar,
                            // and opening the Queue lays non-modally directly over that slot.
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (needsScroll) {
                                            Modifier.heightIn(min = 180.dp, max = 300.dp)
                                        } else {
                                            Modifier.weight(1f)
                                        },
                                    )
                                    .padding(vertical = 4.dp),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = if (showLyrics) {
                                        Arrangement.spacedBy(6.dp)
                                    } else {
                                        Arrangement.Bottom
                                    },
                                ) {
                                    AnimatedVisibility(
                                        visible = playerState.isRemoteMirror && track != null,
                                    ) {
                                        RemoteMirrorBanner(
                                            deviceName = playerState.remoteDeviceName ?: strings.otherDeviceFallback,
                                            deviceType = playerState.remoteDeviceType,
                                            isRemotePlaying = playerState.isRemotePlaying,
                                            compact = compactLandscape,
                                            onTakeOver = onTakeOverRemotePlayback,
                                        )
                                    }
                                    if (showLyrics) {
                                        LyricsOverlay(
                                            lyricsResult = playerState.lyricsResult,
                                            isLoading = playerState.isLyricsLoading,
                                            positionMsFlow = positionMsFlow,
                                            onSeekToMs = onSeekToMs,
                                            circular = false,
                                            tintColor = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                        )
                                    }
                                    PlayerTrackMetaAboveSeekbar(
                                        track = track,
                                        artistAvatarUrl = artistAvatarUrl,
                                        totalAllTimePlays = currentTrackAllTimePlays,
                                        durationMs = playerState.durationMs,
                                        seekPreviewMs = seekPreviewMs,
                                        showRoomLockBadge = isGuestLocked,
                                        compact = compactLandscape || showLyrics,
                                        onOpenTrackStats = { track?.let(onOpenTrackStats) },
                                        onOpenAlbum = { track?.let(onOpenAlbum) },
                                        onOpenArtists = openTrackArtist,
                                    )
                                }

                                androidx.compose.animation.AnimatedVisibility(
                                    visible = isQueueOpen && activeCrate != null,
                                    enter = fadeIn(tween(180)) + scaleIn(
                                        initialScale = 0.96f,
                                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                                    ),
                                    exit = fadeOut(tween(140)) + scaleOut(
                                        targetScale = 0.97f,
                                        animationSpec = tween(140),
                                    ),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .zIndex(6f),
                                ) {
                                    activeCrate?.let { desktopCrate ->
                                        DesktopInlineQueueCard(
                                            crate = desktopCrate,
                                            tracks = playerState.queue,
                                            currentIndex = playerState.currentIndex,
                                            personalTopTrackIds = personalTopTrackIds,
                                            playStatsPeriod = playStatsPeriod,
                                            listeningStats = listeningStats,
                                            hapticsEnabled = hapticsEnabled,
                                            queueEditLocked = queueEditLocked,
                                            isShuffleEnabled = playerState.isShuffleEnabled,
                                            isReverseOrderEnabled = playerState.isReverseOrderEnabled,
                                            audioEnergyProvider = audioEnergyProvider,
                                            coverTint = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary,
                                            onSelectQueueIndex = onSelectQueueIndex,
                                            onMoveQueueTrack = onMoveQueueTrack,
                                            onRemoveQueueIndex = onRemoveQueueIndex,
                                            onOpenTrackMenu = onOpenQueueTrackMenu,
                                            onShuffleQueue = onShuffleQueue,
                                            onReverseQueue = onReverseQueue,
                                            onDismiss = onDismissQueue,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }

                        // Grouped metadata (non-desktop), seekbar, transport & audio controls
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(if (compactLandscape) 4.dp else 6.dp),
                        ) {
                            if (!desktopInlineMode) {
                                AnimatedVisibility(visible = playerState.isRemoteMirror && track != null) {
                                    RemoteMirrorBanner(
                                        deviceName = playerState.remoteDeviceName ?: strings.otherDeviceFallback,
                                        deviceType = playerState.remoteDeviceType,
                                        isRemotePlaying = playerState.isRemotePlaying,
                                        compact = compactLandscape,
                                        onTakeOver = onTakeOverRemotePlayback,
                                    )
                                }

                                PlayerTrackMetaAboveSeekbar(
                                    track = track,
                                    artistAvatarUrl = artistAvatarUrl,
                                    totalAllTimePlays = currentTrackAllTimePlays,
                                    durationMs = playerState.durationMs,
                                    seekPreviewMs = seekPreviewMs,
                                    showRoomLockBadge = isGuestLocked,
                                    compact = compactLandscape,
                                    onOpenTrackStats = { track?.let(onOpenTrackStats) },
                                    onOpenAlbum = { track?.let(onOpenAlbum) },
                                    onOpenArtists = openTrackArtist,
                                )
                            }

                            PlayerSeekSection(
                                track = track,
                                playerState = playerState,
                                positionMsFlow = positionMsFlow,
                                controlsLocked = playbackLocked,
                                hapticsEnabled = hapticsEnabled,
                                onSeekPreviewMsChanged = { seekPreviewMs = it },
                                onSeekToMs = onSeekToMs,
                            )

                            PlayerTransportRow(
                                track = track,
                                playerState = playerState,
                                isTrackLiked = isTrackLiked,
                                positionMsFlow = positionMsFlow,
                                hapticsEnabled = hapticsEnabled,
                                compact = compactLandscape,
                                playbackLocked = playbackLocked,
                                skipLocked = skipLocked,
                                onToggleDislike = onToggleDislike,
                                onPrev = onPrev,
                                onTogglePlayPause = onTogglePlayPause,
                                onNext = onNext,
                                onBeginHoldSeek = onBeginHoldSeek,
                                onStepHoldSeek = onStepHoldSeek,
                                onEndHoldSeek = onEndHoldSeek,
                                onHoldSeekDirectionChanged = { holdSeekDirectionState.intValue = it },
                                onSeekPreviewMsChanged = { seekPreviewMs = it },
                                onToggleLike = onToggleLike,
                                onFireworkBurst = onFireworkBurst,
                            )

                            if (uiActions.isDesktop) {
                                DesktopVolumeBar(
                                    volume = volume,
                                    compact = compactLandscape,
                                    onVolumeChange = onVolumeChange,
                                    onToggleMute = onToggleMute,
                                )
                            }

                            LandscapeUtilityRow(
                                track = track,
                                showLyrics = showLyrics,
                                repeatMode = playerState.repeatMode,
                                isShuffleEnabled = playerState.isShuffleEnabled,
                                isReverseOrderEnabled = playerState.isReverseOrderEnabled,
                                controlsLocked = queueEditLocked,
                                hapticsEnabled = hapticsEnabled,
                                compact = compactLandscape,
                                onOpenActions = { track?.let(onOpenTrackMenu) },
                                onToggleLyrics = onToggleLyrics,
                                onCycleRepeat = onCycleRepeat,
                                onSetRepeatMode = onSetRepeatMode,
                                onShuffleQueue = onShuffleQueue,
                                onReverseQueue = onReverseQueue,
                            )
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
                    .padding(bottom = bottomNavClearance),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TopQueueBar(
                    crate = activeCrate,
                    crateId = activeCrate?.id,
                    sourceHeader = sourceHeader,
                    currentIndex = playerState.currentIndex,
                    totalCount = playerState.queue.size,
                    upcoming = upcoming,
                    personalTopTrackIds = personalTopTrackIds,
                    playStatsPeriod = playStatsPeriod,
                    listeningStats = listeningStats,
                    isReverseOrderEnabled = playerState.isReverseOrderEnabled,
                    isShuffleEnabled = playerState.isShuffleEnabled,
                    hapticsEnabled = hapticsEnabled,
                    audioEnergyProvider = audioEnergyProvider,
                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                    onOpenTrackStats = onOpenTrackStats,
                    onOpenRoom = onOpenRoom,
                    roomState = roomState,
                    friendBadgeCount = friendBadgeCount,
                    upcomingLocked = skipLocked,
                    queueEditLocked = queueEditLocked,
                    onOpenSearch = onOpenSearch,
                    onSelectUpcomingIndex = onSelectQueueIndex,
                    onMoveQueueTrack = onMoveQueueTrack,
                    onExpand = expandQueueOrWave,
                    coverTint = colorScheme.primary,
                    compact = false,
                    headerHorizontalPadding = 16.dp,
                    edgeToEdgeStrip = true,
                    reserveEmptyStripSpace = true,
                    hideCapsule = hideTopQueueCapsule,
                    queueOpenFractionProvider = queueOpenFractionProvider,
                    onCapsuleBoundsChanged = onQueueCapsuleBoundsChanged,
                )

                AnimatedVisibility(
                    visible = playerState.isRemoteMirror && track != null,
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(6.dp))
                        RemoteMirrorBanner(
                            deviceName = playerState.remoteDeviceName ?: strings.otherDeviceFallback,
                            deviceType = playerState.remoteDeviceType,
                            isRemotePlaying = playerState.isRemotePlaying,
                            compact = false,
                            onTakeOver = onTakeOverRemotePlayback,
                        )
                    }
                }

                PlayerDeckStage(
                    track = track,
                    playerState = playerState,
                    positionMsFlow = positionMsFlow,
                    currentMedalStyle = currentMedalStyle,
                    totalAllTimePlays = currentTrackAllTimePlays,
                    tiltLightingEnabled = tiltLightingEnabled,
                    bpmDiscSpeedEnabled = bpmDiscSpeedEnabled,
                    playStatsPeriod = playStatsPeriod,
                    listeningStats = listeningStats,
                    audioEnergyProvider = audioEnergyProvider,
                    beatPulseProvider = beatPulseProvider,
                    rhythmProvider = rhythmProvider,
                    lastAnimatedSwapEpoch = lastAnimatedSwapEpoch,
                    onSwapEpochAnimated = onSwapEpochAnimated,
                    hapticsEnabled = hapticsEnabled,
                    showLyrics = showLyrics,
                    isMenuFlipping = isMenuFlipping,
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
                    onDeckCenterChanged = onDeckCenterChanged,
                    menuFlipProgressProvider = menuFlipProgressProvider,
                    swipeFractionState = swipeFractionState,
                    holdSeekDirectionProvider = { holdSeekDirectionState.intValue },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    PlayerTrackMetaAboveSeekbar(
                        track = track,
                        artistAvatarUrl = artistAvatarUrl,
                        totalAllTimePlays = currentTrackAllTimePlays,
                        durationMs = playerState.durationMs,
                        seekPreviewMs = seekPreviewMs,
                        showRoomLockBadge = isGuestLocked,
                        compact = false,
                        onOpenTrackStats = { track?.let(onOpenTrackStats) },
                        onOpenAlbum = { track?.let(onOpenAlbum) },
                        onOpenArtists = openTrackArtist,
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    PlayerSeekSection(
                        track = track,
                        playerState = playerState,
                        positionMsFlow = positionMsFlow,
                        controlsLocked = playbackLocked,
                        hapticsEnabled = hapticsEnabled,
                        onSeekPreviewMsChanged = { seekPreviewMs = it },
                        onSeekToMs = onSeekToMs,
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    PlayerTransportRow(
                        track = track,
                        playerState = playerState,
                        isTrackLiked = isTrackLiked,
                        positionMsFlow = positionMsFlow,
                        hapticsEnabled = hapticsEnabled,
                        compact = false,
                        playbackLocked = playbackLocked,
                        skipLocked = skipLocked,
                        onToggleDislike = onToggleDislike,
                        onPrev = onPrev,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext,
                        onBeginHoldSeek = onBeginHoldSeek,
                        onStepHoldSeek = onStepHoldSeek,
                        onEndHoldSeek = onEndHoldSeek,
                        onHoldSeekDirectionChanged = { holdSeekDirectionState.intValue = it },
                        onSeekPreviewMsChanged = { seekPreviewMs = it },
                        onToggleLike = onToggleLike,
                        onFireworkBurst = onFireworkBurst,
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

                    Spacer(modifier = Modifier.height(4.dp))
                }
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
    currentMedalStyle: DiscMedalStyle?,
    totalAllTimePlays: Int,
    tiltLightingEnabled: Boolean,
    bpmDiscSpeedEnabled: Boolean,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    audioEnergyProvider: () -> Float,
    beatPulseProvider: () -> Float,
    rhythmProvider: () -> AudioRhythmSnapshot,
    lastAnimatedSwapEpoch: Int,
    onSwapEpochAnimated: (Int) -> Unit,
    hapticsEnabled: Boolean,
    showLyrics: Boolean,
    isMenuFlipping: Boolean = false,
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
    onDeckCenterChanged: ((Offset) -> Unit)? = null,
    menuFlipProgressProvider: () -> Float = { 0f },
    swipeFractionState: MutableFloatState? = null,
    holdSeekDirectionProvider: () -> Int = { 0 },
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val uiActions = LocalPlatformUiActions.current
    val showDiscLyrics = showLyrics && !uiActions.isDesktop
    val lyricsDeckAlphaState = animateFloatAsState(
        targetValue = if (showDiscLyrics) 0.54f else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "deckLyricsAlpha",
    )
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val deckSize = minOf(maxWidth, maxHeight)
        val primaryColor = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary
        val secondaryColor = playerState.coverSecondaryArgb?.let(::Color) ?: colorScheme.secondary
        val nextPrimaryColor = playerState.nextCoverPrimaryArgb?.let(::Color) ?: primaryColor
        val nextSecondaryColor = playerState.nextCoverSecondaryArgb?.let(::Color) ?: nextPrimaryColor
        val prevPrimaryColor = playerState.prevCoverPrimaryArgb?.let(::Color) ?: primaryColor
        val prevSecondaryColor = playerState.prevCoverSecondaryArgb?.let(::Color) ?: prevPrimaryColor
        val popularIds = LocalPopularTrackIds.current
        val nextTrack = playerState.nextTrackIndex()?.let { playerState.queue.getOrNull(it) }
        val prevTrack = playerState.prevTrackIndex()?.let { playerState.queue.getOrNull(it) }
        val nextMedalStyle = nextTrack?.let {
            resolveDiscMedalStyle(
                isPopular = it.isPopular || popularIds.contains(it.id),
                isPersonalTop = false,
            )
        }
        val prevMedalStyle = prevTrack?.let {
            resolveDiscMedalStyle(
                isPopular = it.isPopular || popularIds.contains(it.id),
                isPersonalTop = false,
            )
        }
        val edgeBaseColor = androidx.compose.ui.graphics.lerp(colorScheme.surface, primaryColor, 0.28f)
        Box(
            modifier = Modifier
                .size(deckSize)
                .onGloballyPositioned { coords ->
                    onDeckCenterChanged?.invoke(coords.boundsInRoot().center)
                },
            contentAlignment = Alignment.Center,
        ) {
            OrbitalSpectrumHalo(
                isPlaying = playerState.isVisuallyPlaying,
                visible = !showDiscLyrics,
                rhythmProvider = rhythmProvider,
                primaryColor = primaryColor,
                secondaryColor = secondaryColor,
                isDark = deckColors.isDark,
                coverWhiteness = playerState.coverWhiteness,
                menuFlipProgressProvider = menuFlipProgressProvider,
                modifier = Modifier.fillMaxSize(),
            )
            // Extruded 3D cylindrical rim wall + floor shadow rendered behind the vertical tilting platter
            Canvas(modifier = Modifier.fillMaxSize()) {
                val p = menuFlipProgressProvider().coerceIn(0f, 1f)
                if (p <= 0.001f || p > 0.52f) return@Canvas
                val discFrac = (p / 0.5f).coerceIn(0f, 1f)
                val theta = discFrac * (PI.toFloat() * 0.5f)
                val sinT = sin(theta)
                val cosT = cos(theta)
                val edgeAlpha = if (p <= 0.48f) 1f else ((0.52f - p) / 0.04f).coerceIn(0f, 1f)
                val s = 1f - 0.06f * sinT
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val r = minOf(size.width, size.height) * 0.475f * s
                val thicknessPx = (r * 0.074f).coerceIn(8.dp.toPx(), 14.dp.toPx())
                val halfT = thicknessPx * 0.5f
                val edgeShift = halfT * sinT
                val ry = (r * cosT).coerceAtLeast(0.5f)
                val backCy = cy - edgeShift
                val frontCy = cy + edgeShift

                // Dynamic floor shadow under the vertically tilting disc
                val shadowH = maxOf(ry * 0.45f, thicknessPx * 0.9f)
                drawOval(
                    color = Color.Black.copy(alpha = 0.28f * sinT * edgeAlpha),
                    topLeft = Offset(cx - r * 0.96f, cy + maxOf(ry, halfT) * 0.94f),
                    size = Size(r * 1.92f, shadowH),
                )

                // Darkened back face disc silhouette visible at steeper tilt angles
                drawOval(
                    color = edgeBaseColor.copy(alpha = 0.68f * edgeAlpha),
                    topLeft = Offset(cx - r, backCy - ry),
                    size = Size(r * 2f, ry * 2f),
                )

                // Extruded cylindrical platter wall connecting back and front lower arcs
                val rimPath = Path().apply {
                    moveTo(cx + r, backCy)
                    arcTo(
                        rect = Rect(cx - r, backCy - ry, cx + r, backCy + ry),
                        startAngleDegrees = 0f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = false,
                    )
                    lineTo(cx - r, frontCy)
                    arcTo(
                        rect = Rect(cx - r, frontCy - ry, cx + r, frontCy + ry),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = -180f,
                        forceMoveTo = false,
                    )
                    close()
                }
                val rimBrush = if (currentMedalStyle != null) {
                    medalMetallicBrush(
                        style = currentMedalStyle,
                        start = Offset(cx - r, 0f),
                        end = Offset(cx + r, 0f),
                    )
                } else {
                    Brush.horizontalGradient(
                        0.00f to Color.White.copy(alpha = 0.88f * edgeAlpha),
                        0.26f to primaryColor.copy(alpha = 0.74f * edgeAlpha),
                        0.52f to secondaryColor.copy(alpha = 0.82f * edgeAlpha),
                        0.78f to primaryColor.copy(alpha = 0.68f * edgeAlpha),
                        1.00f to Color.White.copy(alpha = 0.85f * edgeAlpha),
                        startX = cx - r,
                        endX = cx + r,
                    )
                }
                drawPath(path = rimPath, brush = rimBrush)
                drawPath(
                    path = rimPath,
                    color = Color.Black.copy(alpha = 0.18f * edgeAlpha),
                    style = Stroke(width = 1.dp.toPx()),
                )

                // Specular rim ridge along the visible horizontal glass/metal edge
                if (sinT > 0.25f) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.54f * sinT * edgeAlpha),
                        start = Offset(cx - r * 0.94f, cy),
                        end = Offset(cx + r * 0.94f, cy),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            val deckAnimationsActive = LocalPlatterAnimationsActive.current && !showDiscLyrics
            var lastWheelSeekAtMs by remember { mutableStateOf(0L) }
            var wheelAccumTargetMs by remember { mutableStateOf(0L) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = menuFlipProgressProvider().coerceIn(0f, 1f)
                        if (p > 0.0005f) {
                            cameraDistance = 16f * this.density
                            val discFrac = (p / 0.5f).coerceIn(0f, 1f)
                            val theta = discFrac * (PI.toFloat() * 0.5f)
                            val sinT = sin(theta)
                            val s = 1f - 0.06f * sinT
                            val r = minOf(size.width, size.height) * 0.475f * s
                            val halfT = (r * 0.074f).coerceIn(8.dp.toPx(), 14.dp.toPx()) * 0.5f
                            translationY = -halfT * sinT
                            rotationX = discFrac * 90f
                            scaleX = s
                            scaleY = s
                            alpha = if (p >= 0.5f) 0f else ((0.5f - p) / 0.05f).coerceIn(0f, 1f)
                        }
                    },
            ) {
                CompositionLocalProvider(LocalPlatterAnimationsActive provides deckAnimationsActive) {
                    TurntableDeck(
                        coverUrl = track?.coverUrl(600),
                        previousCoverUrl = playerState.previousCoverUrl,
                        nextCoverUrl = playerState.nextCoverUrl,
                        prevQueueCoverUrl = playerState.prevQueueCoverUrl,
                        recordSwapDirection = playerState.recordSwapDirection,
                        accentColor = primaryColor,
                        secondaryAccentColor = secondaryColor,
                        coverWhiteness = playerState.coverWhiteness,
                        nextAccentColor = nextPrimaryColor,
                        nextSecondaryAccentColor = nextSecondaryColor,
                        nextCoverWhiteness = playerState.nextCoverWhiteness,
                        nextMedalStyle = nextMedalStyle,
                        nextEngravingArtist = nextTrack?.artists.orEmpty(),
                        nextEngravingTitle = nextTrack?.title.orEmpty(),
                        nextEngravingPlayCount = nextTrack?.playCount ?: 0,
                        prevQueueAccentColor = prevPrimaryColor,
                        prevQueueSecondaryAccentColor = prevSecondaryColor,
                        prevQueueCoverWhiteness = playerState.prevCoverWhiteness,
                        prevQueueMedalStyle = prevMedalStyle,
                        prevQueueEngravingArtist = prevTrack?.artists.orEmpty(),
                        prevQueueEngravingTitle = prevTrack?.title.orEmpty(),
                        prevQueueEngravingPlayCount = prevTrack?.playCount ?: 0,
                        isPlaying = playerState.isVisuallyPlaying && !showDiscLyrics,
                        isTonearmOnRecord = playerState.isVisuallyTonearmOnRecord,
                        medalStyle = currentMedalStyle,
                        engravingArtist = track?.artists.orEmpty(),
                        engravingTitle = track?.title.orEmpty(),
                        engravingPlayCount = totalAllTimePlays,
                        tiltLightingEnabled = tiltLightingEnabled,
                        bpmDiscSpeedEnabled = bpmDiscSpeedEnabled,
                        audioEnergyProvider = audioEnergyProvider,
                        rhythmProvider = rhythmProvider,
                        durationMs = playerState.durationMs,
                        positionMsProvider = { positionMsFlow.value },
                        recordSwapEpoch = playerState.recordSwapEpoch,
                        lastAnimatedSwapEpoch = lastAnimatedSwapEpoch,
                        onSwapEpochAnimated = onSwapEpochAnimated,
                        hapticsEnabled = hapticsEnabled,
                        onBeginScrub = onBeginScrub,
                        onScrubPosition = onScrubPosition,
                        onEndScrub = onEndScrub,
                        onScrubVelocity = onScrubVelocity,
                        onCommitLiveSwipeNext = onCommitLiveSwipeNext,
                        onCommitLiveSwipePrev = onCommitLiveSwipePrev,
                        swipeFractionState = swipeFractionState,
                        holdSeekDirectionProvider = holdSeekDirectionProvider,
                        onWheelSeekDeltaMs = if (uiActions.isDesktop && !controlsLocked && playerState.durationMs > 0L) {
                            { deltaMs ->
                                val now = System.currentTimeMillis()
                                val base = if (now - lastWheelSeekAtMs <= 300L) wheelAccumTargetMs else positionMsFlow.value
                                val nextTarget = (base + deltaMs).coerceIn(0L, playerState.durationMs)
                                lastWheelSeekAtMs = now
                                wheelAccumTargetMs = nextTarget
                                onSeekToMs(nextTarget)
                            }
                        } else {
                            null
                        },
                        hasNextTrack = !skipLocked && playerState.hasNextTrack,
                        hasPrevTrack = !skipLocked && playerState.hasPrevTrack,
                        controlsLocked = controlsLocked,
                        skipLocked = skipLocked,
                        freezeDiscEffectsProvider = { showDiscLyrics || isMenuFlipping || menuFlipProgressProvider() > 0.001f },
                        onCenterCoverClick = onCenterCoverClick,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (showDiscLyrics && supportsAmbientImageBlur()) {
                                    Modifier.blur(8.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                                } else {
                                    Modifier
                                },
                            )
                            .graphicsLayer {
                                alpha = lyricsDeckAlphaState.value
                            },
                    )
                }

                // Subtle directional dimming on the tilting platter surface away from overhead light
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val p = menuFlipProgressProvider().coerceIn(0f, 1f)
                    if (p <= 0.001f || p >= 0.5f) return@Canvas
                    val discFrac = (p / 0.5f).coerceIn(0f, 1f)
                    val sinT = sin(discFrac * (PI.toFloat() * 0.5f))
                    val r = minOf(size.width, size.height) * 0.475f
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.22f * sinT),
                        radius = r,
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                    )
                }
            }

            AnimatedVisibility(
                visible = showDiscLyrics,
                enter = fadeIn(tween(220)) + scaleIn(
                    initialScale = 0.92f,
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 380f),
                ),
                exit = fadeOut(tween(170)) + scaleOut(
                    targetScale = 0.94f,
                    animationSpec = tween(170),
                ),
            ) {
                LyricsOverlay(
                    lyricsResult = playerState.lyricsResult,
                    isLoading = playerState.isLyricsLoading,
                    positionMsFlow = positionMsFlow,
                    onSeekToMs = onSeekToMs,
                    circular = true,
                    tintColor = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary,
                    modifier = Modifier.size(deckSize * 0.91f),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerTrackMetaAboveSeekbar(
    track: Track?,
    artistAvatarUrl: String?,
    totalAllTimePlays: Int,
    durationMs: Long,
    seekPreviewMs: Long? = null,
    showRoomLockBadge: Boolean,
    compact: Boolean,
    onOpenTrackStats: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenArtists: (List<ArtistRef>) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val refs = track?.artistRefs.orEmpty()
    val avatarSize = if (compact) 32.dp else 38.dp

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (track != null) {
                    val isFcTrack = LocalIsFckCensorTrack.current(track.id)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenTrackStats)
                                .padding(vertical = 1.dp, horizontal = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(if (compact) 11.dp else 13.dp),
                            )
                            Text(
                                text = totalAllTimePlays.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (isFcTrack) {
                            FckCensorBadge(compact = compact)
                        }
                    }
                }
                Text(
                    text = track?.title ?: strings.chooseTrack,
                    fontSize = if (compact) 16.5.sp else 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onBackground,
                    maxLines = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !track?.albumId.isNullOrBlank()) { onOpenAlbum() }
                        .basicMarquee(iterations = if (LocalPlatterAnimationsActive.current) Int.MAX_VALUE else 0),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(enabled = refs.isNotEmpty()) { onOpenArtists(refs) }
                    .padding(start = 4.dp),
            ) {
                Text(
                    text = track?.artists ?: strings.openCollectionOrWave,
                    fontSize = if (compact) 12.sp else 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onBackground.copy(alpha = 0.88f),
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .widthIn(max = if (compact) 108.dp else 136.dp)
                        .basicMarquee(iterations = if (LocalPlatterAnimationsActive.current) Int.MAX_VALUE else 0),
                )
                Box(
                    modifier = Modifier
                        .size(avatarSize)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!artistAvatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = artistAvatarUrl,
                            contentDescription = track?.artists,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(avatarSize * 0.56f),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (compact) 2.dp else 4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showRoomLockBadge) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = strings.roomGuestControlledBadge,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            val activePreviewMs = seekPreviewMs
            if (activePreviewMs != null && durationMs > 0L) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = colorScheme.primary, fontWeight = FontWeight.SemiBold)) {
                            append(formatDurationMs(activePreviewMs))
                        }
                        append(" / ")
                        append(formatDurationMs(durationMs))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            } else {
                Text(
                    text = formatDurationMs(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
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
    controlsLocked: Boolean,
    hapticsEnabled: Boolean,
    onSeekPreviewMsChanged: (Long?) -> Unit = {},
    onSeekToMs: (Long) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val uiActions = LocalPlatformUiActions.current
    val livePositionState = positionMsFlow.collectAsStateWithLifecycle()
    val durationMs = playerState.durationMs.takeIf { it > 0L } ?: track?.durationMs ?: 0L
    val enabled = !controlsLocked && track != null && durationMs > 0L

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestOnSeek by rememberUpdatedState(onSeekToMs)
    val latestOnPreview by rememberUpdatedState(onSeekPreviewMsChanged)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .pointerInput(enabled, durationMs) {
                if (!enabled || durationMs <= 0L) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var frac = (down.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    isDragging = true
                    latestOnPreview((frac * durationMs).roundToLong())
                    if (latestHaptics) {
                        uiActions.triggerHaptic(PlatterHaptic.TICK)
                    }
                    try {
                        dragFraction = frac
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            dragFraction = frac
                            val curDur = latestDurationMs
                            if (curDur > 0L) {
                                latestOnPreview((frac * curDur).roundToLong())
                            }
                            change.consume()
                        }
                        val dur = latestDurationMs
                        if (dur > 0L) {
                            latestOnSeek((frac * dur).roundToLong())
                        }
                    } finally {
                        isDragging = false
                        latestOnPreview(null)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val liveAccentProvider = com.platter.music.ui.theme.LocalPlatterLiveAccentProvider.current
        Canvas(modifier = Modifier.fillMaxSize()) {
            val resolvedPosMs = livePositionState.value
            val fraction = when {
                isDragging -> dragFraction
                durationMs > 0L -> (resolvedPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                else -> 0f
            }
            val barH = if (isDragging) 9.dp.toPx() else 6.5.dp.toPx()
            val yTop = (size.height - barH) * 0.5f
            val corner = CornerRadius(barH * 0.5f, barH * 0.5f)
            val fillW = (size.width * fraction).coerceIn(0f, size.width)
            val live = liveAccentProvider?.invoke()
            val trackBgColor = if (live != null) {
                androidx.compose.ui.graphics.lerp(Color(0xFF14161A), Color(0xFFF6F7FA), live.darkMix)
            } else {
                colorScheme.onSurface
            }
            val barPrimary = live?.primary ?: colorScheme.primary

            drawRoundRect(
                color = trackBgColor.copy(alpha = 0.20f),
                topLeft = Offset(0f, yTop),
                size = Size(size.width, barH),
                cornerRadius = corner,
            )
            if (fillW > 0f) {
                drawRoundRect(
                    color = barPrimary,
                    topLeft = Offset(0f, yTop),
                    size = Size(fillW, barH),
                    cornerRadius = corner,
                )
            }
        }
    }
}

@Composable
private fun PlayerCurrentTimeLabel(
    positionMsFlow: StateFlow<Long>,
) {
    val secFlow = remember(positionMsFlow) {
        positionMsFlow.map { it / 1000L }.distinctUntilChanged()
    }
    val posSec by secFlow.collectAsStateWithLifecycle(initialValue = positionMsFlow.value / 1000L)
    Text(
        text = formatDurationMs(posSec * 1000L),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
}

@Composable
private fun PlayerTransportRow(
    track: Track?,
    playerState: PlayerState,
    isTrackLiked: Boolean,
    positionMsFlow: StateFlow<Long>,
    hapticsEnabled: Boolean,
    compact: Boolean,
    playbackLocked: Boolean,
    skipLocked: Boolean,
    onToggleDislike: () -> Unit,
    onPrev: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onBeginHoldSeek: () -> Boolean = { false },
    onStepHoldSeek: (Long) -> Long = { 0L },
    onEndHoldSeek: () -> Unit = {},
    onHoldSeekDirectionChanged: (Int) -> Unit = {},
    onSeekPreviewMsChanged: (Long?) -> Unit = {},
    onToggleLike: () -> Unit,
    onFireworkBurst: (isLike: Boolean) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val reactionBtnSize = if (compact) 42.dp else 48.dp
    val reactionIconSize = if (compact) 21.dp else 24.dp
    val sideBtnSize = if (compact) 44.dp else 52.dp
    val skipIconSize = if (compact) 24.dp else 28.dp
    val playSize = if (compact) 60.dp else 70.dp
    val playIconSize = if (compact) 24.dp else 28.dp
    val canInteract = track != null && !track.id.startsWith("local_")
    val isDisliked = track?.isDisliked == true
    val glassTint = colorScheme.primary

    val playInteraction = remember { MutableInteractionSource() }
    val playPressed by playInteraction.collectIsPressedAsState()
    val playScale by animateFloatAsState(
        targetValue = if (playPressed && !playbackLocked) 0.91f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "playPressScale",
    )
    val playShape = CircleShape
    val playRimBrush = remember(deckColors.isDark) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (deckColors.isDark) 0.38f else 0.68f),
            1f to Color.White.copy(alpha = 0.06f),
        )
    }
    val liveAccentProvider = com.platter.music.ui.theme.LocalPlatterLiveAccentProvider.current
    val playSheenCache = remember { PlaySheenBrushCache() }
    val playGlyphColor = if (deckColors.isDark) Color.White else colorScheme.onPrimary

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (compact) 2.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Box(
                modifier = Modifier
                    .size(reactionBtnSize)
                    .graphicsLayer { alpha = if (canInteract) 1f else 0.38f }
                    .liquidGlass(
                        cornerRadius = reactionBtnSize / 2,
                        isDark = deckColors.isDark,
                        tint = if (isDisliked) colorScheme.error else glassTint,
                        useContentBackdrop = false,
                        blurRadius = 0.dp,
                        refractionThickness = 14.dp,
                        dispersion = 4.2f,
                        shapeOverride = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                HoldReactionButton(
                    isActive = isDisliked,
                    enabled = canInteract,
                    hapticsEnabled = hapticsEnabled,
                    activeColor = colorScheme.error,
                    inactiveColor = colorScheme.onSurfaceVariant,
                    size = reactionBtnSize,
                    celebrateOnComplete = false,
                    onTriggered = onToggleDislike,
                    onBurst = {},
                ) { tint ->
                    CrossedHeartIcon(
                        isDisliked = isDisliked,
                        tint = tint,
                        modifier = Modifier.size(reactionIconSize),
                    )
                }
            }

            HoldSeekSkipButton(
                direction = -1,
                size = sideBtnSize,
                enabled = !skipLocked && track != null,
                tint = glassTint,
                hapticsEnabled = hapticsEnabled,
                onTap = {
                    if (hapticsEnabled) uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                    onPrev()
                },
                onBeginHoldSeek = onBeginHoldSeek,
                onStepHoldSeek = onStepHoldSeek,
                onEndHoldSeek = onEndHoldSeek,
                onHoldSeekDirectionChanged = onHoldSeekDirectionChanged,
                onHoldPreviewMsChanged = onSeekPreviewMsChanged,
            ) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    contentDescription = strings.prevTrackDesc,
                    tint = if (!skipLocked && track != null) {
                        androidx.compose.ui.graphics.lerp(colorScheme.onSurface, colorScheme.primary, 0.24f)
                    } else {
                        colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    },
                    modifier = Modifier.size(skipIconSize),
                )
            }

            Box(
                modifier = Modifier
                    .size(playSize)
                    .graphicsLayer {
                        scaleX = playScale
                        scaleY = playScale
                        alpha = if (playbackLocked) 0.42f else 1f
                    }
                    .liquidGlass(
                        cornerRadius = playSize / 2,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary,
                        strong = true,
                        useContentBackdrop = false,
                        blurRadius = 0.dp,
                        refractionThickness = 22.dp,
                        dispersion = 4.8f,
                        glareFactor = 0.36f,
                        shapeOverride = playShape,
                    )
                    .border(border = BorderStroke(1.dp, playRimBrush), shape = playShape)
                    .clickable(
                        interactionSource = playInteraction,
                        indication = null,
                        enabled = !playbackLocked,
                        role = Role.Button,
                        onClick = {
                            if (hapticsEnabled) uiActions.triggerHaptic(PlatterHaptic.MEDIUM_CLICK)
                            onTogglePlayPause()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val fallbackPrimary = colorScheme.primary
                val fallbackIsDark = deckColors.isDark
                Canvas(modifier = Modifier.matchParentSize()) {
                    val live = liveAccentProvider?.invoke()
                    val brush = playSheenCache.resolve(
                        primary = live?.primary ?: fallbackPrimary,
                        darkMix = live?.darkMix ?: if (fallbackIsDark) 1f else 0f,
                        size = size,
                    )
                    when (val outline = playShape.createOutline(size, layoutDirection, this)) {
                        is androidx.compose.ui.graphics.Outline.Rectangle ->
                            drawRect(brush = brush)
                        is androidx.compose.ui.graphics.Outline.Rounded ->
                            drawRoundRect(
                                brush = brush,
                                topLeft = Offset(outline.roundRect.left, outline.roundRect.top),
                                size = Size(outline.roundRect.width, outline.roundRect.height),
                                cornerRadius = outline.roundRect.topLeftCornerRadius,
                            )
                        is androidx.compose.ui.graphics.Outline.Generic ->
                            drawPath(path = outline.path, brush = brush)
                    }
                }
                if (playerState.isBuffering && !playerState.isPlaying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(playIconSize * 0.85f),
                        color = playGlyphColor,
                        strokeWidth = 2.6.dp,
                    )
                } else {
                    AnimatedContent(
                        targetState = playerState.isPlaying,
                        transitionSpec = {
                            (fadeIn(tween(160)) + scaleIn(initialScale = 0.78f, animationSpec = tween(160)))
                                .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 0.78f, animationSpec = tween(120)))
                        },
                        label = "playGlyphMorph",
                    ) { playing ->
                        Canvas(modifier = Modifier.size(playIconSize)) {
                            val w = size.width
                            val h = size.height
                            if (playing) {
                                val barW = w * 0.24f
                                val barH = h * 0.82f
                                val topY = (h - barH) * 0.5f
                                val gap = w * 0.22f
                                val leftX = (w - barW * 2f - gap) * 0.5f
                                val cr = CornerRadius(barW * 0.48f, barW * 0.48f)
                                drawRoundRect(
                                    color = playGlyphColor,
                                    topLeft = Offset(leftX, topY),
                                    size = Size(barW, barH),
                                    cornerRadius = cr,
                                )
                                drawRoundRect(
                                    color = playGlyphColor,
                                    topLeft = Offset(leftX + barW + gap, topY),
                                    size = Size(barW, barH),
                                    cornerRadius = cr,
                                )
                            } else {
                                // Optically centered rounded-vertex Play triangle
                                val left = w * 0.22f
                                val right = w * 0.86f
                                val top = h * 0.14f
                                val bottom = h * 0.86f
                                val midY = h * 0.50f
                                val path = Path().apply {
                                    moveTo(left + w * 0.08f, top)
                                    lineTo(right - w * 0.05f, midY - h * 0.04f)
                                    quadraticTo(right + w * 0.02f, midY, right - w * 0.05f, midY + h * 0.04f)
                                    lineTo(left + w * 0.08f, bottom)
                                    quadraticTo(left, bottom + h * 0.02f, left, bottom - h * 0.08f)
                                    lineTo(left, top + h * 0.08f)
                                    quadraticTo(left, top - h * 0.02f, left + w * 0.08f, top)
                                    close()
                                }
                                drawPath(path = path, color = playGlyphColor)
                            }
                        }
                    }
                }
            }

            HoldSeekSkipButton(
                direction = 1,
                size = sideBtnSize,
                enabled = !skipLocked && playerState.hasNextTrack,
                tint = glassTint,
                hapticsEnabled = hapticsEnabled,
                onTap = {
                    if (hapticsEnabled) uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                    onNext()
                },
                onBeginHoldSeek = onBeginHoldSeek,
                onStepHoldSeek = onStepHoldSeek,
                onEndHoldSeek = onEndHoldSeek,
                onHoldSeekDirectionChanged = onHoldSeekDirectionChanged,
                onHoldPreviewMsChanged = onSeekPreviewMsChanged,
            ) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = strings.nextTrackDesc,
                    tint = if (!skipLocked && playerState.hasNextTrack) {
                        androidx.compose.ui.graphics.lerp(colorScheme.onSurface, colorScheme.primary, 0.24f)
                    } else {
                        colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    },
                    modifier = Modifier.size(skipIconSize),
                )
            }

            Box(
                modifier = Modifier
                    .size(reactionBtnSize)
                    .graphicsLayer { alpha = if (canInteract) 1f else 0.38f }
                    .liquidGlass(
                        cornerRadius = reactionBtnSize / 2,
                        isDark = deckColors.isDark,
                        tint = if (isTrackLiked) LikedPink else glassTint,
                        useContentBackdrop = false,
                        blurRadius = 0.dp,
                        refractionThickness = 14.dp,
                        dispersion = 4.2f,
                        shapeOverride = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                HoldReactionButton(
                    isActive = isTrackLiked,
                    enabled = canInteract,
                    hapticsEnabled = hapticsEnabled,
                    activeColor = LikedPink,
                    inactiveColor = colorScheme.onSurface,
                    size = reactionBtnSize,
                    celebrateOnComplete = !isTrackLiked,
                    onTriggered = onToggleLike,
                    onBurst = { onFireworkBurst(true) },
                ) { tint ->
                    Icon(
                        imageVector = if (isTrackLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = strings.likeDesc,
                        tint = tint,
                        modifier = Modifier.size(reactionIconSize),
                    )
                }
            }
        }

        PlayerCurrentTimeLabel(
            positionMsFlow = positionMsFlow,
        )
    }
}

@Composable
private fun HoldSeekSkipButton(
    direction: Int,
    size: Dp,
    enabled: Boolean,
    tint: Color,
    hapticsEnabled: Boolean,
    onTap: () -> Unit,
    onBeginHoldSeek: () -> Boolean,
    onStepHoldSeek: (Long) -> Long,
    onEndHoldSeek: () -> Unit,
    onHoldSeekDirectionChanged: (Int) -> Unit,
    onHoldPreviewMsChanged: (Long?) -> Unit,
    content: @Composable () -> Unit,
) {
    val deckColors = LocalPlatterDeckColors.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnBegin by rememberUpdatedState(onBeginHoldSeek)
    val latestOnStep by rememberUpdatedState(onStepHoldSeek)
    val latestOnEnd by rememberUpdatedState(onEndHoldSeek)
    val latestOnHoldDir by rememberUpdatedState(onHoldSeekDirectionChanged)
    val latestOnHoldPreview by rememberUpdatedState(onHoldPreviewMsChanged)
    val isWindowFocused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "skipBtnScale",
    )

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.42f
            }
            .liquidGlass(
                cornerRadius = size / 2,
                isDark = deckColors.isDark,
                tint = tint,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                refractionThickness = 14.dp,
                dispersion = 4.0f,
                shapeOverride = CircleShape,
            )
            .pointerInput(enabled, direction, isWindowFocused) {
                if (!enabled || !isWindowFocused) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    var holdStarted = false
                    var holdLoopJob: Job? = null
                    try {
                        var cancelled = false
                        var releasedEarly = false
                        val wPx = this.size.width.toFloat()
                        val hPx = this.size.height.toFloat()
                        val sloppyMargin = 16.dp.toPx()
                        val waitRes = withTimeoutOrNull(260L) {
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                val outside = ch.position.x < -sloppyMargin ||
                                    ch.position.y < -sloppyMargin ||
                                    ch.position.x > wPx + sloppyMargin ||
                                    ch.position.y > hPx + sloppyMargin
                                if (outside) {
                                    cancelled = true
                                    break
                                }
                                if (!ch.pressed) {
                                    releasedEarly = true
                                    ch.consume()
                                    break
                                }
                            }
                        }
                        if (waitRes == null && !cancelled && !releasedEarly) {
                            holdStarted = latestOnBegin()
                            if (holdStarted) {
                                down.consume()
                                latestOnHoldDir(direction)
                                latestOnHoldPreview(latestOnStep(0L))
                                if (hapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                holdLoopJob = scope.launch {
                                    while (true) {
                                        val nextPos = latestOnStep(direction * 240L)
                                        latestOnHoldPreview(nextPos)
                                        delay(40L)
                                    }
                                }
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    ch.consume()
                                    if (!ch.pressed) break
                                }
                            } else {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) {
                                        latestOnTap()
                                        break
                                    }
                                }
                            }
                        } else if (releasedEarly && !cancelled) {
                            latestOnTap()
                        }
                    } finally {
                        holdLoopJob?.cancel()
                        if (holdStarted) {
                            latestOnHoldDir(0)
                            latestOnEnd()
                            latestOnHoldPreview(null)
                        }
                        isPressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun LandscapeUtilityRow(
    track: Track?,
    showLyrics: Boolean,
    repeatMode: RepeatMode,
    isShuffleEnabled: Boolean,
    isReverseOrderEnabled: Boolean,
    controlsLocked: Boolean,
    hapticsEnabled: Boolean,
    compact: Boolean,
    onOpenActions: () -> Unit,
    onToggleLyrics: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetRepeatMode: (RepeatMode) -> Unit,
    onShuffleQueue: () -> Unit,
    onReverseQueue: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val btnSize = if (compact) 34.dp else 38.dp
    val iconSize = if (compact) 17.dp else 19.dp
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassCircleButton(
            onClick = onToggleLyrics,
            size = btnSize,
            tint = if (showLyrics) colorScheme.primary else Color.Transparent,
            useContentBackdrop = false,
        ) {
            Icon(
                Icons.Rounded.Lyrics,
                contentDescription = strings.lyricsDesc,
                tint = if (showLyrics) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(iconSize),
            )
        }
        GlassCircleButton(
            onClick = onOpenActions,
            enabled = track != null,
            size = btnSize,
            useContentBackdrop = false,
        ) {
            Icon(
                Icons.Rounded.MoreHoriz,
                contentDescription = strings.trackActionsDesc,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(iconSize),
            )
        }
        RepeatHoldContainer(
            repeatMode = repeatMode,
            isShuffleEnabled = isShuffleEnabled,
            isReverseOrderEnabled = isReverseOrderEnabled,
            enabled = !controlsLocked,
            hapticsEnabled = hapticsEnabled,
            onCycleRepeat = onCycleRepeat,
            onSetRepeatMode = onSetRepeatMode,
            onShuffleQueue = onShuffleQueue,
            onReverseQueue = onReverseQueue,
            popupAbove = true,
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .size(btnSize)
                    .liquidGlass(
                        cornerRadius = btnSize / 2,
                        isDark = LocalPlatterDeckColors.current.isDark,
                        tint = if (repeatMode != RepeatMode.OFF) colorScheme.primary else Color.Transparent,
                        useContentBackdrop = false,
                        blurRadius = 0.dp,
                        refractionThickness = 14.dp,
                        dispersion = 4.0f,
                        shapeOverride = CircleShape,
                    ),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = strings.repeatOnDesc,
                        tint = if (repeatMode != RepeatMode.OFF) colorScheme.primary else colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(iconSize),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopQueueBar(
    crate: Crate?,
    crateId: String? = null,
    sourceHeader: String,
    currentIndex: Int,
    totalCount: Int,
    upcoming: List<Pair<Int, Track>>,
    personalTopTrackIds: Set<String>,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    isReverseOrderEnabled: Boolean = false,
    isShuffleEnabled: Boolean = false,
    hapticsEnabled: Boolean,
    audioEnergyProvider: () -> Float,
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    onOpenRoom: () -> Unit,
    roomState: ListeningRoomState,
    friendBadgeCount: Int = 0,
    upcomingLocked: Boolean,
    queueEditLocked: Boolean,
    onOpenSearch: () -> Unit,
    onSelectUpcomingIndex: (Int) -> Unit,
    onMoveQueueTrack: (Int, Int) -> Unit,
    onExpand: () -> Unit,
    coverTint: Color = Color.Transparent,
    compact: Boolean = false,
    headerHorizontalPadding: Dp = 0.dp,
    edgeToEdgeStrip: Boolean = true,
    reserveEmptyStripSpace: Boolean = false,
    hideCapsule: Boolean = false,
    queueOpenFractionProvider: () -> Float = { 0f },
    onCapsuleBoundsChanged: ((Rect) -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val animationsActive = LocalPlatterAnimationsActive.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val barHeight = if (compact) 38.dp else 44.dp
    val defaultStripHeightPx = with(density) {
        if (compact) (13.sp.toDp() + 5.dp + 3.dp + 46.dp).roundToPx()
        else (14.sp.toDp() + 6.dp + 4.dp + 62.dp).roundToPx()
    }
    var measuredStripHeightPx by remember { mutableIntStateOf(0) }
    val reservedStripHeightDp = with(density) {
        maxOf(defaultStripHeightPx, measuredStripHeightPx).toDp()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (compact) 0.dp else 2.dp, bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = headerHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassCircleButton(
                onClick = onOpenRoom,
                size = barHeight,
                tint = if (roomState.isActive) colorScheme.primary else coverTint,
                useContentBackdrop = false,
                modifier = Modifier.graphicsLayer {
                    alpha = (1f - queueOpenFractionProvider() * 4.5f).coerceIn(0f, 1f)
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Groups,
                        contentDescription = strings.roomTitle,
                        tint = if (roomState.isActive) {
                            colorScheme.primary
                        } else {
                            androidx.compose.ui.graphics.lerp(colorScheme.onBackground, colorScheme.primary, 0.28f)
                        },
                        modifier = Modifier.size(if (compact) 19.dp else 21.dp),
                    )
                    if ((roomState.isActive && roomState.onlineCount > 1) || friendBadgeCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(1.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colorScheme.primary),
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(barHeight)
                    .onGloballyPositioned { coords ->
                        onCapsuleBoundsChanged?.invoke(coords.boundsInRoot())
                    }
                    .graphicsLayer {
                        val qFrac = queueOpenFractionProvider()
                        alpha = if (hideCapsule && qFrac > 0.001f) {
                            (1f - qFrac * 8f).coerceIn(0f, 1f)
                        } else {
                            1f
                        }
                    }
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
                    .clickable(enabled = !hideCapsule) { onExpand() },
                shape = CircleShape,
                color = Color.Transparent,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (crate != null) sourceHeader else strings.startMyWaveCta,
                            fontSize = if (compact) 11.sp else 12.sp,
                            lineHeight = if (compact) 12.5.sp else 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .basicMarquee(iterations = if (animationsActive) Int.MAX_VALUE else 0),
                        )
                        val modeSuffix = when {
                            isReverseOrderEnabled -> " · ${strings.reverseOrderBadge}"
                            isShuffleEnabled -> " · ${strings.shuffleOrderBadge}"
                            else -> ""
                        }
                        Text(
                            text = if (crate != null && totalCount > 0) {
                                strings.queuePositionSubline(currentIndex, totalCount) + modeSuffix
                            } else {
                                strings.tapToEnableRecs
                            },
                            fontSize = if (compact) 9.5.sp else 10.sp,
                            lineHeight = if (compact) 10.5.sp else 11.5.sp,
                            color = if (isReverseOrderEnabled || isShuffleEnabled) {
                                colorScheme.primary
                            } else {
                                colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            GlassCircleButton(
                onClick = onOpenSearch,
                size = barHeight,
                tint = coverTint,
                useContentBackdrop = false,
                modifier = Modifier.graphicsLayer {
                    alpha = (1f - queueOpenFractionProvider() * 4.5f).coerceIn(0f, 1f)
                },
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = strings.searchDesc,
                    tint = androidx.compose.ui.graphics.lerp(colorScheme.onBackground, colorScheme.primary, 0.28f),
                    modifier = Modifier.size(if (compact) 19.dp else 21.dp),
                )
            }
        }

        if (upcoming.isNotEmpty()) {
            Spacer(modifier = Modifier.height(if (compact) 4.dp else 7.dp))
            val rowState = rememberLazyListState()
            val isRowScrolling by remember { derivedStateOf { rowState.isScrollInProgress } }
            var previewUpcoming by remember { mutableStateOf(upcoming) }
            var draggedKey by remember { mutableStateOf<String?>(null) }
            var dragStartVisIdx by remember { mutableIntStateOf(-1) }
            var dragCurrentVisIdx by remember { mutableIntStateOf(-1) }
            var dragStartQueueIdx by remember { mutableIntStateOf(-1) }
            var dragInitialUpcoming by remember { mutableStateOf(upcoming) }
            var dragGrabOffsetInItemX by remember { mutableFloatStateOf(0f) }
            var dragPointerX by remember { mutableFloatStateOf(0f) }
            var draggedItemWidthPx by remember { mutableIntStateOf(0) }
            var draggedOverlayPair by remember { mutableStateOf<Pair<Int, Track>?>(null) }
            val latestUpcoming by rememberUpdatedState(upcoming)
            val latestCurrentIndex by rememberUpdatedState(currentIndex)
            val latestTotalCount by rememberUpdatedState(totalCount)
            val latestQueueEditLocked by rememberUpdatedState(queueEditLocked)
            val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
            val latestOnMoveQueueTrack by rememberUpdatedState(onMoveQueueTrack)

            LaunchedEffect(upcoming) {
                if (draggedKey == null) {
                    previewUpcoming = upcoming
                }
            }

            LaunchedEffect(currentIndex, crateId, isReverseOrderEnabled, isShuffleEnabled) {
                if (draggedKey == null && previewUpcoming.isNotEmpty()) {
                    if (rowState.firstVisibleItemIndex in 1..6) {
                        rowState.animateScrollToItem(0)
                    } else if (rowState.firstVisibleItemIndex > 6 || rowState.firstVisibleItemScrollOffset > 0) {
                        rowState.scrollToItem(0)
                    }
                }
            }

            fun upcomingKey(pair: Pair<Int, Track>): String = "${pair.first}_${pair.second.id}"

            fun computeOverlayLeftPx(layoutInfo: androidx.compose.foundation.lazy.LazyListLayoutInfo = rowState.layoutInfo): Float {
                val viewportW = layoutInfo.viewportSize.width.toFloat()
                val maxLeft = (viewportW - draggedItemWidthPx.toFloat()).coerceAtLeast(0f)
                return (dragPointerX - dragGrabOffsetInItemX).coerceIn(0f, maxLeft)
            }

            fun trySwapUpcomingItem(activeKey: String) {
                val curLayout = rowState.layoutInfo
                val visible = curLayout.visibleItemsInfo
                val curInfo = visible.firstOrNull { it.key == activeKey }
                if (curInfo != null && curInfo.index != dragCurrentVisIdx) return
                val overlayMidX = ((dragPointerX - dragGrabOffsetInItemX) - curLayout.beforeContentPadding) +
                    draggedItemWidthPx * 0.5f
                val slots = visible.map { VisibleDragSlot(index = it.index, offset = it.offset, size = it.size) }
                val targetVis = resolveDragSwapTargetIndex(
                    currentIndex = dragCurrentVisIdx,
                    draggedMidY = overlayMidX,
                    itemCount = previewUpcoming.size,
                    visibleSlots = slots,
                ) ?: return

                val oldFirstIdx = rowState.firstVisibleItemIndex
                val oldFirstOffset = rowState.firstVisibleItemScrollOffset
                previewUpcoming = previewUpcoming.toMutableList().apply {
                    val moved = removeAt(dragCurrentVisIdx)
                    add(targetVis, moved)
                }
                if (dragCurrentVisIdx == oldFirstIdx || targetVis == oldFirstIdx ||
                    (dragCurrentVisIdx < oldFirstIdx && targetVis >= oldFirstIdx) ||
                    (dragCurrentVisIdx > oldFirstIdx && targetVis <= oldFirstIdx)
                ) {
                    rowState.requestScrollToItem(oldFirstIdx, oldFirstOffset)
                }
                dragCurrentVisIdx = targetVis
                if (latestHapticsEnabled) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }

            LaunchedEffect(draggedKey) {
                val activeKey = draggedKey ?: return@LaunchedEffect
                val maxStepPx = with(density) { 12.dp.toPx() }
                val maxEdgeZonePx = with(density) { 64.dp.toPx() }
                var lastPointerX = Float.NaN
                while (draggedKey == activeKey) {
                    withFrameNanos { }
                    val layoutInfo = rowState.layoutInfo
                    val viewportW = layoutInfo.viewportSize.width.toFloat()
                    val edgeZonePx = minOf(maxEdgeZonePx, viewportW * 0.24f)
                    val scrollSpeed = computeEdgeAutoScrollSpeedPx(
                        pointerY = dragPointerX,
                        viewportHeight = viewportW,
                        edgeZonePx = edgeZonePx,
                        maxStepPx = maxStepPx,
                    )
                    val pointerMoved = dragPointerX != lastPointerX
                    lastPointerX = dragPointerX
                    if (scrollSpeed != 0f) {
                        val consumed = rowState.scrollBy(scrollSpeed)
                        if (consumed != 0f || pointerMoved) {
                            trySwapUpcomingItem(activeKey)
                        }
                    } else if (pointerMoved) {
                        trySwapUpcomingItem(activeKey)
                    }
                }
            }

            val stripModifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { sz ->
                    if (sz.height > 0) measuredStripHeightPx = maxOf(measuredStripHeightPx, sz.height)
                }
                .then(
                    if (reserveEmptyStripSpace) Modifier.height(reservedStripHeightDp) else Modifier,
                )
                .pointerInput(Unit) {
                    val slopPx = viewConfiguration.touchSlop * 1.45f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (latestQueueEditLocked || previewUpcoming.size <= 1 || draggedKey != null) {
                            return@awaitEachGesture
                        }
                        var movedEarly = false
                        val timedOut = withTimeoutOrNull(180L) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed || change.isConsumed) {
                                    return@withTimeoutOrNull false
                                }
                                val dist = hypot(change.position.x - down.position.x, change.position.y - down.position.y)
                                if (dist > slopPx) {
                                    movedEarly = true
                                    return@withTimeoutOrNull false
                                }
                            }
                        } == null
                        if (!timedOut || movedEarly) return@awaitEachGesture

                        val layoutInfo = rowState.layoutInfo
                        val contentX = down.position.x - layoutInfo.beforeContentPadding
                        val hitItem = layoutInfo.visibleItemsInfo.firstOrNull { info ->
                            contentX >= info.offset && contentX <= info.offset + info.size
                        } ?: return@awaitEachGesture
                        val hitPair = previewUpcoming.getOrNull(hitItem.index) ?: return@awaitEachGesture
                        val activeKey = upcomingKey(hitPair)
                        down.consume()

                        draggedKey = activeKey
                        dragStartVisIdx = hitItem.index
                        dragCurrentVisIdx = hitItem.index
                        dragStartQueueIdx = hitPair.first
                        dragInitialUpcoming = previewUpcoming
                        dragGrabOffsetInItemX = (contentX - hitItem.offset).coerceIn(0f, hitItem.size.toFloat())
                        dragPointerX = down.position.x
                        draggedItemWidthPx = hitItem.size
                        draggedOverlayPair = hitPair
                        if (latestHapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }

                        var committed = false
                        try {
                            while (draggedKey == activeKey) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (!change.pressed) {
                                    committed = true
                                    break
                                }
                                dragPointerX = change.position.x
                                trySwapUpcomingItem(activeKey)
                            }
                        } finally {
                            val startQ = dragStartQueueIdx
                            val endVis = dragCurrentVisIdx
                            val initialSnap = dragInitialUpcoming
                            draggedKey = null
                            dragStartVisIdx = -1
                            dragCurrentVisIdx = -1
                            dragStartQueueIdx = -1
                            draggedOverlayPair = null
                            if (committed && endVis in initialSnap.indices && startQ != initialSnap[endVis].first) {
                                val (fromQ, toQ) = resolveUpcomingQueueMoveIndices(
                                    currentIndex = latestCurrentIndex,
                                    origFromQueueIndex = startQ,
                                    origDestQueueIndex = initialSnap[endVis].first,
                                    queueSize = latestTotalCount,
                                )
                                latestOnMoveQueueTrack(fromQ, toQ)
                            } else {
                                previewUpcoming = latestUpcoming
                            }
                        }
                    }
                }

            Box(modifier = stripModifier) {
                LazyRow(
                    state = rowState,
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
                    contentPadding = PaddingValues(horizontal = if (edgeToEdgeStrip) 10.dp else 4.dp),
                    userScrollEnabled = draggedKey == null,
                ) {
                    items(
                        items = previewUpcoming,
                        key = { pair -> upcomingKey(pair) },
                        contentType = { "upcomingThumb" },
                    ) { (idx, nextTrack) ->
                        val isItemDragging = draggedKey == upcomingKey(idx to nextTrack)
                        Box(
                            modifier = Modifier
                                .then(
                                    if (isItemDragging) {
                                        Modifier.alpha(0f)
                                    } else {
                                        Modifier.animateItem(
                                            fadeInSpec = tween(220),
                                            fadeOutSpec = tween(180),
                                            placementSpec = spring(
                                                dampingRatio = 0.88f,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        )
                                    },
                                ),
                        ) {
                            val trackPlays = listeningStats.countFor(nextTrack.id, playStatsPeriod, 0)
                            TopQueueUpcomingCard(
                                nextTrack = nextTrack,
                                compact = compact,
                                isPersonalTop = personalTopTrackIds.contains(nextTrack.id),
                                playStatsPeriod = playStatsPeriod,
                                allTimePlays = trackPlays,
                                audioEnergyProvider = audioEnergyProvider,
                                isDragging = false,
                                marqueeActive = animationsActive && draggedKey == null && !isRowScrolling,
                                animateFire = animationsActive && !isRowScrolling,
                                onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                onLongPressPlayStats = { onOpenTrackStats(nextTrack) },
                                onClick = {
                                    if (!upcomingLocked && draggedKey == null) {
                                        onSelectUpcomingIndex(idx)
                                    }
                                },
                            )
                        }
                    }
                }

                val activeOverlay = draggedOverlayPair
                if (draggedKey != null && activeOverlay != null) {
                    Box(
                        modifier = Modifier
                            .zIndex(20f)
                            .graphicsLayer {
                                translationX = computeOverlayLeftPx()
                                scaleX = 1.07f
                                scaleY = 1.07f
                            },
                    ) {
                        val overlayTrack = activeOverlay.second
                        TopQueueUpcomingCard(
                            nextTrack = overlayTrack,
                            compact = compact,
                            isPersonalTop = personalTopTrackIds.contains(overlayTrack.id),
                            playStatsPeriod = playStatsPeriod,
                            allTimePlays = listeningStats.countFor(overlayTrack.id, playStatsPeriod, 0),
                            audioEnergyProvider = audioEnergyProvider,
                            isDragging = true,
                            marqueeActive = false,
                            animateFire = true,
                            onCyclePlayStatsPeriod = {},
                            onLongPressPlayStats = {},
                            onClick = {},
                        )
                    }
                }
            }
        } else if (reserveEmptyStripSpace) {
            Spacer(modifier = Modifier.height(if (compact) 4.dp else 7.dp))
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(reservedStripHeightDp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopQueueUpcomingCard(
    nextTrack: Track,
    compact: Boolean,
    isPersonalTop: Boolean,
    playStatsPeriod: PlayStatsPeriod,
    allTimePlays: Int,
    audioEnergyProvider: () -> Float,
    isDragging: Boolean,
    marqueeActive: Boolean,
    animateFire: Boolean,
    onCyclePlayStatsPeriod: () -> Unit,
    onLongPressPlayStats: () -> Unit,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val popularTrackIds = LocalPopularTrackIds.current
    Column(
        modifier = Modifier
            .width(if (compact) 68.dp else 86.dp)
            .then(if (!isDragging) Modifier.clickable(onClick = onClick) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(
                    when {
                        isDragging -> colorScheme.primaryContainer.copy(alpha = 0.92f)
                        deckColors.isDark -> Color.Black.copy(alpha = 0.48f)
                        else -> Color.White.copy(alpha = 0.72f)
                    },
                )
                .padding(horizontal = 5.dp, vertical = if (compact) 2.dp else 2.5.dp),
        ) {
            Text(
                text = nextTrack.title,
                fontSize = if (compact) 8.5.sp else 9.5.sp,
                lineHeight = if (compact) 10.5.sp else 11.5.sp,
                fontWeight = if (isDragging) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isDragging) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.basicMarquee(
                    iterations = if (marqueeActive) Int.MAX_VALUE else 0,
                ),
            )
        }
        Spacer(modifier = Modifier.height(if (compact) 3.dp else 4.dp))
        VinylTrackCover(
            coverUrl = nextTrack.coverUrl(200),
            size = if (compact) 46.dp else 62.dp,
            isActive = isDragging,
            isPopular = nextTrack.isPopular || popularTrackIds.contains(nextTrack.id),
            isPersonalTop = isPersonalTop,
            playCount = allTimePlays,
            playStatsPeriod = playStatsPeriod,
            showCornerRibbon = false,
            onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
            onLongPressPlayStats = onLongPressPlayStats,
            audioEnergyProvider = audioEnergyProvider,
            animateEffects = animateFire,
        )
    }
}

internal fun resolveUpcomingQueueMoveIndices(
    currentIndex: Int,
    origFromQueueIndex: Int,
    origDestQueueIndex: Int,
    queueSize: Int,
): Pair<Int, Int> {
    if (queueSize <= 1 || origFromQueueIndex !in 0 until queueSize || origDestQueueIndex !in 0 until queueSize) {
        return origFromQueueIndex to origDestQueueIndex
    }
    val toIndex = when {
        origFromQueueIndex > currentIndex && origDestQueueIndex < currentIndex -> {
            (origDestQueueIndex + 1).coerceIn(0, queueSize - 1)
        }
        origFromQueueIndex < currentIndex && origDestQueueIndex > currentIndex -> {
            (origDestQueueIndex - 1).coerceIn(0, queueSize - 1)
        }
        else -> origDestQueueIndex
    }
    return origFromQueueIndex to toIndex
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
    val uiActions = LocalPlatformUiActions.current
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
                    .background(if (isRemotePlaying) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.55f)),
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
    val uiActions = LocalPlatformUiActions.current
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

private class PlaySheenBrushCache {
    private var lastPrimary: Color = Color.Unspecified
    private var lastDarkMix: Float = Float.NaN
    private var lastWidth: Float = Float.NaN
    private var lastHeight: Float = Float.NaN
    private var cachedBrush: Brush? = null

    fun resolve(primary: Color, darkMix: Float, size: Size): Brush {
        val current = cachedBrush
        if (current != null &&
            lastPrimary == primary &&
            kotlin.math.abs(lastDarkMix - darkMix) <= 0.002f &&
            lastWidth == size.width &&
            lastHeight == size.height
        ) {
            return current
        }
        val mix = darkMix.coerceIn(0f, 1f)
        val centerAlpha = 0.76f + (0.44f - 0.76f) * mix
        val edgeAlpha = 0.54f + (0.18f - 0.54f) * mix
        return Brush.radialGradient(
            0.0f to primary.copy(alpha = centerAlpha),
            1.0f to primary.copy(alpha = edgeAlpha),
            center = Offset(size.width * 0.5f, size.height * 0.5f),
            radius = (maxOf(size.width, size.height) * 0.5f).coerceAtLeast(1f),
        ).also {
            lastPrimary = primary
            lastDarkMix = darkMix
            lastWidth = size.width
            lastHeight = size.height
            cachedBrush = it
        }
    }
}
