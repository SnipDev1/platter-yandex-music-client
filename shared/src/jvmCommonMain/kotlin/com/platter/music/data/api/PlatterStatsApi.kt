package com.platter.music.data.api

import com.platter.music.platform.AppConfig
import com.platter.music.domain.AlbumListeningStats
import com.platter.music.domain.ArtistListeningStats
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.MonthlyBucket
import com.platter.music.domain.PeriodCloudAnalytics
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.TrackListeningStats
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class StatsApiException(val code: Int, override val message: String) : IOException(message)

@Serializable
data class CloudArtistRefDto(
    val id: Long,
    val name: String,
)

@Serializable
data class CloudPlayEventDto(
    @SerialName("play_id") val playId: String,
    @SerialName("track_id") val trackId: String,
    @SerialName("album_id") val albumId: String? = null,
    @SerialName("played_at_ms") val playedAtMs: Long,
    @SerialName("listened_ms") val listenedMs: Long = 0L,
    val artists: List<CloudArtistRefDto> = emptyList(),
    @SerialName("cover_uri") val coverUri: String? = null,
)

@Serializable
data class CloudIngestEventsRequest(
    val events: List<CloudPlayEventDto>,
)

@Serializable
data class CloudIngestAckDto(
    val accepted: Int = 0,
)

@Serializable
data class CloudHistoryRecordDto(
    @SerialName("track_id") val trackId: String,
    @SerialName("album_id") val albumId: String? = null,
    val date: String,
    val ordinal: Int = 0,
    @SerialName("played_at_ms") val playedAtMs: Long,
    val artists: List<CloudArtistRefDto> = emptyList(),
    @SerialName("cover_uri") val coverUri: String? = null,
)

@Serializable
data class CloudBaselineCountDto(
    @SerialName("track_id") val trackId: String,
    val count: Int,
)

@Serializable
data class CloudArtistAvatarDto(
    @SerialName("artist_id") val artistId: Long,
    val name: String,
    @SerialName("cover_uri") val coverUri: String,
)

@Serializable
data class CloudHiddenTrackDto(
    @SerialName("track_id") val trackId: String,
    @SerialName("removed_at_ms") val removedAtMs: Long,
    @SerialName("removed_date") val removedDate: String? = null,
)

@Serializable
data class CloudSyncSnapshotRequest(
    @SerialName("history_records") val historyRecords: List<CloudHistoryRecordDto> = emptyList(),
    @SerialName("likes_baselines") val likesBaselines: List<CloudBaselineCountDto> = emptyList(),
    @SerialName("artist_avatars") val artistAvatars: List<CloudArtistAvatarDto> = emptyList(),
    @SerialName("hidden_tracks") val hiddenTracks: List<CloudHiddenTrackDto> = emptyList(),
)

@Serializable
data class CloudSyncAckDto(
    @SerialName("history_upserted") val historyUpserts: Int = 0,
    @SerialName("baselines_upserted") val baselinesUpserts: Int = 0,
)

@Serializable
data class CloudAuthResponseDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("token_type") val tokenType: String = "Bearer",
    val uid: Long,
    @SerialName("expires_at_ms") val expiresAtMs: Long = 0L,
)

@Serializable
data class CloudMonthlyBucketDto(
    @SerialName("month_index") val monthIndex: Int,
    @SerialName("month_name") val monthName: String,
    val count: Double,
) {
    fun toDomain(): MonthlyBucket = MonthlyBucket(
        monthIndex = monthIndex,
        monthName = monthName,
        count = count,
    )
}

@Serializable
data class CloudTrackStatsDto(
    @SerialName("track_id") val trackId: String,
    @SerialName("week_count") val weekCount: Int = 0,
    @SerialName("month_count") val monthCount: Int,
    @SerialName("year_count") val yearCount: Int,
    @SerialName("all_time_count") val allTimeCount: Int,
    @SerialName("monthly_buckets") val monthlyBuckets: List<CloudMonthlyBucketDto> = emptyList(),
    @SerialName("total_listened_ms") val totalListenedMs: Long = 0L,
    @SerialName("first_played_at_ms") val firstPlayedAtMs: Long = 0L,
    @SerialName("last_played_at_ms") val lastPlayedAtMs: Long = 0L,
) {
    fun toDomain(): TrackListeningStats = TrackListeningStats(
        trackId = trackId,
        weekCount = weekCount,
        monthCount = monthCount,
        yearCount = yearCount,
        allTimeCount = allTimeCount,
        monthlyBuckets = monthlyBuckets.map { it.toDomain() },
        totalListenedMs = totalListenedMs,
        firstPlayedAtMs = firstPlayedAtMs,
        lastPlayedAtMs = lastPlayedAtMs,
    )
}

