package com.platter.music.data.api

import com.platter.music.BuildConfig
import com.platter.music.domain.ArtistListeningStats
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.MonthlyBucket
import com.platter.music.domain.TrackListeningStats
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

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
    @SerialName("history_upserts") val historyUpserts: Int = 0,
    @SerialName("baselines_upserts") val baselinesUpserts: Int = 0,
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
    @SerialName("month_count") val monthCount: Int,
    @SerialName("year_count") val yearCount: Int,
    @SerialName("all_time_count") val allTimeCount: Int,
    @SerialName("monthly_buckets") val monthlyBuckets: List<CloudMonthlyBucketDto> = emptyList(),
) {
    fun toDomain(): TrackListeningStats = TrackListeningStats(
        trackId = trackId,
        monthCount = monthCount,
        yearCount = yearCount,
        allTimeCount = allTimeCount,
        monthlyBuckets = monthlyBuckets.map { it.toDomain() },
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
) {
    fun toListeningStatsSnapshot(): ListeningStatsSnapshot = ListeningStatsSnapshot(
        periodRangeLabel = periodRangeLabel,
        trackStats = trackStats.mapValues { it.value.toDomain() },
        topArtists = topArtists.map { it.toDomain() },
    )
}

class PlatterStatsApi(
    private val httpClient: OkHttpClient,
    baseUrl: String = BuildConfig.STATS_SERVER_URL,
) {
    private val normalizedBaseUrl = baseUrl.trimEnd('/')
    val json = Json {
        ignoreUnknownKeys = true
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

    suspend fun clearAccountStats(jwt: String) = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$normalizedBaseUrl/v1/stats/account")
            .header("Authorization", "Bearer $jwt")
            .delete()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw StatsApiException(resp.code, "HTTP ${resp.code}")
            }
        }
    }

    private inline fun <reified T> executeAndDecode(request: Request): T {
        httpClient.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw StatsApiException(resp.code, "Stats API HTTP ${resp.code}")
            }
            return json.decodeFromString(raw)
        }
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
