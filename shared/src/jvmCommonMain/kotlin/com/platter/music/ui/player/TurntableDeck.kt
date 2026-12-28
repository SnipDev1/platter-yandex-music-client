package com.platter.music.ui.player

import androidx.compose.animation.Animatable as ColorAnimatable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.SideEffect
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
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.PlatformEngravedRingText
import com.platter.music.platform.PlatformHolidayDiscFrostOverlay
import com.platter.music.platform.PlatformVinylDiscSurface
import com.platter.music.platform.rememberPlatformTiltLightOffset
import com.platter.music.ui.holiday.LocalHolidayDiscFrostEnabled
import com.platter.music.ui.components.DISC_LABEL_RADIUS_FRAC
import com.platter.music.ui.components.DISC_RING_OUTER_FRAC
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.components.buildEngravingRingUnit
import com.platter.music.ui.components.resolveEngravingPalette
import com.platter.music.ui.components.smoothExp
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.PlatterDeckColors
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToLong

private const val DISC_INNER_GROOVE_FRAC = DISC_RING_OUTER_FRAC + 0.004f
private const val DISC_OUTER_GROOVE_FRAC = 0.960f

private enum class DragMode {
    NONE,
    PLATTER,
    TRACK_SWIPE,
}

internal data class SettlingDiscSnapshot(
    val coverUrl: String?,
    val accentColor: Color,
    val secondaryAccentColor: Color,
    val coverWhiteness: Float,
    val medalStyle: DiscMedalStyle?,
    val engravingArtist: String,
    val engravingTitle: String,
    val engravingPlayCount: Int,
    val angleDeg: Float,
)

internal fun resolveLiveSwipeOutgoingSnap(
    currentSnap: SettlingDiscSnapshot,
    currentAngleDeg: Float,
    currentTrackKey: Any?,
    nextSnap: SettlingDiscSnapshot,
    prevSnap: SettlingDiscSnapshot,
    lastCommittedFromTrackKey: Any?,
    lastCommitDirection: Int,
): SettlingDiscSnapshot {
    if (lastCommittedFromTrackKey != null && lastCommittedFromTrackKey == currentTrackKey) {
        if (lastCommitDirection > 0 && nextSnap.coverUrl != null) {
            return nextSnap.copy(angleDeg = 0f)
        }
        if (lastCommitDirection < 0 && prevSnap.coverUrl != null) {
            return prevSnap.copy(angleDeg = 0f)
        }
    }
    return currentSnap.copy(angleDeg = currentAngleDeg)
}

private val COVER_SIZE_SUFFIX_REGEX = Regex("/(?:%%|orig|m?\\d+x\\d+)$", RegexOption.IGNORE_CASE)

private fun normalizeAngle360(deg: Float): Float = ((deg % 360f) + 360f) % 360f

internal fun shouldCaptureOutgoingSwapSnapshot(
    trackKey: Any?,
    prevTrackKey: Any?,
    swapEpoch: Int,
    prevSwapEpoch: Int,
): Boolean = trackKey != prevTrackKey || swapEpoch != prevSwapEpoch

internal fun selectOutgoingSwapCoverUrl(
    cachedOutgoingCoverUrl: String?,
    previousCoverUrl: String?,
): String? = cachedOutgoingCoverUrl?.takeIf { it.isNotBlank() } ?: previousCoverUrl

