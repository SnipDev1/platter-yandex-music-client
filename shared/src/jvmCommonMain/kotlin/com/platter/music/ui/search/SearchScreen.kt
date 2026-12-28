package com.platter.music.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.platter.music.platform.desktopRightClick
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.data.api.GlobalSearchResults
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformVerticalScrollbar
import com.platter.music.ui.collection.CollectionCard
import com.platter.music.ui.components.FckCensorBadge
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.LocalIsFckCensorTrack
import com.platter.music.ui.components.LocalLikedPulseAlpha
import com.platter.music.ui.components.LocalPopularTrackIds
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.likedPulseBorderAndTint
import com.platter.music.ui.components.trackCoverDragToQueue
import com.platter.music.ui.components.trackTextInputFocus
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import androidx.compose.foundation.gestures.Orientation
import com.platter.music.ui.components.platterJellyOverscroll
import com.platter.music.ui.components.rememberPlatterFlingBehavior
import com.platter.music.ui.theme.liquidGlass
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    results: GlobalSearchResults?,
    isSearching: Boolean,
    likedTrackIds: Set<String>,
    likedAlbumIds: Set<String>,
    personalTopTrackIds: Set<String> = emptySet(),
    playStatsPeriod: PlayStatsPeriod = PlayStatsPeriod.MONTH,
    listeningStats: ListeningStatsSnapshot = ListeningStatsSnapshot.EMPTY,
    hapticsEnabled: Boolean,
    audioEnergyProvider: () -> Float = { 0f },
    onCyclePlayStatsPeriod: () -> Unit = {},
    onOpenTrackStats: (Track) -> Unit = {},
    onClose: () -> Unit = {},
    onSearch: (query: String, type: String) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenCrate: (Crate) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onStartWaveByTrack: (Track) -> Unit,
    onToggleLikeTrack: (Track) -> Unit,
    onLongPressTrack: (Track) -> Unit,
    onDragTracksToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueMove: ((Offset) -> Unit)? = null,
    onDragTracksToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueCancel: (() -> Unit)? = null,
    bottomContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("all") }
    var filterMenuExpanded by remember { mutableStateOf(false) }

    fun hideKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    LaunchedEffect(query, selectedType) {
        val trimmed = query.trim()
        if (trimmed.length >= 2) {
            delay(350L)
            onSearch(trimmed, selectedType)
        }
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val searchFocusRequester = remember { FocusRequester() }
    val blockShape = remember { RoundedCornerShape(22.dp) }
    val sharedLikedPulse = LocalLikedPulseAlpha.current
    val blockBgColor = remember(deckColors.isDark) {
        Color.White.copy(alpha = if (deckColors.isDark) 0.06f else 0.44f)
    }
    val blockBorderColor = remember(deckColors.isDark) {
        Color.White.copy(alpha = if (deckColors.isDark) 0.11f else 0.50f)
    }
    val iconBtnBg = remember(deckColors.isDark) {
        Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.48f)
    }
    val dividerColor = colorScheme.outlineVariant.copy(alpha = 0.22f)
    LaunchedEffect(Unit) {
        delay(260L)
        searchFocusRequester.requestFocus()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            when {
                query.trim().length < 2 -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(44.dp),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = strings.typeMinCharsSearch,
                                color = colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                results != null -> {
                    val searchListState = rememberLazyListState()
                    val animationsActive = LocalPlatterAnimationsActive.current
                    LazyColumn(
                        state = searchListState,
                        flingBehavior = rememberPlatterFlingBehavior(),
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 860.dp)
                            .platterJellyOverscroll(),
                        contentPadding = PaddingValues(
                            start = 14.dp,
                            top = statusTop + 68.dp,
                            end = 14.dp,
                            bottom = navBottom + 16.dp + bottomContentPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (results.artists.isNotEmpty()) {
                            item(key = "artists_section", contentType = "artistsSection") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(blockShape)
                                        .background(blockBgColor)
                                        .border(0.8.dp, blockBorderColor, blockShape)
                                        .padding(vertical = 12.dp),
                                ) {
                                    Text(
                                        text = strings.artistsCaps,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                        color = colorScheme.primary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        flingBehavior = rememberPlatterFlingBehavior(),
                                        modifier = Modifier.platterJellyOverscroll(Orientation.Horizontal),
                                    ) {
                                        itemsIndexed(results.artists, key = { idx, item -> "${item.id}_$idx" }, contentType = { _, _ -> "searchArtist" }) { _, artist ->
                                            Column(
                                                modifier = Modifier
                                                    .width(80.dp)
                                                    .clickable {
                                                        artist.ownerUid?.let { aid ->
                                                            hideKeyboard()
                                                            onOpenArtist(aid, artist.title)
                                                        }
                                                    },
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(62.dp)
                                                        .clip(CircleShape)
                                                        .background(colorScheme.surfaceVariant),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    val url = artist.coverUrl(200)
                                                    if (url != null) {
                                                        AsyncImage(
                                                            model = url,
                                                            contentDescription = artist.title,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize(),
                                                        )
                                                    } else {
                                                        Icon(
                                                            Icons.Rounded.Person,
                                                            contentDescription = null,
                                                            tint = colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(5.dp))
                                                Text(
                                                    text = artist.title,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = colorScheme.onSurface,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (results.tracks.isNotEmpty()) {
                            item(key = "tracks_section", contentType = "tracksSection") {
                                val popularTrackIds = LocalPopularTrackIds.current
                                val isFckCensor = LocalIsFckCensorTrack.current
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(blockShape)
                                        .background(blockBgColor)
                                        .border(0.8.dp, blockBorderColor, blockShape)
                                        .padding(top = 12.dp, bottom = 4.dp),
                                ) {
                                    Text(
                                        text = strings.tracksCaps,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                        color = colorScheme.primary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    results.tracks.forEachIndexed { idx, track ->
                                        val isLiked = likedTrackIds.contains(track.id)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(
                                                    if (isLiked) {
                                                        Modifier.likedPulseBorderAndTint(
                                                            enabled = true,
                                                            alphaState = sharedLikedPulse,
                                                            cornerRadius = 0.dp,
                                                            borderWidth = 0.dp,
                                                            tintAlphaFactor = 0.06f,
                                                        )
                                                    } else {
                                                        Modifier
                                                    },
                                                ),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                VinylTrackCover(
                                                    coverUrl = track.coverUrl(200),
                                                    size = 46.dp,
                                                    isPopular = track.isPopular || popularTrackIds.contains(track.id),
                                                    isPersonalTop = personalTopTrackIds.contains(track.id),
                                                    playCount = listeningStats.countFor(track.id, PlayStatsPeriod.ALL_TIME, 0),
                                                    playStatsPeriod = playStatsPeriod,
                                                    showCornerRibbon = false,
                                                    onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                                    onLongPressPlayStats = { onOpenTrackStats(track) },
                                                    audioEnergyProvider = audioEnergyProvider,
                                                    animateEffects = animationsActive,
                                                    modifier = Modifier.trackCoverDragToQueue(
                                                        track = track,
                                                        hapticsEnabled = hapticsEnabled,
                                                        onTap = {
                                                            hideKeyboard()
                                                            onPlayTrack(track, results.tracks)
                                                        },
                                                        onDragStart = onDragTracksToQueueStart?.let { cb -> { pos -> cb(listOf(track), pos) } },
                                                        onDragMove = onDragTracksToQueueMove,
                                                        onDragEnd = onDragTracksToQueueEnd?.let { cb -> { pos -> cb(listOf(track), pos) } },
                                                        onDragCancel = onDragTracksToQueueCancel,
                                                    ),
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .desktopRightClick { onLongPressTrack(track) }
                                                        .combinedClickable(
                                                            onClick = {
                                                                hideKeyboard()
                                                                onPlayTrack(track, results.tracks)
                                                            },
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
                                                        Text(
                                                            text = track.title,
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = colorScheme.onSurface,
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
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        if (isFckCensor(track.id)) {
                                                            FckCensorBadge(compact = true)
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .size(32.dp)
                                                                .clip(CircleShape)
                                                                .background(if (isLiked) LikedPink.copy(alpha = 0.16f) else iconBtnBg)
                                                                .clickable { onToggleLikeTrack(track) },
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Icon(
                                                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                                contentDescription = if (isLiked) strings.unlikeDesc else strings.likeDesc,
                                                                tint = if (isLiked) LikedPink else colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.size(16.dp),
                                                            )
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .size(32.dp)
                                                                .clip(CircleShape)
                                                                .background(iconBtnBg)
                                                                .clickable {
                                                                    hideKeyboard()
                                                                    onLongPressTrack(track)
                                                                },
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.MoreVert,
                                                                contentDescription = null,
                                                                tint = colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.size(16.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (idx < results.tracks.lastIndex) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = dividerColor,
                                                modifier = Modifier.padding(horizontal = 14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (results.albums.isNotEmpty()) {
                            item(key = "albums_section", contentType = "albumsSection") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(blockShape)
                                        .background(blockBgColor)
                                        .border(0.8.dp, blockBorderColor, blockShape)
                                        .padding(vertical = 12.dp),
                                ) {
                                    Text(
                                        text = strings.albumsCaps,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                        color = colorScheme.primary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        flingBehavior = rememberPlatterFlingBehavior(),
                                        modifier = Modifier.platterJellyOverscroll(Orientation.Horizontal),
                                    ) {
                                        itemsIndexed(results.albums, key = { idx, item -> "${item.id}_$idx" }, contentType = { _, _ -> "searchAlbum" }) { _, album ->
                                            CollectionCard(
                                                crate = album,
                                                isLiked = album.isLiked || likedAlbumIds.contains(album.id),
                                                isPopular = album.isPopular,
                                                audioEnergyProvider = audioEnergyProvider,
                                                onClick = {
                                                    hideKeyboard()
                                                    onOpenCrate(album)
                                                },
                                                modifier = Modifier.width(142.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (results.playlists.isNotEmpty()) {
                            item(key = "playlists_section", contentType = "playlistsSection") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(blockShape)
                                        .background(blockBgColor)
                                        .border(0.8.dp, blockBorderColor, blockShape)
                                        .padding(vertical = 12.dp),
                                ) {
                                    Text(
                                        text = strings.playlistsCaps,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                        color = colorScheme.primary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        flingBehavior = rememberPlatterFlingBehavior(),
                                        modifier = Modifier.platterJellyOverscroll(Orientation.Horizontal),
                                    ) {
                                        itemsIndexed(results.playlists, key = { idx, item -> "${item.id}_$idx" }, contentType = { _, _ -> "searchPlaylist" }) { _, pl ->
                                            CollectionCard(
                                                crate = pl,
                                                isLiked = false,
                                                isPopular = pl.isPopular,
                                                audioEnergyProvider = audioEnergyProvider,
                                                onClick = {
                                                    hideKeyboard()
                                                    onOpenCrate(pl)
                                                },
                                                modifier = Modifier.width(142.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (results.tracks.isEmpty() && results.albums.isEmpty() && results.playlists.isEmpty() && results.artists.isEmpty()) {
                            item(key = "empty_state", contentType = "emptyState") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 32.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = strings.nothingFound,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        item(key = "bottom_spacer", contentType = "bottomSpacer") { Spacer(modifier = Modifier.height(18.dp)) }
                    }
                    PlatformVerticalScrollbar(
                        listState = searchListState,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 2.dp, top = statusTop + 64.dp, bottom = navBottom + bottomContentPadding),
                    )
                }
            }
        }

        // Floating liquid-glass Search bar & filter chips over scrolling results
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .widthIn(max = 860.dp)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            val filters = remember(strings) {
                listOf(
                    "all" to strings.filterAll,
                    "track" to strings.filterTracks,
                    "artist" to strings.filterArtists,
                    "album" to strings.filterAlbums,
                    "playlist" to strings.filterPlaylists,
                )
            }
            val selectedFilterLabel = filters.firstOrNull { it.first == selectedType }?.second ?: strings.filterAll
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassCircleButton(
                    onClick = {
                        hideKeyboard()
                        onClose()
                    },
                    size = 44.dp,
                    tint = colorScheme.primary,
                    useContentBackdrop = false,
                    blurRadius = 0.dp,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = strings.close,
                        tint = androidx.compose.ui.graphics.lerp(colorScheme.onBackground, colorScheme.primary, 0.28f),
                        modifier = Modifier.size(21.dp),
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Transparent,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .liquidGlass(
                            cornerRadius = 22.dp,
                            isDark = deckColors.isDark,
                            tint = colorScheme.primary,
                            useContentBackdrop = false,
                            blurRadius = 0.dp,
                            refractionThickness = 16.dp,
                            dispersion = 4.4f,
                            shapeOverride = CircleShape,
                        ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(19.dp),
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = strings.searchMusicPlaceholder,
                                    fontSize = 14.sp,
                                    lineHeight = 14.sp,
                                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    lineHeight = 14.sp,
                                ),
                                cursorBrush = SolidColor(colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        hideKeyboard()
                                        val trimmed = query.trim()
                                        if (trimmed.length >= 2) {
                                            onSearch(trimmed, selectedType)
                                        }
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocusRequester)
                                    .trackTextInputFocus(),
                            )
                        }
                        if (query.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.onSurface.copy(alpha = 0.08f))
                                    .clickable { query = "" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.clear,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                Box {
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .liquidGlass(
                                cornerRadius = 22.dp,
                                isDark = deckColors.isDark,
                                tint = if (selectedType != "all") colorScheme.primary else colorScheme.primary.copy(alpha = 0.25f),
                                useContentBackdrop = false,
                                blurRadius = 0.dp,
                                refractionThickness = 14.dp,
                                dispersion = 4.0f,
                                shapeOverride = CircleShape,
                            )
                            .clickable(role = Role.DropdownList) { filterMenuExpanded = true }
                            .padding(start = 13.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = selectedFilterLabel,
                            fontSize = 12.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            color = if (selectedType != "all") colorScheme.primary else colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = if (selectedType != "all") colorScheme.primary else colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = filterMenuExpanded,
                        onDismissRequest = { filterMenuExpanded = false },
                        containerColor = Color(0xFF1A202E).copy(alpha = 0.72f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f)),
                    ) {
                        filters.forEach { (key, label) ->
                            val isSelected = selectedType == key
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = label,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSelected) colorScheme.primary else colorScheme.onSurface,
                                    )
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = colorScheme.primary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    selectedType = key
                                    filterMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            if (isSearching) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(CircleShape),
                    color = colorScheme.primary,
                    trackColor = colorScheme.surfaceVariant,
                )
            }
        }
    }
}