@Serializable
data class SharedLyricLineDto(
    @SerialName("time_ms") val timeMs: Long,
    val text: String,
)

@Serializable
data class SharedLyricsUpsertRequestDto(
    @SerialName("is_synced") val isSynced: Boolean,
    val lines: List<SharedLyricLineDto> = emptyList(),
    @SerialName("full_text") val fullText: String = "",
    val source: String,
    val model: String? = null,
    val language: String? = null,
)

@Serializable
data class SharedLyricsResponseDto(
    val exists: Boolean = false,
    @SerialName("track_id") val trackId: String,
    @SerialName("is_synced") val isSynced: Boolean = false,
    val lines: List<SharedLyricLineDto> = emptyList(),
    @SerialName("full_text") val fullText: String = "",
    val source: String? = null,
    val origin: String? = null,
    @SerialName("custom_entry_id") val customEntryId: Long? = null,
    @SerialName("author_name") val authorName: String? = null,
    @SerialName("author_handle") val authorHandle: String? = null,
    @SerialName("custom_count") val customCount: Int = 0,
    val model: String? = null,
    val language: String? = null,
    @SerialName("updated_at_ms") val updatedAtMs: Long = 0L,
)

@Serializable
data class UserLyricsUpsertRequestDto(
    @SerialName("is_synced") val isSynced: Boolean = false,
    val lines: List<SharedLyricLineDto> = emptyList(),
    @SerialName("full_text") val fullText: String = "",
    @SerialName("custom_entry_id") val customEntryId: Long? = null,
)

@Serializable
data class CustomLyricsPublishRequestDto(
    @SerialName("is_synced") val isSynced: Boolean,
    val lines: List<SharedLyricLineDto> = emptyList(),
    @SerialName("full_text") val fullText: String = "",
    val note: String = "",
)

@Serializable
data class CustomLyricsEntryDto(
    val id: Long,
    @SerialName("track_id") val trackId: String,
    @SerialName("author_uid") val authorUid: Long,
    @SerialName("author_name") val authorName: String = "",
    @SerialName("author_handle") val authorHandle: String? = null,
    @SerialName("author_avatar_url") val authorAvatarUrl: String? = null,
    @SerialName("is_synced") val isSynced: Boolean,
    val lines: List<SharedLyricLineDto> = emptyList(),
    @SerialName("full_text") val fullText: String = "",
    val note: String = "",
    val upvotes: Int = 0,
    val downvotes: Int = 0,
    val score: Int = 0,
    @SerialName("my_vote") val myVote: Int = 0,
    @SerialName("is_mine") val isMine: Boolean = false,
    @SerialName("is_selected") val isSelected: Boolean = false,
    @SerialName("created_at_ms") val createdAtMs: Long = 0L,
    @SerialName("updated_at_ms") val updatedAtMs: Long = 0L,
)

@Serializable
data class CustomLyricsListResponseDto(
    @SerialName("track_id") val trackId: String,
    val entries: List<CustomLyricsEntryDto> = emptyList(),
    @SerialName("selected_entry_id") val selectedEntryId: Long? = null,
)

@Serializable
data class CustomLyricsVoteRequestDto(
    val vote: Int,
)

@Serializable
data class CustomLyricsVoteResponseDto(
    @SerialName("entry_id") val entryId: Long,
    val upvotes: Int,
    val downvotes: Int,
    val score: Int,
    @SerialName("my_vote") val myVote: Int,
)

@Serializable
data class AsrJobInitRequestDto(
    @SerialName("track_id") val trackId: String,
    @SerialName("duration_ms") val durationMs: Long,
    @SerialName("total_chunks") val totalChunks: Int,
    @SerialName("total_bytes") val totalBytes: Long,
)

@Serializable
data class AsrJobStatusDto(
    @SerialName("job_id") val jobId: String,
    @SerialName("track_id") val trackId: String,
    val status: String,
    @SerialName("is_private") val isPrivate: Boolean = false,
    @SerialName("received_chunks") val receivedChunks: Int = 0,
    @SerialName("total_chunks") val totalChunks: Int = 0,
    @SerialName("progress_pct") val progressPct: Int = 0,
    @SerialName("queue_position") val queuePosition: Int = 0,
    @SerialName("queue_total") val queueTotal: Int = 0,
    @SerialName("eta_seconds") val etaSeconds: Int = 0,
    @SerialName("error_message") val errorMessage: String? = null,
    val lines: List<SharedLyricLineDto> = emptyList(),
    val language: String? = null,
)

