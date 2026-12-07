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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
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
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.modalGlassContainerColor
import kotlin.math.hypot

private const val REPEAT_HOLD_DURATION_MS = 500L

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

    var menuExpanded by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }
    val latestEnabled by rememberUpdatedState(enabled)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val latestOnCycleRepeat by rememberUpdatedState(onCycleRepeat)

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "repeatHoldPressScale",
    )

    val menuVisibleState = remember { MutableTransitionState(false) }
    LaunchedEffect(menuExpanded) {
        menuVisibleState.targetState = menuExpanded
    }

    Box(
        modifier = modifier
            .graphicsLayer {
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
                            menuExpanded = true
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
            val menuShape = RoundedCornerShape(22.dp)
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
                    Surface(
                        shape = menuShape,
                        color = modalGlassContainerColor(deckColors.isDark, moderateGlass),
                        border = BorderStroke(
                            width = 0.9.dp,
                            color = Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.58f),
                        ),
                        shadowElevation = 18.dp,
                        modifier = Modifier
                            .width(226.dp)
                            .liquidGlass(
                                cornerRadius = 22.dp,
                                isDark = deckColors.isDark,
                                tint = colorScheme.primary,
                                strong = true,
                                useContentBackdrop = false,
                                blurRadius = 0.dp,
                                refractionThickness = 16.dp,
                                dispersion = 4.2f,
                                glareFactor = 0.22f,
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
                                    menuExpanded = false
                                    onSetRepeatMode(if (repeatMode == RepeatMode.ONE) RepeatMode.OFF else RepeatMode.ONE)
                                },
                            )
                            RepeatHoldMenuItem(
                                icon = Icons.Rounded.Repeat,
                                label = strings.repeatListLabel,
                                active = repeatMode == RepeatMode.ALL,
                                isDark = deckColors.isDark,
                                onClick = {
                                    menuExpanded = false
                                    onSetRepeatMode(if (repeatMode == RepeatMode.ALL) RepeatMode.OFF else RepeatMode.ALL)
                                },
                            )
                            RepeatHoldMenuItem(
                                icon = Icons.Rounded.Shuffle,
                                label = strings.shuffleListLabel,
                                active = isShuffleEnabled,
                                isDark = deckColors.isDark,
                                onClick = {
                                    menuExpanded = false
                                    onShuffleQueue()
                                },
                            )
                            RepeatHoldMenuItem(
                                icon = Icons.Rounded.SwapVert,
                                label = strings.reverseOrderLabel,
                                active = false,
                                isDark = deckColors.isDark,
                                onClick = {
                                    menuExpanded = false
                                    onReverseQueue()
                                },
                            )
                        }
                    }
                }
            }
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
