package com.platter.music.playback

import com.platter.music.platform.VinylAudioOutput
import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread
import kotlin.math.roundToInt

class DesktopVinylAudioOutput : VinylAudioOutput {
    private var crackleToken: AtomicBoolean? = null
    private var crackleLine: SourceDataLine? = null
    private var crackleThread: Thread? = null

    private fun openMonoLine(sampleRate: Int, bufferBytes: Int? = null): SourceDataLine? {
        var line: SourceDataLine? = null
        return runCatching {
            val format = AudioFormat(
                sampleRate.toFloat(),
                16,
                1,
                true,
                false,
            )
            val info = DataLine.Info(SourceDataLine::class.java, format)
            val resolved = if (AudioSystem.isLineSupported(info)) {
                AudioSystem.getLine(info) as SourceDataLine
            } else {
                AudioSystem.getMixerInfo().asSequence()
                    .mapNotNull { mixerInfo ->
                        runCatching {
                            val mixer = AudioSystem.getMixer(mixerInfo)
                            if (mixer.isLineSupported(info)) mixer.getLine(info) as? SourceDataLine else null
                        }.getOrNull()
                    }
                    .firstOrNull()
            } ?: return@runCatching null
            line = resolved
            if (bufferBytes != null) {
                resolved.open(format, bufferBytes)
            } else {
                resolved.open(format)
            }
            resolved.start()
            resolved
        }.onFailure {
            runCatching { line?.close() }
        }.getOrNull()
    }

    private fun shortsToScaledLittleEndianBytes(
        samples: ShortArray,
        count: Int,
        gain: Float,
        dest: ByteArray = ByteArray(count * 2),
    ): ByteArray {
        val g = gain.coerceIn(0f, 1.5f)
        for (i in 0 until count) {
            val s = (samples[i] * g).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            val bIdx = i * 2
            dest[bIdx] = (s and 0xFF).toByte()
            dest[bIdx + 1] = ((s ushr 8) and 0xFF).toByte()
        }
        return dest
    }

    override fun playOneShot(samples: ShortArray, sampleRate: Int, gain: Float) {
        val line = openMonoLine(sampleRate) ?: return
        runCatching {
            val bytes = shortsToScaledLittleEndianBytes(samples, samples.size, gain)
            line.write(bytes, 0, bytes.size)
            line.drain()
        }
        runCatching {
            line.stop()
            line.close()
        }
    }

    @Synchronized
    override fun startCrackleLoop(samples: ShortArray, sampleRate: Int, volume: Float) {
        if (crackleToken?.get() == true) return
        val bytes = shortsToScaledLittleEndianBytes(samples, samples.size, volume)
        val line = openMonoLine(sampleRate, bufferBytes = (sampleRate / 4) * 2) ?: return
        val token = AtomicBoolean(true)
        crackleToken = token
        crackleLine = line
        crackleThread = thread(isDaemon = true, name = "PlatterVinylCrackle") {
            val chunkBytes = 4096
            var offset = 0
            runCatching {
                while (token.get()) {
                    val toWrite = minOf(chunkBytes, bytes.size - offset)
                    if (toWrite > 0) {
                        var written = 0
                        while (written < toWrite && token.get()) {
                            val w = line.write(bytes, offset + written, toWrite - written)
                            if (w <= 0) break
                            written += w
                        }
                        offset += toWrite
                    }
                    if (offset >= bytes.size) {
                        offset = 0
                    }
                }
            }
            runCatching {
                line.stop()
                line.flush()
                line.close()
            }
        }
    }

    @Synchronized
    override fun stopCrackleLoop() {
        crackleToken?.set(false)
        crackleToken = null
        crackleLine?.let { line ->
            runCatching { line.stop() }
            runCatching { line.flush() }
            runCatching { line.close() }
        }
        crackleLine = null
        crackleThread?.let { t ->
            runCatching { t.join(80L) }
        }
        crackleThread = null
    }

    override fun openScrubStream(sampleRate: Int): VinylAudioOutput.ScrubStream? {
        // ~40ms mono PCM-16 buffer for crisp low-latency scrubbing across ALSA/PipeWire/WASAPI
        val rawBufBytes = ((sampleRate * 2) / 25).coerceAtLeast(2048)
        val alignedBufBytes = rawBufBytes - (rawBufBytes % 2)
        val line = openMonoLine(sampleRate, bufferBytes = alignedBufBytes) ?: return null
        var scratch = ByteArray(1024)

        return object : VinylAudioOutput.ScrubStream {
            override fun writePcm16(samples: ShortArray, count: Int) {
                if (count <= 0) return
                val needed = count * 2
                if (scratch.size < needed) {
                    scratch = ByteArray(needed)
                }
                shortsToScaledLittleEndianBytes(samples, count, 1.0f, scratch)
                runCatching {
                    var written = 0
                    while (written < needed) {
                        val w = line.write(scratch, written, needed - written)
                        if (w <= 0) break
                        written += w
                    }
                }
            }

            override fun close() {
                runCatching {
                    line.stop()
                    line.flush()
                    line.close()
                }
            }
        }
    }
}
