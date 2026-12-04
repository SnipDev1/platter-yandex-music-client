package com.platter.music.playback

import com.platter.music.platform.DesktopOs
import com.platter.music.platform.PlaybackBackend
import java.io.File
import java.io.RandomAccessFile
import java.lang.ref.Reference
import java.net.URI
import java.security.MessageDigest
import java.util.BitSet
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CompletableDeferred
import okhttp3.OkHttpClient
import okhttp3.Request
import org.bytedeco.ffmpeg.avcodec.AVCodec
import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avcodec.AVPacket
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVIOContext
import org.bytedeco.ffmpeg.avformat.Read_packet_Pointer_BytePointer_int
import org.bytedeco.ffmpeg.avformat.Seek_Pointer_long_int
import org.bytedeco.ffmpeg.avutil.AVChannelLayout
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avformat
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.ffmpeg.global.swresample
import org.bytedeco.ffmpeg.swresample.SwrContext
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.Loader
import org.bytedeco.javacpp.Pointer
import org.bytedeco.javacpp.PointerPointer

data class DesktopTrackMetadata(
    val mediaId: String,
    val url: String,
    val title: String,
    val artist: String,
    val album: String?,
    val artworkUrl: String?,
    val isLiked: Boolean = false,
    val isDisliked: Boolean = false,
    val hasNext: Boolean = false,
    val hasPrev: Boolean = false,
)

/**
 * Desktop playback engine built on FFmpeg 7.1 (libavformat/libavcodec/libswresample) +
 * OkHttp range-cached AVIO streaming + JavaSound PCM-16 output, feeding [ScrubAudioBuffer]
 * and supporting instant variable-speed resampling for Listening Room sync and vinyl scrub grains.
 */
