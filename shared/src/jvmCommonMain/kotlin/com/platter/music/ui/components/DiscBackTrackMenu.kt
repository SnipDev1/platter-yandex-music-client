package com.platter.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.data.api.RztLookupState
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.playback.SleepTimerState
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.player.computeDiscFlipBackPose
import com.platter.music.ui.player.computeDiscFlipThicknessPx
import com.platter.music.ui.player.computeDiscToSquareCornerDp
import com.platter.music.ui.theme.LocalLiquidGlassDecorator
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlass
import kotlinx.coroutines.delay

/**
 * Rounded-square frosted flip-side track menu morphed directly from the vinyl disc bounds
 * so all surrounding player controls (and Desktop lyrics) remain fully interactive.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscBackTrackMenu(
    track: Track,
    isLiked: Boolean,
    isDisliked: Boolean,
    isOffline: Boolean,
    flipProgressProvider: () -> Float,
    tintColor: Color,
    isShuffleEnabled: Boolean? = null,
    repeatMode: RepeatMode? = null,
    onToggleShuffle: (() -> Unit)? = null,
    onCycleRepeat: (() -> Unit)? = null,
    onOpenAlbum: () -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onStartWave: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleDislike: () -> Unit,
    onDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    canEnqueueInRoom: Boolean = true,
    canEditQueue: Boolean = true,
    playbackLocked: Boolean = false,
    onOpenDetails: () -> Unit,
    rztState: RztLookupState = RztLookupState.Idle,
    onOpenRzt: () -> Unit = {},
    onToggleLyrics: (() -> Unit)? = null,
    onOpenFullLyrics: (() -> Unit)? = null,
    onOpenCustomLyrics: (() -> Unit)? = null,
    sleepTimerState: SleepTimerState = SleepTimerState(),
    onSetSleepTimerMinutes: ((Int) -> Unit)? = null,
    onSetSleepTimerEndOfTrack: (() -> Unit)? = null,
    onCancelSleepTimer: (() -> Unit)? = null,
    onOpenShareSheet: (() -> Unit)? = null,
    commentsCount: Int = 0,
    onOpenComments: (() -> Unit)? = null,
    onScrubFlipDelta: ((Float) -> Unit)? = null,
    onScrubFlipEnd: ((Float) -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val openArtistPickerMenu = LocalOpenArtistPickerMenu.current
    val isLocalTrack = track.id.startsWith("local_")
    val isUploadedTrack = track.id.startsWith("up_")
    var showSleepOptions by remember { mutableStateOf(false) }
    var showArtistPicker by remember(track.id) { mutableStateOf(false) }
    var linkCopied by remember(track.id) { mutableStateOf(false) }
    val artistRowBoundsRef = remember { arrayOfNulls<Rect>(1) }
    val scrollState = rememberScrollState()
    LaunchedEffect(linkCopied) {
        if (linkCopied) {
            delay(1600L)
            linkCopied = false
        }
    }
    val menuInteractive by remember(flipProgressProvider) {
        derivedStateOf { flipProgressProvider() > 0.5f }
    }

    val menuNestedScroll = remember(scrollState, flipProgressProvider, onScrubFlipDelta, onScrubFlipEnd, uiActions.isDesktop) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!uiActions.isDesktop && source == NestedScrollSource.UserInput && onScrubFlipDelta != null) {
                    val midFlip = flipProgressProvider() < 0.999f
                    if (midFlip || (scrollState.value == 0 && available.y > 0f)) {
                        onScrubFlipDelta(available.y)
                        return Offset(0f, available.y)
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!uiActions.isDesktop && source == NestedScrollSource.UserInput && onScrubFlipDelta != null) {
                    val midFlip = flipProgressProvider() < 0.999f
                    if (midFlip || (scrollState.value == 0 && available.y > 0f)) {
                        onScrubFlipDelta(available.y)
                        return Offset(0f, available.y)
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!uiActions.isDesktop && flipProgressProvider() < 0.999f && onScrubFlipEnd != null) {
                    onScrubFlipEnd(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    // Guarantee a gentle lift or cancelled scroll can never leave the 3D panel stuck mid-flip.
    LaunchedEffect(scrollState, uiActions.isDesktop) {
        if (uiActions.isDesktop) return@LaunchedEffect
        var wasScrolling = false
        snapshotFlow { scrollState.isScrollInProgress }.collect { scrolling ->
            if (wasScrolling && !scrolling && flipProgressProvider() < 0.999f) {
                onScrubFlipEnd?.invoke(0f)
            }
            wasScrolling = scrolling
        }
    }

    PlatformBackHandler(
        onBack = {
            if (showArtistPicker) showArtistPicker = false else onDismiss()
        },
    )

    val discBase = if (deckColors.isDark) {
        lerp(Color(0xFF0B1018), tintColor, 0.16f)
    } else {
        lerp(Color(0xFFF3F7FC), tintColor, 0.08f)
    }
    val morphShape = remember(flipProgressProvider) {
        object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                val p = flipProgressProvider().coerceIn(0f, 1f)
                val menuFrac = ((p - 0.5f) / 0.5f).coerceIn(0f, 1f)
                val sideDp = minOf(size.width, size.height) / density.density
                val cornerPx = with(density) {
                    computeDiscToSquareCornerDp(menuFrac, sideDp, 26f).dp.toPx()
                }.coerceIn(0f, minOf(size.width, size.height) * 0.5f)
                return Outline.Rounded(
                    RoundRect(0f, 0f, size.width, size.height, CornerRadius(cornerPx, cornerPx)),
                )
            }
        }
    }
    val rimColor = if (deckColors.isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.10f)
    val tileFill = Color.White.copy(alpha = if (deckColors.isDark) 0.085f else 0.58f)
    val tileBorder = BorderStroke(
        0.75.dp,
        if (deckColors.isDark) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.08f),
    )
    val cardFill = Color.White.copy(alpha = if (deckColors.isDark) 0.065f else 0.52f)
    val cardShape = remember { RoundedCornerShape(16.dp) }
    val hairlineColor = if (deckColors.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.10f)

    CompositionLocalProvider(LocalLiquidGlassDecorator provides null) {
        BoxWithConstraints(
            modifier = modifier
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0.5f)
                val p = flipProgressProvider().coerceIn(0f, 1f)
                cameraDistance = 16f * density
                val discR = minOf(size.width, size.height) * 0.475f
                val halfT = computeDiscFlipThicknessPx(discR, 7.5.dp.toPx(), 13.5.dp.toPx()) * 0.5f
                val pose = computeDiscFlipBackPose(p, halfT)
                rotationX = pose.rotationX
                translationY = pose.translationY
                scaleX = pose.scale
                scaleY = pose.scale
                alpha = pose.alpha
                shape = morphShape
                clip = true
            }
            .liquidGlass(
                cornerRadius = 26.dp,
                isDark = deckColors.isDark,
                tint = tintColor,
                strong = false,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                refractionThickness = 16.dp,
                dispersion = 3.8f,
                shapeOverride = morphShape,
                backdropMinIntervalMs = 40L,
            )
            .drawBehind {
                drawRect(
                    color = discBase.copy(alpha = if (deckColors.isDark) 0.22f else 0.26f),
                )
            }
            .border(1.dp, rimColor, morphShape)
            .clickable(
                enabled = menuInteractive,
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        val diam = minOf(maxWidth, maxHeight)
        val compact = diam < 290.dp
        val canScroll by remember { derivedStateOf { scrollState.maxValue > 0 } }
        val handleVelTracker = remember { VelocityTracker() }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (canScroll) {
                        Modifier
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithCache {
                                val maskBrush = Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    0.04f to Color.Black,
                                    0.96f to Color.Black,
                                    1.00f to Color.Transparent,
                                )
                                onDrawWithContent {
                                    drawContent()
                                    drawRect(brush = maskBrush, blendMode = BlendMode.DstIn)
                                }
                            }
                    } else {
                        Modifier
                    },
                )
                .nestedScroll(menuNestedScroll)
                .platterJellyOverscroll(allowStartBounce = uiActions.isDesktop, allowEndBounce = true)
                .verticalScroll(scrollState)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        ) {
            // Drag handle (plus desktop Close button)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { handleVelTracker.resetTracking() },
                            onDragEnd = {
                                val vy = handleVelTracker.calculateVelocity().y
                                onScrubFlipEnd?.invoke(vy)
                            },
                            onDragCancel = { onScrubFlipEnd?.invoke(0f) },
                        ) { change, dragAmount ->
                            change.consume()
                            handleVelTracker.addPosition(change.uptimeMillis, change.position)
                            onScrubFlipDelta?.invoke(dragAmount)
                        }
                    }
                    .padding(vertical = 3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(36.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(colorScheme.onSurfaceVariant.copy(alpha = 0.48f)),
                )
                if (uiActions.isDesktop) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(tileFill)
                            .border(0.7.dp, rimColor.copy(alpha = 0.55f), CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.close,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            // Labeled 4-tile Quick Actions Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DiscQuickActionTile(
                    icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = if (isLiked) strings.likedAction else strings.likeAction,
                    tint = if (isLiked) LikedPink else colorScheme.onSurface,
                    active = isLiked,
                    fill = tileFill,
                    border = tileBorder,
                    height = if (compact) 48.dp else 52.dp,
                    onClick = onToggleLike,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = onToggleDislike,
                    shape = RoundedCornerShape(14.dp),
                    color = if (isDisliked) colorScheme.error.copy(alpha = 0.18f) else tileFill,
                    border = if (isDisliked) BorderStroke(0.8.dp, colorScheme.error.copy(alpha = 0.55f)) else tileBorder,
                    modifier = Modifier
                        .weight(1f)
                        .height(if (compact) 48.dp else 52.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    ) {
                        CrossedHeartIcon(
                            isDisliked = isDisliked,
                            tint = if (isDisliked) colorScheme.error else colorScheme.onSurface,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            text = if (isDisliked) strings.dislikedAction else strings.dislikeAction,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isDisliked) colorScheme.error else colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                if (!isLocalTrack) {
                    DiscQuickActionTile(
                        icon = if (isOffline) DownloadedTrayIconVector else Icons.Rounded.Download,
                        label = if (isOffline) strings.downloadedAction else strings.downloadAction,
                        tint = if (isOffline) colorScheme.primary else colorScheme.onSurface,
                        active = isOffline,
                        fill = tileFill,
                        border = tileBorder,
                        height = if (compact) 48.dp else 52.dp,
                        onClick = onDownload,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (onOpenShareSheet != null) {
                    DiscQuickActionTile(
                        icon = Icons.Rounded.Share,
                        label = strings.shareAction,
                        tint = colorScheme.onSurface,
                        active = false,
                        fill = tileFill,
                        border = tileBorder,
                        height = if (compact) 48.dp else 52.dp,
                        onClick = onOpenShareSheet,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (showArtistPicker && track.artistRefs.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showArtistPicker = false }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = strings.close,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = strings.artistsCaps,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                    )
                }
                Surface(
                    shape = cardShape,
                    color = cardFill,
                    border = tileBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        track.artistRefs.forEachIndexed { idx, ref ->
                            if (idx > 0) HorizontalDivider(color = hairlineColor)
                            DiscMenuGroupedRow(
                                icon = Icons.Rounded.Person,
                                label = ref.name,
                                compact = compact,
                                onClick = {
                                    showArtistPicker = false
                                    onDismiss()
                                    onOpenArtist(ref.id, ref.name)
                                },
                            )
                        }
                    }
                }
            } else {
                // 2-column primary grid
                if (canEnqueueInRoom && canEditQueue) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        DiscMenuGridTile(
                            icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                            label = strings.playNextAction,
                            fill = tileFill,
                            border = tileBorder,
                            compact = compact,
                            onClick = {
                                onPlayNext()
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                        )
                        DiscMenuGridTile(
                            icon = Icons.Rounded.AddToQueue,
                            label = strings.addToQueueAction,
                            fill = tileFill,
                            border = tileBorder,
                            compact = compact,
                            onClick = {
                                onAddToQueue()
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                val showWave = !isLocalTrack && !isUploadedTrack && !playbackLocked
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    DiscMenuGridTile(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        label = strings.addToPlaylistAction,
                        fill = tileFill,
                        border = tileBorder,
                        compact = compact,
                        onClick = {
                            onAddToPlaylist()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (showWave) {
                        DiscMenuGridTile(
                            icon = Icons.Rounded.GraphicEq,
                            label = strings.myWaveTitle,
                            fill = tileFill,
                            border = tileBorder,
                            compact = compact,
                            accent = true,
                            onClick = {
                                onDismiss()
                                onStartWave()
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Grouped navigation & tools card
                Surface(
                    shape = cardShape,
                    color = cardFill,
                    border = tileBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        var hasPrevRow = false
                        if (track.artistRefs.isNotEmpty()) {
                            DiscMenuGroupedRow(
                                icon = Icons.Rounded.Person,
                                label = if (track.artistRefs.size == 1) track.artistRefs.first().name else strings.artistsCaps,
                                badge = if (track.artistRefs.size > 1) track.artistRefs.size.toString() else null,
                                compact = compact,
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    artistRowBoundsRef[0] = coords.boundsInRoot()
                                },
                                onClick = {
                                    if (track.artistRefs.size == 1) {
                                        val ref = track.artistRefs.first()
                                        onDismiss()
                                        onOpenArtist(ref.id, ref.name)
                                    } else {
                                        val anchor = artistRowBoundsRef[0]
                                        if (openArtistPickerMenu != null && anchor != null) {
                                            openArtistPickerMenu(
                                                ArtistPickerMenuRequest(
                                                    artists = track.artistRefs,
                                                    anchorBounds = anchor,
                                                    popupAbove = false,
                                                    onSelectArtist = { ref ->
                                                        onDismiss()
                                                        onOpenArtist(ref.id, ref.name)
                                                    },
                                                ),
                                            )
                                        } else {
                                            showArtistPicker = true
                                        }
                                    }
                                },
                            )
                            hasPrevRow = true
                        }
                        if (!track.albumId.isNullOrBlank()) {
                            if (hasPrevRow) HorizontalDivider(color = hairlineColor)
                            DiscMenuGroupedRow(
                                icon = Icons.Rounded.Album,
                                label = track.albumTitle?.takeIf { it.isNotBlank() } ?: strings.openAlbum,
                                compact = compact,
                                onClick = {
                                    onDismiss()
                                    onOpenAlbum()
                                },
                            )
                            hasPrevRow = true
                        }
                        if (onOpenComments != null && !isLocalTrack) {
                            if (hasPrevRow) HorizontalDivider(color = hairlineColor)
                            DiscMenuGroupedRow(
                                icon = Icons.Rounded.ChatBubbleOutline,
                                label = strings.trackCommentsTitle,
                                badge = if (commentsCount > 0) (if (commentsCount > 99) "99+" else commentsCount.toString()) else null,
                                accent = commentsCount > 0,
                                compact = compact,
                                onClick = {
                                    onDismiss()
                                    onOpenComments()
                                },
                            )
                            hasPrevRow = true
                        }
                        if (hasPrevRow) HorizontalDivider(color = hairlineColor)
                        DiscMenuGroupedRow(
                            icon = Icons.Rounded.Info,
                            label = strings.trackDetailsAction,
                            compact = compact,
                            onClick = {
                                onDismiss()
                                onOpenDetails()
                            },
                        )
                        if (!isLocalTrack && !isUploadedTrack) {
                            HorizontalDivider(color = hairlineColor)
                            val score = (rztState as? RztLookupState.Found)?.release?.totalScore
                            DiscMenuGroupedRow(
                                icon = Icons.Rounded.Star,
                                label = strings.rztTitle,
                                badge = score?.let { "$it/90" },
                                accent = rztState is RztLookupState.Found,
                                compact = compact,
                                onClick = {
                                    onDismiss()
                                    onOpenRzt()
                                },
                            )
                            HorizontalDivider(color = hairlineColor)
                            DiscMenuGroupedRow(
                                icon = if (linkCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                label = if (linkCopied) strings.copiedShortLabel else strings.copyLinkAction,
                                accent = linkCopied,
                                compact = compact,
                                onClick = {
                                    uiActions.copyToClipboard(strings.copyLinkAction, buildTrackShareText(track))
                                    linkCopied = true
                                },
                            )
                        }
                    }
                }

                // Readable 2-col / 2-row Lyrics block
                if (onToggleLyrics != null || onOpenFullLyrics != null || onOpenCustomLyrics != null) {
                    if (onToggleLyrics != null || onOpenFullLyrics != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            if (onToggleLyrics != null) {
                                DiscMenuGridTile(
                                    icon = Icons.Rounded.Lyrics,
                                    label = strings.lyricsDesc,
                                    fill = tileFill,
                                    border = tileBorder,
                                    compact = compact,
                                    onClick = {
                                        onDismiss()
                                        onToggleLyrics()
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (onOpenFullLyrics != null) {
                                DiscMenuGridTile(
                                    icon = Icons.Rounded.ContentCopy,
                                    label = strings.copyLyricsAction,
                                    fill = tileFill,
                                    border = tileBorder,
                                    compact = compact,
                                    onClick = {
                                        onDismiss()
                                        onOpenFullLyrics()
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    if (onOpenCustomLyrics != null) {
                        DiscMenuGridTile(
                            icon = Icons.Rounded.Edit,
                            label = if (isLocalTrack) strings.editLyricsAction() else strings.customLyricsTitle(),
                            fill = tileFill,
                            border = tileBorder,
                            compact = compact,
                            onClick = {
                                onDismiss()
                                onOpenCustomLyrics()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Playback & Sleep timer chips
                if (onToggleShuffle != null || onCycleRepeat != null || onSetSleepTimerMinutes != null || onCancelSleepTimer != null) {
                    val sleepBadge = when {
                        sleepTimerState.untilTrackEnd -> strings.sleepTimerEndOfTrack
                        sleepTimerState.remainingMs != null && sleepTimerState.remainingMs > 0L ->
                            strings.formatSleepTimerRemaining(sleepTimerState.remainingMs)
                        else -> null
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (onToggleShuffle != null && isShuffleEnabled != null) {
                            DiscCompactChip(
                                icon = Icons.Rounded.Shuffle,
                                label = strings.shuffleModeLabel(isShuffleEnabled),
                                active = isShuffleEnabled,
                                fill = tileFill,
                                border = tileBorder,
                                onClick = onToggleShuffle,
                            )
                        }
                        if (onCycleRepeat != null && repeatMode != null) {
                            DiscCompactChip(
                                icon = if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                label = strings.repeatModeLabel(repeatMode),
                                active = repeatMode != RepeatMode.OFF,
                                fill = tileFill,
                                border = tileBorder,
                                onClick = onCycleRepeat,
                            )
                        }
                        if (onSetSleepTimerMinutes != null || onCancelSleepTimer != null) {
                            DiscCompactChip(
                                icon = SleepMoonIconVector,
                                label = sleepBadge ?: strings.sleepTimerTitle,
                                active = sleepTimerState.isActive,
                                fill = tileFill,
                                border = tileBorder,
                                onClick = { showSleepOptions = !showSleepOptions },
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = showSleepOptions,
                        enter = PlatterMotion.ExpandEnter,
                        exit = PlatterMotion.ExpandExit,
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            listOf(10, 15, 30, 60).forEach { min ->
                                DiscCompactChip(
                                    icon = null,
                                    label = "${min}m",
                                    active = false,
                                    fill = tileFill,
                                    border = tileBorder,
                                    onClick = {
                                        onSetSleepTimerMinutes?.invoke(min)
                                        showSleepOptions = false
                                    },
                                )
                            }
                            if (onSetSleepTimerEndOfTrack != null) {
                                DiscCompactChip(
                                    icon = null,
                                    label = strings.sleepTimerEndOfTrack,
                                    active = sleepTimerState.untilTrackEnd,
                                    fill = tileFill,
                                    border = tileBorder,
                                    onClick = {
                                        onSetSleepTimerEndOfTrack()
                                        showSleepOptions = false
                                    },
                                )
                            }
                            if (sleepTimerState.isActive && onCancelSleepTimer != null) {
                                DiscCompactChip(
                                    icon = Icons.Rounded.Close,
                                    label = strings.sleepTimerOff,
                                    active = true,
                                    fill = colorScheme.error.copy(alpha = 0.16f),
                                    border = BorderStroke(0.75.dp, colorScheme.error.copy(alpha = 0.45f)),
                                    onClick = {
                                        onCancelSleepTimer()
                                        showSleepOptions = false
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
    }
}

@Composable
private fun DiscQuickActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    active: Boolean,
    fill: Color,
    border: BorderStroke,
    height: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val deckColors = LocalPlatterDeckColors.current
    val resolvedFill = if (active) tint.copy(alpha = if (deckColors.isDark) 0.22f else 0.16f) else fill
    val resolvedBorder = if (active) BorderStroke(0.8.dp, tint.copy(alpha = 0.52f)) else border
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = resolvedFill,
        border = resolvedBorder,
        modifier = modifier.height(height),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(17.dp),
            )
            Text(
                text = label,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DiscMenuGridTile(
    icon: ImageVector,
    label: String,
    fill: Color,
    border: BorderStroke,
    compact: Boolean,
    accent: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val contentColor = if (accent) colorScheme.primary else colorScheme.onSurface
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (accent) colorScheme.primary.copy(alpha = 0.16f) else fill,
        border = if (accent) BorderStroke(0.8.dp, colorScheme.primary.copy(alpha = 0.45f)) else border,
        modifier = modifier.height(if (compact) 36.dp else 40.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (accent) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (compact) 14.dp else 15.dp),
            )
            Text(
                text = label,
                fontSize = if (compact) 10.5.sp else 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DiscMenuGroupedRow(
    icon: ImageVector,
    label: String,
    compact: Boolean,
    badge: String? = null,
    accent: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(if (compact) 36.dp else 40.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (accent) colorScheme.primary else colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            fontSize = if (compact) 11.5.sp else 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (accent) colorScheme.primary else colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!badge.isNullOrBlank()) {
            Surface(
                shape = CircleShape,
                color = colorScheme.primary.copy(alpha = 0.18f),
            ) {
                Text(
                    text = badge,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(17.dp),
        )
    }
}

@Composable
private fun DiscCompactChip(
    icon: ImageVector?,
    label: String,
    active: Boolean,
    fill: Color,
    border: BorderStroke,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (active) colorScheme.primary.copy(alpha = 0.22f) else fill,
        border = if (active) BorderStroke(0.8.dp, colorScheme.primary.copy(alpha = 0.50f)) else border,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (active) colorScheme.primary else colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (active) colorScheme.primary else colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
