package com.platter.music.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.platter.music.PlatterContainer
import com.platter.music.data.local.AppPreferences
import com.platter.music.data.local.OfflineCoverCoilInterceptor
import com.platter.music.data.local.createDesktopPlatterDatabase
import com.platter.music.playback.DesktopPlaybackBackend
import com.platter.music.playback.DesktopTrackMetadata
import com.platter.music.playback.DesktopVinylAudioOutput
import com.platter.music.playback.ScrubAudioBuffer
import com.platter.music.platform.buildAmbientCoverImageRequest
import com.platter.music.platform.DesktopBackDispatcher
import com.platter.music.platform.DesktopCoverAccentExtractor
import com.platter.music.platform.DesktopKeyValueStore
import com.platter.music.platform.DesktopLocalAudioProvider
import com.platter.music.platform.DesktopMediaKeysController
import com.platter.music.platform.DesktopLinuxTray
import com.platter.music.platform.DesktopMprisController
import com.platter.music.platform.DesktopOAuthBrowserHost
import com.platter.music.platform.DesktopPlatformPaths
import com.platter.music.platform.DesktopPlatformUiActions
import com.platter.music.platform.DesktopSecureTokenStore
import com.platter.music.platform.DesktopSingleInstance
import com.platter.music.platform.LinuxTrayCallbacks
import com.platter.music.platform.LinuxTrayMenuState
import com.platter.music.platform.DesktopShortcutAction
import com.platter.music.platform.LocalDesktopBackDispatcher
import com.platter.music.platform.LocalDesktopJcefDir
import com.platter.music.platform.LocalDesktopShortcuts
import com.platter.music.platform.LocalDesktopTitleBarInset
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.platform.tryStartNativeDesktopWindowMove
import kotlinx.coroutines.flow.MutableSharedFlow
import com.platter.music.platform.PlaybackBackend
import com.platter.music.platform.updateDesktopSoftwareRenderFromWindow
import com.platter.music.ui.PlatterAppScreen
import com.platter.music.ui.components.TextInputFocusRegistry
import com.platter.music.ui.theme.resolveStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.awt.BasicStroke
import java.awt.Color as AwtColor
import java.awt.Dimension
import java.awt.Frame
import java.awt.Graphics2D
import java.awt.MouseInfo
import java.awt.Point
import java.awt.RadialGradientPaint
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.Window
import java.awt.geom.Ellipse2D
import java.awt.image.BufferedImage
import kotlin.math.hypot
import kotlin.math.roundToInt
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities
import javax.swing.UIManager
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    // Load FFmpeg natives before Skiko/Compose initializes so system libstdc++ binds cleanly on Linux
    DesktopPlaybackBackend.preloadNativeLibs()
    System.setProperty("apple.awt.application.name", "Platter")
    configureLinuxWindowClass("com-platter-music-desktop-MainKt")
    runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }

    val paths = DesktopPlatformPaths()
    var containerRef: PlatterContainer? = null
    var windowFocusRequest: (() -> Unit)? = null

    val singleInstanceResult = DesktopSingleInstance.acquireOrForward(
        configDir = paths.configDir,
        args = args,
        onDeepLink = { rawUrl ->
            containerRef?.playbackController?.queuePendingExternalLink(rawUrl)
            windowFocusRequest?.invoke()
        },
        onBringToFront = {
            windowFocusRequest?.invoke()
        },
    )
    if (singleInstanceResult is DesktopSingleInstance.AcquireResult.Forwarded) {
        // Primary instance already handled focus/deep-link forwarding
        exitProcess(0)
    }
    val singleInstance = (singleInstanceResult as? DesktopSingleInstance.AcquireResult.Acquired)?.instance

    val keyValueStore = DesktopKeyValueStore(File(paths.configDir, "preferences.json"), debounceMs = 250L)
    val tokenStore = DesktopSecureTokenStore(paths.configDir)
    val database = createDesktopPlatterDatabase(paths.databaseFile)
    val scrubAudioBuffer = ScrubAudioBuffer()
    val vinylAudioOutput = DesktopVinylAudioOutput()
    val baseHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            },
        )
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    val streamHttpClient = baseHttpClient.newBuilder()
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    val backend = DesktopPlaybackBackend(
        cacheDir = paths.streamCacheDir,
        httpClient = streamHttpClient,
        scrubAudioBuffer = scrubAudioBuffer,
    )
    val coverAccentExtractor = DesktopCoverAccentExtractor()
    val prePrefs = AppPreferences(keyValueStore, blobDir = paths.filesDir)
    val localAudioProvider = DesktopLocalAudioProvider(
        paths = paths,
        customFoldersProvider = { prePrefs.getLocalMusicFolders() },
    )

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var awtWindowRef: Frame? = null
    var onPrepareForRestartAction: () -> Unit = {}

    val uiActions = DesktopPlatformUiActions(
        paths = paths,
        preferences = prePrefs,
        ownerFrameProvider = { awtWindowRef },
        onLocalFoldersChanged = {
            appScope.launch { containerRef?.repository?.refreshLocalDeviceTracks() }
        },
        onPrepareForRestart = { onPrepareForRestartAction() },
    )

    val container = PlatterContainer(
        paths = paths,
        tokenStore = tokenStore,
        keyValueStore = keyValueStore,
        database = database,
        localAudioProvider = localAudioProvider,
        vinylAudioOutput = vinylAudioOutput,
        playbackBackend = backend,
        coverAccentExtractor = coverAccentExtractor,
        uiActions = uiActions,
        scrubAudioBuffer = scrubAudioBuffer,
        preferences = prePrefs,
        httpClient = baseHttpClient,
    )
    containerRef = container

    SingletonImageLoader.setSafe { _ ->
        ImageLoader.Builder(PlatformContext.INSTANCE)
            .components {
                add(
                    OfflineCoverCoilInterceptor(
                        offlineManager = container.offlineManager,
                        diskCacheProvider = {
                            runCatching { SingletonImageLoader.get(PlatformContext.INSTANCE).diskCache }.getOrNull()
                        },
                    ),
                )
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(80L * 1024L * 1024L)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(paths.imageCacheDir.toOkioPath())
                    .maxSizeBytes(128L * 1024L * 1024L)
                    .build()
            }
            .build()
    }

    container.repository.onWarmCoverUrls = { urls ->
        val loader = SingletonImageLoader.get(PlatformContext.INSTANCE)
        for (url in urls) {
            val targetSize = when {
                url.endsWith("/200x200", ignoreCase = true) -> 200
                url.endsWith("/300x300", ignoreCase = true) -> 300
                else -> 600
            }
            loader.enqueue(
                ImageRequest.Builder(PlatformContext.INSTANCE)
                    .data(url)
                    .size(targetSize)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build(),
            )
        }
        urls.firstOrNull()?.let { ambientUrl ->
            loader.enqueue(buildAmbientCoverImageRequest(PlatformContext.INSTANCE, ambientUrl))
        }
    }

    DesktopSingleInstance.extractDeepLinkArg(args)?.let { initialLink ->
        container.playbackController.queuePendingExternalLink(initialLink)
    }

    var exitAppCallback: (() -> Unit)? = null
    var toggleWindowRequest: (() -> Unit)? = null

    val isLinux = isLinuxDesktop()
    val mprisController = DesktopMprisController(
        scope = appScope,
        backend = backend,
        controllerProvider = { container.playbackController },
        onRaiseWindow = { windowFocusRequest?.invoke() },
        onQuitApp = { exitAppCallback?.invoke() },
        onOpenUri = { uri -> container.playbackController.queuePendingExternalLink(uri) },
    )
    val mprisStarted = mprisController.start()

    // Never start JNativeHook on Linux: MPRIS2 handles media keys without XRecord pointer-grab conflicts.
    val mediaKeysController = if (!isLinux) {
        DesktopMediaKeysController(
            scope = appScope,
            controllerProvider = { container.playbackController },
        ).apply { start() }
    } else {
        null
    }

    val linuxTrayController = if (isLinux) {
        DesktopLinuxTray(
            icons = listOf(24, 32, 64).map(::createVinylIconBitmap),
            callbacks = object : LinuxTrayCallbacks {
                override fun onShowOrToggleWindow() {
                    toggleWindowRequest?.invoke()
                }

                override fun onTogglePlayPause() {
                    appScope.launch { container.playbackController.togglePlayPause() }
                }

                override fun onNextTrack() {
                    appScope.launch { container.playbackController.skipNext() }
                }

                override fun onPrevTrack() {
                    appScope.launch { container.playbackController.skipPrevious() }
                }

                override fun onToggleLike() {
                    appScope.launch { container.playbackController.toggleLikeCurrent() }
                }

                override fun onExit() {
                    exitAppCallback?.invoke()
                }
            },
        )
    } else {
        null
    }
    val linuxTrayStarted = linuxTrayController?.start() == true
    val isWaylandSession = isLinux &&
        (!System.getenv("WAYLAND_DISPLAY").isNullOrBlank() ||
            System.getenv("XDG_SESSION_TYPE").orEmpty().equals("wayland", ignoreCase = true))
    val useAwtTray = !linuxTrayStarted && !isWaylandSession && isTraySupported
    val canMinimizeToTray = linuxTrayStarted || useAwtTray

    val hasShutDown = AtomicBoolean(false)
    fun shutdownAll() {
        if (!hasShutDown.compareAndSet(false, true)) return
        runCatching { container.playbackController.persistLocalSnapshotBlocking() }
        runCatching { keyValueStore.flushSync() }
        runCatching { container.playbackController.stopRemoteSync() }
        runCatching { vinylAudioOutput.stopCrackleLoop() }
        runCatching { linuxTrayController?.close() }
        runCatching { mprisController.close() }
        runCatching { mediaKeysController?.close() }
        runCatching { singleInstance?.close() }
        runCatching { backend.release() }
        runCatching { baseHttpClient.dispatcher.executorService.shutdown() }
        runCatching { baseHttpClient.connectionPool.evictAll() }
        runCatching { streamHttpClient.connectionPool.evictAll() }
        runCatching { DesktopOAuthBrowserHost.disposeIfInitialized() }
        runCatching { database.close() }
        appScope.cancel()
    }
    onPrepareForRestartAction = { shutdownAll() }

    Runtime.getRuntime().addShutdownHook(Thread { shutdownAll() })

    val windowBitmap = createVinylIconBitmap(128)
    val windowIconPainter = BitmapPainter(windowBitmap.toComposeImageBitmap())
    val trayIconPainter = BitmapPainter(createVinylIconBitmap(64).toComposeImageBitmap())
    val backDispatcher = DesktopBackDispatcher()

    application {
        var windowVisible by remember { mutableStateOf(true) }
        var isPlaying by remember { mutableStateOf(backend.isPlaying) }
        var trackMeta by remember { mutableStateOf<DesktopTrackMetadata?>(backend.currentMetadata()) }
        var focusNonce by remember { mutableIntStateOf(0) }

        val settings by container.preferences.settings.collectAsState()
        val strings = remember(settings.appLanguage) { resolveStrings(settings.appLanguage) }
        val savedW = keyValueStore.getLong("desktop_win_w", 1140L).toInt().coerceIn(480, 3840)
        val savedH = keyValueStore.getLong("desktop_win_h", 760L).toInt().coerceIn(620, 2160)
        val savedMax = keyValueStore.getBoolean("desktop_win_max", false)
        val windowState = rememberWindowState(
            placement = if (savedMax) WindowPlacement.Maximized else WindowPlacement.Floating,
            width = savedW.dp,
            height = savedH.dp,
        )
        val shortcutBus = remember { MutableSharedFlow<DesktopShortcutAction>(extraBufferCapacity = 8) }
        LaunchedEffect(windowState.size, windowState.placement) {
            delay(400L)
            val isMax = windowState.placement == WindowPlacement.Maximized
            keyValueStore.putBoolean("desktop_win_max", isMax)
            if (!isMax) {
                keyValueStore.putLong("desktop_win_w", windowState.size.width.value.toLong().coerceIn(480L, 3840L))
                keyValueStore.putLong("desktop_win_h", windowState.size.height.value.toLong().coerceIn(620L, 2160L))
            }
        }

        fun quitCompletely() {
            shutdownAll()
            runCatching { exitApplication() }
            exitProcess(0)
        }
        exitAppCallback = {
            Thread {
                Thread.sleep(450L)
                shutdownAll()
                exitProcess(0)
            }.apply {
                isDaemon = true
                start()
            }
            SwingUtilities.invokeLater { quitCompletely() }
        }
        windowFocusRequest = {
            SwingUtilities.invokeLater {
                windowVisible = true
                focusNonce++
                awtWindowRef?.let { w ->
                    w.state = Frame.NORMAL
                    w.isVisible = true
                    w.toFront()
                    w.requestFocus()
                }
            }
        }
        toggleWindowRequest = {
            SwingUtilities.invokeLater {
                if (windowVisible) {
                    windowVisible = false
                } else {
                    windowFocusRequest?.invoke()
                }
            }
        }

        DisposableEffect(backend) {
            val backendListener = object : PlaybackBackend.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    SwingUtilities.invokeLater { isPlaying = playing }
                }

                override fun onPlaybackStateChanged(isBuffering: Boolean, isReady: Boolean, isEnded: Boolean) {
                    val playingNow = backend.isPlaying
                    SwingUtilities.invokeLater { isPlaying = playingNow }
                }

                override fun onAutoTransition(mediaId: String) {
                    val metaNow = backend.currentMetadata()
                    SwingUtilities.invokeLater { trackMeta = metaNow }
                }

                override fun onPlayerError(message: String) = Unit
            }
            val metaListener: (DesktopTrackMetadata?) -> Unit = { meta ->
                SwingUtilities.invokeLater { trackMeta = meta }
            }
            backend.addListener(backendListener)
            backend.addMetadataListener(metaListener)
            onDispose {
                backend.removeListener(backendListener)
                backend.removeMetadataListener(metaListener)
            }
        }

        val trayLabel = trackMeta?.let { "${it.title} — ${it.artist}" } ?: "Platter"
        if (linuxTrayStarted) {
            LaunchedEffect(windowVisible, isPlaying, trackMeta, strings) {
                linuxTrayController?.updateState(
                    LinuxTrayMenuState(
                        windowVisible = windowVisible,
                        showLabel = strings.trayShowLabel,
                        hideLabel = "Platter (${strings.trayHideLabel})",
                        nowPlayingLabel = trayLabel,
                        playPauseLabel = if (isPlaying) strings.pauseDesc else strings.playDesc,
                        nextLabel = strings.nextTrackDesc,
                        hasNext = trackMeta?.hasNext != false,
                        prevLabel = strings.prevTrackDesc,
                        hasPrev = trackMeta?.hasPrev != false,
                        likeLabel = trackMeta?.let { meta ->
                            if (meta.isLiked) strings.unlikeDesc else strings.likeDesc
                        },
                        exitLabel = strings.trayExitLabel,
                    ),
                )
            }
        }

        if (useAwtTray) {
            val trayState = rememberTrayState()
            Tray(
                icon = trayIconPainter,
                state = trayState,
                tooltip = trayLabel,
                onAction = {
                    windowFocusRequest?.invoke()
                },
                menu = {
                    Item(
                        text = if (windowVisible) "Platter (${strings.trayHideLabel})" else strings.trayShowLabel,
                        onClick = {
                            if (windowVisible) {
                                windowVisible = false
                            } else {
                                windowFocusRequest?.invoke()
                            }
                        },
                    )
                    Separator()
                    Item(text = trayLabel, enabled = false, onClick = {})
                    Item(
                        text = if (isPlaying) strings.pauseDesc else strings.playDesc,
                        onClick = { container.playbackController.togglePlayPause() },
                    )
                    Item(
                        text = strings.nextTrackDesc,
                        enabled = trackMeta?.hasNext != false,
                        onClick = { container.playbackController.skipNext() },
                    )
                    Item(
                        text = strings.prevTrackDesc,
                        enabled = trackMeta?.hasPrev != false,
                        onClick = { container.playbackController.skipPrevious() },
                    )
                    if (trackMeta != null) {
                        Item(
                            text = if (trackMeta?.isLiked == true) strings.unlikeDesc else strings.likeDesc,
                            onClick = { container.playbackController.toggleLikeCurrent() },
                        )
                    }
                    Separator()
                    Item(
                        text = strings.trayExitLabel,
                        onClick = { quitCompletely() },
                    )
                },
            )
        }

        val windowTitle = trackMeta?.let { "${it.title} — ${it.artist} · Platter" } ?: "Platter"

        Window(
            visible = windowVisible,
            undecorated = true,
            onCloseRequest = {
                container.playbackController.persistLocalSnapshotNow()
                if (canMinimizeToTray && container.preferences.isMinimizeToTrayEnabled()) {
                    windowVisible = false
                } else {
                    quitCompletely()
                }
            },
            state = windowState,
            title = windowTitle,
            icon = windowIconPainter,
            onPreviewKeyEvent = { event ->
                if (event.type != KeyEventType.KeyDown) return@Window false
                val mod = event.isCtrlPressed || event.isMetaPressed
                when {
                    event.key == Key.Escape -> backDispatcher.dispatch()
                    event.key == Key.Q && mod -> {
                        quitCompletely()
                        true
                    }
                    TextInputFocusRegistry.isFocused || !tokenStore.hasStoredToken() -> false
                    event.key == Key.Spacebar -> {
                        container.playbackController.togglePlayPause()
                        true
                    }
                    event.key == Key.DirectionRight && event.isShiftPressed -> {
                        container.playbackController.skipNext()
                        true
                    }
                    event.key == Key.DirectionLeft && event.isShiftPressed -> {
                        container.playbackController.skipPrevious()
                        true
                    }
                    event.key == Key.DirectionRight -> {
                        val dur = backend.durationMs
                        val nextPos = (backend.currentPositionMs + 5_000L).let {
                            if (dur > 0L) it.coerceAtMost(dur) else it
                        }
                        container.playbackController.seekToMs(nextPos)
                        true
                    }
                    event.key == Key.DirectionLeft -> {
                        val prevPos = (backend.currentPositionMs - 5_000L).coerceAtLeast(0L)
                        container.playbackController.seekToMs(prevPos)
                        true
                    }
                    event.key == Key.DirectionUp -> {
                        val nextVol = (container.playbackController.volumeFlow.value + 0.05f).coerceIn(0f, 1f)
                        container.playbackController.setVolume(nextVol)
                        true
                    }
                    event.key == Key.DirectionDown -> {
                        val nextVol = (container.playbackController.volumeFlow.value - 0.05f).coerceIn(0f, 1f)
                        container.playbackController.setVolume(nextVol)
                        true
                    }
                    event.key == Key.M && !mod -> {
                        container.playbackController.toggleMute()
                        true
                    }
                    event.key == Key.L && mod -> {
                        container.playbackController.toggleLikeCurrent()
                        true
                    }
                    event.key == Key.F && mod -> shortcutBus.tryEmit(DesktopShortcutAction.OPEN_SEARCH)
                    event.key == Key.One && mod -> shortcutBus.tryEmit(DesktopShortcutAction.TAB_PLAYER)
                    event.key == Key.Two && mod -> shortcutBus.tryEmit(DesktopShortcutAction.TAB_COLLECTION)
                    event.key == Key.Comma && mod -> shortcutBus.tryEmit(DesktopShortcutAction.OPEN_SETTINGS)
                    event.key == Key.Q && !mod -> shortcutBus.tryEmit(DesktopShortcutAction.TOGGLE_QUEUE)
                    event.key == Key.Y && !mod -> shortcutBus.tryEmit(DesktopShortcutAction.TOGGLE_LYRICS)
                    event.key == Key.S && !mod -> shortcutBus.tryEmit(DesktopShortcutAction.TOGGLE_SHUFFLE)
                    event.key == Key.R && !mod -> shortcutBus.tryEmit(DesktopShortcutAction.CYCLE_REPEAT)
                    else -> false
                }
            },
        ) {
            awtWindowRef = window
            LaunchedEffect(window) {
                window.iconImage = windowBitmap
                window.minimumSize = Dimension(420, 620)
                for (attempt in 0 until 10) {
                    delay(150L)
                    if (updateDesktopSoftwareRenderFromWindow(window)) break
                }
            }
            LaunchedEffect(focusNonce) {
                if (focusNonce > 0) {
                    window.state = Frame.NORMAL
                    window.toFront()
                }
            }

            CompositionLocalProvider(
                LocalDesktopBackDispatcher provides backDispatcher,
                LocalDesktopJcefDir provides paths.jcefDir,
                LocalDesktopShortcuts provides shortcutBus,
                LocalDesktopTitleBarInset provides DESKTOP_TITLE_BAR_HEIGHT,
                LocalPlatterAnimationsActive provides (windowVisible && !windowState.isMinimized),
            ) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0E1117))) {
                    PlatterAppScreen(container = container)
                    DesktopTitleBar(
                        windowState = windowState,
                        isMaximized = windowState.placement == WindowPlacement.Maximized,
                        onMinimize = { windowState.isMinimized = true },
                        onToggleMaximize = {
                            windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                                WindowPlacement.Floating
                            } else {
                                WindowPlacement.Maximized
                            }
                        },
                        onClose = {
                            container.playbackController.persistLocalSnapshotNow()
                            if (canMinimizeToTray && container.preferences.isMinimizeToTrayEnabled()) {
                                windowVisible = false
                            } else {
                                quitCompletely()
                            }
                        },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }
        }
    }
}