class DesktopPlaybackBackend(
    private val cacheDir: File,
    private val httpClient: OkHttpClient,
    private val scrubAudioBuffer: ScrubAudioBuffer,
) : PlaybackBackend {

    companion object {
        private const val OUTPUT_SAMPLE_RATE = 44_100
        private const val OUTPUT_CHANNELS = 2
        private const val AVIO_BUFFER_SIZE = 64 * 1024
        private const val MAX_CACHE_BYTES = 256L * 1024L * 1024L
        private const val SEEK_SET = 0
        private const val SEEK_CUR = 1
        private const val SEEK_END = 2
        private const val AVSEEK_SIZE = 0x10000
        private const val AVERROR_EOF = -541478725

        @Volatile
        private var nativeLibsPreloaded = false

        private class AvioSession(
            val source: SeekableByteSource,
            val positionRef: AtomicLong,
            val shouldStop: () -> Boolean,
        ) {
            val tempBuf = ByteArray(AVIO_BUFFER_SIZE)
        }

        private class AvioOpaquePointer(id: Long) : Pointer() {
            init {
                address = id
            }
        }

        private val nextAvioSessionId = AtomicLong(1L)
        private val avioSessions = ConcurrentHashMap<Long, AvioSession>()

        // Retain one native read/seek callback pair for the process lifetime: JavaCPP allocates
        // a small fixed pool of global callback slots and clears a slot via Cleaner/GC if a local
        // FunctionPointer becomes unreachable mid-playback. Never throw across C libavformat frames.
        private val sharedReadCallback: Read_packet_Pointer_BytePointer_int by lazy {
            preloadNativeLibs()
            object : Read_packet_Pointer_BytePointer_int() {
                override fun call(opaque: Pointer?, buf: BytePointer?, bufSize: Int): Int =
                    try {
                        val session = opaque?.address()?.let(avioSessions::get)
                        if (session == null || session.shouldStop() || buf == null || bufSize <= 0) {
                            -1
                        } else {
                            val toRead = minOf(bufSize, session.tempBuf.size)
                            val offset = session.positionRef.get()
                            val n = session.source.readAt(offset, session.tempBuf, toRead)
                            if (n <= 0) {
                                AVERROR_EOF
                            } else {
                                buf.position(0)
                                buf.put(session.tempBuf, 0, n)
                                session.positionRef.addAndGet(n.toLong())
                                n
                            }
                        }
                    } catch (_: Throwable) {
                        -1
                    }
            }
        }

        private val sharedSeekCallback: Seek_Pointer_long_int by lazy {
            preloadNativeLibs()
            object : Seek_Pointer_long_int() {
                override fun call(opaque: Pointer?, offset: Long, whence: Int): Long =
                    try {
                        val session = opaque?.address()?.let(avioSessions::get)
                        if (session == null) {
                            -1L
                        } else if (whence == AVSEEK_SIZE) {
                            session.source.totalSize()
                        } else {
                            val total = session.source.totalSize()
                            val nextPos = when (whence and 0x3) {
                                SEEK_SET -> offset
                                SEEK_CUR -> session.positionRef.get() + offset
                                SEEK_END -> if (total >= 0L) total + offset else -1L
                                else -> -1L
                            }
                            if (nextPos < 0L) {
                                -1L
                            } else {
                                session.positionRef.set(nextPos)
                                nextPos
                            }
                        }
                    } catch (_: Throwable) {
                        -1L
                    }
            }
        }

        internal fun resolveLinuxSystemLibDrmCandidates(
            ldLibraryPath: String? = System.getenv("LD_LIBRARY_PATH"),
        ): List<String> = buildList {
            ldLibraryPath
                ?.split(File.pathSeparatorChar)
                ?.filter { it.isNotBlank() }
                ?.forEach { add(File(it, "libdrm.so.2").path) }
            add("/run/opengl-driver/lib/libdrm.so.2")
            add("/lib64/libdrm.so.2")
            add("/usr/lib64/libdrm.so.2")
            add("/lib/x86_64-linux-gnu/libdrm.so.2")
            add("/usr/lib/x86_64-linux-gnu/libdrm.so.2")
            add("/lib/aarch64-linux-gnu/libdrm.so.2")
            add("/usr/lib/aarch64-linux-gnu/libdrm.so.2")
            add("/usr/lib/libdrm.so.2")
            add("/lib/libdrm.so.2")
        }.distinct()

        /**
         * Preloads the host OS libdrm.so.2 before JavaCPP extracts/loads Bytedeco's bundled
         * libdrm.so.2, so Mesa GLX/DRI (radeonsi/iris/nouveau) resolves modern host DRM symbols
         * instead of falling back to CPU software rendering in Skiko.
         */
        internal fun loadSystemLibDrmOnLinux(): String? {
            if (!DesktopOs.isLinux) return null
            for (candidate in resolveLinuxSystemLibDrmCandidates()) {
                val file = File(candidate)
                if (file.isFile) {
                    val canonical = runCatching { file.canonicalPath }.getOrDefault(file.path)
                    if (runCatching { System.load(canonical) }.isSuccess) {
                        return canonical
                    }
                }
            }
            if (runCatching { System.loadLibrary("drm") }.isSuccess) return "drm"
            return null
        }

        /**
         * Preloads FFmpeg JNI libraries safely on Desktop.
         */
        fun preloadNativeLibs() {
            if (nativeLibsPreloaded) return
            synchronized(this) {
                if (nativeLibsPreloaded) return
                loadSystemLibDrmOnLinux()
                runCatching {
                    Loader.load(avutil::class.java)
                    Loader.load(avcodec::class.java)
                    Loader.load(avformat::class.java)
                    Loader.load(swresample::class.java)
                    avutil.av_log_set_level(avutil.AV_LOG_ERROR)
                }
                nativeLibsPreloaded = true
            }
        }

        init {
            preloadNativeLibs()
        }
    }

    private data class QueuedTrack(
        val mediaId: String,
        val url: String,
        val title: String,
        val artist: String,
        val album: String?,
        val artworkUrl: String?,
    )

    private val mediaCacheDir = File(cacheDir, "media_cache").apply { mkdirs() }
    private val listeners = CopyOnWriteArrayList<PlaybackBackend.Listener>()
    private val metadataListeners = CopyOnWriteArrayList<(DesktopTrackMetadata?) -> Unit>()
    private val commandLock = Any()

    @Volatile
    private var currentItem: QueuedTrack? = null

    @Volatile
    private var nextItem: QueuedTrack? = null

    @Volatile
    private var playWhenReadyState = false

    @Volatile
    private var readyState = false

    @Volatile
    private var bufferingState = false

    @Volatile
    private var playingState = false

    @Volatile
    private var durationMsState = 0L

    @Volatile
    private var positionMsState = 0L

    @Volatile
    private var volumeState = 1.0f

    @Volatile
    private var speedState = 1.0f

    @Volatile
    private var pitchState = 1.0f

    @Volatile
    private var pendingSeekMs: Long = -1L

    @Volatile
    private var isLikedState = false

    @Volatile
    private var isDislikedState = false

    @Volatile
    private var hasNextState = false

    @Volatile
    private var hasPrevState = false

    @Volatile
    private var sessionGeneration = 0L

    @Volatile
    private var playbackThread: Thread? = null

    @Volatile
    private var stopSignal = AtomicBoolean(false)

    // Energy / beat pulse tracker matching Android ScrubAudioBufferProcessor
    private var bassLp: Float = 0f
    private var avgBassRms: Float = 0.05f
    private var smoothedEnergy: Float = 0f
    private var beatLevel: Float = 0f
    private val timelineSamples = AtomicLong(0L)

    override val isConnected: Boolean = true
    override val isPlaying: Boolean get() = playingState
    override val isReady: Boolean get() = readyState
    override val isBuffering: Boolean get() = bufferingState
    override val currentMediaId: String? get() = currentItem?.mediaId
    override val currentPositionMs: Long get() = positionMsState.coerceAtLeast(0L)
    override val durationMs: Long get() = durationMsState.coerceAtLeast(0L)

    override var volume: Float
        get() = volumeState
        set(value) {
            volumeState = value.coerceIn(0f, 1.5f)
        }

    override var playbackSpeed: Float
        get() = speedState
        set(value) {
            speedState = value.coerceIn(0.5f, 2.0f)
        }

    override var playbackPitch: Float
        get() = pitchState
        set(value) {
            pitchState = value.coerceIn(0.5f, 2.0f)
        }

    override fun addListener(listener: PlaybackBackend.Listener) {
        listeners.addIfAbsent(listener)
    }

    fun addMetadataListener(listener: (DesktopTrackMetadata?) -> Unit) {
        metadataListeners.addIfAbsent(listener)
        listener(buildMetadataSnapshot())
    }

    fun removeMetadataListener(listener: (DesktopTrackMetadata?) -> Unit) {
        metadataListeners.remove(listener)
    }

    fun currentMetadata(): DesktopTrackMetadata? = buildMetadataSnapshot()

    override suspend fun awaitReady() = Unit

    override fun setMediaItem(
        mediaId: String,
        url: String,
        title: String,
        artist: String,
        album: String?,
        artworkUrl: String?,
    ) {
        synchronized(commandLock) {
            stopCurrentWorkerLocked()
            val item = QueuedTrack(mediaId, url, title, artist, album, artworkUrl)
            currentItem = item
            nextItem = null
            pendingSeekMs = -1L
            positionMsState = 0L
            durationMsState = 0L
            readyState = false
            bufferingState = false
            setPlayingLocked(false)
            timelineSamples.set(0L)
            resetAudioMetrics()
            notifyMetadataChanged()
        }
    }

    override fun prepare() {
        synchronized(commandLock) {
            val item = currentItem ?: return
            if (playbackThread?.isAlive == true) return
            startWorkerLocked(item, initialSeekMs = pendingSeekMs.takeIf { it >= 0L } ?: 0L)
            pendingSeekMs = -1L
        }
    }

    override fun play() {
        synchronized(commandLock) {
            playWhenReadyState = true
            val item = currentItem ?: return
            if (playbackThread?.isAlive != true) {
                startWorkerLocked(item, initialSeekMs = pendingSeekMs.takeIf { it >= 0L } ?: positionMsState)
                pendingSeekMs = -1L
            } else if (readyState) {
                setPlayingLocked(true)
            }
        }
    }

    override fun pause() {
        synchronized(commandLock) {
            playWhenReadyState = false
            setPlayingLocked(false)
        }
    }

    override fun stop() {
        synchronized(commandLock) {
            playWhenReadyState = false
            stopCurrentWorkerLocked()
            readyState = false
            bufferingState = false
            setPlayingLocked(false)
        }
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        synchronized(commandLock) {
            pendingSeekMs = clamped
            positionMsState = clamped
            timelineSamples.set((clamped * OUTPUT_SAMPLE_RATE) / 1000L)
            if (currentItem != null && playbackThread?.isAlive != true && playWhenReadyState) {
                startWorkerLocked(currentItem!!, initialSeekMs = clamped)
                pendingSeekMs = -1L
            }
        }
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        synchronized(commandLock) {
            playWhenReadyState = playWhenReady
            if (!playWhenReady) {
                setPlayingLocked(false)
            } else if (readyState && playbackThread?.isAlive == true) {
                setPlayingLocked(true)
            }
        }
    }

    override fun clearMediaItems() {
        synchronized(commandLock) {
            playWhenReadyState = false
            stopCurrentWorkerLocked()
            currentItem = null
            nextItem = null
            pendingSeekMs = -1L
            positionMsState = 0L
            durationMsState = 0L
            readyState = false
            bufferingState = false
            setPlayingLocked(false)
            notifyMetadataChanged()
        }
    }

    override fun setNextMediaItem(
        mediaId: String,
        url: String,
        title: String,
        artist: String,
        album: String?,
        artworkUrl: String?,
    ) {
        nextItem = QueuedTrack(mediaId, url, title, artist, album, artworkUrl)
    }

    override fun clearUpcomingMediaItems() {
        nextItem = null
    }

    override fun syncTrackState(
        isLiked: Boolean,
        isDisliked: Boolean,
        hasNext: Boolean,
        hasPrev: Boolean,
    ) {
        isLikedState = isLiked
        isDislikedState = isDisliked
        hasNextState = hasNext
        hasPrevState = hasPrev
        notifyMetadataChanged()
    }

    override fun resetTimeline(positionMs: Long) {
        val sr = OUTPUT_SAMPLE_RATE
        timelineSamples.set((positionMs.coerceAtLeast(0L) * sr) / 1000L)
    }

    override fun setPlaybackParams(speed: Float, pitch: Float) {
        speedState = speed.coerceIn(0.5f, 2.0f)
        pitchState = pitch.coerceIn(0.5f, 2.0f)
    }

    fun release() {
        synchronized(commandLock) {
            playWhenReadyState = false
            stopCurrentWorkerLocked()
        }
    }

    private fun stopCurrentWorkerLocked() {
        sessionGeneration++
        stopSignal.set(true)
        playbackThread = null
    }

    private fun setPlayingLocked(playing: Boolean) {
        if (playingState == playing) return
        playingState = playing
        if (!playing) {
            scrubAudioBuffer.updateAudioMetrics(0f, 0f)
        }
        listeners.forEach { it.onIsPlayingChanged(playing) }
    }

    private fun emitState(isBuffering: Boolean, isReady: Boolean, isEnded: Boolean) {
        bufferingState = isBuffering
        readyState = isReady
        listeners.forEach { it.onPlaybackStateChanged(isBuffering, isReady, isEnded) }
    }

    private fun buildMetadataSnapshot(): DesktopTrackMetadata? {
        val item = currentItem ?: return null
        return DesktopTrackMetadata(
            mediaId = item.mediaId,
            url = item.url,
            title = item.title,
            artist = item.artist,
            album = item.album,
            artworkUrl = item.artworkUrl,
            isLiked = isLikedState,
            isDisliked = isDislikedState,
            hasNext = hasNextState,
            hasPrev = hasPrevState,
        )
    }

    private fun notifyMetadataChanged() {
        val snap = buildMetadataSnapshot()
        metadataListeners.forEach { it(snap) }
    }

    private fun resetAudioMetrics() {
        bassLp = 0f
        avgBassRms = 0.05f
        smoothedEnergy = 0f
        beatLevel = 0f
        scrubAudioBuffer.updateAudioMetrics(0f, 0f)
    }

    private fun startWorkerLocked(item: QueuedTrack, initialSeekMs: Long) {
        val gen = ++sessionGeneration
        val localStop = AtomicBoolean(false)
        stopSignal = localStop
        emitState(isBuffering = true, isReady = false, isEnded = false)
        playbackThread = thread(isDaemon = true, name = "PlatterFFmpeg-${item.mediaId}") {
            runPlaybackSession(item, initialSeekMs, gen, localStop)
        }
    }

    private fun runPlaybackSession(
        initialItem: QueuedTrack,
        initialSeekMs: Long,
        gen: Long,
        localStop: AtomicBoolean,
    ) {
        var activeItem = initialItem
        var activeSeekMs = initialSeekMs
        var line: SourceDataLine? = null

        try {
            line = openStereoOutputLine()

            while (!localStop.get() && sessionGeneration == gen) {
                val endedNaturally = decodeAndPlaySingleItem(
                    item = activeItem,
                    initialSeekMs = activeSeekMs,
                    gen = gen,
                    localStop = localStop,
                    line = line,
                )
                if (!endedNaturally || localStop.get() || sessionGeneration != gen) {
                    break
                }

                val upcoming = nextItem
                if (upcoming != null) {
                    nextItem = null
                    currentItem = upcoming
                    activeItem = upcoming
                    activeSeekMs = 0L
                    positionMsState = 0L
                    durationMsState = 0L
                    timelineSamples.set(0L)
                    resetAudioMetrics()
                    notifyMetadataChanged()
                    listeners.forEach { it.onAutoTransition(upcoming.mediaId) }
                } else {
                    synchronized(commandLock) {
                        if (sessionGeneration == gen) {
                            playWhenReadyState = false
                            setPlayingLocked(false)
                            emitState(isBuffering = false, isReady = false, isEnded = true)
                        }
                    }
                    break
                }
            }
        } catch (t: Throwable) {
            if (!localStop.get() && sessionGeneration == gen) {
                synchronized(commandLock) {
                    playWhenReadyState = false
                    setPlayingLocked(false)
                    bufferingState = false
                }
                listeners.forEach { it.onPlayerError(t.message ?: t.javaClass.simpleName) }
            }
        } finally {
            runCatching {
                line?.stop()
                line?.flush()
                line?.close()
            }
        }
    }

    /**
     * Decodes [item] via FFmpeg and writes PCM frames to [line].
     * Returns `true` if EOF was reached naturally, `false` if stopped/interrupted or failed.
     */
    private fun decodeAndPlaySingleItem(
        item: QueuedTrack,
        initialSeekMs: Long,
        gen: Long,
        localStop: AtomicBoolean,
        line: SourceDataLine?,
    ): Boolean {
        var source: SeekableByteSource? = null
        var fmtCtx: AVFormatContext? = null
        var avioCtx: AVIOContext? = null
        var ioBufferPtr: BytePointer? = null
        var avioSessionId = 0L
        var opaquePtr: AvioOpaquePointer? = null
        var codecCtx: AVCodecContext? = null
        var swrCtx: SwrContext? = null
        var packet: AVPacket? = null
        var frame: AVFrame? = null
        var outStereoBuf: BytePointer? = null
        var outPtrArray: PointerPointer<BytePointer>? = null
        val outChannelLayout = AVChannelLayout()

        try {
            source = openSeekableSource(item.url)
            val src = source

            val mallocPtr = avutil.av_malloc(AVIO_BUFFER_SIZE.toLong())
            if (mallocPtr == null || mallocPtr.isNull) {
                error("Failed to allocate AVIO buffer")
            }
            ioBufferPtr = BytePointer(mallocPtr)
            val positionRef = AtomicLong(0L)
            val sessionId = nextAvioSessionId.getAndIncrement()
            avioSessions[sessionId] = AvioSession(src, positionRef) {
                localStop.get() || sessionGeneration != gen
            }
            avioSessionId = sessionId
            opaquePtr = AvioOpaquePointer(sessionId)

            avioCtx = avformat.avio_alloc_context(
                ioBufferPtr,
                AVIO_BUFFER_SIZE,
                0,
                opaquePtr,
                sharedReadCallback,
                null,
                sharedSeekCallback,
            ) ?: error("Failed to allocate AVIOContext")
            ioBufferPtr = null

            fmtCtx = avformat.avformat_alloc_context() ?: error("Failed to allocate AVFormatContext")
            fmtCtx.pb(avioCtx)
            fmtCtx.flags(fmtCtx.flags() or AVFormatContext.AVFMT_FLAG_CUSTOM_IO)

            val openRes = avformat.avformat_open_input(fmtCtx, null as String?, null, null as AVDictionary?)
            if (openRes < 0) {
                fmtCtx = null
                error("Unable to open audio stream (FFmpeg $openRes)")
            }

            val findRes = avformat.avformat_find_stream_info(fmtCtx, null as PointerPointer<*>?)
            if (findRes < 0) error("Unable to probe audio stream (FFmpeg $findRes)")

            val streamIdx = avformat.av_find_best_stream(
                fmtCtx,
                avutil.AVMEDIA_TYPE_AUDIO,
                -1,
                -1,
                null as PointerPointer<*>?,
                0,
            )
            if (streamIdx < 0) error("No audio stream found")

            val stream = fmtCtx.streams(streamIdx)
            val codecParams = stream.codecpar()
            val codec = avcodec.avcodec_find_decoder(codecParams.codec_id())
                ?: error("Unsupported audio codec (${codecParams.codec_id()})")

            codecCtx = avcodec.avcodec_alloc_context3(codec) ?: error("Unable to allocate AVCodecContext")
            if (avcodec.avcodec_parameters_to_context(codecCtx, codecParams) < 0) {
                error("Failed to copy codec parameters")
            }
            if (avcodec.avcodec_open2(codecCtx, codec, null as org.bytedeco.javacpp.PointerPointer<*>?) < 0) {
                error("Failed to open audio codec")
            }

            avutil.av_channel_layout_default(outChannelLayout, OUTPUT_CHANNELS)
            swrCtx = SwrContext(null)
            val swrRes = swresample.swr_alloc_set_opts2(
                swrCtx,
                outChannelLayout,
                avutil.AV_SAMPLE_FMT_S16,
                OUTPUT_SAMPLE_RATE,
                codecCtx.ch_layout(),
                codecCtx.sample_fmt(),
                codecCtx.sample_rate().coerceAtLeast(8_000),
                0,
                null,
            )
            if (swrRes < 0 || swresample.swr_init(swrCtx) < 0) {
                error("Failed to initialize SwrContext")
            }

            val streamDurUs = if (stream.duration() > 0L) {
                val tb = stream.time_base()
                (stream.duration() * 1_000_000L * tb.num()) / tb.den().coerceAtLeast(1)
            } else if (fmtCtx.duration() > 0L) {
                fmtCtx.duration()
            } else {
                0L
            }
            val durMs = (streamDurUs / 1000L).coerceAtLeast(0L)
            if (durMs > 0L) {
                durationMsState = durMs
            }

            if (initialSeekMs > 0L) {
                performSeek(fmtCtx, codecCtx, swrCtx, streamIdx, initialSeekMs)
                positionMsState = initialSeekMs
                timelineSamples.set((initialSeekMs * OUTPUT_SAMPLE_RATE) / 1000L)
            }

            synchronized(commandLock) {
                if (localStop.get() || sessionGeneration != gen) return false
                emitState(isBuffering = false, isReady = true, isEnded = false)
                setPlayingLocked(playWhenReadyState)
            }

            packet = avcodec.av_packet_alloc()
            frame = avutil.av_frame_alloc()

            var outCapacityFrames = 16384
            outStereoBuf = BytePointer(outCapacityFrames.toLong() * OUTPUT_CHANNELS * 2L)
            outPtrArray = PointerPointer<BytePointer>(1).apply { put(0L, outStereoBuf) }
            var outByteArray = ByteArray(outCapacityFrames * OUTPUT_CHANNELS * 2)
            var pcmShorts = ShortArray(outCapacityFrames * OUTPUT_CHANNELS)
            var monoScratch = ShortArray(outCapacityFrames)
            var resampledOutBytes = ByteArray(outCapacityFrames * OUTPUT_CHANNELS * 4)
            var fractionalFramePos = 0.0
            var prevL = 0
            var prevR = 0

            var reachedEof = false
            val streamTimeBase = stream.time_base()

            while (!localStop.get() && sessionGeneration == gen) {
                val pending = pendingSeekMs
                if (pending >= 0L) {
                    pendingSeekMs = -1L
                    reachedEof = false
                    line?.flush()
                    performSeek(fmtCtx, codecCtx, swrCtx, streamIdx, pending)
                    positionMsState = pending
                    timelineSamples.set((pending * OUTPUT_SAMPLE_RATE) / 1000L)
                    fractionalFramePos = 0.0
                }

                if (!playWhenReadyState) {
                    if (playingState) setPlayingLocked(false)
                    Thread.sleep(15L)
                    continue
                }
                if (!playingState) {
                    setPlayingLocked(true)
                }

                if (reachedEof) {
                    line?.drain()
                    return true
                }

                val readErr = avformat.av_read_frame(fmtCtx, packet)
                if (readErr == AVERROR_EOF) {
                    reachedEof = true
                    avcodec.avcodec_send_packet(codecCtx, null)
                } else if (readErr < 0) {
                    if (!localStop.get() && sessionGeneration == gen) {
                        error("Stream read error ($readErr)")
                    }
                    return false
                } else {
                    if (packet.stream_index() != streamIdx) {
                        avcodec.av_packet_unref(packet)
                        continue
                    }
                    val sendRes = avcodec.avcodec_send_packet(codecCtx, packet)
                    avcodec.av_packet_unref(packet)
                    if (sendRes < 0 && sendRes != -11 /* EAGAIN */) {
                        continue
                    }
                }

                while (!localStop.get() && sessionGeneration == gen) {
                    val recvRes = avcodec.avcodec_receive_frame(codecCtx, frame)
                    if (recvRes == -11 /* EAGAIN */ || recvRes == AVERROR_EOF) {
                        break
                    }
                    if (recvRes < 0) break

                    val framePts = frame.best_effort_timestamp()
                    if (framePts != avutil.AV_NOPTS_VALUE && streamTimeBase.den() > 0) {
                        val ptsMs = (framePts * 1000L * streamTimeBase.num()) / streamTimeBase.den()
                        if (ptsMs >= 0L) {
                            positionMsState = ptsMs
                        }
                    }

                    val delaySamples = swresample.swr_get_delay(swrCtx, codecCtx.sample_rate().toLong().coerceAtLeast(8000L))
                    val estimatedOut = avutil.av_rescale_rnd(
                        delaySamples + frame.nb_samples(),
                        OUTPUT_SAMPLE_RATE.toLong(),
                        codecCtx.sample_rate().toLong().coerceAtLeast(8000L),
                        avutil.AV_ROUND_UP,
                    ).toInt().coerceAtLeast(frame.nb_samples())

                    if (estimatedOut > outCapacityFrames) {
                        outCapacityFrames = estimatedOut + 2048
                        outStereoBuf?.deallocate()
                        outStereoBuf = BytePointer(outCapacityFrames.toLong() * OUTPUT_CHANNELS * 2L)
                        outPtrArray?.put(0L, outStereoBuf)
                        outByteArray = ByteArray(outCapacityFrames * OUTPUT_CHANNELS * 2)
                        pcmShorts = ShortArray(outCapacityFrames * OUTPUT_CHANNELS)
                        monoScratch = ShortArray(outCapacityFrames)
                    }

                    val convertedFrames = swresample.swr_convert(
                        swrCtx,
                        outPtrArray,
                        outCapacityFrames,
                        frame.extended_data(),
                        frame.nb_samples(),
                    )
                    avutil.av_frame_unref(frame)
                    if (convertedFrames <= 0) continue

                    val rawByteCount = convertedFrames * OUTPUT_CHANNELS * 2
                    outStereoBuf?.position(0)
                    outStereoBuf?.get(outByteArray, 0, rawByteCount)

                    // Convert LE bytes -> ShortArray & feed ScrubAudioBuffer + energy/beat metrics
                    var sumSq = 0.0
                    var bassSumSq = 0.0
                    for (f in 0 until convertedFrames) {
                        val bi = f * 4
                        val l = (outByteArray[bi].toInt() and 0xFF) or (outByteArray[bi + 1].toInt() shl 8)
                        val r = (outByteArray[bi + 2].toInt() and 0xFF) or (outByteArray[bi + 3].toInt() shl 8)
                        val lShort = l.toShort()
                        val rShort = r.toShort()
                        pcmShorts[f * 2] = lShort
                        pcmShorts[f * 2 + 1] = rShort
                        val mono = (lShort.toInt() + rShort.toInt()) / 2
                        monoScratch[f] = mono.toShort()
                        val norm = mono / 32768f
                        sumSq += norm * norm
                        bassLp += 0.06f * (norm - bassLp)
                        bassSumSq += bassLp * bassLp
                    }

                    val endSamples = timelineSamples.addAndGet(convertedFrames.toLong())
                    val endMs = (endSamples * 1000L) / OUTPUT_SAMPLE_RATE
                    scrubAudioBuffer.appendPcm16(monoScratch, convertedFrames, endMs)
                    if (framePts == avutil.AV_NOPTS_VALUE) {
                        positionMsState = endMs
                    }

                    val rms = sqrt(sumSq / convertedFrames).toFloat()
                    val bassRms = sqrt(bassSumSq / convertedFrames).toFloat()
                    val rawEnergy = (rms * 3.2f).coerceIn(0f, 1f)
                    smoothedEnergy = smoothedEnergy * 0.72f + rawEnergy * 0.28f
                    if (bassRms > avgBassRms * 1.28f && bassRms > 0.045f) {
                        beatLevel = 1f
                    } else {
                        beatLevel *= 0.84f
                    }
                    avgBassRms = avgBassRms * 0.94f + bassRms * 0.06f
                    scrubAudioBuffer.updateAudioMetrics(smoothedEnergy, beatLevel)

                    if (pendingSeekMs >= 0L || !playWhenReadyState || localStop.get() || sessionGeneration != gen) {
                        break
                    }

                    // Linear-interpolated variable-speed resampling & software volume scaling
                    val speed = speedState.toDouble()
                    val vol = volumeState
                    val outBytesToWrite: Int
                    if (abs(speed - 1.0) < 0.002) {
                        fractionalFramePos = 0.0
                        if (abs(vol - 1.0f) < 0.005f) {
                            System.arraycopy(outByteArray, 0, resampledOutBytes, 0, rawByteCount)
                            outBytesToWrite = rawByteCount
                        } else {
                            if (resampledOutBytes.size < rawByteCount) {
                                resampledOutBytes = ByteArray(rawByteCount)
                            }
                            for (i in 0 until convertedFrames * 2) {
                                val scaled = (pcmShorts[i] * vol).roundToInt()
                                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                resampledOutBytes[i * 2] = (scaled and 0xFF).toByte()
                                resampledOutBytes[i * 2 + 1] = ((scaled ushr 8) and 0xFF).toByte()
                            }
                            outBytesToWrite = rawByteCount
                        }
                    } else {
                        val maxOutFrames = ((convertedFrames / speed) + 8).toInt()
                        val neededBytes = maxOutFrames * 4
                        if (resampledOutBytes.size < neededBytes) {
                            resampledOutBytes = ByteArray(neededBytes)
                        }
                        var outIdx = 0
                        var cursor = fractionalFramePos
                        while (cursor < convertedFrames.toDouble()) {
                            val idx0 = cursor.toInt()
                            val frac = (cursor - idx0).toFloat()
                            val l0: Int
                            val r0: Int
                            if (idx0 < 0) {
                                l0 = prevL
                                r0 = prevR
                            } else {
                                l0 = pcmShorts[idx0 * 2].toInt()
                                r0 = pcmShorts[idx0 * 2 + 1].toInt()
                            }
                            val idx1 = (idx0 + 1).coerceAtMost(convertedFrames - 1)
                            val l1 = pcmShorts[idx1 * 2].toInt()
                            val r1 = pcmShorts[idx1 * 2 + 1].toInt()

                            val lInterp = ((l0 + (l1 - l0) * frac) * vol).roundToInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            val rInterp = ((r0 + (r1 - r0) * frac) * vol).roundToInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            val bi = outIdx * 4
                            resampledOutBytes[bi] = (lInterp and 0xFF).toByte()
                            resampledOutBytes[bi + 1] = ((lInterp ushr 8) and 0xFF).toByte()
                            resampledOutBytes[bi + 2] = (rInterp and 0xFF).toByte()
                            resampledOutBytes[bi + 3] = ((rInterp ushr 8) and 0xFF).toByte()
                            outIdx++
                            cursor += speed
                        }
                        fractionalFramePos = cursor - convertedFrames.toDouble()
                        outBytesToWrite = outIdx * 4
                    }
                    prevL = pcmShorts[(convertedFrames - 1) * 2].toInt()
                    prevR = pcmShorts[(convertedFrames - 1) * 2 + 1].toInt()

                    if (line != null && outBytesToWrite > 0) {
                        line.write(resampledOutBytes, 0, outBytesToWrite)
                    } else if (line == null && outBytesToWrite > 0) {
                        val sleepMs = (outBytesToWrite * 1000L) / (OUTPUT_SAMPLE_RATE * OUTPUT_CHANNELS * 2L)
                        if (sleepMs > 0L) Thread.sleep(sleepMs)
                    }
                }
            }
            return false
        } finally {
            outPtrArray?.deallocate()
            outStereoBuf?.deallocate()
            runCatching { avutil.av_channel_layout_uninit(outChannelLayout) }
            outChannelLayout.close()
            frame?.let { avutil.av_frame_free(it) }
            packet?.let { avcodec.av_packet_free(it) }
            swrCtx?.let { swresample.swr_free(it) }
            codecCtx?.let { avcodec.avcodec_free_context(it) }
            fmtCtx?.let { avformat.avformat_close_input(it) }
            avioCtx?.let {
                val bufPtr = it.buffer()
                if (bufPtr != null && !bufPtr.isNull) {
                    it.buffer(null)
                    avutil.av_free(bufPtr)
                }
                avformat.avio_context_free(it)
            }
            ioBufferPtr?.let { if (!it.isNull) avutil.av_free(it) }
            if (avioSessionId != 0L) {
                avioSessions.remove(avioSessionId)
            }
            Reference.reachabilityFence(opaquePtr)
            runCatching { source?.close() }
        }
    }

    private fun performSeek(
        fmtCtx: AVFormatContext,
        codecCtx: AVCodecContext,
        swrCtx: SwrContext,
        streamIdx: Int,
        targetMs: Long,
    ) {
        val stream = fmtCtx.streams(streamIdx)
        val tb = stream.time_base()
        val targetTs = if (tb.num() > 0 && tb.den() > 0) {
            (targetMs * tb.den()) / (1000L * tb.num())
        } else {
            (targetMs * avutil.AV_TIME_BASE) / 1000L
        }
        val seekIdx = if (tb.num() > 0 && tb.den() > 0) streamIdx else -1
        avformat.av_seek_frame(fmtCtx, seekIdx, targetTs.coerceAtLeast(0L), avformat.AVSEEK_FLAG_BACKWARD)
        avcodec.avcodec_flush_buffers(codecCtx)
        // Drain any stale swresample buffered samples
        swresample.swr_convert(swrCtx, null as BytePointer?, 0, null as BytePointer?, 0)
    }

    private fun openStereoOutputLine(): SourceDataLine? = runCatching {
        val format = AudioFormat(
            OUTPUT_SAMPLE_RATE.toFloat(),
            16,
            OUTPUT_CHANNELS,
            true,
            false,
        )
        val info = DataLine.Info(SourceDataLine::class.java, format)
        val line = if (AudioSystem.isLineSupported(info)) {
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
        // ~120ms buffer balances low seek/pause latency against glitch-free playback
        val bufferBytes = ((OUTPUT_SAMPLE_RATE * OUTPUT_CHANNELS * 2) / 8).let { it - (it % 4) }
        line.open(format, bufferBytes)
        line.start()
        line
    }.getOrNull()

    private fun openSeekableSource(url: String): SeekableByteSource {
        if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
            pruneMediaCacheIfNeeded()
            return HttpBlockCachedSource(
                url = url,
                httpClient = httpClient,
                cacheDir = mediaCacheDir,
            )
        }
        val localFile = if (url.startsWith("file:", ignoreCase = true)) {
            File(URI(url))
        } else {
            File(url)
        }
        return LocalFileSeekableSource(localFile)
    }

    private fun pruneMediaCacheIfNeeded() {
        runCatching {
            val files = mediaCacheDir.listFiles()?.toList().orEmpty()
            var total = files.sumOf { it.length() }
            if (total <= MAX_CACHE_BYTES) return
            val ordered = files.sortedBy { it.lastModified() }
            for (f in ordered) {
                if (total <= (MAX_CACHE_BYTES * 3) / 4) break
                val sz = f.length()
                if (f.delete()) {
                    total -= sz
                }
            }
        }
    }
}

