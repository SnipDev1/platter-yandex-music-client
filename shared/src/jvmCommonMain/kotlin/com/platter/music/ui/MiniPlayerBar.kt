package com.platter.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.ui.components.platterJellyOverscroll
import com.platter.music.ui.components.rememberPlatterFlingBehavior
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.platter.music.PlatterContainer
import com.platter.music.data.api.ArtistPageData
import com.platter.music.data.api.GlobalSearchResults
import com.platter.music.data.api.YandexMusicDeepLink
import com.platter.music.data.api.YandexMusicLinkParser
import com.platter.music.data.repository.MusicRepository
import com.platter.music.data.update.ReleaseUpdate
import com.platter.music.domain.ListeningRecap
import com.platter.music.domain.ListeningRecapCalculator
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.playback.PlayerState
import com.platter.music.playback.RoomNoticeType
import com.platter.music.playback.RoomSyncRules
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.platformAmbientBlur
import com.platter.music.platform.platformDisableRgb565
import com.platter.music.platform.supportsAmbientImageBlur
import com.platter.music.ui.artist.ArtistScreen
import com.platter.music.ui.auth.AuthScreen
import com.platter.music.ui.collection.AllAlbumsSheet
import com.platter.music.ui.collection.AllAlbumsSheetRequest
import com.platter.music.ui.collection.CollectionScreen
import com.platter.music.ui.collection.LocalOpenAllAlbumsSheet
import com.platter.music.ui.components.AddToPlaylistDialog
import com.platter.music.ui.components.CrossedHeartIcon
import com.platter.music.ui.components.FireworkBurstOverlay
import com.platter.music.ui.components.HoldReactionButton
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.ListeningRecapOverlay
import com.platter.music.ui.components.ListeningRoomSheet
import com.platter.music.ui.components.LocalLikedPulseAlpha
import com.platter.music.ui.components.LocalPopularTrackIds
import com.platter.music.ui.components.TrackMenuSheet
import com.platter.music.ui.components.TrackStatsSheet
import com.platter.music.ui.components.VerticalTrackIndexLabel
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.rememberSharedLikedPulseAlphaState
import com.platter.music.ui.components.rememberVerticalSheetSwipeState
import com.platter.music.ui.player.LocalOpenRepeatHoldMenu
import com.platter.music.ui.player.PlayerScreen
import com.platter.music.ui.player.RecordCrateSheet
import com.platter.music.ui.player.RepeatHoldContainer
import com.platter.music.ui.player.RepeatHoldMenuRequest
import com.platter.music.ui.player.RepeatHoldOverlayHost
import com.platter.music.ui.player.VerticalQueueReorderContainer
import com.platter.music.ui.player.WaveTunerSheet
import com.platter.music.ui.search.SearchScreen
import com.platter.music.ui.theme.platterSlowMarquee
import com.platter.music.ui.settings.SettingsScreen
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LiveTintedIcon
import com.platter.music.ui.theme.LocalGlassBgBackdrop
import com.platter.music.ui.theme.LocalGlassContentBackdrop
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterLiveAccentProvider
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.PlatterTheme
import com.platter.music.ui.theme.adaptColorSchemeForBackdrop
import com.platter.music.ui.theme.computeEffectiveBackdropColor
import com.platter.music.ui.theme.deckColorsFor
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassBackdropSource
import com.platter.music.ui.theme.rememberLiquidGlassBackdrop
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


