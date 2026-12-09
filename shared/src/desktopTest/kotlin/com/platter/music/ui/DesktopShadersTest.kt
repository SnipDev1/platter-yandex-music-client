package com.platter.music.ui

import com.platter.music.playback.DesktopPlaybackBackend
import com.platter.music.platform.DesktopShaderCache
import com.platter.music.platform.isSoftwareGraphicsApi
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Surface
import org.jetbrains.skiko.GraphicsApi
import org.junit.Assert.assertFalse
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
    fun `all four SkSL shaders compile on Skiko RuntimeEffect`() {
        assertNotNull("LIQUID_GLASS_AGSL_SHADER failed SkSL compilation", DesktopShaderCache.liquidGlassEffect)
        assertNotNull("FIRE_AGSL_SHADER failed SkSL compilation", DesktopShaderCache.fireEffect)
        assertNotNull("DISC_RIM_FIRE_AGSL_SHADER failed SkSL compilation", DesktopShaderCache.discRimFireEffect)
        assertNotNull("BEAT_RIPPLES_AGSL_SHADER failed SkSL compilation", DesktopShaderCache.beatRipplesEffect)
        assertFalse("Unexpected SkSL shader compile failure", DesktopShaderCache.hasShaderCompileFailure)
    }

    @Test
    fun `fire, ripple, and liquid glass shaders render cleanly onto raster Skia Surface`() {
        val fireEffect = DesktopShaderCache.fireEffect!!
        val rimEffect = DesktopShaderCache.discRimFireEffect!!
        val glassEffect = DesktopShaderCache.liquidGlassEffect!!
        val ripplesEffect = DesktopShaderCache.beatRipplesEffect!!

        Surface.makeRasterN32Premul(96, 96).use { surface ->
            val fireBuilder = RuntimeShaderBuilder(fireEffect).apply {
                uniform("iResolution", 96f, 96f)
                uniform("iTime", 1.25f)
                uniform("iEnergy", 0.72f)
                uniform("iPalette", 2f)
                uniform("iIntensity", 1.0f)
                uniform("iFeatherBottom", 1f)
                uniform("iEdgeFeather", 0.02f)
            }
            val fireShader = fireBuilder.makeShader()
            val firePaint = Paint().apply { shader = fireShader }
            surface.canvas.drawRect(Rect.makeWH(96f, 96f), firePaint)
            firePaint.close()
            fireShader.close()

            val rimBuilder = RuntimeShaderBuilder(rimEffect).apply {
                uniform("iResolution", 96f, 96f)
                uniform("iCenter", 48f, 48f)
                uniform("iRadius", 34f)
                uniform("iTime", 0.8f)
                uniform("iSpinRad", 1.1f)
                uniform("iSpinVel", 2.0f)
                uniform("iEnergy", 0.6f)
                uniform("iPalette", 0f)
            }
            val rimShader = rimBuilder.makeShader()
            val rimPaint = Paint().apply { shader = rimShader }
            surface.canvas.drawRect(Rect.makeWH(96f, 96f), rimPaint)
            rimPaint.close()
            rimShader.close()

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
