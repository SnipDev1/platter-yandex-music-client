package com.platter.music.ui.player

import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.platter.music.platform.desktopRightClick
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.ui.components.DownloadedTrayIconVector
import com.platter.music.ui.components.FckCensorBadge
import com.platter.music.ui.components.FloatingHeartsOverlay
import com.platter.music.ui.components.LikeHeartButton
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.LocalIsFckCensorTrack
import com.platter.music.ui.components.LocalPopularTrackIds
import com.platter.music.ui.components.VerticalTrackIndexLabel
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.rememberVerticalSheetSwipeState
import com.platter.music.ui.components.toChatAttachment
import com.platter.music.ui.components.trackCoverDragToQueue
import com.platter.music.ui.components.trackTextInputFocus
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.platterSlowMarquee
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val TRACK_ROW_SHAPE = RoundedCornerShape(14.dp)
private val ALBUM_TRAILING_YEAR_REGEX = Regex("\\s*·\\s*\\d{4}$")
private val ALBUM_BARE_YEAR_REGEX = Regex("^\\d{4}$")

internal fun extractAlbumArtistDisplay(
    crate: Crate,
    fallbackTracks: List<Track> = emptyList(),
): String {
    val rawSub = crate.subtitle.trim()
    val fromSubtitle = if (rawSub.isEmpty() || ALBUM_BARE_YEAR_REGEX.matches(rawSub)) {
        ""
    } else {
        rawSub.replace(ALBUM_TRAILING_YEAR_REGEX, "").trim()
    }
    return fromSubtitle.ifBlank {
        fallbackTracks.firstOrNull()?.artists.orEmpty().trim()
    }
}

private class CrateScrollFlags(
    var isAtTop: Boolean = true,
    var isScrolling: Boolean = false,
)

private class CrateCoordsRef(var value: LayoutCoordinates? = null)

/**
 * In-window bottom sheet for playlists, albums, history, likes, and the active queue,
 * allowing floating overlays (such as the mini-player island) to hover above it.
 */
