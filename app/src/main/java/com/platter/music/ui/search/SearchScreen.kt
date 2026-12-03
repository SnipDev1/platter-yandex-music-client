package com.platter.music.ui.search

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.data.api.GlobalSearchResults
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.ui.collection.CollectionCard
import com.platter.music.ui.components.FloatingHeartsOverlay
import com.platter.music.ui.components.LikeHeartButton
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.rememberLikedPulseAlpha
import com.platter.music.ui.theme.formatDurationMs
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    results: GlobalSearchResults?,
    isSearching: Boolean,
    likedTrackIds: Set<String>,
    likedAlbumIds: Set<String>,
    personalTopTrackIds: Set<String> = emptySet(),
    hapticsEnabled: Boolean,
    audioEnergyProvider: () -> Float = { 0f },
    onSearch: (query: String, type: String) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenCrate: (Crate) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onStartWaveByTrack: (Track) -> Unit,
    onToggleLikeTrack: (Track) -> Unit,
    onLongPressTrack: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("all") }

    LaunchedEffect(query, selectedType) {
        val trimmed = query.trim()
        if (trimmed.length >= 2) {
            delay(350L)
            onSearch(trimmed, selectedType)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Треки, альбомы, исполнители, плейлисты…", fontSize = 14.sp) },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = colorScheme.onSurfaceVariant)
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Очистить", tint = colorScheme.onSurfaceVariant)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colorScheme.surface,
                unfocusedContainerColor = colorScheme.surface,
                focusedBorderColor = colorScheme.primary,
                unfocusedBorderColor = colorScheme.outline,
                focusedTextColor = colorScheme.onSurface,
                unfocusedTextColor = colorScheme.onSurface,
            ),
        )

        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val filters = listOf(
                "all" to "Всё",
                "track" to "Треки",
                "album" to "Альбомы",
                "playlist" to "Плейлисты",
                "artist" to "Исполнители",
            )
            items(filters) { (key, label) ->
                val selected = selectedType == key
                FilterChip(
                    selected = selected,
                    onClick = { selectedType = key },
                    label = { Text(label, fontSize = 13.sp) },
                    border = BorderStroke(1.dp, if (selected) colorScheme.primary else colorScheme.outline),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colorScheme.primary.copy(alpha = 0.2f),
                        selectedLabelColor = colorScheme.onSurface,
                        containerColor = colorScheme.surface,
                        labelColor = colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when {
            query.trim().length < 2 -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Введите минимум 2 символа для поиска по Яндекс Музыке",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
            }
            isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colorScheme.primary)
                }
            }
            results != null -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (results.tracks.isNotEmpty()) {
                        item {
                            Text(
                                text = "ТРЕКИ",
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.primary,
                            )
                        }
                        items(results.tracks, key = { it.id }) { track ->
                            val isLiked = likedTrackIds.contains(track.id)
                            val pulseAlpha = rememberLikedPulseAlpha(enabled = isLiked)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = { onPlayTrack(track, results.tracks) },
                                        onLongClick = {
                                            if (hapticsEnabled) {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                            onLongPressTrack(track)
                                        },
                                    ),
                                shape = RoundedCornerShape(12.dp),
                                color = colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isLiked) 1.4.dp else 1.dp,
                                    color = if (isLiked) LikedPink.copy(alpha = pulseAlpha) else colorScheme.outline,
                                ),
                            ) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    if (isLiked) {
                                        FloatingHeartsOverlay(
                                            modifier = Modifier.matchParentSize(),
                                            heartCount = 4,
                                            intensity = 0.52f,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .background(if (isLiked) LikedPink.copy(alpha = 0.05f * pulseAlpha) else Color.Transparent)
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        VinylTrackCover(
                                            coverUrl = track.coverUrl(200),
                                            size = 50.dp,
                                            isPopular = track.isPopular,
                                            isPersonalTop = personalTopTrackIds.contains(track.id),
                                            playCount = track.playCount,
                                            audioEnergyProvider = audioEnergyProvider,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val firstArtist = track.artistRefs.firstOrNull()
                                            Text(
                                                text = "${track.artists} · ${formatDurationMs(track.durationMs)}",
                                                fontSize = 12.sp,
                                                color = if (firstArtist != null) colorScheme.primary else colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.clickable(enabled = firstArtist != null) {
                                                    firstArtist?.let { onOpenArtist(it.id, it.name) }
                                                },
                                            )
                                        }
                                        IconButton(onClick = { onStartWaveByTrack(track) }) {
                                            Icon(
                                                Icons.Rounded.Radio,
                                                contentDescription = "Волна по треку",
                                                tint = colorScheme.primary,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                        LikeHeartButton(
                                            isLiked = isLiked,
                                            onClick = { onToggleLikeTrack(track) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val crates = results.albums + results.playlists + results.artists
                    if (crates.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "АЛЬБОМЫ, ПЛЕЙЛИСТЫ И ИСПОЛНИТЕЛИ",
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(crates, key = { it.id }) { crate ->
                                    CollectionCard(
                                        crate = crate,
                                        isLiked = crate.type == CrateType.ALBUM && (crate.isLiked || likedAlbumIds.contains(crate.id)),
                                        isPopular = crate.isPopular,
                                        onClick = {
                                            if (crate.type == CrateType.ARTIST && crate.ownerUid != null) {
                                                onOpenArtist(crate.ownerUid, crate.title)
                                            } else {
                                                onOpenCrate(crate)
                                            }
                                        },
                                        modifier = Modifier.width(150.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (results.tracks.isEmpty() && crates.isEmpty()) {
                        item {
                            Text(
                                text = "Ничего не найдено",
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
