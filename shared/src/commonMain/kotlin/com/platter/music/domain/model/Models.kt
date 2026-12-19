package com.platter.music.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

enum class TrackProvider {
    YANDEX,
    SOUNDCLOUD,
    LOCAL,
}

enum class SoundCloudRoutingMode {
    DIRECT,
    PLATTER_RELAY,
    CUSTOM_PROXY,
}

enum class WaveSourceMode {
    AUTO,
    YANDEX,
    SOUNDCLOUD,
    MIX,
}

enum class SearchSourceFilter {
    ALL,
    YANDEX,
    SOUNDCLOUD,
}

const val SC_TRACK_ID_PREFIX = "sc_"
const val SC_ARTIST_ID_OFFSET = 10_000_000_000_000L

fun isSoundCloudTrackId(trackId: String): Boolean = trackId.startsWith(SC_TRACK_ID_PREFIX)

fun toSoundCloudTrackId(numericId: Long): String = "$SC_TRACK_ID_PREFIX$numericId"

fun fromSoundCloudTrackId(trackId: String): Long? =
    if (isSoundCloudTrackId(trackId)) {
        trackId.removePrefix(SC_TRACK_ID_PREFIX).substringBefore(":").toLongOrNull()
    } else {
        null
    }

fun toSoundCloudArtistId(scUserId: Long): Long = SC_ARTIST_ID_OFFSET + scUserId

fun isSoundCloudArtistId(artistId: Long): Boolean = artistId >= SC_ARTIST_ID_OFFSET

fun fromSoundCloudArtistId(artistId: Long): Long = artistId - SC_ARTIST_ID_OFFSET

private val YANDEX_COVER_SIZES = intArrayOf(50, 100, 150, 200, 300, 400, 600, 800, 1000)
private val SC_IMAGE_SUFFIX_REGEX = Regex("-(large|t50x50|t67x67|badge|small|tiny|mini|crop)(\\.[a-zA-Z0-9]+)$")

fun normalizeYandexCoverSize(requestedSize: Int): Int =
    YANDEX_COVER_SIZES.firstOrNull { it >= requestedSize } ?: YANDEX_COVER_SIZES.last()

fun formatYandexCoverUrl(rawUri: String?, size: Int = 600): String? {
    val raw = rawUri?.takeIf { it.isNotBlank() } ?: return null
    if (raw.startsWith("content://") || raw.startsWith("file://")) return raw
    val absUrl = if (raw.startsWith("http://") || raw.startsWith("https://")) {
        raw
    } else {
        "https://$raw"
    }
    if (absUrl.contains("sndcdn.com", ignoreCase = true)) {
        val scSuffix = when {
            size >= 300 -> "-t500x500"
            size >= 150 -> "-t300x300"
            else -> "-large"
        }
        return SC_IMAGE_SUFFIX_REGEX.replace(absUrl, "$scSuffix$2")
    }
    val validSize = normalizeYandexCoverSize(size)
    return absUrl.replace("%%", "${validSize}x${validSize}")
}

@Immutable
@Serializable
data class ArtistRef(
    val id: Long,
    val name: String,
)

/**
 * Core audio track model mapped to a single playable vinyl record.
 */
@Immutable
@Serializable
data class Track(
    val id: String,
    val albumId: String? = null,
    val title: String,
    val artists: String,
    val artistRefs: List<ArtistRef> = emptyList(),
    val albumTitle: String? = null,
    val durationMs: Long = 0L,
    val coverUri: String? = null,
    val isLiked: Boolean = false,
    val isDisliked: Boolean = false,
    val available: Boolean = true,
    val isPopular: Boolean = false,
    val playCount: Int = 0,
    val localUri: String? = null,
) {
    val compositeId: String
        get() = if (!albumId.isNullOrBlank()) "$id:$albumId" else id

    val isSoundCloud: Boolean
        get() = isSoundCloudTrackId(id)

    val provider: TrackProvider
        get() = when {
            id.startsWith("local_") || !localUri.isNullOrBlank() -> TrackProvider.LOCAL
            isSoundCloudTrackId(id) -> TrackProvider.SOUNDCLOUD
            else -> TrackProvider.YANDEX
        }

    fun coverUrl(size: Int = 600): String? = formatYandexCoverUrl(coverUri, size)
}

