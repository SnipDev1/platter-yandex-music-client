package com.platter.music.platform

import java.awt.image.BufferedImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.Tuple
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.annotations.Position
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant

@DBusInterfaceName("org.freedesktop.DBus")
interface DBusDaemonLookup : DBusInterface {
    fun NameHasOwner(name: String): Boolean
}

@DBusInterfaceName("org.kde.StatusNotifierWatcher")
interface StatusNotifierWatcherProxy : DBusInterface {
    fun RegisterStatusNotifierItem(service: String)
}

@DBusInterfaceName("org.kde.StatusNotifierItem")
interface StatusNotifierItemInterface : DBusInterface {
    fun ContextMenu(x: Int, y: Int)
    fun Activate(x: Int, y: Int)
    fun SecondaryActivate(x: Int, y: Int)
    fun Scroll(delta: Int, orientation: String)

    class NewTitle(path: String) : DBusSignal(path)
    class NewIcon(path: String) : DBusSignal(path)
    class NewStatus(path: String, val status: String) : DBusSignal(path, status)
    class NewToolTip(path: String) : DBusSignal(path)
}

@DBusInterfaceName("com.canonical.dbusmenu")
interface CanonicalDbusMenuInterface : DBusInterface {
    fun GetLayout(parentId: Int, recursionDepth: Int, propertyNames: Array<String>): DbusTwoTuple<UInt32, DbusMenuLayoutNode>
    fun GetGroupProperties(ids: Array<Int>, propertyNames: Array<String>): Array<DbusMenuGroupProperty>
    fun GetProperty(id: Int, name: String): Variant<*>
    fun Event(id: Int, eventId: String, data: Variant<*>, timestamp: UInt32)
    fun EventGroup(events: Array<DbusMenuEventItem>): Array<Int>
    fun AboutToShow(id: Int): Boolean
    fun AboutToShowGroup(ids: Array<Int>): DbusTwoTuple<Array<Int>, Array<Int>>

    class LayoutUpdated(path: String, val revision: UInt32, val parent: Int) : DBusSignal(path, revision, parent)
}

class SniPixmap(
    @field:Position(0) val width: Int,
    @field:Position(1) val height: Int,
    @field:Position(2) val data: ByteArray,
) : Struct()

class SniToolTip(
    @field:Position(0) val iconName: String,
    @field:Position(1) val iconData: Array<SniPixmap>,
    @field:Position(2) val title: String,
    @field:Position(3) val description: String,
) : Struct()

class DbusMenuLayoutNode(
    @field:Position(0) val id: Int,
    @field:Position(1) val properties: Map<String, Variant<*>>,
    @field:Position(2) val children: Array<Variant<*>>,
) : Struct()

class DbusTwoTuple<A, B>(
    @field:Position(0) val first: A,
    @field:Position(1) val second: B,
) : Tuple()

class DbusMenuGroupProperty(
    @field:Position(0) val id: Int,
    @field:Position(1) val properties: Map<String, Variant<*>>,
) : Struct()

class DbusMenuEventItem(
    @field:Position(0) val id: Int,
    @field:Position(1) val eventId: String,
    @field:Position(2) val data: Variant<*>,
    @field:Position(3) val timestamp: UInt32,
) : Struct()

data class LinuxTrayMenuState(
    val windowVisible: Boolean = true,
    val showLabel: String = "Show Platter",
    val hideLabel: String = "Platter (hide to tray)",
    val nowPlayingLabel: String = "Platter",
    val playPauseLabel: String = "Play",
    val nextLabel: String = "Next track",
    val hasNext: Boolean = false,
    val prevLabel: String = "Previous track",
    val hasPrev: Boolean = false,
    val likeLabel: String? = null,
    val exitLabel: String = "Exit",
)

interface LinuxTrayCallbacks {
    fun onShowOrToggleWindow()
    fun onTogglePlayPause()
    fun onNextTrack()
    fun onPrevTrack()
    fun onToggleLike()
    fun onExit()
}

/**
 * Native Freedesktop / KDE StatusNotifierItem + com.canonical.dbusmenu tray host over D-Bus.
 * Avoids XEmbed/xembedsniproxy failures on KDE Plasma Wayland and GNOME AppIndicator.
 */
