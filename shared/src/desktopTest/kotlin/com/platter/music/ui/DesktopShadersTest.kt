package com.platter.music.ui

import com.platter.music.playback.DesktopPlaybackBackend
import com.platter.music.platform.DesktopShaderCache
import com.platter.music.platform.DesktopVinylTextureCache
import com.platter.music.platform.isSoftwareGraphicsApi
import com.platter.music.ui.components.DiscMedalStyle
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Surface
import org.jetbrains.skiko.GraphicsApi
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
        assertNotNull("BEAT_RIPPLES_AGSL_SHADER failed SkSL compilation", DesktopShaderCache.beatRipplesEffect)
        assertFalse("Unexpected SkSL shader compile failure", DesktopShaderCache.hasShaderCompileFailure)
        assertTrue("Expected bundled vinyl & ring textures to load", DesktopVinylTextureCache.hasFullShaders)
        assertNotNull("Expected mini vinyl bitmap to load", DesktopVinylTextureCache.imageBitmap("textures/vinyl_albedo_mini.png"))
    }

    @Test
    fun `vinyl, ripple, and liquid glass shaders render cleanly onto raster Skia Surface`() {
        val vinylEffect = DesktopShaderCache.vinylDiscEffect!!
        val glassEffect = DesktopShaderCache.liquidGlassEffect!!
        val ripplesEffect = DesktopShaderCache.beatRipplesEffect!!

        val vAlb = DesktopVinylTextureCache.shader("textures/vinyl_albedo.png")!!
        val vNorm = DesktopVinylTextureCache.shader("textures/vinyl_normal.png")!!
        val rNorm = DesktopVinylTextureCache.shader("textures/ring_normal.png")!!
        val medalShaders = mapOf(
            0f to vAlb,
            1f to DesktopVinylTextureCache.shader(DesktopVinylTextureCache.ringPath(DiscMedalStyle.GOLD))!!,
            2f to DesktopVinylTextureCache.shader(DesktopVinylTextureCache.ringPath(DiscMedalStyle.SILVER))!!,
            3f to DesktopVinylTextureCache.shader(DesktopVinylTextureCache.ringPath(DiscMedalStyle.PLATINUM))!!,
        )

        Surface.makeRasterN32Premul(96, 96).use { surface ->
            val bitmap = Bitmap().apply { allocN32Pixels(96, 96) }
            try {
                val ringPixels = HashMap<Float, Int>()
                val vinylBuilder = RuntimeShaderBuilder(vinylEffect)
                try {
                    for ((mode, ringShader) in medalShaders) {
                        surface.canvas.clear(0)
                        vinylBuilder.child("uVinylAlbedo", vAlb)
                        vinylBuilder.child("uVinylNormal", vNorm)
                        vinylBuilder.child("uRingAlbedo", ringShader)
                        vinylBuilder.child("uRingNormal", rNorm)
                        vinylBuilder.uniform("uCenter", 48f, 48f)
                        vinylBuilder.uniform("uRadius", 40f)
                        vinylBuilder.uniform("uTexSize", DesktopVinylTextureCache.TEX_SIZE)
                        vinylBuilder.uniform("uAngleRad", 0.75f)
                        vinylBuilder.uniform("uLightTilt", 0.12f, -0.08f)
                        vinylBuilder.uniform("uRingMode", mode)
                        vinylBuilder.uniform("uIsDark", 1f)

                        val vinylShader = vinylBuilder.makeShader()
                        val vinylPaint = Paint().apply { shader = vinylShader }
                        surface.canvas.drawRect(Rect.makeWH(96f, 96f), vinylPaint)
                        vinylPaint.close()
                        vinylShader.close()

                        assertTrue(surface.readPixels(bitmap, 0, 0))
                        val groovePx = bitmap.getColor(48 + 30, 48)
                        val ringPx = bitmap.getColor(48 + 38, 48)
                        assertTrue("Groove pixel alpha should be opaque for mode $mode", ((groovePx ushr 24) and 0xFF) > 200)
                        assertTrue("Ring pixel alpha should be opaque for mode $mode", ((ringPx ushr 24) and 0xFF) > 200)
                        ringPixels[mode] = ringPx
                    }
                } finally {
                    vinylBuilder.close()
                }
                assertNotEquals(ringPixels[0f], ringPixels[1f])
                assertNotEquals(ringPixels[1f], ringPixels[2f])
                assertNotEquals(ringPixels[2f], ringPixels[3f])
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

            val rippleBuilder = RuntimeShaderBuilder(ripplesEffect).apply {
                uniform("u_center", 48f, 48f)
                uniform("u_rippleColor", 0.9f, 0.35f, 0.6f)
                uniform("u_isDark", 1f)
                uniform("u_ring0", 28f, 10f, 0.7f, 0.14f)
                uniform("u_ring1", 44f, 12f, 0.45f, 0.28f)
                for (i in 2..6) {
                    uniform("u_ring$i", 0f, 0f, 0f, 0f)
                }
            }
            val rippleShader = rippleBuilder.makeShader()
            val ripplePaint = Paint().apply { shader = rippleShader }
            surface.canvas.drawRect(Rect.makeWH(96f, 96f), ripplePaint)
            ripplePaint.close()
            rippleShader.close()
            rippleBuilder.close()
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