enum class CrateType {
    MY_WAVE,
    LIKES,
    HISTORY,
    LOCAL_DEVICE,
    SMART_PLAYLIST,
    USER_PLAYLIST,
    ALBUM,
    ARTIST,
    OFFLINE,
    SEARCH,
    CUSTOM_WAVE,
}

/**
 * A record crate representing a playlist, album, artist catalog, offline box, or radio wave.
 */
@Immutable
@Serializable
data class Crate(
    val id: String,
    val type: CrateType,
    val title: String,
    val subtitle: String = "",
    val coverUri: String? = null,
    val trackCount: Int = 0,
    val ownerUid: Long? = null,
    val kind: Int? = null,
    val revision: Int = 1,
    val seeds: List<String> = emptyList(),
    val isPopular: Boolean = false,
    val isLiked: Boolean = false,
    val year: Int? = null,
    val releaseDate: String? = null,
    val syncedTrackIds: List<String> = emptyList(),
) {
    val isSoundCloud: Boolean
        get() = id.startsWith("sc_") || ownerUid?.let(::isSoundCloudArtistId) == true

    fun coverUrl(size: Int = 600): String? = formatYandexCoverUrl(coverUri, size)
}

@Immutable
@Serializable
data class WaveTuning(
    val moodEnergy: String? = null,
    val diversity: String? = null,
    val language: String? = null,
) {
    fun toSeeds(baseSeed: String = "user:onyourwave"): List<String> {
        val result = mutableListOf(baseSeed)
        moodEnergy?.takeIf { it.isNotBlank() }?.let { result += "settingMoodEnergy:$it" }
        diversity?.takeIf { it.isNotBlank() }?.let { result += "settingDiversity:$it" }
        language?.takeIf { it.isNotBlank() }?.let { result += "settingLanguage:$it" }
        return result
    }
}

@Immutable
@Serializable
data class WavePreset(
    val id: String,
    val name: String,
    val tuning: WaveTuning,
    val updatedAtMs: Long = 0L,
)

enum class ThemeMode(val label: String) {
    SYSTEM("Системная"),
    LIGHT("Светлая"),
    DARK("Тёмная"),
}

enum class AppLanguage {
    SYSTEM,
    ENGLISH,
    RUSSIAN,
    UKRAINIAN,
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

enum class AudioQuality(
    val apiValue: String,
    val label: String,
    val codecs: List<String>,
) {
    LOSSLESS(
        apiValue = "lossless",
        label = "Lossless (FLAC)",
        codecs = listOf("flac", "flac-mp4", "aac-mp4", "he-aac-mp4", "aac", "he-aac", "mp3"),
    ),
    HIGH(
        apiValue = "hq",
        label = "Высокое (HQ)",
        codecs = listOf("aac-mp4", "mp3", "aac", "he-aac-mp4"),
    ),
    NORMAL(
        apiValue = "nq",
        label = "Обычное (NQ)",
        codecs = listOf("aac-mp4", "he-aac-mp4", "mp3"),
    ),
}

@Immutable
@Serializable
data class AccountInfo(
    val uid: Long,
    val login: String,
    val displayName: String,
    val hasPlus: Boolean = false,
    val avatarUrl: String? = null,
)

@Immutable
@Serializable
data class SoundCloudAccountInfo(
    val userId: Long,
    val username: String,
    val fullName: String? = null,
    val avatarUrl: String? = null,
    val hasGoPlus: Boolean = false,
)

@Immutable
@Serializable
data class LrcLine(
    val timeMs: Long,
    val text: String,
)

@Immutable
sealed interface LyricsResult {
    @Immutable
    data class Synced(val lines: List<LrcLine>) : LyricsResult
    @Immutable
    data class Plain(val text: String) : LyricsResult
    data object Unavailable : LyricsResult
}

data class StreamSource(
    val url: String,
    val codec: String,
    val bitrate: Int,
    val quality: String,
    val isOffline: Boolean = false,
    val encryptionKeyHex: String? = null,
    val isHls: Boolean = false,
    val isPreviewOnly: Boolean = false,
    val fallbackSource: String? = null,
)
