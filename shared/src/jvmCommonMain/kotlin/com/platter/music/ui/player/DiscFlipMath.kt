package com.platter.music.ui.player

import kotlin.math.PI
import kotlin.math.sin

internal data class DiscFlipPose(
    val rotationX: Float,
    val translationY: Float,
    val scale: Float,
    val alpha: Float,
)

/**
 * Monotonic 3D flip pose for the front vinyl platter.
 * Opening (0 -> 0.5): disc rolls away (0 -> -90 deg).
 * Closing (0.5 -> 0): top edge tilts toward viewer (-90 -> 0 deg).
 */
internal fun computeDiscFlipFrontPose(
    progress: Float,
    halfThicknessPx: Float,
): DiscFlipPose {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0.0005f) {
        return DiscFlipPose(rotationX = 0f, translationY = 0f, scale = 1f, alpha = 1f)
    }
    val discFrac = (p / 0.5f).coerceIn(0f, 1f)
    val sinT = sin(discFrac * (PI.toFloat() * 0.5f))
    val scale = 1f - 0.06f * sinT
    val alpha = if (p >= 0.5f) 0f else ((0.5f - p) / 0.05f).coerceIn(0f, 1f)
    return DiscFlipPose(
        rotationX = -discFrac * 90f,
        translationY = halfThicknessPx * sinT,
        scale = scale,
        alpha = alpha,
    )
}

/**
 * Monotonic 3D flip pose for the back square track menu panel.
 * Opening (0.5 -> 1): panel unfolds from +90 -> 0 deg.
 * Closing (1 -> 0.5): top edge tilts toward viewer (0 -> +90 deg).
 */
internal fun computeDiscFlipBackPose(
    progress: Float,
    halfThicknessPx: Float,
): DiscFlipPose {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0.5f) {
        return DiscFlipPose(rotationX = 90f, translationY = 0f, scale = 0.92f, alpha = 0f)
    }
    val menuFrac = ((p - 0.5f) / 0.5f).coerceIn(0f, 1f)
    val invFrac = 1f - menuFrac
    val sinB = sin(invFrac * (PI.toFloat() * 0.5f))
    val scale = 0.92f + 0.08f * menuFrac
    val alpha = ((p - 0.5f) / 0.06f).coerceIn(0f, 1f)
    return DiscFlipPose(
        rotationX = invFrac * 90f,
        translationY = -halfThicknessPx * sinB,
        scale = scale,
        alpha = alpha,
    )
}

/**
 * Smoothly morphs the back panel corner radius from a perfect circle (side / 2)
 * at menuFrac = 0 to a rounded square (targetCornerDp) at menuFrac = 1.
 */
internal fun computeDiscToSquareCornerDp(
    menuFrac: Float,
    sideDp: Float,
    targetCornerDp: Float = 26f,
): Float {
    val t = menuFrac.coerceIn(0f, 1f)
    val smooth = t * t * (3f - 2f * t)
    val circleCorner = (sideDp * 0.5f).coerceAtLeast(targetCornerDp)
    return circleCorner + (targetCornerDp - circleCorner) * smooth
}

/**
 * Resolves the target settled flip progress (0f = disc front, 1f = menu back)
 * when a scrub gesture ends or a stuck mid-flip state needs recovery.
 */
internal fun resolveDiscFlipSettleTarget(
    progress: Float,
    velocityYPxPerSec: Float = 0f,
    openThreshold: Float = 0.65f,
): Float {
    val p = progress.coerceIn(0f, 1f)
    return if (p < openThreshold || (velocityYPxPerSec > 420f && p < 0.92f)) 0f else 1f
}
