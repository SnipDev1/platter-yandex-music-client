package com.platter.music.platform

import com.platter.music.data.local.AppPreferences
import com.platter.music.data.update.AppUpdater
import com.platter.music.data.update.ReleaseUpdate
import com.platter.music.domain.ListeningRecap
import com.platter.music.playback.DesktopPlaybackBackend
import com.platter.music.playback.DesktopTrackMetadata
import com.platter.music.playback.PlaybackController
import com.platter.music.ui.theme.PlatterStrings
import com.platter.music.ui.theme.resolveStrings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.types.Variant
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.platform.unix.X11
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Toolkit
import java.awt.Window
import kotlin.math.roundToInt
import java.awt.datatransfer.StringSelection
import java.io.BufferedReader
import java.io.Closeable
import java.io.File
import java.io.FilenameFilter
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Level
import java.util.logging.Logger
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Single-instance coordinator via OS [FileLock] + loopback TCP socket so clicking
 * deep links (platter://room/..., https://music.yandex.ru/...) activates the running window.
 */
class DesktopSingleInstance private constructor(
    private val lockChannel: FileChannel,
    private val lock: FileLock,
    private val portFile: File,
    private val server: ServerSocket,
    private val secret: String,
    private val onDeepLink: (String) -> Unit,
    private val onBringToFront: () -> Unit,
) : Closeable {

    private val closed = AtomicBoolean(false)

    init {
        thread(isDaemon = true, name = "platter-single-instance") {
            while (!closed.get() && !server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                runCatching {
                    client.soTimeout = 1500
                    client.use { sock ->
                        val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                        val sb = StringBuilder()
                        while (sb.length < 8192) {
                            val ch = reader.read()
                            if (ch == -1 || ch == '\n'.code) break
                            if (ch != '\r'.code) sb.append(ch.toChar())
                        }
                        val line = if (sb.isEmpty()) null else sb.toString()
                        val parts = line?.split('\t', limit = 2)
                        if (parts != null && parts.size == 2 && parts[0] == secret) {
                            PrintWriter(sock.getOutputStream(), true, Charsets.UTF_8).println("OK")
                            val payload = parts[1].trim()
                            onBringToFront()
                            if (payload.isNotEmpty() && payload != FOCUS_TOKEN) {
                                onDeepLink(payload)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { server.close() }
        runCatching { portFile.delete() }
        runCatching { lock.release() }
        runCatching { lockChannel.close() }
    }

    sealed class AcquireResult {
        data class Acquired(val instance: DesktopSingleInstance) : AcquireResult()
        data object Forwarded : AcquireResult()
        data object Failed : AcquireResult()
    }

    companion object {
        private const val FOCUS_TOKEN = "__FOCUS__"

        fun acquireOrForward(
            configDir: File,
            args: Array<String>,
            onDeepLink: (String) -> Unit,
            onBringToFront: () -> Unit,
        ): AcquireResult {
            configDir.mkdirs()
            val lockFile = File(configDir, "instance.lock")
            val portFile = File(configDir, "instance.port")
            val payload = extractDeepLinkArg(args) ?: FOCUS_TOKEN

            val channel = runCatching {
                FileChannel.open(
                    lockFile.toPath(),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE,
                )
            }.getOrNull() ?: return AcquireResult.Failed

            val fileLock = runCatching { channel.tryLock() }.getOrNull()
            if (fileLock == null) {
                runCatching { channel.close() }
                return if (forwardToRunningInstance(portFile, payload)) {
                    AcquireResult.Forwarded
                } else {
                    AcquireResult.Failed
                }
            }

            var server: ServerSocket? = null
            return runCatching {
                val bound = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
                server = bound
                val secret = UUID.randomUUID().toString()
                writeOwnerOnlyText(portFile, "${bound.localPort}:$secret")
                AcquireResult.Acquired(
                    DesktopSingleInstance(
                        lockChannel = channel,
                        lock = fileLock,
                        portFile = portFile,
                        server = bound,
                        secret = secret,
                        onDeepLink = onDeepLink,
                        onBringToFront = onBringToFront,
                    ),
                )
            }.onFailure {
                runCatching { server?.close() }
                runCatching { fileLock.release() }
                runCatching { channel.close() }
            }.getOrElse { AcquireResult.Failed }
        }

        private fun writeOwnerOnlyText(target: File, text: String) {
            val bytes = text.toByteArray(Charsets.UTF_8)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            runCatching { tmp.delete() }
            if (!DesktopOs.isWindows) {
                val attrs = java.nio.file.attribute.PosixFilePermissions.asFileAttribute(
                    java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"),
                )
                Files.createFile(tmp.toPath(), attrs)
            }
            Files.write(tmp.toPath(), bytes)
            Files.move(
                tmp.toPath(),
                target.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            )
        }

        fun extractDeepLinkArg(args: Array<String>): String? {
            return args.firstOrNull { arg ->
                val lower = arg.trim().lowercase(Locale.ROOT)
                lower.startsWith("platter://") ||
                    lower.startsWith("yandexmusic://") ||
                    lower.startsWith("https://") ||
                    lower.startsWith("http://")
            }?.trim()
        }

        private fun forwardToRunningInstance(portFile: File, payload: String): Boolean {
            if (!portFile.isFile) return false
            val raw = runCatching { portFile.readText(Charsets.UTF_8).trim() }.getOrNull() ?: return false
            val port = raw.substringBefore(':').toIntOrNull() ?: return false
            val secret = raw.substringAfter(':', "").takeIf { it.isNotBlank() } ?: return false
            return runCatching {
                Socket(InetAddress.getByName("127.0.0.1"), port).use { sock ->
                    sock.soTimeout = 1500
                    val writer = PrintWriter(sock.getOutputStream(), true, Charsets.UTF_8)
                    writer.println("$secret\t$payload")
                    BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8)).readLine() == "OK"
                }
            }.getOrDefault(false)
        }
    }
}

private interface X11MoveExt : Library {
    fun XUngrabPointer(display: X11.Display, time: NativeLong): Int
    companion object {
        val INSTANCE: X11MoveExt by lazy { Native.load("X11", X11MoveExt::class.java) }
    }
}

private interface User32CaptureExt : Library {
    fun ReleaseCapture(): Boolean
    companion object {
        val INSTANCE: User32CaptureExt by lazy { Native.load("user32", User32CaptureExt::class.java) }
    }
}

/**
 * Hands frameless window dragging to the OS window manager (_NET_WM_MOVERESIZE on X11/XWayland,
 * WM_NCLBUTTONDOWN/HTCAPTION on Windows) for jitter-free snapping & auto-unmaximize.
 */
fun tryStartNativeDesktopWindowMove(window: Window, pressScreen: Point): Boolean = runCatching {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    when {
        os.contains("win") -> {
            val hwndPtr = Native.getComponentPointer(window) ?: return false
            User32CaptureExt.INSTANCE.ReleaseCapture()
            User32.INSTANCE.SendMessage(WinDef.HWND(hwndPtr), 0x00A1, WinDef.WPARAM(2L), WinDef.LPARAM(0L))
            true
        }
        os.contains("linux") -> {
            val winId = Native.getComponentID(window)
            if (winId == 0L) return false
            val x11 = X11.INSTANCE
            val display = x11.XOpenDisplay(null) ?: return false
            try {
                val tx = window.graphicsConfiguration?.defaultTransform
                val rootX = (pressScreen.x * (tx?.scaleX ?: 1.0)).roundToInt().toLong()
                val rootY = (pressScreen.y * (tx?.scaleY ?: 1.0)).roundToInt().toLong()
                val moveResizeAtom = x11.XInternAtom(display, "_NET_WM_MOVERESIZE", false)
                val root = x11.XDefaultRootWindow(display)
                val ev = X11.XEvent()
                ev.type = 33
                ev.setType(X11.XClientMessageEvent::class.java)
                val msg = ev.xclient
                msg.type = 33
                msg.send_event = 1
                msg.display = display
                msg.window = X11.Window(winId)
                msg.message_type = moveResizeAtom
                msg.format = 32
                msg.data.setType(Array<NativeLong>::class.java)
                msg.data.l[0] = NativeLong(rootX)
                msg.data.l[1] = NativeLong(rootY)
                msg.data.l[2] = NativeLong(8L) // _NET_WM_MOVERESIZE_MOVE
                msg.data.l[3] = NativeLong(1L) // Button1
                msg.data.l[4] = NativeLong(2L) // source: pager/client
                X11MoveExt.INSTANCE.XUngrabPointer(display, NativeLong(0L))
                val mask = NativeLong((1L shl 20) or (1L shl 19))
                x11.XSendEvent(display, root, 0, mask, ev)
                x11.XFlush(display)
                true
            } finally {
                x11.XCloseDisplay(display)
            }
        }
        else -> false
    }
}.getOrDefault(false)

/**
 * Global hardware media key listener without mouse hooks so fullscreen games keep cursor capture.
 * Windows uses native RegisterHotKey; Linux uses MPRIS2 D-Bus (never XRecord/JNativeHook).
 */
class DesktopMediaKeysController(
    private val scope: CoroutineScope,
    private val controllerProvider: () -> PlaybackController?,
) : Closeable {

    private var registered = false
    @Volatile
    private var winThreadId = 0

    private val lastHandledAtMs = java.util.concurrent.ConcurrentHashMap<Int, Long>()

    private fun dispatchMediaAction(code: Int) {
        val ctrl = controllerProvider() ?: return
        val now = System.currentTimeMillis()
        val prev = lastHandledAtMs[code] ?: 0L
        if (now - prev < 240L) return
        lastHandledAtMs[code] = now
        when (code) {
            HOTKEY_PLAY_PAUSE -> scope.launch { ctrl.togglePlayPause() }
            HOTKEY_STOP -> scope.launch { ctrl.liftTonearm() }
            HOTKEY_NEXT -> scope.launch { ctrl.skipNext() }
            HOTKEY_PREV -> scope.launch { ctrl.skipPrevious() }
        }
    }

    private companion object {
        const val HOTKEY_PLAY_PAUSE = 1
        const val HOTKEY_STOP = 2
        const val HOTKEY_NEXT = 3
        const val HOTKEY_PREV = 4
        const val VK_MEDIA_NEXT_TRACK = 0xB0
        const val VK_MEDIA_PREV_TRACK = 0xB1
        const val VK_MEDIA_STOP = 0xB2
        const val VK_MEDIA_PLAY_PAUSE = 0xB3
        const val WM_HOTKEY = 0x0312
        const val WM_QUIT = 0x0012
    }

    fun start() {
        if (registered || GraphicsEnvironment.isHeadless()) return
        val os = System.getProperty("os.name").orEmpty().lowercase()
        if (!os.contains("win")) return
        registered = true
        thread(isDaemon = true, name = "platter-media-keys") {
            runCatching {
                val u32 = User32.INSTANCE
                winThreadId = Kernel32.INSTANCE.GetCurrentThreadId()
                u32.RegisterHotKey(null, HOTKEY_PLAY_PAUSE, 0, VK_MEDIA_PLAY_PAUSE)
                u32.RegisterHotKey(null, HOTKEY_STOP, 0, VK_MEDIA_STOP)
                u32.RegisterHotKey(null, HOTKEY_NEXT, 0, VK_MEDIA_NEXT_TRACK)
                u32.RegisterHotKey(null, HOTKEY_PREV, 0, VK_MEDIA_PREV_TRACK)
                val msg = WinUser.MSG()
                while (u32.GetMessage(msg, null, 0, 0) > 0) {
                    if (msg.message == WM_HOTKEY) {
                        dispatchMediaAction(msg.wParam.toInt())
                    }
                }
                u32.UnregisterHotKey(null, HOTKEY_PLAY_PAUSE)
                u32.UnregisterHotKey(null, HOTKEY_STOP)
                u32.UnregisterHotKey(null, HOTKEY_NEXT)
                u32.UnregisterHotKey(null, HOTKEY_PREV)
            }
            winThreadId = 0
        }
    }

    override fun close() {
        if (!registered) return
        registered = false
        val tid = winThreadId
        if (tid != 0) {
            runCatching {
                User32.INSTANCE.PostThreadMessage(tid, WM_QUIT, WinDef.WPARAM(0L), WinDef.LPARAM(0L))
            }
        }
    }
}

@DBusInterfaceName("org.mpris.MediaPlayer2")
interface MprisRootInterface : DBusInterface {
    fun Raise()
    fun Quit()
}

@DBusInterfaceName("org.mpris.MediaPlayer2.Player")
interface MprisPlayerInterface : DBusInterface {
    fun Next()
    fun Previous()
    fun Pause()
    fun PlayPause()
    fun Stop()
    fun Play()
    fun Seek(Offset: Long)
    fun SetPosition(TrackId: DBusPath, Position: Long)
    fun OpenUri(Uri: String)
}

/**
 * Linux MPRIS2 D-Bus exporter (`org.mpris.MediaPlayer2.platter`).
 * Enables GNOME/KDE lockscreen widgets, media applets, and `playerctl` hardware controls.
 */
class DesktopMprisController(
    private val scope: CoroutineScope,
    private val backend: DesktopPlaybackBackend,
    private val controllerProvider: () -> PlaybackController?,
    private val onRaiseWindow: () -> Unit,
    private val onQuitApp: () -> Unit,
    private val onOpenUri: (String) -> Unit,
) : Closeable {

    companion object {
        const val BUS_NAME = "org.mpris.MediaPlayer2.platter"
        const val OBJECT_PATH = "/org/mpris/MediaPlayer2"
        const val IFACE_ROOT = "org.mpris.MediaPlayer2"
        const val IFACE_PLAYER = "org.mpris.MediaPlayer2.Player"
    }

    private var connection: DBusConnection? = null
    private var exported: MprisExportedObject? = null
    private var metaListener: ((DesktopTrackMetadata?) -> Unit)? = null
    private val signalExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "platter-mpris-signals").apply { isDaemon = true }
    }

    fun start(busAddressOverride: String? = null): Boolean {
        val busAddr = busAddressOverride ?: System.getenv("DBUS_SESSION_BUS_ADDRESS")
        if (!DesktopOs.isLinux && busAddressOverride.isNullOrBlank()) return false
        if (busAddr.isNullOrBlank()) return false

        return runCatching {
            val builder = if (busAddressOverride.isNullOrBlank()) {
                DBusConnectionBuilder.forSessionBus()
            } else {
                DBusConnectionBuilder.forAddress(busAddressOverride)
            }
            val conn = builder.withShared(false).build()
            val obj = MprisExportedObject(conn)
            conn.requestBusName(BUS_NAME)
            conn.exportObject(OBJECT_PATH, obj)
            connection = conn
            exported = obj

            backend.addListener(obj.backendListener)
            val listener: (DesktopTrackMetadata?) -> Unit = { _ -> obj.emitPlayerProperties() }
            metaListener = listener
            backend.addMetadataListener(listener)
            true
        }.onFailure {
            close()
        }.getOrDefault(false)
    }

    override fun close() {
        exported?.let { backend.removeListener(it.backendListener) }
        metaListener?.let { backend.removeMetadataListener(it) }
        metaListener = null
        val conn = connection
        connection = null
        exported = null
        signalExecutor.shutdownNow()
        if (conn != null) {
            runCatching { conn.unExportObject(OBJECT_PATH) }
            runCatching { conn.releaseBusName(BUS_NAME) }
            runCatching { conn.disconnect() }
        }
    }

    private inner class MprisExportedObject(
        private val conn: DBusConnection,
    ) : MprisRootInterface, MprisPlayerInterface, Properties {

        val backendListener = object : PlaybackBackend.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = emitPlayerProperties()
            override fun onPlaybackStateChanged(isBuffering: Boolean, isReady: Boolean, isEnded: Boolean) {
                emitPlayerProperties()
            }
            override fun onAutoTransition(mediaId: String) = emitPlayerProperties()
            override fun onPlayerError(message: String) = Unit
        }

        override fun getObjectPath(): String = OBJECT_PATH
        override fun isRemote(): Boolean = false

        override fun Raise() = onRaiseWindow()
        override fun Quit() = onQuitApp()

        override fun Next() {
            scope.launch { controllerProvider()?.skipNext() }
        }

        override fun Previous() {
            scope.launch { controllerProvider()?.skipPrevious() }
        }

        override fun Pause() {
            scope.launch { controllerProvider()?.liftTonearm() }
        }

        override fun PlayPause() {
            scope.launch { controllerProvider()?.togglePlayPause() }
        }

        override fun Stop() {
            scope.launch { controllerProvider()?.liftTonearm() }
        }

        override fun Play() {
            scope.launch { controllerProvider()?.dropTonearm() }
        }

        override fun Seek(Offset: Long) {
            val targetMs = (backend.currentPositionMs + Offset / 1000L).coerceAtLeast(0L)
            scope.launch { controllerProvider()?.seekToMs(targetMs) }
        }

        override fun SetPosition(TrackId: DBusPath, Position: Long) {
            val curId = backend.currentMediaId
            if (curId != null && TrackId.path != buildTrackObjectPath(curId)) return
            val targetMs = (Position / 1000L).coerceAtLeast(0L)
            scope.launch { controllerProvider()?.seekToMs(targetMs) }
        }

        override fun OpenUri(Uri: String) {
            if (Uri.isNotBlank()) onOpenUri(Uri)
        }

        @Suppress("UNCHECKED_CAST")
        override fun <A> Get(interfaceName: String, propertyName: String): A {
            val props = when (interfaceName) {
                IFACE_ROOT -> rootProperties()
                IFACE_PLAYER -> playerProperties()
                else -> emptyMap()
            }
            return (props[propertyName] ?: Variant("")) as A
        }

        override fun <A> Set(interfaceName: String, propertyName: String, value: A) {
            if (interfaceName != IFACE_PLAYER) return
            val raw = if (value is Variant<*>) value.value else value
            when (propertyName) {
                "Volume" -> (raw as? Number)?.let { num ->
                    val vol = num.toFloat().coerceIn(0f, 1f)
                    val ctrl = controllerProvider()
                    if (ctrl != null) {
                        ctrl.setVolume(vol)
                    } else {
                        backend.volume = vol
                    }
                }
                "Rate" -> (raw as? Number)?.let { backend.playbackSpeed = it.toFloat().coerceIn(0.5f, 2.0f) }
                "LoopStatus" -> (raw as? String)?.let { loop ->
                    val mode = when (loop) {
                        "Track" -> com.platter.music.domain.model.RepeatMode.ONE
                        "Playlist" -> com.platter.music.domain.model.RepeatMode.ALL
                        else -> com.platter.music.domain.model.RepeatMode.OFF
                    }
                    scope.launch { controllerProvider()?.setRepeatMode(mode) }
                }
                "Shuffle" -> (raw as? Boolean)?.let { enabled ->
                    scope.launch {
                        val ctrl = controllerProvider() ?: return@launch
                        if (ctrl.state.value.isShuffleEnabled != enabled) {
                            ctrl.toggleShuffle()
                        }
                    }
                }
            }
        }

        override fun GetAll(interfaceName: String): MutableMap<String, Variant<*>> {
            return when (interfaceName) {
                IFACE_ROOT -> rootProperties().toMutableMap()
                IFACE_PLAYER -> playerProperties().toMutableMap()
                else -> mutableMapOf()
            }
        }

        fun emitPlayerProperties() {
            runCatching {
                signalExecutor.execute {
                    if (connection !== conn || exported !== this) return@execute
                    runCatching {
                        conn.sendMessage(
                            Properties.PropertiesChanged(
                                OBJECT_PATH,
                                IFACE_PLAYER,
                                playerProperties(),
                                emptyList(),
                            ),
                        )
                    }
                }
            }
        }

        private fun rootProperties(): Map<String, Variant<*>> = mapOf(
            "CanQuit" to Variant(true),
            "CanRaise" to Variant(true),
            "HasTrackList" to Variant(false),
            "Identity" to Variant("Platter"),
            "DesktopEntry" to Variant("platter"),
            "SupportedUriSchemes" to Variant(listOf("platter", "https", "yandexmusic"), "as"),
            "SupportedMimeTypes" to Variant(
                listOf("audio/mpeg", "audio/flac", "audio/mp4", "audio/aac", "audio/ogg"),
                "as",
            ),
        )

        private fun playerProperties(): Map<String, Variant<*>> {
            val meta = backend.currentMetadata()
            val status = when {
                backend.isPlaying -> "Playing"
                meta != null -> "Paused"
                else -> "Stopped"
            }
            val ctrlState = controllerProvider()?.state?.value
            val loopStatus = when (ctrlState?.repeatMode) {
                com.platter.music.domain.model.RepeatMode.ONE -> "Track"
                com.platter.music.domain.model.RepeatMode.ALL -> "Playlist"
                else -> "None"
            }
            return mapOf(
                "PlaybackStatus" to Variant(status),
                "LoopStatus" to Variant(loopStatus),
                "Rate" to Variant(backend.playbackSpeed.toDouble()),
                "Shuffle" to Variant(ctrlState?.isShuffleEnabled == true),
                "Metadata" to Variant(buildMetadataMap(meta), "a{sv}"),
                "Volume" to Variant(backend.volume.toDouble()),
                "Position" to Variant(backend.currentPositionMs.coerceAtLeast(0L) * 1000L),
                "MinimumRate" to Variant(0.5),
                "MaximumRate" to Variant(2.0),
                "CanGoNext" to Variant(meta?.hasNext == true),
                "CanGoPrevious" to Variant(meta?.hasPrev == true),
                "CanPlay" to Variant(true),
                "CanPause" to Variant(true),
                "CanSeek" to Variant(backend.durationMs > 0L),
                "CanControl" to Variant(true),
            )
        }

        private fun buildMetadataMap(meta: DesktopTrackMetadata?): Map<String, Variant<*>> {
            if (meta == null) return emptyMap()
            val map = linkedMapOf<String, Variant<*>>(
                "mpris:trackid" to Variant(DBusPath(buildTrackObjectPath(meta.mediaId))),
                "mpris:length" to Variant(backend.durationMs.coerceAtLeast(0L) * 1000L),
                "xesam:title" to Variant(meta.title),
                "xesam:artist" to Variant(listOf(meta.artist.ifBlank { "Platter" }), "as"),
            )
            meta.album?.takeIf { it.isNotBlank() }?.let { map["xesam:album"] = Variant(it) }
            meta.artworkUrl?.takeIf { it.isNotBlank() }?.let { map["mpris:artUrl"] = Variant(it) }
            return map
        }

        private fun buildTrackObjectPath(mediaId: String): String {
            val safe = mediaId.replace(Regex("[^A-Za-z0-9_]"), "_").ifBlank { "track" }
            return "/org/mpris/MediaPlayer2/track/$safe"
        }
    }
}

class DesktopPlatformUiActions(
    private val paths: DesktopPlatformPaths,
    private val preferences: AppPreferences,
    private val ownerFrameProvider: () -> Frame? = { null },
    private val onLocalFoldersChanged: () -> Unit = {},
    private val onPrepareForRestart: () -> Unit = {},
) : PlatformUiActions {

    override val appVersionName: String = AppConfig.APP_VERSION_NAME
    override val isDesktop: Boolean = true
    override val deviceDisplayName: String by lazy {
        val host = runCatching { java.net.InetAddress.getLocalHost().hostName }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("localhost", ignoreCase = true) }
        host ?: System.getProperty("os.name")?.trim()?.takeIf { it.isNotBlank() } ?: "Desktop"
    }

    override fun hasLocalAudioPermission(): Boolean = true

    override fun requestLocalAudioPermission(onResult: (Boolean) -> Unit) {
        onResult(true)
    }

    override fun pickPlaylistCoverImage(onResult: (Result<ByteArray>?) -> Unit) =
        pickDesktopImage(preserveAspect = false, onResult = onResult)

    override fun pickChatImage(onResult: (Result<ByteArray>?) -> Unit) =
        pickDesktopImage(preserveAspect = true, onResult = onResult)

    private fun pickDesktopImage(preserveAspect: Boolean, onResult: (Result<ByteArray>?) -> Unit) {
        if (GraphicsEnvironment.isHeadless()) {
            onResult(null)
            return
        }
        SwingUtilities.invokeLater {
            val dialog = FileDialog(ownerFrameProvider(), "Platter — Image", FileDialog.LOAD).apply {
                filenameFilter = FilenameFilter { _, name ->
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    ext in setOf("jpg", "jpeg", "png", "webp", "bmp")
                }
                isVisible = true
            }
            val filePath = dialog.file?.let { fileName -> File(dialog.directory, fileName) }
            if (filePath == null || !filePath.isFile) {
                onResult(null)
                return@invokeLater
            }
            java.util.concurrent.ForkJoinPool.commonPool().execute {
                val result = runCatching {
                    if (preserveAspect) DesktopImageHelper.decodeCompressedChatJpeg(filePath)
                    else DesktopImageHelper.decodeCenteredSquareJpeg(filePath)
                }
                onResult(result)
            }
        }
    }

    override fun supportsCustomMusicFolders(): Boolean = true

    override fun getLocalMusicFolders(): List<String> = preferences.getLocalMusicFolders()

    override fun addLocalMusicFolder(onResult: (List<String>) -> Unit) {
        if (GraphicsEnvironment.isHeadless()) {
            onResult(getLocalMusicFolders())
            return
        }
        SwingUtilities.invokeLater {
            val chooser = JFileChooser().apply {
                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                isAcceptAllFileFilterUsed = false
            }
            val state = chooser.showOpenDialog(ownerFrameProvider())
            if (state == JFileChooser.APPROVE_OPTION) {
                val chosen = chooser.selectedFile?.absolutePath
                if (!chosen.isNullOrBlank()) {
                    val current = preferences.getLocalMusicFolders()
                    if (chosen !in current) {
                        preferences.setLocalMusicFolders(current + chosen)
                        onLocalFoldersChanged()
                    }
                }
            }
            onResult(preferences.getLocalMusicFolders())
        }
    }

    override fun removeLocalMusicFolder(path: String): List<String> {
        val next = preferences.getLocalMusicFolders().filterNot { it == path }
        preferences.setLocalMusicFolders(next)
        onLocalFoldersChanged()
        return next
    }

    override fun supportsTraySetting(): Boolean = true

    override fun isMinimizeToTrayEnabled(): Boolean = preferences.isMinimizeToTrayEnabled()

    override fun setMinimizeToTrayEnabled(enabled: Boolean) {
        preferences.setMinimizeToTrayEnabled(enabled)
    }

    override fun copyToClipboard(label: String, text: String) {
        if (GraphicsEnvironment.isHeadless()) return
        runCatching {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        }
    }

    override fun shareText(title: String, text: String): Boolean {
        copyToClipboard(title, text)
        return false
    }

    override fun openExternalUrl(url: String) {
        val parsed = runCatching { URI(url.trim()) }.getOrNull() ?: return
        val scheme = parsed.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return
        val desktopOpened = !GraphicsEnvironment.isHeadless() &&
            Desktop.isDesktopSupported() &&
            Desktop.getDesktop().isSupported(Desktop.Action.BROWSE) &&
            runCatching { Desktop.getDesktop().browse(parsed); true }.getOrDefault(false)
        if (desktopOpened) return

        runCatching {
            val cmd = when {
                DesktopOs.isLinux -> listOf("xdg-open", parsed.toASCIIString())
                DesktopOs.isWindows -> listOf("rundll32", "url.dll,FileProtocolHandler", parsed.toASCIIString())
                else -> listOf("open", parsed.toASCIIString())
            }
            ProcessBuilder(cmd)
                .redirectInput(ProcessBuilder.Redirect.DISCARD)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }
    }

    override fun clearOAuthSession() {
        DesktopOAuthBrowserHost.clearCookies()
    }

    override suspend fun shareRecapPoster(
        recap: ListeningRecap,
        strings: PlatterStrings,
        coverUrl: String?,
        bgColor: Int,
        surfaceColor: Int,
        surfaceVariantColor: Int,
        primaryColor: Int,
        onPrimaryColor: Int,
        onSurfaceColor: Int,
        mutedColor: Int,
        outlineColor: Int,
        vinylBodyColor: Int,
        summaryText: String,
    ): ShareOutcome = DesktopRecapExporter.exportAndShareRecapPoster(
        paths = paths,
        recap = recap,
        strings = strings,
        coverUrl = coverUrl,
        bgColor = bgColor,
        surfaceColor = surfaceColor,
        surfaceVariantColor = surfaceVariantColor,
        primaryColor = primaryColor,
        onPrimaryColor = onPrimaryColor,
        onSurfaceColor = onSurfaceColor,
        mutedColor = mutedColor,
        outlineColor = outlineColor,
        vinylBodyColor = vinylBodyColor,
        summaryText = summaryText,
    )

    override suspend fun savePngImage(
        fileName: String,
        pngBytes: ByteArray,
    ): String? = withContext(Dispatchers.IO) {
        if (pngBytes.isEmpty()) return@withContext null
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "platter_card.png" }
        val finalName = if (safeName.endsWith(".png", ignoreCase = true)) safeName else "$safeName.png"
        runCatching {
            val baseDir = runCatching {
                File(DesktopPlatformPaths.defaultPicturesDir(), "Platter").apply { mkdirs() }
                    .takeIf { it.isDirectory && it.canWrite() }
            }.getOrNull() ?: File(paths.filesDir, "shared_cards").apply { mkdirs() }
            val out = File(baseDir, finalName)
            out.writeBytes(pngBytes)
            out.absolutePath
        }.getOrNull()
    }

    override suspend fun sharePngImage(
        fileName: String,
        pngBytes: ByteArray,
        title: String,
        caption: String,
    ): ShareOutcome? {
        val savedPath = savePngImage(fileName, pngBytes) ?: return null
        DesktopRecapExporter.copyPosterToClipboard(pngBytes, caption.ifBlank { title })
        val strings = resolveStrings(preferences.settings.value.appLanguage)
        return ShareOutcome.CopiedOrSaved(strings.lyricsCardSavedDesktopMsg(savedPath))
    }

    override suspend fun checkLatestUpdate(): ReleaseUpdate? {
        return AppUpdater.checkLatestRelease(
            currentVersion = appVersionName,
            userAgent = "PlatterDesktop/$appVersionName",
            allowReleasePageFallback = true,
            assetSelector = { assets ->
                val lowerNames = assets.associateBy { it.name.lowercase(Locale.ROOT) }
                val candidates = if (DesktopOs.isWindows) {
                    listOf(".msi", ".exe", "windows-x64-portable.zip", "windows-x64.jar", "universal.jar")
                } else {
                    val isFedoraOrRhel = File("/etc/redhat-release").isFile ||
                        File("/etc/fedora-release").isFile ||
                        (!File("/etc/debian_version").isFile && File("/usr/bin/rpm").isFile)
                    val isDebian = File("/etc/debian_version").isFile
                    val appImageEnv = System.getenv("APPIMAGE")
                    val rpmInstalled = appImageEnv.isNullOrBlank() &&
                        File("/opt/platter/bin/Platter").isFile &&
                        probeCommandSuccess(listOf("rpm", "-q", "platter"))
                    val debInstalled = appImageEnv.isNullOrBlank() &&
                        !rpmInstalled &&
                        File("/opt/platter/bin/Platter").isFile &&
                        probeCommandSuccess(listOf("dpkg-query", "-W", "-f=${'$'}{Status}", "platter"))
                    selectLinuxUpdateCandidates(
                        appImageEnv = appImageEnv,
                        isRpmInstalled = rpmInstalled,
                        isDebInstalled = debInstalled,
                        isFedoraOrRhelHost = isFedoraOrRhel,
                        isDebianHost = isDebian,
                    )
                }
                candidates.firstNotNullOfOrNull { suffix ->
                    lowerNames.entries.firstOrNull { (name, _) -> name.endsWith(suffix) }?.value
                }
            },
        )
    }

    override suspend fun downloadAndApplyUpdate(
        update: ReleaseUpdate,
        onProgress: (Float) -> Unit,
    ): String? {
        if (update.downloadUrl.isBlank()) {
            openExternalUrl(update.htmlUrl.ifBlank { AppUpdater.RELEASES_PAGE_URL })
            return resolveStrings(preferences.settings.value.appLanguage).desktopUpdateOpenedMsg
        }
        val updatesDir = File(paths.cacheDir, "updates")
        val target = AppUpdater.downloadFile(
            updatesDir = updatesDir,
            fileName = update.assetName.ifBlank { "platter-update" },
            url = update.downloadUrl,
            onProgress = onProgress,
            expectedSizeBytes = update.sizeBytes,
        )
        return withContext(Dispatchers.IO) {
            val name = target.name.lowercase(Locale.ROOT)
            if (DesktopOs.isLinux) {
                when {
                    name.endsWith(".rpm") -> {
                        val exit = runBlockingCommand(
                            listOf(
                                "pkexec",
                                "sh",
                                "-c",
                                "if command -v dnf >/dev/null 2>&1; then dnf install -y --nogpgcheck \"\$1\" || rpm -Uvh --replacepkgs --nosignature \"\$1\"; " +
                                    "elif command -v zypper >/dev/null 2>&1; then zypper --non-interactive install --allow-unsigned-rpm \"\$1\"; " +
                                    "else rpm -Uvh --replacepkgs --nosignature \"\$1\"; fi",
                                "_",
                                target.absolutePath,
                            ),
                        )
                        if (exit == 0 && File("/opt/platter/bin/Platter").isFile) {
                            onPrepareForRestart()
                            relaunchDetached("/opt/platter/bin/Platter")
                            exitProcess(0)
                        }
                    }

                    name.endsWith(".deb") -> {
                        val exit = runBlockingCommand(
                            listOf(
                                "pkexec",
                                "sh",
                                "-c",
                                "apt-get install -y \"\$1\" || (dpkg -i \"\$1\" && apt-get install -f -y)",
                                "_",
                                target.absolutePath,
                            ),
                        )
                        if (exit == 0 && File("/opt/platter/bin/Platter").isFile) {
                            onPrepareForRestart()
                            relaunchDetached("/opt/platter/bin/Platter")
                            exitProcess(0)
                        }
                    }

                    name.endsWith(".appimage") -> {
                        target.setExecutable(true)
                        val runningAppImage = System.getenv("APPIMAGE")?.trim()?.takeIf { it.isNotEmpty() }
                        val launchPath = if (runningAppImage != null) {
                            val currentFile = File(runningAppImage)
                            val tmpDest = File(currentFile.parentFile ?: updatesDir, "${currentFile.name}.update.tmp")
                            val replaced = runCatching {
                                Files.copy(target.toPath(), tmpDest.toPath(), StandardCopyOption.REPLACE_EXISTING)
                                tmpDest.setExecutable(true)
                                runCatching {
                                    Files.move(tmpDest.toPath(), currentFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                                }.recoverCatching {
                                    Files.move(tmpDest.toPath(), currentFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                                }.getOrThrow()
                                target.delete()
                                true
                            }.getOrDefault(false)
                            if (!replaced) runCatching { tmpDest.delete() }
                            if (replaced) currentFile.absolutePath else target.absolutePath
                        } else {
                            target.absolutePath
                        }
                        onPrepareForRestart()
                        relaunchDetached(launchPath)
                        exitProcess(0)
                    }
                }
            }

            val openTarget = if (
                name.endsWith(".msi") ||
                name.endsWith(".exe") ||
                name.endsWith(".deb") ||
                name.endsWith(".rpm")
            ) {
                target
            } else {
                updatesDir
            }
            val opened = !GraphicsEnvironment.isHeadless() &&
                Desktop.isDesktopSupported() &&
                Desktop.getDesktop().isSupported(Desktop.Action.OPEN) &&
                runCatching {
                    Desktop.getDesktop().open(openTarget)
                    true
                }.getOrDefault(false)
            if (!opened && DesktopOs.isLinux) {
                val fileOpened = runCatching {
                    ProcessBuilder("xdg-open", openTarget.absolutePath).start().waitFor() == 0
                }.getOrDefault(false)
                if (!fileOpened && openTarget != updatesDir) {
                    runCatching { ProcessBuilder("xdg-open", updatesDir.absolutePath).start() }
                }
            }
            null
        }
    }

    private fun probeCommandSuccess(cmd: List<String>): Boolean = runCatching {
        val proc = ProcessBuilder(cmd)
            .redirectInput(ProcessBuilder.Redirect.DISCARD)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        if (!proc.waitFor(2L, TimeUnit.SECONDS)) {
            proc.destroyForcibly()
            false
        } else {
            proc.exitValue() == 0
        }
    }.getOrDefault(false)

    private fun runBlockingCommand(cmd: List<String>): Int = runCatching {
        ProcessBuilder(cmd)
            .redirectInput(ProcessBuilder.Redirect.DISCARD)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
            .waitFor()
    }.getOrDefault(-1)

    private fun relaunchDetached(executablePath: String) {
        runCatching {
            val useSetsid = File("/usr/bin/setsid").isFile || File("/bin/setsid").isFile
            val cmd = if (useSetsid) listOf("setsid", "-f", executablePath) else listOf(executablePath)
            ProcessBuilder(cmd)
                .redirectInput(ProcessBuilder.Redirect.DISCARD)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }
    }
}

internal fun selectLinuxUpdateCandidates(
    appImageEnv: String?,
    isRpmInstalled: Boolean,
    isDebInstalled: Boolean,
    isFedoraOrRhelHost: Boolean,
    isDebianHost: Boolean,
): List<String> = when {
    !appImageEnv.isNullOrBlank() -> listOf(".appimage", "linux-x64-portable.tar.gz", "linux-x64.jar", "universal.jar", ".rpm", ".deb")
    isRpmInstalled -> listOf(".rpm", ".appimage", "linux-x64-portable.tar.gz", "linux-x64.jar", "universal.jar")
    isDebInstalled -> listOf(".deb", ".appimage", "linux-x64-portable.tar.gz", "linux-x64.jar", "universal.jar")
    isFedoraOrRhelHost -> listOf(".rpm", ".appimage", ".deb", "linux-x64-portable.tar.gz", "linux-x64.jar", "universal.jar")
    isDebianHost -> listOf(".deb", ".appimage", ".rpm", "linux-x64-portable.tar.gz", "linux-x64.jar", "universal.jar")
    else -> listOf(".appimage", ".rpm", ".deb", "linux-x64-portable.tar.gz", "linux-x64.jar", "universal.jar")
}
