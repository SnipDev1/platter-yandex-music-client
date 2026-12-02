package com.platter.music.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Pass-through ExoPlayer AudioProcessor that taps decoded PCM-16 frames into [ScrubAudioBuffer]
 * using a lock-free sample-accurate timeline cursor safe to call from ExoPlayer's audio thread.
 */
@OptIn(UnstableApi::class)
class ScrubAudioBufferProcessor(
    private val scrubBuffer: ScrubAudioBuffer,
) : BaseAudioProcessor() {

    private val activeSampleRate = AtomicInteger(44_100)
    private var activeChannels = 2
    private val timelineSamples = AtomicLong(0L)
    private var monoScratch = ShortArray(2048)

    fun syncTimelineMs(positionMs: Long) {
        val sr = activeSampleRate.get().coerceAtLeast(8_000)
        timelineSamples.set((positionMs.coerceAtLeast(0L) * sr) / 1000L)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        val prevSr = activeSampleRate.getAndSet(sr)
        activeChannels = inputAudioFormat.channelCount.coerceAtLeast(1)
        if (prevSr != sr) {
            val currentMs = (timelineSamples.get() * 1000L) / prevSr.coerceAtLeast(8_000)
            timelineSamples.set((currentMs * sr) / 1000L)
            scrubBuffer.reset(scrubBuffer.trackId, sr)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val bytesPerFrame = activeChannels * 2
        val frameCount = remaining / bytesPerFrame
        if (frameCount > 0) {
            if (monoScratch.size < frameCount) {
                monoScratch = ShortArray(frameCount)
            }
            val ro = inputBuffer.asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN)
            for (f in 0 until frameCount) {
                var sum = 0
                for (ch in 0 until activeChannels) {
                    sum += ro.short.toInt()
                }
                monoScratch[f] = (sum / activeChannels).toShort()
            }
            val sr = activeSampleRate.get().coerceAtLeast(8_000)
            val endSamples = timelineSamples.addAndGet(frameCount.toLong())
            val endMs = (endSamples * 1000L) / sr
            scrubBuffer.appendPcm16(monoScratch, frameCount, endMs)
        }

        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }
}
