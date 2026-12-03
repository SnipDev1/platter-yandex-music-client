package com.platter.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrubAudioBufferTest {

    @Test
    fun `appendPcm16 supports forward and reverse interpolation and wraps cleanly`() {
        val buffer = ScrubAudioBuffer(capacitySamples = 1_000)
        buffer.reset(trackId = "t1", sampleRate = 10_000) // 10 samples = 1 ms

        // Write 800 samples (80 ms, timeline 100..180 ms) with linear ramp
        val batch1 = ShortArray(800) { (it * 10).toShort() }
        buffer.appendPcm16(batch1, 800, endTimelineMs = 180L)

        assertTrue(buffer.hasAudioNear(140L))
        assertFalse(buffer.hasAudioNear(20L))

        val mid = buffer.sampleAtTimelineMs(140.05)
        assertNotNull(mid)
        // Newest sample at 180ms -> index 799 (7990); 140ms -> ~3990
        assertTrue("Expected ~3990, got $mid", mid!! in 3970..4010)

        // Wrap around by appending 500 more samples (50 ms -> covers 130..230ms)
        val batch2 = ShortArray(500) { (8_000 + it * 10).toShort() }
        buffer.appendPcm16(batch2, 500, endTimelineMs = 230L)

        assertNull(buffer.sampleAtTimelineMs(110.0))
        assertNotNull(buffer.sampleAtTimelineMs(220.0))

        // Reverse scrub reads strictly decreasing values
        val later = buffer.sampleAtTimelineMs(210.0)!!
        val earlier = buffer.sampleAtTimelineMs(190.0)!!
        assertTrue(later > earlier)
    }

    @Test
    fun `updateAudioMetrics clamps live energy and beat and reset zeroes them`() {
        val buffer = ScrubAudioBuffer(capacitySamples = 128)
        buffer.updateAudioMetrics(energy = 1.4f, beat = -0.3f)
        assertEquals(1.0f, buffer.liveAudioEnergy, 0.001f)
        assertEquals(0.0f, buffer.liveBeatPulse, 0.001f)

        buffer.updateAudioMetrics(energy = 0.42f, beat = 0.77f)
        assertEquals(0.42f, buffer.liveAudioEnergy, 0.001f)
        assertEquals(0.77f, buffer.liveBeatPulse, 0.001f)

        buffer.reset(trackId = "t2", sampleRate = 44_100)
        assertEquals(0.0f, buffer.liveAudioEnergy, 0.001f)
        assertEquals(0.0f, buffer.liveBeatPulse, 0.001f)
    }
}
