package com.platter.music.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.platform.currentEpochMs
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val entityJson = Json { ignoreUnknownKeys = true }

@Entity(
    tableName = "tracks",
    indices = [Index("isLiked"), Index("isDisliked")],
)
data class TrackEntity(
    @PrimaryKey val id: String,
    val albumId: String?,
    val title: String,
    val artists: String,
    val artistsJson: String = "[]",
    val albumTitle: String?,
    val durationMs: Long,
    val coverUri: String?,
    val isLiked: Boolean,
    val isDisliked: Boolean,
    val available: Boolean,
    val isPopular: Boolean = false,
    val playCount: Int = 0,
    val localUri: String? = null,
    val updatedAtMs: Long,
) {
    fun toDomain(): Track {
        val refs = runCatching {
            entityJson.decodeFromString<List<ArtistRef>>(artistsJson)
        }.getOrDefault(emptyList())
        return Track(
            id = id,
            albumId = albumId,
            title = title,
            artists = artists,
            artistRefs = refs,
            albumTitle = albumTitle,
            durationMs = durationMs,
            coverUri = coverUri,
            isLiked = isLiked,
            isDisliked = isDisliked,
            available = available,
            isPopular = isPopular,
            playCount = playCount,
            localUri = localUri,
        )
    }
}

fun Track.toEntity(nowMs: Long = currentEpochMs()): TrackEntity = TrackEntity(
    id = id,
    albumId = albumId,
    title = title,
    artists = artists,
    artistsJson = entityJson.encodeToString(artistRefs),
    albumTitle = albumTitle,
    durationMs = durationMs,
    coverUri = coverUri,
    isLiked = isLiked,
    isDisliked = isDisliked,
    available = available,
    isPopular = isPopular,
    playCount = playCount,
    localUri = localUri,
    updatedAtMs = nowMs,
)

@Entity(
    tableName = "crates",
    indices = [Index("sortOrder"), Index(value = ["type", "isLiked"])],
)
data class CrateEntity(
    @PrimaryKey val id: String,
    val type: String,
    val title: String,
    val subtitle: String,
    val coverUri: String?,
    val trackCount: Int,
    val ownerUid: Long?,
    val kind: Int?,
    val revision: Int,
    val seedsCsv: String,
    val sortOrder: Int,
    val isPopular: Boolean = false,
    val isLiked: Boolean = false,
    val year: Int? = null,
    val releaseDate: String? = null,
) {
    fun toDomain(): Crate = Crate(
        id = id,
        type = CrateType.entries.firstOrNull { it.name == type } ?: CrateType.USER_PLAYLIST,
        title = title,
        subtitle = subtitle,
        coverUri = coverUri,
        trackCount = trackCount,
        ownerUid = ownerUid,
        kind = kind,
        revision = revision,
        seeds = seedsCsv.split("|").filter { it.isNotBlank() },
        isPopular = isPopular,
        isLiked = isLiked,
        year = year,
        releaseDate = releaseDate,
    )
}

fun Crate.toEntity(sortOrder: Int = 0): CrateEntity = CrateEntity(
    id = id,
    type = type.name,
    title = title,
    subtitle = subtitle,
    coverUri = coverUri,
    trackCount = trackCount,
    ownerUid = ownerUid,
    kind = kind,
    revision = revision,
    seedsCsv = seeds.joinToString("|"),
    sortOrder = sortOrder,
    isPopular = isPopular,
    isLiked = isLiked,
    year = year,
    releaseDate = releaseDate,
)

@Entity(
    tableName = "crate_tracks",
    primaryKeys = ["crateId", "position"],
    indices = [Index("trackId")],
)
data class CrateTrackCrossRef(
    val crateId: String,
    val trackId: String,
    val position: Int,
)

@Entity(
    tableName = "offline_files",
    indices = [Index("coverPath")],
)
data class OfflineFileEntity(
    @PrimaryKey val trackId: String,
    val localPath: String,
    val codec: String,
    val sizeBytes: Long,
    val downloadedAtMs: Long,
    val coverPath: String? = null,
)

@Entity(tableName = "track_lyrics")
data class TrackLyricsEntity(
    @PrimaryKey val trackId: String,
    val isSynced: Boolean,
    val linesJson: String,
    val fullText: String,
    val source: String? = null,
    val updatedAtMs: Long,
)

@Entity(
    tableName = "play_events",
    indices = [Index("playedAtMs"), Index("trackId"), Index("playId"), Index(value = ["syncedToCloud", "playedAtMs"])],
)
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackId: String,
    val albumId: String?,
    val playedAtMs: Long,
    val artistsJson: String = "[]",
    val coverUri: String? = null,
    val playId: String = "",
    val listenedMs: Long = 0L,
    val syncedToCloud: Boolean = false,
)