@Serializable
data class TrackMoodRequestDto(
    val title: String = "",
    val artists: String = "",
    @SerialName("lyrics_snippet") val lyricsSnippet: String? = null,
    val bpm: Float? = null,
    val energy: Float? = null,
    @SerialName("bass_energy") val bassEnergy: Float? = null,
    @SerialName("mid_energy") val midEnergy: Float? = null,
    @SerialName("high_energy") val highEnergy: Float? = null,
    val dynamism: Float? = null,
)

@Serializable
data class TrackMoodResponseDto(
    @SerialName("track_id") val trackId: String,
    val mood: String,
    val valence: Float = 0f,
    val arousal: Float = 0f,
    val confidence: Float = 0.5f,
    val source: String = "heuristic",
    val model: String? = null,
)

@Serializable
data class TrackMoodBatchItemDto(
    @SerialName("track_id") val trackId: String,
    val title: String = "",
    val artists: String = "",
    @SerialName("lyrics_snippet") val lyricsSnippet: String? = null,
)

@Serializable
data class TrackMoodBatchRequestDto(
    val tracks: List<TrackMoodBatchItemDto>,
    @SerialName("max_analyze") val maxAnalyze: Int = 2,
)

@Serializable
data class TrackMoodBatchResponseDto(
    val results: List<TrackMoodResponseDto> = emptyList(),
    @SerialName("pending_count") val pendingCount: Int = 0,
    @SerialName("rate_limited") val rateLimited: Boolean = false,
)

@Serializable
data class CloudAlbumStatsDto(
    @SerialName("album_id") val albumId: String,
    val title: String? = null,
    @SerialName("cover_uri") val coverUri: String? = null,
    val plays: Int = 0,
) {
    fun toDomain(): AlbumListeningStats = AlbumListeningStats(
        albumId = albumId,
        title = title,
        coverUri = coverUri,
        plays = plays,
    )
}

@Serializable
data class CloudPeriodAnalyticsDto(
    @SerialName("total_listened_ms") val totalListenedMs: Long = 0L,
    @SerialName("current_streak_days") val currentStreakDays: Int = 0,
    @SerialName("longest_streak_days") val longestStreakDays: Int = 0,
    @SerialName("active_days") val activeDays: Int = 0,
    @SerialName("hourly_counts") val hourlyCounts: List<Int> = emptyList(),
    @SerialName("weekday_counts") val weekdayCounts: List<Int> = emptyList(),
    @SerialName("skip_count") val skipCount: Int = 0,
    @SerialName("session_count") val sessionCount: Int = 0,
    @SerialName("longest_session_ms") val longestSessionMs: Long = 0L,
    @SerialName("prev_period_plays") val prevPeriodPlays: Int = 0,
    @SerialName("top_albums") val topAlbums: List<CloudAlbumStatsDto> = emptyList(),
) {
    fun toDomain(): PeriodCloudAnalytics = PeriodCloudAnalytics(
        totalListenedMs = totalListenedMs,
        currentStreakDays = currentStreakDays,
        longestStreakDays = longestStreakDays,
        activeDays = activeDays,
        hourlyCounts = hourlyCounts,
        weekdayCounts = weekdayCounts,
        skipCount = skipCount,
        sessionCount = sessionCount,
        longestSessionMs = longestSessionMs,
        prevPeriodPlays = prevPeriodPlays,
        topAlbums = topAlbums.map { it.toDomain() },
    )
}

@Serializable
data class CloudArtistStatsDto(
    @SerialName("artist_id") val artistId: Long,
    val name: String,
    @SerialName("cover_uri") val coverUri: String? = null,
    @SerialName("weighted_streams") val weightedStreams: Double,
    @SerialName("monthly_buckets") val monthlyBuckets: List<CloudMonthlyBucketDto> = emptyList(),
) {
    fun toDomain(): ArtistListeningStats = ArtistListeningStats(
        artistId = artistId,
        name = name,
        coverUri = coverUri,
        weightedStreams = weightedStreams,
        monthlyBuckets = monthlyBuckets.map { it.toDomain() },
    )
}

