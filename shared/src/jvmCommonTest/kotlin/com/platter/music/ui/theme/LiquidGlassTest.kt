package com.platter.music.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.platter.music.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun `contrast ratio matches WCAG bounds for black and white`() {
        assertEquals(21f, computeContrastRatio(Color.White, Color.Black), 0.1f)
        assertEquals(1f, computeContrastRatio(Color(0xFF444444), Color(0xFF444444)), 0.01f)
    }

    @Test
    fun `adaptColorSchemeForBackdrop switches foreground polarity on bright and dark backdrops`() {
        val base = darkColorScheme(primary = Color(0xFF102050))
        val darkResult = adaptColorSchemeForBackdrop(base, Color(0xFF12141A))
        assertTrue(darkResult.second)
        assertTrue(computeContrastRatio(darkResult.first.onBackground, Color(0xFF12141A)) >= 12f)
        assertTrue(computeContrastRatio(darkResult.first.primary, Color(0xFF12141A)) >= 3.8f)

        val brightBg = Color(0xFFF3EFE6)
        val brightResult = adaptColorSchemeForBackdrop(base.copy(primary = Color(0xFFFFEE99)), brightBg)
        assertFalse(brightResult.second)
        assertTrue(computeContrastRatio(brightResult.first.onBackground, brightBg) >= 12f)
        assertTrue(computeContrastRatio(brightResult.first.primary, brightBg) >= 3.8f)
    }

    @Test
    fun `resolveEffectiveDarkTheme follows cover brightness when autoThemeFromCover enabled`() {
        assertFalse(resolveEffectiveDarkTheme(ThemeMode.DARK, systemDark = true, autoThemeFromCover = true, coverIsLight = true))
        assertTrue(resolveEffectiveDarkTheme(ThemeMode.LIGHT, systemDark = false, autoThemeFromCover = true, coverIsLight = false))
        assertTrue(resolveEffectiveDarkTheme(ThemeMode.SYSTEM, systemDark = true, autoThemeFromCover = true, coverIsLight = null))
        assertTrue(resolveEffectiveDarkTheme(ThemeMode.DARK, systemDark = false, autoThemeFromCover = false, coverIsLight = true))
        assertFalse(resolveEffectiveDarkTheme(ThemeMode.LIGHT, systemDark = true, autoThemeFromCover = false, coverIsLight = false))
    }

    @Test
    fun `adaptColorSchemeForBackdrop applies cover accent override when contrasting`() {
        val base = darkColorScheme(primary = Color(0xFFF4F5F7))
        val coverAccent = Color(0xFFFF4D8D)
        val adapted = adaptColorSchemeForBackdrop(base, Color(0xFF14161A), accentOverride = coverAccent).first
        assertEquals(coverAccent, adapted.primary)
        val mono = adaptColorSchemeForBackdrop(base, Color(0xFF14161A), accentOverride = null).first
        assertEquals(base.primary, mono.primary)
    }
}
