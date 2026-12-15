package com.platter.music.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Color
import com.platter.music.playback.DesktopPlaybackBackend
import com.platter.music.platform.DesktopShaderCache
import com.platter.music.platform.DesktopVinylTextureCache
import com.platter.music.platform.isSoftwareGraphicsApi
import com.platter.music.platform.updatePlatformStaticAmbientBackdrop
import com.platter.music.ui.components.DiscMedalStyle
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
                        val ringPx = bitmap.getColor(48 + 16, 48)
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
}
