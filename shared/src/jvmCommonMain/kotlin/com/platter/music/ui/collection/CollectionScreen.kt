package com.platter.music.ui.collection

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.Computer
import com.platter.music.platform.PlatformVerticalScrollbar
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.data.api.FriendSummaryDto
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveTuning
import com.platter.music.playback.FriendsUiState
import com.platter.music.platform.LocalDesktopTitleBarInset
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.PlatterHaptic
import com.platter.music.ui.components.AllTopAlbumsSheet
import com.platter.music.ui.components.AllTopArtistsSheet
import com.platter.music.ui.components.AllTopTracksSheet
import com.platter.music.ui.components.LocalOpenTopStatsOverlay
import com.platter.music.ui.components.PlatterMotion
import com.platter.music.ui.components.SheetHandleOrDesktopClose
import com.platter.music.ui.components.TopStatsOverlayRequest
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.components.DownloadedTrayIconVector
import com.platter.music.ui.components.FriendInitialsAvatar
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.TopAlbumsSection
import com.platter.music.ui.components.TopArtistsSection
import com.platter.music.ui.components.TopTracksSection
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.medalMetallicBrush
import androidx.compose.foundation.gestures.Orientation
import com.platter.music.ui.components.platterJellyOverscroll
import com.platter.music.ui.components.rememberPlatterFlingBehavior
import com.platter.music.ui.components.rememberVerticalSheetSwipeState
import com.platter.music.ui.components.toChatAttachment
import com.platter.music.ui.components.trackTextInputFocus
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalLiquidGlassDecorator
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.PlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class AllAlbumsSheetRequest(
    val title: String,
    val albums: List<Crate>,
    val likedAlbumIds: Set<String>,
    val onSelectAlbum: (Crate) -> Unit,
)

val LocalOpenAllAlbumsSheet = compositionLocalOf<((AllAlbumsSheetRequest) -> Unit)?> { null }

@Immutable
private data class CollectionBuckets(
    val likesCrate: Crate?,
    val historyCrate: Crate?,
    val offlineCrate: Crate?,
    val smartPlaylists: List<Crate>,
    val userPlaylists: List<Crate>,
    val albums: List<Crate>,
    val artists: List<Crate>,
)