class DesktopLinuxTray(
    private val icons: List<BufferedImage>,
    private val callbacks: LinuxTrayCallbacks,
    private val busAddressOverride: String? = null,
) : AutoCloseable {

    private var connection: DBusConnection? = null
    private var busName: String? = null
    private val started = AtomicBoolean(false)
    private val revision = AtomicInteger(1)
    private val stateRef = AtomicReference(LinuxTrayMenuState())
    private val signalExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "platter-tray-signals").apply { isDaemon = true }
    }
    private val pixmaps: Array<SniPixmap> by lazy {
        icons.map { img -> SniPixmap(img.width, img.height, bufferedImageToArgbBytes(img)) }.toTypedArray()
    }

    val registeredBusName: String?
        get() = busName

    @Volatile
    var lastStartError: Throwable? = null
        private set

    fun start(): Boolean {
        if (started.get()) return true
        lastStartError = null
        val ok = runCatching {
            val conn = if (busAddressOverride.isNullOrBlank()) {
                DBusConnectionBuilder.forSessionBus().withShared(false).build()
            } else {
                DBusConnectionBuilder.forAddress(busAddressOverride).withShared(false).build()
            }
            connection = conn
            val daemon = conn.getRemoteObject(
                "org.freedesktop.DBus",
                "/org/freedesktop/DBus",
                DBusDaemonLookup::class.java,
            )
            if (!daemon.NameHasOwner(WATCHER_BUS_NAME)) {
                close()
                return false
            }
            val pid = runCatching { ProcessHandle.current().pid() }.getOrDefault(1L)
            val ownedName = "org.kde.StatusNotifierItem-$pid-${INSTANCE_SEQ.incrementAndGet()}"
            busName = ownedName
            conn.requestBusName(ownedName)
            conn.exportObject(SNI_PATH, sniObject)
            conn.exportObject(MENU_PATH, menuObject)
            val watcher = conn.getRemoteObject(
                WATCHER_BUS_NAME,
                WATCHER_PATH,
                StatusNotifierWatcherProxy::class.java,
            )
            watcher.RegisterStatusNotifierItem(ownedName)
            started.set(true)
            true
        }.getOrElse { err ->
            lastStartError = err
            close()
            false
        }
        return ok
    }

    fun updateState(newState: LinuxTrayMenuState) {
        val prev = stateRef.getAndSet(newState)
        if (prev == newState || !started.get()) return
        val rev = revision.incrementAndGet().toLong()
        runCatching {
            signalExecutor.execute {
                val conn = connection ?: return@execute
                if (!started.get()) return@execute
                runCatching {
                    conn.sendMessage(StatusNotifierItemInterface.NewToolTip(SNI_PATH))
                    conn.sendMessage(CanonicalDbusMenuInterface.LayoutUpdated(MENU_PATH, UInt32(rev), 0))
                }
            }
        }
    }

    override fun close() {
        started.set(false)
        signalExecutor.shutdownNow()
        val conn = connection
        val name = busName
        connection = null
        busName = null
        if (conn != null) {
            runCatching { conn.unExportObject(SNI_PATH) }
            runCatching { conn.unExportObject(MENU_PATH) }
            if (!name.isNullOrBlank()) {
                runCatching { conn.releaseBusName(name) }
            }
            runCatching { conn.close() }
        }
    }

    private fun sniProperties(): Map<String, Variant<*>> {
        val st = stateRef.get()
        return linkedMapOf(
            "Category" to Variant("ApplicationStatus"),
            "Id" to Variant("platter"),
            "Title" to Variant("Platter"),
            "Status" to Variant("Active"),
            "WindowId" to Variant(UInt32(0L)),
            "IconName" to Variant(""),
            "IconThemePath" to Variant(""),
            "OverlayIconName" to Variant(""),
            "AttentionIconName" to Variant(""),
            "IconPixmap" to Variant(pixmaps, "a(iiay)"),
            "ItemIsMenu" to Variant(false),
            "Menu" to Variant(DBusPath(MENU_PATH)),
            "ToolTip" to Variant(SniToolTip("", pixmaps, "Platter", st.nowPlayingLabel), "(sa(iiay)ss)"),
        )
    }

    private val sniObject = object : StatusNotifierItemInterface, Properties {
        override fun isRemote(): Boolean = false
        override fun getObjectPath(): String = SNI_PATH

        override fun ContextMenu(x: Int, y: Int) = Unit

        override fun Activate(x: Int, y: Int) {
            callbacks.onShowOrToggleWindow()
        }

        override fun SecondaryActivate(x: Int, y: Int) {
            callbacks.onTogglePlayPause()
        }

        override fun Scroll(delta: Int, orientation: String) = Unit

        @Suppress("UNCHECKED_CAST")
        override fun <A> Get(interfaceName: String, propertyName: String): A {
            val props = if (interfaceName == IFACE_SNI) sniProperties() else emptyMap()
            return (props[propertyName] ?: Variant("")) as A
        }

        override fun <A> Set(interfaceName: String, propertyName: String, value: A) = Unit

        override fun GetAll(interfaceName: String): MutableMap<String, Variant<*>> {
            return if (interfaceName == IFACE_SNI) sniProperties().toMutableMap() else mutableMapOf()
        }
    }

    private val menuObject = object : CanonicalDbusMenuInterface, Properties {
        override fun isRemote(): Boolean = false
        override fun getObjectPath(): String = MENU_PATH

        private fun buildItemProps(): Map<Int, Map<String, Variant<*>>> {
            val st = stateRef.get()
            val map = linkedMapOf<Int, Map<String, Variant<*>>>()
            map[ID_ROOT] = mapOf("children-display" to Variant("submenu"))
            map[ID_SHOW_HIDE] = mapOf(
                "label" to Variant(if (st.windowVisible) st.hideLabel else st.showLabel),
                "enabled" to Variant(true),
                "visible" to Variant(true),
            )
            map[ID_SEP_1] = mapOf("type" to Variant("separator"), "visible" to Variant(true))
            map[ID_NOW_PLAYING] = mapOf(
                "label" to Variant(st.nowPlayingLabel),
                "enabled" to Variant(false),
                "visible" to Variant(true),
            )
            map[ID_PLAY_PAUSE] = mapOf(
                "label" to Variant(st.playPauseLabel),
                "enabled" to Variant(true),
                "visible" to Variant(true),
            )
            map[ID_NEXT] = mapOf(
                "label" to Variant(st.nextLabel),
                "enabled" to Variant(st.hasNext),
                "visible" to Variant(true),
            )
            map[ID_PREV] = mapOf(
                "label" to Variant(st.prevLabel),
                "enabled" to Variant(st.hasPrev),
                "visible" to Variant(true),
            )
            val likeText = st.likeLabel
            map[ID_LIKE] = if (likeText != null) {
                mapOf(
                    "label" to Variant(likeText),
                    "enabled" to Variant(true),
                    "visible" to Variant(true),
                )
            } else {
                mapOf("visible" to Variant(false))
            }
            map[ID_SEP_2] = mapOf("type" to Variant("separator"), "visible" to Variant(true))
            map[ID_EXIT] = mapOf(
                "label" to Variant(st.exitLabel),
                "enabled" to Variant(true),
                "visible" to Variant(true),
            )
            return map
        }

        private fun toVariantChild(id: Int, props: Map<String, Variant<*>>): Variant<*> =
            Variant(DbusMenuLayoutNode(id, props, emptyArray()), LAYOUT_NODE_SIG)

        override fun GetLayout(
            parentId: Int,
            recursionDepth: Int,
            propertyNames: Array<String>,
        ): DbusTwoTuple<UInt32, DbusMenuLayoutNode> {
            val all = buildItemProps()
            val rootChildren = if (parentId == ID_ROOT && recursionDepth != 0) {
                listOf(
                    ID_SHOW_HIDE,
                    ID_SEP_1,
                    ID_NOW_PLAYING,
                    ID_PLAY_PAUSE,
                    ID_NEXT,
                    ID_PREV,
                    ID_LIKE,
                    ID_SEP_2,
                    ID_EXIT,
                ).mapNotNull { id ->
                    all[id]?.let { props -> toVariantChild(id, props) }
                }.toTypedArray()
            } else {
                emptyArray()
            }
            val node = DbusMenuLayoutNode(
                id = parentId,
                properties = all[parentId].orEmpty(),
                children = rootChildren,
            )
            return DbusTwoTuple(UInt32(revision.get().toLong()), node)
        }

        override fun GetGroupProperties(ids: Array<Int>, propertyNames: Array<String>): Array<DbusMenuGroupProperty> {
            val all = buildItemProps()
            val targetIds = if (ids.isEmpty()) all.keys.toList() else ids.toList()
            return targetIds.mapNotNull { id ->
                all[id]?.let { props -> DbusMenuGroupProperty(id, props) }
            }.toTypedArray()
        }

        override fun GetProperty(id: Int, name: String): Variant<*> {
            return buildItemProps()[id]?.get(name) ?: Variant("")
        }

        override fun Event(id: Int, eventId: String, data: Variant<*>, timestamp: UInt32) {
            if (!eventId.equals("clicked", ignoreCase = true)) return
            when (id) {
                ID_SHOW_HIDE -> callbacks.onShowOrToggleWindow()
                ID_PLAY_PAUSE -> callbacks.onTogglePlayPause()
                ID_NEXT -> callbacks.onNextTrack()
                ID_PREV -> callbacks.onPrevTrack()
                ID_LIKE -> callbacks.onToggleLike()
                ID_EXIT -> callbacks.onExit()
            }
        }

        override fun EventGroup(events: Array<DbusMenuEventItem>): Array<Int> {
            events.forEach { ev -> Event(ev.id, ev.eventId, ev.data, ev.timestamp) }
            return emptyArray()
        }

        override fun AboutToShow(id: Int): Boolean = id == ID_ROOT

        override fun AboutToShowGroup(ids: Array<Int>): DbusTwoTuple<Array<Int>, Array<Int>> =
            DbusTwoTuple(
                first = if (ids.contains(ID_ROOT)) arrayOf(ID_ROOT) else emptyArray(),
                second = emptyArray(),
            )

        @Suppress("UNCHECKED_CAST")
        override fun <A> Get(interfaceName: String, propertyName: String): A {
            val props = if (interfaceName == IFACE_MENU) menuProperties() else emptyMap()
            return (props[propertyName] ?: Variant("")) as A
        }

        override fun <A> Set(interfaceName: String, propertyName: String, value: A) = Unit

        override fun GetAll(interfaceName: String): MutableMap<String, Variant<*>> {
            return if (interfaceName == IFACE_MENU) menuProperties().toMutableMap() else mutableMapOf()
        }

        private fun menuProperties(): Map<String, Variant<*>> = mapOf(
            "Version" to Variant(UInt32(3L)),
            "TextDirection" to Variant("ltr"),
            "Status" to Variant("normal"),
            "IconThemePath" to Variant(emptyList<String>(), "as"),
        )
    }

    companion object {
        private const val WATCHER_BUS_NAME = "org.kde.StatusNotifierWatcher"
        private const val WATCHER_PATH = "/StatusNotifierWatcher"
        private const val IFACE_SNI = "org.kde.StatusNotifierItem"
        private const val IFACE_MENU = "com.canonical.dbusmenu"
        private const val SNI_PATH = "/StatusNotifierItem"
        private const val MENU_PATH = "/MenuBar"
        private const val LAYOUT_NODE_SIG = "(ia{sv}av)"

        private const val ID_ROOT = 0
        private const val ID_SHOW_HIDE = 1
        private const val ID_SEP_1 = 2
        private const val ID_NOW_PLAYING = 3
        private const val ID_PLAY_PAUSE = 4
        private const val ID_NEXT = 5
        private const val ID_PREV = 6
        private const val ID_LIKE = 7
        private const val ID_SEP_2 = 8
        private const val ID_EXIT = 9

        private val INSTANCE_SEQ = AtomicInteger(0)

        fun bufferedImageToArgbBytes(img: BufferedImage): ByteArray {
            val w = img.width
            val h = img.height
            val out = ByteArray(w * h * 4)
            var idx = 0
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val argb = img.getRGB(x, y)
                    out[idx++] = ((argb ushr 24) and 0xFF).toByte()
                    out[idx++] = ((argb ushr 16) and 0xFF).toByte()
                    out[idx++] = ((argb ushr 8) and 0xFF).toByte()
                    out[idx++] = (argb and 0xFF).toByte()
                }
            }
            return out
        }
    }
}
