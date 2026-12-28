package com.platter.music.playback

import com.platter.music.domain.model.Track
import com.platter.music.platform.CoverThemePalette
import com.platter.music.ui.theme.computeCoverWhiteness
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal data class CoverSwatchSample(
    val rgb: Int,
    val population: Int,
)

private fun rgbChroma(argb: Int): Float {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    return maxOf(r, g, b) - minOf(r, g, b)
}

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
 * Extracts dominant palette colors and whiteness stats from ARGB pixels using a 5-bit RGB histogram
 * so Android and Desktop treat near-white covers identically (unlike AndroidX Palette which drops whites).
 */
internal fun extractCoverPaletteFromArgbPixels(
    pixels: IntArray,
    pixelCount: Int,
): CoverThemePalette {
    if (pixelCount <= 0 || pixels.size < pixelCount) return CoverThemePalette(null, null, null)

    class Bucket(var count: Int = 0, var rSum: Long = 0, var gSum: Long = 0, var bSum: Long = 0)

    val buckets = HashMap<Int, Bucket>()
    val step = max(1, pixelCount / 4096)
    var i = 0
    var lumaSum = 0.0
    var chromaSum = 0.0
    var whiteCount = 0
    var opaqueCount = 0
    while (i < pixelCount) {
        val px = pixels[i]
        val a = (px ushr 24) and 0xFF
        if (a >= 128) {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val luma = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            val chroma = (max(r, max(g, b)) - min(r, min(g, b))) / 255.0
            lumaSum += luma
            chromaSum += chroma
            if (luma >= 0.80 && chroma <= 0.18) whiteCount++
            opaqueCount++
            val key = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)
            val bucket = buckets.getOrPut(key) { Bucket() }
            bucket.count++
            bucket.rSum += r
            bucket.gSum += g
            bucket.bSum += b
        }
        i += step
    }
    if (buckets.isEmpty()) return CoverThemePalette(null, null, null)

    val swatches = buckets.values.map { b ->
        val r = (b.rSum / b.count).toInt().coerceIn(0, 255)
        val g = (b.gSum / b.count).toInt().coerceIn(0, 255)
        val bl = (b.bSum / b.count).toInt().coerceIn(0, 255)
        val rgb = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
        CoverSwatchSample(rgb = rgb, population = b.count)
    }
    val (primary, secondary) = selectDominantCoverColors(swatches)
    val meanLuma = if (opaqueCount > 0) (lumaSum / opaqueCount).toFloat() else 0f
    val meanChroma = if (opaqueCount > 0) (chromaSum / opaqueCount).toFloat() else 0f
    val whiteFrac = if (opaqueCount > 0) whiteCount.toFloat() / opaqueCount.toFloat() else 0f
    val isLight = if (opaqueCount > 0) meanLuma >= 0.56f else null
    val whiteness = if (opaqueCount > 0) computeCoverWhiteness(meanLuma, meanChroma, whiteFrac) else 0f
    return CoverThemePalette(primary, secondary, isLight, whiteness)
}

/**
 * Selects dominant primary & secondary cover colors by clustering hue buckets by pixel population
 * while filtering out low-chroma off-white JPEG noise so white covers stay neutral.
 */
