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
import kotlin.math.sqrt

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

    private var bassLp: Float = 0f
    private var avgBassRms: Float = 0.05f
    private var smoothedEnergy: Float = 0f
    private var beatLevel: Float = 0f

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

    override fun onFlush() {
        bassLp = 0f
        smoothedEnergy = 0f
        beatLevel = 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val channels = activeChannels
        val bytesPerFrame = channels * 2
        val frameCount = remaining / bytesPerFrame
        if (frameCount > 0) {
            if (monoScratch.size < frameCount) {
                monoScratch = ShortArray(frameCount)
            }
            val src = if (inputBuffer.order() == ByteOrder.LITTLE_ENDIAN) {
                inputBuffer
            } else {
                inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            }
            var pos = inputBuffer.position()
            var sumSq = 0.0
            var bassSumSq = 0.0
            when (channels) {
                2 -> {
                    for (f in 0 until frameCount) {
                        val mono = (src.getShort(pos).toInt() + src.getShort(pos + 2).toInt()) shr 1
                        pos += 4
                        monoScratch[f] = mono.toShort()
                        val norm = mono * INV_32768
                        sumSq += norm * norm
                        bassLp += 0.06f * (norm - bassLp)
                        bassSumSq += bassLp * bassLp
                    }
                }
                1 -> {
                    for (f in 0 until frameCount) {
                        val mono = src.getShort(pos).toInt()
                        pos += 2
                        monoScratch[f] = mono.toShort()
                        val norm = mono * INV_32768
                        sumSq += norm * norm
                        bassLp += 0.06f * (norm - bassLp)
                        bassSumSq += bassLp * bassLp
                    }
                }
                else -> {
                    for (f in 0 until frameCount) {
                        var sum = 0
                        for (ch in 0 until channels) {
                            sum += src.getShort(pos).toInt()
                            pos += 2
                        }
                        val mono = sum / channels
                        monoScratch[f] = mono.toShort()
                        val norm = mono * INV_32768
                        sumSq += norm * norm
                        bassLp += 0.06f * (norm - bassLp)
                        bassSumSq += bassLp * bassLp
                    }
                }
            }
            val sr = activeSampleRate.get().coerceAtLeast(8_000)
            val endSamples = timelineSamples.addAndGet(frameCount.toLong())
            val endMs = (endSamples * 1000L) / sr
            scrubBuffer.appendPcm16(monoScratch, frameCount, endMs)

            val rms = sqrt(sumSq / frameCount).toFloat()
            val bassRms = sqrt(bassSumSq / frameCount).toFloat()
            val rawEnergy = (rms * 3.2f).coerceIn(0f, 1f)
            smoothedEnergy = smoothedEnergy * 0.72f + rawEnergy * 0.28f

            if (bassRms > avgBassRms * 1.28f && bassRms > 0.045f) {
                beatLevel = 1f
            } else {
                beatLevel *= 0.84f
            }
            avgBassRms = avgBassRms * 0.94f + bassRms * 0.06f
            scrubBuffer.updateAudioMetrics(smoothedEnergy, beatLevel)
        }

        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    private companion object {
        const val INV_32768 = 1f / 32768f
    }
}
