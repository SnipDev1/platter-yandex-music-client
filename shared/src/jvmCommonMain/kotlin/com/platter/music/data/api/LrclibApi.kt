package com.platter.music.data.api

import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.Track
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

@Serializable
internal data class LrclibTrackDto(
    val id: Long? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val duration: Double? = null,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
)

class LrclibApi(
    private val httpClient: OkHttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    private val normalizedBaseUrl = baseUrl.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun getLyrics(track: Track): LyricsResult = withContext(Dispatchers.IO) {
        val cleanTitle = track.title.trim()
        val cleanArtist = track.artists.trim()
            .takeIf { it.isNotBlank() && !it.equals("Неизвестный исполнитель", ignoreCase = true) }
            .orEmpty()
        if (cleanTitle.isEmpty()) return@withContext LyricsResult.Unavailable
        val durationSec = (track.durationMs / 1000.0).takeIf { it > 1.0 }

        if (cleanArtist.isNotEmpty() && durationSec != null) {
            val directUrl = "$normalizedBaseUrl/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", cleanTitle)
                .addQueryParameter("artist_name", cleanArtist)
                .apply {
                    track.albumTitle?.trim()?.takeIf { it.isNotEmpty() }?.let {
                        addQueryParameter("album_name", it)
                    }
                }
                .addQueryParameter("duration", durationSec.roundToLong().toString())
                .build()
            val direct = fetchDtoOrNull<LrclibTrackDto>(directUrl.toString())
            val directResult = direct?.let(::decodeLrclibDto)
            if (directResult != null && directResult !is LyricsResult.Unavailable) {
                return@withContext directResult
            }
        }

        val searchUrl = "$normalizedBaseUrl/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", cleanTitle)
            .apply {
                if (cleanArtist.isNotEmpty()) {
                    addQueryParameter("artist_name", cleanArtist)
                }
            }
            .build()
        val candidates = fetchDtoOrNull<List<LrclibTrackDto>>(searchUrl.toString()).orEmpty()
        selectBestLrclibCandidate(candidates, durationSec)
            ?.let(::decodeLrclibDto)
            ?: LyricsResult.Unavailable
    }

    private suspend inline fun <reified T> fetchDtoOrNull(url: String): T? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        httpClient.newCall(req).await().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return@runCatching null
            json.decodeFromString<T>(body)
        }
    }.getOrNull()

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) cont.resume(response) else response.close()
                }
            },
        )
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://lrclib.net"
        private const val USER_AGENT = "PlatterMusicClient/1.21"
        private const val DURATION_TOLERANCE_SEC = 5.0

        internal fun selectBestLrclibCandidate(
            candidates: List<LrclibTrackDto>,
            targetDurationSec: Double?,
        ): LrclibTrackDto? {
            if (candidates.isEmpty()) return null
            val withLyrics = candidates.filter {
                !it.instrumental && (!it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank())
            }
            if (withLyrics.isEmpty()) return null
            val filtered = if (targetDurationSec != null && targetDurationSec > 1.0) {
                withLyrics.filter { c ->
                    val d = c.duration
                    d == null || abs(d - targetDurationSec) <= DURATION_TOLERANCE_SEC
                }
            } else {
                withLyrics
            }
            if (filtered.isEmpty()) return null
            return filtered.sortedWith(
                compareByDescending<LrclibTrackDto> { !it.syncedLyrics.isNullOrBlank() }
                    .thenBy { c ->
                        val d = c.duration
                        if (targetDurationSec != null && d != null) abs(d - targetDurationSec) else Double.MAX_VALUE
                    },
            ).firstOrNull()
        }

        internal fun decodeLrclibDto(dto: LrclibTrackDto): LyricsResult {
            val syncedRaw = dto.syncedLyrics?.takeIf { it.isNotBlank() }
            if (syncedRaw != null) {
                val lines = LrcParser.parse(syncedRaw)
                if (lines.isNotEmpty()) return LyricsResult.Synced(lines)
            }
            val plainRaw = dto.plainLyrics?.trim()?.takeIf { it.isNotEmpty() }
            if (plainRaw != null) return LyricsResult.Plain(plainRaw)
            return LyricsResult.Unavailable
        }
    }
}
