package com.platter.music.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemGestures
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.platter.music.ui.components.ArtistPickerMenuRequest
import com.platter.music.ui.components.LocalOpenArtistPickerMenu
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.ui.zIndex
import com.platter.music.ui.components.platterJellyOverscroll
import com.platter.music.ui.components.rememberPlatterFlingBehavior
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveTuning
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.playback.ListeningRoomState
import com.platter.music.playback.PlayerState
import com.platter.music.playback.ServerAsrState
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatterHaptic
import com.platter.music.platform.desktopRightClick
import com.platter.music.platform.rememberPlatformTiltLightOffset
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
import com.platter.music.ui.components.PlatterMotion
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.computeOrbitalTransitionAlpha
import com.platter.music.ui.components.resolveDiscMedalStyle
import com.platter.music.ui.holiday.HolidaySnowDepthSlot
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LiveTintedIcon
import com.platter.music.ui.theme.LiveTintedText
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterLiveAccentProvider
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.platterSlowMarquee
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
    likedHeartsBackgroundEnabled: Boolean = false,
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
    currentTrackHasComments: Boolean = false,
    onToggleLyrics: () -> Unit = {},
    onLongPressLyrics: () -> Unit = {},
    onRecognizeLyrics: (() -> Unit)? = null,
    onCancelRecognizeLyrics: (() -> Unit)? = null,
    onEditLyrics: (() -> Unit)? = null,
    onOpenCustomLyrics: (() -> Unit)? = null,
    artistAvatarUrl: String? = null,
    artistAvatarUrls: Map<Long, String> = emptyMap(),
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
    onDismissTrackMenu: (() -> Unit)? = null,
    volume: Float = 1f,
    onVolumeChange: (Float) -> Unit = {},
    onToggleMute: () -> Unit = {},
    onTakeOverRemotePlayback: () -> Unit = {},
    hideTopBarNavDuplicates: Boolean = false,
    hideTopQueueCapsule: Boolean = false,
    queueOpenFractionProvider: () -> Float = { 0f },
    isMenuFlipping: Boolean = false,
    menuFlipProgressProvider: () -> Float = { 0f },
    discBackMenuContent: (@Composable (deckSize: Dp) -> Unit)? = null,
    onQueueCapsuleBoundsChanged: ((Rect) -> Unit)? = null,
    onDeckCenterChanged: ((Offset) -> Unit)? = null,
    bottomNavClearance: Dp = 0.dp,
    landscapeStartInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val playerScope = rememberCoroutineScope()
    val animationsActive = LocalPlatterAnimationsActive.current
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
    var buttonSwipeTrigger by remember { mutableStateOf(0 to 0) }
    val isRoomGuest = roomState.isActive && !roomState.isHost
    val popularTrackIds = LocalPopularTrackIds.current

    var playerRootOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var deckCenterInRoot by remember { mutableStateOf(Offset.Unspecified) }
    val deckDiameterPxState = remember { mutableFloatStateOf(0f) }
    var queueCapsuleCenterInRoot by remember { mutableStateOf(Offset.Unspecified) }
    val sleeveAnchorsInRoot = remember { HashMap<Int, Offset>() }
    val sleeveSizePxRef = remember { floatArrayOf(0f) }
    val queueCenterRequest = remember { mutableStateOf<Pair<Int, CompletableDeferred<Unit>>?>(null) }
    val deckAngleHolder = remember { floatArrayOf(0f) }
    val dropEpochRef = remember { intArrayOf(0) }
    val dropJobRef = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val lastLiveSwipeCommitAtMsRef = remember { longArrayOf(0L) }
    val lastDropTriggerTrackIdRef = remember { arrayOf<String?>(null) }
    val lastSeenTrackSnapRef = remember {
        arrayOf<Triple<Track?, Color, Color>?>(null)
    }
    var activeSleeveDrop by remember { mutableStateOf<SleeveDropRun?>(null) }
    var dropSuppressionActive by remember { mutableStateOf(false) }
    val dropLightTiltState = rememberPlatformTiltLightOffset(enabled = tiltLightingEnabled)
    val latestPrimaryForDrop by rememberUpdatedState(playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary)
    val latestSecondaryForDrop by rememberUpdatedState(playerState.coverSecondaryArgb?.let(::Color) ?: colorScheme.secondary)
    val latestDeckColorsForDrop = LocalPlatterDeckColors.current

    val resolveMedalStyle: (Track?) -> DiscMedalStyle? = { t ->
        t?.let {
            resolveDiscMedalStyle(
                isPopular = it.isPopular || popularTrackIds.contains(it.id),
                isPersonalTop = personalTopTrackIds.contains(it.id),
            )
        }
    }

    val resolveAnchorLocal: (Int?, Offset) -> Offset = { idx, fallback ->
        val raw = idx?.let { sleeveAnchorsInRoot[it] }
        when {
            raw != null && raw.isSpecified -> raw - playerRootOriginInRoot
            queueCapsuleCenterInRoot.isSpecified -> queueCapsuleCenterInRoot - playerRootOriginInRoot
            else -> fallback
        }
    }

    val buildAndRunSleeveDrop: (Track?, Color, Color, Int?, Track?, Int?, Boolean, Int) -> Boolean = launch@{ oldTr, oldPri, oldSec, oldIdx, newTr, newIdx, fromQueueStrip, epoch ->
        if (!WEIGHTED_SPRING_DROP_ENABLED || !shouldUseSleeveDropTransition(isDesktop = uiActions.isDesktop, fromQueueStrip = fromQueueStrip)) {
            return@launch false
        }
        val deckDiameter = deckDiameterPxState.floatValue
        if (!animationsActive || oldTr == null || newTr == null || oldTr.id == newTr.id || deckDiameter <= 10f) {
            return@launch false
        }
        val deckCenterLocal = if (deckCenterInRoot.isSpecified) {
            deckCenterInRoot - playerRootOriginInRoot
        } else {
            return@launch false
        }
        val defaultSleevePx = with(density) { (if (deckDiameter < with(density) { 260.dp.toPx() }) 52.dp else 66.dp).toPx() }
        val sleevePx = sleeveSizePxRef[0].takeIf { it > 10f } ?: defaultSleevePx
        val fallbackAnchor = Offset(deckCenterLocal.x, with(density) { 86.dp.toPx() })
        val oldAnchor = resolveAnchorLocal(oldIdx, fallbackAnchor)
        val newAnchor = resolveAnchorLocal(newIdx, fallbackAnchor)
        val (newPri, newSec, newWhite) = when {
            newTr.id == playerState.currentTrack?.id -> Triple(
                playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary,
                playerState.coverSecondaryArgb?.let(::Color) ?: colorScheme.secondary,
                playerState.coverWhiteness,
            )
            newIdx != null && newIdx == playerState.nextTrackIndex() -> Triple(
                playerState.nextCoverPrimaryArgb?.let(::Color) ?: colorScheme.primary,
                playerState.nextCoverSecondaryArgb?.let(::Color) ?: colorScheme.secondary,
                playerState.nextCoverWhiteness,
            )
            newIdx != null && newIdx == playerState.prevTrackIndex() -> Triple(
                playerState.prevCoverPrimaryArgb?.let(::Color) ?: colorScheme.primary,
                playerState.prevCoverSecondaryArgb?.let(::Color) ?: colorScheme.secondary,
                playerState.prevCoverWhiteness,
            )
            else -> Triple(colorScheme.primary, colorScheme.secondary, 0f)
        }
        lastDropTriggerTrackIdRef[0] = newTr.id
        dropSuppressionActive = true
        val run = SleeveDropRun(
            epoch = epoch,
            oldCoverUrl = oldTr.coverUrl(600),
            oldAccent = oldPri,
            oldSecondary = oldSec,
            oldWhiteness = playerState.coverWhiteness,
            oldMedalStyle = resolveMedalStyle(oldTr),
            oldAngleDeg = deckAngleHolder[0],
            oldAnchorLocal = oldAnchor,
            newTrackId = newTr.id,
            newCoverUrl = newTr.coverUrl(600),
            newAccent = newPri,
            newSecondary = newSec,
            newWhiteness = newWhite,
            newMedalStyle = resolveMedalStyle(newTr),
            newAnchorLocal = newAnchor,
            sleeveSizePx = sleevePx,
            deckCenterLocal = deckCenterLocal,
            deckTopLeftInRoot = deckCenterInRoot - Offset(deckDiameter * 0.5f, deckDiameter * 0.5f),
            deckDiameterPx = deckDiameter,
        )
        activeSleeveDrop = run
        true
    }

    val animateSleeveDropRun: suspend (SleeveDropRun) -> Unit = { run ->
        val epoch = run.epoch
        var completed = false
        try {
            run.progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = WEIGHTED_SPRING_DROP_DURATION_MS,
                    easing = LinearEasing,
                ),
            )
            completed = true
            if (dropEpochRef[0] == epoch) {
                activeSleeveDrop = null
            }
            delay(120L)
        } finally {
            if (dropEpochRef[0] == epoch) {
                activeSleeveDrop = null
                if (!completed) dropSuppressionActive = false
            }
        }
        if (dropEpochRef[0] == epoch) {
            dropSuppressionActive = false
        }
    }

    val launchSleeveDrop: (Track?, Color, Color, Int?, Track?, Int?, Boolean) -> Boolean = launch@{ oldTr, oldPri, oldSec, oldIdx, newTr, newIdx, fromQueueStrip ->
        if (!WEIGHTED_SPRING_DROP_ENABLED || !shouldUseSleeveDropTransition(isDesktop = uiActions.isDesktop, fromQueueStrip = fromQueueStrip)) {
            return@launch false
        }
        val deckDiameter = deckDiameterPxState.floatValue
        if (!animationsActive || oldTr == null || newTr == null || oldTr.id == newTr.id || deckDiameter <= 10f || !deckCenterInRoot.isSpecified) {
            return@launch false
        }
        val epoch = ++dropEpochRef[0]
        dropJobRef[0]?.cancel()
        queueCenterRequest.value = null
        if (!buildAndRunSleeveDrop(oldTr, oldPri, oldSec, oldIdx, newTr, newIdx, fromQueueStrip, epoch)) {
            return@launch false
        }
        val run = activeSleeveDrop ?: return@launch false
        dropJobRef[0] = playerScope.launch { animateSleeveDropRun(run) }
        true
    }

    // Center the queue strip first so both rotating sleeves stay locked to their final positions with zero overlap.
    val launchCenteredSleeveDropAndCommit: (Track?, Color, Color, Int?, Track?, Int?, Boolean, () -> Unit) -> Unit = launchCentered@{ oldTr, oldPri, oldSec, oldIdx, newTr, newIdx, fromQueueStrip, commitSwitch ->
        val deckDiameter = deckDiameterPxState.floatValue
        val canDrop = WEIGHTED_SPRING_DROP_ENABLED &&
            shouldUseSleeveDropTransition(isDesktop = uiActions.isDesktop, fromQueueStrip = fromQueueStrip) &&
            animationsActive &&
            oldTr != null &&
            newTr != null &&
            oldTr.id != newTr.id &&
            deckDiameter > 10f &&
            deckCenterInRoot.isSpecified
        if (!canDrop) {
            commitSwitch()
            return@launchCentered
        }
        val epoch = ++dropEpochRef[0]
        dropJobRef[0]?.cancel()
        lastDropTriggerTrackIdRef[0] = newTr!!.id
        dropJobRef[0] = playerScope.launch {
            var startedDrop = false
            try {
                if (newIdx != null && playerState.queue.isNotEmpty()) {
                    val done = CompletableDeferred<Unit>()
                    queueCenterRequest.value = newIdx to done
                    withTimeoutOrNull(450L) { done.await() }
                    if (dropEpochRef[0] != epoch) return@launch
                    queueCenterRequest.value = null
                }
                if (dropEpochRef[0] != epoch) return@launch
                startedDrop = buildAndRunSleeveDrop(oldTr, oldPri, oldSec, oldIdx, newTr, newIdx, fromQueueStrip, epoch)
                commitSwitch()
                val run = activeSleeveDrop?.takeIf { startedDrop && it.epoch == epoch } ?: return@launch
                animateSleeveDropRun(run)
            } finally {
                if (dropEpochRef[0] == epoch && !startedDrop) {
                    queueCenterRequest.value = null
                    lastDropTriggerTrackIdRef[0] = null
                }
            }
        }
    }

    val handleQueueStripSelect: (Int) -> Unit = { idx ->
        if (!skipLocked) {
            val targetTr = playerState.queue.getOrNull(idx)
            launchCenteredSleeveDropAndCommit(
                track,
                latestPrimaryForDrop,
                latestSecondaryForDrop,
                playerState.currentIndex,
                targetTr,
                idx,
                true,
            ) {
                onSelectQueueIndex(idx)
            }
        }
    }

    SideEffect {
        val cur = track
        if (cur != null) {
            activeSleeveDrop?.let { run ->
                if (cur.id == run.newTrackId) {
                    playerState.coverPrimaryArgb?.let(::Color)?.let { livePri ->
                        if (run.newAccentState.value != livePri) run.newAccentState.value = livePri
                    }
                    playerState.coverSecondaryArgb?.let(::Color)?.let { liveSec ->
                        if (run.newSecondaryState.value != liveSec) run.newSecondaryState.value = liveSec
                    }
                    if (kotlin.math.abs(run.newWhitenessState.floatValue - playerState.coverWhiteness) > 0.01f) {
                        run.newWhitenessState.floatValue = playerState.coverWhiteness
                    }
                }
            }
        }
        if (WEIGHTED_SPRING_DROP_ENABLED && cur != null && lastSeenTrackSnapRef[0]?.first?.id != cur.id) {
            val prev = lastSeenTrackSnapRef[0]
            if (uiActions.isDesktop && prev?.first != null && lastDropTriggerTrackIdRef[0] != cur.id) {
                val recentlySwiped = (System.currentTimeMillis() - lastLiveSwipeCommitAtMsRef[0]) < 900L
                if (!recentlySwiped) {
                    launchSleeveDrop(
                        prev.first,
                        prev.second,
                        prev.third,
                        null,
                        cur,
                        playerState.currentIndex,
                        false,
                    )
                }
            }
            if (lastDropTriggerTrackIdRef[0] == cur.id) {
                lastDropTriggerTrackIdRef[0] = null
            }
            lastSeenTrackSnapRef[0] = Triple(cur, latestPrimaryForDrop, latestSecondaryForDrop)
        } else if (cur != null) {
            lastSeenTrackSnapRef[0] = Triple(cur, latestPrimaryForDrop, latestSecondaryForDrop)
        }
    }

    val suppressHorizontalSwap = WEIGHTED_SPRING_DROP_ENABLED && (activeSleeveDrop != null || dropSuppressionActive)

    val handlePrevClick: () -> Unit = {
        val prevIdx = playerState.prevTrackIndex()
        if (!skipLocked && !isRoomGuest && prevIdx != null && positionMsFlow.value <= 4_000L) {
            if (WEIGHTED_SPRING_DROP_ENABLED && uiActions.isDesktop) {
                launchCenteredSleeveDropAndCommit(
                    track,
                    latestPrimaryForDrop,
                    latestSecondaryForDrop,
                    playerState.currentIndex,
                    playerState.queue.getOrNull(prevIdx),
                    prevIdx,
                    false,
                    onPrev,
                )
            } else {
                buttonSwipeTrigger = (buttonSwipeTrigger.first + 1) to -1
            }
        } else {
            onPrev()
        }
    }
    val handleNextClick: () -> Unit = {
        val nextIdx = playerState.nextTrackIndex()
        if (!skipLocked && !isRoomGuest && nextIdx != null) {
            if (WEIGHTED_SPRING_DROP_ENABLED && uiActions.isDesktop) {
                launchCenteredSleeveDropAndCommit(
                    track,
                    latestPrimaryForDrop,
                    latestSecondaryForDrop,
                    playerState.currentIndex,
                    playerState.queue.getOrNull(nextIdx),
                    nextIdx,
                    false,
                    onNext,
                )
            } else {
                buttonSwipeTrigger = (buttonSwipeTrigger.first + 1) to 1
            }
        } else {
            onNext()
        }
    }
    val isTrackLiked = track != null && likedTrackIds.contains(track.id)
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

    val (upcoming, queueStripAnchorIndex) = remember(playerState.queue, playerState.currentIndex, playerState.repeatMode) {
        buildQueueStripItems(
            queue = playerState.queue,
            currentIndex = playerState.currentIndex,
            repeatMode = playerState.repeatMode,
            maxSide = 60,
        )
    }

    val openArtistPickerMenu = LocalOpenArtistPickerMenu.current
    val openTrackArtist: (List<ArtistRef>, Rect?) -> Unit = { refs, anchorBounds ->
        if (refs.size == 1) {
            onOpenArtist(refs[0].id, refs[0].name)
        } else if (refs.size > 1) {
            if (openArtistPickerMenu != null && anchorBounds != null) {
                openArtistPickerMenu(
                    ArtistPickerMenuRequest(
                        artists = refs,
                        anchorBounds = anchorBounds,
                        popupAbove = false,
                        onSelectArtist = { ref -> onOpenArtist(ref.id, ref.name) },
                    ),
                )
            } else {
                showArtistPickerFor = refs
            }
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
    val latestOnDismissTrackMenu by rememberUpdatedState(onDismissTrackMenu)
    val latestIsMenuFlipping by rememberUpdatedState(isMenuFlipping)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    val gestureDensity = LocalDensity.current
    val topGestureGuardPx = maxOf(
        WindowInsets.statusBars.getTop(gestureDensity).toFloat(),
        WindowInsets.systemGestures.getTop(gestureDensity).toFloat(),
    ) + with(gestureDensity) { 10.dp.toPx() }
    val bottomGestureGuardPx = maxOf(
        WindowInsets.navigationBars.getBottom(gestureDensity).toFloat() + with(gestureDensity) { 48.dp.toPx() },
        WindowInsets.systemGestures.getBottom(gestureDensity).toFloat() + with(gestureDensity) { 24.dp.toPx() },
    )
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                playerRootOriginInRoot = coords.boundsInRoot().topLeft
            }
            .pointerInput(topGestureGuardPx, bottomGestureGuardPx) {
                val triggerPx = 52.dp.toPx()
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    if (shouldIgnorePlayerEdgeSwipe(down.position.y, size.height.toFloat(), topGestureGuardPx, bottomGestureGuardPx)) {
                        return@awaitEachGesture
                    }
                    var lockedDir = 0 // 1 = downward queue/dismiss menu, -1 = upward track menu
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
                                    if (latestIsMenuFlipping) {
                                        latestOnDismissTrackMenu?.invoke()
                                    } else {
                                        latestExpandQueueOrWave()
                                    }
                                }
                                -1 -> if (
                                    !latestIsMenuFlipping &&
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
                                    if (!latestIsMenuFlipping && latestTrack != null) {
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
                                    if (latestIsMenuFlipping) {
                                        latestOnDismissTrackMenu?.invoke()
                                    } else {
                                        latestExpandQueueOrWave()
                                    }
                                    break
                                }
                                PlayerVerticalSwipeAction.TRIGGER_UP -> {
                                    if (!latestIsMenuFlipping) {
                                        val menuTrack = latestTrack
                                        if (menuTrack != null) {
                                            change.consume()
                                            if (latestHapticsEnabled) {
                                                uiActions.triggerHaptic(PlatterHaptic.HEAVY_THUD)
                                            }
                                            latestOnOpenTrackMenu(menuTrack)
                                        }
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
                                    if (latestIsMenuFlipping) {
                                        latestOnDismissTrackMenu?.invoke()
                                    } else {
                                        latestExpandQueueOrWave()
                                    }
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
        val viewportWidthPx = constraints.maxWidth.toFloat()
        val isLandscape = maxWidth > maxHeight && maxWidth >= 520.dp
        val compactLandscape = isLandscape && maxHeight < 430.dp

        val moodState = LocalMoodEffectsState.current
        val loveMoodRecognizing = moodState?.active == true &&
            moodState.targetMood() == com.platter.music.domain.model.TrackMood.TENDER_BLOSSOM
        if (isTrackLiked && likedHeartsBackgroundEnabled && !loveMoodRecognizing) {
            FloatingHeartsOverlay(
                modifier = Modifier.fillMaxSize(),
                heartCount = if (isLandscape) 10 else 8,
                intensity = 0.88f,
                beatProvider = { if (playerState.isPlaying) beatPulseProvider() else 0f },
                active = !showLyrics && !isMenuFlipping,
            )
        }

        if (isLandscape) {
            val leftWeight = if (maxWidth >= 820.dp) 0.48f else 0.46f
            val desktopInlineMode = true
            val hPad = if (compactLandscape) 10.dp else 20.dp
            val vPad = if (compactLandscape) 4.dp else 12.dp
            val landscapePadding = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .consumeWindowInsets(PaddingValues(start = (landscapeStartInset - 58.dp).coerceAtLeast(0.dp)))
                .displayCutoutPadding()
                .padding(
                    start = landscapeStartInset + hPad,
                    end = hPad,
                    top = vPad,
                    bottom = vPad,
                )
            val rightPaneContent: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f - leftWeight)
                        .fillMaxHeight()
                        .zIndex(2f),
                ) {
                    val needsScroll = maxHeight < 200.dp
                    val hasLyricsToShow = showLyrics && (
                        playerState.isLyricsLoading ||
                            playerState.lyricsResult is LyricsResult.Synced ||
                            playerState.lyricsResult is LyricsResult.Plain
                        )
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
                        verticalArrangement = if (needsScroll) {
                            Arrangement.spacedBy(4.dp)
                        } else {
                            Arrangement.spacedBy(if (compactLandscape) 2.dp else 6.dp)
                        },
                    ) {
                        // Top slot gets ONLY leftover height after priority controls are measured.
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(1f)
                                .then(
                                    if (needsScroll) {
                                        Modifier.height(0.dp)
                                    } else {
                                        Modifier.weight(1f)
                                    },
                                ),
                        ) {
                            val slotHeight = maxHeight
                            if (hasLyricsToShow && slotHeight >= 48.dp) {
                                LyricsOverlay(
                                    lyricsResult = playerState.lyricsResult,
                                    isLoading = playerState.isLyricsLoading,
                                    positionMsFlow = positionMsFlow,
                                    onSeekToMs = onSeekToMs,
                                    asrState = playerState.serverAsrState,
                                    onRecognizeLyrics = onRecognizeLyrics,
                                    onCancelRecognizeLyrics = onCancelRecognizeLyrics,
                                    onEditLyrics = onEditLyrics,
                                    onOpenCustomLyrics = onOpenCustomLyrics,
                                    circular = false,
                                    tintColor = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else if (track != null && slotHeight >= 56.dp) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    DesktopLargeArtistAvatars(
                                        track = track,
                                        fallbackAvatarUrl = artistAvatarUrl,
                                        artistAvatarUrls = artistAvatarUrls,
                                        onOpenArtist = onOpenArtist,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                    )
                                    if (showLyrics && playerState.lyricsResult is LyricsResult.Unavailable && slotHeight >= 116.dp) {
                                        DesktopUnavailableLyricsActions(
                                            asrState = playerState.serverAsrState,
                                            onRecognizeLyrics = onRecognizeLyrics,
                                            onCancelRecognizeLyrics = onCancelRecognizeLyrics,
                                            onEditLyrics = onEditLyrics,
                                            onOpenCustomLyrics = onOpenCustomLyrics,
                                        )
                                    }
                                }
                            }

                            androidx.compose.animation.AnimatedVisibility(
                                visible = isQueueOpen && activeCrate != null,
                                enter = fadeIn(tween(300)) + scaleIn(
                                    initialScale = 0.96f,
                                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 220f),
                                ),
                                exit = fadeOut(tween(240)) + scaleOut(
                                    targetScale = 0.97f,
                                    animationSpec = tween(240),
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

                        // Priority controls block: always fully visible without scrolling when height allows.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(2f),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(if (compactLandscape) 2.dp else 6.dp),
                            ) {
                                AnimatedVisibility(
                                    visible = playerState.isRemoteMirror && track != null,
                                    enter = PlatterMotion.ExpandEnter,
                                    exit = PlatterMotion.ExpandExit,
                                ) {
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
                                    durationMs = playerState.durationMs,
                                    seekPreviewMs = seekPreviewMs,
                                    showRoomLockBadge = isGuestLocked,
                                    compact = compactLandscape,
                                    onOpenAlbum = { track?.let(onOpenAlbum) },
                                    onOpenArtists = openTrackArtist,
                                )

                                PlayerSeekSection(
                                    track = track,
                                    playerState = playerState,
                                    positionMsFlow = positionMsFlow,
                                    controlsLocked = playbackLocked,
                                    hapticsEnabled = hapticsEnabled,
                                    onSeekPreviewMsChanged = { seekPreviewMs = it },
                                    onSeekToMs = onSeekToMs,
                                )

                                PlayerTrackStatsBadgeRow(
                                    track = track,
                                    totalAllTimePlays = currentTrackAllTimePlays,
                                    compact = compactLandscape,
                                    onOpenTrackStats = { track?.let(onOpenTrackStats) },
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
                                    onPrev = handlePrevClick,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onNext = handleNextClick,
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
                                    currentTrackHasComments = currentTrackHasComments,
                                    repeatMode = playerState.repeatMode,
                                    isShuffleEnabled = playerState.isShuffleEnabled,
                                    isReverseOrderEnabled = playerState.isReverseOrderEnabled,
                                    controlsLocked = queueEditLocked,
                                    hapticsEnabled = hapticsEnabled,
                                    compact = compactLandscape,
                                    showActionsButton = uiActions.isDesktop,
                                    onOpenActions = { track?.let(onOpenTrackMenu) },
                                    onToggleLyrics = onToggleLyrics,
                                    onLongPressLyrics = onLongPressLyrics,
                                    onCycleRepeat = onCycleRepeat,
                                    onSetRepeatMode = onSetRepeatMode,
                                    onShuffleQueue = onShuffleQueue,
                                    onReverseQueue = onReverseQueue,
                                )
                            }
                            HolidaySnowDepthSlot(plane = 2, zIndex = 1f, ownerPage = 0)
                        }
                    }
                }
            }
            val deckStageContent: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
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
                    disableDiscLyrics = desktopInlineMode,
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
                    onRecognizeLyrics = onRecognizeLyrics,
                    onCancelRecognizeLyrics = onCancelRecognizeLyrics,
                    onEditLyrics = onEditLyrics,
                    onOpenCustomLyrics = onOpenCustomLyrics,
                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                    onOpenTrackStats = onOpenTrackStats,
                    onCenterCoverClick = { track?.let(onOpenTrackMenu) },
                    onDeckCenterChanged = { center ->
                        deckCenterInRoot = center
                        onDeckCenterChanged?.invoke(center)
                    },
                    onDeckDiameterChanged = { dPx -> deckDiameterPxState.floatValue = dPx },
                    suppressSwapAnimation = suppressHorizontalSwap,
                    activeDiscAlphaProvider = { if (activeSleeveDrop != null) 0f else 1f },
                    activeHaloMultiplierProvider = {
                        val run = activeSleeveDrop
                        if (run != null) computeWeightedSpringDropPose(run.progress.value).haloAlpha else 1f
                    },
                    onLiveSwipeCommit = { lastLiveSwipeCommitAtMsRef[0] = System.currentTimeMillis() },
                    currentAngleHolder = deckAngleHolder,
                    menuFlipProgressProvider = menuFlipProgressProvider,
                    discBackMenuContent = discBackMenuContent,
                    swipeFractionState = swipeFractionState,
                    buttonSwipeTrigger = buttonSwipeTrigger,
                    holdSeekDirectionProvider = { holdSeekDirectionState.intValue },
                    viewportWidthPx = viewportWidthPx,
                    modifier = Modifier
                        .weight(leftWeight)
                        .fillMaxHeight()
                        .zIndex(1f),
                )
            }
            if (desktopInlineMode) {
                Column(
                    modifier = landscapePadding,
                    verticalArrangement = Arrangement.spacedBy(if (compactLandscape) 6.dp else 10.dp),
                ) {
                    TopQueueBar(
                        crate = activeCrate,
                        crateId = activeCrate?.id,
                        sourceHeader = sourceHeader,
                        currentIndex = playerState.currentIndex,
                        totalCount = playerState.queue.size,
                        upcoming = upcoming,
                        upcomingAnchorIndex = queueStripAnchorIndex,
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
                        onSelectUpcomingIndex = handleQueueStripSelect,
                        onMoveQueueTrack = onMoveQueueTrack,
                        onExpand = expandQueueOrWave,
                        coverTint = colorScheme.primary,
                        compact = compactLandscape,
                        headerHorizontalPadding = 0.dp,
                        edgeToEdgeStrip = false,
                        hideCapsule = false,
                        queueOpenFractionProvider = { 0f },
                        showRoomButton = !hideTopBarNavDuplicates,
                        showSearchButton = !hideTopBarNavDuplicates,
                        onCapsuleBoundsChanged = { rect ->
                            queueCapsuleCenterInRoot = rect.center
                            onQueueCapsuleBoundsChanged?.invoke(rect)
                        },
                        onSleeveAnchorChanged = { idx, center, sizePx ->
                            sleeveAnchorsInRoot[idx] = center
                            if (sizePx > 10f) sleeveSizePxRef[0] = sizePx
                        },
                        onSleeveAnchorRemoved = { idx -> sleeveAnchorsInRoot.remove(idx) },
                        pendingCenterRequest = queueCenterRequest.value,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(3f),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(if (compactLandscape) 14.dp else 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        deckStageContent()
                        rightPaneContent()
                    }
                }
            } else {
                Row(
                    modifier = landscapePadding,
                    horizontalArrangement = Arrangement.spacedBy(if (compactLandscape) 14.dp else 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    deckStageContent()
                    rightPaneContent()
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
                    upcomingAnchorIndex = queueStripAnchorIndex,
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
                    onSelectUpcomingIndex = handleQueueStripSelect,
                    onMoveQueueTrack = onMoveQueueTrack,
                    onExpand = expandQueueOrWave,
                    coverTint = colorScheme.primary,
                    compact = false,
                    headerHorizontalPadding = 16.dp,
                    edgeToEdgeStrip = true,
                    reserveEmptyStripSpace = true,
                    hideCapsule = hideTopQueueCapsule,
                    queueOpenFractionProvider = queueOpenFractionProvider,
                    showRoomButton = !hideTopBarNavDuplicates,
                    showSearchButton = !hideTopBarNavDuplicates,
                    onCapsuleBoundsChanged = { rect ->
                        queueCapsuleCenterInRoot = rect.center
                        onQueueCapsuleBoundsChanged?.invoke(rect)
                    },
                    onSleeveAnchorChanged = { idx, center, sizePx ->
                        sleeveAnchorsInRoot[idx] = center
                        if (sizePx > 10f) sleeveSizePxRef[0] = sizePx
                    },
                    onSleeveAnchorRemoved = { idx -> sleeveAnchorsInRoot.remove(idx) },
                    pendingCenterRequest = queueCenterRequest.value,
                    modifier = Modifier.zIndex(3f),
                )

                AnimatedVisibility(
                    visible = playerState.isRemoteMirror && track != null,
                    modifier = Modifier.padding(horizontal = 16.dp).zIndex(2f),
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
                    onRecognizeLyrics = onRecognizeLyrics,
                    onCancelRecognizeLyrics = onCancelRecognizeLyrics,
                    onEditLyrics = onEditLyrics,
                    onOpenCustomLyrics = onOpenCustomLyrics,
                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                    onOpenTrackStats = onOpenTrackStats,
                    onCenterCoverClick = { track?.let(onOpenTrackMenu) },
                    onDeckCenterChanged = { center ->
                        deckCenterInRoot = center
                        onDeckCenterChanged?.invoke(center)
                    },
                    onDeckDiameterChanged = { dPx -> deckDiameterPxState.floatValue = dPx },
                    suppressSwapAnimation = suppressHorizontalSwap,
                    activeDiscAlphaProvider = { if (activeSleeveDrop != null) 0f else 1f },
                    activeHaloMultiplierProvider = {
                        val run = activeSleeveDrop
                        if (run != null) computeWeightedSpringDropPose(run.progress.value).haloAlpha else 1f
                    },
                    onLiveSwipeCommit = { lastLiveSwipeCommitAtMsRef[0] = System.currentTimeMillis() },
                    currentAngleHolder = deckAngleHolder,
                    menuFlipProgressProvider = menuFlipProgressProvider,
                    discBackMenuContent = discBackMenuContent,
                    swipeFractionState = swipeFractionState,
                    buttonSwipeTrigger = buttonSwipeTrigger,
                    holdSeekDirectionProvider = { holdSeekDirectionState.intValue },
                    viewportWidthPx = viewportWidthPx,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                        .zIndex(1f),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .zIndex(2f),
                ) {
                    PlayerTrackMetaAboveSeekbar(
                        track = track,
                        artistAvatarUrl = artistAvatarUrl,
                        durationMs = playerState.durationMs,
                        seekPreviewMs = seekPreviewMs,
                        showRoomLockBadge = isGuestLocked,
                        compact = false,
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

                    if (track != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        PlayerTrackStatsBadgeRow(
                            track = track,
                            totalAllTimePlays = currentTrackAllTimePlays,
                            compact = false,
                            onOpenTrackStats = { onOpenTrackStats(track) },
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    } else {
                        Spacer(modifier = Modifier.height(4.dp))
                    }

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
                        onPrev = handlePrevClick,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = handleNextClick,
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
                HolidaySnowDepthSlot(plane = 2, zIndex = 2.5f, ownerPage = 0)
            }
        }
        if (WEIGHTED_SPRING_DROP_ENABLED) {
            activeSleeveDrop?.let { run ->
                WeightedSpringDropOverlay(
                    run = run,
                    deckColors = latestDeckColorsForDrop,
                    lightTiltProvider = { dropLightTiltState.value },
                    landingAngleProvider = { deckAngleHolder[0] },
                    modifier = Modifier.fillMaxSize().zIndex(12f),
                )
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

internal fun shouldIgnorePlayerEdgeSwipe(
    startY: Float,
    heightPx: Float,
    topGuardPx: Float,
    bottomGuardPx: Float,
): Boolean = heightPx > 0f && (startY <= topGuardPx || startY >= heightPx - bottomGuardPx)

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
    disableDiscLyrics: Boolean = false,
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
    onRecognizeLyrics: (() -> Unit)? = null,
    onCancelRecognizeLyrics: (() -> Unit)? = null,
    onEditLyrics: (() -> Unit)? = null,
    onOpenCustomLyrics: (() -> Unit)? = null,
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    onCenterCoverClick: () -> Unit,
    onDeckCenterChanged: ((Offset) -> Unit)? = null,
    menuFlipProgressProvider: () -> Float = { 0f },
    discBackMenuContent: (@Composable (deckSize: Dp) -> Unit)? = null,
    swipeFractionState: MutableFloatState? = null,
    buttonSwipeTrigger: Pair<Int, Int> = 0 to 0,
    holdSeekDirectionProvider: () -> Int = { 0 },
    viewportWidthPx: Float = 0f,
    onDeckDiameterChanged: ((Float) -> Unit)? = null,
    suppressSwapAnimation: Boolean = false,
    activeDiscAlphaProvider: () -> Float = { 1f },
    activeHaloMultiplierProvider: () -> Float = { 1f },
    onLiveSwipeCommit: (() -> Unit)? = null,
    currentAngleHolder: FloatArray? = null,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val uiActions = LocalPlatformUiActions.current
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val showDiscLyrics = showLyrics && !disableDiscLyrics && !isMenuFlipping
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
        val deckAnimationsActive = LocalPlatterAnimationsActive.current
        val swapProgressState = remember { mutableFloatStateOf(1f) }
        val deckSwipeFraction = swipeFractionState ?: remember { mutableFloatStateOf(0f) }
        val hasPendingSwap = !suppressSwapAnimation &&
            playerState.recordSwapEpoch > lastAnimatedSwapEpoch &&
            playerState.recordSwapEpoch > 0 &&
            deckAnimationsActive
        Box(
            modifier = Modifier
                .size(deckSize)
                .onGloballyPositioned { coords ->
                    onDeckCenterChanged?.invoke(coords.boundsInRoot().center)
                    onDeckDiameterChanged?.invoke(coords.size.width.toFloat())
                },
            contentAlignment = Alignment.Center,
        ) {
            OrbitalSpectrumHalo(
                isPlaying = playerState.isVisuallyPlaying,
                visible = !isMenuFlipping,
                rhythmProvider = rhythmProvider,
                primaryColor = primaryColor,
                secondaryColor = secondaryColor,
                isDark = deckColors.isDark,
                coverWhiteness = playerState.coverWhiteness,
                discDiameterFraction = 1f / 1.48f,
                menuFlipProgressProvider = menuFlipProgressProvider,
                transitionAlphaProvider = {
                    val effectiveSwap = if (hasPendingSwap) 0f else swapProgressState.floatValue
                    computeOrbitalTransitionAlpha(
                        swipeFraction = deckSwipeFraction.floatValue,
                        swapProgress = effectiveSwap,
                    ) * activeHaloMultiplierProvider().coerceIn(0f, 1f)
                },
                modifier = Modifier
                    .requiredSize(deckSize * 1.48f)
                    .graphicsLayer {
                        val p = menuFlipProgressProvider().coerceIn(0f, 1f)
                        if (p > 0.0005f) {
                            cameraDistance = 16f * this.density
                            val discR = minOf(size.width, size.height) * (1f / 1.48f) * 0.475f
                            val halfT = computeDiscFlipThicknessPx(discR, 7.5.dp.toPx(), 13.5.dp.toPx()) * 0.5f
                            val pose = computeDiscFlipFrontPose(p, halfT)
                            translationY = pose.translationY
                            rotationX = pose.rotationX
                            scaleX = pose.scale
                            scaleY = pose.scale
                            alpha = computeDiscFlipHaloAlpha(p)
                        }
                    },
            )
            // Realistic thick frosted-acrylic 3D platter rim rendered smoothly across the full flip
            val flipRimPath = remember { Path() }
            val flipRimStroke = remember(density) { Stroke(width = with(density) { 0.75.dp.toPx() }) }
            val flipBevelStrokePx = remember(density) { with(density) { 0.85.dp.toPx() } }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val p = menuFlipProgressProvider().coerceIn(0f, 1f)
                if (p <= 0.001f || p >= 0.999f) return@Canvas
                val theta = p * PI.toFloat()
                val sinT = sin(theta)
                val cosT = kotlin.math.abs(cos(theta))
                val edgeFade = when {
                    p < 0.05f -> p / 0.05f
                    p > 0.95f -> (1f - p) / 0.05f
                    else -> 1f
                }
                val rimAlpha = (edgeFade * sinT).coerceIn(0f, 1f)
                if (rimAlpha <= 0.01f) return@Canvas
                val s = 1f - 0.06f * sinT
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val r = minOf(size.width, size.height) * 0.475f * s
                val thicknessPx = computeDiscFlipThicknessPx(r, 7.5.dp.toPx(), 13.5.dp.toPx())
                val halfT = thicknessPx * 0.5f
                val edgeShift = halfT * sinT
                val ry = (r * cosT).coerceAtLeast(0.5f)
                val backCy = cy - edgeShift
                val frontCy = cy + edgeShift

                flipRimPath.reset()
                flipRimPath.moveTo(cx + r, backCy)
                flipRimPath.arcTo(
                    rect = Rect(cx - r, backCy - ry, cx + r, backCy + ry),
                    startAngleDegrees = 0f,
                    sweepAngleDegrees = 180f,
                    forceMoveTo = false,
                )
                flipRimPath.lineTo(cx - r, frontCy)
                flipRimPath.arcTo(
                    rect = Rect(cx - r, frontCy - ry, cx + r, frontCy + ry),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false,
                )
                flipRimPath.close()
                val rimBrush = if (deckColors.isDark) {
                    Brush.horizontalGradient(
                        0.00f to Color(0xFF6B819B).copy(alpha = 0.30f * rimAlpha),
                        0.18f to lerp(primaryColor, Color.White, 0.42f).copy(alpha = 0.42f * rimAlpha),
                        0.50f to Color.White.copy(alpha = 0.58f * rimAlpha),
                        0.82f to lerp(secondaryColor, Color.White, 0.42f).copy(alpha = 0.40f * rimAlpha),
                        1.00f to Color(0xFF6B819B).copy(alpha = 0.28f * rimAlpha),
                        startX = cx - r,
                        endX = cx + r,
                    )
                } else {
                    Brush.horizontalGradient(
                        0.00f to Color(0xFF334155).copy(alpha = 0.28f * rimAlpha),
                        0.18f to lerp(primaryColor, Color(0xFF64748B), 0.40f).copy(alpha = 0.36f * rimAlpha),
                        0.50f to Color.White.copy(alpha = 0.62f * rimAlpha),
                        0.82f to lerp(secondaryColor, Color(0xFF64748B), 0.40f).copy(alpha = 0.34f * rimAlpha),
                        1.00f to Color(0xFF334155).copy(alpha = 0.26f * rimAlpha),
                        startX = cx - r,
                        endX = cx + r,
                    )
                }
                drawPath(path = flipRimPath, brush = rimBrush)
                drawPath(
                    path = flipRimPath,
                    color = if (deckColors.isDark) {
                        Color.White.copy(alpha = 0.30f * rimAlpha)
                    } else {
                        Color.Black.copy(alpha = 0.14f * rimAlpha)
                    },
                    style = flipRimStroke,
                )

                // Top and bottom specular bevel hairlines along the thick extruded LP wall
                if (sinT > 0.22f) {
                    val bevelY = edgeShift * 0.42f
                    drawLine(
                        color = Color.White.copy(alpha = 0.42f * sinT * edgeFade),
                        start = Offset(cx - r * 0.94f, cy - bevelY),
                        end = Offset(cx + r * 0.94f, cy - bevelY),
                        strokeWidth = flipBevelStrokePx,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = Color.Black.copy(alpha = (if (deckColors.isDark) 0.26f else 0.16f) * sinT * edgeFade),
                        start = Offset(cx - r * 0.94f, cy + bevelY),
                        end = Offset(cx + r * 0.94f, cy + bevelY),
                        strokeWidth = flipBevelStrokePx,
                        cap = StrokeCap.Round,
                    )
                }
            }

            var lastWheelSeekAtMs by remember { mutableStateOf(0L) }
            var wheelAccumTargetMs by remember { mutableStateOf(0L) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = menuFlipProgressProvider().coerceIn(0f, 1f)
                        if (p > 0.0005f) {
                            cameraDistance = 16f * this.density
                            val r = minOf(size.width, size.height) * 0.475f
                            val halfT = computeDiscFlipThicknessPx(r, 7.5.dp.toPx(), 13.5.dp.toPx()) * 0.5f
                            val pose = computeDiscFlipFrontPose(p, halfT)
                            translationY = pose.translationY
                            rotationX = pose.rotationX
                            scaleX = pose.scale
                            scaleY = pose.scale
                            alpha = pose.alpha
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
                        nextEngravingPlayCount = nextTrack?.let { listeningStats.countFor(it.id, PlayStatsPeriod.ALL_TIME, 0) } ?: 0,
                        prevQueueAccentColor = prevPrimaryColor,
                        prevQueueSecondaryAccentColor = prevSecondaryColor,
                        prevQueueCoverWhiteness = playerState.prevCoverWhiteness,
                        prevQueueMedalStyle = prevMedalStyle,
                        prevQueueEngravingArtist = prevTrack?.artists.orEmpty(),
                        prevQueueEngravingTitle = prevTrack?.title.orEmpty(),
                        prevQueueEngravingPlayCount = prevTrack?.let { listeningStats.countFor(it.id, PlayStatsPeriod.ALL_TIME, 0) } ?: 0,
                        isPlaying = playerState.isVisuallyPlaying,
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
                        swipeFractionState = deckSwipeFraction,
                        buttonSwipeTrigger = buttonSwipeTrigger,
                        holdSeekDirectionProvider = holdSeekDirectionProvider,
                        shadowAlphaProvider = { computeDiscFlipHaloAlpha(menuFlipProgressProvider()) },
                        viewportWidthPx = viewportWidthPx,
                        swapProgressState = swapProgressState,
                        suppressSwapAnimation = suppressSwapAnimation,
                        activeDiscAlphaProvider = activeDiscAlphaProvider,
                        onLiveSwipeCommit = onLiveSwipeCommit,
                        currentAngleHolder = currentAngleHolder,
                        onWheelSeekDeltaMs = if (uiActions.isDesktop && !controlsLocked && playerState.durationMs > 0L) {
                            { deltaMs ->
                                val now = System.currentTimeMillis()
                                val base = if (now - lastWheelSeekAtMs <= 300L) wheelAccumTargetMs else positionMsFlow.value
                                val nextTarget = (base + deltaMs).coerceIn(0L, (playerState.durationMs - 500L).coerceAtLeast(0L))
                                lastWheelSeekAtMs = now
                                wheelAccumTargetMs = nextTarget
                                onSeekToMs(nextTarget)
                            }
                        } else {
                            null
                        },
                        trackKey = track?.id ?: track?.coverUrl(600),
                        hasNextTrack = !skipLocked && playerState.hasNextTrack,
                        hasPrevTrack = !skipLocked && playerState.hasPrevTrack,
                        controlsLocked = controlsLocked,
                        skipLocked = skipLocked,
                        freezeDiscEffectsProvider = { isMenuFlipping || menuFlipProgressProvider() > 0.001f },
                        onCenterCoverClick = onCenterCoverClick,
                        modifier = Modifier.fillMaxSize(),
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
                        color = Color.Black.copy(alpha = 0.09f * sinT),
                        radius = r,
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                    )
                }
            }

            val latestLyricsSwipeNext by rememberUpdatedState(onCommitLiveSwipeNext)
            val latestLyricsSwipePrev by rememberUpdatedState(onCommitLiveSwipePrev)
            AnimatedVisibility(
                visible = showDiscLyrics,
                enter = fadeIn(tween(340, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(240, easing = FastOutSlowInEasing)),
            ) {
                LyricsOverlay(
                    lyricsResult = playerState.lyricsResult,
                    isLoading = playerState.isLyricsLoading,
                    positionMsFlow = positionMsFlow,
                    onSeekToMs = onSeekToMs,
                    asrState = playerState.serverAsrState,
                    onRecognizeLyrics = onRecognizeLyrics,
                    onCancelRecognizeLyrics = onCancelRecognizeLyrics,
                    onEditLyrics = onEditLyrics,
                    onOpenCustomLyrics = onOpenCustomLyrics,
                    circular = true,
                    tintColor = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary,
                    modifier = Modifier
                        .size(deckSize * 0.945f)
                        .pointerInput(skipLocked, playerState.hasNextTrack, playerState.hasPrevTrack) {
                            if (skipLocked) return@pointerInput
                            val triggerPx = 56.dp.toPx()
                            val slop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var fired = false
                                var totalDx = 0f
                                var totalDy = 0f
                                var horizLocked = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (!fired && horizLocked) {
                                            if (totalDx <= -triggerPx && playerState.hasNextTrack) {
                                                latestLyricsSwipeNext()
                                            } else if (totalDx >= triggerPx && playerState.hasPrevTrack) {
                                                latestLyricsSwipePrev()
                                            }
                                        }
                                        break
                                    }
                                    totalDx = change.position.x - down.position.x
                                    totalDy = change.position.y - down.position.y
                                    if (!horizLocked) {
                                        if (kotlin.math.abs(totalDy) > slop && kotlin.math.abs(totalDy) >= kotlin.math.abs(totalDx)) break
                                        if (kotlin.math.abs(totalDx) > slop && kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy) * 1.25f) {
                                            val canDir = (totalDx < 0f && playerState.hasNextTrack) ||
                                                (totalDx > 0f && playerState.hasPrevTrack)
                                            if (!canDir) break
                                            horizLocked = true
                                        }
                                    }
                                    if (horizLocked) {
                                        change.consume()
                                        if (!fired && kotlin.math.abs(totalDx) >= triggerPx * 1.35f) {
                                            fired = true
                                            if (totalDx < 0f) latestLyricsSwipeNext() else latestLyricsSwipePrev()
                                        }
                                    }
                                }
                            }
                        },
                )
            }
            discBackMenuContent?.invoke(deckSize)
            MoodForegroundSlot(zIndex = 9.5f, ownerPage = 0)
            HolidaySnowDepthSlot(plane = 1, zIndex = 10f, ownerPage = 0)
        }
    }
}

