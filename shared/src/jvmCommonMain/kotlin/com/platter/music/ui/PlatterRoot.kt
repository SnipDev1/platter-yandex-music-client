package com.platter.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Animatable as ColorAnimatable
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
import androidx.compose.material.icons.rounded.ChatBubbleOutline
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
import androidx.compose.material3.ColorScheme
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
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
import com.platter.music.data.api.ChatAttachmentDto
import com.platter.music.data.api.FriendPrivacySettings
import com.platter.music.data.api.FriendSummaryDto
import com.platter.music.data.api.GlobalSearchResults
import com.platter.music.data.api.RztLookupState
import com.platter.music.data.api.YandexMusicDeepLink
import com.platter.music.data.api.YandexMusicLinkParser
import com.platter.music.data.local.AppSettings
import com.platter.music.data.repository.FckCensorStatus
import com.platter.music.data.repository.MusicRepository
import com.platter.music.data.update.ReleaseUpdate
import com.platter.music.domain.ListeningRecap
import com.platter.music.domain.ListeningRecapCalculator
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.TrackDetailedAnalytics
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.ThemeMode
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.playback.PlayerState
import com.platter.music.playback.RoomNoticeType
import com.platter.music.playback.RoomPermissions
import com.platter.music.playback.RoomSyncRules
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.PlatformUiActions
import com.platter.music.platform.PlatterHaptic
import com.platter.music.platform.buildAmbientCoverImageRequest
import com.platter.music.platform.platformAmbientBlur
import com.platter.music.platform.supportsAmbientImageBlur
import com.platter.music.platform.updatePlatformStaticAmbientBackdrop
import com.platter.music.platform.usesLiveAmbientCoverBlur
import com.platter.music.ui.artist.ArtistScreen
import com.platter.music.ui.auth.AuthScreen
import com.platter.music.ui.collection.AllAlbumsSheet
import com.platter.music.ui.collection.AllAlbumsSheetRequest
import com.platter.music.ui.collection.CollectionScreen
import com.platter.music.ui.collection.LocalOpenAllAlbumsSheet
import com.platter.music.ui.components.AddToPlaylistDialog
import com.platter.music.ui.components.CrossedHeartIcon
import com.platter.music.ui.components.FireworkBurstOverlay
import com.platter.music.ui.components.HoldReactionButton
import com.platter.music.ui.components.IncomingReactionBackgroundOverlay
import com.platter.music.ui.components.IncomingReactionToastOverlay
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.LivingLightAuroraBackground
import com.platter.music.ui.components.rememberIncomingReactionState
import com.platter.music.ui.components.ListeningRecapOverlay
import com.platter.music.ui.components.LocalLikedPulseAlpha
import com.platter.music.ui.components.LocalIsFckCensorTrack
import com.platter.music.ui.components.LocalPopularTrackIds
import com.platter.music.ui.components.LocalVinylTextMeasurer
import com.platter.music.ui.components.RztReleaseScreen
import com.platter.music.ui.components.ShareToChatDialog
import com.platter.music.ui.components.SocialDrawerRoute
import com.platter.music.ui.components.SocialHubSheet
import com.platter.music.ui.components.TrackMenuSheet
import com.platter.music.ui.components.TrackStatsSheet
import com.platter.music.ui.components.VinylTrackCover
import com.platter.music.ui.components.rememberSharedLikedPulseAlphaState
import com.platter.music.ui.components.rememberVerticalSheetSwipeState
import com.platter.music.ui.components.toChatAttachment
import com.platter.music.ui.player.LocalOpenRepeatHoldMenu
import com.platter.music.ui.player.PlayerQueueIslandOverlay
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
import com.platter.music.ui.theme.LiquidGlassBackdrop
import com.platter.music.ui.theme.LocalGlassBgBackdrop
import com.platter.music.ui.theme.LocalGlassContentBackdrop
import com.platter.music.ui.theme.LocalGlassDiscBackdrop
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterLiveAccentProvider
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.PlatterLiveAccent
import com.platter.music.ui.theme.PlatterTheme
import com.platter.music.ui.theme.adaptColorSchemeForBackdrop
import com.platter.music.ui.theme.computeEffectiveBackdropColor
import com.platter.music.ui.theme.deckColorsFor
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.lerpColorScheme
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassBackdropSource
import com.platter.music.ui.theme.platterBaseBackground
import com.platter.music.ui.theme.platterBaseColorScheme
import com.platter.music.ui.theme.rememberLiquidGlassBackdrop
import com.platter.music.ui.theme.resolveEffectiveDarkTheme
import com.platter.music.ui.theme.resolveLiveSwipeDarkMix
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class RootValueRef<T>(var value: T)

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