internal fun selectDominantCoverColors(swatches: List<CoverSwatchSample>): Pair<Int?, Int?> {
    val valid = swatches.filter { it.population > 0 }
    if (valid.isEmpty()) return null to null
    val totalPop = valid.sumOf { it.population.toLong() }.coerceAtLeast(1L)

    val analyzed = valid.map { it to rgbToHsl(it.rgb) }
    var whiteOrNearWhitePop = 0L
    val chromatic = mutableListOf<Pair<CoverSwatchSample, Triple<Float, Float, Float>>>()
    for (entry in analyzed) {
        val (swatch, hsl) = entry
        val ch = rgbChroma(swatch.rgb)
        if (hsl.third >= 0.78f && ch <= 0.14f) {
            whiteOrNearWhitePop += swatch.population.toLong()
        }
        if (ch >= 0.10f && hsl.second >= 0.18f && hsl.third in 0.07f..0.90f) {
            chromatic.add(entry)
        }
    }

    val hueBinCount = 15 // 24 deg per bucket
    val binPop = LongArray(hueBinCount)
    val binSatPop = DoubleArray(hueBinCount)
    val binChromaPop = DoubleArray(hueBinCount)
    val binItems = Array(hueBinCount) { mutableListOf<Pair<CoverSwatchSample, Triple<Float, Float, Float>>>() }
    for (entry in chromatic) {
        val (swatch, hsl) = entry
        val bin = ((hsl.first / 24f).toInt()).coerceIn(0, hueBinCount - 1)
        val ch = rgbChroma(swatch.rgb).toDouble()
        binPop[bin] += swatch.population.toLong()
        binSatPop[bin] += hsl.second.toDouble() * swatch.population.toDouble()
        binChromaPop[bin] += ch * swatch.population.toDouble()
        binItems[bin].add(entry)
    }

    data class HueCluster(
        val bins: Set<Int>,
        val items: List<Pair<CoverSwatchSample, Triple<Float, Float, Float>>>,
        val pop: Long,
        val avgChroma: Float,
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
        val chromaSum = bins.sumOf { binChromaPop[it] }
        val avgSat = (satSum / pop.toDouble()).toFloat().coerceIn(0f, 1f)
        val avgChroma = (chromaSum / pop.toDouble()).toFloat().coerceIn(0f, 1f)
        val score = pop.toDouble() * (0.85 + 0.30 * avgSat.coerceAtMost(0.75f).toDouble())
        return HueCluster(
            bins = bins,
            items = items,
            pop = pop,
            avgChroma = avgChroma,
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

    val isPredominantlyWhite = whiteOrNearWhitePop * 100L >= totalPop * 65L
    val minChromaticPop = (totalPop * (if (isPredominantlyWhite) 0.14 else 0.07)).toLong().coerceAtLeast(1L)
    val minClusterChroma = if (isPredominantlyWhite) 0.16f else 0.10f
    val dominantOverall = analyzed.maxByOrNull { it.first.population }
    val chromaticPrimary = primaryCluster?.takeIf { it.pop >= minChromaticPop && it.avgChroma >= minClusterChroma }

    val rawPrimary = if (chromaticPrimary != null) {
        weightedAverageRgb(chromaticPrimary.items)
    } else {
        dominantOverall?.first?.rgb
    }?.takeIf { it != 0 }

    val primaryHsl = rawPrimary?.let(::rgbToHsl)

    var secondaryCluster: HueCluster? = null
    if (chromaticPrimary != null) {
        for (b in 0 until hueBinCount) {
            if (b in chromaticPrimary.bins) continue
            val candidate = buildCluster(b, chromaticPrimary.bins) ?: continue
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
        chromaticPrimary != null -> {
            val darkerInCluster = chromaticPrimary.items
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
 * Keeps achromatic (near-grayscale & faint off-white tint) covers neutral instead of inventing random hues.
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
    val sat = if (delta < 0.001f) 0f else if (l > 0.5f) delta / (2f - max - min) else delta / (max + min)

    if (delta < 0.08f || sat < 0.08f) {
        val clampedL = l.coerceIn(lightnessMin, lightnessMax)
        val gray = (clampedL * 255f).toInt().coerceIn(0, 255)
        return (alpha shl 24) or (gray shl 16) or (gray shl 8) or gray
    }

    val hue = when (max) {
        r -> ((g - b) / delta + (if (g < b) 6f else 0f)) / 6f
        g -> ((b - r) / delta + 2f) / 6f
        else -> ((r - g) / delta + 4f) / 6f
    }

    val newSat = maxOf(sat * saturationBoost, minSaturation).coerceIn(0f, 1f)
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
