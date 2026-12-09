package com.platter.music.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick as semanticsOnClick
import androidx.compose.ui.semantics.onLongClick as semanticsOnLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.platter.music.domain.model.RepeatMode
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.modalGlassContainerColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val REPEAT_HOLD_DURATION_MS = 500L

data class RepeatHoldMenuRequest(
    val anchorBounds: Rect,
    val popupAbove: Boolean,
    val repeatMode: RepeatMode,
    val isShuffleEnabled: Boolean = false,
    val isReverseOrderEnabled: Boolean = false,
    val onSetRepeatMode: (RepeatMode) -> Unit,
    val onShuffleQueue: () -> Unit,
    val onReverseQueue: () -> Unit,
)

val LocalOpenRepeatHoldMenu = compositionLocalOf<((RepeatHoldMenuRequest) -> Unit)?> { null }

private class RepeatMenuPositionProvider(
    private val popupAbove: Boolean,
    private val gapPx: Int,
    private val edgeMarginPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val preferredX = if (anchorBounds.center.x >= windowSize.width / 2) {
            anchorBounds.right - popupContentSize.width
        } else {
            anchorBounds.left
        }
        val x = preferredX.coerceIn(edgeMarginPx, maxX)
        val aboveY = anchorBounds.top - gapPx - popupContentSize.height
        val belowY = anchorBounds.bottom + gapPx
        val maxY = (windowSize.height - popupContentSize.height - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val y = if (popupAbove) {
            if (aboveY >= edgeMarginPx) aboveY else belowY.coerceIn(edgeMarginPx, maxY)
        } else {
            if (belowY <= maxY) belowY else aboveY.coerceIn(edgeMarginPx, maxY)
        }
        return IntOffset(x, y)
    }
}

/**
 * Wraps any Repeat icon button so short tap cycles repeat mode, while holding for 0.5s
 * opens a Liquid Glass popup menu for Repeat Track / Repeat List / Shuffle List / Reverse Order.
 */
