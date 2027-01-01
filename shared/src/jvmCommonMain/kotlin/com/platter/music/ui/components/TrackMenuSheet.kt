package com.platter.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.platter.music.data.api.FriendSummaryDto
import com.platter.music.data.api.RztLookupState
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.playback.SleepTimerState
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.PlatterHaptic
import com.platter.music.ui.player.extractCopyableLyrics
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassSurface
import com.platter.music.ui.theme.modalGlassContainerColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun buildTrackShareText(track: Track): String {
    val artistPrefix = track.artists.takeIf { it.isNotBlank() }?.let { "$it — " }.orEmpty()
    if (track.id.startsWith("local_") || track.id.startsWith("up_")) {
        return "$artistPrefix${track.title}"
    }
    val trackUrl = if (!track.albumId.isNullOrBlank()) {
        "https://music.yandex.ru/album/${track.albumId}/track/${track.id}"
    } else {
        "https://music.yandex.ru/track/${track.id}"
    }
    return "$artistPrefix${track.title}\n$trackUrl"
}

internal val SleepMoonIconVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "SleepMoon",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(13.11f, 4.08f)
            arcTo(
                horizontalEllipseRadius = 8.0f,
                verticalEllipseRadius = 8.0f,
                theta = 0f,
                isMoreThanHalf = true,
                isPositiveArc = false,
                x1 = 19.25f,
                y1 = 15.38f,
            )
            arcTo(
                horizontalEllipseRadius = 6.8f,
                verticalEllipseRadius = 6.8f,
                theta = 0f,
                isMoreThanHalf = false,
                isPositiveArc = true,
                x1 = 13.11f,
                y1 = 4.08f,
            )
            close()
        }
    }.build()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackMenuSheet(
    track: Track,
    isLiked: Boolean,
    isDisliked: Boolean,
    isOffline: Boolean,
    isCurrentTrack: Boolean,
    primaryArtistAvatarUrl: String?,
    isShuffleEnabled: Boolean? = null,
    repeatMode: RepeatMode? = null,
    onToggleShuffle: (() -> Unit)? = null,
    onCycleRepeat: (() -> Unit)? = null,
    onOpenPlayer: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onStartWave: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    canEnqueueInRoom: Boolean = true,
    canEditQueue: Boolean = true,
    playbackLocked: Boolean = false,
    onOpenDetails: () -> Unit,
    rztState: RztLookupState = RztLookupState.Idle,
    onOpenRzt: () -> Unit = {},
    onToggleDislike: () -> Unit,
    onFetchLyrics: suspend (String) -> LyricsResult,
    removeActionLabel: String? = null,
    onRemoveAction: (() -> Unit)? = null,
    flipFromDisc: Boolean = false,
    onFlipProgressChanged: ((Float) -> Unit)? = null,
    sleepTimerState: SleepTimerState = SleepTimerState(),
    onSetSleepTimerMinutes: ((Int) -> Unit)? = null,
    onSetSleepTimerEndOfTrack: (() -> Unit)? = null,
    onCancelSleepTimer: (() -> Unit)? = null,
    onShareTrackToFriend: ((Track) -> Unit)? = null,
    onOpenShareSheet: (() -> Unit)? = null,
    commentsCount: Int = 0,
    onOpenComments: (() -> Unit)? = null,
    onOpenCustomLyrics: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var showArtistPicker by remember(track.id) { mutableStateOf(false) }
    var showLyricsModal by remember(track.id) { mutableStateOf(false) }
    var showSleepTimerControls by remember { mutableStateOf(false) }
    var customSleepMinutesDraft by remember { mutableStateOf("") }
    var isLyricsLoading by remember(track.id) { mutableStateOf(false) }
    var lyricsReloadSeq by remember(track.id) { mutableStateOf(0) }
    var fetchedLyrics by remember(track.id) { mutableStateOf<LyricsResult>(LyricsResult.Unavailable) }

    var isExiting by remember { mutableStateOf(false) }
    val flipAnim = remember { Animatable(0f) }
    val sheetOpenAnim = remember { Animatable(if (flipFromDisc) 1f else 0f) }
    var flipScrubbing by remember { mutableStateOf(false) }
    val latestOnFlipProgressChanged by rememberUpdatedState(onFlipProgressChanged)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val scrollState = rememberScrollState()

    val swipeState = rememberVerticalSheetSwipeState(
        isAtTop = { scrollState.value == 0 },
        isScrollInProgress = { scrollState.isScrollInProgress },
        onDismiss = {
            if (!isExiting) {
                isExiting = true
                latestOnDismiss()
            }
        },
    )

    fun finishFlipDismiss() {
        if (isExiting) return
        isExiting = true
        scope.launch {
            val cur = flipAnim.value.coerceIn(0f, 1f)
            val durMs = (620f * cur).roundToInt().coerceIn(180, 620)
            flipAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durMs, easing = CubicBezierEasing(0.30f, 0.0f, 0.22f, 1.0f)),
            ) {
                latestOnFlipProgressChanged?.invoke(value)
            }
            latestOnFlipProgressChanged?.invoke(0f)
            latestOnDismiss()
        }
    }

    val triggerDismiss: () -> Unit = {
        if (!isExiting && !swipeState.isDismissing) {
            if (flipFromDisc) {
                finishFlipDismiss()
            } else {
                isExiting = true
                scope.launch {
                    sheetOpenAnim.animateTo(0f, tween(290, easing = FastOutSlowInEasing))
                    latestOnDismiss()
                }
            }
        }
    }

    val flipDragDistancePx = with(density) { 260.dp.toPx() }
    val flipFlingVelPx = with(density) { 260.dp.toPx() }
    val flipNestedScroll = remember(flipFromDisc, flipDragDistancePx, flipFlingVelPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (flipFromDisc && !isExiting && source == NestedScrollSource.UserInput &&
                    flipAnim.value < 0.999f && available.y < 0f
                ) {
                    val deltaFrac = -available.y / flipDragDistancePx
                    val next = (flipAnim.value + deltaFrac).coerceIn(0.02f, 1f)
                    val consumedFrac = next - flipAnim.value
                    flipScrubbing = next < 0.999f
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        flipAnim.snapTo(next)
                        latestOnFlipProgressChanged?.invoke(next)
                    }
                    return Offset(0f, -consumedFrac * flipDragDistancePx)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (flipFromDisc && !isExiting && source == NestedScrollSource.UserInput &&
                    scrollState.value == 0 && available.y > 0f
                ) {
                    flipScrubbing = true
                    val next = (flipAnim.value - available.y / flipDragDistancePx).coerceIn(0.02f, 1f)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        flipAnim.snapTo(next)
                        latestOnFlipProgressChanged?.invoke(next)
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (flipFromDisc && !isExiting && (flipScrubbing || flipAnim.value < 0.998f)) {
                    flipScrubbing = false
                    val shouldDismiss = flipAnim.value <= 0.78f ||
                        (available.y > flipFlingVelPx && flipAnim.value < 0.96f)
                    if (shouldDismiss) {
                        finishFlipDismiss()
                    } else {
                        flipAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.90f, stiffness = 240f),
                        ) {
                            latestOnFlipProgressChanged?.invoke(value)
                        }
                    }
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    var flipHandleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val flipHandleModifier = if (flipFromDisc) {
        Modifier
            .onGloballyPositioned { flipHandleCoords = it }
            .pointerInput(flipDragDistancePx, flipFlingVelPx) {
                val velTracker = VelocityTracker()
                var startRootY = 0f
                var prevRootY = 0f
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        if (isExiting) return@detectVerticalDragGestures
                        velTracker.resetTracking()
                        flipScrubbing = true
                        val coords = flipHandleCoords?.takeIf { it.isAttached }
                        val rootOffset = coords?.localToRoot(startOffset) ?: startOffset
                        startRootY = rootOffset.y
                        prevRootY = rootOffset.y
                    },
                    onDragEnd = {
                        if (isExiting) return@detectVerticalDragGestures
                        flipScrubbing = false
                        val vy = velTracker.calculateVelocity().y
                        val shouldDismiss = flipAnim.value <= 0.78f ||
                            (vy > flipFlingVelPx && flipAnim.value < 0.96f)
                        if (shouldDismiss) {
                            finishFlipDismiss()
                        } else {
                            scope.launch {
                                flipAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 240f),
                                ) {
                                    latestOnFlipProgressChanged?.invoke(value)
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        flipScrubbing = false
                        if (!isExiting) {
                            scope.launch {
                                flipAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 240f),
                                ) {
                                    latestOnFlipProgressChanged?.invoke(value)
                                }
                            }
                        }
                    },
                ) { change, dragAmount ->
                    if (isExiting) return@detectVerticalDragGestures
                    change.consume()
                    val coords = flipHandleCoords?.takeIf { it.isAttached }
                    val rootPos = coords?.localToRoot(change.position) ?: change.position
                    val deltaY = if (coords != null) (rootPos.y - prevRootY) else dragAmount
                    prevRootY = rootPos.y
                    velTracker.addPosition(change.uptimeMillis, Offset(rootPos.x, rootPos.y - startRootY))
                    val next = (flipAnim.value - deltaY / flipDragDistancePx).coerceIn(0.02f, 1f)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        flipAnim.snapTo(next)
                        latestOnFlipProgressChanged?.invoke(next)
                    }
                }
            }
    } else {
        swipeState.handleDragModifier
    }

    PlatformBackHandler(
        onBack = {
            when {
                showLyricsModal -> showLyricsModal = false
                showArtistPicker -> showArtistPicker = false
                else -> triggerDismiss()
            }
        },
    )
    DisposableEffect(Unit) {
        onDispose { latestOnFlipProgressChanged?.invoke(0f) }
    }
    LaunchedEffect(flipFromDisc) {
        if (flipFromDisc) {
            withFrameNanos { }
            flipAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(820, easing = CubicBezierEasing(0.30f, 0.0f, 0.22f, 1.0f)),
            ) {
                latestOnFlipProgressChanged?.invoke(value)
            }
        } else {
            withFrameNanos { }
            sheetOpenAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 210f),
            )
        }
    }

    LaunchedEffect(showLyricsModal, track.id, lyricsReloadSeq) {
        if (showLyricsModal) {
            isLyricsLoading = true
            fetchedLyrics = runCatching { onFetchLyrics(track.id) }.getOrDefault(LyricsResult.Unavailable)
            isLyricsLoading = false
        }
    }

    val cardFill = if (deckColors.isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.54f)
    val cardBorder = BorderStroke(
        0.8.dp,
        if (deckColors.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
    )
    val hairlineColor = if (deckColors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.10f)
    val isLocalTrack = track.id.startsWith("local_")
    val lyricsHideAlpha by animateFloatAsState(
        targetValue = if (showLyricsModal) 0f else 1f,
        animationSpec = tween(160),
        label = "trackMenuLyricsHideAlpha",
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val baseScrim = glassSheetScrimColor(deckColors.isDark)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val reveal = if (flipFromDisc) {
                        flipAnim.value.coerceIn(0f, 1f)
                    } else {
                        sheetOpenAnim.value.coerceIn(0f, 1f)
                    }
                    alpha = reveal * lyricsHideAlpha
                }
                .background(baseScrim.copy(alpha = (baseScrim.alpha * 0.78f).coerceIn(0f, 0.75f)))
                .clickable(
                    enabled = !showLyricsModal && !isExiting,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = triggerDismiss,
                ),
        )

        val sheetContainerContent: @Composable () -> Unit = {
            var restingSheetPos by remember { mutableStateOf(Offset.Unspecified) }
            // Attach nestedScroll & pointer drag OUTSIDE graphicsLayer so pointer coordinates do not oscillate.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .nestedScroll(if (flipFromDisc) flipNestedScroll else swipeState.nestedScrollConnection)
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInRoot()
                        if (restingSheetPos != pos) {
                            restingSheetPos = pos
                        }
                    }
                    .onSizeChanged { swipeState.sheetHeightPx = it.height.toFloat() },
            ) {
                    val sheetShape = RoundedCornerShape(24.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val dragY = swipeState.dragOffsetY.value.coerceAtLeast(0f)
                                if (flipFromDisc) {
                                    transformOrigin = TransformOrigin(0.5f, 0.44f)
                                    val p = flipAnim.value.coerceIn(0f, 1f)
                                    val menuFrac = if (p <= 0.5f) 0f else ((p - 0.5f) / 0.5f).coerceIn(0f, 1f)
                                    if (p <= 0.5f) {
                                        alpha = 0f
                                        rotationX = -90f
                                        scaleX = 0.88f
                                        scaleY = 0.88f
                                        translationY = -40.dp.toPx()
                                    } else {
                                        cameraDistance = 16f * this.density
                                        rotationX = -90f * (1f - menuFrac)
                                        val s = 0.88f + 0.12f * menuFrac
                                        scaleX = s
                                        scaleY = s
                                        translationY = -(1f - menuFrac) * 40.dp.toPx()
                                        alpha = ((p - 0.5f) / 0.05f).coerceIn(0f, 1f) * lyricsHideAlpha
                                    }
                                } else {
                                    val openF = sheetOpenAnim.value.coerceIn(0f, 1f)
                                    val slideDist = swipeState.sheetHeightPx.takeIf { it > 0f }?.times(0.45f)
                                        ?: 180.dp.toPx()
                                    translationY = (1f - openF) * slideDist + dragY
                                    alpha = (openF * 1.35f).coerceIn(0f, 1f) * lyricsHideAlpha
                                }
                            },
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(
                                    cornerRadius = 24.dp,
                                    isDark = deckColors.isDark,
                                    tint = colorScheme.primary,
                                    strong = true,
                                    useContentBackdrop = !flipFromDisc,
                                    blurRadius = if (flipFromDisc) 0.dp else 12.dp,
                                    refractionThickness = 16.dp,
                                    dispersion = 4.4f,
                                    shapeOverride = sheetShape,
                                    translationOffsetProvider = if (flipFromDisc) {
                                        null
                                    } else {
                                        {
                                            val openF = sheetOpenAnim.value.coerceIn(0f, 1f)
                                            val slideDist = swipeState.sheetHeightPx.takeIf { it > 0f }?.times(0.45f) ?: 0f
                                            Offset(0f, (1f - openF) * slideDist + swipeState.dragOffsetY.value.coerceAtLeast(0f))
                                        }
                                    },
                                    backdropMinIntervalMs = 56L,
                                    restingRootPositionProvider = if (flipFromDisc) {
                                        { restingSheetPos }
                                    } else {
                                        null
                                    },
                                )
                                .drawWithContent {
                                    drawContent()
                                    if (flipFromDisc) {
                                        val p = flipAnim.value
                                        if (p in 0.50f..0.98f) {
                                            val menuFrac = ((p - 0.5f) / 0.5f).coerceIn(0f, 1f)
                                            val edgeStrength = sin((1f - menuFrac) * (PI.toFloat() * 0.5f))
                                            val rimH = (4.dp.toPx() * edgeStrength).coerceAtLeast(0.5f)
                                            drawRect(
                                                color = Color.White.copy(alpha = 0.24f * edgeStrength),
                                                topLeft = Offset(0f, 0f),
                                                size = Size(size.width, rimH),
                                            )
                                        }
                                    }
                                }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            ),
                        shape = sheetShape,
                        color = Color.Transparent,
                        contentColor = colorScheme.onSurface,
                        shadowElevation = 0.dp,
                    ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 660.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(flipHandleModifier)
                                .padding(top = 12.dp, bottom = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            SheetHandleOrDesktopClose(
                                onDismiss = { triggerDismiss() },
                                handleColor = colorScheme.outline.copy(alpha = 0.72f),
                                handleWidth = 40.dp,
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .platterJellyOverscroll(allowStartBounce = uiActions.isDesktop, allowEndBounce = true)
                                .verticalScroll(scrollState)
                                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                    val openArtistPickerMenu = LocalOpenArtistPickerMenu.current
                    val artistRowBoundsRef = remember { arrayOfNulls<Rect>(1) }
                    val isUploadedTrack = track.id.startsWith("up_")
                    var linkCopied by remember(track.id) { mutableStateOf(false) }
                    LaunchedEffect(linkCopied) {
                        if (linkCopied) {
                            delay(1600L)
                            linkCopied = false
                        }
                    }

                    // 1. Compact Glass Track Header Card with inline Like / Dislike
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = cardFill,
                        border = cardBorder,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = !track.albumId.isNullOrBlank() && !isLocalTrack) {
                                            onDismiss()
                                            onOpenAlbum()
                                        }
                                        .padding(2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val coverUrl = track.coverUrl(300)
                                        if (coverUrl != null) {
                                            AsyncImage(
                                                model = coverUrl,
                                                contentDescription = strings.coverDesc,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(
                                                Icons.Rounded.Album,
                                                contentDescription = null,
                                                tint = colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(24.dp),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        val metaLine = buildString {
                                            append(formatDurationMs(track.durationMs))
                                            track.albumTitle?.takeIf { it.isNotBlank() }?.let { alb ->
                                                append(" · ")
                                                append(alb)
                                            }
                                        }
                                        Text(
                                            text = metaLine,
                                            fontSize = 11.5.sp,
                                            color = colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Surface(
                                    onClick = onToggleLike,
                                    enabled = !isLocalTrack,
                                    shape = CircleShape,
                                    color = if (isLiked) LikedPink.copy(alpha = if (deckColors.isDark) 0.22f else 0.16f) else Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.44f),
                                    border = BorderStroke(
                                        0.8.dp,
                                        if (isLiked) LikedPink.copy(alpha = 0.55f) else Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.56f),
                                    ),
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = if (isLiked) strings.likedAction else strings.likeAction,
                                            tint = when {
                                                isLocalTrack -> colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                                isLiked -> LikedPink
                                                else -> colorScheme.onSurface
                                            },
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                                Surface(
                                    onClick = {
                                        onToggleDislike()
                                        onDismiss()
                                    },
                                    enabled = !isLocalTrack,
                                    shape = CircleShape,
                                    color = if (isDisliked) colorScheme.error.copy(alpha = 0.20f) else Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.44f),
                                    border = BorderStroke(
                                        0.8.dp,
                                        if (isDisliked) colorScheme.error.copy(alpha = 0.55f) else Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.56f),
                                    ),
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CrossedHeartIcon(
                                            isDisliked = isDisliked,
                                            tint = when {
                                                isLocalTrack -> colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                                isDisliked -> colorScheme.error
                                                else -> colorScheme.onSurface
                                            },
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = hairlineColor,
                            )

                            val refs = track.artistRefs
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned { coords -> artistRowBoundsRef[0] = coords.boundsInRoot() }
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = refs.isNotEmpty()) {
                                        if (refs.size == 1) {
                                            onDismiss()
                                            onOpenArtist(refs[0].id, refs[0].name)
                                        } else if (refs.size > 1) {
                                            val anchor = artistRowBoundsRef[0]
                                            if (openArtistPickerMenu != null && anchor != null) {
                                                openArtistPickerMenu(
                                                    ArtistPickerMenuRequest(
                                                        artists = refs,
                                                        anchorBounds = anchor,
                                                        popupAbove = false,
                                                        onSelectArtist = { ref ->
                                                            onDismiss()
                                                            onOpenArtist(ref.id, ref.name)
                                                        },
                                                    ),
                                                )
                                            } else {
                                                showArtistPicker = true
                                            }
                                        }
                                    }
                                    .padding(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (primaryArtistAvatarUrl != null) {
                                        AsyncImage(
                                            model = primaryArtistAvatarUrl,
                                            contentDescription = track.artists,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = track.artists.ifBlank { strings.unknownArtist },
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (refs.size > 1) {
                                    Surface(
                                        shape = CircleShape,
                                        color = colorScheme.primary.copy(alpha = 0.16f),
                                        modifier = Modifier.padding(end = 6.dp),
                                    ) {
                                        Text(
                                            text = refs.size.toString(),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp),
                                        )
                                    }
                                }
                                if (refs.isNotEmpty()) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    // 2. Compact Action Grid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TrackMenuGridTile(
                            icon = Icons.Rounded.GraphicEq,
                            label = strings.myWaveTitle,
                            accent = true,
                            enabled = !playbackLocked && !isLocalTrack && !isUploadedTrack,
                            fill = cardFill,
                            border = cardBorder,
                            onClick = {
                                onDismiss()
                                onStartWave()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        TrackMenuGridTile(
                            icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            label = strings.addToPlaylistAction,
                            fill = cardFill,
                            border = cardBorder,
                            onClick = {
                                onDismiss()
                                onAddToPlaylist()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (canEnqueueInRoom) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TrackMenuGridTile(
                                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                label = strings.playNextAction,
                                fill = cardFill,
                                border = cardBorder,
                                onClick = {
                                    onDismiss()
                                    onPlayNext()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            TrackMenuGridTile(
                                icon = Icons.Rounded.AddToQueue,
                                label = strings.addToQueueAction,
                                fill = cardFill,
                                border = cardBorder,
                                onClick = {
                                    onDismiss()
                                    onAddToQueue()
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!isLocalTrack) {
                            TrackMenuGridTile(
                                icon = if (isOffline) DownloadedTrayIconVector else Icons.Rounded.Download,
                                label = if (isOffline) strings.downloadedAction else strings.downloadAction,
                                accent = isOffline,
                                fill = cardFill,
                                border = cardBorder,
                                onClick = onDownload,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (onShareTrackToFriend != null && !isLocalTrack) {
                            TrackMenuGridTile(
                                icon = Icons.Rounded.ChatBubbleOutline,
                                label = strings.sendToChatAction,
                                accent = true,
                                fill = cardFill,
                                border = cardBorder,
                                onClick = {
                                    uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                                    onDismiss()
                                    onShareTrackToFriend(track)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        TrackMenuGridTile(
                            icon = Icons.Rounded.Share,
                            label = strings.shareAction,
                            fill = cardFill,
                            border = cardBorder,
                            onClick = {
                                if (onOpenShareSheet != null) {
                                    onOpenShareSheet()
                                } else {
                                    uiActions.shareText(strings.shareTrackChooserTitle, buildTrackShareText(track))
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (isShuffleEnabled != null && repeatMode != null && onToggleShuffle != null && onCycleRepeat != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PlaybackModePill(
                                icon = Icons.Rounded.Shuffle,
                                label = strings.shuffleModeLabel(isShuffleEnabled),
                                active = isShuffleEnabled,
                                enabled = canEditQueue,
                                onClick = onToggleShuffle,
                                modifier = Modifier.weight(1f),
                            )
                            PlaybackModePill(
                                icon = if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                label = strings.repeatModeLabel(repeatMode),
                                active = repeatMode != RepeatMode.OFF,
                                enabled = canEditQueue,
                                onClick = onCycleRepeat,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // 3. Single Unified Tools & Info Card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = cardFill,
                        border = cardBorder,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            var hasPrev = false
                            if (!isCurrentTrack) {
                                MenuSheetRow(
                                    icon = Icons.Rounded.Album,
                                    title = strings.openPlayer,
                                    onClick = {
                                        onDismiss()
                                        onOpenPlayer()
                                    },
                                )
                                hasPrev = true
                            }
                            if (onOpenComments != null) {
                                if (hasPrev) HorizontalDivider(color = hairlineColor)
                                MenuSheetRow(
                                    icon = Icons.Rounded.ChatBubbleOutline,
                                    title = strings.trackCommentsTitle,
                                    accent = commentsCount > 0,
                                    trailingText = if (commentsCount > 0) commentsCount.toString() else null,
                                    onClick = {
                                        onDismiss()
                                        onOpenComments()
                                    },
                                )
                                hasPrev = true
                            }
                            if (hasPrev) HorizontalDivider(color = hairlineColor)
                            MenuSheetRow(
                                icon = Icons.Rounded.Lyrics,
                                title = strings.showLyricsAction,
                                enabled = !isLocalTrack,
                                onClick = { showLyricsModal = true },
                            )
                            if (onOpenCustomLyrics != null) {
                                HorizontalDivider(color = hairlineColor)
                                MenuSheetRow(
                                    icon = Icons.Rounded.Edit,
                                    title = if (isLocalTrack) strings.editLyricsAction() else strings.customLyricsTitle(),
                                    onClick = {
                                        onDismiss()
                                        onOpenCustomLyrics()
                                    },
                                )
                            }
                            HorizontalDivider(color = hairlineColor)
                            MenuSheetRow(
                                icon = Icons.Rounded.Info,
                                title = strings.trackDetailsAction,
                                onClick = {
                                    onDismiss()
                                    onOpenDetails()
                                },
                            )
                            val rztAvailable = rztState is RztLookupState.Found
                            val rztScore = (rztState as? RztLookupState.Found)?.release?.totalScore
                            val rztNeedsVerify = rztState is RztLookupState.CaptchaRequired || rztState is RztLookupState.Unavailable
                            val rztEnabled = !isLocalTrack && !isUploadedTrack && rztState !is RztLookupState.NotFound
                            val rztTitle = if (rztNeedsVerify) {
                                "${strings.rztMenuAction} · ${strings.rztMenuVerifySub}"
                            } else {
                                strings.rztMenuAction
                            }
                            HorizontalDivider(color = hairlineColor)
                            MenuSheetRow(
                                icon = Icons.Rounded.Star,
                                title = rztTitle,
                                accent = rztAvailable,
                                trailingText = rztScore?.let { "$it/90" },
                                enabled = rztEnabled,
                                onClick = {
                                    onDismiss()
                                    onOpenRzt()
                                },
                            )
                            if (!isLocalTrack && !isUploadedTrack) {
                                HorizontalDivider(color = hairlineColor)
                                MenuSheetRow(
                                    icon = if (linkCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    title = if (linkCopied) strings.copiedShortLabel else strings.copyLinkAction,
                                    accent = linkCopied,
                                    onClick = {
                                        uiActions.copyToClipboard(strings.copyLinkAction, buildTrackShareText(track))
                                        linkCopied = true
                                    },
                                )
                            }
                            if (onSetSleepTimerMinutes != null || onSetSleepTimerEndOfTrack != null) {
                                val sleepBadge = when {
                                    sleepTimerState.untilTrackEnd -> strings.sleepTimerEndOfTrack
                                    sleepTimerState.remainingMs != null && sleepTimerState.remainingMs > 0L ->
                                        strings.formatSleepTimerRemaining(sleepTimerState.remainingMs)
                                    else -> null
                                }
                                HorizontalDivider(color = hairlineColor)
                                MenuSheetRow(
                                    icon = SleepMoonIconVector,
                                    title = strings.sleepTimerTitle,
                                    accent = sleepTimerState.isActive,
                                    trailingText = sleepBadge,
                                    onClick = { showSleepTimerControls = !showSleepTimerControls },
                                )
                                AnimatedVisibility(visible = showSleepTimerControls) {
                                    SleepTimerInlinePanel(
                                        sleepTimerState = sleepTimerState,
                                        customDraft = customSleepMinutesDraft,
                                        onCustomDraftChange = { input ->
                                            customSleepMinutesDraft = input.filter(Char::isDigit).take(3)
                                        },
                                        onPickMinutes = { mins ->
                                            onSetSleepTimerMinutes?.invoke(mins)
                                            showSleepTimerControls = false
                                        },
                                        onPickEndOfTrack = {
                                            onSetSleepTimerEndOfTrack?.invoke()
                                            showSleepTimerControls = false
                                        },
                                        onCancel = {
                                            onCancelSleepTimer?.invoke()
                                            showSleepTimerControls = false
                                        },
                                    )
                                }
                            }
                            if (removeActionLabel != null && onRemoveAction != null) {
                                HorizontalDivider(color = hairlineColor)
                                MenuSheetRow(
                                    icon = Icons.Rounded.DeleteOutline,
                                    title = removeActionLabel,
                                    titleColor = colorScheme.error,
                                    onClick = {
                                        onRemoveAction()
                                        onDismiss()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        }
        }
        }
        sheetContainerContent()

        if (showLyricsModal) {
            TrackLyricsModal(
                track = track,
                lyricsResult = fetchedLyrics,
                isLoading = isLyricsLoading,
                onRetry = { lyricsReloadSeq++ },
                onDismiss = { showLyricsModal = false },
            )
        }
    }

    if (showArtistPicker) {
        ArtistPickerDialog(
            artists = track.artistRefs,
            onSelectArtist = { ref ->
                showArtistPicker = false
                onDismiss()
                onOpenArtist(ref.id, ref.name)
            },
            onDismiss = { showArtistPicker = false },
        )
    }
}

@Composable
private fun PlaybackModePill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.alpha(if (enabled) 1f else 0.42f),
        shape = CircleShape,
        color = if (active) {
            colorScheme.primary.copy(alpha = 0.22f)
        } else {
            Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.56f)
        },
        border = BorderStroke(
            0.9.dp,
            if (active) colorScheme.primary else Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.64f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) colorScheme.primary else colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TrackMenuGridTile(
    icon: ImageVector,
    label: String,
    fill: Color,
    border: BorderStroke,
    accent: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val contentTint = when {
        !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
        accent -> colorScheme.primary
        else -> colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = if (accent && enabled) colorScheme.primary.copy(alpha = 0.16f) else fill,
        border = if (accent && enabled) BorderStroke(0.8.dp, colorScheme.primary.copy(alpha = 0.48f)) else border,
        modifier = modifier.height(44.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MenuSheetRow(
    icon: ImageVector?,
    title: String,
    customLeading: (@Composable () -> Unit)? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    accent: Boolean = false,
    trailingText: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(26.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (customLeading != null) {
                customLeading()
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = when {
                        !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        accent -> colorScheme.primary
                        else -> titleColor
                    },
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            fontSize = 14.5.sp,
            fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Medium,
            color = when {
                !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                accent -> colorScheme.primary
                else -> titleColor
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!trailingText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = CircleShape,
                color = colorScheme.primary.copy(alpha = 0.16f),
                border = BorderStroke(0.8.dp, colorScheme.primary.copy(alpha = 0.45f)),
            ) {
                Text(
                    text = trailingText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.primary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.5.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepTimerInlinePanel(
    sleepTimerState: SleepTimerState,
    customDraft: String,
    onCustomDraftChange: (String) -> Unit,
    onPickMinutes: (Int) -> Unit,
    onPickEndOfTrack: () -> Unit,
    onCancel: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val presets = listOf(15, 30, 45, 60)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { mins ->
                Surface(
                    onClick = { onPickMinutes(mins) },
                    shape = CircleShape,
                    color = Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.56f),
                    border = BorderStroke(0.9.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.64f)),
                ) {
                    Text(
                        text = strings.formatSleepTimerMinutes(mins),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
            Surface(
                onClick = onPickEndOfTrack,
                shape = CircleShape,
                color = if (sleepTimerState.untilTrackEnd) {
                    colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.56f)
                },
                border = BorderStroke(
                    0.9.dp,
                    if (sleepTimerState.untilTrackEnd) {
                        colorScheme.primary
                    } else {
                        Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.64f)
                    },
                ),
            ) {
                Text(
                    text = strings.sleepTimerEndOfTrack,
                    fontSize = 12.sp,
                    fontWeight = if (sleepTimerState.untilTrackEnd) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (sleepTimerState.untilTrackEnd) colorScheme.primary else colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
            if (sleepTimerState.isActive) {
                Surface(
                    onClick = onCancel,
                    shape = CircleShape,
                    color = colorScheme.error.copy(alpha = 0.14f),
                    border = BorderStroke(0.9.dp, colorScheme.error.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = strings.sleepTimerOff,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.error,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }
        val parsedCustom = customDraft.toIntOrNull()?.takeIf { it in 1..480 }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = customDraft,
                onValueChange = onCustomDraftChange,
                placeholder = { Text(strings.sleepTimerCustomLabel, fontSize = 12.sp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { if (parsedCustom != null) onPickMinutes(parsedCustom) },
                ),
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .trackTextInputFocus(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.56f),
                    unfocusedContainerColor = Color.White.copy(alpha = if (deckColors.isDark) 0.05f else 0.42f),
                    focusedBorderColor = colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.56f),
                    focusedTextColor = colorScheme.onSurface,
                    unfocusedTextColor = colorScheme.onSurface,
                ),
            )
            Surface(
                onClick = { if (parsedCustom != null) onPickMinutes(parsedCustom) },
                enabled = parsedCustom != null,
                shape = CircleShape,
                color = if (parsedCustom != null) {
                    colorScheme.primary.copy(alpha = 0.24f)
                } else {
                    Color.White.copy(alpha = if (deckColors.isDark) 0.05f else 0.32f)
                },
                border = BorderStroke(
                    0.9.dp,
                    if (parsedCustom != null) {
                        colorScheme.primary
                    } else {
                        Color.White.copy(alpha = if (deckColors.isDark) 0.12f else 0.40f)
                    },
                ),
            ) {
                Text(
                    text = strings.sleepTimerApply,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (parsedCustom != null) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
internal fun TrackLyricsModal(
    track: Track,
    lyricsResult: LyricsResult,
    isLoading: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()

    val sheetOpenAnim = remember { Animatable(0f) }
    var isExiting by remember { mutableStateOf(false) }
    var copiedJustNow by remember(track.id, lyricsResult) { mutableStateOf(false) }
    var showLyricsShareSheet by remember(track.id, lyricsResult) { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val swipeState = rememberVerticalSheetSwipeState(
        isAtTop = { scrollState.value == 0 },
        isScrollInProgress = { scrollState.isScrollInProgress },
        onDismiss = onDismiss,
    )

    val triggerDismiss: () -> Unit = {
        if (!isExiting && !swipeState.isDismissing) {
            isExiting = true
            scope.launch {
                sheetOpenAnim.animateTo(0f, tween(290, easing = FastOutSlowInEasing))
                onDismiss()
            }
        }
    }
    PlatformBackHandler(enabled = !showLyricsShareSheet, onBack = triggerDismiss)
    LaunchedEffect(Unit) {
        withFrameNanos { }
        sheetOpenAnim.animateTo(1f, spring(dampingRatio = 0.92f, stiffness = 210f))
    }
    LaunchedEffect(copiedJustNow) {
        if (copiedJustNow) {
            delay(1800L)
            copiedJustNow = false
        }
    }

    val copyableText = remember(lyricsResult) { extractCopyableLyrics(lyricsResult) }
    val cardFill = if (deckColors.isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.44f)
    val cardBorder = BorderStroke(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.56f))
    val modalShape = RoundedCornerShape(24.dp)
    val baseScrim = glassSheetScrimColor(deckColors.isDark)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = sheetOpenAnim.value.coerceIn(0f, 1f) }
                .background(baseScrim.copy(alpha = baseScrim.alpha * 0.78f))
                .clickable(
                    enabled = !isExiting,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = triggerDismiss,
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .nestedScroll(swipeState.nestedScrollConnection)
                .onSizeChanged { swipeState.sheetHeightPx = it.height.toFloat() },
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.82f)
                    .heightIn(min = 320.dp, max = 680.dp)
                    .graphicsLayer {
                        val openF = sheetOpenAnim.value.coerceIn(0f, 1f)
                        val slideDist = swipeState.sheetHeightPx.takeIf { it > 0f }?.times(0.45f)
                            ?: 180.dp.toPx()
                        translationY = (1f - openF) * slideDist + swipeState.dragOffsetY.value.coerceAtLeast(0f)
                        alpha = (openF * 1.35f).coerceIn(0f, 1f)
                    }
                    .liquidGlass(
                        cornerRadius = 24.dp,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary,
                        strong = true,
                        useContentBackdrop = true,
                        blurRadius = 12.dp,
                        refractionThickness = 16.dp,
                        dispersion = 4.4f,
                        shapeOverride = modalShape,
                        translationOffsetProvider = {
                            val openF = sheetOpenAnim.value.coerceIn(0f, 1f)
                            val slideDist = swipeState.sheetHeightPx.takeIf { it > 0f }?.times(0.45f) ?: 0f
                            Offset(0f, (1f - openF) * slideDist + swipeState.dragOffsetY.value.coerceAtLeast(0f))
                        },
                        backdropMinIntervalMs = 50L,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = modalShape,
                color = Color.Transparent,
                contentColor = colorScheme.onSurface,
                shadowElevation = 0.dp,
            ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (!uiActions.isDesktop) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(swipeState.handleDragModifier)
                                    .padding(top = 12.dp, bottom = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(40.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.outline.copy(alpha = 0.72f)),
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Album,
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(22.dp),
                                )
                                track.coverUrl(200)?.let { url ->
                                    AsyncImage(
                                        model = url,
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (track.artists.isNotBlank()) {
                                    Text(
                                        text = track.artists,
                                        fontSize = 12.5.sp,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            if (!isLoading && copyableText.isNotEmpty()) {
                                val pillFill = if (copiedJustNow) {
                                    colorScheme.primary.copy(alpha = 0.22f)
                                } else {
                                    Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.56f)
                                }
                                val pillBorder = if (copiedJustNow) {
                                    colorScheme.primary
                                } else {
                                    Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.64f)
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(pillFill)
                                        .border(0.9.dp, pillBorder, CircleShape)
                                        .clickable {
                                            uiActions.copyToClipboard(track.title, copyableText)
                                            copiedJustNow = true
                                        }
                                        .padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = if (copiedJustNow) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        tint = if (copiedJustNow) colorScheme.primary else colorScheme.onSurface,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = if (copiedJustNow) strings.lyricsCopiedMsg else strings.copyLyricsAction,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (copiedJustNow) colorScheme.primary else colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.56f))
                                        .border(
                                            0.8.dp,
                                            Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.60f),
                                            CircleShape,
                                        )
                                        .clickable { showLyricsShareSheet = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = strings.lyricsShareAction,
                                        tint = colorScheme.onSurface,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }

                            if (uiActions.isDesktop) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.56f))
                                        .border(
                                            0.8.dp,
                                            Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.60f),
                                            CircleShape,
                                        )
                                        .clickable(onClick = triggerDismiss),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = strings.close,
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        if (!isLoading && copyableText.isNotEmpty()) {
                            Text(
                                text = strings.lyricsSelectHint,
                                fontSize = 11.5.sp,
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 2.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
                        var selectionResetKey by remember(track.id, lyricsResult) { mutableIntStateOf(0) }
                        val clearSelectionOnTapModifier = Modifier.pointerInput(track.id, lyricsResult) {
                            val slop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                                )
                                var moved = false
                                var upTime = down.uptimeMillis
                                while (true) {
                                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    upTime = change.uptimeMillis
                                    if (!change.pressed) break
                                    val dist = kotlin.math.hypot(change.position.x - down.position.x, change.position.y - down.position.y)
                                    if (dist > slop) moved = true
                                }
                                if (!moved && (upTime - down.uptimeMillis) < 300L) {
                                    focusManager.clearFocus(force = true)
                                    selectionResetKey++
                                }
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp)
                                .then(clearSelectionOnTapModifier),
                            shape = RoundedCornerShape(20.dp),
                            color = cardFill,
                            border = cardBorder,
                        ) {
                            when {
                                isLoading -> {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(28.dp),
                                            color = colorScheme.primary,
                                            strokeWidth = 2.dp,
                                        )
                                    }
                                }
                                lyricsResult is LyricsResult.Synced -> {
                                    key(selectionResetKey) {
                                    SelectionContainer {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .verticalScroll(scrollState)
                                                .padding(horizontal = 18.dp, vertical = 16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            lyricsResult.lines.forEach { line ->
                                                val timeLabel = remember(line.timeMs) { formatDurationMs(line.timeMs) }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.Top,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    DisableSelection {
                                                        Text(
                                                            text = timeLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                                                            modifier = Modifier.padding(top = 4.dp),
                                                        )
                                                    }
                                                    Text(
                                                        text = line.text,
                                                        fontSize = 15.5.sp,
                                                        lineHeight = 24.sp,
                                                        color = colorScheme.onSurface.copy(alpha = 0.94f),
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    }
                                }
                                lyricsResult is LyricsResult.Plain -> {
                                    key(selectionResetKey) {
                                    SelectionContainer {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .verticalScroll(scrollState)
                                                .padding(horizontal = 18.dp, vertical = 16.dp),
                                        ) {
                                            Text(
                                                text = lyricsResult.text,
                                                fontSize = 15.5.sp,
                                                lineHeight = 25.sp,
                                                color = colorScheme.onSurface.copy(alpha = 0.94f),
                                            )
                                        }
                                    }
                                    }
                                }
                                else -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = strings.lyricsUnavailable,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = colorScheme.onSurface,
                                                textAlign = TextAlign.Center,
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = strings.lyricsUnavailableSub,
                                                fontSize = 13.sp,
                                                color = colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                            )
                                            Spacer(modifier = Modifier.height(14.dp))
                                            OutlinedButton(
                                                onClick = onRetry,
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
                                                border = BorderStroke(1.dp, colorScheme.outline),
                                            ) {
                                                Text(strings.retryAction)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showLyricsShareSheet) {
                LyricsShareSheet(
                    track = track,
                    lyricsResult = lyricsResult,
                    onDismiss = { showLyricsShareSheet = false },
                )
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
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val shape = RoundedCornerShape(26.dp)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 380.dp)
                .liquidGlassSurface(
                    shape = shape,
                    isDark = deckColors.isDark,
                    tint = colorScheme.primary.copy(alpha = 0.08f),
                    strong = true,
                ),
            shape = shape,
            color = modalGlassContainerColor(deckColors.isDark, moderateGlass = LocalModerateGlass.current).copy(alpha = 0.90f),
            border = BorderStroke(0.9.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.50f)),
            shadowElevation = 20.dp,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary.copy(alpha = 0.18f))
                            .border(0.8.dp, colorScheme.primary.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = strings.artistsLabel,
                        color = colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.close,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    artists.forEach { ref ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectArtist(ref) },
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = if (deckColors.isDark) 0.07f else 0.45f),
                            border = BorderStroke(0.75.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.55f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.primary.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = ref.name,
                                    color = colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    track: Track,
    playlists: List<Crate>,
    onPickPlaylist: (Crate) -> Unit,
    onCreateLocalPlaylist: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    var isPicked by remember(track.id) { mutableStateOf(false) }
    var showQuickCreate by remember(track.id) { mutableStateOf(false) }
    var quickCreateTitle by remember(track.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surface,
        title = {
            Text(
                text = "${strings.addTrackToPlaylistTitle}: ${track.title}",
                color = colorScheme.onSurface,
                fontSize = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onCreateLocalPlaylist != null) {
                    if (showQuickCreate) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = quickCreateTitle,
                                onValueChange = { quickCreateTitle = it },
                                label = { Text(strings.playlistNameLabel) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).trackTextInputFocus(),
                            )
                            TextButton(
                                onClick = {
                                    val title = quickCreateTitle.trim()
                                    if (title.isNotEmpty() && !isPicked) {
                                        isPicked = true
                                        onCreateLocalPlaylist(title)
                                    }
                                },
                            ) {
                                Text(strings.create, color = colorScheme.primary)
                            }
                        }
                    } else {
                        TextButton(onClick = { showQuickCreate = true }) {
                            Text("+ ${strings.newLocalPlaylistCta()}", color = colorScheme.primary)
                        }
                    }
                }
                if (playlists.isEmpty()) {
                    Text(
                        text = strings.createPlaylistFirstHint,
                        color = colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            items = playlists,
                            key = { it.id },
                        ) { playlist ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (isPicked) 0.5f else 1f)
                                    .clickable(enabled = !isPicked) {
                                        if (!isPicked) {
                                            isPicked = true
                                            onPickPlaylist(playlist)
                                        }
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, colorScheme.outline),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = playlist.title,
                                            color = colorScheme.onSurface,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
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
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.close, color = colorScheme.primary)
            }
        },
    )
}