@Serializable
data class CloudStatsSummaryDto(
    val uid: Long,
    @SerialName("generated_at_ms") val generatedAtMs: Long = 0L,
    @SerialName("period_range_label") val periodRangeLabel: String = "",
    @SerialName("track_stats") val trackStats: Map<String, CloudTrackStatsDto> = emptyMap(),
    @SerialName("top_artists") val topArtists: List<CloudArtistStatsDto> = emptyList(),
    @SerialName("play_scores") val playScores: Map<String, Int> = emptyMap(),
    @SerialName("personal_top_track_ids") val personalTopTrackIds: List<String> = emptyList(),
    @SerialName("recent_track_ids") val recentTrackIds: List<String> = emptyList(),
    @SerialName("period_analytics") val periodAnalytics: Map<String, CloudPeriodAnalyticsDto> = emptyMap(),
) {
    fun toListeningStatsSnapshot(): ListeningStatsSnapshot = ListeningStatsSnapshot(
        periodRangeLabel = periodRangeLabel,
        trackStats = trackStats.mapValues { it.value.toDomain() },
        topArtists = topArtists.map { it.toDomain() },
        periodAnalytics = periodAnalytics.entries.mapNotNull { (k, v) ->
            val p = PlayStatsPeriod.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
            p to v.toDomain()
        }.toMap(),
    )
}

@Serializable
data class CloudPlaybackCrateDto(
    val id: String,
    val type: String,
    val title: String,
    val subtitle: String = "",
    @SerialName("cover_uri") val coverUri: String? = null,
    @SerialName("track_count") val trackCount: Int = 0,
    @SerialName("owner_uid") val ownerUid: Long? = null,
    val kind: Int? = null,
    val revision: Int = 1,
    val seeds: List<String> = emptyList(),
    @SerialName("is_popular") val isPopular: Boolean = false,
    @SerialName("is_liked") val isLiked: Boolean = false,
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
        seeds = seeds,
        isPopular = isPopular,
        isLiked = isLiked,
    )
}

@Serializable
data class CloudPlaybackTrackDto(
    val id: String,
    @SerialName("album_id") val albumId: String? = null,
    val title: String,
    val artists: String = "",
    @SerialName("artist_refs") val artistRefs: List<CloudArtistRefDto> = emptyList(),
    @SerialName("album_title") val albumTitle: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    @SerialName("cover_uri") val coverUri: String? = null,
    @SerialName("is_liked") val isLiked: Boolean = false,
    @SerialName("is_disliked") val isDisliked: Boolean = false,
    @SerialName("is_popular") val isPopular: Boolean = false,
    @SerialName("play_count") val playCount: Int = 0,
) {
    fun toDomain(): Track = Track(
        id = id,
        albumId = albumId,
        title = title,
        artists = artists,
        artistRefs = artistRefs.map { ArtistRef(id = it.id, name = it.name) },
        albumTitle = albumTitle,
        durationMs = durationMs,
        coverUri = coverUri,
        isLiked = isLiked,
        isDisliked = isDisliked,
        isPopular = isPopular,
        playCount = playCount,
    )
}

@Serializable
data class CloudPlaybackStateUpsertRequest(
    @SerialName("device_id") val deviceId: String,
    @SerialName("updated_at_ms") val updatedAtMs: Long,
    @SerialName("position_ms") val positionMs: Long,
    @SerialName("current_index") val currentIndex: Int,
    @SerialName("repeat_mode") val repeatMode: String = "OFF",
    @SerialName("is_shuffle") val isShuffle: Boolean = false,
    val crate: CloudPlaybackCrateDto,
    val queue: List<CloudPlaybackTrackDto>,
)

@Serializable
data class CloudPlaybackStateAckDto(
    val status: String = "ok",
    @SerialName("updated_at_ms") val updatedAtMs: Long = 0L,
    val applied: Boolean = true,
)

@Serializable
data class CloudPlaybackStateResponseDto(
    val exists: Boolean = false,
    val uid: Long = 0L,
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("updated_at_ms") val updatedAtMs: Long = 0L,
    @SerialName("position_ms") val positionMs: Long = 0L,
    @SerialName("current_index") val currentIndex: Int = 0,
    @SerialName("repeat_mode") val repeatMode: String = "OFF",
    @SerialName("is_shuffle") val isShuffle: Boolean = false,
    val crate: CloudPlaybackCrateDto? = null,
    val queue: List<CloudPlaybackTrackDto> = emptyList(),
)

@Serializable
data class CloudWavePresetDto(
    @SerialName("preset_id") val presetId: String,
    val name: String,
    @SerialName("mood_energy") val moodEnergy: String? = null,
    val diversity: String? = null,
    val language: String? = null,
    @SerialName("updated_at_ms") val updatedAtMs: Long = 0L,
) {
    fun toDomain(): com.platter.music.domain.model.WavePreset =
        com.platter.music.domain.model.WavePreset(
            id = presetId,
            name = name,
            tuning = com.platter.music.domain.model.WaveTuning(
                moodEnergy = moodEnergy,
                diversity = diversity,
                language = language,
            ),
            updatedAtMs = updatedAtMs,
        )
}

