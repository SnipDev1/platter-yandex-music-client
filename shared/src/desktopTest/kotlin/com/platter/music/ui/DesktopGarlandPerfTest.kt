package com.platter.music.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeGraphicsCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.platter.music.data.local.PlatterDatabase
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
        val darkCenterPixel = darkGlow?.toPixelMap()?.get(24, 24)
        scope.draw(Density(2f), LayoutDirection.Ltr, canvas, Size(w.toFloat(), h.toFloat())) {
            drawPineBoughGarland(isDark = false, timeSec = 1f, width = w.toFloat(), baseY = 30f, isLandscape = false, primaryColor = pri, secondaryColor = sec, cache = cache)
        }
        val lightGlow = cache.glowSprites?.get(1)
        val lightCenterPixel = lightGlow?.toPixelMap()?.get(24, 24)
        assertNotNull(darkGlow)
        assertNotNull(lightGlow)
        assertTrue("Expected glow sprite bitmap reused in place", darkGlow === lightGlow)
        assertTrue("Expected glow sprite pixels updated on isDark toggle", darkCenterPixel != lightCenterPixel)
    }

    @Test
    fun `PlatterDatabase migration 10 to 11 creates play_events playId index`() {
        val migration = PlatterDatabase.allMigrations().first { it.startVersion == 10 && it.endVersion == 11 }
        val conn = BundledSQLiteDriver().open(":memory:")
        try {
            conn.execSQL(
                "CREATE TABLE play_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, trackId TEXT NOT NULL, albumId TEXT, playedAtMs INTEGER NOT NULL, artistsJson TEXT NOT NULL DEFAULT '[]', coverUri TEXT, playId TEXT NOT NULL DEFAULT '', listenedMs INTEGER NOT NULL DEFAULT 0, syncedToCloud INTEGER NOT NULL DEFAULT 0)",
            )
            migration.migrate(conn)
            var found = false
            conn.prepare("PRAGMA index_list('play_events')").use { stmt ->
                while (stmt.step()) {
                    if (stmt.getText(1) == "index_play_events_playId") found = true
                }
            }
            assertTrue("Expected index_play_events_playId after MIGRATION_10_11", found)
        } finally {
            conn.close()
        }
    }
}
