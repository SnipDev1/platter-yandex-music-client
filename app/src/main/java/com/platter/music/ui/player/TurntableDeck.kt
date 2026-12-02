package com.platter.music.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.PlatterDeckColors
import com.platter.music.ui.theme.formatDurationMs
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private enum class DragMode {
    NONE,
    PLATTER,
    TRACK_SWIPE,
}

@Composable
fun TurntableDeck(
    coverUrl: String?,
    previousCoverUrl: String?,
    nextCoverUrl: String?,
    prevQueueCoverUrl: String?,
    recordSwapDirection: Int,
    streamBadge: String,
    accentColor: Color,
    isPlaying: Boolean,
    isTonearmOnRecord: Boolean,
    progress: Float,
    durationMs: Long,
    positionMs: Long,
    recordSwapEpoch: Int,
    lastAnimatedSwapEpoch: Int,
    onSwapEpochAnimated: (Int) -> Unit,
    hapticsEnabled: Boolean,
    onToggleTonearm: () -> Unit,
    onBeginScrub: () -> Unit,
    onScrubPosition: (Long) -> Unit,
    onEndScrub: (Long) -> Unit,
    onScrubVelocity: (Float) -> Unit,
    onCommitLiveSwipeNext: () -> Unit,
    onCommitLiveSwipePrev: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestPositionMs by rememberUpdatedState(positionMs)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val latestNextCoverUrl by rememberUpdatedState(nextCoverUrl)
    val latestPrevQueueCoverUrl by rememberUpdatedState(prevQueueCoverUrl)

    var platterAngleDeg by remember { mutableFloatStateOf(0f) }
    var angularVelocityDegPerSec by remember { mutableFloatStateOf(0f) }
    var dragMode by remember { mutableStateOf(DragMode.NONE) }

    // Scrubbing & inertial coast state
    var isCoastingScrub by remember { mutableStateOf(false) }
    var coastVelocityDegPerSec by remember { mutableFloatStateOf(0f) }
    var scrubPreviewMs by remember { mutableLongStateOf(positionMs) }
    var scrubStartMs by remember { mutableLongStateOf(positionMs) }
    var scrubDirection by remember { mutableIntStateOf(0) }
    var scrubGlowAlpha by remember { mutableFloatStateOf(0f) }
    var coastHapticAccum by remember { mutableFloatStateOf(0f) }

    // Live swipe translation (Animatable read only inside graphicsLayer for zero recomposition!)
    val liveSwipeOffset = remember { Animatable(0f) }

    // Programmatic button-triggered two-disc swap animation (only runs once per epoch, never on tab switch)
    val swapProgress = remember { Animatable(1f) }
    LaunchedEffect(recordSwapEpoch) {
        if (recordSwapEpoch > lastAnimatedSwapEpoch && recordSwapEpoch > 0) {
            onSwapEpochAnimated(recordSwapEpoch)
            swapProgress.snapTo(0f)
            swapProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
            )
        }
    }

    // Smooth inertial spin loop + scrub inertial coast + trail decay
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000.0f).coerceIn(0f, 0.05f)
                    if (isCoastingScrub && dragMode != DragMode.PLATTER) {
                        val step = TonearmGeometry.stepInertialScrub(coastVelocityDegPerSec, dt)
                        platterAngleDeg = (platterAngleDeg + step.deltaDeg) % 360f
                        val nextMs = TonearmGeometry.applyPlatterRotationDelta(
                            currentMs = scrubPreviewMs,
                            durationMs = latestDurationMs,
                            rawDeltaDeg = step.deltaDeg,
                        )
                        val hitBoundary = (nextMs == 0L && step.deltaDeg < 0f) ||
                            (nextMs == latestDurationMs && step.deltaDeg > 0f)
                        scrubPreviewMs = nextMs
                        onScrubPosition(nextMs)
                        coastVelocityDegPerSec = step.nextVelocityDegPerSec
                        scrubGlowAlpha = (abs(step.nextVelocityDegPerSec) / 360f).coerceIn(0.15f, 0.9f)
                        onScrubVelocity(step.nextVelocityDegPerSec)

                        coastHapticAccum += abs(step.deltaDeg)
                        if (coastHapticAccum >= 22f) {
                            coastHapticAccum = 0f
                            if (latestHapticsEnabled) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }

                        if (step.stopped || hitBoundary) {
                            isCoastingScrub = false
                            coastVelocityDegPerSec = 0f
                            onScrubVelocity(0f)
                            onEndScrub(scrubPreviewMs)
                        }
                    } else if (dragMode != DragMode.PLATTER) {
                        val targetVel = if (latestIsPlaying) TonearmGeometry.RPM_33_DEG_PER_SEC else 0f
                        val accel = if (latestIsPlaying) 3.8f else 2.6f
                        angularVelocityDegPerSec += (targetVel - angularVelocityDegPerSec) * (dt * accel).coerceAtMost(1f)
                        if (abs(angularVelocityDegPerSec) > 0.2f) {
                            platterAngleDeg = (platterAngleDeg + angularVelocityDegPerSec * dt) % 360f
                        } else if (!latestIsPlaying) {
                            angularVelocityDegPerSec = 0f
                        }
                    }

                    if (!isCoastingScrub && dragMode == DragMode.NONE && scrubGlowAlpha > 0.005f) {
                        scrubGlowAlpha = (scrubGlowAlpha - dt * 4.2f).coerceAtLeast(0f)
                    }
                }
                lastNanos = nanos
            }
        }
    }

    val isSwappingTonearm = swapProgress.value < 0.65f || dragMode == DragMode.TRACK_SWIPE
    val targetTonearmAngle = if (isSwappingTonearm) {
        TonearmGeometry.PARKED_ANGLE_DEG
    } else {
        TonearmGeometry.progressToTonearmAngle(
            progress = progress,
            isParked = !isTonearmOnRecord && !isPlaying,
        )
    }
    val animatedTonearmAngle by animateFloatAsState(
        targetValue = targetTonearmAngle,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "tonearmAngle",
    )

    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(600),
        label = "deckAccent",
    )

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(1f)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val platterCenter = Offset(
            widthPx * TonearmGeometry.PLATTER_CENTER_X,
            heightPx * TonearmGeometry.PLATTER_CENTER_Y,
        )
        val platterRadius = widthPx * TonearmGeometry.PLATTER_RADIUS
        val pivot = Offset(
            widthPx * TonearmGeometry.PIVOT_X,
            heightPx * TonearmGeometry.PIVOT_Y,
        )

        fun headshellPositionFor(angleDeg: Float): Offset {
            val norm = TonearmGeometry.stylusPositionNormalized(angleDeg)
            return Offset(widthPx * norm.x, heightPx * norm.y)
        }

        val pivotTapRadiusPx = with(density) { 40.dp.toPx() }
        val touchSlopPx = with(density) { 10.dp.toPx() }
        val slideStepPx = widthPx * 1.02f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(widthPx, heightPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val distToPivot = hypot(down.position.x - pivot.x, down.position.y - pivot.y)
                        val distToPlatter = hypot(down.position.x - platterCenter.x, down.position.y - platterCenter.y)

                        // Zone 1: Tonearm Pivot Base -> tap toggles tonearm park / play
                        if (distToPivot <= pivotTapRadiusPx) {
                            down.consume()
                            var movedFar = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (hypot(change.position.x - down.position.x, change.position.y - down.position.y) > pivotTapRadiusPx) {
                                    movedFar = true
                                }
                                change.consume()
                                if (!change.pressed) {
                                    if (!movedFar) {
                                        if (latestHapticsEnabled) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        onToggleTonearm()
                                    }
                                    break
                                }
                            }
                            return@awaitEachGesture
                        }

                        // Zone 2: Vinyl Disc -> Immediate horizontal swipe OR 180 ms hold for inertial scrubbing
                        if (distToPlatter <= platterRadius * 1.08f) {
                            down.consume()

                            // If user catches an actively coasting disc, re-enter scrub immediately without waiting 180ms
                            val caughtCoasting = isCoastingScrub
                            var enteredScrub = caughtCoasting
                            var enteredSwipe = false
                            var initialMoveChange = down

                            if (!caughtCoasting) {
                                val timedOut = withTimeoutOrNull(180L) {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        val dx = change.position.x - down.position.x
                                        val dy = change.position.y - down.position.y
                                        val dist = hypot(dx, dy)
                                        if (dist > touchSlopPx) {
                                            initialMoveChange = change
                                            if (abs(dx) >= abs(dy) * 0.85f) {
                                                enteredSwipe = true
                                            } else {
                                                enteredScrub = true
                                            }
                                            change.consume()
                                            break
                                        }
                                        change.consume()
                                    }
                                } == null
                                if (timedOut && !enteredSwipe) {
                                    enteredScrub = true
                                }
                            }

                            if (enteredSwipe) {
                                dragMode = DragMode.TRACK_SWIPE
                                var lastX = initialMoveChange.position.x
                                var lastTimeMs = initialMoveChange.uptimeMillis
                                var vxPxPerSec = 0f

                                val initDx = initialMoveChange.position.x - down.position.x
                                val clampedInit = clampLiveSwipe(
                                    dx = initDx,
                                    hasNext = latestNextCoverUrl != null,
                                    hasPrev = latestPrevQueueCoverUrl != null,
                                    slideStepPx = slideStepPx,
                                )
                                scope.launch { liveSwipeOffset.snapTo(clampedInit) }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        val currentOffset = liveSwipeOffset.value
                                        val commitNext = (currentOffset < -slideStepPx * 0.22f || vxPxPerSec < -650f) &&
                                            latestNextCoverUrl != null
                                        val commitPrev = (currentOffset > slideStepPx * 0.22f || vxPxPerSec > 650f) &&
                                            latestPrevQueueCoverUrl != null

                                        dragMode = DragMode.NONE
                                        scope.launch {
                                            when {
                                                commitNext -> {
                                                    liveSwipeOffset.animateTo(
                                                        targetValue = -slideStepPx,
                                                        animationSpec = tween(190, easing = FastOutSlowInEasing),
                                                    )
                                                    onCommitLiveSwipeNext()
                                                    liveSwipeOffset.snapTo(0f)
                                                }
                                                commitPrev -> {
                                                    liveSwipeOffset.animateTo(
                                                        targetValue = slideStepPx,
                                                        animationSpec = tween(190, easing = FastOutSlowInEasing),
                                                    )
                                                    onCommitLiveSwipePrev()
                                                    liveSwipeOffset.snapTo(0f)
                                                }
                                                else -> {
                                                    liveSwipeOffset.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = spring(
                                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                                            stiffness = Spring.StiffnessMedium,
                                                        ),
                                                    )
                                                }
                                            }
                                        }
                                        break
                                    }
                                    change.consume()
                                    val dtSec = ((change.uptimeMillis - lastTimeMs).coerceAtLeast(1L)) / 1000f
                                    val instVx = (change.position.x - lastX) / dtSec
                                    vxPxPerSec = vxPxPerSec * 0.4f + instVx * 0.6f
                                    lastX = change.position.x
                                    lastTimeMs = change.uptimeMillis

                                    val rawDx = change.position.x - down.position.x
                                    val clampedDx = clampLiveSwipe(
                                        dx = rawDx,
                                        hasNext = latestNextCoverUrl != null,
                                        hasPrev = latestPrevQueueCoverUrl != null,
                                        slideStepPx = slideStepPx,
                                    )
                                    scope.launch { liveSwipeOffset.snapTo(clampedDx) }
                                }
                                return@awaitEachGesture
                            }

                            if (enteredScrub && latestDurationMs > 0L) {
                                isCoastingScrub = false
                                coastVelocityDegPerSec = 0f

                                dragMode = DragMode.PLATTER
                                angularVelocityDegPerSec = 0f
                                if (!caughtCoasting) {
                                    scrubStartMs = latestPositionMs
                                    scrubPreviewMs = latestPositionMs
                                    onBeginScrub()
                                }
                                scrubDirection = 0
                                onScrubVelocity(0f)
                                scrubGlowAlpha = 0.5f

                                var lastFingerAngle = atan2(
                                    (initialMoveChange.position.y - platterCenter.y).toDouble(),
                                    (initialMoveChange.position.x - platterCenter.x).toDouble(),
                                ) * 180.0 / PI
                                var lastEventMs = initialMoveChange.uptimeMillis
                                var smoothedFingerVel = 0f
                                var hapticAccum = 0f

                                if (latestHapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        dragMode = DragMode.NONE
                                        val staleMs = change.uptimeMillis - lastEventMs
                                        val releaseVel = if (staleMs > 85L) 0f else smoothedFingerVel
                                        if (abs(releaseVel) >= 48f) {
                                            coastVelocityDegPerSec = releaseVel.coerceIn(
                                                -TonearmGeometry.MAX_SCRUB_VEL_DEG_PER_SEC,
                                                TonearmGeometry.MAX_SCRUB_VEL_DEG_PER_SEC,
                                            )
                                            coastHapticAccum = 0f
                                            isCoastingScrub = true
                                        } else {
                                            onScrubVelocity(0f)
                                            onEndScrub(scrubPreviewMs)
                                        }
                                        break
                                    }
                                    change.consume()
                                    val nextAngle = atan2(
                                        (change.position.y - platterCenter.y).toDouble(),
                                        (change.position.x - platterCenter.x).toDouble(),
                                    ) * 180.0 / PI
                                    val delta = TonearmGeometry.normalizeAngleDelta((nextAngle - lastFingerAngle).toFloat())
                                    val dtSec = ((change.uptimeMillis - lastEventMs).coerceAtLeast(1L)) / 1000f
                                    lastFingerAngle = nextAngle
                                    lastEventMs = change.uptimeMillis

                                    val instVel = (delta / dtSec).coerceIn(
                                        -TonearmGeometry.MAX_SCRUB_VEL_DEG_PER_SEC,
                                        TonearmGeometry.MAX_SCRUB_VEL_DEG_PER_SEC,
                                    )
                                    smoothedFingerVel = smoothedFingerVel * 0.45f + instVel * 0.55f

                                    platterAngleDeg = (platterAngleDeg + delta) % 360f
                                    scrubPreviewMs = TonearmGeometry.applyPlatterRotationDelta(
                                        currentMs = scrubPreviewMs,
                                        durationMs = latestDurationMs,
                                        rawDeltaDeg = delta,
                                    )
                                    onScrubPosition(scrubPreviewMs)
                                    onScrubVelocity(smoothedFingerVel)

                                    if (abs(delta) > 0.25f) {
                                        scrubDirection = if (delta > 0f) 1 else -1
                                        scrubGlowAlpha = (scrubGlowAlpha + abs(delta) / 14f).coerceIn(0.35f, 1f)
                                    }

                                    hapticAccum += abs(delta)
                                    if (hapticAccum >= 18f) {
                                        hapticAccum = 0f
                                        if (latestHapticsEnabled) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            // 1. Anodized Plinth + Ambient Cover Glow + Platter Strobe Rim
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRoundRect(
                    color = deckColors.plinthSurface.copy(alpha = 0.86f),
                    topLeft = Offset(size.width * 0.02f, size.height * 0.04f),
                    size = Size(size.width * 0.96f, size.height * 0.92f),
                    cornerRadius = CornerRadius(26.dp.toPx(), 26.dp.toPx()),
                )
                drawRoundRect(
                    color = colorScheme.outline.copy(alpha = 0.8f),
                    topLeft = Offset(size.width * 0.02f, size.height * 0.04f),
                    size = Size(size.width * 0.96f, size.height * 0.92f),
                    cornerRadius = CornerRadius(26.dp.toPx(), 26.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx()),
                )

                val glowColor = if (coverUrl != null) animatedAccent else colorScheme.primary
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = if (isPlaying) 0.24f else 0.11f),
                            Color.Transparent,
                        ),
                        center = platterCenter,
                        radius = platterRadius * 1.28f,
                    ),
                    radius = platterRadius * 1.28f,
                    center = platterCenter,
                )

                drawCircle(
                    color = deckColors.platterRim,
                    radius = platterRadius * 1.035f,
                    center = platterCenter,
                )
                rotate(degrees = platterAngleDeg, pivot = platterCenter) {
                    val rimR = platterRadius * 1.018f
                    for (deg in 0 until 360 step 6) {
                        val rad = Math.toRadians(deg.toDouble())
                        val p1 = Offset(
                            platterCenter.x + cos(rad).toFloat() * (rimR - 2.dp.toPx()),
                            platterCenter.y + sin(rad).toFloat() * (rimR - 2.dp.toPx()),
                        )
                        val p2 = Offset(
                            platterCenter.x + cos(rad).toFloat() * rimR,
                            platterCenter.y + sin(rad).toFloat() * rimR,
                        )
                        drawLine(
                            color = deckColors.strobeTicks,
                            start = p1,
                            end = p2,
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }

                // Visual scrub motion arc along the platter rim
                if (scrubGlowAlpha > 0.02f && scrubDirection != 0) {
                    val arcRadius = platterRadius * 1.055f
                    val sweep = 78f * scrubGlowAlpha * scrubDirection
                    val startAngle = (platterAngleDeg - 90f) % 360f
                    drawArc(
                        color = colorScheme.primary.copy(alpha = 0.90f * scrubGlowAlpha),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(platterCenter.x - arcRadius, platterCenter.y - arcRadius),
                        size = Size(arcRadius * 2f, arcRadius * 2f),
                        style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                // Strobe LED indicator bottom-left
                val ledCenter = Offset(size.width * 0.11f, size.height * 0.86f)
                drawCircle(
                    color = if (isPlaying) colorScheme.primary.copy(alpha = 0.35f) else Color.Transparent,
                    radius = 9.dp.toPx(),
                    center = ledCenter,
                )
                drawCircle(
                    color = if (isPlaying) colorScheme.primary else colorScheme.outline,
                    radius = 3.2.dp.toPx(),
                    center = ledCenter,
                )
            }

            // 2. Vinyl Discs (Live finger-following swipe OR programmatic directional swap)
            val swapFraction = swapProgress.value
            val dir = if (recordSwapDirection >= 0) 1f else -1f

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = with(density) { (widthPx * 0.02f).toDp() },
                        vertical = with(density) { (heightPx * 0.04f).toDp() },
                    )
                    .clip(RoundedCornerShape(26.dp)),
            ) {
                val innerOffsetX = -widthPx * 0.02f
                val innerOffsetY = -heightPx * 0.04f

                // Programmatic swap outgoing disc
                if (swapFraction < 0.999f && recordSwapEpoch > 0) {
                    val outgoingTranslation = -dir * slideStepPx * swapFraction
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = innerOffsetX + outgoingTranslation
                                translationY = innerOffsetY
                                alpha = (1f - swapFraction * 0.65f).coerceIn(0f, 1f)
                            },
                    ) {
                        VinylDiscVisual(
                            coverUrl = previousCoverUrl,
                            platterCenter = platterCenter,
                            platterRadius = platterRadius,
                            platterAngleProvider = { platterAngleDeg },
                            deckColors = deckColors,
                            activeGrooveRadiusFrac = null,
                            accentColor = colorScheme.primary,
                            scrubHighlight = false,
                        )
                    }
                }

                // Live swipe peeking NEXT disc (coming in from the right as user swipes right-to-left)
                if (liveSwipeOffset.value < -1f && nextCoverUrl != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = innerOffsetX + slideStepPx + liveSwipeOffset.value
                                translationY = innerOffsetY
                            },
                    ) {
                        VinylDiscVisual(
                            coverUrl = nextCoverUrl,
                            platterCenter = platterCenter,
                            platterRadius = platterRadius,
                            platterAngleProvider = { 0f },
                            deckColors = deckColors,
                            activeGrooveRadiusFrac = null,
                            accentColor = colorScheme.primary,
                            scrubHighlight = false,
                        )
                    }
                }

                // Live swipe peeking PREVIOUS disc (coming in from the left as user swipes left-to-right)
                if (liveSwipeOffset.value > 1f && prevQueueCoverUrl != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = innerOffsetX - slideStepPx + liveSwipeOffset.value
                                translationY = innerOffsetY
                            },
                    ) {
                        VinylDiscVisual(
                            coverUrl = prevQueueCoverUrl,
                            platterCenter = platterCenter,
                            platterRadius = platterRadius,
                            platterAngleProvider = { 0f },
                            deckColors = deckColors,
                            activeGrooveRadiusFrac = null,
                            accentColor = colorScheme.primary,
                            scrubHighlight = false,
                        )
                    }
                }

                // Active disc on the platter
                val scrubGrooveFrac = if (dragMode == DragMode.PLATTER || isCoastingScrub || scrubGlowAlpha > 0.05f) {
                    TonearmGeometry.stylusRadiusFraction(animatedTonearmAngle)
                        .coerceIn(TonearmGeometry.INNER_GROOVE_RADIUS_FRAC, TonearmGeometry.OUTER_GROOVE_RADIUS_FRAC)
                } else {
                    null
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val progOffset = if (swapFraction < 0.999f && recordSwapEpoch > 0) {
                                dir * slideStepPx * (1f - swapFraction)
                            } else {
                                0f
                            }
                            translationX = innerOffsetX + progOffset + liveSwipeOffset.value
                            translationY = innerOffsetY
                        },
                ) {
                    VinylDiscVisual(
                        coverUrl = coverUrl,
                        platterCenter = platterCenter,
                        platterRadius = platterRadius,
                        platterAngleProvider = { platterAngleDeg },
                        deckColors = deckColors,
                        activeGrooveRadiusFrac = scrubGrooveFrac,
                        accentColor = colorScheme.primary,
                        grooveHighlightAlpha = if (dragMode == DragMode.PLATTER || isCoastingScrub) 0.85f else scrubGlowAlpha * 0.6f,
                        scrubHighlight = dragMode == DragMode.PLATTER,
                    )
                }
            }

            // 3. Precision Tonearm + Clickable Pivot Base + Rest Post + Cartridge
            Canvas(modifier = Modifier.fillMaxSize()) {
                val restPos = headshellPositionFor(TonearmGeometry.PARKED_ANGLE_DEG)
                drawCircle(
                    color = deckColors.restPostSocket,
                    radius = 7.dp.toPx(),
                    center = restPos,
                )
                drawCircle(
                    color = if (!isTonearmOnRecord) colorScheme.primary else colorScheme.outline,
                    radius = 7.dp.toPx(),
                    center = restPos,
                    style = Stroke(width = 1.5.dp.toPx()),
                )

                // Pivot base ring (tap here to park/drop tonearm)
                drawCircle(
                    color = deckColors.platterRim,
                    radius = 23.dp.toPx(),
                    center = pivot,
                )
                drawCircle(
                    color = colorScheme.primary.copy(alpha = if (!isTonearmOnRecord) 0.85f else 0.45f),
                    radius = 23.dp.toPx(),
                    center = pivot,
                    style = Stroke(width = 1.8.dp.toPx()),
                )

                rotate(degrees = animatedTonearmAngle, pivot = pivot) {
                    val stylusLocal = Offset(
                        pivot.x + widthPx * TonearmGeometry.STYLUS_LOCAL_X,
                        pivot.y + heightPx * TonearmGeometry.STYLUS_LOCAL_Y,
                    )

                    drawRoundRect(
                        color = deckColors.tonearmCounterweight,
                        topLeft = Offset(pivot.x - 9.dp.toPx(), pivot.y - 30.dp.toPx()),
                        size = Size(18.dp.toPx(), 16.dp.toPx()),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    )

                    val bendKnee = Offset(pivot.x, pivot.y + (stylusLocal.y - pivot.y) * 0.72f)
                    val headshellTail = Offset(stylusLocal.x, stylusLocal.y - heightPx * 0.03f)
                    val armPath = Path().apply {
                        moveTo(pivot.x, pivot.y)
                        lineTo(bendKnee.x, bendKnee.y)
                        quadraticTo(
                            pivot.x - widthPx * 0.008f,
                            pivot.y + (stylusLocal.y - pivot.y) * 0.88f,
                            headshellTail.x,
                            headshellTail.y,
                        )
                    }
                    drawPath(
                        path = armPath,
                        color = Color.Black.copy(alpha = if (deckColors.isDark) 0.45f else 0.18f),
                        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path = armPath,
                        color = deckColors.tonearmSilver,
                        style = Stroke(width = 4.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )

                    val headW = widthPx * 0.036f
                    val headH = heightPx * 0.056f
                    val headCenterY = stylusLocal.y - heightPx * 0.015f
                    drawRoundRect(
                        color = deckColors.tonearmHeadshell,
                        topLeft = Offset(stylusLocal.x - headW / 2f, headCenterY - headH / 2f),
                        size = Size(headW, headH),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                    drawCircle(
                        color = if (isTonearmOnRecord) colorScheme.primary else colorScheme.onSurfaceVariant,
                        radius = 2.6.dp.toPx(),
                        center = stylusLocal,
                    )
                }

                // Pivot center cue dot
                drawCircle(
                    color = deckColors.tonearmPivotCap,
                    radius = 9.dp.toPx(),
                    center = pivot,
                )
                drawCircle(
                    color = if (!isTonearmOnRecord) colorScheme.primary else deckColors.spindleHole,
                    radius = 3.5.dp.toPx(),
                    center = pivot,
                )
            }

            // 4. Floating Scrub Cue Badge
            val showTooltip = dragMode == DragMode.PLATTER || isCoastingScrub
            AnimatedVisibility(
                visible = showTooltip,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(18.dp),
            ) {
                val deltaSec = ((scrubPreviewMs - scrubStartMs) / 1000L).toInt()
                val dirArrow = when {
                    scrubDirection > 0 -> "» "
                    scrubDirection < 0 -> "« "
                    else -> ""
                }
                val deltaSuffix = when {
                    deltaSec > 0 -> "  +${deltaSec}с"
                    deltaSec < 0 -> "  ${deltaSec}с"
                    else -> ""
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colorScheme.surface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colorScheme.primary),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$dirArrow${formatDurationMs(scrubPreviewMs)}$deltaSuffix",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                        )
                    }
                }
            }

            // 5. Audio Quality Badge bottom-right on the turntable plinth
            if (streamBadge.isNotBlank()) {
                val isFlac = streamBadge.contains("FLAC")
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 18.dp, bottom = 22.dp),
                    shape = RoundedCornerShape(7.dp),
                    color = colorScheme.surface.copy(alpha = 0.88f),
                    border = BorderStroke(
                        1.dp,
                        if (isFlac) colorScheme.primary.copy(alpha = 0.7f) else colorScheme.outline,
                    ),
                ) {
                    Text(
                        text = streamBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isFlac) colorScheme.primary else colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

private fun clampLiveSwipe(
    dx: Float,
    hasNext: Boolean,
    hasPrev: Boolean,
    slideStepPx: Float,
): Float {
    return when {
        dx < 0f && !hasNext -> (dx * 0.22f).coerceAtLeast(-slideStepPx * 0.16f)
        dx > 0f && !hasPrev -> (dx * 0.22f).coerceAtMost(slideStepPx * 0.16f)
        else -> dx.coerceIn(-slideStepPx, slideStepPx)
    }
}

@Composable
private fun VinylDiscVisual(
    coverUrl: String?,
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    deckColors: PlatterDeckColors,
    activeGrooveRadiusFrac: Float?,
    accentColor: Color,
    grooveHighlightAlpha: Float = 0f,
    scrubHighlight: Boolean = false,
) {
    val density = LocalDensity.current
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val angle = platterAngleProvider()
            drawCircle(
                color = deckColors.vinylBody,
                radius = platterRadius * 0.985f,
                center = platterCenter,
            )

            // Concentric micro-grooves strictly between INNER_GROOVE_RADIUS_FRAC and OUTER_GROOVE_RADIUS_FRAC
            rotate(degrees = angle, pivot = platterCenter) {
                val steps = 18
                val span = TonearmGeometry.OUTER_GROOVE_RADIUS_FRAC - TonearmGeometry.INNER_GROOVE_RADIUS_FRAC
                for (i in 0..steps) {
                    val frac = TonearmGeometry.INNER_GROOVE_RADIUS_FRAC + (i.toFloat() / steps) * span
                    drawCircle(
                        color = if (i % 3 == 0) deckColors.vinylGrooveLight else deckColors.vinylGrooveDark,
                        radius = platterRadius * frac,
                        center = platterCenter,
                        style = Stroke(width = 0.85.dp.toPx()),
                    )
                }
            }

            if (activeGrooveRadiusFrac != null && grooveHighlightAlpha > 0.02f) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.65f * grooveHighlightAlpha),
                    radius = platterRadius * activeGrooveRadiusFrac,
                    center = platterCenter,
                    style = Stroke(width = 2.4.dp.toPx()),
                )
            }

            if (scrubHighlight) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.55f),
                    radius = platterRadius * 0.99f,
                    center = platterCenter,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            // Fixed studio light anisotropic sheen across grooves
            drawCircle(
                brush = Brush.sweepGradient(
                    0.00f to Color.Transparent,
                    0.08f to Color.White.copy(alpha = 0.08f),
                    0.18f to Color.Transparent,
                    0.50f to Color.Transparent,
                    0.58f to Color.White.copy(alpha = 0.07f),
                    0.68f to Color.Transparent,
                    1.00f to Color.Transparent,
                    center = platterCenter,
                ),
                radius = platterRadius * 0.97f,
                center = platterCenter,
            )

            drawCircle(
                color = deckColors.vinylOuterRim,
                radius = platterRadius * 0.985f,
                center = platterCenter,
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }

        // Clean full circular Cover Art Label in the center (NO center spindle dot!)
        val labelDiameterFrac = TonearmGeometry.LABEL_RADIUS_FRAC * 2f
        val labelDiameterDp = with(density) { (platterRadius * labelDiameterFrac).toDp() }
        val labelOffsetX = with(density) { (platterCenter.x - platterRadius * TonearmGeometry.LABEL_RADIUS_FRAC).toDp() }
        val labelOffsetY = with(density) { (platterCenter.y - platterRadius * TonearmGeometry.LABEL_RADIUS_FRAC).toDp() }

        Box(
            modifier = Modifier
                .padding(start = labelOffsetX, top = labelOffsetY)
                .size(labelDiameterDp)
                .graphicsLayer {
                    rotationZ = platterAngleProvider()
                }
                .clip(CircleShape)
                .background(surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (!coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = "Обложка трека",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
