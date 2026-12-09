package com.platter.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

@Stable
class VerticalSheetSwipeState(
    val dragOffsetY: Animatable<Float, *>,
    val nestedScrollConnection: NestedScrollConnection,
    val handleDragModifier: Modifier,
    private val scope: CoroutineScope,
    private val dismissThresholdPx: Float,
    private val fallbackDismissTargetPx: Float,
    private val onStartDismiss: () -> Unit,
) {
    var sheetHeightPx by mutableFloatStateOf(0f)
    var isDismissing by mutableStateOf(false)
        internal set

    fun reset() {
        isDismissing = false
        scope.launch { dragOffsetY.snapTo(0f) }
    }

    fun dismissFromDrag() {
        if (isDismissing) return
        isDismissing = true
        scope.launch {
            val targetY = sheetHeightPx.takeIf { it > 0f } ?: fallbackDismissTargetPx
            dragOffsetY.animateTo(targetValue = targetY, animationSpec = tween(165))
            onStartDismiss()
        }
    }
}

/**
 * Shared vertical drag-to-dismiss controller for floating Liquid Glass sheets with scrollable content.
 * Uses invariant root coordinates for handle drags so attaching [handleDragModifier] inside a
 * translated `Surface` never causes coordinate oscillation, while [nestedScrollConnection] should
 * be placed on an un-translated outer wrapper box.
 */
@Composable
fun rememberVerticalSheetSwipeState(
    dismissThreshold: Dp = 88.dp,
    isAtTop: () -> Boolean,
    isScrollInProgress: () -> Boolean,
    onDismiss: () -> Unit,
): VerticalSheetSwipeState {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val dismissThresholdPx = with(density) { dismissThreshold.toPx() }
    val minFlingDragPx = with(density) { 8.dp.toPx() }
    val preFlingVelocityPx = with(density) { 260.dp.toPx() }
    val handleFlingVelocityPx = with(density) { 290.dp.toPx() }
    val fallbackDismissTargetPx = with(density) { 480.dp.toPx() }
    val dragOffsetY = remember { Animatable(0f) }
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestIsAtTop by rememberUpdatedState(isAtTop)
    val latestIsScrollInProgress by rememberUpdatedState(isScrollInProgress)
    var handleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var isFlingSettling by remember { mutableStateOf(false) }

    lateinit var state: VerticalSheetSwipeState

    val nestedScrollConnection = remember(dismissThresholdPx, minFlingDragPx, preFlingVelocityPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && dragOffsetY.value > 0f && available.y < 0f) {
                    val consumedY = maxOf(available.y, -dragOffsetY.value)
                    val next = (dragOffsetY.value + consumedY).coerceAtLeast(0f)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffsetY.snapTo(next) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f && latestIsAtTop()) {
                    val next = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffsetY.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetY.value > 0f) {
                    isFlingSettling = true
                    try {
                        if (dragOffsetY.value >= dismissThresholdPx ||
                            (available.y > preFlingVelocityPx && dragOffsetY.value > minFlingDragPx)
                        ) {
                            state.dismissFromDrag()
                        } else {
                            dragOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
                                initialVelocity = available.y.coerceAtLeast(0f),
                            )
                        }
                    } finally {
                        isFlingSettling = false
                    }
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val handleDragModifier = remember(dismissThresholdPx, minFlingDragPx, handleFlingVelocityPx) {
        Modifier
            .onGloballyPositioned { handleCoords = it }
            .pointerInput(dismissThresholdPx) {
                val velTracker = VelocityTracker()
                var startRootY = 0f
                var prevRootY = 0f
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        velTracker.resetTracking()
                        val coords = handleCoords?.takeIf { it.isAttached }
                        val rootOffset = coords?.localToRoot(startOffset) ?: startOffset
                        startRootY = rootOffset.y
                        prevRootY = rootOffset.y
                    },
                    onDragEnd = {
                        val vy = velTracker.calculateVelocity().y
                        if (dragOffsetY.value >= dismissThresholdPx ||
                            (vy > handleFlingVelocityPx && dragOffsetY.value > minFlingDragPx)
                        ) {
                            state.dismissFromDrag()
                        } else {
                            scope.launch {
                                dragOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
                                    initialVelocity = vy.coerceAtLeast(0f),
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffsetY.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow))
                        }
                    },
                ) { change, dragAmount ->
                    change.consume()
                    val coords = handleCoords?.takeIf { it.isAttached }
                    val rootPos = coords?.localToRoot(change.position) ?: change.position
                    val deltaY = if (coords != null) (rootPos.y - prevRootY) else dragAmount
                    prevRootY = rootPos.y
                    velTracker.addPosition(change.uptimeMillis, Offset(rootPos.x, rootPos.y - startRootY))
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        dragOffsetY.snapTo((dragOffsetY.value + deltaY).coerceAtLeast(0f))
                    }
                }
            }
    }

    state = remember(dragOffsetY, nestedScrollConnection, handleDragModifier) {
        VerticalSheetSwipeState(
            dragOffsetY = dragOffsetY,
            nestedScrollConnection = nestedScrollConnection,
            handleDragModifier = handleDragModifier,
            scope = scope,
            dismissThresholdPx = dismissThresholdPx,
            fallbackDismissTargetPx = fallbackDismissTargetPx,
            onStartDismiss = { latestOnDismiss() },
        )
    }

    LaunchedEffect(Unit) {
        snapshotFlow { latestIsScrollInProgress() }.collect { scrolling ->
            if (!scrolling && !state.isDismissing && !isFlingSettling && dragOffsetY.value > 0f) {
                if (dragOffsetY.value >= dismissThresholdPx) {
                    state.dismissFromDrag()
                } else {
                    dragOffsetY.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow))
                }
            }
        }
    }

    return state
}
