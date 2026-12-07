package com.platter.music.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.platter.music.domain.model.RepeatMode
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlass
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Wraps any Repeat icon button so short tap cycles repeat mode, while holding for 1.5s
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
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    var menuExpanded by remember { mutableStateOf(false) }
    val latestEnabled by rememberUpdatedState(enabled)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val latestOnCycleRepeat by rememberUpdatedState(onCycleRepeat)

    Box(
        modifier = modifier.pointerInput(Unit) {
            val touchSlopPx = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (!latestEnabled) return@awaitEachGesture
                down.consume()
                var movedPastSlop = false
                val timedOut = withTimeoutOrNull(1_500L) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                        if (!change.pressed) {
                            change.consume()
                            return@withTimeoutOrNull false
                        }
                        if (hypot(change.position.x - down.position.x, change.position.y - down.position.y) > touchSlopPx) {
                            movedPastSlop = true
                            return@withTimeoutOrNull false
                        }
                        change.consume()
                    }
                } == null
                if (timedOut) {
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
                    latestOnCycleRepeat()
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        content()

        if (menuExpanded) {
            val yOffPx = with(density) { if (popupAbove) (-198).dp.roundToPx() else 52.dp.roundToPx() }
            val menuShape = RoundedCornerShape(18.dp)
            Popup(
                alignment = if (popupAbove) Alignment.TopEnd else Alignment.TopStart,
                offset = IntOffset(0, yOffPx),
                onDismissRequest = { menuExpanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                Surface(
                    shape = menuShape,
                    color = if (deckColors.isDark) {
                        Color(0xFF172230).copy(alpha = 0.94f)
                    } else {
                        Color(0xFFF6F8FC).copy(alpha = 0.96f)
                    },
                    border = BorderStroke(
                        width = 0.8.dp,
                        color = Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.65f),
                    ),
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .width(214.dp)
                        .liquidGlass(
                            cornerRadius = 18.dp,
                            isDark = deckColors.isDark,
                            tint = colorScheme.primary.copy(alpha = 0.24f),
                            strong = true,
                            useContentBackdrop = false,
                            blurRadius = 0.dp,
                            refractionThickness = 14.dp,
                            dispersion = 3.8f,
                            shapeOverride = menuShape,
                        ),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        RepeatHoldMenuItem(
                            icon = Icons.Rounded.RepeatOne,
                            label = strings.repeatTrackLabel,
                            active = repeatMode == RepeatMode.ONE,
                            onClick = {
                                menuExpanded = false
                                onSetRepeatMode(if (repeatMode == RepeatMode.ONE) RepeatMode.OFF else RepeatMode.ONE)
                            },
                        )
                        RepeatMenuDivider(deckColors.isDark)
                        RepeatHoldMenuItem(
                            icon = Icons.Rounded.Repeat,
                            label = strings.repeatListLabel,
                            active = repeatMode == RepeatMode.ALL,
                            onClick = {
                                menuExpanded = false
                                onSetRepeatMode(if (repeatMode == RepeatMode.ALL) RepeatMode.OFF else RepeatMode.ALL)
                            },
                        )
                        RepeatMenuDivider(deckColors.isDark)
                        RepeatHoldMenuItem(
                            icon = Icons.Rounded.Shuffle,
                            label = strings.shuffleListLabel,
                            active = isShuffleEnabled,
                            onClick = {
                                menuExpanded = false
                                onShuffleQueue()
                            },
                        )
                        RepeatMenuDivider(deckColors.isDark)
                        RepeatHoldMenuItem(
                            icon = Icons.Rounded.SwapVert,
                            label = strings.reverseOrderLabel,
                            active = false,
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

@Composable
private fun RepeatHoldMenuItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val tint = if (active) colorScheme.primary else colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun RepeatMenuDivider(isDark: Boolean) {
    HorizontalDivider(
        thickness = 0.6.dp,
        color = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f),
    )
}
