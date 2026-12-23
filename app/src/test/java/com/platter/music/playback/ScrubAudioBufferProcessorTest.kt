package com.platter.music.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class)
class ScrubAudioBufferProcessorTest {

    @Test
    fun `onFlush resets live energy and beat metrics to zero after playback frames`() {
        val scrubBuffer = ScrubAudioBuffer()
        scrubBuffer.reset("track_1", 44_100)
        val processor = ScrubAudioBufferProcessor(scrubBuffer)
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val frameCount = 2048
        val pcm = ByteBuffer.allocateDirect(frameCount * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frameCount) {
            val sample = if (i % 40 < 20) 24_000 else -24_000
            pcm.putShort(sample.toShort())
            pcm.putShort(sample.toShort())
        }
        pcm.flip()

        processor.queueInput(pcm)
        assertTrue(scrubBuffer.liveAudioEnergy > 0f)

        processor.flush()
        assertEquals(0f, scrubBuffer.liveAudioEnergy, 0.0001f)
        assertEquals(0f, scrubBuffer.liveBeatPulse, 0.0001f)
    }

    @Test
    fun `float, big-endian 24bit, and 8bit PCM encodings stay active and populate spectrum and energy`() {
        val encodings = listOf(
            C.ENCODING_PCM_FLOAT to 8,
            C.ENCODING_PCM_24BIT_BIG_ENDIAN to 6,
            C.ENCODING_PCM_8BIT to 2,
        )
        for ((encoding, bytesPerFrame) in encodings) {
            val scrubBuffer = ScrubAudioBuffer()
            scrubBuffer.fullRhythmEnabled = true
            scrubBuffer.reset("track_enc_$encoding", 44_100)
            val processor = ScrubAudioBufferProcessor(scrubBuffer)
            val configured = processor.configure(AudioProcessor.AudioFormat(44_100, 2, encoding))
            assertEquals(encoding, configured.encoding)
            assertTrue("Processor must remain active for encoding=$encoding", processor.isActive)
            processor.flush()

            val frameCount = 2048
            val pcm = ByteBuffer.allocateDirect(frameCount * bytesPerFrame).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frameCount) {
                val v = if (i % 40 < 20) 0.72f else -0.72f
                repeat(2) {
                    when (encoding) {
                        C.ENCODING_PCM_FLOAT -> pcm.putFloat(v)
                        C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
                            val s24 = (v * 8_388_607f).toInt()
                            pcm.put(((s24 ushr 16) and 0xFF).toByte())
                            pcm.put(((s24 ushr 8) and 0xFF).toByte())
                            pcm.put((s24 and 0xFF).toByte())
                        }
                        C.ENCODING_PCM_8BIT -> pcm.put(((128 + (v * 120f).toInt()).coerceIn(0, 255)).toByte())
                    }
                }
            }
            pcm.flip()

            processor.queueInput(pcm)
            assertTrue("Expected positive energy for encoding=$encoding", scrubBuffer.liveAudioEnergy > 0.05f)
            assertTrue("Expected active spectrum bins for encoding=$encoding", scrubBuffer.liveRhythm.spectrum.any { it > 0.02f })
        }
    }

    @Test
    fun `rhythmAnalysisEnabled false skips rhythm DSP while passing PCM through untouched`() {
        val scrubBuffer = ScrubAudioBuffer()
        scrubBuffer.reset("track_skip", 44_100)
        scrubBuffer.rhythmAnalysisEnabled = false
        val processor = ScrubAudioBufferProcessor(scrubBuffer)
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()

        val frameCount = 1024
        val pcm = ByteBuffer.allocateDirect(frameCount * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frameCount) {
            val sample = if (i % 32 < 16) 20_000 else -20_000
            pcm.putShort(sample.toShort())
            pcm.putShort(sample.toShort())
        }
        pcm.flip()
        val expectedBytes = pcm.remaining()

        processor.queueInput(pcm)
        val out = processor.output
        assertEquals(expectedBytes, out.remaining())
        assertEquals(0f, scrubBuffer.liveAudioEnergy, 0.0001f)
        assertEquals(0f, scrubBuffer.liveBeatPulse, 0.0001f)
    }
}
