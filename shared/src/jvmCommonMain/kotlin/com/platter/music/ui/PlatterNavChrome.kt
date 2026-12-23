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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.platter.music.ui.theme.formatDurationMs
import kotlin.math.roundToInt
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
import com.platter.music.ui.components.CrossedHeartIcon
import com.platter.music.ui.components.FireworkBurstOverlay
import com.platter.music.ui.components.HoldReactionButton
import com.platter.music.ui.components.LikedPink
import com.platter.music.ui.components.ListeningRecapOverlay
import com.platter.music.ui.components.ListeningRoomSheet
import com.platter.music.ui.components.LocalLikedPulseAlpha
import com.platter.music.ui.components.TrackMenuSheet
import com.platter.music.ui.components.TrackStatsSheet
import com.platter.music.ui.components.VinylTrackCover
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
import com.platter.music.ui.theme.LiveTintedIcon
import com.platter.music.ui.theme.LiveTintedText
import com.platter.music.ui.theme.LocalGlassBgBackdrop
import com.platter.music.ui.theme.LocalGlassContentBackdrop
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterLiveAccentProvider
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


internal enum class PlatterTab(val icon: ImageVector) {
    PLAYER(Icons.Rounded.Album),
    COLLECTION(Icons.Rounded.LibraryMusic),
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LandscapeNavRail(
    selectedTabIndex: Int,
    isSearchActive: Boolean,
    glassTint: Color,
    showLyrics: Boolean = false,
    repeatMode: RepeatMode = RepeatMode.OFF,
    isShuffleEnabled: Boolean = false,
    isReverseOrderEnabled: Boolean = false,
    hasCurrentTrack: Boolean = false,
    currentTrackHasComments: Boolean = false,
    controlsLocked: Boolean = false,
    hapticsEnabled: Boolean = true,
    onSelectTab: (Int) -> Unit,
    onToggleLyrics: () -> Unit = {},
    onLongPressLyrics: () -> Unit = {},
    onOpenTrackMenu: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onSetRepeatMode: (RepeatMode) -> Unit = {},
    onShuffleQueue: () -> Unit = {},
    onReverseQueue: () -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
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
                animationSpec = spring(dampingRatio = 0.90f, stiffness = 230f),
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
                    val liveAccentProvider = com.platter.music.ui.theme.LocalPlatterLiveAccentProvider.current
                    val railPrimaryFallback = colorScheme.primary
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(itemHeight)
                            .graphicsLayer {
                                alpha = railIndicatorAlphaState.value
                                translationY = (itemHeight + itemSpacing).toPx() * animatedRailIdxState.value
                            }
                            .clip(RoundedCornerShape(24.dp)),
                    ) {
                        androidx.compose.foundation.Canvas(
                            modifier = Modifier.fillMaxWidth().height(itemHeight),
                        ) {
                            val accent = liveAccentProvider?.invoke()?.primary ?: railPrimaryFallback
                            drawRect(accent.copy(alpha = 0.88f))
                        }
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(itemSpacing),
                    ) {
                        val railLiveAccent = LocalPlatterLiveAccentProvider.current
                        PlatterTab.entries.forEachIndexed { index, tab ->
                            val isSelectedTab = !isSearchActive && index == targetTabIndex
                            val tabTitle = if (tab == PlatterTab.PLAYER) strings.tabPlayer else strings.tabCollection
                            val selectionWeight by animateFloatAsState(
                                targetValue = if (isSelectedTab) 1f else 0f,
                                animationSpec = tween(180),
                                label = "railTabSelectionWeight",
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
                                LiveTintedIcon(
                                    imageVector = tab.icon,
                                    contentDescription = tabTitle,
                                    tintProvider = {
                                        val live = railLiveAccent?.invoke()
                                        val onPri = live?.onPrimary ?: colorScheme.onPrimary
                                        val onVar = live?.onSurfaceVariant ?: colorScheme.onSurfaceVariant
                                        lerp(onVar, onPri, selectionWeight)
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                                LiveTintedText(
                                    text = tabTitle,
                                    style = LocalTextStyle.current.merge(
                                        androidx.compose.ui.text.TextStyle(
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelectedTab) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                    ),
                                    colorProvider = {
                                        val live = railLiveAccent?.invoke()
                                        val onPri = live?.onPrimary ?: colorScheme.onPrimary
                                        val onVar = live?.onSurfaceVariant ?: colorScheme.onSurfaceVariant
                                        lerp(onVar, onPri, selectionWeight)
                                    },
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
                            .combinedClickable(
                                enabled = hasCurrentTrack,
                                onClick = onToggleLyrics,
                                onLongClick = {
                                    if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongPressLyrics()
                                },
                            ),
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


@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PortraitBottomNavIsland(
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
    currentTrackHasComments: Boolean = false,
    onOpenTrackMenu: () -> Unit,
    onToggleLyrics: () -> Unit,
    onLongPressLyrics: () -> Unit = {},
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
    val haptics = LocalHapticFeedback.current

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
            val haptics = LocalHapticFeedback.current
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
                        blurRadius = if (useLiveContentBackdrop) 12.dp else 0.dp,
                        refractionThickness = 16.dp,
                        dispersion = 4.4f,
                        shapeOverride = CircleShape,
                        backdropMinIntervalMs = 56L,
                    )
                    .clip(CircleShape)
                    .combinedClickable(
                        enabled = navInteractive && hasCurrentTrack,
                        onClick = {
                            if (isCollectionTab) onOpenTrackMenu() else onToggleLyrics()
                        },
                        onLongClick = if (!isCollectionTab) {
                            {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPressLyrics()
                            }
                        } else {
                            null
                        },
                    ),
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val navLiveAccent = LocalPlatterLiveAccentProvider.current
                    Crossfade(targetState = isCollectionTab, label = "bottomLeftBtn") { onCollection ->
                        LiveTintedIcon(
                            imageVector = if (onCollection) Icons.Rounded.MoreHoriz else Icons.Rounded.Lyrics,
                            contentDescription = if (onCollection) strings.trackActionsDesc else strings.lyricsDesc,
                            tintProvider = {
                                val live = navLiveAccent?.invoke()
                                val onSurf = live?.onSurface ?: colorScheme.onSurface
                                val pri = live?.primary ?: colorScheme.primary
                                val onVar = live?.onSurfaceVariant ?: colorScheme.onSurfaceVariant
                                when {
                                    !hasCurrentTrack -> onVar.copy(alpha = 0.42f)
                                    !onCollection && showLyrics -> pri
                                    else -> lerp(onSurf, pri, 0.25f)
                                }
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
                        blurRadius = if (useLiveContentBackdrop) 12.dp else 0.dp,
                        refractionThickness = 18.dp,
                        dispersion = 4.4f,
                        shapeOverride = CircleShape,
                        backdropMinIntervalMs = 56L,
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
                            val liveAccentProvider = com.platter.music.ui.theme.LocalPlatterLiveAccentProvider.current
                            val navPrimaryFallback = colorScheme.primary
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(tabWidth)
                                    .graphicsLayer {
                                        val livePage = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                                            .coerceIn(0f, (tabCount - 1).toFloat())
                                        translationX = tabWidth.toPx() * livePage
                                    }
                                    .clip(CircleShape),
                            ) {
                                androidx.compose.foundation.Canvas(
                                    modifier = Modifier.fillMaxHeight().width(tabWidth),
                                ) {
                                    val accent = liveAccentProvider?.invoke()?.primary ?: navPrimaryFallback
                                    drawRect(accent.copy(alpha = 0.90f))
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            val tabLiveAccent = LocalPlatterLiveAccentProvider.current
                            PlatterTab.entries.forEachIndexed { index, tab ->
                                val isSelected = !isSearchActive && settledTabIdx == index
                                val tabTitle = if (tab == PlatterTab.PLAYER) strings.tabPlayer else strings.tabCollection
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .clickable(enabled = navInteractive) { onSelectTab(index) }
                                        .padding(vertical = 6.dp, horizontal = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    LiveTintedIcon(
                                        imageVector = tab.icon,
                                        contentDescription = tabTitle,
                                        tintProvider = {
                                            val live = tabLiveAccent?.invoke()
                                            if (isSelected) (live?.onPrimary ?: colorScheme.onPrimary) else (live?.onSurface ?: colorScheme.onSurface)
                                        },
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    LiveTintedText(
                                        text = tabTitle,
                                        style = LocalTextStyle.current.merge(
                                            androidx.compose.ui.text.TextStyle(
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                        ),
                                        colorProvider = {
                                            val live = tabLiveAccent?.invoke()
                                            if (isSelected) (live?.onPrimary ?: colorScheme.onPrimary) else (live?.onSurface ?: colorScheme.onSurface)
                                        },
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
                            blurRadius = if (useLiveContentBackdrop) 12.dp else 0.dp,
                            refractionThickness = 16.dp,
                            dispersion = 4.4f,
                            shapeOverride = CircleShape,
                            backdropMinIntervalMs = 56L,
                        ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        val repeatLiveAccent = LocalPlatterLiveAccentProvider.current
                        LiveTintedIcon(
                            imageVector = repeatIcon,
                            contentDescription = strings.repeatOnDesc,
                            tintProvider = {
                                val live = repeatLiveAccent?.invoke()
                                val pri = live?.primary ?: colorScheme.primary
                                val onVar = live?.onSurfaceVariant ?: colorScheme.onSurfaceVariant
                                when {
                                    playbackLocked -> onVar.copy(alpha = 0.38f)
                                    repeatMode != RepeatMode.OFF -> pri
                                    else -> lerp(onVar, pri, 0.22f)
                                }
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
internal fun DraggedTracksGhostChip(
    dragged: List<Track>,
    rootPosProvider: () -> Offset,
    isHovered: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    val firstTrack = dragged.first()
    Surface(
        modifier = Modifier
            .zIndex(65f)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DesktopSidebar(
    expanded: Boolean,
    selectedTabIndex: Int,
    isSearchActive: Boolean,
    friendBadgeCount: Int,
    glassTint: Color,
    showLyrics: Boolean,
    repeatMode: RepeatMode,
    isShuffleEnabled: Boolean,
    isReverseOrderEnabled: Boolean,
    hasCurrentTrack: Boolean,
    controlsLocked: Boolean,
    hapticsEnabled: Boolean,
    onSelectTab: (Int) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSocial: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLikes: () -> Unit,
    onPlayMyWave: () -> Unit,
    onToggleLyrics: () -> Unit,
    onLongPressLyrics: () -> Unit,
    onOpenTrackMenu: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetRepeatMode: (RepeatMode) -> Unit,
    onShuffleQueue: () -> Unit,
    onReverseQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val sidebarWidth = if (expanded) 212.dp else 72.dp
    Surface(
        color = if (deckColors.isDark) Color(0xFF0C1018).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.68f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.12f else 0.55f)),
        modifier = modifier
            .width(sidebarWidth)
            .fillMaxHeight()
            .liquidGlass(
                cornerRadius = 0.dp,
                isDark = deckColors.isDark,
                tint = glassTint,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                shapeOverride = androidx.compose.ui.graphics.RectangleShape,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (expanded) 12.dp else 10.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (expanded) Arrangement.spacedBy(10.dp) else Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (expanded) 6.dp else 0.dp, vertical = 6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primary.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (expanded) {
                    Text(
                        text = "Platter",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            DesktopSidebarItem(
                icon = Icons.Rounded.Album,
                label = strings.tabPlayer,
                active = selectedTabIndex == PlatterTab.PLAYER.ordinal && !isSearchActive,
                expanded = expanded,
                onClick = { onSelectTab(PlatterTab.PLAYER.ordinal) },
            )
            DesktopSidebarItem(
                icon = Icons.Rounded.LibraryMusic,
                label = strings.tabCollection,
                active = selectedTabIndex == PlatterTab.COLLECTION.ordinal && !isSearchActive,
                expanded = expanded,
                onClick = { onSelectTab(PlatterTab.COLLECTION.ordinal) },
            )
            DesktopSidebarItem(
                icon = Icons.Rounded.Search,
                label = strings.searchDesc,
                active = isSearchActive,
                expanded = expanded,
                onClick = onOpenSearch,
            )
            DesktopSidebarItem(
                icon = Icons.Rounded.Groups,
                label = strings.friendsSectionTitle,
                active = false,
                expanded = expanded,
                badgeCount = friendBadgeCount,
                onClick = onOpenSocial,
            )
            DesktopSidebarItem(
                icon = Icons.Rounded.Settings,
                label = strings.settingsTitle,
                active = false,
                expanded = expanded,
                onClick = onOpenSettings,
            )

            if (expanded) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = colorScheme.onSurface.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(8.dp))
                DesktopSidebarItem(
                    icon = Icons.Rounded.Favorite,
                    label = strings.crateTypeLabel(CrateType.LIKES),
                    active = false,
                    expanded = true,
                    onClick = onOpenLikes,
                )
                DesktopSidebarItem(
                    icon = Icons.Rounded.GraphicEq,
                    label = strings.myWaveTitle,
                    active = false,
                    expanded = true,
                    onClick = onPlayMyWave,
                )
            }

            Spacer(modifier = Modifier.weight(1f))
            HorizontalDivider(color = colorScheme.onSurface.copy(alpha = 0.08f))
            Spacer(modifier = Modifier.height(6.dp))

            val utilModifier = if (expanded) Modifier.fillMaxWidth() else Modifier
            if (expanded) {
                Row(
                    modifier = utilModifier,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (showLyrics) colorScheme.primary.copy(alpha = 0.20f) else Color.Transparent)
                            .combinedClickable(
                                enabled = hasCurrentTrack,
                                onClick = onToggleLyrics,
                                onLongClick = onLongPressLyrics,
                            ),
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
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onOpenTrackMenu,
                        enabled = hasCurrentTrack,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = strings.trackActionsDesc,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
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
                                .size(34.dp)
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = strings.repeatOnDesc,
                                tint = if (repeatMode != RepeatMode.OFF) colorScheme.primary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (showLyrics) colorScheme.primary.copy(alpha = 0.20f) else Color.Transparent)
                            .combinedClickable(
                                enabled = hasCurrentTrack,
                                onClick = onToggleLyrics,
                                onLongClick = onLongPressLyrics,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = strings.lyricsDesc,
                            tint = if (showLyrics) colorScheme.primary else colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onOpenTrackMenu,
                        enabled = hasCurrentTrack,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = strings.trackActionsDesc,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopSidebarItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    expanded: Boolean,
    badgeCount: Int = 0,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val bg = if (active) colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent
    val fg = if (active) colorScheme.primary else colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.spacedBy(12.dp) else Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = if (expanded) 10.dp else 0.dp),
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(20.dp),
            )
            if (badgeCount > 0 && !expanded) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primary),
                )
            }
        }
        if (expanded) {
            Text(
                text = label,
                fontSize = 13.5.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) colorScheme.onSurface else fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (badgeCount > 0) {
                Surface(shape = CircleShape, color = colorScheme.primary) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun DesktopBottomPlayerBar(
    playerState: PlayerState,
    positionMsFlow: StateFlow<Long>,
    isLiked: Boolean,
    volume: Float,
    controlsLocked: Boolean,
    skipLocked: Boolean,
    glassTint: Color,
    onOpenPlayer: () -> Unit,
    onPrev: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleLike: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = playerState.currentTrack ?: return
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val posMs by positionMsFlow.collectAsStateWithLifecycle()
    val durMs = playerState.durationMs.coerceAtLeast(1L)
    val clampedVol = volume.coerceIn(0f, 1f)
    Surface(
        color = if (deckColors.isDark) Color(0xFF0E131D).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.86f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.58f)),
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .liquidGlass(
                cornerRadius = 0.dp,
                isDark = deckColors.isDark,
                tint = glassTint,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                shapeOverride = androidx.compose.ui.graphics.RectangleShape,
            ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            LinearProgressIndicator(
                progress = { (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) },
                color = colorScheme.primary,
                trackColor = colorScheme.onSurface.copy(alpha = 0.10f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .pointerInput(controlsLocked, playerState.durationMs) {
                        detectTapGestures { off ->
                            if (!controlsLocked && playerState.durationMs > 0L) {
                                val frac = (off.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onSeekToMs((frac * playerState.durationMs).toLong())
                            }
                        }
                    },
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenPlayer)
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AsyncImage(
                        model = track.coverUrl(120),
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colorScheme.surfaceVariant),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artists,
                            fontSize = 12.sp,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onToggleLike, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isLiked) strings.unlikeDesc else strings.likeDesc,
                            tint = if (isLiked) com.platter.music.ui.components.LikedPink else colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(onClick = onPrev, enabled = !skipLocked, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = strings.prevTrackDesc, tint = colorScheme.onSurface)
                    }
                    Surface(
                        onClick = onTogglePlayPause,
                        enabled = !controlsLocked,
                        shape = CircleShape,
                        color = colorScheme.primary,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playerState.isPlaying) strings.pauseDesc else strings.playDesc,
                                tint = colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    IconButton(onClick = onNext, enabled = !skipLocked, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = strings.nextTrackDesc, tint = colorScheme.onSurface)
                    }
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = "${formatDurationMs(posMs)} / ${formatDurationMs(playerState.durationMs)}",
                        fontSize = 11.sp,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                    IconButton(onClick = onToggleMute, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = when {
                                clampedVol <= 0.005f -> Icons.AutoMirrored.Rounded.VolumeOff
                                clampedVol < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
                                else -> Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = if (clampedVol <= 0.005f) strings.unmuteLabel else strings.muteLabel,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Slider(
                        value = clampedVol,
                        onValueChange = { onVolumeChange(it.coerceIn(0f, 1f)) },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = colorScheme.primary,
                            activeTrackColor = colorScheme.primary,
                            inactiveTrackColor = colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                        ),
                        modifier = Modifier.width(104.dp).height(22.dp),
                    )
                    IconButton(onClick = onOpenQueue, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                            contentDescription = strings.queueLabel,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}
