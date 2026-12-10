package com.platter.music.ui.collection

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.WaveTuning
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.components.AllTopArtistsSheet
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.components.DownloadedTrayIconVector
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.TopArtistsSection
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.likedPulseBorderAndTint
import com.platter.music.ui.components.medalMetallicBrush
import com.platter.music.ui.components.rememberLikedPulseAlphaState
import com.platter.music.ui.components.rememberVerticalSheetSwipeState
import com.platter.music.ui.components.trackTextInputFocus
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.PlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassSurface
import com.platter.music.ui.theme.modalGlassContainerColor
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
            CrateType.USER_PLAYLIST -> userPlaylists += c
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
    onOpenLocalDevice: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenRecap: () -> Unit = {},
    onOpenArtist: (Long, String) -> Unit = { _, _ -> },
    onPlayMyWave: () -> Unit,
    onOpenWaveTuner: () -> Unit = {},
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Crate, String) -> Unit = { _, _ -> },
    onChangePlaylistCover: (Crate) -> Unit = {},
    onStartWaveFromCrate: (Crate) -> Unit = {},
    onDeletePlaylist: (Crate) -> Unit = {},
    accountUid: Long? = null,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    bottomContentPadding: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var showAllAlbumsSheet by remember { mutableStateOf(false) }
    var showAllTopArtistsSheet by remember { mutableStateOf(false) }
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (likesCrate != null) {
                        QuickCollectionTile(
                            title = strings.crateTitle(likesCrate),
                            subtitle = strings.formatTrackCount(likesCrate.trackCount),
                            icon = { Icon(Icons.Rounded.Favorite, contentDescription = null, tint = LikedPink) },
                            onClick = { onOpenCrate(likesCrate) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (historyCrate != null) {
                        QuickCollectionTile(
                            title = strings.crateTitle(historyCrate),
                            subtitle = strings.formatTrackCount(historyCrate.trackCount),
                            icon = { Icon(Icons.Rounded.History, contentDescription = null, tint = colorScheme.primary) },
                            onClick = { onOpenCrate(historyCrate) },
                            alignEnd = true,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        QuickCollectionTile(
                            title = strings.historyTitle,
                            subtitle = strings.historySubtitle,
                            icon = { Icon(Icons.Rounded.History, contentDescription = null, tint = colorScheme.primary) },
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
                            alignEnd = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (offlineCrate != null) {
                        QuickCollectionTile(
                            title = strings.crateTitle(offlineCrate),
                            subtitle = "$offlineCount ${strings.savedOfflineSuffix}",
                            icon = { Icon(DownloadedTrayIconVector, contentDescription = null, tint = colorScheme.primary) },
                            onClick = { onOpenCrate(offlineCrate) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    QuickCollectionTile(
                        title = strings.onDeviceTitle,
                        subtitle = if (hasLocalPermission) strings.formatTrackCount(localDeviceCount) else strings.openFilesSubtitle,
                        icon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = colorScheme.primary) },
                        onClick = onOpenLocalDevice,
                        alignEnd = true,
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

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 1040.dp),
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = statusTop + 10.dp,
            end = 16.dp,
            bottom = navBottom + 16.dp + bottomContentPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(contentType = "collectionHeader") {
            Box(modifier = Modifier.fillMaxWidth()) {
                GlassCircleButton(
                    onClick = onOpenSettings,
                    size = 42.dp,
                    tint = colorScheme.primary,
                    useContentBackdrop = false,
                    modifier = Modifier.align(Alignment.CenterStart),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = strings.settingsTitle,
                        tint = androidx.compose.ui.graphics.lerp(colorScheme.onBackground, colorScheme.primary, 0.25f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = strings.collectionTitle,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 54.dp),
                )
                GlassCircleButton(
                    onClick = onOpenSearch,
                    size = 42.dp,
                    tint = colorScheme.primary,
                    useContentBackdrop = false,
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = strings.searchDesc,
                        tint = androidx.compose.ui.graphics.lerp(colorScheme.onBackground, colorScheme.primary, 0.25f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Hero: My Vibe + Quick Shelf (side-by-side in wide/landscape, stacked in portrait)
        if (isWide) {
            item(contentType = "heroAndQuickWide") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(0.95f)) {
                        HeroWaveCard(
                            isWaveActive = isWaveActive,
                            isWavePlaying = isWavePlaying,
                            activeWaveTitle = activeWaveTitle,
                            waveTuning = waveTuning,
                            onOpenTuner = onOpenWaveTuner,
                            onClick = onPlayMyWave,
                        )
                    }
                    quickShelfBlock(Modifier.weight(1.25f))
                }
            }
        } else {
            item(contentType = "heroWaveCard") {
                HeroWaveCard(
                    isWaveActive = isWaveActive,
                    isWavePlaying = isWavePlaying,
                    activeWaveTitle = activeWaveTitle,
                    waveTuning = waveTuning,
                    onOpenTuner = onOpenWaveTuner,
                    onClick = onPlayMyWave,
                )
            }
            item(contentType = "quickShelf") {
                quickShelfBlock(Modifier.fillMaxWidth())
            }
        }

        // Smart Playlists (2-column lazy grid on portrait phones so horizontal swipe returns cleanly to Player)
        if (smartPlaylists.isNotEmpty()) {
            item(contentType = "sectionHeader") {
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
        item(contentType = "sectionHeaderAction") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionTitle("${strings.playlistsSection} (${userPlaylists.size})")
                val deckColors = LocalPlatterDeckColors.current
                Surface(
                    onClick = { showCreateDialog = true },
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
                            Icons.Rounded.Add,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.create, fontSize = 12.sp, color = colorScheme.onSurface)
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
            item(contentType = "albumsRowSection") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    SectionTitle("${strings.albumsSection} (${albums.size})")
                    val deckColors = LocalPlatterDeckColors.current
                    val openAllAlbums = LocalOpenAllAlbumsSheet.current
                    Surface(
                        onClick = {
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
                    items(albums, key = { it.id }, contentType = { "albumCard" }) { crate ->
                        CollectionCard(
                            crate = crate,
                            isLiked = crate.isLiked || likedAlbumIds.contains(crate.id),
                            isPopular = crate.isPopular,
                            audioEnergyProvider = audioEnergyProvider,
                            onClick = { onOpenCrate(crate) },
                            modifier = Modifier.width(156.dp),
                        )
                    }
                }
            }
        }

        // Top Artists analytics card
        if (listeningStats.topArtists.isNotEmpty()) {
            item(contentType = "topArtistsSection") {
                TopArtistsSection(
                    snapshot = listeningStats,
                    onOpenArtist = onOpenArtist,
                    onShowAll = { showAllTopArtistsSheet = true },
                    onOpenRecap = onOpenRecap,
                )
            }
        }

        // Favorite Artists
        if (artists.isNotEmpty()) {
            item(contentType = "artistsRowSection") {
                SectionTitle("${strings.artistsSection} (${artists.size})")
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(artists, key = { it.id }, contentType = { "artistTile" }) { crate ->
                        ArtistTile(crate = crate, onClick = { onOpenCrate(crate) })
                    }
                }
            }
        }

        item(contentType = "bottomSpacer") { Spacer(modifier = Modifier.height(24.dp)) }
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
        ModalBottomSheet(
            onDismissRequest = { playlistActionTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = modalGlassContainerColor(deckColors.isDark, LocalModerateGlass.current),
            scrimColor = glassSheetScrimColor(deckColors.isDark),
            contentColor = colorScheme.onSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Playlist Header -> opens playlist
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            playlistActionTarget = null
                            onOpenCrate(target)
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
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

                // Quick Primary Pills: Play & Wave
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        onClick = {
                            playlistActionTarget = null
                            onPlayCrate(target)
                        },
                        shape = CircleShape,
                        color = colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.playPlaylistAction,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onPrimary,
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
                        color = Color.Transparent,
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .liquidGlassSurface(
                                shape = CircleShape,
                                isDark = deckColors.isDark,
                                tint = colorScheme.primary,
                            ),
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

                // Action Cards
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaylistMenuActionRow(
                        icon = Icons.Rounded.Image,
                        label = strings.changeCoverAction,
                        tint = colorScheme.onSurface,
                        iconTint = colorScheme.primary,
                        isDark = deckColors.isDark,
                        onClick = {
                            playlistActionTarget = null
                            onChangePlaylistCover(target)
                        },
                    )
                    val canManagePlaylist = target.ownerUid == null ||
                        accountUid == null ||
                        target.ownerUid == accountUid
                    if (canManagePlaylist) {
                        PlaylistMenuActionRow(
                            icon = Icons.Rounded.Edit,
                            label = strings.renameAction,
                            tint = colorScheme.onSurface,
                            iconTint = colorScheme.onSurfaceVariant,
                            isDark = deckColors.isDark,
                            onClick = {
                                playlistActionTarget = null
                                renamePlaylistDraft = target.title
                                playlistRenameTarget = target
                            },
                        )
                        PlaylistMenuActionRow(
                            icon = Icons.Rounded.DeleteOutline,
                            label = strings.deletePlaylistAction,
                            tint = colorScheme.error,
                            iconTint = colorScheme.error,
                            isDark = deckColors.isDark,
                            accentTint = colorScheme.error,
                            onClick = {
                                playlistActionTarget = null
                                playlistDeleteTarget = target
                            },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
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
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AllAlbumsSheet(
    albums: List<Crate>,
    likedAlbumIds: Set<String>,
    title: String = LocalPlatterStrings.current.albumsSection,
    audioEnergyProvider: () -> Float = { 0f },
    onSelectAlbum: (Crate) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val animationsActive = LocalPlatterAnimationsActive.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    val filteredAlbums = remember(albums, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) albums
        else albums.filter {
            it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
        }
    }
    val albumListState = rememberLazyListState()

    var entered by remember { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }
    val triggerDismiss: () -> Unit = {
        if (!isExiting) {
            isExiting = true
            entered = false
            scope.launch {
                delay(175L)
                onDismiss()
            }
        }
    }
    PlatformBackHandler(onBack = triggerDismiss)
    LaunchedEffect(Unit) { entered = true }

    val swipeState = rememberVerticalSheetSwipeState(
        isAtTop = { !albumListState.canScrollBackward },
        isScrollInProgress = { albumListState.isScrollInProgress },
        onDismiss = onDismiss,
    )
    val sheetShape = RoundedCornerShape(30.dp)
    val cardTintBorder = Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.48f)

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val maxSheetH = (maxHeight * 0.86f).coerceAtLeast(320.dp)
        AnimatedVisibility(
            visible = entered,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(glassSheetScrimColor(deckColors.isDark))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = triggerDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = entered,
            enter = slideInVertically(tween(240)) { it / 2 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(170)) { it / 2 } + fadeOut(tween(150)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp)
                    .heightIn(max = maxSheetH)
                    .imePadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .nestedScroll(swipeState.nestedScrollConnection)
                    .onSizeChanged { swipeState.sheetHeightPx = it.height.toFloat() },
            ) {
                Surface(
                    shape = sheetShape,
                    color = Color.Transparent,
                    contentColor = colorScheme.onSurface,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationY = swipeState.dragOffsetY.value.coerceAtLeast(0f)
                        }
                        .liquidGlass(
                            cornerRadius = 30.dp,
                            isDark = deckColors.isDark,
                            tint = Color.Transparent,
                            strong = true,
                            useContentBackdrop = true,
                            blurRadius = 18.dp,
                            refractionThickness = 18.dp,
                            dispersion = 4.4f,
                            glareFactor = 0.16f,
                            fresnelFactor = 0.06f,
                            shapeOverride = sheetShape,
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(swipeState.handleDragModifier)
                            .padding(top = 10.dp, bottom = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colorScheme.onSurfaceVariant.copy(alpha = 0.42f)),
                        )
                    }

                    Text(
                        text = "$title (${filteredAlbums.size})",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(swipeState.handleDragModifier),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    val keyboardController = LocalSoftwareKeyboardController.current
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(strings.filterByTitleOrAuthor, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = colorScheme.onSurfaceVariant) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = strings.clear, tint = colorScheme.onSurfaceVariant)
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .trackTextInputFocus(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White.copy(alpha = if (deckColors.isDark) 0.10f else 0.56f),
                            unfocusedContainerColor = Color.White.copy(alpha = if (deckColors.isDark) 0.07f else 0.42f),
                            focusedBorderColor = colorScheme.primary.copy(alpha = 0.72f),
                            unfocusedBorderColor = Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.50f),
                            focusedTextColor = colorScheme.onSurface,
                            unfocusedTextColor = colorScheme.onSurface,
                        ),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (filteredAlbums.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = strings.nothingFound,
                                color = colorScheme.onSurfaceVariant,
                                fontSize = 14.sp,
                            )
                        }
                    } else {
                        LazyColumn(
                            state = albumListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(filteredAlbums, key = { it.id }, contentType = { "albumListRow" }) { album ->
                                val isLiked = album.isLiked || likedAlbumIds.contains(album.id)
                                val likedPulseState = rememberLikedPulseAlphaState(isLiked)
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .likedPulseBorderAndTint(
                                            enabled = isLiked,
                                            alphaState = likedPulseState,
                                            cornerRadius = 18.dp,
                                            borderWidth = 1.4.dp,
                                            tintAlphaFactor = 0.04f,
                                        )
                                        .clickable { onSelectAlbum(album) },
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (deckColors.isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.36f),
                                    border = if (isLiked) null else BorderStroke(0.9.dp, cardTintBorder),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        VinylTrackCover(
                                            coverUrl = album.coverUrl(200),
                                            size = 52.dp,
                                            isActive = false,
                                            isPopular = album.isPopular,
                                            isPersonalTop = false,
                                            playCount = 0,
                                            playStatsPeriod = PlayStatsPeriod.ALL_TIME,
                                            showCornerRibbon = false,
                                            audioEnergyProvider = audioEnergyProvider,
                                            animateEffects = animationsActive,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = album.title,
                                                fontSize = 14.5.sp,
                                                lineHeight = 17.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colorScheme.onSurface,
                                                maxLines = 1,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .basicMarquee(iterations = if (animationsActive) Int.MAX_VALUE else 0),
                                            )
                                            val metaParts = buildList {
                                                if (album.subtitle.isNotBlank()) add(album.subtitle)
                                                if (album.trackCount > 0) add(strings.formatTrackCount(album.trackCount))
                                            }.joinToString(" · ")
                                            if (metaParts.isNotBlank()) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = metaParts,
                                                    fontSize = 12.sp,
                                                    lineHeight = 14.sp,
                                                    color = colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .basicMarquee(iterations = if (animationsActive) Int.MAX_VALUE else 0),
                                                )
                                            }
                                        }
                                        if (isLiked) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Icon(
                                                imageVector = Icons.Rounded.Favorite,
                                                contentDescription = null,
                                                tint = LikedPink,
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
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
private fun HeroWaveCard(
    isWaveActive: Boolean = false,
    isWavePlaying: Boolean = false,
    activeWaveTitle: String? = null,
    waveTuning: WaveTuning = WaveTuning(),
    onOpenTuner: () -> Unit = {},
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val tuningSummary = remember(waveTuning, strings) { formatWaveTuningSummary(waveTuning, strings) }
    val subtitleText = when {
        isWaveActive -> {
            val status = if (isWavePlaying) strings.wavePlayingNowLabel else strings.wavePausedLabel
            val customTitle = activeWaveTitle?.takeIf { it.isNotBlank() && it != strings.myWaveTitle }
            val hasCustomTuning = waveTuning.moodEnergy != null || waveTuning.diversity != null || waveTuning.language != null
            when {
                customTitle != null -> "$status · $customTitle"
                hasCustomTuning -> "$status · $tuningSummary"
                else -> status
            }
        }
        else -> tuningSummary
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                cornerRadius = 26.dp,
                isDark = deckColors.isDark,
                tint = colorScheme.primary,
                strong = true,
                useContentBackdrop = false,
                refractionThickness = 18.dp,
                dispersion = 4.4f,
            )
            .clickable { onClick() },
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        border = if (isWaveActive) BorderStroke(1.5.dp, colorScheme.primary.copy(alpha = 0.78f)) else null,
        shadowElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        0.0f to colorScheme.primary.copy(alpha = if (isWaveActive) (if (deckColors.isDark) 0.34f else 0.22f) else (if (deckColors.isDark) 0.24f else 0.14f)),
                        0.6f to Color.Transparent,
                        1.0f to colorScheme.primary.copy(alpha = if (isWaveActive) (if (deckColors.isDark) 0.22f else 0.14f) else (if (deckColors.isDark) 0.14f else 0.08f)),
                    ),
                )
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary.copy(alpha = 0.92f))
                            .clickable(onClick = onOpenTuner),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = tuningSummary,
                            tint = colorScheme.onPrimary,
                            modifier = Modifier.size(27.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenTuner)
                            .padding(end = 6.dp, top = 2.dp, bottom = 2.dp),
                    ) {
                        Text(
                            text = strings.myWaveTitle,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onSurface,
                        )
                        Text(
                            text = subtitleText,
                            fontSize = 12.sp,
                            color = if (isWaveActive) colorScheme.primary else colorScheme.onSurfaceVariant,
                            fontWeight = if (isWaveActive) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (isWavePlaying) colorScheme.primary else colorScheme.primary.copy(alpha = 0.18f),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isWavePlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isWavePlaying) strings.pauseDesc else strings.startMyWaveDesc,
                        tint = if (isWavePlaying) colorScheme.onPrimary else colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickCollectionTile(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    Surface(
        modifier = modifier
            .liquidGlass(
                cornerRadius = 24.dp,
                isDark = deckColors.isDark,
                tint = colorScheme.primary.copy(alpha = 0.42f),
                useContentBackdrop = false,
                refractionThickness = 16.dp,
                dispersion = 4.2f,
            )
            .clickable { onClick() },
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                icon()
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
            )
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
    val isPulsingLiked = crate.type == CrateType.ALBUM && isLiked
    val pulseAlphaState = rememberLikedPulseAlphaState(enabled = isPulsingLiked)
    val cardShape = RoundedCornerShape(16.dp)
    val cardBorder = when {
        isPulsingLiked -> null
        isPopular -> BorderStroke(1.6.dp, medalMetallicBrush(DiscMedalStyle.BRONZE))
        else -> BorderStroke(1.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.48f))
    }
    val crateDisplayTitle = strings.crateTitle(crate)

    Column(
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            val coverHeight = 132.dp
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(coverHeight)
                    .likedPulseBorderAndTint(
                        enabled = isPulsingLiked,
                        alphaState = pulseAlphaState,
                        cornerRadius = 16.dp,
                        borderWidth = 2.dp,
                    ),
                shape = cardShape,
                color = if (deckColors.isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.32f),
                border = cardBorder,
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
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colorScheme.surfaceVariant),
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
                        .padding(8.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(medalMetallicBrush(DiscMedalStyle.BRONZE))
                        .border(0.8.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                )
            }

            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.54f),
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.20f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
            ) {
                Text(
                    text = strings.formatTrackCount(crate.trackCount),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.5.sp,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = crateDisplayTitle,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (crate.subtitle.isNotBlank()) {
            Text(
                text = crate.subtitle,
                fontSize = 11.sp,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
            .width(120.dp)
            .liquidGlass(
                cornerRadius = 24.dp,
                isDark = deckColors.isDark,
                useContentBackdrop = false,
                refractionThickness = 16.dp,
            )
            .clickable { onClick() },
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(36.dp))
                    .background(colorScheme.surfaceVariant),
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
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rowItems.forEach { crate ->
            CollectionCard(
                crate = crate,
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
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
private fun PlaylistMenuActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    iconTint: Color,
    isDark: Boolean,
    accentTint: Color = Color.Transparent,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = RoundedCornerShape(14.dp),
                isDark = isDark,
                tint = accentTint,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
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
}
