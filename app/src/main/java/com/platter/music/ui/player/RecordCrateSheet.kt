package com.platter.music.ui.player

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
import com.platter.music.ui.components.DownloadedTrayIconVector
import com.platter.music.ui.components.FloatingHeartsOverlay
import com.platter.music.ui.components.LikeHeartButton
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.likedPulseBorderAndTint
import com.platter.music.ui.components.rememberLikedPulseAlphaState
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.liquidGlass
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
    onLongPressTrack: (Int, Track) -> Unit,
    onStartWaveFromCrate: (Crate) -> Unit,
    onRemoveTrack: ((Int, Track) -> Unit)? = null,
    onMoveTrack: ((Int, Int) -> Unit)? = null,
    onRenamePlaylist: ((Crate, String) -> Unit)? = null,
    onChangePlaylistCover: ((Crate) -> Unit)? = null,
    onDeletePlaylist: ((Crate) -> Unit)? = null,
    onWillDismiss: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val strings = LocalPlatterStrings.current
    var searchQuery by remember { mutableStateOf("") }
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
            personalTopTrackIds + PersonalTopCalculator.computeAlbumTop(tracks.map { it.id }, playScores)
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
                        tint = if (deckColors.isDark) Color(0xFF06080D) else Color(0xFF1A202C),
                        strong = false,
                        useContentBackdrop = true,
                        blurRadius = 14.dp,
                        refractionThickness = 18.dp,
                        dispersion = 4.4f,
                        glareFactor = 0.14f,
                        fresnelFactor = 0.05f,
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
                        .background(
                            if (deckColors.isDark) {
                                Color(0xFF06080D).copy(alpha = 0.30f)
                            } else {
                                Color(0xFF141824).copy(alpha = 0.08f)
                            },
                        )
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

                                val hasPlaylistActions = !fromTop &&
                                    crate.type == CrateType.USER_PLAYLIST &&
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
                            else -> {
                                val resolveOriginalIndex: (Int, Track) -> Int = { idx, track ->
                                    if (searchQuery.isBlank() && tracks.getOrNull(idx)?.id == track.id) {
                                        idx
                                    } else {
                                        tracks.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: idx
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
                                    scrollToActiveOnOpen = fromTop,
                                    audioEnergyProvider = audioEnergyProvider,
                                    beatPulseProvider = beatPulseProvider,
                                    bottomContentPadding = listBottomPadding,
                                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                    onOpenTrackStats = onOpenTrackStats,
                                    onSelect = { idx ->
                                        val target = filteredTracks.getOrNull(idx) ?: return@TrackCardsList
                                        onSelectTrack(resolveOriginalIndex(idx, target), tracks)
                                    },
                                    onToggleLike = onToggleLikeTrack,
                                    onLongPress = { idx, track ->
                                        onLongPressTrack(resolveOriginalIndex(idx, track), track)
                                    },
                                    onRemove = if (onRemoveTrack != null) {
                                        { idx, track ->
                                            onRemoveTrack(resolveOriginalIndex(idx, track), track)
                                        }
                                    } else {
                                        null
                                    },
                                    onMove = if (searchQuery.isBlank()) onMoveTrack else null,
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
    scrollToActiveOnOpen: Boolean = false,
    audioEnergyProvider: () -> Float,
    beatPulseProvider: () -> Float,
    bottomContentPadding: Dp,
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    onSelect: (Int) -> Unit,
    onToggleLike: (Track) -> Unit,
    onLongPress: (Int, Track) -> Unit,
    onRemove: ((Int, Track) -> Unit)? = null,
    onMove: ((Int, Int) -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val initialIndex = remember(scrollToActiveOnOpen, activeTrackId, tracks.size) {
        if (scrollToActiveOnOpen && activeTrackId != null) {
            val found = tracks.indexOfFirst { it.id == activeTrackId }
            if (found > 0) found - 1 else 0
        } else {
            0
        }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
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
    var draggedKey by remember { mutableStateOf<String?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    var dragCurrentIndex by remember { mutableIntStateOf(-1) }
    var dragGrabOffsetInItem by remember { mutableFloatStateOf(0f) }
    var dragPointerY by remember { mutableFloatStateOf(0f) }
    var draggedItemDesiredTop by remember { mutableFloatStateOf(0f) }
    var dragLastKnownOffset by remember { mutableIntStateOf(0) }
    var previewOrder by remember(tracks) { mutableStateOf(tracks.indices.toList()) }
    val latestTracks by rememberUpdatedState(tracks)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    LaunchedEffect(tracks) {
        if (draggedKey != null) {
            draggedKey = null
            dragStartIndex = -1
            dragCurrentIndex = -1
        }
    }

    fun trySwapDraggedItem(activeKey: String) {
        val layoutInfo = listState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo
        val curInfo = visible.firstOrNull { it.key == activeKey } ?: return
        dragLastKnownOffset = curInfo.offset
        // Wait for layout pass to reflect the latest swap before comparing offsets again.
        if (curInfo.index != dragCurrentIndex) return
        val slots = visible.map { VisibleDragSlot(index = it.index, offset = it.offset, size = it.size) }
        val targetIdx = resolveDragSwapTargetIndex(
            currentIndex = dragCurrentIndex,
            draggedMidY = draggedItemDesiredTop + curInfo.size * 0.5f,
            itemCount = previewOrder.size,
            visibleSlots = slots,
        ) ?: return
        previewOrder = previewOrder.toMutableList().apply {
            val item = removeAt(dragCurrentIndex)
            add(targetIdx, item)
        }
        if (dragCurrentIndex == listState.firstVisibleItemIndex || targetIdx == listState.firstVisibleItemIndex) {
            listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }
        dragCurrentIndex = targetIdx
        if (latestHapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun finishDrag(commit: Boolean) {
        val from = dragStartIndex
        val to = dragCurrentIndex
        val currentTracks = latestTracks
        draggedKey = null
        dragStartIndex = -1
        dragCurrentIndex = -1
        if (commit && from in currentTracks.indices && to in currentTracks.indices && from != to) {
            latestOnMove?.invoke(from, to)
        } else {
            previewOrder = currentTracks.indices.toList()
        }
    }

    LaunchedEffect(draggedKey) {
        val activeKey = draggedKey ?: return@LaunchedEffect
        val maxStepPx = with(density) { 10.dp.toPx() }
        val maxEdgeZonePx = with(density) { 72.dp.toPx() }
        while (draggedKey == activeKey) {
            withFrameNanos { }
            val layoutInfo = listState.layoutInfo
            val viewportH = layoutInfo.viewportSize.height.toFloat()
            val edgeZonePx = minOf(maxEdgeZonePx, viewportH * 0.25f)
            if (viewportH > 0f && edgeZonePx > 0f) {
                val scrollSpeed = when {
                    dragPointerY < edgeZonePx ->
                        -((1f - (dragPointerY / edgeZonePx).coerceIn(0f, 1f)) * maxStepPx)
                    dragPointerY > viewportH - edgeZonePx ->
                        ((1f - ((viewportH - dragPointerY) / edgeZonePx).coerceIn(0f, 1f)) * maxStepPx)
                    else -> 0f
                }
                if (scrollSpeed != 0f) {
                    val consumed = listState.scrollBy(scrollSpeed)
                    if (consumed != 0f) {
                        val updatedLayout = listState.layoutInfo
                        draggedItemDesiredTop =
                            (dragPointerY - updatedLayout.beforeContentPadding) - dragGrabOffsetInItem
                        trySwapDraggedItem(activeKey)
                    }
                }
            }
        }
    }

    LaunchedEffect(listState.firstVisibleItemIndex) {
        if (draggedKey != null) return@LaunchedEffect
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (latestOnMove == null || draggedKey != null) return@awaitEachGesture
                    val handleLeftX = size.width - with(density) { 66.dp.toPx() }
                    val handleRightX = size.width - with(density) { 18.dp.toPx() }
                    if (down.position.x < handleLeftX || down.position.x > handleRightX) return@awaitEachGesture

                    val layoutInfo = listState.layoutInfo
                    val contentY = down.position.y - layoutInfo.beforeContentPadding
                    val hitItem = layoutInfo.visibleItemsInfo.firstOrNull { info ->
                        contentY >= info.offset && contentY <= info.offset + info.size
                    } ?: return@awaitEachGesture
                    if (hitItem.index !in previewOrder.indices) return@awaitEachGesture

                    val hitKey = hitItem.key.toString()
                    down.consume()
                    draggedKey = hitKey
                    dragStartIndex = hitItem.index
                    dragCurrentIndex = hitItem.index
                    dragGrabOffsetInItem = contentY - hitItem.offset
                    dragPointerY = down.position.y
                    draggedItemDesiredTop = hitItem.offset.toFloat()
                    dragLastKnownOffset = hitItem.offset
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
                            draggedItemDesiredTop =
                                (change.position.y - listState.layoutInfo.beforeContentPadding) - dragGrabOffsetInItem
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
                start = 18.dp,
                top = 14.dp,
                end = 18.dp,
                bottom = 14.dp + bottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(previewOrder, key = { _, origIdx -> itemKeys[origIdx] }) { idx, origIdx ->
                val track = tracks[origIdx]
                val itemKey = itemKeys[origIdx]
                val isDragging = draggedKey == itemKey
                val isCurrent = track.id == activeTrackId
                val isLiked = likedTrackIds.contains(track.id)
                val pulseAlphaState = rememberLikedPulseAlphaState(enabled = isLiked)

                val cardTintBorder = Color.White.copy(alpha = if (deckColors.isDark) 0.12f else 0.34f)
                val borderStroke = when {
                    isDragging -> BorderStroke(1.8.dp, colorScheme.primary)
                    isLiked -> null
                    isCurrent -> BorderStroke(1.5.dp, colorScheme.primary)
                    else -> BorderStroke(1.dp, cardTintBorder)
                }
                val cardColor = when {
                    isCurrent -> colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.22f else 0.16f)
                    else -> if (deckColors.isDark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.24f)
                }

                val rowContainerModifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 10f else 0f)
                    .then(
                        if (isDragging) {
                            Modifier.graphicsLayer {
                                val curInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemKey }
                                val baseOffset = curInfo?.offset ?: dragLastKnownOffset
                                translationY = draggedItemDesiredTop - baseOffset
                                scaleX = 1.02f
                                scaleY = 1.02f
                            }
                        } else {
                            Modifier.animateItem(
                                fadeInSpec = tween(180),
                                fadeOutSpec = tween(150),
                                placementSpec = spring(
                                    dampingRatio = 0.88f,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        },
                    )

                Box(modifier = rowContainerModifier) {
                    SwipeToDeleteTrackWrapper(
                        itemKey = itemKey,
                        enabled = onRemove != null,
                        swipeBlocked = draggedKey != null,
                        excludedEndWidth = if (onMove != null) 52.dp else 0.dp,
                        hapticsEnabled = hapticsEnabled,
                        deleteContentDesc = strings.removeTrackDesc,
                        onRemove = { onRemove?.invoke(idx, track) },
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
                                .clickable {
                                    if (draggedKey == null) onSelect(idx)
                                },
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
                                        animateEffects = false,
                                        modifier = Modifier.clickable {
                                            if (draggedKey == null) {
                                                if (hapticsEnabled) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                onLongPress(idx, track)
                                            }
                                        },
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
                                        Spacer(modifier = Modifier.width(4.dp))
                                        LikeHeartButton(
                                            isLiked = isLiked,
                                            onClick = { onToggleLike(track) },
                                            modifier = Modifier.size(34.dp),
                                        )
                                    }

                                    if (onMove != null) {
                                        Box(
                                            modifier = Modifier.size(width = 36.dp, height = 44.dp),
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
            }
        }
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
    if (currentIndex !in 0 until itemCount) return null
    visibleSlots.firstOrNull { it.index == currentIndex } ?: return null
    if (currentIndex > 0) {
        val prev = visibleSlots.firstOrNull { it.index == currentIndex - 1 }
        if (prev != null && draggedMidY < prev.offset + prev.size * 0.5f) {
            return currentIndex - 1
        }
    }
    if (currentIndex < itemCount - 1) {
        val next = visibleSlots.firstOrNull { it.index == currentIndex + 1 }
        if (next != null && draggedMidY > next.offset + next.size * 0.5f) {
            return currentIndex + 1
        }
    }
    return null
}

@Composable
private fun SwipeToDeleteTrackWrapper(
    itemKey: String,
    enabled: Boolean,
    swipeBlocked: Boolean = false,
    excludedEndWidth: Dp = 0.dp,
    hapticsEnabled: Boolean,
    deleteContentDesc: String,
    onRemove: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val triggerThresholdPx = with(density) { 104.dp.toPx() }
    val maxSwipePx = with(density) { 260.dp.toPx() }
    val excludedEndPx = with(density) { excludedEndWidth.toPx() }
    val offsetX = remember(itemKey) { Animatable(0f) }
    var didHaptic by remember(itemKey) { mutableStateOf(false) }
    var allowSwipe by remember(itemKey) { mutableStateOf(false) }
    val latestOnRemove by rememberUpdatedState(onRemove)
    val latestSwipeBlocked by rememberUpdatedState(swipeBlocked)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)),
    ) {
        if (offsetX.value < -6f) {
            val revealAlpha = ((-offsetX.value - 6f) / 68f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color(0xFFE53935).copy(alpha = revealAlpha * 0.86f)),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = deleteContentDesc,
                    tint = Color.White.copy(alpha = revealAlpha),
                    modifier = Modifier
                        .padding(end = 22.dp)
                        .size(22.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(itemKey, excludedEndPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            allowSwipe = !latestSwipeBlocked && (excludedEndPx <= 0f || startOffset.x < size.width - excludedEndPx)
                            didHaptic = false
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (!allowSwipe || latestSwipeBlocked) return@detectHorizontalDragGestures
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
                            if (-offsetX.value >= triggerThresholdPx) {
                                scope.launch {
                                    offsetX.animateTo(-maxSwipePx, tween(140))
                                    latestOnRemove()
                                }
                            } else {
                                scope.launch {
                                    offsetX.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium))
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