internal fun computeDiscFlyStepPx(
    deckWidthPx: Float,
    viewportWidthPx: Float,
): Float {
    if (deckWidthPx <= 0f) return 0f
    return if (viewportWidthPx > deckWidthPx * 1.25f) {
        maxOf(deckWidthPx * 1.15f, viewportWidthPx * 0.92f + deckWidthPx * 0.62f)
    } else {
        deckWidthPx * 1.04f
    }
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
    nextAccentColor: Color = accentColor,
    nextSecondaryAccentColor: Color = nextAccentColor,
    nextCoverWhiteness: Float = 0f,
    nextMedalStyle: DiscMedalStyle? = null,
    nextEngravingArtist: String = "",
    nextEngravingTitle: String = "",
    nextEngravingPlayCount: Int = 0,
    prevQueueAccentColor: Color = accentColor,
    prevQueueSecondaryAccentColor: Color = prevQueueAccentColor,
    prevQueueCoverWhiteness: Float = 0f,
    prevQueueMedalStyle: DiscMedalStyle? = null,
    prevQueueEngravingArtist: String = "",
    prevQueueEngravingTitle: String = "",
    prevQueueEngravingPlayCount: Int = 0,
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
    swipeFractionState: MutableFloatState? = null,
    buttonSwipeTrigger: Pair<Int, Int> = 0 to 0,
    holdSeekDirectionProvider: () -> Int = { 0 },
    shadowAlphaProvider: () -> Float = { 1f },
    onWheelSeekDeltaMs: ((Long) -> Unit)? = null,
    hasNextTrack: Boolean = nextCoverUrl != null,
    hasPrevTrack: Boolean = prevQueueCoverUrl != null,
    controlsLocked: Boolean = false,
    skipLocked: Boolean = controlsLocked,
    freezeDiscEffectsProvider: () -> Boolean = { false },
    onCenterCoverClick: (() -> Unit)? = null,
    trackKey: Any? = coverUrl,
    viewportWidthPx: Float = 0f,
    swapProgressState: MutableFloatState? = null,
    suppressSwapAnimation: Boolean = false,
    activeDiscAlphaProvider: () -> Float = { 1f },
    onLiveSwipeCommit: (() -> Unit)? = null,
    currentAngleHolder: FloatArray? = null,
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
    val latestHoldSeekDirectionProvider by rememberUpdatedState(holdSeekDirectionProvider)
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
    val isDesktop = LocalPlatformUiActions.current.isDesktop
    val latestIsDesktop by rememberUpdatedState(isDesktop)
    val latestOnCenterCoverClick by rememberUpdatedState(onCenterCoverClick)
    val latestOnCommitLiveSwipeNext by rememberUpdatedState(onCommitLiveSwipeNext)
    val latestOnCommitLiveSwipePrev by rememberUpdatedState(onCommitLiveSwipePrev)

    val platterAngleState = remember { mutableFloatStateOf(0f) }
    val angularVelocityRef = remember { FloatHolder(0f) }
    var currentSpinDegPerSec by remember { mutableFloatStateOf(TonearmGeometry.RPM_33_DEG_PER_SEC) }
    var dragMode by remember { mutableStateOf(DragMode.NONE) }

    // Scrubbing & inertial coast state
    var isCoastingScrub by remember { mutableStateOf(false) }
    var coastVelocityDegPerSec by remember { mutableFloatStateOf(0f) }
    var scrubPreviewMs by remember { mutableLongStateOf(positionMsProvider()) }
    var coastHapticAccum by remember { mutableFloatStateOf(0f) }

    // Live swipe translation (synchronous MutableFloatState during finger drag, Animatable on spring settle)
    val liveSwipeOffset = remember { Animatable(0f) }
    val manualDragPxState = remember { mutableFloatStateOf(0f) }
    val settleStepPxState = remember { mutableFloatStateOf(0f) }
    var swipeSnapJob by remember { mutableStateOf<Job?>(null) }
    var swipeSnapEpoch by remember { mutableIntStateOf(0) }
    var settleUsesPreviousCover by remember { mutableStateOf(false) }
    var settleDirection by remember { mutableIntStateOf(0) }
    var settlingOutgoingSnap by remember { mutableStateOf<SettlingDiscSnapshot?>(null) }
    val latestCurrentSnap = SettlingDiscSnapshot(
        coverUrl = coverUrl,
        accentColor = accentColor,
        secondaryAccentColor = secondaryAccentColor,
        coverWhiteness = coverWhiteness,
        medalStyle = medalStyle,
        engravingArtist = engravingArtist,
        engravingTitle = engravingTitle,
        engravingPlayCount = engravingPlayCount,
        angleDeg = 0f,
    )
    val latestCurrentSnapState by rememberUpdatedState(latestCurrentSnap)
    val latestTrackKey by rememberUpdatedState(trackKey)
    val latestNextSnap by rememberUpdatedState(
        SettlingDiscSnapshot(
            coverUrl = nextCoverUrl,
            accentColor = nextAccentColor,
            secondaryAccentColor = nextSecondaryAccentColor,
            coverWhiteness = nextCoverWhiteness,
            medalStyle = nextMedalStyle,
            engravingArtist = nextEngravingArtist,
            engravingTitle = nextEngravingTitle,
            engravingPlayCount = nextEngravingPlayCount,
            angleDeg = 0f,
        ),
    )
    val latestPrevSnap by rememberUpdatedState(
        SettlingDiscSnapshot(
            coverUrl = prevQueueCoverUrl,
            accentColor = prevQueueAccentColor,
            secondaryAccentColor = prevQueueSecondaryAccentColor,
            coverWhiteness = prevQueueCoverWhiteness,
            medalStyle = prevQueueMedalStyle,
            engravingArtist = prevQueueEngravingArtist,
            engravingTitle = prevQueueEngravingTitle,
            engravingPlayCount = prevQueueEngravingPlayCount,
            angleDeg = 0f,
        ),
    )
    val lastSwipeCommitRef = remember { arrayOfNulls<Any>(2) }
    val prevTrackedKeyRef = remember { arrayOf<Any?>(trackKey) }
    val prevSwapEpochRef = remember { intArrayOf(recordSwapEpoch) }
    val lastKnownSnapRef = remember { arrayOf(latestCurrentSnap) }
    val swapOutgoingSnapRef = remember { arrayOfNulls<SettlingDiscSnapshot>(1) }
    val swapProgress = remember { Animatable(1f) }
    val hasPendingSwap = !suppressSwapAnimation && recordSwapEpoch > lastAnimatedSwapEpoch && recordSwapEpoch > 0 && animationsActive
    if (shouldCaptureOutgoingSwapSnapshot(trackKey, prevTrackedKeyRef[0], recordSwapEpoch, prevSwapEpochRef[0])) {
        swapOutgoingSnapRef[0] = lastKnownSnapRef[0]
        prevTrackedKeyRef[0] = trackKey
        prevSwapEpochRef[0] = recordSwapEpoch
    }
    SideEffect {
        val snapWithAngle = Snapshot.withoutReadObservation {
            latestCurrentSnap.copy(angleDeg = platterAngleState.floatValue)
        }
        lastKnownSnapRef[0] = snapWithAngle
        if (lastSwipeCommitRef[0] != null && trackKey != lastSwipeCommitRef[0]) {
            lastSwipeCommitRef[0] = null
        }
        if (!hasPendingSwap && swapProgress.value >= 0.999f) {
            swapOutgoingSnapRef[0] = null
        }
    }

    val platformContext = LocalPlatformContext.current
    LaunchedEffect(nextCoverUrl, prevQueueCoverUrl, platformContext) {
        val loader = runCatching { SingletonImageLoader.get(platformContext) }.getOrNull() ?: return@LaunchedEffect
        nextCoverUrl?.let { url ->
            loader.enqueue(ImageRequest.Builder(platformContext).data(url).size(600).build())
        }
        prevQueueCoverUrl?.let { url ->
            loader.enqueue(ImageRequest.Builder(platformContext).data(url).size(600).build())
        }
    }

    fun activeSwipePx(): Float =
        if (dragMode == DragMode.TRACK_SWIPE) manualDragPxState.floatValue else liveSwipeOffset.value

    val freezeOutgoingBlur: () -> Boolean = {
        latestFreezeDiscEffects() ||
            settleUsesPreviousCover ||
            liveSwipeOffset.value != 0f ||
            hasPendingSwap ||
            swapProgress.value < 0.999f
    }

    fun launchSwipeSettle(
        startPos: Float,
        initialVelocityPxPerSec: Float,
        slideStepPx: Float,
        commitDirection: Int,
        stiffness: Float,
        dampingRatio: Float,
    ) {
        swipeSnapJob?.cancel()
        val epoch = ++swipeSnapEpoch
        settleStepPxState.floatValue = slideStepPx
        val isCommit = commitDirection != 0
        if (isCommit) {
            val prevCommitDir = (lastSwipeCommitRef[1] as? Int) ?: 0
            settlingOutgoingSnap = resolveLiveSwipeOutgoingSnap(
                currentSnap = latestCurrentSnapState,
                currentAngleDeg = platterAngleState.floatValue,
                currentTrackKey = latestTrackKey,
                nextSnap = latestNextSnap,
                prevSnap = latestPrevSnap,
                lastCommittedFromTrackKey = lastSwipeCommitRef[0],
                lastCommitDirection = prevCommitDir,
            )
            lastSwipeCommitRef[0] = latestTrackKey
            lastSwipeCommitRef[1] = commitDirection
            settleUsesPreviousCover = true
            settleDirection = commitDirection
            onLiveSwipeCommit?.invoke()
            if (commitDirection > 0) latestOnCommitLiveSwipeNext() else latestOnCommitLiveSwipePrev()
        } else {
            settlingOutgoingSnap = null
            settleUsesPreviousCover = false
            settleDirection = 0
        }
        swipeSnapJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                swapProgress.snapTo(1f)
                swapProgressState?.floatValue = 1f
                liveSwipeOffset.snapTo(startPos)
                swipeFractionState?.floatValue = (startPos / slideStepPx).coerceIn(-1f, 1f)
                liveSwipeOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = dampingRatio,
                        stiffness = stiffness,
                        visibilityThreshold = 1.2f,
                    ),
                    initialVelocity = initialVelocityPxPerSec,
                ) {
                    swipeFractionState?.floatValue = (value / slideStepPx).coerceIn(-1f, 1f)
                }
            } finally {
                if (swipeSnapEpoch == epoch) {
                    settleUsesPreviousCover = false
                    settleDirection = 0
                    settlingOutgoingSnap = null
                    swipeFractionState?.floatValue = 0f
                }
            }
        }
    }

    val latestLaunchSwipeSettle by rememberUpdatedState(::launchSwipeSettle)

    LaunchedEffect(recordSwapEpoch, animationsActive, suppressSwapAnimation) {
        if (!animationsActive || suppressSwapAnimation) {
            if (swapProgress.value < 0.999f) {
                swapProgress.snapTo(1f)
            }
            swapProgressState?.floatValue = 1f
            swapOutgoingSnapRef[0] = null
            if (recordSwapEpoch > lastAnimatedSwapEpoch && recordSwapEpoch > 0) {
                onSwapEpochAnimated(recordSwapEpoch)
            }
            return@LaunchedEffect
        }
        if (recordSwapEpoch > lastAnimatedSwapEpoch && recordSwapEpoch > 0) {
            swapProgress.snapTo(0f)
            swapProgressState?.floatValue = 0f
            onSwapEpochAnimated(recordSwapEpoch)
            try {
                swapProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.94f,
                        stiffness = 210f,
                        visibilityThreshold = 0.001f,
                    ),
                ) {
                    swapProgressState?.floatValue = value
                }
            } finally {
                if (!swapProgress.isRunning && swapProgress.value >= 0.999f) {
                    swapProgressState?.floatValue = 1f
                    swapOutgoingSnapRef[0] = null
                }
            }
        }
    }

    LaunchedEffect(coverUrl, durationMs, controlsLocked) {
        isCoastingScrub = false
        coastVelocityDegPerSec = 0f
        if (dragMode == DragMode.NONE && liveSwipeOffset.value == 0f && !settleUsesPreviousCover) {
            swipeFractionState?.floatValue = 0f
        }
    }

    // Clear any leftover inertial velocity whenever off-screen and paused so returning later won't replay spin-down.
    LaunchedEffect(animationsActive, isPlaying) {
        if (!animationsActive && !isPlaying) {
            angularVelocityRef.value = 0f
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
            if (latestIsPlaying || latestHoldSeekDirectionProvider() != 0 || isCoastingScrub || dragMode != DragMode.NONE) return true
            if (abs(angularVelocityRef.value) > 0.2f) return true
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
                        platterAngleState.floatValue = normalizeAngle360(platterAngleState.floatValue + step.deltaDeg)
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
                        val holdDir = latestHoldSeekDirectionProvider().coerceIn(-1, 1)
                        if (holdDir != 0) {
                            val targetHoldVel = TonearmGeometry.resolveHoldSeekVelocityDegPerSec(
                                holdDir = holdDir,
                                currentPositionMs = latestPositionMsProvider(),
                                durationMs = latestDurationMs,
                            )
                            val holdAccel = if (targetHoldVel == 0f) 10.5f else 9.0f
                            angularVelocityRef.value += (targetHoldVel - angularVelocityRef.value) * (dt * holdAccel).coerceAtMost(1f)
                            if (abs(angularVelocityRef.value) > 0.2f) {
                                platterAngleState.floatValue = normalizeAngle360(platterAngleState.floatValue + angularVelocityRef.value * dt)
                            }
                        } else {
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
                                platterAngleState.floatValue = normalizeAngle360(platterAngleState.floatValue + angularVelocityRef.value * dt)
                            } else if (!latestIsPlaying) {
                                angularVelocityRef.value = 0f
                            }
                        }
                    }
                }
                if (currentAngleHolder != null && currentAngleHolder.isNotEmpty()) {
                    currentAngleHolder[0] = platterAngleState.floatValue
                }
                lastNanos = nanos
            }
        }
    }

    val animatedAccent = remember { ColorAnimatable(accentColor) }
    LaunchedEffect(accentColor) {
        if (settleUsesPreviousCover) {
            animatedAccent.snapTo(accentColor)
        } else {
            animatedAccent.animateTo(accentColor, tween(460, easing = FastOutSlowInEasing))
        }
    }

    BoxWithConstraints(
        modifier = modifier.aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val platterCenter = Offset(widthPx * 0.5f, heightPx * 0.5f)
        val platterRadius = minOf(widthPx, heightPx) * 0.475f

        val touchSlopPx = with(density) { 10.dp.toPx() }
        val swipeVelThresholdPx = with(density) { 180.dp.toPx() }
        val snapInitVelPx = with(density) { 300.dp.toPx() }
        val slideStepPx = widthPx * 1.04f
        val flyStepPx = computeDiscFlyStepPx(deckWidthPx = widthPx, viewportWidthPx = viewportWidthPx)
        val activeSettleStepPx = settleStepPxState.floatValue.takeIf { it > 1f } ?: flyStepPx

        var lastHandledButtonSwipeEpoch by remember { mutableIntStateOf(0) }
        LaunchedEffect(buttonSwipeTrigger.first) {
            val (epoch, btnDir) = buttonSwipeTrigger
            if (epoch > lastHandledButtonSwipeEpoch && epoch > 0 && btnDir != 0) {
                lastHandledButtonSwipeEpoch = epoch
                if (!animationsActive || flyStepPx <= 1f) {
                    if (btnDir > 0) latestOnCommitLiveSwipeNext() else latestOnCommitLiveSwipePrev()
                    return@LaunchedEffect
                }
                launchSwipeSettle(
                    startPos = if (btnDir > 0) flyStepPx else -flyStepPx,
                    initialVelocityPxPerSec = 0f,
                    slideStepPx = flyStepPx,
                    commitDirection = btnDir,
                    stiffness = 210f,
                    dampingRatio = 0.94f,
                )
            }
        }

        val wheelSeekMod = if (onWheelSeekDeltaMs != null) {
            Modifier.pointerInput(onWheelSeekDeltaMs, widthPx, heightPx) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        if (event.type == PointerEventType.Scroll) {
                            val change = event.changes.firstOrNull() ?: continue
                            val dist = hypot(change.position.x - platterCenter.x, change.position.y - platterCenter.y)
                            val rawDelta = if (abs(change.scrollDelta.y) >= abs(change.scrollDelta.x)) change.scrollDelta.y else change.scrollDelta.x
                            if (dist <= platterRadius * 1.12f && abs(rawDelta) > 0.001f) {
                                // Scrolling up (negative y) seeks forward +1s per notch & visibly rotates the disc.
                                val deltaMs = (-rawDelta * 1_000f).roundToLong()
                                platterAngleState.floatValue = normalizeAngle360(platterAngleState.floatValue - rawDelta * 12f)
                                if (deltaMs != 0L) {
                                    onWheelSeekDeltaMs(deltaMs)
                                    change.consume()
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(wheelSeekMod)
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
                                var handledDesktopClick = false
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
                                            } else if (latestIsDesktop &&
                                                dist <= touchSlopPx &&
                                                distToPlatter <= platterRadius * 1.02f &&
                                                latestOnCenterCoverClick != null
                                            ) {
                                                change.consume()
                                                handledDesktopClick = true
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
                                if (handledDesktopClick) {
                                    latestOnCenterCoverClick?.invoke()
                                    return@awaitEachGesture
                                }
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
                                    when {
                                        commitNext -> latestLaunchSwipeSettle(
                                            (clamped + slideStepPx).coerceIn(0f, slideStepPx),
                                            vx.coerceAtMost(-snapInitVelPx),
                                            slideStepPx,
                                            1,
                                            240f,
                                            0.94f,
                                        )
                                        commitPrev -> latestLaunchSwipeSettle(
                                            (clamped - slideStepPx).coerceIn(-slideStepPx, 0f),
                                            vx.coerceAtLeast(snapInitVelPx),
                                            slideStepPx,
                                            -1,
                                            240f,
                                            0.94f,
                                        )
                                        else -> swipeSnapJob?.cancel()
                                    }
                                    return@awaitEachGesture
                                }
                            }

                            if (!caughtCoasting && !enteredSwipe && !enteredScrub) {
                                return@awaitEachGesture
                            }

                            if (enteredSwipe) {
                                dragMode = DragMode.TRACK_SWIPE
                                settleStepPxState.floatValue = slideStepPx
                                settleUsesPreviousCover = false
                                settleDirection = 0
                                swipeSnapEpoch++
                                swipeSnapJob?.cancel()
                                val velocityTracker = VelocityTracker().apply {
                                    addPosition(down.uptimeMillis, down.position)
                                    addPosition(initialMoveChange.uptimeMillis, initialMoveChange.position)
                                }

                                val canSwipeNext = !latestSkipLocked && latestHasNextTrack
                                val canSwipePrev = !latestSkipLocked && latestHasPrevTrack
                                // Anchor swipe relative to engagement point so finger follow starts smoothly from 0px.
                                val swipeOriginX = initialMoveChange.position.x
                                var trackedDx = 0f
                                manualDragPxState.floatValue = 0f
                                swipeFractionState?.floatValue = 0f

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
                                        when {
                                            commitNext -> latestLaunchSwipeSettle(
                                                (currentOffset + flyStepPx).coerceIn(0f, flyStepPx),
                                                vxPxPerSec.coerceAtMost(-snapInitVelPx),
                                                flyStepPx,
                                                1,
                                                210f,
                                                0.94f,
                                            )
                                            commitPrev -> latestLaunchSwipeSettle(
                                                (currentOffset - flyStepPx).coerceIn(-flyStepPx, 0f),
                                                vxPxPerSec.coerceAtLeast(snapInitVelPx),
                                                flyStepPx,
                                                -1,
                                                210f,
                                                0.94f,
                                            )
                                            else -> latestLaunchSwipeSettle(
                                                currentOffset,
                                                vxPxPerSec,
                                                flyStepPx,
                                                0,
                                                300f,
                                                0.92f,
                                            )
                                        }
                                        break
                                    }
                                    change.consume()
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)

                                    val rawDx = change.position.x - swipeOriginX
                                    val clampedDx = clampLiveSwipe(
                                        dx = rawDx,
                                        hasNext = canSwipeNext,
                                        hasPrev = canSwipePrev,
                                        slideStepPx = slideStepPx,
                                    )
                                    trackedDx = clampedDx
                                    manualDragPxState.floatValue = clampedDx
                                    swipeFractionState?.floatValue = (clampedDx / slideStepPx).coerceIn(-1f, 1f)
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

                                        platterAngleState.floatValue = normalizeAngle360(platterAngleState.floatValue + delta)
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
            // 1. Subtle Ambient Cover Glow (with live swipe color interpolation)
            val primaryColorFallback = colorScheme.primary
            val glowBrushCache = remember { AmbientGlowBrushCache() }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val baseGlowColor = if (coverUrl != null) {
                    if (settleUsesPreviousCover) accentColor else animatedAccent.value
                } else {
                    primaryColorFallback
                }
                val swipePx = activeSwipePx()
                val glowColor = when {
                    swipePx < -0.5f && (settleDirection < 0 && settleUsesPreviousCover || nextCoverUrl != null) -> {
                        val targetRight = if (dragMode == DragMode.NONE && settleDirection < 0 && settleUsesPreviousCover) {
                            settlingOutgoingSnap?.accentColor ?: nextAccentColor
                        } else {
                            nextAccentColor
                        }
                        lerp(baseGlowColor, targetRight, (-swipePx / slideStepPx).coerceIn(0f, 1f))
                    }
                    swipePx > 0.5f && (settleDirection > 0 && settleUsesPreviousCover || prevQueueCoverUrl != null) -> {
                        val targetLeft = if (dragMode == DragMode.NONE && settleDirection > 0 && settleUsesPreviousCover) {
                            settlingOutgoingSnap?.accentColor ?: prevQueueAccentColor
                        } else {
                            prevQueueAccentColor
                        }
                        lerp(baseGlowColor, targetLeft, (swipePx / slideStepPx).coerceIn(0f, 1f))
                    }
                    else -> baseGlowColor
                }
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

            // 2. Vinyl Discs (Live finger-following swipe OR programmatic directional swap)
            val dir = if (recordSwapDirection >= 0) 1f else -1f
            val showOutgoingSwap by remember(recordSwapEpoch, hasPendingSwap) {
                derivedStateOf { hasPendingSwap || (swapProgress.value < 0.999f && recordSwapEpoch > 0) }
            }
            val showPeekNext by remember {
                derivedStateOf { activeSwipePx() < -1.5f }
            }
            val showPeekPrev by remember {
                derivedStateOf { activeSwipePx() > 1.5f }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                // Programmatic swap outgoing disc
                if (showOutgoingSwap) {
                    val outSnap = swapOutgoingSnapRef[0]
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val swapFraction = if (hasPendingSwap) 0f else swapProgress.value
                                val outgoingTranslation = -dir * flyStepPx * swapFraction
                                translationX = outgoingTranslation
                            },
                    ) {
                        VinylDiscVisual(
                            coverUrl = selectOutgoingSwapCoverUrl(outSnap?.coverUrl, previousCoverUrl),
                            platterCenter = platterCenter,
                            platterRadius = platterRadius,
                            platterAngleProvider = { outSnap?.angleDeg ?: platterAngleState.floatValue },
                            lightTiltProvider = { lightTiltState.value },
                            medalStyle = outSnap?.medalStyle,
                            engravingArtist = outSnap?.engravingArtist.orEmpty(),
                            engravingTitle = outSnap?.engravingTitle.orEmpty(),
                            engravingPlayCount = outSnap?.engravingPlayCount ?: 0,
                            deckColors = deckColors,
                            accentColor = outSnap?.accentColor ?: accentColor,
                            secondaryAccentColor = outSnap?.secondaryAccentColor ?: secondaryAccentColor,
                            coverWhiteness = outSnap?.coverWhiteness ?: coverWhiteness,
                            shadowAlphaProvider = shadowAlphaProvider,
                            translationXProvider = {
                                val swapFraction = if (hasPendingSwap) 0f else swapProgress.value
                                -dir * flyStepPx * swapFraction
                            },
                            freezeBackdropProvider = freezeOutgoingBlur,
                            shaderSlot = 1,
                        )
                    }
                }

                // Live swipe peeking NEXT disc (or outgoing old disc when settling after commitPrev)
                val showRightDisc = showPeekNext &&
                    settleDirection <= 0 &&
                    ((dragMode == DragMode.NONE && settleUsesPreviousCover) || nextCoverUrl != null)
                if (showRightDisc) {
                    val isSettlingPrev = dragMode == DragMode.NONE && settleUsesPreviousCover
                    val outSnap = if (isSettlingPrev) settlingOutgoingSnap else null
                    val rightCover = if (isSettlingPrev) (outSnap?.coverUrl ?: previousCoverUrl) else nextCoverUrl
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = activeSettleStepPx + activeSwipePx()
                            },
                    ) {
                        VinylDiscVisual(
                            coverUrl = rightCover,
                            platterCenter = platterCenter,
                            platterRadius = platterRadius,
                            platterAngleProvider = { outSnap?.angleDeg ?: 0f },
                            lightTiltProvider = { lightTiltState.value },
                            medalStyle = if (isSettlingPrev) outSnap?.medalStyle else nextMedalStyle,
                            engravingArtist = if (isSettlingPrev) outSnap?.engravingArtist.orEmpty() else nextEngravingArtist,
                            engravingTitle = if (isSettlingPrev) outSnap?.engravingTitle.orEmpty() else nextEngravingTitle,
                            engravingPlayCount = if (isSettlingPrev) (outSnap?.engravingPlayCount ?: 0) else nextEngravingPlayCount,
                            deckColors = deckColors,
                            accentColor = if (isSettlingPrev) (outSnap?.accentColor ?: accentColor) else nextAccentColor,
                            secondaryAccentColor = if (isSettlingPrev) (outSnap?.secondaryAccentColor ?: secondaryAccentColor) else nextSecondaryAccentColor,
                            coverWhiteness = if (isSettlingPrev) (outSnap?.coverWhiteness ?: coverWhiteness) else nextCoverWhiteness,
                            shadowAlphaProvider = shadowAlphaProvider,
                            translationXProvider = { activeSettleStepPx + activeSwipePx() },
                            freezeBackdropProvider = if (isSettlingPrev) freezeOutgoingBlur else latestFreezeDiscEffects,
                            shaderSlot = 1,
                        )
                    }
                }

                // Live swipe peeking PREVIOUS disc (or outgoing old disc when settling after commitNext)
                val showLeftDisc = showPeekPrev &&
                    settleDirection >= 0 &&
                    ((dragMode == DragMode.NONE && settleUsesPreviousCover) || prevQueueCoverUrl != null)
                if (showLeftDisc) {
                    val isSettlingNext = dragMode == DragMode.NONE && settleUsesPreviousCover
                    val outSnap = if (isSettlingNext) settlingOutgoingSnap else null
                    val leftCover = if (isSettlingNext) (outSnap?.coverUrl ?: previousCoverUrl) else prevQueueCoverUrl
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = -activeSettleStepPx + activeSwipePx()
                            },
                    ) {
                        VinylDiscVisual(
                            coverUrl = leftCover,
                            platterCenter = platterCenter,
                            platterRadius = platterRadius,
                            platterAngleProvider = { outSnap?.angleDeg ?: 0f },
                            lightTiltProvider = { lightTiltState.value },
                            medalStyle = if (isSettlingNext) outSnap?.medalStyle else prevQueueMedalStyle,
                            engravingArtist = if (isSettlingNext) outSnap?.engravingArtist.orEmpty() else prevQueueEngravingArtist,
                            engravingTitle = if (isSettlingNext) outSnap?.engravingTitle.orEmpty() else prevQueueEngravingTitle,
                            engravingPlayCount = if (isSettlingNext) (outSnap?.engravingPlayCount ?: 0) else prevQueueEngravingPlayCount,
                            deckColors = deckColors,
                            accentColor = if (isSettlingNext) (outSnap?.accentColor ?: accentColor) else prevQueueAccentColor,
                            secondaryAccentColor = if (isSettlingNext) (outSnap?.secondaryAccentColor ?: secondaryAccentColor) else prevQueueSecondaryAccentColor,
                            coverWhiteness = if (isSettlingNext) (outSnap?.coverWhiteness ?: coverWhiteness) else prevQueueCoverWhiteness,
                            shadowAlphaProvider = shadowAlphaProvider,
                            translationXProvider = { -activeSettleStepPx + activeSwipePx() },
                            freezeBackdropProvider = if (isSettlingNext) freezeOutgoingBlur else latestFreezeDiscEffects,
                            shaderSlot = 2,
                        )
                    }
                }

                // Active disc on the platter
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val swapFraction = if (hasPendingSwap) 0f else swapProgress.value
                            val progOffset = if ((hasPendingSwap || swapFraction < 0.999f) && recordSwapEpoch > 0) {
                                dir * flyStepPx * (1f - swapFraction)
                            } else {
                                0f
                            }
                            translationX = progOffset + activeSwipePx()
                            alpha = activeDiscAlphaProvider().coerceIn(0f, 1f)
                        },
                ) {
                    VinylDiscVisual(
                        coverUrl = coverUrl,
                        platterCenter = platterCenter,
                        platterRadius = platterRadius,
                        platterAngleProvider = { platterAngleState.floatValue },
                        lightTiltProvider = { lightTiltState.value },
                        medalStyle = medalStyle,
                        engravingArtist = engravingArtist,
                        engravingTitle = engravingTitle,
                        engravingPlayCount = engravingPlayCount,
                        deckColors = deckColors,
                        accentColor = accentColor,
                        secondaryAccentColor = secondaryAccentColor,
                        coverWhiteness = coverWhiteness,
                        shadowAlphaProvider = shadowAlphaProvider,
                        translationXProvider = {
                            val swapFraction = if (hasPendingSwap) 0f else swapProgress.value
                            val progOffset = if ((hasPendingSwap || swapFraction < 0.999f) && recordSwapEpoch > 0) {
                                dir * flyStepPx * (1f - swapFraction)
                            } else {
                                0f
                            }
                            progOffset + activeSwipePx()
                        },
                        freezeBackdropProvider = latestFreezeDiscEffects,
                        shaderSlot = 0,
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
    shadowAlphaProvider: () -> Float = { 1f },
    translationXProvider: () -> Float = { 0f },
    freezeBackdropProvider: () -> Boolean = { false },
    shaderSlot: Int = 0,
) {
    val density = LocalDensity.current
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val engravingUnit = remember(medalStyle, engravingArtist, engravingTitle, engravingPlayCount) {
        if (medalStyle != null) buildEngravingRingUnit(engravingArtist, engravingTitle, engravingPlayCount) else ""
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Soft ambient elevation shadow calibrated to fade smoothly as the disc tilts in 3D
        val shadowBaseAlpha = if (deckColors.isDark) 0.10f else 0.22f
        val shadowCenter = remember(platterCenter, platterRadius) {
            platterCenter + Offset(0f, platterRadius * 0.016f)
        }
        val shadowOuterRadius = platterRadius * 1.065f
        val shadowBrush = remember(shadowBaseAlpha, shadowCenter, shadowOuterRadius) {
            if (shadowOuterRadius <= 1f) null else Brush.radialGradient(
                0.78f to Color.Transparent,
                0.92f to Color.Black.copy(alpha = shadowBaseAlpha),
                1.00f to Color.Transparent,
                center = shadowCenter,
                radius = shadowOuterRadius,
            )
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val brush = shadowBrush ?: return@Canvas
            val shadowFade = shadowAlphaProvider().coerceIn(0f, 1f)
            if (shadowFade <= 0.005f) return@Canvas
            drawCircle(
                brush = brush,
                radius = shadowOuterRadius,
                center = shadowCenter,
                alpha = shadowFade,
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
            shaderSlot = shaderSlot,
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

        val latestShadowAlphaProvider by rememberUpdatedState(shadowAlphaProvider)
        val showDiscFrost by remember {
            derivedStateOf { latestShadowAlphaProvider() > 0.005f }
        }
        if (LocalHolidayDiscFrostEnabled.current && platterRadius > 1f && showDiscFrost) {
            PlatformHolidayDiscFrostOverlay(
                platterCenter = platterCenter,
                platterRadius = platterRadius,
                platterAngleProvider = platterAngleProvider,
                lightTiltProvider = lightTiltProvider,
                isDark = deckColors.isDark,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Authentic vinyl "apple" center label (~35% radius)
        val platformContext = LocalPlatformContext.current
        val activeLabelFrac = if (medalStyle != null) DISC_LABEL_RADIUS_FRAC else DISC_RING_OUTER_FRAC
        val labelDiameterFrac = activeLabelFrac * 2f
        val labelDiameterDp = with(density) { (platterRadius * labelDiameterFrac).toDp() }
        val labelOffsetX = with(density) { (platterCenter.x - platterRadius * activeLabelFrac).toDp() }
        val labelOffsetY = with(density) { (platterCenter.y - platterRadius * activeLabelFrac).toDp() }
        val fallbackCoverUrl = remember(coverUrl) {
            if (!coverUrl.isNullOrBlank() && coverUrl.startsWith("http", ignoreCase = true)) {
                COVER_SIZE_SUFFIX_REGEX
                    .replace(coverUrl, "/200x200")
                    .takeIf { it != coverUrl }
            } else {
                null
            }
        }
        val fallbackModel = remember(fallbackCoverUrl, platformContext) {
            fallbackCoverUrl?.let { url ->
                ImageRequest.Builder(platformContext).data(url).size(200).build()
            }
        }
        val coverModel = remember(coverUrl, platformContext) {
            coverUrl?.let { url ->
                ImageRequest.Builder(platformContext).data(url).size(600).build()
            }
        }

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
            // Keep cached 200px thumbnail ready underneath so offline/loading covers always show if mini-island had them.
            if (fallbackModel != null) {
                key(fallbackCoverUrl) {
                    AsyncImage(
                        model = fallbackModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (coverModel != null) {
                key(coverUrl) {
                    AsyncImage(
                        model = coverModel,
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
            val labelR = platterRadius * activeLabelFrac
            drawCircle(
                color = Color.Black.copy(alpha = 0.55f),
                radius = labelR,
                center = platterCenter,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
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
    val isDiamond = medalStyle == DiscMedalStyle.DIAMOND
    val (inkColor, reliefColor) = remember(medalStyle, isDark, envColor, envSecondaryColor, coverWhiteness) {
        resolveEngravingPalette(
            medalStyle = medalStyle,
            isDark = isDark,
            envColor = envColor,
            envSecondaryColor = envSecondaryColor,
            coverWhiteness = coverWhiteness,
        )
    }
    PlatformEngravedRingText(
        unitText = unitText,
        inkColor = inkColor,
        reliefColor = reliefColor,
        isDark = isDark,
        isDiamond = isDiamond,
        platterCenter = platterCenter,
        platterRadius = platterRadius,
        platterAngleProvider = platterAngleProvider,
        modifier = modifier,
    )
}
