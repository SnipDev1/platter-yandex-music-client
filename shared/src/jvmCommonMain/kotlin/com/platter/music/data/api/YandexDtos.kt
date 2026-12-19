package com.platter.music.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class ApiEnvelope<T>(
    val result: T? = null,
    val error: ApiErrorDto? = null,
)

@Serializable
data class ApiErrorDto(
    val name: String? = null,
    val message: String? = null,
)

@Serializable
data class AccountStatusDto(
    val account: AccountDto? = null,
    val plus: PlusDto? = null,
)

@Serializable
data class AccountDto(
    val uid: Long? = null,
    val login: String? = null,
    val fullName: String? = null,
    val displayName: String? = null,
)

@Serializable
data class PlusDto(
    val hasPlus: Boolean = false,
)

@Serializable
data class LikesTracksEnvelopeDto(
    val library: LikesLibraryDto? = null,
)

@Serializable
data class LikesLibraryDto(
    val uid: Long? = null,
    val revision: Int? = null,
    val tracks: List<ShortTrackDto> = emptyList(),
)

@Serializable
data class ShortTrackDto(
    val id: String = "",
    val albumId: String? = null,
    val timestamp: String? = null,
    val playCount: Int = 0,
)

@Serializable
data class TrackDto(
    val id: String = "",
    val realId: String? = null,
    val title: String? = null,
    val version: String? = null,
    val available: Boolean = true,
    val availableForPremiumUsers: Boolean? = null,
    val trackSource: String? = null,
    val filename: String? = null,
    val storageDir: String? = null,
    val durationMs: Long = 0L,
    val coverUri: String? = null,
    val ogImage: String? = null,
    val artists: List<ArtistDto> = emptyList(),
    val albums: List<AlbumDto> = emptyList(),
    val best: Boolean = false,
)

@Serializable
data class ArtistDto(
    val id: Long? = null,
    val name: String? = null,
    val cover: CoverDto? = null,
    val ogImage: String? = null,
) {
    fun resolvedAvatarUri(): String? =
        cover?.uri?.takeIf { it.isNotBlank() }
            ?: cover?.itemsUri?.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: ogImage?.takeIf { it.isNotBlank() }
}

@Serializable
data class CoverDto(
    val uri: String? = null,
    val itemsUri: List<String> = emptyList(),
)

@Serializable
data class AlbumDto(
    val id: Long? = null,
    val title: String? = null,
    val version: String? = null,
    val type: String? = null,
    val year: Int? = null,
    val releaseDate: String? = null,
    val coverUri: String? = null,
    val trackCount: Int = 0,
    val artists: List<ArtistDto> = emptyList(),
    val volumes: List<List<TrackDto>> = emptyList(),
    val bests: List<Long> = emptyList(),
    val likesCount: Int = 0,
)

@Serializable
data class LikedAlbumItemDto(
    val album: AlbumDto? = null,
)

@Serializable
data class LikedArtistItemDto(
    val artist: ArtistDto? = null,
)

@Serializable
data class LikedPlaylistItemDto(
    val playlist: PlaylistDto? = null,
)

@Serializable
data class PlaylistDto(
    val uid: Long = 0L,
    val kind: Int = 0,
    val playlistUuid: String? = null,
    val revision: Int = 1,
    val title: String = "",
    val description: String? = null,
    val trackCount: Int = 0,
    val cover: CoverDto? = null,
    val ogImage: String? = null,
    val tracks: List<PlaylistTrackItemDto> = emptyList(),
    val owner: PlaylistOwnerDto? = null,
    val generatedPlaylistType: String? = null,
    val likesCount: Int = 0,
)

@Serializable
data class PlaylistOwnerDto(
    val uid: Long? = null,
    val login: String? = null,
    val name: String? = null,
)

@Serializable
data class PlaylistTrackItemDto(
    val id: JsonPrimitive? = null,
    val trackId: JsonPrimitive? = null,
    val albumId: JsonPrimitive? = null,
    val playCount: Int = 0,
    val track: TrackDto? = null,
) {
    val resolvedTrackId: String?
        get() = id?.content?.takeIf { it.isNotBlank() && it != "null" }
            ?: trackId?.content?.takeIf { it.isNotBlank() && it != "null" }
            ?: track?.id?.takeIf { it.isNotBlank() }

    val resolvedAlbumId: String?
        get() = albumId?.content?.takeIf { it.isNotBlank() && it != "null" }
}

@Serializable
data class FileInfoResultDto(
    val downloadInfo: FileDownloadInfoDto? = null,
)

@Serializable
data class FileDownloadInfoDto(
    val trackId: String? = null,
    val quality: String? = null,
    val codec: String? = null,
    val bitrate: Int = 0,
    val transport: String? = null,
    val url: String? = null,
    val urls: List<String> = emptyList(),
    val key: String? = null,
)

@Serializable
data class LegacyDownloadInfoDto(
    val codec: String = "",
    val bitrateInKbps: Int = 0,
    val gain: Boolean = false,
    val preview: Boolean = false,
    val downloadInfoUrl: String = "",
    val direct: Boolean = false,
)

@Serializable
data class TrackLyricsDto(
    val downloadUrl: String = "",
    val lyricId: Long = 0L,
    val externalLyricId: String? = null,
    val writers: List<String> = emptyList(),
)

@Serializable
data class LandingDto(
    val blocks: List<LandingBlockDto> = emptyList(),
)

@Serializable
data class LandingBlockDto(
    val id: String? = null,
    val type: String? = null,
    val title: String? = null,
    val entities: List<LandingEntityDto> = emptyList(),
)

@Serializable
data class LandingEntityDto(
    val id: String? = null,
    val type: String? = null,
    val data: LandingEntityDataDto? = null,
)

