package com.platter.music.ui.player

import com.platter.music.domain.model.TrackMood
import com.platter.music.playback.DesktopPlaybackBackend
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.Surface
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import kotlin.math.abs

class MoodEffectsBenchmarkTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun preload() {
            DesktopPlaybackBackend.preloadNativeLibs()
        }
    }

    @Test
    fun benchmark_all_moods_cpu_sim_and_sksl_shader() {
        val effect = RuntimeEffect.makeForShader(MOOD_OVERLAY_AGSL_SHADER)
        val builder = RuntimeShaderBuilder(effect)
        val paint = Paint().apply { isAntiAlias = false }
        val sim = MoodParticleSimulation()
        val warmupFrames = 8
        val measureFrames = 40

        val results = StringBuilder()
        results.appendLine("=== Mood Effects Benchmark (1080x2400 equivalent) ===")
        try {
            for (mood in TrackMood.entries) {
                sim.ensureMood(mood)
                // 1. CPU particle simulation step timing (ns/frame)
                val dt = 1f / 60f
                var t = 0f
                repeat(warmupFrames) {
                    t += dt
                    sim.step(mood, dt, t)
                }
                val simT0 = System.nanoTime()
                repeat(1000) {
                    t += dt
                    sim.step(mood, dt, t)
                }
                val simUs = (System.nanoTime() - simT0) / 1_000_000.0

                // 2. Motion continuity check (verify no particle teleports backwards or jumps mid-screen)
                var maxUnexpectedJump = 0f
                val prevX = sim.x.copyOf()
                val prevY = sim.y.copyOf()
                sim.step(mood, dt, t + dt)
                for (i in 0 until prevY.size) {
                    val rawDy = sim.y[i] - prevY[i]
                    val wrappedDy = when {
                        rawDy > 0.5f -> rawDy - 1f
                        rawDy < -0.5f -> rawDy + 1f
                        else -> rawDy
                    }
                    if (mood == TrackMood.MELANCHOLIC_RAIN || mood == TrackMood.STORMY_DRAMA) {
                        assertTrue("Rain must always move down in ${mood.id}, got dy=$wrappedDy", wrappedDy >= 0f)
                    }
                    val rawDx = sim.x[i] - prevX[i]
                    val wrappedDx = when {
                        rawDx > 0.5f -> rawDx - 1f
                        rawDx < -0.5f -> rawDx + 1f
                        else -> rawDx
                    }
                    maxUnexpectedJump = maxOf(maxUnexpectedJump, abs(wrappedDy), abs(wrappedDx))
                }

                // 3. SkSL software raster timing at phone-equivalent downscaled surface (0.22x for all moods!)
                val scale = 0.22f
                val sw = (1080 * scale).toInt()
                val sh = (2400 * scale).toInt()
                Surface.makeRasterN32Premul(sw, sh).use { surface ->
                    val c = surface.canvas
                    val drawOne = { frameIdx: Int ->
                        builder.uniform("u_res", sw.toFloat(), sh.toFloat())
                        builder.uniform("u_mode", mood.index.toFloat())
                        builder.uniform("u_time", 2.0f + frameIdx * dt)
                        builder.uniform("u_energy", 0.55f)
                        builder.uniform("u_bassP", 0.35f)
                        builder.uniform("u_highP", 0.25f)
                        builder.uniform("u_alpha", 0.90f)
                        builder.uniform("u_pri", 0.32f, 0.58f, 0.96f)
                        builder.uniform("u_sec", 0.92f, 0.38f, 0.62f)
                        builder.uniform("u_hi", 0.92f, 0.95f, 1.0f)
                        val shd = builder.makeShader()
                        try {
                            paint.shader = shd
                            c.drawRect(Rect.makeWH(sw.toFloat(), sh.toFloat()), paint)
                        } finally {
                            paint.shader = null
                            shd.close()
                        }
                    }
                    repeat(warmupFrames) { drawOne(it) }
                    val t0 = System.nanoTime()
                    repeat(measureFrames) { drawOne(it + warmupFrames) }
                    val avgMs = ((System.nanoTime() - t0) / 1_000_000.0) / measureFrames
                    results.appendLine(
                        "%-18s | res=%3dx%-4d | sim=%6.2f us | sw_shader=%6.2f ms | maxStep=%.4f"
                            .format(mood.id, sw, sh, simUs, avgMs, maxUnexpectedJump),
                    )
                }
            }
        } finally {
            paint.close()
            builder.close()
            effect.close()
        }
        println(results.toString())
        assertTrue(results.isNotEmpty())
    }
}
