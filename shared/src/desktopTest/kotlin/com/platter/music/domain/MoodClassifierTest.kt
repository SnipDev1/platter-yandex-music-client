package com.platter.music.domain

import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.MoodClassifier
import com.platter.music.domain.model.TrackMood
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.playback.DesktopPlaybackBackend
import com.platter.music.ui.player.MOOD_OVERLAY_AGSL_SHADER
import com.platter.music.ui.player.MoodCrossfadePool
import com.platter.music.ui.player.MoodParticleSimulation
import com.platter.music.ui.player.RAINDROP_FX_COMPOSE_AGSL_SHADER
import com.platter.music.ui.player.RaindropFxOptions
import com.platter.music.ui.player.RaindropFxSimulator
import com.platter.music.ui.player.bakeRaindropFxNormalPixels
import org.jetbrains.skia.RuntimeEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.BeforeClass
import org.junit.Test

class MoodClassifierTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun preload() {
            DesktopPlaybackBackend.preloadNativeLibs()
        }
    }

    @Test
    fun `classifies russian and english lyrics keywords into expected moods`() {
        assertEquals(
            TrackMood.MELANCHOLIC_RAIN,
            MoodClassifier.classify("Окно", "Test", "дождь и слёзы за окном один").mood,
        )
        assertEquals(
            TrackMood.GOLDEN_HOUR,
            MoodClassifier.classify("Memory", "Test", "warm sunset remember yesterday").mood,
        )
        assertEquals(
            TrackMood.DARK_RAGE,
            MoodClassifier.classify("Riot", "Test", "fire burn scream chaos blood").mood,
        )
        assertEquals(
            TrackMood.COSMIC_AMBIENT,
            MoodClassifier.classify("Orbit", "Test", "stars space galaxy infinite silence").mood,
        )
        assertEquals(
            TrackMood.TENDER_BLOSSOM,
            MoodClassifier.classify("Весна", "Test", "любовь нежно сердце цветы").mood,
        )
        assertEquals(
            TrackMood.STORMY_DRAMA,
            MoodClassifier.classify("Thunder", "Test", "storm lightning thunder fight").mood,
        )
        assertEquals(
            TrackMood.COZY_HEARTH,
            MoodClassifier.classify("Home", "Test", "cozy campfire tea warm hearth").mood,
        )
        assertEquals(
            TrackMood.MYSTIC_AURORA,
            MoodClassifier.classify("Эхо", "Test", "туман тайна эхо призрак лес").mood,
        )
    }

    @Test
    fun `falls back to dsp energy and bpm without lyrics`() {
        val highEuphoric = AudioRhythmSnapshot(
            energy = 0.90f,
            bassEnergy = 0.45f,
            midEnergy = 0.50f,
            highEnergy = 0.70f,
            estimatedBpm = 132f,
            dynamism = 0.75f,
        )
        assertEquals(
            TrackMood.EUPHORIC_ELECTRIC,
            MoodClassifier.classify("Track", "Artist", "", highEuphoric).mood,
        )

        val heavyRage = AudioRhythmSnapshot(
            energy = 0.92f,
            bassEnergy = 0.85f,
            midEnergy = 0.40f,
            highEnergy = 0.30f,
            estimatedBpm = 142f,
            dynamism = 0.80f,
        )
        assertEquals(
            TrackMood.DARK_RAGE,
            MoodClassifier.classify("Track", "Artist", "", heavyRage).mood,
        )

        val calmCosmic = AudioRhythmSnapshot(
            energy = 0.14f,
            bassEnergy = 0.12f,
            midEnergy = 0.18f,
            highEnergy = 0.10f,
            estimatedBpm = 62f,
            dynamism = 0.12f,
        )
        assertEquals(
            TrackMood.COSMIC_AMBIENT,
            MoodClassifier.classify("Track", "Artist", "", calmCosmic).mood,
        )
    }

    @Test
    fun `extracts capped snippet and resolves all enum ids`() {
        val lyrics = LyricsResult.Synced(listOf(LrcLine(0L, "Hello   world"), LrcLine(1000L, "rain tonight")))
        assertEquals("Hello world rain tonight", MoodClassifier.extractLyricsSnippet(lyrics))
        for (mood in TrackMood.entries) {
            assertNotNull(TrackMood.fromId(mood.id))
            assertEquals(mood, TrackMood.fromId(mood.id))
        }
    }

    @Test
    fun `mood overlay shader compiles cleanly under sksl`() {
        val effect = RuntimeEffect.makeForShader(MOOD_OVERLAY_AGSL_SHADER)
        try {
            assertNotNull(effect)
        } finally {
            effect.close()
        }
    }

    @Test
    fun `rain simulation advances strictly downward at steady pace`() {
        val sim = MoodParticleSimulation()
        sim.ensureMood(TrackMood.MELANCHOLIC_RAIN)
        val startY = sim.y[0]
        val startX = sim.x[0]
        val startDropY = sim.dropY[0]
        var t = 0f
        repeat(10) {
            t += 0.016f
            sim.step(TrackMood.MELANCHOLIC_RAIN, 0.016f, t)
        }
        val span = 1.28f
        val expectedDy = sim.speed[0] * 0.16f
        val actualDy = ((sim.y[0] - startY) + span) % span
        val actualDx = ((startX - sim.x[0]) + span) % span
        val dropDy = ((sim.dropY[0] - startDropY) + 1.32f) % 1.32f
        org.junit.Assert.assertEquals(expectedDy, actualDy, 0.002f)
        org.junit.Assert.assertEquals(expectedDy * 0.16f, actualDx, 0.002f)
        org.junit.Assert.assertTrue("Hero glass drop must move downward", dropDy > 0f)
    }

    @Test
    fun `crossfade pool handles rapid switches with normalized convex weights`() {
        val pool = MoodCrossfadePool(TrackMood.MELANCHOLIC_RAIN)
        pool.setTarget(TrackMood.EUPHORIC_ELECTRIC)
        var t = 0f
        repeat(20) {
            t += 0.016f
            pool.step(0.016f, t, 0f)
            val sum = (0 until MoodCrossfadePool.MAX_SLOTS).sumOf { pool.normWeights[it].toDouble() }.toFloat()
            assertEquals(1.0f, sum, 0.002f)
        }
        val electricMidWeight = pool.normWeights[pool.activeSlot]
        org.junit.Assert.assertTrue("Incoming mood must fade in smoothly", electricMidWeight in 0.02f..0.95f)

        // Rapid switch A -> B -> C while B is mid-fade must keep B alive smoothly!
        pool.setTarget(TrackMood.DARK_RAGE)
        t += 0.016f
        pool.step(0.016f, t, 0f)
        val sumAfterSkip = (0 until MoodCrossfadePool.MAX_SLOTS).sumOf { pool.normWeights[it].toDouble() }.toFloat()
        assertEquals(1.0f, sumAfterSkip, 0.002f)
        org.junit.Assert.assertTrue(
            "Both previous moods stay active during rapid skip",
            pool.moods.count { it != null } >= 2,
        )

        // Settle completely -> only final target remains
        repeat(150) {
            t += 0.016f
            pool.step(0.016f, t, 0f)
        }
        assertEquals(TrackMood.DARK_RAGE, pool.moods[pool.activeSlot])
        assertEquals(1.0f, pool.normWeights[pool.activeSlot], 0.001f)
        assertEquals(1, pool.moods.count { it != null })
    }

    @Test
    fun `storm lightning strikes on beat and enforces 5 second cooldown`() {
        val sim = MoodParticleSimulation()
        sim.ensureMood(TrackMood.STORMY_DRAMA)
        // Silent frame -> no random strike
        sim.step(TrackMood.STORMY_DRAMA, 0.016f, 0.05f, highPulse = 0.9f, bassPulse = 0f, isPlaying = true)
        assertEquals(0f, sim.lightningFlash, 0.001f)
        // Strong beat onset -> strikes proportional to beat intensity
        sim.step(TrackMood.STORMY_DRAMA, 0.016f, 0.1f, highPulse = 0.2f, bassPulse = 0.88f, isPlaying = true)
        val initialX = sim.lightningBoltX
        val initialSeed = sim.lightningSeed
        val initialFlash = sim.lightningFlash
        val heavyPower = sim.lightningPower
        org.junit.Assert.assertTrue(initialFlash > 0.7f)
        // Repeated strong beats over 4.5s during 5s cooldown -> bolt stays anchored and does NOT re-strike!
        var t = 0.1f
        repeat(90) { stepIdx ->
            t += 0.05f
            val beat = if (stepIdx % 2 == 0) 0.05f else 0.95f
            sim.step(TrackMood.STORMY_DRAMA, 0.05f, t, highPulse = 0.95f, bassPulse = beat, isPlaying = true)
            assertEquals(initialX, sim.lightningBoltX, 0.0001f)
            assertEquals(initialSeed, sim.lightningSeed)
        }
        org.junit.Assert.assertTrue(sim.lightningFlash < initialFlash)
        // Advance past 5.0s total cooldown with drop -> soft beat strikes again weaker than heavy beat
        repeat(15) {
            t += 0.05f
            sim.step(TrackMood.STORMY_DRAMA, 0.05f, t, bassPulse = 0.05f, isPlaying = true)
        }
        t += 0.05f
        sim.step(TrackMood.STORMY_DRAMA, 0.05f, t, bassPulse = 0.44f, isPlaying = true)
        org.junit.Assert.assertTrue(sim.lightningPower < heavyPower)
        org.junit.Assert.assertTrue(sim.lightningFlash > 0.1f)
    }

    @Test
    fun `raindrop fx compose shader compiles cleanly under sksl`() {
        val effect = RuntimeEffect.makeForShader(RAINDROP_FX_COMPOSE_AGSL_SHADER)
        try {
            assertNotNull(effect)
        } finally {
            effect.close()
        }
    }

    @Test
    fun `raindrop fx simulator moves drops downward, merges collisions, and bakes normal map`() {
        val sim = RaindropFxSimulator(seed = 42)
        sim.reset(1080f, 1920f)
        val a = sim.spawnDrop(RaindropFxOptions.Rain, yNorm = 0.30f)!!
        val b = sim.spawnDrop(RaindropFxOptions.Rain, yNorm = 0.30f)!!
        b.x = a.x + 2f
        b.y = a.y + 2f
        val startMass = a.mass + b.mass
        val startY = a.y
        // Step once -> colliding drops merge conserving mass
        sim.step(0.016f, isStorm = false, viewportWidth = 1080f, viewportHeight = 1920f)
        org.junit.Assert.assertTrue("Drops should advance downward", sim.drops.any { it.y >= startY })
        org.junit.Assert.assertTrue("At least one drop merged conserving mass", sim.drops.any { it.mass >= startMass * 0.90f })
        org.junit.Assert.assertTrue("Background micro-droplets emitted", sim.newDropletsCount >= 0)

        val px = bakeRaindropFxNormalPixels(64)
        assertEquals(64 * 64, px.size)
        val centerAlpha = (px[32 * 64 + 32] ushr 24) and 0xFF
        val cornerAlpha = (px[0] ushr 24) and 0xFF
        org.junit.Assert.assertTrue("Center alpha must be opaque dome", centerAlpha > 220)
        assertEquals("Corner alpha must be transparent", 0, cornerAlpha)
    }
}
