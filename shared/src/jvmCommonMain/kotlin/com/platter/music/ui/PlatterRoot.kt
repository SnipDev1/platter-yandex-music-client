package com.platter.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Animatable as ColorAnimatable
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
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
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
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
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.platter.music.data.api.CustomLyricsEntryDto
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
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.LyricsSourceKind
import com.platter.music.domain.TrackDetailedAnalytics
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WavePreset
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.playback.FriendsUiState
import com.platter.music.playback.ListeningRoomState
import com.platter.music.playback.PlayerState
import com.platter.music.playback.RoomNoticeType
import com.platter.music.playback.RoomPermissions
import com.platter.music.playback.RoomSyncRules
import androidx.compose.foundation.lazy.rememberLazyListState
import com.platter.music.platform.DesktopShortcutAction
import com.platter.music.platform.LocalDesktopShortcuts
import com.platter.music.platform.LocalDesktopTitleBarInset
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.PlatformDisableSystemOverscroll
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
import com.platter.music.ui.components.ArtistPickerMenuRequest
import com.platter.music.ui.components.AllTopAlbumsSheet
import com.platter.music.ui.components.AllTopArtistsSheet
import com.platter.music.ui.components.AllTopTracksSheet
import com.platter.music.ui.components.ArtistPickerOverlayHost
import com.platter.music.ui.components.CrossedHeartIcon
import com.platter.music.ui.components.FireworkBurstOverlay
import com.platter.music.ui.components.HoldReactionButton
import com.platter.music.ui.components.IncomingReactionBackgroundOverlay
import com.platter.music.ui.components.IncomingReactionState
import com.platter.music.ui.components.IncomingReactionToastOverlay
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.LocalOpenArtistPickerMenu
import com.platter.music.ui.components.LocalOpenTopStatsOverlay
import com.platter.music.ui.components.TopStatsOverlayRequest
import com.platter.music.ui.components.LivingLightAuroraBackground
import com.platter.music.ui.components.PlatterLayeredOverlayHost
import com.platter.music.ui.components.PlatterMotion
import com.platter.music.ui.components.PlatterOverlayStyle
import com.platter.music.ui.components.TrackCommentsSheet
import com.platter.music.ui.components.TrackLyricsModal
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
import com.platter.music.ui.components.CustomLyricsSheet
import com.platter.music.ui.components.DiscBackTrackMenu
import com.platter.music.ui.components.LyricsEditorSheet
import com.platter.music.ui.components.LyricsShareSheet
import com.platter.music.ui.components.ShareCardMode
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
import com.platter.music.ui.player.resolveDiscFlipSettleTarget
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
import com.platter.music.ui.theme.LocalLiquidGlassDecorator
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.holiday.HolidayBlizzardTransitionOverlay
import com.platter.music.ui.holiday.HolidayLikeBlizzardOverlay
import com.platter.music.ui.holiday.HolidayProductionBackdropLayer
import com.platter.music.ui.holiday.HolidayRecap2026Overlay
import com.platter.music.ui.holiday.HolidaySnowDepthSlot
import com.platter.music.ui.holiday.HolidaySnowPlaneFullCanvas
import com.platter.music.ui.holiday.HolidayTopGarlandOverlay
import com.platter.music.ui.holiday.LocalHolidayDiscFrostEnabled
import com.platter.music.ui.holiday.LocalHolidaySnowfallState
import com.platter.music.ui.holiday.rememberHolidaySnowfallState
import com.platter.music.ui.player.LocalMoodEffectsState
import com.platter.music.ui.player.MoodBackdropLayer
import com.platter.music.ui.player.rememberMoodEffectsState
import com.platter.music.domain.model.MoodClassifier
import com.platter.music.domain.model.TrackMood
import com.platter.music.ui.holiday.rememberProductionHolidayGlassDecorator
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterLiveAccentProvider
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.PlatterLiveAccent
import com.platter.music.ui.theme.PlatterTheme
import com.platter.music.ui.theme.adaptColorSchemeForBackdrop
import com.platter.music.ui.theme.liquidGlassSurface
import com.platter.music.ui.theme.modalGlassContainerColor
import com.platter.music.ui.theme.computeEffectiveBackdropColor
import com.platter.music.ui.theme.deckColorsFor
import com.platter.music.ui.theme.formatDurationMs
import com.platter.music.ui.theme.lerpColorScheme
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassBackdropSource
import com.platter.music.ui.theme.rememberLiquidGlassBackdrop
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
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

internal fun resolveIsSearchScreenVisible(
    showSearch: Boolean,
    isCollectionTabActive: Boolean,
    openedArtistId: Any?,
    openedCrate: Any?,
    activeAllAlbumsRequest: Any?,
): Boolean = showSearch &&
    isCollectionTabActive &&
    openedArtistId == null &&
    openedCrate == null &&
    activeAllAlbumsRequest == null

internal fun shouldStartTabScroll(
    currentPage: Int,
    currentPageOffsetFraction: Float,
    isScrollActive: Boolean,
    activeTargetPage: Int?,
    requestedPage: Int,
): Boolean {
    if (isScrollActive && activeTargetPage == requestedPage) return false
    return currentPage != requestedPage || kotlin.math.abs(currentPageOffsetFraction) >= 0.01f
}

