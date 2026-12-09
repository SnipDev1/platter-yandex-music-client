package com.platter.music.playback

import com.platter.music.domain.model.Track

internal fun matchesTrackCoverUrl(track: Track?, coverUrl: String?): Boolean =
    track != null && coverUrl != null && (track.coverUrl(300) == coverUrl || track.coverUrl(600) == coverUrl)

/**
 * Pure RGB->HSL->RGB saturation/lightness booster for album cover backdrops.
 * Keeps achromatic (near-grayscale) covers neutral instead of inventing random hues.
 */
internal fun boostCoverColorRgb(
    argb: Int,
    saturationBoost: Float = 1.35f,
    minSaturation: Float = 0.55f,
    lightnessMin: Float = 0.35f,
    lightnessMax: Float = 0.60f,
): Int {
    val alpha = (argb ushr 24) and 0xFF
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f

    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val l = (max + min) * 0.5f

    if (delta < 0.001f) {
        val clampedL = l.coerceIn(lightnessMin, lightnessMax)
        val gray = (clampedL * 255f).toInt().coerceIn(0, 255)
        return (alpha shl 24) or (gray shl 16) or (gray shl 8) or gray
    }

    val sat = if (l > 0.5f) delta / (2f - max - min) else delta / (max + min)
    val hue = when (max) {
        r -> ((g - b) / delta + (if (g < b) 6f else 0f)) / 6f
        g -> ((b - r) / delta + 2f) / 6f
        else -> ((r - g) / delta + 4f) / 6f
    }

    val newSat = if (sat < 0.06f) {
        sat
    } else {
        maxOf(sat * saturationBoost, minSaturation).coerceIn(0f, 1f)
    }
    val newL = l.coerceIn(lightnessMin, lightnessMax)

    fun hueToRgb(p: Float, q: Float, tRaw: Float): Float {
        var t = tRaw
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 0.5f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }

    val q = if (newL < 0.5f) newL * (1f + newSat) else newL + newSat - newL * newSat
    val p = 2f * newL - q
    val nr = (hueToRgb(p, q, hue + 1f / 3f) * 255f).toInt().coerceIn(0, 255)
    val ng = (hueToRgb(p, q, hue) * 255f).toInt().coerceIn(0, 255)
    val nb = (hueToRgb(p, q, hue - 1f / 3f) * 255f).toInt().coerceIn(0, 255)
    return (alpha shl 24) or (nr shl 16) or (ng shl 8) or nb
}