private fun partitionCollectionCrates(crates: List<Crate>): CollectionBuckets {
    var likesCrate: Crate? = null
    var historyCrate: Crate? = null
    var offlineCrate: Crate? = null
    val smartPlaylists = ArrayList<Crate>()
    val userPlaylists = ArrayList<Crate>()
    val albums = ArrayList<Crate>()
    val artists = ArrayList<Crate>()
    for (c in crates) {
        when (c.type) {
            CrateType.LIKES -> if (likesCrate == null) likesCrate = c
            CrateType.HISTORY -> if (historyCrate == null) historyCrate = c
            CrateType.OFFLINE -> if (offlineCrate == null) offlineCrate = c
            CrateType.SMART_PLAYLIST -> smartPlaylists += c
            CrateType.USER_PLAYLIST, CrateType.LOCAL_PLAYLIST -> userPlaylists += c
            CrateType.ALBUM -> albums += c
            CrateType.ARTIST -> artists += c
            else -> Unit
        }
    }
    return CollectionBuckets(
        likesCrate = likesCrate,
        historyCrate = historyCrate,
        offlineCrate = offlineCrate,
        smartPlaylists = smartPlaylists,
        userPlaylists = userPlaylists,
        albums = albums,
        artists = artists,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionScreen(
    crates: List<Crate>,
    likedAlbumIds: Set<String>,
    listeningStats: ListeningStatsSnapshot = ListeningStatsSnapshot.EMPTY,
    statsTracksById: Map<String, Track> = emptyMap(),
    topMoods: List<com.platter.music.domain.model.MoodStatEntry> = emptyList(),
    personalTopTrackIds: Set<String> = emptySet(),
    playStatsPeriod: PlayStatsPeriod = PlayStatsPeriod.YEAR,
    offlineCount: Int,
    localDeviceCount: Int,
    hasLocalPermission: Boolean,
    isWaveActive: Boolean = false,
    isWavePlaying: Boolean = false,
    activeWaveTitle: String? = null,
    waveTuning: WaveTuning = WaveTuning(),
    audioEnergyProvider: () -> Float = { 0f },
    onOpenCrate: (Crate) -> Unit,
    onPlayCrate: (Crate) -> Unit = {},
    onPlayTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    hapticsEnabled: Boolean = true,
    onLongPressTrack: ((Track) -> Unit)? = null,
    onDragTracksToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueMove: ((Offset) -> Unit)? = null,
    onDragTracksToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueCancel: (() -> Unit)? = null,
    onOpenAlbumById: (String) -> Unit = {},
    onOpenLocalDevice: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenRecap: () -> Unit = {},
    onOpenArtist: (Long, String) -> Unit = { _, _ -> },
    @Suppress("UNUSED_PARAMETER")
    onPlayMyWave: () -> Unit = {},
    onOpenWaveTuner: () -> Unit = {},
    hideWaveCapsule: Boolean = false,
    waveOpenFractionProvider: () -> Float = { 0f },
    onWaveCapsuleBoundsChanged: ((Rect) -> Unit)? = null,
    onCreatePlaylist: (String) -> Unit,
    onCreateLocalPlaylist: (String) -> Unit = onCreatePlaylist,
    onRenamePlaylist: (Crate, String) -> Unit = { _, _ -> },
    onChangePlaylistCover: (Crate) -> Unit = {},
    onStartWaveFromCrate: (Crate) -> Unit = {},
    onSharePlaylist: (Crate) -> Unit = {},
    onDeletePlaylist: (Crate) -> Unit = {},
    accountUid: Long? = null,
    friendsState: FriendsUiState = FriendsUiState(),
    onOpenFriendsHub: () -> Unit = {},
    onOpenFriendProfile: (FriendSummaryDto) -> Unit = {},
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    bottomContentPadding: Dp = 0.dp,
    listState: LazyListState = rememberLazyListState(),
    topScrollOverlay: (@Composable (scrollOffsetPxProvider: () -> Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var showAllAlbumsSheet by remember { mutableStateOf(false) }
    var showAllTopArtistsSheet by remember { mutableStateOf(false) }
    var showAllTopTracksSheet by remember { mutableStateOf(false) }
    var showAllTopAlbumsSheet by remember { mutableStateOf(false) }
    val openTopStatsOverlay = LocalOpenTopStatsOverlay.current
    var newPlaylistTitle by remember { mutableStateOf("") }
    var playlistActionTarget by remember { mutableStateOf<Crate?>(null) }
    var playlistRenameTarget by remember { mutableStateOf<Crate?>(null) }
    var renamePlaylistDraft by remember { mutableStateOf("") }
    var playlistDeleteTarget by remember { mutableStateOf<Crate?>(null) }

    val buckets = remember(crates) { partitionCollectionCrates(crates) }
    val likesCrate = buckets.likesCrate
    val historyCrate = buckets.historyCrate
    val offlineCrate = buckets.offlineCrate
    val smartPlaylists = buckets.smartPlaylists
    val userPlaylists = buckets.userPlaylists
    val albums = buckets.albums
    val artists = buckets.artists
    val tracksByAlbumId = remember(statsTracksById) {
        buildMap {
            statsTracksById.values.forEach { t ->
                val aid = t.albumId
                if (!aid.isNullOrBlank() && !containsKey(aid)) put(aid, t)
            }
        }
    }
    val savedAlbumsById = remember(albums) {
        albums.associateBy { it.id.removePrefix("alb_") }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val isWide = maxWidth >= 600.dp
        val playlistCols = when {
            maxWidth >= 880.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        val quickShelfBlock: @Composable (Modifier) -> Unit = { m ->
            Column(modifier = m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (likesCrate != null) {
                        QuickCollectionTile(
                            title = strings.crateTitle(likesCrate),
                            subtitle = strings.formatTrackCount(likesCrate.trackCount),
                            tint = LikedPink,
                            icon = { Icon(Icons.Rounded.Favorite, contentDescription = null, tint = LikedPink, modifier = Modifier.size(19.dp)) },
                            onClick = { onOpenCrate(likesCrate) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (historyCrate != null) {
                        QuickCollectionTile(
                            title = strings.crateTitle(historyCrate),
                            subtitle = strings.formatTrackCount(historyCrate.trackCount),
                            icon = { Icon(Icons.Rounded.History, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(19.dp)) },
                            onClick = { onOpenCrate(historyCrate) },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        QuickCollectionTile(
                            title = strings.historyTitle,
                            subtitle = strings.historySubtitle,
                            icon = { Icon(Icons.Rounded.History, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(19.dp)) },
                            onClick = {
                                onOpenCrate(
                                    Crate(
                                        id = "crate_history",
                                        type = CrateType.HISTORY,
                                        title = strings.historyTitle,
                                        subtitle = strings.historySubtitle,
                                    ),
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (offlineCrate != null) {
                        QuickCollectionTile(
                            title = strings.crateTitle(offlineCrate),
                            subtitle = "$offlineCount ${strings.savedOfflineSuffix}",
                            icon = { Icon(DownloadedTrayIconVector, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(19.dp)) },
                            onClick = { onOpenCrate(offlineCrate) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    QuickCollectionTile(
                        title = strings.onDeviceTitle,
                        subtitle = if (hasLocalPermission) strings.formatTrackCount(localDeviceCount) else strings.openFilesSubtitle,
                        icon = {
                            Icon(
                                if (LocalPlatformUiActions.current.isDesktop) Icons.Rounded.Computer else Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(19.dp),
                            )
                        },
                        onClick = onOpenLocalDevice,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val smartRows = remember(smartPlaylists, playlistCols, isWide) {
        if (isWide) emptyList() else smartPlaylists.chunked(playlistCols)
    }
    val playlistRows = remember(userPlaylists, playlistCols) {
        userPlaylists.chunked(playlistCols)
    }

    val collectionListContent: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {
    LazyColumn(
        state = listState,
        flingBehavior = rememberPlatterFlingBehavior(),
        modifier = Modifier
            .fillMaxSize()
            .platterJellyOverscroll(allowStartBounce = LocalPlatformUiActions.current.isDesktop, allowEndBounce = true),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = statusTop + 10.dp,
            end = 16.dp,
            bottom = navBottom + 16.dp + bottomContentPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "collection_header", contentType = "collectionHeader") {
            val deckColors = LocalPlatterDeckColors.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassCircleButton(
                    onClick = onOpenSettings,
                    size = 44.dp,
                    tint = colorScheme.primary,
                    useContentBackdrop = false,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = strings.settingsTitle,
                        tint = androidx.compose.ui.graphics.lerp(colorScheme.onBackground, colorScheme.primary, 0.28f),
                        modifier = Modifier.size(21.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .onGloballyPositioned { coords ->
                            onWaveCapsuleBoundsChanged?.invoke(coords.boundsInRoot())
                        }
                        .graphicsLayer {
                            val wFrac = waveOpenFractionProvider()
                            alpha = if (hideWaveCapsule && wFrac > 0.001f) {
                                (1f - wFrac * 8f).coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                        },
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .liquidGlass(
                                cornerRadius = 22.dp,
                                isDark = deckColors.isDark,
                                tint = colorScheme.primary,
                                useContentBackdrop = false,
                                blurRadius = 0.dp,
                                refractionThickness = 16.dp,
                                dispersion = 4.4f,
                                shapeOverride = CircleShape,
                            )
                            .clickable(enabled = !hideWaveCapsule) { onOpenWaveTuner() },
                        shape = CircleShape,
                        color = Color.Transparent,
                        shadowElevation = 0.dp,
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = strings.myWaveTitle,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = strings.myWaveTitle,
                                    fontSize = 9.5.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isWaveActive) {
                                        colorScheme.primary.copy(alpha = 0.78f)
                                    } else {
                                        colorScheme.onSurfaceVariant.copy(alpha = 0.64f)
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
                if (LocalPlatformUiActions.current.isDesktop) {
                    GlassCircleButton(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        size = 44.dp,
                        tint = colorScheme.primary,
                        useContentBackdrop = false,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = strings.retryAction,
                            tint = androidx.compose.ui.graphics.lerp(colorScheme.onBackground, colorScheme.primary, 0.28f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                GlassCircleButton(
                    onClick = onOpenSearch,
                    size = 44.dp,
                    tint = colorScheme.primary,
                    useContentBackdrop = false,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = strings.searchDesc,
                        tint = androidx.compose.ui.graphics.lerp(colorScheme.onBackground, colorScheme.primary, 0.28f),
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        // Compact Friends Strip (online & listening first)
        item(key = "friends_strip", contentType = "friendsStrip") {
            val deckColors = LocalPlatterDeckColors.current
            val sortedFriends = remember(friendsState.friends) {
                friendsState.friends.sortedWith(
                    compareByDescending<FriendSummaryDto> { it.isOnline }
                        .thenByDescending { it.nowPlaying != null }
                        .thenBy { it.displayName.lowercase() },
                )
            }
            val onlineCount = remember(sortedFriends) { sortedFriends.count { it.isOnline } }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenFriendsHub() }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SectionTitle(strings.friendsSectionTitle)
                        if (onlineCount > 0) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.22f else 0.16f),
                                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.40f)),
                            ) {
                                Text(
                                    text = strings.friendsOnlineCountLabel(onlineCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = strings.friendsSectionTitle,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }

                if (sortedFriends.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Transparent,
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(
                                cornerRadius = 16.dp,
                                isDark = deckColors.isDark,
                                tint = colorScheme.primary,
                                useContentBackdrop = false,
                                blurRadius = 0.dp,
                                refractionThickness = 12.dp,
                            )
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenFriendsHub),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = strings.friendsAddBannerHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    val friendsRowState = rememberLazyListState()
                    val friendsEdgeGuard = remember(friendsRowState) {
                        object : NestedScrollConnection {
                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: NestedScrollSource,
                            ): Offset = if (source == NestedScrollSource.UserInput &&
                                !friendsRowState.canScrollBackward &&
                                available.x > 0f
                            ) {
                                Offset(available.x, 0f)
                            } else {
                                Offset.Zero
                            }

                            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                                if (!friendsRowState.canScrollBackward && available.x > 0f) {
                                    Velocity(available.x, 0f)
                                } else {
                                    Velocity.Zero
                                }
                        }
                    }
                    LazyRow(
                        state = friendsRowState,
                        flingBehavior = rememberPlatterFlingBehavior(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .nestedScroll(friendsEdgeGuard)
                            .platterJellyOverscroll(Orientation.Horizontal),
                    ) {
                        items(sortedFriends, key = { "cf_${it.uid}" }, contentType = { "friendChip" }) { fr ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.Transparent,
                                shadowElevation = 0.dp,
                                modifier = Modifier
                                    .widthIn(min = 136.dp, max = 196.dp)
                                    .liquidGlass(
                                        cornerRadius = 16.dp,
                                        isDark = deckColors.isDark,
                                        tint = if (fr.isOnline) colorScheme.primary else Color.Transparent,
                                        useContentBackdrop = false,
                                        blurRadius = 0.dp,
                                        refractionThickness = 12.dp,
                                    )
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onOpenFriendProfile(fr) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    FriendInitialsAvatar(
                                        displayName = fr.displayName,
                                        avatarUrl = fr.avatarUrl,
                                        isOnline = fr.isOnline,
                                        sizeDp = 34,
                                    )
                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                        Text(
                                            text = fr.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val npTitle = fr.nowPlaying?.title?.takeIf { it.isNotBlank() }
                                        val sub = when {
                                            npTitle != null -> "♪ $npTitle"
                                            fr.isOnline -> strings.friendsOnlineLabel
                                            else -> strings.friendsOfflineLabel
                                        }
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.5.sp,
                                            color = if (fr.isOnline || npTitle != null) colorScheme.primary else colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Shelf (Hero Wave card moved into expandable top capsule)
        item(key = "quick_shelf", contentType = "quickShelf") {
            quickShelfBlock(Modifier.fillMaxWidth())
        }

        // Smart Playlists (2-column lazy grid on portrait phones so horizontal swipe returns cleanly to Player)
        if (smartPlaylists.isNotEmpty()) {
            item(key = "smart_header", contentType = "sectionHeader") {
                SectionTitle(strings.forYouSection)
                if (isWide) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(smartPlaylists, key = { it.id }, contentType = { "collectionCard" }) { crate ->
                            CollectionCard(
                                crate = crate,
                                audioEnergyProvider = audioEnergyProvider,
                                onClick = { onOpenCrate(crate) },
                                modifier = Modifier.width(156.dp),
                            )
                        }
                    }
                }
            }
            if (!isWide) {
                items(
                    items = smartRows,
                    key = { row -> "smart_row_${row.first().id}" },
                    contentType = { "crateGridRow" },
                ) { rowItems ->
                    CrateGridRow(
                        rowItems = rowItems,
                        columns = playlistCols,
                        audioEnergyProvider = audioEnergyProvider,
                        onOpenCrate = onOpenCrate,
                    )
                }
            }
        }

        // User Playlists + Create
        item(key = "playlists_header", contentType = "sectionHeaderAction") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionTitle(title = strings.playlistsSection)
                val deckColors = LocalPlatterDeckColors.current
                Surface(
                    shape = CircleShape,
                    color = Color.Transparent,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .height(34.dp)
                        .liquidGlass(
                            cornerRadius = 17.dp,
                            isDark = deckColors.isDark,
                            tint = colorScheme.primary,
                            useContentBackdrop = false,
                            blurRadius = 0.dp,
                            refractionThickness = 12.dp,
                            glareFactor = 0.24f,
                            fresnelFactor = 0.08f,
                            shapeOverride = CircleShape,
                        )
                        .clip(CircleShape)
                        .clickable { showCreateDialog = true },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.create, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colorScheme.onSurface)
                    }
                }
            }
        }

        if (playlistRows.isNotEmpty()) {
            items(
                items = playlistRows,
                key = { row -> "pl_row_${row.first().id}" },
                contentType = { "crateGridRow" },
            ) { rowItems ->
                CrateGridRow(
                    rowItems = rowItems,
                    columns = playlistCols,
                    audioEnergyProvider = audioEnergyProvider,
                    onOpenCrate = onOpenCrate,
                    onLongClickCrate = { crate ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        playlistActionTarget = crate
                    },
                )
            }
        }

        // Saved Albums
        if (albums.isNotEmpty()) {
            item(key = "albums_header", contentType = "albumsRowSection") {
                val openAllAlbums = LocalOpenAllAlbumsSheet.current
                SharedPullToOpenAlbumsSection(
                    title = strings.albumsSection,
                    albums = albums,
                    likedAlbumIds = likedAlbumIds,
                    audioEnergyProvider = audioEnergyProvider,
                    cardWidth = 156.dp,
                    onSelectAlbum = onOpenCrate,
                    onOpenAllAlbums = {
                        if (openAllAlbums != null) {
                            openAllAlbums(
                                AllAlbumsSheetRequest(
                                    title = strings.albumsSection,
                                    albums = albums,
                                    likedAlbumIds = likedAlbumIds,
                                    onSelectAlbum = onOpenCrate,
                                ),
                            )
                        } else {
                            showAllAlbumsSheet = true
                        }
                    },
                )
            }
        }

        // Top Artists analytics card
        if (listeningStats.topArtists.isNotEmpty()) {
            item(key = "top_artists_section", contentType = "topArtistsSection") {
                TopArtistsSection(
                    snapshot = listeningStats,
                    onOpenArtist = onOpenArtist,
                    onShowAll = {
                        if (openTopStatsOverlay != null) {
                            openTopStatsOverlay(TopStatsOverlayRequest.Artists)
                        } else {
                            showAllTopArtistsSheet = true
                        }
                    },
                    onOpenRecap = onOpenRecap,
                )
            }
        }

        if (statsTracksById.isNotEmpty()) {
            item(key = "top_tracks_section", contentType = "topTracksSection") {
                TopTracksSection(
                    snapshot = listeningStats,
                    period = playStatsPeriod,
                    tracksById = statsTracksById,
                    personalTopTrackIds = personalTopTrackIds,
                    hapticsEnabled = hapticsEnabled,
                    onPlayTrack = onPlayTrack,
                    onLongPressTrack = onLongPressTrack,
                    onDragTracksToQueueStart = onDragTracksToQueueStart,
                    onDragTracksToQueueMove = onDragTracksToQueueMove,
                    onDragTracksToQueueEnd = onDragTracksToQueueEnd,
                    onDragTracksToQueueCancel = onDragTracksToQueueCancel,
                    onShowAll = {
                        if (openTopStatsOverlay != null) {
                            openTopStatsOverlay(TopStatsOverlayRequest.Tracks(playStatsPeriod, statsTracksById))
                        } else {
                            showAllTopTracksSheet = true
                        }
                    },
                )
            }
        }

        if (listeningStats.periodAnalytics.isNotEmpty()) {
            item(key = "top_albums_section", contentType = "topAlbumsSection") {
                TopAlbumsSection(
                    snapshot = listeningStats,
                    period = playStatsPeriod,
                    tracksByAlbumId = tracksByAlbumId,
                    savedAlbumsById = savedAlbumsById,
                    onOpenAlbum = onOpenAlbumById,
                    onShowAll = {
                        if (openTopStatsOverlay != null) {
                            openTopStatsOverlay(
                                TopStatsOverlayRequest.Albums(playStatsPeriod, tracksByAlbumId, savedAlbumsById),
                            )
                        } else {
                            showAllTopAlbumsSheet = true
                        }
                    },
                )
            }
        }

        if (topMoods.isNotEmpty()) {
            item(key = "top_mood_section", contentType = "topMoodSection") {
                com.platter.music.ui.components.TopMoodSection(
                    moods = topMoods,
                    period = playStatsPeriod,
                    onShowAll = openTopStatsOverlay?.let { opener ->
                        { opener(TopStatsOverlayRequest.Moods(playStatsPeriod, topMoods)) }
                    },
                )
            }
        }

        // Favorite Artists
        if (artists.isNotEmpty()) {
            item(key = "artists_header", contentType = "artistsRowSection") {
                SectionTitle(title = strings.artistsSection, count = artists.size)
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(artists, key = { it.id }, contentType = { "artistTile" }) { crate ->
                        ArtistTile(crate = crate, onClick = { onOpenCrate(crate) })
                    }
                }
            }
        }

        item(key = "bottom_spacer", contentType = "bottomSpacer") { Spacer(modifier = Modifier.height(24.dp)) }
    }
    PlatformVerticalScrollbar(
        listState = listState,
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(end = 2.dp, top = statusTop, bottom = navBottom + bottomContentPadding),
    )
    }
    val uiActions = LocalPlatformUiActions.current
    if (uiActions.isDesktop) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp),
        ) {
            collectionListContent()
        }
    } else {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp),
        ) {
            collectionListContent()
        }
    }
    if (topScrollOverlay != null) {
        topScrollOverlay {
            if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat()
            } else {
                10_000f
            }
        }
    }
    }

    if (showAllTopArtistsSheet) {
        AllTopArtistsSheet(
            snapshot = listeningStats,
            onOpenArtist = onOpenArtist,
            onDismiss = { showAllTopArtistsSheet = false },
        )
    }

    if (showAllTopTracksSheet) {
        AllTopTracksSheet(
            snapshot = listeningStats,
            period = playStatsPeriod,
            tracksById = statsTracksById,
            personalTopTrackIds = personalTopTrackIds,
            hapticsEnabled = hapticsEnabled,
            onPlayTrack = onPlayTrack,
            onLongPressTrack = onLongPressTrack,
            onDragTracksToQueueStart = onDragTracksToQueueStart,
            onDragTracksToQueueMove = onDragTracksToQueueMove,
            onDragTracksToQueueEnd = onDragTracksToQueueEnd,
            onDragTracksToQueueCancel = onDragTracksToQueueCancel,
            onDismiss = { showAllTopTracksSheet = false },
        )
    }

    if (showAllTopAlbumsSheet) {
        AllTopAlbumsSheet(
            snapshot = listeningStats,
            period = playStatsPeriod,
            tracksByAlbumId = tracksByAlbumId,
            savedAlbumsById = savedAlbumsById,
            onOpenAlbum = onOpenAlbumById,
            onDismiss = { showAllTopAlbumsSheet = false },
        )
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = colorScheme.surface,
            title = { Text(strings.newPlaylistTitle, color = colorScheme.onSurface) },
            text = {
                OutlinedTextField(
                    value = newPlaylistTitle,
                    onValueChange = { newPlaylistTitle = it },
                    label = { Text(strings.playlistNameLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            val title = newPlaylistTitle.trim()
                            if (title.isNotEmpty()) {
                                onCreatePlaylist(title)
                                newPlaylistTitle = ""
                                showCreateDialog = false
                            }
                        },
                    ),
                    modifier = Modifier.trackTextInputFocus(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colorScheme.primary,
                        unfocusedBorderColor = colorScheme.outline,
                        focusedTextColor = colorScheme.onSurface,
                        unfocusedTextColor = colorScheme.onSurface,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val title = newPlaylistTitle.trim()
                        if (title.isNotEmpty()) {
                            onCreatePlaylist(title)
                            newPlaylistTitle = ""
                            showCreateDialog = false
                        }
                    },
                ) {
                    Text(strings.create, color = colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(strings.cancel, color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    playlistActionTarget?.let { target ->
        val deckColors = LocalPlatterDeckColors.current
        val density = LocalDensity.current
        val scope = rememberCoroutineScope()
        val sheetOpenAnim = remember(target.id) { Animatable(0f) }
        var isExiting by remember(target.id) { mutableStateOf(false) }
        val swipeState = rememberVerticalSheetSwipeState(
            isAtTop = { true },
            isScrollInProgress = { false },
            onDismiss = { playlistActionTarget = null },
        )
        val triggerDismiss: () -> Unit = {
            if (!isExiting && !swipeState.isDismissing) {
                isExiting = true
                scope.launch {
                    sheetOpenAnim.animateTo(0f, tween(175, easing = FastOutSlowInEasing))
                    playlistActionTarget = null
                }
            }
        }
        PlatformBackHandler(onBack = triggerDismiss)
        LaunchedEffect(target.id) {
            withFrameNanos { }
            sheetOpenAnim.animateTo(1f, PlatterMotion.OpenSpring)
        }

        val cardFill = if (deckColors.isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.44f)
        val cardBorder = BorderStroke(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.56f))
        val hairlineColor = Color.White.copy(alpha = if (deckColors.isDark) 0.10f else 0.34f)
        val sheetShape = RoundedCornerShape(24.dp)
        val baseScrim = glassSheetScrimColor(deckColors.isDark)

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = sheetOpenAnim.value.coerceIn(0f, 1f) }
                    .background(baseScrim.copy(alpha = baseScrim.alpha * 0.72f))
                    .clickable(
                        enabled = !isExiting,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = triggerDismiss,
                    ),
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = 10.dp,
                        bottom = 10.dp + bottomContentPadding,
                    )
                    .nestedScroll(swipeState.nestedScrollConnection)
                    .onSizeChanged { swipeState.sheetHeightPx = it.height.toFloat() },
            ) {
                val curSlideYProvider: () -> Float = {
                    val openF = sheetOpenAnim.value.coerceIn(0f, 1f)
                    val slideDist = swipeState.sheetHeightPx.takeIf { it > 0f }?.times(0.45f)
                        ?: with(density) { 160.dp.toPx() }
                    (1f - openF) * slideDist + swipeState.dragOffsetY.value.coerceAtLeast(0f)
                }
                Surface(
                    shape = sheetShape,
                    color = Color.Transparent,
                    contentColor = colorScheme.onSurface,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationY = curSlideYProvider()
                            alpha = (sheetOpenAnim.value.coerceIn(0f, 1f) * 1.35f).coerceIn(0f, 1f)
                        }
                        .liquidGlass(
                            cornerRadius = 24.dp,
                            isDark = deckColors.isDark,
                            tint = colorScheme.primary,
                            strong = true,
                            useContentBackdrop = false,
                            blurRadius = 0.dp,
                            refractionThickness = 16.dp,
                            dispersion = 4.4f,
                            shapeOverride = sheetShape,
                            translationOffsetProvider = { Offset(0f, curSlideYProvider()) },
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(swipeState.handleDragModifier)
                                    .padding(top = 12.dp, bottom = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                SheetHandleOrDesktopClose(
                                    onDismiss = { triggerDismiss() },
                                    handleColor = colorScheme.outline.copy(alpha = 0.72f),
                                    handleWidth = 40.dp,
                                )
                            }

                            // Unified Glass Header Card
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = cardFill,
                                border = cardBorder,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            playlistActionTarget = null
                                            onOpenCrate(target)
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val coverUrl = target.coverUrl(200)
                                        if (coverUrl != null) {
                                            AsyncImage(
                                                model = coverUrl,
                                                contentDescription = target.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Album,
                                                contentDescription = null,
                                                tint = colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(26.dp),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.crateTypeLabel(target.type),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colorScheme.primary,
                                        )
                                        Text(
                                            text = target.title,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = strings.formatTrackCount(target.trackCount),
                                            fontSize = 12.5.sp,
                                            color = colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Quick Primary Pills: Play & Wave (matching PlayerScreen glass pill style)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val playSheen = Brush.linearGradient(
                                    0.0f to colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.34f else 0.24f),
                                    0.55f to colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.16f else 0.10f),
                                    1.0f to Color.White.copy(alpha = if (deckColors.isDark) 0.06f else 0.28f),
                                )
                                Surface(
                                    onClick = {
                                        playlistActionTarget = null
                                        onPlayCrate(target)
                                    },
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.56f)),
                                    shadowElevation = 0.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(brush = playSheen, shape = CircleShape),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = androidx.compose.ui.graphics.lerp(colorScheme.onSurface, colorScheme.primary, 0.45f),
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = strings.playPlaylistAction,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Surface(
                                    onClick = {
                                        playlistActionTarget = null
                                        onStartWaveFromCrate(target)
                                    },
                                    shape = CircleShape,
                                    color = cardFill,
                                    border = cardBorder,
                                    shadowElevation = 0.dp,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.GraphicEq,
                                            contentDescription = null,
                                            tint = colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = strings.recapWaveShort,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Grouped Glass Actions Card
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                color = cardFill,
                                border = cardBorder,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    if (target.toChatAttachment() != null) {
                                        PlaylistMenuActionRow(
                                            icon = Icons.Rounded.Share,
                                            label = strings.shareAction,
                                            tint = colorScheme.onSurface,
                                            iconTint = colorScheme.primary,
                                            onClick = {
                                                playlistActionTarget = null
                                                onSharePlaylist(target)
                                            },
                                        )
                                        HorizontalDivider(color = hairlineColor)
                                    }
                                    PlaylistMenuActionRow(
                                        icon = Icons.Rounded.Image,
                                        label = strings.changeCoverAction,
                                        tint = colorScheme.onSurface,
                                        iconTint = colorScheme.primary,
                                        onClick = {
                                            playlistActionTarget = null
                                            onChangePlaylistCover(target)
                                        },
                                    )
                                    val canManagePlaylist = target.ownerUid == null ||
                                        accountUid == null ||
                                        target.ownerUid == accountUid
                                    if (canManagePlaylist) {
                                        HorizontalDivider(color = hairlineColor)
                                        PlaylistMenuActionRow(
                                            icon = Icons.Rounded.Edit,
                                            label = strings.renameAction,
                                            tint = colorScheme.onSurface,
                                            iconTint = colorScheme.onSurfaceVariant,
                                            onClick = {
                                                playlistActionTarget = null
                                                renamePlaylistDraft = target.title
                                                playlistRenameTarget = target
                                            },
                                        )
                                        HorizontalDivider(color = hairlineColor)
                                        PlaylistMenuActionRow(
                                            icon = Icons.Rounded.DeleteOutline,
                                            label = strings.deletePlaylistAction,
                                            tint = colorScheme.error,
                                            iconTint = colorScheme.error,
                                            onClick = {
                                                playlistActionTarget = null
                                                playlistDeleteTarget = target
                                            },
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }

    playlistRenameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { playlistRenameTarget = null },
            containerColor = colorScheme.surface,
            title = { Text(strings.renamePlaylistTitle, color = colorScheme.onSurface) },
            text = {
                OutlinedTextField(
                    value = renamePlaylistDraft,
                    onValueChange = { renamePlaylistDraft = it },
                    label = { Text(strings.playlistNameLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            val trimmed = renamePlaylistDraft.trim()
                            if (trimmed.isNotEmpty() && trimmed != target.title) {
                                onRenamePlaylist(target, trimmed)
                            }
                            playlistRenameTarget = null
                        },
                    ),
                    modifier = Modifier.trackTextInputFocus(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colorScheme.primary,
                        unfocusedBorderColor = colorScheme.outline,
                        focusedTextColor = colorScheme.onSurface,
                        unfocusedTextColor = colorScheme.onSurface,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renamePlaylistDraft.trim()
                        if (trimmed.isNotEmpty() && trimmed != target.title) {
                            onRenamePlaylist(target, trimmed)
                        }
                        playlistRenameTarget = null
                    },
                ) {
                    Text(strings.apply, color = colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistRenameTarget = null }) {
                    Text(strings.cancel, color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    playlistDeleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { playlistDeleteTarget = null },
            containerColor = colorScheme.surface,
            title = { Text(strings.deletePlaylistTitle, color = colorScheme.onSurface) },
            text = {
                Text(
                    "${target.title}\n\n${strings.deletePlaylistBody}",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        playlistDeleteTarget = null
                        onDeletePlaylist(target)
                    },
                ) {
                    Text(strings.delete, color = colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistDeleteTarget = null }) {
                    Text(strings.cancel, color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    if (showAllAlbumsSheet) {
        AllAlbumsSheet(
            albums = albums,
            likedAlbumIds = likedAlbumIds,
            title = strings.albumsSection,
            audioEnergyProvider = audioEnergyProvider,
            onSelectAlbum = { album ->
                showAllAlbumsSheet = false
                onOpenCrate(album)
            },
            onDismiss = { showAllAlbumsSheet = false },
            useContentBackdrop = false,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SharedPullToOpenAlbumsSection(
    title: String,
    albums: List<Crate>,
    likedAlbumIds: Set<String>,
    audioEnergyProvider: () -> Float = { 0f },
    centerTitle: Boolean = false,
    cardWidth: Dp = 152.dp,
    onSelectAlbum: (Crate) -> Unit,
    onOpenAllAlbums: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val density = LocalDensity.current
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()
    val rowState = rememberLazyListState()
    val pullPx = remember { Animatable(0f) }
    val triggerPx = with(density) { 56.dp.toPx() }
    val maxPullPx = with(density) { 92.dp.toPx() }
    var didTickThreshold by remember { mutableStateOf(false) }
    var triggeredOpen by remember { mutableStateOf(false) }
    val latestOnOpenAll by rememberUpdatedState(onOpenAllAlbums)

    val pullNestedScroll = remember(triggerPx, maxPullPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && pullPx.value > 0f && available.x < 0f) {
                    val consumedX = maxOf(available.x, -pullPx.value)
                    val next = (pullPx.value + consumedX).coerceAtLeast(0f)
                    if (next < triggerPx) didTickThreshold = false
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { pullPx.snapTo(next) }
                    return Offset(consumedX, 0f)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput &&
                    !rowState.canScrollBackward &&
                    available.x > 0f
                ) {
                    val next = (pullPx.value + available.x * 0.58f).coerceIn(0f, maxPullPx)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { pullPx.snapTo(next) }
                    if (!didTickThreshold && next >= triggerPx) {
                        didTickThreshold = true
                        uiActions.triggerHaptic(PlatterHaptic.TICK)
                    }
                    return Offset(available.x, 0f)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pullPx.value > 0f) {
                    val shouldOpen = pullPx.value >= triggerPx ||
                        (available.x > 750f && pullPx.value >= triggerPx * 0.65f)
                    if (shouldOpen && !triggeredOpen) {
                        triggeredOpen = true
                        uiActions.triggerHaptic(PlatterHaptic.MEDIUM_CLICK)
                        latestOnOpenAll()
                    }
                    didTickThreshold = false
                    pullPx.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium))
                    triggeredOpen = false
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(rowState) {
        snapshotFlow { rowState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling && pullPx.value > 0f) {
                val shouldOpen = pullPx.value >= triggerPx
                if (shouldOpen && !triggeredOpen) {
                    triggeredOpen = true
                    latestOnOpenAll()
                }
                didTickThreshold = false
                pullPx.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium))
                triggeredOpen = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (centerTitle) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            if (albums.size > 3) {
                TextButton(
                    onClick = onOpenAllAlbums,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        text = "${strings.filterAll} (${albums.size}) →",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionTitle(title = title)
                if (albums.size > 3) {
                    TextButton(onClick = onOpenAllAlbums) {
                        Text(
                            text = "${strings.filterAll} (${albums.size}) →",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.primary,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .nestedScroll(pullNestedScroll),
        ) {
            val showPullBadge by remember(triggerPx) { derivedStateOf { pullPx.value > triggerPx * 0.03f } }
            val ready by remember(triggerPx) { derivedStateOf { pullPx.value >= triggerPx } }
            if (showPullBadge) {
                Surface(
                    shape = RoundedCornerShape(topEnd = 22.dp, bottomEnd = 22.dp, topStart = 8.dp, bottomStart = 8.dp),
                    color = if (ready) {
                        colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.28f else 0.22f)
                    } else {
                        Color.White.copy(alpha = if (deckColors.isDark) 0.10f else 0.56f)
                    },
                    border = BorderStroke(
                        0.9.dp,
                        if (ready) colorScheme.primary else Color.White.copy(alpha = if (deckColors.isDark) 0.20f else 0.65f),
                    ),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .graphicsLayer {
                            val clamped = (pullPx.value / triggerPx).coerceIn(0f, 1f)
                            alpha = clamped
                            scaleX = 0.72f + 0.28f * clamped
                            scaleY = 0.72f + 0.28f * clamped
                            translationX = (pullPx.value - with(density) { 46.dp.toPx() }).coerceAtMost(6f)
                        },
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                            contentDescription = strings.albumsSection,
                            tint = if (ready) colorScheme.primary else colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = strings.pullAllAlbumsHint,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (ready) colorScheme.primary else colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            LazyRow(
                state = rowState,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = pullPx.value },
            ) {
                items(albums, key = { it.id }, contentType = { "albumCard" }) { crate ->
                    CollectionCard(
                        crate = crate,
                        isLiked = crate.isLiked || likedAlbumIds.contains(crate.id),
                        isPopular = crate.isPopular,
                        audioEnergyProvider = audioEnergyProvider,
                        onClick = { onSelectAlbum(crate) },
                        modifier = Modifier.width(cardWidth),
                    )
                }
            }
        }
    }
}

internal fun distinctAlbumsById(albums: List<Crate>): List<Crate> = albums.distinctBy { it.id }

@Composable
internal fun AllAlbumsSheet(
    albums: List<Crate>,
    likedAlbumIds: Set<String>,
    title: String = LocalPlatterStrings.current.albumsSection,
    audioEnergyProvider: () -> Float = { 0f },
    onSelectAlbum: (Crate) -> Unit,
    onDismiss: () -> Unit,
    backEnabled: Boolean = true,
    useContentBackdrop: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val animationsActive = LocalPlatterAnimationsActive.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var isSearchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    val uniqueAlbums = remember(albums) { distinctAlbumsById(albums) }
    val filteredAlbums = remember(uniqueAlbums, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) uniqueAlbums
        else uniqueAlbums.filter {
            it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
        }
    }
    val albumListState = rememberLazyListState()
    val isListScrolling by remember { derivedStateOf { albumListState.isScrollInProgress } }

    val openAnim = remember { Animatable(0f) }
    var isExiting by remember { mutableStateOf(false) }
    val dragOffsetX = remember { Animatable(0f) }
    var sheetWidthPx by remember { mutableFloatStateOf(with(density) { 420.dp.toPx() }) }
    val dismissThresholdPx = with(density) { 78.dp.toPx() }
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    val triggerDismiss: () -> Unit = {
        if (!isExiting) {
            isExiting = true
            scope.launch {
                openAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = PlatterMotion.CloseSpring,
                )
                latestOnDismiss()
            }
        }
    }
    PlatformBackHandler(enabled = backEnabled) {
        if (isSearchOpen) {
            query = ""
            isSearchOpen = false
        } else {
            triggerDismiss()
        }
    }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        openAnim.animateTo(
            targetValue = 1f,
            animationSpec = PlatterMotion.OpenSpring,
        )
    }
    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) searchFocusRequester.requestFocus()
    }

    val leftSwipeDismissModifier = Modifier.pointerInput(dismissThresholdPx) {
        val slop = viewConfiguration.touchSlop * 1.25f
        val edgeHandlePx = 40.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val onHandle = down.position.x >= sheetWidthPx - edgeHandlePx
            var dragging = false
            val velTracker = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
            while (true) {
                val event = awaitPointerEvent(if (onHandle) PointerEventPass.Initial else PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                velTracker.addPosition(change.uptimeMillis, change.position)
                if (!change.pressed) {
                    if (dragging) {
                        val vx = velTracker.calculateVelocity().x
                        val draggedLeftPx = -dragOffsetX.value
                        if (draggedLeftPx >= dismissThresholdPx || (vx <= -480f && draggedLeftPx > 16f)) {
                            if (!isExiting) {
                                isExiting = true
                                scope.launch {
                                    dragOffsetX.animateTo(-sheetWidthPx.coerceAtLeast(320f), tween(170, easing = FastOutSlowInEasing))
                                    latestOnDismiss()
                                }
                            }
                        } else if (!isExiting) {
                            scope.launch {
                                dragOffsetX.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow))
                            }
                        }
                    }
                    break
                }
                val dx = change.position.x - down.position.x
                val dy = change.position.y - down.position.y
                if (!dragging) {
                    if (!onHandle && change.isConsumed) break
                    if (kotlin.math.abs(dy) > slop && kotlin.math.abs(dy) >= kotlin.math.abs(dx) * 0.7f) break
                    if (dx < -slop && -dx > kotlin.math.abs(dy) * 1.8f && !isExiting) {
                        dragging = true
                        change.consume()
                    }
                } else if (!isExiting) {
                    change.consume()
                    val next = dx.coerceAtMost(0f)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        dragOffsetX.snapTo(next)
                    }
                }
            }
        }
    }

    val sheetShape = remember { RoundedCornerShape(24.dp) }
    val baseScrim = glassSheetScrimColor(deckColors.isDark)
    val extraFrostColor = if (deckColors.isDark) Color(0xFF0E1118) else Color.White

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.CenterStart,
    ) {
        val maxSheetH = (maxHeight * 0.88f).coerceAtLeast(320.dp)
        val maxSheetW = (maxWidth * 0.92f).coerceAtMost(540.dp)

        // Same translucent backdrop scrim weight & live fade as Queue Island
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val dragFrac = (-dragOffsetX.value / sheetWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val openFrac = (openAnim.value * (1f - dragFrac)).coerceIn(0f, 1f)
                    drawRect(baseScrim.copy(alpha = baseScrim.alpha * 0.65f * openFrac))
                }
                .clickable(
                    enabled = !isExiting,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = triggerDismiss,
                ),
        )

        Box(
            modifier = Modifier
                .width(maxSheetW)
                .heightIn(max = maxSheetH)
                .imePadding()
                .padding(top = LocalDesktopTitleBarInset.current)
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .onSizeChanged { sheetWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .then(leftSwipeDismissModifier),
        ) {
            val translationXProvider: () -> Float = {
                val slideOut = -(1f - openAnim.value.coerceIn(0f, 1f)) * sheetWidthPx
                slideOut + dragOffsetX.value.coerceAtMost(0f)
            }
            Surface(
                shape = sheetShape,
                color = Color.Transparent,
                contentColor = colorScheme.onSurface,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = translationXProvider()
                        alpha = (openAnim.value * 4f).coerceIn(0f, 1f)
                    }
                    .liquidGlass(
                        cornerRadius = 24.dp,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary,
                        strong = false,
                        useContentBackdrop = useContentBackdrop,
                        blurRadius = if (useContentBackdrop) 12.dp else 0.dp,
                        refractionThickness = 16.dp,
                        dispersion = 4.4f,
                        shapeOverride = sheetShape,
                        translationOffsetProvider = { Offset(translationXProvider(), 0f) },
                        backdropMinIntervalMs = 50L,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val dragFrac = (-dragOffsetX.value / sheetWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val extraAlpha = openAnim.value.coerceIn(0f, 1f) * (1f - dragFrac) * 0.22f
                            if (extraAlpha > 0.002f) {
                                drawRect(extraFrostColor.copy(alpha = extraAlpha))
                            }
                        },
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // Queue-matched header row with inline expandable glass search strip
                        if (isSearchOpen) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .padding(start = 16.dp, end = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (query.isEmpty()) {
                                        Text(
                                            text = strings.filterByTitleOrAuthor,
                                            fontSize = 13.5.sp,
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
                                            fontSize = 13.5.sp,
                                        ),
                                        cursorBrush = SolidColor(colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(searchFocusRequester)
                                            .trackTextInputFocus(),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.onSurface.copy(alpha = 0.07f))
                                        .clickable {
                                            query = ""
                                            isSearchOpen = false
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = strings.close,
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .padding(start = 16.dp, end = 22.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    SectionTitle(
                                        title = title,
                                        count = filteredAlbums.size,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(colorScheme.onSurface.copy(alpha = 0.07f))
                                            .clickable { isSearchOpen = true },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = strings.searchDesc,
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(colorScheme.onSurface.copy(alpha = 0.07f))
                                            .clickable(enabled = !isExiting, onClick = triggerDismiss),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = strings.close,
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colorScheme.outline.copy(alpha = 0.16f)),
                        )

                        if (filteredAlbums.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = strings.nothingFound,
                                    color = colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp,
                                )
                            }
                        } else {
                            val albumColumns = if (maxSheetW >= 500.dp) 3 else 2
                            val albumRows = remember(filteredAlbums, albumColumns) {
                                filteredAlbums.chunked(albumColumns)
                            }
                            CompositionLocalProvider(
                                LocalPlatterAnimationsActive provides animationsActive,
                            ) {
                                LazyColumn(
                                    state = albumListState,
                                    flingBehavior = rememberPlatterFlingBehavior(),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .platterJellyOverscroll(),
                                    contentPadding = PaddingValues(
                                        start = 14.dp,
                                        end = 22.dp,
                                        top = 12.dp,
                                        bottom = 18.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(
                                        items = albumRows,
                                        key = { row -> "album_grid_${row.first().id}" },
                                        contentType = { "crateGridRow" },
                                    ) { rowItems ->
                                        CrateGridRow(
                                            rowItems = rowItems,
                                            columns = albumColumns,
                                            onOpenCrate = onSelectAlbum,
                                            audioEnergyProvider = audioEnergyProvider,
                                            likedCrateIds = likedAlbumIds,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Vertical swipe handle ("язычок") on the right edge for closing left-to-right / right-to-left
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(46.dp)
                                .clip(CircleShape)
                                .background(colorScheme.onSurfaceVariant.copy(alpha = 0.42f)),
                        )
                    }
                }
            }
        }
    }
}

internal fun formatWaveTuningSummary(
    tuning: WaveTuning,
    strings: PlatterStrings,
): String {
    val moodPart = when (tuning.moodEnergy) {
        "active" -> strings.moodActive
        "fun" -> strings.moodFun
        "calm" -> strings.moodCalm
        "sad" -> strings.moodSad
        else -> strings.waveTunerMood
    }
    val diversityPart = when (tuning.diversity) {
        "favorite" -> strings.divFavorite
        "popular" -> strings.divPopular
        "discover" -> strings.divDiscover
        else -> strings.waveTunerDiversity
    }
    val langPart = when (tuning.language) {
        "russian" -> strings.vocalRussian
        "not-russian" -> strings.vocalForeign
        "without-words" -> strings.vocalInstrumental
        else -> strings.waveTunerVocalLang
    }
    return "$moodPart · $diversityPart · $langPart"
}

@Composable
private fun QuickCollectionTile(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    Surface(
        modifier = modifier
            .liquidGlass(
                cornerRadius = 22.dp,
                isDark = deckColors.isDark,
                tint = tint.copy(alpha = 0.36f),
                strong = false,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                refractionThickness = 14.dp,
                dispersion = 4.0f,
            )
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(0.9.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.50f)),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = if (deckColors.isDark) 0.16f else 0.12f))
                    .border(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.55f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                icon()
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectionCard(
    crate: Crate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    isLiked: Boolean = crate.isLiked,
    isPopular: Boolean = crate.isPopular,
    audioEnergyProvider: () -> Float = { 0f },
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val glassCardShape = RoundedCornerShape(22.dp)
    val coverShape = RoundedCornerShape(15.dp)
    val glassFill = if (deckColors.isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.36f)
    val goldBorderBrush = remember { medalMetallicBrush(DiscMedalStyle.GOLD) }
    val cardBorder = remember(isPopular, deckColors.isDark) {
        if (isPopular) {
            BorderStroke(1.5.dp, goldBorderBrush)
        } else {
            BorderStroke(0.9.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.50f))
        }
    }
    val crateDisplayTitle = strings.crateTitle(crate)
    val glassDecorator = LocalLiquidGlassDecorator.current

    Surface(
        modifier = modifier
            .then(glassDecorator?.invoke(glassCardShape, 22.dp, deckColors.isDark, false, null) ?: Modifier)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        shape = glassCardShape,
        color = glassFill,
        border = cardBorder,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(modifier = Modifier.fillMaxWidth()) {
                val isPlaylistCard = crate.type == CrateType.USER_PLAYLIST ||
                    crate.type == CrateType.SMART_PLAYLIST ||
                    crate.type == CrateType.LOCAL_PLAYLIST
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isPlaylistCard) Modifier.aspectRatio(1f) else Modifier.height(128.dp))
                        .clip(coverShape)
                        .background(colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                ) {
                    val coverUrl = crate.coverUrl(400)
                    if (coverUrl != null) {
                        AsyncImage(
                            model = coverUrl,
                            contentDescription = crateDisplayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Album,
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }
                }

                if (isPopular) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(goldBorderBrush)
                            .border(0.8.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                    )
                }
            }
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = crateDisplayTitle,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            val metaText = buildList {
                if (crate.subtitle.isNotBlank()) add(crate.subtitle)
                if (crate.trackCount > 0) add(strings.formatTrackCount(crate.trackCount))
            }.joinToString(" · ")
            if (metaText.isNotBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = 2.dp),
                ) {
                    if (crate.trackCount > 0) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = colorScheme.primary.copy(alpha = 0.85f),
                            modifier = Modifier.size(11.dp),
                        )
                    }
                    Text(
                        text = metaText,
                        fontSize = 11.sp,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistTile(
    crate: Crate,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    Surface(
        modifier = Modifier
            .width(116.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        color = if (deckColors.isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.36f),
        border = BorderStroke(0.9.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.50f)),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(colorScheme.surfaceVariant)
                    .border(1.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.60f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                val url = crate.coverUrl(200)
                if (url != null) {
                    AsyncImage(
                        model = url,
                        contentDescription = crate.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = colorScheme.onSurfaceVariant)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = crate.title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun CrateGridRow(
    rowItems: List<Crate>,
    columns: Int,
    onOpenCrate: (Crate) -> Unit,
    audioEnergyProvider: () -> Float = { 0f },
    onLongClickCrate: ((Crate) -> Unit)? = null,
    likedCrateIds: Set<String>? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rowItems.forEach { crate ->
            CollectionCard(
                crate = crate,
                isLiked = if (likedCrateIds != null) crate.isLiked || likedCrateIds.contains(crate.id) else crate.isLiked,
                audioEnergyProvider = audioEnergyProvider,
                onClick = { onOpenCrate(crate) },
                onLongClick = onLongClickCrate?.let { callback -> { callback(crate) } },
                modifier = Modifier.weight(1f),
            )
        }
        repeat((columns - rowItems.size).coerceAtLeast(0)) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun SectionTitle(
    title: String,
    count: Int? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = colorScheme.onBackground,
        )
        if (count != null) {
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.42f),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.54f)),
                shadowElevation = 0.dp,
            ) {
                Text(
                    text = count.toString(),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun PlaylistMenuActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    iconTint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
