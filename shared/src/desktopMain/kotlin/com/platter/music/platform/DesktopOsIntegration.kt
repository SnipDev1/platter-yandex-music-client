package com.platter.music.platform

import com.github.kwhat.jnativehook.GlobalScreen
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener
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
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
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
import java.nio.file.StandardOpenOption
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Level
import java.util.logging.Logger
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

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
                        val line = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8)).readLine()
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

    companion object {
        private const val FOCUS_TOKEN = "__FOCUS__"

        fun acquireOrForward(
            configDir: File,
            args: Array<String>,
            onDeepLink: (String) -> Unit,
            onBringToFront: () -> Unit,
        ): DesktopSingleInstance? {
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
            }.getOrNull() ?: return null

            val fileLock = runCatching { channel.tryLock() }.getOrNull()
            if (fileLock == null) {
                runCatching { channel.close() }
                forwardToRunningInstance(portFile, payload)
                return null
            }

            return runCatching {
                val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
                val secret = UUID.randomUUID().toString()
                portFile.writeText("${server.localPort}:$secret", Charsets.UTF_8)
                DesktopSingleInstance(
                    lockChannel = channel,
                    lock = fileLock,
                    portFile = portFile,
                    server = server,
                    secret = secret,
                    onDeepLink = onDeepLink,
                    onBringToFront = onBringToFront,
                )
            }.onFailure {
                runCatching { fileLock.release() }
                runCatching { channel.close() }
            }.getOrNull()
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

/**
 * Global hardware media key listener via JNativeHook (Windows + X11/XWayland).
 * Safely degrades to no-op in headless or restricted Wayland environments.
 */
class DesktopMediaKeysController(
    private val scope: CoroutineScope,
    private val controllerProvider: () -> PlaybackController?,
) : Closeable {

    private var registered = false

    private val keyListener = object : NativeKeyListener {
        override fun nativeKeyPressed(e: NativeKeyEvent) {
            val ctrl = controllerProvider() ?: return
            when (e.keyCode) {
                NativeKeyEvent.VC_MEDIA_PLAY -> scope.launch { ctrl.togglePlayPause() }
                NativeKeyEvent.VC_MEDIA_STOP -> scope.launch { ctrl.liftTonearm() }
                NativeKeyEvent.VC_MEDIA_NEXT -> scope.launch { ctrl.skipNext() }
                NativeKeyEvent.VC_MEDIA_PREVIOUS -> scope.launch { ctrl.skipPrevious() }
            }
        }
    }

    fun start() {
        if (registered || GraphicsEnvironment.isHeadless()) return
        thread(isDaemon = true, name = "platter-media-keys") {
            runCatching {
                Logger.getLogger(GlobalScreen::class.java.`package`.name).apply {
                    level = Level.OFF
                    useParentHandlers = false
                }
                if (!GlobalScreen.isNativeHookRegistered()) {
                    GlobalScreen.registerNativeHook()
                }
                GlobalScreen.addNativeKeyListener(keyListener)
                registered = true
            }
        }
    }

    override fun close() {
        if (!registered) return
        registered = false
        runCatching {
            GlobalScreen.removeNativeKeyListener(keyListener)
            if (GlobalScreen.isNativeHookRegistered()) {
                GlobalScreen.unregisterNativeHook()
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
        metaListener?.let { backend.removeMetadataListener(it) }
        metaListener = null
        val conn = connection
        connection = null
        exported = null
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
                "Volume" -> (raw as? Number)?.let { backend.volume = it.toFloat().coerceIn(0f, 1.5f) }
                "Rate" -> (raw as? Number)?.let { backend.playbackSpeed = it.toFloat().coerceIn(0.5f, 2.0f) }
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
                conn.sendMessage(
                    Properties.PropertiesChanged(
                        OBJECT_PATH,
                        IFACE_PLAYER,
                        playerProperties(),
                        emptyList(),
                    )
                )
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
            return mapOf(
                "PlaybackStatus" to Variant(status),
                "LoopStatus" to Variant("None"),
                "Rate" to Variant(backend.playbackSpeed.toDouble()),
                "Shuffle" to Variant(false),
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

    override fun pickPlaylistCoverImage(onResult: (Result<ByteArray>?) -> Unit) {
        if (GraphicsEnvironment.isHeadless()) {
            onResult(null)
            return
        }
        SwingUtilities.invokeLater {
            val dialog = FileDialog(ownerFrameProvider(), "Platter — Cover Image", FileDialog.LOAD).apply {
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
            val result = runCatching { DesktopImageHelper.decodeCenteredSquareJpeg(filePath) }
            onResult(result)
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
        val parsed = runCatching { URI(url) }.getOrNull() ?: return
        val desktopOpened = !GraphicsEnvironment.isHeadless() &&
            Desktop.isDesktopSupported() &&
            Desktop.getDesktop().isSupported(Desktop.Action.BROWSE) &&
            runCatching { Desktop.getDesktop().browse(parsed); true }.getOrDefault(false)
        if (desktopOpened) return

        runCatching {
            when {
                DesktopOs.isLinux -> ProcessBuilder("xdg-open", url).start()
                DesktopOs.isWindows -> ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start()
                else -> ProcessBuilder("open", url).start()
            }
        }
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
                    val preferRpm = File("/etc/redhat-release").isFile ||
                        File("/etc/fedora-release").isFile ||
                        (!File("/etc/debian_version").isFile && File("/usr/bin/rpm").isFile)
                    val pkgOrder = if (preferRpm) listOf(".rpm", ".deb") else listOf(".deb", ".rpm")
                    listOf(".appimage") + pkgOrder + listOf("linux-x64-portable.tar.gz", "linux-x64.jar", "universal.jar")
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
        )
        withContext(Dispatchers.IO) {
            val name = target.name.lowercase(Locale.ROOT)
            if (DesktopOs.isLinux && name.endsWith(".appimage")) {
                target.setExecutable(true)
            }
            val opened = !GraphicsEnvironment.isHeadless() &&
                Desktop.isDesktopSupported() &&
                Desktop.getDesktop().isSupported(Desktop.Action.OPEN) &&
                runCatching {
                    Desktop.getDesktop().open(
                        if (
                            name.endsWith(".msi") ||
                            name.endsWith(".exe") ||
                            name.endsWith(".deb") ||
                            name.endsWith(".rpm")
                        ) {
                            target
                        } else {
                            updatesDir
                        },
                    )
                    true
                }.getOrDefault(false)
            if (!opened && DesktopOs.isLinux) {
                runCatching { ProcessBuilder("xdg-open", updatesDir.absolutePath).start() }
            }
        }
        return null
    }
}
