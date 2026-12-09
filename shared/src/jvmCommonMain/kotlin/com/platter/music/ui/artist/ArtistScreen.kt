package com.platter.music.ui.artist

import coil3.compose.AsyncImage
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.data.api.ArtistPageData
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.Track
import com.platter.music.ui.collection.AllAlbumsSheet
import com.platter.music.ui.collection.AllAlbumsSheetRequest
import com.platter.music.ui.collection.CollectionCard
import com.platter.music.ui.collection.LocalOpenAllAlbumsSheet
import com.platter.music.ui.components.CrossedHeartIcon
import com.platter.music.ui.components.DownloadedTrayIconVector
import com.platter.music.ui.components.FloatingHeartsOverlay
import com.platter.music.ui.components.LikeHeartButton
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.trackCoverDragToQueue
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalGlassBgBackdrop
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassBackdropSource
import com.platter.music.ui.theme.rememberLiquidGlassBackdrop

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtistScreen(
    artistName: String,
    pageData: ArtistPageData?,
    tracks: List<Track>,
    isLoading: Boolean,
    errorMessage: String? = null,
    onRetry: () -> Unit = {},
    isLoadingMore: Boolean,
    hasMoreTracks: Boolean,
    activeTrackId: String?,
    likedTrackIds: Set<String>,
    likedAlbumIds: Set<String>,
    offlineTrackIds: Set<String> = emptySet(),
    isArtistLiked: Boolean = pageData?.isLiked == true,
    isArtistDisliked: Boolean = pageData?.isDisliked == true,
    personalTopTrackIds: Set<String> = emptySet(),
    playStatsPeriod: PlayStatsPeriod = PlayStatsPeriod.MONTH,
    listeningStats: ListeningStatsSnapshot = ListeningStatsSnapshot.EMPTY,
    hapticsEnabled: Boolean,
    audioEnergyProvider: () -> Float = { 0f },
    beatPulseProvider: () -> Float = { 0f },
    onCyclePlayStatsPeriod: () -> Unit = {},
    onOpenTrackStats: (Track) -> Unit = {},
    onBack: () -> Unit,
    onPlayTrack: (Int, List<Track>) -> Unit,
    onStartWaveByArtist: (Long, String) -> Unit,
    onToggleLikeArtist: () -> Unit = {},
    onToggleDislikeArtist: () -> Unit = {},
    onOpenAlbum: (Crate) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onToggleLikeTrack: (Track) -> Unit,
    onLongPressTrack: (Track) -> Unit,
    onLoadMoreTracks: () -> Unit,
    onDragTracksToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueMove: ((Offset) -> Unit)? = null,
    onDragTracksToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueCancel: (() -> Unit)? = null,
    bottomContentPadding: Dp = 0.dp,
) {
    PlatformBackHandler(onBack = onBack)

    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    val animationsActive = LocalPlatterAnimationsActive.current
    val density = LocalDensity.current
    var showAllAlbumsSheet by remember { mutableStateOf(false) }
    val displayTitle = pageData?.name ?: artistName
    val avatarUrl = remember(pageData?.coverUri) {
        com.platter.music.domain.model.formatYandexCoverUrl(pageData?.coverUri, 300)
    }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bgBackdrop = LocalGlassBgBackdrop.current
    val artistScrollBackdrop = rememberLiquidGlassBackdrop()
    val listState = rememberLazyListState()
    var heroNameBottomInItemPx by remember { mutableFloatStateOf(0f) }
    val isListScrolling by remember { derivedStateOf { listState.isScrollInProgress } }
    val headerCutoffPx = with(density) { (-8).dp.toPx() }
    val showFloatingTitle by remember(isLoading, pageData, tracks.size) {
        derivedStateOf {
            if (isLoading && pageData == null && tracks.isEmpty()) {
                false
            } else {
                val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
                when {
                    first == null -> false
                    first.index > 0 -> true
                    heroNameBottomInItemPx <= 0f -> false
                    else -> (first.offset + heroNameBottomInItemPx) <= headerCutoffPx
                }
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Scrollable artist page content recorded into artistScrollBackdrop so header islands refract & blur live UI
        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdropSource(artistScrollBackdrop),
            contentAlignment = Alignment.TopCenter,
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (bgBackdrop?.isReady == true) {
                            drawLayer(bgBackdrop.layer)
                        }
                    },
            )
            if (isLoading && pageData == null && tracks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colorScheme.primary)
                }
            } else if (!isLoading && pageData == null && tracks.isEmpty() && !errorMessage.isNullOrBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = errorMessage,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        fontSize = 14.sp,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = onRetry, shape = CircleShape) {
                        Text(strings.retryAction, color = colorScheme.primary)
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 900.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = statusTop + 64.dp,
                        end = 16.dp,
                        bottom = navBottom + 20.dp + bottomContentPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
            // Centered Artist Hero (avatar -> name -> Wave button + Like/Dislike)
            item(key = "artistHero", contentType = "artistHero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceVariant,
                        border = BorderStroke(1.2.dp, colorScheme.primary.copy(alpha = 0.45f)),
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(112.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (avatarUrl != null) {
                                AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = displayTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(44.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = displayTitle,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .onGloballyPositioned { coords ->
                                heroNameBottomInItemPx = coords.positionInParent().y + coords.size.height
                            },
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val artistId = pageData?.artistId ?: 0L
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassCircleButton(
                            onClick = { onStartWaveByArtist(artistId, displayTitle) },
                            enabled = artistId > 0L,
                            size = 44.dp,
                            tint = colorScheme.primary,
                            strong = true,
                        ) {
                            Icon(
                                Icons.Rounded.GraphicEq,
                                contentDescription = strings.waveByArtistCta,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(21.dp),
                            )
                        }

                        GlassCircleButton(
                            onClick = onToggleLikeArtist,
                            enabled = artistId > 0L,
                            size = 44.dp,
                            tint = if (isArtistLiked) LikedPink else Color.Transparent,
                            strong = true,
                        ) {
                            Icon(
                                imageVector = if (isArtistLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = strings.artistLikeDesc,
                                tint = if (isArtistLiked) LikedPink else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp),
                            )
                        }

                        GlassCircleButton(
                            onClick = onToggleDislikeArtist,
                            enabled = artistId > 0L,
                            size = 44.dp,
                            tint = if (isArtistDisliked) colorScheme.error else Color.Transparent,
                            strong = true,
                        ) {
                            CrossedHeartIcon(
                                isDisliked = isArtistDisliked,
                                tint = if (isArtistDisliked) colorScheme.error else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                }
            }

            // Albums & Singles
            val albums = pageData?.albums.orEmpty()
            if (albums.isNotEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = strings.albumsAndSinglesTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 96.dp),
                        )
                        val openAllAlbums = LocalOpenAllAlbumsSheet.current
                        Surface(
                            onClick = {
                                if (openAllAlbums != null) {
                                    openAllAlbums(
                                        AllAlbumsSheetRequest(
                                            title = strings.albumsAndSinglesTitle,
                                            albums = albums,
                                            likedAlbumIds = likedAlbumIds,
                                            onSelectAlbum = onOpenAlbum,
                                        ),
                                    )
                                } else {
                                    showAllAlbumsSheet = true
                                }
                            },
                            shape = CircleShape,
                            color = Color.Transparent,
                            shadowElevation = 0.dp,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .liquidGlass(
                                    cornerRadius = 50.dp,
                                    isDark = deckColors.isDark,
                                    tint = colorScheme.primary.copy(alpha = 0.14f),
                                    strong = true,
                                    useContentBackdrop = false,
                                    refractionThickness = 14.dp,
                                    shapeOverride = CircleShape,
                                ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.FormatListBulleted,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = strings.listLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(albums, key = { it.id }, contentType = { "artistAlbumCard" }) { album ->
                            CollectionCard(
                                crate = album,
                                isLiked = album.isLiked || likedAlbumIds.contains(album.id),
                                isPopular = album.isPopular,
                                audioEnergyProvider = audioEnergyProvider,
                                onClick = { onOpenAlbum(album) },
                                modifier = Modifier.width(150.dp),
                            )
                        }
                    }
                }
            }

            // Tracks
            if (tracks.isNotEmpty()) {
                item(contentType = "tracksHeader") {
                    Text(
                        text = strings.tracksTitle,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                itemsIndexed(tracks, key = { idx, t -> "${t.id}_$idx" }, contentType = { _, _ -> "artistTrackRow" }) { idx, track ->
                    val isCurrent = track.id == activeTrackId
                    val isLiked = likedTrackIds.contains(track.id)
                    val isOffline = offlineTrackIds.contains(track.id)
                    val allTimePlays = listeningStats.countFor(track.id, PlayStatsPeriod.ALL_TIME, track.playCount)
                    val cardTintBorder = Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.38f)
                    val marqueeActive = animationsActive && !isListScrolling
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = if (isCurrent) {
                            colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.22f else 0.16f)
                        } else if (deckColors.isDark) {
                            Color.White.copy(alpha = 0.05f)
                        } else {
                            Color.White.copy(alpha = 0.28f)
                        },
                        border = if (isCurrent) {
                            BorderStroke(1.5.dp, colorScheme.primary)
                        } else {
                            BorderStroke(1.dp, cardTintBorder)
                        },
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colorScheme.onSurface.copy(alpha = 0.02f))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(16.dp)
                                        .height(52.dp)
                                        .clickable { onPlayTrack(idx, tracks) },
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
                                    isPersonalTop = personalTopTrackIds.contains(track.id),
                                    playCount = allTimePlays,
                                    playStatsPeriod = playStatsPeriod,
                                    showCornerRibbon = false,
                                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                    onLongPressPlayStats = { onOpenTrackStats(track) },
                                    audioEnergyProvider = audioEnergyProvider,
                                    animateEffects = animationsActive,
                                    modifier = Modifier.trackCoverDragToQueue(
                                        track = track,
                                        hapticsEnabled = hapticsEnabled,
                                        onTap = { onPlayTrack(idx, tracks) },
                                        onDragStart = onDragTracksToQueueStart?.let { cb -> { pos -> cb(listOf(track), pos) } },
                                        onDragMove = onDragTracksToQueueMove,
                                        onDragEnd = onDragTracksToQueueEnd?.let { cb -> { pos -> cb(listOf(track), pos) } },
                                        onDragCancel = onDragTracksToQueueCancel,
                                    ),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .combinedClickable(
                                            onClick = { onPlayTrack(idx, tracks) },
                                            onLongClick = {
                                                if (hapticsEnabled) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                                onLongPressTrack(track)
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
                                        }
                                        Text(
                                            text = track.title,
                                            fontSize = 14.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.onSurface,
                                            maxLines = 1,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .basicMarquee(iterations = if (marqueeActive) Int.MAX_VALUE else 0),
                                        )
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
                                    LikeHeartButton(
                                        isLiked = isLiked,
                                        onClick = { onToggleLikeTrack(track) },
                                        modifier = Modifier.size(32.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (hasMoreTracks) {
                    item(contentType = "loadMoreTracks") {
                        OutlinedButton(
                            onClick = onLoadMoreTracks,
                            enabled = !isLoadingMore,
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, colorScheme.outline),
                        ) {
                            if (isLoadingMore) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = colorScheme.primary,
                                )
                            } else {
                                Text(strings.loadMoreTracks, color = colorScheme.onSurface)
                            }
                        }
                    }
                }
            }

            // Similar Artists
            val similar = pageData?.similarArtists.orEmpty()
            if (similar.isNotEmpty()) {
                item(contentType = "similarArtistsSection") {
                    Text(
                        text = strings.similarArtistsTitle,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(similar, key = { it.id }, contentType = { "similarArtistTile" }) { art ->
                            Surface(
                                modifier = Modifier
                                    .width(116.dp)
                                    .clickable {
                                        val id = art.ownerUid ?: return@clickable
                                        onOpenArtist(id, art.title)
                                    },
                                shape = RoundedCornerShape(14.dp),
                                color = colorScheme.surface,
                                border = BorderStroke(1.dp, colorScheme.outline),
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .background(colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val url = art.coverUrl(200)
                                        if (url != null) {
                                            AsyncImage(
                                                model = url,
                                                contentDescription = art.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Person, contentDescription = null, tint = colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = art.title,
                                        fontSize = 12.sp,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(contentType = "bottomSpacer") { Spacer(modifier = Modifier.height(24.dp)) }
        }
            }
        }

        // Floating circular Back orb + centered Artist Name capsule island over scrolling page
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .widthIn(max = 900.dp)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .height(44.dp),
        ) {
            GlassCircleButton(
                onClick = onBack,
                size = 40.dp,
                strong = true,
                blurRadius = 12.dp,
                explicitBackdrop = artistScrollBackdrop,
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = strings.back,
                    tint = colorScheme.onBackground,
                )
            }

            AnimatedVisibility(
                visible = showFloatingTitle,
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f),
                exit = fadeOut(tween(140)),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Transparent,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .padding(horizontal = 52.dp)
                        .liquidGlass(
                            cornerRadius = 24.dp,
                            isDark = deckColors.isDark,
                            strong = true,
                            blurRadius = 12.dp,
                            refractionThickness = 16.dp,
                            dispersion = 4.4f,
                            shapeOverride = CircleShape,
                            explicitBackdrop = artistScrollBackdrop,
                        ),
                ) {
                    Text(
                        text = displayTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                    )
                }
            }
        }
    }

    if (showAllAlbumsSheet) {
        AllAlbumsSheet(
            albums = pageData?.albums.orEmpty(),
            likedAlbumIds = likedAlbumIds,
            title = strings.albumsAndSinglesTitle,
            audioEnergyProvider = audioEnergyProvider,
            onSelectAlbum = { album ->
                showAllAlbumsSheet = false
                onOpenAlbum(album)
            },
            onDismiss = { showAllAlbumsSheet = false },
        )
    }
}
