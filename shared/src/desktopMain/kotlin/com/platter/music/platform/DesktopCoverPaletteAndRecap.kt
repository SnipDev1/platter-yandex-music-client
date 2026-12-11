package com.platter.music.platform

import coil3.BitmapImage
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.platter.music.domain.ListeningRecap
import com.platter.music.playback.boostCoverColorRgb
import com.platter.music.ui.components.recapEllipsize
import com.platter.music.ui.theme.PlatterStrings
import com.platter.music.ui.theme.computeCoverWhiteness
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.Point
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Typeface
import java.awt.GraphicsEnvironment
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class DesktopCoverAccentExtractor(
    private val imageLoaderProvider: () -> coil3.ImageLoader? = {
        runCatching { SingletonImageLoader.get(PlatformContext.INSTANCE) }.getOrNull()
    },
) : CoverAccentExtractor {

    override suspend fun extractColors(coverUrl: String?): Pair<Int?, Int?> =
        extractPalette(coverUrl).let { it.primaryArgb to it.secondaryArgb }

    override suspend fun extractPalette(coverUrl: String?): CoverThemePalette {
        if (coverUrl.isNullOrBlank()) return CoverThemePalette(null, null, null)
        val loader = imageLoaderProvider()
        if (loader != null) {
            val coilBitmap = withContext(Dispatchers.IO) {
                withTimeoutOrNull(3000L) {
                    val req = ImageRequest.Builder(PlatformContext.INSTANCE)
                        .data(coverUrl)
                        .size(64, 64)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .build()
                    val result = loader.execute(req) as? SuccessResult
                    (result?.image as? BitmapImage)?.bitmap
                }
            }
            if (coilBitmap != null) {
                return extractPaletteColorsWithTheme(coilBitmap)
            }
        }
        val localFile = when {
            coverUrl.startsWith("file:") -> runCatching { File(java.net.URI(coverUrl)) }.getOrNull()
            else -> File(coverUrl).takeIf { it.isFile }
        }
        if (localFile != null && localFile.isFile) {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { localFile.readBytes() }.getOrNull()
            } ?: return CoverThemePalette(null, null, null)
            return extractPaletteWithThemeFromBytes(bytes)
        }
        return CoverThemePalette(null, null, null)
    }

    internal companion object {
        fun extractPaletteColorsFromImageBytes(bytes: ByteArray): Pair<Int?, Int?> =
            extractPaletteWithThemeFromBytes(bytes).let { it.primaryArgb to it.secondaryArgb }

        fun extractPaletteWithThemeFromBytes(bytes: ByteArray): CoverThemePalette {
            val bmp = decodeScaledBitmapFromBytes(bytes) ?: return CoverThemePalette(null, null, null)
            return try {
                extractPaletteColorsWithTheme(bmp)
            } finally {
                bmp.close()
            }
        }

        private fun decodeScaledBitmapFromBytes(bytes: ByteArray): Bitmap? = runCatching {
            val img = Image.makeFromEncoded(bytes)
            try {
                val targetW = 64
                val targetH = 64
                Surface.makeRasterN32Premul(targetW, targetH).use { surface ->
                    surface.canvas.drawImageRect(img, Rect.makeWH(targetW.toFloat(), targetH.toFloat()))
                    surface.makeImageSnapshot().use { snap ->
                        Bitmap().also { bmp ->
                            bmp.allocPixels(ImageInfo.makeN32Premul(targetW, targetH))
                            snap.readPixels(bmp)
                        }
                    }
                }
            } finally {
                img.close()
            }
        }.getOrNull()

        fun extractPaletteColorsFromBitmap(bitmap: Bitmap): Pair<Int?, Int?> =
            extractPaletteColorsWithTheme(bitmap).let { it.primaryArgb to it.secondaryArgb }

        fun extractPaletteColorsWithTheme(bitmap: Bitmap): CoverThemePalette {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return CoverThemePalette(null, null, null)

            if (w > 128 || h > 128) {
                val targetW = 64
                val targetH = 64
                return Image.makeFromBitmap(bitmap).use { img ->
                    Surface.makeRasterN32Premul(targetW, targetH).use { surface ->
                        surface.canvas.drawImageRect(img, Rect.makeWH(targetW.toFloat(), targetH.toFloat()))
                        surface.makeImageSnapshot().use { snap ->
                            val scaled = Bitmap().apply { allocPixels(ImageInfo.makeN32Premul(targetW, targetH)) }
                            try {
                                snap.readPixels(scaled)
                                val rgbaInfo = ImageInfo(targetW, targetH, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
                                val pixels = scaled.readPixels(rgbaInfo, targetW * 4)
                                    ?: return@use CoverThemePalette(null, null, null)
                                extractPaletteFromRgba(pixels, targetW * targetH)
                            } finally {
                                scaled.close()
                            }
                        }
                    }
                }
            }

            val rgbaInfo = ImageInfo(w, h, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)
            val pixels = bitmap.readPixels(rgbaInfo, w * 4) ?: return CoverThemePalette(null, null, null)
            return extractPaletteFromRgba(pixels, w * h)
        }

        internal fun extractPaletteColorsFromRgba(rgba: ByteArray, pixelCount: Int): Pair<Int?, Int?> =
            extractPaletteFromRgba(rgba, pixelCount).let { it.primaryArgb to it.secondaryArgb }

        internal fun extractPaletteFromRgba(rgba: ByteArray, pixelCount: Int): CoverThemePalette {
            if (pixelCount <= 0 || rgba.size < pixelCount * 4) return CoverThemePalette(null, null, null)

            class Bucket(var count: Int = 0, var rSum: Long = 0, var gSum: Long = 0, var bSum: Long = 0)

            val buckets = HashMap<Int, Bucket>()
            val step = max(1, pixelCount / 4096)
            var i = 0
            var lumaSum = 0.0
            var chromaSum = 0.0
            var whiteCount = 0
            var opaqueCount = 0
            while (i < pixelCount) {
                val off = i * 4
                val a = rgba[off + 3].toInt() and 0xFF
                if (a >= 128) {
                    val r = rgba[off].toInt() and 0xFF
                    val g = rgba[off + 1].toInt() and 0xFF
                    val b = rgba[off + 2].toInt() and 0xFF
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

            var maxCount = 1
            for (b in buckets.values) {
                if (b.count > maxCount) maxCount = b.count
            }

            data class Swatch(val rgb: Int, val sat: Float, val light: Float, val pop: Float)

            val swatches = buckets.values.map { b ->
                val r = (b.rSum / b.count).toInt().coerceIn(0, 255)
                val g = (b.gSum / b.count).toInt().coerceIn(0, 255)
                val bl = (b.bSum / b.count).toInt().coerceIn(0, 255)
                val (s, l) = rgbSaturationLightness(r, g, bl)
                val rgb = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
                Swatch(rgb = rgb, sat = s, light = l, pop = b.count.toFloat() / maxCount.toFloat())
            }

            val vibrant = swatches
                .filter { it.light in 0.16f..0.82f }
                .maxByOrNull { s ->
                    val satScore = s.sat.pow(1.6f)
                    val lightScore = 1f - kotlin.math.abs(s.light - 0.50f) * 1.4f
                    val popScore = 0.25f + 0.75f * s.pop
                    satScore * lightScore.coerceAtLeast(0.1f) * popScore
                }
            val dominant = swatches.maxByOrNull { it.pop }

            val rawPrimary = (vibrant?.takeIf { it.sat >= 0.12f } ?: dominant)?.rgb?.takeIf { it != 0 }
            val primary = rawPrimary?.let {
                boostCoverColorRgb(
                    argb = it,
                    saturationBoost = 1.50f,
                    minSaturation = 0.72f,
                    lightnessMin = 0.42f,
                    lightnessMax = 0.64f,
                )
            }

            val darkVibrant = swatches
                .filter { it.light in 0.12f..0.48f }
                .maxByOrNull { s ->
                    val satScore = (s.sat + 0.08f).pow(1.4f)
                    val lightScore = 1f - kotlin.math.abs(s.light - 0.30f) * 1.8f
                    val popScore = 0.25f + 0.75f * s.pop
                    satScore * lightScore.coerceAtLeast(0.1f) * popScore
                }

            val rawSecondary = (
                darkVibrant?.takeIf { it.sat >= 0.10f }
                    ?: vibrant
                    ?: dominant
                    ?: swatches.firstOrNull()
                )?.rgb?.takeIf { it != 0 } ?: rawPrimary

            val secondary = rawSecondary?.let {
                boostCoverColorRgb(
                    argb = it,
                    saturationBoost = 1.40f,
                    minSaturation = 0.60f,
                    lightnessMin = 0.32f,
                    lightnessMax = 0.54f,
                )
            }
            val meanLuma = if (opaqueCount > 0) (lumaSum / opaqueCount).toFloat() else 0f
            val meanChroma = if (opaqueCount > 0) (chromaSum / opaqueCount).toFloat() else 0f
            val whiteFrac = if (opaqueCount > 0) whiteCount.toFloat() / opaqueCount.toFloat() else 0f
            val isLight = if (opaqueCount > 0) meanLuma >= 0.56f else null
            val whiteness = if (opaqueCount > 0) computeCoverWhiteness(meanLuma, meanChroma, whiteFrac) else 0f
            return CoverThemePalette(primary, secondary, isLight, whiteness)
        }

        private fun rgbSaturationLightness(r: Int, g: Int, b: Int): Pair<Float, Float> {
            val rf = r / 255f
            val gf = g / 255f
            val bf = b / 255f
            val maxC = max(rf, max(gf, bf))
            val minC = min(rf, min(gf, bf))
            val l = (maxC + minC) * 0.5f
            val d = maxC - minC
            val s = if (d < 1e-4f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
            return s to l
        }
    }
}

internal object DesktopImageHelper {

    fun decodeCenteredSquareJpeg(file: File, maxSizePx: Int = 800): ByteArray {
        val buffered = ImageIO.read(file) ?: decodeViaSkiaToBufferedImage(file, maxSizePx)
            ?: error("Unable to decode image: ${file.name}")
        val side = min(buffered.width, buffered.height).coerceAtLeast(1)
        val x0 = (buffered.width - side) / 2
        val y0 = (buffered.height - side) / 2
        val targetSide = min(side, maxSizePx).coerceAtLeast(1)

        val out = BufferedImage(targetSide, targetSide, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.drawImage(buffered, 0, 0, targetSide, targetSide, x0, y0, x0 + side, y0 + side, null)
        } finally {
            g.dispose()
        }
        return ByteArrayOutputStream().use { baos ->
            check(ImageIO.write(out, "jpg", baos)) { "JPEG encoder unavailable" }
            baos.toByteArray()
        }
    }

    fun decodeCompressedChatJpeg(file: File, maxDimPx: Int = 1280): ByteArray {
        val buffered = ImageIO.read(file) ?: decodeViaSkiaToBufferedImage(file, maxDimPx)
            ?: error("Unable to decode image: ${file.name}")
        val maxSide = maxOf(buffered.width, buffered.height).coerceAtLeast(1)
        val scale = if (maxSide > maxDimPx) maxDimPx.toFloat() / maxSide.toFloat() else 1f
        val tw = (buffered.width * scale).toInt().coerceAtLeast(1)
        val th = (buffered.height * scale).toInt().coerceAtLeast(1)
        val out = BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.drawImage(buffered, 0, 0, tw, th, null)
        } finally {
            g.dispose()
        }
        return ByteArrayOutputStream().use { baos ->
            check(ImageIO.write(out, "jpg", baos)) { "JPEG encoder unavailable" }
            baos.toByteArray()
        }
    }

    private fun decodeViaSkiaToBufferedImage(file: File, maxSizePx: Int = 800): BufferedImage? = runCatching {
        val skiaImg = Image.makeFromEncoded(file.readBytes())
        try {
            val srcW = skiaImg.width
            val srcH = skiaImg.height
            if (srcW <= 0 || srcH <= 0) return null
            val minDim = min(srcW, srcH).coerceAtLeast(1)
            val maxDim = (maxSizePx * 2).coerceAtLeast(1)
            val scale = if (minDim > maxDim) maxDim.toFloat() / minDim.toFloat() else 1f
            val w = (srcW * scale).toInt().coerceAtLeast(1)
            val h = (srcH * scale).toInt().coerceAtLeast(1)
            val bmp = Bitmap().apply { allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)) }
            try {
                Surface.makeRasterN32Premul(w, h).use { s ->
                    s.canvas.drawImageRect(skiaImg, Rect.makeWH(w.toFloat(), h.toFloat()))
                    s.makeImageSnapshot().use { snap -> snap.readPixels(bmp) }
                }
                val bytes = bmp.readPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL), w * 4)
                    ?: return null
                BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).also { bi ->
                    val argb = IntArray(w * h)
                    for (i in argb.indices) {
                        val o = i * 4
                        val b = bytes[o].toInt() and 0xFF
                        val g = bytes[o + 1].toInt() and 0xFF
                        val r = bytes[o + 2].toInt() and 0xFF
                        val a = bytes[o + 3].toInt() and 0xFF
                        argb[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    bi.setRGB(0, 0, w, h, argb, 0, w)
                }
            } finally {
                bmp.close()
            }
        } finally {
            skiaImg.close()
        }
    }.getOrNull()
}

