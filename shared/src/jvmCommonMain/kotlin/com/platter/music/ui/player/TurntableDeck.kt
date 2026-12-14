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
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformVinylDiscSurface
import com.platter.music.platform.PlatformVinylSpindleOverlay
import com.platter.music.platform.rememberPlatformTiltLightOffset
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.components.buildEngravingRingUnit
import com.platter.music.ui.components.diamondEngravingBrush
import com.platter.music.ui.components.medalEngravingInkColor
import com.platter.music.ui.components.shouldUseGoldDiamondEngraving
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
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

private const val DISC_LABEL_RADIUS_FRAC = 0.352f
private const val DISC_SPINDLE_RADIUS_FRAC = 0.032f
private const val DISC_INNER_GROOVE_FRAC = 0.385f
private const val DISC_OUTER_GROOVE_FRAC = 0.892f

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
    secondaryAccentColor: Color = accentColor,
    coverWhiteness: Float = 0f,
    isPlaying: Boolean,
    isTonearmOnRecord: Boolean,
    medalStyle: DiscMedalStyle? = null,
    engravingArtist: String = "",
    engravingTitle: String = "",
    engravingPlayCount: Int = 0,
    tiltLightingEnabled: Boolean = true,
    bpmDiscSpeedEnabled: Boolean = true,
    audioEnergyProvider: () -> Float = { 0f },
    rhythmProvider: () -> AudioRhythmSnapshot = { AudioRhythmSnapshot.ZERO },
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
    freezeDiscEffectsProvider: () -> Boolean = { false },
    onCenterCoverClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val animationsActive = LocalPlatterAnimationsActive.current
    val lightTiltState = rememberPlatformTiltLightOffset(enabled = tiltLightingEnabled)

    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestFreezeDiscEffects by rememberUpdatedState(freezeDiscEffectsProvider)
    val latestIsTonearmOnRecord by rememberUpdatedState(isTonearmOnRecord)
    val latestBpmDiscSpeedEnabled by rememberUpdatedState(bpmDiscSpeedEnabled)
    val latestRhythmProvider by rememberUpdatedState(rhythmProvider)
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
    var currentSpinDegPerSec by remember { mutableFloatStateOf(TonearmGeometry.RPM_33_DEG_PER_SEC) }
    var dragMode by remember { mutableStateOf(DragMode.NONE) }
    var displayEnergy by remember { mutableFloatStateOf(0f) }

    // Scrubbing & inertial coast state
    var isCoastingScrub by remember { mutableStateOf(false) }
    var coastVelocityDegPerSec by remember { mutableFloatStateOf(0f) }
    var scrubPreviewMs by remember { mutableLongStateOf(positionMsProvider()) }
    var coastHapticAccum by remember { mutableFloatStateOf(0f) }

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
            val rhythm = latestRhythmProvider()
            val startVel = if (latestBpmDiscSpeedEnabled) {
                TonearmGeometry.rhythmToPlatterDegPerSec(
                    bpm = rhythm.estimatedBpm,
                    confidence = rhythm.bpmConfidence,
                    energy = rhythm.energy,
                    dynamism = rhythm.dynamism,
                    beatPulse = maxOf(rhythm.bassPulse, rhythm.midPulse * 0.7f),
                )
            } else {
                TonearmGeometry.RPM_33_DEG_PER_SEC
            }
            currentSpinDegPerSec = startVel
            angularVelocityRef.value = startVel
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
                        val rhythm = latestRhythmProvider()
                        val desiredSpin = if (latestBpmDiscSpeedEnabled) {
                            TonearmGeometry.rhythmToPlatterDegPerSec(
                                bpm = rhythm.estimatedBpm,
                                confidence = rhythm.bpmConfidence,
                                energy = rhythm.energy,
                                dynamism = rhythm.dynamism,
                                beatPulse = maxOf(rhythm.bassPulse, rhythm.midPulse * 0.7f),
                            )
                        } else {
                            TonearmGeometry.RPM_33_DEG_PER_SEC
                        }
                        val spinRate = if (desiredSpin > currentSpinDegPerSec) 2.6f else 1.5f
                        currentSpinDegPerSec = smoothExp(currentSpinDegPerSec, desiredSpin, ratePerSec = spinRate, dtSec = dt)
                        val targetVel = if (latestIsPlaying) currentSpinDegPerSec else 0f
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

                        // Vinyl Disc -> Horizontal swipe for tracks, vertical swipes pass through to screen, or hold (180ms) for scrubbing
                        if (distToPlatter <= platterRadius * 1.12f) {
                            val onCenterLabel = distToPlatter <= platterRadius * maxOf(DISC_LABEL_RADIUS_FRAC * 1.15f, 0.42f)
                            if (onCenterLabel && isCoastingScrub) {
                                isCoastingScrub = false
                                coastVelocityDegPerSec = 0f
                            }
                            // If user catches an actively coasting outer groove, re-enter scrub immediately without waiting 180ms
                            val caughtCoasting = isCoastingScrub && !onCenterLabel
                            var enteredScrub = caughtCoasting
                            var enteredSwipe = false
                            var initialMoveChange = down
                            val canSwipeNext = !latestSkipLocked && latestHasNextTrack
                            val canSwipePrev = !latestSkipLocked && latestHasPrevTrack

                            if (caughtCoasting) {
                                down.consume()
                            } else {
                                // Center cover opens menu on long-press (~350 ms); outer vinyl scrubs strictly after 180 ms hold.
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
                                            val canSwipeDir = (dx < 0f && canSwipeNext) || (dx > 0f && canSwipePrev)
                                            if (dist >= touchSlopPx * 0.65f && abs(dx) >= abs(dy) * 1.15f && canSwipeDir) {
                                                quickFlickRelease = change
                                                enteredSwipe = true
                                                change.consume()
                                            }
                                            break
                                        }
                                        if (dist > holdSlopPx) {
                                            initialMoveChange = change
                                            val canSwipeDir = (dx < 0f && canSwipeNext) || (dx > 0f && canSwipePrev)
                                            if (abs(dx) >= abs(dy) * 1.15f && canSwipeDir) {
                                                enteredSwipe = true
                                                change.consume()
                                            }
                                            // Vertical drags or out-of-bounds horizontal swipes leave events unconsumed for PlayerScreen / Pager
                                            break
                                        }
                                    }
                                } == null
                                if (timedOut) {
                                    if (onCenterLabel && !enteredSwipe && !enteredScrub) {
                                        down.consume()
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
                                        down.consume()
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

                                val touchAngleDeg = (atan2(
                                    (initialMoveChange.position.y - platterCenter.y).toDouble(),
                                    (initialMoveChange.position.x - platterCenter.x).toDouble(),
                                ) * 180.0 / PI).toFloat()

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
            val glowBrushCache = remember { AmbientGlowBrushCache() }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val glowColor = if (coverUrl != null) animatedAccentState.value else primaryColorFallback
                val glowRadius = (platterRadius * 1.24f).coerceAtLeast(1f)
                val colorArgb = glowColor.toArgb()
                if (glowBrushCache.brush == null ||
                    glowBrushCache.colorArgb != colorArgb ||
                    glowBrushCache.isPlaying != isPlaying ||
                    glowBrushCache.cx != platterCenter.x ||
                    glowBrushCache.cy != platterCenter.y ||
                    glowBrushCache.radius != glowRadius
                ) {
                    glowBrushCache.brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = if (isPlaying) 0.22f else 0.12f),
                            Color.Transparent,
                        ),
                        center = platterCenter,
                        radius = glowRadius,
                    )
                    glowBrushCache.colorArgb = colorArgb
                    glowBrushCache.isPlaying = isPlaying
                    glowBrushCache.cx = platterCenter.x
                    glowBrushCache.cy = platterCenter.y
                    glowBrushCache.radius = glowRadius
                }
                drawCircle(
                    brush = glowBrushCache.brush!!,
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
                        rotate(degrees = platterAngleDeg, pivot = platterCenter) {
                            drawPath(path = tickPath, color = deckColors.strobeTicks, style = tickStroke)
                        }
                    }
                }
            }
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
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
                            lightTiltProvider = { lightTiltState.value },
                            deckColors = deckColors,
                            accentColor = accentColor,
                            secondaryAccentColor = secondaryAccentColor,
                            translationXProvider = { -dir * slideStepPx * swapProgress.value },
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
                            lightTiltProvider = { lightTiltState.value },
                            deckColors = deckColors,
                            accentColor = accentColor,
                            secondaryAccentColor = secondaryAccentColor,
                            translationXProvider = { slideStepPx + liveSwipeOffset.value },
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
                            lightTiltProvider = { lightTiltState.value },
                            deckColors = deckColors,
                            accentColor = accentColor,
                            secondaryAccentColor = secondaryAccentColor,
                            translationXProvider = { -slideStepPx + liveSwipeOffset.value },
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
                        lightTiltProvider = { lightTiltState.value },
                        medalStyle = medalStyle,
                        engravingArtist = engravingArtist,
                        engravingTitle = engravingTitle,
                        engravingPlayCount = engravingPlayCount,
                        deckColors = deckColors,
                        accentColor = accentColor,
                        secondaryAccentColor = secondaryAccentColor,
                        coverWhiteness = coverWhiteness,
                        translationXProvider = {
                            val swapFraction = swapProgress.value
                            val progOffset = if (swapFraction < 0.999f && recordSwapEpoch > 0) {
                                dir * slideStepPx * (1f - swapFraction)
                            } else {
                                0f
                            }
                            progOffset + liveSwipeOffset.value
                        },
                        freezeBackdropProvider = freezeDiscEffectsProvider,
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

