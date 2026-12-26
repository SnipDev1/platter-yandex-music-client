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

    @Test
    fun `lazy ring handles reads safely before append and keeps newest samples on oversized writes`() {
        val buffer = ScrubAudioBuffer(capacitySamples = 100)
        buffer.reset(trackId = "t3", sampleRate = 10_000)

        assertNull(buffer.sampleAtTimelineMs(0.0))
        val outSamples = ShortArray(2)
        val outPresent = BooleanArray(2) { true }
        buffer.sampleBatchAtTimelineMs(doubleArrayOf(0.0, 1.0), outSamples, outPresent, 2)
        assertFalse(outPresent[0])
        assertFalse(outPresent[1])

        // Append more samples than capacity in one call -> should keep the newest 100 samples (50..149)
        val big = ShortArray(150) { (it * 100).toShort() }
        buffer.appendPcm16(big, 150, endTimelineMs = 15L)

        // Oldest covered window starts at 15ms - 9.9ms = 5.1ms -> 4.0ms must be out of range
        assertNull(buffer.sampleAtTimelineMs(4.0))
        val newest = buffer.sampleAtTimelineMs(14.9)!!
        assertTrue("Expected near 14800, got $newest", newest in 14_700..14_950)

        // Two-slice circular wrap append (40 samples) -> covers 11..19ms (samples 90..149 then 40 new samples)
        val extra = ShortArray(40) { (15_000 + it * 100).toShort() }
        buffer.appendPcm16(extra, 40, endTimelineMs = 19L)

        assertNull(buffer.sampleAtTimelineMs(8.0))
        buffer.sampleBatchAtTimelineMs(doubleArrayOf(12.0, 18.8), outSamples, outPresent, 2)
        assertTrue(outPresent[0])
        assertTrue(outPresent[1])
        assertTrue(outSamples[1] > outSamples[0])
    }

    @Test
    fun `reset without explicit sampleRate preserves current sampleRate and jump clears stale ring`() {
        val buffer = ScrubAudioBuffer(capacitySamples = 1_000)
        buffer.reset(trackId = "t4", sampleRate = 48_000)
        buffer.reset(trackId = "t5")
        assertEquals(48_000, buffer.sampleRate)

        val tenMs = ShortArray(480) { 1000 }
        buffer.appendPcm16(tenMs, 480, endTimelineMs = 100L)
        assertTrue(buffer.hasAudioNear(95L))

        // Jump forward by 5s -> stale 90..100ms audio must be purged so backward scan won't bridge old audio
        val jumpChunk = ShortArray(480) { 2000 }
        buffer.appendPcm16(jumpChunk, 480, endTimelineMs = 5_100L)
        assertNull(buffer.sampleAtTimelineMs(95.0))
        assertTrue(buffer.hasAudioNear(5_095L))
    }

    @Test
    fun `rhythm delay line compensates output latency and preserves setting on reset`() {
        val buffer = ScrubAudioBuffer(capacitySamples = 128)
        buffer.setOutputLatencyMs(200)
        val t0 = 1_000_000_000L
        val quiet = AudioRhythmSnapshot(energy = 0.10f, bassPulse = 0.05f)
        val loud = AudioRhythmSnapshot(energy = 0.90f, bassPulse = 0.85f)

        buffer.updateRhythm(quiet, nowNs = t0)
        buffer.updateRhythm(loud, nowNs = t0 + 180_000_000L)

        // At t0 + 250ms, delayed read targets t0 + 50ms -> still quiet!
        assertEquals(0.10f, buffer.currentAudioEnergy(t0 + 250_000_000L), 0.001f)
        // At t0 + 390ms, delayed read targets t0 + 190ms -> now loud!
        assertEquals(0.90f, buffer.currentAudioEnergy(t0 + 390_000_000L), 0.001f)
        assertEquals(0.85f, buffer.currentBeatPulse(t0 + 390_000_000L), 0.001f)

        // reset() drops stale delayed beats but keeps dynamic Bluetooth latency calibration
        buffer.reset(trackId = "next_track")
        assertEquals(200, buffer.outputLatencyMs)
        assertEquals(0.0f, buffer.currentAudioEnergy(t0 + 390_000_000L), 0.001f)

        // Zero-latency mode passes straight through
        buffer.setOutputLatencyMs(0)
        buffer.updateRhythm(loud, nowNs = t0 + 500_000_000L)
        assertEquals(0.90f, buffer.currentAudioEnergy(t0 + 500_000_000L), 0.001f)
    }
}
