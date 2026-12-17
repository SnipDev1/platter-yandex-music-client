package com.platter.music.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.platter.music.domain.model.ThemeMode
import com.platter.music.platform.boxBlurArgbPixels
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
        val secondaryAccent = Color(0xFF3DA5FF)
        val adapted = adaptColorSchemeForBackdrop(
            base = base,
            effectiveBackdrop = Color(0xFF14161A),
            accentOverride = coverAccent,
            secondaryOverride = secondaryAccent,
        ).first
        assertEquals(coverAccent, adapted.primary)
        assertTrue(computeContrastRatio(adapted.secondary, Color(0xFF14161A)) >= 3.2f)
        assertTrue(adapted.primaryContainer != base.primaryContainer)
        val mono = adaptColorSchemeForBackdrop(base, Color(0xFF14161A), accentOverride = null).first
        assertEquals(base.primary, mono.primary)
    }

    @Test
    fun `ensureReadableAccent preserves vivid chroma when lifting contrast`() {
        val coverTint = Color(0xFF8C1D40)
        val backdrop = Color(0xFF28101A)
        val readable = ensureReadableAccent(coverTint, backdrop, preferLightForeground = true, minContrast = 3.8f)
        val chroma = maxOf(readable.red, readable.green, readable.blue) -
            minOf(readable.red, readable.green, readable.blue)
        assertTrue("Expected contrast >= 3.8", computeContrastRatio(readable, backdrop) >= 3.8f)
        assertTrue("Expected vivid chroma > 0.25, got $chroma", chroma > 0.25f)
    }

    @Test
    fun `isBackdropDark uses 0_22 threshold and adaptColorSchemeForBackdrop aligns surface polarity`() {
        assertFalse(isBackdropDark(Color(0xFF888888)))
        assertTrue(isBackdropDark(Color(0xFF444444)))

        val adaptedLight = adaptColorSchemeForBackdrop(
            base = darkColorScheme(),
            effectiveBackdrop = Color(0xFFF3EFE6),
        ).first
        assertTrue(computeContrastRatio(adaptedLight.onSurface, adaptedLight.surface) >= 12f)
        assertTrue(computeContrastRatio(adaptedLight.onBackground, adaptedLight.background) >= 12f)

        val adaptedDark = adaptColorSchemeForBackdrop(
            base = lightColorScheme(),
            effectiveBackdrop = Color(0xFF12141A),
        ).first
        assertTrue(computeContrastRatio(adaptedDark.onSurface, adaptedDark.surface) >= 12f)
        assertTrue(computeContrastRatio(adaptedDark.onBackground, adaptedDark.background) >= 12f)
    }

    @Test
    fun `boxBlurArgbPixels preserves uniform color edges and spreads sharp impulse`() {
        val solid = IntArray(16 * 16) { 0xFF336699.toInt() }
        boxBlurArgbPixels(solid, 16, 16, radius = 4)
        assertEquals(0xFF336699.toInt(), solid[0])
        assertEquals(0xFF336699.toInt(), solid[16 * 8 + 8])

        val impulse = IntArray(16 * 16) { 0xFF000000.toInt() }
        impulse[16 * 8 + 8] = 0xFFFFFFFF.toInt()
        boxBlurArgbPixels(impulse, 16, 16, radius = 3)
        val centerR = (impulse[16 * 8 + 8] ushr 16) and 0xFF
        val neighborR = (impulse[16 * 8 + 9] ushr 16) and 0xFF
        assertTrue("Center should remain brighter or equal to far edge ($centerR, $neighborR)", centerR in 1..254 && neighborR > 0)
    }

    @Test
    fun `computeLiquidGlassEffectiveTint interpolates monotonically across darkMix without binary jumps`() {
        val accent = Color(0xFF4C9BFF)
        val light = computeLiquidGlassEffectiveTint(darkMix = 0f, tint = accent, strong = false, moderateGlass = false)
        val mid = computeLiquidGlassEffectiveTint(darkMix = 0.5f, tint = accent, strong = false, moderateGlass = false)
        val dark = computeLiquidGlassEffectiveTint(darkMix = 1f, tint = accent, strong = false, moderateGlass = false)

        assertTrue("Light red (${light.red}) should exceed mid (${mid.red})", light.red > mid.red)
        assertTrue("Mid red (${mid.red}) should exceed dark (${dark.red})", mid.red > dark.red)
        assertTrue("Light green (${light.green}) > mid (${mid.green}) > dark (${dark.green})", light.green > mid.green && mid.green > dark.green)
    }
}
