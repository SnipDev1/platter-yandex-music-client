package com.platter.music.playback

import android.app.ForegroundServiceStartNotAllowedException
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.platter.music.MainActivity
import com.platter.music.PlatterApp
import com.platter.music.R
import com.platter.music.ui.theme.PlatterStrings
import com.platter.music.ui.theme.resolveStrings
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

@OptIn(UnstableApi::class)
class PlatterPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var scrubProcessor: ScrubAudioBufferProcessor? = null
    private var forwardingPlayer: PlatterForwardingPlayer? = null
    private var streamClient: OkHttpClient? = null
    private var lastSyncedButtonsKey: Triple<Boolean, Boolean, Int>? = null
    private var playbackWakeLock: PowerManager.WakeLock? = null
    private var audioManager: AudioManager? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null

    private fun refreshOutputLatency() {
        val am = audioManager ?: return
        val app = application as PlatterApp
        val frames = am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 256
        val sr = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()?.coerceAtLeast(8_000) ?: 48_000
        val burstMs = ((frames * 2_000L) / sr).toInt().coerceIn(8, 60)
        val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        var routeMs = 10
        var priority = 0
        for (d in devices) {
            val (candPri, candMs) = when (d.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> 60 to 165
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                AudioDeviceInfo.TYPE_BLE_BROADCAST -> 58 to 35
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> 55 to 110
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE -> 50 to 12
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_WIRED_HEADSET -> 45 to 6
                AudioDeviceInfo.TYPE_HDMI,
                AudioDeviceInfo.TYPE_HDMI_ARC,
                AudioDeviceInfo.TYPE_HDMI_EARC -> 40 to 60
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> 10 to 10
                else -> 0 to 10
            }
            if (candPri > priority) {
                priority = candPri
                routeMs = candMs
            }
        }
        app.scrubAudioBuffer.setOutputLatencyMs(burstMs + routeMs)
    }

    private fun updateWakeLock(shouldHold: Boolean) {
        if (shouldHold) {
            val wl = playbackWakeLock ?: run {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
                pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Platter:PlaybackWakeLock").apply {
                    setReferenceCounted(false)
                }.also { playbackWakeLock = it }
            }
            if (!wl.isHeld) {
                runCatching { wl.acquire(30 * 60 * 1000L) }
            }
        } else {
            playbackWakeLock?.let { wl ->
                if (wl.isHeld) runCatching { wl.release() }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .build()
                .apply { setSmallIcon(R.drawable.ic_notification_platter) },
        )
        val app = application as PlatterApp

        val processor = ScrubAudioBufferProcessor(
            scrubBuffer = app.scrubAudioBuffer,
            isAppInForeground = { app.playbackController.isAppInForeground },
        )
        scrubProcessor = processor
        // Pure event-driven output latency detection (0% polling, 0% battery overhead).
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioManager = am
        if (am != null) {
            refreshOutputLatency()
            val cb = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    refreshOutputLatency()
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    refreshOutputLatency()
                }
            }
            audioDeviceCallback = cb
            am.registerAudioDeviceCallback(cb, Handler(Looper.getMainLooper()))
        }

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    // Keep float output disabled so Media3 never skips audioProcessorChain on high-res PCM.
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(processor))
                    .build()
            }
        }

        val cache = app.mediaSimpleCache

        val client = app.container.api.httpClient.newBuilder()
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
        streamClient = client

        val httpFactory = OkHttpDataSource.Factory(client)
        val upstreamFactory = DefaultDataSource.Factory(this, httpFactory)
        val cacheFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(20_000, 60_000, 1_500, 1_200)
            .build()

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheFactory))
            .setLoadControl(loadControl)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setHandleAudioBecomingNoisy(true)
            .setPauseAtEndOfMediaItems(false)
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    true,
                )
                repeatMode = Player.REPEAT_MODE_OFF
                addListener(object : Player.Listener {
                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        val state = playbackState
                        val ctrlState = app.playbackController.state.value
                        updateWakeLock(
                            (playWhenReady && state != Player.STATE_ENDED && state != Player.STATE_IDLE) ||
                                (ctrlState.isTonearmOnRecord && state == Player.STATE_BUFFERING),
                        )
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        val ctrlState = app.playbackController.state.value
                        updateWakeLock(
                            (playWhenReady && playbackState != Player.STATE_ENDED && playbackState != Player.STATE_IDLE) ||
                                (ctrlState.isTonearmOnRecord && playbackState == Player.STATE_BUFFERING),
                        )
                    }

                    override fun onPositionDiscontinuity(
                        oldPosition: Player.PositionInfo,
                        newPosition: Player.PositionInfo,
                        reason: Int,
                    ) {
                        processor.syncTimelineMs(newPosition.positionMs)
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && mediaItem != null) {
                            app.scrubAudioBuffer.reset(mediaItem.mediaId)
                            processor.syncTimelineMs(0L)
                            app.onServiceAutoTransition?.invoke(mediaItem.mediaId)
                        }
                    }
                })
            }

        val playerWrapper = PlatterForwardingPlayer(exoPlayer, app, processor) { mediaSession }
        forwardingPlayer = playerWrapper

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val base = super.onConnect(session, controller)
                val sessionCommands = base.availableSessionCommands.buildUpon()
                    .add(CMD_TOGGLE_LIKE)
                    .add(CMD_TOGGLE_DISLIKE)
                    .build()
                val playerCommands = base.availablePlayerCommands.buildUpon()
                    .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(playerCommands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    ACTION_TOGGLE_LIKE -> app.playbackController.toggleLikeCurrent()
                    ACTION_TOGGLE_DISLIKE -> app.playbackController.toggleDislikeCurrent()
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        val initialPlaybackState = app.playbackController.state.value
        val initialTrack = initialPlaybackState.currentTrack
        playerWrapper.queueHasNext = initialPlaybackState.hasNextTrack
        playerWrapper.queueHasPrev = initialPlaybackState.queue.isNotEmpty()
        val initialButtons = buildCustomButtons(
            initialTrack?.isLiked == true,
            initialTrack?.isDisliked == true,
        )

        val session = MediaSession.Builder(this, playerWrapper)
            .setSessionActivity(pendingIntent)
            .setCallback(sessionCallback)
            .setMediaButtonPreferences(initialButtons)
            .setCustomLayout(initialButtons)
            .build()
        mediaSession = session

        val mainHandler = Handler(Looper.getMainLooper())
        app.onServiceSyncTrackState = { isLiked, isDisliked, hasNext, hasPrev ->
            val updateBlock = {
                playerWrapper.queueHasNext = hasNext
                playerWrapper.queueHasPrev = hasPrev
                val buttonsKey = Triple(isLiked, isDisliked, app.preferences.settings.value.appLanguage.ordinal)
                if (lastSyncedButtonsKey != buttonsKey) {
                    lastSyncedButtonsKey = buttonsKey
                    val buttons = buildCustomButtons(isLiked, isDisliked)
                    // Media3 1.5+ builds notification & system media widget buttons from mediaButtonPreferences.
                    session.setMediaButtonPreferences(buttons)
                    session.setCustomLayout(buttons)
                    session.mediaNotificationControllerInfo?.let { notifCtrl ->
                        session.setMediaButtonPreferences(notifCtrl, buttons)
                    }
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                updateBlock()
            } else {
                mainHandler.post(updateBlock)
            }
        }
        app.onServiceTimelineReset = { posMs ->
            processor.syncTimelineMs(posMs)
        }
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        try {
            super.onUpdateNotification(session, startInForegroundRequired)
        } catch (e: IllegalStateException) {
            if (startInForegroundRequired &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                super.onUpdateNotification(session, false)
            } else {
                throw e
            }
        }
    }

    private fun currentStrings(): PlatterStrings {
        val lang = (application as PlatterApp).preferences.settings.value.appLanguage
        return resolveStrings(lang)
    }

    private fun buildCustomButtons(isLiked: Boolean, isDisliked: Boolean): List<CommandButton> {
        val s = currentStrings()
        val likeBtn = CommandButton.Builder(
            if (isLiked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED,
        )
            .setDisplayName(if (isLiked) s.unlikeDesc else s.likeDesc)
            .setCustomIconResId(if (isLiked) R.drawable.ic_media_heart_filled else R.drawable.ic_media_heart_outline)
            .setSessionCommand(CMD_TOGGLE_LIKE)
            .build()
        val dislikeBtn = CommandButton.Builder(
            if (isDisliked) CommandButton.ICON_THUMB_DOWN_FILLED else CommandButton.ICON_THUMB_DOWN_UNFILLED,
        )
            .setDisplayName(if (isDisliked) s.removeDislikeDesc else s.dislikeDesc)
            .setCustomIconResId(if (isDisliked) R.drawable.ic_media_dislike_filled else R.drawable.ic_media_dislike_outline)
            .setSessionCommand(CMD_TOGGLE_DISLIKE)
            .build()
        return listOf(dislikeBtn, likeBtn)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return Service.START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        val app = application as PlatterApp
        app.onServiceSyncTrackState = null
        app.onServiceTimelineReset = null
        audioDeviceCallback?.let { cb -> audioManager?.unregisterAudioDeviceCallback(cb) }
        audioDeviceCallback = null
        audioManager = null
        updateWakeLock(false)
        playbackWakeLock = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        forwardingPlayer = null
        scrubProcessor = null
        streamClient = null
        lastSyncedButtonsKey = null
        super.onDestroy()
    }

    private class PlatterForwardingPlayer(
        exoPlayer: ExoPlayer,
        private val app: PlatterApp,
        private val processor: ScrubAudioBufferProcessor,
        private val sessionProvider: () -> MediaSession?,
    ) : ForwardingPlayer(exoPlayer) {

        @Volatile
        var queueHasNext: Boolean = false

        @Volatile
        var queueHasPrev: Boolean = false

        private fun isInternalController(): Boolean {
            val ctrl = sessionProvider()?.controllerForCurrentRequest ?: return false
            return ctrl.packageName == app.packageName &&
                ctrl.connectionHints.getBoolean(EXTRA_INTERNAL_CONTROLLER, false)
        }

        override fun getAvailableCommands(): Player.Commands {
            return super.getAvailableCommands().buildUpon()
                .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_NEXT)
                .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .build()
        }

        override fun isCommandAvailable(command: Int): Boolean {
            return when (command) {
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> true
                else -> super.isCommandAvailable(command)
            }
        }

        override fun hasNextMediaItem(): Boolean = queueHasNext

        override fun hasPreviousMediaItem(): Boolean = queueHasPrev

        override fun play() {
            if (isInternalController()) {
                super.play()
            } else {
                app.playbackController.dropTonearm(progress = null)
            }
        }

        override fun pause() {
            if (isInternalController()) {
                super.pause()
            } else {
                app.playbackController.liftTonearm()
            }
        }

        override fun setPlayWhenReady(playWhenReady: Boolean) {
            if (isInternalController()) {
                super.setPlayWhenReady(playWhenReady)
            } else if (playWhenReady) {
                app.playbackController.dropTonearm(progress = null)
            } else {
                app.playbackController.liftTonearm()
            }
        }

        override fun stop() {
            if (isInternalController()) {
                super.stop()
            } else {
                app.playbackController.liftTonearm()
            }
        }

        override fun seekTo(positionMs: Long) {
            if (isInternalController()) {
                super.seekTo(positionMs)
            } else {
                app.playbackController.seekToMs(positionMs)
            }
        }

        override fun seekToNext() {
            app.playbackController.skipNext()
        }

        override fun seekToNextMediaItem() {
            app.playbackController.skipNext()
        }

        override fun seekToPrevious() {
            app.playbackController.skipPrevious()
        }

        override fun seekToPreviousMediaItem() {
            app.playbackController.skipPrevious()
        }
    }

    companion object {
        const val EXTRA_INTERNAL_CONTROLLER = "platter_internal"
        const val ACTION_TOGGLE_LIKE = "com.platter.music.ACTION_TOGGLE_LIKE"
        const val ACTION_TOGGLE_DISLIKE = "com.platter.music.ACTION_TOGGLE_DISLIKE"
        val CMD_TOGGLE_LIKE = SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY)
        val CMD_TOGGLE_DISLIKE = SessionCommand(ACTION_TOGGLE_DISLIKE, Bundle.EMPTY)

        fun ensureStarted(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, PlatterPlaybackService::class.java),
                )
            }
        }
    }
}
