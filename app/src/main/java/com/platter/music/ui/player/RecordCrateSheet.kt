package com.platter.music.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PersonalTopCalculator
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.ui.components.FloatingHeartsOverlay
import com.platter.music.ui.components.LikeHeartButton
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.rememberLikedPulseAlpha
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.formatTrackCount
import kotlin.math.abs

/**
 * Playlist / queue bottom sheet with card flip view (default) and compact list mode.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    onCyclePlayStatsPeriod: () -> Unit = {},
    onOpenTrackStats: (Track) -> Unit = {},
    onSelectTrack: (Int, List<Track>) -> Unit,
    onDownloadCrate: (List<Track>) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onToggleLikeTrack: (Track) -> Unit,
    onToggleLikeAlbum: (Crate) -> Unit,
    onLongPressTrack: (Track) -> Unit,
    onStartWaveFromCrate: (Crate) -> Unit,
    onRemoveFromUserPlaylist: ((Int) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    var searchQuery by remember { mutableStateOf("") }
    var compactListMode by remember { mutableStateOf(false) }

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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colorScheme.background,
        contentColor = colorScheme.onBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = crateTypeLabel(crate.type),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.primary,
                    )
                    Text(
                        text = crate.title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatTrackCount(filteredTracks.size),
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariant,
                    )
                }

                if (crate.type == CrateType.ALBUM && crate.ownerUid != null) {
                    LikeHeartButton(
                        isLiked = isAlbumLiked,
                        onClick = { onToggleLikeAlbum(crate) },
                        modifier = Modifier.size(40.dp),
                    )
                }

                if (crate.type == CrateType.ARTIST || crate.type == CrateType.USER_PLAYLIST || crate.type == CrateType.ALBUM) {
                    IconButton(onClick = { onStartWaveFromCrate(crate) }) {
                        Icon(
                            Icons.Rounded.Radio,
                            contentDescription = "Волна по плейлисту",
                            tint = colorScheme.primary,
                        )
                    }
                }

                if (tracks.isNotEmpty() && crate.type != CrateType.OFFLINE) {
                    IconButton(onClick = { onDownloadCrate(tracks) }) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = "Скачать все треки",
                            tint = colorScheme.onBackground,
                        )
                    }
                }

                IconButton(onClick = { compactListMode = !compactListMode }) {
                    Icon(
                        imageVector = if (compactListMode) Icons.Rounded.ViewCarousel else Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = "Переключить отображение",
                        tint = colorScheme.onBackground,
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Поиск треков…", fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = colorScheme.onSurfaceVariant)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Очистить", tint = colorScheme.onSurfaceVariant)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colorScheme.surface,
                    unfocusedContainerColor = colorScheme.surface,
                    focusedBorderColor = colorScheme.primary,
                    unfocusedBorderColor = colorScheme.outline,
                    focusedTextColor = colorScheme.onSurface,
                    unfocusedTextColor = colorScheme.onSurface,
                ),
            )

            when {
                isLoading && filteredTracks.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colorScheme.primary)
                    }
                }
                filteredTracks.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Здесь пока нет треков", color = colorScheme.onSurfaceVariant)
                    }
                }
                compactListMode -> {
                    CompactTrackList(
                        tracks = filteredTracks,
                        activeTrackId = activeTrackId,
                        likedTrackIds = likedTrackIds,
                        personalTopTrackIds = effectivePersonalTopIds,
                        playStatsPeriod = playStatsPeriod,
                        listeningStats = listeningStats,
                        hapticsEnabled = hapticsEnabled,
                        audioEnergyProvider = audioEnergyProvider,
                        beatPulseProvider = beatPulseProvider,
                        canRemove = onRemoveFromUserPlaylist != null && searchQuery.isBlank(),
                        onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                        onOpenTrackStats = onOpenTrackStats,
                        onSelect = { idx ->
                            val originalIdx = tracks.indexOfFirst { it.id == filteredTracks[idx].id }
                                .takeIf { it >= 0 } ?: idx
                            onSelectTrack(originalIdx, tracks)
                        },
                        onToggleLike = onToggleLikeTrack,
                        onLongPress = onLongPressTrack,
                        onRemove = { idx -> onRemoveFromUserPlaylist?.invoke(idx) },
                    )
                }
                else -> {
                    TrackCardsList(
                        tracks = filteredTracks,
                        activeTrackId = activeTrackId,
                        likedTrackIds = likedTrackIds,
                        personalTopTrackIds = effectivePersonalTopIds,
                        playStatsPeriod = playStatsPeriod,
                        listeningStats = listeningStats,
                        hapticsEnabled = hapticsEnabled,
                        audioEnergyProvider = audioEnergyProvider,
                        beatPulseProvider = beatPulseProvider,
                        onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                        onOpenTrackStats = onOpenTrackStats,
                        onSelect = { idx ->
                            val originalIdx = tracks.indexOfFirst { it.id == filteredTracks[idx].id }
                                .takeIf { it >= 0 } ?: idx
                            onSelectTrack(originalIdx, tracks)
                        },
                        onToggleLike = onToggleLikeTrack,
                        onLongPress = onLongPressTrack,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackCardsList(
    tracks: List<Track>,
    activeTrackId: String?,
    likedTrackIds: Set<String>,
    personalTopTrackIds: Set<String>,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    hapticsEnabled: Boolean,
    audioEnergyProvider: () -> Float,
    beatPulseProvider: () -> Float,
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    onSelect: (Int) -> Unit,
    onToggleLike: (Track) -> Unit,
    onLongPress: (Track) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    var lastHapticIdx by remember { mutableIntStateOf(-1) }

    LaunchedEffect(listState.firstVisibleItemIndex) {
        if (lastHapticIdx != -1 && lastHapticIdx != listState.firstVisibleItemIndex && hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        lastHapticIdx = listState.firstVisibleItemIndex
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy((-8).dp),
    ) {
        itemsIndexed(tracks, key = { idx, t -> "${t.id}_$idx" }) { idx, track ->
            val isCurrent = track.id == activeTrackId
            val isLiked = likedTrackIds.contains(track.id)
            val pulseAlpha = rememberLikedPulseAlpha(enabled = isLiked)

            val borderStroke = when {
                isLiked -> BorderStroke(if (isCurrent) 2.dp else 1.5.dp, LikedPink.copy(alpha = pulseAlpha))
                isCurrent -> BorderStroke(1.5.dp, colorScheme.primary)
                else -> BorderStroke(1.dp, colorScheme.outline)
            }
            val cardColor = when {
                isCurrent -> colorScheme.surfaceVariant
                else -> colorScheme.surface
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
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
                    }
                    .combinedClickable(
                        onClick = { onSelect(idx) },
                        onLongClick = {
                            if (hapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            onLongPress(track)
                        },
                    ),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = cardColor,
                    border = borderStroke,
                    shadowElevation = if (isCurrent) 10.dp else 4.dp,
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (isLiked) {
                            FloatingHeartsOverlay(
                                modifier = Modifier.matchParentSize(),
                                heartCount = 4,
                                intensity = 0.58f,
                                beatProvider = if (isCurrent) beatPulseProvider else { { 0f } },
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            if (isLiked) LikedPink.copy(alpha = 0.06f * pulseAlpha) else Color.Transparent,
                                            colorScheme.onSurface.copy(alpha = 0.02f),
                                        ),
                                    ),
                                )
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
                                Text(
                                    text = "#${idx + 1} · ${formatDurationMs(track.durationMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant,
                                )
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactTrackList(
    tracks: List<Track>,
    activeTrackId: String?,
    likedTrackIds: Set<String>,
    personalTopTrackIds: Set<String>,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    hapticsEnabled: Boolean,
    audioEnergyProvider: () -> Float,
    beatPulseProvider: () -> Float,
    canRemove: Boolean,
    onCyclePlayStatsPeriod: () -> Unit,
    onOpenTrackStats: (Track) -> Unit,
    onSelect: (Int) -> Unit,
    onToggleLike: (Track) -> Unit,
    onLongPress: (Track) -> Unit,
    onRemove: (Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(tracks, key = { idx, t -> "${t.id}_$idx" }) { idx, track ->
            val isCurrent = track.id == activeTrackId
            val isLiked = likedTrackIds.contains(track.id)
            val pulseAlpha = rememberLikedPulseAlpha(enabled = isLiked)
            val border = when {
                isLiked -> BorderStroke(1.4.dp, LikedPink.copy(alpha = pulseAlpha))
                isCurrent -> BorderStroke(1.dp, colorScheme.primary)
                else -> BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.6f))
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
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
                color = if (isCurrent) colorScheme.surfaceVariant else colorScheme.surface,
                border = border,
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (isLiked) {
                        FloatingHeartsOverlay(
                            modifier = Modifier.matchParentSize(),
                            heartCount = 4,
                            intensity = 0.52f,
                            beatProvider = if (isCurrent) beatPulseProvider else { { 0f } },
                        )
                    }
                    Row(
                        modifier = Modifier
                            .background(if (isLiked) LikedPink.copy(alpha = 0.05f * pulseAlpha) else Color.Transparent)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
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
                        if (!track.id.startsWith("local_")) {
                            LikeHeartButton(
                                isLiked = isLiked,
                                onClick = { onToggleLike(track) },
                            )
                        }
                        if (canRemove) {
                            IconButton(onClick = { onRemove(idx) }, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Убрать из плейлиста",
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

fun crateTypeLabel(type: CrateType): String = when (type) {
    CrateType.MY_WAVE -> "МОЯ ВОЛНА"
    CrateType.CUSTOM_WAVE -> "ВОЛНА"
    CrateType.LIKES -> "МНЕ НРАВИТСЯ"
    CrateType.HISTORY -> "ИСТОРИЯ"
    CrateType.LOCAL_DEVICE -> "НА УСТРОЙСТВЕ"
    CrateType.SMART_PLAYLIST -> "ПОДБОРКА ЯНДЕКСА"
    CrateType.USER_PLAYLIST -> "ПЛЕЙЛИСТ"
    CrateType.ALBUM -> "АЛЬБОМ"
    CrateType.ARTIST -> "ИСПОЛНИТЕЛЬ"
    CrateType.OFFLINE -> "СКАЧАННЫЕ"
    CrateType.SEARCH -> "ПОИСК"
}
