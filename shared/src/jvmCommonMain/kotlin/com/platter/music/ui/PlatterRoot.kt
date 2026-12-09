package com.platter.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.platter.music.PlatterContainer
import com.platter.music.data.api.ArtistPageData
import com.platter.music.data.api.GlobalSearchResults
import com.platter.music.data.api.YandexMusicDeepLink
import com.platter.music.data.api.YandexMusicLinkParser
import com.platter.music.data.repository.MusicRepository
import com.platter.music.data.update.ReleaseUpdate
import com.platter.music.domain.ListeningRecap
import com.platter.music.domain.ListeningRecapCalculator
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.ThemeMode
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.playback.PlayerState
import com.platter.music.playback.RoomNoticeType
import com.platter.music.playback.RoomSyncRules
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.platformAmbientBlur
import com.platter.music.platform.platformDisableRgb565
import com.platter.music.platform.supportsAmbientImageBlur
import com.platter.music.ui.artist.ArtistScreen
import com.platter.music.ui.auth.AuthScreen
import com.platter.music.ui.collection.AllAlbumsSheet
import com.platter.music.ui.collection.AllAlbumsSheetRequest
import com.platter.music.ui.collection.CollectionScreen
import com.platter.music.ui.collection.LocalOpenAllAlbumsSheet
import com.platter.music.ui.components.AddToPlaylistDialog
import com.platter.music.ui.components.BeatWaterRipplesBackground
import com.platter.music.ui.components.CrossedHeartIcon
import com.platter.music.ui.components.FireworkBurstOverlay
import com.platter.music.ui.components.HoldReactionButton
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.ListeningRecapOverlay
import com.platter.music.ui.components.ListeningRoomSheet
import com.platter.music.ui.components.LocalLikedPulseAlpha
import com.platter.music.ui.components.LocalSharedFireClock
import com.platter.music.ui.components.TrackMenuSheet
import com.platter.music.ui.components.TrackStatsSheet
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.rememberSharedFireClock
import com.platter.music.ui.components.rememberSharedLikedPulseAlphaState
import com.platter.music.ui.components.rememberVerticalSheetSwipeState
import com.platter.music.ui.player.LocalOpenRepeatHoldMenu
import com.platter.music.ui.player.PlayerScreen
import com.platter.music.ui.player.RecordCrateSheet
import com.platter.music.ui.player.RepeatHoldContainer
import com.platter.music.ui.player.RepeatHoldMenuRequest
import com.platter.music.ui.player.RepeatHoldOverlayHost
import com.platter.music.ui.player.VerticalQueueReorderContainer
import com.platter.music.ui.player.WaveTunerSheet
import com.platter.music.ui.search.SearchScreen
import com.platter.music.ui.settings.SettingsScreen
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalGlassBgBackdrop
import com.platter.music.ui.theme.LocalGlassContentBackdrop
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.PlatterTheme
import com.platter.music.ui.theme.adaptColorSchemeForBackdrop
import com.platter.music.ui.theme.computeEffectiveBackdropColor
import com.platter.music.ui.theme.deckColorsFor
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassBackdropSource
import com.platter.music.ui.theme.rememberLiquidGlassBackdrop
import com.platter.music.ui.theme.resolveEffectiveDarkTheme
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class RootValueRef<T>(var value: T)

private enum class PlatterTab(val icon: ImageVector) {
    PLAYER(Icons.Rounded.Album),
    COLLECTION(Icons.Rounded.LibraryMusic),
}

private inline fun <T> runUiCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (ce: CancellationException) {
    throw ce
} catch (t: Throwable) {
    Result.failure(t)
}