@Composable
fun RepeatHoldContainer(
    repeatMode: RepeatMode,
    isShuffleEnabled: Boolean,
    isReverseOrderEnabled: Boolean = false,
    enabled: Boolean,
    hapticsEnabled: Boolean,
    onCycleRepeat: () -> Unit,
    onSetRepeatMode: (RepeatMode) -> Unit,
    onShuffleQueue: () -> Unit,
    onReverseQueue: () -> Unit,
    popupAbove: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val moderateGlass = LocalModerateGlass.current
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val openInWindowMenu = LocalOpenRepeatHoldMenu.current

    var menuExpanded by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }
    var anchorBounds by remember { mutableStateOf<Rect?>(null) }
    val latestEnabled by rememberUpdatedState(enabled)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val latestOnCycleRepeat by rememberUpdatedState(onCycleRepeat)
    val latestOpenHost by rememberUpdatedState(openInWindowMenu)
    val latestRepeatMode by rememberUpdatedState(repeatMode)
    val latestIsShuffleEnabled by rememberUpdatedState(isShuffleEnabled)
    val latestIsReverseOrderEnabled by rememberUpdatedState(isReverseOrderEnabled)
    val latestOnSetRepeatMode by rememberUpdatedState(onSetRepeatMode)
    val latestOnShuffleQueue by rememberUpdatedState(onShuffleQueue)
    val latestOnReverseQueue by rememberUpdatedState(onReverseQueue)

    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "repeatHoldPressScale",
    )

    val menuVisibleState = remember { MutableTransitionState(false) }
    LaunchedEffect(menuExpanded) {
        menuVisibleState.targetState = menuExpanded
    }

    fun openHoldMenu() {
        val host = latestOpenHost
        val bounds = anchorBounds
        if (host != null && bounds != null) {
            host(
                RepeatHoldMenuRequest(
                    anchorBounds = bounds,
                    popupAbove = popupAbove,
                    repeatMode = latestRepeatMode,
                    isShuffleEnabled = latestIsShuffleEnabled,
                    isReverseOrderEnabled = latestIsReverseOrderEnabled,
                    onSetRepeatMode = latestOnSetRepeatMode,
                    onShuffleQueue = latestOnShuffleQueue,
                    onReverseQueue = latestOnReverseQueue,
                ),
            )
        } else {
            menuExpanded = true
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                anchorBounds = coords.boundsInRoot()
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                semanticsOnClick {
                    if (latestEnabled) {
                        latestOnCycleRepeat()
                        true
                    } else {
                        false
                    }
                }
                semanticsOnLongClick {
                    if (latestEnabled) {
                        openHoldMenu()
                        true
                    } else {
                        false
                    }
                }
            }
            .graphicsLayer {
                val pressScale = pressScaleState.value
                scaleX = pressScale
                scaleY = pressScale
            }
            .pointerInput(Unit) {
                val holdSlopPx = viewConfiguration.touchSlop * 1.6f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!latestEnabled) return@awaitEachGesture
                    down.consume()
                    isPressed = true
                    var movedPastSlop = false
                    try {
                        val timedOut = withTimeoutOrNull(REPEAT_HOLD_DURATION_MS) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: return@withTimeoutOrNull false
                                if (!change.pressed) {
                                    change.consume()
                                    return@withTimeoutOrNull false
                                }
                                if (hypot(change.position.x - down.position.x, change.position.y - down.position.y) > holdSlopPx) {
                                    movedPastSlop = true
                                    return@withTimeoutOrNull false
                                }
                                change.consume()
                            }
                        } == null
                        if (timedOut) {
                            isPressed = false
                            if (latestHapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            openHoldMenu()
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (!change.pressed) break
                            }
                        } else if (!movedPastSlop) {
                            if (latestHapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestOnCycleRepeat()
                        }
                    } finally {
                        isPressed = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (enabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary.copy(alpha = 0.72f)),
            )
        }

        if (menuExpanded || menuVisibleState.currentState) {
            val gapPx = with(density) { 10.dp.roundToPx() }
            val edgeMarginPx = with(density) { 12.dp.roundToPx() }
            val positionProvider = remember(popupAbove, gapPx, edgeMarginPx) {
                RepeatMenuPositionProvider(
                    popupAbove = popupAbove,
                    gapPx = gapPx,
                    edgeMarginPx = edgeMarginPx,
                )
            }
            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = { menuExpanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                AnimatedVisibility(
                    visibleState = menuVisibleState,
                    enter = fadeIn(tween(150)) + scaleIn(
                        initialScale = 0.88f,
                        transformOrigin = TransformOrigin(0.5f, if (popupAbove) 1f else 0f),
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium),
                    ),
                    exit = fadeOut(tween(120)) + scaleOut(
                        targetScale = 0.90f,
                        transformOrigin = TransformOrigin(0.5f, if (popupAbove) 1f else 0f),
                        animationSpec = tween(120),
                    ),
                ) {
                    RepeatHoldMenuCard(
                        repeatMode = repeatMode,
                        isShuffleEnabled = isShuffleEnabled,
                        isReverseOrderEnabled = isReverseOrderEnabled,
                        useContentBackdrop = false,
                        onSetRepeatMode = { mode ->
                            menuExpanded = false
                            onSetRepeatMode(mode)
                        },
                        onShuffleQueue = {
                            menuExpanded = false
                            onShuffleQueue()
                        },
                        onReverseQueue = {
                            menuExpanded = false
                            onReverseQueue()
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun RepeatHoldOverlayHost(
    request: RepeatHoldMenuRequest,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var entered by remember(request) { mutableStateOf(false) }
    var isExiting by remember(request) { mutableStateOf(false) }
    var menuSize by remember { mutableStateOf(IntSize.Zero) }

    val triggerDismiss: () -> Unit = {
        if (!isExiting) {
            isExiting = true
            entered = false
            scope.launch {
                delay(125L)
                onDismiss()
            }
        }
    }
    PlatformBackHandler(onBack = triggerDismiss)
    LaunchedEffect(request) { entered = true }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val windowW = constraints.maxWidth
        val windowH = constraints.maxHeight
        val layoutDir = LocalLayoutDirection.current
        val safeInsets = WindowInsets.safeDrawing
        val gapPx = with(density) { 10.dp.roundToPx() }
        val edgeMarginPx = with(density) { 12.dp.roundToPx() }
        val minX = safeInsets.getLeft(density, layoutDir) + edgeMarginPx
        val minY = safeInsets.getTop(density) + edgeMarginPx
        val endSafePx = safeInsets.getRight(density, layoutDir) + edgeMarginPx
        val bottomSafePx = safeInsets.getBottom(density) + edgeMarginPx
        val anchor = request.anchorBounds
        val measuredW = menuSize.width.takeIf { it > 0 } ?: with(density) { 226.dp.roundToPx() }
        val measuredH = menuSize.height.takeIf { it > 0 } ?: with(density) { 196.dp.roundToPx() }
        val maxX = (windowW - measuredW - endSafePx).coerceAtLeast(minX)
        val preferredX = if (anchor.center.x >= windowW / 2f) {
            anchor.right.roundToInt() - measuredW
        } else {
            anchor.left.roundToInt()
        }
        val x = preferredX.coerceIn(minX, maxX)
        val aboveY = anchor.top.roundToInt() - gapPx - measuredH
        val belowY = anchor.bottom.roundToInt() + gapPx
        val maxY = (windowH - measuredH - bottomSafePx).coerceAtLeast(minY)
        val resolvedAbove = if (request.popupAbove) {
            aboveY >= minY
        } else {
            belowY > maxY
        }
        val y = if (resolvedAbove) {
            aboveY.coerceIn(minY, maxY)
        } else {
            belowY.coerceIn(minY, maxY)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = triggerDismiss,
                ),
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(x, y) }
                .onSizeChanged { menuSize = it },
        ) {
            AnimatedVisibility(
                visible = entered,
                enter = fadeIn(tween(150)) + scaleIn(
                    initialScale = 0.88f,
                    transformOrigin = TransformOrigin(0.5f, if (resolvedAbove) 1f else 0f),
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium),
                ),
                exit = fadeOut(tween(120)) + scaleOut(
                    targetScale = 0.90f,
                    transformOrigin = TransformOrigin(0.5f, if (resolvedAbove) 1f else 0f),
                    animationSpec = tween(120),
                ),
            ) {
                RepeatHoldMenuCard(
                    repeatMode = request.repeatMode,
                    isShuffleEnabled = request.isShuffleEnabled,
                    isReverseOrderEnabled = request.isReverseOrderEnabled,
                    useContentBackdrop = true,
                    onSetRepeatMode = { mode ->
                        triggerDismiss()
                        request.onSetRepeatMode(mode)
                    },
                    onShuffleQueue = {
                        triggerDismiss()
                        request.onShuffleQueue()
                    },
                    onReverseQueue = {
                        triggerDismiss()
                        request.onReverseQueue()
                    },
                )
            }
        }
    }
}

