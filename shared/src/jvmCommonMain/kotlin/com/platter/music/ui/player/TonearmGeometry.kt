package com.platter.music.ui.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToLong
import kotlin.math.sin

data class NormPoint(
    val x: Float,
    val y: Float,
)

data class ScrubCoastStep(
    val deltaDeg: Float,
    val nextVelocityDegPerSec: Float,
    val stopped: Boolean,
)

/**
 * Pure geometry and physics constants for the interactive vinyl turntable and tonearm.
 * Coordinates are normalized to the square turntable canvas (`0f..1f`).
 * Tonearm rotation angles are measured clockwise-inward from straight down at the pivot.
 */
object TonearmGeometry {
    const val PLATTER_CENTER_X = 0.43f
    const val PLATTER_CENTER_Y = 0.52f
    const val PLATTER_RADIUS = 0.38f

    const val LABEL_RADIUS_FRAC = 0.36f
    const val INNER_GROOVE_RADIUS_FRAC = 0.45f
    const val OUTER_GROOVE_RADIUS_FRAC = 0.955f

    const val PIVOT_X = 0.875f
    const val PIVOT_Y = 0.185f

    // Stylus tip offset relative to pivot at 0° rotation
    const val STYLUS_LOCAL_X = -0.042f
    const val STYLUS_LOCAL_Y = 0.505f

    val STYLUS_INTRINSIC_BEND_DEG: Float =
        (atan2(-STYLUS_LOCAL_X.toDouble(), STYLUS_LOCAL_Y.toDouble()) * 180.0 / PI).toFloat()

    const val PARKED_ANGLE_DEG = -2f
    const val PARK_SNAP_THRESHOLD_DEG = 5f
    const val OUTER_GROOVE_ANGLE_DEG = 9f
    const val INNER_GROOVE_ANGLE_DEG = 30.5f

    const val MS_PER_FULL_ROTATION = 20_000L
    const val RPM_33_DEG_PER_SEC = 58f
    const val MIN_BPM_PLATTER_DEG_PER_SEC = 28f
    const val MAX_BPM_PLATTER_DEG_PER_SEC = 135f

    /**
     * Maps detected tempo (60..180 BPM) smoothly onto platter angular velocity (`28..135 deg/sec`),
     * blending gently from baseline [RPM_33_DEG_PER_SEC] once confidence crosses 0.18.
     */
    fun bpmToPlatterDegPerSec(bpm: Float, confidence: Float): Float {
        if (bpm <= 0f || confidence < 0.18f) return RPM_33_DEG_PER_SEC
        val norm = ((bpm.coerceIn(60f, 180f) - 60f) / 120f).coerceIn(0f, 1f)
        val tempoSpeed = MIN_BPM_PLATTER_DEG_PER_SEC +
            (MAX_BPM_PLATTER_DEG_PER_SEC - MIN_BPM_PLATTER_DEG_PER_SEC) * norm
        val blend = ((confidence - 0.18f) / 0.30f).coerceIn(0f, 1f)
        return RPM_33_DEG_PER_SEC + (tempoSpeed - RPM_33_DEG_PER_SEC) * blend
    }

    /**
     * Combines detected tempo with live loudness/onset [dynamism] and transient [beatPulse]
     * so quiet chill tracks glide slowly (~24 deg/s) while high-energy drops spin rapidly (up to 165 deg/s).
     */
    fun rhythmToPlatterDegPerSec(
        bpm: Float,
        confidence: Float,
        energy: Float,
        dynamism: Float,
        beatPulse: Float,
    ): Float {
        val baseTempo = bpmToPlatterDegPerSec(bpm, confidence)
        val activity = (dynamism.coerceIn(0f, 1f) * 0.65f + energy.coerceIn(0f, 1f) * 0.35f).coerceIn(0f, 1f)
        val dynFactor = 0.52f + activity * 0.96f
        val pulseBoost = 1f + beatPulse.coerceIn(0f, 1f) * 0.14f
        return (baseTempo * dynFactor * pulseBoost).coerceIn(24f, 165f)
    }