@Composable
fun RecordCrateSheet(
    crate: Crate,
    tracks: List<Track>,
    isLoading: Boolean,
    activeTrackId: String?,
    activeQueueIndex: Int? = null,
    likedTrackIds: Set<String>,
    likedAlbumIds: Set<String>,
    personalTopTrackIds: Set<String> = emptySet(),
    playScores: Map<String, Int> = emptyMap(),
    playStatsPeriod: PlayStatsPeriod = PlayStatsPeriod.MONTH,
    listeningStats: ListeningStatsSnapshot = ListeningStatsSnapshot.EMPTY,
    offlineTrackIds: Set<String>,
    hapticsEnabled: Boolean,
    audioEnergyProvider: () -> Float = { 0f },
    beatPulseProvider: () -> Float = { 0f },
    bottomContentPadding: Dp = 0.dp,
    fromTop: Boolean = false,
    headerLabel: String? = null,
    isShuffleEnabled: Boolean = false,
    backEnabled: Boolean = true,
    onCyclePlayStatsPeriod: () -> Unit = {},
    onOpenTrackStats: (Track) -> Unit = {},
    onSelectTrack: (Int, List<Track>) -> Unit,
    onDownloadCrate: (List<Track>) -> Unit,
    onToggleLikeTrack: (Track) -> Unit,
    onToggleLikeAlbum: (Crate) -> Unit,
    onEnqueueTracks: ((List<Track>) -> Unit)? = null,
    onLongPressTrack: (Int, Track) -> Unit,
    onStartWaveFromCrate: (Crate) -> Unit,
    onShareCrateToChat: ((Crate) -> Unit)? = null,
    onRemoveTrack: ((Int, Track) -> Unit)? = null,
    onMoveTrack: ((Int, Int) -> Unit)? = null,
    onShuffleQueue: (() -> Unit)? = null,
    onRenamePlaylist: ((Crate, String) -> Unit)? = null,
    onChangePlaylistCover: ((Crate) -> Unit)? = null,
    onDeletePlaylist: ((Crate) -> Unit)? = null,
    playbackLocked: Boolean = false,
    queueEditLocked: Boolean = playbackLocked,
    onDragTracksToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueMove: ((Offset) -> Unit)? = null,
    onDragTracksToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueCancel: (() -> Unit)? = null,
    onOpenProgressChanged: ((Float) -> Unit)? = null,
    onWillDismiss: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val haptics = LocalHapticFeedback.current
    var searchQuery by remember(crate.id) { mutableStateOf("") }
    var isSearchOpen by remember(crate.id) { mutableStateOf(false) }
    var selectedTrackIds by remember(crate.id) { mutableStateOf<List<String>>(emptyList()) }
    var selectionModeActive by remember(crate.id) { mutableStateOf(false) }
    val selectedTracks = remember(tracks, selectedTrackIds) {
        if (selectedTrackIds.isEmpty()) emptyList()
        else {
            val byId = tracks.associateBy { it.id }
            selectedTrackIds.mapNotNull { byId[it] }
        }
    }
    var showPlaylistMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember(crate.id, crate.title) { mutableStateOf(crate.title) }
    var confirmDeletePlaylist by remember { mutableStateOf(false) }
    val dragOffsetY = remember { Animatable(0f) }
    val sheetProgress = remember { Animatable(0f) }
    var isDismissing by remember { mutableStateOf(false) }
    val scrollFlags = remember { CrateScrollFlags() }
    val bottomSwipeState = rememberVerticalSheetSwipeState(
        isAtTop = { scrollFlags.isAtTop },
        isScrollInProgress = { scrollFlags.isScrolling },
        onDismiss = {
            onWillDismiss()
            onDismiss()
        },
    )
    val triggerDismiss: () -> Unit = {
        if (!isDismissing && !bottomSwipeState.isDismissing) {
            isDismissing = true
            onWillDismiss()
            scope.launch {
                sheetProgress.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
                onOpenProgressChanged?.invoke(0f)
                onDismiss()
            }
        }
    }
    PlatformBackHandler(enabled = backEnabled, onBack = {
        when {
            selectedTrackIds.isNotEmpty() || selectionModeActive -> {
                selectedTrackIds = emptyList()
                selectionModeActive = false
            }
            isSearchOpen -> {
                isSearchOpen = false
                searchQuery = ""
            }
            else -> triggerDismiss()
        }
    })
    LaunchedEffect(Unit) {
        sheetProgress.animateTo(1f, spring(dampingRatio = 0.92f, stiffness = 200f))
    }
    DisposableEffect(Unit) {
        onDispose { onOpenProgressChanged?.invoke(0f) }
    }

    val sheetDensity = LocalDensity.current
    val topDismissThresholdPx = with(sheetDensity) { 64.dp.toPx() }
    val topFlingVelThresholdPx = with(sheetDensity) { 380.dp.toPx() }
    val topMinFlingOffsetPx = with(sheetDensity) { 12.dp.toPx() }
    val sheetDragModifier = if (!fromTop) {
        bottomSwipeState.handleDragModifier
    } else {
        Modifier.pointerInput(fromTop, topDismissThresholdPx) {
            val velTracker = VelocityTracker()
            detectVerticalDragGestures(
                onDragStart = { velTracker.resetTracking() },
                onDragEnd = {
                    val vy = velTracker.calculateVelocity().y
                    val offset = dragOffsetY.value
                    val shouldClose = offset < -topDismissThresholdPx || (vy < -topFlingVelThresholdPx && offset < -topMinFlingOffsetPx)
                    if (shouldClose) {
                        triggerDismiss()
                    } else {
                        scope.launch {
                            dragOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.90f, stiffness = 230f),
                                initialVelocity = vy,
                            )
                        }
                    }
                },
                onDragCancel = {
                    scope.launch {
                        dragOffsetY.animateTo(0f, spring(dampingRatio = 0.90f, stiffness = 230f))
                    }
                },
            ) { change, dragAmount ->
                velTracker.addPosition(change.uptimeMillis, change.position)
                val next = (dragOffsetY.value + dragAmount).coerceAtMost(0f)
                scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffsetY.snapTo(next) }
            }
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val isAlbumLiked = crate.type == CrateType.ALBUM && (crate.isLiked || likedAlbumIds.contains(crate.id))

    val filteredIndexedTracks = remember(tracks, searchQuery) {
        if (searchQuery.isBlank()) {
            tracks.mapIndexed { idx, track -> idx to track }
        } else {
            val q = searchQuery.trim().lowercase()
            tracks.mapIndexedNotNull { idx, track ->
                if (track.title.lowercase().contains(q) || track.artists.lowercase().contains(q)) {
                    idx to track
                } else {
                    null
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight && maxWidth >= 520.dp
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val density = LocalDensity.current
        val sheetFraction = when {
            isLandscape -> 0.86f
            fromTop && maxHeight > 0.dp -> ((maxHeight - navBottom - 18.dp) / maxHeight).coerceIn(0.88f, 0.96f)
            fromTop -> 0.93f
            else -> 0.91f
        }
        val sheetHeightPx = with(density) { (maxHeight * sheetFraction).toPx().coerceAtLeast(1f) }
        LaunchedEffect(sheetHeightPx, fromTop) {
            if (!fromTop) {
                bottomSwipeState.sheetHeightPx = sheetHeightPx
            }
        }
        val activeDragOffsetY: () -> Float = {
            if (!fromTop) bottomSwipeState.dragOffsetY.value else dragOffsetY.value
        }
        val latestOnOpenProgressChanged by rememberUpdatedState(onOpenProgressChanged)
        val effectiveOpenProvider = {
            val dragCloseFrac = (kotlin.math.abs(activeDragOffsetY()) / sheetHeightPx).coerceIn(0f, 1f)
            (sheetProgress.value * (1f - dragCloseFrac)).coerceIn(0f, 1f)
        }
        LaunchedEffect(sheetHeightPx) {
            snapshotFlow { effectiveOpenProvider() }.collect {
                latestOnOpenProgressChanged?.invoke(it)
            }
        }
        val listBottomPadding = if (fromTop && !isLandscape) 4.dp else bottomContentPadding
        val sheetShape = when {
            isLandscape -> RoundedCornerShape(24.dp)
            fromTop -> RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
            else -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        }
        val sheetAlignment = when {
            isLandscape -> Alignment.Center
            fromTop -> Alignment.TopCenter
            else -> Alignment.BottomCenter
        }

        val baseScrim = glassSheetScrimColor(deckColors.isDark)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(baseScrim.copy(alpha = baseScrim.alpha * effectiveOpenProvider()))
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = triggerDismiss,
                ),
        )

        Box(
            modifier = Modifier
                .align(sheetAlignment)
                .then(if (!fromTop) Modifier.nestedScroll(bottomSwipeState.nestedScrollConnection) else Modifier),
        ) {
            val baseSizeModifier = if (isLandscape) {
                Modifier
                    .fillMaxWidth(0.76f)
                    .widthIn(max = 600.dp)
                    .fillMaxHeight(sheetFraction)
            } else {
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp)
                    .fillMaxHeight(sheetFraction)
                    .displayCutoutPadding()
            }
            val curSlideYProvider: () -> Float = {
                val openFactor = sheetProgress.value.coerceIn(0f, 1f)
                val baseSlide = if (fromTop) -(1f - openFactor) * sheetHeightPx else (1f - openFactor) * sheetHeightPx
                val y = baseSlide + activeDragOffsetY()
                if (fromTop) y.coerceAtMost(0f) else y.coerceAtLeast(0f)
            }
            Surface(
                modifier = baseSizeModifier
                    .graphicsLayer {
                        translationY = curSlideYProvider()
                        alpha = sheetProgress.value.coerceIn(0f, 1f)
                    }
                    .liquidGlass(
                        cornerRadius = 24.dp,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary.copy(alpha = 0.45f),
                        strong = true,
                        useContentBackdrop = false,
                        blurRadius = 0.dp,
                        refractionThickness = 16.dp,
                        dispersion = 4.4f,
                        glareFactor = 0.16f,
                        fresnelFactor = 0.06f,
                        shapeOverride = sheetShape,
                        translationOffsetProvider = { Offset(0f, curSlideYProvider()) },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = sheetShape,
                color = Color.Transparent,
                contentColor = colorScheme.onBackground,
                shadowElevation = 0.dp,
            ) {
                val searchFocusRequester = remember { FocusRequester() }
                val keyboardController = LocalSoftwareKeyboardController.current
                LaunchedEffect(isSearchOpen) {
                    if (isSearchOpen) {
                        searchFocusRequester.requestFocus()
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .then(
                            when {
                                fromTop && !isLandscape -> Modifier.statusBarsPadding()
                                fromTop -> Modifier
                                else -> Modifier.navigationBarsPadding()
                            },
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(sheetDragModifier),
                    ) {
                        if (!fromTop) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, bottom = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(36.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.outline),
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        AnimatedContent(
                            targetState = isSearchOpen,
                            label = "crateHeaderSearch",
                        ) { searching ->
                            if (searching) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = strings.searchTracksPlaceholder,
                                                fontSize = 13.5.sp,
                                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                                maxLines = 1,
                                            )
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = colorScheme.onSurface,
                                                fontSize = 13.5.sp,
                                            ),
                                            cursorBrush = SolidColor(colorScheme.primary),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(searchFocusRequester)
                                                .trackTextInputFocus(),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(colorScheme.onSurface.copy(alpha = 0.07f))
                                            .clickable {
                                                searchQuery = ""
                                                isSearchOpen = false
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = strings.close,
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            } else if (fromTop) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.formatTrackCount(filteredIndexedTracks.size),
                                            fontSize = 12.sp,
                                            color = colorScheme.primary,
                                            maxLines = 1,
                                        )
                                        Text(
                                            text = strings.crateTitle(crate),
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.onBackground,
                                            maxLines = 1,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .platterSlowMarquee(LocalPlatterAnimationsActive.current),
                                        )
                                    }

                                    if (onShuffleQueue != null && !queueEditLocked && tracks.size > 1) {
                                        IconButton(onClick = { onShuffleQueue() }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shuffle,
                                                contentDescription = strings.shuffleListLabel,
                                                tint = if (isShuffleEnabled) {
                                                    colorScheme.primary
                                                } else if (deckColors.isDark) {
                                                    Color.White
                                                } else {
                                                    colorScheme.onBackground
                                                },
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }

                                    IconButton(onClick = { isSearchOpen = true }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = strings.searchDesc,
                                            tint = if (deckColors.isDark) Color.White else colorScheme.onBackground,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            } else {
                                val undownloadedTracks = remember(tracks, offlineTrackIds) {
                                    tracks.filter { !it.id.startsWith("local_") && !offlineTrackIds.contains(it.id) }
                                }
                                val showLikeBtn = crate.type == CrateType.ALBUM && crate.ownerUid != null
                                val showWaveBtn = crate.type == CrateType.ARTIST || crate.type == CrateType.USER_PLAYLIST || crate.type == CrateType.ALBUM
                                val showSelectBtn = onEnqueueTracks != null && tracks.isNotEmpty()
                                val showEnqueueBtn = onEnqueueTracks != null && tracks.isNotEmpty()
                                val showChatBtn = onShareCrateToChat != null && crate.toChatAttachment() != null
                                val showDownloadBtn = crate.type != CrateType.OFFLINE && undownloadedTracks.isNotEmpty()
                                val hasPlaylistActions = (crate.type == CrateType.USER_PLAYLIST || crate.type == CrateType.LOCAL_PLAYLIST) &&
                                    (onRenamePlaylist != null || onChangePlaylistCover != null || onDeletePlaylist != null)
                                val actionCount = 1 +
                                    (if (showLikeBtn) 1 else 0) +
                                    (if (showWaveBtn) 1 else 0) +
                                    (if (showSelectBtn) 1 else 0) +
                                    (if (showEnqueueBtn) 1 else 0) +
                                    (if (showChatBtn) 1 else 0) +
                                    (if (showDownloadBtn) 1 else 0) +
                                    (if (hasPlaylistActions) 1 else 0)

                                val actionButtons: @Composable () -> Unit = {
                                    IconButton(
                                        onClick = { isSearchOpen = true },
                                        modifier = Modifier.size(38.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = strings.searchDesc,
                                            tint = if (deckColors.isDark) Color.White else colorScheme.onBackground,
                                            modifier = Modifier.size(21.dp),
                                        )
                                    }
                                    if (showLikeBtn) {
                                        LikeHeartButton(
                                            isLiked = isAlbumLiked,
                                            onClick = { onToggleLikeAlbum(crate) },
                                            modifier = Modifier.size(38.dp),
                                        )
                                    }
                                    if (showWaveBtn) {
                                        IconButton(
                                            onClick = { onStartWaveFromCrate(crate) },
                                            enabled = !playbackLocked,
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.GraphicEq,
                                                contentDescription = strings.waveFromPlaylistDesc,
                                                tint = colorScheme.primary,
                                                modifier = Modifier.size(21.dp),
                                            )
                                        }
                                    }
                                    if (showSelectBtn) {
                                        IconButton(
                                            onClick = {
                                                if (selectionModeActive) {
                                                    selectionModeActive = false
                                                    selectedTrackIds = emptyList()
                                                } else {
                                                    selectionModeActive = true
                                                }
                                            },
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = if (selectionModeActive || selectedTrackIds.isNotEmpty()) {
                                                    colorScheme.primary
                                                } else if (deckColors.isDark) {
                                                    Color.White
                                                } else {
                                                    colorScheme.onBackground
                                                },
                                                modifier = Modifier.size(21.dp),
                                            )
                                        }
                                    }
                                    if (showEnqueueBtn) {
                                        IconButton(
                                            onClick = { onEnqueueTracks?.invoke(tracks) },
                                            enabled = !playbackLocked,
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.AddToQueue,
                                                contentDescription = strings.addToQueueAction,
                                                tint = if (deckColors.isDark) Color.White else colorScheme.onBackground,
                                                modifier = Modifier.size(21.dp),
                                            )
                                        }
                                    }
                                    if (showChatBtn) {
                                        IconButton(
                                            onClick = { onShareCrateToChat?.invoke(crate) },
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.ChatBubbleOutline,
                                                contentDescription = strings.sendToChatAction,
                                                tint = if (deckColors.isDark) Color.White else colorScheme.onBackground,
                                                modifier = Modifier.size(21.dp),
                                            )
                                        }
                                    }
                                    if (showDownloadBtn) {
                                        IconButton(
                                            onClick = { onDownloadCrate(undownloadedTracks) },
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Download,
                                                contentDescription = strings.downloadAllDesc,
                                                tint = if (deckColors.isDark) Color.White else colorScheme.onBackground,
                                                modifier = Modifier.size(21.dp),
                                            )
                                        }
                                    }
                                    if (hasPlaylistActions) {
                                        Box {
                                            IconButton(
                                                onClick = { showPlaylistMenu = true },
                                                modifier = Modifier.size(38.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MoreVert,
                                                    contentDescription = strings.playlistsSection,
                                                    tint = if (deckColors.isDark) Color.White else colorScheme.onBackground,
                                                    modifier = Modifier.size(21.dp),
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = showPlaylistMenu,
                                                onDismissRequest = { showPlaylistMenu = false },
                                            ) {
                                                if (onRenamePlaylist != null) {
                                                    DropdownMenuItem(
                                                        text = { Text(strings.renameAction) },
                                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                                        onClick = {
                                                            showPlaylistMenu = false
                                                            renameDraft = crate.title
                                                            showRenameDialog = true
                                                        },
                                                    )
                                                }
                                                if (onChangePlaylistCover != null) {
                                                    DropdownMenuItem(
                                                        text = { Text(strings.changeCoverAction) },
                                                        leadingIcon = { Icon(Icons.Rounded.Image, contentDescription = null) },
                                                        onClick = {
                                                            showPlaylistMenu = false
                                                            onChangePlaylistCover(crate)
                                                        },
                                                    )
                                                }
                                                if (onDeletePlaylist != null) {
                                                    DropdownMenuItem(
                                                        text = { Text(strings.deletePlaylistAction, color = colorScheme.error) },
                                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colorScheme.error) },
                                                        onClick = {
                                                            showPlaylistMenu = false
                                                            confirmDeletePlaylist = true
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (crate.type == CrateType.ALBUM) {
                                    val artistDisplay = remember(crate.subtitle, tracks) {
                                        extractAlbumArtistDisplay(crate, tracks)
                                    }
                                    val albumTitle = strings.crateTitle(crate)
                                    val headerText = remember(
                                        artistDisplay,
                                        albumTitle,
                                        colorScheme.primary,
                                        colorScheme.onSurfaceVariant,
                                        colorScheme.onBackground,
                                    ) {
                                        buildAnnotatedString {
                                            if (artistDisplay.isNotBlank()) {
                                                withStyle(
                                                    SpanStyle(
                                                        color = colorScheme.primary,
                                                        fontWeight = FontWeight.Medium,
                                                        fontSize = 17.5.sp,
                                                    ),
                                                ) {
                                                    append(artistDisplay)
                                                }
                                                withStyle(
                                                    SpanStyle(
                                                        color = colorScheme.onSurfaceVariant,
                                                        fontWeight = FontWeight.Medium,
                                                        fontSize = 17.5.sp,
                                                    ),
                                                ) {
                                                    append(" · ")
                                                }
                                            }
                                            withStyle(
                                                SpanStyle(
                                                    color = colorScheme.onBackground,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 17.5.sp,
                                                ),
                                            ) {
                                                append(albumTitle)
                                            }
                                        }
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            text = headerText,
                                            maxLines = 1,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .platterSlowMarquee(LocalPlatterAnimationsActive.current),
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = if (actionCount < 5) Arrangement.SpaceEvenly else Arrangement.SpaceBetween,
                                        ) {
                                            actionButtons()
                                        }
                                    }
                                } else {
                                    val subMeta = strings.formatTrackCount(filteredIndexedTracks.size)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = subMeta,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = strings.crateTitle(crate),
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colorScheme.onBackground,
                                                maxLines = 1,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .platterSlowMarquee(LocalPlatterAnimationsActive.current),
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            actionButtons()
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!fromTop) {

                        if (selectedTracks.isNotEmpty()) {
                            val barCoordsRef = remember { CrateCoordsRef() }
                            val latestSel by rememberUpdatedState(selectedTracks)
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.22f else 0.16f),
                                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 18.dp, end = 18.dp, bottom = 6.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { barCoordsRef.value = it }
                                        .then(
                                            if (onDragTracksToQueueStart != null) {
                                                Modifier.pointerInput(Unit) {
                                                    val slop = viewConfiguration.touchSlop * 0.75f
                                                    awaitEachGesture {
                                                        val down = awaitFirstDown(requireUnconsumed = false)
                                                        var started = false
                                                        var completed = false
                                                        var lastRoot = barCoordsRef.value?.takeIf { it.isAttached }?.localToRoot(down.position) ?: down.position
                                                        try {
                                                            while (true) {
                                                                val event = awaitPointerEvent()
                                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                                if (!change.pressed) {
                                                                    if (started) {
                                                                        change.consume()
                                                                        onDragTracksToQueueEnd?.invoke(latestSel, lastRoot)
                                                                        selectedTrackIds = emptyList()
                                                                        completed = true
                                                                    }
                                                                    break
                                                                }
                                                                val dist = kotlin.math.hypot(
                                                                    change.position.x - down.position.x,
                                                                    change.position.y - down.position.y,
                                                                )
                                                                if (!started && dist > slop) {
                                                                    started = true
                                                                    if (hapticsEnabled) {
                                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    }
                                                                    lastRoot = barCoordsRef.value?.takeIf { it.isAttached }?.localToRoot(change.position) ?: change.position
                                                                    onDragTracksToQueueStart.invoke(latestSel, lastRoot)
                                                                }
                                                                if (started) {
                                                                    change.consume()
                                                                    lastRoot = barCoordsRef.value?.takeIf { it.isAttached }?.localToRoot(change.position) ?: lastRoot
                                                                    onDragTracksToQueueMove?.invoke(lastRoot)
                                                                }
                                                            }
                                                        } finally {
                                                            if (started && !completed) {
                                                                onDragTracksToQueueCancel?.invoke()
                                                            }
                                                        }
                                                    }
                                                }
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DragHandle,
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = strings.selectedCountLabel(selectedTracks.size),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (onEnqueueTracks != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(colorScheme.primary.copy(alpha = 0.22f))
                                                .clickable {
                                                    onEnqueueTracks(selectedTracks)
                                                    selectedTrackIds = emptyList()
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                                contentDescription = strings.addToQueueAction,
                                                tint = colorScheme.primary,
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable { selectedTrackIds = emptyList() },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = strings.close,
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        when {
                            isLoading && filteredIndexedTracks.isEmpty() -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = colorScheme.primary)
                                }
                            }
                            filteredIndexedTracks.isEmpty() -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (searchQuery.isNotBlank()) strings.nothingFound else strings.noTracksHereYet,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            else -> {
                                val selectedIdSet = remember(selectedTrackIds) { selectedTrackIds.toSet() }
                                val toggleTrackSelection: (Track) -> Unit = { tr ->
                                    selectedTrackIds = if (tr.id in selectedTrackIds) {
                                        selectedTrackIds.filterNot { it == tr.id }
                                    } else {
                                        selectedTrackIds + tr.id
                                    }
                                }
                                TrackCardsList(
                                    indexedTracks = filteredIndexedTracks,
                                    activeTrackId = activeTrackId,
                                    activeQueueIndex = if (fromTop) activeQueueIndex else null,
                                    likedTrackIds = likedTrackIds,
                                    selectedTrackIds = selectedIdSet,
                                    offlineTrackIds = offlineTrackIds,
                                    personalTopTrackIds = personalTopTrackIds,
                                    playStatsPeriod = playStatsPeriod,
                                    listeningStats = listeningStats,
                                    hapticsEnabled = hapticsEnabled,
                                    scrollToActiveOnOpen = fromTop,
                                    isQueueMode = fromTop,
                                    audioEnergyProvider = audioEnergyProvider,
                                    beatPulseProvider = beatPulseProvider,
                                    bottomContentPadding = listBottomPadding,
                                    onListScrollStateChanged = { atTop, scrolling ->
                                        scrollFlags.isAtTop = atTop
                                        scrollFlags.isScrolling = scrolling
                                    },
                                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                    onOpenTrackStats = onOpenTrackStats,
                                    onSelect = { origIdx, target ->
                                        if (!fromTop && (selectionModeActive || selectedTrackIds.isNotEmpty())) {
                                            if (hapticsEnabled) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            toggleTrackSelection(target)
                                        } else {
                                            onSelectTrack(origIdx, tracks)
                                        }
                                    },
                                    onToggleSelect = if (!fromTop && onEnqueueTracks != null) toggleTrackSelection else null,
                                    onToggleLike = onToggleLikeTrack,
                                    onDragSingleTrackToQueueStart = if (!fromTop && onDragTracksToQueueStart != null) {
                                        { tr, pos -> onDragTracksToQueueStart(listOf(tr), pos) }
                                    } else {
                                        null
                                    },
                                    onDragSingleTrackToQueueMove = if (!fromTop) onDragTracksToQueueMove else null,
                                    onDragSingleTrackToQueueEnd = if (!fromTop && onDragTracksToQueueEnd != null) {
                                        { tr, pos -> onDragTracksToQueueEnd(listOf(tr), pos) }
                                    } else {
                                        null
                                    },
                                    onDragSingleTrackToQueueCancel = if (!fromTop) onDragTracksToQueueCancel else null,
                                    onLongPress = { origIdx, track ->
                                        onLongPressTrack(origIdx, track)
                                    },
                                    onRemove = if (!queueEditLocked && onRemoveTrack != null) {
                                        { origIdx, track ->
                                            onRemoveTrack(origIdx, track)
                                        }
                                    } else {
                                        null
                                    },
                                    onMove = if (!queueEditLocked && searchQuery.isBlank()) onMoveTrack else null,
                                )
                            }
                        }
                    }

                    if (fromTop) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(sheetDragModifier)
                                .padding(top = 8.dp, bottom = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(46.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.outline),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = colorScheme.surface,
            title = { Text(strings.renamePlaylistTitle, color = colorScheme.onSurface) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    label = { Text(strings.playlistNameLabel) },
                    singleLine = true,
                    modifier = Modifier.trackTextInputFocus(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colorScheme.primary,
                        unfocusedBorderColor = colorScheme.outline,
                        focusedTextColor = colorScheme.onSurface,
                        unfocusedTextColor = colorScheme.onSurface,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameDraft.trim()
                        if (trimmed.isNotEmpty()) {
                            showRenameDialog = false
                            onRenamePlaylist?.invoke(crate, trimmed)
                        }
                    },
                ) {
                    Text(strings.apply, color = colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(strings.cancel, color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    if (confirmDeletePlaylist) {
        AlertDialog(
            onDismissRequest = { confirmDeletePlaylist = false },
            containerColor = colorScheme.surface,
            title = { Text(strings.deletePlaylistTitle, color = colorScheme.onSurface) },
            text = { Text(strings.deletePlaylistBody, color = colorScheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeletePlaylist = false
                        onDeletePlaylist?.invoke(crate)
                    },
                ) {
                    Text(strings.delete, color = colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePlaylist = false }) {
                    Text(strings.cancel, color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackCardsList(
    indexedTracks: List<Pair<Int, Track>>,
    activeTrackId: String?,
    activeQueueIndex: Int? = null,
    likedTrackIds: Set<String>,
    selectedTrackIds: Set<String> = emptySet(),
    offlineTrackIds: Set<String>,
    personalTopTrackIds: Set<String>,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    hapticsEnabled: Boolean,
    scrollToActiveOnOpen: Boolean = false,
    isQueueMode: Boolean = false,
    audioEnergyProvider: () -> Float,
    beatPulseProvider: () -> Float,
    bottomContentPadding: Dp,
    onListScrollStateChanged: (atTop: Boolean, isScrolling: Boolean) -> Unit = { _, _ -> },
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    onSelect: (Int, Track) -> Unit,
    onToggleSelect: ((Track) -> Unit)? = null,
    onToggleLike: (Track) -> Unit,
    onDragSingleTrackToQueueStart: ((Track, Offset) -> Unit)? = null,
    onDragSingleTrackToQueueMove: ((Offset) -> Unit)? = null,
    onDragSingleTrackToQueueEnd: ((Track, Offset) -> Unit)? = null,
    onDragSingleTrackToQueueCancel: (() -> Unit)? = null,
    onLongPress: (Int, Track) -> Unit,
    onRemove: ((Int, Track) -> Unit)? = null,
    onMove: ((Int, Int) -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val initialIndex = remember {
        when {
            scrollToActiveOnOpen && isQueueMode && activeQueueIndex != null -> {
                val found = indexedTracks.indexOfFirst { it.first == activeQueueIndex }
                if (found > 0) found - 1 else 0
            }
            scrollToActiveOnOpen && activeTrackId != null -> {
                val found = indexedTracks.indexOfFirst { it.second.id == activeTrackId }
                if (found > 0) found - 1 else 0
            }
            else -> 0
        }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val swipeScope = rememberCoroutineScope()
    val animationsActive = LocalPlatterAnimationsActive.current
    val latestOnScrollStateChanged by rememberUpdatedState(onListScrollStateChanged)
    LaunchedEffect(listState) {
        snapshotFlow {
            (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) to listState.isScrollInProgress
        }
            .distinctUntilChanged()
            .collect { (atTop, scrolling) ->
                latestOnScrollStateChanged(atTop, scrolling)
            }
    }

    val stableOnCyclePeriod = remember(onCyclePlayStatsPeriod) { onCyclePlayStatsPeriod }
    val stableOnOpenTrackStats = remember(onOpenTrackStats) { onOpenTrackStats }
    val stableOnSelect = remember(onSelect) { onSelect }
    val stableOnToggleSelect = remember(onToggleSelect) { onToggleSelect }
    val stableOnLongPress = remember(onLongPress) { onLongPress }
    val stableOnToggleLike = remember(onToggleLike) { onToggleLike }
    val stableOnDragStart = remember(onDragSingleTrackToQueueStart) { onDragSingleTrackToQueueStart }
    val stableOnDragMove = remember(onDragSingleTrackToQueueMove) { onDragSingleTrackToQueueMove }
    val stableOnDragEnd = remember(onDragSingleTrackToQueueEnd) { onDragSingleTrackToQueueEnd }
    val stableOnDragCancel = remember(onDragSingleTrackToQueueCancel) { onDragSingleTrackToQueueCancel }

    VerticalQueueReorderContainer(
        indexedTracks = indexedTracks,
        listState = listState,
        canReorder = onMove != null,
        hapticsEnabled = hapticsEnabled,
        handleStartOffsetFromRight = 58.dp,
        handleEndOffsetFromRight = 6.dp,
        overlayHorizontalPadding = 14.dp,
        onMove = { from, to -> onMove?.invoke(from, to) },
        modifier = Modifier.fillMaxSize(),
        overlayContent = { overlayIdx, overlayTrack ->
            val overlayCurrent = isTrackRowCurrent(
                origIndex = overlayIdx,
                track = overlayTrack,
                isQueueMode = isQueueMode,
                activeTrackId = activeTrackId,
                activeQueueIndex = activeQueueIndex,
            )
            QueueTrackRowCard(
                idx = overlayIdx,
                track = overlayTrack,
                isCurrent = overlayCurrent,
                isLiked = likedTrackIds.contains(overlayTrack.id),
                isOffline = offlineTrackIds.contains(overlayTrack.id),
                isPersonalTop = personalTopTrackIds.contains(overlayTrack.id),
                isQueueMode = isQueueMode,
                isDragging = true,
                allTimePlays = listeningStats.countFor(overlayTrack.id, PlayStatsPeriod.ALL_TIME, 0),
                hapticsEnabled = hapticsEnabled,
                showReorderHandle = true,
                dragInteractionActive = true,
                onCyclePlayStatsPeriod = {},
                onOpenTrackStats = {},
                onSelect = { _, _ -> },
                onLongPress = { _, _ -> },
                onToggleLike = {},
            )
        },
    ) { previewEntries, draggedKey ->
        val canAnimateItems = onMove != null || onRemove != null
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = draggedKey == null,
            contentPadding = PaddingValues(
                top = 4.dp,
                bottom = 8.dp + bottomContentPadding,
            ),
        ) {
            itemsIndexed(
                items = previewEntries,
                key = { _, entry -> entry.key },
                contentType = { _, _ -> "trackRow" },
            ) { idx, entry ->
                val track = entry.track
                val origIdx = entry.origIndex
                val itemKey = entry.key
                val isDragging = draggedKey == itemKey
                val isLast = idx == previewEntries.lastIndex
                val isCurrent = isTrackRowCurrent(
                    origIndex = origIdx,
                    track = track,
                    isQueueMode = isQueueMode,
                    activeTrackId = activeTrackId,
                    activeQueueIndex = activeQueueIndex,
                )
                val rowContainerModifier = when {
                    isDragging -> Modifier.fillMaxWidth().alpha(0f)
                    canAnimateItems -> Modifier
                        .fillMaxWidth()
                        .animateItem(
                            fadeInSpec = tween(180),
                            fadeOutSpec = tween(150),
                            placementSpec = spring(
                                dampingRatio = 0.88f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                    else -> Modifier.fillMaxWidth()
                }

                Column(modifier = rowContainerModifier) {
                    SwipeToDeleteTrackWrapper(
                        itemKey = itemKey,
                        enabled = onRemove != null,
                        swipeBlocked = draggedKey != null,
                        excludedEndWidth = if (onMove != null) 48.dp else 0.dp,
                        hapticsEnabled = hapticsEnabled,
                        deleteContentDesc = strings.removeTrackDesc,
                        scope = swipeScope,
                        onRemove = { onRemove?.invoke(origIdx, track) },
                    ) {
                        val isSelected = selectedTrackIds.contains(track.id)
                        QueueTrackRowCard(
                            idx = origIdx,
                            track = track,
                            isCurrent = isCurrent,
                            isLiked = likedTrackIds.contains(track.id),
                            isSelected = isSelected,
                            isOffline = offlineTrackIds.contains(track.id),
                            isPersonalTop = personalTopTrackIds.contains(track.id),
                            isQueueMode = isQueueMode,
                            isDragging = false,
                            allTimePlays = listeningStats.countFor(track.id, PlayStatsPeriod.ALL_TIME, 0),
                            hapticsEnabled = hapticsEnabled,
                            showReorderHandle = onMove != null,
                            dragInteractionActive = draggedKey != null,
                            marqueeActive = isCurrent && animationsActive && draggedKey == null,
                            onCyclePlayStatsPeriod = stableOnCyclePeriod,
                            onOpenTrackStats = stableOnOpenTrackStats,
                            onSelect = stableOnSelect,
                            onToggleSelect = stableOnToggleSelect,
                            onLongPress = stableOnLongPress,
                            onToggleLike = stableOnToggleLike,
                            onDragToQueueStart = stableOnDragStart,
                            onDragToQueueMove = stableOnDragMove,
                            onDragToQueueEnd = stableOnDragEnd,
                            onDragToQueueCancel = stableOnDragCancel,
                        )
                    }
                    if (!isLast) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = colorScheme.outlineVariant.copy(alpha = 0.22f),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared Queue vertical drag-reorder host with immediate DragHandle pickup,
 * floating lifted clone, anti-ping-pong slot swapping, and edge auto-scroll.
 */
@Composable
internal fun VerticalQueueReorderContainer(
    indexedTracks: List<Pair<Int, Track>>,
    listState: LazyListState,
    canReorder: Boolean,
    hapticsEnabled: Boolean,
    handleStartOffsetFromRight: Dp,
    handleEndOffsetFromRight: Dp,
    overlayHorizontalPadding: Dp = 0.dp,
    onMove: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    overlayContent: @Composable (origIndex: Int, track: Track) -> Unit,
    listContent: @Composable (
        previewEntries: List<QueueDragEntry>,
        draggedKey: String?,
    ) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var previewEntries by remember { mutableStateOf(buildIndexedQueueDragEntries(indexedTracks)) }
    var draggedKey by remember { mutableStateOf<String?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    var dragCurrentIndex by remember { mutableIntStateOf(-1) }
    var dragAbortedExternally by remember { mutableStateOf(false) }
    var dragGrabOffsetInItem by remember { mutableFloatStateOf(0f) }
    var dragPointerY by remember { mutableFloatStateOf(0f) }
    var draggedItemHeightPx by remember { mutableIntStateOf(0) }
    var draggedOverlaySnapshot by remember { mutableStateOf<Pair<Int, Track>?>(null) }
    val latestIndexedTracks by rememberUpdatedState(indexedTracks)
    val latestCanReorder by rememberUpdatedState(canReorder)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    LaunchedEffect(indexedTracks) {
        if (draggedKey == null) {
            previewEntries = buildIndexedQueueDragEntries(indexedTracks)
        } else if (
            indexedTracks.size == previewEntries.size &&
            indexedTracks.groupingBy { it.second.id }.eachCount() == previewEntries.groupingBy { it.track.id }.eachCount()
        ) {
            val byId = indexedTracks.associate { it.second.id to it.second }
            previewEntries = previewEntries.map { entry ->
                entry.copy(track = byId[entry.track.id] ?: entry.track)
            }
        } else {
            dragAbortedExternally = true
            draggedKey = null
            dragStartIndex = -1
            dragCurrentIndex = -1
            draggedOverlaySnapshot = null
            previewEntries = buildIndexedQueueDragEntries(indexedTracks)
        }
    }

    LaunchedEffect(draggedKey, indexedTracks) {
        if (draggedKey == null) {
            kotlinx.coroutines.delay(250L)
            if (draggedKey == null && previewEntries.map { it.track.id } != indexedTracks.map { it.second.id }) {
                previewEntries = buildIndexedQueueDragEntries(indexedTracks)
            }
        }
    }

    fun computeOverlayTopPx(layoutInfo: LazyListLayoutInfo = listState.layoutInfo): Float {
        val viewportH = layoutInfo.viewportSize.height.toFloat()
        val maxTop = (viewportH - draggedItemHeightPx.toFloat()).coerceAtLeast(0f)
        return (dragPointerY - dragGrabOffsetInItem).coerceIn(0f, maxTop)
    }

    fun trySwapDraggedItem(activeKey: String) {
        val layoutInfo = listState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo
        val curInfo = visible.firstOrNull { it.key == activeKey }
        if (curInfo != null && curInfo.index != dragCurrentIndex) return

        val overlayContentTop = (dragPointerY - dragGrabOffsetInItem) - layoutInfo.beforeContentPadding
        val draggedMidY = overlayContentTop + draggedItemHeightPx * 0.5f
        val slots = visible.map { VisibleDragSlot(index = it.index, offset = it.offset, size = it.size) }
        val targetIdx = resolveDragSwapTargetIndex(
            currentIndex = dragCurrentIndex,
            draggedMidY = draggedMidY,
            itemCount = previewEntries.size,
            visibleSlots = slots,
        ) ?: return

        val oldFirstIdx = listState.firstVisibleItemIndex
        val oldFirstOffset = listState.firstVisibleItemScrollOffset
        previewEntries = previewEntries.toMutableList().apply {
            val entry = removeAt(dragCurrentIndex)
            add(targetIdx, entry)
        }
        if (dragCurrentIndex == oldFirstIdx || targetIdx == oldFirstIdx ||
            (dragCurrentIndex < oldFirstIdx && targetIdx >= oldFirstIdx) ||
            (dragCurrentIndex > oldFirstIdx && targetIdx <= oldFirstIdx)
        ) {
            listState.requestScrollToItem(oldFirstIdx, oldFirstOffset)
        }
        dragCurrentIndex = targetIdx
        draggedOverlaySnapshot = draggedOverlaySnapshot?.let { (_, tr) -> entryOrigIndex(targetIdx, previewEntries) to tr }
        if (latestHapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun finishDrag(commit: Boolean) {
        val from = dragStartIndex
        val to = dragCurrentIndex
        val entries = previewEntries
        val externalAbort = dragAbortedExternally
        draggedKey = null
        dragStartIndex = -1
        dragCurrentIndex = -1
        dragAbortedExternally = false
        draggedOverlaySnapshot = null
        if (!externalAbort && commit && from in entries.indices && to in entries.indices && from != to) {
            latestOnMove(from, to)
        } else {
            previewEntries = buildIndexedQueueDragEntries(latestIndexedTracks)
        }
    }

    LaunchedEffect(draggedKey) {
        val activeKey = draggedKey ?: return@LaunchedEffect
        val maxStepPx = with(density) { 14.dp.toPx() }
        val maxEdgeZonePx = with(density) { 74.dp.toPx() }
        var lastPointerY = Float.NaN
        while (draggedKey == activeKey) {
            withFrameNanos { }
            val layoutInfo = listState.layoutInfo
            val viewportH = layoutInfo.viewportSize.height.toFloat()
            val edgeZonePx = minOf(maxEdgeZonePx, viewportH * 0.26f)
            val scrollSpeed = computeEdgeAutoScrollSpeedPx(
                pointerY = dragPointerY,
                viewportHeight = viewportH,
                edgeZonePx = edgeZonePx,
                maxStepPx = maxStepPx,
            )
            val pointerMoved = dragPointerY != lastPointerY
            lastPointerY = dragPointerY
            if (scrollSpeed != 0f) {
                val consumed = listState.scrollBy(scrollSpeed)
                if (consumed != 0f || pointerMoved) {
                    trySwapDraggedItem(activeKey)
                }
            } else if (pointerMoved) {
                trySwapDraggedItem(activeKey)
            }
        }
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .pointerInput(handleStartOffsetFromRight, handleEndOffsetFromRight, isRtl) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!latestCanReorder || draggedKey != null) return@awaitEachGesture
                    val startFromRightPx = with(density) { handleStartOffsetFromRight.toPx() }
                    val endFromRightPx = with(density) { handleEndOffsetFromRight.toPx() }
                    val handleLeftX = if (isRtl) endFromRightPx else size.width - startFromRightPx
                    val handleRightX = if (isRtl) startFromRightPx else size.width - endFromRightPx
                    if (down.position.x < handleLeftX || down.position.x > handleRightX) return@awaitEachGesture

                    val layoutInfo = listState.layoutInfo
                    val contentY = down.position.y - layoutInfo.beforeContentPadding
                    val hitItem = layoutInfo.visibleItemsInfo.firstOrNull { info ->
                        contentY >= info.offset && contentY <= info.offset + info.size
                    } ?: return@awaitEachGesture
                    val hitEntry = previewEntries.getOrNull(hitItem.index) ?: return@awaitEachGesture

                    val hitKey = hitEntry.key
                    down.consume()
                    dragAbortedExternally = false
                    draggedKey = hitKey
                    dragStartIndex = hitItem.index
                    dragCurrentIndex = hitItem.index
                    dragGrabOffsetInItem = contentY - hitItem.offset
                    dragPointerY = down.position.y
                    draggedItemHeightPx = hitItem.size
                    draggedOverlaySnapshot = hitEntry.origIndex to hitEntry.track
                    if (latestHapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }

                    var committed = false
                    try {
                        while (draggedKey == hitKey) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                committed = true
                                break
                            }
                            change.consume()
                            dragPointerY = change.position.y
                            trySwapDraggedItem(hitKey)
                        }
                    } finally {
                        finishDrag(commit = committed)
                    }
                }
            },
    ) {
        listContent(previewEntries, draggedKey)

        val activeOverlay = draggedOverlaySnapshot
        if (draggedKey != null && activeOverlay != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = overlayHorizontalPadding)
                    .zIndex(20f)
                    .graphicsLayer {
                        translationY = computeOverlayTopPx()
                        scaleX = 1.02f
                        scaleY = 1.02f
                    },
            ) {
                overlayContent(activeOverlay.first, activeOverlay.second)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QueueTrackRowCard(
    idx: Int,
    track: Track,
    isCurrent: Boolean,
    isLiked: Boolean,
    isSelected: Boolean = false,
    isOffline: Boolean,
    isPersonalTop: Boolean,
    isQueueMode: Boolean,
    isDragging: Boolean,
    allTimePlays: Int,
    hapticsEnabled: Boolean,
    showReorderHandle: Boolean,
    dragInteractionActive: Boolean,
    marqueeActive: Boolean = false,
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    onSelect: (Int, Track) -> Unit,
    onToggleSelect: ((Track) -> Unit)? = null,
    onLongPress: (Int, Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onDragToQueueStart: ((Track, Offset) -> Unit)? = null,
    onDragToQueueMove: ((Offset) -> Unit)? = null,
    onDragToQueueEnd: ((Track, Offset) -> Unit)? = null,
    onDragToQueueCancel: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current

    val cardColor = when {
        isDragging -> colorScheme.primary
            .copy(alpha = if (deckColors.isDark) 0.24f else 0.18f)
            .compositeOver(
                if (deckColors.isDark) Color(0xFF0E131D).copy(alpha = 0.36f) else Color.White.copy(alpha = 0.44f),
            )
        isSelected -> colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.20f else 0.14f)
        isCurrent -> colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.16f else 0.10f)
        else -> Color.Transparent
    }

    val rowShapeModifier = if (isDragging) {
        Modifier
            .clip(TRACK_ROW_SHAPE)
            .border(1.5.dp, colorScheme.primary, TRACK_ROW_SHAPE)
    } else {
        Modifier
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(rowShapeModifier)
            .background(cardColor)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VerticalTrackIndexLabel(
            indexNumber = idx + 1,
            fontWeight = FontWeight.Medium,
            color = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant,
            modifier = Modifier
                .height(48.dp)
                .desktopRightClick { onLongPress(idx, track) }
                .combinedClickable(
                    enabled = !dragInteractionActive,
                    onClick = { onSelect(idx, track) },
                    onLongClick = {
                        if (hapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onLongPress(idx, track)
                    },
                ),
        )

        Spacer(modifier = Modifier.width(6.dp))

        val popularTrackIds = LocalPopularTrackIds.current
        Box(contentAlignment = Alignment.TopEnd) {
            VinylTrackCover(
                coverUrl = track.coverUrl(200),
                size = 50.dp,
                isActive = isCurrent,
                isPopular = track.isPopular || popularTrackIds.contains(track.id),
                isPersonalTop = isPersonalTop,
                playCount = allTimePlays,
                showCornerRibbon = false,
                onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                onLongPressPlayStats = { onOpenTrackStats(track) },
                animateEffects = false,
                modifier = Modifier.trackCoverDragToQueue(
                    track = track,
                    hapticsEnabled = hapticsEnabled,
                    enabled = !dragInteractionActive,
                    onTap = { onSelect(idx, track) },
                    onDragStart = if (!isQueueMode && onDragToQueueStart != null) { pos -> onDragToQueueStart(track, pos) } else null,
                    onDragMove = if (!isQueueMode) onDragToQueueMove else null,
                    onDragEnd = if (!isQueueMode && onDragToQueueEnd != null) { pos -> onDragToQueueEnd(track, pos) } else null,
                    onDragCancel = if (!isQueueMode) onDragToQueueCancel else null,
                ),
            )
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .padding(1.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surface.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Row(
            modifier = Modifier
                .weight(1f)
                .desktopRightClick { onLongPress(idx, track) }
                .combinedClickable(
                    enabled = !dragInteractionActive,
                    onClick = { onSelect(idx, track) },
                    onLongClick = {
                        if (hapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onLongPress(idx, track)
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = "$allTimePlays · ${formatDurationMs(track.durationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.5.sp,
                        color = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Icon(
                        imageVector = if (isOffline) DownloadedTrayIconVector else Icons.Rounded.Download,
                        contentDescription = if (isOffline) strings.downloadedBadgeDesc else strings.notDownloadedDesc,
                        tint = if (isOffline) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.34f),
                        modifier = Modifier.size(12.dp),
                    )
                    if (LocalIsFckCensorTrack.current(track.id)) {
                        FckCensorBadge(compact = true)
                    }
                }

                Text(
                    text = track.title,
                    fontSize = 14.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isCurrent && marqueeActive) {
                                Modifier.platterSlowMarquee(LocalPlatterAnimationsActive.current)
                            } else {
                                Modifier
                            },
                        ),
                )

                Text(
                    text = track.artists,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isCurrent && marqueeActive) {
                                Modifier.platterSlowMarquee(LocalPlatterAnimationsActive.current)
                            } else {
                                Modifier
                            },
                        ),
                )
            }

            if (!isQueueMode && !track.id.startsWith("local_")) {
                LikeHeartButton(
                    isLiked = isLiked,
                    onClick = { onToggleLike(track) },
                    modifier = Modifier.size(32.dp),
                )
            }

            IconButton(
                onClick = { onLongPress(idx, track) },
                enabled = !dragInteractionActive,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    modifier = Modifier.size(18.dp),
                )
            }

            if (showReorderHandle) {
                Box(
                    modifier = Modifier.size(width = 36.dp, height = 42.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = strings.reorderTrackDesc,
                        tint = if (isDragging) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

internal fun entryOrigIndex(index: Int, entries: List<QueueDragEntry>): Int =
    entries.getOrNull(index)?.origIndex ?: index

internal fun isTrackRowCurrent(
    origIndex: Int,
    track: Track,
    isQueueMode: Boolean,
    activeTrackId: String?,
    activeQueueIndex: Int?,
): Boolean = if (isQueueMode && activeQueueIndex != null) {
    origIndex == activeQueueIndex
} else {
    activeTrackId != null && track.id == activeTrackId
}

internal data class QueueDragEntry(
    val key: String,
    val track: Track,
    val origIndex: Int = 0,
)

internal fun buildQueueDragEntries(tracks: List<Track>): List<QueueDragEntry> =
    buildIndexedQueueDragEntries(tracks.mapIndexed { idx, track -> idx to track })

internal fun buildIndexedQueueDragEntries(indexedTracks: List<Pair<Int, Track>>): List<QueueDragEntry> {
    val counts = HashMap<String, Int>(indexedTracks.size)
    return indexedTracks.map { (origIdx, t) ->
        val c = counts[t.id] ?: 0
        counts[t.id] = c + 1
        QueueDragEntry(key = "${t.id}#$c", track = t, origIndex = origIdx)
    }
}

internal data class VisibleDragSlot(
    val index: Int,
    val offset: Int,
    val size: Int,
)

internal fun resolveDragSwapTargetIndex(
    currentIndex: Int,
    draggedMidY: Float,
    itemCount: Int,
    visibleSlots: List<VisibleDragSlot>,
): Int? {
    if (currentIndex !in 0 until itemCount || visibleSlots.isEmpty()) return null
    val sorted = if (visibleSlots.size > 1 && visibleSlots.zipWithNext().any { (a, b) -> a.index > b.index }) {
        visibleSlots.sortedBy { it.index }
    } else {
        visibleSlots
    }
    val cur = sorted.firstOrNull { it.index == currentIndex }
    if (cur == null) {
        val first = sorted.first()
        val last = sorted.last()
        return when {
            currentIndex < first.index && first.index in 0 until itemCount ->
                sorted.lastOrNull { draggedMidY > it.offset + it.size * 0.5f }?.index ?: first.index
            currentIndex > last.index && last.index in 0 until itemCount ->
                sorted.firstOrNull { draggedMidY < it.offset + it.size * 0.5f }?.index ?: last.index
            else -> null
        }
    }
    val curMid = cur.offset + cur.size * 0.5f
    if (draggedMidY < curMid && currentIndex > 0) {
        val candidate = sorted
            .firstOrNull { it.index < currentIndex && draggedMidY < it.offset + it.size * 0.5f }
            ?.index
        if (candidate != null) return candidate
    }
    if (draggedMidY > curMid && currentIndex < itemCount - 1) {
        val candidate = sorted
            .lastOrNull { it.index > currentIndex && draggedMidY > it.offset + it.size * 0.5f }
            ?.index
        if (candidate != null) return candidate
    }
    return null
}

internal fun computeEdgeAutoScrollSpeedPx(
    pointerY: Float,
    viewportHeight: Float,
    edgeZonePx: Float,
    maxStepPx: Float,
): Float {
    if (viewportHeight <= 0f || edgeZonePx <= 0f || maxStepPx <= 0f) return 0f
    return when {
        pointerY < edgeZonePx -> {
            val depth = ((edgeZonePx - pointerY) / edgeZonePx).coerceIn(0f, 2.0f)
            -(depth * maxStepPx)
        }
        pointerY > viewportHeight - edgeZonePx -> {
            val depth = ((pointerY - (viewportHeight - edgeZonePx)) / edgeZonePx).coerceIn(0f, 2.0f)
            depth * maxStepPx
        }
        else -> 0f
    }
}

@Composable
private fun SwipeToDeleteTrackWrapper(
    itemKey: String,
    enabled: Boolean,
    swipeBlocked: Boolean = false,
    excludedEndWidth: Dp = 0.dp,
    hapticsEnabled: Boolean,
    deleteContentDesc: String,
    scope: CoroutineScope,
    onRemove: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dirSign = if (isRtl) 1f else -1f
    val triggerThresholdPx = with(density) { 104.dp.toPx() }
    val maxSwipePx = with(density) { 260.dp.toPx() }
    val excludedEndPx = with(density) { excludedEndWidth.toPx() }
    val flingVelThresholdPx = with(density) { 400.dp.toPx() }
    val minFlingDistancePx = with(density) { 14.dp.toPx() }
    val offsetXState = remember(itemKey) { mutableFloatStateOf(0f) }
    var animJob by remember(itemKey) { mutableStateOf<Job?>(null) }
    var didHaptic by remember(itemKey) { mutableStateOf(false) }
    var allowSwipe by remember(itemKey) { mutableStateOf(false) }
    val latestOnRemove by rememberUpdatedState(onRemove)
    val latestSwipeBlocked by rememberUpdatedState(swipeBlocked)
    val showDeleteBackdrop by remember(itemKey, dirSign) { derivedStateOf { (offsetXState.floatValue * dirSign) > 6f } }
    val isSwiped by remember(itemKey) { derivedStateOf { offsetXState.floatValue != 0f } }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isSwiped) Modifier.clip(TRACK_ROW_SHAPE) else Modifier),
    ) {
        if (showDeleteBackdrop) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val revealAlpha = (((offsetXState.floatValue * dirSign) - 6f) / 68f).coerceIn(0f, 1f)
                        drawRect(Color(0xFFE53935).copy(alpha = revealAlpha * 0.86f))
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = deleteContentDesc,
                    tint = Color.White,
                    modifier = Modifier
                        .padding(end = 22.dp)
                        .size(22.dp)
                        .graphicsLayer {
                            alpha = (((offsetXState.floatValue * dirSign) - 6f) / 68f).coerceIn(0f, 1f)
                        },
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isSwiped) {
                        Modifier.graphicsLayer { translationX = offsetXState.floatValue }
                    } else {
                        Modifier
                    },
                )
                .pointerInput(itemKey, excludedEndPx, isRtl) {
                    var velTracker: VelocityTracker? = null
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            allowSwipe = !latestSwipeBlocked && (
                                excludedEndPx <= 0f ||
                                    if (isRtl) startOffset.x > excludedEndPx else startOffset.x < size.width - excludedEndPx
                                )
                            didHaptic = false
                            if (allowSwipe) {
                                animJob?.cancel()
                                velTracker = VelocityTracker()
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (!allowSwipe || latestSwipeBlocked) return@detectHorizontalDragGestures
                            velTracker?.addPosition(change.uptimeMillis, change.position)
                            val cur = offsetXState.floatValue
                            val next = if (isRtl) {
                                (cur + dragAmount).coerceIn(0f, maxSwipePx)
                            } else {
                                (cur + dragAmount).coerceIn(-maxSwipePx, 0f)
                            }
                            val movedTowardDelete = if (isRtl) {
                                cur > 2f || dragAmount > 1f
                            } else {
                                cur < -2f || dragAmount < -1f
                            }
                            if (movedTowardDelete) {
                                change.consume()
                                offsetXState.floatValue = next
                                if (!didHaptic && (next * dirSign) >= triggerThresholdPx) {
                                    didHaptic = true
                                    if (hapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                }
                            }
                        },
                        onDragEnd = {
                            val tracker = velTracker
                            velTracker = null
                            if (!allowSwipe) {
                                if (offsetXState.floatValue != 0f) offsetXState.floatValue = 0f
                                return@detectHorizontalDragGestures
                            }
                            val vx = tracker?.calculateVelocity()?.x ?: 0f
                            val swipedDist = offsetXState.floatValue * dirSign
                            val towardDeleteVel = vx * dirSign
                            if (swipedDist >= triggerThresholdPx ||
                                (towardDeleteVel > flingVelThresholdPx && swipedDist > minFlingDistancePx)
                            ) {
                                animJob = scope.launch {
                                    animate(
                                        initialValue = offsetXState.floatValue,
                                        targetValue = dirSign * maxSwipePx,
                                        initialVelocity = (towardDeleteVel.coerceAtLeast(200f)) * dirSign,
                                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 480f),
                                    ) { value, _ -> offsetXState.floatValue = value }
                                    latestOnRemove()
                                }
                            } else {
                                animJob = scope.launch {
                                    animate(
                                        initialValue = offsetXState.floatValue,
                                        targetValue = 0f,
                                        initialVelocity = vx,
                                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
                                    ) { value, _ -> offsetXState.floatValue = value }
                                }
                            }
                        },
                        onDragCancel = {
                            velTracker = null
                            allowSwipe = false
                            animJob = scope.launch {
                                animate(
                                    initialValue = offsetXState.floatValue,
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
                                ) { value, _ -> offsetXState.floatValue = value }
                            }
                        },
                    )
                },
        ) {
            content()
        }
    }
}