@Composable
private fun MiniPlayerProgressTrack(
    positionMsFlow: StateFlow<Long>,
    playerState: PlayerState,
    enabled: Boolean = true,
    onSeekPreviewChanged: ((fraction: Float?, previewMs: Long?) -> Unit)? = null,
    onSeekToMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val quantizedPosFlow = remember(positionMsFlow) {
        positionMsFlow.map { (it / 250L) * 250L }.distinctUntilChanged()
    }
    val livePosState = quantizedPosFlow.collectAsStateWithLifecycle(initialValue = positionMsFlow.value)
    val durationMs = playerState.durationMs.takeIf { it > 0L } ?: playerState.currentTrack?.durationMs ?: 0L

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestOnSeek by rememberUpdatedState(onSeekToMs)
    val latestOnSeekPreview by rememberUpdatedState(onSeekPreviewChanged)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(11.dp)
            .pointerInput(enabled, durationMs > 0L) {
                if (!enabled || durationMs <= 0L) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var frac = (down.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    isDragging = true
                    try {
                        dragFraction = frac
                        latestOnSeekPreview?.invoke(frac, (frac * latestDurationMs).roundToLong())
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
                            latestOnSeekPreview?.invoke(frac, (frac * latestDurationMs).roundToLong())
                            change.consume()
                        }
                        val dur = latestDurationMs
                        if (dur > 0L) {
                            latestOnSeek((frac * dur).roundToLong())
                        }
                    } finally {
                        isDragging = false
                        latestOnSeekPreview?.invoke(null, null)
                    }
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val effectivePos = livePosState.value
            val progress = if (durationMs > 0L) {
                (effectivePos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val displayedFraction = if (isDragging) dragFraction else progress
            val trackH = if (isDragging) 4.dp.toPx() else 2.5.dp.toPx()
            val yCenter = trackH / 2f + 1.dp.toPx()
            val corner = CornerRadius(trackH * 0.5f, trackH * 0.5f)
            drawRoundRect(
                color = colorScheme.onSurface.copy(alpha = 0.16f),
                topLeft = Offset(0f, yCenter - trackH / 2f),
                size = Size(size.width, trackH),
                cornerRadius = corner,
            )
            val fillW = (size.width * displayedFraction).coerceIn(0f, size.width)
            if (fillW > 0f) {
                drawRoundRect(
                    color = colorScheme.primary,
                    topLeft = Offset(0f, yCenter - trackH / 2f),
                    size = Size(fillW, trackH),
                    cornerRadius = corner,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CollectionMiniPlayerBar(
    playerState: PlayerState,
    positionMsFlow: StateFlow<Long>,
    isLiked: Boolean,
    isDisliked: Boolean,
    personalTopTrackIds: Set<String> = emptySet(),
    playStatsPeriod: PlayStatsPeriod = PlayStatsPeriod.MONTH,
    listeningStats: ListeningStatsSnapshot = ListeningStatsSnapshot.EMPTY,
    audioEnergyProvider: () -> Float = { 0f },
    hapticsEnabled: Boolean,
    controlsLocked: Boolean = false,
    skipLocked: Boolean = controlsLocked,
    queueEditLocked: Boolean = false,
    isExpanded: Boolean = false,
    isDragActive: Boolean = false,
    isDropTarget: Boolean = false,
    draggedCount: Int = 0,
    glassTint: Color,
    onToggleExpandQueue: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onMoveQueueTrack: (Int, Int) -> Unit = { _, _ -> },
    onOpenTrackMenu: (Track) -> Unit = {},
    onOpenPlayer: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleDislike: () -> Unit,
    onFireworkBurst: (isLike: Boolean) -> Unit,
    onSeekToMs: (Long) -> Unit,
    onPrev: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val track = playerState.currentTrack ?: return
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val popularTrackIds = LocalPopularTrackIds.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val swipeThresholdPx = with(density) { 52.dp.toPx() }
    val swipeAnim = remember { Animatable(0f) }
    var activeDragPx by remember { mutableFloatStateOf(0f) }
    var isDraggingSwipe by remember { mutableStateOf(false) }
    var lastSwipeDir by remember { mutableIntStateOf(1) }
    val latestHasNext by rememberUpdatedState(!skipLocked && playerState.hasNextTrack)
    val latestSkipLocked by rememberUpdatedState(skipLocked)
    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnPrev by rememberUpdatedState(onPrev)
    val islandShape = RoundedCornerShape(30.dp)
    val queueListState = rememberLazyListState()
    var barCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var trackCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val seekPreviewState = remember { mutableStateOf<Pair<Float, Long>?>(null) }
    val dropScaleState = animateFloatAsState(
        targetValue = if (isDropTarget) 1.035f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "miniDropScale",
    )
    val latestIsExpanded by rememberUpdatedState(isExpanded)
    val hasExpandedQueue = isExpanded && playerState.queue.isNotEmpty()
    var fullQueueHeightPx by remember { mutableFloatStateOf(1f) }
    var collapsedRowHeightPx by remember { mutableFloatStateOf(with(density) { 64.dp.toPx() }) }
    val drawerExpandAnim = remember { Animatable(if (hasExpandedQueue) 1f else 0f) }
    val queueSwipeState = rememberVerticalSheetSwipeState(
        dismissThreshold = 58.dp,
        isAtTop = { !queueListState.canScrollBackward },
        isScrollInProgress = { queueListState.isScrollInProgress },
        onDismiss = {
            if (latestIsExpanded) {
                scope.launch(start = CoroutineStart.UNDISPATCHED) { drawerExpandAnim.snapTo(0f) }
                onToggleExpandQueue()
            }
        },
    )

    LaunchedEffect(hasExpandedQueue) {
        if (hasExpandedQueue) {
            queueSwipeState.reset()
            launch {
                if (playerState.currentIndex in playerState.queue.indices) {
                    queueListState.scrollToItem((playerState.currentIndex - 1).coerceAtLeast(0))
                }
            }
            drawerExpandAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = 460f,
                ),
            )
        } else {
            val dragFrac = (queueSwipeState.dragOffsetY.value.coerceAtLeast(0f) / fullQueueHeightPx.coerceAtLeast(1f))
                .coerceIn(0f, 1f)
            val startFrac = (drawerExpandAnim.value * (1f - dragFrac)).coerceIn(0f, 1f)
            drawerExpandAnim.snapTo(startFrac)
            queueSwipeState.reset()
            drawerExpandAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.92f,
                    stiffness = 420f,
                ),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 14.dp)
            .then(
                if (isExpanded) {
                    Modifier.nestedScroll(queueSwipeState.nestedScrollConnection)
                } else {
                    Modifier
                },
            )
            .onGloballyPositioned {
                barCoords = it
            },
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val activePx = if (isDraggingSwipe) activeDragPx else swipeAnim.value
                    translationX = (activePx * 0.44f).coerceIn(-68f, 68f)
                    val ds = dropScaleState.value
                    scaleX = ds
                    scaleY = ds
                }
                .liquidGlass(
                    cornerRadius = 30.dp,
                    isDark = deckColors.isDark,
                    tint = glassTint,
                    strong = true,
                    useContentBackdrop = true,
                    blurRadius = 16.dp,
                    refractionThickness = 18.dp,
                    dispersion = 4.4f,
                    shapeOverride = islandShape,
                    translationOffsetProvider = {
                        val activePx = if (isDraggingSwipe) activeDragPx else swipeAnim.value
                        Offset(
                            x = (activePx * 0.44f).coerceIn(-68f, 68f),
                            y = 0f,
                        )
                    },
                    backdropMinIntervalMs = 50L,
                    frostReferenceSizeProvider = {
                        val barW = barCoords?.size?.width?.toFloat() ?: 0f
                        if ((hasExpandedQueue || drawerExpandAnim.value > 0.002f) && barW > 10f && fullQueueHeightPx > 10f) {
                            Size(barW, collapsedRowHeightPx + fullQueueHeightPx)
                        } else {
                            Size.Unspecified
                        }
                    },
                ),
            shape = islandShape,
            border = when {
                isDropTarget -> BorderStroke(2.dp, colorScheme.primary)
                isDragActive -> BorderStroke(1.2.dp, colorScheme.primary.copy(alpha = 0.55f))
                else -> null
            },
            color = Color.Transparent,
            shadowElevation = 0.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (isDropTarget) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colorScheme.primary.copy(alpha = 0.16f))
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (draggedCount > 1) {
                                "${strings.dropToQueueHint} (+$draggedCount)"
                            } else {
                                strings.dropToQueueHint
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val showQueueDrawer by remember {
                    derivedStateOf { hasExpandedQueue || drawerExpandAnim.value > 0.002f }
                }
                if (showQueueDrawer && playerState.queue.isNotEmpty()) {
                    val animationsActive = LocalPlatterAnimationsActive.current
                    val indexedQueue = remember(playerState.queue) {
                        playerState.queue.mapIndexed { idx, qTrack -> idx to qTrack }
                    }
                    fun computeVisibleFrac(): Float {
                        val dragShrinkFrac = if (hasExpandedQueue && fullQueueHeightPx > 1f) {
                            (queueSwipeState.dragOffsetY.value.coerceAtLeast(0f) / fullQueueHeightPx).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        return (drawerExpandAnim.value * (1f - dragShrinkFrac)).coerceIn(0f, 1f)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                val naturalH = placeable.height.coerceAtLeast(1)
                                val naturalHf = naturalH.toFloat()
                                if (fullQueueHeightPx != naturalHf) fullQueueHeightPx = naturalHf
                                if (queueSwipeState.sheetHeightPx != naturalHf) queueSwipeState.sheetHeightPx = naturalHf
                                val clippedH = (naturalH * computeVisibleFrac()).roundToInt().coerceIn(0, naturalH)
                                layout(placeable.width, clippedH) {
                                    placeable.place(0, 0)
                                }
                            }
                            .graphicsLayer {
                                alpha = (computeVisibleFrac() * 1.4f).coerceIn(0f, 1f)
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(queueSwipeState.handleDragModifier)
                                .padding(top = 10.dp, bottom = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(38.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.onSurfaceVariant.copy(alpha = 0.42f)),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colorScheme.outline.copy(alpha = 0.22f)),
                        )

                        VerticalQueueReorderContainer(
                            indexedTracks = indexedQueue,
                            listState = queueListState,
                            canReorder = !queueEditLocked && playerState.queue.size > 1,
                            hapticsEnabled = hapticsEnabled,
                            handleStartOffsetFromRight = 84.dp,
                            handleEndOffsetFromRight = 38.dp,
                            overlayHorizontalPadding = 0.dp,
                            onMove = onMoveQueueTrack,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 330.dp),
                            overlayContent = { overlayIdx, overlayTrack ->
                                MiniQueueTrackRow(
                                    origIndex = overlayIdx,
                                    track = overlayTrack,
                                    isCurrent = overlayIdx == playerState.currentIndex,
                                    isDragging = true,
                                    canReorder = !queueEditLocked && playerState.queue.size > 1,
                                    animateFire = false,
                                    personalTopTrackIds = personalTopTrackIds,
                                    playStatsPeriod = playStatsPeriod,
                                    listeningStats = listeningStats,
                                    audioEnergyProvider = audioEnergyProvider,
                                    onOpenTrackMenu = {},
                                    onSelect = {},
                                    onRemove = {},
                                )
                            },
                        ) { previewEntries, draggedKey ->
                            LazyColumn(
                                state = queueListState,
                                flingBehavior = rememberPlatterFlingBehavior(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .platterJellyOverscroll(allowStartBounce = LocalPlatformUiActions.current.isDesktop, allowEndBounce = true),
                                contentPadding = PaddingValues(vertical = 4.dp),
                                userScrollEnabled = draggedKey == null,
                            ) {
                                itemsIndexed(
                                    items = previewEntries,
                                    key = { _, entry -> entry.key },
                                    contentType = { _, _ -> "miniQueueRow" },
                                ) { _, entry ->
                                    val isDraggingRow = draggedKey == entry.key
                                    val rowMod = if (isDraggingRow) {
                                        Modifier.fillMaxWidth().alpha(0f)
                                    } else {
                                        Modifier.fillMaxWidth().animateItem(
                                            fadeInSpec = tween(160),
                                            fadeOutSpec = tween(140),
                                            placementSpec = spring(
                                                dampingRatio = 0.88f,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        )
                                    }
                                    Box(modifier = rowMod) {
                                        MiniQueueTrackRow(
                                            origIndex = entry.origIndex,
                                            track = entry.track,
                                            isCurrent = entry.origIndex == playerState.currentIndex,
                                            isDragging = false,
                                            canReorder = !queueEditLocked && playerState.queue.size > 1,
                                            animateFire = false,
                                            personalTopTrackIds = personalTopTrackIds,
                                            playStatsPeriod = playStatsPeriod,
                                            listeningStats = listeningStats,
                                            audioEnergyProvider = audioEnergyProvider,
                                            onOpenTrackMenu = {
                                                if (draggedKey == null) onOpenTrackMenu(entry.track)
                                            },
                                            onSelect = {
                                                if (draggedKey == null) onSelectQueueIndex(entry.origIndex)
                                            },
                                            onRemove = {
                                                if (draggedKey == null) onRemoveQueueIndex(entry.origIndex)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { sz ->
                            if (sz.height > 0) collapsedRowHeightPx = sz.height.toFloat()
                        }
                        .pointerInput(hapticsEnabled, skipLocked) {
                            var didTickThreshold = false
                            val velTracker = VelocityTracker()
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    didTickThreshold = false
                                    velTracker.resetTracking()
                                    activeDragPx = swipeAnim.value
                                    isDraggingSwipe = true
                                },
                                onDragCancel = {
                                    val dx = activeDragPx
                                    isDraggingSwipe = false
                                    activeDragPx = 0f
                                    scope.launch {
                                        swipeAnim.snapTo(dx)
                                        swipeAnim.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 300f),
                                        )
                                    }
                                },
                                onDragEnd = {
                                    val dx = activeDragPx
                                    val vx = velTracker.calculateVelocity().x
                                    isDraggingSwipe = false
                                    activeDragPx = 0f
                                    if (!latestSkipLocked) {
                                        when {
                                            (dx <= -swipeThresholdPx || (vx <= -720f && dx <= -16f)) && latestHasNext -> {
                                                lastSwipeDir = 1
                                                latestOnNext()
                                            }
                                            dx >= swipeThresholdPx || (vx >= 720f && dx >= 16f) -> {
                                                lastSwipeDir = -1
                                                latestOnPrev()
                                            }
                                        }
                                    }
                                    scope.launch {
                                        swipeAnim.snapTo(dx)
                                        swipeAnim.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 300f),
                                            initialVelocity = vx * 0.45f,
                                        )
                                    }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    if (latestSkipLocked) return@detectHorizontalDragGestures
                                    change.consume()
                                    velTracker.addPosition(change.uptimeMillis, change.position)
                                    val nextVal = activeDragPx + dragAmount
                                    val clamped = if (nextVal < 0f && !latestHasNext) {
                                        nextVal * 0.25f
                                    } else {
                                        nextVal.coerceIn(-swipeThresholdPx * 1.6f, swipeThresholdPx * 1.6f)
                                    }
                                    activeDragPx = clamped
                                    if (hapticsEnabled && !didTickThreshold && kotlin.math.abs(clamped) >= swipeThresholdPx) {
                                        didTickThreshold = true
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                            )
                        }
                        .padding(start = 10.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AnimatedContent(
                        targetState = track,
                        contentKey = { it.id },
                        transitionSpec = {
                            val dir = lastSwipeDir
                            (slideInHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                initialOffsetX = { w -> dir * (w / 5).coerceAtLeast(18) },
                            ) + fadeIn(tween(190)))
                                .togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = tween(190, easing = FastOutSlowInEasing),
                                        targetOffsetX = { w -> -dir * (w / 5).coerceAtLeast(18) },
                                    ) + fadeOut(tween(150)),
                                )
                        },
                        modifier = Modifier.weight(1f),
                        label = "miniIslandTrackContent",
                    ) { shownTrack ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.surfaceVariant)
                                    .clickable(onClick = onOpenPlayer),
                                contentAlignment = Alignment.Center,
                            ) {
                                val coverUrl = shownTrack.coverUrl(200)
                                if (coverUrl != null) {
                                    AsyncImage(
                                        model = coverUrl,
                                        contentDescription = shownTrack.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Album,
                                        contentDescription = null,
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = onToggleExpandQueue)
                                    .padding(vertical = 2.dp, horizontal = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(0.dp),
                            ) {
                                val marqueeIter = if (LocalPlatterAnimationsActive.current) Int.MAX_VALUE else 0
                                Text(
                                    text = shownTrack.title,
                                    fontSize = 13.5.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.platterSlowMarquee(marqueeIter > 0),
                                )
                                Text(
                                    text = shownTrack.artists,
                                    fontSize = 11.5.sp,
                                    lineHeight = 14.sp,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    modifier = Modifier.platterSlowMarquee(marqueeIter > 0),
                                )
                            }
                        }
                    }

                    val canReact = !track.id.startsWith("local_")
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .graphicsLayer { alpha = if (canReact) 1f else 0.36f }
                            .liquidGlass(
                                cornerRadius = 18.dp,
                                isDark = deckColors.isDark,
                                tint = if (isDisliked) colorScheme.error else glassTint,
                                useContentBackdrop = false,
                                blurRadius = 0.dp,
                                refractionThickness = 12.dp,
                                dispersion = 4.0f,
                                shapeOverride = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        HoldReactionButton(
                            isActive = isDisliked,
                            enabled = canReact,
                            hapticsEnabled = hapticsEnabled,
                            celebrateOnComplete = false,
                            activeColor = colorScheme.error,
                            inactiveColor = colorScheme.onSurfaceVariant,
                            size = 36.dp,
                            onTriggered = onToggleDislike,
                            onBurst = {},
                        ) { tint ->
                            val liveAccentProvider = LocalPlatterLiveAccentProvider.current
                            CrossedHeartIcon(
                                isDisliked = isDisliked,
                                tint = tint,
                                modifier = Modifier.size(18.dp),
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

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .graphicsLayer { alpha = if (canReact) 1f else 0.36f }
                            .liquidGlass(
                                cornerRadius = 18.dp,
                                isDark = deckColors.isDark,
                                tint = if (isLiked) LikedPink else glassTint,
                                useContentBackdrop = false,
                                blurRadius = 0.dp,
                                refractionThickness = 12.dp,
                                dispersion = 4.0f,
                                shapeOverride = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        HoldReactionButton(
                            isActive = isLiked,
                            enabled = canReact,
                            hapticsEnabled = hapticsEnabled,
                            celebrateOnComplete = !isLiked,
                            activeColor = LikedPink,
                            inactiveColor = colorScheme.onSurfaceVariant,
                            size = 36.dp,
                            onTriggered = onToggleLike,
                            onBurst = { onFireworkBurst(true) },
                        ) { tint ->
                            val liveAccentProvider = LocalPlatterLiveAccentProvider.current
                            if (liveAccentProvider != null) {
                                LiveTintedIcon(
                                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isLiked) strings.unlikeDesc else strings.likeDesc,
                                    tintProvider = { if (isLiked) LikedPink else liveAccentProvider().onSurfaceVariant },
                                    modifier = Modifier.size(19.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isLiked) strings.unlikeDesc else strings.likeDesc,
                                    tint = tint,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }

                    val playInteraction = remember { MutableInteractionSource() }
                    val playPressed by playInteraction.collectIsPressedAsState()
                    val playScale by animateFloatAsState(
                        targetValue = if (playPressed && !controlsLocked) 0.91f else 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
                        label = "miniPlayScale",
                    )
                    val playRimBrush = remember(deckColors.isDark) {
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (deckColors.isDark) 0.38f else 0.68f),
                            1f to Color.White.copy(alpha = 0.06f),
                        )
                    }
                    val playSheenBrush = remember(colorScheme.primary, deckColors.isDark) {
                        Brush.radialGradient(
                            0.0f to colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.44f else 0.76f),
                            1.0f to colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.18f else 0.54f),
                        )
                    }
                    val playGlyphColor = if (deckColors.isDark) Color.White else colorScheme.onPrimary

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer {
                                scaleX = playScale
                                scaleY = playScale
                                alpha = if (controlsLocked) 0.42f else 1f
                            }
                            .liquidGlass(
                                cornerRadius = 22.dp,
                                isDark = deckColors.isDark,
                                tint = colorScheme.primary,
                                strong = true,
                                useContentBackdrop = false,
                                blurRadius = 0.dp,
                                refractionThickness = 18.dp,
                                dispersion = 4.6f,
                                glareFactor = 0.34f,
                                shapeOverride = CircleShape,
                            )
                            .background(brush = playSheenBrush, shape = CircleShape)
                            .border(border = BorderStroke(1.dp, playRimBrush), shape = CircleShape)
                            .clickable(
                                interactionSource = playInteraction,
                                indication = null,
                                enabled = !controlsLocked,
                                role = Role.Button,
                                onClick = onTogglePlayPause,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playerState.isPlaying) strings.pauseDesc else strings.playDesc,
                            tint = playGlyphColor,
                            modifier = Modifier.size(25.dp),
                        )
                    }
                }
                MiniPlayerProgressTrack(
                    positionMsFlow = positionMsFlow,
                    playerState = playerState,
                    enabled = !controlsLocked,
                    onSeekPreviewChanged = { frac, ms ->
                        seekPreviewState.value = if (frac != null && ms != null) frac to ms else null
                    },
                    onSeekToMs = onSeekToMs,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 24.dp)
                        .onGloballyPositioned { trackCoords = it },
                )
            }
        }
        }

        MiniPlayerSeekPreviewPill(
            seekPreviewState = seekPreviewState,
            barCoordsProvider = { barCoords },
            trackCoordsProvider = { trackCoords },
        )
    }
}