@OptIn(ExperimentalComposeUiApi::class)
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
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showWaveTuner by rememberSaveable { mutableStateOf(false) }
    var showRecap by rememberSaveable { mutableStateOf(false) }
    var showListeningRoom by rememberSaveable { mutableStateOf(false) }
    var socialHubInitialTab by rememberSaveable { mutableIntStateOf(0) }
    var socialInitialRoute by remember { mutableStateOf<SocialDrawerRoute>(SocialDrawerRoute.Home) }
    var socialRouteEpoch by remember { mutableIntStateOf(0) }
    var pendingDuplicatePlaylistAdd by remember { mutableStateOf<Pair<Crate, Track>?>(null) }
    var friendPrefillCode by remember { mutableStateOf<String?>(null) }
    var shareChatAttachment by remember { mutableStateOf<ChatAttachmentDto?>(null) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var isMiniQueueExpanded by remember { mutableStateOf(false) }
    var fireworkBurstEpoch by remember { mutableIntStateOf(0) }
    var fireworkBurstIsLike by remember { mutableStateOf(true) }
    var discEffectFrameTick by remember { mutableIntStateOf(0) }
    val incomingReactionState = rememberIncomingReactionState(
        reactionBursts = app.friendsController.reactionBursts,
        onBackgroundFrameTick = { discEffectFrameTick++ },
    )
    val queueOpenFractionState = remember { mutableFloatStateOf(0f) }
    val queueCapsuleBoundsRef = remember { mutableStateOf<Rect?>(null) }
    val waveOpenFractionState = remember { mutableFloatStateOf(0f) }
    val waveCapsuleBoundsRef = remember { mutableStateOf<Rect?>(null) }
    var draggedEnqueueTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var draggedEnqueueRootPos by remember { mutableStateOf(Offset.Zero) }
    val miniPlayerBoundsRef = remember { RootValueRef<Rect?>(null) }
    val rootBoundsWidthRef = remember { RootValueRef(0f) }
    val rootBoundsHeightRef = remember { RootValueRef(0f) }
    val mainPagerSizeRef = remember { RootValueRef(IntSize.Zero) }
    val playerDiscPage0CenterRef = remember { RootValueRef<Offset?>(null) }
    var roomPrefillCode by remember { mutableStateOf<String?>(null) }
    var recapPeriod by rememberSaveable { mutableStateOf(PlayStatsPeriod.MONTH) }
    var currentRecap by remember { mutableStateOf<ListeningRecap?>(null) }
    var isRecapLoading by remember { mutableStateOf(false) }
    var recapErrorMessage by remember { mutableStateOf<String?>(null) }
    var recapReloadTick by remember { mutableIntStateOf(0) }
    var activeMenuTrack by remember { mutableStateOf<Track?>(null) }
    var activeMenuFromDisc by remember { mutableStateOf(false) }
    val discMenuFlipProgressState = remember { mutableFloatStateOf(0f) }
    var activeMenuRemoveAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var activeAllAlbumsRequest by remember { mutableStateOf<AllAlbumsSheetRequest?>(null) }
    var activeRepeatMenuRequest by remember { mutableStateOf<RepeatHoldMenuRequest?>(null) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var statsTrack by remember { mutableStateOf<Track?>(null) }
    var activeRztTrack by remember { mutableStateOf<Track?>(null) }
    var rztRefreshEpoch by remember { mutableIntStateOf(0) }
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
    var showQueueSheet by rememberSaveable { mutableStateOf(false) }
    val discSwipeFractionState = remember { mutableFloatStateOf(0f) }
    val pendingSwipeBgSnap = remember { booleanArrayOf(false) }

    // Artist Page stack (supports Artist -> Featured/Related Artist -> Back cleanly)
    var artistStack by remember { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }
    val openedArtistId = artistStack.lastOrNull()?.first
    val openedArtistName = artistStack.lastOrNull()?.second.orEmpty()
    var artistErrorMessage by remember { mutableStateOf<String?>(null) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(openedArtistId, openedCrate, showSearch) {
        if (openedArtistId != null || openedCrate != null || !showSearch) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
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
    val sleepTimerState by app.playbackController.sleepTimerFlow.collectAsStateWithLifecycle()
    val roomState by app.playbackController.roomState.collectAsStateWithLifecycle()
    val pendingRoomJoinCode by app.playbackController.pendingRoomJoinCode.collectAsStateWithLifecycle()
    val friendsState by app.friendsController.state.collectAsStateWithLifecycle()
    val pendingFriendInviteCode by app.playbackController.pendingFriendInviteCode.collectAsStateWithLifecycle()
    val pendingOpenChatId by app.playbackController.pendingOpenChatId.collectAsStateWithLifecycle()
    val pendingOpenFriendsHub by app.playbackController.pendingOpenFriendsHub.collectAsStateWithLifecycle()
    val pendingYandexLink by app.playbackController.pendingYandexLink.collectAsStateWithLifecycle()
    val playbackLocked = !roomState.canControlPlayback
    val skipLocked = !roomState.canSkipTracks
    val editQueueLocked = !roomState.canEditQueue
    val changeSourceLocked = !roomState.canChangeSource

    LaunchedEffect(isAuthenticated, pendingRoomJoinCode) {
        if (isAuthenticated && pendingRoomJoinCode != null) {
            roomPrefillCode = app.playbackController.consumePendingRoomJoinCode()
            socialHubInitialTab = 1
            socialInitialRoute = SocialDrawerRoute.Home
            socialRouteEpoch++
            showListeningRoom = true
        }
    }

    LaunchedEffect(isAuthenticated, pendingFriendInviteCode) {
        if (isAuthenticated && pendingFriendInviteCode != null) {
            friendPrefillCode = app.playbackController.consumePendingFriendInviteCode()
            socialHubInitialTab = 0
            socialInitialRoute = SocialDrawerRoute.AddFriend
            socialRouteEpoch++
            showListeningRoom = true
        }
    }

    LaunchedEffect(isAuthenticated, pendingOpenFriendsHub) {
        if (isAuthenticated && pendingOpenFriendsHub) {
            app.playbackController.consumePendingOpenFriendsHub()
            socialHubInitialTab = 0
            socialInitialRoute = SocialDrawerRoute.Home
            socialRouteEpoch++
            showListeningRoom = true
            app.friendsController.refreshAll(silent = true)
        }
    }

    LaunchedEffect(isAuthenticated, pendingOpenChatId) {
        if (isAuthenticated && pendingOpenChatId != null) {
            val chatId = app.playbackController.consumePendingOpenChatId()
            if (chatId != null) {
                socialHubInitialTab = 0
                socialInitialRoute = SocialDrawerRoute.Chat(chatId)
                socialRouteEpoch++
                showListeningRoom = true
                app.friendsController.loadChat(chatId)
            }
        }
    }

    val animationsActiveState = rememberUpdatedState(LocalPlatterAnimationsActive.current)
    LaunchedEffect(isAuthenticated) {
        if (isAuthenticated) {
            app.friendsController.registerCurrentPushToken()
            app.friendsController.refreshAll(silent = true)
            while (isAuthenticated) {
                delay(60_000L)
                if (animationsActiveState.value) {
                    app.friendsController.refreshAll(silent = true)
                }
            }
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
                    notice.actor ?: currentStrings.guestFallback,
                    notice.detail.orEmpty(),
                )
                RoomNoticeType.REMOTE_SOURCE_CHANGED -> currentStrings.roomRemoteSourceChangedMsg(
                    notice.actor ?: currentStrings.participantFallback,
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
    LaunchedEffect(isAuthenticated, settings.accountInfo, crates) {
        if (isAuthenticated) {
            val account = settings.accountInfo
            app.friendsController.syncMyProfileAndPlaylists(
                displayName = account?.displayName?.ifBlank { null } ?: account?.login,
                accountUid = account?.uid,
                crates = crates,
                defaultAvatarUrl = account?.avatarUrl,
            )
        }
    }
    val likedTrackIds by app.repository.likedIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val likedAlbumIds by app.repository.likedAlbumIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val likedArtistIds by app.repository.likedArtistIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val dislikedArtistIds by app.repository.dislikedArtistIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val wavePresets by app.repository.wavePresetsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val personalTopTrackIds by app.repository.personalTopIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val popularTrackIds by app.repository.popularTrackIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val fckCensorCatalog by app.fckCensor.catalogFlow.collectAsStateWithLifecycle()
    val fckCensorStatus by app.fckCensor.status.collectAsStateWithLifecycle()
    val playScores by app.repository.playScoresFlow.collectAsStateWithLifecycle()
    val listeningStats by app.repository.listeningStatsFlow.collectAsStateWithLifecycle()
    val localDeviceTracks by app.repository.localDeviceTracksFlow.collectAsStateWithLifecycle()
    val offlineIds by app.repository.offlineTrackIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val offlineBytes by app.offlineManager.totalOfflineBytes.collectAsStateWithLifecycle(initialValue = 0L)
    val energyProvider = remember(app) { { app.scrubAudioBuffer.liveAudioEnergy } }
    val beatProvider = remember(app) { { app.scrubAudioBuffer.liveBeatPulse } }
    val rhythmProvider = remember(app) { { app.scrubAudioBuffer.liveRhythm } }
    val latestListeningStats by rememberUpdatedState(listeningStats)
    val latestCrates by rememberUpdatedState(crates)
    val firstArtistId = playerState.currentTrack?.artistRefs?.firstOrNull()?.id
    val currentArtistAvatarUrl by produceState<String?>(
        initialValue = null,
        key1 = firstArtistId,
    ) {
        if (firstArtistId == null) {
            value = null
            return@produceState
        }
        val cachedAvatar = app.repository.getKnownArtistAvatarUrl(firstArtistId, 200)
            ?: latestCrates.firstOrNull { it.type == CrateType.ARTIST && it.ownerUid == firstArtistId }?.coverUrl(200)
            ?: formatYandexCoverUrl(
                latestListeningStats.topArtists.firstOrNull { it.artistId == firstArtistId }?.coverUri,
                200,
            )
        value = cachedAvatar
        if (cachedAvatar == null) {
            val fetched = runCatching { app.repository.getArtistAvatar(firstArtistId) }
                .getOrNull()
                ?.let { raw -> formatYandexCoverUrl(raw, 200) }
            if (fetched != null) value = fetched
        }
    }

    LaunchedEffect(showRecap, recapPeriod, listeningStats, personalTopTrackIds, recapReloadTick) {
        if (!showRecap) {
            currentRecap = null
            isRecapLoading = false
            recapErrorMessage = null
            return@LaunchedEffect
        }
        isRecapLoading = true
        recapErrorMessage = null
        val res = runUiCatching {
            withContext(Dispatchers.Default) {
                val priorityIds = listeningStats.trackStats.values
                    .sortedByDescending { it.countFor(recapPeriod) }
                    .take(50)
                    .map { it.trackId }
                val (tracksMap, events) = app.repository.loadRecapContext(
                    trackIds = listeningStats.trackStats.keys,
                    priorityTrackIds = priorityIds,
                    period = recapPeriod,
                )
                ListeningRecapCalculator.compute(
                    period = recapPeriod,
                    snapshot = listeningStats,
                    tracksById = tracksMap,
                    playEvents = events,
                    personalTopTrackIds = personalTopTrackIds,
                )
            }
        }
        res.onSuccess { computed ->
            currentRecap = computed
        }.onFailure { err ->
            recapErrorMessage = err.localizedMessage ?: strings.syncFailedMsg
        }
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
        if (isAuthenticated) {
            app.playbackController.startRemoteSync()
        } else {
            app.playbackController.stopRemoteSync()
        }
    }

    fun dismissAllOverlays() {
        showSettings = false
        showSearch = false
        showLyrics = false
        showWaveTuner = false
        showRecap = false
        showListeningRoom = false
        socialInitialRoute = SocialDrawerRoute.Home
        shareChatAttachment = null
        friendPrefillCode = null
        app.friendsController.closeChat()
        showQueueSheet = false
        openedCrate = null
        artistStack = emptyList()
        artistErrorMessage = null
        activeMenuTrack = null
        activeMenuFromDisc = false
        discMenuFlipProgressState.floatValue = 0f
        activeMenuRemoveAction = null
        activeAllAlbumsRequest = null
        activeRepeatMenuRequest = null
        statsTrack = null
        addToPlaylistTrack = null
        isMiniQueueExpanded = false
    }

    LaunchedEffect(app.repository) {
        app.repository.authInvalidated.collect {
            dismissAllOverlays()
            app.friendsController.resetSession()
            app.playbackController.resetForLogout()
            app.repository.logout()
            isAuthenticated = false
            authError = latestStrings.sessionExpiredMsg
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

    fun openArtist(artistId: Long, name: String, pushToStack: Boolean = true) {
        openedCrate = null
        showQueueSheet = false
        if (pushToStack) {
            artistStack = if (artistStack.lastOrNull()?.first == artistId) {
                artistStack.dropLast(1) + (artistId to (name.ifBlank { artistStack.last().second }))
            } else {
                artistStack + (artistId to name)
            }
        }
        artistErrorMessage = null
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
                    val msg = err?.localizedMessage ?: strings.artistLoadFailedMsg
                    if (artistStack.lastOrNull()?.first == artistId) {
                        artistErrorMessage = msg
                        snackbarHostState.showSnackbar(msg)
                    }
                    return@launch
                }
                val page0 = page0Res.getOrDefault(emptyList())
                if (artistStack.lastOrNull()?.first != artistId) return@launch
                if (brief != null) {
                    artistPageData = brief
                    if (brief.name.isNotBlank() && artistStack.lastOrNull()?.second.isNullOrBlank()) {
                        artistStack = artistStack.dropLast(1) + (artistId to brief.name)
                    }
                }
                val initialMerged = if (page0.isNotEmpty()) page0 else brief?.popularTracks.orEmpty()
                artistTracks = initialMerged
                artistTracksPage = 0
                isArtistLoading = false
                artistHasMore = page0.size >= pageSize
            } finally {
                if (artistLoadJob === job && artistStack.lastOrNull()?.first == artistId) {
                    isArtistLoading = false
                    isArtistLoadingMore = false
                }
            }
        }
        artistLoadJob = job
    }

    fun popArtist() {
        if (artistStack.isEmpty()) return
        val next = artistStack.dropLast(1)
        artistStack = next
        artistErrorMessage = null
        val prev = next.lastOrNull()
        if (prev != null) {
            openArtist(prev.first, prev.second, pushToStack = false)
        } else {
            artistLoadJob?.cancel()
            isArtistLoading = false
            isArtistLoadingMore = false
        }
    }

    fun loadMoreArtistTracks() {
        val aid = artistStack.lastOrNull()?.first ?: return
        if (isArtistLoadingMore || !artistHasMore) return
        isArtistLoadingMore = true
        val pageSize = 100
        val nextPage = artistTracksPage + 1
        scope.launch {
            try {
                runUiCatching { app.repository.getArtistTracksPage(aid, page = nextPage, pageSize = pageSize) }
                    .onSuccess { more ->
                        if (artistStack.lastOrNull()?.first == aid) {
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

    fun playFriendTracks(track: Track, list: List<Track>, sourceTitle: String) {
        showListeningRoom = false
        val cleanTrack = track.copy(playCount = 0)
        val cleanList = list.map { it.copy(playCount = 0) }
        if (cleanList.size <= 1) {
            app.playbackController.playSingleTrack(cleanTrack)
        } else {
            val idx = cleanList.indexOfFirst { it.id == cleanTrack.id }.coerceAtLeast(0)
            val crate = Crate(
                id = "friend_tracks_${cleanTrack.id}",
                type = CrateType.SEARCH,
                title = sourceTitle,
                coverUri = cleanTrack.coverUri,
                trackCount = cleanList.size,
            )
            app.playbackController.playCrate(crate, cleanList, idx)
        }
        scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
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

    fun openAlbumById(rawAlbumId: String) {
        val albId = rawAlbumId.toLongOrNull() ?: return
        val placeholder = Crate(
            id = "alb_$albId",
            type = CrateType.ALBUM,
            title = "…",
            ownerUid = albId,
            isLiked = likedAlbumIds.contains("alb_$albId"),
        )
        openedCrate = placeholder
        openedCrateTracks = emptyList()
        isCrateLoading = true
        scope.launch {
            runUiCatching { app.repository.loadExternalAlbum(albId) }
                .onSuccess { (crate, tracks) ->
                    if (openedCrate?.id == placeholder.id) {
                        openedCrate = crate
                        openedCrateTracks = tracks
                    }
                }
                .onFailure { err ->
                    if (openedCrate?.id == placeholder.id) openedCrate = null
                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.playlistOpenFailedMsg)
                }
            isCrateLoading = false
        }
    }

    fun playStatsTrackList(track: Track, list: List<Track>, title: String) {
        val idx = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val crate = Crate(
            id = "crate_stats_top",
            type = CrateType.HISTORY,
            title = title,
            trackCount = list.size,
        )
        app.playbackController.playCrate(crate, list, idx)
        scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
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
        activeMenuFromDisc = false
        discMenuFlipProgressState.floatValue = 0f
        activeMenuTrack = track
    }

    fun openTrackMenuFromDisc(track: Track) {
        activeMenuRemoveAction = null
        val discVisible = (!showLyrics || uiActions.isDesktop) &&
            (!showQueueSheet || uiActions.isDesktop) &&
            openedCrate == null &&
            artistStack.isEmpty() &&
            !showSearch &&
            !showSettings &&
            !showRecap &&
            activeRztTrack == null &&
            pagerState.currentPage == PlatterTab.PLAYER.ordinal
        activeMenuFromDisc = discVisible
        discMenuFlipProgressState.floatValue = 0f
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
                            activeMenuFromDisc = false
                            discMenuFlipProgressState.floatValue = 0f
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
                            artistStack = emptyList()
                            showQueueSheet = false
                            app.playbackController.playCrate(albumPair.first, albumPair.second, idxInAlbum)
                            pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal)
                        } else {
                            val tr = runUiCatching { app.repository.loadExternalTrack(link.trackId, link.albumId) }.getOrNull()
                            if (tr != null) {
                                showSearch = false
                                openedCrate = null
                                artistStack = emptyList()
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
                    artistStack = emptyList()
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
                    artistStack = emptyList()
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
                        artistStack = emptyList()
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
    val bgTopColorAnim = remember { ColorAnimatable(coverPrimaryTarget) }
    val bgMidColorAnim = remember { ColorAnimatable(coverSecondaryTarget) }
    val statsTracksById by produceState(
        initialValue = emptyMap<String, Track>(),
        key1 = isAuthenticated,
        key2 = listeningStats,
        key3 = playStatsPeriod,
    ) {
        if (!isAuthenticated || listeningStats.trackStats.isEmpty()) return@produceState
        if (value.isEmpty() && pagerState.currentPage != PlatterTab.COLLECTION.ordinal) {
            delay(500L)
        }
        val topIds = withContext(Dispatchers.Default) {
            listeningStats.trackStats.values
                .sortedByDescending { it.countFor(playStatsPeriod) }
                .take(50)
                .map { it.trackId }
        }
        if (topIds.isNotEmpty()) {
            val resolved = runUiCatching { app.repository.resolveTracksByIds(topIds, topIds) }.getOrDefault(emptyMap())
            if (pagerState.isScrollInProgress) {
                snapshotFlow { !pagerState.isScrollInProgress }.first { it }
            }
            value = resolved
        }
    }
    val hasTrackBackdrop = !showRecap && activeRztTrack == null && playerState.currentTrack != null
    LaunchedEffect(playerState.currentTrack?.id, rztRefreshEpoch) {
        val tr = playerState.currentTrack ?: return@LaunchedEffect
        delay(700L)
        app.rztClient.lookupTrack(tr)
    }
    val bgIntensityState = animateFloatAsState(
        targetValue = if (hasTrackBackdrop) 1f else 0f,
        animationSpec = tween(450),
        label = "playerBgIntensity",
    )
    val (targetColorScheme, effectiveIsDark) = remember(
        baseColorScheme,
        baseDeckColors.isDark,
        coverPrimaryTarget,
        coverSecondaryTarget,
        coverAccentOverride,
        coverSecondaryOverride,
        hasTrackBackdrop,
    ) {
        resolveTrackScheme(
            baseScheme = baseColorScheme,
            baseIsDark = baseDeckColors.isDark,
            primaryTarget = coverPrimaryTarget,
            secondaryTarget = coverSecondaryTarget,
            accentOverride = coverAccentOverride,
            secondaryOverride = coverSecondaryOverride,
            hasTrackBackdrop = hasTrackBackdrop,
        )
    }
    val nextSchemePair = rememberNeighborTrackScheme(
        coverAccentEnabled = settings.coverAccentEnabled,
        autoThemeFromCover = settings.autoThemeFromCover,
        baseColorScheme = baseColorScheme,
        baseIsDark = baseDeckColors.isDark,
        hasTrackBackdrop = hasTrackBackdrop,
        primaryArgb = playerState.nextCoverPrimaryArgb,
        secondaryArgb = playerState.nextCoverSecondaryArgb,
        coverIsLight = playerState.nextCoverIsLight,
    )
    val prevSchemePair = rememberNeighborTrackScheme(
        coverAccentEnabled = settings.coverAccentEnabled,
        autoThemeFromCover = settings.autoThemeFromCover,
        baseColorScheme = baseColorScheme,
        baseIsDark = baseDeckColors.isDark,
        hasTrackBackdrop = hasTrackBackdrop,
        primaryArgb = playerState.prevCoverPrimaryArgb,
        secondaryArgb = playerState.prevCoverSecondaryArgb,
        coverIsLight = playerState.prevCoverIsLight,
    )
    val bgDarkMixAnim = remember { Animatable(if (effectiveIsDark) 1f else 0f) }
    val bgWhitenessAnim = remember { Animatable(playerState.coverWhiteness) }
    val uiPrimaryAnim = remember { ColorAnimatable(targetColorScheme.primary) }
    val uiSecondaryAnim = remember { ColorAnimatable(targetColorScheme.secondary) }
    val schemeBlendStart = remember { mutableStateOf(targetColorScheme) }
    val schemeBlendProgress = remember { Animatable(1f) }
    var displayedScheme by remember { mutableStateOf(targetColorScheme) }

    LaunchedEffect(
        coverPrimaryTarget,
        coverSecondaryTarget,
        targetColorScheme,
        effectiveIsDark,
        playerState.coverWhiteness,
        playerState.currentTrack?.id,
    ) {
        if (hasTrackBackdrop &&
            settings.coverAccentEnabled &&
            playerState.coverPrimaryArgb == null &&
            playerState.currentTrack?.coverUrl(200) != null
        ) {
            delay(180L)
        }
        if (pendingSwipeBgSnap[0]) {
            pendingSwipeBgSnap[0] = false
            bgTopColorAnim.snapTo(coverPrimaryTarget)
            bgMidColorAnim.snapTo(coverSecondaryTarget)
            bgDarkMixAnim.snapTo(if (effectiveIsDark) 1f else 0f)
            bgWhitenessAnim.snapTo(playerState.coverWhiteness)
            uiPrimaryAnim.snapTo(targetColorScheme.primary)
            uiSecondaryAnim.snapTo(targetColorScheme.secondary)
            schemeBlendStart.value = targetColorScheme
            schemeBlendProgress.snapTo(1f)
            displayedScheme = targetColorScheme
        } else {
            schemeBlendStart.value = displayedScheme
            schemeBlendProgress.snapTo(0f)
            val floatSpec = tween<Float>(460, easing = FastOutSlowInEasing)
            val colorSpec = tween<Color>(460, easing = FastOutSlowInEasing)
            launch { bgTopColorAnim.animateTo(coverPrimaryTarget, colorSpec) }
            launch { bgMidColorAnim.animateTo(coverSecondaryTarget, colorSpec) }
            launch { bgDarkMixAnim.animateTo(if (effectiveIsDark) 1f else 0f, floatSpec) }
            launch { bgWhitenessAnim.animateTo(playerState.coverWhiteness, floatSpec) }
            launch { uiPrimaryAnim.animateTo(targetColorScheme.primary, colorSpec) }
            launch { uiSecondaryAnim.animateTo(targetColorScheme.secondary, colorSpec) }
            launch { schemeBlendProgress.animateTo(1f, floatSpec) }
        }
    }

    val latestTargetColorScheme by rememberUpdatedState(targetColorScheme)
    val latestNextScheme by rememberUpdatedState(nextSchemePair.first)
    val latestPrevScheme by rememberUpdatedState(prevSchemePair.first)
    val latestHasNextAccent by rememberUpdatedState(playerState.nextCoverPrimaryArgb != null || !settings.coverAccentEnabled)
    val latestHasPrevAccent by rememberUpdatedState(playerState.prevCoverPrimaryArgb != null || !settings.coverAccentEnabled)
    LaunchedEffect(Unit) {
        snapshotFlow {
            val curBlended = lerpColorScheme(
                schemeBlendStart.value,
                latestTargetColorScheme,
                schemeBlendProgress.value,
            )
            val rawFrac = discSwipeFractionState.floatValue
            when {
                rawFrac < -0.001f && latestHasNextAccent -> {
                    val q = ((-rawFrac).coerceIn(0f, 1f) * 5f).roundToInt() / 5f
                    lerpColorScheme(curBlended, latestNextScheme, q)
                }
                rawFrac > 0.001f && latestHasPrevAccent -> {
                    val q = (rawFrac.coerceIn(0f, 1f) * 5f).roundToInt() / 5f
                    lerpColorScheme(curBlended, latestPrevScheme, q)
                }
                else -> curBlended
            }
        }
            .distinctUntilChanged()
            .conflate()
            .collect { nextUiScheme ->
                if (displayedScheme != nextUiScheme) {
                    displayedScheme = nextUiScheme
                    if (kotlin.math.abs(discSwipeFractionState.floatValue) > 0.001f) {
                        delay(56L)
                    } else {
                        delay(44L)
                    }
                }
            }
    }

    val colorScheme = displayedScheme
    val displayedIsDark = colorScheme.background.luminance() < 0.22f
    val navGlassTint = colorScheme.primary.copy(
        alpha = if (settings.coverAccentEnabled && playerState.coverPrimaryArgb != null) 0.90f else 0.35f,
    )
    val deckColors = deckColorsFor(displayedIsDark)
    LaunchedEffect(effectiveIsDark) {
        onEffectiveDarkChanged(effectiveIsDark)
    }

    val liveAccentEvaluator = {
        val rawFrac = discSwipeFractionState.floatValue
        val accentFrac = if (settings.coverAccentEnabled) rawFrac else 0f
        val curDarkMix = bgDarkMixAnim.value
        val liveTop = lerpSwipeBgColor(bgTopColorAnim.value, accentFrac, playerState.nextCoverPrimaryArgb, playerState.prevCoverPrimaryArgb)
        val liveMid = lerpSwipeBgColor(bgMidColorAnim.value, accentFrac, playerState.nextCoverSecondaryArgb, playerState.prevCoverSecondaryArgb)
        val liveDarkMix = when {
            rawFrac < -0.001f -> resolveLiveSwipeDarkMix(
                currentIsDark = curDarkMix >= 0.5f,
                neighborCoverIsLight = playerState.nextCoverIsLight,
                autoThemeFromCover = settings.autoThemeFromCover,
                swipeFraction = (-rawFrac).coerceIn(0f, 1f),
                curMixOverride = curDarkMix,
            )
            rawFrac > 0.001f -> resolveLiveSwipeDarkMix(
                currentIsDark = curDarkMix >= 0.5f,
                neighborCoverIsLight = playerState.prevCoverIsLight,
                autoThemeFromCover = settings.autoThemeFromCover,
                swipeFraction = rawFrac.coerceIn(0f, 1f),
                curMixOverride = curDarkMix,
            )
            else -> curDarkMix
        }
        val lightBg = if (!baseDeckColors.isDark) baseColorScheme.background else platterBaseBackground(false)
        val darkBg = if (baseDeckColors.isDark) baseColorScheme.background else platterBaseBackground(true)
        val liveBg = lerp(lightBg, darkBg, liveDarkMix)
        val intensity = bgIntensityState.value
        val topA = (0.46f + (0.66f - 0.46f) * liveDarkMix) * intensity
        val midA = (0.28f + (0.42f - 0.28f) * liveDarkMix) * intensity
        val lowA = (0.10f + (0.16f - 0.10f) * liveDarkMix) * intensity
        val effectiveBackdrop = computeEffectiveBackdropColor(
            baseBackground = liveBg,
            topColor = liveTop,
            midColor = liveMid,
            topAlpha = topA,
            midAlpha = midA,
            lowAlpha = lowA,
        )
        val livePrimary = lerpSwipeColor(
            base = uiPrimaryAnim.value,
            swipeFrac = rawFrac,
            nextColor = if (playerState.nextCoverPrimaryArgb != null || !settings.coverAccentEnabled) nextSchemePair.first.primary else null,
            prevColor = if (playerState.prevCoverPrimaryArgb != null || !settings.coverAccentEnabled) prevSchemePair.first.primary else null,
        )
        val liveSecondary = lerpSwipeColor(
            base = uiSecondaryAnim.value,
            swipeFrac = rawFrac,
            nextColor = if (playerState.nextCoverSecondaryArgb != null || playerState.nextCoverPrimaryArgb != null || !settings.coverAccentEnabled) nextSchemePair.first.secondary else null,
            prevColor = if (playerState.prevCoverSecondaryArgb != null || playerState.prevCoverPrimaryArgb != null || !settings.coverAccentEnabled) prevSchemePair.first.secondary else null,
        )
        PlatterLiveAccent(
            primary = livePrimary,
            secondary = liveSecondary,
            effectiveBackdrop = effectiveBackdrop,
            background = liveBg,
            darkMix = liveDarkMix,
            coverWhiteness = bgWhitenessAnim.value,
        )
    }
    val latestLiveAccentEvaluator by rememberUpdatedState(liveAccentEvaluator)
    val stableLiveAccentProvider = remember { { latestLiveAccentEvaluator() } }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bgBackdrop = rememberLiquidGlassBackdrop()
    val discBackdrop = rememberLiquidGlassBackdrop()
    val contentBackdrop = rememberLiquidGlassBackdrop()
    val platformContext = LocalPlatformContext.current
    val curAmbientUrl = playerState.currentTrack?.coverUrl(200)
    val nextAmbientUrl = playerState.nextTrackIndex()?.let { playerState.queue.getOrNull(it)?.coverUrl(200) }
    val prevAmbientUrl = playerState.prevTrackIndex()?.let { playerState.queue.getOrNull(it)?.coverUrl(200) }

    val activeSheetCrate = openedCrate ?: if (showQueueSheet) playerState.activeCrate else null
    val showingQueueSheet = openedCrate == null && showQueueSheet && playerState.activeCrate != null
    val showFloatingMiniPlayer = !showRecap &&
        activeRztTrack == null &&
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

    LaunchedEffect(activeMenuTrack) {
        if (activeMenuTrack == null) {
            activeMenuFromDisc = false
            discMenuFlipProgressState.floatValue = 0f
        }
    }

    val likedPulseNeeded = !showSettings &&
        !showRecap &&
        activeRztTrack == null &&
        activeSheetCrate == null &&
        !pagerState.isScrollInProgress &&
        (pagerState.currentPage == PlatterTab.COLLECTION.ordinal || showSearch || openedArtistId != null)
    val sharedLikedPulseAlpha = rememberSharedLikedPulseAlphaState(enabled = likedPulseNeeded)
    val sharedVinylTextMeasurer = rememberTextMeasurer(cacheSize = 48)

    val openAllAlbumsSheet = remember { { req: AllAlbumsSheetRequest -> activeAllAlbumsRequest = req } }
    val openRepeatHoldMenu = remember { { req: RepeatHoldMenuRequest -> activeRepeatMenuRequest = req } }

    val isFckCensorTrackChecker = remember(fckCensorCatalog, settings.fckCensorEnabled) {
        { trackId: String ->
            settings.fckCensorEnabled && fckCensorCatalog.isTrackAffected(trackId.substringBefore(":"))
        }
    }

    MaterialTheme(colorScheme = colorScheme) {
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onBackground,
            LocalPlatterDeckColors provides deckColors,
            LocalPlatterLiveAccentProvider provides stableLiveAccentProvider,
            LocalGlassBgBackdrop provides bgBackdrop,
            LocalGlassDiscBackdrop provides discBackdrop,
            LocalGlassContentBackdrop provides contentBackdrop,
            LocalModerateGlass provides settings.moderateGlassEnabled,
            LocalLikedPulseAlpha provides sharedLikedPulseAlpha,
            LocalVinylTextMeasurer provides sharedVinylTextMeasurer,
            LocalPopularTrackIds provides popularTrackIds,
            LocalIsFckCensorTrack provides isFckCensorTrackChecker,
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
                val isDesktopInlineQueue = uiActions.isDesktop && isLandscape
                val showingModalQueueSheet = showingQueueSheet && !isDesktopInlineQueue
                val activeModalSheetCrate = openedCrate ?: if (showingModalQueueSheet) playerState.activeCrate else null
                LaunchedEffect(isLandscape) {
                    pagerState.scrollToPage(pagerState.currentPage)
                    playerDiscPage0CenterRef.value = null
                }
                val bottomNavBaseEligible = !isLandscape &&
                    openedArtistId == null &&
                    openedCrate == null &&
                    !showSettings &&
                    !showRecap &&
                    activeRztTrack == null
                val isBottomNavVisible = bottomNavBaseEligible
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
                            (pagerState.currentPage != PlatterTab.PLAYER.ordinal && !pagerState.isScrollInProgress)
                    }
                }
                val needsContentBackdrop by remember(
                    showSettings,
                    showRecap,
                    activeRztTrack,
                    showFloatingMiniPlayer,
                    showDragDropDock,
                    showWaveTuner,
                    showListeningRoom,
                    shareChatAttachment,
                    activeMenuTrack,
                    activeAllAlbumsRequest,
                    activeRepeatMenuRequest,
                    bottomNavBaseEligible,
                    showingModalQueueSheet,
                    openedCrate,
                ) {
                    derivedStateOf {
                        !showSettings &&
                            !showRecap &&
                            activeRztTrack == null &&
                            (openedCrate != null ||
                                showFloatingMiniPlayer ||
                                showDragDropDock ||
                                showingModalQueueSheet ||
                                showWaveTuner ||
                                showListeningRoom ||
                                shareChatAttachment != null ||
                                (activeMenuTrack != null && !activeMenuFromDisc) ||
                                activeAllAlbumsRequest != null ||
                                activeRepeatMenuRequest != null ||
                                (bottomNavBaseEligible && navNeedsContentBackdrop))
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
                    enabled = showLyrics &&
                        !showSearch &&
                        !showSettings &&
                        !showRecap &&
                        activeRztTrack == null &&
                        openedArtistId == null &&
                        activeModalSheetCrate == null &&
                        !showWaveTuner &&
                        !showListeningRoom &&
                        shareChatAttachment == null &&
                        activeMenuTrack == null &&
                        statsTrack == null &&
                        addToPlaylistTrack == null,
                ) {
                    showLyrics = false
                }

                PlatformBackHandler(
                    enabled = !showSearch &&
                        !showSettings &&
                        !showRecap &&
                        activeRztTrack == null &&
                        openedArtistId == null &&
                        activeModalSheetCrate == null &&
                        !showLyrics &&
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
                    // Keep Player spinning seamlessly across tab drags; start Collection animations once pager settles.
                    val overlaysClear = !showSearch &&
                        openedArtistId == null &&
                        openedCrate == null &&
                        !showSettings &&
                        !showRecap &&
                        activeRztTrack == null
                    val isPageVisible = overlaysClear && when (page) {
                        PlatterTab.PLAYER.ordinal -> pagerState.currentPage == page || pagerState.isScrollInProgress
                        else -> pagerState.currentPage == page && !pagerState.isScrollInProgress
                    }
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
                                    tiltLightingEnabled = settings.tiltLightingEnabled,
                                    bpmDiscSpeedEnabled = settings.bpmDiscSpeedEnabled,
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
                                    friendBadgeCount = friendsState.badgeCount,
                                    onOpenRoom = {
                                        socialHubInitialTab = if (roomState.isActive) 1 else 0
                                        socialInitialRoute = SocialDrawerRoute.Home
                                        showListeningRoom = true
                                    },
                                    onOpenSearch = { showSearch = true },
                                    audioEnergyProvider = energyProvider,
                                    beatPulseProvider = beatProvider,
                                    rhythmProvider = rhythmProvider,
                                    onTogglePlayPause = { app.playbackController.togglePlayPause() },
                                    onBeginScrub = { app.playbackController.beginPlatterScrub() },
                                    onScrubPosition = { ms -> app.playbackController.updateScrubPosition(ms) },
                                    onEndScrub = { ms -> app.playbackController.endPlatterScrub(ms) },
                                    onScrubVelocity = { vel -> app.playbackController.updateScrubVelocity(vel) },
                                    onCommitLiveSwipeNext = {
                                        pendingSwipeBgSnap[0] = true
                                        app.playbackController.commitLiveSwipeNext()
                                        lastAnimatedSwapEpoch = app.playbackController.state.value.recordSwapEpoch
                                    },
                                    onCommitLiveSwipePrev = {
                                        pendingSwipeBgSnap[0] = true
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
                                    onRemoveQueueIndex = { idx -> app.playbackController.removeQueueIndex(idx) },
                                    onOpenQueueTrackMenu = { idx, tr ->
                                        activeMenuFromDisc = false
                                        discMenuFlipProgressState.floatValue = 0f
                                        activeMenuRemoveAction = strings.removeFromQueueAction to {
                                            app.playbackController.removeQueueIndex(idx)
                                        }
                                        activeMenuTrack = tr
                                    },
                                    onDismissQueue = { showQueueSheet = false },
                                    isQueueOpen = showingQueueSheet,
                                    onOpenQueue = {
                                        if (isDesktopInlineQueue) {
                                            showQueueSheet = !showQueueSheet
                                        } else {
                                            showQueueSheet = true
                                        }
                                    },
                                    onBeginHoldSeek = { app.playbackController.beginSilentHoldSeek() },
                                    onStepHoldSeek = { delta -> app.playbackController.stepSilentHoldSeek(delta) },
                                    onEndHoldSeek = { app.playbackController.endSilentHoldSeek() },
                                    swipeFractionState = discSwipeFractionState,
                                    onStartWave = { seeds, title, tuning ->
                                        app.playbackController.playWave(seeds, title, tuning)
                                    },
                                    onOpenArtist = ::openArtist,
                                    onOpenAlbum = ::openAlbumForTrack,
                                    onLongPressTrack = ::handleLongPressTrack,
                                    onOpenTrackMenu = ::openTrackMenuFromDisc,
                                    volume = desktopVolume,
                                    onVolumeChange = app.playbackController::setVolume,
                                    onToggleMute = app.playbackController::toggleMute,
                                    onTakeOverRemotePlayback = app.playbackController::takeOverRemotePlayback,
                                    hideTopQueueCapsule = showingModalQueueSheet,
                                    queueOpenFractionProvider = { queueOpenFractionState.floatValue },
                                    isMenuFlipping = activeMenuTrack != null && activeMenuFromDisc,
                                    menuFlipProgressProvider = {
                                        if (activeMenuFromDisc) discMenuFlipProgressState.floatValue else 0f
                                    },
                                    onQueueCapsuleBoundsChanged = { rect ->
                                        if (!pagerState.isScrollInProgress &&
                                            pagerState.currentPage == 0 &&
                                            kotlin.math.abs(pagerState.currentPageOffsetFraction) < 0.001f &&
                                            !showingModalQueueSheet
                                        ) {
                                            queueCapsuleBoundsRef.value = rect
                                        }
                                    },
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
                                statsTracksById = statsTracksById,
                                personalTopTrackIds = personalTopTrackIds,
                                playStatsPeriod = playStatsPeriod,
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
                                onPlayTrack = { tr, list -> playStatsTrackList(tr, list, strings.topTracksTitle) },
                                onOpenAlbumById = ::openAlbumById,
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
                                hideWaveCapsule = showWaveTuner,
                                waveOpenFractionProvider = { waveOpenFractionState.floatValue },
                                onWaveCapsuleBoundsChanged = { rect ->
                                    if (!pagerState.isScrollInProgress &&
                                        pagerState.currentPage == PlatterTab.COLLECTION.ordinal &&
                                        kotlin.math.abs(pagerState.currentPageOffsetFraction) < 0.001f &&
                                        !showWaveTuner
                                    ) {
                                        waveCapsuleBoundsRef.value = rect
                                    }
                                },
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
                                accountUid = settings.accountInfo?.uid,
                                friendsState = friendsState,
                                onOpenFriendsHub = {
                                    socialHubInitialTab = 0
                                    socialInitialRoute = SocialDrawerRoute.Home
                                    socialRouteEpoch++
                                    showListeningRoom = true
                                },
                                onOpenFriendProfile = { fr ->
                                    socialHubInitialTab = 0
                                    socialInitialRoute = SocialDrawerRoute.FriendProfile(fr.uid, fr.displayName, fr.handle)
                                    socialRouteEpoch++
                                    showListeningRoom = true
                                },
                                isRefreshing = isSyncing,
                                onRefresh = {
                                    if (!isSyncing) {
                                        scope.launch {
                                            isSyncing = true
                                            runUiCatching { app.repository.syncLibrary() }
                                                .onFailure { err ->
                                                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.syncFailedMsg)
                                                }
                                            isSyncing = false
                                        }
                                    }
                                },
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
                    val pullDensity = LocalDensity.current
                    val friendsPullThresholdPx = remember(pullDensity) { with(pullDensity) { 56.dp.toPx() } }
                    val friendsPullMaxPx = remember(pullDensity) { with(pullDensity) { 104.dp.toPx() } }
                    val friendsPullMinFlingPx = remember(pullDensity) { with(pullDensity) { 18.dp.toPx() } }
                    var friendsPullPx by remember { mutableFloatStateOf(0f) }
                    var friendsPullTriggeredHaptic by remember { mutableStateOf(false) }
                    val friendsPullAnimPx by animateFloatAsState(
                        targetValue = friendsPullPx,
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                        label = "friendsPullOffset",
                    )
                    val pullEnabled = pagerState.currentPage == PlatterTab.PLAYER.ordinal &&
                        !showSearch &&
                        !showSettings &&
                        !showRecap &&
                        !showQueueSheet &&
                        !showListeningRoom &&
                        openedCrate == null &&
                        openedArtistId == null &&
                        activeMenuTrack == null &&
                        !showLyrics &&
                        !showWaveTuner
                    LaunchedEffect(pullEnabled) {
                        if (!pullEnabled) {
                            friendsPullPx = 0f
                            friendsPullTriggeredHaptic = false
                        }
                    }
                    val latestPullEnabled by rememberUpdatedState(pullEnabled)
                    val latestUiActions by rememberUpdatedState(uiActions)
                    val friendsPullConnection = remember {
                        object : NestedScrollConnection {
                            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                if (friendsPullPx > 0f && available.x < 0f && source == NestedScrollSource.UserInput) {
                                    val next = (friendsPullPx + available.x).coerceAtLeast(0f)
                                    val consumedX = next - friendsPullPx
                                    friendsPullPx = next
                                    if (friendsPullPx < friendsPullThresholdPx * 0.85f) {
                                        friendsPullTriggeredHaptic = false
                                    }
                                    return Offset(consumedX, 0f)
                                }
                                return Offset.Zero
                            }

                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: NestedScrollSource,
                            ): Offset {
                                if (!latestPullEnabled || source != NestedScrollSource.UserInput) {
                                    return Offset.Zero
                                }
                                if (available.x > 0f) {
                                    friendsPullPx = (friendsPullPx + available.x * 0.55f).coerceAtMost(friendsPullMaxPx)
                                    if (!friendsPullTriggeredHaptic && friendsPullPx >= friendsPullThresholdPx) {
                                        friendsPullTriggeredHaptic = true
                                        latestUiActions.triggerHaptic(PlatterHaptic.TICK)
                                    }
                                    return Offset(available.x, 0f)
                                }
                                return Offset.Zero
                            }

                            override suspend fun onPreFling(available: Velocity): Velocity {
                                if (friendsPullPx > 0f) {
                                    val shouldOpen = latestPullEnabled && (
                                        friendsPullPx >= friendsPullThresholdPx ||
                                            (friendsPullPx > friendsPullMinFlingPx && available.x > 650f)
                                        )
                                    friendsPullPx = 0f
                                    friendsPullTriggeredHaptic = false
                                    if (shouldOpen) {
                                        latestUiActions.triggerHaptic(PlatterHaptic.MEDIUM_CLICK)
                                        socialHubInitialTab = 0
                                        socialInitialRoute = SocialDrawerRoute.Home
                                        showListeningRoom = true
                                        return available
                                    }
                                }
                                return Velocity.Zero
                            }

                            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                                friendsPullPx = 0f
                                friendsPullTriggeredHaptic = false
                                return super.onPostFling(consumed, available)
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(friendsPullConnection),
                    ) {
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            userScrollEnabled = !showSearch,
                            modifier = Modifier.fillMaxSize(),
                            pageContent = pagerContent,
                        )
                        if (friendsPullAnimPx > 4f) {
                            val pullProgress = (friendsPullAnimPx / friendsPullThresholdPx).coerceIn(0f, 1f)
                            val activeColor = if (pullProgress >= 1f) colorScheme.primary else colorScheme.onSurface
                            val pullShape = remember { RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp) }
                            Surface(
                                shape = pullShape,
                                color = Color.Transparent,
                                shadowElevation = 0.dp,
                                border = BorderStroke(
                                    1.dp,
                                    if (pullProgress >= 1f) {
                                        colorScheme.primary.copy(alpha = 0.65f)
                                    } else {
                                        Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.56f)
                                    },
                                ),
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .graphicsLayer {
                                        alpha = pullProgress.coerceIn(0.15f, 1f)
                                        translationX = (friendsPullAnimPx - friendsPullThresholdPx).coerceAtMost(12f)
                                    }
                                    .liquidGlass(
                                        cornerRadius = 24.dp,
                                        isDark = deckColors.isDark,
                                        tint = if (pullProgress >= 1f) colorScheme.primary else navGlassTint,
                                        strong = true,
                                        useContentBackdrop = false,
                                        refractionThickness = 14.dp,
                                        dispersion = 4.2f,
                                        shapeOverride = pullShape,
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ChatBubbleOutline,
                                        contentDescription = null,
                                        tint = activeColor,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = strings.friendsDrawerSwipeHint,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = activeColor,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdropSource(contentBackdrop, enabled = needsContentBackdrop),
        ) {
            val mainAreaOccluded = showSearch || openedArtistId != null || showSettings || showRecap || activeRztTrack != null
            val visibleAmbientUrls = remember(curAmbientUrl, prevAmbientUrl, nextAmbientUrl) {
                listOfNotNull(curAmbientUrl, prevAmbientUrl, nextAmbientUrl).distinct()
            }
            val ambientCoverImages = remember { mutableStateMapOf<String, coil3.Image?>() }
            LaunchedEffect(visibleAmbientUrls) {
                ambientCoverImages.keys.retainAll(visibleAmbientUrls.toSet())
            }
            var bgBackdropSize by remember { mutableStateOf(IntSize.Zero) }
            val latestHasTrackBackdrop by rememberUpdatedState(hasTrackBackdrop)
            val latestBaseIsDark by rememberUpdatedState(baseDeckColors.isDark)
            val latestCurAmbientUrl by rememberUpdatedState(curAmbientUrl)
            val latestPrevAmbientUrl by rememberUpdatedState(prevAmbientUrl)
            val latestNextAmbientUrl by rememberUpdatedState(nextAmbientUrl)
            val latestNextPrimaryArgb by rememberUpdatedState(playerState.nextCoverPrimaryArgb)
            val latestPrevPrimaryArgb by rememberUpdatedState(playerState.prevCoverPrimaryArgb)
            val latestNextSecondaryArgb by rememberUpdatedState(playerState.nextCoverSecondaryArgb)
            val latestPrevSecondaryArgb by rememberUpdatedState(playerState.prevCoverSecondaryArgb)
            val latestCoverAccentEnabled by rememberUpdatedState(settings.coverAccentEnabled)
            LaunchedEffect(bgBackdrop, bgBackdropSize) {
                if (bgBackdropSize.width <= 1 || bgBackdropSize.height <= 1) return@LaunchedEffect
                var first = true
                snapshotFlow {
                    val live = latestLiveAccentEvaluator()
                    val intensity = bgIntensityState.value
                    val rawFrac = discSwipeFractionState.floatValue
                    val accentFrac = if (latestCoverAccentEnabled) rawFrac else 0f
                    val curUrl = latestCurAmbientUrl
                    val prevUrl = latestPrevAmbientUrl
                    val nextUrl = latestNextAmbientUrl
                    val baseAlpha = 0.30f + (0.44f - 0.30f) * live.darkMix
                    val alphas = resolveAmbientSwipeCrossfadeAlphas(
                        swipeFraction = rawFrac,
                        hasPrevCover = prevUrl != null,
                        hasNextCover = nextUrl != null,
                        baseAlpha = baseAlpha,
                    )
                    val curImg = curUrl?.let { ambientCoverImages[it] }
                    val prevImg = prevUrl?.let { ambientCoverImages[it] }
                    val nextImg = nextUrl?.let { ambientCoverImages[it] }
                    val overlayImg: coil3.Image?
                    val overlayAlpha: Float
                    val primaryAlpha: Float
                    when {
                        rawFrac < -0.001f && nextImg != null && nextUrl != curUrl -> {
                            primaryAlpha = alphas.first
                            overlayImg = nextImg
                            overlayAlpha = alphas.third
                        }
                        rawFrac > 0.001f && prevImg != null && prevUrl != curUrl -> {
                            primaryAlpha = alphas.first
                            overlayImg = prevImg
                            overlayAlpha = alphas.second
                        }
                        else -> {
                            primaryAlpha = if ((rawFrac < -0.001f && nextUrl == curUrl) || (rawFrac > 0.001f && prevUrl == curUrl)) {
                                baseAlpha
                            } else {
                                alphas.first
                            }
                            overlayImg = null
                            overlayAlpha = 0f
                        }
                    }
                    StaticBackdropState(
                        topColor = lerpSwipeBgColor(bgTopColorAnim.value, accentFrac, latestNextPrimaryArgb, latestPrevPrimaryArgb),
                        midColor = lerpSwipeBgColor(bgMidColorAnim.value, accentFrac, latestNextSecondaryArgb, latestPrevSecondaryArgb),
                        intensity = intensity,
                        backgroundColor = live.background,
                        darkMix = live.darkMix,
                        isDark = live.darkMix >= 0.5f,
                        baseIsDark = latestBaseIsDark,
                        coverImage = curImg,
                        coverAlpha = primaryAlpha,
                        overlayCoverImage = overlayImg,
                        overlayCoverAlpha = overlayAlpha,
                        topGradAlpha = 0.46f + (0.66f - 0.46f) * live.darkMix,
                        midGradAlpha = 0.28f + (0.42f - 0.28f) * live.darkMix,
                        lowGradAlpha = 0.10f + (0.16f - 0.10f) * live.darkMix,
                        hasTrackBackdrop = latestHasTrackBackdrop,
                    )
                }
                    .distinctUntilChanged()
                    .conflate()
                    .collect { snap ->
                        if (!first) {
                            delay(44L)
                        }
                        first = false
                        updatePlatformStaticAmbientBackdrop(
                            backdrop = bgBackdrop,
                            sourceWidthPx = bgBackdropSize.width.toFloat(),
                            sourceHeightPx = bgBackdropSize.height.toFloat(),
                            backgroundColor = snap.backgroundColor,
                            topColor = snap.topColor,
                            midColor = snap.midColor,
                            intensity = snap.intensity,
                            isDark = snap.isDark,
                            baseIsDark = snap.baseIsDark,
                            coverImage = snap.coverImage,
                            hasTrackBackdrop = snap.hasTrackBackdrop,
                            coverAlpha = snap.coverAlpha,
                            overlayCoverImage = snap.overlayCoverImage,
                            overlayCoverAlpha = snap.overlayCoverAlpha,
                            topGradAlpha = snap.topGradAlpha,
                            midGradAlpha = snap.midGradAlpha,
                            lowGradAlpha = snap.lowGradAlpha,
                        )
                    }
            }
            // Live full-bleed ambient artwork & cover palette gradient recorded into bgBackdrop
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { bgBackdropSize = it }
                    .graphicsLayer {}
                    .liquidGlassBackdropSource(bgBackdrop, enabled = !showRecap && activeRztTrack == null)
                    .drawBehind {
                        drawRect(stableLiveAccentProvider().background)
                    },
            ) {
                if (hasTrackBackdrop && visibleAmbientUrls.isNotEmpty()) {
                    if (supportsAmbientImageBlur()) {
                        val coverModifier = if (usesLiveAmbientCoverBlur()) {
                            Modifier.fillMaxSize().platformAmbientBlur(34.dp)
                        } else {
                            Modifier.fillMaxSize()
                        }
                        Box(modifier = coverModifier) {
                            visibleAmbientUrls.forEach { url ->
                                key(url) {
                                    val req = rememberAmbientCoverRequest(url, platformContext)
                                    AsyncImage(
                                        model = req,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        onSuccess = { ambientCoverImages[url] = it.result.image },
                                        onError = { ambientCoverImages.remove(url) },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                scaleX = 1.18f
                                                scaleY = 1.18f
                                                val darkMix = stableLiveAccentProvider().darkMix
                                                val base = (0.30f + (0.44f - 0.30f) * darkMix) * bgIntensityState.value
                                                val rawFrac = discSwipeFractionState.floatValue
                                                val alphas = resolveAmbientSwipeCrossfadeAlphas(
                                                    swipeFraction = rawFrac,
                                                    hasPrevCover = prevAmbientUrl != null,
                                                    hasNextCover = nextAmbientUrl != null,
                                                    baseAlpha = base,
                                                )
                                                alpha = when {
                                                    url == curAmbientUrl && ((rawFrac < -0.001f && url == nextAmbientUrl) || (rawFrac > 0.001f && url == prevAmbientUrl)) -> base
                                                    else -> (
                                                        (if (url == curAmbientUrl) alphas.first else 0f) +
                                                            (if (url == prevAmbientUrl) alphas.second else 0f) +
                                                            (if (url == nextAmbientUrl) alphas.third else 0f)
                                                        ).coerceIn(0f, 1f)
                                                }
                                            },
                                    )
                                }
                            }
                        }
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
                                        val live = stableLiveAccentProvider()
                                        val frac = if (settings.coverAccentEnabled) discSwipeFractionState.floatValue else 0f
                                        val currentTop = lerpSwipeBgColor(bgTopColorAnim.value, frac, playerState.nextCoverPrimaryArgb, playerState.prevCoverPrimaryArgb)
                                        val currentMid = lerpSwipeBgColor(bgMidColorAnim.value, frac, playerState.nextCoverSecondaryArgb, playerState.prevCoverSecondaryArgb)
                                        val intensity = bgIntensityState.value
                                        val topA = (0.30f + (0.45f - 0.30f) * live.darkMix) * intensity
                                        val midA = (0.26f + (0.38f - 0.26f) * live.darkMix) * intensity
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    currentTop.copy(alpha = topA),
                                                    Color.Transparent,
                                                ),
                                                center = c1,
                                                radius = r1,
                                            ),
                                        )
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    currentMid.copy(alpha = midA),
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
                        .drawBehind {
                            val live = stableLiveAccentProvider()
                            val frac = if (settings.coverAccentEnabled) discSwipeFractionState.floatValue else 0f
                            val currentTop = lerpSwipeBgColor(bgTopColorAnim.value, frac, playerState.nextCoverPrimaryArgb, playerState.prevCoverPrimaryArgb)
                            val currentMid = lerpSwipeBgColor(bgMidColorAnim.value, frac, playerState.nextCoverSecondaryArgb, playerState.prevCoverSecondaryArgb)
                            val intensity = bgIntensityState.value
                            val topA = (0.46f + (0.66f - 0.46f) * live.darkMix) * intensity
                            val midA = (0.28f + (0.42f - 0.28f) * live.darkMix) * intensity
                            val lowA = (0.10f + (0.16f - 0.10f) * live.darkMix) * intensity
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.00f to currentTop.copy(alpha = topA),
                                    0.38f to currentMid.copy(alpha = midA),
                                    0.76f to currentMid.copy(alpha = lowA),
                                    1.00f to live.background.copy(alpha = 0.82f),
                                ),
                            )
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
            val isPlayerVisibleInPager by remember(pagerState) {
                derivedStateOf {
                    pagerState.currentPage == PlatterTab.PLAYER.ordinal ||
                        kotlin.math.abs(pagerState.currentPageOffsetFraction) > 0.005f
                }
            }
            val discLyricsOccluded = showLyrics && !uiActions.isDesktop
            val needsDiscBackdrop by remember(
                settings.moderateGlassEnabled,
                mainAreaOccluded,
                openedCrate,
                isPlayerVisibleInPager,
                discLyricsOccluded,
            ) {
                derivedStateOf {
                    !settings.moderateGlassEnabled &&
                        !mainAreaOccluded &&
                        openedCrate == null &&
                        isPlayerVisibleInPager &&
                        !discLyricsOccluded
                }
            }
            val needsFullRhythm = isPlayerVisibleInPager &&
                !mainAreaOccluded &&
                openedCrate == null &&
                !discLyricsOccluded &&
                !showRecap &&
                activeRztTrack == null
            LaunchedEffect(needsFullRhythm) {
                app.scrubAudioBuffer.fullRhythmEnabled = needsFullRhythm
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(discBackdrop, enabled = needsDiscBackdrop)
                    .drawBehind {
                        @Suppress("UNUSED_VARIABLE")
                        val effectTick = discEffectFrameTick
                        if (needsDiscBackdrop && bgBackdrop.isReady) {
                            drawLayer(bgBackdrop.layer)
                        }
                    },
            ) {
                FireworkBurstOverlay(
                    burstEpoch = fireworkBurstEpoch,
                    burstColor = if (fireworkBurstIsLike) LikedPink else Color(0xFFFF5252),
                    originPxProvider = discOriginPxProvider,
                    onFrameTick = { discEffectFrameTick++ },
                    modifier = Modifier.fillMaxSize(),
                )
                IncomingReactionBackgroundOverlay(
                    state = incomingReactionState,
                    modifier = Modifier.fillMaxSize(),
                )
                if (hasTrackBackdrop && !mainAreaOccluded && openedCrate == null && !showRecap && activeRztTrack == null && isPlayerVisibleInPager) {
                    val auroraFallbackPrimary = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary
                    val auroraFallbackSecondary = playerState.coverSecondaryArgb?.let(::Color) ?: colorScheme.secondary
                    LivingLightAuroraBackground(
                        isPlaying = playerState.isPlaying,
                        rhythmProvider = rhythmProvider,
                        originPxProvider = discOriginPxProvider,
                        primaryColor = auroraFallbackPrimary,
                        secondaryColor = auroraFallbackSecondary,
                        primaryColorProvider = {
                            val frac = if (settings.coverAccentEnabled) discSwipeFractionState.floatValue else 0f
                            lerpSwipeBgColor(bgTopColorAnim.value, frac, playerState.nextCoverPrimaryArgb, playerState.prevCoverPrimaryArgb)
                        },
                        secondaryColorProvider = {
                            val frac = if (settings.coverAccentEnabled) discSwipeFractionState.floatValue else 0f
                            lerpSwipeBgColor(bgMidColorAnim.value, frac, playerState.nextCoverSecondaryArgb, playerState.prevCoverSecondaryArgb)
                        },
                        isDark = deckColors.isDark,
                        coverWhiteness = playerState.coverWhiteness,
                        intensityMultiplier = if (discLyricsOccluded) 0.45f else 1f,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Box(
                modifier = if (mainAreaOccluded) {
                    Modifier
                        .fillMaxSize()
                        .drawWithContent {}
                        .clearAndSetSemantics { invisibleToUser() }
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
                PlatterSettingsOverlay(
                    app = app,
                    uiActions = uiActions,
                    settings = settings,
                    offlineBytes = offlineBytes,
                    isCheckingUpdate = isCheckingUpdate,
                    onCheckingUpdateChanged = { isCheckingUpdate = it },
                    onAvailableUpdateFound = { availableUpdate = it },
                    fckCensorStatus = fckCensorStatus,
                    friendsPrivacy = friendsState.me?.privacy ?: FriendPrivacySettings(),
                    userCrates = crates,
                    bgBackdrop = bgBackdrop,
                    snackbarHostState = snackbarHostState,
                    statusTop = statusTop,
                    navBottom = navBottom,
                    onDismiss = { showSettings = false },
                    onOpenRecap = {
                        showSettings = false
                        openRecap()
                    },
                    onLoggedOut = {
                        dismissAllOverlays()
                        authError = null
                        isAuthenticated = false
                    },
                )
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
                        errorMessage = artistErrorMessage,
                        onRetry = { openArtist(activeArtistId, openedArtistName, pushToStack = false) },
                        isLoadingMore = isArtistLoadingMore,
                        hasMoreTracks = artistHasMore,
                        activeTrackId = playerState.currentTrack?.id,
                        likedTrackIds = likedTrackIds,
                        likedAlbumIds = likedAlbumIds,
                        offlineTrackIds = offlineIds,
                        isArtistLiked = openedArtistId?.let { likedArtistIds.contains(it) } ?: false,
                        personalTopTrackIds = personalTopTrackIds,
                        playStatsPeriod = playStatsPeriod,
                        listeningStats = listeningStats,
                        hapticsEnabled = settings.hapticsEnabled,
                        audioEnergyProvider = energyProvider,
                        beatPulseProvider = beatProvider,
                        onCyclePlayStatsPeriod = cycleStatsPeriod,
                        onOpenTrackStats = { statsTrack = it },
                        onBack = ::popArtist,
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
                            artistStack = emptyList()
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
                        onOpenAlbum = { album -> openCrate(album) },
                        onOpenArtist = { aid, name -> openArtist(aid, name, pushToStack = true) },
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
            val recapToShow = currentRecap ?: ListeningRecapCalculator.compute(
                period = recapPeriod,
                snapshot = ListeningStatsSnapshot.EMPTY,
                tracksById = emptyMap(),
                playEvents = emptyList(),
            )
            ListeningRecapOverlay(
                selectedPeriod = recapPeriod,
                recap = recapToShow,
                isLoading = isRecapLoading,
                errorMessage = recapErrorMessage,
                onRetry = { recapReloadTick++ },
                personalTopTrackIds = personalTopTrackIds,
                audioEnergyProvider = energyProvider,
                onSelectPeriod = { recapPeriod = it },
                onPlayTrack = { track, all ->
                    playStatsTrackList(track, all, "${strings.recapTitle} · ${strings.statsPeriodFull(recapPeriod)}")
                },
                onOpenArtist = { aid, name -> openArtist(aid, name, pushToStack = true) },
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
                onOpenAlbum = ::openAlbumById,
                onDismiss = { showRecap = false },
                modifier = Modifier.zIndex(35f),
            )
        }

        if (showingModalQueueSheet && playerState.activeCrate != null) {
            val queueCrate = playerState.activeCrate!!
            PlayerQueueIslandOverlay(
                crate = queueCrate,
                tracks = playerState.queue,
                currentIndex = playerState.currentIndex,
                personalTopTrackIds = personalTopTrackIds,
                playStatsPeriod = playStatsPeriod,
                listeningStats = listeningStats,
                hapticsEnabled = settings.hapticsEnabled,
                queueEditLocked = editQueueLocked,
                isShuffleEnabled = playerState.isShuffleEnabled,
                isReverseOrderEnabled = playerState.isReverseOrderEnabled,
                audioEnergyProvider = energyProvider,
                coverTint = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary,
                anchorCapsuleBounds = queueCapsuleBoundsRef.value,
                onSelectQueueIndex = { index -> app.playbackController.selectQueueIndex(index) },
                onMoveQueueTrack = { from, to -> app.playbackController.moveQueueTrack(from, to) },
                onRemoveQueueIndex = { index -> app.playbackController.removeQueueIndex(index) },
                onOpenTrackMenu = { index, track ->
                    activeMenuFromDisc = false
                    discMenuFlipProgressState.floatValue = 0f
                    activeMenuRemoveAction = strings.removeFromQueueAction to {
                        app.playbackController.removeQueueIndex(index)
                    }
                    activeMenuTrack = track
                },
                onShuffleQueue = { app.playbackController.shuffleQueue() },
                onReverseQueue = { app.playbackController.reverseQueue() },
                onOpenProgressChanged = { frac -> queueOpenFractionState.floatValue = frac },
                onDismiss = {
                    queueOpenFractionState.floatValue = 0f
                    showQueueSheet = false
                },
            )
        } else if (openedCrate != null) {
            val sheetCrate = openedCrate!!
            val isOwnPlaylist = sheetCrate.ownerUid == null ||
                settings.accountInfo?.uid == null ||
                sheetCrate.ownerUid == settings.accountInfo?.uid
            key(sheetCrate.id) {
                RecordCrateSheet(
                crate = sheetCrate,
                tracks = openedCrateTracks,
                isLoading = isCrateLoading,
                activeTrackId = playerState.currentTrack?.id,
                activeQueueIndex = null,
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
                fromTop = false,
                headerLabel = null,
                onCyclePlayStatsPeriod = cycleStatsPeriod,
                onOpenTrackStats = { statsTrack = it },
                onSelectTrack = { index, tracks ->
                    app.playbackController.playCrate(sheetCrate, tracks, index)
                },
                onDownloadCrate = { tracks ->
                    app.offlineManager.enqueueCrate(tracks)
                    scope.launch { snackbarHostState.showSnackbar(strings.downloadingNamedMsg(sheetCrate.title)) }
                },
                onToggleLikeTrack = { track -> app.playbackController.toggleLikeTrack(track) },
                onToggleLikeAlbum = ::toggleLikeAlbum,
                onEnqueueTracks = if (!editQueueLocked) {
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
                    activeMenuRemoveAction = when (sheetCrate.type) {
                        CrateType.HISTORY -> strings.removeFromHistoryAction to {
                            val updatedList = openedCrateTracks.filterNot { it.id == track.id }
                            openedCrateTracks = updatedList
                            openedCrate = openedCrate?.copy(trackCount = updatedList.size)
                            scope.launch { app.repository.removeFromHistory(track.id) }
                        }
                        CrateType.USER_PLAYLIST -> if (isOwnPlaylist) {
                            strings.removeFromPlaylistAction to {
                                val prevTracks = openedCrateTracks
                                val prevCrate = openedCrate
                                val nextTracks = prevTracks.toMutableList().also {
                                    if (index in it.indices) it.removeAt(index)
                                }
                                openedCrateTracks = nextTracks
                                openedCrate = prevCrate?.copy(trackCount = nextTracks.size)
                                scope.launch {
                                    runUiCatching { app.repository.removeTrackFromPlaylist(sheetCrate, index) }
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
                        } else {
                            null
                        }
                        else -> null
                    }
                    activeMenuFromDisc = false
                    discMenuFlipProgressState.floatValue = 0f
                    activeMenuTrack = track
                },
                onRemoveTrack = when (sheetCrate.type) {
                    CrateType.HISTORY -> { _, track ->
                        val updatedList = openedCrateTracks.filterNot { it.id == track.id }
                        openedCrateTracks = updatedList
                        openedCrate = openedCrate?.copy(trackCount = updatedList.size)
                        scope.launch { app.repository.removeFromHistory(track.id) }
                    }
                    CrateType.USER_PLAYLIST -> if (isOwnPlaylist) { index, _ ->
                        val prevTracks = openedCrateTracks
                        val prevCrate = openedCrate
                        val nextTracks = prevTracks.toMutableList().also {
                            if (index in it.indices) it.removeAt(index)
                        }
                        openedCrateTracks = nextTracks
                        openedCrate = prevCrate?.copy(trackCount = nextTracks.size)
                        scope.launch {
                            runUiCatching { app.repository.removeTrackFromPlaylist(sheetCrate, index) }
                                .onSuccess { updated ->
                                    openedCrate = updated
                                }
                                .onFailure { err ->
                                    openedCrateTracks = prevTracks
                                    openedCrate = prevCrate
                                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.removeTrackFailedMsg)
                                }
                        }
                    } else null
                    else -> null
                },
                onMoveTrack = when (sheetCrate.type) {
                    CrateType.USER_PLAYLIST -> if (isOwnPlaylist) { from, to ->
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
                                    app.repository.moveTrackInPlaylist(sheetCrate, movedTrack, from, to)
                                }.onSuccess { updated ->
                                    openedCrate = updated
                                }.onFailure { err ->
                                    openedCrateTracks = prevTracks
                                    openedCrate = prevCrate
                                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.moveTrackFailedMsg)
                                }
                            }
                        }
                    } else null
                    else -> null
                },
                onStartWaveFromCrate = { c ->
                    openedCrate = null
                    showQueueSheet = false
                    artistStack = emptyList()
                    startWaveFromCrate(c)
                },
                onShareCrateToChat = { c ->
                    c.toChatAttachment()?.let { shareChatAttachment = it }
                },
                onRenamePlaylist = if (sheetCrate.type == CrateType.USER_PLAYLIST && isOwnPlaylist) {
                    ::handleRenamePlaylist
                } else {
                    null
                },
                onChangePlaylistCover = if (sheetCrate.type == CrateType.USER_PLAYLIST && isOwnPlaylist) {
                    { target ->
                        launchCoverPicker(target)
                    }
                } else {
                    null
                },
                onDeletePlaylist = if (sheetCrate.type == CrateType.USER_PLAYLIST && isOwnPlaylist) {
                    ::handleDeletePlaylist
                } else {
                    null
                },
                playbackLocked = changeSourceLocked,
                queueEditLocked = false,
                isShuffleEnabled = playerState.isShuffleEnabled,
                onShuffleQueue = null,
                onDragTracksToQueueStart = if (!editQueueLocked) handleDragTracksToQueueStart else null,
                onDragTracksToQueueMove = if (!editQueueLocked) handleDragTracksToQueueMove else null,
                onDragTracksToQueueEnd = if (!editQueueLocked) handleDragTracksToQueueEnd else null,
                onDragTracksToQueueCancel = handleDragTracksToQueueCancel,
                onOpenProgressChanged = { _ -> },
                onDismiss = {
                    openedCrate = null
                },
            )
            }
        }

        // Floating Bottom Navigation Island (Portrait) remains visible when Queue opens
        if (bottomNavBaseEligible) {
            PortraitBottomNavIsland(
                pagerState = pagerState,
                showingQueueSheet = showingQueueSheet,
                useLiveContentBackdrop = navNeedsContentBackdrop,
                revealProvider = { 1f },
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
                onToggleLyrics = {
                    val next = !showLyrics
                    if (next) showQueueSheet = false
                    showLyrics = next
                },
                onSelectTab = { index ->
                    showSearch = false
                    if (index != PlatterTab.PLAYER.ordinal) {
                        showQueueSheet = false
                    }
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
                        artistStack = emptyList()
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
                .zIndex(42f),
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
                anchorCapsuleBounds = waveCapsuleBoundsRef.value,
                onOpenProgressChanged = { frac -> waveOpenFractionState.floatValue = frac },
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

        IncomingReactionToastOverlay(
            state = incomingReactionState,
            showFallbackParticles = settings.moderateGlassEnabled ||
                openedCrate != null ||
                showSettings ||
                showRecap ||
                activeRztTrack != null ||
                showingModalQueueSheet ||
                showListeningRoom ||
                pagerState.currentPage != PlatterTab.PLAYER.ordinal,
            modifier = Modifier.zIndex(22f),
        )

        if (showListeningRoom) {
            SocialHubSheet(
                initialTab = socialHubInitialTab,
                initialRoute = socialInitialRoute,
                routeEpoch = socialRouteEpoch,
                friendsState = friendsState,
                prefilledFriendCode = friendPrefillCode,
                roomState = roomState,
                prefilledRoomJoinCode = roomPrefillCode,
                currentTrack = playerState.currentTrack,
                queueTracks = playerState.queue,
                userCrates = crates,
                accountUid = settings.accountInfo?.uid,
                glassTint = navGlassTint,
                onRefreshFriends = { scope.launch { app.friendsController.refreshAll(silent = false) } },
                onSearchFriends = { q -> scope.launch { app.friendsController.searchUsers(q) } },
                onSendFriendRequest = { uid, q -> app.friendsController.sendRequest(uid, q) },
                onAcceptFriendRequest = { uid -> app.friendsController.acceptRequest(uid) },
                onDeclineFriendRequest = { uid -> app.friendsController.declineRequest(uid) },
                onRemoveFriend = { fUid -> app.friendsController.removeFriend(fUid) },
                onUpdateMyProfile = { name, handle -> app.friendsController.updateProfile(name, handle) },
                onUploadAvatar = { bytes -> app.friendsController.uploadMyAvatar(bytes) },
                onResetAvatar = { app.friendsController.resetMyAvatar(settings.accountInfo?.avatarUrl) },
                onUpdatePrivacy = { next -> app.friendsController.updatePrivacy(next) },
                onToggleHiddenPlaylist = { kind -> app.friendsController.toggleHiddenPlaylist(kind) },
                onLoadFriendProfile = { uid -> app.friendsController.loadFriendProfile(uid) },
                onOpenChat = { chatId -> scope.launch { app.friendsController.loadChat(chatId) } },
                onStartDmChat = { fUid -> app.friendsController.openDmChat(fUid) },
                onCreateGroupChat = { title, uids -> app.friendsController.createGroupChat(title, uids) },
                onUploadChatAvatar = { chatId, bytes -> app.friendsController.uploadChatAvatar(chatId, bytes) },
                onUploadChatImage = { chatId, bytes -> app.friendsController.uploadChatImage(chatId, bytes) },
                onUpdateGroupChat = { chatId, title -> app.friendsController.updateGroupChat(chatId, title) },
                onAddGroupMembers = { chatId, uids -> app.friendsController.addGroupMembers(chatId, uids) },
                onUpdateGroupMemberRole = { chatId, targetUid, role ->
                    app.friendsController.updateGroupMemberRole(chatId, targetUid, role)
                },
                onKickGroupMember = { chatId, targetUid -> app.friendsController.kickGroupMember(chatId, targetUid) },
                onBindGroupRoom = { chatId, roomCode -> app.friendsController.bindGroupRoom(chatId, roomCode) },
                onLeaveChat = { chatId -> app.friendsController.leaveChat(chatId) },
                onGetChatDraft = { chatId -> app.friendsController.getChatDraft(chatId) },
                onSaveChatDraft = { chatId, text -> app.friendsController.saveChatDraft(chatId, text) },
                onSendChatMessage = { chatId, text, att, replyId ->
                    app.friendsController.sendChatMessage(chatId, text, att, replyId)
                },
                onDeleteChatMessage = { chatId, msgId -> app.friendsController.deleteChatMessage(chatId, msgId) },
                onToggleChatReaction = { chatId, msgId, emoji ->
                    app.friendsController.toggleChatMessageReaction(chatId, msgId, emoji)
                },
                onPlayTrack = { track, list -> playFriendTracks(track, list, track.title) },
                onEnqueueTrack = { track ->
                    app.playbackController.addToQueue(track)
                    scope.launch { snackbarHostState.showSnackbar(strings.addedToQueueMsg) }
                },
                onPlayFriendWave = { seeds, title ->
                    showListeningRoom = false
                    app.playbackController.playWave(seeds, title)
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                },
                onOpenArtist = { aid, name ->
                    showListeningRoom = false
                    openArtist(aid, name)
                },
                onOpenCrate = { crate ->
                    showListeningRoom = false
                    openCrate(crate)
                },
                onOpenAlbum = { rawId ->
                    showListeningRoom = false
                    openAlbumById(rawId)
                },
                onLoadPublicProfile = { uid -> app.friendsController.loadUserPublicProfile(uid) },
                onSendFriendRequestToUid = { uid -> app.friendsController.sendFriendRequestToUid(uid) },
                onSendReaction = { fUid, emoji, trackId, trackTitle ->
                    app.friendsController.sendReaction(fUid, emoji, trackId, trackTitle)
                },
                onInviteFriendToRoom = { fUid, code -> app.friendsController.inviteToRoom(fUid, code) },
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
                    socialInitialRoute = SocialDrawerRoute.Home
                    app.friendsController.closeChat()
                    roomPrefillCode = null
                    friendPrefillCode = null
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
                modifier = Modifier.zIndex(40f),
            )
        }

        activeMenuTrack?.let { menuTrack ->
            val liveMenuTrack = remember(
                menuTrack,
                playerState.currentTrack,
                playerState.queue,
                openedCrateTracks,
                artistTracks,
                searchResults,
            ) {
                listOfNotNull(
                    playerState.currentTrack?.takeIf { it.id == menuTrack.id },
                    playerState.queue.firstOrNull { it.id == menuTrack.id },
                    openedCrateTracks.firstOrNull { it.id == menuTrack.id },
                    artistTracks.firstOrNull { it.id == menuTrack.id },
                    searchResults?.tracks?.firstOrNull { it.id == menuTrack.id },
                ).firstOrNull() ?: menuTrack
            }
            val artistAvatar by produceState<String?>(
                initialValue = null,
                key1 = liveMenuTrack.artistRefs.firstOrNull()?.id,
                key2 = listeningStats,
                key3 = crates,
            ) {
                val firstArtist = liveMenuTrack.artistRefs.firstOrNull()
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
                    if (activeMenuFromDisc) delay(360L)
                    val fetched = runCatching { app.repository.getArtistAvatar(firstArtist.id) }
                        .getOrNull()
                        ?.let { raw -> formatYandexCoverUrl(raw, 200) }
                    if (fetched != null) value = fetched
                }
            }
            val showModePills = playerState.currentTrack?.id == liveMenuTrack.id
            val menuTrackRztState by produceState<RztLookupState>(
                initialValue = app.rztClient.peekCached(liveMenuTrack) ?: RztLookupState.Loading,
                key1 = liveMenuTrack.id,
                key2 = rztRefreshEpoch,
            ) {
                val cached = app.rztClient.peekCached(liveMenuTrack)
                if (cached != null) {
                    value = cached
                } else {
                    value = RztLookupState.Loading
                    if (activeMenuFromDisc) delay(360L)
                    value = app.rztClient.lookupTrack(liveMenuTrack)
                }
            }
            TrackMenuSheet(
                track = liveMenuTrack,
                isLiked = likedTrackIds.contains(liveMenuTrack.id) || liveMenuTrack.isLiked,
                isDisliked = liveMenuTrack.isDisliked,
                isOffline = offlineIds.contains(liveMenuTrack.id),
                isCurrentTrack = playerState.currentTrack?.id == liveMenuTrack.id,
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
                    artistStack = emptyList()
                    showSearch = false
                    if (!changeSourceLocked && playerState.currentTrack?.id != liveMenuTrack.id) {
                        app.playbackController.playSingleTrack(liveMenuTrack)
                    }
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                },
                onOpenAlbum = {
                    showQueueSheet = false
                    artistStack = emptyList()
                    showSearch = false
                    openAlbumForTrack(liveMenuTrack)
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
                    artistStack = emptyList()
                    showSearch = false
                    app.playbackController.playWave(
                        seeds = listOf("track:${liveMenuTrack.id}"),
                        title = "${strings.vibeWavePrefix}${liveMenuTrack.title}",
                    )
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal) }
                },
                onToggleLike = { app.playbackController.toggleLikeTrack(liveMenuTrack) },
                onDownload = {
                    app.offlineManager.enqueueTrack(liveMenuTrack)
                    scope.launch { snackbarHostState.showSnackbar(strings.downloadingNamedMsg(liveMenuTrack.title)) }
                },
                onAddToPlaylist = { addToPlaylistTrack = liveMenuTrack },
                onPlayNext = {
                    app.playbackController.playNext(liveMenuTrack)
                    if (!roomState.isActive || roomState.isHost) {
                        scope.launch { snackbarHostState.showSnackbar(strings.playingNextMsg) }
                    }
                },
                onAddToQueue = {
                    app.playbackController.addToQueue(liveMenuTrack)
                    if (!roomState.isActive || roomState.isHost) {
                        scope.launch { snackbarHostState.showSnackbar(strings.addedToQueueMsg) }
                    }
                },
                canEnqueueInRoom = !roomState.isActive || (
                    roomState.canEnqueueTracks && RoomSyncRules.isSupportedTrack(liveMenuTrack)
                ),
                playbackLocked = changeSourceLocked,
                onOpenDetails = { statsTrack = liveMenuTrack },
                rztState = menuTrackRztState,
                onOpenRzt = { activeRztTrack = liveMenuTrack },
                onToggleDislike = {
                    if (playerState.currentTrack?.id == liveMenuTrack.id) {
                        app.playbackController.toggleDislikeCurrent()
                    } else {
                        scope.launch {
                            runUiCatching { app.repository.toggleDislike(liveMenuTrack) }
                                .onSuccess { updated ->
                                    if (activeMenuTrack?.id == updated.id) activeMenuTrack = updated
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
                flipFromDisc = activeMenuFromDisc,
                onFlipProgressChanged = { p -> discMenuFlipProgressState.floatValue = p },
                sleepTimerState = sleepTimerState,
                onSetSleepTimerMinutes = { minutes ->
                    app.playbackController.setSleepTimerMinutes(minutes)
                    scope.launch { snackbarHostState.showSnackbar(strings.sleepTimerArmedMinutesMsg(minutes)) }
                },
                onSetSleepTimerEndOfTrack = {
                    app.playbackController.setSleepTimerEndOfTrack()
                    scope.launch { snackbarHostState.showSnackbar(strings.sleepTimerArmedTrackEndMsg) }
                },
                onCancelSleepTimer = {
                    app.playbackController.cancelSleepTimer()
                    scope.launch { snackbarHostState.showSnackbar(strings.sleepTimerCancelledMsg) }
                },
                onShareTrackToFriend = { target -> shareChatAttachment = target.toChatAttachment() },
                onOpenShareSheet = if (!liveMenuTrack.id.startsWith("local_")) {
                    {
                        activeMenuTrack = null
                        activeMenuFromDisc = false
                        discMenuFlipProgressState.floatValue = 0f
                        activeMenuRemoveAction = null
                        shareChatAttachment = liveMenuTrack.toChatAttachment()
                    }
                } else {
                    null
                },
                onDismiss = {
                    activeMenuTrack = null
                    activeMenuFromDisc = false
                    discMenuFlipProgressState.floatValue = 0f
                    activeMenuRemoveAction = null
                },
                modifier = Modifier.zIndex(38f),
            )
        }

        activeRztTrack?.let { rztTarget ->
            var rztOverlayState by remember(rztTarget.id) {
                mutableStateOf(app.rztClient.peekCached(rztTarget) ?: RztLookupState.Loading)
            }
            LaunchedEffect(rztTarget.id, rztRefreshEpoch) {
                rztOverlayState = app.rztClient.lookupTrack(rztTarget)
            }
            RztReleaseScreen(
                track = rztTarget,
                lookupState = rztOverlayState,
                onRetryLookup = {
                    app.rztClient.clearCache()
                    rztRefreshEpoch++
                },
                onDismiss = { activeRztTrack = null },
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(45f),
            )
        }
            }

    fun commitPlaylistAdd(playlist: Crate, targetTrack: Track) {
        scope.launch {
            runUiCatching { app.repository.addTrackToPlaylist(playlist, targetTrack) }
                .onSuccess { updatedCrate ->
                    if (openedCrate?.id == updatedCrate.id) {
                        openedCrate = updatedCrate
                        if (openedCrateTracks.firstOrNull()?.id != targetTrack.id) {
                            openedCrateTracks = listOf(targetTrack) + openedCrateTracks
                        }
                    }
                    snackbarHostState.showSnackbar(strings.addedToPlaylistMsg(playlist.title))
                }
                .onFailure { err ->
                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.addTrackFailedMsg)
                }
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
                    val alreadyExists = runCatching {
                        app.repository.isTrackInPlaylist(playlist, targetTrack.id)
                    }.getOrDefault(false)
                    if (alreadyExists) {
                        pendingDuplicatePlaylistAdd = playlist to targetTrack
                    } else {
                        commitPlaylistAdd(playlist, targetTrack)
                    }
                }
            },
            onDismiss = { addToPlaylistTrack = null },
        )
    }

    pendingDuplicatePlaylistAdd?.let { (playlist, targetTrack) ->
        AlertDialog(
            onDismissRequest = { pendingDuplicatePlaylistAdd = null },
            title = { Text(strings.duplicateTrackInPlaylistTitle) },
            text = { Text(strings.duplicateTrackInPlaylistBody(targetTrack.title, playlist.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDuplicatePlaylistAdd = null
                        commitPlaylistAdd(playlist, targetTrack)
                    },
                ) {
                    Text(strings.addAgainAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDuplicatePlaylistAdd = null }) {
                    Text(strings.cancel)
                }
            },
        )
    }

    shareChatAttachment?.let { att ->
        val shareText = when (att.type) {
            "track" -> {
                val base = if (att.subtitle.isNotBlank()) "${att.subtitle} — ${att.title}" else att.title
                val url = if (!att.albumId.isNullOrBlank()) {
                    "https://music.yandex.ru/album/${att.albumId}/track/${att.id}"
                } else {
                    "https://music.yandex.ru/track/${att.id}"
                }
                "$base\n$url"
            }
            "album" -> if (!att.id.isBlank()) "${att.title}\nhttps://music.yandex.ru/album/${att.id}" else att.title
            "playlist" -> if (att.ownerUid != null && att.kind != null) {
                "${att.title}\nhttps://music.yandex.ru/users/${att.ownerUid}/playlists/${att.kind}"
            } else {
                att.title
            }
            else -> att.title
        }
        ShareToChatDialog(
            attachment = att,
            chats = friendsState.chats,
            friends = friendsState.friends,
            onSend = { chatId, friendUid, note, targetName ->
                shareChatAttachment = null
                scope.launch {
                    app.friendsController.shareAttachmentToTarget(chatId, friendUid, note, att)
                        .onSuccess { snackbarHostState.showSnackbar(strings.sentToChatMsg(targetName)) }
                        .onFailure { err -> snackbarHostState.showSnackbar(err.localizedMessage ?: strings.syncFailedMsg) }
                }
            },
            onSystemShare = {
                uiActions.shareText(strings.shareTrackChooserTitle, shareText)
            },
            onOpenFriendsHub = {
                shareChatAttachment = null
                socialHubInitialTab = 0
                socialInitialRoute = SocialDrawerRoute.AddFriend
                showListeningRoom = true
            },
            onDismiss = { shareChatAttachment = null },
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
        val detailedAnalytics by produceState<TrackDetailedAnalytics?>(
            initialValue = ListeningRecapCalculator.computeTrackDetails(t, listeningStats, emptyList()),
            key1 = t.id,
            key2 = listeningStats,
        ) {
            val evs = app.repository.loadPlayEventsForTrack(t.id)
            value = ListeningRecapCalculator.computeTrackDetails(t, listeningStats, evs)
        }
        TrackStatsSheet(
            track = t,
            stats = listeningStats.trackStats[t.id],
            fallbackAllTimeCount = 0,
            detailed = detailedAnalytics,
            audioStreamBadge = if (t.id == playerState.currentTrack?.id) playerState.streamBadge else null,
            onOpenRecap = { openRecap() },
            onDismiss = { statsTrack = null },
        )
    }
        }
    }
}

private data class StaticBackdropState(
    val topColor: Color,
    val midColor: Color,
    val intensity: Float,
    val backgroundColor: Color,
    val darkMix: Float,
    val isDark: Boolean,
    val baseIsDark: Boolean,
    val coverImage: coil3.Image?,
    val coverAlpha: Float,
    val overlayCoverImage: coil3.Image?,
    val overlayCoverAlpha: Float,
    val topGradAlpha: Float,
    val midGradAlpha: Float,
    val lowGradAlpha: Float,
    val hasTrackBackdrop: Boolean,
)

@Composable
private fun rememberAmbientCoverRequest(
    url: String?,
    platformContext: coil3.PlatformContext,
): ImageRequest? = remember(url, platformContext) {
    url?.let { buildAmbientCoverImageRequest(platformContext, it) }
}

/**
 * Closed-form linear crossfade alphas `(current, prev, next)` for leaf ambient cover layers so
 * `prev`/`next` blend linearly over `current` against the backdrop with no container offscreen saveLayer.
 */
internal fun resolveAmbientSwipeCrossfadeAlphas(
    swipeFraction: Float,
    hasPrevCover: Boolean,
    hasNextCover: Boolean,
    baseAlpha: Float,
): Triple<Float, Float, Float> {
    val clampedBase = baseAlpha.coerceIn(0f, 0.99f)
    val prevWeight = if (hasPrevCover) swipeFraction.coerceIn(0f, 1f) else 0f
    val nextWeight = if (hasNextCover) (-swipeFraction).coerceIn(0f, 1f) else 0f
    val overlayWeight = maxOf(prevWeight, nextWeight)
    val overlayAlpha = overlayWeight * clampedBase
    val curAlpha = if (overlayWeight > 0.001f) {
        ((1f - overlayWeight) * clampedBase / (1f - overlayAlpha).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
    } else {
        clampedBase
    }
    return Triple(curAlpha, prevWeight * clampedBase, nextWeight * clampedBase)
}

private fun resolveTrackScheme(
    baseScheme: ColorScheme,
    baseIsDark: Boolean,
    primaryTarget: Color,
    secondaryTarget: Color,
    accentOverride: Color?,
    secondaryOverride: Color?,
    hasTrackBackdrop: Boolean,
): Pair<ColorScheme, Boolean> {
    val intensity = if (hasTrackBackdrop) 1f else 0f
    val topA = (if (baseIsDark) 0.66f else 0.46f) * intensity
    val midA = (if (baseIsDark) 0.42f else 0.28f) * intensity
    val lowA = (if (baseIsDark) 0.16f else 0.10f) * intensity
    val effectiveBackdrop = computeEffectiveBackdropColor(
        baseBackground = baseScheme.background,
        topColor = primaryTarget,
        midColor = secondaryTarget,
        topAlpha = topA,
        midAlpha = midA,
        lowAlpha = lowA,
    )
    return adaptColorSchemeForBackdrop(
        base = baseScheme,
        effectiveBackdrop = effectiveBackdrop,
        accentOverride = accentOverride,
        secondaryOverride = secondaryOverride,
    )
}

@Composable
private fun rememberNeighborTrackScheme(
    coverAccentEnabled: Boolean,
    autoThemeFromCover: Boolean,
    baseColorScheme: ColorScheme,
    baseIsDark: Boolean,
    hasTrackBackdrop: Boolean,
    primaryArgb: Int?,
    secondaryArgb: Int?,
    coverIsLight: Boolean?,
): Pair<ColorScheme, Boolean> = remember(
    coverAccentEnabled,
    autoThemeFromCover,
    baseColorScheme,
    baseIsDark,
    hasTrackBackdrop,
    primaryArgb,
    secondaryArgb,
    coverIsLight,
) {
    val accent = if (coverAccentEnabled) primaryArgb?.let(::Color) else null
    val secondary = if (coverAccentEnabled) secondaryArgb?.let(::Color) else null
    val neighborBaseDark = if (autoThemeFromCover && coverIsLight != null) !coverIsLight else baseIsDark
    val neighborBaseScheme = if (neighborBaseDark == baseIsDark) baseColorScheme else platterBaseColorScheme(neighborBaseDark)
    resolveTrackScheme(
        baseScheme = neighborBaseScheme,
        baseIsDark = neighborBaseDark,
        primaryTarget = accent ?: neighborBaseScheme.primary,
        secondaryTarget = secondary ?: neighborBaseScheme.secondaryContainer,
        accentOverride = accent,
        secondaryOverride = secondary,
        hasTrackBackdrop = hasTrackBackdrop,
    )
}

private fun lerpSwipeColor(
    base: Color,
    swipeFrac: Float,
    nextColor: Color?,
    prevColor: Color?,
): Color {
    if (swipeFrac < -0.001f && nextColor != null) {
        return lerp(base, nextColor, (-swipeFrac).coerceIn(0f, 1f))
    }
    if (swipeFrac > 0.001f && prevColor != null) {
        return lerp(base, prevColor, swipeFrac.coerceIn(0f, 1f))
    }
    return base
}

private fun lerpSwipeBgColor(
    base: Color,
    swipeFrac: Float,
    nextArgb: Int?,
    prevArgb: Int?,
): Color = lerpSwipeColor(
    base = base,
    swipeFrac = swipeFrac,
    nextColor = nextArgb?.let(::Color),
    prevColor = prevArgb?.let(::Color),
)

@Composable
private fun PlatterSettingsOverlay(
    app: PlatterContainer,
    uiActions: PlatformUiActions,
    settings: AppSettings,
    offlineBytes: Long,
    isCheckingUpdate: Boolean,
    onCheckingUpdateChanged: (Boolean) -> Unit,
    onAvailableUpdateFound: (ReleaseUpdate) -> Unit,
    fckCensorStatus: FckCensorStatus,
    friendsPrivacy: FriendPrivacySettings,
    userCrates: List<Crate>,
    bgBackdrop: LiquidGlassBackdrop,
    snackbarHostState: SnackbarHostState,
    statusTop: Dp,
    navBottom: Dp,
    onDismiss: () -> Unit,
    onOpenRecap: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val scope = rememberCoroutineScope()

    PlatformBackHandler(onBack = onDismiss)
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
                        onCheckingUpdateChanged(true)
                        runUiCatching { uiActions.checkLatestUpdate() }
                            .onSuccess { update ->
                                if (update != null) {
                                    onDismiss()
                                    onAvailableUpdateFound(update)
                                } else {
                                    snackbarHostState.showSnackbar("${strings.latestVersionInstalledMsg} (${uiActions.appVersionName})")
                                }
                            }
                            .onFailure {
                                snackbarHostState.showSnackbar(strings.updateCheckFailedMsg)
                            }
                        onCheckingUpdateChanged(false)
                    }
                },
                onOpenRecap = onOpenRecap,
                onSelectThemeMode = { app.preferences.setThemeMode(it) },
                onToggleCoverAccent = { app.preferences.setCoverAccentEnabled(it) },
                onToggleAutoThemeFromCover = { app.preferences.setAutoThemeFromCover(it) },
                onSelectLanguage = { app.preferences.setAppLanguage(it) },
                onToggleModerateGlass = { app.preferences.setModerateGlassEnabled(it) },
                onSelectQuality = { app.preferences.setAudioQuality(it) },
                onToggleHaptics = { app.preferences.setHapticsEnabled(it) },
                onToggleNeedleSound = { app.preferences.setNeedleSoundEnabled(it) },
                onToggleCrackle = { app.preferences.setVinylCrackleEnabled(it) },
                onToggleTiltLighting = { app.preferences.setTiltLightingEnabled(it) },
                onToggleBpmDiscSpeed = { app.preferences.setBpmDiscSpeedEnabled(it) },
                onToggleAutoSyncDevices = { app.preferences.setAutoSyncAcrossDevicesEnabled(it) },
                onToggleCloudStats = { app.preferences.setCloudStatsEnabled(it) },
                onToggleAutoPreloadQueue = { enabled ->
                    app.preferences.setAutoPreloadQueueEnabled(enabled)
                },
                onSelectAutoPreloadCount = { count ->
                    app.preferences.setAutoPreloadTrackCount(count)
                },
                onToggleAutoPreloadWifiOnly = { wifiOnly ->
                    app.preferences.setAutoPreloadWifiOnly(wifiOnly)
                },
                fckCensorStatus = fckCensorStatus,
                onToggleFckCensor = { enabled ->
                    app.preferences.setFckCensorEnabled(enabled)
                    app.repository.clearFailedFckCensorAudioCache()
                    if (enabled) {
                        scope.launch { app.fckCensor.ensureFresh() }
                    }
                },
                onRefreshFckCensor = {
                    scope.launch { app.repository.refreshFckCensorCatalog() }
                },
                onSetFckCensorMirror = { url -> app.preferences.setFckCensorMirrorUrl(url) },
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
                friendPrivacy = friendsPrivacy,
                userCrates = userCrates,
                onUpdateFriendPrivacy = { next ->
                    scope.launch { app.friendsController.updatePrivacy(next) }
                },
                onToggleHiddenPlaylist = { kind ->
                    scope.launch { app.friendsController.toggleHiddenPlaylist(kind) }
                },
                onLogout = {
                    scope.launch {
                        onLoggedOut()
                        app.friendsController.resetSession()
                        app.playbackController.resetForLogout()
                        app.repository.logout()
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
                onClick = onDismiss,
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
                        backdropMinIntervalMs = 50L,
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

