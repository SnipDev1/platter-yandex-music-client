package com.platter.music.playback

import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.platter.music.PlatterApp
import com.platter.music.platform.PlaybackBackend
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class AndroidMedia3PlaybackBackend(
    private val app: PlatterApp,
) : PlaybackBackend {
    private val context: Context = app
    private val listeners = CopyOnWriteArrayList<PlaybackBackend.Listener>()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var mediaController: MediaController? = null

    @Volatile
    private var cachedVolume: Float = 1f

    @Volatile
    private var controllerReady = CompletableDeferred<MediaController>()

    private val isConnectingService = AtomicBoolean(false)

    @Volatile
    private var reconnectAttempts: Int = 0

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            listeners.forEach { it.onIsPlayingChanged(isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            listeners.forEach {
                it.onPlaybackStateChanged(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    isReady = playbackState == Player.STATE_READY,
                    isEnded = playbackState == Player.STATE_ENDED,
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val msg = error.localizedMessage ?: error.errorCodeName
            listeners.forEach { it.onPlayerError(msg) }
        }
    }

    init {
        app.onServiceAutoTransition = { mediaId ->
            listeners.forEach { it.onAutoTransition(mediaId) }
        }
        Handler(Looper.getMainLooper()).post { connectService() }
    }

    private fun connectService() {
        if (mediaController?.isConnected == true) return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { connectService() }
            return
        }
        if (!isConnectingService.compareAndSet(false, true)) return
        val token = SessionToken(context, ComponentName(context, PlatterPlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setConnectionHints(
                Bundle().apply {
                    putBoolean(PlatterPlaybackService.EXTRA_INTERNAL_CONTROLLER, true)
                },
            )
            .setListener(
                object : MediaController.Listener {
                    override fun onDisconnected(controller: MediaController) {
                        if (mediaController === controller) {
                            controller.removeListener(playerListener)
                            mediaController = null
                            if (controllerReady.isCompleted) {
                                controllerReady = CompletableDeferred()
                            }
                            listeners.forEach {
                                it.onIsPlayingChanged(false)
                                it.onPlaybackStateChanged(isBuffering = false, isReady = false, isEnded = false)
                            }
                            if (reconnectAttempts < 8) {
                                val delayMs = minOf(600L shl minOf(reconnectAttempts, 5), 15_000L)
                                reconnectAttempts++
                                mainHandler.postDelayed({ connectService() }, delayMs)
                            }
                        }
                    }
                },
            )
            .buildAsync()
        future.addListener(
            {
                isConnectingService.set(false)
                runCatching {
                    val controller = future.get()
                    mediaController = controller
                    reconnectAttempts = 0
                    cachedVolume = controller.volume.coerceIn(0f, 1f)
                    controller.addListener(playerListener)
                    if (!controllerReady.isCompleted) {
                        controllerReady.complete(controller)
                    }
                }.onFailure { err ->
                    if (!controllerReady.isCompleted) {
                        controllerReady.completeExceptionally(err)
                    } else {
                        controllerReady = CompletableDeferred()
                    }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    override val isConnected: Boolean
        get() = mediaController?.isConnected == true

    override val isPlaying: Boolean
        get() = mediaController?.isPlaying == true

    override val isReady: Boolean
        get() = mediaController?.playbackState == Player.STATE_READY

    override val isBuffering: Boolean
        get() = mediaController?.playbackState == Player.STATE_BUFFERING

    override val currentMediaId: String?
        get() = mediaController?.currentMediaItem?.mediaId

    override val currentPositionMs: Long
        get() = mediaController?.currentPosition ?: 0L

    override val durationMs: Long
        get() = mediaController?.duration?.takeIf { it > 0L } ?: 0L

    override var volume: Float
        get() = if (Looper.myLooper() == Looper.getMainLooper()) {
            mediaController?.volume ?: cachedVolume
        } else {
            cachedVolume
        }
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            cachedVolume = clamped
            mediaController?.volume = clamped
        }

    override var playbackSpeed: Float
        get() = mediaController?.playbackParameters?.speed ?: 1f
        set(value) {
            val currentPitch = playbackPitch
            mediaController?.playbackParameters = PlaybackParameters(value, currentPitch)
        }

    override var playbackPitch: Float
        get() = mediaController?.playbackParameters?.pitch ?: 1f
        set(value) {
            val currentSpeed = playbackSpeed
            mediaController?.playbackParameters = PlaybackParameters(currentSpeed, value)
        }

    override fun addListener(listener: PlaybackBackend.Listener) {
        listeners.addIfAbsent(listener)
    }

    override fun removeListener(listener: PlaybackBackend.Listener) {
        listeners.remove(listener)
    }

    override suspend fun awaitReady() {
        val current = mediaController
        if (current != null && current.isConnected) return
        if (controllerReady.isCompleted) {
            controllerReady = CompletableDeferred()
        }
        connectService()
        controllerReady.await()
    }

    override fun setMediaItem(
        mediaId: String,
        url: String,
        title: String,
        artist: String,
        album: String?,
        artworkUrl: String?,
        cacheKey: String?,
    ) {
        val controller = mediaController ?: return
        controller.setMediaItem(buildMediaItem(mediaId, url, title, artist, album, artworkUrl, cacheKey))
    }

    override fun prepare() {
        mediaController?.prepare()
    }

    override fun play() {
        if (app.playbackController.isAppInForeground) {
            PlatterPlaybackService.ensureStarted(context)
        }
        mediaController?.play()
    }

    override fun pause() {
        mediaController?.pause()
    }

    override fun stop() {
        mediaController?.stop()
    }

    override fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs)
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (playWhenReady && app.playbackController.isAppInForeground) {
            PlatterPlaybackService.ensureStarted(context)
        }
        mediaController?.playWhenReady = playWhenReady
    }

    override fun clearMediaItems() {
        mediaController?.clearMediaItems()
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
        val controller = mediaController ?: return
        val curIdx = controller.currentMediaItemIndex
        if (curIdx > 0) {
            controller.removeMediaItems(0, curIdx)
        }
        clearUpcomingMediaItems()
        controller.addMediaItem(buildMediaItem(mediaId, url, title, artist, album, artworkUrl, cacheKey))
    }

    override fun clearUpcomingMediaItems() {
        val controller = mediaController ?: return
        val curIdx = controller.currentMediaItemIndex
        val count = controller.mediaItemCount
        if (curIdx >= 0 && count > curIdx + 1) {
            controller.removeMediaItems(curIdx + 1, count)
        }
    }

    override fun syncTrackState(
        isLiked: Boolean,
        isDisliked: Boolean,
        hasNext: Boolean,
        hasPrev: Boolean,
    ) {
        app.onServiceSyncTrackState?.invoke(isLiked, isDisliked, hasNext, hasPrev)
    }

    override fun resetTimeline(positionMs: Long) {
        app.onServiceTimelineReset?.invoke(positionMs)
    }

    override fun setPlaybackParams(speed: Float, pitch: Float) {
        mediaController?.playbackParameters = PlaybackParameters(speed, pitch)
    }

    override fun isMeteredConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    @OptIn(UnstableApi::class)
    override suspend fun preloadAudioStream(url: String, cacheKey: String?) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        val cleanKey = cacheKey?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val cache = app.mediaSimpleCache
        val alreadyBuffered = runCatching {
            val cachedBytes = cache.getCachedBytes(cleanKey, 0L, Long.MAX_VALUE)
            val totalLen = androidx.media3.datasource.cache.ContentMetadata.getContentLength(cache.getContentMetadata(cleanKey))
            cachedBytes > 0L && (totalLen <= 0L && cachedBytes >= 256L * 1024L || totalLen > 0L && cachedBytes >= totalLen)
        }.getOrDefault(false)
        if (alreadyBuffered) return

        withContext(Dispatchers.IO) {
            val cancelFlag = AtomicBoolean(false)
            val streamClient = app.container.api.httpClient.newBuilder()
                .retryOnConnectionFailure(true)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
            val upstream = DefaultDataSource.Factory(context, OkHttpDataSource.Factory(streamClient))
            val cacheDataSource = CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(upstream)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                .createDataSource()
            val dataSpec = DataSpec.Builder()
                .setUri(Uri.parse(url))
                .setKey(cleanKey)
                .build()
            val writer = CacheWriter(cacheDataSource, dataSpec, ByteArray(64 * 1024), null)
            suspendCancellableCoroutine<Unit> { cont ->
                cont.invokeOnCancellation {
                    cancelFlag.set(true)
                    writer.cancel()
                }
                try {
                    writer.cache()
                    if (cont.isActive) cont.resume(Unit)
                } catch (ce: CancellationException) {
                    cancelFlag.set(true)
                    writer.cancel()
                    if (cont.isActive) cont.resumeWithException(ce)
                } catch (t: Throwable) {
                    if (cancelFlag.get()) {
                        if (cont.isActive) cont.resumeWithException(CancellationException())
                    } else {
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun buildMediaItem(
        mediaId: String,
        url: String,
        title: String,
        artist: String,
        album: String?,
        artworkUrl: String?,
        cacheKey: String? = null,
    ): MediaItem = MediaItem.Builder()
        .setMediaId(mediaId)
        .setUri(url)
        .apply {
            val cleanCacheKey = cacheKey?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanCacheKey != null) {
                setCustomCacheKey(cleanCacheKey)
            }
        }
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(artworkUrl?.let(Uri::parse))
                .build(),
        )
        .build()
}
