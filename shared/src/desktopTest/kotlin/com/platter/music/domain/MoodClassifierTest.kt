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
    fun `storm lightning strikes on beat and never teleports mid-flash`() {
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
        // Repeated high beats during cooldown/flash -> bolt stays anchored and decays smoothly!
        repeat(8) {
            sim.step(TrackMood.STORMY_DRAMA, 0.016f, 0.12f + it * 0.016f, highPulse = 0.95f, bassPulse = 0.95f, isPlaying = true)
            assertEquals(initialX, sim.lightningBoltX, 0.0001f)
            assertEquals(initialSeed, sim.lightningSeed)
        }
        org.junit.Assert.assertTrue(sim.lightningFlash < initialFlash)
        // After cooldown with drop -> soft beat strikes weaker than heavy beat
        sim.step(TrackMood.STORMY_DRAMA, 0.016f, 0.6f, bassPulse = 0.05f, isPlaying = true)
        repeat(28) {
            sim.step(TrackMood.STORMY_DRAMA, 0.016f, 0.62f + it * 0.016f, bassPulse = 0.05f, isPlaying = true)
        }
        sim.step(TrackMood.STORMY_DRAMA, 0.016f, 1.2f, bassPulse = 0.44f, isPlaying = true)
        org.junit.Assert.assertTrue(sim.lightningPower < heavyPower)
    }
}
