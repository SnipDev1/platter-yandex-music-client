package com.platter.music.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.ui.player.LyricsOverlay
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.liquidGlassSurface

fun buildTrackShareText(track: Track): String {
    val trackUrl = if (!track.albumId.isNullOrBlank()) {
        "https://music.yandex.ru/album/${track.albumId}/track/${track.id}"
    } else {
        "https://music.yandex.ru/track/${track.id}"
    }
    val artistPrefix = track.artists.takeIf { it.isNotBlank() }?.let { "$it — " }.orEmpty()
    return if (track.id.startsWith("local_")) {
        "$artistPrefix${track.title}"
    } else {
        "$artistPrefix${track.title}\n$trackUrl"
    }
}

private fun shareTrack(context: Context, track: Track, chooserTitle: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, buildTrackShareText(track))
    }
    context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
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
    playbackLocked: Boolean = false,
    onOpenDetails: () -> Unit,
    onToggleDislike: () -> Unit,
    onFetchLyrics: suspend (String) -> LyricsResult,
    removeActionLabel: String? = null,
    onRemoveAction: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val context = LocalContext.current

    var showArtistPicker by remember { mutableStateOf(false) }
    var showLyricsModal by remember { mutableStateOf(false) }
    var isLyricsLoading by remember { mutableStateOf(false) }
    var fetchedLyrics by remember { mutableStateOf<LyricsResult>(LyricsResult.Unavailable) }

    LaunchedEffect(showLyricsModal, track.id) {
        if (showLyricsModal && !track.id.startsWith("local_")) {
            isLyricsLoading = true
            fetchedLyrics = runCatching { onFetchLyrics(track.id) }.getOrDefault(LyricsResult.Unavailable)
            isLyricsLoading = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (deckColors.isDark) {
            Color(0xFF141822).copy(alpha = 0.90f)
        } else {
            Color.White.copy(alpha = 0.92f)
        },
        contentColor = colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Track Header -> opens Album
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = !track.albumId.isNullOrBlank()) {
                        onDismiss()
                        onOpenAlbum()
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(10.dp))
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
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        fontSize = 16.sp,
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
                        fontSize = 12.5.sp,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!track.albumId.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = strings.openAlbum,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // 2. Artist Row with circular artist avatar -> opens Artist page
            val refs = track.artistRefs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = refs.isNotEmpty()) {
                        if (refs.size == 1) {
                            onDismiss()
                            onOpenArtist(refs[0].id, refs[0].name)
                        } else if (refs.size > 1) {
                            showArtistPicker = true
                        }
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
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
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = track.artists.ifBlank { strings.unknownArtist },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            // 3. Full-width Vibe Banner
            val bannerBrush = remember(colorScheme.primary, deckColors.isDark) {
                if (deckColors.isDark) {
                    Brush.horizontalGradient(
                        listOf(
                            colorScheme.primary.copy(alpha = 0.28f),
                            colorScheme.surfaceVariant,
                            colorScheme.primary.copy(alpha = 0.20f),
                        ),
                    )
                } else {
                    Brush.horizontalGradient(
                        listOf(
                            colorScheme.primary.copy(alpha = 0.20f),
                            colorScheme.surfaceVariant,
                            colorScheme.primary.copy(alpha = 0.14f),
                        ),
                    )
                }
            }
            Surface(
                onClick = {
                    onDismiss()
                    onStartWave()
                },
                enabled = !playbackLocked,
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary,
                    ),
                shape = RoundedCornerShape(16.dp),
                color = Color.Transparent,
                shadowElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bannerBrush)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = strings.myVibeByTrack,
                        fontSize = 11.5.sp,
                        color = colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = track.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // 4. Three symmetric circular quick buttons: Like, Download, Share
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Top,
            ) {
                QuickCircleAction(
                    icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = if (isLiked) strings.likedAction else strings.likeAction,
                    tint = if (isLiked) LikedPink else colorScheme.onSurface,
                    enabled = !track.id.startsWith("local_"),
                    onClick = onToggleLike,
                    modifier = Modifier.weight(1f),
                )
                QuickCircleAction(
                    icon = if (isOffline) DownloadedTrayIconVector else Icons.Rounded.Download,
                    label = if (isOffline) strings.downloadedAction else strings.downloadAction,
                    tint = if (isOffline) colorScheme.primary else colorScheme.onSurface,
                    enabled = !track.id.startsWith("local_"),
                    onClick = onDownload,
                    modifier = Modifier.weight(1f),
                )
                QuickCircleAction(
                    icon = Icons.Rounded.Share,
                    label = strings.shareAction,
                    tint = colorScheme.onSurface,
                    enabled = true,
                    onClick = { shareTrack(context, track, strings.shareTrackChooserTitle) },
                    modifier = Modifier.weight(1f),
                )
            }

            if (isShuffleEnabled != null && repeatMode != null && onToggleShuffle != null && onCycleRepeat != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PlaybackModePill(
                        icon = Icons.Rounded.Shuffle,
                        label = strings.shuffleModeLabel(isShuffleEnabled),
                        active = isShuffleEnabled,
                        onClick = onToggleShuffle,
                        modifier = Modifier.weight(1f),
                    )
                    PlaybackModePill(
                        icon = if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        label = strings.repeatModeLabel(repeatMode),
                        active = repeatMode != RepeatMode.OFF,
                        onClick = onCycleRepeat,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.5f))

            // 5. Detailed action list (Trailer & Listen on device intentionally excluded)
            Column(modifier = Modifier.fillMaxWidth()) {
                MenuSheetRow(
                    icon = Icons.Rounded.Album,
                    title = strings.openPlayer,
                    accent = isCurrentTrack,
                    onClick = {
                        onDismiss()
                        onOpenPlayer()
                    },
                )
                MenuSheetRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    title = strings.addToPlaylistAction,
                    onClick = {
                        onDismiss()
                        onAddToPlaylist()
                    },
                )
                MenuSheetRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    title = strings.playNextAction,
                    enabled = canEnqueueInRoom,
                    onClick = {
                        onDismiss()
                        onPlayNext()
                    },
                )
                MenuSheetRow(
                    icon = Icons.Rounded.AddToQueue,
                    title = strings.addToQueueAction,
                    enabled = canEnqueueInRoom,
                    onClick = {
                        onDismiss()
                        onAddToQueue()
                    },
                )
                MenuSheetRow(
                    icon = Icons.Rounded.Lyrics,
                    title = strings.showLyricsAction,
                    enabled = !track.id.startsWith("local_"),
                    onClick = { showLyricsModal = true },
                )
                MenuSheetRow(
                    icon = Icons.Rounded.Info,
                    title = strings.trackDetailsAction,
                    onClick = {
                        onDismiss()
                        onOpenDetails()
                    },
                )
                if (removeActionLabel != null && onRemoveAction != null) {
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
                MenuSheetRow(
                    icon = null,
                    customLeading = {
                        CrossedHeartIcon(
                            isDisliked = isDisliked,
                            tint = if (isDisliked) colorScheme.error else colorScheme.onSurface,
                            modifier = Modifier.size(21.dp),
                        )
                    },
                    title = if (isDisliked) strings.dislikedAction else strings.dislikeAction,
                    titleColor = if (isDisliked) colorScheme.error else colorScheme.onSurface,
                    enabled = !track.id.startsWith("local_"),
                    onClick = {
                        onToggleDislike()
                        onDismiss()
                    },
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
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

    if (showLyricsModal) {
        TrackLyricsModal(
            track = track,
            lyricsResult = fetchedLyrics,
            isLoading = isLyricsLoading,
            onDismiss = { showLyricsModal = false },
        )
    }
}

@Composable
private fun PlaybackModePill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (active) colorScheme.primary.copy(alpha = 0.16f) else colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (active) colorScheme.primary else colorScheme.outline),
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
private fun QuickCircleAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            shadowElevation = 0.dp,
            modifier = Modifier
                .size(54.dp)
                .liquidGlassSurface(
                    shape = CircleShape,
                    isDark = deckColors.isDark,
                ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (enabled) tint else tint.copy(alpha = 0.4f),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (enabled) colorScheme.onSurface else colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MenuSheetRow(
    icon: ImageVector?,
    title: String,
    customLeading: (@Composable () -> Unit)? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    accent: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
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
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Medium,
            color = when {
                !enabled -> colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                accent -> colorScheme.primary
                else -> titleColor
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackLyricsModal(
    track: Track,
    lyricsResult: LyricsResult,
    isLoading: Boolean,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (deckColors.isDark) {
            Color(0xFF141822).copy(alpha = 0.90f)
        } else {
            Color.White.copy(alpha = 0.92f)
        },
        contentColor = colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artists, fontSize = 12.5.sp, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = colorScheme.onSurfaceVariant)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                LyricsOverlay(
                    lyricsResult = lyricsResult,
                    isLoading = isLoading,
                    positionMs = -1L,
                    onSeekToMs = {},
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surface,
        title = { Text(strings.artistsLabel, color = colorScheme.onSurface) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                artists.forEach { ref ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectArtist(ref) },
                        shape = RoundedCornerShape(10.dp),
                        color = colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, colorScheme.outline),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Person,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = ref.name,
                                color = colorScheme.onSurface,
                                fontSize = 15.sp,
                            )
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

@Composable
fun AddToPlaylistDialog(
    track: Track,
    playlists: List<Crate>,
    onPickPlaylist: (Crate) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surface,
        title = {
            Text(
                text = "${strings.addTrackToPlaylistTitle}: «${track.title}»",
                color = colorScheme.onSurface,
                fontSize = 17.sp,
            )
        },
        text = {
            if (playlists.isEmpty()) {
                Text(
                    text = strings.createPlaylistFirstHint,
                    color = colorScheme.onSurfaceVariant,
                )
            } else {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    playlists.forEach { playlist ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPickPlaylist(playlist) },
                            shape = RoundedCornerShape(10.dp),
                            color = colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, colorScheme.outline),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = playlist.title,
                                    color = colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.close, color = colorScheme.primary)
            }
        },
    )
}