private val DESKTOP_TITLE_BAR_HEIGHT = 30.dp

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun androidx.compose.ui.window.FrameWindowScope.DesktopTitleBar(
    windowState: androidx.compose.ui.window.WindowState,
    isMaximized: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestOnToggleMax by androidx.compose.runtime.rememberUpdatedState(onToggleMaximize)
    val latestWindowState by androidx.compose.runtime.rememberUpdatedState(windowState)
    var lastTapUpMs by remember { mutableStateOf(0L) }
    var lastFloatingWidth by remember { mutableIntStateOf(window.width.coerceAtLeast(480)) }
    LaunchedEffect(windowState.placement, windowState.size) {
        if (windowState.placement == WindowPlacement.Floating && window.width >= 420) {
            lastFloatingWidth = window.width
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(DESKTOP_TITLE_BAR_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(window) {
                    val dragSlopPx = 4.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val startMouse = MouseInfo.getPointerInfo()?.location ?: return@awaitEachGesture
                        var startWin = window.location
                        val pressLocalX = down.position.x
                        val pressLocalY = down.position.y
                        val wasMaximized = (window.extendedState and Frame.MAXIMIZED_BOTH) != 0
                        var startedDrag = false
                        var handedToWm = false
                        var lastUpTime = 0L
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    lastUpTime = change.uptimeMillis
                                    break
                                }
                                if (!startedDrag) {
                                    val dx = change.position.x - pressLocalX
                                    val dy = change.position.y - pressLocalY
                                    if (hypot(dx, dy) < dragSlopPx) continue
                                    startedDrag = true
                                    change.consume()
                                    val curScreen = MouseInfo.getPointerInfo()?.location ?: startMouse
                                    handedToWm = tryStartNativeDesktopWindowMove(window, curScreen)
                                    if (handedToWm) break
                                    if (wasMaximized) {
                                        val fracX = (pressLocalX / window.width.coerceAtLeast(1)).coerceIn(0.1f, 0.9f)
                                        val nextX = curScreen.x - (lastFloatingWidth * fracX).roundToInt()
                                        val nextY = (curScreen.y - pressLocalY.roundToInt()).coerceAtLeast(0)
                                        latestWindowState.placement = WindowPlacement.Floating
                                        window.setLocation(nextX, nextY)
                                        startWin = Point(nextX, nextY)
                                    }
                                } else if (!handedToWm) {
                                    change.consume()
                                    val curScreen = MouseInfo.getPointerInfo()?.location ?: continue
                                    window.setLocation(
                                        startWin.x + (curScreen.x - startMouse.x),
                                        startWin.y + (curScreen.y - startMouse.y),
                                    )
                                }
                            }
                        } finally {
                            if (!startedDrag && lastUpTime > 0L) {
                                if (lastTapUpMs > 0L && (lastUpTime - lastTapUpMs) in 1L..360L) {
                                    lastTapUpMs = 0L
                                    latestOnToggleMax()
                                } else {
                                    lastTapUpMs = lastUpTime
                                }
                            } else if (startedDrag) {
                                lastTapUpMs = 0L
                            }
                        }
                    }
                },
        )
        Row(
            modifier = Modifier.fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val glyphTint = Color(0xFFE6EAF2).copy(alpha = 0.88f)
            TitleBarButton(
                hoverColor = Color.White.copy(alpha = 0.14f),
                onClick = onMinimize,
            ) {
                Canvas(modifier = Modifier.size(10.dp)) {
                    val y = size.height * 0.55f
                    drawLine(glyphTint, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            TitleBarButton(
                hoverColor = Color.White.copy(alpha = 0.14f),
                onClick = onToggleMaximize,
            ) {
                Canvas(modifier = Modifier.size(10.dp)) {
                    val sw = 1.25.dp.toPx()
                    val stroke = Stroke(width = sw)
                    if (isMaximized) {
                        val back = size.width * 0.70f
                        val bx = size.width - back
                        val fy = size.height - back
                        drawRect(glyphTint, topLeft = Offset(0f, fy), size = Size(back, back), style = stroke)
                        drawLine(glyphTint, Offset(bx, 0f), Offset(size.width, 0f), strokeWidth = sw, cap = StrokeCap.Square)
                        drawLine(glyphTint, Offset(size.width, 0f), Offset(size.width, back), strokeWidth = sw, cap = StrokeCap.Square)
                        drawLine(glyphTint, Offset(bx, 0f), Offset(bx, fy), strokeWidth = sw, cap = StrokeCap.Square)
                        drawLine(glyphTint, Offset(back, back), Offset(size.width, back), strokeWidth = sw, cap = StrokeCap.Square)
                    } else {
                        drawRect(glyphTint, topLeft = Offset(0f, 0f), size = size, style = stroke)
                    }
                }
            }
            TitleBarButton(
                hoverColor = Color(0xFFE81123).copy(alpha = 0.90f),
                onClick = onClose,
            ) {
                Canvas(modifier = Modifier.size(10.dp)) {
                    val s = 1.4.dp.toPx()
                    drawLine(glyphTint, Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = s, cap = StrokeCap.Round)
                    drawLine(glyphTint, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = s, cap = StrokeCap.Round)
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@androidx.compose.runtime.Composable
private fun TitleBarButton(
    hoverColor: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    var hovered by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(42.dp)
            .fillMaxHeight()
            .background(if (hovered) hoverColor else Color.Transparent)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private fun createVinylIconBitmap(size: Int): BufferedImage {
    val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val g: Graphics2D = img.createGraphics()
    try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val s = size.toFloat()
        val pad = s * 0.05f
        val d = s - pad * 2f

        // Vinyl disc body
        g.paint = RadialGradientPaint(
            s / 2f,
            s / 2f,
            d / 2f,
            floatArrayOf(0f, 0.72f, 1f),
            arrayOf(AwtColor(0x23, 0x26, 0x2F), AwtColor(0x14, 0x16, 0x1C), AwtColor(0x0B, 0x0C, 0x10)),
        )
        g.fill(Ellipse2D.Float(pad, pad, d, d))

        // High-contrast light outer rim so disc stays crisp on dark Wayland/Plasma panels
        g.color = AwtColor(244, 240, 232, 225)
        g.stroke = BasicStroke(maxOf(1.5f, s * 0.045f))
        g.draw(Ellipse2D.Float(pad, pad, d, d))

        // Subtle grooves
        g.stroke = BasicStroke(1f)
        g.color = AwtColor(255, 255, 255, 32)
        for (ratio in listOf(0.84f, 0.72f, 0.60f, 0.48f)) {
            val gd = d * ratio
            val gp = (s - gd) / 2f
            g.draw(Ellipse2D.Float(gp, gp, gd, gd))
        }

        // Center label (Platter mint/emerald accent)
        val ld = d * 0.36f
        val lp = (s - ld) / 2f
        g.paint = RadialGradientPaint(
            s / 2f,
            s / 2f,
            ld / 2f,
            floatArrayOf(0f, 1f),
            arrayOf(AwtColor(0x4F, 0xE3, 0xA8), AwtColor(0x1E, 0x9E, 0x6A)),
        )
        g.fill(Ellipse2D.Float(lp, lp, ld, ld))

        // Spindle hole
        val hd = d * 0.08f
        val hp = (s - hd) / 2f
        g.color = AwtColor(0x0E, 0x10, 0x14)
        g.fill(Ellipse2D.Float(hp, hp, hd, hd))
    } finally {
        g.dispose()
    }
    return img
}

private fun isLinuxDesktop(): Boolean =
    System.getProperty("os.name").orEmpty().contains("linux", ignoreCase = true)

private fun configureLinuxWindowClass(wmClass: String) {
    if (!isLinuxDesktop()) return
    runCatching {
        val toolkit = Toolkit.getDefaultToolkit()
        val xToolkitClass = Class.forName("sun.awt.X11.XToolkit")
        if (xToolkitClass.isInstance(toolkit)) {
            val field = xToolkitClass.getDeclaredField("awtAppClassName")
            field.isAccessible = true
            field.set(null, wmClass)
        }
    }
}
