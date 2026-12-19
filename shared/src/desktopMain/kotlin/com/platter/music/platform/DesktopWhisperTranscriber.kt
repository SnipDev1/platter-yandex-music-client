package com.platter.music.platform

import com.platter.music.domain.model.LrcLine
import io.github.givimad.whisperjni.WhisperFullParams
import io.github.givimad.whisperjni.WhisperJNI
import java.io.File
import java.nio.ByteOrder
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avcodec.AVPacket
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avutil.AVChannelLayout
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avformat
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.ffmpeg.global.swresample
import org.bytedeco.ffmpeg.swresample.SwrContext
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.PointerPointer

class DesktopWhisperTranscriber : WhisperTranscriber {
    override val isSupported: Boolean = true

    override suspend fun transcribeToLrc(
        audioSource: WhisperAudioSource,
        modelFile: File,
        onProgress: (Int) -> Unit,
    ): List<LrcLine> = withContext(Dispatchers.IO) {
        val file = when (audioSource) {
            is WhisperAudioSource.LocalFile -> audioSource.file
            is WhisperAudioSource.ContentUri -> error("ContentUri is not supported on Desktop")
        }
        onProgress(5)
        val samples = decodeFileToFloat16kMono(file) { pct ->
            onProgress(5 + (pct * 0.25f).roundToInt().coerceIn(0, 25))
        }
        if (samples.isEmpty()) error("Decoded audio is empty")
        currentCoroutineContext().ensureActive()
        onProgress(35)
        ensureLibraryLoaded()
        val whisper = WhisperJNI()
        val ctx = whisper.init(modelFile.toPath())
            ?: error("Failed to initialize Whisper model")
        try {
            val params = WhisperFullParams().apply {
                language = "auto"
                translate = false
                printTimestamps = false
                printProgress = false
                printRealtime = false
                nThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
            }
            val rc = whisper.full(ctx, params, samples, samples.size)
            if (rc != 0) error("Whisper transcription failed (code $rc)")
            onProgress(95)
            val count = whisper.fullNSegments(ctx)
            val out = ArrayList<LrcLine>(count)
            for (i in 0 until count) {
                val startMs = (whisper.fullGetSegmentTimestamp0(ctx, i) * 10L).coerceAtLeast(0L)
                val text = whisper.fullGetSegmentText(ctx, i)?.trim().orEmpty()
                if (text.isNotEmpty()) {
                    out += LrcLine(timeMs = startMs, text = text)
                }
            }
            out
        } finally {
            runCatching { whisper.free(ctx) }
        }
    }

