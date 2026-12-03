package com.platter.music.ui.player

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewCarousel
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
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.platter.music.ui.components.DownloadedTrayIconVector
import com.platter.music.ui.components.FloatingHeartsOverlay
import com.platter.music.ui.components.LikeHeartButton
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.likedPulseBorderAndTint
import com.platter.music.ui.components.rememberLikedPulseAlphaState
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassSurface
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    downloadProgress: Map<String, Float>,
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
    onDownloadTrack: (Track) -> Unit,
    onToggleLikeTrack: (Track) -> Unit,
    onToggleLikeAlbum: (Crate) -> Unit,
    onLongPressTrack: (Track) -> Unit,
    onStartWaveFromCrate: (Crate) -> Unit,
    onRemoveTrack: ((Int, Track) -> Unit)? = null,
    onRenamePlaylist: ((Crate, String) -> Unit)? = null,
    onDeletePlaylist: ((Crate) -> Unit)? = null,
    onWillDismiss: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val strings = LocalPlatterStrings.current
    var searchQuery by remember { mutableStateOf("") }
    var compactListMode by remember { mutableStateOf(false) }
    var showPlaylistMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember(crate.id, crate.title) { mutableStateOf(crate.title) }
    var confirmDeletePlaylist by remember { mutableStateOf(false) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var entered by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    val triggerDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            entered = false
            onWillDismiss()
            scope.launch {
                delay(175L)
                onDismiss()
            }
        }
    }
    BackHandler(onBack = triggerDismiss)
    LaunchedEffect(Unit) { entered = true }

    val sheetDragModifier = Modifier.pointerInput(fromTop) {
        detectVerticalDragGestures(
            onDragEnd = {
                val shouldClose = if (fromTop) dragOffsetY < -130f else dragOffsetY > 150f
                if (shouldClose) triggerDismiss() else dragOffsetY = 0f
            },
            onDragCancel = { dragOffsetY = 0f },
        ) { _, dragAmount ->
            val next = dragOffsetY + dragAmount
            dragOffsetY = if (fromTop) next.coerceAtMost(0f) else next.coerceAtLeast(0f)
        }
    }

    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val isAlbumLiked = crate.type == CrateType.ALBUM && (crate.isLiked || likedAlbumIds.contains(crate.id))
    val effectivePersonalTopIds = remember(crate.id, crate.type, tracks, personalTopTrackIds, playScores) {
        if (crate.type == CrateType.ALBUM) {
            PersonalTopCalculator.computeAlbumTop(tracks.map { it.id }, playScores)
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
        val sheetFraction = when {
            isLandscape -> 0.84f
            fromTop && maxHeight > 0.dp -> ((maxHeight - navBottom - 86.dp) / maxHeight).coerceIn(0.75f, 0.88f)
            fromTop -> 0.84f
            else -> 0.91f
        }
        val listBottomPadding = if (fromTop && !isLandscape) 8.dp else navBottom + bottomContentPadding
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

        AnimatedVisibility(
            visible = entered,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (fromTop) 0.44f else 0.56f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = triggerDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = entered,
            enter = slideInVertically(tween(240)) { if (fromTop) -it else it / 2 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(170)) { if (fromTop) -it else it / 2 } + fadeOut(tween(150)),
            modifier = Modifier.align(sheetAlignment),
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
            Surface(
                modifier = baseSizeModifier
                    .offset {
                        val y = dragOffsetY.roundToInt()
                        IntOffset(0, if (fromTop) y.coerceAtMost(0) else y.coerceAtLeast(0))
                    }
                    .liquidGlass(
                        cornerRadius = 24.dp,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary,
                        strong = true,
                        useContentBackdrop = true,
                        blurRadius = 16.dp,
                        refractionThickness = 22.dp,
                        dispersion = 9f,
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
                            Spacer(modifier = Modifier.height(8.dp))
                        }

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
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (crate.type == CrateType.ALBUM && crate.ownerUid != null) {
                                    LikeHeartButton(
                                        isLiked = isAlbumLiked,
                                        onClick = { onToggleLikeAlbum(crate) },
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                                if (crate.type == CrateType.ARTIST || crate.type == CrateType.USER_PLAYLIST || crate.type == CrateType.ALBUM) {
                                    IconButton(
                                        onClick = { onStartWaveFromCrate(crate) },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .liquidGlassSurface(shape = CircleShape, isDark = deckColors.isDark),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Radio,
                                            contentDescription = strings.waveFromPlaylistDesc,
                                            tint = colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }

                                if (tracks.isNotEmpty() && crate.type != CrateType.OFFLINE) {
                                    IconButton(
                                        onClick = { onDownloadCrate(tracks) },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .liquidGlassSurface(shape = CircleShape, isDark = deckColors.isDark),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Download,
                                            contentDescription = strings.downloadAllDesc,
                                            tint = colorScheme.onBackground,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { compactListMode = !compactListMode },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .liquidGlassSurface(shape = CircleShape, isDark = deckColors.isDark),
                                ) {
                                    Icon(
                                        imageVector = if (compactListMode) Icons.Rounded.ViewCarousel else Icons.AutoMirrored.Rounded.FormatListBulleted,
                                        contentDescription = strings.toggleViewDesc,
                                        tint = colorScheme.onBackground,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }

                                if (!fromTop && crate.type == CrateType.USER_PLAYLIST && (onRenamePlaylist != null || onDeletePlaylist != null)) {
                                    Box {
                                        IconButton(
                                            onClick = { showPlaylistMenu = true },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .liquidGlassSurface(shape = CircleShape, isDark = deckColors.isDark),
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

                                IconButton(
                                    onClick = triggerDismiss,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .liquidGlassSurface(shape = CircleShape, isDark = deckColors.isDark),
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
                            compactListMode -> {
                                val safeRemove: (Int) -> Unit = { idx ->
                                    val target = filteredTracks.getOrNull(idx)
                                    if (target != null) {
                                        val originalIdx = if (searchQuery.isBlank() && tracks.getOrNull(idx)?.id == target.id) {
                                            idx
                                        } else {
                                            tracks.indexOfFirst { it.id == target.id }
                                        }
                                        if (originalIdx >= 0) onRemoveTrack?.invoke(originalIdx, target)
                                    }
                                }
                                CompactTrackList(
                                    tracks = filteredTracks,
                                    activeTrackId = activeTrackId,
                                    likedTrackIds = likedTrackIds,
                                    offlineTrackIds = offlineTrackIds,
                                    personalTopTrackIds = effectivePersonalTopIds,
                                    playStatsPeriod = playStatsPeriod,
                                    listeningStats = listeningStats,
                                    hapticsEnabled = hapticsEnabled,
                                    audioEnergyProvider = audioEnergyProvider,
                                    beatPulseProvider = beatPulseProvider,
                                    bottomContentPadding = listBottomPadding,
                                    canRemove = onRemoveTrack != null,
                                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                    onOpenTrackStats = onOpenTrackStats,
                                    onSelect = { idx ->
                                        val target = filteredTracks.getOrNull(idx) ?: return@CompactTrackList
                                        val originalIdx = if (searchQuery.isBlank()) {
                                            idx
                                        } else {
                                            tracks.indexOfFirst { it.id == target.id }.takeIf { it >= 0 } ?: idx
                                        }
                                        onSelectTrack(originalIdx, tracks)
                                    },
                                    onToggleLike = onToggleLikeTrack,
                                    onLongPress = onLongPressTrack,
                                    onRemove = safeRemove,
                                )
                            }
                            else -> {
                                val safeRemove: (Int) -> Unit = { idx ->
                                    val target = filteredTracks.getOrNull(idx)
                                    if (target != null) {
                                        val originalIdx = if (searchQuery.isBlank() && tracks.getOrNull(idx)?.id == target.id) {
                                            idx
                                        } else {
                                            tracks.indexOfFirst { it.id == target.id }
                                        }
                                        if (originalIdx >= 0) onRemoveTrack?.invoke(originalIdx, target)
                                    }
                                }
                                TrackCardsList(
                                    tracks = filteredTracks,
                                    activeTrackId = activeTrackId,
                                    likedTrackIds = likedTrackIds,
                                    offlineTrackIds = offlineTrackIds,
                                    personalTopTrackIds = effectivePersonalTopIds,
                                    playStatsPeriod = playStatsPeriod,
                                    listeningStats = listeningStats,
                                    hapticsEnabled = hapticsEnabled,
                                    audioEnergyProvider = audioEnergyProvider,
                                    beatPulseProvider = beatPulseProvider,
                                    bottomContentPadding = listBottomPadding,
                                    canRemove = onRemoveTrack != null,
                                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                    onOpenTrackStats = onOpenTrackStats,
                                    onSelect = { idx ->
                                        val target = filteredTracks.getOrNull(idx) ?: return@TrackCardsList
                                        val originalIdx = if (searchQuery.isBlank()) {
                                            idx
                                        } else {
                                            tracks.indexOfFirst { it.id == target.id }.takeIf { it >= 0 } ?: idx
                                        }
                                        onSelectTrack(originalIdx, tracks)
                                    },
                                    onToggleLike = onToggleLikeTrack,
                                    onLongPress = onLongPressTrack,
                                    onRemove = safeRemove,
                                )
                            }
                        }
                    }

                    if (fromTop) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(sheetDragModifier)
                                .padding(top = 6.dp, bottom = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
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
    offlineTrackIds: Set<String>,
    personalTopTrackIds: Set<String>,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    hapticsEnabled: Boolean,
    audioEnergyProvider: () -> Float,
    beatPulseProvider: () -> Float,
    bottomContentPadding: Dp,
    canRemove: Boolean,
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    onSelect: (Int) -> Unit,
    onToggleLike: (Track) -> Unit,
    onLongPress: (Track) -> Unit,
    onRemove: (Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    var lastHapticIdx by remember { mutableIntStateOf(-1) }
    var lastHapticAtMs by remember { mutableLongStateOf(0L) }
    val itemKeys = remember(tracks) {
        val counts = HashMap<String, Int>(tracks.size)
        tracks.map { t ->
            val c = counts[t.id] ?: 0
            counts[t.id] = c + 1
            "${t.id}#$c"
        }
    }

    LaunchedEffect(listState.firstVisibleItemIndex) {
        val now = SystemClock.uptimeMillis()
        if (lastHapticIdx != -1 &&
            lastHapticIdx != listState.firstVisibleItemIndex &&
            hapticsEnabled &&
            now - lastHapticAtMs >= 55L
        ) {
            lastHapticAtMs = now
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        lastHapticIdx = listState.firstVisibleItemIndex
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 18.dp,
            top = 14.dp,
            end = 18.dp,
            bottom = 14.dp + bottomContentPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(tracks, key = { idx, _ -> itemKeys[idx] }) { idx, track ->
            val isCurrent = track.id == activeTrackId
            val isLiked = likedTrackIds.contains(track.id)
            val pulseAlphaState = rememberLikedPulseAlphaState(enabled = isLiked)

            val cardTintBorder = Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.56f)
            val borderStroke = when {
                isLiked -> null
                isCurrent -> BorderStroke(1.5.dp, colorScheme.primary)
                else -> BorderStroke(1.dp, cardTintBorder)
            }
            val cardColor = when {
                isCurrent -> colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.22f else 0.16f)
                else -> if (deckColors.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.45f)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(
                        fadeInSpec = tween(180),
                        fadeOutSpec = tween(150),
                        placementSpec = spring(
                            dampingRatio = 0.88f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                    .graphicsLayer {
                        val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }
                        val itemOffset = if (info != null) {
                            val viewportCenter = listState.layoutInfo.viewportEndOffset * 0.42f
                            val itemCenter = info.offset + info.size / 2f
                            ((itemCenter - viewportCenter) / viewportCenter.coerceAtLeast(1f)).coerceIn(-1f, 1f)
                        } else {
                            0f
                        }
                        rotationX = (-itemOffset * 14f).coerceIn(-16f, 16f)
                        val s = 1f - (abs(itemOffset) * 0.06f)
                        scaleX = s
                        scaleY = s
                        cameraDistance = 14f * density
                    },
            ) {
                SwipeToRemoveWrapper(
                    enabled = canRemove,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                    onRemove = { onRemove(idx) },
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .likedPulseBorderAndTint(
                                enabled = isLiked,
                                alphaState = pulseAlphaState,
                                cornerRadius = 16.dp,
                                borderWidth = if (isCurrent) 2.dp else 1.5.dp,
                                tintAlphaFactor = 0.06f,
                            )
                            .combinedClickable(
                                onClick = { onSelect(idx) },
                                onLongClick = {
                                    if (hapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    onLongPress(track)
                                },
                            ),
                        shape = RoundedCornerShape(16.dp),
                        color = cardColor,
                        border = borderStroke,
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (isLiked && isCurrent) {
                                FloatingHeartsOverlay(
                                    modifier = Modifier.matchParentSize(),
                                    heartCount = 4,
                                    intensity = 0.58f,
                                    beatProvider = beatPulseProvider,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colorScheme.onSurface.copy(alpha = 0.02f))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VinylTrackCover(
                                    coverUrl = track.coverUrl(300),
                                    size = 76.dp,
                                    isActive = isCurrent,
                                    isPopular = track.isPopular,
                                    isPersonalTop = personalTopTrackIds.contains(track.id),
                                    playCount = listeningStats.countFor(track.id, playStatsPeriod, track.playCount),
                                    playStatsPeriod = playStatsPeriod,
                                    showCornerRibbon = true,
                                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                    onLongPressPlayStats = { onOpenTrackStats(track) },
                                    audioEnergyProvider = audioEnergyProvider,
                                )

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(
                                            text = "#${idx + 1} · ${formatDurationMs(track.durationMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant,
                                        )
                                        if (offlineTrackIds.contains(track.id)) {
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

                                if (!track.id.startsWith("local_")) {
                                    LikeHeartButton(
                                        isLiked = isLiked,
                                        onClick = { onToggleLike(track) },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactTrackList(
    tracks: List<Track>,
    activeTrackId: String?,
    likedTrackIds: Set<String>,
    offlineTrackIds: Set<String>,
    personalTopTrackIds: Set<String>,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    hapticsEnabled: Boolean,
    audioEnergyProvider: () -> Float,
    beatPulseProvider: () -> Float,
    bottomContentPadding: Dp,
    canRemove: Boolean,
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    onSelect: (Int) -> Unit,
    onToggleLike: (Track) -> Unit,
    onLongPress: (Track) -> Unit,
    onRemove: (Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    val itemKeys = remember(tracks) {
        val counts = HashMap<String, Int>(tracks.size)
        tracks.map { t ->
            val c = counts[t.id] ?: 0
            counts[t.id] = c + 1
            "${t.id}#$c"
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 14.dp,
            top = 8.dp,
            end = 14.dp,
            bottom = 8.dp + bottomContentPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(tracks, key = { idx, _ -> itemKeys[idx] }) { idx, track ->
            val isCurrent = track.id == activeTrackId
            val isLiked = likedTrackIds.contains(track.id)
            val pulseAlphaState = rememberLikedPulseAlphaState(enabled = isLiked)
            val rowGlassBorder = Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.55f)
            val border = when {
                isLiked -> null
                isCurrent -> BorderStroke(1.dp, colorScheme.primary)
                else -> BorderStroke(1.dp, rowGlassBorder)
            }

            SwipeToRemoveWrapper(
                enabled = canRemove,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(
                        fadeInSpec = tween(180),
                        fadeOutSpec = tween(150),
                        placementSpec = spring(
                            dampingRatio = 0.88f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    ),
                onRemove = { onRemove(idx) },
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .likedPulseBorderAndTint(
                            enabled = isLiked,
                            alphaState = pulseAlphaState,
                            cornerRadius = 12.dp,
                            borderWidth = 1.4.dp,
                            tintAlphaFactor = 0.05f,
                        )
                        .combinedClickable(
                            onClick = { onSelect(idx) },
                            onLongClick = {
                                if (hapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                onLongPress(track)
                            },
                        ),
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCurrent) {
                        colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.20f else 0.14f)
                    } else if (deckColors.isDark) {
                        Color.White.copy(alpha = 0.07f)
                    } else {
                        Color.White.copy(alpha = 0.44f)
                    },
                    border = border,
                ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                        if (isLiked && isCurrent) {
                            FloatingHeartsOverlay(
                                modifier = Modifier.matchParentSize(),
                                heartCount = 4,
                                intensity = 0.52f,
                                beatProvider = beatPulseProvider,
                            )
                        }
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(28.dp),
                            )
                            VinylTrackCover(
                                coverUrl = track.coverUrl(200),
                                size = 46.dp,
                                isActive = isCurrent,
                                isPopular = track.isPopular,
                                isPersonalTop = personalTopTrackIds.contains(track.id),
                                playCount = listeningStats.countFor(track.id, playStatsPeriod, track.playCount),
                                playStatsPeriod = playStatsPeriod,
                                showCornerRibbon = true,
                                onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                onLongPressPlayStats = { onOpenTrackStats(track) },
                                audioEnergyProvider = audioEnergyProvider,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isCurrent) colorScheme.primary else colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${track.artists} · ${formatDurationMs(track.durationMs)}",
                                    fontSize = 12.sp,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (offlineTrackIds.contains(track.id)) {
                                    Icon(
                                        imageVector = DownloadedTrayIconVector,
                                        contentDescription = strings.downloadedBadgeDesc,
                                        tint = colorScheme.primary,
                                        modifier = Modifier
                                            .padding(end = 2.dp)
                                            .size(15.dp),
                                    )
                                }
                                if (!track.id.startsWith("local_")) {
                                    LikeHeartButton(
                                        isLiked = isLiked,
                                        onClick = { onToggleLike(track) },
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                                if (canRemove) {
                                    IconButton(onClick = { onRemove(idx) }, modifier = Modifier.size(34.dp)) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = strings.removeTrackDesc,
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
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
}

@Composable
private fun SwipeToRemoveWrapper(
    enabled: Boolean,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    onRemove: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier = modifier) { content() }
        return
    }
    val strings = LocalPlatterStrings.current
    val currentOnRemove by rememberUpdatedState(onRemove)
    var isRemoving by remember { mutableStateOf(false) }
    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { totalDistance -> totalDistance * 0.38f },
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart && !isRemoving) {
                isRemoving = true
                true
            } else {
                false
            }
        },
    )
    LaunchedEffect(isRemoving) {
        if (isRemoving) {
            delay(190L)
            currentOnRemove()
        }
    }
    AnimatedVisibility(
        visible = !isRemoving,
        modifier = modifier,
        exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(150)),
    ) {
        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = false,
            enableDismissFromEndToStart = true,
            backgroundContent = {
                if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(shape)
                            .background(Color(0xFFD32F2F))
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = strings.delete,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = strings.delete,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.fillMaxSize())
                }
            },
            content = { content() },
        )
    }
}
