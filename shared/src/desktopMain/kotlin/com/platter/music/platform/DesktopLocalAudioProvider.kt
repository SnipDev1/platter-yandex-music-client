package com.platter.music.platform

import com.platter.music.domain.model.Track
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Locale
import java.util.logging.Level
import java.util.logging.Logger

class DesktopLocalAudioProvider(
    private val paths: DesktopPlatformPaths,
    private val customFoldersProvider: () -> List<String>,
    private val defaultDirsProvider: () -> List<File> = { DesktopPlatformPaths.defaultMusicDirs() },
) : LocalAudioProvider {

    companion object {
        private val AUDIO_EXTENSIONS = setOf(
            "mp3", "flac", "m4a", "mp4", "aac", "ogg", "opus", "wav", "aiff", "aif", "wma",
        )
        private const val MAX_WALK_DEPTH = 12
        private const val MIN_DURATION_MS = 10_000L

        @Volatile
        private var loggersSilenced = false

        private fun silenceTagLogger() {
            if (loggersSilenced) return
            loggersSilenced = true
            runCatching {
                Logger.getLogger("org.jaudiotagger").level = Level.OFF
            }
        }
    }

    override fun hasPermission(): Boolean = true

    override fun scanDeviceAudio(): List<Track> = scanDirectories(minDurationMs = MIN_DURATION_MS)

    internal fun scanDirectories(minDurationMs: Long = MIN_DURATION_MS): List<Track> {
        silenceTagLogger()
        val roots = collectUniqueDirectories()
        if (roots.isEmpty()) return emptyList()

        val artDir = paths.localArtCacheDir
        val seenFiles = HashSet<String>()
        val results = mutableListOf<Track>()

        for (root in roots) {
            walkAudioFiles(root, depth = 0) { file ->
                val canonical = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
                if (!seenFiles.add(canonical)) return@walkAudioFiles
                parseAudioFile(file, canonical, artDir, minDurationMs)?.let(results::add)
            }
        }
        return results
    }

    private fun collectUniqueDirectories(): List<File> {
        val rawDirs = buildList {
            addAll(defaultDirsProvider())
            customFoldersProvider().forEach { add(File(it)) }
        }
        val byCanonical = LinkedHashMap<String, File>()
        for (dir in rawDirs) {
            if (!dir.isDirectory) continue
            val canonical = runCatching { dir.canonicalPath }.getOrElse { dir.absolutePath }
            byCanonical.putIfAbsent(canonical, dir)
        }
        return byCanonical.values.toList()
    }

    private fun walkAudioFiles(dir: File, depth: Int, onFile: (File) -> Unit) {
        if (depth > MAX_WALK_DEPTH) return
        val children = dir.listFiles() ?: return
        children.sortBy { it.name.lowercase(Locale.ROOT) }
        for (child in children) {
            if (child.name.startsWith(".")) continue
            if (Files.isSymbolicLink(child.toPath())) continue
            if (child.isDirectory) {
                walkAudioFiles(child, depth + 1, onFile)
            } else if (child.isFile) {
                val ext = child.extension.lowercase(Locale.ROOT)
                if (ext in AUDIO_EXTENSIONS) {
                    onFile(child)
                }
            }
        }
    }

    private fun parseAudioFile(
        file: File,
        canonicalPath: String,
        artDir: File,
        minDurationMs: Long,
    ): Track? {
        val audio = runCatching { AudioFileIO.read(file) }.getOrNull() ?: return null
        val header = audio.audioHeader ?: return null
        val preciseMs = runCatching { (header.preciseTrackLength * 1000.0).toLong() }.getOrDefault(0L)
        val durationMs = if (preciseMs > 0L) preciseMs else header.trackLength * 1000L
        if (durationMs < minDurationMs) return null

        val tag = audio.tag
        val title = tag?.getFirst(FieldKey.TITLE)?.trim()?.takeIf { it.isNotBlank() }
            ?: file.nameWithoutExtension
        val rawArtist = (
            tag?.getFirst(FieldKey.ARTIST)?.trim()?.takeIf { it.isNotBlank() }
                ?: tag?.getFirst(FieldKey.ALBUM_ARTIST)?.trim()?.takeIf { it.isNotBlank() }
            )?.takeIf { it != "<unknown>" }
            ?: "Unknown artist"
        val album = tag?.getFirst(FieldKey.ALBUM)?.trim()?.takeIf {
            it.isNotBlank() && it != "<unknown>"
        }

        val stableId = stablePositiveHash(canonicalPath)
        val artUri = extractArtUri(tag?.firstArtwork, stableId, artDir)

        return Track(
            id = "local_$stableId",
            albumId = album?.let { "local_alb_${stablePositiveHash(it)}" },
            title = title,
            artists = rawArtist,
            albumTitle = album,
            durationMs = durationMs.coerceAtLeast(0L),
            coverUri = artUri,
            localUri = file.toURI().toString(),
        )
    }

    private fun extractArtUri(
        artwork: org.jaudiotagger.tag.images.Artwork?,
        stableId: Long,
        artDir: File,
    ): String? {
        val bytes = artwork?.binaryData?.takeIf { it.isNotEmpty() } ?: return null
        val mime = artwork.mimeType.orEmpty().lowercase(Locale.ROOT)
        val ext = when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            else -> "jpg"
        }
        val outFile = File(artDir, "art_$stableId.$ext")
        if (!outFile.isFile || outFile.length() == 0L) {
            runCatching { outFile.writeBytes(bytes) }.onFailure { return null }
        }
        return outFile.toURI().toString()
    }

    private fun stablePositiveHash(input: String): Long {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val raw = ByteBuffer.wrap(digest, 0, 8).long
        return raw and Long.MAX_VALUE
    }
}