@Composable
fun PlatterAppScreen(
    container: PlatterContainer,
    onEffectiveDarkChanged: (Boolean) -> Unit = {},
) {
    val settings by container.preferences.settings.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val coverIsLight by remember(container.playbackController) {
        container.playbackController.state
            .map { it.coverIsLight }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    val isDarkTheme = resolveEffectiveDarkTheme(
        themeMode = settings.themeMode,
        systemDark = systemDark,
        autoThemeFromCover = settings.autoThemeFromCover,
        coverIsLight = coverIsLight,
    )
    var effectiveDark by remember { mutableStateOf(isDarkTheme) }
    LaunchedEffect(isDarkTheme) {
        effectiveDark = isDarkTheme
    }
    LaunchedEffect(effectiveDark) {
        onEffectiveDarkChanged(effectiveDark)
    }

    CompositionLocalProvider(LocalPlatformUiActions provides container.uiActions) {
        PlatterTheme(
            darkTheme = isDarkTheme,
            useSystemDynamicColor = !settings.coverAccentEnabled,
            appLanguage = settings.appLanguage,
        ) {
            PlatterRoot(
                app = container,
                onEffectiveDarkChanged = { effectiveDark = it },
            )
        }
    }
}

@Composable
fun PlatterRoot(
    app: PlatterContainer,
    onEffectiveDarkChanged: (Boolean) -> Unit = {},
) {
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val baseColorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current

    var isAuthenticated by remember { mutableStateOf(app.repository.hasToken()) }
    var isAuthenticating by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { PlatterTab.entries.size })
    var showSearch by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showWaveTuner by remember { mutableStateOf(false) }
    var showRecap by remember { mutableStateOf(false) }
    var showListeningRoom by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var isMiniQueueExpanded by remember { mutableStateOf(false) }
    var fireworkBurstEpoch by remember { mutableIntStateOf(0) }
    var fireworkBurstIsLike by remember { mutableStateOf(true) }
    val queueOpenFractionState = remember { mutableFloatStateOf(0f) }
    var draggedEnqueueTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var draggedEnqueueRootPos by remember { mutableStateOf(Offset.Zero) }
    val miniPlayerBoundsRef = remember { RootValueRef<Rect?>(null) }
    val rootBoundsWidthRef = remember { RootValueRef(0f) }
    val rootBoundsHeightRef = remember { RootValueRef(0f) }
    val mainPagerSizeRef = remember { RootValueRef(IntSize.Zero) }
    val playerDiscPage0CenterRef = remember { RootValueRef<Offset?>(null) }
    var roomPrefillCode by remember { mutableStateOf<String?>(null) }
    var recapPeriod by remember { mutableStateOf(PlayStatsPeriod.MONTH) }
    var currentRecap by remember { mutableStateOf<ListeningRecap?>(null) }
    var isRecapLoading by remember { mutableStateOf(false) }
    var activeMenuTrack by remember { mutableStateOf<Track?>(null) }
    var activeMenuRemoveAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var activeAllAlbumsRequest by remember { mutableStateOf<AllAlbumsSheetRequest?>(null) }
    var activeRepeatMenuRequest by remember { mutableStateOf<RepeatHoldMenuRequest?>(null) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var statsTrack by remember { mutableStateOf<Track?>(null) }
    var playStatsPeriod by remember { mutableStateOf(PlayStatsPeriod.MONTH) }
    var isSyncing by remember { mutableStateOf(false) }
    var lastAnimatedSwapEpoch by remember { mutableIntStateOf(0) }
    val cycleStatsPeriod: () -> Unit = { playStatsPeriod = playStatsPeriod.next() }

    var hasAudioPermission by remember { mutableStateOf(uiActions.hasLocalAudioPermission()) }
    var pendingOpenLocalAfterPermission by remember { mutableStateOf(false) }

    var openedCrate by remember { mutableStateOf<Crate?>(null) }
    var openedCrateTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var isCrateLoading by remember { mutableStateOf(false) }
    fun launchCoverPicker(targetCrate: Crate) {
        uiActions.pickPlaylistCoverImage { result ->
            if (result == null) return@pickPlaylistCoverImage
            scope.launch {
                result.mapCatching { jpegBytes ->
                    app.repository.updatePlaylistCover(targetCrate, jpegBytes)
                }.onSuccess { updated ->
                    if (openedCrate?.id == updated.id) {
                        openedCrate = updated
                    }
                    snackbarHostState.showSnackbar(strings.playlistCoverUpdatedMsg)
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.playlistCoverFailedMsg)
                }
            }
        }
    }
    var showQueueSheet by remember { mutableStateOf(false) }

    // Artist Page state
    var openedArtistId by remember { mutableStateOf<Long?>(null) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(openedArtistId, openedCrate, showSearch) {
        if (openedArtistId != null || openedCrate != null || !showSearch) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
    var openedArtistName by remember { mutableStateOf("") }
    var artistPageData by remember { mutableStateOf<ArtistPageData?>(null) }
    var artistTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var artistTracksPage by remember { mutableIntStateOf(0) }
    var artistHasMore by remember { mutableStateOf(true) }
    var isArtistLoading by remember { mutableStateOf(false) }
    var isArtistLoadingMore by remember { mutableStateOf(false) }

    var searchResults by remember { mutableStateOf<GlobalSearchResults?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var artistLoadJob by remember { mutableStateOf<Job?>(null) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(showSearch) {
        if (!showSearch) {
            searchJob?.cancel()
            isSearching = false
            searchResults = null
        }
    }

    // Auto-update state
    var availableUpdate by remember { mutableStateOf<ReleaseUpdate?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateDownloadProgress by remember { mutableFloatStateOf(0f) }

    val settings by app.preferences.settings.collectAsStateWithLifecycle()
    val playerState by app.playbackController.state.collectAsStateWithLifecycle()
    val roomState by app.playbackController.roomState.collectAsStateWithLifecycle()
    val pendingRoomJoinCode by app.playbackController.pendingRoomJoinCode.collectAsStateWithLifecycle()
    val pendingYandexLink by app.playbackController.pendingYandexLink.collectAsStateWithLifecycle()
    val playbackLocked = !roomState.canControlPlayback
    val skipLocked = !roomState.canSkipTracks
    val editQueueLocked = !roomState.canEditQueue
    val changeSourceLocked = !roomState.canChangeSource

    LaunchedEffect(isAuthenticated, pendingRoomJoinCode) {
        if (isAuthenticated && pendingRoomJoinCode != null) {
            roomPrefillCode = app.playbackController.consumePendingRoomJoinCode()
            showListeningRoom = true
        }
    }

    val latestStrings by rememberUpdatedState(strings)
    LaunchedEffect(Unit) {
        app.playbackController.roomNotices.collect { notice ->
            val currentStrings = latestStrings
            val msg = when (notice.type) {
                RoomNoticeType.LOCAL_TRACK_BLOCKED -> currentStrings.roomLocalTrackBlockedMsg
                RoomNoticeType.GUEST_CONTROLS_LOCKED -> currentStrings.roomGuestControlsLockedMsg
                RoomNoticeType.GUEST_QUEUE_DISABLED -> currentStrings.roomGuestQueueDisabledMsg
                RoomNoticeType.PERMISSION_DENIED -> currentStrings.roomPermissionDeniedMsg
                RoomNoticeType.GUEST_ENQUEUED -> currentStrings.roomGuestEnqueuedMsg(
                    notice.actor ?: "Guest",
                    notice.detail.orEmpty(),
                )
                RoomNoticeType.REMOTE_SOURCE_CHANGED -> currentStrings.roomRemoteSourceChangedMsg(
                    notice.actor ?: "Participant",
                    notice.detail.orEmpty(),
                )
                RoomNoticeType.PERMISSIONS_UPDATED -> currentStrings.roomPermissionsUpdatedMsg(
                    notice.detail.orEmpty(),
                )
                RoomNoticeType.HOST_TRANSFERRED -> currentStrings.roomHostTransferredMsg(
                    notice.actor ?: currentStrings.roomHostBadge,
                )
                RoomNoticeType.ROOM_CLOSED_HOST_LEFT -> currentStrings.roomClosedHostLeftMsg
                RoomNoticeType.ROOM_CLOSED_HOST_TIMEOUT -> currentStrings.roomClosedHostTimeoutMsg
                RoomNoticeType.ROOM_NOT_FOUND -> currentStrings.roomNotFoundMsg
                RoomNoticeType.ROOM_UNAVAILABLE -> currentStrings.syncFailedMsg
                RoomNoticeType.ERROR -> notice.detail ?: currentStrings.syncFailedMsg
            }
            snackbarHostState.showSnackbar(msg)
        }
    }
    val crates by app.repository.cratesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val likedTrackIds by app.repository.likedIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val likedAlbumIds by app.repository.likedAlbumIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val likedArtistIds by app.repository.likedArtistIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val dislikedArtistIds by app.repository.dislikedArtistIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val wavePresets by app.repository.wavePresetsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val personalTopTrackIds by app.repository.personalTopIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val playScores by app.repository.playScoresFlow.collectAsStateWithLifecycle()
    val listeningStats by app.repository.listeningStatsFlow.collectAsStateWithLifecycle()
    val localDeviceTracks by app.repository.localDeviceTracksFlow.collectAsStateWithLifecycle()
    val offlineIds by app.repository.offlineTrackIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val offlineBytes by app.offlineManager.totalOfflineBytes.collectAsStateWithLifecycle(initialValue = 0L)
    val energyProvider = remember(app) { { app.scrubAudioBuffer.liveAudioEnergy } }
    val beatProvider = remember(app) { { app.scrubAudioBuffer.liveBeatPulse } }
    val currentArtistAvatarUrl by produceState<String?>(
        initialValue = null,
        key1 = playerState.currentTrack?.artistRefs?.firstOrNull()?.id,
        key2 = listeningStats,
        key3 = crates,
    ) {
        val firstArtist = playerState.currentTrack?.artistRefs?.firstOrNull()
        if (firstArtist == null) {
            value = null
            return@produceState
        }
        val cachedAvatar = app.repository.getKnownArtistAvatarUrl(firstArtist.id, 200)
            ?: crates.firstOrNull { it.type == CrateType.ARTIST && it.ownerUid == firstArtist.id }?.coverUrl(200)
            ?: formatYandexCoverUrl(
                listeningStats.topArtists.firstOrNull { it.artistId == firstArtist.id }?.coverUri,
                200,
            )
        value = cachedAvatar
        if (cachedAvatar == null) {
            val fetched = runCatching { app.repository.getArtistBriefInfo(firstArtist.id).coverUri }
                .getOrNull()
                ?.let { raw -> formatYandexCoverUrl(raw, 200) }
            if (fetched != null) value = fetched
        }
    }

    LaunchedEffect(showRecap, recapPeriod, listeningStats, personalTopTrackIds) {
        if (!showRecap) {
            currentRecap = null
            isRecapLoading = false
            return@LaunchedEffect
        }
        isRecapLoading = true
        val computed = withContext(Dispatchers.Default) {
            val priorityIds = listeningStats.trackStats.values
                .sortedByDescending { it.countFor(recapPeriod) }
                .take(12)
                .map { it.trackId }
            val (tracksMap, events) = app.repository.loadRecapContext(
                trackIds = listeningStats.trackStats.keys,
                priorityTrackIds = priorityIds,
            )
            ListeningRecapCalculator.compute(
                period = recapPeriod,
                snapshot = listeningStats,
                tracksById = tracksMap,
                playEvents = events,
                personalTopTrackIds = personalTopTrackIds,
            )
        }
        currentRecap = computed
        isRecapLoading = false
    }

    fun openRecap(initialPeriod: PlayStatsPeriod = playStatsPeriod) {
        recapPeriod = initialPeriod
        showRecap = true
    }

    fun requestAudioPermissionAndMaybeOpen() {
        uiActions.requestLocalAudioPermission { granted ->
            hasAudioPermission = granted || uiActions.hasLocalAudioPermission()
            if (hasAudioPermission) {
                scope.launch {
                    val tracks = app.repository.refreshLocalDeviceTracks()
                    if (pendingOpenLocalAfterPermission) {
                        pendingOpenLocalAfterPermission = false
                        val localCrate = Crate(
                            id = MusicRepository.LOCAL_DEVICE_CRATE_ID,
                            type = CrateType.LOCAL_DEVICE,
                            title = strings.onDeviceTitle,
                            subtitle = strings.onDeviceSubtitle,
                            trackCount = tracks.size,
                        )
                        openedCrate = localCrate
                        openedCrateTracks = tracks
                    }
                }
            } else {
                pendingOpenLocalAfterPermission = false
                scope.launch {
                    snackbarHostState.showSnackbar(strings.audioPermissionNeededMsg)
                }
            }
        }
    }

    // Silent update check + local media scan on startup
    LaunchedEffect(Unit) {
        if (hasAudioPermission) {
            launch { app.repository.refreshLocalDeviceTracks() }
        }
        runCatching { uiActions.checkLatestUpdate() }
            .onSuccess { if (it != null) availableUpdate = it }
    }

    LaunchedEffect(isAuthenticated) {
        if (isAuthenticated) {
            isSyncing = true
            runCatching { app.repository.syncLibrary() }
            isSyncing = false
        }
    }

    LaunchedEffect(isAuthenticated, settings.autoSyncAcrossDevices) {
        if (isAuthenticated && settings.autoSyncAcrossDevices) {
            app.playbackController.startRemoteSync()
        } else {
            app.playbackController.stopRemoteSync()
        }
    }

    LaunchedEffect(playerState.errorMessage) {
        val msg = playerState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        app.playbackController.clearError()
    }

    if (!isAuthenticated) {
        AuthScreen(
            isLoading = isAuthenticating,
            errorMessage = authError,
            onSubmitToken = { token ->
                scope.launch {
                    isAuthenticating = true
                    authError = null
                    runUiCatching { app.repository.authenticateWithToken(token) }
                        .onSuccess {
                            isAuthenticated = true
                            app.playbackController.playWave()
                        }
                        .onFailure { err ->
                            authError = err.localizedMessage ?: strings.authFailed
                        }
                    isAuthenticating = false
                }
            },
        )
        return
    }

    fun openArtist(artistId: Long, name: String) {
        openedCrate = null
        showQueueSheet = false
        openedArtistId = artistId
        openedArtistName = name
        artistPageData = null
        artistTracks = emptyList()
        artistTracksPage = 0
        artistHasMore = false
        isArtistLoading = true
        isArtistLoadingMore = false
        artistLoadJob?.cancel()
        var job: Job? = null
        job = scope.launch {
            val pageSize = 100
            try {
                val briefDeferred = async {
                    runUiCatching { app.repository.getArtistBriefInfo(artistId) }
                }
                val page0Deferred = async {
                    runUiCatching { app.repository.getArtistTracksPage(artistId, page = 0, pageSize = pageSize) }
                }
                val briefRes = briefDeferred.await()
                val page0Res = page0Deferred.await()
                val brief = briefRes.getOrNull()
                if (brief == null && page0Res.isFailure) {
                    val err = briefRes.exceptionOrNull() ?: page0Res.exceptionOrNull()
                    if (openedArtistId == artistId) {
                        snackbarHostState.showSnackbar(err?.localizedMessage ?: strings.artistLoadFailedMsg)
                    }
                    return@launch
                }
                val page0 = page0Res.getOrDefault(emptyList())
                if (openedArtistId != artistId) return@launch
                if (brief != null) artistPageData = brief
                val initialMerged = if (page0.isNotEmpty()) page0 else brief?.popularTracks.orEmpty()
                artistTracks = initialMerged
                artistTracksPage = 0
                isArtistLoading = false
                artistHasMore = page0.size >= pageSize
            } finally {
                if (artistLoadJob === job && openedArtistId == artistId) {
                    isArtistLoading = false
                    isArtistLoadingMore = false
                }
            }
        }
        artistLoadJob = job
    }

    fun loadMoreArtistTracks() {
        val aid = openedArtistId ?: return
        if (isArtistLoadingMore || !artistHasMore) return
        isArtistLoadingMore = true
        val pageSize = 100
        val nextPage = artistTracksPage + 1
        scope.launch {
            try {
                runUiCatching { app.repository.getArtistTracksPage(aid, page = nextPage, pageSize = pageSize) }
                    .onSuccess { more ->
                        if (openedArtistId == aid) {
                            if (more.isNotEmpty()) {
                                val existing = artistTracks.mapTo(HashSet()) { it.id }
                                artistTracks = artistTracks + more.filter { existing.add(it.id) }
                                artistTracksPage = nextPage
                            }
                            artistHasMore = more.size >= pageSize
                        }
                    }
            } finally {
                if (openedArtistId == aid) {
                    isArtistLoadingMore = false
                }
            }
        }
    }

    fun openCrate(crate: Crate) {
        if (crate.type == CrateType.MY_WAVE) {
            app.playbackController.playWave()
            showSearch = false
            scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
            return
        }
        if (crate.type == CrateType.ARTIST && crate.ownerUid != null) {
            openArtist(crate.ownerUid, crate.title)
            return
        }
        showQueueSheet = false
        openedCrate = crate
        openedCrateTracks = emptyList()
        isCrateLoading = true
        scope.launch {
            // Fast cache-first render so large playlists appear immediately
            val cached = runCatching { app.repository.getCachedCrateTracks(crate) }.getOrDefault(emptyList())
            if (openedCrate?.id != crate.id) return@launch
            if (cached.isNotEmpty()) {
                openedCrateTracks = cached
                isCrateLoading = false
            }
            runUiCatching { app.repository.loadCrateTracks(crate) }
                .onSuccess { (updatedCrate, tracks) ->
                    if (openedCrate?.id == crate.id) {
                        openedCrate = updatedCrate
                        openedCrateTracks = tracks
                    }
                }
                .onFailure { err ->
                    if (cached.isEmpty()) {
                        snackbarHostState.showSnackbar(err.localizedMessage ?: strings.playlistOpenFailedMsg)
                    }
                }
            if (openedCrate?.id == crate.id) {
                isCrateLoading = false
            }
        }
    }

    fun playCrateFromStart(crate: Crate) {
        scope.launch {
            val cached = runCatching { app.repository.getCachedCrateTracks(crate) }.getOrDefault(emptyList())
            val resolved = runUiCatching { app.repository.loadCrateTracks(crate) }.getOrNull()
            val targetCrate = resolved?.first ?: crate
            val tracks = resolved?.second?.takeIf { it.isNotEmpty() } ?: cached
            if (tracks.isNotEmpty()) {
                app.playbackController.playCrate(targetCrate, tracks, 0)
                pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal)
            } else {
                snackbarHostState.showSnackbar(strings.playlistOpenFailedMsg)
            }
        }
    }

    fun handleRenamePlaylist(crate: Crate, newTitle: String) {
        scope.launch {
            runUiCatching { app.repository.renamePlaylist(crate, newTitle) }
                .onSuccess { updated ->
                    if (openedCrate?.id == updated.id) {
                        openedCrate = updated
                    }
                    snackbarHostState.showSnackbar(strings.playlistRenamedMsg)
                }
                .onFailure { err ->
                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.playlistCreateFailedMsg())
                }
        }
    }

    fun handleDeletePlaylist(crate: Crate) {
        scope.launch {
            runUiCatching { app.repository.deletePlaylist(crate) }
                .onSuccess {
                    if (openedCrate?.id == crate.id) {
                        openedCrate = null
                    }
                    snackbarHostState.showSnackbar(strings.playlistDeletedMsg)
                }
                .onFailure { err ->
                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.removeTrackFailedMsg)
                }
        }
    }

    fun openAlbumForTrack(track: Track) {
        val albumId = track.albumId?.toLongOrNull() ?: return
        val crate = Crate(
            id = "alb_$albumId",
            type = CrateType.ALBUM,
            title = track.albumTitle?.takeIf { it.isNotBlank() } ?: track.title,
            subtitle = track.artists,
            coverUri = track.coverUri,
            ownerUid = albumId,
            isLiked = likedAlbumIds.contains("alb_$albumId"),
        )
        openCrate(crate)
    }

    fun openLocalDeviceCrate() {
        val localCrate = Crate(
            id = MusicRepository.LOCAL_DEVICE_CRATE_ID,
            type = CrateType.LOCAL_DEVICE,
            title = strings.onDeviceTitle,
            subtitle = strings.onDeviceSubtitle,
            trackCount = localDeviceTracks.size,
        )
        if (!uiActions.hasLocalAudioPermission()) {
            pendingOpenLocalAfterPermission = true
            requestAudioPermissionAndMaybeOpen()
            return
        }
        hasAudioPermission = true
        openCrate(localCrate)
    }

    fun toggleLikeAlbum(crate: Crate) {
        scope.launch {
            runUiCatching { app.repository.toggleLikeAlbum(crate) }
                .onSuccess { updated ->
                    if (openedCrate?.id == updated.id) {
                        openedCrate = updated
                    }
                }
                .onFailure { err ->
                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.albumLikeFailedMsg)
                }
        }
    }

    fun handleLongPressTrack(track: Track) {
        activeMenuRemoveAction = null
        activeMenuTrack = track
    }

    fun startWaveFromCrate(crate: Crate) {
        val seeds = when (crate.type) {
            CrateType.ARTIST -> listOf("artist:${crate.ownerUid}")
            CrateType.ALBUM -> listOf("album:${crate.ownerUid}")
            CrateType.USER_PLAYLIST, CrateType.SMART_PLAYLIST ->
                if (crate.ownerUid != null && crate.kind != null) {
                    listOf("playlist:${crate.ownerUid}_${crate.kind}")
                } else {
                    listOf("user:onyourwave")
                }
            else -> crate.seeds.ifEmpty { listOf("user:onyourwave") }
        }
        app.playbackController.playWave(seeds = seeds, title = "${strings.vibeWavePrefix}${crate.title}")
        showSearch = false
        scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
    }

    LaunchedEffect(isAuthenticated, pendingYandexLink) {
        if (!isAuthenticated || pendingYandexLink == null) return@LaunchedEffect
        val rawUrl = app.playbackController.consumePendingYandexLink() ?: return@LaunchedEffect
        // Launch in root scope because clearing pendingYandexLink cancels this LaunchedEffect key.
        scope.launch {
            val initialParsed = YandexMusicLinkParser.parse(rawUrl) ?: return@launch
            val link = if (initialParsed is YandexMusicDeepLink.DeferredRedirect) {
                app.repository.resolveYandexDeepLink(initialParsed)
            } else {
                initialParsed
            }
            if (link == null) {
                snackbarHostState.showSnackbar(strings.linkOpenFailedMsg)
                return@launch
            }
            when (link) {
                is YandexMusicDeepLink.TrackLink -> {
                    if (changeSourceLocked) {
                        val tr = runUiCatching { app.repository.loadExternalTrack(link.trackId, link.albumId) }.getOrNull()
                        if (tr != null) {
                            activeMenuRemoveAction = null
                            activeMenuTrack = tr
                        } else {
                            snackbarHostState.showSnackbar(strings.linkOpenFailedMsg)
                        }
                    } else {
                        val albId = link.albumId?.toLongOrNull()
                        val albumPair = if (albId != null) {
                            runUiCatching { app.repository.loadExternalAlbum(albId) }.getOrNull()
                        } else {
                            null
                        }
                        val idxInAlbum = albumPair?.second?.indexOfFirst { it.id == link.trackId }?.takeIf { it >= 0 }
                        if (albumPair != null && idxInAlbum != null) {
                            showSearch = false
                            openedCrate = null
                            openedArtistId = null
                            showQueueSheet = false
                            app.playbackController.playCrate(albumPair.first, albumPair.second, idxInAlbum)
                            pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal)
                        } else {
                            val tr = runUiCatching { app.repository.loadExternalTrack(link.trackId, link.albumId) }.getOrNull()
                            if (tr != null) {
                                showSearch = false
                                openedCrate = null
                                openedArtistId = null
                                showQueueSheet = false
                                app.playbackController.playSingleTrack(tr)
                                pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal)
                            } else {
                                snackbarHostState.showSnackbar(strings.linkOpenFailedMsg)
                            }
                        }
                    }
                }

                is YandexMusicDeepLink.AlbumLink -> {
                    showSearch = false
                    showQueueSheet = false
                    openedArtistId = null
                    val placeholder = Crate(
                        id = "alb_${link.albumId}",
                        type = CrateType.ALBUM,
                        title = "…",
                        ownerUid = link.albumId,
                        isLiked = likedAlbumIds.contains("alb_${link.albumId}"),
                    )
                    openedCrate = placeholder
                    openedCrateTracks = emptyList()
                    isCrateLoading = true
                    runUiCatching { app.repository.loadExternalAlbum(link.albumId) }
                        .onSuccess { (crate, tracks) ->
                            if (openedCrate?.id == placeholder.id) {
                                openedCrate = crate
                                openedCrateTracks = tracks
                            }
                        }
                        .onFailure { err ->
                            if (openedCrate?.id == placeholder.id) openedCrate = null
                            snackbarHostState.showSnackbar(err.localizedMessage ?: strings.linkOpenFailedMsg)
                        }
                    if (openedCrate?.id == placeholder.id) isCrateLoading = false
                }

                is YandexMusicDeepLink.ArtistLink -> {
                    showSearch = false
                    openArtist(link.artistId, "")
                }

                is YandexMusicDeepLink.PlaylistLink -> {
                    showSearch = false
                    showQueueSheet = false
                    openedArtistId = null
                    val tempId = "ext_pl_${link.ownerLoginOrUid ?: ""}_${link.kind ?: 0}_${link.playlistUuid ?: ""}"
                    val placeholder = Crate(
                        id = tempId,
                        type = CrateType.USER_PLAYLIST,
                        title = "…",
                        kind = link.kind,
                        seeds = listOfNotNull(link.playlistUuid?.let { "uuid:$it" }),
                    )
                    openedCrate = placeholder
                    openedCrateTracks = emptyList()
                    isCrateLoading = true
                    runUiCatching {
                        app.repository.loadExternalPlaylist(link.ownerLoginOrUid, link.kind, link.playlistUuid)
                    }
                        .onSuccess { (crate, tracks) ->
                            if (openedCrate?.id == tempId) {
                                openedCrate = crate
                                openedCrateTracks = tracks
                            }
                        }
                        .onFailure { err ->
                            if (openedCrate?.id == tempId) openedCrate = null
                            snackbarHostState.showSnackbar(err.localizedMessage ?: strings.playlistOpenFailedMsg)
                        }
                    if (openedCrate?.id == tempId) isCrateLoading = false
                }

                YandexMusicDeepLink.MyWaveLink -> {
                    if (!changeSourceLocked) {
                        showSearch = false
                        openedCrate = null
                        openedArtistId = null
                        showQueueSheet = false
                        app.playbackController.playWave()
                        pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal)
                    } else {
                        snackbarHostState.showSnackbar(strings.roomPermissionDeniedMsg)
                    }
                }

                is YandexMusicDeepLink.DeferredRedirect -> Unit
            }
        }
    }

    val baseDeckColors = LocalPlatterDeckColors.current
    val coverPrimaryTarget = if (settings.coverAccentEnabled) {
        playerState.coverPrimaryArgb?.let(::Color) ?: baseColorScheme.primary
    } else {
        baseColorScheme.primary
    }
    val coverSecondaryTarget = if (settings.coverAccentEnabled) {
        playerState.coverSecondaryArgb?.let(::Color) ?: baseColorScheme.secondaryContainer
    } else {
        baseColorScheme.secondaryContainer
    }
    val coverAccentOverride = if (settings.coverAccentEnabled) {
        playerState.coverPrimaryArgb?.let(::Color)
    } else {
        null
    }
    val coverSecondaryOverride = if (settings.coverAccentEnabled) {
        playerState.coverSecondaryArgb?.let(::Color)
    } else {
        null
    }
    val bgTopColorState = animateColorAsState(
        targetValue = coverPrimaryTarget,
        animationSpec = tween(700),
        label = "playerBgTop",
    )
    val bgMidColorState = animateColorAsState(
        targetValue = coverSecondaryTarget,
        animationSpec = tween(700),
        label = "playerBgMid",
    )
    val hasTrackBackdrop = !showRecap && playerState.currentTrack != null
    val bgIntensityState = animateFloatAsState(
        targetValue = if (hasTrackBackdrop) 1f else 0f,
        animationSpec = tween(450),
        label = "playerBgIntensity",
    )
    val targetBackdropIntensity = if (hasTrackBackdrop) 1f else 0f
    val targetTopAlpha = (if (baseDeckColors.isDark) 0.66f else 0.46f) * targetBackdropIntensity
    val targetMidAlpha = (if (baseDeckColors.isDark) 0.42f else 0.28f) * targetBackdropIntensity
    val targetLowAlpha = (if (baseDeckColors.isDark) 0.16f else 0.10f) * targetBackdropIntensity

    val effectiveBackdropColor = remember(
        baseColorScheme.background,
        coverPrimaryTarget,
        coverSecondaryTarget,
        targetTopAlpha,
        targetMidAlpha,
        targetLowAlpha,
    ) {
        computeEffectiveBackdropColor(
            baseBackground = baseColorScheme.background,
            topColor = coverPrimaryTarget,
            midColor = coverSecondaryTarget,
            topAlpha = targetTopAlpha,
            midAlpha = targetMidAlpha,
            lowAlpha = targetLowAlpha,
        )
    }
    val (colorScheme, effectiveIsDark) = remember(
        baseColorScheme,
        effectiveBackdropColor,
        coverAccentOverride,
        coverSecondaryOverride,
    ) {
        adaptColorSchemeForBackdrop(
            base = baseColorScheme,
            effectiveBackdrop = effectiveBackdropColor,
            accentOverride = coverAccentOverride,
            secondaryOverride = coverSecondaryOverride,
        )
    }
    val navGlassTint = colorScheme.primary.copy(
        alpha = if (settings.coverAccentEnabled && playerState.coverPrimaryArgb != null) 0.90f else 0.35f,
    )
    val deckColors = deckColorsFor(effectiveIsDark)
    LaunchedEffect(effectiveIsDark) {
        onEffectiveDarkChanged(effectiveIsDark)
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bgBackdrop = rememberLiquidGlassBackdrop()
    val contentBackdrop = rememberLiquidGlassBackdrop()
    val ambientCoverUrl = playerState.currentTrack?.coverUrl(200)
    val platformContext = LocalPlatformContext.current
    val ambientCoverRequest = remember(ambientCoverUrl, platformContext) {
        ambientCoverUrl?.let { url ->
            ImageRequest.Builder(platformContext)
                .data(url)
                .size(160)
                .platformDisableRgb565()
                .crossfade(false)
                .build()
        }
    }

    val activeSheetCrate = openedCrate ?: if (showQueueSheet) playerState.activeCrate else null
    val showingQueueSheet = openedCrate == null && showQueueSheet && playerState.activeCrate != null
    val showFloatingMiniPlayer = !showRecap &&
        !showSettings &&
        !showingQueueSheet &&
        playerState.currentTrack != null &&
        (pagerState.currentPage == PlatterTab.COLLECTION.ordinal ||
            showSearch ||
            openedArtistId != null ||
            activeSheetCrate != null)
    LaunchedEffect(showFloatingMiniPlayer, pagerState.currentPage, playerState.queue.size) {
        if (!showFloatingMiniPlayer || pagerState.currentPage == PlatterTab.PLAYER.ordinal || playerState.queue.isEmpty()) {
            isMiniQueueExpanded = false
        }
    }

    LaunchedEffect(showingQueueSheet) {
        if (!showingQueueSheet) queueOpenFractionState.floatValue = 0f
    }

    val likedPulseNeeded = !showSettings &&
        !showRecap &&
        (pagerState.currentPage == PlatterTab.COLLECTION.ordinal || showSearch || openedArtistId != null)
    val sharedLikedPulseAlpha = rememberSharedLikedPulseAlphaState(enabled = likedPulseNeeded)
    val sharedFireClock = rememberSharedFireClock(enabled = true, energyProvider = energyProvider)

    val openAllAlbumsSheet = remember { { req: AllAlbumsSheetRequest -> activeAllAlbumsRequest = req } }
    val openRepeatHoldMenu = remember { { req: RepeatHoldMenuRequest -> activeRepeatMenuRequest = req } }

    MaterialTheme(colorScheme = colorScheme) {
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onBackground,
            LocalPlatterDeckColors provides deckColors,
            LocalGlassBgBackdrop provides bgBackdrop,
            LocalGlassContentBackdrop provides contentBackdrop,
            LocalModerateGlass provides settings.moderateGlassEnabled,
            LocalLikedPulseAlpha provides sharedLikedPulseAlpha,
            LocalSharedFireClock provides sharedFireClock,
            LocalOpenAllAlbumsSheet provides openAllAlbumsSheet,
            LocalOpenRepeatHoldMenu provides openRepeatHoldMenu,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        rootBoundsWidthRef.value = coords.size.width.toFloat()
                        rootBoundsHeightRef.value = coords.size.height.toFloat()
                    },
            ) {
                val isLandscape = maxWidth > maxHeight && maxWidth >= 520.dp
                LaunchedEffect(isLandscape) {
                    pagerState.scrollToPage(pagerState.currentPage)
                    playerDiscPage0CenterRef.value = null
                }
                val bottomNavBaseEligible = !isLandscape &&
                    openedArtistId == null &&
                    openedCrate == null &&
                    !showSettings &&
                    !showRecap
                val isBottomNavVisible = bottomNavBaseEligible && !showingQueueSheet
                val dropHoverRadiusPx = with(LocalDensity.current) { 64.dp.toPx() }
                val visualChipProbeOffsetPx = with(LocalDensity.current) { 26.dp.toPx() }
                val showDragDropDock = !showFloatingMiniPlayer && draggedEnqueueTracks.isNotEmpty()
                val dropTargetActive = showFloatingMiniPlayer || showDragDropDock
                fun isOverDropBounds(pos: Offset): Boolean {
                    val expanded = miniPlayerBoundsRef.value?.inflate(dropHoverRadiusPx) ?: return false
                    return expanded.contains(pos) || expanded.contains(pos.copy(y = pos.y - visualChipProbeOffsetPx))
                }
                val miniPlayerDropHovered by remember(dropTargetActive, dropHoverRadiusPx) {
                    derivedStateOf {
                        draggedEnqueueTracks.isNotEmpty() &&
                            dropTargetActive &&
                            isOverDropBounds(draggedEnqueueRootPos)
                    }
                }
                val handleDragTracksToQueueStart: (List<Track>, Offset) -> Unit = { tracksToDrag, pos ->
                    draggedEnqueueTracks = tracksToDrag
                    draggedEnqueueRootPos = pos
                }
                val handleDragTracksToQueueMove: (Offset) -> Unit = { pos ->
                    draggedEnqueueRootPos = pos
                }
                val handleDragTracksToQueueEnd: (List<Track>, Offset) -> Unit = { tracksToDrop, pos ->
                    val droppedOnMiniPlayer = dropTargetActive && isOverDropBounds(pos)
                    draggedEnqueueTracks = emptyList()
                    if (droppedOnMiniPlayer && tracksToDrop.isNotEmpty()) {
                        app.playbackController.addAllToQueue(tracksToDrop)
                        scope.launch {
                            val msg = if (tracksToDrop.size == 1) {
                                "${strings.addToQueueAction}: ${tracksToDrop.first().title}"
                            } else {
                                strings.addedTracksToQueueMsg(tracksToDrop.size)
                            }
                            snackbarHostState.showSnackbar(msg)
                        }
                    }
                }
                val handleDragTracksToQueueCancel: () -> Unit = {
                    draggedEnqueueTracks = emptyList()
                }
                val navNeedsContentBackdrop by remember(showSearch, showLyrics, pagerState) {
                    derivedStateOf {
                        showSearch ||
                            showLyrics ||
                            pagerState.currentPage != PlatterTab.PLAYER.ordinal ||
                            kotlin.math.abs(pagerState.currentPageOffsetFraction) > 0.005f
                    }
                }
                val needsContentBackdrop by remember(
                    showSettings,
                    showRecap,
                    showFloatingMiniPlayer,
                    showDragDropDock,
                    activeSheetCrate,
                    showWaveTuner,
                    showListeningRoom,
                    activeMenuTrack,
                    activeAllAlbumsRequest,
                    activeRepeatMenuRequest,
                    bottomNavBaseEligible,
                    showingQueueSheet,
                ) {
                    derivedStateOf {
                        !showSettings &&
                            !showRecap &&
                            (showFloatingMiniPlayer ||
                                showDragDropDock ||
                                activeSheetCrate != null ||
                                showWaveTuner ||
                                showListeningRoom ||
                                activeMenuTrack != null ||
                                activeAllAlbumsRequest != null ||
                                activeRepeatMenuRequest != null ||
                                (bottomNavBaseEligible &&
                                    navNeedsContentBackdrop &&
                                    (!showingQueueSheet || queueOpenFractionState.floatValue < 0.99f)))
                    }
                }
                // Keep player clearance constant when Queue opens/closes so the disc and controls do not shift vertically.
                val navBarClearance = if (bottomNavBaseEligible) 64.dp else 0.dp
                val miniPlayerClearance = if (showFloatingMiniPlayer) 86.dp else 0.dp
                val scrollBottomClearance = navBarClearance + miniPlayerClearance
                val targetFloatingBottom = if (isBottomNavVisible) 66.dp else 10.dp
                val floatingVisible = showFloatingMiniPlayer || showDragDropDock
                val floatingBottomOffsetAnim = remember { Animatable(targetFloatingBottom, Dp.VectorConverter) }
                val wasFloatingVisibleRef = remember { booleanArrayOf(floatingVisible) }
                LaunchedEffect(floatingVisible, targetFloatingBottom) {
                    val wasVisible = wasFloatingVisibleRef[0]
                    wasFloatingVisibleRef[0] = floatingVisible
                    if (floatingVisible) {
                        if (!wasVisible) {
                            floatingBottomOffsetAnim.snapTo(targetFloatingBottom)
                        } else {
                            floatingBottomOffsetAnim.animateTo(targetFloatingBottom, tween(220))
                        }
                    }
                }

                PlatformBackHandler(
                    enabled = !showSearch &&
                        !showSettings &&
                        !showRecap &&
                        openedArtistId == null &&
                        activeSheetCrate == null &&
                        pagerState.currentPage != PlatterTab.PLAYER.ordinal,
                ) {
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                }

        val parentAnimationsActive = LocalPlatterAnimationsActive.current
        val mainPagerArea: @Composable (Modifier) -> Unit = { areaModifier ->
            Box(
                modifier = areaModifier.onGloballyPositioned { mainPagerSizeRef.value = it.size },
            ) {
                val pagerContent: @Composable PagerScope.(Int) -> Unit = { page ->
                    val isPageVisible = pagerState.currentPage == page &&
                        !showSearch &&
                        openedArtistId == null &&
                        !showSettings &&
                        !showRecap
                    CompositionLocalProvider(
                        LocalPlatterAnimationsActive provides (parentAnimationsActive && isPageVisible),
                    ) {
                        Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                            when (PlatterTab.entries[page]) {
                            PlatterTab.PLAYER -> {
                                val desktopVolume by app.playbackController.volumeFlow.collectAsStateWithLifecycle()
                                PlayerScreen(
                                    playerState = playerState,
                                    positionMsFlow = app.playbackController.positionMsFlow,
                                    hapticsEnabled = settings.hapticsEnabled,
                                    likedTrackIds = likedTrackIds,
                                    personalTopTrackIds = personalTopTrackIds,
                                    playScores = playScores,
                                    playStatsPeriod = playStatsPeriod,
                                    listeningStats = listeningStats,
                                    lastAnimatedSwapEpoch = lastAnimatedSwapEpoch,
                                    onSwapEpochAnimated = { lastAnimatedSwapEpoch = it },
                                    onCyclePlayStatsPeriod = cycleStatsPeriod,
                                    onOpenTrackStats = { statsTrack = it },
                                    showLyrics = showLyrics,
                                    onToggleLyrics = { showLyrics = !showLyrics },
                                    artistAvatarUrl = currentArtistAvatarUrl,
                                    onCycleRepeat = { app.playbackController.cycleRepeatMode() },
                                    onSetRepeatMode = { mode -> app.playbackController.setRepeatMode(mode) },
                                    onShuffleQueue = { app.playbackController.shuffleQueue() },
                                    onReverseQueue = { app.playbackController.reverseQueue() },
                                    onFireworkBurst = { isLike ->
                                        fireworkBurstIsLike = isLike
                                        fireworkBurstEpoch++
                                    },
                                    roomState = roomState,
                                    onOpenRoom = { showListeningRoom = true },
                                    onOpenSearch = { showSearch = true },
                                    audioEnergyProvider = energyProvider,
                                    beatPulseProvider = beatProvider,
                                    onTogglePlayPause = { app.playbackController.togglePlayPause() },
                                    onBeginScrub = { app.playbackController.beginPlatterScrub() },
                                    onScrubPosition = { ms -> app.playbackController.updateScrubPosition(ms) },
                                    onEndScrub = { ms -> app.playbackController.endPlatterScrub(ms) },
                                    onScrubVelocity = { vel -> app.playbackController.updateScrubVelocity(vel) },
                                    onCommitLiveSwipeNext = {
                                        app.playbackController.commitLiveSwipeNext()
                                        lastAnimatedSwapEpoch = app.playbackController.state.value.recordSwapEpoch
                                    },
                                    onCommitLiveSwipePrev = {
                                        app.playbackController.commitLiveSwipePrev()
                                        lastAnimatedSwapEpoch = app.playbackController.state.value.recordSwapEpoch
                                    },
                                    onSeekToMs = { ms -> app.playbackController.seekToMs(ms) },
                                    onPrev = { app.playbackController.skipPrevious() },
                                    onNext = { app.playbackController.skipNext() },
                                    onToggleLike = { app.playbackController.toggleLikeCurrent() },
                                    onToggleDislike = { app.playbackController.toggleDislikeCurrent() },
                                    onSelectQueueIndex = { idx -> app.playbackController.selectQueueIndex(idx) },
                                    onMoveQueueTrack = { from, to -> app.playbackController.moveQueueTrack(from, to) },
                                    onOpenQueue = { showQueueSheet = true },
                                    onStartWave = { seeds, title, tuning ->
                                        app.playbackController.playWave(seeds, title, tuning)
                                    },
                                    onOpenArtist = ::openArtist,
                                    onOpenAlbum = ::openAlbumForTrack,
                                    onLongPressTrack = ::handleLongPressTrack,
                                    onOpenTrackMenu = ::handleLongPressTrack,
                                    volume = desktopVolume,
                                    onVolumeChange = app.playbackController::setVolume,
                                    onToggleMute = app.playbackController::toggleMute,
                                    onTakeOverRemotePlayback = app.playbackController::takeOverRemotePlayback,
                                    bottomNavClearance = navBarClearance,
                                    onDeckCenterChanged = { rawCenter ->
                                        if (!pagerState.isScrollInProgress &&
                                            pagerState.currentPage == 0 &&
                                            kotlin.math.abs(pagerState.currentPageOffsetFraction) < 0.001f
                                        ) {
                                            playerDiscPage0CenterRef.value = rawCenter
                                        }
                                    },
                                )
                            }

                            PlatterTab.COLLECTION -> {
                            CollectionScreen(
                                crates = crates,
                                likedAlbumIds = likedAlbumIds,
                                listeningStats = listeningStats,
                                offlineCount = offlineIds.size,
                                localDeviceCount = localDeviceTracks.size,
                                hasLocalPermission = hasAudioPermission,
                                isWaveActive = playerState.isWaveMode,
                                isWavePlaying = playerState.isWaveMode && playerState.isPlaying,
                                activeWaveTitle = playerState.activeCrate?.title,
                                waveTuning = playerState.waveTuning,
                                audioEnergyProvider = energyProvider,
                                onOpenCrate = ::openCrate,
                                onPlayCrate = ::playCrateFromStart,
                                onOpenLocalDevice = ::openLocalDeviceCrate,
                                onOpenSettings = { showSettings = true },
                                onOpenSearch = { showSearch = true },
                                onOpenRecap = { openRecap() },
                                onOpenArtist = ::openArtist,
                                onPlayMyWave = {
                                    if (playerState.activeCrate?.type == CrateType.MY_WAVE) {
                                        app.playbackController.togglePlayPause()
                                    } else {
                                        app.playbackController.playWave()
                                        scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                                    }
                                },
                                onOpenWaveTuner = { showWaveTuner = true },
                                onCreatePlaylist = { title ->
                                    scope.launch {
                                        runUiCatching { app.repository.createPlaylist(title) }
                                            .onSuccess { snackbarHostState.showSnackbar(strings.playlistCreatedNamedMsg(title)) }
                                            .onFailure { err ->
                                                snackbarHostState.showSnackbar(err.localizedMessage ?: strings.playlistCreateFailedMsg())
                                            }
                                    }
                                },
                                onRenamePlaylist = ::handleRenamePlaylist,
                                onChangePlaylistCover = { target ->
                                    launchCoverPicker(target)
                                },
                                onStartWaveFromCrate = ::startWaveFromCrate,
                                onDeletePlaylist = ::handleDeletePlaylist,
                                bottomContentPadding = scrollBottomClearance,
                            )
                        }
                        }
                        }
                    }
                }
                if (isLandscape) {
                    VerticalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        userScrollEnabled = false,
                        modifier = Modifier.fillMaxSize(),
                        pageContent = pagerContent,
                    )
                } else {
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        userScrollEnabled = !showSearch,
                        modifier = Modifier.fillMaxSize(),
                        pageContent = pagerContent,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdropSource(contentBackdrop, enabled = needsContentBackdrop),
        ) {
            val mainAreaOccluded = showSearch || openedArtistId != null || showSettings
            // Live full-bleed ambient artwork & cover palette gradient recorded into bgBackdrop
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {}
                    .liquidGlassBackdropSource(bgBackdrop, enabled = !showRecap)
                    .background(colorScheme.background),
            ) {
                if (hasTrackBackdrop && ambientCoverRequest != null) {
                    if (supportsAmbientImageBlur()) {
                        AsyncImage(
                            model = ambientCoverRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = 1.18f
                                    scaleY = 1.18f
                                    alpha = (if (deckColors.isDark) 0.44f else 0.30f) * bgIntensityState.value
                                }
                                .platformAmbientBlur(34.dp),
                        )
                    } else {
                        Spacer(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithCache {
                                    val c1 = Offset(size.width * 0.25f, size.height * 0.28f)
                                    val r1 = (maxOf(size.width, size.height) * 0.68f).coerceAtLeast(1f)
                                    val c2 = Offset(size.width * 0.78f, size.height * 0.62f)
                                    val r2 = (maxOf(size.width, size.height) * 0.62f).coerceAtLeast(1f)
                                    onDrawBehind {
                                        val currentTop = bgTopColorState.value
                                        val currentMid = bgMidColorState.value
                                        val intensity = bgIntensityState.value
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    currentTop.copy(alpha = (if (deckColors.isDark) 0.45f else 0.30f) * intensity),
                                                    Color.Transparent,
                                                ),
                                                center = c1,
                                                radius = r1,
                                            ),
                                        )
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    currentMid.copy(alpha = (if (deckColors.isDark) 0.38f else 0.26f) * intensity),
                                                    Color.Transparent,
                                                ),
                                                center = c2,
                                                radius = r2,
                                            ),
                                        )
                                    }
                                },
                        )
                    }
                }
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val topA = if (baseDeckColors.isDark) 0.66f else 0.46f
                            val midA = if (baseDeckColors.isDark) 0.42f else 0.28f
                            val lowA = if (baseDeckColors.isDark) 0.16f else 0.10f
                            onDrawBehind {
                                val currentTop = bgTopColorState.value
                                val currentMid = bgMidColorState.value
                                val intensity = bgIntensityState.value
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.00f to currentTop.copy(alpha = topA * intensity),
                                        0.38f to currentMid.copy(alpha = midA * intensity),
                                        0.76f to currentMid.copy(alpha = lowA * intensity),
                                        1.00f to colorScheme.background.copy(alpha = 0.82f),
                                    ),
                                )
                            }
                        },
                )
            }

            // Dynamic backdrop particles/ripples sit OUTSIDE bgBackdrop recording so 60fps effects don't re-record blurred artwork every frame.
            val discOriginPxProvider: () -> Offset = {
                val pageOffset = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
                val rootW = rootBoundsWidthRef.value.coerceAtLeast(1f)
                val rootH = rootBoundsHeightRef.value.coerceAtLeast(1f)
                val pagerW = mainPagerSizeRef.value.width.takeIf { it > 0 }?.toFloat() ?: rootW
                val pagerH = mainPagerSizeRef.value.height.takeIf { it > 0 }?.toFloat() ?: rootH
                val railOffsetFallback = if (isLandscape) (rootW - pagerW).coerceAtLeast(0f) else 0f
                val fallbackBase = if (isLandscape) {
                    Offset(railOffsetFallback + pagerW * 0.30f, pagerH * 0.46f)
                } else {
                    Offset(rootW * 0.5f, rootH * 0.42f)
                }
                val baseCenter = playerDiscPage0CenterRef.value ?: fallbackBase
                if (isLandscape) {
                    Offset(baseCenter.x, baseCenter.y - pageOffset * pagerH)
                } else {
                    Offset(baseCenter.x - pageOffset * pagerW, baseCenter.y)
                }
            }
            FireworkBurstOverlay(
                burstEpoch = fireworkBurstEpoch,
                burstColor = if (fireworkBurstIsLike) LikedPink else Color(0xFFFF5252),
                originPxProvider = discOriginPxProvider,
                modifier = Modifier.fillMaxSize(),
            )
            if (hasTrackBackdrop && !mainAreaOccluded && !showRecap) {
                BeatWaterRipplesBackground(
                    isPlaying = playerState.isPlaying,
                    beatProvider = beatProvider,
                    energyProvider = energyProvider,
                    originPxProvider = discOriginPxProvider,
                    rippleColor = colorScheme.primary,
                    isDark = deckColors.isDark,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Box(
                modifier = if (mainAreaOccluded) {
                    Modifier
                        .fillMaxSize()
                        .drawWithContent {}
                } else {
                    Modifier.fillMaxSize()
                },
            ) {
                if (isLandscape) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        LandscapeNavRail(
                            selectedTabIndex = pagerState.currentPage,
                            isSearchActive = showSearch,
                            glassTint = navGlassTint,
                            showLyrics = showLyrics,
                            repeatMode = playerState.repeatMode,
                            isShuffleEnabled = playerState.isShuffleEnabled,
                            isReverseOrderEnabled = playerState.isReverseOrderEnabled,
                            hasCurrentTrack = playerState.currentTrack != null,
                            controlsLocked = playbackLocked,
                            hapticsEnabled = settings.hapticsEnabled,
                            onSelectTab = { index ->
                                showSearch = false
                                scope.launch { pagerState.animateScrollToPage(index) }
                            },
                            onToggleLyrics = { showLyrics = !showLyrics },
                            onOpenTrackMenu = { playerState.currentTrack?.let(::handleLongPressTrack) },
                            onCycleRepeat = { app.playbackController.cycleRepeatMode() },
                            onSetRepeatMode = { mode -> app.playbackController.setRepeatMode(mode) },
                            onShuffleQueue = { app.playbackController.shuffleQueue() },
                            onReverseQueue = { app.playbackController.reverseQueue() },
                        )
                        mainPagerArea(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                } else {
                    mainPagerArea(Modifier.fillMaxSize())
                }
            }

            if (showSearch) {
                PlatformBackHandler { showSearch = false }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    SearchScreen(
                        results = searchResults,
                        isSearching = isSearching,
                        likedTrackIds = likedTrackIds,
                        likedAlbumIds = likedAlbumIds,
                        personalTopTrackIds = personalTopTrackIds,
                        playStatsPeriod = playStatsPeriod,
                        listeningStats = listeningStats,
                        hapticsEnabled = settings.hapticsEnabled,
                        audioEnergyProvider = energyProvider,
                        onCyclePlayStatsPeriod = cycleStatsPeriod,
                        onOpenTrackStats = { statsTrack = it },
                        onClose = { showSearch = false },
                        onSearch = { q, type ->
                            searchJob?.cancel()
                            var job: Job? = null
                            job = scope.launch {
                                isSearching = true
                                try {
                                    runUiCatching { app.repository.search(q, type) }
                                        .onSuccess { if (searchJob === job) searchResults = it }
                                        .onFailure { err ->
                                            if (searchJob === job) {
                                                snackbarHostState.showSnackbar(err.localizedMessage ?: strings.searchFailedMsg)
                                            }
                                        }
                                } finally {
                                    if (searchJob === job) {
                                        isSearching = false
                                    }
                                }
                            }
                            searchJob = job
                        },
                        onPlayTrack = { track, all ->
                            val idx = all.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                            val searchCrate = Crate(
                                id = "crate_search",
                                type = CrateType.SEARCH,
                                title = strings.crateTypeLabel(CrateType.SEARCH),
                                trackCount = all.size,
                            )
                            app.playbackController.playCrate(searchCrate, all, idx)
                        },
                        onOpenCrate = ::openCrate,
                        onOpenArtist = ::openArtist,
                        onStartWaveByTrack = { track ->
                            app.playbackController.playWave(
                                seeds = listOf("track:${track.id}"),
                                title = "${strings.vibeWavePrefix}${track.title}",
                            )
                        },
                        onToggleLikeTrack = { track -> app.playbackController.toggleLikeTrack(track) },
                        onLongPressTrack = ::handleLongPressTrack,
                        onDragTracksToQueueStart = if (!editQueueLocked) handleDragTracksToQueueStart else null,
                        onDragTracksToQueueMove = if (!editQueueLocked) handleDragTracksToQueueMove else null,
                        onDragTracksToQueueEnd = if (!editQueueLocked) handleDragTracksToQueueEnd else null,
                        onDragTracksToQueueCancel = if (!editQueueLocked) handleDragTracksToQueueCancel else null,
                        bottomContentPadding = scrollBottomClearance,
                    )
                }
            }

            // Fullscreen Settings Page overlay opened from Collection
            if (showSettings) {
                PlatformBackHandler { showSettings = false }
                val settingsScrollBackdrop = rememberLiquidGlassBackdrop()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .liquidGlassBackdropSource(settingsScrollBackdrop),
                    ) {
                        Spacer(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    if (bgBackdrop.isReady) {
                                        drawLayer(bgBackdrop.layer)
                                    }
                                },
                        )
                        SettingsScreen(
                            settings = settings,
                            offlineBytes = offlineBytes,
                            currentVersion = uiActions.appVersionName,
                            isCheckingUpdate = isCheckingUpdate,
                            onCheckUpdates = {
                                scope.launch {
                                    isCheckingUpdate = true
                                    runUiCatching { uiActions.checkLatestUpdate() }
                                        .onSuccess { update ->
                                            if (update != null) {
                                                showSettings = false
                                                availableUpdate = update
                                            } else {
                                                snackbarHostState.showSnackbar("${strings.latestVersionInstalledMsg} (${uiActions.appVersionName})")
                                            }
                                        }
                                        .onFailure {
                                            snackbarHostState.showSnackbar(strings.updateCheckFailedMsg)
                                        }
                                    isCheckingUpdate = false
                                }
                            },
                            onOpenRecap = {
                                showSettings = false
                                openRecap()
                            },
                            onSelectThemeMode = { app.preferences.setThemeMode(it) },
                            onToggleCoverAccent = { app.preferences.setCoverAccentEnabled(it) },
                            onToggleAutoThemeFromCover = { app.preferences.setAutoThemeFromCover(it) },
                            onSelectLanguage = { app.preferences.setAppLanguage(it) },
                            onToggleModerateGlass = { app.preferences.setModerateGlassEnabled(it) },
                            onSelectQuality = { app.preferences.setAudioQuality(it) },
                            onToggleHaptics = { app.preferences.setHapticsEnabled(it) },
                            onToggleNeedleSound = { app.preferences.setNeedleSoundEnabled(it) },
                            onToggleCrackle = { app.preferences.setVinylCrackleEnabled(it) },
                            onToggleAutoSyncDevices = { app.preferences.setAutoSyncAcrossDevicesEnabled(it) },
                            onClearOffline = { scope.launch { app.offlineManager.clearAll() } },
                            onClearCloudStats = {
                                scope.launch {
                                    runUiCatching { app.repository.clearCloudStats() }
                                        .onSuccess {
                                            snackbarHostState.showSnackbar(strings.statsClearedMsg)
                                        }
                                        .onFailure { err ->
                                            snackbarHostState.showSnackbar(err.localizedMessage ?: strings.statsClearFailedMsg)
                                        }
                                }
                            },
                            onRescanLocalMusic = {
                                scope.launch { app.repository.refreshLocalDeviceTracks() }
                            },
                            onLogout = {
                                scope.launch {
                                    showSettings = false
                                    app.playbackController.liftTonearm()
                                    app.repository.logout()
                                    isAuthenticated = false
                                }
                            },
                            topContentPadding = statusTop + 62.dp,
                            bottomContentPadding = navBottom + 20.dp,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .widthIn(max = 760.dp)
                            .statusBarsPadding()
                            .displayCutoutPadding()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        GlassCircleButton(
                            onClick = { showSettings = false },
                            size = 40.dp,
                            strong = true,
                            blurRadius = 12.dp,
                            explicitBackdrop = settingsScrollBackdrop,
                            modifier = Modifier.align(Alignment.CenterStart),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.back,
                                tint = colorScheme.onBackground,
                                modifier = Modifier.size(20.dp),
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
                                    refractionThickness = 16.dp,
                                    dispersion = 4.4f,
                                    shapeOverride = CircleShape,
                                    explicitBackdrop = settingsScrollBackdrop,
                                ),
                        ) {
                            Text(
                                text = strings.settingsTitle,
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

            // Fullscreen Artist Page overlay when opened
            openedArtistId?.let { activeArtistId ->
                key(activeArtistId) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            ),
                    ) {
                        ArtistScreen(
                        artistName = openedArtistName,
                        pageData = artistPageData,
                        tracks = artistTracks,
                        isLoading = isArtistLoading,
                        isLoadingMore = isArtistLoadingMore,
                        hasMoreTracks = artistHasMore,
                        activeTrackId = playerState.currentTrack?.id,
                        likedTrackIds = likedTrackIds,
                        likedAlbumIds = likedAlbumIds,
                        offlineTrackIds = offlineIds,
                        isArtistLiked = openedArtistId?.let { likedArtistIds.contains(it) } ?: false,
                        isArtistDisliked = openedArtistId?.let { dislikedArtistIds.contains(it) } ?: false,
                        personalTopTrackIds = personalTopTrackIds,
                        playStatsPeriod = playStatsPeriod,
                        listeningStats = listeningStats,
                        hapticsEnabled = settings.hapticsEnabled,
                        audioEnergyProvider = energyProvider,
                        beatPulseProvider = beatProvider,
                        onCyclePlayStatsPeriod = cycleStatsPeriod,
                        onOpenTrackStats = { statsTrack = it },
                        onBack = { openedArtistId = null },
                        onPlayTrack = { idx, list ->
                            val artistCrate = Crate(
                                id = "art_${openedArtistId}",
                                type = CrateType.ARTIST,
                                title = artistPageData?.name ?: openedArtistName,
                                ownerUid = openedArtistId,
                                trackCount = list.size,
                            )
                            app.playbackController.playCrate(artistCrate, list, idx)
                        },
                        onStartWaveByArtist = { aid, name ->
                            openedArtistId = null
                            showSearch = false
                            app.playbackController.playWave(
                                seeds = listOf("artist:$aid"),
                                title = "${strings.vibeWavePrefix}$name",
                            )
                            scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                        },
                        onToggleLikeArtist = {
                            val aid = artistPageData?.artistId ?: openedArtistId ?: return@ArtistScreen
                            val name = artistPageData?.name ?: openedArtistName
                            val cov = artistPageData?.coverUri
                            val nextLiked = !likedArtistIds.contains(aid)
                            scope.launch {
                                val ok = app.repository.setArtistLiked(aid, name, cov, nextLiked)
                                if (!ok) {
                                    snackbarHostState.showSnackbar(strings.syncFailedMsg)
                                }
                            }
                        },
                        onToggleDislikeArtist = {
                            val aid = artistPageData?.artistId ?: openedArtistId ?: return@ArtistScreen
                            val nextDisliked = !dislikedArtistIds.contains(aid)
                            scope.launch {
                                app.repository.setArtistDisliked(aid, nextDisliked)
                            }
                        },
                        onOpenAlbum = { album -> openCrate(album) },
                        onOpenArtist = ::openArtist,
                        onToggleLikeTrack = { track -> app.playbackController.toggleLikeTrack(track) },
                        onLongPressTrack = ::handleLongPressTrack,
                        onLoadMoreTracks = ::loadMoreArtistTracks,
                        onDragTracksToQueueStart = if (!editQueueLocked) handleDragTracksToQueueStart else null,
                        onDragTracksToQueueMove = if (!editQueueLocked) handleDragTracksToQueueMove else null,
                        onDragTracksToQueueEnd = if (!editQueueLocked) handleDragTracksToQueueEnd else null,
                        onDragTracksToQueueCancel = if (!editQueueLocked) handleDragTracksToQueueCancel else null,
                        bottomContentPadding = scrollBottomClearance,
                    )
                    }
                }
            }
        }

        // Fullscreen Listening Recap overlay
        if (showRecap) {
            currentRecap?.let { recap ->
                ListeningRecapOverlay(
                    selectedPeriod = recapPeriod,
                    recap = recap,
                    isLoading = isRecapLoading,
                personalTopTrackIds = personalTopTrackIds,
                audioEnergyProvider = energyProvider,
                onSelectPeriod = { recapPeriod = it },
                onPlayTrack = { track, all ->
                    val idx = all.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                    val recapCrate = Crate(
                        id = "crate_recap",
                        type = CrateType.HISTORY,
                        title = "${strings.recapTitle} · ${strings.statsPeriodFull(recapPeriod)}",
                        trackCount = all.size,
                    )
                    app.playbackController.playCrate(recapCrate, all, idx)
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                },
                onOpenArtist = ::openArtist,
                onStartWaveByArtist = { aid, name ->
                    app.playbackController.playWave(
                        seeds = listOf("artist:$aid"),
                        title = "${strings.vibeWavePrefix}$name",
                    )
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                },
                onStartMyWave = {
                    app.playbackController.playWave()
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                },
                onDismiss = { showRecap = false },
                modifier = Modifier.zIndex(35f),
            )
            }
        }

        if (activeSheetCrate != null) {
            key(activeSheetCrate.id, showingQueueSheet) {
                RecordCrateSheet(
                crate = activeSheetCrate,
                tracks = if (showingQueueSheet) playerState.queue else openedCrateTracks,
                isLoading = if (showingQueueSheet) false else isCrateLoading,
                activeTrackId = playerState.currentTrack?.id,
                activeQueueIndex = if (showingQueueSheet) playerState.currentIndex else null,
                likedTrackIds = likedTrackIds,
                likedAlbumIds = likedAlbumIds,
                personalTopTrackIds = personalTopTrackIds,
                playScores = playScores,
                playStatsPeriod = playStatsPeriod,
                listeningStats = listeningStats,
                offlineTrackIds = offlineIds,
                hapticsEnabled = settings.hapticsEnabled,
                audioEnergyProvider = energyProvider,
                beatPulseProvider = beatProvider,
                bottomContentPadding = scrollBottomClearance,
                fromTop = showingQueueSheet,
                headerLabel = if (showingQueueSheet) strings.queueHeaderCaps else null,
                onCyclePlayStatsPeriod = cycleStatsPeriod,
                onOpenTrackStats = { statsTrack = it },
                onSelectTrack = { index, tracks ->
                    if (showingQueueSheet) {
                        app.playbackController.selectQueueIndex(index)
                    } else {
                        app.playbackController.playCrate(activeSheetCrate, tracks, index)
                    }
                },
                onDownloadCrate = { tracks ->
                    app.offlineManager.enqueueCrate(tracks)
                    scope.launch { snackbarHostState.showSnackbar(strings.downloadingNamedMsg(activeSheetCrate.title)) }
                },
                onToggleLikeTrack = { track -> app.playbackController.toggleLikeTrack(track) },
                onToggleLikeAlbum = ::toggleLikeAlbum,
                onEnqueueTracks = if (!showingQueueSheet && !editQueueLocked) {
                    { tracksToAdd ->
                        if (tracksToAdd.isNotEmpty()) {
                            app.playbackController.addAllToQueue(tracksToAdd)
                            scope.launch {
                                val msg = if (tracksToAdd.size == 1) {
                                    "${strings.addToQueueAction}: ${tracksToAdd.first().title}"
                                } else {
                                    strings.addedTracksToQueueMsg(tracksToAdd.size)
                                }
                                snackbarHostState.showSnackbar(msg)
                            }
                        }
                    }
                } else {
                    null
                },
                onLongPressTrack = { index, track ->
                    activeMenuRemoveAction = when {
                        showingQueueSheet -> strings.removeFromQueueAction to {
                            app.playbackController.removeQueueIndex(index)
                        }
                        activeSheetCrate.type == CrateType.HISTORY -> strings.removeFromHistoryAction to {
                            val updatedList = openedCrateTracks.filterNot { it.id == track.id }
                            openedCrateTracks = updatedList
                            openedCrate = openedCrate?.copy(trackCount = updatedList.size)
                            scope.launch { app.repository.removeFromHistory(track.id) }
                        }
                        activeSheetCrate.type == CrateType.USER_PLAYLIST -> strings.removeFromPlaylistAction to {
                            val prevTracks = openedCrateTracks
                            val prevCrate = openedCrate
                            val nextTracks = prevTracks.toMutableList().also {
                                if (index in it.indices) it.removeAt(index)
                            }
                            openedCrateTracks = nextTracks
                            openedCrate = prevCrate?.copy(trackCount = nextTracks.size)
                            scope.launch {
                                runUiCatching { app.repository.removeTrackFromPlaylist(activeSheetCrate, index) }
                                    .onSuccess { updated ->
                                        openedCrate = updated
                                    }
                                    .onFailure { err ->
                                        openedCrateTracks = prevTracks
                                        openedCrate = prevCrate
                                        snackbarHostState.showSnackbar(err.localizedMessage ?: strings.removeTrackFailedMsg)
                                    }
                            }
                        }
                        else -> null
                    }
                    activeMenuTrack = track
                },
                onRemoveTrack = when {
                    showingQueueSheet -> { index, _ ->
                        app.playbackController.removeQueueIndex(index)
                    }
                    activeSheetCrate.type == CrateType.HISTORY -> { _, track ->
                        val updatedList = openedCrateTracks.filterNot { it.id == track.id }
                        openedCrateTracks = updatedList
                        openedCrate = openedCrate?.copy(trackCount = updatedList.size)
                        scope.launch { app.repository.removeFromHistory(track.id) }
                    }
                    activeSheetCrate.type == CrateType.USER_PLAYLIST -> { index, _ ->
                        val prevTracks = openedCrateTracks
                        val prevCrate = openedCrate
                        val nextTracks = prevTracks.toMutableList().also {
                            if (index in it.indices) it.removeAt(index)
                        }
                        openedCrateTracks = nextTracks
                        openedCrate = prevCrate?.copy(trackCount = nextTracks.size)
                        scope.launch {
                            runUiCatching { app.repository.removeTrackFromPlaylist(activeSheetCrate, index) }
                                .onSuccess { updated ->
                                    openedCrate = updated
                                }
                                .onFailure { err ->
                                    openedCrateTracks = prevTracks
                                    openedCrate = prevCrate
                                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.removeTrackFailedMsg)
                                }
                        }
                    }
                    else -> null
                },
                onMoveTrack = when {
                    showingQueueSheet -> { from, to ->
                        app.playbackController.moveQueueTrack(from, to)
                    }
                    activeSheetCrate.type == CrateType.USER_PLAYLIST -> { from, to ->
                        val prevTracks = openedCrateTracks
                        val prevCrate = openedCrate
                        val movedTrack = prevTracks.getOrNull(from)
                        if (movedTrack != null && to in prevTracks.indices && from != to) {
                            val reordered = prevTracks.toMutableList().apply {
                                val item = removeAt(from)
                                add(to, item)
                            }
                            openedCrateTracks = reordered
                            scope.launch {
                                runUiCatching {
                                    app.repository.moveTrackInPlaylist(activeSheetCrate, movedTrack, from, to)
                                }.onSuccess { updated ->
                                    openedCrate = updated
                                }.onFailure { err ->
                                    openedCrateTracks = prevTracks
                                    openedCrate = prevCrate
                                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.moveTrackFailedMsg)
                                }
                            }
                        }
                    }
                    else -> null
                },
                onStartWaveFromCrate = { c ->
                    openedCrate = null
                    showQueueSheet = false
                    openedArtistId = null
                    startWaveFromCrate(c)
                },
                onRenamePlaylist = if (!showingQueueSheet && activeSheetCrate.type == CrateType.USER_PLAYLIST) {
                    ::handleRenamePlaylist
                } else {
                    null
                },
                onChangePlaylistCover = if (!showingQueueSheet && activeSheetCrate.type == CrateType.USER_PLAYLIST) {
                    { target ->
                        launchCoverPicker(target)
                    }
                } else {
                    null
                },
                onDeletePlaylist = if (!showingQueueSheet && activeSheetCrate.type == CrateType.USER_PLAYLIST) {
                    ::handleDeletePlaylist
                } else {
                    null
                },
                playbackLocked = changeSourceLocked,
                queueEditLocked = showingQueueSheet && editQueueLocked,
                isShuffleEnabled = playerState.isShuffleEnabled,
                onShuffleQueue = if (showingQueueSheet) ({ app.playbackController.shuffleQueue() }) else null,
                onDragTracksToQueueStart = if (!showingQueueSheet && !editQueueLocked) handleDragTracksToQueueStart else null,
                onDragTracksToQueueMove = if (!showingQueueSheet && !editQueueLocked) handleDragTracksToQueueMove else null,
                onDragTracksToQueueEnd = if (!showingQueueSheet && !editQueueLocked) handleDragTracksToQueueEnd else null,
                onDragTracksToQueueCancel = handleDragTracksToQueueCancel,
                onOpenProgressChanged = { frac ->
                    queueOpenFractionState.floatValue = if (showingQueueSheet) frac else 0f
                },
                onDismiss = {
                    if (showingQueueSheet) {
                        queueOpenFractionState.floatValue = 0f
                        showQueueSheet = false
                    } else {
                        openedCrate = null
                    }
                },
            )
            }
        }

        // Floating Bottom Navigation Island (Portrait) reveals smoothly as Queue closes
        if (bottomNavBaseEligible) {
            PortraitBottomNavIsland(
                pagerState = pagerState,
                showingQueueSheet = showingQueueSheet,
                useLiveContentBackdrop = navNeedsContentBackdrop,
                revealProvider = {
                    if (showingQueueSheet) (1f - queueOpenFractionState.floatValue).coerceIn(0f, 1f) else 1f
                },
                isSearchActive = showSearch,
                hasCurrentTrack = playerState.currentTrack != null,
                showLyrics = showLyrics,
                repeatMode = playerState.repeatMode,
                isShuffleEnabled = playerState.isShuffleEnabled,
                isReverseOrderEnabled = playerState.isReverseOrderEnabled,
                playbackLocked = playbackLocked,
                hapticsEnabled = settings.hapticsEnabled,
                glassTint = navGlassTint,
                onOpenTrackMenu = { playerState.currentTrack?.let(::handleLongPressTrack) },
                onToggleLyrics = { showLyrics = !showLyrics },
                onSelectTab = { index ->
                    showSearch = false
                    scope.launch { pagerState.animateScrollToPage(index) }
                },
                onCycleRepeat = { app.playbackController.cycleRepeatMode() },
                onSetRepeatMode = { mode -> app.playbackController.setRepeatMode(mode) },
                onShuffleQueue = { app.playbackController.shuffleQueue() },
                onReverseQueue = { app.playbackController.reverseQueue() },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        if (isMiniQueueExpanded && showFloatingMiniPlayer) {
            PlatformBackHandler(enabled = true) { isMiniQueueExpanded = false }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(19f)
                    .background(Color.Black.copy(alpha = if (deckColors.isDark) 0.34f else 0.18f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { isMiniQueueExpanded = false },
                    ),
            )
        }

        // Independent expandable floating mini-player island hovering over Collection, Albums, Playlists, History, Artist & Search
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .offset { IntOffset(0, -floatingBottomOffsetAnim.value.roundToPx()) }
                .onGloballyPositioned { coords ->
                    miniPlayerBoundsRef.value = if (showFloatingMiniPlayer || showDragDropDock) coords.boundsInRoot() else null
                }
                .zIndex(20f),
        ) {
            if (showDragDropDock) {
                Surface(
                    shape = CircleShape,
                    color = if (miniPlayerDropHovered) {
                        colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.28f else 0.22f)
                    } else if (deckColors.isDark) {
                        Color(0xFF141B26).copy(alpha = 0.88f)
                    } else {
                        Color.White.copy(alpha = 0.90f)
                    },
                    border = BorderStroke(
                        width = if (miniPlayerDropHovered) 2.dp else 1.dp,
                        color = if (miniPlayerDropHovered) colorScheme.primary else colorScheme.primary.copy(alpha = 0.55f),
                    ),
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .padding(horizontal = 18.dp, vertical = 4.dp)
                        .widthIn(max = 440.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = if (draggedEnqueueTracks.size > 1) {
                                "${strings.dropToQueueHint} (+${draggedEnqueueTracks.size})"
                            } else {
                                strings.dropToQueueHint
                            },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            AnimatedVisibility(
                visible = showFloatingMiniPlayer,
                enter = fadeIn(tween(180)) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(190)) { it },
            ) {
                CollectionMiniPlayerBar(
                    playerState = playerState,
                    positionMsFlow = app.playbackController.positionMsFlow,
                    isLiked = playerState.currentTrack?.let { likedTrackIds.contains(it.id) || it.isLiked } == true,
                    isDisliked = playerState.currentTrack?.isDisliked == true,
                    personalTopTrackIds = personalTopTrackIds,
                    playStatsPeriod = playStatsPeriod,
                    listeningStats = listeningStats,
                    audioEnergyProvider = energyProvider,
                    hapticsEnabled = settings.hapticsEnabled,
                    controlsLocked = playbackLocked,
                    skipLocked = skipLocked,
                    queueEditLocked = editQueueLocked,
                    isExpanded = isMiniQueueExpanded,
                    isDragActive = draggedEnqueueTracks.isNotEmpty(),
                    isDropTarget = miniPlayerDropHovered,
                    draggedCount = draggedEnqueueTracks.size,
                    glassTint = navGlassTint,
                    onToggleExpandQueue = { isMiniQueueExpanded = !isMiniQueueExpanded },
                    onSelectQueueIndex = { idx -> app.playbackController.selectQueueIndex(idx) },
                    onRemoveQueueIndex = { idx -> app.playbackController.removeQueueIndex(idx) },
                    onMoveQueueTrack = { from, to -> app.playbackController.moveQueueTrack(from, to) },
                    onOpenTrackMenu = ::handleLongPressTrack,
                    onOpenPlayer = {
                        isMiniQueueExpanded = false
                        openedCrate = null
                        showQueueSheet = false
                        openedArtistId = null
                        showSearch = false
                        scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                    },
                    onToggleLike = { app.playbackController.toggleLikeCurrent() },
                    onToggleDislike = { app.playbackController.toggleDislikeCurrent() },
                    onFireworkBurst = { isLike ->
                        fireworkBurstIsLike = isLike
                        fireworkBurstEpoch++
                    },
                    onSeekToMs = { ms -> app.playbackController.seekToMs(ms) },
                    onPrev = { app.playbackController.skipPrevious() },
                    onTogglePlayPause = { app.playbackController.togglePlayPause() },
                    onNext = { app.playbackController.skipNext() },
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .offset {
                    val btm = if (showFloatingMiniPlayer) floatingBottomOffsetAnim.value + 72.dp else 16.dp
                    IntOffset(0, -btm.roundToPx())
                }
                .zIndex(40f),
        )

        if (draggedEnqueueTracks.isNotEmpty()) {
            DraggedTracksGhostChip(
                dragged = draggedEnqueueTracks,
                rootPosProvider = { draggedEnqueueRootPos },
                isHovered = miniPlayerDropHovered,
            )
        }

        if (showWaveTuner) {
            WaveTunerSheet(
                currentTuning = playerState.waveTuning,
                presets = wavePresets,
                onSavePreset = { name, tuning ->
                    scope.launch {
                        runUiCatching { app.repository.saveWavePreset(name, tuning) }
                            .onSuccess { snackbarHostState.showSnackbar(strings.wavePresetSavedMsg) }
                    }
                },
                onDeletePreset = { presetId ->
                    scope.launch { app.repository.deleteWavePreset(presetId) }
                },
                onApply = { tuning ->
                    showSearch = false
                    app.playbackController.playWave(listOf("user:onyourwave"), strings.myWaveTitle, tuning)
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                },
                onDismiss = { showWaveTuner = false },
                modifier = Modifier.zIndex(30f),
            )
        }

        if (showListeningRoom) {
            ListeningRoomSheet(
                roomState = roomState,
                prefilledJoinCode = roomPrefillCode,
                glassTint = navGlassTint,
                onCreateRoom = { guestPermissions ->
                    app.playbackController.createListeningRoom(guestPermissions)
                },
                onJoinRoom = { codeOrLink ->
                    app.playbackController.joinListeningRoom(codeOrLink)
                },
                onLeaveOrCloseRoom = { app.playbackController.leaveOrCloseListeningRoom() },
                onTransferHost = { targetDevId -> app.playbackController.transferRoomHost(targetDevId) },
                onUpdateGuestPermissions = { permissions -> app.playbackController.setRoomGuestPermissions(permissions) },
                onUpdateParticipantPermissions = { targetDevId, overrides ->
                    app.playbackController.setRoomParticipantPermissions(targetDevId, overrides)
                },
                onUpdateNickname = { nick -> app.playbackController.updateRoomNickname(nick) },
                onDismiss = {
                    showListeningRoom = false
                    roomPrefillCode = null
                },
                modifier = Modifier.zIndex(30f),
            )
        }

        activeAllAlbumsRequest?.let { req ->
            AllAlbumsSheet(
                albums = req.albums,
                likedAlbumIds = req.likedAlbumIds,
                title = req.title,
                audioEnergyProvider = energyProvider,
                onSelectAlbum = { album ->
                    activeAllAlbumsRequest = null
                    req.onSelectAlbum(album)
                },
                onDismiss = { activeAllAlbumsRequest = null },
                modifier = Modifier.zIndex(30f),
            )
        }

        activeRepeatMenuRequest?.let { req ->
            RepeatHoldOverlayHost(
                request = req,
                onDismiss = { activeRepeatMenuRequest = null },
                modifier = Modifier.zIndex(38f),
            )
        }

        activeMenuTrack?.let { menuTrack ->
            val artistAvatar by produceState<String?>(
                initialValue = null,
                key1 = menuTrack.artistRefs.firstOrNull()?.id,
                key2 = listeningStats,
                key3 = crates,
            ) {
                val firstArtist = menuTrack.artistRefs.firstOrNull()
                if (firstArtist == null) {
                    value = null
                    return@produceState
                }
                val cachedAvatar = app.repository.getKnownArtistAvatarUrl(firstArtist.id, 200)
                    ?: crates.firstOrNull { it.type == CrateType.ARTIST && it.ownerUid == firstArtist.id }?.coverUrl(200)
                    ?: formatYandexCoverUrl(
                        listeningStats.topArtists.firstOrNull { it.artistId == firstArtist.id }?.coverUri,
                        200,
                    )
                value = cachedAvatar
                if (cachedAvatar == null) {
                    val fetched = runCatching { app.repository.getArtistBriefInfo(firstArtist.id).coverUri }
                        .getOrNull()
                        ?.let { raw -> formatYandexCoverUrl(raw, 200) }
                    if (fetched != null) value = fetched
                }
            }
            val showModePills = playerState.currentTrack?.id == menuTrack.id
            TrackMenuSheet(
                track = menuTrack,
                isLiked = likedTrackIds.contains(menuTrack.id) || menuTrack.isLiked,
                isDisliked = menuTrack.isDisliked,
                isOffline = offlineIds.contains(menuTrack.id),
                isCurrentTrack = playerState.currentTrack?.id == menuTrack.id,
                primaryArtistAvatarUrl = artistAvatar,
                isShuffleEnabled = if (showModePills) playerState.isShuffleEnabled else null,
                repeatMode = if (showModePills) playerState.repeatMode else null,
                onToggleShuffle = if (showModePills) {
                    { app.playbackController.toggleShuffle() }
                } else {
                    null
                },
                onCycleRepeat = if (showModePills) {
                    { app.playbackController.cycleRepeatMode() }
                } else {
                    null
                },
                canEditQueue = roomState.canEditQueue,
                onOpenPlayer = {
                    openedCrate = null
                    showQueueSheet = false
                    openedArtistId = null
                    showSearch = false
                    if (!changeSourceLocked && playerState.currentTrack?.id != menuTrack.id) {
                        app.playbackController.playSingleTrack(menuTrack)
                    }
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                },
                onOpenAlbum = {
                    showQueueSheet = false
                    openedArtistId = null
                    showSearch = false
                    openAlbumForTrack(menuTrack)
                },
                onOpenArtist = { aid, name ->
                    openedCrate = null
                    showQueueSheet = false
                    showSearch = false
                    openArtist(aid, name)
                },
                onStartWave = {
                    openedCrate = null
                    showQueueSheet = false
                    openedArtistId = null
                    showSearch = false
                    app.playbackController.playWave(
                        seeds = listOf("track:${menuTrack.id}"),
                        title = "${strings.vibeWavePrefix}${menuTrack.title}",
                    )
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                },
                onToggleLike = { app.playbackController.toggleLikeTrack(menuTrack) },
                onDownload = {
                    app.offlineManager.enqueueTrack(menuTrack)
                    scope.launch { snackbarHostState.showSnackbar(strings.downloadingNamedMsg(menuTrack.title)) }
                },
                onAddToPlaylist = { addToPlaylistTrack = menuTrack },
                onPlayNext = {
                    app.playbackController.playNext(menuTrack)
                    if (!roomState.isActive || roomState.isHost) {
                        scope.launch { snackbarHostState.showSnackbar(strings.playingNextMsg) }
                    }
                },
                onAddToQueue = {
                    app.playbackController.addToQueue(menuTrack)
                    if (!roomState.isActive || roomState.isHost) {
                        scope.launch { snackbarHostState.showSnackbar(strings.addedToQueueMsg) }
                    }
                },
                canEnqueueInRoom = !roomState.isActive || (
                    roomState.canEnqueueTracks && RoomSyncRules.isSupportedTrack(menuTrack)
                ),
                playbackLocked = changeSourceLocked,
                onOpenDetails = { statsTrack = menuTrack },
                onToggleDislike = {
                    if (playerState.currentTrack?.id == menuTrack.id) {
                        app.playbackController.toggleDislikeCurrent()
                    } else {
                        scope.launch {
                            runUiCatching { app.repository.toggleDislike(menuTrack) }
                                .onSuccess { updated ->
                                    openedCrateTracks = openedCrateTracks.map { if (it.id == updated.id) updated else it }
                                    artistTracks = artistTracks.map { if (it.id == updated.id) updated else it }
                                    searchResults = searchResults?.let { res ->
                                        res.copy(tracks = res.tracks.map { if (it.id == updated.id) updated else it })
                                    }
                                }
                        }
                    }
                },
                onFetchLyrics = { id -> app.repository.fetchLyrics(id) },
                removeActionLabel = activeMenuRemoveAction?.first,
                onRemoveAction = activeMenuRemoveAction?.second,
                onDismiss = {
                    activeMenuTrack = null
                    activeMenuRemoveAction = null
                },
                modifier = Modifier.zIndex(32f),
            )
        }
            }

    addToPlaylistTrack?.let { targetTrack ->
        val userPlaylists = remember(crates) { crates.filter { it.type == CrateType.USER_PLAYLIST } }
        AddToPlaylistDialog(
            track = targetTrack,
            playlists = userPlaylists,
            onPickPlaylist = { playlist ->
                addToPlaylistTrack = null
                scope.launch {
                    runUiCatching { app.repository.addTrackToPlaylist(playlist, targetTrack) }
                        .onSuccess {
                            snackbarHostState.showSnackbar(strings.addedToPlaylistMsg(playlist.title))
                        }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.localizedMessage ?: strings.addTrackFailedMsg)
                        }
                }
            },
            onDismiss = { addToPlaylistTrack = null },
        )
    }

    availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = { if (!isDownloadingUpdate) availableUpdate = null },
            containerColor = colorScheme.surface,
            title = {
                Text(
                    text = strings.updateAvailableMsg(update.tagName),
                    color = colorScheme.onSurface,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = update.releaseNotes,
                        fontSize = 13.sp,
                        color = colorScheme.onSurfaceVariant,
                    )
                    if (isDownloadingUpdate) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { updateDownloadProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = colorScheme.primary,
                        )
                        Text(
                            text = strings.updateDownloadingPctMsg((updateDownloadProgress * 100).toInt()),
                            fontSize = 12.sp,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isDownloadingUpdate,
                    onClick = {
                        scope.launch {
                            isDownloadingUpdate = true
                            updateDownloadProgress = 0f
                            runUiCatching {
                                uiActions.downloadAndApplyUpdate(update) { p ->
                                    updateDownloadProgress = p
                                }
                            }.onSuccess { notice ->
                                if (!notice.isNullOrBlank()) {
                                    snackbarHostState.showSnackbar(notice)
                                }
                            }.onFailure { err ->
                                snackbarHostState.showSnackbar(err.localizedMessage ?: strings.updateDownloadFailedMsg)
                            }
                            isDownloadingUpdate = false
                            availableUpdate = null
                        }
                    },
                ) {
                    Text(if (isDownloadingUpdate) strings.downloadingProgress else strings.update, color = colorScheme.primary)
                }
            },
            dismissButton = {
                if (!isDownloadingUpdate) {
                    TextButton(onClick = { availableUpdate = null }) {
                        Text(strings.later, color = colorScheme.onSurfaceVariant)
                    }
                }
            },
        )
    }

    statsTrack?.let { t ->
        TrackStatsSheet(
            track = t,
            stats = listeningStats.trackStats[t.id],
            fallbackAllTimeCount = t.playCount,
            audioStreamBadge = if (t.id == playerState.currentTrack?.id) playerState.streamBadge else null,
            onOpenRecap = { openRecap() },
            onDismiss = { statsTrack = null },
        )
    }
        }
    }
}