internal object DesktopRecapExporter {

    suspend fun exportAndShareRecapPoster(
        paths: DesktopPlatformPaths,
        recap: ListeningRecap,
        strings: PlatterStrings,
        coverUrl: String?,
        bgColor: Int,
        surfaceColor: Int,
        surfaceVariantColor: Int,
        primaryColor: Int,
        onPrimaryColor: Int,
        onSurfaceColor: Int,
        mutedColor: Int,
        outlineColor: Int,
        vinylBodyColor: Int,
        summaryText: String,
    ): ShareOutcome {
        val coverImage = if (coverUrl != null) {
            withContext(Dispatchers.IO) {
                withTimeoutOrNull(2500L) {
                    runCatching {
                        val req = ImageRequest.Builder(PlatformContext.INSTANCE)
                            .data(coverUrl)
                            .size(256)
                            .memoryCachePolicy(CachePolicy.DISABLED)
                            .build()
                        val res = SingletonImageLoader.get(PlatformContext.INSTANCE).execute(req) as? SuccessResult
                        val bmp = (res?.image as? BitmapImage)?.bitmap
                        bmp?.let { Image.makeFromBitmap(it) }
                    }.getOrNull()
                }
            }
        } else {
            null
        }

        val pngBytes = withContext(Dispatchers.IO) {
            try {
                renderRecapPosterPng(
                    recap = recap,
                    strings = strings,
                    coverImage = coverImage,
                    bgColor = bgColor,
                    surfaceColor = surfaceColor,
                    surfaceVariantColor = surfaceVariantColor,
                    primaryColor = primaryColor,
                    onPrimaryColor = onPrimaryColor,
                    onSurfaceColor = onSurfaceColor,
                    mutedColor = mutedColor,
                    outlineColor = outlineColor,
                    vinylBodyColor = vinylBodyColor,
                )
            } finally {
                runCatching { coverImage?.close() }
            }
        }

        val savedFile = withContext(Dispatchers.IO) {
            val baseDir = runCatching {
                File(DesktopPlatformPaths.defaultPicturesDir(), "Platter").apply { mkdirs() }
                    .takeIf { it.isDirectory && it.canWrite() }
            }.getOrNull() ?: File(paths.filesDir, "recaps").apply { mkdirs() }

            val file = File(baseDir, "platter_recap_${recap.period.name.lowercase()}_${System.currentTimeMillis() / 1000L}.png")
            file.writeBytes(pngBytes)
            file
        }

        copyPosterToClipboard(pngBytes, summaryText)
        return ShareOutcome.CopiedOrSaved(strings.recapSavedDesktopMsg(savedFile.absolutePath))
    }

