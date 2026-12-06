package com.platter.music.playback

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Thread-safe circular PCM-16 mono buffer holding the most recent ~16 seconds of decoded song audio
 * so vinyl scrubbing plays real track audio forward and backward at variable speed.
 */
class ScrubAudioBuffer(
    private val capacitySamples: Int = DEFAULT_CAPACITY_SAMPLES,
) {
    private val ring = ShortArray(capacitySamples)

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

    private var writeCursor: Int = 0
    private var validCount: Int = 0
    private var latestEndMs: Long = 0L

    fun updateAudioMetrics(energy: Float, beat: Float) {
        liveAudioEnergy = energy.coerceIn(0f, 1f)
        liveBeatPulse = beat.coerceIn(0f, 1f)
    }

    @Synchronized
    fun reset(trackId: String?, sampleRate: Int = 44_100) {
        this.trackId = trackId
        this.sampleRate = sampleRate.coerceAtLeast(8_000)
        this.writeCursor = 0
        this.validCount = 0
        this.latestEndMs = 0L
        this.liveAudioEnergy = 0f
        this.liveBeatPulse = 0f
    }

    @Synchronized
    fun appendPcm16(samples: ShortArray, count: Int, endTimelineMs: Long) {
        if (count <= 0) return
        val n = count.coerceAtMost(samples.size)
        for (i in 0 until n) {
            ring[writeCursor] = samples[i]
            writeCursor = (writeCursor + 1) % capacitySamples
        }
        validCount = (validCount + n).coerceAtMost(capacitySamples)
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

        val sNewer = ring[posNewer].toDouble()
        val sOlder = ring[posOlder].toDouble()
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
        if (validCount < 2) {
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
            val sNewer = ring[posNewer].toDouble()
            val sOlder = ring[posOlder].toDouble()
            val interp = sNewer * (1.0 - fracFromNewer) + sOlder * fracFromNewer
            outSamples[i] = interp.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            outPresent[i] = true
        }
    }

    companion object {
        const val DEFAULT_CAPACITY_SAMPLES = 44_100 * 16
    }
}
