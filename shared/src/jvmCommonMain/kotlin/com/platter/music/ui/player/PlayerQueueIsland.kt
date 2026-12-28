package com.platter.music.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.Track
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.ui.components.platterJellyOverscroll
import com.platter.music.ui.components.rememberPlatterFlingBehavior
import com.platter.music.ui.MiniQueueTrackRow
import com.platter.music.ui.components.trackTextInputFocus
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.platterSlowMarquee
import com.platter.music.ui.theme.modalGlassContainerColor
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * Floating Liquid Glass queue island anchored at the top player capsule.
 * Mirrors the expanded mini-player queue drawer: unfolds smoothly from the capsule,
 * refracts the spinning translucent vinyl disc beneath it, and collapses back inside.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerQueueIslandOverlay(
    crate: Crate,
    tracks: List<Track>,
    currentIndex: Int,
    personalTopTrackIds: Set<String>,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    hapticsEnabled: Boolean,
    queueEditLocked: Boolean,
    isShuffleEnabled: Boolean,
    isReverseOrderEnabled: Boolean,
    audioEnergyProvider: () -> Float,
    coverTint: Color,
    anchorCapsuleBounds: Rect? = null,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueTrack: (Int, Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onOpenTrackMenu: (Int, Track) -> Unit,
    onShuffleQueue: () -> Unit,
    onReverseQueue: () -> Unit,
    onOpenProgressChanged: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val animationsActive = LocalPlatterAnimationsActive.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 68.dp.toPx() }
    val flingVelThresholdPx = with(density) { 320.dp.toPx() }

    val expandAnim = remember { Animatable(0f) }
    var dragShrinkPx by remember { mutableFloatStateOf(0f) }
    var fullDrawerHeightPx by remember { mutableFloatStateOf(320f) }
    var isDismissing by remember { mutableStateOf(false) }

    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    val initialIdx = if (currentIndex in tracks.indices) (currentIndex - 1).coerceAtLeast(0) else 0
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIdx)
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnOpenProgressChanged by rememberUpdatedState(onOpenProgressChanged)

    val playingSourceTitle = strings.crateTitle(crate).trim().takeIf { it.isNotBlank() }
    val activeAlbumTitle = tracks.getOrNull(currentIndex)?.albumTitle?.trim()?.takeIf { it.isNotBlank() }
    val sourceHeader = when {
        playingSourceTitle != null &&
            activeAlbumTitle != null &&
            !playingSourceTitle.equals(activeAlbumTitle, ignoreCase = true) -> {
            "$playingSourceTitle · $activeAlbumTitle"
        }
        playingSourceTitle != null -> playingSourceTitle
        activeAlbumTitle != null -> activeAlbumTitle
        else -> strings.crateTitle(crate)
    }

    val visibleFracProvider: () -> Float = {
        val height = fullDrawerHeightPx.coerceAtLeast(1f)
        val dragFrac = (dragShrinkPx / height).coerceIn(0f, 1f)
        (expandAnim.value * (1f - dragFrac)).coerceIn(0f, 1f)
    }

    val triggerDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            scope.launch {
                val startFrac = visibleFracProvider()
                expandAnim.snapTo(startFrac)
                dragShrinkPx = 0f
                expandAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.94f,
                        stiffness = 225f,
                    ),
                )
                latestOnOpenProgressChanged(0f)
                latestOnDismiss()
            }
        }
    }

    PlatformBackHandler(enabled = true) {
        if (isSearchOpen) {
            searchQuery = ""
            isSearchOpen = false
        } else {
            triggerDismiss()
        }
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        expandAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.92f,
                stiffness = 195f,
            ),
        )
    }

    LaunchedEffect(Unit) {
        snapshotFlow { visibleFracProvider() }.collect { frac ->
            latestOnOpenProgressChanged(frac)
        }
    }

    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) searchFocusRequester.requestFocus()
    }

    val indexedTracks = remember(tracks, searchQuery) {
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
    val canReorder = !queueEditLocked && tracks.size > 1 && searchQuery.isBlank()

    // Pull-up from bottom of scrolled list shrinks the drawer only when the gesture began at the bottom (requires finger lift after scrolling down).
    var gestureStartedAtBottom by remember { mutableStateOf(false) }
    var gestureConsumedListScroll by remember { mutableStateOf(false) }
    val queueNestedScroll = remember(dismissThresholdPx, flingVelThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && dragShrinkPx > 0f && available.y > 0f) {
                    val consumed = minOf(available.y, dragShrinkPx)
                    dragShrinkPx = (dragShrinkPx - consumed).coerceAtLeast(0f)
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (abs(consumed.y) > 0.5f) {
                        gestureConsumedListScroll = true
                    }
                    if (gestureStartedAtBottom && !gestureConsumedListScroll && !listState.canScrollForward && available.y < 0f) {
                        dragShrinkPx = (dragShrinkPx - available.y).coerceIn(0f, fullDrawerHeightPx)
                        return Offset(0f, available.y)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragShrinkPx > 0f) {
                    gestureStartedAtBottom = false
                    gestureConsumedListScroll = false
                    if (dragShrinkPx >= dismissThresholdPx || -available.y >= flingVelThresholdPx) {
                        triggerDismiss()
                    } else {
                        val anim = Animatable(dragShrinkPx)
                        anim.animateTo(0f, tween(280, easing = FastOutSlowInEasing)) {
                            dragShrinkPx = value
                        }
                    }
                    return available
                }
                gestureStartedAtBottom = false
                gestureConsumedListScroll = false
                return Velocity.Zero
            }
        }
    }

    val baseScrim = glassSheetScrimColor(deckColors.isDark)
    val statusTopPx = with(density) { WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx() }
    var overlayRootOrigin by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(15f)
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                if (p != overlayRootOrigin) overlayRootOrigin = p
            },
    ) {
        val maxListHeightDp = ((maxHeight - 230.dp) * 0.65f).coerceIn(160.dp, 400.dp)
        val containerW = with(density) { maxWidth.toPx() }
        val sidePadPx = with(density) { 14.dp.toPx() }
        val maxIslandW = minOf((containerW - sidePadPx * 2f).coerceAtLeast(160f), with(density) { 560.dp.toPx() })
        val maxIslandWDp = with(density) { maxIslandW.toDp() }
        val targetLeft = (containerW - maxIslandW) * 0.5f
        val targetRight = targetLeft + maxIslandW

        val startLeft: Float
        val startRight: Float
        val topY: Float
        val headerHeightDp: androidx.compose.ui.unit.Dp
        if (anchorCapsuleBounds != null && anchorCapsuleBounds.width > 10f) {
            val localRect = anchorCapsuleBounds.translate(-overlayRootOrigin)
            startLeft = localRect.left
            startRight = localRect.right
            topY = localRect.top
            headerHeightDp = with(density) { localRect.height.toDp() }.coerceIn(36.dp, 52.dp)
        } else {
            val fbInset = with(density) { 68.dp.toPx() }
            startLeft = fbInset
            startRight = (containerW - fbInset).coerceAtLeast(fbInset + 100f)
            topY = statusTopPx + with(density) { 2.dp.toPx() }
            headerHeightDp = 44.dp
        }
        val startW = (startRight - startLeft).coerceIn(96f, maxIslandW)
        val startWDp = with(density) { startW.toDp() }
        val capsuleCenterX = (startLeft + startRight) * 0.5f
        val targetCenterX = (targetLeft + targetRight) * 0.5f
        val headerHeightPx = with(density) { headerHeightDp.toPx() }
        val expandedHeaderHeightPx = maxOf(headerHeightPx, with(density) { 54.dp.toPx() })
        val headerRisePx = with(density) { 3.dp.toPx() }
        val islandShape = remember { RoundedCornerShape(24.dp) }

        val curWidthPxProvider: () -> Float = {
            startW + (maxIslandW - startW) * visibleFracProvider()
        }
        val curLeftPxProvider: () -> Float = {
            val f = visibleFracProvider()
            val w = startW + (maxIslandW - startW) * f
            val cx = capsuleCenterX + (targetCenterX - capsuleCenterX) * f
            cx - w * 0.5f
        }

        // Lighter scrim keeps the spinning transparent disc visible beneath the floating island
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(baseScrim.copy(alpha = baseScrim.alpha * 0.65f * visibleFracProvider()))
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = triggerDismiss,
                ),
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(targetLeft.roundToInt(), topY.roundToInt()) }
                .widthIn(max = maxIslandWDp)
                .graphicsLayer {
                    translationX = curLeftPxProvider() - targetLeft
                    alpha = (visibleFracProvider() * 8f).coerceIn(0f, 1f)
                }
                .nestedScroll(queueNestedScroll),
        ) {
            Surface(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val maxW = maxIslandW.roundToInt().coerceIn(96, constraints.maxWidth.coerceAtLeast(96))
                        val curW = curWidthPxProvider().roundToInt().coerceIn(96, maxW)
                        val placeable = measurable.measure(constraints.copy(minWidth = curW, maxWidth = curW))
                        layout(placeable.width, placeable.height) {
                            placeable.place(0, 0)
                        }
                    }
                    .liquidGlass(
                        cornerRadius = 24.dp,
                        isDark = deckColors.isDark,
                        tint = coverTint,
                        strong = false,
                        useContentBackdrop = true,
                        blurRadius = 12.dp,
                        refractionThickness = 16.dp,
                        dispersion = 4.4f,
                        shapeOverride = islandShape,
                        translationOffsetProvider = { Offset(curLeftPxProvider() - targetLeft, 0f) },
                        backdropMinIntervalMs = run {
                            val settled by remember { derivedStateOf { visibleFracProvider() >= 0.999f } }
                            if (settled) 2_000L else 50L
                        },
                        frostReferenceSizeProvider = {
                            Size(maxIslandW, (expandedHeaderHeightPx + fullDrawerHeightPx).coerceAtLeast(expandedHeaderHeightPx))
                        },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = islandShape,
                color = Color.Transparent,
                contentColor = colorScheme.onSurface,
                shadowElevation = 0.dp,
            ) {
                // Measure child layout at fixed maxIslandW so LazyColumn never re-measures row widths per frame.
                val extraFrostColor = if (deckColors.isDark) Color(0xFF0E1118) else Color.White
                Column(
                    modifier = Modifier
                        .clipToBounds()
                        .drawBehind {
                            val extraAlpha = visibleFracProvider() * 0.22f
                            if (extraAlpha > 0.002f) {
                                drawRect(extraFrostColor.copy(alpha = extraAlpha))
                            }
                        }
                        .layout { measurable, constraints ->
                            val fullW = maxIslandW.roundToInt().coerceAtLeast(96)
                            val placeable = measurable.measure(
                                Constraints(
                                    minWidth = fullW,
                                    maxWidth = fullW,
                                    minHeight = constraints.minHeight,
                                    maxHeight = constraints.maxHeight,
                                ),
                            )
                            val hostW = constraints.maxWidth.coerceAtLeast(1)
                            layout(hostW, placeable.height) {
                                placeable.place((hostW - placeable.width) / 2, 0)
                            }
                        },
                ) {
                    // Header row: unfolds title+sub-album & larger Shuffle/Reverse/Search actions inline
                    if (isSearchOpen) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(headerHeightDp.coerceAtLeast(54.dp))
                                .padding(horizontal = 14.dp),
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
                            QueueActionChipButton(
                                onClick = {
                                    searchQuery = ""
                                    isSearchOpen = false
                                },
                                active = false,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.close,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    } else {
                        val modeSuffix = when {
                            isReverseOrderEnabled -> " · ${strings.reverseOrderBadge}"
                            isShuffleEnabled -> " · ${strings.shuffleOrderBadge}"
                            else -> ""
                        }
                        val sublineText = strings.queuePositionSubline(currentIndex, tracks.size) + modeSuffix
                        val sublineColor = if (isReverseOrderEnabled || isShuffleEnabled) {
                            colorScheme.primary
                        } else {
                            colorScheme.onSurfaceVariant
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .layout { measurable, constraints ->
                                    val targetH = (headerHeightPx + (expandedHeaderHeightPx - headerHeightPx) * visibleFracProvider())
                                        .roundToInt()
                                        .coerceAtLeast(1)
                                    val placeable = measurable.measure(
                                        constraints.copy(minHeight = targetH, maxHeight = targetH),
                                    )
                                    layout(placeable.width, targetH) {
                                        placeable.place(0, 0)
                                    }
                                }
                                .clickable(enabled = !isDismissing, onClick = triggerDismiss),
                        ) {
                            // Layer 1: Centered collapsed capsule title (crossfades smoothly out as width expands)
                            Column(
                                modifier = Modifier
                                    .width(startWDp)
                                    .align(Alignment.Center)
                                    .padding(horizontal = 14.dp)
                                    .graphicsLayer {
                                        alpha = (1f - visibleFracProvider() * 2.8f).coerceIn(0f, 1f)
                                    },
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = sourceHeader,
                                    fontSize = 12.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text = sublineText,
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    color = sublineColor,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            // Layer 2: Expanded header with inline controls (crossfades cleanly in with no alignment snap)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.CenterStart)
                                    .padding(start = 16.dp, end = 10.dp)
                                    .graphicsLayer {
                                        val a = ((visibleFracProvider() - 0.16f) / 0.54f).coerceIn(0f, 1f)
                                        alpha = a
                                        translationY = (1f - a) * headerRisePx
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.Start,
                                ) {
                                    Text(
                                        text = sourceHeader,
                                        fontSize = 12.5.sp,
                                        lineHeight = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurface,
                                        textAlign = TextAlign.Start,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .platterSlowMarquee(animationsActive),
                                    )
                                    Text(
                                        text = sublineText,
                                        fontSize = 10.5.sp,
                                        lineHeight = 12.sp,
                                        color = sublineColor,
                                        textAlign = TextAlign.Start,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                Spacer(modifier = Modifier.width(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.graphicsLayer {
                                        val a = ((visibleFracProvider() - 0.16f) / 0.54f).coerceIn(0f, 1f)
                                        val s = 0.90f + 0.10f * a
                                        scaleX = s
                                        scaleY = s
                                    },
                                ) {
                                    if (!queueEditLocked && tracks.size > 1) {
                                        QueueActionChipButton(
                                            onClick = { if (!isDismissing && visibleFracProvider() > 0.35f) onShuffleQueue() },
                                            active = isShuffleEnabled,
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shuffle,
                                                contentDescription = strings.shuffleListLabel,
                                                tint = if (isShuffleEnabled) colorScheme.primary else colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(21.dp),
                                            )
                                        }
                                        QueueActionChipButton(
                                            onClick = { if (!isDismissing && visibleFracProvider() > 0.35f) onReverseQueue() },
                                            active = isReverseOrderEnabled,
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SwapVert,
                                                contentDescription = strings.reverseOrderLabel,
                                                tint = if (isReverseOrderEnabled) colorScheme.primary else colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                    QueueActionChipButton(
                                        onClick = { if (!isDismissing && visibleFracProvider() > 0.35f) isSearchOpen = true },
                                        active = false,
                                        modifier = Modifier.size(38.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = strings.searchDesc,
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(21.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Collapsible body stays mounted and unfolds simultaneously with horizontal expansion
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                val naturalH = placeable.height.coerceAtLeast(1)
                                if (kotlin.math.abs(fullDrawerHeightPx - naturalH) > 0.5f) {
                                    fullDrawerHeightPx = naturalH.toFloat()
                                }
                                val clippedH = (naturalH * visibleFracProvider()).roundToInt().coerceIn(0, naturalH)
                                layout(placeable.width, clippedH) {
                                    placeable.place(0, 0)
                                }
                            }
                            .graphicsLayer {
                                alpha = (visibleFracProvider() * 1.45f).coerceIn(0f, 1f)
                            },
                    ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colorScheme.outline.copy(alpha = 0.16f)),
                            )

                            VerticalQueueReorderContainer(
                                indexedTracks = indexedTracks,
                                listState = listState,
                                canReorder = canReorder,
                                hapticsEnabled = hapticsEnabled,
                                handleStartOffsetFromRight = 84.dp,
                                handleEndOffsetFromRight = 38.dp,
                                overlayHorizontalPadding = 0.dp,
                                onMove = onMoveQueueTrack,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = maxListHeightDp)
                                    .pointerInput(listState) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                            gestureStartedAtBottom = !listState.canScrollForward
                                            gestureConsumedListScroll = false
                                            do {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                            } while (event.changes.any { it.pressed })
                                            if (dragShrinkPx <= 0.5f) {
                                                gestureStartedAtBottom = false
                                                gestureConsumedListScroll = false
                                            }
                                        }
                                    },
                                overlayContent = { overlayIdx, overlayTrack ->
                                    MiniQueueTrackRow(
                                        origIndex = overlayIdx,
                                        track = overlayTrack,
                                        isCurrent = overlayIdx == currentIndex,
                                        isDragging = true,
                                        canReorder = canReorder,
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
                                    state = listState,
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
                                        contentType = { _, _ -> "queueIslandRow" },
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
                                                isCurrent = entry.origIndex == currentIndex,
                                                isDragging = false,
                                                canReorder = canReorder,
                                                animateFire = false,
                                                personalTopTrackIds = personalTopTrackIds,
                                                playStatsPeriod = playStatsPeriod,
                                                listeningStats = listeningStats,
                                                audioEnergyProvider = audioEnergyProvider,
                                                onOpenTrackMenu = {
                                                    if (draggedKey == null) onOpenTrackMenu(entry.origIndex, entry.track)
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

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colorScheme.outline.copy(alpha = 0.16f)),
                            )

                            // Bottom drag handle — drag up smoothly collapses the island back into the capsule
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(dismissThresholdPx, flingVelThresholdPx) {
                                        var velTracker: VelocityTracker? = null
                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                velTracker = VelocityTracker()
                                            },
                                            onVerticalDrag = { change, dragAmount ->
                                                change.consume()
                                                velTracker?.addPosition(change.uptimeMillis, change.position)
                                                dragShrinkPx = (dragShrinkPx - dragAmount).coerceIn(0f, fullDrawerHeightPx)
                                            },
                                            onDragEnd = {
                                                val vyUp = -(velTracker?.calculateVelocity()?.y ?: 0f)
                                                velTracker = null
                                                if (dragShrinkPx >= dismissThresholdPx || vyUp >= flingVelThresholdPx) {
                                                    triggerDismiss()
                                                } else {
                                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                                        val anim = Animatable(dragShrinkPx)
                                                        anim.animateTo(0f, tween(170, easing = FastOutSlowInEasing)) {
                                                            dragShrinkPx = value
                                                        }
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                velTracker = null
                                                scope.launch {
                                                    val anim = Animatable(dragShrinkPx)
                                                    anim.animateTo(0f, tween(170, easing = FastOutSlowInEasing)) {
                                                        dragShrinkPx = value
                                                    }
                                                }
                                            },
                                        )
                                    }
                                    .padding(vertical = 10.dp),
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
                        }
                }
            }
        }
    }
}

/**
 * Non-modal desktop queue panel rendered inline over the desktop right-column lyrics/meta slot.
 * Never installs a fullscreen scrim so controls outside the panel stay clickable at all times.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DesktopInlineQueueCard(
    crate: Crate,
    tracks: List<Track>,
    currentIndex: Int,
    personalTopTrackIds: Set<String>,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    hapticsEnabled: Boolean,
    queueEditLocked: Boolean,
    isShuffleEnabled: Boolean,
    isReverseOrderEnabled: Boolean,
    audioEnergyProvider: () -> Float,
    coverTint: Color,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueTrack: (Int, Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onOpenTrackMenu: (Int, Track) -> Unit,
    onShuffleQueue: () -> Unit,
    onReverseQueue: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val animationsActive = LocalPlatterAnimationsActive.current
    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val initialIdx = if (currentIndex in tracks.indices) (currentIndex - 1).coerceAtLeast(0) else 0
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIdx)

    com.platter.music.platform.PlatformBackHandler(enabled = true) {
        if (isSearchOpen) {
            isSearchOpen = false
            searchQuery = ""
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) searchFocusRequester.requestFocus()
    }

    val playingSourceTitle = strings.crateTitle(crate).trim().takeIf { it.isNotBlank() }
    val activeAlbumTitle = tracks.getOrNull(currentIndex)?.albumTitle?.trim()?.takeIf { it.isNotBlank() }
    val sourceHeader = when {
        playingSourceTitle != null &&
            activeAlbumTitle != null &&
            !playingSourceTitle.equals(activeAlbumTitle, ignoreCase = true) -> {
            "$playingSourceTitle · $activeAlbumTitle"
        }
        playingSourceTitle != null -> playingSourceTitle
        activeAlbumTitle != null -> activeAlbumTitle
        else -> strings.crateTitle(crate)
    }

    val indexedTracks = remember(tracks, searchQuery) {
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
    val canReorder = !queueEditLocked && tracks.size > 1 && searchQuery.isBlank()
    val cardShape = remember { RoundedCornerShape(22.dp) }
    val moderateGlass = LocalModerateGlass.current
    val cardBg = modalGlassContainerColor(deckColors.isDark, moderateGlass = moderateGlass, tint = coverTint).copy(
        alpha = if (deckColors.isDark) 0.24f else 0.34f,
    )
    val cardBorder = Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.56f)

    Surface(
        modifier = modifier
            .liquidGlass(
                cornerRadius = 22.dp,
                isDark = deckColors.isDark,
                tint = coverTint,
                strong = true,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                refractionThickness = 16.dp,
                dispersion = 4.2f,
                shapeOverride = cardShape,
            ),
        shape = cardShape,
        color = cardBg,
        contentColor = colorScheme.onSurface,
        border = BorderStroke(1.dp, cardBorder),
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isSearchOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(19.dp),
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
                            textStyle = TextStyle(color = colorScheme.onSurface, fontSize = 13.5.sp),
                            cursorBrush = SolidColor(colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                                .trackTextInputFocus(),
                        )
                    }
                    QueueActionChipButton(
                        onClick = {
                            searchQuery = ""
                            isSearchOpen = false
                        },
                        active = false,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.close,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                val modeSuffix = when {
                    isReverseOrderEnabled -> " · ${strings.reverseOrderBadge}"
                    isShuffleEnabled -> " · ${strings.shuffleOrderBadge}"
                    else -> ""
                }
                val sublineText = strings.queuePositionSubline(currentIndex, tracks.size) + modeSuffix
                val sublineColor = if (isReverseOrderEnabled || isShuffleEnabled) {
                    colorScheme.primary
                } else {
                    colorScheme.onSurfaceVariant
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sourceHeader,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .platterSlowMarquee(animationsActive),
                        )
                        Text(
                            text = sublineText,
                            fontSize = 11.sp,
                            color = sublineColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (!queueEditLocked && tracks.size > 1) {
                        QueueActionChipButton(
                            onClick = onShuffleQueue,
                            active = isShuffleEnabled,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = strings.shuffleListLabel,
                                tint = if (isShuffleEnabled) colorScheme.primary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        QueueActionChipButton(
                            onClick = onReverseQueue,
                            active = isReverseOrderEnabled,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = strings.reverseOrderLabel,
                                tint = if (isReverseOrderEnabled) colorScheme.primary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    QueueActionChipButton(
                        onClick = { isSearchOpen = true },
                        active = false,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = strings.searchDesc,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    QueueActionChipButton(
                        onClick = onDismiss,
                        active = false,
                        modifier = Modifier.size(34.dp),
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colorScheme.outline.copy(alpha = 0.16f)),
            )

            VerticalQueueReorderContainer(
                indexedTracks = indexedTracks,
                listState = listState,
                canReorder = canReorder,
                hapticsEnabled = hapticsEnabled,
                handleStartOffsetFromRight = 84.dp,
                handleEndOffsetFromRight = 38.dp,
                overlayHorizontalPadding = 0.dp,
                onMove = onMoveQueueTrack,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                overlayContent = { overlayIdx, overlayTrack ->
                    MiniQueueTrackRow(
                        origIndex = overlayIdx,
                        track = overlayTrack,
                        isCurrent = overlayIdx == currentIndex,
                        isDragging = true,
                        canReorder = canReorder,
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
                    state = listState,
                    flingBehavior = rememberPlatterFlingBehavior(),
                    modifier = Modifier
                        .fillMaxSize()
                        .platterJellyOverscroll(allowStartBounce = LocalPlatformUiActions.current.isDesktop, allowEndBounce = true),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    userScrollEnabled = draggedKey == null,
                ) {
                    itemsIndexed(
                        items = previewEntries,
                        key = { _, entry -> entry.key },
                        contentType = { _, _ -> "queueIslandRow" },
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
                                isCurrent = entry.origIndex == currentIndex,
                                isDragging = false,
                                canReorder = canReorder,
                                animateFire = false,
                                personalTopTrackIds = personalTopTrackIds,
                                playStatsPeriod = playStatsPeriod,
                                listeningStats = listeningStats,
                                audioEnergyProvider = audioEnergyProvider,
                                onOpenTrackMenu = {
                                    if (draggedKey == null) onOpenTrackMenu(entry.origIndex, entry.track)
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
}

@Composable
private fun QueueActionChipButton(
    onClick: () -> Unit,
    active: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(
                if (active) {
                    colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    colorScheme.onSurface.copy(alpha = 0.07f)
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