    internal fun renderRecapPosterPng(
        recap: ListeningRecap,
        strings: PlatterStrings,
        coverImage: Image?,
        bgColor: Int,
        surfaceColor: Int,
        surfaceVariantColor: Int,
        primaryColor: Int,
        onPrimaryColor: Int,
        onSurfaceColor: Int,
        mutedColor: Int,
        outlineColor: Int,
        vinylBodyColor: Int,
    ): ByteArray {
        val w = 1080
        val h = 1380
        return Surface.makeRasterN32Premul(w, h).use { surface ->
            val owned = ArrayList<AutoCloseable>(24)
            fun <T : AutoCloseable> track(item: T): T = item.also { owned.add(it) }
            try {
                val c: Canvas = surface.canvas

                val bgShader = track(
                    Shader.makeLinearGradient(
                        Point(0f, 0f),
                        Point(w.toFloat(), h.toFloat()),
                        intArrayOf(bgColor, surfaceColor, bgColor),
                    ),
                )
                val bgPaint = track(
                    Paint().apply {
                        isAntiAlias = true
                        shader = bgShader
                    },
                )
                c.drawRect(Rect.makeWH(w.toFloat(), h.toFloat()), bgPaint)

                val cardRect = RRect.makeXYWH(64f, 64f, w - 128f, h - 128f, 48f)
                val surfacePaint = track(fillPaint(surfaceColor))
                val outlinePaint = track(strokePaint(outlineColor, 3f))
                c.drawRRect(cardRect, surfacePaint)
                c.drawRRect(cardRect, outlinePaint)

                val sansNormal = track(resolveTypeface("sans-serif", FontStyle.NORMAL))
                val sansBold = track(resolveTypeface("sans-serif", FontStyle.BOLD))
                val monoBold = track(resolveTypeface("monospace", FontStyle.BOLD))

                val labelFont = track(Font(monoBold, 30f))
                val titleFont = track(Font(sansBold, 54f))
                val subFont = track(Font(sansNormal, 32f))
                val bodyBoldFont = track(Font(sansBold, 38f))
                val trackFont = track(Font(sansBold, 33f))
                val countFont = track(Font(sansBold, 34f))
                val noteFont = track(Font(sansBold, 72f))

                val labelPaint = track(fillPaint(primaryColor))
                val titlePaint = track(fillPaint(onSurfaceColor))
                val subPaint = track(fillPaint(mutedColor))
                val vinylPaint = track(fillPaint(vinylBodyColor))
                val variantPaint = track(fillPaint(surfaceVariantColor))

                c.drawString("PLATTER · ${strings.statsPeriodFull(recap.period).uppercase()}", 118f, 154f, labelFont, labelPaint)
                c.drawString(strings.localizedPeriodRange(recap.period, recap.periodRangeLabel), 118f, 206f, subFont, subPaint)

                val discCx = w - 168f
                val discCy = 166f
                c.drawCircle(discCx, discCy, 54f, vinylPaint)
                c.drawCircle(discCx, discCy, 18f, labelPaint)
                c.drawCircle(discCx, discCy, 5f, surfacePaint)

                c.drawString(strings.formatPlaysCount(recap.totalPlays), 118f, 314f, titleFont, titlePaint)
                c.drawString(
                    strings.formatRecapPosterHeroSub(recap.estimatedMinutes, recap.uniqueTracks, recap.uniqueArtists),
                    118f,
                    368f,
                    subFont,
                    subPaint,
                )

                val spotRect = RRect.makeXYWH(118f, 420f, w - 236f, 250f, 32f)
                c.drawRRect(spotRect, variantPaint)
                val coverRRect = RRect.makeXYWH(146f, 448f, 194f, 194f, 24f)
                if (coverImage != null) {
                    c.save()
                    c.clipRRect(coverRRect, ClipMode.INTERSECT, true)
                    c.drawImageRect(coverImage, Rect.makeXYWH(146f, 448f, 194f, 194f))
                    c.restore()
                } else {
                    c.drawRRect(coverRRect, labelPaint)
                    val noteStr = "♪"
                    val nw = noteFont.measureTextWidth(noteStr)
                    c.drawString(
                        noteStr,
                        146f + 97f - nw / 2f,
                        448f + 97f + 24f,
                        noteFont,
                        track(fillPaint(onPrimaryColor)),
                    )
                }

                val topArtist = recap.topArtists.firstOrNull()
                val topTrack = recap.topTracks.firstOrNull()
                var spotY = 505f
                if (topArtist != null) {
                    c.drawString(strings.recapTopArtistLabel, 374f, spotY, labelFont, labelPaint)
                    spotY += 46f
                    c.drawString(recapEllipsize(topArtist.name, 22), 374f, spotY, bodyBoldFont, titlePaint)
                    spotY += 52f
                }
                if (topTrack != null) {
                    c.drawString(recapEllipsize("${strings.recapTopTrackLabel}: ${topTrack.title}", 28), 374f, spotY, subFont, subPaint)
                }

                var y = 748f
                c.drawString(strings.recapKeyTracksCaps, 118f, y, labelFont, labelPaint)
                y += 56f
                recap.topTracks.take(5).forEach { tr ->
                    c.drawString(
                        "${tr.rank}. ${recapEllipsize("${tr.title} — ${tr.artists}", 36)}",
                        118f,
                        y,
                        trackFont,
                        titlePaint,
                    )
                    val countText = "${tr.plays}"
                    val countW = countFont.measureTextWidth(countText)
                    c.drawString(countText, (w - 118f) - countW, y, countFont, labelPaint)
                    y += 68f
                }

                recap.timeOfDayVibe?.let { vibe ->
                    val vibeRect = RRect.makeXYWH(118f, h - 220f, w - 236f, 104f, 24f)
                    c.drawRRect(vibeRect, variantPaint)
                    c.drawString(strings.vibeTitle(vibe), 152f, h - 174f, labelFont, labelPaint)
                    c.drawString(recapEllipsize(strings.vibeSubtitle(vibe), 46), 152f, h - 134f, subFont, subPaint)
                }

                surface.makeImageSnapshot().use { img ->
                    img.encodeToData(EncodedImageFormat.PNG, 96)?.use { data -> data.bytes }
                        ?: error("Failed to encode recap PNG")
                }
            } finally {
                owned.asReversed().forEach { runCatching { it.close() } }
            }
        }
    }

