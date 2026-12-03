package com.platter.music.ui.artist

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.platter.music.data.api.ArtistPageData
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.Track
import com.platter.music.ui.collection.AllAlbumsSheet
import com.platter.music.ui.collection.CollectionCard
import com.platter.music.ui.components.FloatingHeartsOverlay
import com.platter.music.ui.components.LikeHeartButton
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.likedPulseBorderAndTint
import com.platter.music.ui.components.rememberLikedPulseAlphaState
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
    isLoadingMore: Boolean,
    hasMoreTracks: Boolean,
    activeTrackId: String?,
    likedTrackIds: Set<String>,
    likedAlbumIds: Set<String>,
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
    onOpenAlbum: (Crate) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onToggleLikeTrack: (Track) -> Unit,
    onLongPressTrack: (Track) -> Unit,
    onLoadMoreTracks: () -> Unit,
    bottomContentPadding: Dp = 0.dp,
) {
    BackHandler(onBack = onBack)

    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    var showAllAlbumsSheet by remember { mutableStateOf(false) }
    var compactTracks by remember { mutableStateOf(false) }
    val displayTitle = pageData?.name ?: artistName
    val avatarUrl = pageData?.coverUri?.let { raw ->
        val sized = raw.replace("%%", "400x400")
        if (sized.startsWith("http")) sized else "https://$sized"
    }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bgBackdrop = LocalGlassBgBackdrop.current
    val artistScrollBackdrop = rememberLiquidGlassBackdrop()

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
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 900.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = statusTop + 68.dp,
                        end = 16.dp,
                        bottom = navBottom + 20.dp + bottomContentPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
            // Artist Hero
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .clip(CircleShape)
                            .background(colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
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
                                modifier = Modifier.size(40.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.artistCaps,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.primary,
                        )
                        Text(
                            text = displayTitle,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val artistId = pageData?.artistId ?: 0L
                        Button(
                            onClick = { onStartWaveByArtist(artistId, displayTitle) },
                            enabled = artistId > 0L,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Radio, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.waveByArtistCta, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Albums & Singles
            val albums = pageData?.albums.orEmpty()
            if (albums.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${strings.albumsAndSinglesTitle} (${albums.size})",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onBackground,
                        )
                        Surface(
                            onClick = { showAllAlbumsSheet = true },
                            shape = CircleShape,
                            color = Color.Transparent,
                            shadowElevation = 0.dp,
                            modifier = Modifier.liquidGlass(
                                cornerRadius = 50.dp,
                                isDark = deckColors.isDark,
                                useContentBackdrop = false,
                                refractionThickness = 12.dp,
                                shapeOverride = CircleShape,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.FormatListBulleted,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.listLabel, fontSize = 12.sp, color = colorScheme.onSurface)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(albums, key = { it.id }) { album ->
                            CollectionCard(
                                crate = album,
                                isLiked = album.isLiked || likedAlbumIds.contains(album.id),
                                isPopular = album.isPopular,
                                onClick = { onOpenAlbum(album) },
                                modifier = Modifier.width(150.dp),
                            )
                        }
                    }
                }
            }

            // Tracks
            if (tracks.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${strings.tracksTitle} (${tracks.size})",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onBackground,
                        )
                        Surface(
                            onClick = { compactTracks = !compactTracks },
                            shape = CircleShape,
                            color = Color.Transparent,
                            shadowElevation = 0.dp,
                            modifier = Modifier.liquidGlass(
                                cornerRadius = 50.dp,
                                isDark = deckColors.isDark,
                                useContentBackdrop = false,
                                refractionThickness = 12.dp,
                                shapeOverride = CircleShape,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (compactTracks) Icons.Rounded.ViewAgenda else Icons.AutoMirrored.Rounded.FormatListBulleted,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (compactTracks) strings.cardsLabel else strings.compactLabel,
                                    fontSize = 12.sp,
                                    color = colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                itemsIndexed(tracks, key = { idx, t -> "${t.id}_$idx" }) { idx, track ->
                    val isCurrent = track.id == activeTrackId
                    val isLiked = likedTrackIds.contains(track.id)
                    val pulseAlphaState = rememberLikedPulseAlphaState(enabled = isLiked)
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
                                onClick = { onPlayTrack(idx, tracks) },
                                onLongClick = {
                                    if (hapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    onLongPressTrack(track)
                                },
                            ),
                        shape = RoundedCornerShape(14.dp),
                        color = if (isCurrent) {
                            colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.22f else 0.14f)
                        } else if (deckColors.isDark) {
                            Color.White.copy(alpha = 0.08f)
                        } else {
                            Color.White.copy(alpha = 0.45f)
                        },
                        border = if (isLiked) {
                            null
                        } else if (isCurrent) {
                            BorderStroke(1.dp, colorScheme.primary)
                        } else {
                            BorderStroke(1.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.56f))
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
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = if (compactTracks) 6.dp else 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (compactTracks) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(24.dp),
                                    )
                                }
                                VinylTrackCover(
                                    coverUrl = track.coverUrl(200),
                                    size = if (compactTracks) 42.dp else 54.dp,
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
                                LikeHeartButton(
                                    isLiked = isLiked,
                                    onClick = { onToggleLikeTrack(track) },
                                )
                            }
                        }
                    }
                }

                if (hasMoreTracks) {
                    item {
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
                item {
                    Text(
                        text = strings.similarArtistsTitle,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(similar, key = { it.id }) { art ->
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

            item { Spacer(modifier = Modifier.height(24.dp)) }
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
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp)
                    .liquidGlass(
                        cornerRadius = 20.dp,
                        isDark = deckColors.isDark,
                        strong = true,
                        blurRadius = 12.dp,
                        refractionThickness = 12.dp,
                        shapeOverride = CircleShape,
                        explicitBackdrop = artistScrollBackdrop,
                    ),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = strings.back,
                    tint = colorScheme.onBackground,
                )
            }

            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 52.dp)
                    .liquidGlass(
                        cornerRadius = 24.dp,
                        isDark = deckColors.isDark,
                        strong = true,
                        blurRadius = 12.dp,
                        refractionThickness = 14.dp,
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

    if (showAllAlbumsSheet) {
        AllAlbumsSheet(
            albums = pageData?.albums.orEmpty(),
            likedAlbumIds = likedAlbumIds,
            onSelectAlbum = { album ->
                showAllAlbumsSheet = false
                onOpenAlbum(album)
            },
            onDismiss = { showAllAlbumsSheet = false },
        )
    }
}
