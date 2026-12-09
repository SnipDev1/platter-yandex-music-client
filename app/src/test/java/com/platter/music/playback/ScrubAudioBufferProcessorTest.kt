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
}