    const val SCRUB_FRICTION_PER_SEC = 4.2f
    const val SCRUB_COAST_STOP_DEG_PER_SEC = 26f
    const val MAX_SCRUB_VEL_DEG_PER_SEC = 1800f

    fun progressToTonearmAngle(progress: Float, isParked: Boolean): Float {
        if (isParked) return PARKED_ANGLE_DEG
        val clamped = progress.coerceIn(0f, 1f)
        return OUTER_GROOVE_ANGLE_DEG + (INNER_GROOVE_ANGLE_DEG - OUTER_GROOVE_ANGLE_DEG) * clamped
    }

    /**
     * Converts a tonearm drag angle back to track progress 0..1, or `null` when parked on the rest post.
     */
    fun tonearmAngleToProgress(angleDeg: Float): Float? {
        if (angleDeg <= PARK_SNAP_THRESHOLD_DEG) return null
        val span = INNER_GROOVE_ANGLE_DEG - OUTER_GROOVE_ANGLE_DEG
        return ((angleDeg - OUTER_GROOVE_ANGLE_DEG) / span).coerceIn(0f, 1f)
    }

    fun stylusPositionNormalized(angleDeg: Float): NormPoint {
        val rad = Math.toRadians(angleDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        return NormPoint(
            x = PIVOT_X + STYLUS_LOCAL_X * cosA - STYLUS_LOCAL_Y * sinA,
            y = PIVOT_Y + STYLUS_LOCAL_X * sinA + STYLUS_LOCAL_Y * cosA,
        )
    }

    fun stylusRadiusFraction(angleDeg: Float): Float {
        val stylus = stylusPositionNormalized(angleDeg)
        return hypot(stylus.x - PLATTER_CENTER_X, stylus.y - PLATTER_CENTER_Y) / PLATTER_RADIUS
    }

    fun computePivotAngleDeg(
        pivotX: Float,
        pivotY: Float,
        touchX: Float,
        touchY: Float,
    ): Float {
        val dx = touchX - pivotX
        val dy = (touchY - pivotY).coerceAtLeast(8f)
        val raw = (atan2(-dx.toDouble(), dy.toDouble()) * 180.0 / PI).toFloat()
        return raw - STYLUS_INTRINSIC_BEND_DEG
    }

    fun normalizeAngleDelta(deltaDeg: Float): Float {
        var d = deltaDeg % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }

    fun applyPlatterRotationDelta(
        currentMs: Long,
        durationMs: Long,
        rawDeltaDeg: Float,
    ): Long {
        if (durationMs <= 0L) return 0L
        val normalizedDelta = normalizeAngleDelta(rawDeltaDeg)
        val deltaMs = (normalizedDelta / 360f * MS_PER_FULL_ROTATION.toFloat()).roundToLong()
        return (currentMs + deltaMs).coerceIn(0L, durationMs)
    }

    /** Returns signed 6x platter spin velocity during hold-seek, or 0f at track boundaries. */
    fun resolveHoldSeekVelocityDegPerSec(
        holdDir: Int,
        currentPositionMs: Long,
        durationMs: Long,
        speedMultiplier: Float = 6f,
    ): Float {
        val dir = holdDir.coerceIn(-1, 1)
        if (dir == 0) return 0f
        val hitBoundary = (dir < 0 && currentPositionMs <= 0L) ||
            (dir > 0 && durationMs > 0L && currentPositionMs >= durationMs)
        return if (hitBoundary) 0f else RPM_33_DEG_PER_SEC * speedMultiplier * dir.toFloat()
    }

    fun stepInertialScrub(
        velocityDegPerSec: Float,
        dtSec: Float,
    ): ScrubCoastStep {
        val dt = dtSec.coerceIn(0f, 0.05f)
        val nextVel = velocityDegPerSec * exp((-SCRUB_FRICTION_PER_SEC * dt).toDouble()).toFloat()
        val deltaDeg = (velocityDegPerSec + nextVel) * 0.5f * dt
        return ScrubCoastStep(
            deltaDeg = deltaDeg,
            nextVelocityDegPerSec = nextVel,
            stopped = abs(nextVel) < SCRUB_COAST_STOP_DEG_PER_SEC,
        )
    }
}
