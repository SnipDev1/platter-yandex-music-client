package com.platter.music.playback

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Thread-safe circular PCM-16 mono buffer holding the most recent ~16 seconds of decoded song audio
 * so vinyl scrubbing plays real track audio forward and backward at variable speed.
 */
class ScrubAudioBuffer(
    private val capacitySamples: Int = DEFAULT_CAPACITY_SAMPLES,
) {
    private var ring: ShortArray? = null

    private fun ensureRing(): ShortArray =
        ring ?: ShortArray(capacitySamples).also { ring = it }

    @Volatile
    var sampleRate: Int = 44_100
        private set

    @Volatile
    var trackId: String? = null
        private set

    @Volatile
    var liveAudioEnergy: Float = 0f
        private set

    @Volatile
    var liveBeatPulse: Float = 0f
        private set

    @Volatile
    var liveRhythm: AudioRhythmSnapshot = AudioRhythmSnapshot.ZERO
        private set

    /** Dynamic output pipeline delay (e.g., Bluetooth A2DP ~190ms, wired ~20ms) for visualizer sync. */
    @Volatile
    var outputLatencyMs: Int = 0
        private set

    private val rhythmTimesNs = LongArray(RHYTHM_DELAY_SLOTS)
    private val rhythmSnapshots = Array(RHYTHM_DELAY_SLOTS) { AudioRhythmSnapshot.ZERO }
    private var rhythmWriteIdx: Int = 0
    private var rhythmCount: Int = 0

    fun setOutputLatencyMs(latencyMs: Int) {
        outputLatencyMs = latencyMs.coerceIn(0, MAX_OUTPUT_LATENCY_MS)
    }

    /** Gates heavy 512-pt FFT + tempo autocorrelation when full player visualizers aren't visible. */
    @Volatile
    var fullRhythmEnabled: Boolean = true

    /** Gates all PCM mono downmix + rhythm DSP when visualizers are occluded or settled behind overlays. */
    @Volatile
    var rhythmAnalysisEnabled: Boolean = true

    private var writeCursor: Int = 0
    private var validCount: Int = 0
    private var latestEndMs: Long = 0L

    @Synchronized
    fun clearRhythmDelay() {
        rhythmWriteIdx = 0
        rhythmCount = 0
        liveRhythm = AudioRhythmSnapshot.ZERO
        liveAudioEnergy = 0f
        liveBeatPulse = 0f
    }

    private fun lookupDelayedLocked(nowNs: Long): AudioRhythmSnapshot {
        val count = rhythmCount
        if (count <= 0) return liveRhythm
        val targetNs = nowNs - outputLatencyMs.toLong() * 1_000_000L
        var idx = rhythmWriteIdx - 1
        if (idx < 0) idx += RHYTHM_DELAY_SLOTS
        var oldest = AudioRhythmSnapshot.ZERO
        for (step in 0 until count) {
            val snap = rhythmSnapshots[idx]
            oldest = snap
            if (rhythmTimesNs[idx] <= targetNs) {
                return snap
            }
            idx--
            if (idx < 0) idx += RHYTHM_DELAY_SLOTS
        }
        return oldest
    }

    fun currentRhythm(nowNs: Long = System.nanoTime()): AudioRhythmSnapshot {
        if (outputLatencyMs <= 0) return liveRhythm
        return synchronized(this) { lookupDelayedLocked(nowNs) }
    }

    fun currentAudioEnergy(nowNs: Long = System.nanoTime()): Float =
        if (outputLatencyMs <= 0) liveAudioEnergy else currentRhythm(nowNs).energy.coerceIn(0f, 1f)

    fun currentBeatPulse(nowNs: Long = System.nanoTime()): Float {
        if (outputLatencyMs <= 0) return liveBeatPulse
        val snap = currentRhythm(nowNs)
        return maxOf(snap.bassPulse, snap.midPulse * 0.65f).coerceIn(0f, 1f)
    }

    fun updateRhythm(snapshot: AudioRhythmSnapshot, nowNs: Long = System.nanoTime()) {
        synchronized(this) {
            rhythmTimesNs[rhythmWriteIdx] = nowNs
            rhythmSnapshots[rhythmWriteIdx] = snapshot
            rhythmWriteIdx = (rhythmWriteIdx + 1) and RHYTHM_DELAY_MASK
            if (rhythmCount < RHYTHM_DELAY_SLOTS) rhythmCount++
        }
        // Keep live* fields immediately reflecting the newest decoded snapshot;
        // UI visualizers read latency-compensated values via currentRhythm()/currentAudioEnergy()/currentBeatPulse().
        liveRhythm = snapshot
        liveAudioEnergy = snapshot.energy.coerceIn(0f, 1f)
        liveBeatPulse = maxOf(snapshot.bassPulse, snapshot.midPulse * 0.65f).coerceIn(0f, 1f)
    }

    fun updateAudioMetrics(energy: Float, beat: Float) {
        val e = energy.coerceIn(0f, 1f)
        val b = beat.coerceIn(0f, 1f)
        if (e == 0f && b == 0f) {
            clearRhythmDelay()
            return
        }
        liveAudioEnergy = e
        liveBeatPulse = b
        liveRhythm = AudioRhythmSnapshot(
            energy = e,
            bassEnergy = e,
            bassPulse = b,
        )
    }

    @Synchronized
    fun reset(trackId: String?, sampleRate: Int = this.sampleRate) {
        this.trackId = trackId
        this.sampleRate = sampleRate.coerceAtLeast(8_000)
        this.writeCursor = 0
        this.validCount = 0
        this.latestEndMs = 0L
        this.liveAudioEnergy = 0f
        this.liveBeatPulse = 0f
        this.liveRhythm = AudioRhythmSnapshot.ZERO
        this.rhythmWriteIdx = 0
        this.rhythmCount = 0
    }

    @Synchronized
    fun appendPcm16(samples: ShortArray, count: Int, endTimelineMs: Long) {
        if (count <= 0) return
        val n = count.coerceAtMost(samples.size)
        if (n <= 0 || capacitySamples <= 0) return
        if (validCount > 0 && endTimelineMs >= 0L && latestEndMs > 0L) {
            val expectedStartMs = endTimelineMs - (n.toLong() * 1000L) / sampleRate.toLong()
            if (abs(expectedStartMs - latestEndMs) > 600L) {
                writeCursor = 0
                validCount = 0
            }
        }
        val buf = ensureRing()
        if (n >= capacitySamples) {
            val srcStart = n - capacitySamples
            System.arraycopy(samples, srcStart, buf, 0, capacitySamples)
            writeCursor = 0
            validCount = capacitySamples
        } else {
            val firstChunk = minOf(n, capacitySamples - writeCursor)
            System.arraycopy(samples, 0, buf, writeCursor, firstChunk)
            val remaining = n - firstChunk
            if (remaining > 0) {
                System.arraycopy(samples, firstChunk, buf, 0, remaining)
                writeCursor = remaining
            } else {
                writeCursor = (writeCursor + firstChunk).let { if (it >= capacitySamples) 0 else it }
            }
            validCount = (validCount + n).coerceAtMost(capacitySamples)
        }
        if (endTimelineMs >= 0L) {
            latestEndMs = endTimelineMs
        }
    }

    @Synchronized
    fun hasAudioNear(positionMs: Long): Boolean {
        if (validCount <= 64) return false
        val bufferedDurationMs = (validCount * 1000L) / sampleRate
        val startMs = (latestEndMs - bufferedDurationMs).coerceAtLeast(0L)
        return positionMs in startMs..latestEndMs
    }

    /**
     * Returns linearly interpolated mono PCM sample at [positionMs] if covered by the ring buffer,
     * or `null` when scrubbing outside the buffered window.
     */
    @Synchronized
    fun sampleAtTimelineMs(positionMs: Double): Short? {
        val buf = ring ?: return null
        if (validCount < 2) return null
        val samplesBackFloat = (latestEndMs.toDouble() - positionMs) * sampleRate.toDouble() / 1000.0
        if (samplesBackFloat < 0.0 || samplesBackFloat >= (validCount - 1).toDouble()) {
            return null
        }

        // Offset relative to writeCursor (writeCursor points 1 past newest sample, i.e., latestEndMs).
        val idxNewerOffset = floor(samplesBackFloat).toInt()
        val fracFromNewer = samplesBackFloat - idxNewerOffset
        val posNewer = ((writeCursor - 1 - idxNewerOffset) % capacitySamples + capacitySamples) % capacitySamples
        val posOlder = ((writeCursor - 2 - idxNewerOffset) % capacitySamples + capacitySamples) % capacitySamples

        val sNewer = buf[posNewer].toDouble()
        val sOlder = buf[posOlder].toDouble()
        val interp = sNewer * (1.0 - fracFromNewer) + sOlder * fracFromNewer
        return interp.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }

    /**
     * Batch-samples interpolated PCM values for [count] timeline positions under a single lock acquisition.
     */
    @Synchronized
    fun sampleBatchAtTimelineMs(
        positionsMs: DoubleArray,
        outSamples: ShortArray,
        outPresent: BooleanArray,
        count: Int,
    ) {
        val n = count.coerceAtMost(minOf(positionsMs.size, outSamples.size, outPresent.size))
        val buf = ring
        if (buf == null || validCount < 2) {
            for (i in 0 until n) outPresent[i] = false
            return
        }
        val maxBack = (validCount - 1).toDouble()
        val srPerMs = sampleRate.toDouble() / 1000.0
        for (i in 0 until n) {
            val samplesBackFloat = (latestEndMs.toDouble() - positionsMs[i]) * srPerMs
            if (samplesBackFloat < 0.0 || samplesBackFloat >= maxBack) {
                outPresent[i] = false
                continue
            }
            val idxNewerOffset = floor(samplesBackFloat).toInt()
            val fracFromNewer = samplesBackFloat - idxNewerOffset
            val posNewer = ((writeCursor - 1 - idxNewerOffset) % capacitySamples + capacitySamples) % capacitySamples
            val posOlder = ((writeCursor - 2 - idxNewerOffset) % capacitySamples + capacitySamples) % capacitySamples
            val sNewer = buf[posNewer].toDouble()
            val sOlder = buf[posOlder].toDouble()
            val interp = sNewer * (1.0 - fracFromNewer) + sOlder * fracFromNewer
            outSamples[i] = interp.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            outPresent[i] = true
        }
    }

    companion object {
        const val DEFAULT_CAPACITY_SAMPLES = 44_100 * 16
        const val MAX_OUTPUT_LATENCY_MS = 600
        private const val RHYTHM_DELAY_SLOTS = 64
        private const val RHYTHM_DELAY_MASK = RHYTHM_DELAY_SLOTS - 1
    }
}