private class AmbientGlowBrushCache(
    var colorArgb: Int = 0,
    var isPlaying: Boolean = false,
    var cx: Float = Float.NaN,
    var cy: Float = Float.NaN,
    var radius: Float = Float.NaN,
    var brush: Brush? = null,
)

@Composable
private fun VinylDiscVisual(
    coverUrl: String?,
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    lightTiltProvider: () -> Offset,
    deckColors: PlatterDeckColors,
    accentColor: Color,
    secondaryAccentColor: Color = accentColor,
    coverWhiteness: Float = 0f,
    medalStyle: DiscMedalStyle? = null,
    engravingArtist: String = "",
    engravingTitle: String = "",
    engravingPlayCount: Int = 0,
    translationXProvider: () -> Float = { 0f },
    freezeBackdropProvider: () -> Boolean = { false },
) {
    val density = LocalDensity.current
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val engravingUnit = remember(medalStyle, engravingArtist, engravingTitle, engravingPlayCount) {
        if (medalStyle != null) buildEngravingRingUnit(engravingArtist, engravingTitle, engravingPlayCount) else ""
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Subtle ambient elevation shadow so the crystal platter floats over background artwork
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (platterRadius <= 1f) return@Canvas
            drawCircle(
                brush = Brush.radialGradient(
                    0.82f to Color.Transparent,
                    0.95f to Color.Black.copy(alpha = 0.22f),
                    1.00f to Color.Transparent,
                    center = platterCenter + Offset(0f, platterRadius * 0.025f),
                    radius = platterRadius * 1.07f,
                ),
                radius = platterRadius * 1.07f,
                center = platterCenter + Offset(0f, platterRadius * 0.025f),
            )
        }

        // Frosted glass LP disc + pure hardware blur + 3 environment/tilt-reactive light sources + optional metallic ring
        PlatformVinylDiscSurface(
            platterCenter = platterCenter,
            platterRadius = platterRadius,
            platterAngleProvider = platterAngleProvider,
            medalStyle = medalStyle,
            lightTiltProvider = lightTiltProvider,
            isDark = deckColors.isDark,
            envColor = accentColor,
            envSecondaryColor = secondaryAccentColor,
            coverWhiteness = coverWhiteness,
            translationXProvider = translationXProvider,
            freezeBackdropProvider = freezeBackdropProvider,
            modifier = Modifier.fillMaxSize(),
        )

        // Recessed 360° circular engraving ("ARTIST ★ TRACK ★ ♪ N ★") on Gold / Silver / Liquid Sapphire rim
        if (medalStyle != null && engravingUnit.isNotBlank() && platterRadius > 1f) {
            EngravedRingTextOverlay(
                unitText = engravingUnit,
                medalStyle = medalStyle,
                isDark = deckColors.isDark,
                envColor = accentColor,
                envSecondaryColor = secondaryAccentColor,
                coverWhiteness = coverWhiteness,
                platterCenter = platterCenter,
                platterRadius = platterRadius,
                platterAngleProvider = platterAngleProvider,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Authentic vinyl "apple" center label (~35% radius) + center spindle hole/pin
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
                modifier = Modifier.size(labelDiameterDp * 0.46f),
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

        // Pressed label inner edge border
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (platterRadius <= 1f) return@Canvas
            val labelR = platterRadius * DISC_LABEL_RADIUS_FRAC
            drawCircle(
                color = Color.Black.copy(alpha = 0.55f),
                radius = labelR,
                center = platterCenter,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        // Normal-mapped brushed stainless steel spindle pin + embossed center hole collar
        PlatformVinylSpindleOverlay(
            platterCenter = platterCenter,
            spindleOuterRadius = platterRadius * (DISC_SPINDLE_RADIUS_FRAC * 1.65f),
            lightTiltProvider = lightTiltProvider,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun EngravedRingTextOverlay(
    unitText: String,
    medalStyle: DiscMedalStyle,
    isDark: Boolean,
    envColor: Color,
    envSecondaryColor: Color,
    coverWhiteness: Float,
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer(cacheSize = 96)
    val isDiamond = medalStyle == DiscMedalStyle.DIAMOND
    val useGoldForDiamond = isDiamond && shouldUseGoldDiamondEngraving(
        isDark = isDark,
        primaryColor = envColor,
        secondaryColor = envSecondaryColor,
        coverWhiteness = coverWhiteness,
    )
    val inkColor = if (isDiamond) {
        if (useGoldForDiamond) Color(0xFFEAC156) else Color(0xFFF2F6FC)
    } else {
        medalEngravingInkColor(medalStyle).copy(alpha = 0.86f)
    }
    val recessColor = if (useGoldForDiamond) Color(0xFF1F1002).copy(alpha = 0.84f) else Color(0xFF070C14).copy(alpha = 0.80f)
    val highlightColor = when {
        useGoldForDiamond && !isDark -> Color(0xFFFFF4C4).copy(alpha = 0.56f)
        useGoldForDiamond -> Color(0xFFFFF5C8).copy(alpha = 0.68f)
        isDiamond -> Color.White.copy(alpha = 0.70f)
        else -> Color.White.copy(alpha = 0.36f)
    }
    val engravingLayer = rememberGraphicsLayer().apply {
        compositingStrategy = CompositingStrategy.Offscreen
    }

    key(unitText, medalStyle, useGoldForDiamond, isDark) {
        Spacer(
            modifier = modifier
                .drawWithCache {
                    val ringRadius = platterRadius * 0.948f
                    val circumference = (2.0 * PI * ringRadius).toFloat().coerceAtLeast(1f)
                    var fontPx = (platterRadius * (if (isDiamond) 0.056f else 0.052f)).coerceIn(9.5f, 24f)
                    val baseSpacing = fontPx * (if (isDiamond) 0.16f else 0.14f)
                    val cycle = "$unitText ★ "

                    data class GlyphLayouts(
                        val fill: TextLayoutResult,
                        val lip: TextLayoutResult,
                        val recess: TextLayoutResult,
                    )

                    fun measureUniqueChars(px: Float): Map<Char, GlyphLayouts> {
                        val baseWeight = if (isDiamond) FontWeight.ExtraBold else FontWeight.Bold
                        val inkStyle = TextStyle(
                            color = inkColor,
                            fontSize = px.toSp(),
                            fontWeight = baseWeight,
                            letterSpacing = 0.sp,
                        )
                        val hlStyle = inkStyle.copy(color = highlightColor)
                        val recStyle = inkStyle.copy(color = recessColor)
                        val map = HashMap<Char, GlyphLayouts>(cycle.length)
                        for (ch in cycle) {
                            if (!map.containsKey(ch)) {
                                val s = ch.toString()
                                map[ch] = GlyphLayouts(
                                    fill = textMeasurer.measure(s, inkStyle),
                                    lip = textMeasurer.measure(s, hlStyle),
                                    recess = textMeasurer.measure(s, recStyle),
                                )
                            }
                        }
                        return map
                    }

                    var glyphs = measureUniqueChars(fontPx)
                    var singleCycleRawW = cycle.sumOf { glyphs[it]!!.fill.size.width.toDouble() }.toFloat()
                    var singleCycleTotalW = singleCycleRawW + baseSpacing * cycle.length

                    if (singleCycleTotalW > circumference * 0.96f && singleCycleTotalW > 1f) {
                        fontPx = (fontPx * (circumference * 0.92f / singleCycleTotalW)).coerceAtLeast(8f)
                        glyphs = measureUniqueChars(fontPx)
                        singleCycleRawW = cycle.sumOf { glyphs[it]!!.fill.size.width.toDouble() }.toFloat()
                        singleCycleTotalW = singleCycleRawW + (fontPx * 0.10f) * cycle.length
                    }

                    val repeatCount = if (singleCycleTotalW > 1f) {
                        floor((circumference / singleCycleTotalW).toDouble()).toInt().coerceAtLeast(1)
                    } else {
                        1
                    }
                    val fullText = cycle.repeat(repeatCount)
                    val totalGlyphW = (singleCycleRawW * repeatCount)
                    val nChars = fullText.length.coerceAtLeast(1)
                    val exactSpacing = ((circumference - totalGlyphW) / nChars).coerceAtLeast(0.4f)

                    val placements = ArrayList<Pair<GlyphLayouts, Float>>(nChars)
                    var cursor = 0f
                    for (ch in fullText) {
                        val layouts = glyphs[ch]!!
                        val w = layouts.fill.size.width.toFloat()
                        if (cursor + w > circumference + 2f) break
                        val centerArc = cursor + w * 0.5f
                        val thetaDeg = -90f + (centerArc / circumference) * 360f
                        placements.add(layouts to thetaDeg)
                        cursor += w + exactSpacing
                    }

                    val lw = size.width.toInt().coerceAtLeast(1)
                    val lh = size.height.toInt().coerceAtLeast(1)
                    if (lw > 1 && lh > 1) {
                        val lipOffset = if (isDiamond) 0.58.dp.toPx() else 0.5.dp.toPx()
                        val lipOffsetY = if (isDiamond) 0.68.dp.toPx() else 0.5.dp.toPx()
                        val recOffset = 0.48.dp.toPx()
                        val recOffsetY = 0.58.dp.toPx()
                        engravingLayer.record(size = IntSize(lw, lh)) {
                            if (isDiamond) {
                                // Three-pass debossed stamping in platter space matching top-left key light L1
                                for (pass in 0..2) {
                                    val ox = when (pass) { 0 -> lipOffset; 1 -> -recOffset; else -> 0f }
                                    val oy = when (pass) { 0 -> lipOffsetY; 1 -> -recOffsetY; else -> 0f }
                                    for ((layouts, thetaDeg) in placements) {
                                        val thetaRad = Math.toRadians(thetaDeg.toDouble())
                                        val gx = platterCenter.x + cos(thetaRad).toFloat() * ringRadius + ox
                                        val gy = platterCenter.y + sin(thetaRad).toFloat() * ringRadius + oy
                                        rotate(degrees = thetaDeg + 90f, pivot = Offset(gx, gy)) {
                                            val layout = when (pass) {
                                                0 -> layouts.lip
                                                1 -> layouts.recess
                                                else -> layouts.fill
                                            }
                                            val topLeft = Offset(
                                                x = gx - layout.size.width / 2f,
                                                y = gy - layout.size.height / 2f,
                                            )
                                            if (pass == 2) {
                                                drawText(
                                                    textLayoutResult = layout,
                                                    brush = diamondEngravingBrush(
                                                        useGold = useGoldForDiamond,
                                                        isDark = isDark,
                                                        startY = topLeft.y,
                                                        endY = topLeft.y + layout.size.height,
                                                    ),
                                                    topLeft = topLeft,
                                                )
                                            } else {
                                                drawText(layout, topLeft = topLeft)
                                            }
                                        }
                                    }
                                }
                            } else {
                                for ((layouts, thetaDeg) in placements) {
                                    val thetaRad = Math.toRadians(thetaDeg.toDouble())
                                    val gx = platterCenter.x + cos(thetaRad).toFloat() * ringRadius
                                    val gy = platterCenter.y + sin(thetaRad).toFloat() * ringRadius
                                    rotate(degrees = thetaDeg + 90f, pivot = Offset(gx, gy)) {
                                        val topLeft = Offset(
                                            x = gx - layouts.fill.size.width / 2f,
                                            y = gy - layouts.fill.size.height / 2f,
                                        )
                                        drawText(layouts.lip, topLeft = topLeft + Offset(lipOffset, lipOffsetY))
                                        drawText(layouts.fill, topLeft = topLeft)
                                    }
                                }
                            }
                        }
                    }

                    onDrawBehind {
                        if (lw > 1 && lh > 1) {
                            rotate(degrees = platterAngleProvider(), pivot = platterCenter) {
                                drawLayer(engravingLayer)
                            }
                        }
                    }
                },
        )
    }
}