@Serializable
data class LandingEntityDataDto(
    val data: PlaylistDto? = null,
    // Feed fallback sometimes returns playlist directly under data
    val uid: Long? = null,
    val kind: Int? = null,
    val playlistUuid: String? = null,
    val title: String? = null,
    val description: String? = null,
    val trackCount: Int? = null,
    val cover: CoverDto? = null,
    val ogImage: String? = null,
    val generatedPlaylistType: String? = null,
)

@Serializable
data class FeedDto(
    val generatedPlaylists: List<FeedGeneratedPlaylistDto> = emptyList(),
)

@Serializable
data class FeedGeneratedPlaylistDto(
    val type: String? = null,
    val data: PlaylistDto? = null,
)

@Serializable
data class RotorSessionDto(
    val radioSessionId: String? = null,
    val batchId: String? = null,
    val sequence: List<RotorSequenceDto> = emptyList(),
    val terminated: Boolean = false,
)

@Serializable
data class RotorSessionTracksDto(
    val batchId: String? = null,
    val sequence: List<RotorSequenceDto> = emptyList(),
    val terminated: Boolean = false,
    val unknownSession: Boolean = false,
)

@Serializable
data class RotorSequenceDto(
    val type: String? = null,
    val track: TrackDto? = null,
    val liked: Boolean = false,
)

@Serializable
data class ArtistTracksDto(
    val tracks: List<TrackDto> = emptyList(),
)

@Serializable
data class ArtistBriefInfoDto(
    val artist: ArtistDto? = null,
    val albums: List<AlbumDto> = emptyList(),
    val alsoAlbums: List<AlbumDto> = emptyList(),
    val popularTracks: List<TrackDto> = emptyList(),
    val similarArtists: List<ArtistDto> = emptyList(),
)

@Serializable
data class ArtistDirectAlbumsDto(
    val albums: List<AlbumDto> = emptyList(),
)

@Serializable
data class SearchResultDto(
    val tracks: SearchSectionDto<TrackDto>? = null,
    val albums: SearchSectionDto<AlbumDto>? = null,
    val artists: SearchSectionDto<ArtistDto>? = null,
    val playlists: SearchSectionDto<PlaylistDto>? = null,
)

@Serializable
data class SearchSectionDto<T>(
    val total: Int = 0,
    val results: List<T> = emptyList(),
)

@Serializable
data class QueueSummaryDto(
    val id: String? = null,
    val modified: String? = null,
)

@Serializable
data class QueuesListDto(
    val queues: List<QueueSummaryDto> = emptyList(),
)

@Serializable
data class QueueDetailDto(
    val id: String? = null,
    val context: QueueContextDto? = null,
    val tracks: List<QueueTrackRefDto> = emptyList(),
    val currentIndex: Int? = null,
)

@Serializable
data class QueueCreateResultDto(
    val id: String? = null,
    val modified: String? = null,
)

@Serializable
data class RotorSessionNewRequest(
    val seeds: List<String>,
    val queue: List<String> = emptyList(),
    val includeTracksInResponse: Boolean = true,
    val interactive: Boolean = true,
)

@Serializable
data class RotorSessionTracksRequest(
    val queue: List<String>,
)

@Serializable
data class RotorFeedbackRequest(
    val event: RotorEventDto,
    val batchId: String? = null,
    @SerialName("from") val from: String? = null,
)

@Serializable
data class RotorEventDto(
    val type: String,
    val timestamp: String,
    val trackId: String? = null,
    val totalPlayedSeconds: Double? = null,
)

@Serializable
data class DiffInsertOp(
    val op: String,
    val at: Int,
    val tracks: List<DiffTrackRef>,
)

@Serializable
data class DiffDeleteOp(
    val op: String,
    val from: Int,
    val to: Int,
)

@Serializable
data class DiffTrackRef(
    val id: String,
    val albumId: String? = null,
)

@Serializable
data class QueueCreateRequest(
    val context: QueueContextDto,
    val tracks: List<QueueTrackRefDto>,
    val currentIndex: Int,
    val isInteractive: Boolean = true,
)

@Serializable
data class QueueContextDto(
    val type: String,
    val id: String? = null,
    val description: String? = null,
)

@Serializable
data class QueueTrackRefDto(
    val trackId: String,
    val albumId: String? = null,
    val from: String = "platter-android",
)

@Serializable
data class MusicHistoryDto(
    val historyTabs: List<MusicHistoryTabDto> = emptyList(),
)

@Serializable
data class MusicHistoryTabDto(
    val date: String? = null,
    val items: List<MusicHistoryGroupDto> = emptyList(),
)

@Serializable
data class MusicHistoryGroupDto(
    val tracks: List<MusicHistoryItemDto> = emptyList(),
)

@Serializable
data class MusicHistoryItemDto(
    val type: String? = null,
    val data: MusicHistoryItemDataDto? = null,
)

@Serializable
data class MusicHistoryItemDataDto(
    val itemId: MusicHistoryItemIdDto? = null,
    val fullModel: TrackDto? = null,
)

@Serializable
data class MusicHistoryItemIdDto(
    val trackId: String? = null,
    val albumId: String? = null,
)

@Serializable
data class PlayBatchRequest(
    val plays: List<PlayBatchItemDto>,
)

@Serializable
data class PlayBatchItemDto(
    val playId: String,
    val trackId: String,
    val albumId: String? = null,
    val playlistId: String? = null,
    @SerialName("from") val from: String,
    val fromCache: Boolean = false,
    val uid: Long,
    val timestamp: String,
    val trackLengthSeconds: Double,
    val totalPlayedSeconds: Double,
    val endPositionSeconds: Double,
    val restored: Boolean = false,
    val playbackSpeed: Double = 1.0,
)
