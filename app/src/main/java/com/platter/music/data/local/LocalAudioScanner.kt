package com.platter.music.data.local

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.platter.music.domain.model.Track
import kotlin.math.abs

/**
 * Scans device local audio files via Android MediaStore and matches them cleanly against online tracks.
 */
object LocalAudioScanner {
    private val BRACKETS_REGEX = Regex("""\s*[\(\[].*?[\)\]]""")
    private val PUNCT_REGEX = Regex("""[^\p{L}\p{N}\s]""")
    private val SPACE_REGEX = Regex("""\s+""")

    fun requiredAudioPermission(): String = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    fun hasAudioPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, requiredAudioPermission()) == PackageManager.PERMISSION_GRANTED

    fun scanDeviceAudio(context: Context): List<Track> {
        if (!hasAudioPermission(context)) return emptyList()
        val tracks = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 10000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
        val albumArtBase = Uri.parse("content://media/external/audio/albumart")

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: continue
                    val rawArtist = cursor.getString(artistCol)?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    } ?: "Неизвестный исполнитель"
                    val album = cursor.getString(albumCol)?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    }
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId,
                    )
                    val artUri = ContentUris.withAppendedId(albumArtBase, albumId).toString()

                    tracks += Track(
                        id = "local_$mediaId",
                        albumId = albumId.toString(),
                        title = title,
                        artists = rawArtist,
                        albumTitle = album,
                        durationMs = durationMs,
                        coverUri = artUri,
                        localUri = contentUri.toString(),
                    )
                }
            }
        }
        return tracks
    }

    fun findMatchingLocalTrack(target: Track, localTracks: List<Track>): Track? {
        if (localTracks.isEmpty()) return null
        val targetTitle = normalizeText(target.title)
        if (targetTitle.isBlank()) return null
        val targetPrimaryArtist = normalizePrimaryArtist(target.artists)

        return localTracks.firstOrNull { local ->
            if (normalizeText(local.title) != targetTitle) return@firstOrNull false
            val localPrimaryArtist = normalizePrimaryArtist(local.artists)
            val artistMatches = targetPrimaryArtist.isBlank() ||
                localPrimaryArtist.isBlank() ||
                localPrimaryArtist.contains(targetPrimaryArtist) ||
                targetPrimaryArtist.contains(localPrimaryArtist)
            if (!artistMatches) return@firstOrNull false

            if (target.durationMs > 0L && local.durationMs > 0L) {
                abs(target.durationMs - local.durationMs) <= 4_000L
            } else {
                true
            }
        }
    }

    private fun normalizeText(input: String): String {
        val noBrackets = BRACKETS_REGEX.replace(input.lowercase(), " ")
        val clean = PUNCT_REGEX.replace(noBrackets, " ")
        return SPACE_REGEX.replace(clean, " ").trim()
    }

    private fun normalizePrimaryArtist(artists: String): String {
        val first = artists.substringBefore(",").substringBefore("feat.").substringBefore("ft.")
        return normalizeText(first)
    }
}