private interface SeekableByteSource {
    fun totalSize(): Long
    fun readAt(offset: Long, dest: ByteArray, length: Int): Int
    fun close()
}

private class LocalFileSeekableSource(private val file: File) : SeekableByteSource {
    private val raf = RandomAccessFile(file, "r")
    private val size = raf.length()

    @Synchronized
    override fun totalSize(): Long = size

    @Synchronized
    override fun readAt(offset: Long, dest: ByteArray, length: Int): Int {
        if (offset < 0L || offset >= size) return 0
        raf.seek(offset)
        val avail = minOf(length.toLong(), size - offset).toInt()
        return raf.read(dest, 0, avail).coerceAtLeast(0)
    }

    @Synchronized
    override fun close() {
        runCatching { raf.close() }
    }
}

/**
 * Block-level HTTP Range cache backed by a local file so FFmpeg handles MP4/FLAC/AAC/MP3
 * seeking and TLS seamlessly through OkHttp with zero external TLS dependencies.
 */
private class HttpBlockCachedSource(
    private val url: String,
    private val httpClient: OkHttpClient,
    cacheDir: File,
) : SeekableByteSource {
    companion object {
        private const val BLOCK_SIZE = 256 * 1024 // 256 KB
        private const val FETCH_BLOCKS = 2        // 512 KB per HTTP range fetch
    }

    private val key = sha256Hex(url)
    private val cacheFile = File(cacheDir, "$key.bin")
    private val metaFile = File(cacheDir, "$key.meta")
    private val lock = Any()
    private val raf = RandomAccessFile(cacheFile, "rw")
    private val completedBlocks = BitSet()
    private val prefetchExecutor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "PlatterHttpPrefetch").apply { isDaemon = true }
    }

    @Volatile
    private var closed = false

    @Volatile
    private var totalBytes: Long = -1L

    @Volatile
    private var rangeSupported = true

    init {
        loadOrProbeInitial()
    }

    private fun loadOrProbeInitial() {
        val existingLen = metaFile.takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() ?: -1L
        if (existingLen > 0L && cacheFile.exists() && cacheFile.length() == existingLen) {
            totalBytes = existingLen
            val numBlocks = ((existingLen + BLOCK_SIZE - 1) / BLOCK_SIZE).toInt()
            completedBlocks.set(0, numBlocks)
            cacheFile.setLastModified(System.currentTimeMillis())
            return
        }
        fetchBlockRange(startBlock = 0, blockCount = 1)
    }

    override fun totalSize(): Long = totalBytes

    override fun readAt(offset: Long, dest: ByteArray, length: Int): Int {
        if (closed || offset < 0L || length <= 0) return 0
        val knownTotal = totalBytes
        if (knownTotal >= 0L && offset >= knownTotal) return 0

        if (!rangeSupported) {
            return readSequentialFallback(offset, dest, length)
        }

        val blockIdx = (offset / BLOCK_SIZE).toInt()
        ensureBlock(blockIdx)

        // Warm next block asynchronously while decoding current audio
        val maxKnown = totalBytes
        val nextOffset = (blockIdx + 1).toLong() * BLOCK_SIZE
        if (maxKnown < 0L || nextOffset < maxKnown) {
            schedulePrefetch(blockIdx + 1)
        }

        synchronized(lock) {
            if (closed) return 0
            val total = totalBytes
            if (total >= 0L && offset >= total) return 0
            val blockEnd = minOf(
                (blockIdx + 1).toLong() * BLOCK_SIZE,
                if (total >= 0L) total else Long.MAX_VALUE,
            )
            val avail = minOf(length.toLong(), blockEnd - offset).toInt()
            if (avail <= 0) return 0
            raf.seek(offset)
            val read = raf.read(dest, 0, avail)
            return read.coerceAtLeast(0)
        }
    }

    private fun ensureBlock(blockIdx: Int) {
        synchronized(lock) {
            if (closed || completedBlocks.get(blockIdx)) return
        }
        fetchBlockRange(startBlock = blockIdx, blockCount = FETCH_BLOCKS)
    }

    private fun schedulePrefetch(blockIdx: Int) {
        synchronized(lock) {
            if (closed || completedBlocks.get(blockIdx)) return
        }
        runCatching {
            prefetchExecutor.execute {
                runCatching {
                    synchronized(lock) {
                        if (closed || completedBlocks.get(blockIdx)) return@execute
                    }
                    fetchBlockRange(startBlock = blockIdx, blockCount = 1)
                }
            }
        }
    }

    private fun fetchBlockRange(startBlock: Int, blockCount: Int) {
        val startByte = startBlock.toLong() * BLOCK_SIZE
        val knownTotal = totalBytes
        if (knownTotal >= 0L && startByte >= knownTotal) return

        val desiredEnd = startByte + (blockCount.toLong() * BLOCK_SIZE) - 1L
        val endByte = if (knownTotal > 0L) minOf(desiredEnd, knownTotal - 1L) else desiredEnd

        val req = Request.Builder()
            .url(url)
            .header("Range", "bytes=$startByte-$endByte")
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 416) {
                return
            }
            if (!resp.isSuccessful) {
                error("HTTP ${resp.code} fetching audio range")
            }
            val body = resp.body ?: error("Empty audio response")
            if (resp.code == 206) {
                val contentRange = resp.header("Content-Range").orEmpty()
                val parsedTotal = contentRange.substringAfterLast('/').trim().toLongOrNull()
                if (parsedTotal != null && parsedTotal > 0L) {
                    totalBytes = parsedTotal
                }
                val bytes = body.bytes()
                synchronized(lock) {
                    if (closed) return
                    raf.seek(startByte)
                    raf.write(bytes)
                    val endWritten = startByte + bytes.size
                    val firstBlk = (startByte / BLOCK_SIZE).toInt()
                    val lastBlk = ((endWritten - 1L).coerceAtLeast(startByte) / BLOCK_SIZE).toInt()
                    for (b in firstBlk..lastBlk) {
                        val blkStart = b.toLong() * BLOCK_SIZE
                        val expectedBlkSize = if (totalBytes > 0L) {
                            minOf(BLOCK_SIZE.toLong(), totalBytes - blkStart)
                        } else {
                            BLOCK_SIZE.toLong()
                        }
                        if (endWritten >= blkStart + expectedBlkSize) {
                            completedBlocks.set(b)
                        }
                    }
                    checkIfFullyCachedLocked()
                }
            } else {
                // Server ignored Range header (200 OK): write full stream once
                rangeSupported = false
                val len = body.contentLength()
                if (len > 0L) totalBytes = len
                val buf = ByteArray(32 * 1024)
                var pos = 0L
                body.byteStream().use { input ->
                    while (!closed) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        synchronized(lock) {
                            if (closed) return
                            raf.seek(pos)
                            raf.write(buf, 0, n)
                            pos += n
                        }
                    }
                }
                if (!closed && pos > 0L) {
                    totalBytes = pos
                    synchronized(lock) {
                        val numBlocks = ((pos + BLOCK_SIZE - 1) / BLOCK_SIZE).toInt()
                        completedBlocks.set(0, numBlocks)
                        metaFile.writeText(pos.toString())
                    }
                }
            }
        }
    }

    private fun readSequentialFallback(offset: Long, dest: ByteArray, length: Int): Int {
        synchronized(lock) {
            if (closed) return 0
            val fileLen = raf.length()
            if (offset >= fileLen) return 0
            raf.seek(offset)
            val avail = minOf(length.toLong(), fileLen - offset).toInt()
            return raf.read(dest, 0, avail).coerceAtLeast(0)
        }
    }

    private fun checkIfFullyCachedLocked() {
        val total = totalBytes
        if (total <= 0L) return
        val numBlocks = ((total + BLOCK_SIZE - 1) / BLOCK_SIZE).toInt()
        if (completedBlocks.nextClearBit(0) >= numBlocks) {
            runCatching { metaFile.writeText(total.toString()) }
        }
    }

    override fun close() {
        closed = true
        runCatching { prefetchExecutor.shutdownNow() }
        synchronized(lock) {
            runCatching { raf.close() }
        }
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
