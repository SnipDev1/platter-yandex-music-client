package com.platter.music.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatterSmoothScrollTest {
    @Test
    fun `zero pull and non-positive max produce zero offset`() {
        assertEquals(0f, computeJellyOverscrollOffset(0f, 56f), 0.0001f)
        assertEquals(0f, computeJellyOverscrollOffset(120f, 0f), 0.0001f)
        assertEquals(0f, computeJellyOverscrollOffset(-120f, -10f), 0.0001f)
    }

    @Test
    fun `overscroll offset is monotonic, symmetric, and asymptotically bounded`() {
        val maxPx = 56f
        val small = computeJellyOverscrollOffset(40f, maxPx)
        val medium = computeJellyOverscrollOffset(140f, maxPx)
        val huge = computeJellyOverscrollOffset(5_000f, maxPx)
        assertTrue(small > 0f && small < medium && medium < huge && huge < maxPx)
        assertEquals(-small, computeJellyOverscrollOffset(-40f, maxPx), 0.0001f)
        assertEquals(-huge, computeJellyOverscrollOffset(-5_000f, maxPx), 0.0001f)
    }
}
