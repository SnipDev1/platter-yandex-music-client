package com.platter.music.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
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
import com.platter.music.domain.model.SearchSourceFilter
import com.platter.music.domain.model.Track
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.ui.collection.CollectionCard
import com.platter.music.ui.components.FckCensorBadge
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.LocalIsFckCensorTrack
import com.platter.music.ui.components.LocalPopularTrackIds
import com.platter.music.ui.components.SourceFilterMenuButton
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.likedPulseBorderAndTint
import com.platter.music.ui.components.rememberLikedPulseAlphaState
import com.platter.music.ui.components.trackCoverDragToQueue
import com.platter.music.ui.components.trackTextInputFocus
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalGlassBgBackdrop
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassBackdropSource
import com.platter.music.ui.theme.rememberLiquidGlassBackdrop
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
    hasYandexAuth: Boolean = true,
    sourceFilter: SearchSourceFilter = SearchSourceFilter.ALL,
    onSelectSourceFilter: (SearchSourceFilter) -> Unit = {},
    onCyclePlayStatsPeriod: () -> Unit = {},
    onOpenTrackStats: (Track) -> Unit = {},
    onClose: () -> Unit = {},
    onSearch: (query: String, type: String, source: SearchSourceFilter) -> Unit,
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

    fun hideKeyboard() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    LaunchedEffect(query, selectedType, sourceFilter) {
        val trimmed = query.trim()
        if (trimmed.length >= 2) {
            delay(350L)
            onSearch(trimmed, selectedType, sourceFilter)
        }
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bgBackdrop = LocalGlassBgBackdrop.current
    val searchScrollBackdrop = rememberLiquidGlassBackdrop()
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        searchFocusRequester.requestFocus()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Scrollable results recorded into local searchScrollBackdrop so top controls refract & blur live results
        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdropSource(searchScrollBackdrop),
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
                    val isListScrolling by remember { derivedStateOf { searchListState.isScrollInProgress } }
                    val animationsActive = LocalPlatterAnimationsActive.current
                    CompositionLocalProvider(
                        LocalPlatterAnimationsActive provides (animationsActive && !isListScrolling),
                    ) {
                    LazyColumn(
                        state = searchListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 860.dp),
                        contentPadding = PaddingValues(
                            start = 14.dp,
                            top = statusTop + 118.dp,
                            end = 14.dp,
                            bottom = navBottom + 16.dp + bottomContentPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (results.artists.isNotEmpty()) {
                        item(contentType = "artistsSection") {
                            Text(
                                text = strings.artistsCaps,
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                itemsIndexed(results.artists, key = { idx, item -> "${item.id}_$idx" }, contentType = { _, _ -> "searchArtist" }) { _, artist ->
                                    Column(
                                        modifier = Modifier
                                            .width(86.dp)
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
                                                .size(66.dp)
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
                                            fontSize = 12.sp,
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

                    if (results.tracks.isNotEmpty()) {
                        item(contentType = "sectionLabel") {
                            Text(
                                text = strings.tracksCaps,
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.primary,
                            )
                        }
                        itemsIndexed(results.tracks, key = { idx, item -> "${item.id}_$idx" }, contentType = { _, _ -> "searchTrackRow" }) { _, track ->
                            val isLiked = likedTrackIds.contains(track.id)
                            val pulseAlphaState = rememberLikedPulseAlphaState(enabled = isLiked)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .likedPulseBorderAndTint(
                                        enabled = isLiked,
                                        alphaState = pulseAlphaState,
                                        cornerRadius = 20.dp,
                                        borderWidth = 1.2.dp,
                                        tintAlphaFactor = 0.04f,
                                    ),
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.46f),
                                border = if (isLiked) {
                                    null
                                } else {
                                    BorderStroke(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.55f))
                                },
                            ) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    val popularTrackIds = LocalPopularTrackIds.current
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        VinylTrackCover(
                                            coverUrl = track.coverUrl(200),
                                            size = 48.dp,
                                            isPopular = track.isPopular || popularTrackIds.contains(track.id),
                                            isPersonalTop = personalTopTrackIds.contains(track.id),
                                            playCount = listeningStats.countFor(track.id, playStatsPeriod, 0),
                                            playStatsPeriod = playStatsPeriod,
                                            showCornerRibbon = false,
                                            onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                            onLongPressPlayStats = { onOpenTrackStats(track) },
                                            audioEnergyProvider = audioEnergyProvider,
                                            animateEffects = animationsActive && !isListScrolling,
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
                                                val firstArtist = track.artistRefs.firstOrNull()
                                                Text(
                                                    text = "${track.artists} · ${formatDurationMs(track.durationMs)}",
                                                    fontSize = 12.sp,
                                                    color = if (firstArtist != null) colorScheme.primary else colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.clickable(enabled = firstArtist != null) {
                                                        firstArtist?.let {
                                                            hideKeyboard()
                                                            onOpenArtist(it.id, it.name)
                                                        }
                                                    },
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                if (track.isSoundCloud) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = Color(0xFFFF5500).copy(alpha = 0.16f),
                                                        border = BorderStroke(0.8.dp, Color(0xFFFF5500).copy(alpha = 0.55f)),
                                                    ) {
                                                        Text(
                                                            text = strings.sourceSoundCloud,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFFFF5500),
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                }
                                                if (LocalIsFckCensorTrack.current(track.id)) {
                                                    FckCensorBadge(compact = true)
                                                }
                                                GlassCircleButton(
                                                    onClick = {
                                                        hideKeyboard()
                                                        onStartWaveByTrack(track)
                                                    },
                                                    size = 38.dp,
                                                    tint = colorScheme.primary,
                                                    useContentBackdrop = false,
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.GraphicEq,
                                                        contentDescription = strings.waveByTrackDesc,
                                                        tint = androidx.compose.ui.graphics.lerp(colorScheme.onSurface, colorScheme.primary, 0.45f),
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                                GlassCircleButton(
                                                    onClick = { onToggleLikeTrack(track) },
                                                    size = 38.dp,
                                                    tint = if (isLiked) LikedPink else colorScheme.primary,
                                                    useContentBackdrop = false,
                                                ) {
                                                    Icon(
                                                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                        contentDescription = if (isLiked) strings.unlikeDesc else strings.likeDesc,
                                                        tint = if (isLiked) LikedPink else colorScheme.onSurfaceVariant,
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

                    if (results.albums.isNotEmpty()) {
                        item(contentType = "albumsSection") {
                            Text(
                                text = strings.albumsCaps,
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                        modifier = Modifier.width(148.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (results.playlists.isNotEmpty()) {
                        item(contentType = "playlistsSection") {
                            Text(
                                text = strings.playlistsCaps,
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                        modifier = Modifier.width(148.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (!isSearching && results.tracks.isEmpty() && results.albums.isEmpty() && results.playlists.isEmpty() && results.artists.isEmpty()) {
                        item(contentType = "emptyState") {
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
                        item(contentType = "bottomSpacer") { Spacer(modifier = Modifier.height(18.dp)) }
                    }
                    }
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
                    blurRadius = 12.dp,
                    explicitBackdrop = searchScrollBackdrop,
                    backdropMinIntervalMs = 50L,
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
                            blurRadius = 12.dp,
                            refractionThickness = 16.dp,
                            dispersion = 4.4f,
                            shapeOverride = CircleShape,
                            explicitBackdrop = searchScrollBackdrop,
                            backdropMinIntervalMs = 50L,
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
                                ),
                                cursorBrush = SolidColor(colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        hideKeyboard()
                                        val trimmed = query.trim()
                                        if (trimmed.length >= 2) {
                                            onSearch(trimmed, selectedType, sourceFilter)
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
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.onSurface.copy(alpha = 0.08f))
                                    .clickable { query = "" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.clear,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            val filters = remember(strings) {
                listOf(
                    "all" to strings.filterAll,
                    "track" to strings.filterTracks,
                    "artist" to strings.filterArtists,
                    "album" to strings.filterAlbums,
                    "playlist" to strings.filterPlaylists,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (hasYandexAuth) {
                    SourceFilterMenuButton(
                        selectedFilter = sourceFilter,
                        onSelectFilter = onSelectSourceFilter,
                        explicitBackdrop = searchScrollBackdrop,
                    )
                }
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filters, key = { it.first }, contentType = { "filterChip" }) { (key, label) ->
                        val selected = selectedType == key
                        Box(
                            modifier = Modifier
                                .height(28.dp)
                                .liquidGlass(
                                    cornerRadius = 14.dp,
                                    isDark = deckColors.isDark,
                                    tint = if (selected) colorScheme.primary else Color.Transparent,
                                    strong = selected,
                                    blurRadius = 10.dp,
                                    refractionThickness = 11.dp,
                                    dispersion = 3.6f,
                                    shapeOverride = CircleShape,
                                    explicitBackdrop = searchScrollBackdrop,
                                    backdropMinIntervalMs = 60L,
                                )
                                .then(
                                    if (selected) {
                                        Modifier.border(0.85.dp, colorScheme.primary.copy(alpha = 0.78f), CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(role = Role.Tab) { selectedType = key }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) colorScheme.primary else colorScheme.onSurface,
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
