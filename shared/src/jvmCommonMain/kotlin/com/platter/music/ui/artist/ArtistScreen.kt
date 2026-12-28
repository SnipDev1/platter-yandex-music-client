package com.platter.music.ui.artist

import coil3.compose.AsyncImage
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.platter.music.data.api.ArtistPageData
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.Track
import com.platter.music.ui.collection.AllAlbumsSheet
import com.platter.music.ui.collection.AllAlbumsSheetRequest
import com.platter.music.ui.collection.LocalOpenAllAlbumsSheet
import com.platter.music.ui.collection.SharedPullToOpenAlbumsSection
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.player.QueueTrackRowCard
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.components.PlatterMotion
import com.platter.music.ui.components.platterJellyOverscroll
import com.platter.music.ui.components.rememberPlatterFlingBehavior
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassSurface
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    backEnabled: Boolean = true,
    fallbackArtistId: Long = 0L,
) {
    PlatformBackHandler(enabled = backEnabled, onBack = onBack)

    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val animationsActive = LocalPlatterAnimationsActive.current
    val density = LocalDensity.current
    var showAllAlbumsSheet by remember { mutableStateOf(false) }
    var showSimilarRoulette by remember(pageData?.artistId) { mutableStateOf(false) }
    val heroAvatarBoundsRef = remember { arrayOfNulls<Rect>(1) }
    var artistHostOrigin by remember { mutableStateOf(Offset.Zero) }
    val displayTitle = pageData?.name ?: artistName
    val similar = pageData?.similarArtists.orEmpty()
    val orbitPhaseDegState = remember(similar) { mutableFloatStateOf(0f) }
    var capturedOrbitPhaseDeg by remember { mutableFloatStateOf(0f) }
    val avatarUrl = remember(pageData?.coverUri) {
        com.platter.music.domain.model.formatYandexCoverUrl(pageData?.coverUri, 300)
    }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    val heroNameBottomInItemPxRef = remember { floatArrayOf(0f) }
    val headerCutoffPx = with(density) { (-8).dp.toPx() }
    val singleRowShape = remember { RoundedCornerShape(22.dp) }
    val topRowShape = remember { RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp) }
    val bottomRowShape = remember { RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp) }
    val latestTracks by androidx.compose.runtime.rememberUpdatedState(tracks)
    val stableOnSelect: (Int, Track) -> Unit = remember(onPlayTrack) {
        { i, _ -> onPlayTrack(i, latestTracks) }
    }
    val stableOnLongPress: (Int, Track) -> Unit = remember(onLongPressTrack) {
        { _, t -> onLongPressTrack(t) }
    }
    val stableOnDragStart: ((Track, Offset) -> Unit)? = remember(onDragTracksToQueueStart) {
        onDragTracksToQueueStart?.let { cb -> { tr, pos -> cb(listOf(tr), pos) } }
    }
    val stableOnDragEnd: ((Track, Offset) -> Unit)? = remember(onDragTracksToQueueEnd) {
        onDragTracksToQueueEnd?.let { cb -> { tr, pos -> cb(listOf(tr), pos) } }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                if (artistHostOrigin != pos) artistHostOrigin = pos
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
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
                    flingBehavior = rememberPlatterFlingBehavior(),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 900.dp)
                        .platterJellyOverscroll(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = statusTop + 64.dp,
                        end = 16.dp,
                        bottom = navBottom + 20.dp + bottomContentPadding,
                    ),
                ) {
            // Centered Artist Hero (avatar with orbiting similar-artist planets -> name -> Wave + Like)
            item(key = "artistHero", contentType = "artistHero") {
                val isHeroVisible by remember(listState) {
                    derivedStateOf { listState.firstVisibleItemIndex == 0 }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ArtistOrbitalHeroAvatar(
                        avatarUrl = avatarUrl,
                        displayTitle = displayTitle,
                        similarArtists = similar,
                        orbitPhaseDegState = orbitPhaseDegState,
                        animationsActive = animationsActive && !showSimilarRoulette && isHeroVisible,
                        isScrollingProvider = { listState.isScrollInProgress },
                        hideHeroAvatar = showSimilarRoulette,
                        onAvatarBoundsChanged = { heroAvatarBoundsRef[0] = it },
                        onOpenRoulette = {
                            if (similar.isNotEmpty()) {
                                capturedOrbitPhaseDeg = orbitPhaseDegState.floatValue
                                showSimilarRoulette = true
                            }
                        },
                    )

                    Spacer(modifier = Modifier.height(10.dp))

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
                                heroNameBottomInItemPxRef[0] = coords.positionInParent().y + coords.size.height
                            },
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val artistId = pageData?.artistId ?: fallbackArtistId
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
                            tint = if (isArtistLiked) LikedPink else colorScheme.primary,
                            strong = true,
                        ) {
                            Icon(
                                imageVector = if (isArtistLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = strings.artistLikeDesc,
                                tint = if (isArtistLiked) LikedPink else colorScheme.primary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            // Albums & Singles (unified pull-from-left shelf, no List button)
            val albums = pageData?.albums.orEmpty()
            if (albums.isNotEmpty()) {
                item(key = "artistAlbumsRow", contentType = "artistAlbumsRow") {
                    val openAllAlbums = LocalOpenAllAlbumsSheet.current
                    SharedPullToOpenAlbumsSection(
                        title = strings.albumsAndSinglesTitle,
                        albums = albums,
                        likedAlbumIds = likedAlbumIds,
                        audioEnergyProvider = audioEnergyProvider,
                        centerTitle = true,
                        cardWidth = 152.dp,
                        onSelectAlbum = onOpenAlbum,
                        onOpenAllAlbums = {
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
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            // Tracks (architecturally unified with Playlist / RecordCrateSheet track rows & glass container)
            if (tracks.isNotEmpty()) {
                item(key = "tracksHeader", contentType = "tracksHeader") {
                    Text(
                        text = strings.tracksTitle,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                    )
                }

                val cardFill = if (deckColors.isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.42f)
                val dividerColor = colorScheme.outlineVariant.copy(alpha = 0.22f)
                itemsIndexed(tracks, key = { idx, t -> "${t.id}_$idx" }, contentType = { _, _ -> "artistTrackRow" }) { idx, track ->
                    val isCurrent = track.id == activeTrackId
                    val isLiked = likedTrackIds.contains(track.id)
                    val isOffline = offlineTrackIds.contains(track.id)
                    val isPersonalTop = personalTopTrackIds.contains(track.id)
                    val allTimePlays = listeningStats.countFor(track.id, PlayStatsPeriod.ALL_TIME, 0)
                    val rowShape = when {
                        tracks.size == 1 -> singleRowShape
                        idx == 0 -> topRowShape
                        idx == tracks.lastIndex -> bottomRowShape
                        else -> androidx.compose.ui.graphics.RectangleShape
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (rowShape === androidx.compose.ui.graphics.RectangleShape) {
                                    Modifier.background(cardFill)
                                } else {
                                    Modifier.clip(rowShape).background(cardFill)
                                },
                            ),
                    ) {
                        QueueTrackRowCard(
                            idx = idx,
                            track = track,
                            isCurrent = isCurrent,
                            isLiked = isLiked,
                            isSelected = false,
                            isOffline = isOffline,
                            isPersonalTop = isPersonalTop,
                            isQueueMode = false,
                            isDragging = false,
                            allTimePlays = allTimePlays,
                            hapticsEnabled = hapticsEnabled,
                            showReorderHandle = false,
                            dragInteractionActive = false,
                            marqueeActive = isCurrent && animationsActive,
                            onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                            onOpenTrackStats = onOpenTrackStats,
                            onSelect = stableOnSelect,
                            onLongPress = stableOnLongPress,
                            onToggleLike = onToggleLikeTrack,
                            onDragToQueueStart = stableOnDragStart,
                            onDragToQueueMove = onDragTracksToQueueMove,
                            onDragToQueueEnd = stableOnDragEnd,
                            onDragToQueueCancel = onDragTracksToQueueCancel,
                        )
                        if (idx < tracks.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = dividerColor,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                }

                if (hasMoreTracks) {
                    item(key = "loadMoreTracks", contentType = "loadMoreTracks") {
                        Spacer(modifier = Modifier.height(12.dp))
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

            item(key = "bottomSpacer", contentType = "bottomSpacer") { Spacer(modifier = Modifier.height(24.dp)) }
        }
            com.platter.music.platform.PlatformVerticalScrollbar(
                listState = listState,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(end = 2.dp, top = statusTop + 60.dp, bottom = navBottom + bottomContentPadding),
            )
            }
        }

        // Floating circular Back orb + isolated Artist Name capsule so scroll threshold never recomposes LazyColumn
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
                size = 44.dp,
                tint = colorScheme.primary,
                blurRadius = 0.dp,
                useContentBackdrop = false,
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = strings.back,
                    tint = androidx.compose.ui.graphics.lerp(colorScheme.onBackground, colorScheme.primary, 0.28f),
                    modifier = Modifier.size(21.dp),
                )
            }

            ArtistFloatingTitleBar(
                listState = listState,
                displayTitle = displayTitle,
                hasContent = !(isLoading && pageData == null && tracks.isEmpty()),
                heroNameBottomInItemPxRef = heroNameBottomInItemPxRef,
                headerCutoffPx = headerCutoffPx,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }

    if (showSimilarRoulette && similar.isNotEmpty()) {
        ArtistSimilarRouletteOverlay(
            centerArtistTitle = displayTitle,
            centerAvatarUrl = avatarUrl,
            similarArtists = similar,
            hostOriginInRoot = artistHostOrigin,
            startOrbitPhaseDeg = capturedOrbitPhaseDeg,
            startAvatarBounds = heroAvatarBoundsRef[0],
            onSelectArtist = { aid, name ->
                showSimilarRoulette = false
                onOpenArtist(aid, name)
            },
            onDismiss = { showSimilarRoulette = false },
            modifier = Modifier.zIndex(25f),
        )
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
            useContentBackdrop = false,
        )
    }
}

@Composable
private fun ArtistFloatingTitleBar(
    listState: androidx.compose.foundation.lazy.LazyListState,
    displayTitle: String,
    hasContent: Boolean,
    heroNameBottomInItemPxRef: FloatArray,
    headerCutoffPx: Float,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val showFloatingTitle by remember(listState, hasContent, headerCutoffPx) {
        derivedStateOf {
            if (!hasContent) {
                false
            } else {
                val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
                when {
                    first == null -> false
                    first.index > 0 -> true
                    heroNameBottomInItemPxRef[0] <= 0f -> false
                    else -> (first.offset + heroNameBottomInItemPxRef[0]) <= headerCutoffPx
                }
            }
        }
    }
    AnimatedVisibility(
        visible = showFloatingTitle,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f),
        exit = fadeOut(tween(140)),
        modifier = modifier,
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
                    tint = colorScheme.primary,
                    blurRadius = 0.dp,
                    useContentBackdrop = false,
                    refractionThickness = 16.dp,
                    dispersion = 4.4f,
                    shapeOverride = CircleShape,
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

@Composable
private fun ArtistOrbitalHeroAvatar(
    avatarUrl: String?,
    displayTitle: String,
    similarArtists: List<Crate>,
    orbitPhaseDegState: MutableFloatState,
    animationsActive: Boolean,
    isScrollingProvider: () -> Boolean = { false },
    hideHeroAvatar: Boolean = false,
    onAvatarBoundsChanged: (Rect) -> Unit = {},
    onOpenRoulette: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val density = LocalDensity.current
    val orbiting = remember(similarArtists) { similarArtists.take(6) }

    LaunchedEffect(orbiting, animationsActive) {
        if (orbiting.isEmpty() || !animationsActive) return@LaunchedEffect
        var lastNs = 0L
        while (isActive) {
            withFrameNanos { frameNs ->
                if (isScrollingProvider()) {
                    lastNs = frameNs
                    return@withFrameNanos
                }
                if (lastNs != 0L && (frameNs - lastNs) < 33_000_000L) return@withFrameNanos
                if (lastNs != 0L) {
                    val dtSec = ((frameNs - lastNs).coerceIn(0L, 64_000_000L)) / 1_000_000_000f
                    orbitPhaseDegState.floatValue = (orbitPhaseDegState.floatValue + 18f * dtSec) % 360f
                }
                lastNs = frameNs
            }
        }
    }

    val rxPx = with(density) { 80.dp.toPx() }
    val ryPx = with(density) { 18.dp.toPx() }
    val orbitCenterOffsetYPx = with(density) { 30.dp.toPx() }

    Box(
        modifier = Modifier
            .width(216.dp)
            .height(150.dp),
        contentAlignment = Alignment.Center,
    ) {
        val count = orbiting.size
        orbiting.forEachIndexed { idx, art ->
            key(art.id) {
                val planetUrl = remember(art.coverUri) { art.coverUrl(100) }
                val angleOffsetDeg = idx * (360f / count)
                val borderColor = Color.White.copy(alpha = if (deckColors.isDark) 0.28f else 0.74f)
                val isFront by remember(angleOffsetDeg) {
                    derivedStateOf {
                        sin((orbitPhaseDegState.floatValue + angleOffsetDeg) * PI.toFloat() / 180f) > 0f
                    }
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .zIndex(if (isFront) 1f else -1f)
                        .graphicsLayer {
                            val rad = (orbitPhaseDegState.floatValue + angleOffsetDeg) * PI.toFloat() / 180f
                            val sinA = sin(rad)
                            val cosA = cos(rad)
                            val depth = ((sinA + 1f) * 0.5f).coerceIn(0f, 1f)
                            val scale = 0.78f + 0.28f * depth
                            translationX = cosA * rxPx
                            translationY = orbitCenterOffsetYPx + sinA * ryPx
                            scaleX = scale
                            scaleY = scale
                            alpha = if (hideHeroAvatar) 0f else (0.58f + 0.42f * depth)
                        }
                        .clip(CircleShape)
                        .background(colorScheme.surfaceVariant)
                        .border(0.9.dp, borderColor, CircleShape)
                        .clickable(enabled = !hideHeroAvatar) { onOpenRoulette() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (planetUrl != null) {
                        AsyncImage(
                            model = planetUrl,
                            contentDescription = art.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        Surface(
            onClick = { if (!hideHeroAvatar) onOpenRoulette() },
            shape = CircleShape,
            color = colorScheme.surfaceVariant,
            border = BorderStroke(1.3.dp, colorScheme.primary.copy(alpha = if (orbiting.isNotEmpty()) 0.62f else 0.45f)),
            shadowElevation = 0.dp,
            modifier = Modifier
                .zIndex(0f)
                .size(112.dp)
                .onGloballyPositioned { coords ->
                    if (!hideHeroAvatar) {
                        onAvatarBoundsChanged(coords.boundsInRoot())
                    }
                }
                .graphicsLayer {
                    alpha = if (hideHeroAvatar) 0f else 1f
                },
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
    }
}

private fun computeRouletteSlotIndices(totalCount: Int, orbitingCount: Int): IntArray {
    if (totalCount <= 0) return IntArray(0)
    val clampedOrbit = orbitingCount.coerceIn(0, totalCount)
    val slots = IntArray(totalCount)
    val used = BooleanArray(totalCount)
    for (i in 0 until clampedOrbit) {
        var slot = (i * totalCount) / clampedOrbit
        while (used[slot]) {
            slot = (slot + 1) % totalCount
        }
        slots[i] = slot
        used[slot] = true
    }
    var nextSlot = 0
    for (i in clampedOrbit until totalCount) {
        while (used[nextSlot]) nextSlot++
        slots[i] = nextSlot
        used[nextSlot] = true
    }
    return slots
}

@Composable
private fun ArtistSimilarRouletteOverlay(
    centerArtistTitle: String,
    centerAvatarUrl: String?,
    similarArtists: List<Crate>,
    hostOriginInRoot: Offset,
    startOrbitPhaseDeg: Float,
    startAvatarBounds: Rect? = null,
    onSelectArtist: (Long, String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val wheelNodes = remember(similarArtists) { similarArtists.take(12) }
    val orbitingCount = remember(wheelNodes.size) { minOf(6, wheelNodes.size) }
    val slotIndices = remember(wheelNodes.size, orbitingCount) {
        computeRouletteSlotIndices(wheelNodes.size, orbitingCount)
    }
    val expandAnim = remember { Animatable(0f) }
    val wheelRotationDeg = remember { mutableFloatStateOf(0f) }
    var wheelVelocityDegPerSec by remember { mutableFloatStateOf(7.5f) }
    var lastSpinSign by remember { mutableFloatStateOf(1f) }
    var isUserDragging by remember { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }
    val animationsActive = LocalPlatterAnimationsActive.current

    val triggerDismiss: () -> Unit = {
        if (!isExiting) {
            isExiting = true
            scope.launch {
                expandAnim.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
                onDismiss()
            }
        }
    }

    PlatformBackHandler(onBack = triggerDismiss)
    LaunchedEffect(Unit) {
        expandAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 240f),
        )
    }
    LaunchedEffect(isExiting, animationsActive) {
        if (isExiting || !animationsActive) return@LaunchedEffect
        var lastNs = 0L
        while (isActive && !isExiting) {
            withFrameNanos { frameNs ->
                if (lastNs != 0L && (frameNs - lastNs) < 16_000_000L) return@withFrameNanos
                if (lastNs != 0L && !isUserDragging && expandAnim.value > 0.05f) {
                    val dtSec = ((frameNs - lastNs).coerceIn(0L, 64_000_000L)) / 1_000_000_000f
                    val vel = wheelVelocityDegPerSec
                    wheelVelocityDegPerSec = stepRouletteInertiaVelocity(
                        currentVelDegPerSec = vel,
                        targetAmbientDegPerSec = 7.5f * lastSpinSign,
                        dtSec = dtSec,
                    )
                    wheelRotationDeg.floatValue = (wheelRotationDeg.floatValue + vel * dtSec) % 360f
                }
                lastNs = frameNs
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val baseScrim = glassSheetScrimColor(deckColors.isDark)
        val centerOffset = remember(maxWidth, maxHeight, density) {
            with(density) { Offset(maxWidth.toPx() * 0.5f, maxHeight.toPx() * 0.5f) }
        }
        val startDelta = remember(startAvatarBounds, hostOriginInRoot, centerOffset) {
            val overlayCenterInRoot = hostOriginInRoot + centerOffset
            startAvatarBounds?.let { it.center - overlayCenterInRoot } ?: Offset.Zero
        }
        val startAvatarScale = remember(startAvatarBounds, density) {
            val targetPx = with(density) { 106.dp.toPx() }
            startAvatarBounds?.width?.takeIf { it > 1f }?.let { (it / targetPx).coerceIn(0.65f, 1.35f) }
                ?: (112f / 106f)
        }
        val rxPx = with(density) { 80.dp.toPx() }
        val ryPx = with(density) { 18.dp.toPx() }
        val orbitOffsetYPx = with(density) { 30.dp.toPx() }
        val planetSizePx = with(density) { 26.dp.toPx() }
        val heroCenterRadiusPx = with(density) { 54.dp.toPx() }
        val nodeSizeDp = if (wheelNodes.size > 8) 48.dp else 56.dp
        val nodeSizePx = with(density) { nodeSizeDp.toPx() }
        val nodeHitRadiusPx = nodeSizePx * 0.5f + with(density) { 14.dp.toPx() }
        val ringRadiusPx = remember(maxWidth, maxHeight, density) {
            with(density) { (minOf(maxWidth, maxHeight) * 0.34f).coerceIn(108.dp, 160.dp).toPx() }
        }
        val labelOffsetYPx = with(density) { (nodeSizeDp * 0.5f + 13.dp).toPx() }
        val count = wheelNodes.size.coerceAtLeast(1)

        fun computeNodePose(idx: Int, p: Float, wheelRotDeg: Float): Triple<Float, Float, Float> {
            val slotDeg = startOrbitPhaseDeg + slotIndices[idx] * (360f / count) + wheelRotDeg
            val targetRad = slotDeg * PI.toFloat() / 180f
            val targetX = cos(targetRad) * ringRadiusPx
            val targetY = sin(targetRad) * ringRadiusPx
            return if (idx < orbitingCount) {
                val rad0 = (startOrbitPhaseDeg + idx * (360f / orbitingCount)) * PI.toFloat() / 180f
                val sin0 = sin(rad0)
                val cos0 = cos(rad0)
                val depth = ((sin0 + 1f) * 0.5f).coerceIn(0f, 1f)
                val startX = startDelta.x + cos0 * rxPx
                val startY = startDelta.y + orbitOffsetYPx + sin0 * ryPx
                val startScale = (planetSizePx / nodeSizePx) * (0.78f + 0.28f * depth)
                Triple(
                    startX + (targetX - startX) * p,
                    startY + (targetY - startY) * p,
                    startScale + (1f - startScale) * p,
                )
            } else {
                val startX = startDelta.x
                val startY = startDelta.y
                Triple(
                    startX + (targetX - startX) * p,
                    startY + (targetY - startY) * p,
                    0.32f + 0.68f * p,
                )
            }
        }

        // Frosted scrim + orbital halo rings drawn on GPU Canvas (zero per-frame relayout)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val p = expandAnim.value.coerceIn(0f, 1f)
                    if (p <= 0.002f) return@drawBehind
                    drawRect(baseScrim.copy(alpha = (baseScrim.alpha * 1.18f).coerceAtMost(0.84f) * p))
                    val c = Offset(size.width * 0.5f, size.height * 0.5f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to colorScheme.primary.copy(alpha = (if (deckColors.isDark) 0.16f else 0.12f) * p),
                            0.6f to colorScheme.primary.copy(alpha = 0.04f * p),
                            1.0f to Color.Transparent,
                            center = c,
                            radius = ringRadiusPx * 1.32f,
                        ),
                        radius = ringRadiusPx * 1.32f,
                        center = c,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = (if (deckColors.isDark) 0.14f else 0.44f) * p),
                        radius = ringRadiusPx * (0.45f + 0.55f * p),
                        center = c,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                .pointerInput(centerOffset, wheelNodes) {
                    val touchSlopPx = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        var dragged = false
                        var lastAngleDeg = (atan2(
                            (downPos.y - centerOffset.y).toDouble(),
                            (downPos.x - centerOffset.x).toDouble(),
                        ) * 180.0 / PI).toFloat()
                        var lastMoveUptimeMs = down.uptimeMillis
                        var dragVelDegPerSec = 0f

                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    if (dragged) {
                                        val idleMs = change.uptimeMillis - lastMoveUptimeMs
                                        if (idleMs <= 90L && abs(dragVelDegPerSec) > 15f) {
                                            wheelVelocityDegPerSec = dragVelDegPerSec.coerceIn(-720f, 720f)
                                            lastSpinSign = if (dragVelDegPerSec >= 0f) 1f else -1f
                                        }
                                    } else if (!isExiting) {
                                        val tapOffsetFromCenter = downPos - centerOffset
                                        if (hypot(tapOffsetFromCenter.x, tapOffsetFromCenter.y) <= heroCenterRadiusPx) {
                                            triggerDismiss()
                                        } else {
                                            val p = expandAnim.value.coerceIn(0f, 1f)
                                            val rot = wheelRotationDeg.floatValue
                                            var hitArtist: Crate? = null
                                            for (i in wheelNodes.indices) {
                                                val (nx, ny, _) = computeNodePose(i, p, rot)
                                                if (hypot(tapOffsetFromCenter.x - nx, tapOffsetFromCenter.y - ny) <= nodeHitRadiusPx) {
                                                    hitArtist = wheelNodes[i]
                                                    break
                                                }
                                            }
                                            val id = hitArtist?.ownerUid
                                            if (id != null) {
                                                onSelectArtist(id, hitArtist.title)
                                            } else {
                                                triggerDismiss()
                                            }
                                        }
                                    }
                                    break
                                }
                                val movedDist = hypot(change.position.x - downPos.x, change.position.y - downPos.y)
                                if (!dragged && movedDist > touchSlopPx) {
                                    dragged = true
                                    isUserDragging = true
                                    lastMoveUptimeMs = change.uptimeMillis
                                }
                                if (dragged) {
                                    val deltaPos = change.positionChange()
                                    if (deltaPos != Offset.Zero) {
                                        val curDeg = (atan2(
                                            (change.position.y - centerOffset.y).toDouble(),
                                            (change.position.x - centerOffset.x).toDouble(),
                                        ) * 180.0 / PI).toFloat()
                                        var delta = curDeg - lastAngleDeg
                                        if (delta > 180f) delta -= 360f
                                        if (delta < -180f) delta += 360f
                                        val dtSec = ((change.uptimeMillis - lastMoveUptimeMs).coerceAtLeast(1L)) / 1000f
                                        val instVel = (delta / dtSec).coerceIn(-720f, 720f)
                                        dragVelDegPerSec = if (dragVelDegPerSec == 0f) instVel else dragVelDegPerSec * 0.55f + instVel * 0.45f
                                        lastMoveUptimeMs = change.uptimeMillis
                                        lastAngleDeg = curDeg
                                        change.consume()
                                        wheelRotationDeg.floatValue = (wheelRotationDeg.floatValue + delta) % 360f
                                    }
                                }
                            }
                        } finally {
                            isUserDragging = false
                        }
                    }
                },
        )

        val borderRimColor = Color.White.copy(alpha = if (deckColors.isDark) 0.24f else 0.72f)
        val labelBgColor = Color.White.copy(alpha = if (deckColors.isDark) 0.10f else 0.56f)
        val labelBorderColor = Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.62f)

        wheelNodes.forEachIndexed { idx, art ->
            val nodeUrl = art.coverUrl(200)
            val isOrbital = idx < orbitingCount
            Box(
                modifier = Modifier
                    .size(nodeSizeDp)
                    .graphicsLayer {
                        val p = expandAnim.value.coerceIn(0f, 1f)
                        val (nx, ny, ns) = computeNodePose(idx, p, wheelRotationDeg.floatValue)
                        translationX = nx
                        translationY = ny
                        scaleX = ns
                        scaleY = ns
                        alpha = if (isOrbital) {
                            1f
                        } else {
                            ((p - 0.14f) / 0.56f).coerceIn(0f, 1f)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(colorScheme.surfaceVariant)
                        .border(0.9.dp, borderRimColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (nodeUrl != null) {
                        AsyncImage(
                            model = nodeUrl,
                            contentDescription = art.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .requiredWidthIn(min = 52.dp, max = 92.dp)
                        .graphicsLayer {
                            val p = expandAnim.value.coerceIn(0f, 1f)
                            translationY = labelOffsetYPx
                            alpha = ((p - 0.42f) / 0.42f).coerceIn(0f, 1f)
                        }
                        .clip(CircleShape)
                        .background(labelBgColor)
                        .border(0.75.dp, labelBorderColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = art.title,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }

        // Hero avatar flowing directly from its header position into center (and back on tap)
        Box(
            modifier = Modifier
                .size(106.dp)
                .graphicsLayer {
                    val p = expandAnim.value.coerceIn(0f, 1f)
                    translationX = startDelta.x * (1f - p)
                    translationY = startDelta.y * (1f - p)
                    val s = startAvatarScale + (1f - startAvatarScale) * p
                    scaleX = s
                    scaleY = s
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(colorScheme.surfaceVariant)
                    .border(
                        1.2.dp,
                        Color.White.copy(alpha = if (deckColors.isDark) 0.28f else 0.78f),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (centerAvatarUrl != null) {
                    AsyncImage(
                        model = centerAvatarUrl,
                        contentDescription = centerArtistTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .requiredWidthIn(max = 180.dp)
                    .graphicsLayer {
                        val p = expandAnim.value.coerceIn(0f, 1f)
                        translationY = with(density) { 68.dp.toPx() }
                        alpha = ((p - 0.48f) / 0.38f).coerceIn(0f, 1f)
                    }
                    .liquidGlassSurface(
                        shape = CircleShape,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary,
                        strong = true,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = centerArtistTitle,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        }
    }
}

internal fun stepRouletteInertiaVelocity(
    currentVelDegPerSec: Float,
    targetAmbientDegPerSec: Float,
    dtSec: Float,
    dampingPerSec: Float = 2.2f,
): Float {
    val factor = exp(-dampingPerSec.coerceAtLeast(0f) * dtSec.coerceAtLeast(0f))
    return targetAmbientDegPerSec + (currentVelDegPerSec - targetAmbientDegPerSec) * factor
}
