package com.platter.music.ui.artist

import coil3.compose.AsyncImage
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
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
import com.platter.music.ui.theme.LocalGlassBgBackdrop
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassBackdropSource
import com.platter.music.ui.theme.rememberLiquidGlassBackdrop
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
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
) {
    PlatformBackHandler(onBack = onBack)

    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val animationsActive = LocalPlatterAnimationsActive.current
    val density = LocalDensity.current
    var showAllAlbumsSheet by remember { mutableStateOf(false) }
    var showSimilarRoulette by remember(pageData?.artistId) { mutableStateOf(false) }
    var heroAvatarBounds by remember { mutableStateOf<Rect?>(null) }
    val displayTitle = pageData?.name ?: artistName
    val similar = pageData?.similarArtists.orEmpty()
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
                ) {
            // Centered Artist Hero (avatar with orbiting similar-artist planets -> name -> Wave + Like)
            item(key = "artistHero", contentType = "artistHero") {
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
                        animationsActive = animationsActive && !showSimilarRoulette,
                        hideHeroAvatar = showSimilarRoulette,
                        onAvatarBoundsChanged = { heroAvatarBounds = it },
                        onOpenRoulette = {
                            if (similar.isNotEmpty()) {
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
                item(contentType = "artistAlbumsRow") {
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
                item(contentType = "tracksHeader") {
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

                itemsIndexed(tracks, key = { idx, t -> "${t.id}_$idx" }, contentType = { _, _ -> "artistTrackRow" }) { idx, track ->
                    val isCurrent = track.id == activeTrackId
                    val isLiked = likedTrackIds.contains(track.id)
                    val isOffline = offlineTrackIds.contains(track.id)
                    val isPersonalTop = personalTopTrackIds.contains(track.id)
                    val allTimePlays = listeningStats.countFor(track.id, PlayStatsPeriod.ALL_TIME, track.playCount)
                    val marqueeActive = animationsActive && !isListScrolling
                    val rowShape = when {
                        tracks.size == 1 -> RoundedCornerShape(22.dp)
                        idx == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
                        idx == tracks.lastIndex -> RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)
                        else -> RoundedCornerShape(0.dp)
                    }
                    val cardFill = if (deckColors.isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.38f)
                    val glassRim = Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.50f)
                    Surface(
                        shape = rowShape,
                        color = cardFill,
                        border = BorderStroke(0.6.dp, glassRim),
                        shadowElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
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
                                marqueeActive = marqueeActive,
                                onCyclePlayStatsPeriod = onCyclePlayStatsPeriod,
                                onOpenTrackStats = onOpenTrackStats,
                                onSelect = { i, _ -> onPlayTrack(i, tracks) },
                                onLongPress = { _, t -> onLongPressTrack(t) },
                                onToggleLike = onToggleLikeTrack,
                                onDragToQueueStart = onDragTracksToQueueStart?.let { cb -> { tr, pos -> cb(listOf(tr), pos) } },
                                onDragToQueueMove = onDragTracksToQueueMove,
                                onDragToQueueEnd = onDragTracksToQueueEnd?.let { cb -> { tr, pos -> cb(listOf(tr), pos) } },
                                onDragToQueueCancel = onDragTracksToQueueCancel,
                            )
                            if (idx < tracks.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = colorScheme.outlineVariant.copy(alpha = 0.22f),
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                }

                if (hasMoreTracks) {
                    item(contentType = "loadMoreTracks") {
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
                size = 44.dp,
                tint = colorScheme.primary,
                blurRadius = 12.dp,
                explicitBackdrop = artistScrollBackdrop,
                backdropMinIntervalMs = 50L,
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = strings.back,
                    tint = androidx.compose.ui.graphics.lerp(colorScheme.onBackground, colorScheme.primary, 0.28f),
                    modifier = Modifier.size(21.dp),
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
                            tint = colorScheme.primary,
                            blurRadius = 12.dp,
                            refractionThickness = 16.dp,
                            dispersion = 4.4f,
                            shapeOverride = CircleShape,
                            explicitBackdrop = artistScrollBackdrop,
                            backdropMinIntervalMs = 50L,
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

    if (showSimilarRoulette && similar.isNotEmpty()) {
        ArtistSimilarRouletteOverlay(
            centerArtistTitle = displayTitle,
            centerAvatarUrl = avatarUrl,
            similarArtists = similar,
            startAvatarBounds = heroAvatarBounds,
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
        )
    }
}

@Composable
private fun ArtistOrbitalHeroAvatar(
    avatarUrl: String?,
    displayTitle: String,
    similarArtists: List<Crate>,
    animationsActive: Boolean,
    hideHeroAvatar: Boolean = false,
    onAvatarBoundsChanged: (Rect) -> Unit = {},
    onOpenRoulette: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val density = LocalDensity.current
    val orbiting = remember(similarArtists) { similarArtists.take(6) }
    var orbitPhaseDeg by remember(orbiting) { mutableFloatStateOf(0f) }
    val orbitalVisibility by animateFloatAsState(
        targetValue = if (hideHeroAvatar) 0f else 1f,
        animationSpec = tween(durationMillis = 180),
        label = "orbitalVisibility",
    )

    LaunchedEffect(orbiting, animationsActive) {
        if (orbiting.isEmpty() || !animationsActive) return@LaunchedEffect
        var lastNs = 0L
        while (isActive) {
            withFrameNanos { frameNs ->
                if (lastNs != 0L) {
                    val dtSec = ((frameNs - lastNs).coerceIn(0L, 64_000_000L)) / 1_000_000_000f
                    orbitPhaseDeg = (orbitPhaseDeg + 18f * dtSec) % 360f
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
        @Composable
        fun drawPlanetNodes(frontPass: Boolean) {
            val count = orbiting.size
            if (count == 0) return
            orbiting.forEachIndexed { idx, art ->
                val rad = (orbitPhaseDeg + idx * (360f / count)) * PI.toFloat() / 180f
                val sinA = sin(rad)
                val isFront = sinA > 0f
                if (isFront != frontPass) return@forEachIndexed
                val cosA = cos(rad)
                val depth = ((sinA + 1f) * 0.5f).coerceIn(0f, 1f)
                val scale = 0.78f + 0.28f * depth
                val planetAlpha = 0.58f + 0.42f * depth
                val xPx = cosA * rxPx
                val yPx = orbitCenterOffsetYPx + sinA * ryPx
                val planetUrl = art.coverUrl(120)
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .graphicsLayer {
                            translationX = xPx
                            translationY = yPx
                            scaleX = scale
                            scaleY = scale
                            alpha = planetAlpha * orbitalVisibility
                        }
                        .clip(CircleShape)
                        .background(colorScheme.surfaceVariant)
                        .border(
                            0.9.dp,
                            Color.White.copy(alpha = if (deckColors.isDark) 0.28f else 0.74f),
                            CircleShape,
                        )
                        .clickable { onOpenRoulette() },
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

        // Back orbital pass behind hero portrait
        drawPlanetNodes(frontPass = false)

        Surface(
            onClick = onOpenRoulette,
            shape = CircleShape,
            color = colorScheme.surfaceVariant,
            border = BorderStroke(1.3.dp, colorScheme.primary.copy(alpha = if (orbiting.isNotEmpty()) 0.62f else 0.45f)),
            shadowElevation = if (hideHeroAvatar) 0.dp else 6.dp,
            modifier = Modifier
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

        // Front lower-arc orbital pass grazing below hero face
        drawPlanetNodes(frontPass = true)
    }
}

@Composable
private fun ArtistSimilarRouletteOverlay(
    centerArtistTitle: String,
    centerAvatarUrl: String?,
    similarArtists: List<Crate>,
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
    val expandAnim = remember { Animatable(0f) }
    val wheelRotationAnim = remember { Animatable(0f) }
    var isExiting by remember { mutableStateOf(false) }
    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }

    val triggerDismiss: () -> Unit = {
        if (!isExiting) {
            isExiting = true
            scope.launch {
                expandAnim.animateTo(0f, tween(250, easing = FastOutSlowInEasing))
                onDismiss()
            }
        }
    }

    PlatformBackHandler(onBack = triggerDismiss)
    LaunchedEffect(Unit) {
        expandAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.84f, stiffness = 220f),
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                if (overlayOriginInRoot != p) {
                    overlayOriginInRoot = p
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val baseScrim = glassSheetScrimColor(deckColors.isDark)
        val centerOffset = remember(maxWidth, maxHeight, density) {
            with(density) { Offset(maxWidth.toPx() * 0.5f, maxHeight.toPx() * 0.5f) }
        }
        val startDelta = remember(startAvatarBounds, overlayOriginInRoot, centerOffset) {
            val overlayCenterInRoot = overlayOriginInRoot + centerOffset
            startAvatarBounds?.let { it.center - overlayCenterInRoot } ?: Offset.Zero
        }
        val startAvatarScale = remember(startAvatarBounds, density) {
            val targetPx = with(density) { 106.dp.toPx() }
            startAvatarBounds?.width?.takeIf { it > 1f }?.let { (it / targetPx).coerceIn(0.65f, 1.35f) }
                ?: (112f / 106f)
        }
        val ringRadiusPx = remember(maxWidth, maxHeight, density) {
            with(density) { (minOf(maxWidth, maxHeight) * 0.34f).coerceIn(106.dp, 158.dp).toPx() }
        }
        val nodeSizeDp = if (wheelNodes.size > 8) 46.dp else 54.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = expandAnim.value.coerceIn(0f, 1f) }
                .background(baseScrim.copy(alpha = (baseScrim.alpha * 1.15f).coerceAtMost(0.88f)))
                .pointerInput(centerOffset) {
                    var lastAngleDeg = 0f
                    detectDragGestures(
                        onDragStart = { pos ->
                            lastAngleDeg = (atan2(
                                (pos.y - centerOffset.y).toDouble(),
                                (pos.x - centerOffset.x).toDouble(),
                            ) * 180.0 / PI).toFloat()
                        },
                        onDrag = { change, _ ->
                            val curDeg = (atan2(
                                (change.position.y - centerOffset.y).toDouble(),
                                (change.position.x - centerOffset.x).toDouble(),
                            ) * 180.0 / PI).toFloat()
                            var delta = curDeg - lastAngleDeg
                            if (delta > 180f) delta -= 360f
                            if (delta < -180f) delta += 360f
                            lastAngleDeg = curDeg
                            change.consume()
                            scope.launch {
                                wheelRotationAnim.snapTo(wheelRotationAnim.value + delta)
                            }
                        },
                    )
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = triggerDismiss,
                ),
        )

        val count = wheelNodes.size.coerceAtLeast(1)
        wheelNodes.forEachIndexed { idx, art ->
            val nodeUrl = art.coverUrl(200)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(74.dp)
                    .offset {
                        val p = expandAnim.value.coerceIn(0f, 1f)
                        val curDx = startDelta.x * (1f - p)
                        val curDy = startDelta.y * (1f - p)
                        val angleDeg = -90f + idx * (360f / count) + wheelRotationAnim.value
                        val angleRad = angleDeg * PI.toFloat() / 180f
                        IntOffset(
                            x = (curDx + cos(angleRad) * ringRadiusPx * p).roundToInt(),
                            y = (curDy + sin(angleRad) * ringRadiusPx * p).roundToInt(),
                        )
                    }
                    .graphicsLayer {
                        val p = expandAnim.value.coerceIn(0f, 1f)
                        val s = 0.28f + 0.72f * p
                        scaleX = s
                        scaleY = s
                        alpha = (p * 1.18f).coerceIn(0f, 1f)
                    }
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !isExiting) {
                        val id = art.ownerUid
                        if (id != null) {
                            onSelectArtist(id, art.title)
                        }
                    }
                    .padding(vertical = 2.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        Color.White.copy(alpha = if (deckColors.isDark) 0.28f else 0.74f),
                    ),
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(nodeSizeDp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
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
                }
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = if (deckColors.isDark) 0.55f else 0.62f),
                ) {
                    Text(
                        text = art.title,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp),
                    )
                }
            }
        }

        // Hero avatar flowing directly from its header position into center (and back on tap)
        Surface(
            onClick = triggerDismiss,
            shape = CircleShape,
            color = colorScheme.surfaceVariant,
            border = BorderStroke(1.8.dp, colorScheme.primary.copy(alpha = 0.82f)),
            shadowElevation = 10.dp,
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
        ) {
            Box(contentAlignment = Alignment.Center) {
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
        }
    }
}
