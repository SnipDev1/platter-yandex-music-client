package com.platter.music.platform

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import com.platter.music.domain.model.LrcLine
import dev.ffmpegkit.whisper.Whisper
import dev.ffmpegkit.whisper.WhisperConfig
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class AndroidWhisperTranscriber(
    private val context: Context,
) : WhisperTranscriber {
    override val isSupported: Boolean
        get() = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }

    override suspend fun transcribeToLrc(
        audioSource: WhisperAudioSource,
        modelFile: File,
        onProgress: (Int) -> Unit,
    ): List<LrcLine> = withContext(Dispatchers.IO) {
        if (!isSupported) {
            error("Whisper requires an arm64-v8a device")
        }
        val wavFile = File(context.cacheDir, "whisper_${System.nanoTime()}.wav")
        try {
            onProgress(5)
            decodeToWav16kMono(audioSource, wavFile) { pct ->
                onProgress(5 + (pct * 0.25f).roundToInt().coerceIn(0, 25))
            }
            currentCoroutineContext().ensureActive()
            onProgress(35)
            val model = try {
                Whisper.loadModel(context, modelFile.absolutePath)
            } catch (e: UnsatisfiedLinkError) {
                throw IllegalStateException("Whisper native library unavailable on this ABI", e)
            }
            try {
                val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
                val result = Whisper.transcribe(
                    model,
                    wavFile.absolutePath,
                    WhisperConfig(
                        language = "auto",
                        translate = false,
                        threads = threads,
                        printTimestamps = true,
                    ),
                )
                onProgress(95)
                val lines = result.segments.mapNotNull { seg ->
                    val txt = seg.text.trim()
                    if (txt.isEmpty()) null else LrcLine(timeMs = seg.startMs.coerceAtLeast(0L), text = txt)
                }
                if (lines.isNotEmpty()) {
                    lines
                } else {
                    result.text.trim().takeIf { it.isNotEmpty() }
                        ?.let { listOf(LrcLine(timeMs = 0L, text = it)) }
                        .orEmpty()
                }
            } finally {
                runCatching { Whisper.releaseModel(model) }
            }
        } finally {
            runCatching { wavFile.delete() }
        }
    }

    private suspend fun decodeToWav16kMono(
        audioSource: WhisperAudioSource,
        outWav: File,
        onDecodeProgress: (Int) -> Unit,
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var totalSamplesWritten = 0L
        var lastProgressPct = -1
        try {
            when (audioSource) {
                is WhisperAudioSource.LocalFile -> extractor.setDataSource(audioSource.file.absolutePath)
                is WhisperAudioSource.ContentUri -> extractor.setDataSource(context, Uri.parse(audioSource.uriString), null)
            }
            val audioTrackIdx = (0 until extractor.trackCount).firstOrNull { idx ->
                extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("No audio track found in media")
            extractor.selectTrack(audioTrackIdx)
            val format = extractor.getTrackFormat(audioTrackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: error("Missing audio MIME type")
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L)
            } else {
                0L
            }
            var srcSampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
            } else {
                44_100
            }
            var srcChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }

            codec = MediaCodec.createDecoderByType(mime).also {
                it.configure(format, null, null, 0)
                it.start()
            }

            val bufInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var srcPos = 0.0
            val pcmOutBuf = ByteArray(16_384)
            var pcmOutLen = 0

            BufferedOutputStream(FileOutputStream(outWav), 64 * 1024).use { out ->
                out.write(ByteArray(44)) // placeholder WAV header
                while (!outputDone && totalSamplesWritten < MAX_SAMPLES_16K) {
                    currentCoroutineContext().ensureActive()
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                                if (durationUs > 0L) {
                                    val pct = ((pts * 100L) / durationUs).toInt().coerceIn(0, 99)
                                    if (pct != lastProgressPct) {
                                        lastProgressPct = pct
                                        onDecodeProgress(pct)
                                    }
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufInfo, 10_000L)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufInfo.size > 0) {
                                outBuf.position(bufInfo.offset)
                                outBuf.limit(bufInfo.offset + bufInfo.size)
                                val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                val totalShorts = shortBuf.remaining()
                                val frameCount = totalShorts / srcChannels
                                if (frameCount > 0) {
                                    val mono = ShortArray(frameCount)
                                    if (srcChannels == 1) {
                                        shortBuf.get(mono)
                                    } else {
                                        for (f in 0 until frameCount) {
                                            var sum = 0
                                            for (c in 0 until srcChannels) {
                                                sum += shortBuf.get().toInt()
                                            }
                                            mono[f] = (sum / srcChannels).toShort()
                                        }
                                    }
                                    val step = srcSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
                                    while (srcPos < frameCount - 1 && totalSamplesWritten < MAX_SAMPLES_16K) {
                                        val i0 = srcPos.toInt()
                                        val frac = srcPos - i0
                                        val s0 = mono[i0].toDouble()
                                        val s1 = mono[i0 + 1].toDouble()
                                        val sample = (s0 + (s1 - s0) * frac).roundToInt()
                                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                            .toShort()
                                        pcmOutBuf[pcmOutLen++] = (sample.toInt() and 0xFF).toByte()
                                        pcmOutBuf[pcmOutLen++] = ((sample.toInt() ushr 8) and 0xFF).toByte()
                                        if (pcmOutLen >= pcmOutBuf.size) {
                                            out.write(pcmOutBuf, 0, pcmOutLen)
                                            pcmOutLen = 0
                                        }
                                        totalSamplesWritten++
                                        srcPos += step
                                    }
                                    srcPos -= frameCount
                                    if (srcPos < 0.0) srcPos = 0.0
                                }
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
                if (pcmOutLen > 0) {
                    out.write(pcmOutBuf, 0, pcmOutLen)
                }
                out.flush()
            }
            if (totalSamplesWritten == 0L) error("Decoded audio is empty")
            writeWavHeader(outWav, totalSamplesWritten * 2L)
            onDecodeProgress(100)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun writeWavHeader(file: File, pcmDataBytes: Long) {
        val totalDataLen = pcmDataBytes + 36L
        val byteRate = TARGET_SAMPLE_RATE.toLong() * 2L
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put('R'.code.toByte()); put('I'.code.toByte()); put('F'.code.toByte()); put('F'.code.toByte())
            putInt(totalDataLen.toInt())
            put('W'.code.toByte()); put('A'.code.toByte()); put('V'.code.toByte()); put('E'.code.toByte())
            put('f'.code.toByte()); put('m'.code.toByte()); put('t'.code.toByte()); put(' '.code.toByte())
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // mono
            putInt(TARGET_SAMPLE_RATE)
            putInt(byteRate.toInt())
            putShort(2) // block align
            putShort(16) // bits per sample
            put('d'.code.toByte()); put('a'.code.toByte()); put('t'.code.toByte()); put('a'.code.toByte())
            putInt(pcmDataBytes.toInt())
        }.array()
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }

    companion object {
        private const val TARGET_SAMPLE_RATE = 16_000
        private const val MAX_SAMPLES_16K = 12L * 60L * TARGET_SAMPLE_RATE.toLong()
    }
}
