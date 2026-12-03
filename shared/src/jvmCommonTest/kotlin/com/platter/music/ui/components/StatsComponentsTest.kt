package com.platter.music.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsComponentsTest {
    @Test
    fun `top end ribbon hit test matches diagonal stripe and ignores empty corners`() {
        val size = 100f
        // Midpoint along diagonal band: x = 75, y = 25 -> dx = 25, diagonalOffset = 50 (within 24..78)
        assertTrue(isPointInRibbonBand(x = 75f, y = 25f, sizePx = size, corner = RibbonCorner.TOP_END))
        assertTrue(isPointInRibbonBand(x = 50f, y = 0f, sizePx = size, corner = RibbonCorner.TOP_END))
        assertTrue(isPointInRibbonBand(x = 100f, y = 50f, sizePx = size, corner = RibbonCorner.TOP_END))

        // Far lower-left corner (where track cover shows underneath) must pass touches through
        assertFalse(isPointInRibbonBand(x = 10f, y = 90f, sizePx = size, corner = RibbonCorner.TOP_END))
        assertFalse(isPointInRibbonBand(x = 40f, y = 40f, sizePx = size, corner = RibbonCorner.TOP_END))
        // Tiny outer corner above ribbon diagonal must also be ignored
        assertFalse(isPointInRibbonBand(x = 98f, y = 2f, sizePx = size, corner = RibbonCorner.TOP_END))
        // Out of bounds
        assertFalse(isPointInRibbonBand(x = -1f, y = 20f, sizePx = size, corner = RibbonCorner.TOP_END))
    }

    @Test
    fun `top start ribbon hit test mirrors diagonal stripe cleanly`() {
        val size = 100f
        // Midpoint along TOP_START diagonal band: x = 25, y = 25 -> dx = 25, diagonalOffset = 50
        assertTrue(isPointInRibbonBand(x = 25f, y = 25f, sizePx = size, corner = RibbonCorner.TOP_START))
        assertTrue(isPointInRibbonBand(x = 50f, y = 0f, sizePx = size, corner = RibbonCorner.TOP_START))

        // Inner lower-right square area outside ribbon must pass through
        assertFalse(isPointInRibbonBand(x = 80f, y = 80f, sizePx = size, corner = RibbonCorner.TOP_START))
        assertFalse(isPointInRibbonBand(x = 2f, y = 2f, sizePx = size, corner = RibbonCorner.TOP_START))
    }
}
