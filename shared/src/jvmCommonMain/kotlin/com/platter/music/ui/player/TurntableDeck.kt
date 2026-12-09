package com.platter.music.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.ui.components.FireStyle
import com.platter.music.ui.components.VinylRimFireRing
import com.platter.music.ui.components.smoothExp
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.PlatterDeckColors
import com.platter.music.ui.theme.liquidGlass
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val DISC_LABEL_RADIUS_FRAC = 0.48f
private const val DISC_INNER_GROOVE_FRAC = 0.54f
private const val DISC_OUTER_GROOVE_FRAC = 0.965f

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
    accentColor: Color,
    isPlaying: Boolean,
    isTonearmOnRecord: Boolean,
    fireStyle: FireStyle? = null,
    audioEnergyProvider: () -> Float = { 0f },
    durationMs: Long,
    positionMsProvider: () -> Long,
    recordSwapEpoch: Int,
    lastAnimatedSwapEpoch: Int,
    onSwapEpochAnimated: (Int) -> Unit,
    hapticsEnabled: Boolean,
    onBeginScrub: () -> Unit,
    onScrubPosition: (Long) -> Unit,
    onEndScrub: (Long) -> Unit,
    onScrubVelocity: (Float) -> Unit,
    onCommitLiveSwipeNext: () -> Unit,
    onCommitLiveSwipePrev: () -> Unit,
    hasNextTrack: Boolean = nextCoverUrl != null,
    hasPrevTrack: Boolean = prevQueueCoverUrl != null,
    controlsLocked: Boolean = false,
    skipLocked: Boolean = controlsLocked,
    onCenterCoverClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val animationsActive = LocalPlatterAnimationsActive.current

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestIsTonearmOnRecord by rememberUpdatedState(isTonearmOnRecord)
    val latestPositionMsProvider by rememberUpdatedState(positionMsProvider)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val latestNextCoverUrl by rememberUpdatedState(nextCoverUrl)
    val latestPrevQueueCoverUrl by rememberUpdatedState(prevQueueCoverUrl)
    val latestHasNextTrack by rememberUpdatedState(hasNextTrack)
    val latestHasPrevTrack by rememberUpdatedState(hasPrevTrack)
    val latestControlsLocked by rememberUpdatedState(controlsLocked)
    val latestSkipLocked by rememberUpdatedState(skipLocked)
    val latestOnCenterCoverClick by rememberUpdatedState(onCenterCoverClick)
    val latestOnCommitLiveSwipeNext by rememberUpdatedState(onCommitLiveSwipeNext)
    val latestOnCommitLiveSwipePrev by rememberUpdatedState(onCommitLiveSwipePrev)

    var platterAngleDeg by remember { mutableFloatStateOf(0f) }
    val angularVelocityRef = remember { FloatHolder(0f) }
    var dragMode by remember { mutableStateOf(DragMode.NONE) }
    var displayEnergy by remember { mutableFloatStateOf(0f) }

    // Scrubbing & inertial coast state (single rotating reference dot on the disc)
    var isCoastingScrub by remember { mutableStateOf(false) }
    var coastVelocityDegPerSec by remember { mutableFloatStateOf(0f) }
    var scrubPreviewMs by remember { mutableLongStateOf(positionMsProvider()) }
    var scrubAnchorRadiusFrac by remember { mutableFloatStateOf(0.68f) }
    var scrubAnchorLocalAngleDeg by remember { mutableFloatStateOf(0f) }
    var coastHapticAccum by remember { mutableFloatStateOf(0f) }

    val scrubDotAlphaState = animateFloatAsState(
        targetValue = if (dragMode == DragMode.PLATTER || isCoastingScrub) 1f else 0f,
        animationSpec = tween(220),
        label = "scrubDotAlpha",
    )

    // Live swipe translation (Animatable read only inside graphicsLayer for zero recomposition!)
    val liveSwipeOffset = remember { Animatable(0f) }
    var swipeSnapJob by remember { mutableStateOf<Job?>(null) }
    var settleUsesPreviousCover by remember { mutableStateOf(false) }

    // Programmatic button-triggered two-disc swap animation (only runs once per epoch, never on offscreen tab)
    val swapProgress = remember { Animatable(1f) }
    LaunchedEffect(recordSwapEpoch, animationsActive) {
        if (recordSwapEpoch > lastAnimatedSwapEpoch && recordSwapEpoch > 0) {
            onSwapEpochAnimated(recordSwapEpoch)
            if (!animationsActive) {
                swapProgress.snapTo(1f)
                return@LaunchedEffect
            }
            swapProgress.snapTo(0f)
            swapProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            )
        }
    }

    LaunchedEffect(coverUrl, durationMs, controlsLocked) {
        isCoastingScrub = false
        coastVelocityDegPerSec = 0f
        if (dragMode == DragMode.NONE && liveSwipeOffset.value == 0f) {
            settleUsesPreviousCover = false
        }
    }

    // Clear any leftover inertial velocity whenever off-screen and paused so returning later won't replay spin-down.
    LaunchedEffect(animationsActive, isPlaying) {
        if (!animationsActive && !isPlaying) {
            angularVelocityRef.value = 0f
            displayEnergy = 0f
            isCoastingScrub = false
            coastVelocityDegPerSec = 0f
        }
    }

    // Frame-rate-independent inertial spin, coast, and audio-reactive smoothing.
    // Suspends cleanly via snapshotFlow whenever paused and settled so idle windows consume 0 FPS.
    LaunchedEffect(animationsActive) {
        if (!animationsActive) return@LaunchedEffect
        if (!latestIsPlaying) {
            angularVelocityRef.value = 0f
            displayEnergy = 0f
        } else if (abs(angularVelocityRef.value) < 0.2f) {
            angularVelocityRef.value = TonearmGeometry.RPM_33_DEG_PER_SEC
        }
        fun shouldTickFrame(): Boolean {
            if (latestIsPlaying || isCoastingScrub || dragMode != DragMode.NONE) return true
            if (abs(angularVelocityRef.value) > 0.2f) return true
            if (displayEnergy > 0.002f) return true
            return swapProgress.value < 0.999f
        }
        var lastNanos = 0L
        while (true) {
            if (!shouldTickFrame()) {
                lastNanos = 0L
                snapshotFlow { shouldTickFrame() }.first { it }
            }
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
                        angularVelocityRef.value += (targetVel - angularVelocityRef.value) * (dt * accel).coerceAtMost(1f)
                        if (abs(angularVelocityRef.value) > 0.2f) {
                            platterAngleDeg = (platterAngleDeg + angularVelocityRef.value * dt) % 360f
                        } else if (!latestIsPlaying) {
                            angularVelocityRef.value = 0f
                        }
                    }

                    if (latestIsPlaying) {
                        val e = audioEnergyProvider().coerceIn(0f, 1f)
                        displayEnergy = smoothExp(displayEnergy, e, ratePerSec = 10f, dtSec = dt)
                    } else {
                        if (displayEnergy > 0.002f) {
                            displayEnergy = smoothExp(displayEnergy, 0f, ratePerSec = 10f, dtSec = dt)
                        } else {
                            displayEnergy = 0f
                        }
                    }
                }
                lastNanos = nanos
            }
        }
    }

    val animatedAccentState = animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(600),
        label = "deckAccent",
    )

    BoxWithConstraints(
        modifier = modifier.aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val platterCenter = Offset(widthPx * 0.5f, heightPx * 0.5f)
        val platterRadius = minOf(widthPx, heightPx) * 0.455f

        val touchSlopPx = with(density) { 10.dp.toPx() }
        val swipeVelThresholdPx = with(density) { 180.dp.toPx() }
        val snapInitVelPx = with(density) { 140.dp.toPx() }
        val slideStepPx = widthPx * 1.04f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(widthPx, heightPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val distToPlatter = hypot(down.position.x - platterCenter.x, down.position.y - platterCenter.y)

                        // Vinyl Disc -> Immediate horizontal swipe OR 180 ms hold for inertial scrubbing
                        if (distToPlatter <= platterRadius * 1.12f) {
                            down.consume()

                            val onCenterLabel = distToPlatter <= platterRadius * DISC_LABEL_RADIUS_FRAC * 1.12f
                            if (onCenterLabel && isCoastingScrub) {
                                isCoastingScrub = false
                                coastVelocityDegPerSec = 0f
                            }
                            // If user catches an actively coasting outer groove, re-enter scrub immediately without waiting 180ms
                            val caughtCoasting = isCoastingScrub && !onCenterLabel
                            var enteredScrub = caughtCoasting
                            var enteredSwipe = false
                            var initialMoveChange = down

                            if (!caughtCoasting) {
                                // Center cover opens menu on long-press (~350 ms); outer vinyl scrubs after 180 ms.
                                val holdMs = if (onCenterLabel) 350L else 180L
                                val holdSlopPx = if (onCenterLabel) touchSlopPx * 1.35f else touchSlopPx
                                var quickFlickRelease: androidx.compose.ui.input.pointer.PointerInputChange? = null
                                val timedOut = withTimeoutOrNull(holdMs) {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        val dx = change.position.x - down.position.x
                                        val dy = change.position.y - down.position.y
                                        val dist = hypot(dx, dy)
                                        if (!change.pressed) {
                                            if (dist >= touchSlopPx * 0.65f && abs(dx) >= abs(dy) * 1.1f) {
                                                quickFlickRelease = change
                                                enteredSwipe = true
                                            }
                                            break
                                        }
                                        if (dist > holdSlopPx) {
                                            initialMoveChange = change
                                            if (onCenterLabel) {
                                                if (abs(dx) >= abs(dy) * 1.1f) {
                                                    enteredSwipe = true
                                                    change.consume()
                                                }
                                                break
                                            } else {
                                                if (abs(dx) >= abs(dy) * 0.85f) {
                                                    enteredSwipe = true
                                                } else {
                                                    enteredScrub = true
                                                }
                                                change.consume()
                                                break
                                            }
                                        }
                                        change.consume()
                                    }
                                } == null
                                if (timedOut) {
                                    if (onCenterLabel && !enteredSwipe && !enteredScrub) {
                                        if (latestOnCenterCoverClick != null) {
                                            if (latestHapticsEnabled) {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                            latestOnCenterCoverClick?.invoke()
                                        }
                                        // Consume until finger lifts so holding the cover does not bleed into scrubbing.
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            change.consume()
                                            if (!change.pressed) break
                                        }
                                        return@awaitEachGesture
                                    }
                                    if (!enteredSwipe) {
                                        enteredScrub = true
                                    }
                                }
                                if (quickFlickRelease != null && enteredSwipe) {
                                    val rel = quickFlickRelease!!
                                    val canSwipeNext = !latestSkipLocked && latestHasNextTrack
                                    val canSwipePrev = !latestSkipLocked && latestHasPrevTrack
                                    val dx = rel.position.x - down.position.x
                                    val dtSec = ((rel.uptimeMillis - down.uptimeMillis).coerceAtLeast(1L)) / 1000f
                                    val vx = dx / dtSec
                                    val clamped = clampLiveSwipe(
                                        dx = dx,
                                        hasNext = canSwipeNext,
                                        hasPrev = canSwipePrev,
                                        slideStepPx = slideStepPx,
                                    )
                                    val commitNext = (clamped < -slideStepPx * 0.22f || vx < -swipeVelThresholdPx) && canSwipeNext
                                    val commitPrev = (clamped > slideStepPx * 0.22f || vx > swipeVelThresholdPx) && canSwipePrev
                                    dragMode = DragMode.NONE
                                    swipeSnapJob?.cancel()
                                    when {
                                        commitNext -> {
                                            latestOnCommitLiveSwipeNext()
                                            settleUsesPreviousCover = true
                                            swipeSnapJob = scope.launch {
                                                try {
                                                    liveSwipeOffset.snapTo((clamped + slideStepPx).coerceIn(0f, slideStepPx))
                                                    liveSwipeOffset.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 520f),
                                                        initialVelocity = vx.coerceAtMost(-snapInitVelPx),
                                                    )
                                                } finally {
                                                    settleUsesPreviousCover = false
                                                }
                                            }
                                        }
                                        commitPrev -> {
                                            latestOnCommitLiveSwipePrev()
                                            settleUsesPreviousCover = true
                                            swipeSnapJob = scope.launch {
                                                try {
                                                    liveSwipeOffset.snapTo((clamped - slideStepPx).coerceIn(-slideStepPx, 0f))
                                                    liveSwipeOffset.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 520f),
                                                        initialVelocity = vx.coerceAtLeast(snapInitVelPx),
                                                    )
                                                } finally {
                                                    settleUsesPreviousCover = false
                                                }
                                            }
                                        }
                                    }
                                    return@awaitEachGesture
                                }
                            }

                            if (!caughtCoasting && !enteredSwipe && !enteredScrub) {
                                return@awaitEachGesture
                            }

                            if (enteredSwipe) {
                                dragMode = DragMode.TRACK_SWIPE
                                settleUsesPreviousCover = false
                                val velocityTracker = VelocityTracker().apply {
                                    addPosition(down.uptimeMillis, down.position)
                                    addPosition(initialMoveChange.uptimeMillis, initialMoveChange.position)
                                }

                                val canSwipeNext = !latestSkipLocked && latestHasNextTrack
                                val canSwipePrev = !latestSkipLocked && latestHasPrevTrack
                                val initDx = initialMoveChange.position.x - down.position.x
                                var trackedDx = clampLiveSwipe(
                                    dx = initDx,
                                    hasNext = canSwipeNext,
                                    hasPrev = canSwipePrev,
                                    slideStepPx = slideStepPx,
                                )
                                swipeSnapJob?.cancel()
                                swipeSnapJob = scope.launch { liveSwipeOffset.snapTo(trackedDx) }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        val vxPxPerSec = velocityTracker.calculateVelocity().x
                                        val currentOffset = trackedDx
                                        val commitNext = (currentOffset < -slideStepPx * 0.22f || vxPxPerSec < -swipeVelThresholdPx) &&
                                            canSwipeNext
                                        val commitPrev = (currentOffset > slideStepPx * 0.22f || vxPxPerSec > swipeVelThresholdPx) &&
                                            canSwipePrev

                                        dragMode = DragMode.NONE
                                        swipeSnapJob?.cancel()
                                        when {
                                            commitNext -> {
                                                // Commit synchronously before animating settle so rapid back-to-back swipes never drop tracks.
                                                latestOnCommitLiveSwipeNext()
                                                settleUsesPreviousCover = true
                                                swipeSnapJob = scope.launch {
                                                    try {
                                                        liveSwipeOffset.snapTo((currentOffset + slideStepPx).coerceIn(0f, slideStepPx))
                                                        liveSwipeOffset.animateTo(
                                                            targetValue = 0f,
                                                            animationSpec = spring(
                                                                dampingRatio = 0.88f,
                                                                stiffness = 520f,
                                                            ),
                                                            initialVelocity = vxPxPerSec.coerceAtMost(-snapInitVelPx),
                                                        )
                                                    } finally {
                                                        settleUsesPreviousCover = false
                                                    }
                                                }
                                            }
                                            commitPrev -> {
                                                latestOnCommitLiveSwipePrev()
                                                settleUsesPreviousCover = true
                                                swipeSnapJob = scope.launch {
                                                    try {
                                                        liveSwipeOffset.snapTo((currentOffset - slideStepPx).coerceIn(-slideStepPx, 0f))
                                                        liveSwipeOffset.animateTo(
                                                            targetValue = 0f,
                                                            animationSpec = spring(
                                                                dampingRatio = 0.88f,
                                                                stiffness = 520f,
                                                            ),
                                                            initialVelocity = vxPxPerSec.coerceAtLeast(snapInitVelPx),
                                                        )
                                                    } finally {
                                                        settleUsesPreviousCover = false
                                                    }
                                                }
                                            }
                                            else -> {
                                                settleUsesPreviousCover = false
                                                swipeSnapJob = scope.launch {
                                                    liveSwipeOffset.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = spring(
                                                            dampingRatio = 0.82f,
                                                            stiffness = 420f,
                                                        ),
                                                        initialVelocity = vxPxPerSec,
                                                    )
                                                }
                                            }
                                        }
                                        break
                                    }
                                    change.consume()
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)

                                    val rawDx = change.position.x - down.position.x
                                    val clampedDx = clampLiveSwipe(
                                        dx = rawDx,
                                        hasNext = canSwipeNext,
                                        hasPrev = canSwipePrev,
                                        slideStepPx = slideStepPx,
                                    )
                                    trackedDx = clampedDx
                                    swipeSnapJob?.cancel()
                                    swipeSnapJob = scope.launch { liveSwipeOffset.snapTo(clampedDx) }
                                }
                                return@awaitEachGesture
                            }

                            if (enteredScrub && !latestControlsLocked && latestDurationMs > 0L) {
                                isCoastingScrub = false
                                coastVelocityDegPerSec = 0f

                                dragMode = DragMode.PLATTER
                                angularVelocityRef.value = 0f
                                if (!caughtCoasting) {
                                    scrubPreviewMs = latestPositionMsProvider()
                                    onBeginScrub()
                                }
                                onScrubVelocity(0f)

                                val fingerDist = hypot(
                                    initialMoveChange.position.x - platterCenter.x,
                                    initialMoveChange.position.y - platterCenter.y,
                                )
                                scrubAnchorRadiusFrac = (fingerDist / platterRadius).coerceIn(
                                    DISC_LABEL_RADIUS_FRAC + 0.06f,
                                    DISC_OUTER_GROOVE_FRAC,
                                )
                                val touchAngleDeg = (atan2(
                                    (initialMoveChange.position.y - platterCenter.y).toDouble(),
                                    (initialMoveChange.position.x - platterCenter.x).toDouble(),
                                ) * 180.0 / PI).toFloat()
                                scrubAnchorLocalAngleDeg = touchAngleDeg - platterAngleDeg

                                var lastFingerAngle = touchAngleDeg.toDouble()
                                var lastEventMs = initialMoveChange.uptimeMillis
                                var smoothedFingerVel = 0f
                                var hapticAccum = 0f

                                if (latestHapticsEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }

                                var completedCleanly = false
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            completedCleanly = true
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

                                        hapticAccum += abs(delta)
                                        if (hapticAccum >= 18f) {
                                            hapticAccum = 0f
                                            if (latestHapticsEnabled) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    }
                                } finally {
                                    if (!completedCleanly && dragMode == DragMode.PLATTER) {
                                        dragMode = DragMode.NONE
                                        isCoastingScrub = false
                                        coastVelocityDegPerSec = 0f
                                        onScrubVelocity(0f)
                                        onEndScrub(scrubPreviewMs)
                                    }
                                }
                            }
                        }
                    }
                },
        ) {
            // 1. Subtle Ambient Cover Glow + Liquid Glass Turntable Plinth Backing
            val primaryColorFallback = colorScheme.primary
            Canvas(modifier = Modifier.fillMaxSize()) {
                val glowColor = if (coverUrl != null) animatedAccentState.value else primaryColorFallback
                val glowRadius = (platterRadius * 1.24f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = if (isPlaying) 0.22f else 0.12f),
                            Color.Transparent,
                        ),
                        center = platterCenter,
                        radius = glowRadius,
                    ),
                    radius = glowRadius,
                    center = platterCenter,
                )
            }

            val plinthDiameterDp = with(density) { (platterRadius * 2.09f).toDp() }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(plinthDiameterDp)
                    .liquidGlass(
                        cornerRadius = plinthDiameterDp / 2f,
                        isDark = deckColors.isDark,
                        tint = if (coverUrl != null) accentColor.copy(alpha = 0.16f) else Color.Transparent,
                        strong = false,
                        useContentBackdrop = false,
                        blurRadius = 0.dp,
                        refractionThickness = 16.dp,
                        dispersion = 4.2f,
                        glareFactor = 0.24f,
                        fresnelFactor = 0.10f,
                        shapeOverride = CircleShape,
                    ),
            )

            // Hardware-rotated cached 60 strobe ticks (0 trig / 0 draw calls per spin frame)
            val strobeTicksCacheMod = remember(platterCenter, platterRadius, deckColors.strobeTicks) {
                Modifier.drawWithCache {
                    val rimR = platterRadius * 1.018f
                    val innerR = rimR - 2.dp.toPx()
                    val tickPath = Path().apply {
                        for (deg in 0 until 360 step 6) {
                            val rad = Math.toRadians(deg.toDouble())
                            val c = cos(rad).toFloat()
                            val s = sin(rad).toFloat()
                            moveTo(platterCenter.x + c * innerR, platterCenter.y + s * innerR)
                            lineTo(platterCenter.x + c * rimR, platterCenter.y + s * rimR)
                        }
                    }
                    val tickStroke = Stroke(width = 1.dp.toPx())
                    onDrawBehind {
                        drawPath(path = tickPath, color = deckColors.strobeTicks, style = tickStroke)
                    }
                }
            }
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = platterAngleDeg }
                    .then(strobeTicksCacheMod),
            )

            // 2. Vinyl Discs (Live finger-following swipe OR programmatic directional swap)
            val dir = if (recordSwapDirection >= 0) 1f else -1f
            val showOutgoingSwap by remember(recordSwapEpoch) {
                derivedStateOf { swapProgress.value < 0.999f && recordSwapEpoch > 0 }
            }
            val showPeekNext by remember {
                derivedStateOf { liveSwipeOffset.value < -1f }
            }
            val showPeekPrev by remember {
                derivedStateOf { liveSwipeOffset.value > 1f }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                // Programmatic swap outgoing disc
                if (showOutgoingSwap) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val swapFraction = swapProgress.value
                                val outgoingTranslation = -dir * slideStepPx * swapFraction
                                translationX = outgoingTranslation
                                alpha = (1f - swapFraction * 0.65f).coerceIn(0f, 1f)
                            },
                    ) {
                        VinylDiscVisual(
                            coverUrl = previousCoverUrl,
                            platterCenter = platterCenter,
                            platterRadius = platterRadius,
                            platterAngleProvider = { platterAngleDeg },
                            deckColors = deckColors,
                            accentColor = colorScheme.primary,
                        )
                    }
                }

                // Live swipe peeking NEXT disc (or outgoing old disc when settling after commitPrev)
                val showRightDisc = showPeekNext && ((dragMode == DragMode.NONE && settleUsesPreviousCover) || nextCoverUrl != null)
                if (showRightDisc) {
                    val rightCover = if (dragMode == DragMode.NONE && settleUsesPreviousCover) {
                        previousCoverUrl
                    } else {
                        nextCoverUrl
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = slideStepPx + liveSwipeOffset.value
                            },
                    ) {
                        VinylDiscVisual(
                            coverUrl = rightCover,
                            platterCenter = platterCenter,
                            platterRadius = platterRadius,
                            platterAngleProvider = { 0f },
                            deckColors = deckColors,
                            accentColor = colorScheme.primary,
                        )
                    }
                }

                // Live swipe peeking PREVIOUS disc (or outgoing old disc when settling after commitNext)
                val showLeftDisc = showPeekPrev && ((dragMode == DragMode.NONE && settleUsesPreviousCover) || prevQueueCoverUrl != null)
                if (showLeftDisc) {
                    val leftCover = if (dragMode == DragMode.NONE && settleUsesPreviousCover) {
                        previousCoverUrl
                    } else {
                        prevQueueCoverUrl
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = -slideStepPx + liveSwipeOffset.value
                            },
                    ) {
                        VinylDiscVisual(
                            coverUrl = leftCover,
                            platterCenter = platterCenter,
                            platterRadius = platterRadius,
                            platterAngleProvider = { 0f },
                            deckColors = deckColors,
                            accentColor = colorScheme.primary,
                        )
                    }
                }

                // Active disc on the platter
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val swapFraction = swapProgress.value
                            val progOffset = if (swapFraction < 0.999f && recordSwapEpoch > 0) {
                                dir * slideStepPx * (1f - swapFraction)
                            } else {
                                0f
                            }
                            translationX = progOffset + liveSwipeOffset.value
                        },
                ) {
                    VinylDiscVisual(
                        coverUrl = coverUrl,
                        platterCenter = platterCenter,
                        platterRadius = platterRadius,
                        platterAngleProvider = { platterAngleDeg },
                        deckColors = deckColors,
                        accentColor = colorScheme.primary,
                        scrubDotRadiusFrac = scrubAnchorRadiusFrac,
                        scrubDotLocalAngleDeg = scrubAnchorLocalAngleDeg,
                        scrubDotAlphaProvider = { scrubDotAlphaState.value },
                    )
                }
            }

            // Physical rim flame ring rendered above vinyl grooves; keep running continuously even on pause
            if (fireStyle != null) {
                CompositionLocalProvider(LocalPlatterAnimationsActive provides animationsActive) {
                    VinylRimFireRing(
                        platterCenter = platterCenter,
                        platterRadius = platterRadius,
                        platterAngleProvider = { platterAngleDeg },
                        style = fireStyle,
                        energyProvider = { displayEnergy },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val swapFraction = swapProgress.value
                                val activeDiscOffsetX = (if (swapFraction < 0.999f && recordSwapEpoch > 0) {
                                    dir * slideStepPx * (1f - swapFraction)
                                } else {
                                    0f
                                }) + liveSwipeOffset.value
                                translationX = activeDiscOffsetX
                                alpha = (1f - abs(activeDiscOffsetX) / (slideStepPx * 0.45f)).coerceIn(0f, 1f)
                                clip = false
                            },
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

private class FloatHolder(var value: Float)

@Composable
private fun VinylDiscVisual(
    coverUrl: String?,
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    deckColors: PlatterDeckColors,
    accentColor: Color,
    scrubDotRadiusFrac: Float = 0.68f,
    scrubDotLocalAngleDeg: Float = 0f,
    scrubDotAlphaProvider: () -> Float = { 0f },
) {
    val density = LocalDensity.current
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val scrubDotStroke = remember(density) { Stroke(width = with(density) { 1.8.dp.toPx() }) }

    val sheenBrush = remember(platterCenter) {
        Brush.sweepGradient(
            0.00f to Color.Transparent,
            0.08f to Color.White.copy(alpha = 0.08f),
            0.18f to Color.Transparent,
            0.50f to Color.Transparent,
            0.58f to Color.White.copy(alpha = 0.07f),
            0.68f to Color.Transparent,
            1.00f to Color.Transparent,
            center = platterCenter,
        )
    }

    val staticGroovesMod = remember(platterCenter, platterRadius, deckColors, sheenBrush) {
        Modifier.drawWithCache {
            val grooveStroke = Stroke(width = 0.85.dp.toPx())
            val outerRimStroke = Stroke(width = 1.2.dp.toPx())
            onDrawBehind {
                drawCircle(
                    color = deckColors.vinylBody,
                    radius = platterRadius * 0.985f,
                    center = platterCenter,
                )
                val steps = 16
                val span = DISC_OUTER_GROOVE_FRAC - DISC_INNER_GROOVE_FRAC
                for (i in 0..steps) {
                    val frac = DISC_INNER_GROOVE_FRAC + (i.toFloat() / steps) * span
                    drawCircle(
                        color = if (i % 3 == 0) deckColors.vinylGrooveLight else deckColors.vinylGrooveDark,
                        radius = platterRadius * frac,
                        center = platterCenter,
                        style = grooveStroke,
                    )
                }
                // Fixed studio light anisotropic sheen across grooves
                drawCircle(
                    brush = sheenBrush,
                    radius = platterRadius * 0.97f,
                    center = platterCenter,
                )
                drawCircle(
                    color = deckColors.vinylOuterRim,
                    radius = platterRadius * 0.985f,
                    center = platterCenter,
                    style = outerRimStroke,
                )
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 100% static vinyl body, concentric grooves & sheen (0 redraws per spin frame)
        Spacer(modifier = Modifier.fillMaxSize().then(staticGroovesMod))

        // Scrubbing reference dot overlay (early-returns when idle)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scrubDotAlpha = scrubDotAlphaProvider()
            if (scrubDotAlpha <= 0.01f) return@Canvas
            val angle = platterAngleProvider()
            val rad = Math.toRadians((scrubDotLocalAngleDeg + angle).toDouble())
            val rPx = platterRadius * scrubDotRadiusFrac
            val dotCenter = Offset(
                platterCenter.x + cos(rad).toFloat() * rPx,
                platterCenter.y + sin(rad).toFloat() * rPx,
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.45f * scrubDotAlpha),
                radius = 7.dp.toPx(),
                center = dotCenter,
            )
            drawCircle(
                color = Color.White.copy(alpha = scrubDotAlpha),
                radius = 5.2.dp.toPx(),
                center = dotCenter,
            )
            drawCircle(
                color = accentColor.copy(alpha = scrubDotAlpha),
                radius = 5.2.dp.toPx(),
                center = dotCenter,
                style = scrubDotStroke,
            )
        }

        // Large circular Cover Art Label in the center (NO center spindle dot!)
        val labelDiameterFrac = DISC_LABEL_RADIUS_FRAC * 2f
        val labelDiameterDp = with(density) { (platterRadius * labelDiameterFrac).toDp() }
        val labelOffsetX = with(density) { (platterCenter.x - platterRadius * DISC_LABEL_RADIUS_FRAC).toDp() }
        val labelOffsetY = with(density) { (platterCenter.y - platterRadius * DISC_LABEL_RADIUS_FRAC).toDp() }

        Box(
            modifier = Modifier
                .padding(start = labelOffsetX, top = labelOffsetY)
                .size(labelDiameterDp)
                .graphicsLayer {
                    rotationZ = platterAngleProvider()
                    shape = CircleShape
                    clip = true
                }
                .background(surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(labelDiameterDp * 0.42f),
            )
            if (!coverUrl.isNullOrBlank()) {
                key(coverUrl) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = com.platter.music.ui.theme.LocalPlatterStrings.current.coverDesc,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
