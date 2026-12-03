package com.platter.music.platform

import java.io.File
import java.util.Locale

internal enum class DesktopOs {
    WINDOWS,
    LINUX,
    MAC,
    OTHER;

    companion object {
        val current: DesktopOs by lazy {
            val os = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
            when {
                os.contains("win") -> WINDOWS
                os.contains("nux") || os.contains("nix") -> LINUX
                os.contains("mac") -> MAC
                else -> OTHER
            }
        }

        val isWindows: Boolean get() = current == WINDOWS
        val isLinux: Boolean get() = current == LINUX
    }
}

class DesktopPlatformPaths(
    val configDir: File = resolveConfigDir(),
    override val filesDir: File = resolveDataDir(),
    override val cacheDir: File = resolveCacheDir(),
) : PlatformPaths {
    init {
        configDir.mkdirs()
        filesDir.mkdirs()
        cacheDir.mkdirs()
    }

    val databaseFile: File get() = File(filesDir, "platter_cache.db")
    val jcefDir: File get() = File(cacheDir, "jcef").apply { mkdirs() }
    val imageCacheDir: File get() = File(cacheDir, "image_cache").apply { mkdirs() }
    val streamCacheDir: File get() = File(cacheDir, "stream_cache").apply { mkdirs() }
    val localArtCacheDir: File get() = File(cacheDir, "local_art").apply { mkdirs() }

    companion object {
        private const val APP_FOLDER = "Platter"

        private fun userHome(): File = File(System.getProperty("user.home").orEmpty().ifBlank { "." })

        private fun envDir(name: String): File? =
            System.getenv(name)?.takeIf { it.isNotBlank() }?.let(::File)

        fun resolveConfigDir(): File = when (DesktopOs.current) {
            DesktopOs.WINDOWS -> File(envDir("APPDATA") ?: File(userHome(), "AppData/Roaming"), APP_FOLDER)
            DesktopOs.MAC -> File(userHome(), "Library/Application Support/$APP_FOLDER")
            DesktopOs.LINUX, DesktopOs.OTHER ->
                File(envDir("XDG_CONFIG_HOME") ?: File(userHome(), ".config"), APP_FOLDER)
        }

        fun resolveDataDir(): File = when (DesktopOs.current) {
            DesktopOs.WINDOWS -> File(
                envDir("LOCALAPPDATA") ?: envDir("APPDATA") ?: File(userHome(), "AppData/Local"),
                APP_FOLDER,
            )
            DesktopOs.MAC -> File(userHome(), "Library/Application Support/$APP_FOLDER")
            DesktopOs.LINUX, DesktopOs.OTHER ->
                File(envDir("XDG_DATA_HOME") ?: File(userHome(), ".local/share"), APP_FOLDER)
        }

        fun resolveCacheDir(): File = when (DesktopOs.current) {
            DesktopOs.WINDOWS -> File(resolveDataDir(), "Cache")
            DesktopOs.MAC -> File(userHome(), "Library/Caches/$APP_FOLDER")
            DesktopOs.LINUX, DesktopOs.OTHER ->
                File(envDir("XDG_CACHE_HOME") ?: File(userHome(), ".cache"), APP_FOLDER)
        }

        fun defaultMusicDirs(): List<File> {
            val home = userHome()
            val candidates = linkedSetOf<File>()
            if (DesktopOs.isLinux) {
                parseXdgUserDir("XDG_MUSIC_DIR", home)?.let { candidates.add(it) }
            }
            candidates.add(File(home, "Music"))
            if (DesktopOs.isWindows) {
                envDir("USERPROFILE")?.let { profile ->
                    candidates.add(File(profile, "Music"))
                    candidates.add(File(profile, "OneDrive/Music"))
                }
            }
            return candidates.filter { it.isDirectory }
        }

        fun defaultPicturesDir(): File {
            val home = userHome()
            if (DesktopOs.isLinux) {
                parseXdgUserDir("XDG_PICTURES_DIR", home)?.let { return it }
            }
            val pictures = File(home, "Pictures")
            return if (pictures.isDirectory || !DesktopOs.isWindows) pictures else File(resolveDataDir(), "Pictures")
        }

        internal fun parseXdgUserDir(key: String, home: File = userHome()): File? {
            val xdgFile = File(envDir("XDG_CONFIG_HOME") ?: File(home, ".config"), "user-dirs.dirs")
            if (!xdgFile.isFile) return null
            val prefix = "$key="
            val line = runCatching {
                xdgFile.readLines().firstOrNull { it.trimStart().startsWith(prefix) }
            }.getOrNull() ?: return null
            val raw = line.substringAfter('=').trim().trim('"', '\'')
            if (raw.isBlank()) return null
            val resolved = if (raw.startsWith("\$HOME/")) {
                File(home, raw.removePrefix("\$HOME/"))
            } else if (raw == "\$HOME") {
                home
            } else {
                File(raw)
            }
            return resolved
        }
    }
}