@Serializable
data class CloudWavePresetsResponseDto(
    val presets: List<CloudWavePresetDto> = emptyList(),
)

fun com.platter.music.domain.model.WavePreset.toCloudDto(): CloudWavePresetDto =
    CloudWavePresetDto(
        presetId = id.take(64),
        name = name.trim().ifEmpty { "Preset" }.take(60),
        moodEnergy = tuning.moodEnergy?.take(32),
        diversity = tuning.diversity?.take(32),
        language = tuning.language?.take(32),
        updatedAtMs = updatedAtMs,
    )

fun Crate.toCloudPlaybackDto(): CloudPlaybackCrateDto = CloudPlaybackCrateDto(
    id = id.take(120),
    type = type.name,
    title = title.trim().ifEmpty { "Playlist" }.take(512),
    subtitle = subtitle.trim().take(512),
    coverUri = coverUri?.take(512),
    trackCount = trackCount,
    ownerUid = ownerUid,
    kind = kind,
    revision = revision,
    seeds = seeds.take(30).map { it.take(240) },
    isPopular = isPopular,
    isLiked = isLiked,
)

fun Track.toCloudPlaybackDto(): CloudPlaybackTrackDto = CloudPlaybackTrackDto(
    id = id.take(64),
    albumId = albumId?.take(64),
    title = title.trim().ifEmpty { "Track" }.take(512),
    artists = artists.trim().take(512),
    artistRefs = artistRefs.take(25).map {
        CloudArtistRefDto(id = it.id, name = it.name.trim().ifEmpty { "Artist" }.take(240))
    },
    albumTitle = albumTitle?.trim()?.take(512),
    durationMs = durationMs.coerceAtLeast(0L),
    coverUri = coverUri?.take(512),
    isLiked = isLiked,
    isDisliked = isDisliked,
    isPopular = isPopular,
    playCount = playCount.coerceAtLeast(0),
)

@Serializable
data class UploadedTrackDto(
    @SerialName("track_id") val trackId: String,
    @SerialName("owner_uid") val ownerUid: Long = 0L,
    val title: String,
    val artists: String = "Unknown Artist",
    @SerialName("album_title") val albumTitle: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    val codec: String = "mp3",
    @SerialName("size_bytes") val sizeBytes: Long = 0L,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("created_at_ms") val createdAtMs: Long = 0L,
) {
    fun toDomain(baseUrl: String): Track {
        val cleanBase = baseUrl.trimEnd('/')
        val resolvedCover = coverUrl?.takeIf { it.isNotBlank() }?.let { raw ->
            if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "$cleanBase$raw"
        }
        return Track(
            id = trackId,
            albumId = null,
            title = title,
            artists = artists,
            albumTitle = albumTitle,
            durationMs = durationMs.coerceAtLeast(0L),
            coverUri = resolvedCover,
            available = true,
        )
    }
}

@Serializable
data class MediaUploadInitRequestDto(
    val sha256: String,
    val title: String,
    val artists: String,
    @SerialName("album_title") val albumTitle: String? = null,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    @SerialName("total_chunks") val totalChunks: Int,
    @SerialName("total_bytes") val totalBytes: Long,
)

@Serializable
data class MediaUploadInitResponseDto(
    @SerialName("upload_id") val uploadId: String = "",
    val status: String = "uploading",
    val track: UploadedTrackDto? = null,
)

@Serializable
data class UploadedTracksBatchRequestDto(
    @SerialName("track_ids") val trackIds: List<String>,
)

@Serializable
data class UploadedTracksBatchResponseDto(
    val tracks: List<UploadedTrackDto> = emptyList(),
)

@Serializable
data class MediaStreamUrlResponseDto(
    @SerialName("track_id") val trackId: String,
    val url: String,
    val codec: String = "mp3",
    @SerialName("mime_type") val mimeType: String = "audio/mpeg",
    @SerialName("size_bytes") val sizeBytes: Long = 0L,
    @SerialName("expires_at") val expiresAt: Long = 0L,
)

@Serializable
data class PlaylistUploadedTrackOutDto(
    val position: Int = 0,
    @SerialName("added_at_ms") val addedAtMs: Long = 0L,
    val track: UploadedTrackDto,
)

