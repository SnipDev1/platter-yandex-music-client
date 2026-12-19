package com.platter.music.playback

import com.platter.music.data.api.SoundCloudHlsParser
import com.platter.music.platform.DesktopOs
import com.platter.music.platform.PlaybackBackend
import java.io.File
import java.io.RandomAccessFile
import java.lang.ref.Reference
import java.net.URI
import java.security.MessageDigest
import java.util.BitSet
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import okhttp3.OkHttpClient
import okhttp3.Request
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
        private const val MAX_CACHE_BYTES = 512L * 1024L * 1024L
        private const val PREOPEN_LEAD_MS = 12_000L
        private const val SEEK_SET = 0
        private const val SEEK_CUR = 1
        private const val SEEK_END = 2
        private const val AVSEEK_SIZE = 0x10000
        private const val AVERROR_EOF = -541478725
        private const val AVERROR_EIO = -5
        private val AVERROR_EAGAIN = if (DesktopOs.current == DesktopOs.MAC) -35 else -11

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
        private val sharedPrefetchExecutor: ExecutorService = Executors.newFixedThreadPool(2) { r ->
            Thread(r, "PlatterHttpPrefetch").apply { isDaemon = true }
        }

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
                            AVERROR_EIO
                        } else {
                            val toRead = minOf(bufSize, session.tempBuf.size)
                            val offset = session.positionRef.get()
                            val n = session.source.readAt(offset, session.tempBuf, toRead)
                            if (n <= 0) {
                                val total = session.source.totalSize()
                                if (total > 0L && offset >= total) {
                                    AVERROR_EOF
                                } else {
                                    AVERROR_EIO
                                }
                            } else {
                                buf.position(0)
                                buf.put(session.tempBuf, 0, n)
                                session.positionRef.addAndGet(n.toLong())
                                n
                            }
                        }
                    } catch (_: Throwable) {
                        AVERROR_EIO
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
        val cacheKey: String? = null,
    )

    private val mediaCacheDir = File(cacheDir, "media_cache").apply { mkdirs() }
    private val activeCacheKeys = ConcurrentHashMap.newKeySet<String>()
    private val lastPruneAtMs = AtomicLong(0L)
    private val listeners = CopyOnWriteArrayList<PlaybackBackend.Listener>()
    private val metadataListeners = CopyOnWriteArrayList<(DesktopTrackMetadata?) -> Unit>()
    private val commandLock = Object()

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

    private val pendingSeekMs = AtomicLong(-1L)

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
    private var activeLine: SourceDataLine? = null

    @Volatile
    private var stopSignal = AtomicBoolean(false)

    private class PreparedDecoder(
        val item: QueuedTrack,
        val source: SeekableByteSource,
        val fmtCtx: AVFormatContext,
        val avioCtx: AVIOContext,
        val avioSessionId: Long,
        val opaquePtr: AvioOpaquePointer,
        val streamIdx: Int,
        val codecCtx: AVCodecContext,
        val swrCtx: SwrContext,
        val outChannelLayout: AVChannelLayout,
        val durationMs: Long,
    ) {
        private val closed = AtomicBoolean(false)

        fun close() {
            if (!closed.compareAndSet(false, true)) return
            runCatching { avutil.av_channel_layout_uninit(outChannelLayout) }
            runCatching { outChannelLayout.close() }
            runCatching { swresample.swr_free(swrCtx) }
            runCatching { avcodec.avcodec_free_context(codecCtx) }
            runCatching { avformat.avformat_close_input(fmtCtx) }
            runCatching {
                val bufPtr = avioCtx.buffer()
                if (bufPtr != null && !bufPtr.isNull) {
                    avioCtx.buffer(null)
                    avutil.av_free(bufPtr)
                }
                avformat.avio_context_free(avioCtx)
            }
            if (avioSessionId != 0L) {
                avioSessions.remove(avioSessionId)
            }
            Reference.reachabilityFence(opaquePtr)
            runCatching { source.close() }
        }
    }

    private class PreopenState(
        val item: QueuedTrack,
        val sessionGen: Long,
        val cancelled: AtomicBoolean = AtomicBoolean(false),
        val future: CompletableFuture<PreparedDecoder?> = CompletableFuture(),
    )

    private val preopenLock = Any()
    private var preopenState: PreopenState? = null
    internal val preopenedTransitionsCount = AtomicInteger(0)

    // 3-band + BPM rhythm analyzer matching Android ScrubAudioBufferProcessor
    private val rhythmAnalyzer = AudioRhythmAnalyzer()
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

    override fun removeListener(listener: PlaybackBackend.Listener) {
        listeners.remove(listener)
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
        cacheKey: String?,
    ) {
        var lineToClose: SourceDataLine? = null
        var notifyPlayingChanged: Boolean? = null
        synchronized(commandLock) {
            lineToClose = stopCurrentWorkerLocked()
            val item = QueuedTrack(mediaId, url, title, artist, album, artworkUrl, cacheKey)
            currentItem = item
            nextItem = null
            pendingSeekMs.set(-1L)
            positionMsState = 0L
            durationMsState = 0L
            readyState = false
            bufferingState = false
            notifyPlayingChanged = updatePlayingFlagLocked(false)
            timelineSamples.set(0L)
            resetAudioMetrics()
        }
        closeLineQuietly(lineToClose)
        notifyPlayingChanged?.let { playing -> listeners.forEach { it.onIsPlayingChanged(playing) } }
        notifyMetadataChanged()
    }

    override fun prepare() {
        var startItem: QueuedTrack? = null
        var startGen = 0L
        var startSeek = 0L
        var startStop: AtomicBoolean? = null
        synchronized(commandLock) {
            val item = currentItem ?: return
            if (playbackThread?.isAlive == true) return
            startSeek = pendingSeekMs.getAndSet(-1L).takeIf { it >= 0L } ?: 0L
            val started = prepareWorkerLocked(item, initialSeekMs = startSeek)
            startItem = item
            startGen = started.first
            startStop = started.second
        }
        if (startItem != null && startStop != null) {
            emitState(isBuffering = true, isReady = false, isEnded = false)
            spawnWorkerThread(startItem!!, startSeek, startGen, startStop!!)
        }
    }

    override fun play() {
        var startItem: QueuedTrack? = null
        var startGen = 0L
        var startSeek = 0L
        var startStop: AtomicBoolean? = null
        var notifyPlayingChanged: Boolean? = null
        synchronized(commandLock) {
            playWhenReadyState = true
            val item = currentItem ?: return
            if (playbackThread?.isAlive != true) {
                startSeek = pendingSeekMs.getAndSet(-1L).takeIf { it >= 0L } ?: positionMsState
                val started = prepareWorkerLocked(item, initialSeekMs = startSeek)
                startItem = item
                startGen = started.first
                startStop = started.second
            } else if (readyState) {
                notifyPlayingChanged = updatePlayingFlagLocked(true)
            }
            commandLock.notifyAll()
        }
        if (startItem != null && startStop != null) {
            emitState(isBuffering = true, isReady = false, isEnded = false)
            spawnWorkerThread(startItem!!, startSeek, startGen, startStop!!)
        }
        notifyPlayingChanged?.let { playing -> listeners.forEach { it.onIsPlayingChanged(playing) } }
    }

    override fun pause() {
        var notifyPlayingChanged: Boolean? = null
        synchronized(commandLock) {
            playWhenReadyState = false
            notifyPlayingChanged = updatePlayingFlagLocked(false)
            commandLock.notifyAll()
        }
        notifyPlayingChanged?.let { playing -> listeners.forEach { it.onIsPlayingChanged(playing) } }
    }

    override fun stop() {
        var lineToClose: SourceDataLine? = null
        var notifyPlayingChanged: Boolean? = null
        synchronized(commandLock) {
            playWhenReadyState = false
            lineToClose = stopCurrentWorkerLocked()
            readyState = false
            bufferingState = false
            notifyPlayingChanged = updatePlayingFlagLocked(false)
        }
        closeLineQuietly(lineToClose)
        notifyPlayingChanged?.let { playing -> listeners.forEach { it.onIsPlayingChanged(playing) } }
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        var startItem: QueuedTrack? = null
        var startGen = 0L
        var startStop: AtomicBoolean? = null
        synchronized(commandLock) {
            pendingSeekMs.set(clamped)
            positionMsState = clamped
            timelineSamples.set((clamped * OUTPUT_SAMPLE_RATE) / 1000L)
            if (currentItem != null && playbackThread?.isAlive != true && playWhenReadyState) {
                pendingSeekMs.set(-1L)
                val item = currentItem!!
                val started = prepareWorkerLocked(item, initialSeekMs = clamped)
                startItem = item
                startGen = started.first
                startStop = started.second
            }
            commandLock.notifyAll()
        }
        if (startItem != null && startStop != null) {
            emitState(isBuffering = true, isReady = false, isEnded = false)
            spawnWorkerThread(startItem!!, clamped, startGen, startStop!!)
        }
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        var notifyPlayingChanged: Boolean? = null
        synchronized(commandLock) {
            playWhenReadyState = playWhenReady
            if (!playWhenReady) {
                notifyPlayingChanged = updatePlayingFlagLocked(false)
            } else if (readyState && playbackThread?.isAlive == true) {
                notifyPlayingChanged = updatePlayingFlagLocked(true)
            }
            commandLock.notifyAll()
        }
        notifyPlayingChanged?.let { playing -> listeners.forEach { it.onIsPlayingChanged(playing) } }
    }

    override fun clearMediaItems() {
        var lineToClose: SourceDataLine? = null
        var notifyPlayingChanged: Boolean? = null
        synchronized(commandLock) {
            playWhenReadyState = false
            lineToClose = stopCurrentWorkerLocked()
            currentItem = null
            nextItem = null
            pendingSeekMs.set(-1L)
            positionMsState = 0L
            durationMsState = 0L
            readyState = false
            bufferingState = false
            notifyPlayingChanged = updatePlayingFlagLocked(false)
        }
        closeLineQuietly(lineToClose)
        notifyPlayingChanged?.let { playing -> listeners.forEach { it.onIsPlayingChanged(playing) } }
        notifyMetadataChanged()
    }

    override fun setNextMediaItem(
        mediaId: String,
        url: String,
        title: String,
        artist: String,
        album: String?,
        artworkUrl: String?,
        cacheKey: String?,
    ) {
        val next = QueuedTrack(mediaId, url, title, artist, album, artworkUrl, cacheKey)
        val prev = nextItem
        nextItem = next
        if (prev != null && (prev.mediaId != next.mediaId || prev.url != next.url)) {
            cancelPreopen()
        }
    }

    override fun clearUpcomingMediaItems() {
        nextItem = null
        cancelPreopen()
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

    override suspend fun preloadAudioStream(url: String, cacheKey: String?) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        val effectiveKey = cacheKey?.trim()?.takeIf { it.isNotEmpty() } ?: url
        val sha = MessageDigest.getInstance("SHA-256")
            .digest(effectiveKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        if (activeCacheKeys.contains(sha)) return
        val existingMeta = File(mediaCacheDir, "$sha.meta")
        val existingBin = File(mediaCacheDir, "$sha.bin")
        val expectedLen = existingMeta.takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull() ?: -1L
        if (expectedLen > 0L && existingBin.isFile && existingBin.length() == expectedLen) return

        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            mediaCacheDir.mkdirs()
            val stopped = AtomicBoolean(false)
            val source = runCatching {
                HttpBlockCachedSource(
                    url = url,
                    cacheKey = cacheKey,
                    httpClient = httpClient,
                    cacheDir = mediaCacheDir,
                    callTag = -1L,
                    prefetchExecutor = sharedPrefetchExecutor,
                    activeKeys = activeCacheKeys,
                    shouldStop = { stopped.get() },
                )
            }.getOrNull() ?: return@withContext
            try {
                val buf = ByteArray(128 * 1024)
                var offset = 0L
                while (true) {
                    val active = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive ?: true
                    if (!active) {
                        stopped.set(true)
                        return@withContext
                    }
                    val total = source.totalSize()
                    if (total > 0L && offset >= total) break
                    val read = source.readAt(offset, buf, buf.size)
                    if (read <= 0) break
                    offset += read
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                stopped.set(true)
                throw ce
            } catch (_: Throwable) {
            } finally {
                stopped.set(true)
                runCatching { source.close() }
            }
        }
    }

    fun release() {
        var lineToClose: SourceDataLine? = null
        synchronized(commandLock) {
            playWhenReadyState = false
            lineToClose = stopCurrentWorkerLocked()
        }
        closeLineQuietly(lineToClose)
    }

    private fun closeLineQuietly(ln: SourceDataLine?) {
        if (ln == null) return
        runCatching { ln.stop() }
        runCatching { ln.flush() }
        runCatching { ln.close() }
    }

    private fun stopCurrentWorkerLocked(): SourceDataLine? {
        val prevGen = sessionGeneration
        sessionGeneration++
        stopSignal.set(true)
        cancelPreopen()
        val lineToClose = activeLine
        activeLine = null
        cancelCallsForGeneration(prevGen)
        playbackThread?.interrupt()
        playbackThread = null
        commandLock.notifyAll()
        return lineToClose
    }

    private fun cancelPreopen() {
        val stale = synchronized(preopenLock) {
            preopenState.also { preopenState = null }
        } ?: return
        stale.cancelled.set(true)
        if (stale.future.isDone) {
            runCatching { stale.future.getNow(null)?.close() }
        } else {
            stale.future.whenComplete { decoded, _ ->
                runCatching { decoded?.close() }
            }
        }
    }

    private fun maybeStartNextPreopen(gen: Long, localStop: AtomicBoolean) {
        val candidate = nextItem ?: return
        if (localStop.get() || sessionGeneration != gen) return
        val state = synchronized(preopenLock) {
            val existing = preopenState
            if (existing != null &&
                !existing.cancelled.get() &&
                existing.sessionGen == gen &&
                existing.item.mediaId == candidate.mediaId &&
                existing.item.url == candidate.url
            ) {
                return
            }
            PreopenState(item = candidate, sessionGen = gen).also { next ->
                existing?.let { old ->
                    old.cancelled.set(true)
                    old.future.whenComplete { decoded, _ -> runCatching { decoded?.close() } }
                }
                preopenState = next
            }
        }
        sharedPrefetchExecutor.execute {
            val shouldStop = { state.cancelled.get() || localStop.get() || sessionGeneration != gen }
            if (shouldStop()) {
                state.future.complete(null)
                return@execute
            }
            val opened = runCatching {
                openPreparedDecoder(candidate, gen, shouldStop)
            }.getOrNull()
            if (opened != null && shouldStop()) {
                opened.close()
                state.future.complete(null)
            } else {
                state.future.complete(opened)
            }
        }
    }

    private fun takePreopenedDecoder(
        item: QueuedTrack,
        gen: Long,
        localStop: AtomicBoolean,
    ): PreparedDecoder? {
        val state = synchronized(preopenLock) {
            val cur = preopenState
            if (cur != null &&
                !cur.cancelled.get() &&
                cur.sessionGen == gen &&
                cur.item.mediaId == item.mediaId &&
                cur.item.url == item.url
            ) {
                preopenState = null
                cur
            } else {
                null
            }
        } ?: return null

        val decoded = runCatching {
            while (!state.future.isDone && !localStop.get() && sessionGeneration == gen) {
                runCatching { state.future.get(50L, TimeUnit.MILLISECONDS) }.onSuccess { return@runCatching it }
            }
            if (localStop.get() || sessionGeneration != gen) null else state.future.getNow(null)
        }.getOrNull()

        if (decoded != null && (localStop.get() || sessionGeneration != gen)) {
            decoded.close()
            return null
        }
        if (decoded == null) {
            state.cancelled.set(true)
            state.future.whenComplete { lateDecoded, _ -> runCatching { lateDecoded?.close() } }
        }
        return decoded
    }

    private fun cancelCallsForGeneration(gen: Long) {
        for (call in httpClient.dispatcher.queuedCalls()) {
            if (call.request().tag(Long::class.javaObjectType) == gen) {
                call.cancel()
            }
        }
        for (call in httpClient.dispatcher.runningCalls()) {
            if (call.request().tag(Long::class.javaObjectType) == gen) {
                call.cancel()
            }
        }
    }

    private fun updatePlayingFlagLocked(playing: Boolean): Boolean? {
        if (playingState == playing) return null
        playingState = playing
        if (!playing) {
            scrubAudioBuffer.updateRhythm(AudioRhythmSnapshot.ZERO)
        }
        return playing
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
        rhythmAnalyzer.reset(OUTPUT_SAMPLE_RATE)
        scrubAudioBuffer.updateRhythm(AudioRhythmSnapshot.ZERO)
    }

    private fun prepareWorkerLocked(item: QueuedTrack, initialSeekMs: Long): Pair<Long, AtomicBoolean> {
        val gen = ++sessionGeneration
        val localStop = AtomicBoolean(false)
        stopSignal = localStop
        return gen to localStop
    }

    private fun spawnWorkerThread(
        item: QueuedTrack,
        initialSeekMs: Long,
        gen: Long,
        localStop: AtomicBoolean,
    ) {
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
        val lineRef = java.util.concurrent.atomic.AtomicReference<SourceDataLine?>(null)

        try {
            val initialLine = openStereoOutputLine()
            val aborted = synchronized(commandLock) {
                if (localStop.get() || sessionGeneration != gen) {
                    true
                } else {
                    lineRef.set(initialLine)
                    activeLine = initialLine
                    false
                }
            }
            if (aborted) {
                closeLineQuietly(initialLine)
                return
            }

            while (!localStop.get() && sessionGeneration == gen) {
                val endedNaturally = decodeAndPlaySingleItem(
                    item = activeItem,
                    initialSeekMs = activeSeekMs,
                    gen = gen,
                    localStop = localStop,
                    lineRef = lineRef,
                )
                if (!endedNaturally || localStop.get() || sessionGeneration != gen) {
                    break
                }

                val upcoming = synchronized(commandLock) {
                    if (localStop.get() || sessionGeneration != gen) {
                        null
                    } else {
                        nextItem?.also {
                            nextItem = null
                            currentItem = it
                        }
                    }
                }
                if (upcoming != null) {
                    activeItem = upcoming
                    activeSeekMs = 0L
                    positionMsState = 0L
                    durationMsState = 0L
                    timelineSamples.set(0L)
                    scrubAudioBuffer.reset(upcoming.mediaId, OUTPUT_SAMPLE_RATE)
                    resetAudioMetrics()
                    notifyMetadataChanged()
                    listeners.forEach { it.onAutoTransition(upcoming.mediaId) }
                } else {
                    var notifyEndedPlaying: Boolean? = null
                    var emitEnded = false
                    synchronized(commandLock) {
                        if (sessionGeneration == gen) {
                            playWhenReadyState = false
                            notifyEndedPlaying = updatePlayingFlagLocked(false)
                            emitEnded = true
                        }
                    }
                    notifyEndedPlaying?.let { playing -> listeners.forEach { it.onIsPlayingChanged(playing) } }
                    if (emitEnded) {
                        emitState(isBuffering = false, isReady = false, isEnded = true)
                    }
                    break
                }
            }
        } catch (t: Throwable) {
            if (!localStop.get() && sessionGeneration == gen) {
                var notifyErrPlaying: Boolean? = null
                synchronized(commandLock) {
                    playWhenReadyState = false
                    notifyErrPlaying = updatePlayingFlagLocked(false)
                    bufferingState = false
                }
                notifyErrPlaying?.let { playing -> listeners.forEach { it.onIsPlayingChanged(playing) } }
                listeners.forEach { it.onPlayerError(t.message ?: t.javaClass.simpleName) }
            }
        } finally {
            val latestLine = lineRef.get()
            synchronized(commandLock) {
                if (activeLine === latestLine) {
                    activeLine = null
                }
            }
            closeLineQuietly(latestLine)
        }
    }

    private fun openPreparedDecoder(
        item: QueuedTrack,
        gen: Long,
        shouldStop: () -> Boolean,
    ): PreparedDecoder {
        var source: SeekableByteSource? = null
        var fmtCtx: AVFormatContext? = null
        var avioCtx: AVIOContext? = null
        var ioBufferPtr: BytePointer? = null
        var avioSessionId = 0L
        var opaquePtr: AvioOpaquePointer? = null
        var codecCtx: AVCodecContext? = null
        var swrCtx: SwrContext? = null
        val outChannelLayout = AVChannelLayout()

        try {
            source = openSeekableSource(item.url, item.cacheKey, gen, shouldStop)
            val src = source

            val mallocPtr = avutil.av_malloc(AVIO_BUFFER_SIZE.toLong())
            if (mallocPtr == null || mallocPtr.isNull) {
                error("Failed to allocate AVIO buffer")
            }
            ioBufferPtr = BytePointer(mallocPtr)
            val positionRef = AtomicLong(0L)
            val sessionId = nextAvioSessionId.getAndIncrement()
            avioSessions[sessionId] = AvioSession(src, positionRef, shouldStop)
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

            val tb = stream.time_base()
            val streamDurUs = if (stream.duration() > 0L && tb.num() > 0 && tb.den() > 0) {
                avutil.av_rescale(stream.duration(), tb.num().toLong() * 1_000_000L, tb.den().toLong())
            } else if (fmtCtx.duration() > 0L) {
                fmtCtx.duration()
            } else {
                0L
            }
            val durMs = (streamDurUs / 1000L).coerceAtLeast(0L)

            return PreparedDecoder(
                item = item,
                source = src,
                fmtCtx = fmtCtx,
                avioCtx = avioCtx,
                avioSessionId = avioSessionId,
                opaquePtr = opaquePtr,
                streamIdx = streamIdx,
                codecCtx = codecCtx,
                swrCtx = swrCtx,
                outChannelLayout = outChannelLayout,
                durationMs = durMs,
            )
        } catch (t: Throwable) {
            runCatching { avutil.av_channel_layout_uninit(outChannelLayout) }
            runCatching { outChannelLayout.close() }
            swrCtx?.let { runCatching { swresample.swr_free(it) } }
            codecCtx?.let { runCatching { avcodec.avcodec_free_context(it) } }
            fmtCtx?.let { runCatching { avformat.avformat_close_input(it) } }
            avioCtx?.let {
                runCatching {
                    val bufPtr = it.buffer()
                    if (bufPtr != null && !bufPtr.isNull) {
                        it.buffer(null)
                        avutil.av_free(bufPtr)
                    }
                    avformat.avio_context_free(it)
                }
            }
            ioBufferPtr?.let { if (!it.isNull) runCatching { avutil.av_free(it) } }
            if (avioSessionId != 0L) {
                avioSessions.remove(avioSessionId)
            }
            Reference.reachabilityFence(opaquePtr)
            runCatching { source?.close() }
            throw t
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
        lineRef: java.util.concurrent.atomic.AtomicReference<SourceDataLine?>,
    ): Boolean {
        var decoder: PreparedDecoder? = null
        var packet: AVPacket? = null
        var frame: AVFrame? = null
        var outStereoBuf: BytePointer? = null
        var outPtrArray: PointerPointer<BytePointer>? = null

        try {
            val preopened = takePreopenedDecoder(item, gen, localStop)
            if (preopened != null) {
                preopenedTransitionsCount.incrementAndGet()
                decoder = preopened
            } else {
                decoder = openPreparedDecoder(item, gen) { localStop.get() || sessionGeneration != gen }
            }
            val activeDecoder = decoder
            val fmtCtx = activeDecoder.fmtCtx
            val streamIdx = activeDecoder.streamIdx
            val stream = fmtCtx.streams(streamIdx)
            val codecCtx = activeDecoder.codecCtx
            val swrCtx = activeDecoder.swrCtx
            val durMs = activeDecoder.durationMs
            if (durMs > 0L) {
                durationMsState = durMs
            }

            var seekSkipTargetMs = -1L
            if (initialSeekMs > 0L) {
                performSeek(fmtCtx, codecCtx, swrCtx, streamIdx, initialSeekMs)
                positionMsState = initialSeekMs
                timelineSamples.set((initialSeekMs * OUTPUT_SAMPLE_RATE) / 1000L)
                seekSkipTargetMs = initialSeekMs
            }

            var readyPlayingNotify: Boolean? = null
            val abortedReady = synchronized(commandLock) {
                if (localStop.get() || sessionGeneration != gen) {
                    true
                } else {
                    readyPlayingNotify = updatePlayingFlagLocked(playWhenReadyState)
                    false
                }
            }
            if (abortedReady) return false
            emitState(isBuffering = false, isReady = true, isEnded = false)
            readyPlayingNotify?.let { playing -> listeners.forEach { it.onIsPlayingChanged(playing) } }

            packet = avcodec.av_packet_alloc() ?: error("Failed to allocate AVPacket")
            frame = avutil.av_frame_alloc() ?: error("Failed to allocate AVFrame")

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
            var syncWallNs = System.nanoTime()
            var syncWrittenAudioMs = 0.0
            var fastDrainStreak = 0

            fun resetPacingClock() {
                syncWallNs = System.nanoTime()
                syncWrittenAudioMs = 0.0
                fastDrainStreak = 0
            }

            fun reopenOutputLine(): SourceDataLine? {
                val oldLine = lineRef.get()
                closeLineQuietly(oldLine)
                val replacement = openStereoOutputLine()
                val keep = synchronized(commandLock) {
                    if (localStop.get() || sessionGeneration != gen) {
                        false
                    } else {
                        lineRef.set(replacement)
                        activeLine = replacement
                        true
                    }
                }
                if (!keep) {
                    closeLineQuietly(replacement)
                    return null
                }
                resetPacingClock()
                return replacement
            }

            fun waitWhilePaused(): Boolean {
                var wasPaused = false
                while (true) {
                    var notifyChanged: Boolean? = null
                    var resultReady: Boolean? = null
                    synchronized(commandLock) {
                        if (localStop.get() || sessionGeneration != gen) {
                            resultReady = false
                        } else if (!playWhenReadyState && pendingSeekMs.get() < 0L) {
                            if (!wasPaused) {
                                wasPaused = true
                                notifyChanged = updatePlayingFlagLocked(false)
                                runCatching { lineRef.get()?.stop() }
                            }
                            runCatching { commandLock.wait(250L) }
                        } else {
                            if (wasPaused && playWhenReadyState) {
                                runCatching { lineRef.get()?.start() }
                                notifyChanged = updatePlayingFlagLocked(true)
                            } else if (!playingState && playWhenReadyState) {
                                notifyChanged = updatePlayingFlagLocked(true)
                            }
                            resultReady = true
                        }
                    }
                    notifyChanged?.let { playing -> listeners.forEach { it.onIsPlayingChanged(playing) } }
                    resultReady?.let { ready ->
                        if (ready && wasPaused) resetPacingClock()
                        return ready
                    }
                }
            }

            while (!localStop.get() && sessionGeneration == gen) {
                val pending = pendingSeekMs.getAndSet(-1L)
                if (pending >= 0L) {
                    reachedEof = false
                    lineRef.get()?.flush()
                    performSeek(fmtCtx, codecCtx, swrCtx, streamIdx, pending)
                    positionMsState = pending
                    timelineSamples.set((pending * OUTPUT_SAMPLE_RATE) / 1000L)
                    seekSkipTargetMs = pending
                    fractionalFramePos = 0.0
                    resetPacingClock()
                }

                if (!waitWhilePaused()) return false

                if (reachedEof) {
                    if (nextItem == null) {
                        lineRef.get()?.drain()
                    }
                    return true
                }

                if (nextItem != null && (durMs <= 0L || durMs - positionMsState <= PREOPEN_LEAD_MS)) {
                    maybeStartNextPreopen(gen, localStop)
                }

                val readErr = avformat.av_read_frame(fmtCtx, packet)
                if (readErr == AVERROR_EOF) {
                    reachedEof = true
                    maybeStartNextPreopen(gen, localStop)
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
                    if (sendRes < 0 && sendRes != AVERROR_EAGAIN) {
                        continue
                    }
                }

                while (!localStop.get() && sessionGeneration == gen) {
                    if (pendingSeekMs.get() >= 0L) break
                    if (!waitWhilePaused()) return false
                    if (pendingSeekMs.get() >= 0L) break

                    val recvRes = avcodec.avcodec_receive_frame(codecCtx, frame)
                    if (recvRes == AVERROR_EAGAIN || recvRes == AVERROR_EOF) {
                        break
                    }
                    if (recvRes < 0) break

                    val framePts = frame.best_effort_timestamp()
                    val framePtsMs = if (framePts != avutil.AV_NOPTS_VALUE && streamTimeBase.num() > 0 && streamTimeBase.den() > 0) {
                        avutil.av_rescale(framePts, streamTimeBase.num().toLong() * 1000L, streamTimeBase.den().toLong())
                    } else {
                        -1L
                    }
                    if (seekSkipTargetMs >= 0L && framePtsMs >= 0L) {
                        val frameDurMs = (frame.nb_samples().toLong() * 1000L) /
                            codecCtx.sample_rate().toLong().coerceAtLeast(8_000L)
                        if (framePtsMs + frameDurMs < seekSkipTargetMs) {
                            avutil.av_frame_unref(frame)
                            continue
                        }
                        seekSkipTargetMs = -1L
                        timelineSamples.set((framePtsMs * OUTPUT_SAMPLE_RATE) / 1000L)
                    } else if (seekSkipTargetMs >= 0L) {
                        seekSkipTargetMs = -1L
                    }
                    if (framePtsMs >= 0L) {
                        positionMsState = framePtsMs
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

                    // Convert LE bytes -> ShortArray & feed ScrubAudioBuffer + rhythm analyzer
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
                    }

                    val endSamples = timelineSamples.addAndGet(convertedFrames.toLong())
                    val endMs = (endSamples * 1000L) / OUTPUT_SAMPLE_RATE
                    scrubAudioBuffer.appendPcm16(monoScratch, convertedFrames, endMs)
                    if (framePts == avutil.AV_NOPTS_VALUE) {
                        positionMsState = endMs
                    }

                    val rhythm = rhythmAnalyzer.analyzePcm16(monoScratch, convertedFrames, OUTPUT_SAMPLE_RATE)
                    scrubAudioBuffer.updateRhythm(rhythm)

                    if (pendingSeekMs.get() >= 0L || localStop.get() || sessionGeneration != gen) {
                        break
                    }
                    if (!waitWhilePaused()) return false
                    if (pendingSeekMs.get() >= 0L) break

                    // Linear-interpolated variable-speed resampling & software volume scaling
                    val speed = speedState.toDouble()
                    val vol = volumeState
                    val outBytesToWrite: Int
                    val writeBuffer: ByteArray
                    if (abs(speed - 1.0) < 0.002) {
                        fractionalFramePos = 0.0
                        if (abs(vol - 1.0f) < 0.005f) {
                            writeBuffer = outByteArray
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
                            writeBuffer = resampledOutBytes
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
                        writeBuffer = resampledOutBytes
                        outBytesToWrite = outIdx * 4
                    }
                    prevL = pcmShorts[(convertedFrames - 1) * 2].toInt()
                    prevR = pcmShorts[(convertedFrames - 1) * 2 + 1].toInt()

                    if (outBytesToWrite > 0) {
                        var currentLine = lineRef.get()
                        if (currentLine != null) {
                            var writtenTotal = 0
                            var stalledWriteMs = 0L
                            while (writtenTotal < outBytesToWrite &&
                                !localStop.get() &&
                                sessionGeneration == gen &&
                                pendingSeekMs.get() < 0L
                            ) {
                                val written = runCatching {
                                    currentLine!!.write(writeBuffer, writtenTotal, outBytesToWrite - writtenTotal)
                                }.getOrDefault(-1)
                                if (written <= 0) {
                                    if (!waitWhilePaused()) return false
                                    if (pendingSeekMs.get() >= 0L) break
                                    stalledWriteMs += 10L
                                    if (written < 0 || stalledWriteMs >= 400L) {
                                        currentLine = reopenOutputLine()
                                        stalledWriteMs = 0L
                                        if (currentLine == null) break
                                    } else {
                                        Thread.sleep(10L)
                                    }
                                } else {
                                    writtenTotal += written
                                    stalledWriteMs = 0L
                                }
                            }
                        }
                        val chunkAudioMs = (outBytesToWrite.toDouble() / (OUTPUT_CHANNELS * 2.0) * 1000.0) /
                            OUTPUT_SAMPLE_RATE.toDouble() / speed.coerceAtLeast(0.5)
                        if (lineRef.get() == null) {
                            val sleepMs = chunkAudioMs.toLong()
                            if (sleepMs > 0L) Thread.sleep(sleepMs)
                        } else if (chunkAudioMs > 0.0) {
                            syncWrittenAudioMs += chunkAudioMs
                            val elapsedWallMs = (System.nanoTime() - syncWallNs) / 1_000_000.0
                            val aheadMs = syncWrittenAudioMs - elapsedWallMs
                            if (aheadMs > 450.0) {
                                fastDrainStreak++
                                Thread.sleep(((aheadMs - 140.0).toLong()).coerceIn(5L, 120L))
                                if (fastDrainStreak >= 4) {
                                    reopenOutputLine()
                                }
                            } else if (aheadMs <= 220.0) {
                                fastDrainStreak = 0
                            }
                        }
                    }
                }
            }
            return false
        } finally {
            outPtrArray?.deallocate()
            outStereoBuf?.deallocate()
            frame?.let { avutil.av_frame_free(it) }
            packet?.let { avcodec.av_packet_free(it) }
            decoder?.close()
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
            avutil.av_rescale(targetMs, tb.den().toLong(), tb.num().toLong() * 1000L)
        } else {
            avutil.av_rescale(targetMs, avutil.AV_TIME_BASE.toLong(), 1000L)
        }
        val seekIdx = if (tb.num() > 0 && tb.den() > 0) streamIdx else -1
        avformat.av_seek_frame(fmtCtx, seekIdx, targetTs.coerceAtLeast(0L), avformat.AVSEEK_FLAG_BACKWARD)
        avcodec.avcodec_flush_buffers(codecCtx)
        // Drain any stale swresample buffered samples
        swresample.swr_drop_output(swrCtx, Int.MAX_VALUE)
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
        try {
            line.open(format, bufferBytes)
            line.start()
            line
        } catch (t: Throwable) {
            runCatching { line.close() }
            throw t
        }
    }.getOrNull()

    private fun openSeekableSource(
        url: String,
        cacheKey: String?,
        gen: Long,
        shouldStop: () -> Boolean,
    ): SeekableByteSource {
        if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
            scheduleAsyncCachePrune()
            val lower = url.lowercase()
            if (lower.contains(".m3u8") || lower.contains("/v1/sc/hls")) {
                return HlsMediaPlaylistSource(
                    playlistUrl = url,
                    cacheKey = cacheKey,
                    httpClient = httpClient,
                    cacheDir = mediaCacheDir,
                    callTag = gen,
                    downloadExecutor = sharedPrefetchExecutor,
                    activeKeys = activeCacheKeys,
                    shouldStop = shouldStop,
                )
            }
            return HttpBlockCachedSource(
                url = url,
                cacheKey = cacheKey,
                httpClient = httpClient,
                cacheDir = mediaCacheDir,
                callTag = gen,
                prefetchExecutor = sharedPrefetchExecutor,
                activeKeys = activeCacheKeys,
                shouldStop = shouldStop,
            )
        }
        val localFile = if (url.startsWith("file:", ignoreCase = true)) {
            File(URI(url))
        } else {
            File(url)
        }
        return LocalFileSeekableSource(localFile)
    }

    private fun scheduleAsyncCachePrune() {
        val now = System.currentTimeMillis()
        val prev = lastPruneAtMs.get()
        if (now - prev < 30_000L || !lastPruneAtMs.compareAndSet(prev, now)) return
        runCatching {
            sharedPrefetchExecutor.execute {
                pruneMediaCacheIfNeeded()
            }
        }
    }

    private fun pruneMediaCacheIfNeeded() {
        runCatching {
            val allFiles = mediaCacheDir.listFiles()?.toList().orEmpty()
            var total = allFiles.sumOf { it.length() }
            if (total <= MAX_CACHE_BYTES) return
            val binFiles = allFiles
                .filter { it.extension == "bin" && !activeCacheKeys.contains(it.nameWithoutExtension) }
                .sortedBy { it.lastModified() }
            for (bin in binFiles) {
                if (total <= (MAX_CACHE_BYTES * 3) / 4) break
                val stem = bin.nameWithoutExtension
                if (activeCacheKeys.contains(stem)) continue
                val meta = File(mediaCacheDir, "$stem.meta")
                val binSize = bin.length()
                val metaSize = if (meta.isFile) meta.length() else 0L
                if (bin.delete()) {
                    total -= binSize
                    if (meta.delete()) {
                        total -= metaSize
                    }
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
    cacheKey: String?,
    private val httpClient: OkHttpClient,
    cacheDir: File,
    private val callTag: Long,
    private val prefetchExecutor: ExecutorService,
    private val activeKeys: MutableSet<String>,
    private val shouldStop: () -> Boolean,
) : SeekableByteSource {
    companion object {
        private const val BLOCK_SIZE = 256 * 1024 // 256 KB
        private const val FETCH_BLOCKS = 2        // 512 KB per HTTP range fetch
    }

    private val key = sha256Hex(cacheKey?.trim()?.takeIf { it.isNotEmpty() } ?: url)
    private val cacheFile = File(cacheDir, "$key.bin")
    private val metaFile = File(cacheDir, "$key.meta")
    private val lock = Object()
    private val raf: RandomAccessFile
    private val completedBlocks = BitSet()
    private val inFlightBlocks = BitSet()

    @Volatile
    private var closed = false

    @Volatile
    private var totalBytes: Long = -1L

    @Volatile
    private var rangeSupported = true

    init {
        activeKeys.add(key)
        raf = RandomAccessFile(cacheFile, "rw")
        try {
            loadOrProbeInitial()
        } catch (t: Throwable) {
            close()
            throw t
        }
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
            val fileLen = raf.length()
            if (offset >= fileLen) {
                error("Missing audio bytes at offset=$offset fileLen=$fileLen total=$total")
            }
            raf.seek(offset)
            val read = raf.read(dest, 0, avail)
            if (read <= 0) {
                error("Short audio cache read at offset=$offset fileLen=$fileLen total=$total")
            }
            return read
        }
    }

    private fun ensureBlock(blockIdx: Int) {
        var claimedMask = 0
        var hasClaim = false
        while (!closed && !shouldStop()) {
            synchronized(lock) {
                if (closed || completedBlocks.get(blockIdx)) return
                if (!inFlightBlocks.get(blockIdx)) {
                    for (i in 0 until FETCH_BLOCKS) {
                        val b = blockIdx + i
                        if (!completedBlocks.get(b) && !inFlightBlocks.get(b)) {
                            inFlightBlocks.set(b)
                            claimedMask = claimedMask or (1 shl i)
                        }
                    }
                    hasClaim = true
                } else {
                    runCatching { lock.wait(50L) }
                }
            }
            if (hasClaim) break
        }
        if (!hasClaim) return
        try {
            var lastErr: Throwable? = null
            for (attempt in 0..2) {
                if (closed || shouldStop()) return
                val res = runCatching {
                    fetchBlockRange(startBlock = blockIdx, blockCount = FETCH_BLOCKS)
                }
                if (res.isSuccess) {
                    lastErr = null
                    break
                }
                lastErr = res.exceptionOrNull()
                if (attempt < 2 && !closed && !shouldStop()) {
                    runCatching { Thread.sleep(if (attempt == 0) 150L else 450L) }
                }
            }
            if (lastErr != null) throw lastErr
            if (rangeSupported) {
                val ok = synchronized(lock) {
                    val total = totalBytes
                    completedBlocks.get(blockIdx) || (total in 1L..((blockIdx.toLong() + 1L) * BLOCK_SIZE) && raf.length() > blockIdx.toLong() * BLOCK_SIZE)
                }
                if (!ok && !closed && !shouldStop()) {
                    error("Incomplete audio block $blockIdx after fetch")
                }
            }
        } finally {
            synchronized(lock) {
                for (i in 0 until FETCH_BLOCKS) {
                    if ((claimedMask and (1 shl i)) != 0) {
                        inFlightBlocks.clear(blockIdx + i)
                    }
                }
                lock.notifyAll()
            }
        }
    }

    private fun schedulePrefetch(blockIdx: Int) {
        synchronized(lock) {
            if (closed || shouldStop() || completedBlocks.get(blockIdx) || inFlightBlocks.get(blockIdx)) return
            inFlightBlocks.set(blockIdx)
        }
        val submitted = runCatching {
            prefetchExecutor.execute {
                try {
                    if (!closed && !shouldStop()) {
                        val needed = synchronized(lock) { !closed && !completedBlocks.get(blockIdx) }
                        if (needed) {
                            fetchBlockRange(startBlock = blockIdx, blockCount = 1)
                        }
                    }
                } catch (_: Throwable) {
                } finally {
                    synchronized(lock) {
                        inFlightBlocks.clear(blockIdx)
                        lock.notifyAll()
                    }
                }
            }
            true
        }.getOrDefault(false)
        if (!submitted) {
            synchronized(lock) {
                inFlightBlocks.clear(blockIdx)
                lock.notifyAll()
            }
        }
    }

    private fun fetchBlockRange(startBlock: Int, blockCount: Int) {
        if (closed || shouldStop()) return
        val startByte = startBlock.toLong() * BLOCK_SIZE
        val knownTotal = totalBytes
        if (knownTotal >= 0L && startByte >= knownTotal) return

        val desiredEnd = startByte + (blockCount.toLong() * BLOCK_SIZE) - 1L
        val endByte = if (knownTotal > 0L) minOf(desiredEnd, knownTotal - 1L) else desiredEnd

        val req = Request.Builder()
            .url(url)
            .tag(Long::class.javaObjectType, callTag)
            .header("Range", "bytes=$startByte-$endByte")
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 416) {
                if (knownTotal > 0L && startByte >= knownTotal) {
                    return
                }
                error("HTTP 416 fetching audio range $startByte-$endByte")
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
                val buf = ByteArray(32 * 1024)
                var writePos = startByte
                body.byteStream().use { input ->
                    while (!closed && !shouldStop()) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        synchronized(lock) {
                            if (closed) return
                            raf.seek(writePos)
                            raf.write(buf, 0, n)
                            writePos += n
                        }
                    }
                }
                if (closed || shouldStop()) return
                if (writePos == startByte) {
                    error("Empty HTTP 206 audio range $startByte-$endByte")
                }
                synchronized(lock) {
                    if (closed) return
                    val endWritten = writePos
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
                    while (!closed && !shouldStop()) {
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
                if (!closed && !shouldStop() && pos > 0L) {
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
            runCatching {
                val tmp = File(metaFile.parentFile, "${metaFile.name}.tmp")
                tmp.writeText(total.toString())
                if (!tmp.renameTo(metaFile)) {
                    metaFile.writeText(total.toString())
                    tmp.delete()
                }
            }
        }
    }

    override fun close() {
        closed = true
        activeKeys.remove(key)
        synchronized(lock) {
            lock.notifyAll()
            runCatching { raf.close() }
        }
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Streams an HLS media playlist (.m3u8) into a cached local byte stream for FFmpeg custom AVIO.
 */
private class HlsMediaPlaylistSource(
    private val playlistUrl: String,
    cacheKey: String?,
    private val httpClient: OkHttpClient,
    cacheDir: File,
    private val callTag: Long,
    private val downloadExecutor: ExecutorService,
    private val activeKeys: MutableSet<String>,
    private val shouldStop: () -> Boolean,
) : SeekableByteSource {
    private val key = "hls_" + sha256Hex(cacheKey?.trim()?.takeIf { it.isNotEmpty() } ?: playlistUrl)
    private val cacheFile = File(cacheDir, "$key.bin")
    private val metaFile = File(cacheDir, "$key.meta")
    private val lock = Object()
    private val raf: RandomAccessFile

    @Volatile
    private var closed = false

    @Volatile
    private var totalBytes: Long = -1L

    @Volatile
    private var writtenBytes: Long = 0L

    @Volatile
    private var downloadDone = false

    @Volatile
    private var downloadError: Throwable? = null

    init {
        activeKeys.add(key)
        raf = RandomAccessFile(cacheFile, "rw")
        try {
            loadOrStartDownload()
        } catch (t: Throwable) {
            close()
            throw t
        }
    }

    private fun fetchText(url: String): String {
        val req = Request.Builder().url(url).tag(Long::class.javaObjectType, callTag).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} fetching HLS playlist")
            return resp.body?.string().orEmpty()
        }
    }

    private fun appendSegment(segmentUrl: String) {
        val req = Request.Builder().url(segmentUrl).tag(Long::class.javaObjectType, callTag).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} fetching HLS segment")
            val body = resp.body ?: error("Empty HLS segment")
            val buf = ByteArray(32 * 1024)
            body.byteStream().use { input ->
                while (!closed && !shouldStop()) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    synchronized(lock) {
                        if (closed) return
                        raf.seek(writtenBytes)
                        raf.write(buf, 0, n)
                        writtenBytes += n
                        lock.notifyAll()
                    }
                }
            }
        }
    }

    private fun loadOrStartDownload() {
        val existingLen = metaFile.takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() ?: -1L
        if (existingLen > 0L && cacheFile.exists() && cacheFile.length() == existingLen) {
            writtenBytes = existingLen
            totalBytes = existingLen
            downloadDone = true
            cacheFile.setLastModified(System.currentTimeMillis())
            return
        }

        synchronized(lock) {
            raf.setLength(0L)
            writtenBytes = 0L
        }

        var manifestUrl = playlistUrl
        var parsed = SoundCloudHlsParser.parse(fetchText(manifestUrl), manifestUrl)
        if (parsed.isMasterPlaylist && parsed.variantUrls.isNotEmpty()) {
            manifestUrl = parsed.variantUrls.first()
            parsed = SoundCloudHlsParser.parse(fetchText(manifestUrl), manifestUrl)
        }
        val allUrls = buildList {
            parsed.initSegmentUrl?.let(::add)
            addAll(parsed.segmentUrls)
        }
        if (allUrls.isEmpty()) error("Empty HLS segment list")

        // Synchronously fetch init + first audio segment so FFmpeg header probe succeeds immediately.
        val bootstrapCount = if (parsed.initSegmentUrl != null && allUrls.size > 1) 2 else 1
        for (i in 0 until bootstrapCount) {
            if (closed || shouldStop()) error("HLS aborted")
            appendSegment(allUrls[i])
        }
        if (bootstrapCount >= allUrls.size) {
            finishDownloadLocked()
            return
        }

        downloadExecutor.execute {
            try {
                for (i in bootstrapCount until allUrls.size) {
                    if (closed || shouldStop()) return@execute
                    appendSegment(allUrls[i])
                }
                if (!closed && !shouldStop()) {
                    finishDownloadLocked()
                }
            } catch (t: Throwable) {
                synchronized(lock) {
                    downloadError = t
                    downloadDone = true
                    lock.notifyAll()
                }
            }
        }
    }

    private fun finishDownloadLocked() {
        synchronized(lock) {
            val len = writtenBytes
            totalBytes = len
            downloadDone = true
            if (len > 0L) {
                runCatching {
                    val tmp = File(metaFile.parentFile, "${metaFile.name}.tmp")
                    tmp.writeText(len.toString())
                    if (!tmp.renameTo(metaFile)) {
                        metaFile.writeText(len.toString())
                        tmp.delete()
                    }
                }
            }
            lock.notifyAll()
        }
    }

    override fun totalSize(): Long = totalBytes

    override fun readAt(offset: Long, dest: ByteArray, length: Int): Int {
        if (closed || offset < 0L || length <= 0) return 0
        synchronized(lock) {
            while (!closed && !shouldStop() && writtenBytes <= offset && !downloadDone) {
                runCatching { lock.wait(50L) }
            }
            downloadError?.let { if (writtenBytes <= offset) throw it }
            if (closed || offset >= writtenBytes) return 0
            val avail = minOf(length.toLong(), writtenBytes - offset).toInt()
            if (avail <= 0) return 0
            raf.seek(offset)
            return raf.read(dest, 0, avail).coerceAtLeast(0)
        }
    }

    override fun close() {
        closed = true
        activeKeys.remove(key)
        synchronized(lock) {
            lock.notifyAll()
            runCatching { raf.close() }
        }
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
