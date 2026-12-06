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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.ui.components.FireStyle
import com.platter.music.ui.components.PlayCountCornerRibbon
import com.platter.music.ui.components.RibbonCorner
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
    fireStyle: FireStyle? = null,
    playCount: Int = 0,
    playStatsPeriod: PlayStatsPeriod = PlayStatsPeriod.MONTH,
    onCyclePlayStatsPeriod: (() -> Unit)? = null,
    onLongPressPlayStats: (() -> Unit)? = null,
    audioEnergyProvider: () -> Float = { 0f },
    beatPulseProvider: () -> Float = { 0f },
    progressProvider: () -> Float,
    durationMs: Long,
    positionMsProvider: () -> Long,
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
    val latestProgressProvider by rememberUpdatedState(progressProvider)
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

    var platterAngleDeg by remember { mutableFloatStateOf(0f) }
    var angularVelocityDegPerSec by remember { mutableFloatStateOf(0f) }
    var dragMode by remember { mutableStateOf(DragMode.NONE) }
    var displayBeat by remember { mutableFloatStateOf(0f) }
    var displayEnergy by remember { mutableFloatStateOf(0f) }

    // Scrubbing & inertial coast state (single rotating reference dot on the disc)
    var isCoastingScrub by remember { mutableStateOf(false) }
    var coastVelocityDegPerSec by remember { mutableFloatStateOf(0f) }
    var scrubPreviewMs by remember { mutableLongStateOf(positionMsProvider()) }
    var scrubAnchorRadiusFrac by remember { mutableFloatStateOf(0.68f) }
    var scrubAnchorLocalAngleDeg by remember { mutableFloatStateOf(0f) }
    var coastHapticAccum by remember { mutableFloatStateOf(0f) }

    val scrubDotAlpha by animateFloatAsState(
        targetValue = if (dragMode == DragMode.PLATTER || isCoastingScrub) 1f else 0f,
        animationSpec = tween(220),
        label = "scrubDotAlpha",
    )

    // Live swipe translation (Animatable read only inside graphicsLayer for zero recomposition!)
    val liveSwipeOffset = remember { Animatable(0f) }
    var swipeSnapJob by remember { mutableStateOf<Job?>(null) }

    // Programmatic button-triggered two-disc swap animation (only runs once per epoch, never on tab switch)
    val swapProgress = remember { Animatable(1f) }
    var tonearmAngleDeg by remember {
        mutableFloatStateOf(
            TonearmGeometry.progressToTonearmAngle(
                progress = progressProvider(),
                isParked = !isTonearmOnRecord && !isPlaying,
            ),
        )
    }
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

    // Frame-rate-independent inertial spin, coast, audio-reactive smoothing, and tonearm sweep.
    // Suspends cleanly via snapshotFlow whenever paused and settled so idle windows consume 0 FPS.
    LaunchedEffect(animationsActive) {
        if (!animationsActive) return@LaunchedEffect
        fun shouldTickFrame(): Boolean {
            if (latestIsPlaying || latestIsTonearmOnRecord || isCoastingScrub || dragMode != DragMode.NONE) return true
            if (abs(angularVelocityDegPerSec) > 0.2f) return true
            if (displayBeat > 0.002f || displayEnergy > 0.002f) return true
            if (swapProgress.value < 0.999f) return true
            return abs(TonearmGeometry.PARKED_ANGLE_DEG - tonearmAngleDeg) >= 0.005f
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
                        angularVelocityDegPerSec += (targetVel - angularVelocityDegPerSec) * (dt * accel).coerceAtMost(1f)
                        if (abs(angularVelocityDegPerSec) > 0.2f) {
                            platterAngleDeg = (platterAngleDeg + angularVelocityDegPerSec * dt) % 360f
                        } else if (!latestIsPlaying) {
                            angularVelocityDegPerSec = 0f
                        }
                    }

                    if (latestIsPlaying) {
                        val b = beatPulseProvider().coerceIn(0f, 1f)
                        val e = audioEnergyProvider().coerceIn(0f, 1f)
                        val beatRate = if (b > displayBeat) 40f else 7.5f
                        displayBeat = smoothExp(displayBeat, b, ratePerSec = beatRate, dtSec = dt)
                        displayEnergy = smoothExp(displayEnergy, e, ratePerSec = 10f, dtSec = dt)
                    } else {
                        if (displayBeat > 0.002f) {
                            displayBeat = smoothExp(displayBeat, 0f, ratePerSec = 10f, dtSec = dt)
                        } else {
                            displayBeat = 0f
                        }
                        if (displayEnergy > 0.002f) {
                            displayEnergy = smoothExp(displayEnergy, 0f, ratePerSec = 10f, dtSec = dt)
                        } else {
                            displayEnergy = 0f
                        }
                    }

                    val swappingTonearm = swapProgress.value < 0.65f || dragMode == DragMode.TRACK_SWIPE
                    val targetTonearm = if (swappingTonearm) {
                        TonearmGeometry.PARKED_ANGLE_DEG
                    } else {
                        TonearmGeometry.progressToTonearmAngle(
                            progress = latestProgressProvider(),
                            isParked = !latestIsTonearmOnRecord && !latestIsPlaying,
                        )
                    }
                    if (abs(targetTonearm - tonearmAngleDeg) < 0.005f) {
                        tonearmAngleDeg = targetTonearm
                    } else {
                        tonearmAngleDeg = smoothExp(tonearmAngleDeg, targetTonearm, ratePerSec = 9.5f, dtSec = dt)
                    }
                }
                lastNanos = nanos
            }
        }
    }

    val animatedAccent by animateColorAsState(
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
        val glowColor = if (coverUrl != null) animatedAccent else colorScheme.primary
        val plinthPadH = with(density) { (widthPx * 0.02f).toDp() }
        val plinthPadV = with(density) { (heightPx * 0.04f).toDp() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = plinthPadH, vertical = plinthPadV)
                .liquidGlass(
                    cornerRadius = 26.dp,
                    isDark = deckColors.isDark,
                    tint = glowColor,
                    useContentBackdrop = false,
                    blurRadius = 0.dp,
                    refractionThickness = 18.dp,
                    dispersion = 4.4f,
                ),
        )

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
                                    if (!movedFar && !latestControlsLocked) {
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

                            val onCenterLabel = distToPlatter <=
                                platterRadius * TonearmGeometry.LABEL_RADIUS_FRAC * 1.25f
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
                                val holdSlopPx = if (onCenterLabel) touchSlopPx * 2.4f else touchSlopPx
                                val timedOut = withTimeoutOrNull(holdMs) {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        val dx = change.position.x - down.position.x
                                        val dy = change.position.y - down.position.y
                                        val dist = hypot(dx, dy)
                                        if (dist > holdSlopPx) {
                                            initialMoveChange = change
                                            if (onCenterLabel) {
                                                if (abs(dx) >= abs(dy) * 1.1f) {
                                                    enteredSwipe = true
                                                    change.consume()
                                                    break
                                                }
                                                // Small vertical drift on center cover does not cancel the long-press.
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
                            }

                            if (!caughtCoasting && !enteredSwipe && !enteredScrub) {
                                return@awaitEachGesture
                            }

                            if (enteredSwipe) {
                                dragMode = DragMode.TRACK_SWIPE
                                var lastX = initialMoveChange.position.x
                                var lastTimeMs = initialMoveChange.uptimeMillis
                                var vxPxPerSec = 0f

                                val canSwipeNext = !latestSkipLocked && latestHasNextTrack
                                val canSwipePrev = !latestSkipLocked && latestHasPrevTrack
                                val initDx = initialMoveChange.position.x - down.position.x
                                val clampedInit = clampLiveSwipe(
                                    dx = initDx,
                                    hasNext = canSwipeNext,
                                    hasPrev = canSwipePrev,
                                    slideStepPx = slideStepPx,
                                )
                                swipeSnapJob?.cancel()
                                swipeSnapJob = scope.launch { liveSwipeOffset.snapTo(clampedInit) }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        val currentOffset = liveSwipeOffset.value
                                        val commitNext = (currentOffset < -slideStepPx * 0.22f || vxPxPerSec < -650f) &&
                                            canSwipeNext
                                        val commitPrev = (currentOffset > slideStepPx * 0.22f || vxPxPerSec > 650f) &&
                                            canSwipePrev

                                        dragMode = DragMode.NONE
                                        swipeSnapJob?.cancel()
                                        swipeSnapJob = scope.launch {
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
                                        hasNext = canSwipeNext,
                                        hasPrev = canSwipePrev,
                                        slideStepPx = slideStepPx,
                                    )
                                    swipeSnapJob?.cancel()
                                    swipeSnapJob = scope.launch { liveSwipeOffset.snapTo(clampedDx) }
                                }
                                return@awaitEachGesture
                            }

                            if (enteredScrub && !latestControlsLocked && latestDurationMs > 0L) {
                                isCoastingScrub = false
                                coastVelocityDegPerSec = 0f

                                dragMode = DragMode.PLATTER
                                angularVelocityDegPerSec = 0f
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
                                    TonearmGeometry.LABEL_RADIUS_FRAC + 0.08f,
                                    TonearmGeometry.OUTER_GROOVE_RADIUS_FRAC,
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
            // 1. Beat-Reactive Perimeter Accent + Ambient Cover Glow + Platter Strobe Rim
            val glowBrush = remember(platterCenter, platterRadius, glowColor, isPlaying) {
                Brush.radialGradient(
                    colors = listOf(
                        glowColor.copy(alpha = if (isPlaying) 0.24f else 0.11f),
                        Color.Transparent,
                    ),
                    center = platterCenter,
                    radius = platterRadius * 1.28f,
                )
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val beat = if (isPlaying) displayBeat else 0f
                val plinthTopLeft = Offset(size.width * 0.02f, size.height * 0.04f)
                val plinthSize = Size(size.width * 0.96f, size.height * 0.92f)
                val plinthCorner = CornerRadius(26.dp.toPx(), 26.dp.toPx())

                if (beat > 0.02f) {
                    drawRoundRect(
                        color = glowColor.copy(alpha = (0.32f * beat).coerceIn(0f, 0.38f)),
                        topLeft = plinthTopLeft,
                        size = plinthSize,
                        cornerRadius = plinthCorner,
                        style = Stroke(width = (1.5.dp + 3.2.dp * beat).toPx()),
                    )
                    drawRoundRect(
                        color = glowColor.copy(alpha = (0.85f * beat).coerceIn(0f, 0.85f)),
                        topLeft = plinthTopLeft,
                        size = plinthSize,
                        cornerRadius = plinthCorner,
                        style = Stroke(width = (1.0.dp + 1.0.dp * beat).toPx()),
                    )
                }

                drawCircle(
                    brush = glowBrush,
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

                // Beat-reactive Strobe LED indicator bottom-left
                val ledCenter = Offset(size.width * 0.11f, size.height * 0.86f)
                drawCircle(
                    color = if (isPlaying) colorScheme.primary.copy(alpha = (0.18f + 0.58f * beat).coerceAtMost(0.85f)) else Color.Transparent,
                    radius = (7.dp + 8.dp * beat).toPx(),
                    center = ledCenter,
                )
                drawCircle(
                    color = if (isPlaying) colorScheme.primary else colorScheme.outline,
                    radius = (3.1.dp + 1.5.dp * beat).toPx(),
                    center = ledCenter,
                )
            }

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
                if (showOutgoingSwap) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val swapFraction = swapProgress.value
                                val outgoingTranslation = -dir * slideStepPx * swapFraction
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
                            accentColor = colorScheme.primary,
                        )
                    }
                }

                // Live swipe peeking NEXT disc (coming in from the right as user swipes right-to-left)
                if (showPeekNext && nextCoverUrl != null) {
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
                            accentColor = colorScheme.primary,
                        )
                    }
                }

                // Live swipe peeking PREVIOUS disc (coming in from the left as user swipes left-to-right)
                if (showPeekPrev && prevQueueCoverUrl != null) {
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
                        accentColor = colorScheme.primary,
                        scrubDotRadiusFrac = scrubAnchorRadiusFrac,
                        scrubDotLocalAngleDeg = scrubAnchorLocalAngleDeg,
                        scrubDotAlpha = scrubDotAlpha,
                    )
                }
            }

            // Physical rim flame ring rendered above plinth & spinning vinyl, below tonearm/needle/badges
            if (fireStyle != null) {
                CompositionLocalProvider(LocalPlatterAnimationsActive provides (animationsActive && isPlaying)) {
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

            // 3. Precision Tonearm + Clickable Pivot Base + Rest Post + Cartridge
            val armPath = remember { Path() }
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

                rotate(degrees = tonearmAngleDeg, pivot = pivot) {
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
                    armPath.apply {
                        reset()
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

            // 4. Audio Quality plain text bottom-right strictly inside the turntable plinth bounds
            if (streamBadge.isNotBlank()) {
                val isFlac = streamBadge.contains("FLAC")
                val plinthEndDp = with(density) { (widthPx * 0.02f).toDp() }
                val plinthBottomDp = with(density) { (heightPx * 0.04f).toDp() }
                val maxBadgeWidth = with(density) { (widthPx * 0.34f).toDp() }
                Text(
                    text = streamBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isFlac) colorScheme.primary else colorScheme.onBackground.copy(alpha = 0.74f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = plinthEndDp + 16.dp, bottom = plinthBottomDp + 12.dp)
                        .widthIn(max = maxBadgeWidth),
                )
            }

            // 5. Realistic diagonal Play Count corner ribbon in TopStart of plinth
            if (onCyclePlayStatsPeriod != null || playCount > 0) {
                val plinthTopDp = with(density) { (heightPx * 0.04f).toDp() }
                val plinthStartDp = with(density) { (widthPx * 0.02f).toDp() }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = plinthTopDp, start = plinthStartDp)
                        .clip(RoundedCornerShape(topStart = 26.dp)),
                ) {
                    PlayCountCornerRibbon(
                        count = playCount,
                        period = playStatsPeriod,
                        onClick = { onCyclePlayStatsPeriod?.invoke() },
                        onLongClick = { onLongPressPlayStats?.invoke() },
                        size = 62.dp,
                        corner = RibbonCorner.TOP_START,
                        beatPulseProvider = { if (isPlaying) displayBeat else 0f },
                        beatGlowColor = glowColor,
                    )
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val beat = if (isPlaying) displayBeat else 0f
                        if (beat > 0.02f) {
                            val cornerR = CornerRadius(26.dp.toPx(), 26.dp.toPx())
                            drawRoundRect(
                                color = glowColor.copy(alpha = (0.32f * beat).coerceIn(0f, 0.38f)),
                                topLeft = Offset.Zero,
                                size = Size(this.size.width * 2f, this.size.height * 2f),
                                cornerRadius = cornerR,
                                style = Stroke(width = (1.5.dp + 3.2.dp * beat).toPx()),
                            )
                            drawRoundRect(
                                color = glowColor.copy(alpha = (0.85f * beat).coerceIn(0f, 0.85f)),
                                topLeft = Offset.Zero,
                                size = Size(this.size.width * 2f, this.size.height * 2f),
                                cornerRadius = cornerR,
                                style = Stroke(width = (1.0.dp + 1.0.dp * beat).toPx()),
                            )
                        }
                    }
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
    accentColor: Color,
    scrubDotRadiusFrac: Float = 0.68f,
    scrubDotLocalAngleDeg: Float = 0f,
    scrubDotAlpha: Float = 0f,
) {
    val density = LocalDensity.current
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant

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

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val angle = platterAngleProvider()
            drawCircle(
                color = deckColors.vinylBody,
                radius = platterRadius * 0.985f,
                center = platterCenter,
            )

            // Concentric micro-grooves + rotating scrub reference dot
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

                if (scrubDotAlpha > 0.01f) {
                    val rad = Math.toRadians(scrubDotLocalAngleDeg.toDouble())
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
                        style = Stroke(width = 1.8.dp.toPx()),
                    )
                }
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
                    contentDescription = com.platter.music.ui.theme.LocalPlatterStrings.current.coverDesc,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