@Composable
private fun LandscapeNavRail(
    selectedTabIndex: Int,
    isSearchActive: Boolean,
    glassTint: Color,
    showLyrics: Boolean = false,
    repeatMode: RepeatMode = RepeatMode.OFF,
    isShuffleEnabled: Boolean = false,
    isReverseOrderEnabled: Boolean = false,
    hasCurrentTrack: Boolean = false,
    controlsLocked: Boolean = false,
    hapticsEnabled: Boolean = true,
    onSelectTab: (Int) -> Unit,
    onToggleLyrics: () -> Unit = {},
    onOpenTrackMenu: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onSetRepeatMode: (RepeatMode) -> Unit = {},
    onShuffleQueue: () -> Unit = {},
    onReverseQueue: () -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
            .padding(start = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = Color.Transparent,
            shadowElevation = 0.dp,
            modifier = Modifier
                .width(74.dp)
                .liquidGlass(
                    cornerRadius = 32.dp,
                    isDark = deckColors.isDark,
                    tint = glassTint,
                    useContentBackdrop = false,
                    blurRadius = 0.dp,
                    refractionThickness = 16.dp,
                    dispersion = 4.4f,
                    shapeOverride = RoundedCornerShape(32.dp),
                ),
        ) {
            val targetTabIndex = selectedTabIndex.coerceIn(0, PlatterTab.entries.lastIndex)
            val animatedRailIdxState = animateFloatAsState(
                targetValue = targetTabIndex.toFloat(),
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                label = "railSlide",
            )
            val railIndicatorAlphaState = animateFloatAsState(
                targetValue = if (isSearchActive) 0f else 1f,
                animationSpec = tween(200),
                label = "railAlpha",
            )
            val itemHeight = 58.dp
            val itemSpacing = 6.dp
            Column(
                modifier = Modifier.padding(vertical = 6.dp, horizontal = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(itemHeight)
                            .graphicsLayer {
                                alpha = railIndicatorAlphaState.value
                                translationY = (itemHeight + itemSpacing).toPx() * animatedRailIdxState.value
                            }
                            .clip(RoundedCornerShape(24.dp))
                            .background(colorScheme.primary.copy(alpha = 0.88f)),
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(itemSpacing),
                    ) {
                        PlatterTab.entries.forEachIndexed { index, tab ->
                            val isSelectedTab = !isSearchActive && index == targetTabIndex
                            val tabTitle = if (tab == PlatterTab.PLAYER) strings.tabPlayer else strings.tabCollection
                            val contentColor by animateColorAsState(
                                targetValue = if (isSelectedTab) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                                animationSpec = tween(180),
                                label = "railTabContentColor",
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(itemHeight)
                                    .clip(RoundedCornerShape(24.dp))
                                    .clickable { onSelectTab(index) }
                                    .padding(horizontal = 4.dp)
                                    .graphicsLayer {
                                        val weight = if (isSearchActive) {
                                            0f
                                        } else {
                                            (1f - kotlin.math.abs(animatedRailIdxState.value - index)).coerceIn(0f, 1f)
                                        }
                                        val s = 0.96f + 0.05f * weight
                                        scaleX = s
                                        scaleY = s
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tabTitle,
                                    tint = contentColor,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = tabTitle,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelectedTab) FontWeight.SemiBold else FontWeight.Medium,
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .width(32.dp)
                        .height(1.dp)
                        .background(colorScheme.outline.copy(alpha = 0.3f)),
                )

                val repeatIcon = if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(enabled = hasCurrentTrack, onClick = onToggleLyrics),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = strings.lyricsDesc,
                            tint = when {
                                !hasCurrentTrack -> colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                showLyrics -> colorScheme.primary
                                else -> colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(enabled = hasCurrentTrack, onClick = onOpenTrackMenu),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = strings.trackActionsDesc,
                            tint = if (hasCurrentTrack) colorScheme.onSurfaceVariant else colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
                RepeatHoldContainer(
                    repeatMode = repeatMode,
                    isShuffleEnabled = isShuffleEnabled,
                    isReverseOrderEnabled = isReverseOrderEnabled,
                    enabled = !controlsLocked,
                    hapticsEnabled = hapticsEnabled,
                    onCycleRepeat = onCycleRepeat,
                    onSetRepeatMode = onSetRepeatMode,
                    onShuffleQueue = onShuffleQueue,
                    onReverseQueue = onReverseQueue,
                    popupAbove = true,
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = repeatIcon,
                            contentDescription = strings.repeatOnDesc,
                            tint = when {
                                controlsLocked -> colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                repeatMode != RepeatMode.OFF -> colorScheme.primary
                                else -> colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerProgressTrack(
    positionMsFlow: StateFlow<Long>,
    playerState: PlayerState,
    enabled: Boolean = true,
    onSeekPreviewChanged: ((fraction: Float?, previewMs: Long?) -> Unit)? = null,
    onSeekToMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val livePosState = positionMsFlow.collectAsStateWithLifecycle()
    val durationMs = playerState.durationMs.takeIf { it > 0L } ?: playerState.currentTrack?.durationMs ?: 0L

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestOnSeek by rememberUpdatedState(onSeekToMs)
    val latestOnSeekPreview by rememberUpdatedState(onSeekPreviewChanged)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(11.dp)
            .pointerInput(enabled, durationMs > 0L) {
                if (!enabled || durationMs <= 0L) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var frac = (down.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    isDragging = true
                    try {
                        dragFraction = frac
                        latestOnSeekPreview?.invoke(frac, (frac * latestDurationMs).roundToLong())
                        down.consume()

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            dragFraction = frac
                            latestOnSeekPreview?.invoke(frac, (frac * latestDurationMs).roundToLong())
                            change.consume()
                        }
                        val dur = latestDurationMs
                        if (dur > 0L) {
                            latestOnSeek((frac * dur).roundToLong())
                        }
                    } finally {
                        isDragging = false
                        latestOnSeekPreview?.invoke(null, null)
                    }
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val effectivePos = livePosState.value
            val progress = if (durationMs > 0L) {
                (effectivePos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val displayedFraction = if (isDragging) dragFraction else progress
            val trackH = if (isDragging) 4.dp.toPx() else 2.5.dp.toPx()
            val yCenter = trackH / 2f + 1.dp.toPx()
            val corner = CornerRadius(trackH * 0.5f, trackH * 0.5f)
            drawRoundRect(
                color = colorScheme.onSurface.copy(alpha = 0.16f),
                topLeft = Offset(0f, yCenter - trackH / 2f),
                size = Size(size.width, trackH),
                cornerRadius = corner,
            )
            val fillW = (size.width * displayedFraction).coerceIn(0f, size.width)
            if (fillW > 0f) {
                drawRoundRect(
                    color = colorScheme.primary,
                    topLeft = Offset(0f, yCenter - trackH / 2f),
                    size = Size(fillW, trackH),
                    cornerRadius = corner,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectionMiniPlayerBar(
    playerState: PlayerState,
    positionMsFlow: StateFlow<Long>,
    isLiked: Boolean,
    isDisliked: Boolean,
    personalTopTrackIds: Set<String> = emptySet(),
    playStatsPeriod: PlayStatsPeriod = PlayStatsPeriod.MONTH,
    listeningStats: ListeningStatsSnapshot = ListeningStatsSnapshot.EMPTY,
    audioEnergyProvider: () -> Float = { 0f },
    hapticsEnabled: Boolean,
    controlsLocked: Boolean = false,
    skipLocked: Boolean = controlsLocked,
    queueEditLocked: Boolean = false,
    isExpanded: Boolean = false,
    isDragActive: Boolean = false,
    isDropTarget: Boolean = false,
    draggedCount: Int = 0,
    glassTint: Color,
    onToggleExpandQueue: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onMoveQueueTrack: (Int, Int) -> Unit = { _, _ -> },
    onOpenTrackMenu: (Track) -> Unit = {},
    onOpenPlayer: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleDislike: () -> Unit,
    onFireworkBurst: (isLike: Boolean) -> Unit,
    onSeekToMs: (Long) -> Unit,
    onPrev: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val track = playerState.currentTrack ?: return
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val swipeThresholdPx = with(density) { 52.dp.toPx() }
    val swipeAnim = remember { Animatable(0f) }
    var activeDragPx by remember { mutableFloatStateOf(0f) }
    var isDraggingSwipe by remember { mutableStateOf(false) }
    var lastSwipeDir by remember { mutableIntStateOf(1) }
    val latestHasNext by rememberUpdatedState(!skipLocked && playerState.hasNextTrack)
    val latestSkipLocked by rememberUpdatedState(skipLocked)
    val latestOnNext by rememberUpdatedState(onNext)
    val latestOnPrev by rememberUpdatedState(onPrev)
    val islandShape = RoundedCornerShape(30.dp)
    val queueListState = rememberLazyListState()
    var barCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var trackCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val seekPreviewState = remember { mutableStateOf<Pair<Float, Long>?>(null) }
    val dropScaleState = animateFloatAsState(
        targetValue = if (isDropTarget) 1.035f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "miniDropScale",
    )
    val latestIsExpanded by rememberUpdatedState(isExpanded)
    val queueSwipeState = rememberVerticalSheetSwipeState(
        dismissThreshold = 58.dp,
        isAtTop = { !queueListState.canScrollBackward },
        isScrollInProgress = { queueListState.isScrollInProgress },
        onDismiss = { if (latestIsExpanded) onToggleExpandQueue() },
    )

    LaunchedEffect(isExpanded) {
        queueSwipeState.reset()
        if (isExpanded && playerState.currentIndex in playerState.queue.indices) {
            queueListState.animateScrollToItem((playerState.currentIndex - 1).coerceAtLeast(0))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(horizontal = 14.dp)
            .then(
                if (isExpanded) {
                    Modifier.nestedScroll(queueSwipeState.nestedScrollConnection)
                } else {
                    Modifier
                },
            )
            .onGloballyPositioned {
                barCoords = it
                queueSwipeState.sheetHeightPx = it.size.height.toFloat()
            },
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val activePx = if (isDraggingSwipe) activeDragPx else swipeAnim.value
                    translationX = (activePx * 0.44f).coerceIn(-68f, 68f)
                    if (isExpanded) {
                        translationY = (queueSwipeState.dragOffsetY.value * 0.35f).coerceAtLeast(0f)
                    }
                    val ds = dropScaleState.value
                    scaleX = ds
                    scaleY = ds
                }
                .liquidGlass(
                    cornerRadius = 30.dp,
                    isDark = deckColors.isDark,
                    tint = glassTint,
                    strong = true,
                    useContentBackdrop = true,
                    blurRadius = 16.dp,
                    refractionThickness = 18.dp,
                    dispersion = 4.4f,
                    shapeOverride = islandShape,
                    translationOffsetProvider = {
                        val activePx = if (isDraggingSwipe) activeDragPx else swipeAnim.value
                        Offset(
                            x = (activePx * 0.44f).coerceIn(-68f, 68f),
                            y = if (isExpanded) (queueSwipeState.dragOffsetY.value * 0.35f).coerceAtLeast(0f) else 0f,
                        )
                    },
                ),
            shape = islandShape,
            border = when {
                isDropTarget -> BorderStroke(2.dp, colorScheme.primary)
                isDragActive -> BorderStroke(1.2.dp, colorScheme.primary.copy(alpha = 0.55f))
                else -> null
            },
            color = Color.Transparent,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = 0.84f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    ),
            ) {
                if (isDropTarget) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colorScheme.primary.copy(alpha = 0.16f))
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (draggedCount > 1) {
                                "${strings.dropToQueueHint} (+$draggedCount)"
                            } else {
                                strings.dropToQueueHint
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (isExpanded && playerState.queue.isNotEmpty()) {
                    val animationsActive = LocalPlatterAnimationsActive.current
                    val indexedQueue = remember(playerState.queue) {
                        playerState.queue.mapIndexed { idx, qTrack -> idx to qTrack }
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(queueSwipeState.handleDragModifier)
                                .padding(top = 10.dp, bottom = 8.dp),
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

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colorScheme.outline.copy(alpha = 0.22f)),
                        )

                        VerticalQueueReorderContainer(
                            indexedTracks = indexedQueue,
                            listState = queueListState,
                            canReorder = !queueEditLocked && playerState.queue.size > 1,
                            hapticsEnabled = hapticsEnabled,
                            handleStartOffsetFromRight = 84.dp,
                            handleEndOffsetFromRight = 38.dp,
                            overlayHorizontalPadding = 0.dp,
                            onMove = onMoveQueueTrack,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            overlayContent = { overlayIdx, overlayTrack ->
                                MiniQueueTrackRow(
                                    origIndex = overlayIdx,
                                    track = overlayTrack,
                                    isCurrent = overlayIdx == playerState.currentIndex,
                                    isDragging = true,
                                    canReorder = !queueEditLocked && playerState.queue.size > 1,
                                    animateFire = true,
                                    personalTopTrackIds = personalTopTrackIds,
                                    playStatsPeriod = playStatsPeriod,
                                    listeningStats = listeningStats,
                                    audioEnergyProvider = audioEnergyProvider,
                                    onOpenTrackMenu = {},
                                    onSelect = {},
                                    onRemove = {},
                                )
                            },
                        ) { previewEntries, draggedKey ->
                            LazyColumn(
                                state = queueListState,
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 4.dp),
                                userScrollEnabled = draggedKey == null,
                            ) {
                                itemsIndexed(
                                    items = previewEntries,
                                    key = { _, entry -> entry.key },
                                    contentType = { _, _ -> "miniQueueRow" },
                                ) { _, entry ->
                                    val isDraggingRow = draggedKey == entry.key
                                    val rowMod = if (isDraggingRow) {
                                        Modifier.fillMaxWidth().alpha(0f)
                                    } else {
                                        Modifier.fillMaxWidth().animateItem(
                                            fadeInSpec = tween(180),
                                            fadeOutSpec = tween(150),
                                            placementSpec = spring(
                                                dampingRatio = 0.88f,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        )
                                    }
                                    Box(modifier = rowMod) {
                                        MiniQueueTrackRow(
                                            origIndex = entry.origIndex,
                                            track = entry.track,
                                            isCurrent = entry.origIndex == playerState.currentIndex,
                                            isDragging = false,
                                            canReorder = !queueEditLocked && playerState.queue.size > 1,
                                            animateFire = animationsActive,
                                            personalTopTrackIds = personalTopTrackIds,
                                            playStatsPeriod = playStatsPeriod,
                                            listeningStats = listeningStats,
                                            audioEnergyProvider = audioEnergyProvider,
                                            onOpenTrackMenu = {
                                                if (draggedKey == null) onOpenTrackMenu(entry.track)
                                            },
                                            onSelect = {
                                                if (draggedKey == null) onSelectQueueIndex(entry.origIndex)
                                            },
                                            onRemove = {
                                                if (draggedKey == null) onRemoveQueueIndex(entry.origIndex)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(hapticsEnabled, skipLocked) {
                            var didTickThreshold = false
                            val velTracker = VelocityTracker()
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    didTickThreshold = false
                                    velTracker.resetTracking()
                                    activeDragPx = swipeAnim.value
                                    isDraggingSwipe = true
                                },
                                onDragCancel = {
                                    val dx = activeDragPx
                                    isDraggingSwipe = false
                                    activeDragPx = 0f
                                    scope.launch {
                                        swipeAnim.snapTo(dx)
                                        swipeAnim.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 300f),
                                        )
                                    }
                                },
                                onDragEnd = {
                                    val dx = activeDragPx
                                    val vx = velTracker.calculateVelocity().x
                                    isDraggingSwipe = false
                                    activeDragPx = 0f
                                    if (!latestSkipLocked) {
                                        when {
                                            (dx <= -swipeThresholdPx || (vx <= -720f && dx <= -16f)) && latestHasNext -> {
                                                lastSwipeDir = 1
                                                latestOnNext()
                                            }
                                            dx >= swipeThresholdPx || (vx >= 720f && dx >= 16f) -> {
                                                lastSwipeDir = -1
                                                latestOnPrev()
                                            }
                                        }
                                    }
                                    scope.launch {
                                        swipeAnim.snapTo(dx)
                                        swipeAnim.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 300f),
                                            initialVelocity = vx * 0.45f,
                                        )
                                    }
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    if (latestSkipLocked) return@detectHorizontalDragGestures
                                    change.consume()
                                    velTracker.addPosition(change.uptimeMillis, change.position)
                                    val nextVal = activeDragPx + dragAmount
                                    val clamped = if (nextVal < 0f && !latestHasNext) {
                                        nextVal * 0.25f
                                    } else {
                                        nextVal.coerceIn(-swipeThresholdPx * 1.6f, swipeThresholdPx * 1.6f)
                                    }
                                    activeDragPx = clamped
                                    if (hapticsEnabled && !didTickThreshold && kotlin.math.abs(clamped) >= swipeThresholdPx) {
                                        didTickThreshold = true
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                            )
                        }
                        .padding(start = 10.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AnimatedContent(
                        targetState = track,
                        contentKey = { it.id },
                        transitionSpec = {
                            val dir = lastSwipeDir
                            (slideInHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                initialOffsetX = { w -> dir * (w / 5).coerceAtLeast(18) },
                            ) + fadeIn(tween(190)))
                                .togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = tween(190, easing = FastOutSlowInEasing),
                                        targetOffsetX = { w -> -dir * (w / 5).coerceAtLeast(18) },
                                    ) + fadeOut(tween(150)),
                                )
                        },
                        modifier = Modifier.weight(1f),
                        label = "miniIslandTrackContent",
                    ) { shownTrack ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.surfaceVariant)
                                    .clickable(onClick = onOpenPlayer),
                                contentAlignment = Alignment.Center,
                            ) {
                                val coverUrl = shownTrack.coverUrl(200)
                                if (coverUrl != null) {
                                    AsyncImage(
                                        model = coverUrl,
                                        contentDescription = shownTrack.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Album,
                                        contentDescription = null,
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = onToggleExpandQueue)
                                    .padding(vertical = 2.dp, horizontal = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(0.dp),
                            ) {
                                val marqueeIter = if (LocalPlatterAnimationsActive.current) Int.MAX_VALUE else 0
                                Text(
                                    text = shownTrack.title,
                                    fontSize = 13.5.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(iterations = marqueeIter),
                                )
                                Text(
                                    text = shownTrack.artists,
                                    fontSize = 11.5.sp,
                                    lineHeight = 14.sp,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(iterations = marqueeIter),
                                )
                            }
                        }
                    }

                    val canReact = !track.id.startsWith("local_")
                    HoldReactionButton(
                        isActive = isDisliked,
                        enabled = canReact,
                        hapticsEnabled = hapticsEnabled,
                        celebrateOnComplete = false,
                        activeColor = Color(0xFFFF5252),
                        inactiveColor = colorScheme.onSurfaceVariant.copy(
                            alpha = if (canReact) 0.85f else 0.32f,
                        ),
                        size = 38.dp,
                        onTriggered = onToggleDislike,
                        onBurst = {},
                    ) { tint ->
                        CrossedHeartIcon(
                            isDisliked = isDisliked,
                            tint = tint,
                            modifier = Modifier.size(19.dp),
                        )
                    }

                    HoldReactionButton(
                        isActive = isLiked,
                        enabled = canReact,
                        hapticsEnabled = hapticsEnabled,
                        celebrateOnComplete = !isLiked,
                        activeColor = LikedPink,
                        inactiveColor = colorScheme.onSurfaceVariant.copy(
                            alpha = if (canReact) 0.9f else 0.32f,
                        ),
                        size = 38.dp,
                        onTriggered = onToggleLike,
                        onBurst = { onFireworkBurst(true) },
                    ) { tint ->
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isLiked) strings.unlikeDesc else strings.likeDesc,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Surface(
                        onClick = onTogglePlayPause,
                        enabled = !controlsLocked,
                        shape = CircleShape,
                        color = colorScheme.primary.copy(alpha = if (controlsLocked) 0.38f else 0.92f),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playerState.isPlaying) strings.pauseDesc else strings.playDesc,
                                tint = colorScheme.onPrimary,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
                MiniPlayerProgressTrack(
                    positionMsFlow = positionMsFlow,
                    playerState = playerState,
                    enabled = !controlsLocked,
                    onSeekPreviewChanged = { frac, ms ->
                        seekPreviewState.value = if (frac != null && ms != null) frac to ms else null
                    },
                    onSeekToMs = onSeekToMs,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 24.dp)
                        .onGloballyPositioned { trackCoords = it },
                )
            }
        }
        }

        MiniPlayerSeekPreviewPill(
            seekPreviewState = seekPreviewState,
            barCoordsProvider = { barCoords },
            trackCoordsProvider = { trackCoords },
        )
    }
}

@Composable
private fun MiniPlayerSeekPreviewPill(
    seekPreviewState: MutableState<Pair<Float, Long>?>,
    barCoordsProvider: () -> LayoutCoordinates?,
    trackCoordsProvider: () -> LayoutCoordinates?,
) {
    val activeSeek = seekPreviewState.value ?: return
    val bc = barCoordsProvider() ?: return
    val tc = trackCoordsProvider() ?: return
    if (!bc.isAttached || !tc.isAttached) return
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val density = LocalDensity.current
    var seekPillWidthPx by remember { mutableIntStateOf(0) }
    val (frac, previewMs) = activeSeek
    val thumbLocalPos = bc.localPositionOf(tc, Offset(tc.size.width * frac, 0f))
    val pillHalfW = (seekPillWidthPx / 2f).coerceAtLeast(with(density) { 20.dp.toPx() })
    val clampedX = (thumbLocalPos.x - pillHalfW)
        .coerceIn(0f, (bc.size.width.toFloat() - pillHalfW * 2f).coerceAtLeast(0f))
    val offsetY = (thumbLocalPos.y - with(density) { 28.dp.toPx() }).roundToInt()
    Surface(
        shape = CircleShape,
        color = if (deckColors.isDark) {
            Color(0xFF0E141E).copy(alpha = 0.56f)
        } else {
            Color.White.copy(alpha = 0.62f)
        },
        border = BorderStroke(0.75.dp, colorScheme.primary.copy(alpha = 0.52f)),
        shadowElevation = 4.dp,
        modifier = Modifier
            .onGloballyPositioned { seekPillWidthPx = it.size.width }
            .offset { IntOffset(clampedX.roundToInt(), offsetY) }
            .liquidGlass(
                cornerRadius = 50.dp,
                isDark = deckColors.isDark,
                tint = colorScheme.primary.copy(alpha = 0.28f),
                strong = false,
                useContentBackdrop = true,
                blurRadius = 10.dp,
                refractionThickness = 8.dp,
                dispersion = 2.8f,
                shapeOverride = CircleShape,
            ),
    ) {
        Text(
            text = formatDurationMs(previewMs),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun MiniQueueTrackRow(
    origIndex: Int,
    track: Track,
    isCurrent: Boolean,
    isDragging: Boolean,
    canReorder: Boolean,
    animateFire: Boolean,
    personalTopTrackIds: Set<String>,
    playStatsPeriod: PlayStatsPeriod,
    listeningStats: ListeningStatsSnapshot,
    audioEnergyProvider: () -> Float,
    onOpenTrackMenu: () -> Unit,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (!isDragging) Modifier.clickable(onClick = onSelect) else Modifier),
        shape = RoundedCornerShape(if (isDragging) 14.dp else 0.dp),
        color = when {
            isDragging -> colorScheme.primary
                .copy(alpha = if (deckColors.isDark) 0.24f else 0.18f)
                .compositeOver(
                    if (deckColors.isDark) Color(0xFF0E131D).copy(alpha = 0.36f) else Color.White.copy(alpha = 0.44f),
                )
            isCurrent -> colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.16f else 0.10f)
            else -> Color.Transparent
        },
        border = if (isDragging) BorderStroke(1.5.dp, colorScheme.primary) else null,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier.width(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = (origIndex + 1).toString(),
                    fontSize = 10.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) colorScheme.primary else colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.rotate(-90f),
                )
            }
            VinylTrackCover(
                coverUrl = track.coverUrl(200),
                size = 42.dp,
                isActive = isCurrent,
                isPopular = track.isPopular,
                isPersonalTop = personalTopTrackIds.contains(track.id),
                playCount = listeningStats.countFor(track.id, PlayStatsPeriod.ALL_TIME, track.playCount),
                playStatsPeriod = playStatsPeriod,
                showCornerRibbon = false,
                audioEnergyProvider = audioEnergyProvider,
                animateEffects = animateFire,
                modifier = if (!isDragging) {
                    Modifier.clickable(onClick = onOpenTrackMenu)
                } else {
                    Modifier
                },
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                Text(
                    text = track.title,
                    fontSize = 12.5.sp,
                    lineHeight = 15.sp,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isCurrent) colorScheme.primary else colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.artists,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (canReorder) {
                Box(
                    modifier = Modifier.size(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = strings.reorderTrackDesc,
                        tint = if (isDragging) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .then(if (!isDragging) Modifier.clickable(onClick = onRemove) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.removeFromQueueAction,
                        tint = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PortraitBottomNavIsland(
    pagerState: PagerState,
    showingQueueSheet: Boolean,
    useLiveContentBackdrop: Boolean,
    revealProvider: () -> Float,
    isSearchActive: Boolean,
    hasCurrentTrack: Boolean,
    showLyrics: Boolean,
    repeatMode: RepeatMode,
    isShuffleEnabled: Boolean,
    isReverseOrderEnabled: Boolean = false,
    playbackLocked: Boolean,
    hapticsEnabled: Boolean,
    glassTint: Color,
    onOpenTrackMenu: () -> Unit,
    onToggleLyrics: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onCycleRepeat: () -> Unit,
    onSetRepeatMode: (RepeatMode) -> Unit,
    onShuffleQueue: () -> Unit,
    onReverseQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val revealVisible by remember(showingQueueSheet) {
        derivedStateOf { revealProvider() > 0.01f }
    }
    if (!revealVisible) return

    val navInteractive by remember(showingQueueSheet) {
        derivedStateOf { revealProvider() > 0.35f }
    }
    val isCollectionTab by remember {
        derivedStateOf { pagerState.currentPage == PlatterTab.COLLECTION.ordinal }
    }
    val settledTabIdx by remember {
        derivedStateOf {
            (pagerState.currentPage + pagerState.currentPageOffsetFraction).roundToInt()
        }
    }
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = 8.dp)
            .zIndex(18f)
            .graphicsLayer {
                val r = revealProvider()
                alpha = r
                translationY = (1f - r) * 72.dp.toPx()
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = {
                    if (!navInteractive) return@Surface
                    if (isCollectionTab) onOpenTrackMenu() else onToggleLyrics()
                },
                enabled = navInteractive && hasCurrentTrack,
                shape = CircleShape,
                color = Color.Transparent,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .size(44.dp)
                    .liquidGlass(
                        cornerRadius = 22.dp,
                        isDark = deckColors.isDark,
                        tint = glassTint,
                        strong = true,
                        useContentBackdrop = useLiveContentBackdrop,
                        blurRadius = if (useLiveContentBackdrop) 14.dp else 0.dp,
                        refractionThickness = 16.dp,
                        dispersion = 4.4f,
                        shapeOverride = CircleShape,
                    ),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Crossfade(targetState = isCollectionTab, label = "bottomLeftBtn") { onCollection ->
                        Icon(
                            imageVector = if (onCollection) Icons.Rounded.MoreHoriz else Icons.Rounded.Lyrics,
                            contentDescription = if (onCollection) strings.trackActionsDesc else strings.lyricsDesc,
                            tint = when {
                                !hasCurrentTrack -> colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                                !onCollection && showLyrics -> colorScheme.primary
                                else -> lerp(colorScheme.onSurface, colorScheme.primary, 0.25f)
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .weight(1f)
                    .liquidGlass(
                        cornerRadius = 28.dp,
                        isDark = deckColors.isDark,
                        tint = glassTint,
                        strong = true,
                        useContentBackdrop = useLiveContentBackdrop,
                        blurRadius = if (useLiveContentBackdrop) 14.dp else 0.dp,
                        refractionThickness = 18.dp,
                        dispersion = 4.4f,
                        shapeOverride = CircleShape,
                    ),
            ) {
                BoxWithConstraints(modifier = Modifier.padding(3.dp)) {
                    val tabCount = PlatterTab.entries.size
                    val tabWidth = maxWidth / tabCount
                    val indicatorAlphaState = animateFloatAsState(
                        targetValue = if (isSearchActive) 0f else 1f,
                        animationSpec = tween(200),
                        label = "navIslandAlpha",
                    )
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer { alpha = indicatorAlphaState.value },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(tabWidth)
                                    .graphicsLayer {
                                        val livePage = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                            .coerceIn(0f, (tabCount - 1).toFloat())
                                        translationX = tabWidth.toPx() * livePage
                                    }
                                    .clip(CircleShape)
                                    .background(colorScheme.primary.copy(alpha = 0.90f)),
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            PlatterTab.entries.forEachIndexed { index, tab ->
                                val isSelected = !isSearchActive && settledTabIdx == index
                                val tabTitle = if (tab == PlatterTab.PLAYER) strings.tabPlayer else strings.tabCollection
                                val contentColor = if (isSelected) colorScheme.onPrimary else colorScheme.onSurface
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .clickable(enabled = navInteractive) { onSelectTab(index) }
                                        .padding(vertical = 6.dp, horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tabTitle,
                                        tint = contentColor,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = tabTitle,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = contentColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val repeatIcon = if (repeatMode == RepeatMode.ONE) {
                Icons.Rounded.RepeatOne
            } else {
                Icons.Rounded.Repeat
            }
            RepeatHoldContainer(
                repeatMode = repeatMode,
                isShuffleEnabled = isShuffleEnabled,
                isReverseOrderEnabled = isReverseOrderEnabled,
                enabled = navInteractive && !playbackLocked,
                hapticsEnabled = hapticsEnabled,
                onCycleRepeat = { if (navInteractive) onCycleRepeat() },
                onSetRepeatMode = onSetRepeatMode,
                onShuffleQueue = onShuffleQueue,
                onReverseQueue = onReverseQueue,
                popupAbove = true,
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Transparent,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .size(44.dp)
                        .liquidGlass(
                            cornerRadius = 22.dp,
                            isDark = deckColors.isDark,
                            tint = glassTint,
                            strong = true,
                            useContentBackdrop = useLiveContentBackdrop,
                            blurRadius = if (useLiveContentBackdrop) 14.dp else 0.dp,
                            refractionThickness = 16.dp,
                            dispersion = 4.4f,
                            shapeOverride = CircleShape,
                        ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = repeatIcon,
                            contentDescription = strings.repeatOnDesc,
                            tint = when {
                                playbackLocked -> colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                repeatMode != RepeatMode.OFF -> colorScheme.primary
                                else -> lerp(colorScheme.onSurfaceVariant, colorScheme.primary, 0.22f)
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggedTracksGhostChip(
    dragged: List<Track>,
    rootPosProvider: () -> Offset,
    isHovered: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val firstTrack = dragged.first()
    Surface(
        modifier = Modifier
            .zIndex(50f)
            .graphicsLayer {
                val pos = rootPosProvider()
                translationX = pos.x - 105.dp.toPx()
                translationY = pos.y - 40.dp.toPx()
            },
        shape = CircleShape,
        color = if (deckColors.isDark) Color(0xFF141923).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.96f),
        border = BorderStroke(
            1.5.dp,
            if (isHovered) colorScheme.primary else Color.White.copy(alpha = 0.45f),
        ),
        shadowElevation = 14.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (dragged.size > 1) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "+${dragged.size}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onPrimary,
                    )
                }
                Text(
                    text = strings.selectedCountLabel(dragged.size),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 170.dp),
                )
            } else {
                val cUrl = firstTrack.coverUrl(120)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (cUrl != null) {
                        AsyncImage(
                            model = cUrl,
                            contentDescription = firstTrack.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Rounded.Album, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    text = firstTrack.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 170.dp),
                )
            }
        }
    }
}
