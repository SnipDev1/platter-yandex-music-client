package com.platter.music.playback

import com.platter.music.domain.model.Track
import kotlin.math.abs

internal data class CoverSwatchSample(
    val rgb: Int,
    val population: Int,
)

private fun rgbToHsl(argb: Int): Triple<Float, Float, Float> {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val l = (max + min) * 0.5f
    if (delta < 0.001f) return Triple(0f, 0f, l)
    val sat = if (l > 0.5f) delta / (2f - max - min) else delta / (max + min)
    val hue = when (max) {
        r -> ((g - b) / delta + (if (g < b) 6f else 0f)) * 60f
        g -> ((b - r) / delta + 2f) * 60f
        else -> ((r - g) / delta + 4f) * 60f
    }
    return Triple(((hue % 360f) + 360f) % 360f, sat, l)
}

private fun circularHueDistanceDeg(a: Float, b: Float): Float {
    val diff = abs(a - b) % 360f
    return if (diff > 180f) 360f - diff else diff
}

private fun weightedAverageRgb(items: List<Pair<CoverSwatchSample, Triple<Float, Float, Float>>>): Int {
    var totalW = 0L
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    for ((swatch, _) in items) {
        val w = swatch.population.toLong().coerceAtLeast(1L)
        rSum += ((swatch.rgb ushr 16) and 0xFF) * w
        gSum += ((swatch.rgb ushr 8) and 0xFF) * w
        bSum += (swatch.rgb and 0xFF) * w
        totalW += w
    }
    if (totalW <= 0L) return 0
    val r = (rSum / totalW).toInt().coerceIn(0, 255)
    val g = (gSum / totalW).toInt().coerceIn(0, 255)
    val b = (bSum / totalW).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

/**
 * Selects dominant primary & secondary cover colors by clustering hue buckets by pixel population
 * so a large dominant color region beats tiny high-saturation highlights.
 */
internal fun selectDominantCoverColors(swatches: List<CoverSwatchSample>): Pair<Int?, Int?> {
    val valid = swatches.filter { it.population > 0 }
    if (valid.isEmpty()) return null to null
    val totalPop = valid.sumOf { it.population.toLong() }.coerceAtLeast(1L)

    val analyzed = valid.map { it to rgbToHsl(it.rgb) }
    val chromatic = analyzed.filter { (_, hsl) -> hsl.second >= 0.14f && hsl.third in 0.08f..0.92f }

    val hueBinCount = 15 // 24 deg per bucket
    val binPop = LongArray(hueBinCount)
    val binSatPop = DoubleArray(hueBinCount)
    val binItems = Array(hueBinCount) { mutableListOf<Pair<CoverSwatchSample, Triple<Float, Float, Float>>>() }
    for (entry in chromatic) {
        val (swatch, hsl) = entry
        val bin = ((hsl.first / 24f).toInt()).coerceIn(0, hueBinCount - 1)
        binPop[bin] += swatch.population.toLong()
        binSatPop[bin] += hsl.second.toDouble() * swatch.population.toDouble()
        binItems[bin].add(entry)
    }

    data class HueCluster(
        val bins: Set<Int>,
        val items: List<Pair<CoverSwatchSample, Triple<Float, Float, Float>>>,
        val pop: Long,
        val centerHueDeg: Float,
        val score: Double,
    )

    fun buildCluster(peakBin: Int, excludedBins: Set<Int>): HueCluster? {
        if (binPop[peakBin] <= 0L) return null
        val prev = (peakBin + hueBinCount - 1) % hueBinCount
        val next = (peakBin + 1) % hueBinCount
        val bins = buildSet {
            add(peakBin)
            if (prev !in excludedBins && binPop[prev] > 0L) add(prev)
            if (next !in excludedBins && binPop[next] > 0L) add(next)
        }
        val items = bins.flatMap { binItems[it] }
        val pop = bins.sumOf { binPop[it] }
        if (pop <= 0L || items.isEmpty()) return null
        val satSum = bins.sumOf { binSatPop[it] }
        val avgSat = (satSum / pop.toDouble()).toFloat().coerceIn(0f, 1f)
        val score = pop.toDouble() * (0.85 + 0.30 * avgSat.coerceAtMost(0.75f).toDouble())
        return HueCluster(
            bins = bins,
            items = items,
            pop = pop,
            centerHueDeg = (peakBin * 24f + 12f) % 360f,
            score = score,
        )
    }

    var primaryCluster: HueCluster? = null
    for (b in 0 until hueBinCount) {
        val candidate = buildCluster(b, emptySet()) ?: continue
        if (primaryCluster == null || candidate.score > primaryCluster.score) {
            primaryCluster = candidate
        }
    }

    val minChromaticPop = (totalPop * 0.06).toLong().coerceAtLeast(1L)
    val dominantOverall = analyzed.maxByOrNull { it.first.population }
    val useChromaticPrimary = primaryCluster != null && primaryCluster.pop >= minChromaticPop

    val rawPrimary = if (useChromaticPrimary) {
        weightedAverageRgb(primaryCluster!!.items)
    } else {
        dominantOverall?.first?.rgb
    }?.takeIf { it != 0 }

    val primaryHsl = rawPrimary?.let(::rgbToHsl)

    var secondaryCluster: HueCluster? = null
    if (useChromaticPrimary && primaryCluster != null) {
        for (b in 0 until hueBinCount) {
            if (b in primaryCluster.bins) continue
            val candidate = buildCluster(b, primaryCluster.bins) ?: continue
            val hueDiff = primaryHsl?.let { circularHueDistanceDeg(it.first, candidate.centerHueDeg) } ?: 180f
            if (hueDiff < 36f) continue
            if (candidate.pop * 100L < totalPop * 12L) continue
            if (secondaryCluster == null || candidate.score > secondaryCluster.score) {
                secondaryCluster = candidate
            }
        }
    }

    val rawSecondary = when {
        secondaryCluster != null -> weightedAverageRgb(secondaryCluster.items)
        useChromaticPrimary && primaryCluster != null -> {
            val darkerInCluster = primaryCluster.items
                .filter { (_, hsl) -> hsl.third < (primaryHsl?.third ?: 0.5f) + 0.05f }
                .minByOrNull { (_, hsl) -> abs(hsl.third - 0.30f) }
            darkerInCluster?.first?.rgb ?: rawPrimary
        }
        else -> {
            analyzed
                .filter { (swatch, _) -> swatch.rgb != rawPrimary }
                .maxByOrNull { (swatch, _) -> swatch.population }
                ?.first?.rgb ?: rawPrimary
        }
    }?.takeIf { it != 0 } ?: rawPrimary

    val primary = rawPrimary?.let {
        boostCoverColorRgb(
            argb = it,
            saturationBoost = 1.18f,
            minSaturation = 0.35f,
            lightnessMin = 0.32f,
            lightnessMax = 0.62f,
        )
    }
    val secondary = rawSecondary?.let {
        boostCoverColorRgb(
            argb = it,
            saturationBoost = 1.12f,
            minSaturation = 0.30f,
            lightnessMin = 0.24f,
            lightnessMax = 0.48f,
        )
    }
    return primary to secondary
}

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