@Serializable
data class PlaylistUploadedTracksResponseDto(
    @SerialName("playlist_key") val playlistKey: String,
    val items: List<PlaylistUploadedTrackOutDto> = emptyList(),
)

@Serializable
data class PlaylistUploadedTrackAttachRequestDto(
    @SerialName("track_id") val trackId: String,
    val position: Int = 0,
)

@Serializable
data class PlaylistTrackPositionDto(
    @SerialName("track_id") val trackId: String,
    val position: Int,
)

@Serializable
data class PlaylistUploadedTracksReorderRequestDto(
    val items: List<PlaylistTrackPositionDto>,
)

class PlatterStatsApi(
    httpClient: OkHttpClient,
    baseUrl: String = AppConfig.STATS_SERVER_URL,
) {
    private val normalizedBaseUrl = baseUrl.trimEnd('/')
    private val statsClient = httpClient.newBuilder()
        .callTimeout(30, TimeUnit.SECONDS)
        .build()
    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    suspend fun authenticateWithYandexToken(yandexToken: String): CloudAuthResponseDto =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$normalizedBaseUrl/v1/auth/yandex")
                .header("Authorization", "OAuth $yandexToken")
                .post(ByteArray(0).toRequestBody(null))
                .build()
            executeAndDecode(req)
        }

    suspend fun ingestEvents(
        jwt: String,
        events: List<CloudPlayEventDto>,
    ): CloudIngestAckDto = withContext(Dispatchers.IO) {
        val body = json.encodeToString(CloudIngestEventsRequest(events)).toRequestBody(JSON_MEDIA_TYPE)
        val req = Request.Builder()
            .url("$normalizedBaseUrl/v1/stats/events")
            .header("Authorization", "Bearer $jwt")
            .post(body)
            .build()
        executeAndDecode(req)
    }

    suspend fun syncSnapshot(
        jwt: String,
        tzId: String,
        payload: CloudSyncSnapshotRequest,
    ): CloudSyncAckDto = withContext(Dispatchers.IO) {
        val url = "$normalizedBaseUrl/v1/stats/sync".toHttpUrl().newBuilder()
            .addQueryParameter("tz", tzId)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun getSummary(
        jwt: String,
        tzId: String,
    ): CloudStatsSummaryDto = withContext(Dispatchers.IO) {
        val url = "$normalizedBaseUrl/v1/stats/summary".toHttpUrl().newBuilder()
            .addQueryParameter("tz", tzId)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .get()
            .build()
        executeAndDecode(req)
    }

    suspend fun deleteTrackStats(
        jwt: String,
        trackId: String,
        tzId: String,
    ): CloudStatsSummaryDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("stats")
            .addPathSegment("tracks")
            .addPathSegment(trackId)
            .addQueryParameter("tz", tzId)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .delete()
            .build()
        executeAndDecode(req)
    }

    suspend fun clearAccountStats(jwt: String): Unit = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$normalizedBaseUrl/v1/stats/account")
            .header("Authorization", "Bearer $jwt")
            .delete()
            .build()
        statsClient.newCall(req).await().use { resp ->
            if (!resp.isSuccessful) {
                throw StatsApiException(resp.code, "HTTP ${resp.code}")
            }
        }
    }

    suspend fun getPlaybackState(jwt: String): CloudPlaybackStateResponseDto =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$normalizedBaseUrl/v1/playback/state")
                .header("Authorization", "Bearer $jwt")
                .get()
                .build()
            executeAndDecode(req)
        }

    suspend fun putPlaybackState(
        jwt: String,
        payload: CloudPlaybackStateUpsertRequest,
    ): CloudPlaybackStateAckDto = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$normalizedBaseUrl/v1/playback/state")
            .header("Authorization", "Bearer $jwt")
            .put(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun getWavePresets(jwt: String): CloudWavePresetsResponseDto =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("$normalizedBaseUrl/v1/wave/presets")
                .header("Authorization", "Bearer $jwt")
                .get()
                .build()
            executeAndDecode(req)
        }

    suspend fun putWavePreset(
        jwt: String,
        payload: CloudWavePresetDto,
    ): CloudWavePresetsResponseDto = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$normalizedBaseUrl/v1/wave/presets")
            .header("Authorization", "Bearer $jwt")
            .put(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun deleteWavePreset(
        jwt: String,
        presetId: String,
    ): CloudWavePresetsResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("wave")
            .addPathSegment("presets")
            .addPathSegment(presetId)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .delete()
            .build()
        executeAndDecode(req)
    }

    suspend fun getSharedLyrics(
        jwt: String,
        trackId: String,
    ): SharedLyricsResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("lyrics")
            .addPathSegment(trackId)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .get()
            .build()
        executeAndDecode(req)
    }

    suspend fun putSharedLyrics(
        jwt: String,
        trackId: String,
        payload: SharedLyricsUpsertRequestDto,
    ): SharedLyricsResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("lyrics")
            .addPathSegment(trackId)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .put(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun putUserLyrics(
        jwt: String,
        trackId: String,
        payload: UserLyricsUpsertRequestDto,
    ): SharedLyricsResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("lyrics")
            .addPathSegment("me")
            .addPathSegment(trackId)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .put(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun deleteUserLyrics(
        jwt: String,
        trackId: String,
    ): Unit = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("lyrics")
            .addPathSegment("me")
            .addPathSegment(trackId)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .delete()
            .build()
        statsClient.newCall(req).await().use { resp ->
            if (!resp.isSuccessful) throw StatsApiException(resp.code, "Stats API HTTP ${resp.code}")
        }
    }

    suspend fun getCustomLyrics(
        jwt: String,
        trackId: String,
    ): CustomLyricsListResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("lyrics")
            .addPathSegment(trackId)
            .addPathSegment("custom")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .get()
            .build()
        executeAndDecode(req)
    }

    suspend fun publishCustomLyrics(
        jwt: String,
        trackId: String,
        payload: CustomLyricsPublishRequestDto,
    ): CustomLyricsEntryDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("lyrics")
            .addPathSegment(trackId)
            .addPathSegment("custom")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun deleteCustomLyrics(
        jwt: String,
        trackId: String,
        entryId: Long,
    ): Unit = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("lyrics")
            .addPathSegment(trackId)
            .addPathSegment("custom")
            .addPathSegment(entryId.toString())
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .delete()
            .build()
        statsClient.newCall(req).await().use { resp ->
            if (!resp.isSuccessful) throw StatsApiException(resp.code, "Stats API HTTP ${resp.code}")
        }
    }

    suspend fun voteCustomLyrics(
        jwt: String,
        entryId: Long,
        vote: Int,
    ): CustomLyricsVoteResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("lyrics")
            .addPathSegment("custom")
            .addPathSegment(entryId.toString())
            .addPathSegment("vote")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .post(json.encodeToString(CustomLyricsVoteRequestDto(vote)).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun initAsrJob(
        jwt: String,
        payload: AsrJobInitRequestDto,
    ): AsrJobStatusDto = withContext(Dispatchers.IO) {
        val url = "$normalizedBaseUrl/v1/lyrics/asr/jobs/init"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun uploadAsrChunk(
        jwt: String,
        jobId: String,
        chunkIndex: Int,
        bytes: ByteArray,
    ): Unit = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("lyrics")
            .addPathSegment("asr")
            .addPathSegment("jobs")
            .addPathSegment(jobId)
            .addPathSegment("chunks")
            .addPathSegment(chunkIndex.toString())
            .build()
        val body = bytes.toRequestBody("application/octet-stream".toMediaType())
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .put(body)
            .build()
        statsClient.newCall(req).await().use { resp ->
            if (!resp.isSuccessful) throw StatsApiException(resp.code, "Chunk upload HTTP ${resp.code}")
        }
    }

    suspend fun commitAsrJob(
        jwt: String,
        jobId: String,
    ): AsrJobStatusDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("lyrics")
            .addPathSegment("asr")
            .addPathSegment("jobs")
            .addPathSegment(jobId)
            .addPathSegment("commit")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun getAsrJobStatus(
        jwt: String,
        jobId: String,
    ): AsrJobStatusDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("lyrics")
            .addPathSegment("asr")
            .addPathSegment("jobs")
            .addPathSegment(jobId)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .get()
            .build()
        executeAndDecode(req)
    }

    suspend fun cancelAsrJob(
        jwt: String,
        jobId: String,
    ): Unit = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("lyrics")
            .addPathSegment("asr")
            .addPathSegment("jobs")
            .addPathSegment(jobId)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .delete()
            .build()
        runCatching { statsClient.newCall(req).await().close() }
    }

    suspend fun analyzeTrackMood(
        jwt: String,
        trackId: String,
        payload: TrackMoodRequestDto,
    ): TrackMoodResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("tracks")
            .addPathSegment(trackId)
            .addPathSegment("mood")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun batchTrackMoods(
        jwt: String,
        payload: TrackMoodBatchRequestDto,
    ): TrackMoodBatchResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("tracks")
            .addPathSegment("moods")
            .addPathSegment("batch")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    fun resolveMediaUrl(rawUrl: String): String =
        if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else "$normalizedBaseUrl$rawUrl"

    fun baseServerUrl(): String = normalizedBaseUrl

    suspend fun initMediaUpload(
        jwt: String,
        payload: MediaUploadInitRequestDto,
    ): MediaUploadInitResponseDto = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$normalizedBaseUrl/v1/media/uploads/init")
            .header("Authorization", "Bearer $jwt")
            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun uploadMediaChunk(
        jwt: String,
        uploadId: String,
        chunkIndex: Int,
        bytes: ByteArray,
    ): Unit = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("media")
            .addPathSegment("uploads")
            .addPathSegment(uploadId)
            .addPathSegment("chunks")
            .addPathSegment(chunkIndex.toString())
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .put(bytes.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        statsClient.newCall(req).await().use { resp ->
            if (!resp.isSuccessful) throw StatsApiException(resp.code, "Media chunk upload HTTP ${resp.code}")
        }
    }

    suspend fun uploadMediaCover(
        jwt: String,
        uploadId: String,
        bytes: ByteArray,
    ): Unit = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("media")
            .addPathSegment("uploads")
            .addPathSegment(uploadId)
            .addPathSegment("cover")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .put(bytes.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        statsClient.newCall(req).await().use { resp ->
            if (!resp.isSuccessful) throw StatsApiException(resp.code, "Media cover upload HTTP ${resp.code}")
        }
    }

    suspend fun commitMediaUpload(
        jwt: String,
        uploadId: String,
    ): UploadedTrackDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("media")
            .addPathSegment("uploads")
            .addPathSegment(uploadId)
            .addPathSegment("commit")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .post("{}".toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun getUploadedTracksBatch(
        jwt: String,
        trackIds: List<String>,
    ): UploadedTracksBatchResponseDto = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$normalizedBaseUrl/v1/media/tracks/batch")
            .header("Authorization", "Bearer $jwt")
            .post(json.encodeToString(UploadedTracksBatchRequestDto(trackIds)).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun getUploadedTrackStreamUrl(
        jwt: String,
        trackId: String,
    ): MediaStreamUrlResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("media")
            .addPathSegment("tracks")
            .addPathSegment(trackId)
            .addPathSegment("stream-url")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .get()
            .build()
        executeAndDecode(req)
    }

    suspend fun getPlaylistUploadedTracks(
        jwt: String,
        playlistKey: String,
    ): PlaylistUploadedTracksResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("media")
            .addPathSegment("playlists")
            .addPathSegment(playlistKey)
            .addPathSegment("tracks")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .get()
            .build()
        executeAndDecode(req)
    }

    suspend fun attachPlaylistUploadedTrack(
        jwt: String,
        playlistKey: String,
        trackId: String,
        position: Int,
    ): PlaylistUploadedTracksResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("media")
            .addPathSegment("playlists")
            .addPathSegment(playlistKey)
            .addPathSegment("tracks")
            .build()
        val payload = PlaylistUploadedTrackAttachRequestDto(trackId = trackId, position = position)
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    suspend fun detachPlaylistUploadedTrack(
        jwt: String,
        playlistKey: String,
        trackId: String,
    ): PlaylistUploadedTracksResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("media")
            .addPathSegment("playlists")
            .addPathSegment(playlistKey)
            .addPathSegment("tracks")
            .addPathSegment(trackId)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .delete()
            .build()
        executeAndDecode(req)
    }

    suspend fun reorderPlaylistUploadedTracks(
        jwt: String,
        playlistKey: String,
        items: List<PlaylistTrackPositionDto>,
    ): PlaylistUploadedTracksResponseDto = withContext(Dispatchers.IO) {
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment("media")
            .addPathSegment("playlists")
            .addPathSegment(playlistKey)
            .addPathSegment("tracks")
            .addPathSegment("order")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
            .put(json.encodeToString(PlaylistUploadedTracksReorderRequestDto(items)).toRequestBody(JSON_MEDIA_TYPE))
            .build()
        executeAndDecode(req)
    }

    private suspend inline fun <reified T> executeAndDecode(request: Request): T {
        statsClient.newCall(request).await().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw StatsApiException(resp.code, "Stats API HTTP ${resp.code}")
            }
            return json.decodeFromString(raw)
        }
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) {
                        cont.resume(response) { _, _, _ -> response.close() }
                    } else {
                        response.close()
                    }
                }
            },
        )
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
