package com.platter.music.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeGraphicsCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.platter.music.playback.DesktopPlaybackBackend
import com.platter.music.ui.holiday.HolidayGarlandCache
import com.platter.music.ui.holiday.drawPineBoughGarland
import kotlin.system.measureNanoTime
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

class DesktopGarlandPerfTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun preloadFfmpegBeforeSkiko() {
            DesktopPlaybackBackend.preloadNativeLibs()
        }
    }

    @Test
    fun `benchmark HolidayGarland draw uncached vs cached on 1080x280 bitmap`() {
        val w = 1080
        val h = 280
        val bmp = ImageBitmap(w, h, ImageBitmapConfig.Argb8888, hasAlpha = true)
        val canvas = ComposeGraphicsCanvas(bmp)
        val scope = CanvasDrawScope()
        val size = Size(w.toFloat(), h.toFloat())
        val density = Density(2.75f)
        val cache = HolidayGarlandCache()
        val pri = Color(0xFF4A90E2)
        val sec = Color(0xFFFF7A59)

        scope.draw(density, LayoutDirection.Ltr, canvas, size) {
            drawPineBoughGarland(isDark = true, timeSec = 1f, width = w.toFloat(), baseY = 60f, isLandscape = false, primaryColor = pri, secondaryColor = sec)
            drawPineBoughGarland(isDark = true, timeSec = 1f, width = w.toFloat(), baseY = 60f, isLandscape = false, primaryColor = pri, secondaryColor = sec, cache = cache)
        }

        val iters = 120
        val uncachedNs = measureNanoTime {
            for (i in 0 until iters) {
                scope.draw(density, LayoutDirection.Ltr, canvas, size) {
                    drawPineBoughGarland(
                        isDark = true,
                        timeSec = 1f + i * 0.016f,
                        width = w.toFloat(),
                        baseY = 60f,
                        isLandscape = false,
                        primaryColor = pri,
                        secondaryColor = sec,
                    )
                }
            }
        }
        val cachedNs = measureNanoTime {
            for (i in 0 until iters) {
                scope.draw(density, LayoutDirection.Ltr, canvas, size) {
                    drawPineBoughGarland(
                        isDark = true,
                        timeSec = 1f + i * 0.016f,
                        width = w.toFloat(),
                        baseY = 60f,
                        isLandscape = false,
                        primaryColor = pri,
                        secondaryColor = sec,
                        cache = cache,
                    )
                }
            }
        }
        println(
            "BENCH HolidayGarland(1080x280): uncached=${uncachedNs / iters / 1_000}us/frame " +
                "cached=${cachedNs / iters / 1_000}us/frame",
        )
        assertNotNull(cache.staticBitmap)
    }

    @Test
    fun `HolidayGarlandCache rebuilds sprites when isDark toggles with identical colors`() {
        val cache = HolidayGarlandCache()
        val w = 400
        val h = 140
        val bmp = ImageBitmap(w, h, ImageBitmapConfig.Argb8888, hasAlpha = true)
        val canvas = ComposeGraphicsCanvas(bmp)
        val scope = CanvasDrawScope()
        val pri = Color(0xFF4A90E2)
        val sec = Color(0xFFFF7A59)
        scope.draw(Density(2f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
            drawPineBoughGarland(isDark = true, timeSec = 1f, width = w.toFloat(), baseY = 30f, isLandscape = false, primaryColor = pri, secondaryColor = sec, cache = cache)
        }
        val darkGlow = cache.glowSprites?.get(1)
        scope.draw(Density(2f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
            drawPineBoughGarland(isDark = false, timeSec = 1f, width = w.toFloat(), baseY = 30f, isLandscape = false, primaryColor = pri, secondaryColor = sec, cache = cache)
        }
        val lightGlow = cache.glowSprites?.get(1)
        assertNotNull(darkGlow)
        assertNotNull(lightGlow)
        assertTrue("Expected glow sprites rebuilt on isDark toggle", darkGlow !== lightGlow)
    }
}
