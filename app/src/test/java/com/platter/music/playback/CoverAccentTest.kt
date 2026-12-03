package com.platter.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverAccentTest {
    @Test
    fun `muted chromatic color gets stronger saturation within target lightness`() {
        // Muted warm slate (RGB: 130, 100, 95) -> should become visibly warmer/more saturated
        val muted = (0xFF shl 24) or (130 shl 16) or (100 shl 8) or 95
        val boosted = boostCoverColorRgb(muted)
        val br = (boosted ushr 16) and 0xFF
        val bg = (boosted ushr 8) and 0xFF
        val bb = boosted and 0xFF
        val origSpread = 130 - 95
        val newSpread = maxOf(br, bg, bb) - minOf(br, bg, bb)
        assertTrue("Expected boosted chroma spread ($newSpread) > original ($origSpread)", newSpread > origSpread)
        assertTrue("Expected red channel to remain dominant", br > bg && br > bb)
    }

    @Test
    fun `achromatic grayscale cover remains neutral gray`() {
        val gray = (0xFF shl 24) or (120 shl 16) or (120 shl 8) or 120
        val boosted = boostCoverColorRgb(gray)
        val r = (boosted ushr 16) and 0xFF
        val g = (boosted ushr 8) and 0xFF
        val b = boosted and 0xFF
        assertEquals(r, g)
        assertEquals(g, b)
    }
}
