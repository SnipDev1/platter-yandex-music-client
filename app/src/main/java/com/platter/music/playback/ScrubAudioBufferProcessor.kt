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
import kotlin.math.roundToInt

/**
 * Pass-through ExoPlayer AudioProcessor that taps decoded PCM frames into [ScrubAudioBuffer]
 * using a lock-free sample-accurate timeline cursor safe to call from ExoPlayer's audio thread.
 */
@OptIn(UnstableApi::class)
class ScrubAudioBufferProcessor(
    private val scrubBuffer: ScrubAudioBuffer,
    private val isAppInForeground: () -> Boolean = { true },
) : BaseAudioProcessor() {

    private val activeSampleRate = AtomicInteger(44_100)
    private var activeChannels = 2
    private var activeEncoding = C.ENCODING_PCM_16BIT
    private var activeBytesPerSample = 2
    private val timelineSamples = AtomicLong(0L)
    private var monoScratch = ShortArray(2048)

    private val rhythmAnalyzer = AudioRhythmAnalyzer()

    fun syncTimelineMs(positionMs: Long) {
        val sr = activeSampleRate.get().coerceAtLeast(8_000)
        timelineSamples.set((positionMs.coerceAtLeast(0L) * sr) / 1000L)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val bytesPerSample = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_8BIT -> 1
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 2
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 4
            else -> return AudioProcessor.AudioFormat.NOT_SET
        }
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        val prevSr = activeSampleRate.getAndSet(sr)
        activeChannels = inputAudioFormat.channelCount.coerceAtLeast(1)
        activeEncoding = inputAudioFormat.encoding
        activeBytesPerSample = bytesPerSample
        if (prevSr != sr || scrubBuffer.sampleRate != sr) {
            val currentMs = (timelineSamples.get() * 1000L) / prevSr.coerceAtLeast(8_000)
            timelineSamples.set((currentMs * sr) / 1000L)
            rhythmAnalyzer.reset(sr)
            scrubBuffer.reset(scrubBuffer.trackId, sr)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        rhythmAnalyzer.reset(activeSampleRate.get())
        scrubBuffer.updateRhythm(AudioRhythmSnapshot.ZERO)
    }

    private fun readNormalizedSample(src: ByteBuffer, offset: Int, encoding: Int): Float = when (encoding) {
        C.ENCODING_PCM_8BIT -> ((src.get(offset).toInt() and 0xFF) - 128) * INV_128
        C.ENCODING_PCM_16BIT -> src.getShort(offset).toFloat() * INV_32768
        C.ENCODING_PCM_16BIT_BIG_ENDIAN -> {
            val b0 = src.get(offset).toInt()
            val b1 = src.get(offset + 1).toInt() and 0xFF
            ((b0 shl 8) or b1).toFloat() * INV_32768
        }
        C.ENCODING_PCM_24BIT -> {
            val b0 = src.get(offset).toInt() and 0xFF
            val b1 = src.get(offset + 1).toInt() and 0xFF
            val b2 = src.get(offset + 2).toInt()
            ((b2 shl 16) or (b1 shl 8) or b0).toFloat() * INV_24BIT
        }
        C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
            val b0 = src.get(offset).toInt()
            val b1 = src.get(offset + 1).toInt() and 0xFF
            val b2 = src.get(offset + 2).toInt() and 0xFF
            ((b0 shl 16) or (b1 shl 8) or b2).toFloat() * INV_24BIT
        }
        C.ENCODING_PCM_32BIT -> src.getInt(offset).toFloat() * INV_32BIT
        C.ENCODING_PCM_32BIT_BIG_ENDIAN -> {
            val b0 = src.get(offset).toInt()
            val b1 = src.get(offset + 1).toInt() and 0xFF
            val b2 = src.get(offset + 2).toInt() and 0xFF
            val b3 = src.get(offset + 3).toInt() and 0xFF
            ((b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3).toFloat() * INV_32BIT
        }
        C.ENCODING_PCM_FLOAT -> src.getFloat(offset).coerceIn(-1f, 1f)
        else -> 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val channels = activeChannels
        val encoding = activeEncoding
        val bps = activeBytesPerSample
        val bytesPerFrame = channels * bps
        val frameCount = remaining / bytesPerFrame
        if (frameCount > 0) {
            val sr = activeSampleRate.get().coerceAtLeast(8_000)
            val endSamples = timelineSamples.addAndGet(frameCount.toLong())
            if (isAppInForeground() && scrubBuffer.rhythmAnalysisEnabled) {
                if (monoScratch.size < frameCount) {
                    monoScratch = ShortArray(frameCount)
                }
                val src = if (inputBuffer.order() == ByteOrder.LITTLE_ENDIAN) {
                    inputBuffer
                } else {
                    inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                }
                var pos = inputBuffer.position()
                if (encoding == C.ENCODING_PCM_16BIT && channels == 2) {
                    for (f in 0 until frameCount) {
                        val mono = (src.getShort(pos).toInt() + src.getShort(pos + 2).toInt()) shr 1
                        pos += 4
                        monoScratch[f] = mono.toShort()
                    }
                } else if (encoding == C.ENCODING_PCM_16BIT && channels == 1) {
                    for (f in 0 until frameCount) {
                        val mono = src.getShort(pos).toInt()
                        pos += 2
                        monoScratch[f] = mono.toShort()
                    }
                } else {
                    val invChannels = 1f / channels.toFloat()
                    for (f in 0 until frameCount) {
                        var sum = 0f
                        for (ch in 0 until channels) {
                            sum += readNormalizedSample(src, pos, encoding)
                            pos += bps
                        }
                        val norm = (sum * invChannels).coerceIn(-1f, 1f)
                        monoScratch[f] = (norm * 32767f).roundToInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()
                    }
                }
                val endMs = (endSamples * 1000L) / sr
                scrubBuffer.appendPcm16(monoScratch, frameCount, endMs)
                val rhythm = rhythmAnalyzer.analyzePcm16(
                    mono = monoScratch,
                    count = frameCount,
                    sampleRate = sr,
                    fullSpectrumAndTempo = scrubBuffer.fullRhythmEnabled,
                )
                scrubBuffer.updateRhythm(rhythm)
            }
        }

        val out = replaceOutputBuffer(remaining)
        out.put(inputBuffer)
        out.flip()
    }

    private companion object {
        const val INV_128 = 1f / 128f
        const val INV_32768 = 1f / 32768f
        const val INV_24BIT = 1f / 8_388_608f
        const val INV_32BIT = 1f / 2_147_483_648f
    }
}