    private fun resolveTypeface(family: String, style: FontStyle): Typeface {
        val mgr = FontMgr.default
        return mgr.legacyMakeTypeface(family, style)
            ?: mgr.legacyMakeTypeface("", style)
            ?: Typeface.makeEmpty()
    }

    private fun fillPaint(argb: Int): Paint = Paint().apply {
        isAntiAlias = true
        mode = PaintMode.FILL
        color = argb
    }

    private fun strokePaint(argb: Int, width: Float): Paint = Paint().apply {
        isAntiAlias = true
        mode = PaintMode.STROKE
        strokeWidth = width
        color = argb
    }

    private fun copyPosterToClipboard(pngBytes: ByteArray, summaryText: String) {
        if (GraphicsEnvironment.isHeadless()) return
        runCatching {
            val image = ImageIO.read(ByteArrayInputStream(pngBytes))
            if (image != null) {
                val clipboard = Toolkit.getDefaultToolkit().systemClipboard
                clipboard.setContents(
                    object : Transferable {
                        override fun getTransferDataFlavors(): Array<DataFlavor> =
                            arrayOf(DataFlavor.imageFlavor, DataFlavor.stringFlavor)

                        override fun isDataFlavorSupported(flavor: DataFlavor): Boolean =
                            flavor == DataFlavor.imageFlavor || flavor == DataFlavor.stringFlavor

                        override fun getTransferData(flavor: DataFlavor): Any = when (flavor) {
                            DataFlavor.imageFlavor -> image
                            DataFlavor.stringFlavor -> summaryText
                            else -> throw UnsupportedFlavorException(flavor)
                        }
                    },
                    null,
                )
            }
        }
    }
}
