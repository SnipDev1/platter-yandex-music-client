package com.platter.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Rubber-band curve mapping raw overscroll pull distance into a bounded visual offset. */
internal fun computeJellyOverscrollOffset(rawPullPx: Float, maxPx: Float): Float {
    if (maxPx <= 0f || rawPullPx == 0f) return 0f
    val sign = if (rawPullPx >= 0f) 1f else -1f
    val absPull = abs(rawPullPx)
    return sign * maxPx * (absPull / (absPull + maxPx * 1.65f))
}

@Composable
fun rememberPlatterFlingBehavior(): FlingBehavior = remember {
    val decay = exponentialDecay<Float>(frictionMultiplier = 0.85f)
    object : FlingBehavior {
        override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
            if (abs(initialVelocity) <= 1f) return initialVelocity
            var lastValue = 0f
            var remainingVelocity = initialVelocity
            AnimationState(initialValue = 0f, initialVelocity = initialVelocity).animateDecay(decay) {
                val delta = value - lastValue
                val consumed = scrollBy(delta)
                lastValue = value
                remainingVelocity = velocity
                if (abs(delta - consumed) > 0.5f) {
                    cancelAnimation()
                }
            }
            return remainingVelocity
        }
    }
}

/**
 * Applies smooth elastic jelly overscroll feedback via graphicsLayer without modifying layout size.
 * The nestedScroll connection sits outside graphicsLayer so it observes leftover deltas cleanly.
 */
fun Modifier.platterJellyOverscroll(
    orientation: Orientation = Orientation.Vertical,
    allowStartBounce: Boolean = true,
    allowEndBounce: Boolean = true,
    maxOffsetDp: Dp = 56.dp,
): Modifier = composed {
    if (!allowStartBounce && !allowEndBounce) return@composed this
    val density = LocalDensity.current
    val maxOffsetPx = remember(density, maxOffsetDp) { with(density) { maxOffsetDp.toPx() } }
    val pullPx = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val settleJobRef = remember { arrayOfNulls<Job>(1) }
    val isVertical = orientation == Orientation.Vertical

    fun axis(offset: Offset): Float = if (isVertical) offset.y else offset.x
    fun axis(velocity: Velocity): Float = if (isVertical) velocity.y else velocity.x
    fun toOffset(delta: Float): Offset = if (isVertical) Offset(0f, delta) else Offset(delta, 0f)
    fun toVelocity(v: Float): Velocity = if (isVertical) Velocity(0f, v) else Velocity(v, 0f)
    fun allowed(value: Float): Boolean =
        (value > 0f && allowStartBounce) || (value < 0f && allowEndBounce)

    fun settleToZero(initialVelocity: Float = 0f) {
        if (pullPx.value == 0f && initialVelocity == 0f) return
        settleJobRef[0]?.cancel()
        settleJobRef[0] = scope.launch {
            pullPx.animateTo(
                targetValue = 0f,
                initialVelocity = initialVelocity,
                animationSpec = spring(
                    dampingRatio = 0.66f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    val connection = remember(isVertical, allowStartBounce, allowEndBounce, maxOffsetPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val current = pullPx.value
                val delta = axis(available)
                if (current == 0f || delta == 0f) return Offset.Zero
                val unwinding = (current > 0f && delta < 0f) || (current < 0f && delta > 0f)
                if (!unwinding) return Offset.Zero
                settleJobRef[0]?.cancel()
                val next = if (current > 0f) (current + delta).coerceAtLeast(0f) else (current + delta).coerceAtMost(0f)
                val consumed = next - current
                scope.launch(start = CoroutineStart.UNDISPATCHED) { pullPx.snapTo(next) }
                return toOffset(consumed)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val delta = axis(available)
                if (delta == 0f || !allowed(delta)) return Offset.Zero
                settleJobRef[0]?.cancel()
                val next = (pullPx.value + delta).coerceIn(-maxOffsetPx * 4f, maxOffsetPx * 4f)
                scope.launch(start = CoroutineStart.UNDISPATCHED) { pullPx.snapTo(next) }
                return available
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val current = pullPx.value
                if (current != 0f) {
                    val v = axis(available)
                    settleToZero(if ((current > 0f && v < 0f) || (current < 0f && v > 0f)) v * 0.25f else 0f)
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val leftover = axis(available)
                if (abs(leftover) > 120f && allowed(leftover)) {
                    val impulse = (leftover * 0.045f).coerceIn(-maxOffsetPx * 1.4f, maxOffsetPx * 1.4f)
                    settleJobRef[0]?.cancel()
                    settleJobRef[0] = scope.launch {
                        pullPx.animateTo(
                            targetValue = impulse,
                            animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessHigh),
                        )
                        pullPx.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.66f, stiffness = Spring.StiffnessMediumLow),
                        )
                    }
                    return toVelocity(leftover * 0.5f)
                } else if (pullPx.value != 0f) {
                    settleToZero()
                }
                return Velocity.Zero
            }
        }
    }

    this
        .nestedScroll(connection)
        .graphicsLayer {
            val visual = computeJellyOverscrollOffset(pullPx.value, maxOffsetPx)
            if (visual == 0f) return@graphicsLayer
            val stretch = 1f + (abs(visual) / maxOffsetPx).coerceIn(0f, 1f) * 0.025f
            if (isVertical) {
                translationY = visual
                scaleY = stretch
                transformOrigin = TransformOrigin(0.5f, if (visual > 0f) 0f else 1f)
            } else {
                translationX = visual
                scaleX = stretch
                transformOrigin = TransformOrigin(if (visual > 0f) 0f else 1f, 0.5f)
            }
        }
}