@Composable
fun PlatterAppScreen(
    container: PlatterContainer,
) {
    val settings by container.preferences.settings.collectAsStateWithLifecycle()

    CompositionLocalProvider(LocalPlatformUiActions provides container.uiActions) {
        PlatterTheme(
            useSystemDynamicColor = !settings.coverAccentEnabled,
            appLanguage = settings.appLanguage,
        ) {
            PlatterRoot(app = container)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PlatterRoot(
    app: PlatterContainer,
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
    val collectionListState = rememberLazyListState()
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showWaveTuner by rememberSaveable { mutableStateOf(false) }
    var showRecap by rememberSaveable { mutableStateOf(false) }
    var showHolidayRecap by rememberSaveable { mutableStateOf(false) }
    var preloadHolidayRecap by remember { mutableStateOf(false) }
    val blizzardProgress = remember { Animatable(0f) }
    var blizzardActive by remember { mutableStateOf(false) }
    var blizzardTapOrigin by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
    var blizzardPassedSwap by remember { mutableStateOf(false) }
    var showListeningRoom by rememberSaveable { mutableStateOf(false) }
    var socialDrawerSettled by remember { mutableStateOf(false) }
    var socialCanSwipeDismiss by remember { mutableStateOf(true) }
    val isSocialSettled = showListeningRoom && socialDrawerSettled
    var socialHubInitialTab by rememberSaveable { mutableIntStateOf(0) }
    var socialInitialRoute by remember { mutableStateOf<SocialDrawerRoute>(SocialDrawerRoute.Home) }
    var socialRouteEpoch by remember { mutableIntStateOf(0) }
    var pendingDuplicatePlaylistAdd by remember { mutableStateOf<Pair<Crate, Track>?>(null) }
    var friendPrefillCode by remember { mutableStateOf<String?>(null) }
    var shareChatAttachment by remember { mutableStateOf<ChatAttachmentDto?>(null) }
    var showLyrics by rememberSaveable { mutableStateOf(uiActions.isDesktop) }
    var isMiniQueueExpanded by remember { mutableStateOf(false) }
    var fireworkBurstEpoch by remember { mutableIntStateOf(0) }
    var fireworkBurstIsLike by remember { mutableStateOf(true) }
    var likeBlizzardEpoch by remember { mutableIntStateOf(0) }
    var discEffectFrameTick by remember { mutableIntStateOf(0) }
    val discBackdropActiveRef = remember { booleanArrayOf(false) }
    val lastDiscEffectNanos = remember { longArrayOf(0L) }
    val incomingReactionState = rememberIncomingReactionState(
        reactionBursts = app.friendsController.reactionBursts,
        onBackgroundFrameTick = {
            lastDiscEffectNanos[0] = System.nanoTime()
            if (discBackdropActiveRef[0]) discEffectFrameTick++
        },
    )
    val queueOpenFractionState = remember { mutableFloatStateOf(0f) }
    val queueCapsuleBoundsRef = remember { mutableStateOf<Rect?>(null) }
    val waveOpenFractionState = remember { mutableFloatStateOf(0f) }
    val waveCapsuleBoundsRef = remember { mutableStateOf<Rect?>(null) }
    val searchRevealState = remember { mutableFloatStateOf(0f) }
    val artistRevealState = remember { mutableFloatStateOf(0f) }
    val settingsRevealState = remember { mutableFloatStateOf(0f) }
    val rztRevealState = remember { mutableFloatStateOf(0f) }
    val recapRevealState = remember { mutableFloatStateOf(0f) }
    val holidayRecapRevealState = remember { mutableFloatStateOf(0f) }
    val socialRevealState = remember { mutableFloatStateOf(0f) }
    val socialOverlayProgress = remember { Animatable(0f) }
    val searchEnterSign = remember { mutableIntStateOf(-1) }
    val searchExitSign = remember { mutableIntStateOf(1) }
    val socialEnterSign = remember { mutableIntStateOf(-1) }
    val socialExitSign = remember { mutableIntStateOf(1) }
    val settingsEnterSign = remember { mutableIntStateOf(-1) }
    val settingsExitSign = remember { mutableIntStateOf(1) }
    var isLandscapeLayout by remember { mutableStateOf(uiActions.isDesktop) }
    var pagerScrollJob by remember { mutableStateOf<Job?>(null) }
    var pagerScrollTarget by remember { mutableIntStateOf(-1) }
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
    var discMenuClosing by remember { mutableStateOf(false) }
    var discMenuFlipJob by remember { mutableStateOf<Job?>(null) }
    var discMenuScrubbing by remember { mutableStateOf(false) }
    var lastDiscScrubNanos by remember { mutableLongStateOf(0L) }
    val discMenuFlipAnim = remember { Animatable(0f) }
    val discMenuFlipProgressState = remember { mutableFloatStateOf(0f) }
    var activeMenuRemoveAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var activeAllAlbumsRequest by remember { mutableStateOf<AllAlbumsSheetRequest?>(null) }
    var activeTopStatsRequest by remember { mutableStateOf<TopStatsOverlayRequest?>(null) }
    var activeRepeatMenuRequest by remember { mutableStateOf<RepeatHoldMenuRequest?>(null) }
    var activeArtistPickerRequest by remember { mutableStateOf<ArtistPickerMenuRequest?>(null) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var statsTrack by remember { mutableStateOf<Track?>(null) }
    var activeRztTrack by remember { mutableStateOf<Track?>(null) }
    var rztRefreshEpoch by remember { mutableIntStateOf(0) }
    var fullLyricsModalTrack by remember { mutableStateOf<Track?>(null) }
    var songShareCardTarget by remember { mutableStateOf<Track?>(null) }
    var commentsSheetTrack by remember { mutableStateOf<Track?>(null) }
    var lyricsEditorTarget by remember { mutableStateOf<Pair<Track, LyricsResult>?>(null) }
    var customLyricsTarget by remember { mutableStateOf<Track?>(null) }
    var isLoadingTrackComments by remember { mutableStateOf(false) }
    var playStatsPeriod by remember { mutableStateOf(PlayStatsPeriod.MONTH) }
    var isSyncing by remember { mutableStateOf(false) }
    var lastAnimatedSwapEpoch by remember { mutableIntStateOf(0) }
    val cycleStatsPeriod: () -> Unit = { playStatsPeriod = playStatsPeriod.next() }

    var hasAudioPermission by remember { mutableStateOf(uiActions.hasLocalAudioPermission()) }
    var pendingOpenLocalAfterPermission by remember { mutableStateOf(false) }

    var openedCrate by remember { mutableStateOf<Crate?>(null) }
    var openedCrateTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var openedCrateHostPage by rememberSaveable { mutableIntStateOf(PlatterTab.COLLECTION.ordinal) }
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
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.playlistCoverFailedMsg)
                }
            }
        }
    }
    var showQueueSheet by rememberSaveable { mutableStateOf(false) }
    val discSwipeFractionState = remember { mutableFloatStateOf(0f) }
    val pendingSwipeBgSnap = remember { booleanArrayOf(false) }
    val pendingSwipeCommitIndex = remember { intArrayOf(Int.MIN_VALUE) }
    val pendingSwipeCommitTrackId = remember { arrayOfNulls<String>(1) }
    val pendingSwipeCommitDir = remember { intArrayOf(0) }
    var swipeSnapTriggerEpoch by remember { mutableIntStateOf(0) }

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
    val roomState by app.playbackController.roomState.collectAsStateWithLifecycle()
    val pendingRoomJoinCode by app.playbackController.pendingRoomJoinCode.collectAsStateWithLifecycle()
    val friendsState by app.friendsController.state.collectAsStateWithLifecycle()
    val currentTrackHasComments = remember(playerState.currentTrack?.id, friendsState.trackCommentsByTrackId) {
        val tid = playerState.currentTrack?.id
        !tid.isNullOrBlank() && friendsState.trackCommentsByTrackId[tid].orEmpty().isNotEmpty()
    }
    LaunchedEffect(playerState.currentTrack?.id, isAuthenticated) {
        val tid = playerState.currentTrack?.id
        if (isAuthenticated && !tid.isNullOrBlank() && !tid.startsWith("local_")) {
            app.friendsController.loadTrackComments(tid, silent = true)
        }
    }
    LaunchedEffect(activeMenuTrack?.id, isAuthenticated) {
        val tid = activeMenuTrack?.id
        if (isAuthenticated && !tid.isNullOrBlank() && !tid.startsWith("local_")) {
            app.friendsController.loadTrackComments(tid, silent = true)
        }
    }
    LaunchedEffect(commentsSheetTrack?.id, isAuthenticated) {
        val tid = commentsSheetTrack?.id
        if (isAuthenticated && !tid.isNullOrBlank() && !tid.startsWith("local_")) {
            isLoadingTrackComments = true
            try {
                app.friendsController.loadTrackComments(tid, silent = false)
            } finally {
                isLoadingTrackComments = false
            }
        }
    }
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

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(isAuthenticated, lifecycleOwner) {
        if (isAuthenticated) {
            app.friendsController.registerCurrentPushToken()
            app.friendsController.refreshAll(silent = true)
            lifecycleOwner.lifecycle.currentStateFlow
                .map { it.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) }
                .distinctUntilChanged()
                .collectLatest { started ->
                    if (started) {
                        while (true) {
                            delay(60_000L)
                            app.friendsController.refreshAll(silent = true)
                        }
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
                RoomNoticeType.GUEST_ENQUEUED -> null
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
            if (msg != null) {
                snackbarHostState.showSnackbar(msg)
            }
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
    val energyProvider = remember(app) { { app.scrubAudioBuffer.currentAudioEnergy() } }
    val beatProvider = remember(app) { { app.scrubAudioBuffer.currentBeatPulse() } }
    val rhythmProvider = remember(app) { { app.scrubAudioBuffer.currentRhythm() } }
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
    val currentArtistRefs = playerState.currentTrack?.artistRefs.orEmpty()
    val currentArtistIdsKey = remember(currentArtistRefs) { currentArtistRefs.map { it.id } }
    val currentArtistAvatarUrls by produceState<Map<Long, String>>(
        initialValue = emptyMap(),
        key1 = currentArtistIdsKey,
        key2 = isLandscapeLayout,
    ) {
        if (!isLandscapeLayout || currentArtistRefs.isEmpty()) {
            value = emptyMap()
            return@produceState
        }
        val known = linkedMapOf<Long, String>()
        val missing = mutableListOf<Long>()
        for (ref in currentArtistRefs) {
            val id = ref.id
            if (id <= 0L || known.containsKey(id)) continue
            val cached = app.repository.getKnownArtistAvatarUrl(id, 600)
                ?: latestCrates.firstOrNull { it.type == CrateType.ARTIST && it.ownerUid == id }?.coverUrl(600)
                ?: formatYandexCoverUrl(
                    latestListeningStats.topArtists.firstOrNull { it.artistId == id }?.coverUri,
                    600,
                )
            if (cached != null) known[id] = cached else missing += id
        }
        value = known.toMap()
        if (missing.isNotEmpty()) {
            val updated = known.toMutableMap()
            for (id in missing) {
                val fetched = runCatching { app.repository.getArtistAvatar(id) }
                    .getOrNull()
                    ?.let { raw -> formatYandexCoverUrl(raw, 600) }
                if (fetched != null) {
                    updated[id] = fetched
                    value = updated.toMap()
                }
            }
        }
    }

    var lastRecapCacheKey by remember { mutableStateOf<Any?>(null) }
    val needRecapLoad = showRecap || showHolidayRecap || preloadHolidayRecap
    val recapStatsSignature = remember(needRecapLoad, listeningStats, recapPeriod) {
        if (!needRecapLoad) {
            null
        } else {
            var totalAll = 0
            var totalPeriod = 0
            var totalListenedMs = 0L
            var maxLastPlayed = 0L
            var xorIds = 0
            for (st in listeningStats.trackStats.values) {
                totalAll += st.allTimeCount
                totalPeriod += st.countFor(recapPeriod)
                totalListenedMs += st.totalListenedMs
                if (st.lastPlayedAtMs > maxLastPlayed) maxLastPlayed = st.lastPlayedAtMs
                xorIds = xorIds xor (st.trackId.hashCode() * 31 + st.allTimeCount)
            }
            listOf<Any>(
                java.time.LocalDate.now(),
                listeningStats.trackStats.size,
                totalAll,
                totalPeriod,
                totalListenedMs,
                maxLastPlayed,
                xorIds,
                listeningStats.periodRangeLabel,
                listeningStats.topArtists.hashCode(),
                listeningStats.periodAnalytics.hashCode(),
            )
        }
    }
    LaunchedEffect(needRecapLoad, recapPeriod, recapStatsSignature, personalTopTrackIds, recapReloadTick) {
        if (!needRecapLoad) {
            isRecapLoading = false
            recapErrorMessage = null
            return@LaunchedEffect
        }
        val sig = recapStatsSignature ?: return@LaunchedEffect
        val key = listOf<Any>(recapPeriod, sig, personalTopTrackIds, recapReloadTick)
        if (currentRecap != null && lastRecapCacheKey == key) {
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
            lastRecapCacheKey = key
        }.onFailure { err ->
            recapErrorMessage = err.localizedMessage ?: strings.syncFailedMsg
        }
        isRecapLoading = false
    }

    fun openRecap(initialPeriod: PlayStatsPeriod = playStatsPeriod) {
        recapPeriod = initialPeriod
        showRecap = true
    }

    fun triggerHolidayBlizzard(originNorm: Offset) {
        if (blizzardActive) return
        blizzardTapOrigin = originNorm
        blizzardActive = true
        blizzardPassedSwap = false
        recapPeriod = PlayStatsPeriod.YEAR
        preloadHolidayRecap = true
        scope.launch {
            app.vinylSound.playBlizzardTransition()
            val hapticJob = if (settings.hapticsEnabled) {
                launch {
                    uiActions.triggerHaptic(PlatterHaptic.MEDIUM_CLICK)
                    delay(620L)
                    uiActions.vibrateHoldStep(0.38f)
                    delay(820L)
                    uiActions.vibrateHoldStep(0.75f)
                    delay(760L)
                    uiActions.vibrateHoldStep(0.45f)
                    delay(620L)
                    uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                }
            } else {
                null
            }
            try {
                blizzardProgress.snapTo(0f)
                blizzardProgress.animateTo(0.56f, animationSpec = tween(durationMillis = 2350, easing = LinearEasing))
                blizzardPassedSwap = true
                app.preferences.setHolidayBlizzardIntroSeen(true)
                showHolidayRecap = true
                blizzardProgress.animateTo(1f, animationSpec = tween(durationMillis = 1850, easing = LinearEasing))
            } finally {
                hapticJob?.cancel()
                blizzardActive = false
                preloadHolidayRecap = false
                runCatching { blizzardProgress.snapTo(0f) }
            }
        }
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
        showHolidayRecap = false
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
        activeTopStatsRequest = null
        activeRepeatMenuRequest = null
        activeArtistPickerRequest = null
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
        if (artistId <= 0L) return
        openedCrate = null
        showQueueSheet = false
        showSettings = false
        showListeningRoom = false
        activeAllAlbumsRequest = null
        if (pagerState.currentPage != PlatterTab.COLLECTION.ordinal) {
            pagerScrollJob?.cancel()
            val launchedJob = scope.launch {
                try {
                    pagerState.animateScrollToPage(PlatterTab.COLLECTION.ordinal, animationSpec = PlatterMotion.PagerSnapSpring)
                } finally {
                    if (pagerScrollJob === coroutineContext[Job]) pagerScrollJob = null
                }
            }
            pagerScrollJob = launchedJob
        }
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
                val page0 = page0Res.getOrDefault(emptyList())
                if (brief == null && (page0Res.isFailure || page0.isEmpty())) {
                    val err = briefRes.exceptionOrNull() ?: page0Res.exceptionOrNull()
                    val msg = err?.localizedMessage ?: strings.artistLoadFailedMsg
                    if (artistStack.lastOrNull()?.first == artistId) {
                        artistErrorMessage = msg
                        snackbarHostState.showSnackbar(msg)
                    }
                    return@launch
                }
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

    fun openCrate(crate: Crate, stayOnCurrentPage: Boolean = false) {
        if (crate.type == CrateType.MY_WAVE) {
            app.playbackController.playWave()
            showSearch = false
            scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) }
            return
        }
        if (crate.type == CrateType.ARTIST && crate.ownerUid != null) {
            openArtist(crate.ownerUid, crate.title)
            return
        }
        showQueueSheet = false
        openedCrateHostPage = if (stayOnCurrentPage) pagerState.currentPage else PlatterTab.COLLECTION.ordinal
        openedCrate = crate
        openedCrateTracks = emptyList()
        if (!stayOnCurrentPage && pagerState.currentPage != PlatterTab.COLLECTION.ordinal) {
            scope.launch { pagerState.animateScrollToPage(PlatterTab.COLLECTION.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) }
        }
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
                pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring)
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
        scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) }
    }

    fun handleRenamePlaylist(crate: Crate, newTitle: String) {
        scope.launch {
            runUiCatching { app.repository.renamePlaylist(crate, newTitle) }
                .onSuccess { updated ->
                    if (openedCrate?.id == updated.id) {
                        openedCrate = updated
                    }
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
        openedCrateHostPage = pagerState.currentPage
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
        scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) }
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
        openCrate(crate, stayOnCurrentPage = pagerState.currentPage == PlatterTab.PLAYER.ordinal)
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

    fun settleDiscFlipTo(target: Float, dismissOnEnd: Boolean, durationMs: Int = 420) {
        discMenuFlipJob?.cancel()
        discMenuScrubbing = false
        discMenuClosing = dismissOnEnd
        val start = discMenuFlipProgressState.floatValue.coerceIn(0f, 1f)
        lateinit var job: Job
        job = scope.launch {
            try {
                discMenuFlipAnim.snapTo(start)
                discMenuFlipAnim.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing),
                ) {
                    discMenuFlipProgressState.floatValue = value
                }
                if (dismissOnEnd && discMenuFlipJob === job) {
                    activeMenuTrack = null
                    activeMenuFromDisc = false
                    activeMenuRemoveAction = null
                    discMenuFlipProgressState.floatValue = 0f
                }
            } finally {
                if (discMenuFlipJob === job) {
                    discMenuClosing = false
                    discMenuFlipJob = null
                    if (dismissOnEnd) {
                        activeMenuTrack = null
                        activeMenuFromDisc = false
                        activeMenuRemoveAction = null
                        discMenuFlipProgressState.floatValue = 0f
                    }
                }
            }
        }
        discMenuFlipJob = job
    }

    fun dismissDiscMenu(immediate: Boolean = false) {
        discMenuScrubbing = false
        if (!activeMenuFromDisc || immediate) {
            discMenuFlipJob?.cancel()
            discMenuFlipJob = null
            discMenuClosing = false
            activeMenuTrack = null
            activeMenuFromDisc = false
            activeMenuRemoveAction = null
            discMenuFlipProgressState.floatValue = 0f
            scope.launch { discMenuFlipAnim.snapTo(0f) }
            return
        }
        if (discMenuClosing && discMenuFlipJob?.isActive == true) return
        settleDiscFlipTo(target = 0f, dismissOnEnd = true, durationMs = 360)
    }

    fun openTrackMenuFromDisc(track: Track) {
        if (activeMenuTrack != null && activeMenuFromDisc && !discMenuClosing) {
            dismissDiscMenu()
            return
        }
        activeMenuRemoveAction = null
        val discVisible = (!showQueueSheet || uiActions.isDesktop) &&
            !showSettings &&
            !showRecap &&
            !showHolidayRecap &&
            activeRztTrack == null &&
            pagerState.currentPage == PlatterTab.PLAYER.ordinal
        activeMenuFromDisc = discVisible
        discMenuClosing = false
        activeMenuTrack = track
        if (discVisible) {
            settleDiscFlipTo(target = 1f, dismissOnEnd = false, durationMs = 560)
        } else {
            discMenuFlipJob?.cancel()
            discMenuFlipJob = null
            discMenuScrubbing = false
            discMenuFlipProgressState.floatValue = 0f
        }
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
        scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) }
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
                            pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring)
                        } else {
                            val tr = runUiCatching { app.repository.loadExternalTrack(link.trackId, link.albumId) }.getOrNull()
                            if (tr != null) {
                                showSearch = false
                                openedCrate = null
                                artistStack = emptyList()
                                showQueueSheet = false
                                app.playbackController.playSingleTrack(tr)
                                pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring)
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
                        pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring)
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
    val statsNeededForCollection = pagerState.currentPage == PlatterTab.COLLECTION.ordinal || showRecap || showHolidayRecap
    val statsTracksById by produceState(
        initialValue = emptyMap<String, Track>(),
        key1 = isAuthenticated,
        key2 = statsNeededForCollection,
        key3 = if (statsNeededForCollection) listeningStats to playStatsPeriod else null,
    ) {
        if (!isAuthenticated || !statsNeededForCollection || listeningStats.trackStats.isEmpty()) return@produceState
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
    val hasTrackBackdrop = !showRecap && !showHolidayRecap && activeRztTrack == null && playerState.currentTrack != null
    val bgIntensityState = animateFloatAsState(
        targetValue = if (hasTrackBackdrop) 1f else 0f,
        animationSpec = tween(450),
        label = "playerBgIntensity",
    )
    val (targetColorScheme, _) = remember(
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
        baseColorScheme = baseColorScheme,
        hasTrackBackdrop = hasTrackBackdrop,
        primaryArgb = playerState.nextCoverPrimaryArgb,
        secondaryArgb = playerState.nextCoverSecondaryArgb,
    )
    val prevSchemePair = rememberNeighborTrackScheme(
        coverAccentEnabled = settings.coverAccentEnabled,
        baseColorScheme = baseColorScheme,
        hasTrackBackdrop = hasTrackBackdrop,
        primaryArgb = playerState.prevCoverPrimaryArgb,
        secondaryArgb = playerState.prevCoverSecondaryArgb,
    )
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
        playerState.coverWhiteness,
        playerState.currentTrack?.id,
        swipeSnapTriggerEpoch,
    ) {
        if (!pendingSwipeBgSnap[0] &&
            hasTrackBackdrop &&
            settings.coverAccentEnabled &&
            playerState.coverPrimaryArgb == null &&
            playerState.currentTrack?.coverUrl(200) != null
        ) {
            delay(180L)
        }
        if (pendingSwipeBgSnap[0]) {
            try {
                bgTopColorAnim.snapTo(coverPrimaryTarget)
                bgMidColorAnim.snapTo(coverSecondaryTarget)
                bgWhitenessAnim.snapTo(playerState.coverWhiteness)
                uiPrimaryAnim.snapTo(targetColorScheme.primary)
                uiSecondaryAnim.snapTo(targetColorScheme.secondary)
                schemeBlendStart.value = targetColorScheme
                schemeBlendProgress.snapTo(1f)
            } finally {
                pendingSwipeBgSnap[0] = false
                pendingSwipeCommitIndex[0] = Int.MIN_VALUE
                pendingSwipeCommitTrackId[0] = null
                pendingSwipeCommitDir[0] = 0
            }
        } else {
            schemeBlendStart.value = displayedScheme
            schemeBlendProgress.snapTo(0f)
            val floatSpec = tween<Float>(460, easing = FastOutSlowInEasing)
            val colorSpec = tween<Color>(460, easing = FastOutSlowInEasing)
            launch { bgTopColorAnim.animateTo(coverPrimaryTarget, colorSpec) }
            launch { bgMidColorAnim.animateTo(coverSecondaryTarget, colorSpec) }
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
    val latestSchemeCurrentIndex by rememberUpdatedState(playerState.currentIndex)
    val latestSchemeCurrentTrackId by rememberUpdatedState(playerState.currentTrack?.id)
    LaunchedEffect(Unit) {
        snapshotFlow {
            if (kotlin.math.abs(discSwipeFractionState.floatValue) > 0.002f || pendingSwipeBgSnap[0]) {
                return@snapshotFlow null
            }
            val phase = resolveSwipeTransitionPhase(
                rawFrac = discSwipeFractionState.floatValue,
                pendingSnap = pendingSwipeBgSnap[0],
                pendingCommitDir = pendingSwipeCommitDir[0],
                hasCommittedTrackChanged = latestSchemeCurrentIndex != pendingSwipeCommitIndex[0] ||
                    latestSchemeCurrentTrackId != pendingSwipeCommitTrackId[0],
            )
            val curBlended = if (phase.useTargetValues) {
                latestTargetColorScheme
            } else {
                lerpColorScheme(
                    schemeBlendStart.value,
                    latestTargetColorScheme,
                    schemeBlendProgress.value,
                )
            }
            val rawFrac = phase.effectiveRawFrac
            when {
                rawFrac < -0.001f && latestHasNextAccent -> {
                    val q = ((-rawFrac).coerceIn(0f, 1f) * 12f).roundToInt() / 12f
                    lerpColorScheme(curBlended, latestNextScheme, q)
                }
                rawFrac > 0.001f && latestHasPrevAccent -> {
                    val q = (rawFrac.coerceIn(0f, 1f) * 12f).roundToInt() / 12f
                    lerpColorScheme(curBlended, latestPrevScheme, q)
                }
                else -> curBlended
            }
        }
            .distinctUntilChanged()
            .conflate()
            .collect { nextUiScheme ->
                if (nextUiScheme != null && displayedScheme != nextUiScheme) {
                    displayedScheme = nextUiScheme
                    delay(40L)
                }
            }
    }

    val colorScheme = displayedScheme
    val navGlassTint = colorScheme.primary.copy(
        alpha = if (settings.coverAccentEnabled && playerState.coverPrimaryArgb != null) 0.90f else 0.35f,
    )
    val deckColors = deckColorsFor(true)

    val liveAccentEvaluator = {
        val phase = resolveSwipeTransitionPhase(
            rawFrac = discSwipeFractionState.floatValue,
            pendingSnap = pendingSwipeBgSnap[0],
            pendingCommitDir = pendingSwipeCommitDir[0],
            hasCommittedTrackChanged = playerState.currentIndex != pendingSwipeCommitIndex[0] ||
                playerState.currentTrack?.id != pendingSwipeCommitTrackId[0],
        )
        val rawFrac = phase.effectiveRawFrac
        val useTarget = phase.useTargetValues
        val accentFrac = if (settings.coverAccentEnabled) rawFrac else 0f
        val curTop = if (useTarget) coverPrimaryTarget else bgTopColorAnim.value
        val curMid = if (useTarget) coverSecondaryTarget else bgMidColorAnim.value
        val liveTop = lerpSwipeBgColor(curTop, accentFrac, playerState.nextCoverPrimaryArgb, playerState.prevCoverPrimaryArgb)
        val liveMid = lerpSwipeBgColor(curMid, accentFrac, playerState.nextCoverSecondaryArgb, playerState.prevCoverSecondaryArgb)
        val liveDarkMix = 1f
        val liveBg = baseColorScheme.background
        val intensity = bgIntensityState.value
        val topA = 0.66f * intensity
        val midA = 0.42f * intensity
        val lowA = 0.16f * intensity
        val effectiveBackdrop = computeEffectiveBackdropColor(
            baseBackground = liveBg,
            topColor = liveTop,
            midColor = liveMid,
            topAlpha = topA,
            midAlpha = midA,
            lowAlpha = lowA,
        )
        val curPri = if (useTarget) targetColorScheme.primary else uiPrimaryAnim.value
        val curSec = if (useTarget) targetColorScheme.secondary else uiSecondaryAnim.value
        val curScheme = if (useTarget) {
            targetColorScheme
        } else {
            lerpColorScheme(schemeBlendStart.value, targetColorScheme, schemeBlendProgress.value)
        }
        val livePrimary = lerpSwipeColor(
            base = curPri,
            swipeFrac = rawFrac,
            nextColor = if (playerState.nextCoverPrimaryArgb != null || !settings.coverAccentEnabled) nextSchemePair.first.primary else null,
            prevColor = if (playerState.prevCoverPrimaryArgb != null || !settings.coverAccentEnabled) prevSchemePair.first.primary else null,
        )
        val liveSecondary = lerpSwipeColor(
            base = curSec,
            swipeFrac = rawFrac,
            nextColor = if (playerState.nextCoverSecondaryArgb != null || playerState.nextCoverPrimaryArgb != null || !settings.coverAccentEnabled) nextSchemePair.first.secondary else null,
            prevColor = if (playerState.prevCoverSecondaryArgb != null || playerState.prevCoverPrimaryArgb != null || !settings.coverAccentEnabled) prevSchemePair.first.secondary else null,
        )
        val liveOnPrimary = lerpSwipeColor(
            base = curScheme.onPrimary,
            swipeFrac = rawFrac,
            nextColor = if (playerState.nextCoverPrimaryArgb != null || !settings.coverAccentEnabled) nextSchemePair.first.onPrimary else null,
            prevColor = if (playerState.prevCoverPrimaryArgb != null || !settings.coverAccentEnabled) prevSchemePair.first.onPrimary else null,
        )
        val liveOnSurface = lerpSwipeColor(
            base = curScheme.onSurface,
            swipeFrac = rawFrac,
            nextColor = if (playerState.nextCoverPrimaryArgb != null || !settings.coverAccentEnabled) nextSchemePair.first.onSurface else null,
            prevColor = if (playerState.prevCoverPrimaryArgb != null || !settings.coverAccentEnabled) prevSchemePair.first.onSurface else null,
        )
        val liveOnSurfaceVariant = lerpSwipeColor(
            base = curScheme.onSurfaceVariant,
            swipeFrac = rawFrac,
            nextColor = if (playerState.nextCoverPrimaryArgb != null || !settings.coverAccentEnabled) nextSchemePair.first.onSurfaceVariant else null,
            prevColor = if (playerState.prevCoverPrimaryArgb != null || !settings.coverAccentEnabled) prevSchemePair.first.onSurfaceVariant else null,
        )
        val curWhite = if (useTarget) playerState.coverWhiteness else bgWhitenessAnim.value
        val liveWhiteness = when {
            rawFrac < -0.001f -> curWhite + (playerState.nextCoverWhiteness - curWhite) * (-rawFrac).coerceIn(0f, 1f)
            rawFrac > 0.001f -> curWhite + (playerState.prevCoverWhiteness - curWhite) * rawFrac.coerceIn(0f, 1f)
            else -> curWhite
        }
        PlatterLiveAccent(
            primary = livePrimary,
            secondary = liveSecondary,
            onPrimary = liveOnPrimary,
            onSurface = liveOnSurface,
            onSurfaceVariant = liveOnSurfaceVariant,
            effectiveBackdrop = effectiveBackdrop,
            background = liveBg,
            darkMix = liveDarkMix,
            coverWhiteness = liveWhiteness,
        )
    }
    val latestLiveAccentEvaluator by rememberUpdatedState(liveAccentEvaluator)
    val stableLiveAccentProvider = remember { { latestLiveAccentEvaluator() } }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val desktopTitleBarInset = LocalDesktopTitleBarInset.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bgBackdrop = rememberLiquidGlassBackdrop()
    val discBackdrop = rememberLiquidGlassBackdrop()
    val contentBackdrop = rememberLiquidGlassBackdrop()
    val platformContext = LocalPlatformContext.current
    val curAmbientUrl = playerState.currentTrack?.coverUrl(200)
    val nextAmbientUrl = playerState.nextTrackIndex()?.let { playerState.queue.getOrNull(it)?.coverUrl(200) }
    val prevAmbientUrl = playerState.prevTrackIndex()?.let { playerState.queue.getOrNull(it)?.coverUrl(200) }

    val isCollectionTabActive = pagerState.currentPage == PlatterTab.COLLECTION.ordinal &&
        !showSettings &&
        !showRecap &&
        !showHolidayRecap &&
        activeRztTrack == null
    val overlaysClearForSearch = !showSettings &&
        !showRecap &&
        !showHolidayRecap &&
        activeRztTrack == null
    val isSearchScreenVisible = resolveIsSearchScreenVisible(
        showSearch = showSearch,
        isCollectionTabActive = overlaysClearForSearch,
        openedArtistId = openedArtistId,
        openedCrate = openedCrate,
        activeAllAlbumsRequest = activeAllAlbumsRequest,
    )
    val activeSheetCrate = openedCrate ?: if (showQueueSheet) playerState.activeCrate else null
    val showingQueueSheet = showQueueSheet && playerState.activeCrate != null
    val isCollectionSettled = isCollectionTabActive &&
        kotlin.math.abs(pagerState.currentPageOffsetFraction) < 0.25f
    val showFloatingMiniPlayer = (isCollectionSettled || isSearchScreenVisible) &&
        !showRecap &&
        !showHolidayRecap &&
        activeRztTrack == null &&
        !showSettings &&
        !showListeningRoom &&
        playerState.currentTrack != null
    LaunchedEffect(showFloatingMiniPlayer, pagerState.currentPage, isSearchScreenVisible, playerState.queue.size) {
        if (!showFloatingMiniPlayer || (pagerState.currentPage == PlatterTab.PLAYER.ordinal && !isSearchScreenVisible) || playerState.queue.isEmpty()) {
            isMiniQueueExpanded = false
        }
    }

    LaunchedEffect(showingQueueSheet) {
        if (!showingQueueSheet) queueOpenFractionState.floatValue = 0f
    }

    LaunchedEffect(showWaveTuner) {
        if (!showWaveTuner) waveOpenFractionState.floatValue = 0f
    }

    LaunchedEffect(activeMenuTrack) {
        if (activeMenuTrack == null) {
            discMenuFlipJob?.cancel()
            discMenuFlipJob = null
            discMenuScrubbing = false
            discMenuClosing = false
            activeMenuFromDisc = false
            discMenuFlipProgressState.floatValue = 0f
            discMenuFlipAnim.snapTo(0f)
        }
    }
    LaunchedEffect(activeMenuTrack, activeMenuFromDisc, discMenuScrubbing, discMenuFlipJob, lastDiscScrubNanos) {
        if (activeMenuTrack != null && activeMenuFromDisc) {
            if (discMenuScrubbing) {
                delay(750L)
                if (discMenuScrubbing && (System.nanoTime() - lastDiscScrubNanos) >= 700_000_000L) {
                    discMenuScrubbing = false
                    val p = discMenuFlipProgressState.floatValue
                    if (p <= 0.001f) {
                        dismissDiscMenu(immediate = true)
                    } else if (p < 0.999f) {
                        val target = resolveDiscFlipSettleTarget(p)
                        settleDiscFlipTo(target = target, dismissOnEnd = target == 0f, durationMs = 280)
                    }
                }
            } else if (discMenuFlipJob?.isActive != true) {
                val p = discMenuFlipProgressState.floatValue
                if (p <= 0.001f) {
                    dismissDiscMenu(immediate = true)
                } else if (p < 0.999f) {
                    val target = resolveDiscFlipSettleTarget(p)
                    settleDiscFlipTo(target = target, dismissOnEnd = target == 0f, durationMs = 280)
                }
            }
        }
    }

    val likedPulseNeeded = !showSettings &&
        !showRecap &&
        !showHolidayRecap &&
        !isSocialSettled &&
        activeRztTrack == null &&
        activeSheetCrate == null &&
        !pagerState.isScrollInProgress &&
        (pagerState.currentPage == PlatterTab.COLLECTION.ordinal || showSearch || openedArtistId != null)
    val sharedLikedPulseAlpha = rememberSharedLikedPulseAlphaState(enabled = likedPulseNeeded)
    val sharedVinylTextMeasurer = rememberTextMeasurer(cacheSize = 48)

    val openAllAlbumsSheet = remember { { req: AllAlbumsSheetRequest -> activeAllAlbumsRequest = req } }
    val openTopStatsOverlay = remember { { req: TopStatsOverlayRequest -> activeTopStatsRequest = req } }
    val openRepeatHoldMenu = remember { { req: RepeatHoldMenuRequest -> activeRepeatMenuRequest = req } }
    val openArtistPickerMenu = remember { { req: ArtistPickerMenuRequest -> activeArtistPickerRequest = req } }

    val isFckCensorTrackChecker = remember(fckCensorCatalog, settings.fckCensorEnabled) {
        { trackId: String ->
            settings.fckCensorEnabled && fckCensorCatalog.isTrackAffected(trackId.substringBefore(":"))
        }
    }

    val holidayUiActive = isAuthenticated &&
        settings.holidayThemeEnabled &&
        (settings.holidayBlizzardIntroSeen || blizzardPassedSwap)
    val waitingForFirstTapBlizzard = isAuthenticated &&
        settings.holidayThemeEnabled &&
        !settings.holidayBlizzardIntroSeen &&
        !blizzardActive &&
        !showSettings &&
        !showRecap &&
        !showHolidayRecap
    var snowIsLandscape by remember { mutableStateOf(false) }
    val holidayGlassDecorator = rememberProductionHolidayGlassDecorator(enabled = holidayUiActive)
    val holidaySnowOverlaysBlocked = showRecap || showHolidayRecap ||
        activeRztTrack != null
    val holidaySnowState = rememberHolidaySnowfallState(
        enabled = holidayUiActive && !holidaySnowOverlaysBlocked,
        isDark = deckColors.isDark,
        isLandscape = snowIsLandscape,
        animationsActive = LocalPlatterAnimationsActive.current,
        isPlaying = playerState.isPlaying,
        rhythmProvider = rhythmProvider,
        rootWidthPxProvider = { rootBoundsWidthRef.value },
        rootHeightPxProvider = { rootBoundsHeightRef.value },
        pageOffsetProvider = {
            (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                .coerceIn(0f, (PlatterTab.entries.size - 1).toFloat())
        },
    )

    var resolvedTrackMood by remember { mutableStateOf(TrackMood.CITY_BOKEH) }
    val moodTargetTrack = playerState.currentTrack
    val moodLyrics = playerState.lyricsResult
    val moodLyricsLoading = playerState.isLyricsLoading
    LaunchedEffect(settings.moodBackgroundEffectsEnabled, moodTargetTrack?.id, moodLyrics, moodLyricsLoading, isAuthenticated) {
        if (!settings.moodBackgroundEffectsEnabled || moodTargetTrack == null) return@LaunchedEffect
        // Instant 0ms hit if Groq mood is already cached (avoids intermediate heuristic flash).
        app.repository.getCachedGroqMood(moodTargetTrack.id)?.let {
            resolvedTrackMood = it.mood
            return@LaunchedEffect
        }
        if (moodLyricsLoading) return@LaunchedEffect
        val snippet = MoodClassifier.extractLyricsSnippet(moodLyrics)
        // Pass rhythm = null until track settles so previous track's leftover BPM/energy never flashes the wrong mood.
        val local = MoodClassifier.classify(
            title = moodTargetTrack.title,
            artists = moodTargetTrack.artists,
            lyricsSnippet = snippet,
            rhythm = null,
        )
        resolvedTrackMood = local.mood
        if (!isAuthenticated) return@LaunchedEffect
        val remote = app.repository.resolveTrackMood(
            track = moodTargetTrack,
            lyricsSnippet = snippet,
            rhythm = null,
        )
        if (playerState.currentTrack?.id == moodTargetTrack.id) {
            resolvedTrackMood = remote.mood
        }
    }
    val moodCacheVersion by app.repository.moodCacheVersion.collectAsStateWithLifecycle()
    val queuedMoodSyncIds = remember { mutableSetOf<String>() }
    LaunchedEffect(isAuthenticated, settings.cloudStatsEnabled, likedTrackIds.size, listeningStats.trackStats.size) {
        if (!isAuthenticated || !settings.cloudStatsEnabled) return@LaunchedEffect
        delay(2_500L)
        val topIds = listeningStats.trackStats.values
            .sortedByDescending { it.countFor(playStatsPeriod) }
            .take(50)
            .map { it.trackId }
            .filter { !it.startsWith("local_") }
        val targetIds = (topIds + likedTrackIds.filter { !it.startsWith("local_") }.take(50))
            .distinct()
            .take(50)
        if (targetIds.isEmpty()) return@LaunchedEffect
        val resolvedMap = runUiCatching { app.repository.resolveTracksByIds(targetIds, targetIds) }.getOrDefault(emptyMap())
        val candidates = targetIds.mapNotNull { resolvedMap[it] }
        if (candidates.isEmpty()) return@LaunchedEffect
        // Phase 1: Hydrate all server-cached AI moods in one zero-Groq-cost batch request.
        app.repository.batchSyncTrackMoods(candidates, maxAnalyze = 0)
        // Phase 2: Gently analyze uncached tracks with strict pacing so Groq limits are never hit.
        val cachedSources = app.repository.snapshotCachedGroqMoodSources()
        val uncached = candidates.filter { tr ->
            val src = cachedSources[tr.id]
            src != "groq" && src != "groq_meta" && queuedMoodSyncIds.add(tr.id)
        }
        for (chunk in uncached.chunked(6)) {
            val res = app.repository.batchSyncTrackMoods(chunk, maxAnalyze = 2) ?: break
            if (res.rateLimited) break
            var remaining = res.pendingCount
            var attempts = 0
            while (remaining > 0 && attempts < 3) {
                delay(4_500L)
                val next = app.repository.batchSyncTrackMoods(chunk, maxAnalyze = 2) ?: return@LaunchedEffect
                if (next.rateLimited || next.pendingCount >= remaining) return@LaunchedEffect
                remaining = next.pendingCount
                attempts++
            }
            if (uncached.size > 6) delay(4_500L)
        }
    }
    val moodEffectsState = rememberMoodEffectsState(
        enabled = isAuthenticated && settings.moodBackgroundEffectsEnabled && !holidayUiActive,
        targetMood = resolvedTrackMood,
        isPlaying = playerState.isPlaying,
        rhythmProvider = rhythmProvider,
        rootWidthPxProvider = { rootBoundsWidthRef.value },
        rootHeightPxProvider = { rootBoundsHeightRef.value },
        pageOffsetProvider = {
            (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                .coerceIn(0f, (PlatterTab.entries.size - 1).toFloat())
        },
        visibilityProvider = {
            // Only Player-hosted crates cover the Player tab; Collection crates/artists fade naturally via pagePos.
            val crateCoversPlayer = openedCrate != null && openedCrateHostPage == PlatterTab.PLAYER.ordinal
            val blocked = showSettings || showRecap || showHolidayRecap || activeRztTrack != null || crateCoversPlayer || showSearch
            if (blocked) {
                0f
            } else {
                val pagePos = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceAtLeast(0f)
                (1f - pagePos).coerceIn(0f, 1f)
            }
        },
        primaryColorProvider = {
            val phase = resolveSwipeTransitionPhase(
                rawFrac = discSwipeFractionState.floatValue,
                pendingSnap = pendingSwipeBgSnap[0],
                pendingCommitDir = pendingSwipeCommitDir[0],
                hasCommittedTrackChanged = playerState.currentIndex != pendingSwipeCommitIndex[0] ||
                    playerState.currentTrack?.id != pendingSwipeCommitTrackId[0],
            )
            val frac = if (settings.coverAccentEnabled) phase.effectiveRawFrac else 0f
            val curTop = if (phase.useTargetValues) coverPrimaryTarget else bgTopColorAnim.value
            lerpSwipeBgColor(curTop, frac, playerState.nextCoverPrimaryArgb, playerState.prevCoverPrimaryArgb)
        },
        secondaryColorProvider = {
            val phase = resolveSwipeTransitionPhase(
                rawFrac = discSwipeFractionState.floatValue,
                pendingSnap = pendingSwipeBgSnap[0],
                pendingCommitDir = pendingSwipeCommitDir[0],
                hasCommittedTrackChanged = playerState.currentIndex != pendingSwipeCommitIndex[0] ||
                    playerState.currentTrack?.id != pendingSwipeCommitTrackId[0],
            )
            val frac = if (settings.coverAccentEnabled) phase.effectiveRawFrac else 0f
            val curMid = if (phase.useTargetValues) coverSecondaryTarget else bgMidColorAnim.value
            lerpSwipeBgColor(curMid, frac, playerState.nextCoverSecondaryArgb, playerState.prevCoverSecondaryArgb)
        },
        onFrameTick = { },
    )

    MaterialTheme(colorScheme = colorScheme) {
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onBackground,
            LocalPlatterDeckColors provides deckColors,
            LocalPlatterLiveAccentProvider provides stableLiveAccentProvider,
            LocalGlassBgBackdrop provides bgBackdrop,
            LocalGlassDiscBackdrop provides discBackdrop,
            LocalGlassContentBackdrop provides contentBackdrop,
            LocalLiquidGlassDecorator provides holidayGlassDecorator,
            LocalHolidayDiscFrostEnabled provides holidayUiActive,
            LocalHolidaySnowfallState provides holidaySnowState,
            LocalMoodEffectsState provides moodEffectsState,
            LocalModerateGlass provides settings.moderateGlassEnabled,
            LocalLikedPulseAlpha provides sharedLikedPulseAlpha,
            LocalVinylTextMeasurer provides sharedVinylTextMeasurer,
            LocalPopularTrackIds provides popularTrackIds,
            LocalIsFckCensorTrack provides isFckCensorTrackChecker,
            LocalOpenAllAlbumsSheet provides openAllAlbumsSheet,
            LocalOpenTopStatsOverlay provides openTopStatsOverlay,
            LocalOpenRepeatHoldMenu provides openRepeatHoldMenu,
            LocalOpenArtistPickerMenu provides openArtistPickerMenu,
        ) {
            PlatformDisableSystemOverscroll {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        rootBoundsWidthRef.value = coords.size.width.toFloat()
                        rootBoundsHeightRef.value = coords.size.height.toFloat()
                    },
            ) {
                val isLandscape = maxWidth > maxHeight && maxWidth >= 520.dp
                if (snowIsLandscape != isLandscape) snowIsLandscape = isLandscape
                if (isLandscapeLayout != isLandscape) isLandscapeLayout = isLandscape
                // Use the unified desktop sidebar + vertical-slide shell across all devices in landscape.
                val isDesktopShell = isLandscape
                val layoutDirection = LocalLayoutDirection.current
                val cutoutStartInset = if (isDesktopShell) {
                    WindowInsets.displayCutout.asPaddingValues().calculateStartPadding(layoutDirection)
                } else {
                    0.dp
                }
                val desktopSidebarOffset = 58.dp + cutoutStartInset
                val desktopStartInsetMod = if (isDesktopShell) {
                    Modifier
                        .padding(start = desktopSidebarOffset)
                        .consumeWindowInsets(PaddingValues(start = cutoutStartInset))
                } else {
                    Modifier
                }
                var desktopSidebarExpanded by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(isDesktopShell) {
                    if (!isDesktopShell && desktopSidebarExpanded) {
                        desktopSidebarExpanded = false
                    }
                }
                val isDesktopInlineQueue = isLandscape
                val showingModalQueueSheet = showingQueueSheet && !isDesktopInlineQueue
                val activeModalSheetCrate = if (showingModalQueueSheet) playerState.activeCrate else null
                val currentDesktopSection = when {
                    showSettings -> DesktopSection.SETTINGS
                    showListeningRoom -> DesktopSection.FRIENDS
                    showSearch -> DesktopSection.SEARCH
                    pagerState.currentPage == PlatterTab.COLLECTION.ordinal -> DesktopSection.COLLECTION
                    else -> DesktopSection.PLAYER
                }
                fun prepareDesktopTransition(to: DesktopSection) {
                    val from = currentDesktopSection
                    if (from == to) return
                    val dir = resolveDesktopSlideDirection(from, to)
                    when (from) {
                        DesktopSection.SEARCH -> searchExitSign.intValue = dir
                        DesktopSection.FRIENDS -> socialExitSign.intValue = dir
                        DesktopSection.SETTINGS -> settingsExitSign.intValue = dir
                        else -> Unit
                    }
                    when (to) {
                        DesktopSection.SEARCH -> searchEnterSign.intValue = dir
                        DesktopSection.FRIENDS -> socialEnterSign.intValue = dir
                        DesktopSection.SETTINGS -> settingsEnterSign.intValue = dir
                        else -> Unit
                    }
                }
                val desktopShortcuts = LocalDesktopShortcuts.current
                LaunchedEffect(desktopShortcuts) {
                    desktopShortcuts?.collect { action ->
                        when (action) {
                            DesktopShortcutAction.OPEN_SEARCH -> {
                                prepareDesktopTransition(DesktopSection.SEARCH)
                                openedCrate = null
                                artistStack = emptyList()
                                activeAllAlbumsRequest = null
                                showListeningRoom = false
                                showSettings = false
                                showSearch = true
                            }
                            DesktopShortcutAction.TAB_PLAYER -> {
                                prepareDesktopTransition(DesktopSection.PLAYER)
                                showSearch = false
                                showListeningRoom = false
                                showSettings = false
                                pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring)
                            }
                            DesktopShortcutAction.TAB_COLLECTION -> {
                                prepareDesktopTransition(DesktopSection.COLLECTION)
                                showSearch = false
                                showListeningRoom = false
                                showSettings = false
                                pagerState.animateScrollToPage(PlatterTab.COLLECTION.ordinal, animationSpec = PlatterMotion.PagerSnapSpring)
                            }
                            DesktopShortcutAction.OPEN_SETTINGS -> {
                                val nextOpen = !showSettings
                                prepareDesktopTransition(
                                    if (nextOpen) DesktopSection.SETTINGS
                                    else if (pagerState.currentPage == PlatterTab.COLLECTION.ordinal) DesktopSection.COLLECTION
                                    else DesktopSection.PLAYER,
                                )
                                if (nextOpen) {
                                    showSearch = false
                                    showListeningRoom = false
                                }
                                showSettings = nextOpen
                            }
                            DesktopShortcutAction.TOGGLE_QUEUE -> {
                                showQueueSheet = !showQueueSheet
                            }
                            DesktopShortcutAction.TOGGLE_LYRICS -> {
                                showLyrics = !showLyrics
                            }
                            DesktopShortcutAction.TOGGLE_SHUFFLE -> {
                                app.playbackController.toggleShuffle()
                            }
                            DesktopShortcutAction.CYCLE_REPEAT -> {
                                app.playbackController.cycleRepeatMode()
                            }
                        }
                    }
                }
                LaunchedEffect(isLandscape) {
                    pagerState.scrollToPage(pagerState.currentPage)
                    playerDiscPage0CenterRef.value = null
                }
                val bottomNavBaseEligible = !isLandscape &&
                    !isDesktopShell &&
                    !showSettings &&
                    !showRecap &&
                    !showHolidayRecap &&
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
                val latestDropTargetActive by rememberUpdatedState(dropTargetActive)
                val latestDropHoverRadiusPx by rememberUpdatedState(dropHoverRadiusPx)
                val handleDragTracksToQueueStart: (List<Track>, Offset) -> Unit = remember {
                    { tracksToDrag, pos ->
                        draggedEnqueueTracks = tracksToDrag
                        draggedEnqueueRootPos = pos
                    }
                }
                val handleDragTracksToQueueMove: (Offset) -> Unit = remember {
                    { pos ->
                        draggedEnqueueRootPos = pos
                    }
                }
                val handleDragTracksToQueueEnd: (List<Track>, Offset) -> Unit = remember {
                    { tracksToDrop, pos ->
                        val expanded = miniPlayerBoundsRef.value?.inflate(latestDropHoverRadiusPx)
                        val droppedOnMiniPlayer = latestDropTargetActive && expanded != null && (
                            expanded.contains(pos) || expanded.contains(pos.copy(y = pos.y - visualChipProbeOffsetPx))
                            )
                        draggedEnqueueTracks = emptyList()
                        if (droppedOnMiniPlayer && tracksToDrop.isNotEmpty()) {
                            app.playbackController.addAllToQueue(tracksToDrop)
                        }
                    }
                }
                val handleDragTracksToQueueCancel: () -> Unit = remember {
                    {
                        draggedEnqueueTracks = emptyList()
                    }
                }
                val navNeedsContentBackdrop by remember(isSearchScreenVisible, pagerState) {
                    derivedStateOf {
                        isSearchScreenVisible || pagerState.currentPage != PlatterTab.PLAYER.ordinal
                    }
                }
                val needsContentBackdrop by remember(
                    showSettings,
                    showRecap,
                    showHolidayRecap,
                    activeRztTrack,
                    showFloatingMiniPlayer,
                    showDragDropDock,
                    showWaveTuner,
                    showListeningRoom,
                    shareChatAttachment,
                    activeMenuTrack,
                    activeAllAlbumsRequest,
                    activeRepeatMenuRequest,
                    activeArtistPickerRequest,
                    bottomNavBaseEligible,
                    showingModalQueueSheet,
                    openedCrate,
                    desktopSidebarExpanded,
                ) {
                    derivedStateOf {
                        !showSettings &&
                            !showRecap &&
                            !showHolidayRecap &&
                            activeRztTrack == null &&
                            (openedCrate != null ||
                                desktopSidebarExpanded ||
                                showFloatingMiniPlayer ||
                                showDragDropDock ||
                                showingModalQueueSheet ||
                                showWaveTuner ||
                                showListeningRoom ||
                                shareChatAttachment != null ||
                                (activeMenuTrack != null && !activeMenuFromDisc) ||
                                activeAllAlbumsRequest != null ||
                                activeRepeatMenuRequest != null ||
                                activeArtistPickerRequest != null ||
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
                        !uiActions.isDesktop &&
                        !showSettings &&
                        !showRecap &&
                        !showHolidayRecap &&
                        activeRztTrack == null &&
                        (!isCollectionTabActive || (!showSearch && openedArtistId == null && openedCrate == null)) &&
                        !showingModalQueueSheet &&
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
                    enabled = !showSettings &&
                        !showRecap &&
                        !showHolidayRecap &&
                        activeRztTrack == null &&
                        !showSearch &&
                        openedArtistId == null &&
                        openedCrate == null &&
                        activeAllAlbumsRequest == null &&
                        !showingModalQueueSheet &&
                        !showLyrics &&
                        pagerState.currentPage != PlatterTab.PLAYER.ordinal,
                ) {
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) }
                }

        val navigateToTab: (Int) -> Unit = { index ->
            val isActiveScroll = pagerScrollJob?.isActive == true
            val activeTarget = pagerScrollTarget.takeIf { it >= 0 }
            val settledOnPlayer = pagerState.currentPage == PlatterTab.PLAYER.ordinal &&
                kotlin.math.abs(pagerState.currentPageOffsetFraction) < 0.01f
            val settledOnCollection = pagerState.currentPage == PlatterTab.COLLECTION.ordinal &&
                kotlin.math.abs(pagerState.currentPageOffsetFraction) < 0.01f
            when {
                !shouldStartTabScroll(
                    currentPage = pagerState.currentPage,
                    currentPageOffsetFraction = pagerState.currentPageOffsetFraction,
                    isScrollActive = isActiveScroll,
                    activeTargetPage = activeTarget,
                    requestedPage = index,
                ) -> {
                    if (isActiveScroll && activeTarget == index) {
                        // Already animating to this tab — do not cancel and restart the spring.
                    } else if (index == PlatterTab.PLAYER.ordinal && settledOnPlayer) {
                        when {
                            showSearch -> showSearch = false
                            openedCrate != null && openedCrateHostPage == PlatterTab.PLAYER.ordinal -> openedCrate = null
                        }
                    } else if (index == PlatterTab.COLLECTION.ordinal && settledOnCollection) {
                        when {
                            activeAllAlbumsRequest != null -> activeAllAlbumsRequest = null
                            openedCrate != null -> openedCrate = null
                            artistStack.isNotEmpty() -> popArtist()
                            showSearch -> showSearch = false
                        }
                    }
                }
                else -> {
                    showSearch = false
                    if (index != PlatterTab.PLAYER.ordinal) showQueueSheet = false
                    pagerScrollJob?.cancel()
                    pagerScrollTarget = index
                    lateinit var launchedJob: Job
                    launchedJob = scope.launch {
                        try {
                            pagerState.animateScrollToPage(
                                index,
                                animationSpec = PlatterMotion.PagerSnapSpring,
                            )
                        } finally {
                            if (pagerScrollJob === launchedJob) {
                                pagerScrollTarget = -1
                            }
                        }
                    }
                    pagerScrollJob = launchedJob
                }
            }
        }
        val parentAnimationsActive = LocalPlatterAnimationsActive.current
        val mainPagerArea: @Composable (Modifier) -> Unit = { areaModifier ->
            Box(
                modifier = areaModifier.onGloballyPositioned { mainPagerSizeRef.value = it.size },
            ) {
                val renderOpenedCrateSheet: @Composable (Int) -> Unit = { hostPage ->
                    val sheetCrate = openedCrate
                    if (sheetCrate != null) {
                        val isOwnPlaylist = sheetCrate.ownerUid == null ||
                            settings.accountInfo?.uid == null ||
                            sheetCrate.ownerUid == settings.accountInfo?.uid
                        val sheetBackEnabled = pagerState.currentPage == hostPage &&
                            !showSettings &&
                            !showRecap &&
                            !showHolidayRecap &&
                            activeRztTrack == null
                        Box(modifier = Modifier.fillMaxSize().then(desktopStartInsetMod).zIndex(18f)) {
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
                                    bottomContentPadding = if (hostPage == PlatterTab.PLAYER.ordinal) navBarClearance else scrollBottomClearance,
                                    fromTop = false,
                                    headerLabel = null,
                                    backEnabled = sheetBackEnabled,
                                    onCyclePlayStatsPeriod = cycleStatsPeriod,
                                    onOpenTrackStats = { statsTrack = it },
                                    onSelectTrack = { index, tracks ->
                                        app.playbackController.playCrate(sheetCrate, tracks, index)
                                    },
                                    onDownloadCrate = { tracks ->
                                        app.offlineManager.enqueueCrate(tracks)
                                    },
                                    onToggleLikeTrack = { track -> app.playbackController.toggleLikeTrack(track) },
                                    onToggleLikeAlbum = ::toggleLikeAlbum,
                                    onEnqueueTracks = if (!editQueueLocked) {
                                        { tracksToAdd ->
                                            if (tracksToAdd.isNotEmpty()) {
                                                app.playbackController.addAllToQueue(tracksToAdd)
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
                                            CrateType.USER_PLAYLIST, CrateType.LOCAL_PLAYLIST -> if (isOwnPlaylist) {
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
                                                            .onSuccess { updated -> openedCrate = updated }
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
                                        CrateType.USER_PLAYLIST, CrateType.LOCAL_PLAYLIST -> if (isOwnPlaylist) { index, _ ->
                                            val prevTracks = openedCrateTracks
                                            val prevCrate = openedCrate
                                            val nextTracks = prevTracks.toMutableList().also {
                                                if (index in it.indices) it.removeAt(index)
                                            }
                                            openedCrateTracks = nextTracks
                                            openedCrate = prevCrate?.copy(trackCount = nextTracks.size)
                                            scope.launch {
                                                runUiCatching { app.repository.removeTrackFromPlaylist(sheetCrate, index) }
                                                    .onSuccess { updated -> openedCrate = updated }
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
                                        CrateType.USER_PLAYLIST, CrateType.LOCAL_PLAYLIST -> if (isOwnPlaylist) { from, to ->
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
                                    onStartWaveFromCrate = { c -> startWaveFromCrate(c) },
                                    onShareCrateToChat = { c ->
                                        c.toChatAttachment()?.let { shareChatAttachment = it }
                                    },
                                    onRenamePlaylist = if ((sheetCrate.type == CrateType.USER_PLAYLIST || sheetCrate.type == CrateType.LOCAL_PLAYLIST) && isOwnPlaylist) {
                                        ::handleRenamePlaylist
                                    } else {
                                        null
                                    },
                                    onChangePlaylistCover = if ((sheetCrate.type == CrateType.USER_PLAYLIST || sheetCrate.type == CrateType.LOCAL_PLAYLIST) && isOwnPlaylist) {
                                        { target -> launchCoverPicker(target) }
                                    } else {
                                        null
                                    },
                                    onDeletePlaylist = if ((sheetCrate.type == CrateType.USER_PLAYLIST || sheetCrate.type == CrateType.LOCAL_PLAYLIST) && isOwnPlaylist) {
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
                                    onDismiss = { openedCrate = null },
                                )
                            }
                        }
                    }
                }
                val pagerContent: @Composable PagerScope.(Int) -> Unit = { page ->
                    // Keep Player spinning seamlessly across tab drags; start Collection animations once pager settles.
                    val overlaysClear = settingsRevealState.floatValue < 0.999f &&
                        recapRevealState.floatValue < 0.999f &&
                        holidayRecapRevealState.floatValue < 0.999f &&
                        rztRevealState.floatValue < 0.999f
                    val isPageVisible = overlaysClear && when (page) {
                        PlatterTab.PLAYER.ordinal -> pagerState.currentPage == page ||
                            pagerState.isScrollInProgress ||
                            kotlin.math.abs(pagerState.currentPageOffsetFraction) > 0.001f
                        else -> pagerState.currentPage == page && !pagerState.isScrollInProgress
                    }
                    CompositionLocalProvider(
                        LocalPlatterAnimationsActive provides (parentAnimationsActive && isPageVisible),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clipToBounds(),
                        ) {
                            when (PlatterTab.entries[page]) {
                            PlatterTab.PLAYER -> {
                                val desktopVolume by app.playbackController.volumeFlow.collectAsStateWithLifecycle()
                                PlayerScreen(
                                    playerState = playerState,
                                    positionMsFlow = app.playbackController.positionMsFlow,
                                    hapticsEnabled = settings.hapticsEnabled,
                                    tiltLightingEnabled = settings.tiltLightingEnabled,
                                    bpmDiscSpeedEnabled = settings.bpmDiscSpeedEnabled,
                                    likedHeartsBackgroundEnabled = settings.likedHeartsBackgroundEnabled,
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
                                    currentTrackHasComments = currentTrackHasComments,
                                    onToggleLyrics = { showLyrics = !showLyrics },
                                    onRecognizeLyrics = app.playbackController::recognizeCurrentTrackLyrics,
                                    onCancelRecognizeLyrics = app.playbackController::cancelLyricsRecognition,
                                    onEditLyrics = {
                                        val cur = playerState.currentTrack
                                        if (cur != null) lyricsEditorTarget = cur to playerState.lyricsResult
                                    },
                                    onOpenCustomLyrics = {
                                        val cur = playerState.currentTrack
                                        if (cur != null) {
                                            if (cur.id.startsWith("local_")) {
                                                lyricsEditorTarget = cur to playerState.lyricsResult
                                            } else {
                                                customLyricsTarget = cur
                                            }
                                        }
                                    },
                                    onLongPressLyrics = {
                                        playerState.currentTrack?.let { tr ->
                                            fullLyricsModalTrack = tr
                                        }
                                    },
                                    artistAvatarUrl = currentArtistAvatarUrl,
                                    artistAvatarUrls = currentArtistAvatarUrls,
                                    onCycleRepeat = { app.playbackController.cycleRepeatMode() },
                                    onSetRepeatMode = { mode -> app.playbackController.setRepeatMode(mode) },
                                    onShuffleQueue = { app.playbackController.shuffleQueue() },
                                    onReverseQueue = { app.playbackController.reverseQueue() },
                                    onFireworkBurst = { isLike ->
                                        fireworkBurstIsLike = isLike
                                        fireworkBurstEpoch++
                                        if (isLike && holidayUiActive) {
                                            likeBlizzardEpoch++
                                        }
                                    },
                                    roomState = roomState,
                                    friendBadgeCount = friendsState.badgeCount,
                                    onOpenRoom = {
                                        prepareDesktopTransition(DesktopSection.FRIENDS)
                                        showSearch = false
                                        showSettings = false
                                        socialHubInitialTab = if (roomState.isActive) 1 else 0
                                        socialInitialRoute = SocialDrawerRoute.Home
                                        showListeningRoom = true
                                    },
                                    onOpenSearch = {
                                        prepareDesktopTransition(DesktopSection.SEARCH)
                                        openedCrate = null
                                        artistStack = emptyList()
                                        activeAllAlbumsRequest = null
                                        showListeningRoom = false
                                        showSettings = false
                                        showSearch = true
                                    },
                                    audioEnergyProvider = energyProvider,
                                    beatPulseProvider = beatProvider,
                                    rhythmProvider = rhythmProvider,
                                    onTogglePlayPause = { app.playbackController.togglePlayPause() },
                                    onBeginScrub = { app.playbackController.beginPlatterScrub() },
                                    onScrubPosition = { ms -> app.playbackController.updateScrubPosition(ms) },
                                    onEndScrub = { ms -> app.playbackController.endPlatterScrub(ms) },
                                    onScrubVelocity = { vel -> app.playbackController.updateScrubVelocity(vel) },
                                    onCommitLiveSwipeNext = {
                                        val prevIdx = playerState.currentIndex
                                        val prevId = playerState.currentTrack?.id
                                        app.playbackController.commitLiveSwipeNext()
                                        val after = app.playbackController.state.value
                                        if (after.currentIndex != prevIdx || after.currentTrack?.id != prevId) {
                                            pendingSwipeCommitIndex[0] = prevIdx
                                            pendingSwipeCommitTrackId[0] = prevId
                                            pendingSwipeCommitDir[0] = 1
                                            pendingSwipeBgSnap[0] = true
                                            swipeSnapTriggerEpoch++
                                        }
                                        lastAnimatedSwapEpoch = after.recordSwapEpoch
                                    },
                                    onCommitLiveSwipePrev = {
                                        val prevIdx = playerState.currentIndex
                                        val prevId = playerState.currentTrack?.id
                                        app.playbackController.commitLiveSwipePrev()
                                        val after = app.playbackController.state.value
                                        if (after.currentIndex != prevIdx || after.currentTrack?.id != prevId) {
                                            pendingSwipeCommitIndex[0] = prevIdx
                                            pendingSwipeCommitTrackId[0] = prevId
                                            pendingSwipeCommitDir[0] = -1
                                            pendingSwipeBgSnap[0] = true
                                            swipeSnapTriggerEpoch++
                                        }
                                        lastAnimatedSwapEpoch = after.recordSwapEpoch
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
                                    onDismissTrackMenu = { dismissDiscMenu() },
                                    volume = desktopVolume,
                                    onVolumeChange = app.playbackController::setVolume,
                                    onToggleMute = app.playbackController::toggleMute,
                                    onTakeOverRemotePlayback = app.playbackController::takeOverRemotePlayback,
                                    hideTopBarNavDuplicates = isDesktopShell,
                                    hideTopQueueCapsule = showingModalQueueSheet,
                                    landscapeStartInset = if (isDesktopShell) desktopSidebarOffset else 0.dp,
                                    queueOpenFractionProvider = { queueOpenFractionState.floatValue },
                                    isMenuFlipping = activeMenuTrack != null && activeMenuFromDisc,
                                    menuFlipProgressProvider = {
                                        if (activeMenuFromDisc) discMenuFlipProgressState.floatValue else 0f
                                    },
                                    discBackMenuContent = if (activeMenuTrack != null && activeMenuFromDisc) {
                                        { deckSize ->
                                            val liveDiscTrack = playerState.currentTrack ?: activeMenuTrack!!
                                            val discRztState by produceState<RztLookupState>(
                                                initialValue = app.rztClient.peekCached(liveDiscTrack) ?: RztLookupState.Loading,
                                                key1 = liveDiscTrack.id,
                                                key2 = rztRefreshEpoch,
                                            ) {
                                                val cached = app.rztClient.peekCached(liveDiscTrack)
                                                if (cached != null) {
                                                    value = cached
                                                } else {
                                                    value = RztLookupState.Loading
                                                    delay(360L)
                                                    value = app.rztClient.lookupTrack(liveDiscTrack)
                                                }
                                            }
                                            val discSleepTimerState by app.playbackController.sleepTimerFlow.collectAsStateWithLifecycle()
                                            DiscBackTrackMenu(
                                                track = liveDiscTrack,
                                                isLiked = likedTrackIds.contains(liveDiscTrack.id) || liveDiscTrack.isLiked,
                                                isDisliked = liveDiscTrack.isDisliked,
                                                isOffline = offlineIds.contains(liveDiscTrack.id),
                                                flipProgressProvider = { discMenuFlipProgressState.floatValue },
                                                tintColor = playerState.coverPrimaryArgb?.let(::Color) ?: MaterialTheme.colorScheme.primary,
                                                isShuffleEnabled = playerState.isShuffleEnabled,
                                                repeatMode = playerState.repeatMode,
                                                onToggleShuffle = { app.playbackController.toggleShuffle() },
                                                onCycleRepeat = { app.playbackController.cycleRepeatMode() },
                                                onOpenAlbum = { openAlbumForTrack(liveDiscTrack) },
                                                onOpenArtist = { aid, name -> openArtist(aid, name) },
                                                onStartWave = {
                                                    app.playbackController.playWave(
                                                        seeds = listOf("track:${liveDiscTrack.id}"),
                                                        title = "${strings.vibeWavePrefix}${liveDiscTrack.title}",
                                                    )
                                                },
                                                onToggleLike = { app.playbackController.toggleLikeTrack(liveDiscTrack) },
                                                onToggleDislike = {
                                                    if (playerState.currentTrack?.id == liveDiscTrack.id) {
                                                        app.playbackController.toggleDislikeCurrent()
                                                    } else {
                                                        scope.launch {
                                                            runUiCatching { app.repository.toggleDislike(liveDiscTrack) }
                                                        }
                                                    }
                                                },
                                                onDownload = {
                                                    app.offlineManager.enqueueTrack(liveDiscTrack)
                                                },
                                                onAddToPlaylist = { addToPlaylistTrack = liveDiscTrack },
                                                onPlayNext = { app.playbackController.playNext(liveDiscTrack) },
                                                onAddToQueue = {
                                                    app.playbackController.addToQueue(liveDiscTrack)
                                                },
                                                canEnqueueInRoom = !roomState.isActive || (
                                                    roomState.canEnqueueTracks && RoomSyncRules.isSupportedTrack(liveDiscTrack)
                                                ),
                                                canEditQueue = roomState.canEditQueue,
                                                playbackLocked = changeSourceLocked,
                                                onOpenDetails = { statsTrack = liveDiscTrack },
                                                rztState = discRztState,
                                                onOpenRzt = { activeRztTrack = liveDiscTrack },
                                                onToggleLyrics = { showLyrics = !showLyrics },
                                                onOpenFullLyrics = { fullLyricsModalTrack = liveDiscTrack },
                                                onOpenCustomLyrics = {
                                                    if (liveDiscTrack.id.startsWith("local_")) {
                                                        val init = if (playerState.currentTrack?.id == liveDiscTrack.id) playerState.lyricsResult else LyricsResult.Unavailable
                                                        lyricsEditorTarget = liveDiscTrack to init
                                                    } else {
                                                        customLyricsTarget = liveDiscTrack
                                                    }
                                                },
                                                sleepTimerState = discSleepTimerState,
                                                onSetSleepTimerMinutes = { minutes ->
                                                    app.playbackController.setSleepTimerMinutes(minutes)
                                                },
                                                onSetSleepTimerEndOfTrack = {
                                                    app.playbackController.setSleepTimerEndOfTrack()
                                                },
                                                onCancelSleepTimer = {
                                                    app.playbackController.cancelSleepTimer()
                                                },
                                                onOpenShareSheet = {
                                                    dismissDiscMenu()
                                                    songShareCardTarget = liveDiscTrack
                                                },
                                                commentsCount = friendsState.trackCommentsByTrackId[liveDiscTrack.id].orEmpty().size,
                                                onOpenComments = if (!liveDiscTrack.id.startsWith("local_") && isAuthenticated) {
                                                    {
                                                        dismissDiscMenu()
                                                        commentsSheetTrack = liveDiscTrack
                                                    }
                                                } else {
                                                    null
                                                },
                                                onScrubFlipDelta = { dragAmount ->
                                                    lastDiscScrubNanos = System.nanoTime()
                                                    discMenuFlipJob?.cancel()
                                                    discMenuFlipJob = null
                                                    discMenuScrubbing = true
                                                    val next = (discMenuFlipProgressState.floatValue - dragAmount / 240f).coerceIn(0f, 1f)
                                                    discMenuFlipProgressState.floatValue = next
                                                },
                                                onScrubFlipEnd = { vyPxPerSec ->
                                                    if (!discMenuScrubbing && discMenuFlipJob?.isActive == true) {
                                                        return@DiscBackTrackMenu
                                                    }
                                                    discMenuScrubbing = false
                                                    val target = resolveDiscFlipSettleTarget(discMenuFlipProgressState.floatValue, vyPxPerSec)
                                                    settleDiscFlipTo(
                                                        target = target,
                                                        dismissOnEnd = target == 0f,
                                                        durationMs = if (target == 0f) 320 else 260,
                                                    )
                                                },
                                                onDismiss = { dismissDiscMenu() },
                                                modifier = Modifier
                                                    .size(deckSize * 0.96f)
                                                    .zIndex(9f),
                                            )
                                        }
                                    } else {
                                        null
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
                                PlatterHolidayTopGarland(
                                    enabled = holidayUiActive && !showRecap && !showHolidayRecap && !showSettings,
                                    isDark = deckColors.isDark,
                                    isLandscape = isLandscape,
                                    statusTopDp = statusTop,
                                    animationsActive = LocalPlatterAnimationsActive.current &&
                                        activeRztTrack == null,
                                    isPlaying = playerState.isPlaying,
                                    rhythmProvider = rhythmProvider,
                                    modifier = Modifier.align(Alignment.TopCenter).zIndex(10f),
                                )
                                if (openedCrate != null && openedCrateHostPage == PlatterTab.PLAYER.ordinal) {
                                    renderOpenedCrateSheet(PlatterTab.PLAYER.ordinal)
                                }
                            }

                            PlatterTab.COLLECTION -> {
                            val collectionRootOccluded = artistRevealState.floatValue >= 0.999f
                            Box(modifier = Modifier.fillMaxSize()) {
                            CompositionLocalProvider(
                                LocalPlatterAnimationsActive provides (parentAnimationsActive && isPageVisible && !collectionRootOccluded),
                            ) {
                            Box(
                                modifier = (if (collectionRootOccluded) {
                                    Modifier
                                        .fillMaxSize()
                                        .then(desktopStartInsetMod)
                                        .drawWithContent {}
                                        .clearAndSetSemantics { invisibleToUser() }
                                } else {
                                    Modifier.fillMaxSize().then(desktopStartInsetMod)
                                }).graphicsLayer {
                                    val topProgress = artistRevealState.floatValue
                                    if (topProgress > 0.001f) {
                                        if (isDesktopShell) {
                                            translationX = 0f
                                            translationY = -size.height * topProgress
                                        } else {
                                            translationX = -size.width * topProgress
                                            translationY = 0f
                                        }
                                    }
                                    scaleX = 1f
                                    scaleY = 1f
                                },
                            ) {
                            val topMoods = remember(listeningStats.trackStats, statsTracksById, playStatsPeriod, resolvedTrackMood, moodCacheVersion) {
                                val cachedMoods = app.repository.snapshotCachedGroqMoods()
                                val counts = listeningStats.trackStats.mapValues { (_, st) -> st.countFor(playStatsPeriod) }
                                com.platter.music.domain.model.computeTopMoods(statsTracksById, counts, cachedMoods, limit = 10)
                            }
                            CollectionScreen(
                                crates = crates,
                                listState = collectionListState,
                                likedAlbumIds = likedAlbumIds,
                                listeningStats = listeningStats,
                                statsTracksById = statsTracksById,
                                topMoods = topMoods,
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
                                hapticsEnabled = settings.hapticsEnabled,
                                onLongPressTrack = ::handleLongPressTrack,
                                onDragTracksToQueueStart = handleDragTracksToQueueStart,
                                onDragTracksToQueueMove = handleDragTracksToQueueMove,
                                onDragTracksToQueueEnd = handleDragTracksToQueueEnd,
                                onDragTracksToQueueCancel = handleDragTracksToQueueCancel,
                                onOpenAlbumById = ::openAlbumById,
                                onOpenLocalDevice = ::openLocalDeviceCrate,
                                onOpenSettings = { showSettings = true },
                                onOpenSearch = {
                                    openedCrate = null
                                    artistStack = emptyList()
                                    activeAllAlbumsRequest = null
                                    showSearch = true
                                },
                                onOpenRecap = { openRecap() },
                                onOpenArtist = ::openArtist,
                                onPlayMyWave = {
                                    if (playerState.activeCrate?.type == CrateType.MY_WAVE) {
                                        app.playbackController.togglePlayPause()
                                    } else {
                                        app.playbackController.playWave()
                                        scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) }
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
                                            .onFailure { err ->
                                                snackbarHostState.showSnackbar(err.localizedMessage ?: strings.playlistCreateFailedMsg())
                                            }
                                    }
                                },
                                onCreateLocalPlaylist = { title ->
                                    scope.launch {
                                        runUiCatching { app.repository.createLocalPlaylist(title) }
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
                                onSharePlaylist = { target ->
                                    target.toChatAttachment()?.let { shareChatAttachment = it }
                                },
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
                                topScrollOverlay = if (holidayUiActive && !showRecap && !showHolidayRecap && !showSettings) {
                                    { scrollOffsetPxProvider ->
                                        PlatterHolidayTopGarland(
                                            enabled = true,
                                            isDark = deckColors.isDark,
                                            isLandscape = isLandscape,
                                            statusTopDp = statusTop,
                                            animationsActive = LocalPlatterAnimationsActive.current &&
                                                !showSearch &&
                                                openedArtistId == null &&
                                                activeRztTrack == null &&
                                                !isSocialSettled,
                                            isPlaying = playerState.isPlaying,
                                            rhythmProvider = rhythmProvider,
                                            scrollOffsetPxProvider = scrollOffsetPxProvider,
                                            modifier = Modifier.zIndex(10f),
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                            }
                            }
                            HolidaySnowDepthSlot(
                                plane = 1,
                                zIndex = 1.5f,
                                ownerPage = PlatterTab.COLLECTION.ordinal,
                            )
                            HolidaySnowDepthSlot(
                                plane = 2,
                                zIndex = 2.5f,
                                ownerPage = PlatterTab.COLLECTION.ordinal,
                            )
                            PlatterLayeredOverlayHost(
                                target = openedArtistId?.let { it to openedArtistName },
                                style = if (isDesktopShell) PlatterOverlayStyle.VERTICAL_SLIDE else PlatterOverlayStyle.CARD_PUSH_RIGHT,
                                swipeToDismiss = !uiActions.isDesktop,
                                verticalEnterSign = -1,
                                verticalExitSign = 1,
                                dimBehind = false,
                                onProgressChanged = { artistRevealState.floatValue = it },
                                onDismissRequest = ::popArtist,
                                modifier = Modifier.fillMaxSize().then(desktopStartInsetMod).zIndex(12f),
                            ) { (activeArtistId, activeArtistName), triggerDismiss ->
                                key(activeArtistId) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(top = desktopTitleBarInset)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = {},
                                            ),
                                    ) {
                                        ArtistScreen(
                                            artistName = activeArtistName,
                                            pageData = artistPageData,
                                            fallbackArtistId = activeArtistId,
                                            tracks = artistTracks,
                                            isLoading = isArtistLoading,
                                            errorMessage = artistErrorMessage,
                                            onRetry = { openArtist(activeArtistId, activeArtistName, pushToStack = false) },
                                            isLoadingMore = isArtistLoadingMore,
                                            hasMoreTracks = artistHasMore,
                                            activeTrackId = playerState.currentTrack?.id,
                                            likedTrackIds = likedTrackIds,
                                            likedAlbumIds = likedAlbumIds,
                                            offlineTrackIds = offlineIds,
                                            isArtistLiked = likedArtistIds.contains(activeArtistId),
                                            personalTopTrackIds = personalTopTrackIds,
                                            playStatsPeriod = playStatsPeriod,
                                            listeningStats = listeningStats,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            audioEnergyProvider = energyProvider,
                                            beatPulseProvider = beatProvider,
                                            onCyclePlayStatsPeriod = cycleStatsPeriod,
                                            onOpenTrackStats = { statsTrack = it },
                                            onBack = triggerDismiss,
                                            backEnabled = openedArtistId != null && isCollectionTabActive,
                                            onPlayTrack = { idx, list ->
                                                val artistCrate = Crate(
                                                    id = "art_$activeArtistId",
                                                    type = CrateType.ARTIST,
                                                    title = artistPageData?.name ?: activeArtistName,
                                                    ownerUid = activeArtistId,
                                                    trackCount = list.size,
                                                )
                                                app.playbackController.playCrate(artistCrate, list, idx)
                                            },
                                            onStartWaveByArtist = { aid, name ->
                                                app.playbackController.playWave(
                                                    seeds = listOf("artist:$aid"),
                                                    title = "${strings.vibeWavePrefix}$name",
                                                )
                                                scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) }
                                            },
                                            onToggleLikeArtist = {
                                                val aid = artistPageData?.artistId ?: activeArtistId
                                                val name = artistPageData?.name ?: activeArtistName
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
                            if (openedCrate != null && openedCrateHostPage == PlatterTab.COLLECTION.ordinal) {
                                renderOpenedCrateSheet(PlatterTab.COLLECTION.ordinal)
                            }
                            }
                        }
                        }
                        }
                    }
                }
                val pullDensity = LocalDensity.current
                val friendsPullThresholdPx = remember(pullDensity) { with(pullDensity) { 28.dp.toPx() } }
                val friendsPullMaxPx = remember(pullDensity) { with(pullDensity) { 96.dp.toPx() } }
                val friendsPullMinFlingPx = remember(pullDensity) { with(pullDensity) { 10.dp.toPx() } }
                var friendsPullPx by remember { mutableFloatStateOf(0f) }
                var friendsPullTriggeredHaptic by remember { mutableStateOf(false) }
                val friendsPullAnimPx by animateFloatAsState(
                    targetValue = friendsPullPx,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                    label = "friendsPullOffset",
                )
                val pullEnabled = !uiActions.isDesktop &&
                    pagerState.currentPage == PlatterTab.PLAYER.ordinal &&
                    !showSearch &&
                    !showSettings &&
                    !showRecap &&
                    !showHolidayRecap &&
                    !showQueueSheet &&
                    !showListeningRoom &&
                    openedCrate == null &&
                    openedArtistId == null &&
                    activeMenuTrack == null &&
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
                                friendsPullPx = (friendsPullPx + available.x * 0.72f).coerceAtMost(friendsPullMaxPx)
                                if (!friendsPullTriggeredHaptic && friendsPullPx >= friendsPullThresholdPx) {
                                    friendsPullTriggeredHaptic = true
                                    latestUiActions.triggerHaptic(PlatterHaptic.TICK)
                                    friendsPullPx = 0f
                                    socialHubInitialTab = 0
                                    socialInitialRoute = SocialDrawerRoute.Home
                                    showListeningRoom = true
                                }
                                return Offset(available.x, 0f)
                            }
                            return Offset.Zero
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            if (friendsPullPx > 0f) {
                                val shouldOpen = latestPullEnabled && (
                                    friendsPullPx >= friendsPullThresholdPx ||
                                        (friendsPullPx > friendsPullMinFlingPx && available.x > 380f)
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
                        .then(if (!uiActions.isDesktop) Modifier.nestedScroll(friendsPullConnection) else Modifier),
                ) {
                    if (isLandscape) {
                        VerticalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            userScrollEnabled = !uiActions.isDesktop && !isSearchScreenVisible,
                            flingBehavior = PagerDefaults.flingBehavior(
                                state = pagerState,
                                snapAnimationSpec = PlatterMotion.PagerSnapSpring,
                            ),
                            modifier = Modifier.fillMaxSize(),
                            pageContent = pagerContent,
                        )
                    } else {
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            userScrollEnabled = !isSearchScreenVisible,
                            flingBehavior = PagerDefaults.flingBehavior(
                                state = pagerState,
                                snapAnimationSpec = PlatterMotion.PagerSnapSpring,
                            ),
                            modifier = Modifier.fillMaxSize(),
                            pageContent = pagerContent,
                        )
                    }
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdropSource(
                    contentBackdrop,
                    enabled = needsContentBackdrop,
                    minRecordIntervalMs = 48L,
                    minRecordIntervalMsProvider = {
                        when {
                            isSocialSettled -> if (playerState.isPlaying) 64L else 4_000L
                            isCollectionTabActive && openedArtistId != null && !showListeningRoom && !showWaveTuner && shareChatAttachment == null -> 4_000L
                            showListeningRoom -> if (playerState.isPlaying) 320L else 4_000L
                            showQueueSheet -> if (playerState.isPlaying ||
                                schemeBlendProgress.value < 0.999f ||
                                bgIntensityState.value in 0.002f..0.998f
                            ) 64L else 250L
                            playerState.isPlaying ||
                                pagerState.isScrollInProgress ||
                                showWaveTuner ||
                                shareChatAttachment != null ||
                                isSearchScreenVisible ||
                                openedCrate != null ||
                                kotlin.math.abs(discSwipeFractionState.floatValue) > 0.001f ||
                                schemeBlendProgress.value < 0.999f -> 64L
                            else -> 4_000L
                        }
                    },
                ),
        ) {
            val searchCoveredBySubpage = openedArtistId != null || openedCrate != null || activeAllAlbumsRequest != null
            val effectiveSearchReveal = if (searchCoveredBySubpage) 0f else searchRevealState.floatValue
            val mainAreaOccluded = recapRevealState.floatValue >= 0.999f ||
                holidayRecapRevealState.floatValue >= 0.999f ||
                rztRevealState.floatValue >= 0.999f
            val socialOccluded = socialRevealState.floatValue >= 0.999f ||
                settingsRevealState.floatValue >= 0.999f ||
                effectiveSearchReveal >= 0.999f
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
            val latestCoverPrimaryTarget by rememberUpdatedState(coverPrimaryTarget)
            val latestCoverSecondaryTarget by rememberUpdatedState(coverSecondaryTarget)
            val latestPlayerCurrentIndex by rememberUpdatedState(playerState.currentIndex)
            val latestPlayerTrackId by rememberUpdatedState(playerState.currentTrack?.id)
            LaunchedEffect(bgBackdrop, bgBackdropSize) {
                if (bgBackdropSize.width <= 1 || bgBackdropSize.height <= 1) return@LaunchedEffect
                var first = true
                snapshotFlow {
                    val phase = resolveSwipeTransitionPhase(
                        rawFrac = discSwipeFractionState.floatValue,
                        pendingSnap = pendingSwipeBgSnap[0],
                        pendingCommitDir = pendingSwipeCommitDir[0],
                        hasCommittedTrackChanged = latestPlayerCurrentIndex != pendingSwipeCommitIndex[0] ||
                            latestPlayerTrackId != pendingSwipeCommitTrackId[0],
                    )
                    val rawFrac = phase.effectiveRawFrac
                    val live = latestLiveAccentEvaluator()
                    val intensity = bgIntensityState.value
                    val accentFrac = if (latestCoverAccentEnabled) rawFrac else 0f
                    val curTop = if (phase.useTargetValues) latestCoverPrimaryTarget else bgTopColorAnim.value
                    val curMid = if (phase.useTargetValues) latestCoverSecondaryTarget else bgMidColorAnim.value
                    val curUrl = latestCurAmbientUrl
                    val prevUrl = latestPrevAmbientUrl
                    val nextUrl = latestNextAmbientUrl
                    val baseAlpha = 0.42f + (0.44f - 0.42f) * live.darkMix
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
                        topColor = lerpSwipeBgColor(curTop, accentFrac, latestNextPrimaryArgb, latestPrevPrimaryArgb),
                        midColor = lerpSwipeBgColor(curMid, accentFrac, latestNextSecondaryArgb, latestPrevSecondaryArgb),
                        intensity = intensity,
                        backgroundColor = live.background,
                        darkMix = live.darkMix,
                        isDark = live.darkMix >= 0.5f,
                        baseIsDark = latestBaseIsDark,
                        coverImage = curImg,
                        coverAlpha = primaryAlpha,
                        overlayCoverImage = overlayImg,
                        overlayCoverAlpha = overlayAlpha,
                        topGradAlpha = 0.56f + (0.66f - 0.56f) * live.darkMix,
                        midGradAlpha = 0.36f + (0.42f - 0.36f) * live.darkMix,
                        lowGradAlpha = 0.16f + (0.16f - 0.16f) * live.darkMix,
                        hasTrackBackdrop = latestHasTrackBackdrop,
                    )
                }
                    .distinctUntilChanged()
                    .conflate()
                    .collect { snap ->
                        if (!first) {
                            delay(16L)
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
            LaunchedEffect(
                playerState.currentTrack?.id,
                curAmbientUrl,
                deckColors.isDark,
                playerState.recordSwapEpoch,
                playerState.coverPrimaryArgb,
                playerState.coverSecondaryArgb,
                playerState.coverWhiteness,
            ) {
                bgBackdrop.lastRecordNanos = 0L
                discBackdrop.lastRecordNanos = 0L
                contentBackdrop.lastRecordNanos = 0L
                if (discBackdropActiveRef[0]) discEffectFrameTick++
            }
            // Live full-bleed ambient artwork & cover palette gradient recorded into bgBackdrop
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { bgBackdropSize = it }
                    .liquidGlassBackdropSource(
                        bgBackdrop,
                        enabled = !showRecap && !showHolidayRecap && activeRztTrack == null,
                        minRecordIntervalMs = 24L,
                        minRecordIntervalMsProvider = {
                            if (kotlin.math.abs(discSwipeFractionState.floatValue) > 0.001f ||
                                schemeBlendProgress.value < 0.999f ||
                                bgIntensityState.value in 0.002f..0.998f
                            ) {
                                24L
                            } else {
                                4_000L
                            }
                        },
                    )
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
                                        onSuccess = {
                                            ambientCoverImages[url] = it.result.image
                                            bgBackdrop.lastRecordNanos = 0L
                                            discBackdrop.lastRecordNanos = 0L
                                            contentBackdrop.lastRecordNanos = 0L
                                            if (discBackdropActiveRef[0]) discEffectFrameTick++
                                        },
                                        onError = { ambientCoverImages.remove(url) },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                scaleX = 1.18f
                                                scaleY = 1.18f
                                                val darkMix = stableLiveAccentProvider().darkMix
                                                val base = (0.42f + (0.44f - 0.42f) * darkMix) * bgIntensityState.value
                                                val phase = resolveSwipeTransitionPhase(
                                                    rawFrac = discSwipeFractionState.floatValue,
                                                    pendingSnap = pendingSwipeBgSnap[0],
                                                    pendingCommitDir = pendingSwipeCommitDir[0],
                                                    hasCommittedTrackChanged = playerState.currentIndex != pendingSwipeCommitIndex[0] ||
                                                        playerState.currentTrack?.id != pendingSwipeCommitTrackId[0],
                                                )
                                                val rawFrac = phase.effectiveRawFrac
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
                                        val phase = resolveSwipeTransitionPhase(
                                            rawFrac = discSwipeFractionState.floatValue,
                                            pendingSnap = pendingSwipeBgSnap[0],
                                            pendingCommitDir = pendingSwipeCommitDir[0],
                                            hasCommittedTrackChanged = playerState.currentIndex != pendingSwipeCommitIndex[0] ||
                                                playerState.currentTrack?.id != pendingSwipeCommitTrackId[0],
                                        )
                                        val frac = if (settings.coverAccentEnabled) phase.effectiveRawFrac else 0f
                                        val curTop = if (phase.useTargetValues) coverPrimaryTarget else bgTopColorAnim.value
                                        val curMid = if (phase.useTargetValues) coverSecondaryTarget else bgMidColorAnim.value
                                        val currentTop = lerpSwipeBgColor(curTop, frac, playerState.nextCoverPrimaryArgb, playerState.prevCoverPrimaryArgb)
                                        val currentMid = lerpSwipeBgColor(curMid, frac, playerState.nextCoverSecondaryArgb, playerState.prevCoverSecondaryArgb)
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
                            val phase = resolveSwipeTransitionPhase(
                                rawFrac = discSwipeFractionState.floatValue,
                                pendingSnap = pendingSwipeBgSnap[0],
                                pendingCommitDir = pendingSwipeCommitDir[0],
                                hasCommittedTrackChanged = playerState.currentIndex != pendingSwipeCommitIndex[0] ||
                                    playerState.currentTrack?.id != pendingSwipeCommitTrackId[0],
                            )
                            val frac = if (settings.coverAccentEnabled) phase.effectiveRawFrac else 0f
                            val curTop = if (phase.useTargetValues) coverPrimaryTarget else bgTopColorAnim.value
                            val curMid = if (phase.useTargetValues) coverSecondaryTarget else bgMidColorAnim.value
                            val currentTop = lerpSwipeBgColor(curTop, frac, playerState.nextCoverPrimaryArgb, playerState.prevCoverPrimaryArgb)
                            val currentMid = lerpSwipeBgColor(curMid, frac, playerState.nextCoverSecondaryArgb, playerState.prevCoverSecondaryArgb)
                            val intensity = bgIntensityState.value
                            val topA = (0.56f + (0.66f - 0.56f) * live.darkMix) * intensity
                            val midA = (0.36f + (0.42f - 0.36f) * live.darkMix) * intensity
                            val lowA = (0.16f + (0.16f - 0.16f) * live.darkMix) * intensity
                            val bottomFadeA = 0.60f + 0.22f * live.darkMix
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.00f to currentTop.copy(alpha = topA),
                                    0.38f to currentMid.copy(alpha = midA),
                                    0.76f to currentMid.copy(alpha = lowA),
                                    1.00f to live.background.copy(alpha = bottomFadeA),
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
            val discLyricsOccluded = showLyrics && !isLandscape && !activeMenuFromDisc && isPlayerVisibleInPager
            val needsDiscBackdrop by remember(
                settings.moderateGlassEnabled,
                mainAreaOccluded,
                socialOccluded,
                isPlayerVisibleInPager,
                discLyricsOccluded,
            ) {
                derivedStateOf {
                    !settings.moderateGlassEnabled &&
                        !mainAreaOccluded &&
                        !socialOccluded &&
                        isPlayerVisibleInPager &&
                        !discLyricsOccluded
                }
            }
            discBackdropActiveRef[0] = needsDiscBackdrop
            val needsFullRhythm = showHolidayRecap || (
                LocalPlatterAnimationsActive.current &&
                    !mainAreaOccluded &&
                    !socialOccluded &&
                    !showWaveTuner &&
                    !showListeningRoom &&
                    isPlayerVisibleInPager &&
                    !discLyricsOccluded &&
                    !showRecap &&
                    activeRztTrack == null
                )
            val needsRhythmAnalysis = showHolidayRecap || (
                LocalPlatterAnimationsActive.current &&
                    !mainAreaOccluded &&
                    !socialOccluded &&
                    !showRecap &&
                    activeRztTrack == null
                )
            LaunchedEffect(needsFullRhythm, needsRhythmAnalysis) {
                app.scrubAudioBuffer.fullRhythmEnabled = needsFullRhythm
                app.scrubAudioBuffer.rhythmAnalysisEnabled = needsRhythmAnalysis
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(
                        discBackdrop,
                        enabled = needsDiscBackdrop,
                        minRecordIntervalMs = 24L,
                        minRecordIntervalMsProvider = {
                            when {
                                kotlin.math.abs(discSwipeFractionState.floatValue) > 0.001f ||
                                    schemeBlendProgress.value < 0.999f ||
                                    (System.nanoTime() - lastDiscEffectNanos[0]) < 250_000_000L -> 24L
                                playerState.isPlaying -> 64L
                                else -> 4_000L
                            }
                        },
                    )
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
                    onFrameTick = {
                        lastDiscEffectNanos[0] = System.nanoTime()
                        if (discBackdropActiveRef[0]) discEffectFrameTick++
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                IncomingReactionBackgroundOverlay(
                    state = incomingReactionState,
                    modifier = Modifier.fillMaxSize(),
                )
                if (hasTrackBackdrop && !mainAreaOccluded && !showRecap && !showHolidayRecap && activeRztTrack == null) {
                    val auroraFallbackPrimary = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary
                    val auroraFallbackSecondary = playerState.coverSecondaryArgb?.let(::Color) ?: colorScheme.secondary
                    LivingLightAuroraBackground(
                        isPlaying = playerState.isPlaying,
                        rhythmProvider = rhythmProvider,
                        originPxProvider = discOriginPxProvider,
                        primaryColor = auroraFallbackPrimary,
                        secondaryColor = auroraFallbackSecondary,
                        primaryColorProvider = {
                            val phase = resolveSwipeTransitionPhase(
                                rawFrac = discSwipeFractionState.floatValue,
                                pendingSnap = pendingSwipeBgSnap[0],
                                pendingCommitDir = pendingSwipeCommitDir[0],
                                hasCommittedTrackChanged = playerState.currentIndex != pendingSwipeCommitIndex[0] ||
                                    playerState.currentTrack?.id != pendingSwipeCommitTrackId[0],
                            )
                            val frac = if (settings.coverAccentEnabled) phase.effectiveRawFrac else 0f
                            val curTop = if (phase.useTargetValues) coverPrimaryTarget else bgTopColorAnim.value
                            lerpSwipeBgColor(curTop, frac, playerState.nextCoverPrimaryArgb, playerState.prevCoverPrimaryArgb)
                        },
                        secondaryColorProvider = {
                            val phase = resolveSwipeTransitionPhase(
                                rawFrac = discSwipeFractionState.floatValue,
                                pendingSnap = pendingSwipeBgSnap[0],
                                pendingCommitDir = pendingSwipeCommitDir[0],
                                hasCommittedTrackChanged = playerState.currentIndex != pendingSwipeCommitIndex[0] ||
                                    playerState.currentTrack?.id != pendingSwipeCommitTrackId[0],
                            )
                            val frac = if (settings.coverAccentEnabled) phase.effectiveRawFrac else 0f
                            val curMid = if (phase.useTargetValues) coverSecondaryTarget else bgMidColorAnim.value
                            lerpSwipeBgColor(curMid, frac, playerState.nextCoverSecondaryArgb, playerState.prevCoverSecondaryArgb)
                        },
                        isDark = deckColors.isDark,
                        coverWhiteness = playerState.coverWhiteness,
                        intensityMultiplier = if (discLyricsOccluded && isPlayerVisibleInPager) 0.45f else 1f,
                        onFrameTick = {
                            if (discBackdropActiveRef[0]) discEffectFrameTick++
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            if (hasTrackBackdrop && settings.moodBackgroundEffectsEnabled && !holidayUiActive && !showRecap && !showHolidayRecap && !mainAreaOccluded) {
                MoodBackdropLayer(modifier = Modifier.fillMaxSize())
            }

            PlatterHolidayAmbientLayers(
                enabled = holidayUiActive && !showRecap && !showHolidayRecap && !mainAreaOccluded,
                isDark = deckColors.isDark,
                isLandscape = isLandscape,
                animationsActive = LocalPlatterAnimationsActive.current && !mainAreaOccluded,
                isPlaying = playerState.isPlaying,
                rhythmProvider = rhythmProvider,
                likeBlizzardEpoch = likeBlizzardEpoch,
                discOriginPxProvider = discOriginPxProvider,
            )

            Box(
                modifier = (if (mainAreaOccluded || socialOccluded) {
                    Modifier
                        .fillMaxSize()
                        .drawWithContent {}
                        .clearAndSetSemantics { invisibleToUser() }
                } else {
                    Modifier.fillMaxSize()
                }).graphicsLayer {
                    if (isDesktopShell) {
                        val socialP = socialOverlayProgress.value
                        val settingsP = settingsRevealState.floatValue
                        val searchP = effectiveSearchReveal
                        val overlayP = maxOf(socialP, settingsP, searchP)
                        val mainDir = when {
                            settingsP >= socialP && settingsP >= searchP -> if (showSettings) settingsEnterSign.intValue else -settingsExitSign.intValue
                            socialP >= searchP -> if (showListeningRoom) socialEnterSign.intValue else -socialExitSign.intValue
                            else -> if (showSearch) searchEnterSign.intValue else -searchExitSign.intValue
                        }
                        translationX = 0f
                        translationY = size.height * overlayP * mainDir
                    } else {
                        val leftPushP = maxOf(socialOverlayProgress.value, settingsRevealState.floatValue)
                        val rightPushP = maxOf(effectiveSearchReveal, rztRevealState.floatValue)
                        translationX = size.width * (leftPushP - rightPushP)
                        translationY = 0f
                    }
                    scaleX = 1f
                    scaleY = 1f
                },
            ) {
                if (isDesktopShell) {
                    mainPagerArea(
                        Modifier
                            .fillMaxSize()
                            .padding(top = desktopTitleBarInset),
                    )
                } else if (isLandscape) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        LandscapeNavRail(
                            selectedTabIndex = pagerState.currentPage,
                            isSearchActive = isSearchScreenVisible,
                            glassTint = navGlassTint,
                            showLyrics = showLyrics,
                            repeatMode = playerState.repeatMode,
                            isShuffleEnabled = playerState.isShuffleEnabled,
                            isReverseOrderEnabled = playerState.isReverseOrderEnabled,
                            hasCurrentTrack = playerState.currentTrack != null,
                            currentTrackHasComments = currentTrackHasComments,
                            controlsLocked = playbackLocked,
                            hapticsEnabled = settings.hapticsEnabled,
                            onSelectTab = navigateToTab,
                            onToggleLyrics = { showLyrics = !showLyrics },
                            onLongPressLyrics = {
                                playerState.currentTrack?.let { tr ->
                                    fullLyricsModalTrack = tr
                                }
                            },
                            onOpenTrackMenu = { playerState.currentTrack?.let(::handleLongPressTrack) },
                            onCycleRepeat = { app.playbackController.cycleRepeatMode() },
                            onSetRepeatMode = { mode -> app.playbackController.setRepeatMode(mode) },
                            onShuffleQueue = { app.playbackController.shuffleQueue() },
                            onReverseQueue = { app.playbackController.reverseQueue() },
                        )
                        mainPagerArea(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(top = desktopTitleBarInset),
                        )
                    }
                } else {
                    mainPagerArea(Modifier.fillMaxSize().padding(top = desktopTitleBarInset))
                }
            }

            // Hoisted Search overlay opens directly right-to-left over Player or Collection with a blurred ambient backdrop.
            val searchBackEnabled = showSearch && !searchCoveredBySubpage && overlaysClearForSearch
            PlatformBackHandler(enabled = searchBackEnabled) { showSearch = false }
            PlatterLayeredOverlayHost(
                target = if (showSearch) Unit else null,
                style = if (isDesktopShell) PlatterOverlayStyle.VERTICAL_SLIDE else PlatterOverlayStyle.CARD_PUSH_RIGHT,
                swipeToDismiss = searchBackEnabled && !uiActions.isDesktop,
                verticalEnterSign = searchEnterSign.intValue,
                verticalExitSign = searchExitSign.intValue,
                dimBehind = false,
                onProgressChanged = { searchRevealState.floatValue = it },
                onDismissRequest = {
                    if (isDesktopShell) {
                        prepareDesktopTransition(
                            if (pagerState.currentPage == PlatterTab.COLLECTION.ordinal) DesktopSection.COLLECTION
                            else DesktopSection.PLAYER,
                        )
                    }
                    showSearch = false
                },
                modifier = Modifier
                    .fillMaxSize()
                    .then(desktopStartInsetMod)
                    .then(
                        if (searchCoveredBySubpage) {
                            Modifier.layout { _, _ -> layout(0, 0) {} }
                        } else {
                            Modifier
                        },
                    )
                    .zIndex(if (searchCoveredBySubpage) -1f else 24f),
            ) { _, triggerDismiss ->
                Box(
                    modifier = (if (searchCoveredBySubpage) {
                        Modifier
                            .fillMaxSize()
                            .drawWithContent {}
                            .clearAndSetSemantics { invisibleToUser() }
                    } else {
                        Modifier.fillMaxSize()
                    }).clickable(
                        enabled = !searchCoveredBySubpage,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                ) {
                    Box(modifier = Modifier.fillMaxSize().padding(top = desktopTitleBarInset)) {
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
                        onClose = triggerDismiss,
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
            }

            // Fullscreen Settings Page overlay slides left-to-right on mobile, vertically on desktop
            PlatterLayeredOverlayHost(
                target = if (showSettings) Unit else null,
                style = if (isDesktopShell) PlatterOverlayStyle.VERTICAL_SLIDE else PlatterOverlayStyle.CARD_PUSH_LEFT,
                swipeToDismiss = !uiActions.isDesktop,
                verticalEnterSign = settingsEnterSign.intValue,
                verticalExitSign = settingsExitSign.intValue,
                dimBehind = false,
                onProgressChanged = { settingsRevealState.floatValue = it },
                onDismissRequest = {
                    if (isDesktopShell) {
                        prepareDesktopTransition(
                            if (pagerState.currentPage == PlatterTab.COLLECTION.ordinal) DesktopSection.COLLECTION
                            else DesktopSection.PLAYER,
                        )
                    }
                    showSettings = false
                },
                modifier = Modifier
                    .fillMaxSize()
                    .then(desktopStartInsetMod)
                    .zIndex(28f),
            ) { _, triggerDismiss ->
                PlatterSettingsOverlay(
                    app = app,
                    uiActions = uiActions,
                    settings = settings,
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
                    isSettled = settingsRevealState.floatValue >= 0.999f,
                    onDismiss = triggerDismiss,
                    onOpenRecap = {
                        showSettings = false
                        openRecap()
                    },
                    onToggleHolidayTheme = { app.preferences.setHolidayThemeEnabled(it) },
                    onToggleMoodEffects = { app.preferences.setMoodBackgroundEffectsEnabled(it) },
                    onToggleLikedHeartsBackground = { app.preferences.setLikedHeartsBackgroundEnabled(it) },
                    onOpenHolidayRecap = {
                        showSettings = false
                        recapPeriod = PlayStatsPeriod.YEAR
                        showHolidayRecap = true
                    },
                    onReplayHolidayBlizzard = {
                        showSettings = false
                        triggerHolidayBlizzard(Offset(0.5f, 0.45f))
                    },
                    onLoggedOut = {
                        dismissAllOverlays()
                        authError = null
                        isAuthenticated = false
                    },
                )
            }

        }

        if (isDesktopShell && !showRecap && !showHolidayRecap && activeRztTrack == null) {
            if (desktopSidebarExpanded) {
                PlatformBackHandler(enabled = true) { desktopSidebarExpanded = false }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(30f)
                        .background(Color.Black.copy(alpha = if (deckColors.isDark) 0.24f else 0.10f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { desktopSidebarExpanded = false },
                        ),
                )
            }
            DesktopSidebar(
                expanded = desktopSidebarExpanded,
                selectedTabIndex = pagerState.currentPage,
                isSearchActive = isSearchScreenVisible,
                activeSection = currentDesktopSection,
                startInset = cutoutStartInset,
                friendBadgeCount = friendsState.badgeCount,
                glassTint = navGlassTint,
                onToggleExpanded = { desktopSidebarExpanded = !desktopSidebarExpanded },
                onSelectTab = { idx ->
                    desktopSidebarExpanded = false
                    val next = if (idx == PlatterTab.COLLECTION.ordinal) DesktopSection.COLLECTION else DesktopSection.PLAYER
                    prepareDesktopTransition(next)
                    showSearch = false
                    showListeningRoom = false
                    showSettings = false
                    navigateToTab(idx)
                },
                onOpenSearch = {
                    desktopSidebarExpanded = false
                    prepareDesktopTransition(DesktopSection.SEARCH)
                    openedCrate = null
                    artistStack = emptyList()
                    activeAllAlbumsRequest = null
                    showListeningRoom = false
                    showSettings = false
                    showSearch = true
                },
                onOpenSocial = {
                    desktopSidebarExpanded = false
                    prepareDesktopTransition(DesktopSection.FRIENDS)
                    showSearch = false
                    showSettings = false
                    socialHubInitialTab = if (roomState.isActive) 1 else 0
                    socialInitialRoute = SocialDrawerRoute.Home
                    showListeningRoom = true
                },
                onOpenSettings = {
                    desktopSidebarExpanded = false
                    prepareDesktopTransition(DesktopSection.SETTINGS)
                    showSearch = false
                    showListeningRoom = false
                    showSettings = true
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .zIndex(31f),
            )
        }

        activeAllAlbumsRequest?.let { req ->
            AllAlbumsSheet(
                albums = req.albums,
                likedAlbumIds = req.likedAlbumIds,
                title = req.title,
                audioEnergyProvider = energyProvider,
                backEnabled = true,
                onSelectAlbum = { album ->
                    activeAllAlbumsRequest = null
                    req.onSelectAlbum(album)
                },
                onDismiss = { activeAllAlbumsRequest = null },
                modifier = Modifier.zIndex(32f),
            )
        }

        activeTopStatsRequest?.let { req ->
            Box(modifier = Modifier.fillMaxSize().zIndex(32f)) {
                when (req) {
                    TopStatsOverlayRequest.Artists -> AllTopArtistsSheet(
                        snapshot = listeningStats,
                        onOpenArtist = ::openArtist,
                        onDismiss = { activeTopStatsRequest = null },
                    )
                    is TopStatsOverlayRequest.Tracks -> AllTopTracksSheet(
                        snapshot = listeningStats,
                        period = req.period,
                        tracksById = req.tracksById,
                        personalTopTrackIds = personalTopTrackIds,
                        hapticsEnabled = settings.hapticsEnabled,
                        onPlayTrack = { tr, list -> playStatsTrackList(tr, list, strings.topTracksTitle) },
                        onLongPressTrack = ::handleLongPressTrack,
                        onDragTracksToQueueStart = handleDragTracksToQueueStart,
                        onDragTracksToQueueMove = handleDragTracksToQueueMove,
                        onDragTracksToQueueEnd = handleDragTracksToQueueEnd,
                        onDragTracksToQueueCancel = handleDragTracksToQueueCancel,
                        onDismiss = { activeTopStatsRequest = null },
                    )
                    is TopStatsOverlayRequest.Albums -> AllTopAlbumsSheet(
                        snapshot = listeningStats,
                        period = req.period,
                        tracksByAlbumId = req.tracksByAlbumId,
                        savedAlbumsById = req.savedAlbumsById,
                        onOpenAlbum = ::openAlbumById,
                        onDismiss = { activeTopStatsRequest = null },
                    )
                    is TopStatsOverlayRequest.Moods -> com.platter.music.ui.components.AllMoodStatsSheet(
                        moods = req.moods,
                        period = req.period,
                        personalTopTrackIds = personalTopTrackIds,
                        offlineTrackIds = offlineIds,
                        hapticsEnabled = settings.hapticsEnabled,
                        onPlayTrack = { tr, list ->
                            activeTopStatsRequest = null
                            playStatsTrackList(tr, list, strings.topMoodTitle)
                        },
                        onLongPressTrack = ::handleLongPressTrack,
                        onDragTracksToQueueStart = handleDragTracksToQueueStart,
                        onDragTracksToQueueMove = handleDragTracksToQueueMove,
                        onDragTracksToQueueEnd = handleDragTracksToQueueEnd,
                        onDragTracksToQueueCancel = handleDragTracksToQueueCancel,
                        onDismiss = { activeTopStatsRequest = null },
                    )
                }
            }
        }

        PlatterRecapOverlaysHost(
            showHolidayRecap = showHolidayRecap,
            showRecap = showRecap,
            currentRecap = currentRecap,
            recapPeriod = recapPeriod,
            isRecapLoading = isRecapLoading,
            recapErrorMessage = recapErrorMessage,
            playerState = playerState,
            personalTopTrackIds = personalTopTrackIds,
            audioEnergyProvider = energyProvider,
            rhythmProvider = rhythmProvider,
            statusTop = statusTop,
            app = app,
            onPlayStatsTrackList = { track, all, label -> playStatsTrackList(track, all, label) },
            onOpenArtist = { aid, name -> openArtist(aid, name, pushToStack = true) },
            onOpenAlbum = ::openAlbumById,
            onOpenDetailedRecap = { period -> openRecap(period) },
            onSelectRecapPeriod = { recapPeriod = it },
            onRetryRecap = { recapReloadTick++ },
            onNavigateToPlayer = { scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) } },
            onDismissHolidayRecap = { showHolidayRecap = false },
            onDismissRecap = { showRecap = false },
            onHolidayRecapProgressChanged = { holidayRecapRevealState.floatValue = it },
            onRecapProgressChanged = { recapRevealState.floatValue = it },
        )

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
                coverTint = bgTopColorAnim.value,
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
        }

        // Floating Bottom Navigation Island (Portrait) remains visible when Queue opens
        if (bottomNavBaseEligible) {
            PortraitBottomNavIsland(
                pagerState = pagerState,
                showingQueueSheet = showingQueueSheet,
                useLiveContentBackdrop = navNeedsContentBackdrop,
                revealProvider = { 1f },
                isSearchActive = isSearchScreenVisible,
                hasCurrentTrack = playerState.currentTrack != null,
                showLyrics = showLyrics,
                repeatMode = playerState.repeatMode,
                isShuffleEnabled = playerState.isShuffleEnabled,
                isReverseOrderEnabled = playerState.isReverseOrderEnabled,
                playbackLocked = playbackLocked,
                hapticsEnabled = settings.hapticsEnabled,
                glassTint = navGlassTint,
                currentTrackHasComments = currentTrackHasComments,
                onOpenTrackMenu = { playerState.currentTrack?.let(::handleLongPressTrack) },
                onToggleLyrics = {
                    val next = !showLyrics
                    if (next) showQueueSheet = false
                    showLyrics = next
                },
                onLongPressLyrics = {
                    playerState.currentTrack?.let { tr ->
                        fullLyricsModalTrack = tr
                    }
                },
                onSelectTab = navigateToTab,
                onCycleRepeat = { app.playbackController.cycleRepeatMode() },
                onSetRepeatMode = { mode -> app.playbackController.setRepeatMode(mode) },
                onShuffleQueue = { app.playbackController.shuffleQueue() },
                onReverseQueue = { app.playbackController.reverseQueue() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer {
                        val w = rootBoundsWidthRef.value.takeIf { it > 0f } ?: size.width
                        val searchCovered = openedArtistId != null || openedCrate != null || activeAllAlbumsRequest != null
                        val effSearch = if (searchCovered) 0f else searchRevealState.floatValue
                        val leftPushP = maxOf(socialOverlayProgress.value, settingsRevealState.floatValue)
                        val rightPushP = maxOf(effSearch, rztRevealState.floatValue)
                        translationX = w * (leftPushP - rightPushP)
                    },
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
                .padding(start = if (isDesktopShell) desktopSidebarOffset else 0.dp)
                .navigationBarsPadding()
                .offset { IntOffset(0, -floatingBottomOffsetAnim.value.roundToPx()) }
                .onGloballyPositioned { coords ->
                    miniPlayerBoundsRef.value = if (showFloatingMiniPlayer || showDragDropDock) coords.boundsInRoot() else null
                }
                .zIndex(if (draggedEnqueueTracks.isNotEmpty()) 62f else 20f),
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
            // Clip mini-player to its resting slot above bottom nav and block touches while exiting.
            Box(
                modifier = Modifier
                    .clipToBounds()
                    .then(
                        if (!showFloatingMiniPlayer) {
                            Modifier.pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).consume()
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
            AnimatedVisibility(
                visible = showFloatingMiniPlayer,
                enter = fadeIn(tween(110)) + slideInVertically(
                    animationSpec = tween(130, easing = FastOutSlowInEasing),
                ) { it },
                exit = fadeOut(tween(90)) + slideOutVertically(
                    animationSpec = tween(110, easing = FastOutSlowInEasing),
                ) { it },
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
                        showQueueSheet = false
                        showSearch = false
                        scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) }
                    },
                    onToggleLike = { app.playbackController.toggleLikeCurrent() },
                    onToggleDislike = { app.playbackController.toggleDislikeCurrent() },
                    onFireworkBurst = { isLike ->
                        fireworkBurstIsLike = isLike
                        fireworkBurstEpoch++
                        if (isLike && holidayUiActive) {
                            likeBlizzardEpoch++
                        }
                    },
                    onSeekToMs = { ms -> app.playbackController.seekToMs(ms) },
                    onPrev = { app.playbackController.skipPrevious() },
                    onTogglePlayPause = { app.playbackController.togglePlayPause() },
                    onNext = { app.playbackController.skipNext() },
                )
            }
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

        HolidaySnowPlaneFullCanvas(
            plane = 3,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(39f),
        )

        PlatterWaveAndToastHost(
            showWaveTuner = showWaveTuner,
            waveTuning = playerState.waveTuning,
            wavePresets = wavePresets,
            waveCapsuleBounds = waveCapsuleBoundsRef.value,
            waveOpenFractionState = waveOpenFractionState,
            incomingReactionState = incomingReactionState,
            showFallbackParticles = settings.moderateGlassEnabled ||
                openedCrate != null ||
                showSettings ||
                showRecap ||
                showHolidayRecap ||
                activeRztTrack != null ||
                showingModalQueueSheet ||
                showListeningRoom ||
                pagerState.currentPage != PlatterTab.PLAYER.ordinal,
            myWaveTitle = strings.myWaveTitle,
            wavePresetSavedMsg = strings.wavePresetSavedMsg,
            onSavePreset = { name, tuning ->
                scope.launch {
                    runUiCatching { app.repository.saveWavePreset(name, tuning) }
                }
            },
            onDeletePreset = { presetId -> scope.launch { app.repository.deleteWavePreset(presetId) } },
            onApplyWave = { tuning ->
                showSearch = false
                app.playbackController.playWave(listOf("user:onyourwave"), strings.myWaveTitle, tuning)
                scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) }
            },
            onDismissWaveTuner = {
                waveOpenFractionState.floatValue = 0f
                showWaveTuner = false
            },
        )

        PlatterLayeredOverlayHost(
            target = if (showListeningRoom) Unit else null,
            style = if (isDesktopShell) PlatterOverlayStyle.VERTICAL_SLIDE else PlatterOverlayStyle.PAGER_SLIDE_LEFT,
            swipeToDismiss = socialCanSwipeDismiss && !uiActions.isDesktop,
            verticalEnterSign = socialEnterSign.intValue,
            verticalExitSign = socialExitSign.intValue,
            dimBehind = false,
            onProgressChanged = { socialRevealState.floatValue = it },
            externalProgress = socialOverlayProgress,
            onDismissRequest = {
                if (isDesktopShell) {
                    prepareDesktopTransition(
                        if (pagerState.currentPage == PlatterTab.COLLECTION.ordinal) DesktopSection.COLLECTION
                        else DesktopSection.PLAYER,
                    )
                }
                socialDrawerSettled = false
                showListeningRoom = false
                socialInitialRoute = SocialDrawerRoute.Home
                app.friendsController.closeChat()
                roomPrefillCode = null
                friendPrefillCode = null
            },
            modifier = Modifier
                .fillMaxSize()
                .then(desktopStartInsetMod)
                .zIndex(27f),
        ) { _, triggerDismiss ->
            Box(modifier = Modifier.fillMaxSize().padding(top = desktopTitleBarInset)) {
            PlatterSocialHubHost(
                    app = app,
                    friendsState = friendsState,
                    roomState = roomState,
                    playerState = playerState,
                    crates = crates,
                    accountUid = settings.accountInfo?.uid,
                    avatarUrl = settings.accountInfo?.avatarUrl,
                    initialTab = socialHubInitialTab,
                    initialRoute = socialInitialRoute,
                    routeEpoch = socialRouteEpoch,
                    prefilledFriendCode = friendPrefillCode,
                    prefilledRoomJoinCode = roomPrefillCode,
                    glassTint = navGlassTint,
                    snackbarHostState = snackbarHostState,
                    onPlayFriendTracks = { track, list, title -> playFriendTracks(track, list, title) },
                    onOpenArtist = ::openArtist,
                    onOpenCrate = ::openCrate,
                    onOpenAlbumById = ::openAlbumById,
                    onOpenTrackComments = { tr -> commentsSheetTrack = tr },
                    hapticsEnabled = settings.hapticsEnabled,
                    onLongPressTrack = ::handleLongPressTrack,
                    onDragTracksToQueueStart = handleDragTracksToQueueStart,
                    onDragTracksToQueueMove = handleDragTracksToQueueMove,
                    onDragTracksToQueueEnd = handleDragTracksToQueueEnd,
                    onDragTracksToQueueCancel = handleDragTracksToQueueCancel,
                    onNavigateToPlayer = { scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) } },
                    onSettledChanged = { settled ->
                        if (settled && !socialDrawerSettled) {
                            contentBackdrop.lastRecordNanos = 0L
                        }
                        socialDrawerSettled = settled
                    },
                    onHomeRouteChanged = { onHome -> socialCanSwipeDismiss = onHome },
                    onDismiss = triggerDismiss,
                )
            PlatterHolidayTopGarland(
                enabled = holidayUiActive && !showRecap && !showHolidayRecap && !showSettings,
                isDark = deckColors.isDark,
                isLandscape = isLandscape,
                statusTopDp = statusTop,
                animationsActive = LocalPlatterAnimationsActive.current,
                isPlaying = playerState.isPlaying,
                rhythmProvider = rhythmProvider,
                modifier = Modifier.align(Alignment.TopCenter).zIndex(32f),
            )
            }
        }

        PlatterHolidayBlizzardGate(
            blizzardActive = blizzardActive,
            blizzardProgressProvider = { blizzardProgress.value },
            blizzardTapOrigin = blizzardTapOrigin,
            isDark = deckColors.isDark,
            waitingForFirstTapBlizzard = waitingForFirstTapBlizzard,
            onTriggerBlizzard = ::triggerHolidayBlizzard,
        )

        activeRepeatMenuRequest?.let { req ->
            RepeatHoldOverlayHost(
                request = req,
                onDismiss = { activeRepeatMenuRequest = null },
                modifier = Modifier.zIndex(40f),
            )
        }

        activeArtistPickerRequest?.let { req ->
            ArtistPickerOverlayHost(
                request = req,
                resolveCachedAvatar = { id ->
                    app.repository.getKnownArtistAvatarUrl(id, 200)
                        ?: latestCrates.firstOrNull { it.type == CrateType.ARTIST && it.ownerUid == id }?.coverUrl(200)
                        ?: formatYandexCoverUrl(
                            latestListeningStats.topArtists.firstOrNull { it.artistId == id }?.coverUri,
                            200,
                        )
                },
                fetchArtistAvatar = { id ->
                    app.repository.getArtistAvatar(id)?.let { raw -> formatYandexCoverUrl(raw, 200) }
                },
                onDismiss = { activeArtistPickerRequest = null },
                modifier = Modifier.zIndex(41f),
            )
        }

        activeMenuTrack?.takeIf { !activeMenuFromDisc }?.let { menuTrack ->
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
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) }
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
                    scope.launch { pagerState.animateScrollToPage(PlatterTab.PLAYER.ordinal, animationSpec = PlatterMotion.PagerSnapSpring) }
                },
                onToggleLike = { app.playbackController.toggleLikeTrack(liveMenuTrack) },
                onDownload = {
                    app.offlineManager.enqueueTrack(liveMenuTrack)
                },
                onAddToPlaylist = { addToPlaylistTrack = liveMenuTrack },
                onPlayNext = {
                    app.playbackController.playNext(liveMenuTrack)
                },
                onAddToQueue = {
                    app.playbackController.addToQueue(liveMenuTrack)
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
                sleepTimerState = app.playbackController.sleepTimerFlow.collectAsStateWithLifecycle().value,
                onSetSleepTimerMinutes = { minutes ->
                    app.playbackController.setSleepTimerMinutes(minutes)
                },
                onSetSleepTimerEndOfTrack = {
                    app.playbackController.setSleepTimerEndOfTrack()
                },
                onCancelSleepTimer = {
                    app.playbackController.cancelSleepTimer()
                },
                onShareTrackToFriend = { target -> shareChatAttachment = target.toChatAttachment() },
                onOpenShareSheet = {
                    activeMenuTrack = null
                    activeMenuFromDisc = false
                    discMenuFlipProgressState.floatValue = 0f
                    activeMenuRemoveAction = null
                    songShareCardTarget = liveMenuTrack
                },
                commentsCount = friendsState.trackCommentsByTrackId[liveMenuTrack.id].orEmpty().size,
                onOpenComments = if (!liveMenuTrack.id.startsWith("local_") && isAuthenticated) {
                    { commentsSheetTrack = liveMenuTrack }
                } else {
                    null
                },
                onOpenCustomLyrics = {
                    if (liveMenuTrack.id.startsWith("local_")) {
                        val init = if (playerState.currentTrack?.id == liveMenuTrack.id) playerState.lyricsResult else LyricsResult.Unavailable
                        lyricsEditorTarget = liveMenuTrack to init
                    } else {
                        customLyricsTarget = liveMenuTrack
                    }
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

        PlatterLayeredOverlayHost(
            target = activeRztTrack,
            style = PlatterOverlayStyle.CARD_PUSH_RIGHT,
            swipeToDismiss = true,
            dimBehind = false,
            onProgressChanged = { rztRevealState.floatValue = it },
            onDismissRequest = { activeRztTrack = null },
            modifier = Modifier.fillMaxSize().zIndex(45f),
        ) { rztTarget, triggerDismiss ->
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
                onDismiss = triggerDismiss,
                modifier = Modifier.fillMaxSize(),
            )
        }

        fullLyricsModalTrack?.let { target ->
            var modalReloadSeq by remember(target.id) { mutableIntStateOf(0) }
            val isCurrent = playerState.currentTrack?.id == target.id
            var fetchedLyrics by remember(target.id) { mutableStateOf<LyricsResult>(LyricsResult.Unavailable) }
            var isModalLoading by remember(target.id) { mutableStateOf(false) }
            LaunchedEffect(target.id, modalReloadSeq, isCurrent) {
                if (!isCurrent || modalReloadSeq > 0) {
                    isModalLoading = true
                    fetchedLyrics = runUiCatching { app.repository.fetchLyrics(target.id) }
                        .getOrDefault(LyricsResult.Unavailable)
                    isModalLoading = false
                }
            }
            val displayLyrics = if (isCurrent && modalReloadSeq == 0) playerState.lyricsResult else fetchedLyrics
            val displayLoading = if (isCurrent && modalReloadSeq == 0) playerState.isLyricsLoading else isModalLoading
            Box(modifier = Modifier.fillMaxSize().zIndex(34f)) {
                TrackLyricsModal(
                    track = target,
                    lyricsResult = displayLyrics,
                    isLoading = displayLoading,
                    onRetry = { modalReloadSeq++ },
                    onDismiss = { fullLyricsModalTrack = null },
                )
            }
        }

        songShareCardTarget?.let { target ->
            val isCurrent = playerState.currentTrack?.id == target.id
            var fetchedLyrics by remember(target.id) { mutableStateOf<LyricsResult>(LyricsResult.Unavailable) }
            LaunchedEffect(target.id, isCurrent) {
                if (!isCurrent && !target.id.startsWith("local_")) {
                    fetchedLyrics = runUiCatching { app.repository.fetchLyrics(target.id) }
                        .getOrDefault(LyricsResult.Unavailable)
                }
            }
            val cardLyrics = if (isCurrent) playerState.lyricsResult else fetchedLyrics
            Box(modifier = Modifier.fillMaxSize().zIndex(44f)) {
                LyricsShareSheet(
                    track = target,
                    lyricsResult = cardLyrics,
                    initialMode = ShareCardMode.SONG,
                    onDismiss = { songShareCardTarget = null },
                )
            }
        }

        PlatterTrackCommentsOverlays(
            app = app,
            friendsState = friendsState,
            myUid = settings.accountInfo?.uid,
            commentsSheetTrack = commentsSheetTrack,
            isLoadingTrackComments = isLoadingTrackComments,
            snackbarHostState = snackbarHostState,
            onDismissCommentsSheet = { commentsSheetTrack = null },
        )
            }

    fun commitPlaylistAdd(playlist: Crate, targetTrack: Track) {
        scope.launch {
            runUiCatching { app.repository.addTrackToPlaylist(playlist, targetTrack) }
                .onSuccess { updatedCrate ->
                    if (openedCrate?.id == updatedCrate.id) {
                        openedCrate = updatedCrate
                        openedCrateTracks = app.repository.getCachedCrateTracks(updatedCrate)
                    }
                }
                .onFailure { err ->
                    snackbarHostState.showSnackbar(err.localizedMessage ?: strings.addTrackFailedMsg)
                }
        }
    }

    PlatterLayeredOverlayHost(
        target = customLyricsTarget,
        style = PlatterOverlayStyle.ISLAND_RISE,
        swipeToDismiss = false,
        dimBehind = false,
        onDismissRequest = { customLyricsTarget = null },
        modifier = Modifier.fillMaxSize().zIndex(52f),
    ) { target, _ ->
        var entries by remember(target.id) { mutableStateOf<List<CustomLyricsEntryDto>>(emptyList()) }
        var isLoading by remember(target.id) { mutableStateOf(true) }
        var errorMsg by remember(target.id) { mutableStateOf<String?>(null) }
        var selectedId by remember(target.id) { mutableStateOf<Long?>(null) }
        LaunchedEffect(target.id) {
            isLoading = true
            errorMsg = null
            runUiCatching { app.repository.listCustomLyrics(target.id) }
                .onSuccess { resp ->
                    entries = resp.entries
                    selectedId = resp.selectedEntryId
                }
                .onFailure { err ->
                    errorMsg = err.localizedMessage ?: err.message ?: "Failed to load Custom Lyrics"
                }
            isLoading = false
        }
        val curLyrics = if (playerState.currentTrack?.id == target.id) playerState.lyricsResult else LyricsResult.Unavailable
        val hasOverride = selectedId != null || when (curLyrics) {
            is LyricsResult.Synced -> curLyrics.sourceKind == LyricsSourceKind.PERSONAL || curLyrics.sourceKind == LyricsSourceKind.CUSTOM
            is LyricsResult.Plain -> curLyrics.sourceKind == LyricsSourceKind.PERSONAL || curLyrics.sourceKind == LyricsSourceKind.CUSTOM
            LyricsResult.Unavailable -> false
        }
        CustomLyricsSheet(
            track = target,
            entries = entries,
            isLoading = isLoading,
            errorMessage = errorMsg,
            hasOverride = hasOverride,
            onApplyEntry = { entry ->
                scope.launch {
                    runUiCatching { app.repository.applyCustomLyrics(target, entry) }
                        .onSuccess { applied ->
                            app.playbackController.applyLyricsLocally(target.id, applied)
                        }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to apply lyrics")
                        }
                }
            },
            onForkEntry = { baseLyrics ->
                customLyricsTarget = null
                lyricsEditorTarget = target to baseLyrics
            },
            onVoteEntry = { entryId, vote ->
                scope.launch {
                    runUiCatching { app.repository.voteCustomLyrics(entryId, vote) }
                        .onSuccess { resp ->
                            entries = entries.map { e ->
                                if (e.id == resp.entryId) {
                                    e.copy(
                                        upvotes = resp.upvotes,
                                        downvotes = resp.downvotes,
                                        score = resp.score,
                                        myVote = resp.myVote,
                                    )
                                } else e
                            }.sortedWith(compareByDescending<CustomLyricsEntryDto> { it.score }.thenByDescending { it.upvotes })
                        }
                }
            },
            onDeleteEntry = { entryId ->
                scope.launch {
                    runUiCatching { app.repository.deleteCustomLyrics(target.id, entryId) }
                        .onSuccess {
                            entries = entries.filterNot { it.id == entryId }
                            if (selectedId == entryId) {
                                selectedId = null
                                app.playbackController.refreshCurrentTrackLyrics()
                            }
                        }
                }
            },
            onWriteOwn = {
                customLyricsTarget = null
                lyricsEditorTarget = target to curLyrics
            },
            onResetToOriginal = {
                scope.launch {
                    runUiCatching { app.repository.resetCustomOrPersonalLyrics(target) }
                        .onSuccess { reset ->
                            app.playbackController.applyLyricsLocally(target.id, reset)
                        }
                }
            },
            onDismiss = { customLyricsTarget = null },
        )
    }

    PlatterLayeredOverlayHost(
        target = lyricsEditorTarget,
        style = PlatterOverlayStyle.ISLAND_RISE,
        swipeToDismiss = false,
        dimBehind = false,
        onDismissRequest = { lyricsEditorTarget = null },
        modifier = Modifier.fillMaxSize().zIndex(54f),
    ) { (target, initialLyrics), _ ->
        LyricsEditorSheet(
            track = target,
            initialLyrics = initialLyrics,
            isPlaying = playerState.isPlaying,
            positionMsFlow = app.playbackController.positionMsFlow,
            onTogglePlayPause = { app.playbackController.togglePlayPause() },
            onSaveMine = { isSynced, lines, fullText ->
                scope.launch {
                    runUiCatching { app.repository.savePersonalLyrics(target, isSynced, lines, fullText) }
                        .onSuccess { saved ->
                            app.playbackController.applyLyricsLocally(target.id, saved)
                            lyricsEditorTarget = null
                        }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to save lyrics")
                        }
                }
            },
            onSaveAndPublish = if (!target.id.startsWith("local_")) {
                { isSynced, lines, fullText, note ->
                    scope.launch {
                        runUiCatching {
                            val saved = app.repository.savePersonalLyrics(target, isSynced, lines, fullText)
                            app.playbackController.applyLyricsLocally(target.id, saved)
                            app.repository.publishCustomLyrics(target, isSynced, lines, fullText, note)
                        }.onSuccess {
                            lyricsEditorTarget = null
                        }.onFailure { err ->
                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to publish lyrics")
                        }
                    }
                }
            } else null,
            onResetToOriginal = {
                scope.launch {
                    runUiCatching { app.repository.resetCustomOrPersonalLyrics(target) }
                        .onSuccess { reset ->
                            app.playbackController.applyLyricsLocally(target.id, reset)
                        }
                }
            },
            onDismiss = { lyricsEditorTarget = null },
        )
    }

    addToPlaylistTrack?.let { targetTrack ->
        val eligiblePlaylists = remember(crates) {
            crates.filter {
                it.type == CrateType.USER_PLAYLIST || it.type == CrateType.LOCAL_PLAYLIST
            }
        }
        AddToPlaylistDialog(
            track = targetTrack,
            playlists = eligiblePlaylists,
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
            onCreateLocalPlaylist = { title ->
                addToPlaylistTrack = null
                scope.launch {
                    runUiCatching {
                        val created = runCatching { app.repository.createPlaylist(title) }
                            .getOrElse { app.repository.createLocalPlaylist(title) }
                        app.repository.addTrackToPlaylist(created, targetTrack)
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.localizedMessage ?: strings.playlistCreateFailedMsg())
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
                if (att.id.startsWith("up_")) {
                    base
                } else {
                    val url = if (!att.albumId.isNullOrBlank()) {
                        "https://music.yandex.ru/album/${att.albumId}/track/${att.id}"
                    } else {
                        "https://music.yandex.ru/track/${att.id}"
                    }
                    "$base\n$url"
                }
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
                        .onFailure { err -> snackbarHostState.showSnackbar(err.localizedMessage ?: strings.syncFailedMsg) }
                }
            },
            onSystemShare = {
                val opened = uiActions.shareText(strings.shareTrackChooserTitle, shareText)
                if (!opened && uiActions.isDesktop) {
                    scope.launch { snackbarHostState.showSnackbar(shareText.lineSequence().firstOrNull() ?: strings.shareAction) }
                }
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
        val updateShape = RoundedCornerShape(28.dp)
        val noteLines = remember(update.releaseNotes) {
            update.releaseNotes.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
        }
        Dialog(
            onDismissRequest = { if (!isDownloadingUpdate) availableUpdate = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 420.dp)
                    .liquidGlassSurface(
                        shape = updateShape,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary.copy(alpha = 0.10f),
                        strong = true,
                    ),
                shape = updateShape,
                color = modalGlassContainerColor(deckColors.isDark, moderateGlass = settings.moderateGlassEnabled).copy(alpha = 0.92f),
                border = BorderStroke(0.9.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.52f)),
                shadowElevation = 22.dp,
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(colorScheme.primary.copy(alpha = 0.20f))
                                .border(0.8.dp, colorScheme.primary.copy(alpha = 0.38f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = strings.updateAvailableMsg(update.tagName),
                                color = colorScheme.onSurface,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Platter ${update.tagName}",
                                color = colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    if (noteLines.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = if (deckColors.isDark) 0.06f else 0.42f),
                            border = BorderStroke(0.7.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.12f else 0.45f)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                noteLines.forEach { rawLine ->
                                    val isHeading = rawLine.startsWith("#")
                                    val cleanLine = rawLine.trimStart('#', '-', '*', '•', ' ')
                                    if (cleanLine.isNotEmpty()) {
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            if (!isHeading) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(top = 7.dp)
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(colorScheme.primary.copy(alpha = 0.85f)),
                                                )
                                            }
                                            Text(
                                                text = cleanLine,
                                                fontSize = if (isHeading) 12.5.sp else 13.sp,
                                                lineHeight = 18.sp,
                                                fontWeight = if (isHeading) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (isHeading) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (isDownloadingUpdate) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { updateDownloadProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = colorScheme.primary,
                                trackColor = Color.White.copy(alpha = 0.14f),
                            )
                            Text(
                                text = strings.updateDownloadingPctMsg((updateDownloadProgress * 100).toInt()),
                                fontSize = 12.sp,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isDownloadingUpdate) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .clickable { availableUpdate = null },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.16f)),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = strings.later,
                                        color = colorScheme.onSurfaceVariant,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !isDownloadingUpdate) {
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
                            shape = CircleShape,
                            color = colorScheme.primary.copy(alpha = if (isDownloadingUpdate) 0.45f else 0.90f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (isDownloadingUpdate) strings.downloadingProgress else strings.update,
                                    color = colorScheme.onPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    statsTrack?.let { t ->
        val detailedAnalytics by produceState<TrackDetailedAnalytics?>(
            initialValue = null,
            key1 = t.id,
            key2 = listeningStats,
        ) {
            value = withContext(Dispatchers.Default) {
                val evs = app.repository.loadPlayEventsForTrack(t.id)
                ListeningRecapCalculator.computeTrackDetails(t, listeningStats, evs)
            }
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
}

@Composable
private fun PlatterHolidayTopGarland(
    enabled: Boolean,
    isDark: Boolean,
    isLandscape: Boolean,
    statusTopDp: Dp,
    animationsActive: Boolean,
    isPlaying: Boolean,
    rhythmProvider: () -> AudioRhythmSnapshot,
    scrollOffsetPxProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    if (!enabled) return
    HolidayTopGarlandOverlay(
        isDark = isDark,
        isLandscape = isLandscape,
        statusTopDp = statusTopDp,
        animationsActive = animationsActive,
        isPlaying = isPlaying,
        rhythmProvider = rhythmProvider,
        scrollOffsetPxProvider = scrollOffsetPxProvider,
        modifier = modifier,
    )
}

@Composable
private fun PlatterHolidayAmbientLayers(
    enabled: Boolean,
    isDark: Boolean,
    isLandscape: Boolean,
    animationsActive: Boolean,
    isPlaying: Boolean,
    rhythmProvider: () -> com.platter.music.playback.AudioRhythmSnapshot,
    likeBlizzardEpoch: Int,
    discOriginPxProvider: () -> Offset,
) {
    if (!enabled) return
    HolidayProductionBackdropLayer(
        isDark = isDark,
        animationsActive = animationsActive,
        showCornerOrbs = false,
        modifier = Modifier.fillMaxSize(),
    )
    HolidaySnowPlaneFullCanvas(
        plane = 0,
        includeBackdropOrbs = true,
        modifier = Modifier.fillMaxSize(),
    )
    HolidayLikeBlizzardOverlay(
        burstEpoch = likeBlizzardEpoch,
        originPxProvider = discOriginPxProvider,
        isDark = isDark,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun PlatterHolidayBlizzardGate(
    blizzardActive: Boolean,
    blizzardProgressProvider: () -> Float,
    blizzardTapOrigin: Offset,
    isDark: Boolean,
    waitingForFirstTapBlizzard: Boolean,
    onTriggerBlizzard: (Offset) -> Unit,
) {
    if (blizzardActive) {
        HolidayBlizzardTransitionOverlay(
            progressProvider = blizzardProgressProvider,
            originNorm = blizzardTapOrigin,
            isDark = isDark,
            timeSecProvider = { blizzardProgressProvider() * 4.2f },
            modifier = Modifier.fillMaxSize().zIndex(60f),
        )
    }

    if (waitingForFirstTapBlizzard) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(65f)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(pass = PointerEventPass.Initial)
                        down.consume()
                        val norm = Offset(
                            (down.position.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f),
                            (down.position.y / size.height.coerceAtLeast(1)).coerceIn(0.05f, 0.95f),
                        )
                        onTriggerBlizzard(norm)
                    }
                },
        )
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
private fun PlatterWaveAndToastHost(
    showWaveTuner: Boolean,
    waveTuning: com.platter.music.domain.model.WaveTuning,
    wavePresets: List<WavePreset>,
    waveCapsuleBounds: androidx.compose.ui.geometry.Rect?,
    waveOpenFractionState: MutableFloatState,
    incomingReactionState: IncomingReactionState,
    showFallbackParticles: Boolean,
    myWaveTitle: String,
    wavePresetSavedMsg: String,
    onSavePreset: (String, com.platter.music.domain.model.WaveTuning) -> Unit,
    onDeletePreset: (String) -> Unit,
    onApplyWave: (com.platter.music.domain.model.WaveTuning) -> Unit,
    onDismissWaveTuner: () -> Unit,
) {
    if (showWaveTuner) {
        WaveTunerSheet(
            currentTuning = waveTuning,
            presets = wavePresets,
            anchorCapsuleBounds = waveCapsuleBounds,
            onOpenProgressChanged = { frac -> waveOpenFractionState.floatValue = frac },
            onSavePreset = onSavePreset,
            onDeletePreset = onDeletePreset,
            onApply = onApplyWave,
            onDismiss = onDismissWaveTuner,
            modifier = Modifier.zIndex(30f),
        )
    }

    IncomingReactionToastOverlay(
        state = incomingReactionState,
        showFallbackParticles = showFallbackParticles,
        modifier = Modifier.zIndex(22f),
    )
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
internal data class ResolvedSwipePhase(
    val effectiveRawFrac: Float,
    val useTargetValues: Boolean,
)

internal fun resolveSwipeTransitionPhase(
    rawFrac: Float,
    pendingSnap: Boolean,
    pendingCommitDir: Int,
    hasCommittedTrackChanged: Boolean,
): ResolvedSwipePhase {
    if (!pendingSnap) return ResolvedSwipePhase(rawFrac, useTargetValues = false)
    if (hasCommittedTrackChanged) return ResolvedSwipePhase(rawFrac, useTargetValues = true)
    val mapped = when {
        pendingCommitDir > 0 -> (rawFrac - 1f).coerceIn(-1f, 0f)
        pendingCommitDir < 0 -> (rawFrac + 1f).coerceIn(0f, 1f)
        else -> rawFrac
    }
    return ResolvedSwipePhase(mapped, useTargetValues = false)
}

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
    val topA = (if (baseIsDark) 0.66f else 0.56f) * intensity
    val midA = (if (baseIsDark) 0.42f else 0.36f) * intensity
    val lowA = (if (baseIsDark) 0.16f else 0.16f) * intensity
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
    baseColorScheme: ColorScheme,
    hasTrackBackdrop: Boolean,
    primaryArgb: Int?,
    secondaryArgb: Int?,
): Pair<ColorScheme, Boolean> = remember(
    coverAccentEnabled,
    baseColorScheme,
    hasTrackBackdrop,
    primaryArgb,
    secondaryArgb,
) {
    val accent = if (coverAccentEnabled) primaryArgb?.let(::Color) else null
    val secondary = if (coverAccentEnabled) secondaryArgb?.let(::Color) else null
    resolveTrackScheme(
        baseScheme = baseColorScheme,
        baseIsDark = true,
        primaryTarget = accent ?: baseColorScheme.primary,
        secondaryTarget = secondary ?: baseColorScheme.secondaryContainer,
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
    isSettled: Boolean = true,
    onDismiss: () -> Unit,
    onOpenRecap: () -> Unit,
    onToggleHolidayTheme: (Boolean) -> Unit,
    onToggleMoodEffects: (Boolean) -> Unit,
    onToggleLikedHeartsBackground: (Boolean) -> Unit,
    onOpenHolidayRecap: () -> Unit,
    onReplayHolidayBlizzard: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val scope = rememberCoroutineScope()

    PlatformBackHandler(onBack = onDismiss)
    val offlineBytes by app.offlineManager.totalOfflineBytes.collectAsStateWithLifecycle(initialValue = 0L)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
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
                onToggleHolidayTheme = onToggleHolidayTheme,
                onToggleMoodEffects = onToggleMoodEffects,
                onToggleLikedHeartsBackground = onToggleLikedHeartsBackground,
                onOpenHolidayRecap = onOpenHolidayRecap,
                onReplayHolidayBlizzard = onReplayHolidayBlizzard,
                onToggleCoverAccent = { app.preferences.setCoverAccentEnabled(it) },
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
                topContentPadding = statusTop + LocalDesktopTitleBarInset.current + 62.dp,
                bottomContentPadding = navBottom + 20.dp,
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .padding(top = LocalDesktopTitleBarInset.current)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            GlassCircleButton(
                onClick = onDismiss,
                size = 40.dp,
                tint = colorScheme.primary,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = strings.back,
                    tint = androidx.compose.ui.graphics.lerp(colorScheme.onBackground, colorScheme.primary, 0.28f),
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
                    .height(40.dp)
                    .liquidGlass(
                        cornerRadius = 20.dp,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary,
                        useContentBackdrop = false,
                        blurRadius = 0.dp,
                        refractionThickness = 16.dp,
                        dispersion = 4.4f,
                        shapeOverride = CircleShape,
                    ),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = strings.settingsTitle,
                        fontSize = 14.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlatterRecapOverlaysHost(
    showHolidayRecap: Boolean,
    showRecap: Boolean,
    currentRecap: ListeningRecap?,
    recapPeriod: PlayStatsPeriod,
    isRecapLoading: Boolean,
    recapErrorMessage: String?,
    playerState: PlayerState,
    personalTopTrackIds: Set<String>,
    audioEnergyProvider: () -> Float,
    rhythmProvider: () -> AudioRhythmSnapshot,
    statusTop: Dp,
    app: PlatterContainer,
    onPlayStatsTrackList: (Track, List<Track>, String) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenDetailedRecap: (PlayStatsPeriod) -> Unit,
    onSelectRecapPeriod: (PlayStatsPeriod) -> Unit,
    onRetryRecap: () -> Unit,
    onNavigateToPlayer: () -> Unit,
    onDismissHolidayRecap: () -> Unit,
    onDismissRecap: () -> Unit,
    onHolidayRecapProgressChanged: (Float) -> Unit = {},
    onRecapProgressChanged: (Float) -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current

    PlatterLayeredOverlayHost(
        target = if (showHolidayRecap) Unit else null,
        style = PlatterOverlayStyle.ISLAND_RISE,
        swipeToDismiss = false,
        onProgressChanged = onHolidayRecapProgressChanged,
        onDismissRequest = onDismissHolidayRecap,
        modifier = Modifier.fillMaxSize().zIndex(36f),
    ) { _, triggerDismiss ->
        val fallbackPri = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary
        val fallbackSec = playerState.coverSecondaryArgb?.let(::Color) ?: colorScheme.secondary
        val currentVolume by app.playbackController.volumeFlow.collectAsStateWithLifecycle()
        HolidayRecap2026Overlay(
            recap = currentRecap,
            isLoading = isRecapLoading,
            fallbackCoverUrl = playerState.currentTrack?.coverUrl(400),
            fallbackPrimaryColor = fallbackPri,
            fallbackSecondaryColor = fallbackSec,
            isDarkCover = deckColors.isDark,
            currentPlayingTrack = playerState.currentTrack,
            isAudioPlaying = playerState.isPlaying,
            isAudioBuffering = playerState.isBuffering,
            isAudioMuted = currentVolume <= 0.005f,
            rhythmProvider = rhythmProvider,
            onBeginSoundtrack = { tracks, startTrack, startPosMs ->
                app.playbackController.beginRecapSoundtrack(tracks, startTrack, startPosMs)
            },
            onSwitchSoundtrackTrack = { track, startPosMs, autoPlay ->
                app.playbackController.switchRecapSoundtrackTrack(track, startPosMs, autoPlay)
            },
            onToggleSoundtrackPlayPause = {
                app.playbackController.toggleRecapSoundtrackPlayPause()
            },
            onToggleMute = {
                app.playbackController.toggleMute()
            },
            onEndSoundtrack = { restore ->
                app.playbackController.endRecapSoundtrack(restorePrevious = restore)
            },
            onPlayTopPlaylistInPlayer = { track, all ->
                app.playbackController.endRecapSoundtrack(restorePrevious = false)
                triggerDismiss()
                onPlayStatsTrackList(track, all, "Итоги 2026 · Топ треки")
            },
            onStartMyWave = {
                app.playbackController.endRecapSoundtrack(restorePrevious = false)
                app.playbackController.playWave()
                onNavigateToPlayer()
            },
            onOpenArtist = { aid, name ->
                triggerDismiss()
                onOpenArtist(aid, name)
            },
            onStartWaveByArtist = { aid, name ->
                app.playbackController.endRecapSoundtrack(restorePrevious = false)
                triggerDismiss()
                app.playbackController.playWave(
                    seeds = listOf("artist:$aid"),
                    title = "${strings.vibeWavePrefix}$name",
                )
                onNavigateToPlayer()
            },
            onOpenAlbum = { albumId ->
                triggerDismiss()
                onOpenAlbum(albumId)
            },
            onOpenDetailedStats = {
                triggerDismiss()
                onOpenDetailedRecap(PlayStatsPeriod.YEAR)
            },
            onDismiss = triggerDismiss,
            statusTopDp = statusTop,
        )
    }

    PlatterLayeredOverlayHost(
        target = if (showRecap) Unit else null,
        style = PlatterOverlayStyle.ISLAND_RISE,
        swipeToDismiss = false,
        onProgressChanged = onRecapProgressChanged,
        onDismissRequest = onDismissRecap,
        modifier = Modifier.fillMaxSize().zIndex(35f),
    ) { _, triggerDismiss ->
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
            onRetry = onRetryRecap,
            personalTopTrackIds = personalTopTrackIds,
            audioEnergyProvider = audioEnergyProvider,
            onSelectPeriod = onSelectRecapPeriod,
            onPlayTrack = { track, all ->
                onPlayStatsTrackList(track, all, "${strings.recapTitle} · ${strings.statsPeriodFull(recapPeriod)}")
            },
            onOpenArtist = onOpenArtist,
            onStartWaveByArtist = { aid, name ->
                app.playbackController.playWave(
                    seeds = listOf("artist:$aid"),
                    title = "${strings.vibeWavePrefix}$name",
                )
                onNavigateToPlayer()
            },
            onStartMyWave = {
                app.playbackController.playWave()
                onNavigateToPlayer()
            },
            onOpenAlbum = onOpenAlbum,
            onDismiss = triggerDismiss,
        )
    }
}

@Composable
private fun PlatterSocialHubHost(
    app: PlatterContainer,
    friendsState: FriendsUiState,
    roomState: ListeningRoomState,
    playerState: PlayerState,
    crates: List<Crate>,
    accountUid: Long?,
    avatarUrl: String?,
    initialTab: Int,
    initialRoute: SocialDrawerRoute,
    routeEpoch: Int,
    prefilledFriendCode: String?,
    prefilledRoomJoinCode: String?,
    glassTint: Color,
    snackbarHostState: SnackbarHostState,
    onPlayFriendTracks: (Track, List<Track>, String) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onOpenCrate: (Crate) -> Unit,
    onOpenAlbumById: (String) -> Unit,
    onOpenTrackComments: (Track) -> Unit,
    hapticsEnabled: Boolean = true,
    onLongPressTrack: ((Track) -> Unit)? = null,
    onDragTracksToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueMove: ((Offset) -> Unit)? = null,
    onDragTracksToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueCancel: (() -> Unit)? = null,
    onNavigateToPlayer: () -> Unit,
    onSettledChanged: (Boolean) -> Unit = {},
    onHomeRouteChanged: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val strings = LocalPlatterStrings.current
    val scope = rememberCoroutineScope()

    SocialHubSheet(
        initialTab = initialTab,
        initialRoute = initialRoute,
        routeEpoch = routeEpoch,
        friendsState = friendsState,
        prefilledFriendCode = prefilledFriendCode,
        roomState = roomState,
        prefilledRoomJoinCode = prefilledRoomJoinCode,
        currentTrack = playerState.currentTrack,
        queueTracks = playerState.queue,
        userCrates = crates,
        accountUid = accountUid,
        glassTint = glassTint,
        onRefreshFriends = { scope.launch { app.friendsController.refreshAll(silent = false) } },
        onMarkInboxRead = { scope.launch { app.friendsController.markInboxRead() } },
        onOpenTrackComments = onOpenTrackComments,
        hapticsEnabled = hapticsEnabled,
        onLongPressTrack = onLongPressTrack,
        onDragTracksToQueueStart = onDragTracksToQueueStart,
        onDragTracksToQueueMove = onDragTracksToQueueMove,
        onDragTracksToQueueEnd = onDragTracksToQueueEnd,
        onDragTracksToQueueCancel = onDragTracksToQueueCancel,
        onSearchFriends = { q -> scope.launch { app.friendsController.searchUsers(q) } },
        onSendFriendRequest = { uid, q -> app.friendsController.sendRequest(uid, q) },
        onAcceptFriendRequest = { uid -> app.friendsController.acceptRequest(uid) },
        onDeclineFriendRequest = { uid -> app.friendsController.declineRequest(uid) },
        onRemoveFriend = { fUid -> app.friendsController.removeFriend(fUid) },
        onUpdateMyProfile = { name, handle -> app.friendsController.updateProfile(name, handle) },
        onUploadAvatar = { bytes -> app.friendsController.uploadMyAvatar(bytes) },
        onResetAvatar = { app.friendsController.resetMyAvatar(avatarUrl) },
        onUpdatePrivacy = { next -> app.friendsController.updatePrivacy(next) },
        onToggleHiddenPlaylist = { kind -> app.friendsController.toggleHiddenPlaylist(kind) },
        onLoadFriendProfile = { uid -> app.friendsController.loadFriendProfile(uid) },
        onOpenChat = { chatId -> scope.launch { app.friendsController.loadChat(chatId) } },
        onCloseChat = { app.friendsController.clearActiveChat() },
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
        onPlayTrack = { track, list -> onPlayFriendTracks(track, list, track.title) },
        onEnqueueTrack = { track ->
            app.playbackController.addToQueue(track)
        },
        onPlayFriendWave = { seeds, title ->
            onDismiss()
            app.playbackController.playWave(seeds, title)
            onNavigateToPlayer()
        },
        onOpenArtist = { aid, name ->
            onDismiss()
            onOpenArtist(aid, name)
        },
        onOpenCrate = { crate ->
            onDismiss()
            onOpenCrate(crate)
        },
        onOpenAlbum = { rawId ->
            onDismiss()
            onOpenAlbumById(rawId)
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
        onSettledChanged = onSettledChanged,
        onHomeRouteChanged = onHomeRouteChanged,
        onDismiss = onDismiss,
        modifier = Modifier.zIndex(30f),
    )
}

@Composable
private fun PlatterTrackCommentsOverlays(
    app: PlatterContainer,
    friendsState: FriendsUiState,
    myUid: Long?,
    commentsSheetTrack: Track?,
    isLoadingTrackComments: Boolean,
    snackbarHostState: SnackbarHostState,
    onDismissCommentsSheet: () -> Unit,
) {
    val strings = LocalPlatterStrings.current
    val scope = rememberCoroutineScope()

    PlatterLayeredOverlayHost(
        target = commentsSheetTrack,
        style = PlatterOverlayStyle.ISLAND_RISE,
        swipeToDismiss = false,
        dimBehind = false,
        onDismissRequest = onDismissCommentsSheet,
        modifier = Modifier.fillMaxSize().zIndex(42f),
    ) { target, triggerDismiss ->
        val comments = friendsState.trackCommentsByTrackId[target.id].orEmpty()
        TrackCommentsSheet(
            track = target,
            comments = comments,
            myUid = myUid,
            strings = strings,
            isLoading = isLoadingTrackComments,
            onPostComment = { body ->
                app.friendsController.postTrackComment(target, body).onFailure { err ->
                    scope.launch { snackbarHostState.showSnackbar(err.localizedMessage ?: strings.syncFailedMsg) }
                }
            },
            onDeleteComment = { commentId ->
                app.friendsController.deleteTrackComment(target.id, commentId).onFailure { err ->
                    scope.launch { snackbarHostState.showSnackbar(err.localizedMessage ?: strings.syncFailedMsg) }
                }
            },
            onDismiss = triggerDismiss,
        )
    }
}

