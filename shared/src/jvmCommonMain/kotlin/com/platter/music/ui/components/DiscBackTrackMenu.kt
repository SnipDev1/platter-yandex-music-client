package com.platter.music.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.data.api.RztLookupState
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.playback.SleepTimerState
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.ui.player.computeDiscFlipBackPose
import com.platter.music.ui.player.computeDiscFlipThicknessPx
import com.platter.music.ui.player.computeDiscToSquareCornerDp
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlass
import kotlin.math.PI
import kotlin.math.sin

/**
 * Strictly circular flip-side menu rendered directly inside the vinyl disc bounds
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
    onScrubFlipEnd: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val isLocalTrack = track.id.startsWith("local_")
    val isUploadedTrack = track.id.startsWith("up_")
    var showSleepOptions by remember { mutableStateOf(false) }
    var showArtistPicker by remember(track.id) { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val menuNestedScroll = remember(scrollState, onScrubFlipDelta, onScrubFlipEnd, uiActions.isDesktop) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!uiActions.isDesktop && source == NestedScrollSource.UserInput && scrollState.value == 0 && available.y > 0f && onScrubFlipDelta != null) {
                    onScrubFlipDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!uiActions.isDesktop && source == NestedScrollSource.UserInput && scrollState.value == 0 && available.y > 0f && onScrubFlipDelta != null) {
                    onScrubFlipDelta(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!uiActions.isDesktop && scrollState.value == 0 && available.y > 0f && onScrubFlipEnd != null) {
                    onScrubFlipEnd()
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    PlatformBackHandler(
        onBack = {
            if (showArtistPicker) showArtistPicker = false else onDismiss()
        },
    )

    val discBase = if (deckColors.isDark) {
        lerp(Color(0xFF0A0E16), tintColor, 0.16f)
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
    val rimColor = Color.White.copy(alpha = if (deckColors.isDark) 0.22f else 0.72f)
    val pillFill = Color.White.copy(alpha = if (deckColors.isDark) 0.09f else 0.56f)
    val pillBorder = BorderStroke(0.75.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.62f))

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
                    color = discBase.copy(alpha = if (deckColors.isDark) 0.14f else 0.22f),
                )
            }
            .border(1.dp, rimColor, morphShape)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        val diam = minOf(maxWidth, maxHeight)
        val hPad = 14.dp
        val vPad = 10.dp
        val compact = diam < 290.dp
        val canScroll by remember { derivedStateOf { scrollState.maxValue > 0 } }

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
                                    0.12f to Color.Black,
                                    0.88f to Color.Black,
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
                .verticalScroll(scrollState)
                .padding(horizontal = hPad, vertical = vPad),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        ) {
            // Drag handle to flip back to disc front
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { onScrubFlipEnd?.invoke() },
                            onDragCancel = { onScrubFlipEnd?.invoke() },
                        ) { change, dragAmount ->
                            change.consume()
                            onScrubFlipDelta?.invoke(dragAmount)
                        }
                    }
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
                )
            }

            // Desktop-only close button (mobile uses swipe-down or back)
            if (uiActions.isDesktop) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(pillFill)
                        .border(0.7.dp, rimColor.copy(alpha = 0.55f), CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.close,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            // Quick circular icon actions row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DiscQuickIconBtn(
                    icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    tint = if (isLiked) LikedPink else colorScheme.onSurface,
                    active = isLiked,
                    size = if (compact) 34.dp else 38.dp,
                    onClick = onToggleLike,
                )
                Surface(
                    onClick = onToggleDislike,
                    shape = CircleShape,
                    color = if (isDisliked) colorScheme.error.copy(alpha = 0.18f) else pillFill,
                    border = if (isDisliked) BorderStroke(0.8.dp, colorScheme.error.copy(alpha = 0.55f)) else pillBorder,
                    modifier = Modifier.size(if (compact) 34.dp else 38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CrossedHeartIcon(
                            isDisliked = isDisliked,
                            tint = if (isDisliked) colorScheme.error else colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (!isLocalTrack) {
                    DiscQuickIconBtn(
                        icon = if (isOffline) DownloadedTrayIconVector else Icons.Rounded.Download,
                        tint = if (isOffline) colorScheme.primary else colorScheme.onSurface,
                        active = isOffline,
                        size = if (compact) 34.dp else 38.dp,
                        onClick = onDownload,
                    )
                }
                if (onOpenShareSheet != null) {
                    DiscQuickIconBtn(
                        icon = Icons.Rounded.Share,
                        tint = colorScheme.onSurface,
                        active = false,
                        size = if (compact) 34.dp else 38.dp,
                        onClick = onOpenShareSheet,
                    )
                }
                if (onOpenComments != null && !isLocalTrack) {
                    DiscQuickIconBtn(
                        icon = Icons.Rounded.ChatBubbleOutline,
                        tint = if (commentsCount > 0) colorScheme.primary else colorScheme.onSurface,
                        active = commentsCount > 0,
                        size = if (compact) 34.dp else 38.dp,
                        onClick = onOpenComments,
                    )
                }
                DiscQuickIconBtn(
                    icon = Icons.Rounded.Info,
                    tint = colorScheme.onSurface,
                    active = false,
                    size = if (compact) 34.dp else 38.dp,
                    onClick = {
                        onDismiss()
                        onOpenDetails()
                    },
                )
            }

            if (showArtistPicker && track.artistRefs.size > 1) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    track.artistRefs.forEach { ref ->
                        DiscMenuPillRow(
                            icon = Icons.Rounded.Person,
                            label = ref.name,
                            fill = pillFill,
                            border = pillBorder,
                            compact = compact,
                            onClick = {
                                showArtistPicker = false
                                onDismiss()
                                onOpenArtist(ref.id, ref.name)
                            },
                        )
                    }
                }
            } else {
                // Playback mode pills if available
                if (onToggleShuffle != null || onCycleRepeat != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onToggleShuffle != null && isShuffleEnabled != null) {
                            DiscCompactChip(
                                icon = Icons.Rounded.Shuffle,
                                label = strings.shuffleModeLabel(isShuffleEnabled),
                                active = isShuffleEnabled,
                                fill = pillFill,
                                border = pillBorder,
                                onClick = onToggleShuffle,
                            )
                        }
                        if (onCycleRepeat != null && repeatMode != null) {
                            DiscCompactChip(
                                icon = if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                label = strings.repeatModeLabel(repeatMode),
                                active = repeatMode != RepeatMode.OFF,
                                fill = pillFill,
                                border = pillBorder,
                                onClick = onCycleRepeat,
                            )
                        }
                    }
                }

                // Core menu actions
                if (canEnqueueInRoom && canEditQueue) {
                    DiscMenuPillRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        label = strings.playNextAction,
                        fill = pillFill,
                        border = pillBorder,
                        compact = compact,
                        onClick = {
                            onPlayNext()
                            onDismiss()
                        },
                    )
                    DiscMenuPillRow(
                        icon = Icons.Rounded.AddToQueue,
                        label = strings.addToQueueAction,
                        fill = pillFill,
                        border = pillBorder,
                        compact = compact,
                        onClick = {
                            onAddToQueue()
                            onDismiss()
                        },
                    )
                }

                DiscMenuPillRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = strings.addToPlaylistAction,
                    fill = pillFill,
                    border = pillBorder,
                    compact = compact,
                    onClick = {
                        onAddToPlaylist()
                        onDismiss()
                    },
                )

                if (track.artistRefs.isNotEmpty()) {
                    DiscMenuPillRow(
                        icon = Icons.Rounded.Person,
                        label = if (track.artistRefs.size == 1) track.artistRefs.first().name else strings.artistsCaps,
                        fill = pillFill,
                        border = pillBorder,
                        compact = compact,
                        onClick = {
                            if (track.artistRefs.size == 1) {
                                val ref = track.artistRefs.first()
                                onDismiss()
                                onOpenArtist(ref.id, ref.name)
                            } else {
                                showArtistPicker = true
                            }
                        },
                    )
                }

                if (!track.albumId.isNullOrBlank()) {
                    DiscMenuPillRow(
                        icon = Icons.Rounded.Album,
                        label = track.albumTitle?.takeIf { it.isNotBlank() } ?: strings.openAlbum,
                        fill = pillFill,
                        border = pillBorder,
                        compact = compact,
                        onClick = {
                            onDismiss()
                            onOpenAlbum()
                        },
                    )
                }

                if (!isLocalTrack && !isUploadedTrack && !playbackLocked) {
                    DiscMenuPillRow(
                        icon = Icons.Rounded.GraphicEq,
                        label = strings.myWaveTitle,
                        fill = pillFill,
                        border = pillBorder,
                        compact = compact,
                        accent = true,
                        onClick = {
                            onDismiss()
                            onStartWave()
                        },
                    )
                }

                if (onToggleLyrics != null) {
                    DiscMenuPillRow(
                        icon = Icons.Rounded.Lyrics,
                        label = strings.showLyricsAction,
                        fill = pillFill,
                        border = pillBorder,
                        compact = compact,
                        onClick = {
                            onDismiss()
                            onToggleLyrics()
                        },
                    )
                }

                if (onOpenFullLyrics != null) {
                    DiscMenuPillRow(
                        icon = Icons.Rounded.Lyrics,
                        label = strings.lyricsDesc,
                        fill = pillFill,
                        border = pillBorder,
                        compact = compact,
                        onClick = {
                            onDismiss()
                            onOpenFullLyrics()
                        },
                    )
                }

                if (onOpenCustomLyrics != null) {
                    DiscMenuPillRow(
                        icon = Icons.Rounded.Lyrics,
                        label = if (isLocalTrack) strings.editLyricsAction() else strings.customLyricsTitle(),
                        fill = pillFill,
                        border = pillBorder,
                        compact = compact,
                        onClick = {
                            onDismiss()
                            onOpenCustomLyrics()
                        },
                    )
                }

                if (!isLocalTrack && !isUploadedTrack) {
                    DiscMenuPillRow(
                        icon = Icons.Rounded.Star,
                        label = when (rztState) {
                            is RztLookupState.Found -> {
                                val sc = rztState.release.totalScore
                                if (sc != null) "${strings.rztTitle} · $sc/90" else strings.rztTitle
                            }
                            else -> strings.rztTitle
                        },
                        fill = pillFill,
                        border = pillBorder,
                        compact = compact,
                        onClick = {
                            onDismiss()
                            onOpenRzt()
                        },
                    )
                }

                if (onSetSleepTimerMinutes != null || onCancelSleepTimer != null) {
                    val sleepActive = sleepTimerState.isActive
                    DiscMenuPillRow(
                        icon = Icons.Rounded.Info,
                        label = strings.sleepTimerTitle,
                        fill = if (sleepActive) colorScheme.primary.copy(alpha = 0.22f) else pillFill,
                        border = pillBorder,
                        compact = compact,
                        accent = sleepActive,
                        onClick = { showSleepOptions = !showSleepOptions },
                    )
                    if (showSleepOptions) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            listOf(10, 15, 30, 60).forEach { min ->
                                DiscCompactChip(
                                    icon = null,
                                    label = "${min}m",
                                    active = false,
                                    fill = pillFill,
                                    border = pillBorder,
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
                                    fill = pillFill,
                                    border = pillBorder,
                                    onClick = {
                                        onSetSleepTimerEndOfTrack()
                                        showSleepOptions = false
                                    },
                                )
                            }
                            if (sleepActive && onCancelSleepTimer != null) {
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

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DiscQuickIconBtn(
    icon: ImageVector,
    tint: Color,
    active: Boolean,
    size: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    val deckColors = LocalPlatterDeckColors.current
    val fill = if (active) tint.copy(alpha = if (deckColors.isDark) 0.22f else 0.16f) else Color.White.copy(alpha = if (deckColors.isDark) 0.09f else 0.56f)
    val border = if (active) tint.copy(alpha = 0.52f) else Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.62f)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = fill,
        border = BorderStroke(0.8.dp, border),
        modifier = Modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun DiscMenuPillRow(
    icon: ImageVector,
    label: String,
    fill: Color,
    border: BorderStroke,
    compact: Boolean,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val contentColor = if (accent) colorScheme.primary else colorScheme.onSurface
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (accent) colorScheme.primary.copy(alpha = 0.16f) else fill,
        border = if (accent) BorderStroke(0.8.dp, colorScheme.primary.copy(alpha = 0.45f)) else border,
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 32.dp else 36.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (accent) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (compact) 15.dp else 16.dp),
            )
            Text(
                text = label,
                fontSize = if (compact) 11.5.sp else 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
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
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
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
            )
        }
    }
}
