package com.platter.music.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.Track
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.MiniQueueTrackRow
import com.platter.music.ui.components.trackTextInputFocus
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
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
                        stiffness = 460f,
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
        expandAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = 440f,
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

    // Pull-up from bottom of scrolled list shrinks the drawer smoothly back into the top capsule.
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
                if (source == NestedScrollSource.UserInput && !listState.canScrollForward && available.y < 0f) {
                    dragShrinkPx = (dragShrinkPx - available.y).coerceIn(0f, fullDrawerHeightPx)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragShrinkPx > 0f) {
                    if (dragShrinkPx >= dismissThresholdPx || -available.y >= flingVelThresholdPx) {
                        triggerDismiss()
                    } else {
                        val anim = Animatable(dragShrinkPx)
                        anim.animateTo(0f, tween(170, easing = FastOutSlowInEasing)) {
                            dragShrinkPx = value
                        }
                    }
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val baseScrim = glassSheetScrimColor(deckColors.isDark)
    val islandShape = RoundedCornerShape(26.dp)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val maxListHeightDp = ((maxHeight * 0.55f) - 116.dp).coerceIn(180.dp, 420.dp)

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
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(start = 14.dp, top = 8.dp, end = 14.dp)
                .nestedScroll(queueNestedScroll),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        cornerRadius = 26.dp,
                        isDark = deckColors.isDark,
                        tint = coverTint,
                        strong = true,
                        useContentBackdrop = true,
                        blurRadius = 16.dp,
                        refractionThickness = 18.dp,
                        dispersion = 4.4f,
                        shapeOverride = islandShape,
                        backdropMinIntervalMs = 50L,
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
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header matching the player top capsule — tapping closes cleanly back into it
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clickable(onClick = triggerDismiss)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = strings.crateTitle(crate),
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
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
                                text = strings.queuePositionSubline(currentIndex, tracks.size) + modeSuffix,
                                fontSize = 10.sp,
                                lineHeight = 11.5.sp,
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

                    // Collapsible body expanding out of the capsule
                    val visibleFrac = visibleFracProvider()
                    if (!isDismissing || visibleFrac > 0.002f) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds()
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints)
                                    val naturalH = placeable.height.coerceAtLeast(1)
                                    fullDrawerHeightPx = naturalH.toFloat()
                                    val clippedH = (naturalH * visibleFracProvider()).roundToInt().coerceIn(0, naturalH)
                                    layout(placeable.width, clippedH) {
                                        placeable.place(0, 0)
                                    }
                                }
                                .graphicsLayer {
                                    alpha = (visibleFracProvider() * 1.4f).coerceIn(0f, 1f)
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colorScheme.outline.copy(alpha = 0.20f)),
                            )

                            // Thin top action strip: Search, Shuffle, Reverse
                            if (isSearchOpen) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(38.dp)
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = strings.searchTracksPlaceholder,
                                                fontSize = 12.5.sp,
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
                                                fontSize = 12.5.sp,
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
                                            .size(28.dp)
                                            .clip(CircleShape)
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
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${strings.queueLabel} · ${strings.formatTrackCount(indexedTracks.size)}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (!queueEditLocked && tracks.size > 1) {
                                        QueueActionChipButton(
                                            onClick = onShuffleQueue,
                                            active = isShuffleEnabled,
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shuffle,
                                                contentDescription = strings.shuffleListLabel,
                                                tint = if (isShuffleEnabled) colorScheme.primary else colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(2.dp))
                                        QueueActionChipButton(
                                            onClick = onReverseQueue,
                                            active = isReverseOrderEnabled,
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.SwapVert,
                                                contentDescription = strings.reverseOrderLabel,
                                                tint = if (isReverseOrderEnabled) colorScheme.primary else colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(2.dp))
                                    }
                                    QueueActionChipButton(
                                        onClick = { isSearchOpen = true },
                                        active = false,
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = strings.searchDesc,
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colorScheme.outline.copy(alpha = 0.14f)),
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
                                    .heightIn(max = maxListHeightDp),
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
                                    modifier = Modifier.fillMaxWidth(),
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
            .background(if (active) colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