@Composable
private fun RepeatHoldMenuCard(
    repeatMode: RepeatMode,
    isShuffleEnabled: Boolean,
    isReverseOrderEnabled: Boolean,
    useContentBackdrop: Boolean,
    onSetRepeatMode: (RepeatMode) -> Unit,
    onShuffleQueue: () -> Unit,
    onReverseQueue: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val moderateGlass = LocalModerateGlass.current
    val strings = LocalPlatterStrings.current
    val menuShape = RoundedCornerShape(22.dp)

    Surface(
        shape = menuShape,
        color = if (useContentBackdrop) {
            Color.Transparent
        } else {
            modalGlassContainerColor(deckColors.isDark, moderateGlass)
        },
        border = BorderStroke(
            width = 0.9.dp,
            color = Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.58f),
        ),
        shadowElevation = if (useContentBackdrop) 0.dp else 18.dp,
        modifier = Modifier
            .widthIn(min = 210.dp, max = 280.dp)
            .liquidGlass(
                cornerRadius = 22.dp,
                isDark = deckColors.isDark,
                tint = colorScheme.primary.copy(alpha = 0.22f),
                strong = true,
                useContentBackdrop = useContentBackdrop,
                blurRadius = if (useContentBackdrop) 18.dp else 0.dp,
                refractionThickness = 18.dp,
                dispersion = 4.4f,
                glareFactor = 0.22f,
                fresnelFactor = 0.08f,
                shapeOverride = menuShape,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            RepeatHoldMenuItem(
                icon = Icons.Rounded.RepeatOne,
                label = strings.repeatTrackLabel,
                active = repeatMode == RepeatMode.ONE,
                isDark = deckColors.isDark,
                onClick = {
                    onSetRepeatMode(if (repeatMode == RepeatMode.ONE) RepeatMode.OFF else RepeatMode.ONE)
                },
            )
            RepeatHoldMenuItem(
                icon = Icons.Rounded.Repeat,
                label = strings.repeatListLabel,
                active = repeatMode == RepeatMode.ALL,
                isDark = deckColors.isDark,
                onClick = {
                    onSetRepeatMode(if (repeatMode == RepeatMode.ALL) RepeatMode.OFF else RepeatMode.ALL)
                },
            )
            RepeatHoldMenuItem(
                icon = Icons.Rounded.Shuffle,
                label = strings.shuffleListLabel,
                active = isShuffleEnabled,
                isDark = deckColors.isDark,
                onClick = onShuffleQueue,
            )
            RepeatHoldMenuItem(
                icon = Icons.Rounded.SwapVert,
                label = strings.reverseOrderLabel,
                active = isReverseOrderEnabled,
                isDark = deckColors.isDark,
                onClick = onReverseQueue,
            )
        }
    }
}

@Composable
private fun RepeatHoldMenuItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val itemShape = RoundedCornerShape(15.dp)
    val contentTint = if (active) colorScheme.primary else colorScheme.onSurface
    val rowBg = if (active) {
        colorScheme.primary.copy(alpha = if (isDark) 0.22f else 0.15f)
    } else {
        Color.Transparent
    }
    val rowBorder = if (active) {
        Modifier.border(0.9.dp, colorScheme.primary.copy(alpha = 0.50f), itemShape)
    } else {
        Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(itemShape)
            .background(rowBg)
            .then(rowBorder)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    if (active) {
                        colorScheme.primary.copy(alpha = if (isDark) 0.28f else 0.20f)
                    } else {
                        Color.White.copy(alpha = if (isDark) 0.08f else 0.42f)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = contentTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (active) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
