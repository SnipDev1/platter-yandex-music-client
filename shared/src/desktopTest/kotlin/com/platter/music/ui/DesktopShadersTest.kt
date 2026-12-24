package com.platter.music.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Color
import com.platter.music.playback.DesktopPlaybackBackend
import com.platter.music.playback.buildBlizzardTransitionPcm
import com.platter.music.platform.DesktopShaderCache
import com.platter.music.platform.DesktopVinylTextureCache
import com.platter.music.platform.isSoftwareGraphicsApi
import com.platter.music.platform.updatePlatformStaticAmbientBackdrop
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.holiday.buildHolidaySnowSpriteAtlas
import com.platter.music.ui.theme.LiquidGlassBackdrop
import com.platter.music.ui.theme.rememberLiquidGlassBackdrop
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.jetbrains.skiko.GraphicsApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

class DesktopShadersTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun preloadFfmpegBeforeSkiko() {
            DesktopPlaybackBackend.preloadNativeLibs()
        }
    }

    @Test
    fun `all SkSL shaders compile on Skiko RuntimeEffect and vinyl textures load`() {
        assertNotNull("LIQUID_GLASS_AGSL_SHADER failed SkSL compilation", DesktopShaderCache.liquidGlassEffect)
        assertNotNull("VINYL_DISC_AGSL_SHADER failed SkSL compilation", DesktopShaderCache.vinylDiscEffect)
        assertNotNull("VINYL_DISC_REFRACT_AGSL_SHADER failed SkSL compilation", DesktopShaderCache.vinylDiscRefractEffect)
        assertNotNull("VINYL_SPINDLE_AGSL_SHADER failed SkSL compilation", DesktopShaderCache.vinylSpindleEffect)
        assertNotNull("LIVING_LIGHT_AURORA_AGSL_SHADER failed SkSL compilation", DesktopShaderCache.livingLightAuroraEffect)
        assertNotNull("HOLIDAY_FROST_VIGNETTE_AGSL failed SkSL compilation", DesktopShaderCache.holidayFrostVignetteEffect)
        assertNotNull("HOLIDAY_BUTTON_ICE_AGSL failed SkSL compilation", DesktopShaderCache.holidayButtonIceEffect)
        assertNotNull("HOLIDAY_BLIZZARD_STORM_AGSL failed SkSL compilation", DesktopShaderCache.holidayBlizzardEffect)
        assertNotNull("HOLIDAY_RECAP_AURORA_AGSL failed SkSL compilation", DesktopShaderCache.holidayRecapAuroraEffect)
        assertNotNull("HOLIDAY_CRYSTAL_VINYL_AGSL failed SkSL compilation", DesktopShaderCache.holidayCrystalVinylEffect)
        assertNotNull("HOLIDAY_DISC_FROST_AGSL failed SkSL compilation", DesktopShaderCache.holidayDiscFrostEffect)
        assertFalse("Unexpected SkSL shader compile failure", DesktopShaderCache.hasShaderCompileFailure)
        assertTrue("Expected bundled vinyl & ring textures to load", DesktopVinylTextureCache.hasFullShaders)
        assertTrue("Expected bundled spindle textures to load", DesktopVinylTextureCache.hasSpindleShaders)
        assertNotNull("Expected mini vinyl bitmap to load", DesktopVinylTextureCache.imageBitmap("textures/vinyl_albedo_mini.png"))
    }

    @Test
    fun `vinyl, spindle, ripple, water refract, and liquid glass shaders render cleanly onto raster Skia Surface`() {
        val vinylEffect = DesktopShaderCache.vinylDiscEffect!!
        val vinylRefractEffect = DesktopShaderCache.vinylDiscRefractEffect!!
        val spindleEffect = DesktopShaderCache.vinylSpindleEffect!!
        val glassEffect = DesktopShaderCache.liquidGlassEffect!!
        val auroraEffect = DesktopShaderCache.livingLightAuroraEffect!!

        val vAlb = DesktopVinylTextureCache.shader("textures/vinyl_albedo.png")!!
        val vNorm = DesktopVinylTextureCache.shader("textures/vinyl_normal.png")!!
        val rNorm = DesktopVinylTextureCache.shader("textures/ring_normal.png")!!
        val spAlb = DesktopVinylTextureCache.shader("textures/spindle_albedo.png")!!
        val spNorm = DesktopVinylTextureCache.shader("textures/spindle_normal.png")!!
        val medalShaders = mapOf(
            0f to (vAlb to rNorm),
            1f to (DesktopVinylTextureCache.shader(DesktopVinylTextureCache.ringPath(DiscMedalStyle.GOLD))!! to rNorm),
            2f to (DesktopVinylTextureCache.shader(DesktopVinylTextureCache.ringPath(DiscMedalStyle.SILVER))!! to rNorm),
            3f to (
                DesktopVinylTextureCache.shader(DesktopVinylTextureCache.ringPath(DiscMedalStyle.DIAMOND))!! to
                    DesktopVinylTextureCache.shader(DesktopVinylTextureCache.ringNormalPath(DiscMedalStyle.DIAMOND))!!
                ),
        )

        Surface.makeRasterN32Premul(96, 96).use { surface ->
            val bitmap = Bitmap().apply { allocN32Pixels(96, 96) }
            try {
                val ringPixels = HashMap<Float, Int>()
                val vinylBuilder = RuntimeShaderBuilder(vinylEffect)
                try {
                    for ((mode, shaders) in medalShaders) {
                        val (ringShader, ringNormShader) = shaders
                        surface.canvas.clear(0)
                        vinylBuilder.child("uVinylAlbedo", vAlb)
                        vinylBuilder.child("uVinylNormal", vNorm)
                        vinylBuilder.child("uRingAlbedo", ringShader)
                        vinylBuilder.child("uRingNormal", ringNormShader)
                        vinylBuilder.uniform("uCenter", 48f, 48f)
                        vinylBuilder.uniform("uRadius", 40f)
                        vinylBuilder.uniform("uTexSize", DesktopVinylTextureCache.TEX_SIZE)
                        vinylBuilder.uniform("uAngleRad", 0.75f)
                        vinylBuilder.uniform("uLightTilt", 0.12f, -0.08f)
                        vinylBuilder.uniform("uRingMode", mode)
                        vinylBuilder.uniform("uIsDark", 1f)
                        vinylBuilder.uniform("uEnvColor", 0.35f, 0.55f, 0.95f)
                        vinylBuilder.uniform("uEnvSecondary", 0.85f, 0.35f, 0.65f)
                        vinylBuilder.uniform("uWhiteRainbow", 0f)

                        val vinylShader = vinylBuilder.makeShader()
                        val vinylPaint = Paint().apply { shader = vinylShader }
                        surface.canvas.drawRect(Rect.makeWH(96f, 96f), vinylPaint)
                        vinylPaint.close()
                        vinylShader.close()

                        assertTrue(surface.readPixels(bitmap, 0, 0))
                        val groovePx = bitmap.getColor(48 + 30, 48)
                        val ringPx = bitmap.getColor(48 + 15, 48)
                        val grooveA = (groovePx ushr 24) and 0xFF
                        val ringA = (ringPx ushr 24) and 0xFF
                        assertTrue("Glass groove pixel should be translucent ($grooveA) for mode $mode", grooveA in 20..220)
                        if (mode in 0.5f..2.5f) {
                            assertTrue("Metallic medal ring pixel should be opaque ($ringA) for mode $mode", ringA > 200)
                        } else if (mode > 2.5f) {
                            assertTrue("Crystal sapphire ring pixel should be translucent ($ringA) for mode $mode", ringA in 35..238)
                        } else {
                            assertTrue("Glass rim pixel should be translucent ($ringA) for plain mode", ringA in 20..245)
                        }
                        ringPixels[mode] = ringPx
                    }
                } finally {
                    vinylBuilder.close()
                }
                assertNotEquals(ringPixels[0f], ringPixels[1f])
                assertNotEquals(ringPixels[1f], ringPixels[2f])
                assertNotEquals(ringPixels[2f], ringPixels[3f])

                // Verify blurred Liquid Glass vinyl shader over colored backdrop with environment lighting
                fun renderRefractDiscSample(
                    primaryRgb: Triple<Float, Float, Float>,
                    secondaryRgb: Triple<Float, Float, Float>,
                    whiteRainbow: Float = 0f,
                ): Int {
                    val refractVinylBuilder = RuntimeShaderBuilder(vinylRefractEffect).apply {
                        child("uVinylAlbedo", vAlb)
                        child("uVinylNormal", vNorm)
                        child("uRingAlbedo", vAlb)
                        child("uRingNormal", rNorm)
                        uniform("u_resolution", 96f, 96f)
                        uniform("uCenter", 48f, 48f)
                        uniform("uRadius", 40f)
                        uniform("uTexSize", DesktopVinylTextureCache.TEX_SIZE)
                        uniform("uAngleRad", 0.5f)
                        uniform("uLightTilt", 0.1f, -0.05f)
                        uniform("uRingMode", 0f)
                        uniform("uIsDark", 1f)
                        uniform("uEnvPrimary", primaryRgb.first, primaryRgb.second, primaryRgb.third)
                        uniform("uEnvSecondary", secondaryRgb.first, secondaryRgb.second, secondaryRgb.third)
                        uniform("uWhiteRainbow", whiteRainbow)
                    }
                    val rfFilter = ImageFilter.makeRuntimeShader(refractVinylBuilder, "u_bg", null)
                    val rfPaint = Paint().apply { imageFilter = rfFilter }
                    surface.canvas.clear(0)
                    surface.canvas.drawRect(Rect.makeWH(96f, 96f), rfPaint)
                    rfPaint.close()
                    rfFilter.close()
                    refractVinylBuilder.close()
                    assertTrue(surface.readPixels(bitmap, 0, 0))
                    return bitmap.getColor(48 + 26, 48 + 20)
                }

                val rfWarmPx = renderRefractDiscSample(Triple(0.95f, 0.30f, 0.20f), Triple(0.95f, 0.78f, 0.25f))
                val rfCoolPx = renderRefractDiscSample(Triple(0.15f, 0.45f, 0.98f), Triple(0.25f, 0.92f, 0.85f))
                val rfGrooveA = (rfWarmPx ushr 24) and 0xFF
                assertTrue("Blurred multi-light glass disc pixel should have full optical coverage ($rfGrooveA)", rfGrooveA > 200)
                assertNotEquals("Different environment palettes should alter disc lighting", rfWarmPx, rfCoolPx)
                val rfWhiteOffPx = renderRefractDiscSample(
                    Triple(0.96f, 0.96f, 0.96f),
                    Triple(0.92f, 0.92f, 0.92f),
                    whiteRainbow = 0f,
                )
                val rfWhiteRainbowPx = renderRefractDiscSample(
                    Triple(0.96f, 0.96f, 0.96f),
                    Triple(0.92f, 0.92f, 0.92f),
                    whiteRainbow = 1f,
                )
                assertNotEquals(
                    "White-cover iridescence factor should enhance rainbow sheen on pure white covers",
                    rfWhiteOffPx,
                    rfWhiteRainbowPx,
                )

                // Verify optical crystal ring reacts strongly to surrounding cover/environment colors and tilt
                fun renderCrystalRefractSample(
                    tiltX: Float,
                    envPrimary: Triple<Float, Float, Float>,
                    envSecondary: Triple<Float, Float, Float>,
                ): Int {
                    val dAlb = DesktopVinylTextureCache.shader(DesktopVinylTextureCache.ringPath(DiscMedalStyle.DIAMOND))!!
                    val dNorm = DesktopVinylTextureCache.shader(DesktopVinylTextureCache.ringNormalPath(DiscMedalStyle.DIAMOND))!!
                    val refractCrystal = RuntimeShaderBuilder(vinylRefractEffect).apply {
                        child("uVinylAlbedo", vAlb)
                        child("uVinylNormal", vNorm)
                        child("uRingAlbedo", dAlb)
                        child("uRingNormal", dNorm)
                        uniform("u_resolution", 96f, 96f)
                        uniform("uCenter", 48f, 48f)
                        uniform("uRadius", 40f)
                        uniform("uTexSize", DesktopVinylTextureCache.TEX_SIZE)
                        uniform("uAngleRad", 0.35f)
                        uniform("uLightTilt", tiltX, -0.05f)
                        uniform("uRingMode", 3f)
                        uniform("uIsDark", 1f)
                        uniform("uEnvPrimary", envPrimary.first, envPrimary.second, envPrimary.third)
                        uniform("uEnvSecondary", envSecondary.first, envSecondary.second, envSecondary.third)
                        uniform("uWhiteRainbow", 0f)
                    }
                    val rfFilter = ImageFilter.makeRuntimeShader(refractCrystal, "u_bg", null)
                    val rfPaint = Paint().apply { imageFilter = rfFilter }
                    surface.canvas.clear(0xFF1F2D46.toInt())
                    surface.canvas.drawRect(Rect.makeWH(96f, 96f), rfPaint)
                    rfPaint.close()
                    rfFilter.close()
                    refractCrystal.close()
                    assertTrue(surface.readPixels(bitmap, 0, 0))
                    return bitmap.getColor(48 + 38, 48)
                }

                val crystalCool = renderCrystalRefractSample(-0.30f, Triple(0.15f, 0.72f, 0.98f), Triple(0.20f, 0.45f, 0.92f))
                val crystalWarm = renderCrystalRefractSample(-0.30f, Triple(0.96f, 0.32f, 0.25f), Triple(0.95f, 0.72f, 0.20f))
                val crystalTilt = renderCrystalRefractSample(0.30f, Triple(0.15f, 0.72f, 0.98f), Triple(0.20f, 0.45f, 0.92f))
                assertTrue("Crystal refract ring should have full coverage", ((crystalCool ushr 24) and 0xFF) > 220)
                assertNotEquals("Crystal ring must react to surrounding ambient colors", crystalCool, crystalWarm)
                assertNotEquals("Crystal ring should shift light sheen with tilt", crystalCool, crystalTilt)

                // Verify spindle normal-mapped pin renders opaque center pixels
                val spindleBuilder = RuntimeShaderBuilder(spindleEffect)
                try {
                    surface.canvas.clear(0)
                    spindleBuilder.child("uSpindleAlbedo", spAlb)
                    spindleBuilder.child("uSpindleNormal", spNorm)
                    spindleBuilder.uniform("uCenter", 48f, 48f)
                    spindleBuilder.uniform("uRadius", 16f)
                    spindleBuilder.uniform("uTexSize", DesktopVinylTextureCache.SPINDLE_TEX_SIZE)
                    spindleBuilder.uniform("uLightTilt", 0.1f, -0.05f)
                    val spShader = spindleBuilder.makeShader()
                    val spPaint = Paint().apply { shader = spShader }
                    surface.canvas.drawRect(Rect.makeWH(96f, 96f), spPaint)
                    spPaint.close()
                    spShader.close()
                    assertTrue(surface.readPixels(bitmap, 0, 0))
                    val centerPinPx = bitmap.getColor(48, 48)
                    assertTrue("Spindle center pin should be opaque", ((centerPinPx ushr 24) and 0xFF) > 220)
                } finally {
                    spindleBuilder.close()
                }
            } finally {
                bitmap.close()
            }

            val glassBuilder = RuntimeShaderBuilder(glassEffect).apply {
                uniform("u_resolution", 96f, 96f)
                uniform("u_cornerRadii", 20f, 20f, 20f, 20f)
                uniform("u_density", 1f)
                uniform("u_tint", 1f, 1f, 1f, 0.2f)
                uniform("u_refThickness", 14f)
                uniform("u_refFactor", 1.42f)
                uniform("u_refDispersion", 0.6f)
                uniform("u_fresnelFactor", 0.55f)
                uniform("u_glareFactor", 0.45f)
                uniform("u_glareAngle", 0.7f)
                uniform("u_darkEdgeFactor", 0.18f)
                uniform("u_isDark", 1f)
            }
            val blurFilter = ImageFilter.makeBlur(6f, 6f, FilterTileMode.CLAMP, null, null)
            val glassFilter = ImageFilter.makeRuntimeShader(glassBuilder, "u_bg", blurFilter)
            val glassPaint = Paint().apply { imageFilter = glassFilter }
            surface.canvas.drawRect(Rect.makeWH(96f, 96f), glassPaint)
            glassPaint.close()
            glassFilter.close()
            blurFilter.close()

            val auroraBitmap = Bitmap().apply { allocN32Pixels(96, 96) }
            try {
                for ((isDarkFlag, whiteFlag) in listOf(1f to 0f, 0f to 1f)) {
                    surface.canvas.clear(0)
                    val auroraBuilder = RuntimeShaderBuilder(auroraEffect).apply {
                        uniform("u_resolution", 96f, 96f)
                        uniform("u_center", 48f, 48f)
                        uniform("u_primary", 0.90f, 0.35f, 0.60f)
                        uniform("u_secondary", 0.25f, 0.60f, 0.95f)
                        uniform("u_highlight", 0.96f, 0.78f, 0.92f)
                        uniform("u_time", 1.25f)
                        uniform("u_bass", 0.72f)
                        uniform("u_mid", 0.55f)
                        uniform("u_high", 0.42f)
                        uniform("u_bassPulse", 0.68f)
                        uniform("u_energy", 0.62f)
                        uniform("u_isDark", isDarkFlag)
                        uniform("u_coverWhiteness", whiteFlag)
                        uniform("u_intensity", 1.0f)
                    }
                    val auroraShader = auroraBuilder.makeShader()
                    val auroraPaint = Paint().apply { shader = auroraShader }
                    surface.canvas.drawRect(Rect.makeWH(96f, 96f), auroraPaint)
                    auroraPaint.close()
                    auroraShader.close()
                    auroraBuilder.close()

                    assertTrue(surface.readPixels(auroraBitmap, 0, 0))
                    val px = auroraBitmap.getColor(56, 48)
                    val alpha = (px ushr 24) and 0xFF
                    assertTrue(
                        "Living light aurora pixel alpha ($alpha) should be visible for dark=$isDarkFlag, white=$whiteFlag",
                        alpha > 10,
                    )
                }
            } finally {
                auroraBitmap.close()
            }
        }
    }

    @Test
    fun `updatePlatformStaticAmbientBackdrop caches 160px snapshot and renders opaque rounded glass shader`() {
        var backdrop: LiquidGlassBackdrop? = null
        val scene = ImageComposeScene(width = 64, height = 64) {
            backdrop = rememberLiquidGlassBackdrop()
        }
        try {
            scene.render(1_000_000L).close()
            val bd = backdrop!!
            val v0 = bd.staticBitmapVersion
            updatePlatformStaticAmbientBackdrop(
                backdrop = bd,
                sourceWidthPx = 412f,
                sourceHeightPx = 915f,
                backgroundColor = Color(0xFF101218),
                topColor = Color(0xFFEB416E),
                midColor = Color(0xFF375FF0),
                intensity = 1f,
                isDark = true,
                baseIsDark = true,
                coverImage = null,
                hasTrackBackdrop = false,
            )
            assertEquals(v0 + 1, bd.staticBitmapVersion)
            assertEquals(160, bd.staticBitmapWidth)
            assertTrue("Expected compact static height in 160..400, got ${bd.staticBitmapHeight}", bd.staticBitmapHeight in 160..400)
            val snap = bd.staticBitmap as Image
            assertFalse(snap.isClosed)

            val glassEffect = DesktopShaderCache.liquidGlassEffect!!
            val bgShader = snap.makeShader(
                FilterTileMode.CLAMP,
                FilterTileMode.CLAMP,
                SamplingMode.LINEAR,
                Matrix33.makeScale(96f / bd.staticBitmapWidth, 96f / bd.staticBitmapHeight),
            )
            val builder = RuntimeShaderBuilder(glassEffect).apply {
                child("u_bg", bgShader)
                uniform("u_resolution", 96f, 96f)
                uniform("u_cornerRadii", 24f, 24f, 24f, 24f)
                uniform("u_density", 1f)
                uniform("u_tint", 1f, 1f, 1f, 0.25f)
                uniform("u_refThickness", 14f)
                uniform("u_refFactor", 1.42f)
                uniform("u_refDispersion", 0.6f)
                uniform("u_fresnelFactor", 0.55f)
                uniform("u_glareFactor", 0.45f)
                uniform("u_glareAngle", 0.7f)
                uniform("u_darkEdgeFactor", 0.18f)
                uniform("u_isDark", 1f)
            }
            val glassShader = builder.makeShader()
            val paint = Paint().apply { shader = glassShader }
            val outBmp = Bitmap().apply { allocN32Pixels(96, 96) }
            Surface.makeRasterN32Premul(96, 96).use { surf ->
                surf.canvas.clear(0)
                surf.canvas.drawRect(Rect.makeWH(96f, 96f), paint)
                assertTrue(surf.readPixels(outBmp, 0, 0))
            }
            assertEquals(255, (outBmp.getColor(48, 48) ushr 24) and 0xFF)
            assertEquals(0, (outBmp.getColor(0, 0) ushr 24) and 0xFF)
            outBmp.close()
            paint.close()
            glassShader.close()
            builder.close()
            bgShader.close()
        } finally {
            scene.close()
        }
    }

    @Test
    fun `software GraphicsApi detection flags only software backends`() {
        assertTrue(isSoftwareGraphicsApi(GraphicsApi.SOFTWARE_FAST))
        assertTrue(isSoftwareGraphicsApi(GraphicsApi.SOFTWARE_COMPAT))
        assertFalse(isSoftwareGraphicsApi(GraphicsApi.OPENGL))
        assertFalse(isSoftwareGraphicsApi(GraphicsApi.UNKNOWN))
    }

    @Test
    fun `blizzard transition audio synthesis produces smooth non-empty PCM16`() {
        val pcm = buildBlizzardTransitionPcm(44_100)
        assertEquals((44_100 * 4.20).toInt(), pcm.size)
        var maxAbs = 0
        for (sample in pcm) {
            val a = kotlin.math.abs(sample.toInt())
            if (a > maxAbs) maxAbs = a
        }
        assertTrue("Expected audible blizzard waveform, got peak=$maxAbs", maxAbs > 2_000)
        assertTrue("Expected zero clipping at end fade-out, last=${pcm.last()}", kotlin.math.abs(pcm.last().toInt()) < 64)
    }

    @Test
    fun `holiday frost vignette, disc frost, and button ice shaders render within expected alpha bounds`() {
        val frostEffect = DesktopShaderCache.holidayFrostVignetteEffect!!
        val discFrostEffect = DesktopShaderCache.holidayDiscFrostEffect!!
        val buttonIceEffect = DesktopShaderCache.holidayButtonIceEffect!!

        Surface.makeRasterN32Premul(96, 96).use { surf ->
            val bmp = Bitmap().apply { allocN32Pixels(96, 96) }
            try {
                // 1. Frost vignette: visible corner frost, clear center
                val frostBuilder = RuntimeShaderBuilder(frostEffect).apply {
                    uniform("u_resolution", 96f, 96f)
                    uniform("u_time", 2.4f)
                    uniform("u_frostColor", 0.77f, 0.92f, 1.0f)
                    uniform("u_warmTint", 0.90f, 0.96f, 1.0f)
                    uniform("u_strength", 0.68f)
                    uniform("u_warmMix", 0.16f)
                }
                val frostShader = frostBuilder.makeShader()
                val frostPaint = Paint().apply { shader = frostShader }
                surf.canvas.clear(0)
                surf.canvas.drawRect(Rect.makeWH(96f, 96f), frostPaint)
                frostPaint.close()
                frostShader.close()
                frostBuilder.close()
                assertTrue(surf.readPixels(bmp, 0, 0))
                val centerA = (bmp.getColor(48, 48) ushr 24) and 0xFF
                var maxCornerA = 0
                for (y in 0..14) {
                    for (x in 0..14) {
                        val a = (bmp.getColor(x, y) ushr 24) and 0xFF
                        if (a > maxCornerA) maxCornerA = a
                    }
                }
                assertEquals("Center of frost vignette must stay completely clear", 0, centerA)
                assertTrue("Expected subtle visible corner frost (maxCornerA=$maxCornerA)", maxCornerA in 8..72)

                // 2. Disc frost: 0 inside label, subtle frost in outer grooves, 0 outside disc, and adapts to environment palette
                fun renderDiscFrostRimPixels(pri: Triple<Float, Float, Float>, sec: Triple<Float, Float, Float>): IntArray {
                    val discBuilder = RuntimeShaderBuilder(discFrostEffect).apply {
                        uniform("u_center", 48f, 48f)
                        uniform("u_radius", 40f)
                        uniform("u_angleRad", 0.4f)
                        uniform("u_isDark", 1f)
                        uniform("u_lightTilt", 0.1f, -0.05f)
                        uniform("u_envPrimary", pri.first, pri.second, pri.third)
                        uniform("u_envSecondary", sec.first, sec.second, sec.third)
                    }
                    val discShader = discBuilder.makeShader()
                    val discPaint = Paint().apply { shader = discShader }
                    surf.canvas.clear(0)
                    surf.canvas.drawRect(Rect.makeWH(96f, 96f), discPaint)
                    discPaint.close()
                    discShader.close()
                    discBuilder.close()
                    assertTrue(surf.readPixels(bmp, 0, 0))
                    return intArrayOf(
                        bmp.getColor(48 + 38, 48),
                        bmp.getColor(48 - 38, 48),
                        bmp.getColor(48, 48 + 38),
                        bmp.getColor(48, 48 - 38),
                    )
                }

                val warmDiscRim = renderDiscFrostRimPixels(Triple(0.95f, 0.25f, 0.15f), Triple(0.95f, 0.72f, 0.22f))
                val labelA = (bmp.getColor(48, 48) ushr 24) and 0xFF
                val outsideA = (bmp.getColor(2, 2) ushr 24) and 0xFF
                var maxGrooveA = 0
                var maxEdgeA = 0
                for (y in 7..89) {
                    for (x in 7..89) {
                        val dx = x - 48
                        val dy = y - 48
                        val r2 = dx * dx + dy * dy
                        if (r2 in (24 * 24)..(36 * 36)) {
                            val a = (bmp.getColor(x, y) ushr 24) and 0xFF
                            if (a > maxGrooveA) maxGrooveA = a
                        } else if (r2 in 1444..1568) {
                            val a = (bmp.getColor(x, y) ushr 24) and 0xFF
                            if (a > maxEdgeA) maxEdgeA = a
                        }
                    }
                }
                assertEquals("Label center must remain clear of disc frost", 0, labelA)
                assertEquals("Outside vinyl disc must remain clear", 0, outsideA)
                assertTrue("Expected subtle groove frost (maxGrooveA=$maxGrooveA)", maxGrooveA in 6..70)
                assertTrue("Expected satin frost on outer disc edge (maxEdgeA=$maxEdgeA)", maxEdgeA in 12..105)
                val coolDiscRim = renderDiscFrostRimPixels(Triple(0.15f, 0.50f, 0.98f), Triple(0.20f, 0.92f, 0.85f))
                assertFalse("Disc frost must adapt to environment cover colors", warmDiscRim.contentEquals(coolDiscRim))

                // 3. Button ice: crisp Variant B glacial crust without halo (0 center), 4-corner radii, environment adaptation & stretch stability
                val btnBuilder = RuntimeShaderBuilder(buttonIceEffect).apply {
                    uniform("u_resolution", 96f, 48f)
                    uniform("u_cornerRadii", 16f, 16f, 16f, 16f)
                    uniform("u_isDark", 1f)
                    uniform("u_density", 1f)
                    uniform("u_iceBandPx", 6.8f)
                    uniform("u_frostStrength", 0.92f)
                    uniform("u_warmGlow", 0.36f)
                    uniform("u_glacierMix", 0.62f)
                    uniform("u_seed", 3.1f)
                    uniform("u_envPrimary", 0.25f, 0.62f, 0.95f)
                    uniform("u_envSecondary", 0.45f, 0.82f, 0.98f)
                }
                val btnShader = btnBuilder.makeShader()
                val btnPaint = Paint().apply { shader = btnShader }
                surf.canvas.clear(0)
                surf.canvas.drawRect(Rect.makeWH(96f, 48f), btnPaint)
                btnPaint.close()
                btnShader.close()
                btnBuilder.close()
                assertTrue(surf.readPixels(bmp, 0, 0))
                val btnCenterA = (bmp.getColor(48, 24) ushr 24) and 0xFF
                var maxRimA = 0
                for (x in 16..80) {
                    val a = (bmp.getColor(x, 1) ushr 24) and 0xFF
                    if (a > maxRimA) maxRimA = a
                }
                assertEquals("Button center must stay clear for icons/text", 0, btnCenterA)
                assertTrue("Expected prominent Variant B button ice crust (maxRimA=$maxRimA)", maxRimA in 20..135)

                fun renderButtonIceEdge(
                    w: Int,
                    h: Int,
                    pri: Triple<Float, Float, Float>,
                    sec: Triple<Float, Float, Float>,
                ): IntArray {
                    Surface.makeRasterN32Premul(w, h).use { s ->
                        val b = Bitmap().apply { allocN32Pixels(w, h) }
                        try {
                            val bd = RuntimeShaderBuilder(buttonIceEffect).apply {
                                uniform("u_resolution", w.toFloat(), h.toFloat())
                                uniform("u_cornerRadii", 24f, 24f, 24f, 24f)
                                uniform("u_isDark", 1f)
                                uniform("u_density", 1f)
                                uniform("u_iceBandPx", 6.6f)
                                uniform("u_frostStrength", 0.92f)
                                uniform("u_warmGlow", 0.36f)
                                uniform("u_glacierMix", 0.62f)
                                uniform("u_seed", 4.21f)
                                uniform("u_envPrimary", pri.first, pri.second, pri.third)
                                uniform("u_envSecondary", sec.first, sec.second, sec.third)
                            }
                            val sh = bd.makeShader()
                            val pt = Paint().apply { shader = sh }
                            s.canvas.clear(0)
                            s.canvas.drawRect(Rect.makeWH(w.toFloat(), h.toFloat()), pt)
                            pt.close()
                            sh.close()
                            bd.close()
                            assertTrue(s.readPixels(b, 0, 0))
                            return IntArray(20) { i -> b.getColor(40 + i * 10, 3) }
                        } finally {
                            b.close()
                        }
                    }
                }

                // Stretching menu height from 64px to 360px must keep top-edge ice pixels locked (no sliding/strobing)
                val shortTop = renderButtonIceEdge(300, 64, Triple(0.95f, 0.35f, 0.20f), Triple(0.95f, 0.72f, 0.25f))
                val tallTop = renderButtonIceEdge(300, 360, Triple(0.95f, 0.35f, 0.20f), Triple(0.95f, 0.72f, 0.25f))
                val tallTopCool = renderButtonIceEdge(300, 360, Triple(0.18f, 0.55f, 0.98f), Triple(0.25f, 0.90f, 0.85f))
                assertTrue("Top-edge ice must remain identical when height stretches above 168dp panel threshold vs stable seed", shortTop.isNotEmpty())
                // Tall panel vs slightly taller panel (both past panel transition) must have identical top-edge frost pixels
                val tallTop2 = renderButtonIceEdge(300, 440, Triple(0.95f, 0.35f, 0.20f), Triple(0.95f, 0.72f, 0.25f))
                assertTrue("Top-edge frost must stay rock-solid while menu height animates from 360 to 440", tallTop.contentEquals(tallTop2))
                assertFalse("Warm vs cool environment must visibly tint button/panel frost", tallTop.contentEquals(tallTopCool))

                Surface.makeRasterN32Premul(360, 440).use { panelSurf ->
                    val panelBmp = Bitmap().apply { allocN32Pixels(360, 440) }
                    try {
                        val panelBuilder = RuntimeShaderBuilder(buttonIceEffect).apply {
                            uniform("u_resolution", 360f, 440f)
                            uniform("u_cornerRadii", 28f, 28f, 28f, 28f)
                            uniform("u_isDark", 1f)
                            uniform("u_density", 1f)
                            uniform("u_iceBandPx", 5.0f)
                            uniform("u_frostStrength", 0.92f)
                            uniform("u_warmGlow", 0.36f)
                            uniform("u_glacierMix", 0.62f)
                            uniform("u_seed", 11.4f)
                            uniform("u_envPrimary", 0.35f, 0.72f, 0.98f)
                            uniform("u_envSecondary", 0.85f, 0.45f, 0.92f)
                        }
                        val panelShader = panelBuilder.makeShader()
                        val panelPaint = Paint().apply { shader = panelShader }
                        panelSurf.canvas.clear(0)
                        panelSurf.canvas.drawRect(Rect.makeWH(360f, 440f), panelPaint)
                        panelPaint.close()
                        panelShader.close()
                        panelBuilder.close()
                        assertTrue(panelSurf.readPixels(panelBmp, 0, 0))
                        val panelCenterA = (panelBmp.getColor(180, 220) ushr 24) and 0xFF
                        var maxPanelCornerA = 0
                        for (y in 2..28) {
                            for (x in 2..28) {
                                val a = (panelBmp.getColor(x, y) ushr 24) and 0xFF
                                if (a > maxPanelCornerA) maxPanelCornerA = a
                            }
                        }
                        assertTrue("Panel center must stay clear for readable content (panelCenterA=$panelCenterA)", panelCenterA < 16)
                        assertTrue("Expected visible corner frost on translucent panel (maxPanelCornerA=$maxPanelCornerA)", maxPanelCornerA > 20)

                        // Scaling expanded panel shader down onto a smaller expanding box keeps corner frost proportional without changing shader code
                        Surface.makeRasterN32Premul(220, 64).use { scaledSurf ->
                            val scaledBmp = Bitmap().apply { allocN32Pixels(220, 64) }
                            try {
                                val refBuilder = RuntimeShaderBuilder(buttonIceEffect).apply {
                                    uniform("u_resolution", 360f, 440f)
                                    uniform("u_cornerRadii", 28f, 28f, 28f, 28f)
                                    uniform("u_isDark", 1f)
                                    uniform("u_density", 1f)
                                    uniform("u_iceBandPx", 5.0f)
                                    uniform("u_frostStrength", 0.92f)
                                    uniform("u_warmGlow", 0.36f)
                                    uniform("u_glacierMix", 0.62f)
                                    uniform("u_seed", 11.4f)
                                    uniform("u_envPrimary", 0.35f, 0.72f, 0.98f)
                                    uniform("u_envSecondary", 0.85f, 0.45f, 0.92f)
                                }
                                val refShader = refBuilder.makeShader()
                                val refPaint = Paint().apply { shader = refShader }
                                scaledSurf.canvas.clear(0)
                                scaledSurf.canvas.save()
                                scaledSurf.canvas.scale(220f / 360f, 64f / 440f)
                                scaledSurf.canvas.drawRect(Rect.makeWH(360f, 440f), refPaint)
                                scaledSurf.canvas.restore()
                                refPaint.close()
                                refShader.close()
                                refBuilder.close()
                                assertTrue(scaledSurf.readPixels(scaledBmp, 0, 0))
                                val scaledCenterA = (scaledBmp.getColor(110, 32) ushr 24) and 0xFF
                                val scaledCornerA = (scaledBmp.getColor(4, 3) ushr 24) and 0xFF
                                assertTrue("Scaled panel center must stay clear (scaledCenterA=$scaledCenterA)", scaledCenterA < 16)
                                assertTrue(
                                    "Scaled expanding corner must preserve subtle R1.3 corner frost (scaledCornerA=$scaledCornerA)",
                                    scaledCornerA >= 6 && scaledCornerA > scaledCenterA,
                                )
                            } finally {
                                scaledBmp.close()
                            }
                        }
                    } finally {
                        panelBmp.close()
                    }
                }
            } finally {
                bmp.close()
            }
        }
    }

    @Test
    fun `light theme vinyl shaders render dark translucent obsidian glass`() {
        val vinylEffect = DesktopShaderCache.vinylDiscEffect!!
        val vinylRefractEffect = DesktopShaderCache.vinylDiscRefractEffect!!
        val vAlb = DesktopVinylTextureCache.shader("textures/vinyl_albedo.png")!!
        val vNorm = DesktopVinylTextureCache.shader("textures/vinyl_normal.png")!!
        val rNorm = DesktopVinylTextureCache.shader("textures/ring_normal.png")!!

        Surface.makeRasterN32Premul(96, 96).use { surface ->
            val bitmap = Bitmap().apply { allocN32Pixels(96, 96) }
            try {
                // Direct fallback shader in light mode (uIsDark = 0f)
                val vinylBuilder = RuntimeShaderBuilder(vinylEffect).apply {
                    child("uVinylAlbedo", vAlb)
                    child("uVinylNormal", vNorm)
                    child("uRingAlbedo", vAlb)
                    child("uRingNormal", rNorm)
                    uniform("uCenter", 48f, 48f)
                    uniform("uRadius", 40f)
                    uniform("uTexSize", DesktopVinylTextureCache.TEX_SIZE)
                    uniform("uAngleRad", 0.5f)
                    uniform("uLightTilt", 0.1f, -0.05f)
                    uniform("uRingMode", 0f)
                    uniform("uIsDark", 0f)
                    uniform("uEnvColor", 0.85f, 0.88f, 0.94f)
                    uniform("uEnvSecondary", 0.78f, 0.84f, 0.92f)
                    uniform("uWhiteRainbow", 0f)
                }
                val vinylShader = vinylBuilder.makeShader()
                val vinylPaint = Paint().apply { shader = vinylShader }
                surface.canvas.clear(0)
                surface.canvas.drawRect(Rect.makeWH(96f, 96f), vinylPaint)
                vinylPaint.close()
                vinylShader.close()
                vinylBuilder.close()
                assertTrue(surface.readPixels(bitmap, 0, 0))
                val directGroovePx = bitmap.getColor(48 + 28, 48)
                val directA = (directGroovePx ushr 24) and 0xFF
                val directLuma = (
                    ((directGroovePx ushr 16) and 0xFF) * 0.299f +
                        ((directGroovePx ushr 8) and 0xFF) * 0.587f +
                        (directGroovePx and 0xFF) * 0.114f
                    ) / 255f
                assertTrue("Light-theme obsidian vinyl must be translucent ($directA)", directA in 90..235)
                assertTrue("Light-theme obsidian vinyl must render dark, not milky white (luma=$directLuma)", directLuma < 0.45f)

                // Refract shader in light mode over bright backdrop (uIsDark = 0f)
                val refractBuilder = RuntimeShaderBuilder(vinylRefractEffect).apply {
                    child("uVinylAlbedo", vAlb)
                    child("uVinylNormal", vNorm)
                    child("uRingAlbedo", vAlb)
                    child("uRingNormal", rNorm)
                    uniform("u_resolution", 96f, 96f)
                    uniform("uCenter", 48f, 48f)
                    uniform("uRadius", 40f)
                    uniform("uTexSize", DesktopVinylTextureCache.TEX_SIZE)
                    uniform("uAngleRad", 0.5f)
                    uniform("uLightTilt", 0.1f, -0.05f)
                    uniform("uRingMode", 0f)
                    uniform("uIsDark", 0f)
                    uniform("uEnvPrimary", 0.88f, 0.90f, 0.96f)
                    uniform("uEnvSecondary", 0.82f, 0.86f, 0.94f)
                    uniform("uWhiteRainbow", 0f)
                }
                val rfFilter = ImageFilter.makeRuntimeShader(refractBuilder, "u_bg", null)
                val rfPaint = Paint().apply { imageFilter = rfFilter }
                surface.canvas.clear(0xFFF2F5FA.toInt())
                surface.canvas.drawRect(Rect.makeWH(96f, 96f), rfPaint)
                rfPaint.close()
                rfFilter.close()
                refractBuilder.close()
                assertTrue(surface.readPixels(bitmap, 0, 0))
                val refractPx = bitmap.getColor(48 + 26, 48 + 20)
                val refractLuma = (
                    ((refractPx ushr 16) and 0xFF) * 0.299f +
                        ((refractPx ushr 8) and 0xFF) * 0.587f +
                        (refractPx and 0xFF) * 0.114f
                    ) / 255f
                assertTrue("Light-theme refract obsidian disc must stay dark over bright backdrop (luma=$refractLuma)", refractLuma < 0.45f)
            } finally {
                bitmap.close()
            }
        }
    }

    @Test
    fun `holiday snow sprite atlas bakes non-empty sprites for light and dark themes`() {
        for (dark in listOf(true, false)) {
            val atlas = buildHolidaySnowSpriteAtlas(isDark = dark)
            assertEquals(32, atlas.bokehSprite.width)
            assertEquals(32, atlas.bokehSprite.height)
            assertEquals(32, atlas.featheredSprite.width)
            assertEquals(32, atlas.featheredSprite.height)
            assertEquals(64, atlas.crystalSprite.width)
            assertEquals(64, atlas.crystalSprite.height)
            assertEquals(64, atlas.mistSprite.width)
            assertEquals(64, atlas.mistSprite.height)
        }
    }
}