    private suspend fun decodeFileToFloat16kMono(
        file: File,
        onDecodeProgress: (Int) -> Unit,
    ): FloatArray {
        var fmtCtx: AVFormatContext? = null
        var codecCtx: AVCodecContext? = null
        var swrCtx: SwrContext? = null
        var packet: AVPacket? = null
        var frame: AVFrame? = null
        var outBuf: BytePointer? = null
        var outPtrArray: PointerPointer<BytePointer>? = null
        val outLayout = AVChannelLayout()
        var outBufSamples = 0
        try {
            fmtCtx = AVFormatContext(null)
            if (avformat.avformat_open_input(fmtCtx, file.absolutePath, null, null as AVDictionary?) < 0) {
                fmtCtx = null
                error("Unable to open audio file for transcription")
            }
            if (avformat.avformat_find_stream_info(fmtCtx, null as PointerPointer<*>?) < 0) {
                error("Unable to probe audio stream")
            }
            val streamIdx = avformat.av_find_best_stream(
                fmtCtx,
                avutil.AVMEDIA_TYPE_AUDIO,
                -1,
                -1,
                null as org.bytedeco.ffmpeg.avcodec.AVCodec?,
                0,
            )
            if (streamIdx < 0) error("No audio stream found")
            val stream = fmtCtx.streams(streamIdx)
            val codecPar = stream.codecpar()
            val codec = avcodec.avcodec_find_decoder(codecPar.codec_id())
                ?: error("Unsupported audio codec")
            codecCtx = avcodec.avcodec_alloc_context3(codec)
                ?: error("Failed to allocate codec context")
            if (avcodec.avcodec_parameters_to_context(codecCtx, codecPar) < 0) {
                error("Failed to copy codec parameters")
            }
            if (avcodec.avcodec_open2(codecCtx, codec, null as PointerPointer<*>?) < 0) {
                error("Failed to open audio codec")
            }
            avutil.av_channel_layout_default(outLayout, 1)
            swrCtx = SwrContext(null)
            val swrRes = swresample.swr_alloc_set_opts2(
                swrCtx,
                outLayout,
                avutil.AV_SAMPLE_FMT_FLT,
                TARGET_SAMPLE_RATE,
                codecCtx.ch_layout(),
                codecCtx.sample_fmt(),
                codecCtx.sample_rate().coerceAtLeast(8_000),
                0,
                null,
            )
            if (swrRes < 0 || swresample.swr_init(swrCtx) < 0) {
                error("Failed to initialize SwrContext")
            }
            val totalDurUs = fmtCtx.duration().takeIf { it > 0L } ?: 0L
            var capacity = (if (totalDurUs > 0L) {
                ((totalDurUs * TARGET_SAMPLE_RATE) / 1_000_000L).coerceIn(16_000L, MAX_SAMPLES_16K.toLong()).toInt()
            } else {
                TARGET_SAMPLE_RATE * 180
            })
            var result = FloatArray(capacity)
            var len = 0
            packet = avcodec.av_packet_alloc()
            frame = avutil.av_frame_alloc()
            var lastPct = -1

            fun appendResampled(maxOut: Int) {
                if (maxOut <= 0 || len >= MAX_SAMPLES_16K) return
                if (outBuf == null || maxOut > outBufSamples) {
                    outBuf?.close()
                    outBufSamples = maxOf(maxOut, 4096)
                    outBuf = BytePointer(outBufSamples.toLong() * 4L)
                    if (outPtrArray == null) {
                        outPtrArray = PointerPointer<BytePointer>(1)
                    }
                    outPtrArray!!.put(0, outBuf)
                }
                val converted = swresample.swr_convert(
                    swrCtx,
                    outPtrArray,
                    outBufSamples,
                    frame!!.data(),
                    frame!!.nb_samples(),
                )
                if (converted <= 0) return
                val toCopy = minOf(converted, MAX_SAMPLES_16K - len)
                if (len + toCopy > result.size) {
                    val nextCap = minOf(MAX_SAMPLES_16K, maxOf(result.size * 2, len + toCopy))
                    result = result.copyOf(nextCap)
                }
                val bb = outBuf!!.position(0).limit(toCopy.toLong() * 4L).asByteBuffer().order(ByteOrder.LITTLE_ENDIAN)
                bb.asFloatBuffer().get(result, len, toCopy)
                len += toCopy
            }

            while (len < MAX_SAMPLES_16K && avformat.av_read_frame(fmtCtx, packet) >= 0) {
                currentCoroutineContext().ensureActive()
                try {
                    if (packet.stream_index() != streamIdx) continue
                    if (avcodec.avcodec_send_packet(codecCtx, packet) < 0) continue
                    while (len < MAX_SAMPLES_16K && avcodec.avcodec_receive_frame(codecCtx, frame) >= 0) {
                        val maxOut = swresample.swr_get_out_samples(swrCtx, frame.nb_samples())
                        appendResampled(maxOut)
                        avutil.av_frame_unref(frame)
                    }
                    if (totalDurUs > 0L) {
                        val pct = ((len.toLong() * 1_000_000L * 100L) / (totalDurUs * TARGET_SAMPLE_RATE))
                            .toInt().coerceIn(0, 99)
                        if (pct != lastPct) {
                            lastPct = pct
                            onDecodeProgress(pct)
                        }
                    }
                } finally {
                    avcodec.av_packet_unref(packet)
                }
            }
            onDecodeProgress(100)
            return if (len == result.size) result else result.copyOf(len)
        } finally {
            runCatching { outPtrArray?.close() }
            runCatching { outBuf?.close() }
            runCatching { frame?.let { avutil.av_frame_free(it) } }
            runCatching { packet?.let { avcodec.av_packet_free(it) } }
            runCatching { avutil.av_channel_layout_uninit(outLayout) }
            runCatching { outLayout.close() }
            runCatching { swrCtx?.let { swresample.swr_free(it) } }
            runCatching { codecCtx?.let { avcodec.avcodec_free_context(it) } }
            runCatching { fmtCtx?.let { avformat.avformat_close_input(it) } }
        }
    }

    companion object {
        private const val TARGET_SAMPLE_RATE = 16_000
        private const val MAX_SAMPLES_16K = 12 * 60 * TARGET_SAMPLE_RATE

        @Volatile
        private var libraryLoaded = false

        @Synchronized
        private fun ensureLibraryLoaded() {
            if (!libraryLoaded) {
                WhisperJNI.loadLibrary()
                libraryLoaded = true
            }
        }
    }
}
