package com.platter.music.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveTuning
import com.platter.music.playback.PlayerState
import com.platter.music.ui.components.CrossedHeartIcon
import com.platter.music.ui.theme.formatDurationMs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    playerState: PlayerState,
    hapticsEnabled: Boolean,
    userPlaylists: List<Crate>,
    offlineTrackIds: Set<String>,
    downloadProgress: Map<String, Float>,
    lastAnimatedSwapEpoch: Int,
    onSwapEpochAnimated: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onBeginScrub: () -> Unit,
    onScrubPosition: (Long) -> Unit,
    onEndScrub: (Long) -> Unit,
    onScrubVelocity: (Float) -> Unit,
    onCommitLiveSwipeNext: () -> Unit,
    onCommitLiveSwipePrev: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleDislike: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onStartWave: (List<String>, String, WaveTuning) -> Unit,
    onAddToPlaylist: (Crate, Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onDownloadCrate: (List<Track>) -> Unit,
    onStartWaveFromCrate: (Crate) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    var showLyrics by remember { mutableStateOf(false) }
    var showWaveTuner by remember { mutableStateOf(false) }
    var showCrateDrawer by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showAddToPlaylistDialog by remember { mutableStateOf(false) }
    var showArtistPickerFor by remember { mutableStateOf<List<ArtistRef>?>(null) }

    var sliderDragProgress by remember { mutableFloatStateOf(-1f) }
    val displayProgress = if (sliderDragProgress >= 0f) sliderDragProgress else playerState.progress
    val displayPositionMs = if (sliderDragProgress >= 0f && playerState.durationMs > 0L) {
        (playerState.durationMs * sliderDragProgress).toLong()
    } else {
        playerState.displayedPositionMs
    }

    val blurDp by animateDpAsState(targetValue = if (showLyrics) 10.dp else 0.dp, label = "deckBlur")
    val track = playerState.currentTrack
    val activeCrate = playerState.activeCrate

    val sourceHeader = when {
        activeCrate?.type == CrateType.MY_WAVE || activeCrate?.type == CrateType.CUSTOM_WAVE -> activeCrate.title
        !track?.albumTitle.isNullOrBlank() -> track!!.albumTitle!!
        activeCrate != null -> activeCrate.title
        else -> "Плеер"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Centered larger source / album / wave title above the turntable
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 6.dp)
                .clickable(enabled = activeCrate != null) { showCrateDrawer = true },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (playerState.isPlaying) colorScheme.primary else colorScheme.onSurfaceVariant),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = sourceHeader,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Center Stage: TurntableDeck + Optional Translucent Lyrics Overlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            TurntableDeck(
                coverUrl = track?.coverUrl(600),
                previousCoverUrl = playerState.previousCoverUrl,
                nextCoverUrl = playerState.nextCoverUrl,
                prevQueueCoverUrl = playerState.prevQueueCoverUrl,
                recordSwapDirection = playerState.recordSwapDirection,
                streamBadge = playerState.streamBadge,
                accentColor = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary,
                isPlaying = playerState.isPlaying,
                isTonearmOnRecord = playerState.isTonearmOnRecord,
                progress = displayProgress,
                durationMs = playerState.durationMs,
                positionMs = displayPositionMs,
                recordSwapEpoch = playerState.recordSwapEpoch,
                lastAnimatedSwapEpoch = lastAnimatedSwapEpoch,
                onSwapEpochAnimated = onSwapEpochAnimated,
                hapticsEnabled = hapticsEnabled,
                onToggleTonearm = onTogglePlayPause,
                onBeginScrub = onBeginScrub,
                onScrubPosition = onScrubPosition,
                onEndScrub = onEndScrub,
                onScrubVelocity = onScrubVelocity,
                onCommitLiveSwipeNext = onCommitLiveSwipeNext,
                onCommitLiveSwipePrev = onCommitLiveSwipePrev,
                modifier = Modifier
                    .fillMaxWidth()
                    .blur(blurDp)
                    .alpha(if (showLyrics) 0.36f else 1f),
            )

            this@Column.AnimatedVisibility(
                visible = showLyrics,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                LyricsOverlay(
                    lyricsResult = playerState.lyricsResult,
                    isLoading = playerState.isLyricsLoading,
                    positionMs = displayPositionMs,
                    onSeekToMs = onSeekToMs,
                    onClose = { showLyrics = false },
                )
            }
        }

        // Track Title placed higher across full width with scrolling marquee when long
        Text(
            text = track?.title ?: "Выберите трек",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onBackground,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .basicMarquee(iterations = Int.MAX_VALUE),
        )

        // Clickable Artist Name + [⋮] + Dislike + Like
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val refs = track?.artistRefs.orEmpty()
            Text(
                text = track?.artists ?: "Откройте коллекцию или запустите Мою волну",
                fontSize = 14.sp,
                color = if (refs.isNotEmpty()) colorScheme.primary else colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = refs.isNotEmpty()) {
                        if (refs.size == 1) {
                            onOpenArtist(refs[0].id, refs[0].name)
                        } else if (refs.size > 1) {
                            showArtistPickerFor = refs
                        }
                    }
                    .basicMarquee(iterations = Int.MAX_VALUE),
            )

            Box {
                IconButton(onClick = { showMoreMenu = true }, enabled = track != null) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "Ещё",
                        tint = colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    containerColor = colorScheme.surfaceVariant,
                ) {
                    if (track != null) {
                        DropdownMenuItem(
                            text = { Text("Волна по треку", color = colorScheme.onSurface) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Radio, contentDescription = null, tint = colorScheme.primary)
                            },
                            onClick = {
                                showMoreMenu = false
                                onStartWave(listOf("track:${track.id}"), "Волна: ${track.title}", playerState.waveTuning)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Добавить в плейлист", color = colorScheme.onSurface) },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = colorScheme.onSurface)
                            },
                            onClick = {
                                showMoreMenu = false
                                showAddToPlaylistDialog = true
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (offlineTrackIds.contains(track.id)) "Уже скачан" else "Скачать офлайн",
                                    color = colorScheme.onSurface,
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Download, contentDescription = null, tint = colorScheme.onSurface)
                            },
                            onClick = {
                                showMoreMenu = false
                                onDownloadTrack(track)
                            },
                        )
                    }
                }
            }

            IconButton(
                onClick = onToggleDislike,
                enabled = track != null,
            ) {
                CrossedHeartIcon(
                    isDisliked = track?.isDisliked == true,
                    tint = if (track?.isDisliked == true) colorScheme.error else colorScheme.onSurfaceVariant,
                )
            }

            IconButton(
                onClick = onToggleLike,
                enabled = track != null,
            ) {
                Icon(
                    imageVector = if (track?.isLiked == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Мне нравится",
                    tint = if (track?.isLiked == true) colorScheme.primary else colorScheme.onBackground,
                )
            }
        }

        // Seek Bar + Tabular Timecodes
        Column(modifier = Modifier.fillMaxWidth()) {
            Slider(
                value = displayProgress,
                onValueChange = { sliderDragProgress = it },
                onValueChangeFinished = {
                    if (sliderDragProgress >= 0f && playerState.durationMs > 0L) {
                        onSeekToMs((playerState.durationMs * sliderDragProgress).toLong())
                    }
                    sliderDragProgress = -1f
                },
                enabled = track != null && playerState.durationMs > 0L,
                colors = SliderDefaults.colors(
                    thumbColor = colorScheme.primary,
                    activeTrackColor = colorScheme.primary,
                    inactiveTrackColor = colorScheme.outline,
                ),
                modifier = Modifier.height(24.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatDurationMs(displayPositionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatDurationMs(playerState.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }

        // Centered Transport Controls + Large Play/Pause
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = { showWaveTuner = true },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = "Настройки Моей волны",
                    tint = if (activeCrate?.type == CrateType.MY_WAVE) colorScheme.primary else colorScheme.onSurfaceVariant,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IconButton(
                    onClick = onPrev,
                    enabled = track != null,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Предыдущий трек",
                        tint = colorScheme.onBackground,
                        modifier = Modifier.size(32.dp),
                    )
                }

                Surface(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    color = colorScheme.primary,
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(72.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (playerState.isBuffering && !playerState.isPlaying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = colorScheme.onPrimary,
                                strokeWidth = 2.6.dp,
                            )
                        } else {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playerState.isPlaying) "Пауза" else "Воспроизвести",
                                tint = colorScheme.onPrimary,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onNext,
                    enabled = playerState.currentIndex + 1 < playerState.queue.size,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Следующий трек",
                        tint = if (playerState.currentIndex + 1 < playerState.queue.size) {
                            colorScheme.onBackground
                        } else {
                            colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            IconButton(
                onClick = { showLyrics = !showLyrics },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Rounded.Lyrics,
                    contentDescription = "Текст песни",
                    tint = if (showLyrics) colorScheme.primary else colorScheme.onSurfaceVariant,
                )
            }
        }

        // Peeking Active Queue Bar at Bottom
        PeekingQueueBar(
            crate = activeCrate,
            currentIndex = playerState.currentIndex,
            totalCount = playerState.queue.size,
            onExpand = {
                if (activeCrate != null) {
                    showCrateDrawer = true
                } else {
                    onStartWave(listOf("user:onyourwave"), "Моя волна", playerState.waveTuning)
                }
            },
        )
    }

    if (showWaveTuner) {
        WaveTunerSheet(
            currentTuning = playerState.waveTuning,
            onApply = { tuning ->
                onStartWave(listOf("user:onyourwave"), "Моя волна", tuning)
            },
            onDismiss = { showWaveTuner = false },
        )
    }

    if (showCrateDrawer && activeCrate != null) {
        RecordCrateSheet(
            crate = activeCrate,
            tracks = playerState.queue,
            isLoading = false,
            activeTrackId = track?.id,
            offlineTrackIds = offlineTrackIds,
            downloadProgress = downloadProgress,
            hapticsEnabled = hapticsEnabled,
            onSelectTrack = { idx, _ ->
                showCrateDrawer = false
                onSelectQueueIndex(idx)
            },
            onDownloadCrate = onDownloadCrate,
            onDownloadTrack = onDownloadTrack,
            onStartWaveFromCrate = { crate ->
                showCrateDrawer = false
                onStartWaveFromCrate(crate)
            },
            onDismiss = { showCrateDrawer = false },
        )
    }

    if (showAddToPlaylistDialog && track != null) {
        AddToPlaylistSheet(
            track = track,
            playlists = userPlaylists,
            onPickPlaylist = { playlist ->
                showAddToPlaylistDialog = false
                onAddToPlaylist(playlist, track)
            },
            onDismiss = { showAddToPlaylistDialog = false },
        )
    }

    showArtistPickerFor?.let { artists ->
        AlertDialog(
            onDismissRequest = { showArtistPickerFor = null },
            containerColor = colorScheme.surface,
            title = { Text("Исполнители", color = colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    artists.forEach { ref ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showArtistPickerFor = null
                                    onOpenArtist(ref.id, ref.name)
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, colorScheme.outline),
                        ) {
                            Text(
                                text = ref.name,
                                color = colorScheme.onSurface,
                                fontSize = 15.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showArtistPickerFor = null }) {
                    Text("Закрыть", color = colorScheme.primary)
                }
            },
        )
    }
}

@Composable
private fun PeekingQueueBar(
    crate: Crate?,
    currentIndex: Int,
    totalCount: Int,
    onExpand: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, dragAmount ->
                    if (dragAmount < -18f) onExpand()
                }
            }
            .clickable { onExpand() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .height(4.dp)
                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                .background(colorScheme.outline.copy(alpha = 0.6f)),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .height(4.dp)
                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                .background(colorScheme.surfaceVariant),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            color = colorScheme.surface.copy(alpha = 0.90f),
            border = BorderStroke(1.dp, colorScheme.outline),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (crate != null) "Очередь · ${crate.title}" else "Запустить Мою волну",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (crate != null && totalCount > 0) {
                            "Трек ${(currentIndex + 1).coerceAtLeast(1)} из $totalCount · потяните вверх"
                        } else {
                            "Нажмите, чтобы включить рекомендации"
                        },
                        fontSize = 11.sp,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Открыть список треков",
                    tint = colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun AddToPlaylistSheet(
    track: Track,
    playlists: List<Crate>,
    onPickPlaylist: (Crate) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surface,
        title = {
            Text(
                text = "Добавить «${track.title}» в плейлист",
                color = colorScheme.onSurface,
                fontSize = 17.sp,
            )
        },
        text = {
            if (playlists.isEmpty()) {
                Text(
                    text = "Сначала создайте плейлист во вкладке «Коллекция».",
                    color = colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                Text(playlist.title, color = colorScheme.onSurface, fontSize = 14.sp)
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
                Text("Закрыть", color = colorScheme.primary)
            }
        },
    )
}