@Composable
private fun MiniPlayerSeekPreviewPill(
    seekPreviewState: MutableState<Pair<Float, Long>?>,
    barCoordsProvider: () -> LayoutCoordinates?,
    trackCoordsProvider: () -> LayoutCoordinates?,
) {
    val activeSeek = seekPreviewState.value ?: return
    val bc = barCoordsProvider() ?: return
    val tc = trackCoordsProvider() ?: return
    if (!bc.isAttached || !tc.isAttached) return
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val density = LocalDensity.current
    var seekPillWidthPx by remember { mutableIntStateOf(0) }
    val (frac, previewMs) = activeSeek
    val thumbLocalPos = bc.localPositionOf(tc, Offset(tc.size.width * frac, 0f))
    val pillHalfW = (seekPillWidthPx / 2f).coerceAtLeast(with(density) { 20.dp.toPx() })
    val clampedX = (thumbLocalPos.x - pillHalfW)
        .coerceIn(0f, (bc.size.width.toFloat() - pillHalfW * 2f).coerceAtLeast(0f))
    val offsetY = (thumbLocalPos.y - with(density) { 28.dp.toPx() }).roundToInt()
    Surface(
        shape = CircleShape,
        color = if (deckColors.isDark) {
            Color(0xFF0E141E).copy(alpha = 0.56f)
        } else {
            Color.White.copy(alpha = 0.62f)
        },
        border = BorderStroke(0.75.dp, colorScheme.primary.copy(alpha = 0.52f)),
        shadowElevation = 4.dp,
        modifier = Modifier
            .onGloballyPositioned { seekPillWidthPx = it.size.width }
            .offset { IntOffset(clampedX.roundToInt(), offsetY) }
            .liquidGlass(
                cornerRadius = 50.dp,
                isDark = deckColors.isDark,
                tint = colorScheme.primary.copy(alpha = 0.28f),
                strong = false,
                useContentBackdrop = true,
                blurRadius = 12.dp,
                refractionThickness = 8.dp,
                dispersion = 2.8f,
                shapeOverride = CircleShape,
            ),
    ) {
        Text(
            text = formatDurationMs(previewMs),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MiniQueueTrackRow(
    origIndex: Int,
    track: Track,
    isCurrent: Boolean,
    isDragging: Boolean,
    canReorder: Boolean,
    animateFire: Boolean,
    personalTopTrackIds: Set<String>,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    audioEnergyProvider: () -> Float,
    onOpenTrackMenu: () -> Unit,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val popularTrackIds = LocalPopularTrackIds.current
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (!isDragging) {
                    Modifier.combinedClickable(
                        onClick = onSelect,
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenTrackMenu()
                        },
                    )
                } else {
                    Modifier
                },
            ),
        shape = RoundedCornerShape(if (isDragging) 14.dp else 0.dp),
        color = when {
            isDragging -> colorScheme.primary
                .copy(alpha = if (deckColors.isDark) 0.24f else 0.18f)
                .compositeOver(
                    if (deckColors.isDark) Color(0xFF0E131D).copy(alpha = 0.36f) else Color.White.copy(alpha = 0.44f),
                )
            isCurrent -> colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.16f else 0.10f)
            else -> Color.Transparent
        },
        border = if (isDragging) BorderStroke(1.5.dp, colorScheme.primary) else null,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VerticalTrackIndexLabel(
                indexNumber = origIndex + 1,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                color = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant,
            )
            VinylTrackCover(
                coverUrl = track.coverUrl(200),
                size = 42.dp,
                isActive = isCurrent,
                isPopular = track.isPopular || popularTrackIds.contains(track.id),
                isPersonalTop = personalTopTrackIds.contains(track.id),
                playCount = listeningStats.countFor(track.id, PlayStatsPeriod.ALL_TIME, 0),
                playStatsPeriod = playStatsPeriod,
                showCornerRibbon = false,
                audioEnergyProvider = audioEnergyProvider,
                animateEffects = animateFire,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                Text(
                    text = track.title,
                    fontSize = 12.5.sp,
                    lineHeight = 15.sp,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isCurrent) colorScheme.primary else colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artists,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (canReorder) {
                Box(
                    modifier = Modifier.size(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = strings.reorderTrackDesc,
                        tint = if (isDragging) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .then(if (!isDragging) Modifier.clickable(onClick = onRemove) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.removeFromQueueAction,
                        tint = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