internal fun computeDesktopArtistAvatarLayout(
    artistCount: Int,
    maxWidthDp: Float,
    maxHeightDp: Float,
): Pair<Float, Float> {
    val n = artistCount.coerceIn(1, 5)
    val availW = (maxWidthDp - 24f).coerceAtLeast(0f)
    val availH = (maxHeightDp - 12f).coerceAtLeast(0f)
    if (availW < 40f || availH < 40f) return 0f to 0f
    if (n == 1) {
        return minOf(availW, availH).coerceAtMost(340f) to 0f
    }
    val gap = if (n == 2) 16f else 12f
    val byWidth = (availW - gap * (n - 1)) / n
    val raw = minOf(availH, byWidth)
    return if (raw < 88f) {
        val diameter = minOf(availH, availW / (1f + (n - 1) * 0.82f)).coerceAtMost(340f)
        if (diameter < 40f) 0f to 0f else diameter to -(diameter * 0.18f)
    } else {
        raw.coerceAtMost(340f) to gap
    }
}

@Composable
private fun DesktopLargeArtistAvatars(
    track: Track,
    fallbackAvatarUrl: String?,
    artistAvatarUrls: Map<Long, String>,
    onOpenArtist: (Long, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val refs = remember(track.artistRefs) { track.artistRefs.distinctBy { it.id }.take(5) }
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val count = refs.size.coerceAtLeast(1)
        val (diameterDp, spacingDp) = computeDesktopArtistAvatarLayout(
            artistCount = count,
            maxWidthDp = maxWidth.value,
            maxHeightDp = maxHeight.value,
        )
        if (diameterDp <= 0f) return@BoxWithConstraints
        val diameter = diameterDp.dp
        val borderStroke = Color.White.copy(alpha = 0.22f)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacingDp.dp),
        ) {
            if (refs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .size(diameter)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .border(1.5.dp, borderStroke, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!fallbackAvatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = fallbackAvatarUrl,
                            contentDescription = track.artists,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(diameter * 0.44f),
                        )
                    }
                }
            } else {
                refs.forEachIndexed { idx, ref ->
                    val url = artistAvatarUrls[ref.id] ?: if (idx == 0) fallbackAvatarUrl else null
                    Box(
                        modifier = Modifier
                            .size(diameter)
                            .clip(CircleShape)
                            .background(colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .border(1.5.dp, borderStroke, CircleShape)
                            .clickable(enabled = ref.id > 0L) { onOpenArtist(ref.id, ref.name) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!url.isNullOrBlank()) {
                            AsyncImage(
                                model = url,
                                contentDescription = ref.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(diameter * 0.44f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopUnavailableLyricsActions(
    asrState: ServerAsrState,
    onRecognizeLyrics: (() -> Unit)?,
    onCancelRecognizeLyrics: (() -> Unit)?,
    onEditLyrics: (() -> Unit)?,
    onOpenCustomLyrics: (() -> Unit)?,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val activePreparing = asrState as? ServerAsrState.Preparing
    val activeUploading = asrState as? ServerAsrState.Uploading
    val activeQueued = asrState as? ServerAsrState.Queued
    val activeProcessing = asrState as? ServerAsrState.Processing
    val activeError = asrState as? ServerAsrState.Error
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (activePreparing != null || activeUploading != null || activeQueued != null || activeProcessing != null) {
            val statusText = when {
                activePreparing != null -> strings.lyricsPreparingServerMsg()
                activeUploading != null -> strings.lyricsUploadingServerMsg(activeUploading.progressPct)
                activeQueued != null -> strings.lyricsQueueStatusMsg(activeQueued.position, activeQueued.queueTotal, activeQueued.etaSeconds)
                activeProcessing != null -> strings.lyricsProcessingStatusMsg(activeProcessing.progressPct, activeProcessing.etaSeconds)
                else -> ""
            }
            val barProgress = when {
                activeUploading != null -> activeUploading.progressPct / 100f
                activeProcessing != null -> activeProcessing.progressPct / 100f
                else -> null
            }
            Text(
                text = statusText,
                fontSize = 11.5.sp,
                color = colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (barProgress != null) {
                LinearProgressIndicator(
                    progress = { barProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(0.60f).height(3.dp).clip(CircleShape),
                    color = colorScheme.primary,
                    trackColor = colorScheme.outline.copy(alpha = 0.35f),
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(0.60f).height(3.dp).clip(CircleShape),
                    color = colorScheme.primary,
                    trackColor = colorScheme.outline.copy(alpha = 0.35f),
                )
            }
            if (onCancelRecognizeLyrics != null) {
                TextButton(onClick = onCancelRecognizeLyrics) {
                    Text(strings.cancel, fontSize = 11.5.sp, color = colorScheme.onSurfaceVariant)
                }
            }
        } else {
            if (activeError != null) {
                Text(
                    text = activeError.message,
                    fontSize = 11.sp,
                    color = colorScheme.error,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (onRecognizeLyrics != null) {
                    OutlinedButton(
                        onClick = onRecognizeLyrics,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp),
                    ) {
                        Text(strings.recognizeLyricsBtn(), fontSize = 11.5.sp)
                    }
                }
                if (onEditLyrics != null) {
                    TextButton(
                        onClick = onEditLyrics,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp),
                    ) {
                        Text(strings.addLyricsManuallyAction(), fontSize = 11.5.sp, color = colorScheme.onSurface)
                    }
                }
                if (onOpenCustomLyrics != null) {
                    TextButton(
                        onClick = onOpenCustomLyrics,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp),
                    ) {
                        Text(strings.customLyricsTitle(), fontSize = 11.5.sp, color = colorScheme.primary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerTrackMetaAboveSeekbar(
    track: Track?,
    artistAvatarUrl: String?,
    durationMs: Long,
    seekPreviewMs: Long? = null,
    showRoomLockBadge: Boolean,
    compact: Boolean,
    onOpenAlbum: () -> Unit,
    onOpenArtists: (List<ArtistRef>, Rect?) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val refs = track?.artistRefs.orEmpty()
    val avatarSize = if (compact) 15.dp else 17.dp
    val artistRowBoundsRef = remember { arrayOfNulls<Rect>(1) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = !track?.albumId.isNullOrBlank()) { onOpenAlbum() }
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            LiveTintedText(
                text = track?.title ?: strings.chooseTrack,
                style = LocalTextStyle.current.merge(
                    TextStyle(
                        fontSize = if (compact) 16.5.sp else 19.5.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                ),
                colorProvider = { liveAccentProvider?.invoke()?.onSurface ?: colorScheme.onBackground },
                maxLines = 1,
                modifier = Modifier.platterSlowMarquee(LocalPlatterAnimationsActive.current),
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .onGloballyPositioned { coords -> artistRowBoundsRef[0] = coords.boundsInRoot() }
                .clip(RoundedCornerShape(14.dp))
                .clickable(enabled = refs.isNotEmpty()) { onOpenArtists(refs, artistRowBoundsRef[0]) }
                .padding(horizontal = 6.dp, vertical = 1.dp),
        ) {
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
                        modifier = Modifier.size(avatarSize * 0.60f),
                    )
                }
            }
            LiveTintedText(
                text = track?.artists ?: strings.openCollectionOrWave,
                style = LocalTextStyle.current.merge(
                    TextStyle(
                        fontSize = if (compact) 11.sp else 12.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center,
                    ),
                ),
                colorProvider = {
                    (liveAccentProvider?.invoke()?.onSurfaceVariant ?: colorScheme.onSurfaceVariant)
                        .copy(alpha = 0.86f)
                },
                maxLines = 1,
                modifier = Modifier
                    .widthIn(max = if (compact) 210.dp else 250.dp)
                    .platterSlowMarquee(LocalPlatterAnimationsActive.current),
            )
        }

        Spacer(modifier = Modifier.height(3.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showRoomLockBadge) {
                LiveTintedIcon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = strings.roomGuestControlledBadge,
                    tintProvider = { liveAccentProvider?.invoke()?.primary ?: colorScheme.primary },
                    modifier = Modifier.size(11.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            val activePreviewMs = seekPreviewMs
            val timeStyle = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (compact) 10.5.sp else 11.sp,
                fontWeight = FontWeight.Medium,
            )
            if (activePreviewMs != null && durationMs > 0L) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = colorScheme.primary, fontWeight = FontWeight.SemiBold)) {
                            append(formatDurationMs(activePreviewMs))
                        }
                        append(" / ")
                        append(formatDurationMs(durationMs))
                    },
                    style = timeStyle,
                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                    maxLines = 1,
                )
            } else {
                LiveTintedText(
                    text = formatDurationMs(durationMs),
                    style = timeStyle,
                    colorProvider = {
                        (liveAccentProvider?.invoke()?.onSurfaceVariant ?: colorScheme.onSurfaceVariant)
                            .copy(alpha = 0.78f)
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PlayerTrackStatsBadgeRow(
    track: Track?,
    totalAllTimePlays: Int,
    compact: Boolean,
    onOpenTrackStats: () -> Unit,
) {
    if (track == null) return
    val colorScheme = MaterialTheme.colorScheme
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val isFcTrack = LocalIsFckCensorTrack.current(track.id)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenTrackStats)
                .padding(vertical = 1.dp, horizontal = 4.dp),
        ) {
            LiveTintedIcon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tintProvider = { liveAccentProvider?.invoke()?.primary ?: colorScheme.primary },
                modifier = Modifier.size(if (compact) 10.dp else 11.dp),
            )
            LiveTintedText(
                text = totalAllTimePlays.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (compact) 10.5.sp else 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
                colorProvider = {
                    (liveAccentProvider?.invoke()?.onSurfaceVariant ?: colorScheme.onSurfaceVariant)
                        .copy(alpha = 0.80f)
                },
                maxLines = 1,
            )
        }
        if (isFcTrack) {
            FckCensorBadge(compact = true)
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
        val dragAnim by animateFloatAsState(
            targetValue = if (isDragging) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
            label = "seekDragAnim",
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val resolvedPosMs = livePositionState.value
            val fraction = when {
                isDragging -> dragFraction
                durationMs > 0L -> (resolvedPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                else -> 0f
            }
            val d = dragAnim
            val barH = (6.5.dp.toPx() + 3.dp.toPx() * d)
            val yTop = (size.height - barH) * 0.5f
            val corner = CornerRadius(barH * 0.5f, barH * 0.5f)
            val fillW = (size.width * fraction).coerceIn(0f, size.width)
            val live = liveAccentProvider?.invoke()
            val barPrimary = live?.primary ?: colorScheme.primary
            val rimStrokePx = 0.8.dp.toPx()

            // Frosted translucent pill track + crisp specular glass rim
            drawRoundRect(
                color = Color.White.copy(alpha = 0.12f + 0.05f * d),
                topLeft = Offset(0f, yTop),
                size = Size(size.width, barH),
                cornerRadius = corner,
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.16f + 0.08f * d),
                topLeft = Offset(rimStrokePx * 0.5f, yTop + rimStrokePx * 0.5f),
                size = Size((size.width - rimStrokePx).coerceAtLeast(0f), (barH - rimStrokePx).coerceAtLeast(0f)),
                cornerRadius = corner,
                style = Stroke(width = rimStrokePx),
            )
            if (fillW > 0f) {
                val fillHighlight = androidx.compose.ui.graphics.lerp(barPrimary, Color.White, 0.26f)
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        0f to barPrimary.copy(alpha = 0.72f),
                        1f to fillHighlight.copy(alpha = 0.90f),
                        startX = 0f,
                        endX = fillW.coerceAtLeast(1f),
                    ),
                    topLeft = Offset(0f, yTop),
                    size = Size(fillW, barH),
                    cornerRadius = corner,
                )
            }
            // Translucent frosted glass thumb that reveals and expands smoothly while dragging
            if (d > 0.02f) {
                val cx = fillW.coerceIn(barH * 0.5f, (size.width - barH * 0.5f).coerceAtLeast(barH * 0.5f))
                val cy = size.height * 0.5f
                val thumbR = (5.dp.toPx() + 3.dp.toPx() * d)
                drawCircle(
                    color = barPrimary.copy(alpha = 0.28f * d),
                    radius = thumbR * 1.65f,
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.34f * d),
                    radius = thumbR,
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.78f * d),
                    radius = thumbR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.2.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun PlayerCurrentTimeLabel(
    positionMsFlow: StateFlow<Long>,
) {
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val fallbackOnSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val secFlow = remember(positionMsFlow) {
        positionMsFlow.map { it / 1000L }.distinctUntilChanged()
    }
    val posSec by secFlow.collectAsStateWithLifecycle(initialValue = positionMsFlow.value / 1000L)
    LiveTintedText(
        text = formatDurationMs(posSec * 1000L),
        style = MaterialTheme.typography.labelSmall,
        colorProvider = { liveAccentProvider?.invoke()?.onSurfaceVariant ?: fallbackOnSurfaceVariant },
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
                        tintProvider = if (liveAccentProvider != null) {
                            {
                                val live = liveAccentProvider()
                                if (isDisliked) {
                                    androidx.compose.ui.graphics.lerp(Color(0xFFD9383A), Color(0xFFE5484D), live.darkMix)
                                } else {
                                    live.onSurfaceVariant
                                }
                            }
                        } else {
                            null
                        },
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
                LiveTintedIcon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = strings.prevTrackDesc,
                    tintProvider = {
                        val live = liveAccentProvider?.invoke()
                        val onSurf = live?.onSurface ?: colorScheme.onSurface
                        val pri = live?.primary ?: colorScheme.primary
                        val onVar = live?.onSurfaceVariant ?: colorScheme.onSurfaceVariant
                        if (!skipLocked && track != null) {
                            androidx.compose.ui.graphics.lerp(onSurf, pri, 0.24f)
                        } else {
                            onVar.copy(alpha = 0.38f)
                        }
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
                            val live = liveAccentProvider?.invoke()
                            val glyphColor = if (live != null) {
                                if (live.darkMix >= 0.5f) Color.White else live.onPrimary
                            } else {
                                playGlyphColor
                            }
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
                                    color = glyphColor,
                                    topLeft = Offset(leftX, topY),
                                    size = Size(barW, barH),
                                    cornerRadius = cr,
                                )
                                drawRoundRect(
                                    color = glyphColor,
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
                                drawPath(path = path, color = glyphColor)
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
                LiveTintedIcon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = strings.nextTrackDesc,
                    tintProvider = {
                        val live = liveAccentProvider?.invoke()
                        val onSurf = live?.onSurface ?: colorScheme.onSurface
                        val pri = live?.primary ?: colorScheme.primary
                        val onVar = live?.onSurfaceVariant ?: colorScheme.onSurfaceVariant
                        if (!skipLocked && playerState.hasNextTrack) {
                            androidx.compose.ui.graphics.lerp(onSurf, pri, 0.24f)
                        } else {
                            onVar.copy(alpha = 0.38f)
                        }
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
                    if (liveAccentProvider != null) {
                        LiveTintedIcon(
                            imageVector = if (isTrackLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = strings.likeDesc,
                            tintProvider = { if (isTrackLiked) LikedPink else liveAccentProvider().onSurface },
                            modifier = Modifier.size(reactionIconSize),
                        )
                    } else {
                        Icon(
                            imageVector = if (isTrackLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = strings.likeDesc,
                            tint = tint,
                            modifier = Modifier.size(reactionIconSize),
                        )
                    }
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
    currentTrackHasComments: Boolean,
    repeatMode: RepeatMode,
    isShuffleEnabled: Boolean,
    isReverseOrderEnabled: Boolean,
    controlsLocked: Boolean,
    hapticsEnabled: Boolean,
    compact: Boolean,
    showActionsButton: Boolean = true,
    onOpenActions: () -> Unit,
    onToggleLyrics: () -> Unit,
    onLongPressLyrics: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetRepeatMode: (RepeatMode) -> Unit,
    onShuffleQueue: () -> Unit,
    onReverseQueue: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val btnSize = if (compact) 34.dp else 38.dp
    val iconSize = if (compact) 17.dp else 19.dp
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassCircleButton(
            onClick = onToggleLyrics,
            onLongClick = {
                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongPressLyrics()
            },
            size = btnSize,
            tint = if (showLyrics) colorScheme.primary else Color.Transparent,
            useContentBackdrop = false,
            modifier = Modifier.desktopRightClick { onLongPressLyrics() },
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                LiveTintedIcon(
                    imageVector = Icons.Rounded.Lyrics,
                    contentDescription = strings.lyricsDesc,
                    tintProvider = {
                        val live = liveAccentProvider?.invoke()
                        if (showLyrics) (live?.primary ?: colorScheme.primary) else (live?.onSurfaceVariant ?: colorScheme.onSurfaceVariant)
                    },
                    modifier = Modifier.size(iconSize),
                )
            }
        }
        if (showActionsButton) {
            GlassCircleButton(
                onClick = onOpenActions,
                enabled = track != null,
                size = btnSize,
                useContentBackdrop = false,
            ) {
                LiveTintedIcon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = strings.trackActionsDesc,
                    tintProvider = { liveAccentProvider?.invoke()?.onSurfaceVariant ?: colorScheme.onSurfaceVariant },
                    modifier = Modifier.size(iconSize),
                )
            }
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
                    LiveTintedIcon(
                        imageVector = if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = strings.repeatOnDesc,
                        tintProvider = {
                            val live = liveAccentProvider?.invoke()
                            if (repeatMode != RepeatMode.OFF) (live?.primary ?: colorScheme.primary) else (live?.onSurfaceVariant ?: colorScheme.onSurfaceVariant)
                        },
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
    upcomingAnchorIndex: Int = 0,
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
    showRoomButton: Boolean = true,
    showSearchButton: Boolean = true,
    onCapsuleBoundsChanged: ((Rect) -> Unit)? = null,
    onSleeveAnchorChanged: ((Int, Offset, Float) -> Unit)? = null,
    onSleeveAnchorRemoved: ((Int) -> Unit)? = null,
    pendingCenterRequest: Pair<Int, CompletableDeferred<Unit>>? = null,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val animationsActive = LocalPlatterAnimationsActive.current
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val barHeight = if (compact) 38.dp else 44.dp
    val defaultStripHeightPx = with(density) {
        if (compact) 60.dp.roundToPx() else 78.dp.roundToPx()
    }
    var measuredStripHeightPx by remember { mutableIntStateOf(0) }
    val reservedStripHeightDp = with(density) {
        maxOf(defaultStripHeightPx, measuredStripHeightPx).toDp()
    }
    Column(
        modifier = modifier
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
            if (showRoomButton) {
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
                        LiveTintedIcon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = strings.roomTitle,
                            tintProvider = {
                                val live = liveAccentProvider?.invoke()
                                val pri = live?.primary ?: colorScheme.primary
                                val onBg = live?.onSurface ?: colorScheme.onBackground
                                if (roomState.isActive) pri else androidx.compose.ui.graphics.lerp(onBg, pri, 0.28f)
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
                        val capsuleTitleText = if (crate != null) sourceHeader else strings.startMyWaveCta
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            val widthBucket = with(density) { (maxWidth.toPx() / 24f).roundToInt() }
                            androidx.compose.runtime.key(capsuleTitleText, widthBucket) {
                                LiveTintedText(
                                    text = capsuleTitleText,
                                    style = LocalTextStyle.current.merge(
                                        TextStyle(
                                            fontSize = if (compact) 11.sp else 12.sp,
                                            lineHeight = if (compact) 12.5.sp else 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                        ),
                                    ),
                                    colorProvider = { liveAccentProvider?.invoke()?.onSurface ?: colorScheme.onSurface },
                                    maxLines = 1,
                                    modifier = Modifier.platterSlowMarquee(animationsActive),
                                )
                            }
                        }
                        val modeSuffix = when {
                            isReverseOrderEnabled -> " · ${strings.reverseOrderBadge}"
                            isShuffleEnabled -> " · ${strings.shuffleOrderBadge}"
                            else -> ""
                        }
                        LiveTintedText(
                            text = if (crate != null && totalCount > 0) {
                                strings.queuePositionSubline(currentIndex, totalCount) + modeSuffix
                            } else {
                                strings.tapToEnableRecs
                            },
                            style = LocalTextStyle.current.merge(
                                TextStyle(
                                    fontSize = if (compact) 9.5.sp else 10.sp,
                                    lineHeight = if (compact) 10.5.sp else 11.5.sp,
                                    textAlign = TextAlign.Center,
                                ),
                            ),
                            colorProvider = {
                                val live = liveAccentProvider?.invoke()
                                if (isReverseOrderEnabled || isShuffleEnabled) {
                                    live?.primary ?: colorScheme.primary
                                } else {
                                    live?.onSurfaceVariant ?: colorScheme.onSurfaceVariant
                                }
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (showSearchButton) {
                GlassCircleButton(
                    onClick = onOpenSearch,
                    size = barHeight,
                    tint = coverTint,
                    useContentBackdrop = false,
                    modifier = Modifier.graphicsLayer {
                        alpha = (1f - queueOpenFractionProvider() * 4.5f).coerceIn(0f, 1f)
                    },
                ) {
                    LiveTintedIcon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = strings.searchDesc,
                        tintProvider = {
                            val live = liveAccentProvider?.invoke()
                            val onBg = live?.onSurface ?: colorScheme.onBackground
                            val pri = live?.primary ?: colorScheme.primary
                            androidx.compose.ui.graphics.lerp(onBg, pri, 0.28f)
                        },
                        modifier = Modifier.size(if (compact) 19.dp else 21.dp),
                    )
                }
            }
        }

        if (upcoming.isNotEmpty()) {
            Spacer(modifier = Modifier.height(if (compact) 4.dp else 7.dp))
            val stripSpacingDp = if (compact) 8.dp else 10.dp
            val stripPadDp = if (edgeToEdgeStrip) 10.dp else 4.dp
            val stripVerticalPadDp = if (compact) 4.dp else 6.dp
            val coverSizeDp = if (compact) 52.dp else 66.dp
            val cardWidthPx = with(density) { (coverSizeDp * 1.46f).roundToPx() }
            val stripSpacingPx = with(density) { stripSpacingDp.roundToPx() }
            val stripPadPx = with(density) { stripPadDp.roundToPx() }
            val stripVerticalPadPx = with(density) { stripVerticalPadDp.toPx() }
            val safeAnchor = upcomingAnchorIndex.coerceIn(0, upcoming.lastIndex)
            val rowState = rememberLazyListState(initialFirstVisibleItemIndex = safeAnchor)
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
            var didInitialCenter by remember { mutableStateOf(false) }
            var stripInteractionTick by remember { mutableIntStateOf(0) }
            val latestUpcoming by rememberUpdatedState(upcoming)
            val latestSafeAnchor by rememberUpdatedState(safeAnchor)
            val latestCurrentIndex by rememberUpdatedState(currentIndex)
            val latestTotalCount by rememberUpdatedState(totalCount)
            val latestQueueEditLocked by rememberUpdatedState(queueEditLocked)
            val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
            val latestOnMoveQueueTrack by rememberUpdatedState(onMoveQueueTrack)
            val viewportWidthPx by remember { derivedStateOf { rowState.layoutInfo.viewportSize.width } }

            suspend fun centerOnQueueIndex(targetQueueIdx: Int, animate: Boolean) {
                if (draggedKey != null || previewUpcoming.isEmpty()) return
                val layoutInfo = rowState.layoutInfo
                val vpW = layoutInfo.viewportSize.width
                if (vpW <= 0) return
                val itemW = layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: cardWidthPx
                val targetVis = previewUpcoming.indexOfFirst { it.first == targetQueueIdx }
                    .takeIf { it >= 0 }
                    ?: if (targetQueueIdx == latestCurrentIndex) latestSafeAnchor.coerceIn(0, previewUpcoming.lastIndex) else return
                val (targetIdx, targetOffset) = computeCenteredQueueStripScrollTarget(
                    targetIndex = targetVis,
                    itemCount = previewUpcoming.size,
                    viewportWidthPx = vpW,
                    beforeContentPaddingPx = layoutInfo.beforeContentPadding.takeIf { it > 0 } ?: stripPadPx,
                    afterContentPaddingPx = layoutInfo.afterContentPadding.takeIf { it > 0 } ?: stripPadPx,
                    itemWidthPx = itemW,
                    itemSpacingPx = stripSpacingPx,
                    anchorCenterOffsetPx = with(density) { (coverSizeDp * 0.5f).roundToPx() },
                )
                val stride = (itemW + stripSpacingPx).coerceAtLeast(1)
                val curPx = rowState.firstVisibleItemIndex * stride + rowState.firstVisibleItemScrollOffset
                val dstPx = targetIdx * stride + targetOffset
                if (kotlin.math.abs(curPx - dstPx) <= 2) return
                val delta = kotlin.math.abs(rowState.firstVisibleItemIndex - targetIdx)
                if (animate && delta <= 10) {
                    rowState.animateScrollToItem(targetIdx, targetOffset)
                } else {
                    rowState.scrollToItem(targetIdx, targetOffset)
                }
            }

            suspend fun centerOnCurrentAnchor(animate: Boolean) {
                centerOnQueueIndex(latestCurrentIndex, animate)
            }

            LaunchedEffect(pendingCenterRequest) {
                val req = pendingCenterRequest ?: return@LaunchedEffect
                try {
                    if (didInitialCenter && draggedKey == null && previewUpcoming.isNotEmpty()) {
                        centerOnQueueIndex(req.first, animate = true)
                        withFrameNanos { }
                        withFrameNanos { }
                    }
                } finally {
                    req.second.complete(Unit)
                }
            }

            LaunchedEffect(upcoming) {
                if (draggedKey == null) {
                    previewUpcoming = upcoming
                }
            }

            LaunchedEffect(viewportWidthPx) {
                if (!didInitialCenter && viewportWidthPx > 0 && previewUpcoming.isNotEmpty()) {
                    centerOnCurrentAnchor(animate = false)
                    didInitialCenter = true
                }
            }

            LaunchedEffect(currentIndex, crateId, isReverseOrderEnabled, isShuffleEnabled, safeAnchor) {
                if (didInitialCenter && draggedKey == null && previewUpcoming.isNotEmpty()) {
                    centerOnCurrentAnchor(animate = true)
                }
            }

            LaunchedEffect(draggedKey, currentIndex, crateId, isReverseOrderEnabled, isShuffleEnabled, stripInteractionTick) {
                if (draggedKey != null) return@LaunchedEffect
                snapshotFlow { rowState.isScrollInProgress }
                    .collectLatest { scrolling ->
                        if (!scrolling && draggedKey == null && previewUpcoming.isNotEmpty()) {
                            delay(10_000L)
                            centerOnCurrentAnchor(animate = true)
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
                        stripInteractionTick++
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

            val currentVisIdx = remember(previewUpcoming, currentIndex) {
                previewUpcoming.indexOfFirst { it.first == currentIndex }
            }

            val wheelScrollPx = with(density) { 88.dp.toPx() }
            Box(
                modifier = stripModifier.pointerInput(wheelScrollPx) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Scroll) {
                                val change = event.changes.firstOrNull() ?: continue
                                val raw = if (abs(change.scrollDelta.x) > abs(change.scrollDelta.y)) {
                                    change.scrollDelta.x
                                } else {
                                    change.scrollDelta.y
                                }
                                if (abs(raw) > 0.001f) {
                                    stripInteractionTick++
                                    rowState.dispatchRawDelta(raw * wheelScrollPx)
                                    change.consume()
                                }
                            }
                        }
                    }
                },
            ) {
                LazyRow(
                    state = rowState,
                    flingBehavior = rememberPlatterFlingBehavior(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .platterJellyOverscroll(Orientation.Horizontal),
                    horizontalArrangement = Arrangement.spacedBy(stripSpacingDp),
                    contentPadding = PaddingValues(horizontal = stripPadDp, vertical = stripVerticalPadDp),
                    userScrollEnabled = draggedKey == null,
                ) {
                    itemsIndexed(
                        items = previewUpcoming,
                        key = { _, pair -> upcomingKey(pair) },
                        contentType = { _, _ -> "upcomingThumb" },
                    ) { visIdx, (idx, nextTrack) ->
                        val isItemDragging = draggedKey == upcomingKey(idx to nextTrack)
                        val isCurrentPlaying = idx == currentIndex
                        val isPreviousItem = if (currentVisIdx >= 0) visIdx < currentVisIdx else idx < currentIndex
                        Box(
                            modifier = Modifier
                                .then(
                                    if (isItemDragging) {
                                        Modifier.alpha(0f)
                                    } else {
                                        Modifier
                                            .alpha(if (isPreviousItem) 0.42f else 1f)
                                            .animateItem(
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
                        val trackPlays = listeningStats.countFor(nextTrack.id, PlayStatsPeriod.ALL_TIME, 0)
                        if (onSleeveAnchorRemoved != null) {
                            DisposableEffect(idx) {
                                onDispose { onSleeveAnchorRemoved(idx) }
                            }
                        }
                        TopQueueUpcomingCard(
                                nextTrack = nextTrack,
                                compact = compact,
                                isPersonalTop = personalTopTrackIds.contains(nextTrack.id),
                                playStatsPeriod = playStatsPeriod,
                                allTimePlays = trackPlays,
                                audioEnergyProvider = audioEnergyProvider,
                                isCurrentPlaying = isCurrentPlaying,
                                isDragging = false,
                                marqueeActive = animationsActive && draggedKey == null && !isRowScrolling,
                                animateFire = animationsActive && !isRowScrolling,
                                onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                onLongPressPlayStats = { onOpenTrackStats(nextTrack) },
                                onSleeveBoundsChanged = onSleeveAnchorChanged?.let { cb ->
                                    { center, sizePx -> cb(idx, center, sizePx) }
                                },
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
                                translationY = stripVerticalPadPx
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
                            allTimePlays = listeningStats.countFor(overlayTrack.id, PlayStatsPeriod.ALL_TIME, 0),
                            audioEnergyProvider = audioEnergyProvider,
                            isCurrentPlaying = activeOverlay.first == currentIndex,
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
    isCurrentPlaying: Boolean = false,
    isDragging: Boolean,
    marqueeActive: Boolean,
    animateFire: Boolean,
    onCyclePlayStatsPeriod: () -> Unit,
    onLongPressPlayStats: () -> Unit,
    onSleeveBoundsChanged: ((Offset, Float) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val popularTrackIds = LocalPopularTrackIds.current
    val coverSize = if (compact) 52.dp else 66.dp
    val coverSizePx = with(LocalDensity.current) { coverSize.toPx() }
    val isActiveLook = isCurrentPlaying || isDragging
    val scrimBase = if (isDragging) {
        androidx.compose.ui.graphics.lerp(Color.Black, colorScheme.primary, 0.35f)
    } else {
        Color.Black
    }
    val glowTint = colorScheme.primary
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val activeGlowMix by animateFloatAsState(
        targetValue = if (isCurrentPlaying && !isDragging) 1f else 0f,
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "queueCardGlowMix",
    )
    Box(
        modifier = Modifier
            .width(coverSize * 1.46f)
            .then(
                if (onSleeveBoundsChanged != null) {
                    Modifier.onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        onSleeveBoundsChanged(Offset(b.left + coverSizePx * 0.5f, b.center.y), coverSizePx)
                    }
                } else {
                    Modifier
                },
            )
            .then(
                if (activeGlowMix > 0.005f) {
                    Modifier.drawWithCache {
                        val center = Offset(size.width * 0.44f, size.height * 0.50f)
                        val maxRadius = size.height * 0.72f
                        var cachedColor = Color.Unspecified
                        var cachedBrush: Brush? = null
                        onDrawBehind {
                            val liveColor = liveAccentProvider?.invoke()?.primary ?: glowTint
                            if (cachedBrush == null || cachedColor != liveColor) {
                                cachedColor = liveColor
                                cachedBrush = Brush.radialGradient(
                                    0.0f to liveColor.copy(alpha = 0.44f),
                                    0.52f to liveColor.copy(alpha = 0.19f),
                                    1.0f to Color.Transparent,
                                    center = center,
                                    radius = maxRadius,
                                )
                            }
                            val energy = audioEnergyProvider().coerceIn(0f, 1f)
                            val radius = size.height * (0.64f + energy * 0.08f)
                            val glowAlpha = (0.58f + energy * 0.42f).coerceIn(0f, 1f) * activeGlowMix
                            drawCircle(
                                brush = cachedBrush!!,
                                radius = radius,
                                center = center,
                                alpha = glowAlpha,
                            )
                        }
                    }
                } else {
                    Modifier
                },
            )
            .then(if (!isDragging) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        VinylTrackCover(
            coverUrl = nextTrack.coverUrl(200),
            size = coverSize,
            isActive = isActiveLook,
            isPopular = nextTrack.isPopular || popularTrackIds.contains(nextTrack.id),
            isPersonalTop = isPersonalTop,
            playCount = allTimePlays,
            playStatsPeriod = playStatsPeriod,
            showCornerRibbon = false,
            onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
            onLongPressPlayStats = onLongPressPlayStats,
            audioEnergyProvider = audioEnergyProvider,
            animateEffects = animateFire,
            jacketOverlay = {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(0.56f)
                        .background(
                            Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.34f to scrimBase.copy(alpha = 0.28f),
                                0.74f to scrimBase.copy(alpha = 0.68f),
                                1.00f to scrimBase.copy(alpha = 0.86f),
                            ),
                        ),
                )
                Text(
                    text = nextTrack.title,
                    fontSize = if (compact) 8.5.sp else 9.5.sp,
                    lineHeight = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.90f),
                            offset = Offset(0f, 1f),
                            blurRadius = 5f,
                        ),
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 3.5.dp, vertical = 2.5.dp)
                        .platterSlowMarquee(marqueeActive),
                )
            },
        )
    }
}

internal fun buildQueueStripItems(
    queue: List<Track>,
    currentIndex: Int,
    repeatMode: RepeatMode,
    maxSide: Int = 60,
): Pair<List<Pair<Int, Track>>, Int> {
    if (queue.isEmpty() || currentIndex !in queue.indices || maxSide <= 0) {
        return emptyList<Pair<Int, Track>>() to 0
    }
    val prevStart = (currentIndex - maxSide).coerceAtLeast(0)
    val prev = ArrayList<Pair<Int, Track>>(currentIndex - prevStart)
    val seen = HashSet<Int>((maxSide * 2 + 1).coerceAtMost(queue.size))
    for (i in prevStart until currentIndex) {
        prev += i to queue[i]
        seen += i
    }
    seen += currentIndex
    val next = ArrayList<Pair<Int, Track>>(maxSide.coerceAtMost(queue.size))
    for (offset in 1..maxSide) {
        val rawIdx = currentIndex + offset
        val idx = when {
            rawIdx < queue.size -> rawIdx
            repeatMode == RepeatMode.ALL && queue.size > 1 -> rawIdx % queue.size
            else -> break
        }
        if (!seen.add(idx)) continue
        next += idx to queue[idx]
    }
    val combined = ArrayList<Pair<Int, Track>>(prev.size + 1 + next.size)
    combined.addAll(prev)
    combined.add(currentIndex to queue[currentIndex])
    combined.addAll(next)
    return combined to prev.size
}

internal fun computeCenteredQueueStripScrollTarget(
    targetIndex: Int,
    itemCount: Int,
    viewportWidthPx: Int,
    beforeContentPaddingPx: Int,
    afterContentPaddingPx: Int,
    itemWidthPx: Int,
    itemSpacingPx: Int,
    anchorCenterOffsetPx: Int = itemWidthPx / 2,
): Pair<Int, Int> {
    if (itemCount <= 1 || targetIndex <= 0 || viewportWidthPx <= 0 || itemWidthPx <= 0) {
        return 0 to 0
    }
    val safeTarget = targetIndex.coerceIn(0, itemCount - 1)
    val stride = (itemWidthPx + itemSpacingPx).coerceAtLeast(1)
    val totalContentW = beforeContentPaddingPx.toLong() +
        itemCount.toLong() * itemWidthPx.toLong() +
        (itemCount - 1).toLong() * itemSpacingPx.toLong() +
        afterContentPaddingPx.toLong()
    val maxScroll = (totalContentW - viewportWidthPx.toLong()).coerceAtLeast(0L).toFloat()
    val itemCenterX = beforeContentPaddingPx.toFloat() +
        safeTarget.toFloat() * stride.toFloat() +
        anchorCenterOffsetPx.toFloat()
    val desiredScroll = (itemCenterX - viewportWidthPx.toFloat() * 0.5f).coerceIn(0f, maxScroll)
    val idx = (desiredScroll / stride.toFloat()).toInt().coerceIn(0, itemCount - 1)
    val offset = (desiredScroll - idx.toFloat() * stride.toFloat()).roundToInt().coerceAtLeast(0)
    return idx to offset
}

internal fun resolveUpcomingQueueMoveIndices(
    currentIndex: Int,
    origFromQueueIndex: Int,
    origDestQueueIndex: Int,
    queueSize: Int,
): Pair<Int, Int> {
    // Strip now includes currentIndex directly, so queue indices map 1:1 on drop (including dragging the current disc).
    return origFromQueueIndex to origDestQueueIndex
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
    val strings = LocalPlatterStrings.current
    val clamped = volume.coerceIn(0f, 1f)
    val latestVol by rememberUpdatedState(clamped)
    val latestOnChange by rememberUpdatedState(onVolumeChange)
    val icon = when {
        clamped <= 0.005f -> Icons.AutoMirrored.Rounded.VolumeOff
        clamped < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
        else -> Icons.AutoMirrored.Rounded.VolumeUp
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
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
            }
            .padding(horizontal = 4.dp, vertical = if (compact) 2.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val rowCtrlHeight = if (compact) 28.dp else 32.dp
        IconButton(
            onClick = onToggleMute,
            modifier = Modifier.size(rowCtrlHeight),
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
                .height(rowCtrlHeight),
            colors = SliderDefaults.colors(
                thumbColor = colorScheme.primary,
                activeTrackColor = colorScheme.primary,
                inactiveTrackColor = colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
            ),
        )
        Box(
            modifier = Modifier
                .width(if (compact) 38.dp else 42.dp)
                .height(rowCtrlHeight),
            contentAlignment = Alignment.Center,
        ) {
            val pctSize = if (compact) 10.5.sp else 11.5.sp
            Text(
                text = "${(clamped * 100f).roundToInt()}%",
                fontSize = pctSize,
                lineHeight = pctSize,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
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

internal fun computeDiscFlipThicknessPx(platterRadiusPx: Float, minPx: Float, maxPx: Float): Float =
    (platterRadiusPx * 0.068f).coerceIn(minPx, maxPx)

internal fun computeDiscFlipHaloAlpha(menuFlipProgress: Float): Float {
    val p = menuFlipProgress.coerceIn(0f, 1f)
    if (p >= 0.5f) return 0f
    val theta = (p / 0.5f) * (PI.toFloat() * 0.5f)
    return cos(theta).coerceIn(0f, 1f).pow(0.65f)
}
