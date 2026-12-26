package com.platter.music.domain

import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.MoodClassifier
import com.platter.music.domain.model.TrackMood
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.playback.DesktopPlaybackBackend
import com.platter.music.ui.player.MOOD_OVERLAY_AGSL_SHADER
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
        var t = 0f
        repeat(10) {
            t += 0.016f
            sim.step(TrackMood.MELANCHOLIC_RAIN, 0.016f, t)
        }
        val expectedDy = sim.speed[0] * 0.16f
        val actualDy = ((sim.y[0] - startY) + 1f) % 1f
        val actualDx = ((startX - sim.x[0]) + 1f) % 1f
        org.junit.Assert.assertEquals(expectedDy, actualDy, 0.002f)
        org.junit.Assert.assertEquals(expectedDy * 0.16f, actualDx, 0.002f)
    }
}
