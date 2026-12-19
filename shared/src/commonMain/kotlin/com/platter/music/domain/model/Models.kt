package com.platter.music.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

private val YANDEX_COVER_SIZES = intArrayOf(50, 100, 150, 200, 300, 400, 600, 800, 1000)

fun normalizeYandexCoverSize(requestedSize: Int): Int =
    YANDEX_COVER_SIZES.firstOrNull { it >= requestedSize } ?: YANDEX_COVER_SIZES.last()

fun formatYandexCoverUrl(rawUri: String?, size: Int = 600): String? {
    val raw = rawUri?.takeIf { it.isNotBlank() } ?: return null
    if (raw.startsWith("content://") || raw.startsWith("file://")) return raw
    val validSize = normalizeYandexCoverSize(size)
    val sized = raw.replace("%%", "${validSize}x${validSize}")
    return if (sized.startsWith("http://") || sized.startsWith("https://")) {
        sized
    } else {
        "https://$sized"
    }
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

    fun coverUrl(size: Int = 600): String? = formatYandexCoverUrl(coverUri, size)
}

enum class CrateType {
    MY_WAVE,
    LIKES,
    HISTORY,
    LOCAL_DEVICE,
    LOCAL_PLAYLIST,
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
data class LrcLine(
    val timeMs: Long,
    val text: String,
)

enum class LyricsSourceKind {
    OFFICIAL,
    LRCLIB,
    AI,
    PERSONAL,
    CUSTOM,
}

@Immutable
sealed interface LyricsResult {
    @Immutable
    data class Synced(
        val lines: List<LrcLine>,
        val sourceKind: LyricsSourceKind = LyricsSourceKind.OFFICIAL,
        val sourceLabel: String? = null,
        val customEntryId: Long? = null,
    ) : LyricsResult

    @Immutable
    data class Plain(
        val text: String,
        val sourceKind: LyricsSourceKind = LyricsSourceKind.OFFICIAL,
        val sourceLabel: String? = null,
        val customEntryId: Long? = null,
    ) : LyricsResult

    data object Unavailable : LyricsResult
}

data class StreamSource(
    val url: String,
    val codec: String,
    val bitrate: Int,
    val quality: String,
    val isOffline: Boolean = false,
    val encryptionKeyHex: String? = null,
)
