package com.platter.music.ui.player

import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PersonalTopCalculator
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.ui.components.DownloadedTrayIconVector
import com.platter.music.ui.components.FloatingHeartsOverlay
import com.platter.music.ui.components.LikeHeartButton
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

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
    onCyclePlayStatsPeriod: () -> Unit = {},
    onOpenTrackStats: (Track) -> Unit = {},
    onSelectTrack: (Int, List<Track>) -> Unit,
    onDownloadCrate: (List<Track>) -> Unit,
    onToggleLikeTrack: (Track) -> Unit,
    onToggleLikeAlbum: (Crate) -> Unit,
    onEnqueueTracks: ((List<Track>) -> Unit)? = null,
    onLongPressTrack: (Int, Track) -> Unit,
    onStartWaveFromCrate: (Crate) -> Unit,
    onRemoveTrack: ((Int, Track) -> Unit)? = null,
    onMoveTrack: ((Int, Int) -> Unit)? = null,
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
    var searchQuery by remember { mutableStateOf("") }
    var isQueueSearchOpen by remember { mutableStateOf(false) }
    var selectedTrackIds by remember(crate.id) { mutableStateOf<List<String>>(emptyList()) }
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
    val triggerDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            onWillDismiss()
            scope.launch {
                sheetProgress.animateTo(0f, tween(210, easing = FastOutSlowInEasing))
                onOpenProgressChanged?.invoke(0f)
                onDismiss()
            }
        }
    }
    PlatformBackHandler(onBack = {
        when {
            selectedTrackIds.isNotEmpty() -> selectedTrackIds = emptyList()
            isQueueSearchOpen -> {
                isQueueSearchOpen = false
                searchQuery = ""
            }
            else -> triggerDismiss()
        }
    })
    LaunchedEffect(Unit) {
        sheetProgress.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = 360f))
    }
    DisposableEffect(Unit) {
        onDispose { onOpenProgressChanged?.invoke(0f) }
    }

    val sheetDragModifier = Modifier.pointerInput(fromTop) {
        val velTracker = VelocityTracker()
        detectVerticalDragGestures(
            onDragStart = { velTracker.resetTracking() },
            onDragEnd = {
                val vy = velTracker.calculateVelocity().y
                val offset = dragOffsetY.value
                val shouldClose = if (fromTop) {
                    offset < -115f || (vy < -750f && offset < -24f)
                } else {
                    offset > 130f || (vy > 750f && offset > 24f)
                }
                if (shouldClose) {
                    triggerDismiss()
                } else {
                    scope.launch {
                        dragOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.84f, stiffness = 400f),
                            initialVelocity = vy,
                        )
                    }
                }
            },
            onDragCancel = {
                scope.launch {
                    dragOffsetY.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = 400f))
                }
            },
        ) { change, dragAmount ->
            velTracker.addPosition(change.uptimeMillis, change.position)
            val next = dragOffsetY.value + dragAmount
            val clamped = if (fromTop) next.coerceAtMost(0f) else next.coerceAtLeast(0f)
            scope.launch { dragOffsetY.snapTo(clamped) }
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val isAlbumLiked = crate.type == CrateType.ALBUM && (crate.isLiked || likedAlbumIds.contains(crate.id))
    val effectivePersonalTopIds = remember(crate.id, crate.type, tracks, personalTopTrackIds, playScores) {
        if (crate.type == CrateType.ALBUM) {
            PersonalTopCalculator.computeAlbumTop(tracks.map { it.id }, playScores, maxCount = 2)
        } else {
            personalTopTrackIds
        }
    }

    val filteredTracks = remember(tracks, searchQuery) {
        if (searchQuery.isBlank()) {
            tracks
        } else {
            val q = searchQuery.trim().lowercase()
            tracks.filter {
                it.title.lowercase().contains(q) || it.artists.lowercase().contains(q)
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
        val latestOnOpenProgressChanged by rememberUpdatedState(onOpenProgressChanged)
        val effectiveOpenProvider = {
            val dragCloseFrac = (kotlin.math.abs(dragOffsetY.value) / sheetHeightPx).coerceIn(0f, 1f)
            (sheetProgress.value * (1f - dragCloseFrac)).coerceIn(0f, 1f)
        }
        LaunchedEffect(sheetHeightPx) {
            snapshotFlow { effectiveOpenProvider() }.collect {
                latestOnOpenProgressChanged?.invoke(it)
            }
        }
        val listBottomPadding = if (fromTop && !isLandscape) 4.dp else navBottom + bottomContentPadding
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

        Box(modifier = Modifier.align(sheetAlignment)) {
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
            Surface(
                modifier = baseSizeModifier
                    .graphicsLayer {
                        val openFactor = sheetProgress.value.coerceIn(0f, 1f)
                        val baseSlide = if (fromTop) -(1f - openFactor) * sheetHeightPx else (1f - openFactor) * sheetHeightPx
                        val y = baseSlide + dragOffsetY.value
                        translationY = if (fromTop) y.coerceAtMost(0f) else y.coerceAtLeast(0f)
                        alpha = openFactor.coerceIn(0f, 1f)
                    }
                    .liquidGlass(
                        cornerRadius = 24.dp,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary.copy(alpha = 0.45f),
                        strong = true,
                        useContentBackdrop = true,
                        blurRadius = 16.dp,
                        refractionThickness = 18.dp,
                        dispersion = 4.4f,
                        glareFactor = 0.16f,
                        fresnelFactor = 0.06f,
                        shapeOverride = sheetShape,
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
                Column(
                    modifier = Modifier
                        .fillMaxSize()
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

                        if (fromTop) {
                            AnimatedContent(
                                targetState = isQueueSearchOpen,
                                label = "queueHeaderSearch",
                            ) { searching ->
                                if (searching) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            placeholder = { Text(strings.searchTracksPlaceholder, fontSize = 13.sp) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.Search,
                                                    contentDescription = null,
                                                    tint = colorScheme.onSurfaceVariant,
                                                )
                                            },
                                            singleLine = true,
                                            shape = CircleShape,
                                            modifier = Modifier.weight(1f),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedContainerColor = Color.White.copy(alpha = if (deckColors.isDark) 0.10f else 0.56f),
                                                unfocusedContainerColor = Color.White.copy(alpha = if (deckColors.isDark) 0.07f else 0.42f),
                                                focusedBorderColor = colorScheme.primary.copy(alpha = 0.72f),
                                                unfocusedBorderColor = Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.50f),
                                                focusedTextColor = colorScheme.onSurface,
                                                unfocusedTextColor = colorScheme.onSurface,
                                            ),
                                        )
                                        IconButton(
                                            onClick = {
                                                searchQuery = ""
                                                isQueueSearchOpen = false
                                            },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = strings.close,
                                                tint = if (deckColors.isDark) Color.White else colorScheme.onBackground,
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    text = headerLabel ?: strings.queueHeaderCaps,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colorScheme.primary,
                                                )
                                                Text(
                                                    text = strings.formatTrackCount(filteredTracks.size),
                                                    fontSize = 12.sp,
                                                    color = colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                )
                                            }
                                            Text(
                                                text = strings.crateTitle(crate),
                                                fontSize = 19.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colorScheme.onBackground,
                                                maxLines = 1,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .basicMarquee(iterations = Int.MAX_VALUE),
                                            )
                                        }

                                        IconButton(onClick = { isQueueSearchOpen = true }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Search,
                                                contentDescription = strings.searchDesc,
                                                tint = if (deckColors.isDark) Color.White else colorScheme.onBackground,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }

                                        if (uiActions.isDesktop) {
                                            IconButton(onClick = triggerDismiss) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = strings.close,
                                                    tint = if (deckColors.isDark) Color.White else colorScheme.onBackground,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = headerLabel ?: strings.crateTypeLabel(crate.type),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colorScheme.primary,
                                    )
                                    Text(
                                        text = strings.crateTitle(crate),
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = strings.formatTrackCount(filteredTracks.size),
                                        fontSize = 12.sp,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (crate.type == CrateType.ALBUM && crate.ownerUid != null) {
                                        GlassCircleButton(
                                            onClick = { onToggleLikeAlbum(crate) },
                                            size = 36.dp,
                                            useSurfaceFallback = true,
                                        ) {
                                            LikeHeartButton(
                                                isLiked = isAlbumLiked,
                                                onClick = { onToggleLikeAlbum(crate) },
                                                modifier = Modifier.size(36.dp),
                                            )
                                        }
                                    }
                                    if (crate.type == CrateType.ARTIST || crate.type == CrateType.USER_PLAYLIST || crate.type == CrateType.ALBUM) {
                                        GlassCircleButton(
                                            onClick = { onStartWaveFromCrate(crate) },
                                            enabled = !playbackLocked,
                                            size = 36.dp,
                                            useSurfaceFallback = true,
                                        ) {
                                            Icon(
                                                Icons.Rounded.Radio,
                                                contentDescription = strings.waveFromPlaylistDesc,
                                                tint = colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }

                                    val undownloadedTracks = remember(tracks, offlineTrackIds) {
                                        tracks.filter { !it.id.startsWith("local_") && !offlineTrackIds.contains(it.id) }
                                    }
                                    if (crate.type != CrateType.OFFLINE && undownloadedTracks.isNotEmpty()) {
                                        GlassCircleButton(
                                            onClick = { onDownloadCrate(undownloadedTracks) },
                                            size = 36.dp,
                                            useSurfaceFallback = true,
                                        ) {
                                            Icon(
                                                Icons.Rounded.Download,
                                                contentDescription = strings.downloadAllDesc,
                                                tint = colorScheme.onBackground,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }

                                    val hasPlaylistActions = crate.type == CrateType.USER_PLAYLIST &&
                                        (onRenamePlaylist != null || onChangePlaylistCover != null || onDeletePlaylist != null)
                                    if (hasPlaylistActions) {
                                        Box {
                                            GlassCircleButton(
                                                onClick = { showPlaylistMenu = true },
                                                size = 36.dp,
                                                useSurfaceFallback = true,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MoreVert,
                                                    contentDescription = strings.playlistsSection,
                                                    tint = colorScheme.onBackground,
                                                    modifier = Modifier.size(18.dp),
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

                                    GlassCircleButton(
                                        onClick = triggerDismiss,
                                        size = 36.dp,
                                        useSurfaceFallback = true,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = strings.close,
                                            tint = colorScheme.onBackground,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!fromTop) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(strings.searchTracksPlaceholder, fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = colorScheme.onSurfaceVariant)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = strings.clear, tint = colorScheme.onSurfaceVariant)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color.White.copy(alpha = if (deckColors.isDark) 0.10f else 0.56f),
                                unfocusedContainerColor = Color.White.copy(alpha = if (deckColors.isDark) 0.07f else 0.42f),
                                focusedBorderColor = colorScheme.primary.copy(alpha = 0.72f),
                                unfocusedBorderColor = Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.50f),
                                focusedTextColor = colorScheme.onSurface,
                                unfocusedTextColor = colorScheme.onSurface,
                            ),
                        )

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
                                                        var lastRoot = barCoordsRef.value?.localToRoot(down.position) ?: down.position
                                                        while (true) {
                                                            val event = awaitPointerEvent()
                                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                            if (!change.pressed) {
                                                                if (started) {
                                                                    change.consume()
                                                                    onDragTracksToQueueEnd?.invoke(latestSel, lastRoot)
                                                                    selectedTrackIds = emptyList()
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
                                                                lastRoot = barCoordsRef.value?.localToRoot(change.position) ?: change.position
                                                                onDragTracksToQueueStart.invoke(latestSel, lastRoot)
                                                            }
                                                            if (started) {
                                                                change.consume()
                                                                lastRoot = barCoordsRef.value?.localToRoot(change.position) ?: lastRoot
                                                                onDragTracksToQueueMove?.invoke(lastRoot)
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
                            isLoading && filteredTracks.isEmpty() -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = colorScheme.primary)
                                }
                            }
                            filteredTracks.isEmpty() -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(strings.noTracksHereYet, color = colorScheme.onSurfaceVariant)
                                }
                            }
                            else -> {
                                val resolveOriginalIndex: (Int, Track) -> Int = { idx, track ->
                                    if (searchQuery.isBlank() && tracks.getOrNull(idx)?.id == track.id) {
                                        idx
                                    } else {
                                        tracks.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: idx
                                    }
                                }
                                val selectedIdSet = remember(selectedTrackIds) { selectedTrackIds.toSet() }
                                val toggleTrackSelection: (Track) -> Unit = { tr ->
                                    selectedTrackIds = if (tr.id in selectedTrackIds) {
                                        selectedTrackIds.filterNot { it == tr.id }
                                    } else {
                                        selectedTrackIds + tr.id
                                    }
                                }
                                TrackCardsList(
                                    tracks = filteredTracks,
                                    activeTrackId = activeTrackId,
                                    likedTrackIds = likedTrackIds,
                                    selectedTrackIds = selectedIdSet,
                                    selectedTracks = selectedTracks,
                                    offlineTrackIds = offlineTrackIds,
                                    personalTopTrackIds = effectivePersonalTopIds,
                                    playStatsPeriod = playStatsPeriod,
                                    listeningStats = listeningStats,
                                    hapticsEnabled = hapticsEnabled,
                                    scrollToActiveOnOpen = fromTop,
                                    isQueueMode = fromTop,
                                    audioEnergyProvider = audioEnergyProvider,
                                    beatPulseProvider = beatPulseProvider,
                                    bottomContentPadding = listBottomPadding,
                                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                    onOpenTrackStats = onOpenTrackStats,
                                    onSelect = { idx ->
                                        val target = filteredTracks.getOrNull(idx) ?: return@TrackCardsList
                                        if (!fromTop && selectedTrackIds.isNotEmpty()) {
                                            if (hapticsEnabled) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            toggleTrackSelection(target)
                                        } else {
                                            onSelectTrack(resolveOriginalIndex(idx, target), tracks)
                                        }
                                    },
                                    onToggleSelect = if (!fromTop && onEnqueueTracks != null) toggleTrackSelection else null,
                                    onToggleLike = onToggleLikeTrack,
                                    onEnqueueTracks = if (!fromTop && onEnqueueTracks != null) {
                                        { list ->
                                            onEnqueueTracks(list)
                                            if (list.size > 1 || (list.size == 1 && list.first().id in selectedIdSet)) {
                                                selectedTrackIds = emptyList()
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    onDragTracksToQueueStart = if (!fromTop) onDragTracksToQueueStart else null,
                                    onDragTracksToQueueMove = if (!fromTop) onDragTracksToQueueMove else null,
                                    onDragTracksToQueueEnd = if (!fromTop && onDragTracksToQueueEnd != null) {
                                        { list, pos ->
                                            onDragTracksToQueueEnd(list, pos)
                                            if (list.any { it.id in selectedIdSet }) {
                                                selectedTrackIds = emptyList()
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    onDragTracksToQueueCancel = if (!fromTop) onDragTracksToQueueCancel else null,
                                    onLongPress = { idx, track ->
                                        onLongPressTrack(resolveOriginalIndex(idx, track), track)
                                    },
                                    onRemove = if (!queueEditLocked && onRemoveTrack != null) {
                                        { idx, track ->
                                            onRemoveTrack(resolveOriginalIndex(idx, track), track)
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
    tracks: List<Track>,
    activeTrackId: String?,
    likedTrackIds: Set<String>,
    selectedTrackIds: Set<String> = emptySet(),
    selectedTracks: List<Track> = emptyList(),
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
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    onSelect: (Int) -> Unit,
    onToggleSelect: ((Track) -> Unit)? = null,
    onToggleLike: (Track) -> Unit,
    onEnqueueTracks: ((List<Track>) -> Unit)? = null,
    onDragTracksToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueMove: ((Offset) -> Unit)? = null,
    onDragTracksToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueCancel: (() -> Unit)? = null,
    onLongPress: (Int, Track) -> Unit,
    onRemove: ((Int, Track) -> Unit)? = null,
    onMove: ((Int, Int) -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val initialIndex = remember {
        if (scrollToActiveOnOpen && activeTrackId != null) {
            val found = tracks.indexOfFirst { it.id == activeTrackId }
            if (found > 0) found - 1 else 0
        } else {
            0
        }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val swipeScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isListScrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    var previewEntries by remember { mutableStateOf(buildQueueDragEntries(tracks)) }
    var draggedKey by remember { mutableStateOf<String?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    var dragCurrentIndex by remember { mutableIntStateOf(-1) }
    var dragAbortedExternally by remember { mutableStateOf(false) }
    var dragGrabOffsetInItem by remember { mutableFloatStateOf(0f) }
    var dragPointerY by remember { mutableFloatStateOf(0f) }
    var draggedItemHeightPx by remember { mutableIntStateOf(0) }
    var draggedOverlaySnapshot by remember { mutableStateOf<Pair<Int, Track>?>(null) }
    val latestTracks by rememberUpdatedState(tracks)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val latestDraggedKey by rememberUpdatedState(draggedKey)
    val latestSelectedTrackIds by rememberUpdatedState(selectedTrackIds)
    val latestSelectedTracks by rememberUpdatedState(selectedTracks)
    val resolvePayload: (Track) -> List<Track> = { track ->
        if (latestSelectedTrackIds.contains(track.id) && latestSelectedTracks.isNotEmpty()) {
            latestSelectedTracks
        } else {
            listOf(track)
        }
    }

    LaunchedEffect(tracks) {
        if (draggedKey == null) {
            previewEntries = buildQueueDragEntries(tracks)
        } else if (
            tracks.size == previewEntries.size &&
            tracks.groupingBy { it.id }.eachCount() == previewEntries.groupingBy { it.track.id }.eachCount()
        ) {
            // Preserve active drag order if only track metadata (likes/counts) refreshed in background.
            val byId = tracks.associateBy { it.id }
            previewEntries = previewEntries.map { entry ->
                entry.copy(track = byId[entry.track.id] ?: entry.track)
            }
        } else {
            dragAbortedExternally = true
            draggedKey = null
            dragStartIndex = -1
            dragCurrentIndex = -1
            draggedOverlaySnapshot = null
            previewEntries = buildQueueDragEntries(tracks)
        }
    }

    LaunchedEffect(draggedKey, tracks) {
        if (draggedKey == null) {
            kotlinx.coroutines.delay(250L)
            if (draggedKey == null && previewEntries.map { it.track.id } != tracks.map { it.id }) {
                previewEntries = buildQueueDragEntries(tracks)
            }
        }
    }

    fun computeOverlayTopPx(layoutInfo: androidx.compose.foundation.lazy.LazyListLayoutInfo = listState.layoutInfo): Float {
        val viewportH = layoutInfo.viewportSize.height.toFloat()
        val maxTop = (viewportH - draggedItemHeightPx.toFloat()).coerceAtLeast(0f)
        return (dragPointerY - dragGrabOffsetInItem).coerceIn(0f, maxTop)
    }

    fun trySwapDraggedItem(activeKey: String) {
        val layoutInfo = listState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo
        val curInfo = visible.firstOrNull { it.key == activeKey }
        // If our placeholder is still laid out at its previous slot while waiting for relayout,
        // wait one layout pass before reading neighbor offsets so rapid pointer events cannot ping-pong.
        if (curInfo != null && curInfo.index != dragCurrentIndex) return

        val overlayContentTop = computeOverlayTopPx(layoutInfo) - layoutInfo.beforeContentPadding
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
        draggedOverlaySnapshot = draggedOverlaySnapshot?.let { (_, tr) -> targetIdx to tr }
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
            latestOnMove?.invoke(from, to)
        } else {
            previewEntries = buildQueueDragEntries(latestTracks)
        }
    }

    LaunchedEffect(draggedKey) {
        val activeKey = draggedKey ?: return@LaunchedEffect
        val maxStepPx = with(density) { 14.dp.toPx() }
        val maxEdgeZonePx = with(density) { 74.dp.toPx() }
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
            if (scrollSpeed != 0f) {
                val consumed = listState.scrollBy(scrollSpeed)
                if (consumed != 0f) {
                    trySwapDraggedItem(activeKey)
                }
            } else {
                trySwapDraggedItem(activeKey)
            }
        }
    }

    LaunchedEffect(listState) {
        var lastIdx = -1
        var lastAt = 0L
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { firstIdx ->
                if (latestDraggedKey != null) return@collect
                val now = System.nanoTime() / 1_000_000L
                if (lastIdx != -1 &&
                    lastIdx != firstIdx &&
                    latestHapticsEnabled &&
                    now - lastAt >= 55L
                ) {
                    lastAt = now
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                lastIdx = firstIdx
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (latestOnMove == null || draggedKey != null) return@awaitEachGesture
                    val handleLeftX = size.width - with(density) { (if (isQueueMode) 56.dp else 74.dp).toPx() }
                    val handleRightX = size.width - with(density) { (if (isQueueMode) 6.dp else 14.dp).toPx() }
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
                    draggedOverlaySnapshot = hitItem.index to hitEntry.track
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
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = if (isQueueMode) 14.dp else 18.dp,
                top = if (isQueueMode) 8.dp else 14.dp,
                end = if (isQueueMode) 14.dp else 18.dp,
                bottom = (if (isQueueMode) 8.dp else 14.dp) + bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(if (isQueueMode) 6.dp else 8.dp),
        ) {
            itemsIndexed(
                items = previewEntries,
                key = { _, entry -> entry.key },
                contentType = { _, _ -> "trackRow" },
            ) { idx, entry ->
                val track = entry.track
                val itemKey = entry.key
                val isDragging = draggedKey == itemKey
                val rowContainerModifier = if (isDragging) {
                    Modifier
                        .fillMaxWidth()
                        .alpha(0f)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .animateItem(
                            fadeInSpec = tween(180),
                            fadeOutSpec = tween(150),
                            placementSpec = spring(
                                dampingRatio = 0.88f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                }

                Box(modifier = rowContainerModifier) {
                    SwipeToDeleteTrackWrapper(
                        itemKey = itemKey,
                        enabled = onRemove != null,
                        swipeBlocked = draggedKey != null,
                        excludedEndWidth = if (onMove != null) (if (isQueueMode) 48.dp else 56.dp) else 0.dp,
                        hapticsEnabled = hapticsEnabled,
                        deleteContentDesc = strings.removeTrackDesc,
                        scope = swipeScope,
                        onRemove = { onRemove?.invoke(idx, track) },
                    ) {
                        val isSelected = selectedTrackIds.contains(track.id)
                        QueueTrackRowCard(
                            idx = idx,
                            track = track,
                            isCurrent = track.id == activeTrackId,
                            isLiked = likedTrackIds.contains(track.id),
                            isSelected = isSelected,
                            isOffline = offlineTrackIds.contains(track.id),
                            isPersonalTop = personalTopTrackIds.contains(track.id),
                            isQueueMode = isQueueMode,
                            isDragging = false,
                            playStatsPeriod = playStatsPeriod,
                            listeningStats = listeningStats,
                            hapticsEnabled = hapticsEnabled,
                            audioEnergyProvider = audioEnergyProvider,
                            beatPulseProvider = beatPulseProvider,
                            showReorderHandle = onMove != null,
                            dragInteractionActive = draggedKey != null,
                            marqueeActive = LocalPlatterAnimationsActive.current && draggedKey == null && !isListScrolling,
                            onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                            onOpenTrackStats = onOpenTrackStats,
                            onSelect = { onSelect(idx) },
                            onToggleSelect = onToggleSelect?.let { cb -> { cb(track) } },
                            onLongPress = { onLongPress(idx, track) },
                            onToggleLike = { onToggleLike(track) },
                            onEnqueueTracks = onEnqueueTracks?.let { cb -> { cb(resolvePayload(track)) } },
                            onDragToQueueStart = onDragTracksToQueueStart?.let { cb -> { pos -> cb(resolvePayload(track), pos) } },
                            onDragToQueueMove = onDragTracksToQueueMove,
                            onDragToQueueEnd = onDragTracksToQueueEnd?.let { cb -> { pos -> cb(resolvePayload(track), pos) } },
                            onDragToQueueCancel = onDragTracksToQueueCancel,
                        )
                    }
                }
            }
        }

        val activeOverlay = draggedOverlaySnapshot
        if (draggedKey != null && activeOverlay != null) {
            val (overlayIdx, overlayTrack) = activeOverlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isQueueMode) 14.dp else 18.dp)
                    .zIndex(20f)
                    .graphicsLayer {
                        translationY = computeOverlayTopPx()
                        scaleX = 1.02f
                        scaleY = 1.02f
                    },
            ) {
                QueueTrackRowCard(
                    idx = overlayIdx,
                    track = overlayTrack,
                    isCurrent = overlayTrack.id == activeTrackId,
                    isLiked = likedTrackIds.contains(overlayTrack.id),
                    isOffline = offlineTrackIds.contains(overlayTrack.id),
                    isPersonalTop = personalTopTrackIds.contains(overlayTrack.id),
                    isQueueMode = isQueueMode,
                    isDragging = true,
                    playStatsPeriod = playStatsPeriod,
                    listeningStats = listeningStats,
                    hapticsEnabled = hapticsEnabled,
                    audioEnergyProvider = audioEnergyProvider,
                    beatPulseProvider = beatPulseProvider,
                    showReorderHandle = true,
                    dragInteractionActive = true,
                    onCyclePlayStatsPeriod = {},
                    onOpenTrackStats = {},
                    onSelect = {},
                    onLongPress = {},
                    onToggleLike = {},
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueueTrackRowCard(
    idx: Int,
    track: Track,
    isCurrent: Boolean,
    isLiked: Boolean,
    isSelected: Boolean = false,
    isOffline: Boolean,
    isPersonalTop: Boolean,
    isQueueMode: Boolean,
    isDragging: Boolean,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    hapticsEnabled: Boolean,
    audioEnergyProvider: () -> Float,
    beatPulseProvider: () -> Float,
    showReorderHandle: Boolean,
    dragInteractionActive: Boolean,
    marqueeActive: Boolean = false,
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    onSelect: () -> Unit,
    onToggleSelect: (() -> Unit)? = null,
    onLongPress: () -> Unit,
    onToggleLike: () -> Unit,
    onEnqueueTracks: (() -> Unit)? = null,
    onDragToQueueStart: ((Offset) -> Unit)? = null,
    onDragToQueueMove: ((Offset) -> Unit)? = null,
    onDragToQueueEnd: ((Offset) -> Unit)? = null,
    onDragToQueueCancel: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current

    val cardTintBorder = Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.38f)
    val borderStroke = when {
        isDragging -> BorderStroke(1.8.dp, colorScheme.primary)
        isSelected -> BorderStroke(1.8.dp, colorScheme.primary)
        isCurrent -> BorderStroke(1.5.dp, colorScheme.primary)
        else -> BorderStroke(1.dp, cardTintBorder)
    }
    val cardColor = when {
        isDragging -> if (deckColors.isDark) {
            Color(0xFF171C28).copy(alpha = 0.94f)
        } else {
            Color.White.copy(alpha = 0.94f)
        }
        isSelected -> colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.24f else 0.18f)
        isCurrent -> colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.22f else 0.16f)
        else -> if (deckColors.isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.24f)
    }
    val cardCorner = if (isQueueMode) 14.dp else 16.dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                enabled = !dragInteractionActive,
                onClick = onSelect,
                onLongClick = {
                    if (!isQueueMode && onToggleSelect != null) {
                        if (hapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onToggleSelect()
                    } else {
                        onLongPress()
                    }
                },
            ),
        shape = RoundedCornerShape(cardCorner),
        color = cardColor,
        border = borderStroke,
        shadowElevation = if (isDragging) 12.dp else 0.dp,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (isLiked && isCurrent && !isDragging) {
                FloatingHeartsOverlay(
                    modifier = Modifier.matchParentSize(),
                    heartCount = 4,
                    intensity = 0.58f,
                    beatProvider = beatPulseProvider,
                )
            }
            if (isQueueMode) {
                val allTimePlays = listeningStats.countFor(track.id, PlayStatsPeriod.ALL_TIME, track.playCount)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colorScheme.onSurface.copy(alpha = 0.02f))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(52.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.graphicsLayer { rotationZ = -90f },
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    VinylTrackCover(
                        coverUrl = track.coverUrl(200),
                        size = 54.dp,
                        isActive = isCurrent,
                        isPopular = track.isPopular,
                        isPersonalTop = isPersonalTop,
                        playCount = allTimePlays,
                        playStatsPeriod = playStatsPeriod,
                        showCornerRibbon = false,
                        onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                        onLongPressPlayStats = { onOpenTrackStats(track) },
                        audioEnergyProvider = audioEnergyProvider,
                        animateEffects = false,
                        modifier = Modifier.clickable(enabled = !dragInteractionActive) {
                            if (hapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onLongPress()
                        },
                    )

                    Spacer(modifier = Modifier.width(10.dp))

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
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = track.title,
                                fontSize = 14.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier
                                    .weight(1f)
                                    .basicMarquee(iterations = if (marqueeActive) Int.MAX_VALUE else 0),
                            )
                            if (showReorderHandle) {
                                Box(
                                    modifier = Modifier.size(width = 36.dp, height = 22.dp),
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

                        Text(
                            text = track.artists,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .basicMarquee(iterations = if (marqueeActive) Int.MAX_VALUE else 0),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colorScheme.onSurface.copy(alpha = 0.02f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        val coverCoordsRef = remember { CrateCoordsRef() }
                        VinylTrackCover(
                            coverUrl = track.coverUrl(200),
                            size = 76.dp,
                            isActive = isCurrent,
                            isPopular = track.isPopular,
                            isPersonalTop = isPersonalTop,
                            playCount = listeningStats.countFor(track.id, playStatsPeriod, track.playCount),
                            playStatsPeriod = playStatsPeriod,
                            showCornerRibbon = false,
                            onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                            onLongPressPlayStats = { onOpenTrackStats(track) },
                            audioEnergyProvider = audioEnergyProvider,
                            animateEffects = false,
                            modifier = Modifier
                                .onGloballyPositioned { coverCoordsRef.value = it }
                                .then(
                                    if (onDragToQueueStart != null) {
                                        Modifier.pointerInput(track.id, isSelected) {
                                            var lastCoverRoot = Offset.Zero
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { pos ->
                                                    if (hapticsEnabled) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    }
                                                    val rootPos = coverCoordsRef.value?.localToRoot(pos) ?: pos
                                                    lastCoverRoot = rootPos
                                                    onDragToQueueStart(rootPos)
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    val rootPos = coverCoordsRef.value?.localToRoot(change.position) ?: lastCoverRoot
                                                    lastCoverRoot = rootPos
                                                    onDragToQueueMove?.invoke(rootPos)
                                                },
                                                onDragEnd = {
                                                    onDragToQueueEnd?.invoke(lastCoverRoot)
                                                },
                                                onDragCancel = {
                                                    onDragToQueueCancel?.invoke()
                                                },
                                            )
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(enabled = !dragInteractionActive) {
                                    if (onToggleSelect != null && isSelected) {
                                        onToggleSelect()
                                    } else {
                                        if (hapticsEnabled) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        onLongPress()
                                    }
                                },
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .padding(2.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.surface.copy(alpha = 0.92f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                text = "#${idx + 1} · ${formatDurationMs(track.durationMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant,
                            )
                            if (isOffline) {
                                Icon(
                                    imageVector = DownloadedTrayIconVector,
                                    contentDescription = strings.downloadedBadgeDesc,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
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

                    if (onEnqueueTracks != null) {
                        val btnCoordsRef = remember { CrateCoordsRef() }
                        val latestOnEnqueue by rememberUpdatedState(onEnqueueTracks)
                        val latestOnDragStart by rememberUpdatedState(onDragToQueueStart)
                        val latestOnDragMove by rememberUpdatedState(onDragToQueueMove)
                        val latestOnDragEnd by rememberUpdatedState(onDragToQueueEnd)
                        val latestOnDragCancel by rememberUpdatedState(onDragToQueueCancel)
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .onGloballyPositioned { btnCoordsRef.value = it }
                                .pointerInput(track.id) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        var dragStarted = false
                                        var completed = false
                                        var lastBtnRoot = Offset.Zero
                                        val touchSlopPx = viewConfiguration.touchSlop * 0.75f
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Main)
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                            if (change == null || !change.pressed) {
                                                if (dragStarted) {
                                                    latestOnDragEnd?.invoke(lastBtnRoot)
                                                } else if (!down.isConsumed) {
                                                    latestOnEnqueue()
                                                }
                                                completed = true
                                                break
                                            }
                                            if (!dragStarted && latestOnDragStart != null) {
                                                val dist = kotlin.math.hypot(
                                                    change.position.x - down.position.x,
                                                    change.position.y - down.position.y,
                                                )
                                                if (dist > touchSlopPx) {
                                                    dragStarted = true
                                                    change.consume()
                                                    if (hapticsEnabled) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    val rootPos = btnCoordsRef.value?.localToRoot(change.position) ?: change.position
                                                    lastBtnRoot = rootPos
                                                    latestOnDragStart?.invoke(rootPos)
                                                }
                                            } else if (dragStarted) {
                                                change.consume()
                                                val rootPos = btnCoordsRef.value?.localToRoot(change.position) ?: lastBtnRoot
                                                lastBtnRoot = rootPos
                                                latestOnDragMove?.invoke(rootPos)
                                            }
                                        }
                                        if (!completed && dragStarted) {
                                            latestOnDragCancel?.invoke()
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                contentDescription = strings.addToQueueAction,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }

                    if (!track.id.startsWith("local_")) {
                        Spacer(modifier = Modifier.width(2.dp))
                        LikeHeartButton(
                            isLiked = isLiked,
                            onClick = onToggleLike,
                            modifier = Modifier.size(34.dp),
                        )
                    }

                    if (showReorderHandle) {
                        Box(
                            modifier = Modifier.size(width = 40.dp, height = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = strings.reorderTrackDesc,
                                tint = if (isDragging) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

internal data class QueueDragEntry(
    val key: String,
    val track: Track,
)

internal fun buildQueueDragEntries(tracks: List<Track>): List<QueueDragEntry> {
    val counts = HashMap<String, Int>(tracks.size)
    return tracks.map { t ->
        val c = counts[t.id] ?: 0
        counts[t.id] = c + 1
        QueueDragEntry(key = "${t.id}#$c", track = t)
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
    val triggerThresholdPx = with(density) { 104.dp.toPx() }
    val maxSwipePx = with(density) { 260.dp.toPx() }
    val excludedEndPx = with(density) { excludedEndWidth.toPx() }
    val offsetX = remember(itemKey) { Animatable(0f) }
    var didHaptic by remember(itemKey) { mutableStateOf(false) }
    var allowSwipe by remember(itemKey) { mutableStateOf(false) }
    val latestOnRemove by rememberUpdatedState(onRemove)
    val latestSwipeBlocked by rememberUpdatedState(swipeBlocked)
    val showDeleteBackdrop by remember(itemKey) { derivedStateOf { offsetX.value < -6f } }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)),
    ) {
        if (showDeleteBackdrop) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val revealAlpha = ((-offsetX.value - 6f) / 68f).coerceIn(0f, 1f)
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
                            alpha = ((-offsetX.value - 6f) / 68f).coerceIn(0f, 1f)
                        },
                )
            }
        }
        val velTracker = remember(itemKey) { VelocityTracker() }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX.value }
                .pointerInput(itemKey, excludedEndPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            allowSwipe = !latestSwipeBlocked && (excludedEndPx <= 0f || startOffset.x < size.width - excludedEndPx)
                            didHaptic = false
                            velTracker.resetTracking()
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (!allowSwipe || latestSwipeBlocked) return@detectHorizontalDragGestures
                            velTracker.addPosition(change.uptimeMillis, change.position)
                            val next = (offsetX.value + dragAmount).coerceIn(-maxSwipePx, 0f)
                            if (offsetX.value < -2f || dragAmount < -1f) {
                                change.consume()
                                scope.launch { offsetX.snapTo(next) }
                                if (!didHaptic && -next >= triggerThresholdPx) {
                                    didHaptic = true
                                    if (hapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                }
                            }
                        },
                        onDragEnd = {
                            if (!allowSwipe) {
                                if (offsetX.value != 0f) scope.launch { offsetX.snapTo(0f) }
                                return@detectHorizontalDragGestures
                            }
                            val vx = velTracker.calculateVelocity().x
                            if (-offsetX.value >= triggerThresholdPx || (vx < -800f && -offsetX.value > 28f)) {
                                scope.launch {
                                    offsetX.animateTo(
                                        targetValue = -maxSwipePx,
                                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 480f),
                                        initialVelocity = vx.coerceAtMost(-400f),
                                    )
                                    latestOnRemove()
                                }
                            } else {
                                scope.launch {
                                    offsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
                                        initialVelocity = vx,
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            allowSwipe = false
                            scope.launch {
                                offsetX.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium))
                            }
                        },
                    )
                },
        ) {
            content()
        }
    }
}
