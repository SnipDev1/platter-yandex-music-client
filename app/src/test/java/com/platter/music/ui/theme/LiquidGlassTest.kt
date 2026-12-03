package com.platter.music.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassTest {
    @Test
    fun `snell refraction is strongest at rim and zero past thickness`() {
        val rim = computeSnellRefractionFactor(insetPx = 0f, thicknessPx = 20f, ior = 1.42f)
        val mid = computeSnellRefractionFactor(insetPx = 8f, thicknessPx = 20f, ior = 1.42f)
        val deep = computeSnellRefractionFactor(insetPx = 20f, thicknessPx = 20f, ior = 1.42f)
        val deeper = computeSnellRefractionFactor(insetPx = 40f, thicknessPx = 20f, ior = 1.42f)

        assertTrue("Expected positive refraction at rim ($rim)", rim > 0.5f)
        assertTrue("Expected refraction to decay toward center ($rim > $mid > 0)", rim > mid && mid > 0f)
        assertEquals(0f, deep, 1e-5f)
        assertEquals(0f, deeper, 1e-5f)
    }

    @Test
    fun `higher refractive index bends light more strongly`() {
        val lowIor = computeSnellRefractionFactor(insetPx = 4f, thicknessPx = 20f, ior = 1.2f)
        val highIor = computeSnellRefractionFactor(insetPx = 4f, thicknessPx = 20f, ior = 1.6f)
        assertTrue("Expected higher IOR ($highIor) > lower IOR ($lowIor)", highIor > lowIor)
    }
}
