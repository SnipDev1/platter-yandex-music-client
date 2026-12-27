package com.platter.music.data.api

import androidx.compose.runtime.Immutable
import com.platter.music.domain.DatedPlayRecord
import com.platter.music.domain.model.AccountInfo
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.StreamSource
import com.platter.music.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class YandexApiException(
    val statusCode: Int,
    override val message: String,
) : IOException(message)

data class RotorBatch(
    val sessionId: String,
    val batchId: String?,
    val tracks: List<Track>,
    val terminated: Boolean = false,
    val unknownSession: Boolean = false,
)

@Immutable
data class GlobalSearchResults(
    val tracks: List<Track>,
    val albums: List<Crate>,
    val artists: List<Crate>,
    val playlists: List<Crate>,
)

@Immutable
data class ArtistPageData(
    val artistId: Long,
    val name: String,
    val coverUri: String?,
    val popularTracks: List<Track>,
    val albums: List<Crate>,
    val similarArtists: List<Crate>,
    val isLiked: Boolean = false,
    val isDisliked: Boolean = false,
)

/**
 * Complete HTTP client for Yandex Music unofficial API (`api.music.yandex.net`).
 * Accepts a configurable [baseUrl] so unit tests can run against MockWebServer.
 */
class YandexMusicApi(
    private val tokenProvider: () -> String?,
    baseUrl: String = DEFAULT_BASE_URL,
    client: OkHttpClient? = null,
) {
    var onAuthInvalidated: (() -> Unit)? = null
    var languageProvider: () -> String = { "ru" }

    private fun currentLanguage(): String =
        languageProvider().trim().lowercase(Locale.ROOT).takeIf { it == "ru" || it == "en" } ?: "ru"

    private val normalizedBaseUrl = baseUrl.trimEnd('/')
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }
    private val playsJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
    private val isoMillisFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSX", Locale.US).withZone(ZoneOffset.UTC)

    private fun nowIsoMillis(): String = isoMillisFormatter.format(Instant.now())

    val httpClient: OkHttpClient = client ?: OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            },
        )
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    private val redirectClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val mutationClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .retryOnConnectionFailure(false)
            .build()
    }

    suspend fun fetchYandexPassportAvatarUrl(): String? = withContext(Dispatchers.IO) {
        val tok = tokenProvider()?.trim()?.takeIf { it.isNotEmpty() } ?: return@withContext null
        val req = Request.Builder()
            .url("https://login.yandex.ru/info?format=json")
            .header("Authorization", "OAuth $tok")
            .get()
            .build()
        httpClient.newCall(req).await().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val bodyStr = resp.body?.string().orEmpty()
            if (bodyStr.isBlank()) return@withContext null
            val obj = runCatching { json.parseToJsonElement(bodyStr) as? JsonObject }.getOrNull()
                ?: return@withContext null
            val isEmpty = obj["is_avatar_empty"]?.jsonPrimitive?.content == "true"
            val avatarId = obj["default_avatar_id"]?.jsonPrimitive?.content?.trim().orEmpty()
            if (!isEmpty && avatarId.isNotEmpty() && !avatarId.startsWith("0/")) {
                "https://avatars.yandex.net/get-yapic/$avatarId/islands-200"
            } else {
                null
            }
        }
    }

    suspend fun getAccountStatus(): AccountInfo = withContext(Dispatchers.IO) {
        val dto = getJson<AccountStatusDto>("/account/status")
        val acc = dto.account ?: throw YandexApiException(401, "Не удалось получить профиль аккаунта")
        val uid = acc.uid ?: throw YandexApiException(401, "Отсутствует UID пользователя")
        val passportAvatar = runCatching { fetchYandexPassportAvatarUrl() }.getOrNull()
        AccountInfo(
            uid = uid,
            login = acc.login.orEmpty(),
            displayName = acc.displayName?.takeIf { it.isNotBlank() }
                ?: acc.fullName?.takeIf { it.isNotBlank() }
                ?: acc.login.orEmpty(),
            hasPlus = dto.plus?.hasPlus == true,
            avatarUrl = passportAvatar,
        )
    }

    suspend fun getLikedTrackShortItems(uid: Long): List<ShortTrackDto> = withContext(Dispatchers.IO) {
        val dto = getJson<LikesTracksEnvelopeDto>("/users/$uid/likes/tracks")
        dto.library?.tracks.orEmpty()
    }

    suspend fun getLikedTrackShortIds(uid: Long): List<String> =
        getLikedTrackShortItems(uid).map { short ->
            if (!short.albumId.isNullOrBlank()) "${short.id}:${short.albumId}" else short.id
        }

    suspend fun getDislikedTrackIds(uid: Long): Set<String> = withContext(Dispatchers.IO) {
        val dto = getJson<LikesTracksEnvelopeDto>("/users/$uid/dislikes/tracks")
        dto.library?.tracks.orEmpty().map { it.id }.toSet()
    }

    suspend fun getTracksByIds(ids: List<String>): List<Track> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyList()
        val lookup = fetchTracksLookup(ids)
        ids.mapNotNull { raw ->
            val clean = raw.trim()
            lookup[clean] ?: lookup[clean.substringBefore(":")]
        }
    }

    private suspend fun fetchTracksLookup(ids: List<String>): Map<String, Track> {
        val distinctIds = ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (distinctIds.isEmpty()) return emptyMap()
        val semaphore = Semaphore(4)
        val firstPassDtos = coroutineScope {
            distinctIds.chunked(100).map { chunk ->
                async {
                    semaphore.withPermit {
                        fetchTrackDtoChunkSafe(chunk)
                    }
                }
            }.awaitAll().flatten()
        }

        val lookup = LinkedHashMap<String, Track>(firstPassDtos.size * 2)
        fun indexDtos(dtos: List<TrackDto>) {
            for (dto in dtos) {
                val track = dto.toDomain()
                lookup.putIfAbsent(dto.id, track)
                lookup.putIfAbsent(dto.id.substringBefore(":"), track)
                dto.realId?.takeIf { it.isNotBlank() }?.let { rid ->
                    lookup.putIfAbsent(rid, track)
                    lookup.putIfAbsent(rid.substringBefore(":"), track)
                }
            }
        }
        indexDtos(firstPassDtos)

        // If composite "trackId:albumId" failed to resolve due to a remapped/deleted album, retry bare trackId.
        val missingBareIds = distinctIds.mapNotNull { req ->
            if (lookup.containsKey(req) || lookup.containsKey(req.substringBefore(":"))) {
                null
            } else if (req.contains(":")) {
                req.substringBefore(":").takeIf { it.isNotBlank() }
            } else {
                null
            }
        }.distinct()

        if (missingBareIds.isNotEmpty()) {
            val retryDtos = coroutineScope {
                missingBareIds.chunked(100).map { chunk ->
                    async {
                        semaphore.withPermit {
                            fetchTrackDtoChunkSafe(chunk)
                        }
                    }
                }.awaitAll().flatten()
            }
            indexDtos(retryDtos)
        }

        return lookup
    }

    private suspend fun fetchTrackDtoChunkSafe(chunk: List<String>): List<TrackDto> {
        if (chunk.isEmpty()) return emptyList()
        val direct = try {
            val form = FormBody.Builder()
                .add("track-ids", chunk.joinToString(","))
                .add("with-positions", "false")
                .build()
            postFormJson<List<TrackDto>>("/tracks", form)
        } catch (ce: CancellationException) {
            throw ce
        } catch (apiEx: YandexApiException) {
            if (
                apiEx.statusCode == 401 ||
                apiEx.statusCode == 403 ||
                apiEx.statusCode == 429 ||
                apiEx.statusCode !in 400..499
            ) {
                throw apiEx
            }
            null
        }
        if (direct != null) return direct
        if (chunk.size == 1) return emptyList()
        val subChunkSize = when {
            chunk.size > 20 -> 20
            chunk.size > 4 -> 4
            else -> 1
        }
        return chunk.chunked(subChunkSize).flatMap { sub -> fetchTrackDtoChunkSafe(sub) }
    }

    suspend fun likeTrack(uid: Long, compositeId: String) = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().add("track-ids", compositeId).build()
        postFormRaw("/users/$uid/likes/tracks/add-multiple", form)
    }

    suspend fun unlikeTrack(uid: Long, trackId: String) = withContext(Dispatchers.IO) {
        val numericId = trackId.substringBefore(":")
        val form = FormBody.Builder().add("track-ids", numericId).build()
        postFormRaw("/users/$uid/likes/tracks/remove", form)
    }

    suspend fun dislikeTrack(uid: Long, compositeId: String) = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().add("track-ids", compositeId).build()
        postFormRaw("/users/$uid/dislikes/tracks/add-multiple", form)
    }

    suspend fun undislikeTrack(uid: Long, compositeId: String) = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().add("track-ids", compositeId).build()
        postFormRaw("/users/$uid/dislikes/tracks/remove", form)
    }

    suspend fun getUserPlaylists(uid: Long): List<Crate> = withContext(Dispatchers.IO) {
        val list = getJson<List<PlaylistDto>>("/users/$uid/playlists/list")
        list.map { it.toCrate(CrateType.USER_PLAYLIST) }
    }

    suspend fun getLikedPlaylists(uid: Long): List<Crate> = withContext(Dispatchers.IO) {
        val items = getJson<List<LikedPlaylistItemDto>>("/users/$uid/likes/playlists")
        items.mapNotNull { it.playlist?.toCrate(CrateType.USER_PLAYLIST) }
    }

    suspend fun getSmartPlaylists(): List<Crate> = withContext(Dispatchers.IO) {
        val fromLanding = runCatching {
            val landing = getJson<LandingDto>(
                path = "/landing3",
                query = mapOf("blocks" to "personalplaylists"),
            )
            landing.blocks
                .flatMap { it.entities }
                .mapNotNull { entity ->
                    val data = entity.data ?: return@mapNotNull null
                    val playlist = data.data ?: if (data.uid != null && data.kind != null) {
                        PlaylistDto(
                            uid = data.uid,
                            kind = data.kind,
                            playlistUuid = data.playlistUuid,
                            title = data.title.orEmpty(),
                            description = data.description,
                            trackCount = data.trackCount ?: 0,
                            cover = data.cover,
                            ogImage = data.ogImage,
                            generatedPlaylistType = data.generatedPlaylistType,
                        )
                    } else {
                        null
                    }
                    playlist?.toCrate(CrateType.SMART_PLAYLIST)
                }
        }.getOrDefault(emptyList())

        if (fromLanding.isNotEmpty()) return@withContext fromLanding

        runCatching {
            val feed = getJson<FeedDto>("/feed")
            feed.generatedPlaylists.mapNotNull { it.data?.toCrate(CrateType.SMART_PLAYLIST) }
        }.getOrDefault(emptyList())
    }

    suspend fun getPlaylistTracks(
        ownerUid: Long,
        kind: Int,
        playlistUuid: String? = null,
        ownerLogin: String? = null,
    ): Pair<Crate, List<Track>> = withContext(Dispatchers.IO) {
        val dto = fetchPlaylistDtoWithFallbacks(
            ownerUid = ownerUid,
            kind = kind,
            playlistUuid = playlistUuid,
            ownerLogin = ownerLogin,
        )
        val crate = dto.toCrate(
            if (dto.generatedPlaylistType != null) CrateType.SMART_PLAYLIST else CrateType.USER_PLAYLIST,
        )
        val missingQueryIds = dto.tracks.mapNotNull { item ->
            if (item.track != null) {
                null
            } else {
                val tid = item.resolvedTrackId ?: return@mapNotNull null
                val albId = item.resolvedAlbumId
                if (!tid.contains(":") && albId != null) "$tid:$albId" else tid
            }
        }
        val lookup = if (missingQueryIds.isNotEmpty()) fetchTracksLookup(missingQueryIds) else emptyMap()
        val combined = dto.tracks.mapNotNull { item ->
            val embedded = item.track?.toDomain(playCount = item.playCount)
            if (embedded != null) {
                embedded
            } else {
                val tid = item.resolvedTrackId ?: return@mapNotNull null
                val resolved = lookup[tid] ?: lookup[tid.substringBefore(":")]
                resolved?.copy(
                    playCount = item.playCount,
                    albumId = resolved.albumId ?: item.resolvedAlbumId,
                )
            }
        }
        val updatedCrate = crate.copy(trackCount = maxOf(crate.trackCount, combined.size))
        updatedCrate to combined
    }

    private suspend fun fetchPlaylistDtoWithFallbacks(
        ownerUid: Long,
        kind: Int,
        playlistUuid: String?,
        ownerLogin: String? = null,
    ): PlaylistDto {
        var lastError: Throwable? = null
        var bestCandidate: PlaylistDto? = null

        suspend fun tryEndpoint(block: suspend () -> PlaylistDto?): PlaylistDto? {
            val res = try {
                block()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (lastError == null) lastError = t
                null
            } ?: return null
            if (bestCandidate == null || res.tracks.size > bestCandidate!!.tracks.size) {
                bestCandidate = res
            }
            if (res.tracks.isNotEmpty() && (res.trackCount <= 0 || res.tracks.size >= res.trackCount)) {
                return res
            }
            if (res.trackCount <= 0 && res.tracks.isEmpty()) {
                return res
            }
            return null
        }

        val ownerRef = ownerLogin?.trim()?.takeIf { it.isNotEmpty() && SAFE_PATH_SEGMENT.matches(it) }
            ?: ownerUid.takeIf { it > 0L }?.toString()
        if (ownerRef != null && kind > 0) {
            val playlistUrl = normalizedBaseUrl.toHttpUrl().newBuilder()
                .addPathSegment("users")
                .addPathSegment(ownerRef)
                .addPathSegment("playlists")
                .addPathSegment(kind.toString())
            tryEndpoint {
                getJsonByUrl<PlaylistDto>(
                    playlistUrl.build().newBuilder().addQueryParameter("rich-tracks", "true").build(),
                )
            }?.let { return it }

            // Some large / legacy / UGC-containing playlists reject rich-tracks=true on the backend;
            // retry without rich-tracks and hydrate track stubs via POST /tracks.
            tryEndpoint {
                getJsonByUrl<PlaylistDto>(
                    playlistUrl.build().newBuilder().addQueryParameter("rich-tracks", "false").build(),
                )
            }?.let { return it }

            tryEndpoint {
                val listUrl = normalizedBaseUrl.toHttpUrl().newBuilder()
                    .addPathSegment("users")
                    .addPathSegment(ownerRef)
                    .addPathSegment("playlists")
                    .addQueryParameter("kinds", kind.toString())
                    .addQueryParameter("rich-tracks", "true")
                    .build()
                getJsonByUrl<List<PlaylistDto>>(listUrl).firstOrNull()
            }?.let { return it }
        }

        val cleanUuid = playlistUuid?.trim()?.takeIf { it.isNotEmpty() && SAFE_PATH_SEGMENT.matches(it) }
        if (cleanUuid != null) {
            tryEndpoint {
                val uuidUrl = normalizedBaseUrl.toHttpUrl().newBuilder()
                    .addPathSegment("playlist")
                    .addPathSegment(cleanUuid)
                    .build()
                getJsonByUrl<PlaylistDto>(uuidUrl)
            }?.let { return it }
        }

        return bestCandidate ?: throw (lastError ?: YandexApiException(404, "Не удалось загрузить плейлист"))
    }

    suspend fun resolveExternalRedirectUrl(url: String): String? = withContext(Dispatchers.IO) {
        var currentUrl = runCatching { url.toHttpUrl() }.getOrNull() ?: return@withContext null
        if (currentUrl.scheme != "https" && currentUrl.scheme != "http") return@withContext null
        if (currentUrl.scheme == "http" && isAllowedRedirectHost(currentUrl.host)) {
            currentUrl = currentUrl.newBuilder().scheme("https").build()
        }
        repeat(6) {
            if (!isAllowedRedirectHost(currentUrl.host)) return@withContext null
            val req = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .get()
                .build()
            redirectClient.newCall(req).await().use { resp ->
                if (resp.code in 300..399) {
                    val location = resp.header("Location")?.trim() ?: return@withContext null
                    val nextUrl = runCatching { currentUrl.resolve(location) }.getOrNull() ?: return@withContext null
                    if (nextUrl.scheme != "https" && nextUrl.scheme != "http") return@withContext null
                    val upgraded = if (nextUrl.scheme == "http" && isAllowedRedirectHost(nextUrl.host)) {
                        nextUrl.newBuilder().scheme("https").build()
                    } else {
                        nextUrl
                    }
                    if (!isAllowedRedirectHost(upgraded.host)) return@withContext null
                    val nextStr = upgraded.toString()
                    val parsedNext = YandexMusicLinkParser.parse(nextStr)
                    if (parsedNext != null && parsedNext !is YandexMusicDeepLink.DeferredRedirect) {
                        return@withContext nextStr
                    }
                    currentUrl = upgraded
                } else {
                    val finalUrl = resp.request.url.toString()
                    val parsedFinal = YandexMusicLinkParser.parse(finalUrl)
                    if (finalUrl != url && parsedFinal != null && parsedFinal !is YandexMusicDeepLink.DeferredRedirect) {
                        return@withContext finalUrl
                    }
                    val source = resp.body?.source()
                    val snippet = if (source != null) {
                        source.request(65_536L)
                        val len = minOf(source.buffer.size, 65_536L)
                        source.buffer.clone().readString(len, Charsets.UTF_8)
                    } else {
                        ""
                    }
                    return@withContext YandexMusicLinkParser.extractEmbeddedYandexUrl(snippet) ?: finalUrl
                }
            }
        }
        currentUrl.toString()
    }

    private fun isAllowedRedirectHost(host: String): Boolean {
        val h = host.lowercase(Locale.ROOT)
        return h == "music.onelink.me" ||
            h == "clck.ru" ||
            h == "ya.cc" ||
            h == "yandex.ru" ||
            h == "ya.ru" ||
            h.endsWith(".yandex.ru") ||
            h.endsWith(".yandex.com") ||
            h.endsWith(".yandex.by") ||
            h.endsWith(".yandex.kz") ||
            h.endsWith(".yandex.uz") ||
            h.endsWith(".ya.ru")
    }

    suspend fun createPlaylist(uid: Long, title: String): Crate = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("title", title.trim())
            .add("visibility", "private")
            .build()
        val dto = postFormJson<PlaylistDto>("/users/$uid/playlists/create", form, noRetry = true)
        dto.toCrate(CrateType.USER_PLAYLIST)
    }

    suspend fun renamePlaylist(uid: Long, kind: Int, newTitle: String): Crate = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("value", newTitle.trim())
            .build()
        val dto = postFormJson<PlaylistDto>("/users/$uid/playlists/$kind/name", form, noRetry = true)
        dto.toCrate(CrateType.USER_PLAYLIST)
    }

    suspend fun deletePlaylist(uid: Long, kind: Int): Unit = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().build()
        postFormRaw("/users/$uid/playlists/$kind/delete", form, noRetry = true)
    }

    suspend fun insertTrackToPlaylist(
        uid: Long,
        kind: Int,
        revision: Int,
        trackId: String,
        albumId: String?,
        at: Int = 0,
    ): Crate = withContext(Dispatchers.IO) {
        val diffJson = json.encodeToString(
            listOf(
                DiffInsertOp(
                    op = "insert",
                    at = at,
                    tracks = listOf(DiffTrackRef(id = trackId, albumId = albumId)),
                ),
            ),
        )
        val form = FormBody.Builder()
            .add("kind", kind.toString())
            .add("revision", revision.toString())
            .add("diff", diffJson)
            .build()
        val dto = postFormJson<PlaylistDto>("/users/$uid/playlists/$kind/change", form, noRetry = true)
        dto.toCrate(CrateType.USER_PLAYLIST)
    }

    suspend fun removeTrackFromPlaylist(
        uid: Long,
        kind: Int,
        revision: Int,
        index: Int,
    ): Crate = withContext(Dispatchers.IO) {
        val diffJson = json.encodeToString(
            listOf(DiffDeleteOp(op = "delete", from = index, to = index + 1)),
        )
        val form = FormBody.Builder()
            .add("kind", kind.toString())
            .add("revision", revision.toString())
            .add("diff", diffJson)
            .build()
        val dto = postFormJson<PlaylistDto>("/users/$uid/playlists/$kind/change", form, noRetry = true)
        dto.toCrate(CrateType.USER_PLAYLIST)
    }

    suspend fun moveTrackInPlaylist(
        uid: Long,
        kind: Int,
        revision: Int,
        trackId: String,
        albumId: String?,
        fromIndex: Int,
        toIndex: Int,
    ): Crate = withContext(Dispatchers.IO) {
        val diffJson = buildJsonArray {
            addJsonObject {
                put("op", "delete")
                put("from", fromIndex)
                put("to", fromIndex + 1)
            }
            addJsonObject {
                put("op", "insert")
                put("at", toIndex)
                putJsonArray("tracks") {
                    addJsonObject {
                        put("id", trackId)
                        if (!albumId.isNullOrBlank()) {
                            put("albumId", albumId)
                        }
                    }
                }
            }
        }.toString()
        val form = FormBody.Builder()
            .add("kind", kind.toString())
            .add("revision", revision.toString())
            .add("diff", diffJson)
            .build()
        val dto = postFormJson<PlaylistDto>("/users/$uid/playlists/$kind/change", form, noRetry = true)
        dto.toCrate(CrateType.USER_PLAYLIST)
    }

    suspend fun uploadPlaylistCover(
        uid: Long,
        kind: Int,
        imageBytes: ByteArray,
    ): Crate? = withContext(Dispatchers.IO) {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "image",
                "cover.jpg",
                imageBytes.toRequestBody("image/jpeg".toMediaType()),
            )
            .build()
        val requestBuilder = Request.Builder()
            .url(normalizedBaseUrl + "/users/$uid/playlists/$kind/cover/upload")
            .post(body)
        applyStandardHeaders(requestBuilder)
        val raw = executeRaw(requestBuilder.build())
        runCatching {
            json.decodeFromString<ApiEnvelope<PlaylistDto>>(raw).result
                ?.toCrate(CrateType.USER_PLAYLIST)
        }.getOrNull()
    }

    suspend fun getLikedAlbums(uid: Long): List<Crate> = withContext(Dispatchers.IO) {
        val items = getJson<List<LikedAlbumItemDto>>(
            path = "/users/$uid/likes/albums",
            query = mapOf("rich" to "true"),
        )
        items.mapNotNull { it.album?.toCrate(isLiked = true) }
    }

    suspend fun getAlbumWithTracks(albumId: Long): Pair<Crate, List<Track>> = withContext(Dispatchers.IO) {
        val album = getJson<AlbumDto>("/albums/$albumId/with-tracks")
        val albumYear = album.year ?: album.releaseDate?.take(4)?.toIntOrNull()
        val bestSet = album.bests.toSet()
        val tracks = album.volumes.flatten().map { t ->
            val isPop = t.id.toLongOrNull()?.let { it in bestSet } == true
            t.toDomain(isPopularOverride = isPop, albumYearOverride = albumYear)
        }
        val crate = album.toCrate().let { c ->
            if (c.trackCount <= 0 && tracks.isNotEmpty()) c.copy(trackCount = tracks.size) else c
        }
        crate to tracks
    }

    suspend fun getAlbumTracks(albumId: Long): List<Track> = getAlbumWithTracks(albumId).second

    suspend fun likeAlbum(uid: Long, albumId: Long) = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().add("album-ids", albumId.toString()).build()
        postFormRaw("/users/$uid/likes/albums/add-multiple", form)
    }

    suspend fun unlikeAlbum(uid: Long, albumId: Long) = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().add("album-ids", albumId.toString()).build()
        postFormRaw("/users/$uid/likes/albums/remove", form)
    }

    suspend fun getLikedArtists(uid: Long): List<Crate> = withContext(Dispatchers.IO) {
        val root = getJson<JsonElement>(
            path = "/users/$uid/likes/artists",
            query = mapOf("rich" to "true"),
        )
        extractLikedArtistCrates(root)
    }

    suspend fun likeArtist(uid: Long, artistId: Long) = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().add("artist-ids", artistId.toString()).build()
        postFormRaw("/users/$uid/likes/artists/add-multiple", form)
    }

    suspend fun unlikeArtist(uid: Long, artistId: Long) = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().add("artist-ids", artistId.toString()).build()
        postFormRaw("/users/$uid/likes/artists/remove", form)
    }

    suspend fun getDislikedArtistIds(uid: Long): Set<Long> = withContext(Dispatchers.IO) {
        val root = getJson<JsonElement>("/users/$uid/dislikes/artists")
        extractArtistIds(root)
    }

    suspend fun dislikeArtist(uid: Long, artistId: Long) = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().add("artist-ids", artistId.toString()).build()
        postFormRaw("/users/$uid/dislikes/artists/add-multiple", form)
    }

    suspend fun undislikeArtist(uid: Long, artistId: Long) = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().add("artist-ids", artistId.toString()).build()
        postFormRaw("/users/$uid/dislikes/artists/remove", form)
    }

    private fun extractArtistArray(root: JsonElement): JsonArray = when (root) {
        is JsonArray -> root
        is JsonObject -> {
            (root["artists"] as? JsonArray)
                ?: ((root["library"] as? JsonObject)?.get("artists") as? JsonArray)
                ?: JsonArray(emptyList())
        }
        else -> JsonArray(emptyList())
    }

    private fun extractLikedArtistCrates(root: JsonElement): List<Crate> {
        val arr = extractArtistArray(root)
        val out = ArrayList<Crate>(arr.size)
        val seenIds = HashSet<Long>()
        for (el in arr) {
            val crate: Crate? = when (el) {
                is JsonPrimitive -> el.longOrNull?.takeIf { it > 0L }?.let { id ->
                    Crate(
                        id = "art_$id",
                        type = CrateType.ARTIST,
                        title = "Исполнитель",
                        subtitle = "Исполнитель",
                        ownerUid = id,
                        seeds = listOf("artist:$id"),
                        isLiked = true,
                    )
                }
                is JsonObject -> {
                    val artistEl = (el["artist"] as? JsonObject) ?: el
                    val dto = runCatching { json.decodeFromJsonElement<ArtistDto>(artistEl) }.getOrNull()
                    val resolvedId = dto?.id ?: (el["id"] as? JsonPrimitive)?.longOrNull
                    if (resolvedId != null && resolvedId > 0L) {
                        (dto?.copy(id = resolvedId)?.toCrate() ?: Crate(
                            id = "art_$resolvedId",
                            type = CrateType.ARTIST,
                            title = "Исполнитель",
                            subtitle = "Исполнитель",
                            ownerUid = resolvedId,
                            seeds = listOf("artist:$resolvedId"),
                        )).copy(isLiked = true)
                    } else {
                        null
                    }
                }
                else -> null
            }
            val ownerId = crate?.ownerUid
            if (crate != null && ownerId != null && ownerId > 0L && seenIds.add(ownerId)) {
                out += crate
            }
        }
        return out
    }

    private fun extractArtistIds(root: JsonElement): Set<Long> {
        val arr = extractArtistArray(root)
        val out = LinkedHashSet<Long>()
        for (el in arr) {
            when (el) {
                is JsonPrimitive -> el.longOrNull?.takeIf { it > 0L }?.let(out::add)
                is JsonObject -> {
                    val direct = (el["id"] as? JsonPrimitive)?.longOrNull
                    val nested = ((el["artist"] as? JsonObject)?.get("id") as? JsonPrimitive)?.longOrNull
                    (direct ?: nested)?.takeIf { it > 0L }?.let(out::add)
                }
                else -> Unit
            }
        }
        return out
    }

    suspend fun getListeningHistoryWithCounts(
        fullModelsCount: Int = 50,
    ): Pair<List<Track>, Map<String, Int>> {
        val detailed = getListeningHistoryDetailed(fullModelsCount)
        return detailed.first to detailed.second
    }

    suspend fun getListeningHistoryDetailed(
        fullModelsCount: Int = 50,
    ): Triple<List<Track>, Map<String, Int>, List<DatedPlayRecord>> = withContext(Dispatchers.IO) {
        val dto = getJson<MusicHistoryDto>(
            path = "/music-history",
            query = mapOf("fullModelsCount" to fullModelsCount.toString()),
        )
        val windowCutoff = LocalDate.now().minusDays(90)
        val nowMs = System.currentTimeMillis()
        val embeddedById = LinkedHashMap<String, Track>()
        val orderedIds = ArrayList<String>()
        val queuedIds = HashSet<String>()
        val missingIds = ArrayList<String>()
        val countsById = HashMap<String, Int>()
        val rawEvents = ArrayList<Pair<String, Long>>()

        for (tab in dto.historyTabs) {
            val tabDate = tab.date?.take(10)?.let { raw -> runCatching { LocalDate.parse(raw) }.getOrNull() }
            val inWindow = tabDate == null || !tabDate.isBefore(windowCutoff)
            val eventMs = tabDate?.atTime(12, 0)?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                ?: nowMs
            val tabItems = tab.items
                .flatMap { it.tracks }
                .filter { it.type == null || it.type == "track" }

            for (item in tabItems) {
                val fullTrack = item.data?.fullModel?.toDomain()
                if (fullTrack != null) {
                    if (inWindow) countsById[fullTrack.id] = (countsById[fullTrack.id] ?: 0) + 1
                    rawEvents += fullTrack.id to eventMs
                    if (queuedIds.add(fullTrack.id)) {
                        embeddedById[fullTrack.id] = fullTrack
                        orderedIds += fullTrack.id
                    } else {
                        embeddedById.putIfAbsent(fullTrack.id, fullTrack)
                    }
                } else {
                    val idObj = item.data?.itemId
                    val tid = idObj?.trackId?.takeIf { it.isNotBlank() } ?: continue
                    val numericId = tid.substringBefore(":")
                    if (inWindow) countsById[numericId] = (countsById[numericId] ?: 0) + 1
                    rawEvents += numericId to eventMs
                    if (!embeddedById.containsKey(numericId) && queuedIds.add(numericId)) {
                        orderedIds += numericId
                        val reqId = if (!idObj.albumId.isNullOrBlank()) "$numericId:${idObj.albumId}" else numericId
                        missingIds += reqId
                    }
                }
            }
        }

        if (missingIds.isNotEmpty()) {
            val fetched = runCatching { getTracksByIds(missingIds.take(500)) }.getOrDefault(emptyList())
            fetched.forEach { embeddedById[it.id] = it }
        }

        val seen = HashSet<String>()
        val ordered = orderedIds.mapNotNull { id ->
            val t = embeddedById[id]
            if (t != null && seen.add(t.id)) t else null
        }
        val datedRecords = rawEvents.map { (tid, ts) ->
            val t = embeddedById[tid]
            DatedPlayRecord(
                trackId = tid,
                artists = t?.artistRefs.orEmpty(),
                coverUri = t?.coverUri,
                playedAtMs = ts,
            )
        }
        Triple(ordered, countsById, datedRecords)
    }

    suspend fun getListeningHistory(fullModelsCount: Int = 50): List<Track> =
        getListeningHistoryWithCounts(fullModelsCount).first

    suspend fun getArtistTracks(artistId: Long): List<Track> = getArtistTracksPage(artistId, page = 0, pageSize = 50)

    suspend fun getArtistTracksPage(artistId: Long, page: Int, pageSize: Int = 50): List<Track> =
        withContext(Dispatchers.IO) {
            val dto = getJson<ArtistTracksDto>(
                path = "/artists/$artistId/tracks",
                query = mapOf(
                    "page" to page.toString(),
                    "page-size" to pageSize.toString(),
                    "language" to currentLanguage(),
                ),
            )
            val mapped = dto.tracks.map { it.toDomain() }
            mapped.filter { it.available }.ifEmpty { mapped }
        }

    suspend fun getArtistBriefInfo(artistId: Long): ArtistPageData = withContext(Dispatchers.IO) {
        coroutineScope {
            val lang = currentLanguage()
            val briefDeferred = async {
                getJson<ArtistBriefInfoDto>(
                    path = "/artists/$artistId/brief-info",
                    query = mapOf("language" to lang),
                )
            }
            val directDeferred = async {
                try {
                    getJson<ArtistDirectAlbumsDto>(
                        path = "/artists/$artistId/direct-albums",
                        query = mapOf("page" to "0", "page-size" to "100", "sort-by" to "year", "language" to lang),
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
            }
            val dto = briefDeferred.await()
            val directAlbums = directDeferred.await()
            val resolvedArtistId = dto.artist?.id ?: artistId
            // Yandex `brief-info` omits or truncates singles; merge `direct-albums` while still
            // excluding `alsoAlbums` ("Appears on") and uncredited compilations.
            val officialAlbums = (directAlbums?.albums.orEmpty() + dto.albums)
                .distinctBy { it.id }
                .filter { alb ->
                    !alb.type.equals("compilation", ignoreCase = true) ||
                        alb.artists.any { it.id == resolvedArtistId }
                }
                .map { it.toCrate() }
                .sortedWith(::compareAlbumsNewestFirst)
            val popularMapped = dto.popularTracks.map { it.toDomain() }
            ArtistPageData(
                artistId = resolvedArtistId,
                name = dto.artist?.name?.takeIf { it.isNotBlank() } ?: "Исполнитель",
                coverUri = dto.artist?.resolvedAvatarUri(),
                popularTracks = popularMapped.filter { it.available }.ifEmpty { popularMapped },
                albums = officialAlbums,
                similarArtists = dto.similarArtists.map { it.toCrate() },
            )
        }
    }

    suspend fun getArtistAvatarOnly(artistId: Long): Pair<String, String>? = withContext(Dispatchers.IO) {
        if (artistId <= 0L) return@withContext null
        val dto = getJson<ArtistBriefInfoDto>(
            path = "/artists/$artistId/brief-info",
            query = mapOf("language" to currentLanguage()),
        )
        val avatar = dto.artist?.resolvedAvatarUri() ?: return@withContext null
        val name = dto.artist?.name?.takeIf { it.isNotBlank() } ?: "Исполнитель"
        name to avatar
    }

    /**
     * Fetches real artist profile avatars (never album/track covers) from each artist page endpoint.
     */
    suspend fun getArtistAvatars(artistIds: Collection<Long>): Map<Long, Pair<String, String>> =
        withContext(Dispatchers.IO) {
            val ids = artistIds.filter { it > 0L }.distinct()
            if (ids.isEmpty()) return@withContext emptyMap()
            val semaphore = Semaphore(6)
            coroutineScope {
                ids.map { aid ->
                    async {
                        semaphore.withPermit {
                            try {
                                val dto = getJson<ArtistBriefInfoDto>("/artists/$aid/brief-info")
                                val avatar = dto.artist?.resolvedAvatarUri() ?: return@withPermit null
                                val name = dto.artist?.name?.takeIf { it.isNotBlank() } ?: "Исполнитель"
                                aid to (name to avatar)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (_: Throwable) {
                                null
                            }
                        }
                    }
                }.awaitAll().filterNotNull().toMap()
            }
        }

    suspend fun startRotorSession(
        seeds: List<String>,
        queue: List<String> = emptyList(),
    ): RotorBatch = withContext(Dispatchers.IO) {
        val body = json.encodeToString(
            RotorSessionNewRequest(
                seeds = seeds.ifEmpty { listOf("user:onyourwave") },
                queue = queue,
                includeTracksInResponse = true,
                interactive = true,
            ),
        )
        val dto = postJsonBody<RotorSessionDto>("/rotor/session/new", body)
        val sid = dto.radioSessionId
            ?: throw YandexApiException(500, "Сервер не вернул ID сессии Моей волны")
        RotorBatch(
            sessionId = sid,
            batchId = dto.batchId,
            tracks = dto.sequence.mapNotNull { seq ->
                seq.track?.toDomain()?.let { track ->
                    if (seq.liked && !track.isLiked) track.copy(isLiked = true) else track
                }
            },
            terminated = dto.terminated,
        )
    }

    suspend fun getRotorSessionTracks(
        sessionId: String,
        queue: List<String>,
    ): RotorBatch = withContext(Dispatchers.IO) {
        val cleanSid = validatePathSegment(sessionId, "sessionId")
        val body = json.encodeToString(RotorSessionTracksRequest(queue = queue))
        val url = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("rotor")
            .addPathSegment("session")
            .addPathSegment(cleanSid)
            .addPathSegment("tracks")
            .build()
        val reqBuilder = Request.Builder()
            .url(url)
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
        applyStandardHeaders(reqBuilder)
        val dto = executeAndDecode<RotorSessionTracksDto>(reqBuilder.build())
        RotorBatch(
            sessionId = cleanSid,
            batchId = dto.batchId,
            tracks = dto.sequence.mapNotNull { seq ->
                seq.track?.toDomain()?.let { track ->
                    if (seq.liked && !track.isLiked) track.copy(isLiked = true) else track
                }
            },
            terminated = dto.terminated,
            unknownSession = dto.unknownSession,
        )
    }

    suspend fun sendRotorFeedback(
        sessionId: String,
        type: String,
        trackCompositeId: String? = null,
        totalPlayedSeconds: Double? = null,
        batchId: String? = null,
        from: String = "radio-mobile-user-onyourwave",
    ) = withContext(Dispatchers.IO) {
        val payload = RotorFeedbackRequest(
            event = RotorEventDto(
                type = type,
                timestamp = Instant.now().toString(),
                trackId = trackCompositeId,
                totalPlayedSeconds = totalPlayedSeconds,
            ),
            batchId = batchId,
            from = from,
        )
        runCatching {
            val cleanSid = validatePathSegment(sessionId, "sessionId")
            val url = normalizedBaseUrl.toHttpUrl().newBuilder()
                .addPathSegment("rotor")
                .addPathSegment("session")
                .addPathSegment(cleanSid)
                .addPathSegment("feedback")
                .build()
            val reqBuilder = Request.Builder()
                .url(url)
                .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            applyStandardHeaders(reqBuilder)
            executeRaw(reqBuilder.build())
        }
    }

    suspend fun resolveStreamSource(
        trackId: String,
        quality: AudioQuality,
    ): StreamSource = withContext(Dispatchers.IO) {
        val numericId = trackId.substringBefore(":")
        val signed = YandexSigner.signFileInfo(
            trackId = numericId,
            quality = quality.apiValue,
            codecs = quality.codecs,
            transport = "raw",
        )
        val fileInfoAttempt = runCatching {
            val dto = getJson<FileInfoResultDto>(
                path = "/get-file-info",
                query = mapOf(
                    "ts" to signed.timestampSec.toString(),
                    "trackId" to numericId,
                    "quality" to quality.apiValue,
                    "codecs" to quality.codecs.joinToString(","),
                    "transports" to "raw",
                    "sign" to signed.sign,
                ),
                extraHeaders = mapOf("X-Yandex-Music-Client" to YandexSigner.DESKTOP_CLIENT),
            )
            val info = dto.downloadInfo
            val url = info?.url?.takeIf { it.isNotBlank() } ?: info?.urls?.firstOrNull()
            if (info != null && !url.isNullOrBlank() && info.transport != "encraw") {
                StreamSource(
                    url = url,
                    codec = info.codec ?: quality.apiValue,
                    bitrate = info.bitrate,
                    quality = info.quality ?: quality.apiValue,
                )
            } else {
                null
            }
        }.getOrNull()

        if (fileInfoAttempt != null) return@withContext fileInfoAttempt

        // Fallback to standard /tracks/{id}/download-info XML signing (always raw AAC/MP3).
        val infoUrl = normalizedBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("tracks")
            .addPathSegment(numericId)
            .addPathSegment("download-info")
            .build()
        val infos = getJsonByUrl<List<LegacyDownloadInfoDto>>(infoUrl)
        val selected = infos
            .filter { !it.preview }
            .sortedWith(
                compareByDescending<LegacyDownloadInfoDto> {
                    when (quality) {
                        AudioQuality.LOSSLESS, AudioQuality.HIGH -> it.bitrateInKbps
                        AudioQuality.NORMAL -> -it.bitrateInKbps
                    }
                },
            )
            .firstOrNull()
            ?: infos.firstOrNull()
            ?: throw YandexApiException(404, "Нет доступных аудиопотоков для трека $trackId")

        val xmlText = try {
            fetchTextAbsolute(selected.downloadInfoUrl, authenticated = false)
        } catch (e: YandexApiException) {
            if (e.statusCode == 401 || e.statusCode == 403) {
                fetchTextAbsolute(selected.downloadInfoUrl, authenticated = true)
            } else {
                throw e
            }
        }
        val (host, path, ts, s) = parseDownloadInfoXml(xmlText)
        val directUrl = YandexSigner.signLegacyDownloadUrl(host, path, ts, s)
        StreamSource(
            url = directUrl,
            codec = selected.codec,
            bitrate = selected.bitrateInKbps,
            quality = if (selected.bitrateInKbps >= 256) "hq" else "nq",
        )
    }

    suspend fun getTrackLyrics(trackId: String): LyricsResult = withContext(Dispatchers.IO) {
        val numericId = trackId.substringBefore(":")
        val lrcResult = fetchLyricsFormat(numericId, "LRC")
        if (lrcResult != null) {
            val raw = fetchTextAbsolute(lrcResult.downloadUrl, authenticated = false)
            val lines = LrcParser.parse(raw)
            if (lines.isNotEmpty()) return@withContext LyricsResult.Synced(lines)
            if (raw.isNotBlank()) return@withContext LyricsResult.Plain(raw)
        }

        val plainResult = fetchLyricsFormat(numericId, "TEXT")
        if (plainResult != null) {
            val raw = fetchTextAbsolute(plainResult.downloadUrl, authenticated = false)
            if (raw.isNotBlank()) return@withContext LyricsResult.Plain(raw)
        }
        LyricsResult.Unavailable
    }

    private suspend fun fetchLyricsFormat(trackId: String, format: String): TrackLyricsDto? {
        val signed = YandexSigner.signLyrics(trackId)
        return runCatching {
            val url = normalizedBaseUrl.toHttpUrl().newBuilder()
                .addPathSegment("tracks")
                .addPathSegment(trackId)
                .addPathSegment("lyrics")
                .addQueryParameter("format", format)
                .addQueryParameter("timeStamp", signed.timestampSec.toString())
                .addQueryParameter("sign", signed.sign)
                .build()
            getJsonByUrl<TrackLyricsDto>(url)
        }.getOrNull()
    }

    suspend fun search(queryText: String, type: String = "all"): GlobalSearchResults =
        withContext(Dispatchers.IO) {
            val dto = getJson<SearchResultDto>(
                path = "/search",
                query = mapOf(
                    "text" to queryText,
                    "page" to "0",
                    "type" to type,
                    "nocorrect" to "false",
                ),
            )
            GlobalSearchResults(
                tracks = dto.tracks?.results.orEmpty().map { it.toDomain() },
                albums = dto.albums?.results.orEmpty().map { it.toCrate() },
                artists = dto.artists?.results.orEmpty().map { it.toCrate() },
                playlists = dto.playlists?.results.orEmpty().map { it.toCrate(CrateType.USER_PLAYLIST) },
            )
        }

    suspend fun reportPlaysBatch(
        track: Track,
        uid: Long,
        totalPlayedSeconds: Double,
        endPositionSeconds: Double,
        playId: String = UUID.randomUUID().toString(),
        from: String = "mobile-home",
        playlistId: String? = null,
        fromCache: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val nowIso = nowIsoMillis()
            val payload = PlayBatchRequest(
                plays = listOf(
                    PlayBatchItemDto(
                        playId = playId,
                        trackId = track.id,
                        albumId = track.albumId?.takeIf { it.isNotBlank() },
                        playlistId = playlistId?.takeIf { it.isNotBlank() },
                        from = from,
                        fromCache = fromCache,
                        uid = uid,
                        timestamp = nowIso,
                        trackLengthSeconds = (track.durationMs / 1000.0).coerceAtLeast(0.0),
                        totalPlayedSeconds = totalPlayedSeconds.coerceAtLeast(0.0),
                        endPositionSeconds = endPositionSeconds.coerceAtLeast(0.0),
                    ),
                ),
            )
            val url = (normalizedBaseUrl + "/plays").toHttpUrl().newBuilder()
                .addQueryParameter("clientNow", nowIso)
                .build()
            val reqBuilder = Request.Builder()
                .url(url)
                .post(playsJson.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
            applyStandardHeaders(reqBuilder, mapOf("X-Yandex-Music-Device" to DEVICE_HEADER))
            executeRaw(reqBuilder.build())
        }
    }

    suspend fun reportPlayAudio(
        track: Track,
        uid: Long,
        totalPlayedSeconds: Double,
        endPositionSeconds: Double,
        playId: String = UUID.randomUUID().toString(),
        from: String = "mobile-home",
        playlistId: String? = null,
        fromCache: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        reportPlaysBatch(
            track = track,
            uid = uid,
            totalPlayedSeconds = totalPlayedSeconds,
            endPositionSeconds = endPositionSeconds,
            playId = playId,
            from = from,
            playlistId = playlistId,
            fromCache = fromCache,
        )
        runCatching {
            val nowIso = nowIsoMillis()
            val playedStr = String.format(Locale.US, "%.1f", totalPlayedSeconds.coerceAtLeast(0.0))
            val endStr = String.format(Locale.US, "%.1f", endPositionSeconds.coerceAtLeast(0.0))
            val builder = FormBody.Builder()
                .add("track-id", track.id)
                .add("from", from)
                .add("from-cache", fromCache.toString())
                .add("play-id", playId)
                .add("uid", uid.toString())
                .add("timestamp", nowIso)
                .add("client-now", nowIso)
                .add("track-length-seconds", (track.durationMs / 1000L).toString())
                .add("total-played-seconds", playedStr)
                .add("end-position-seconds", endStr)
            if (!track.albumId.isNullOrBlank()) {
                builder.add("album-id", track.albumId)
            }
            if (!playlistId.isNullOrBlank()) {
                builder.add("playlist-id", playlistId)
            }
            postFormRaw("/play-audio", builder.build(), mapOf("X-Yandex-Music-Device" to DEVICE_HEADER))
        }
    }

    suspend fun syncQueue(
        crate: Crate,
        tracks: List<Track>,
        currentIndex: Int,
    ): String? = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext null
        runCatching {
            val contextType = when (crate.type) {
                CrateType.ALBUM -> "album"
                CrateType.ARTIST -> "artist"
                CrateType.MY_WAVE, CrateType.CUSTOM_WAVE -> "radio"
                else -> "playlist"
            }
            val (windowedTracks, mappedIndex) = com.platter.music.playback.RoomSyncRules.windowRoomQueue(
                tracks,
                currentIndex,
                maxSize = 100,
            )
            if (windowedTracks.isEmpty()) return@withContext null
            val payload = QueueCreateRequest(
                context = QueueContextDto(
                    type = contextType,
                    id = crate.id,
                    description = crate.title,
                ),
                tracks = windowedTracks.map {
                    QueueTrackRefDto(trackId = it.id, albumId = it.albumId)
                },
                currentIndex = mappedIndex.coerceIn(0, windowedTracks.lastIndex),
            )
            postJsonBody<QueueCreateResultDto>(
                path = "/queues",
                bodyJson = json.encodeToString(payload),
                extraHeaders = mapOf("X-Yandex-Music-Device" to DEVICE_HEADER),
            ).id
        }.getOrNull()
    }

    suspend fun updateQueuePosition(queueId: String, currentIndex: Int) = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQueueId = validatePathSegment(queueId, "queueId")
            val url = normalizedBaseUrl.toHttpUrl().newBuilder()
                .addPathSegment("queues")
                .addPathSegment(cleanQueueId)
                .addPathSegment("update-position")
                .addQueryParameter("currentIndex", currentIndex.coerceAtLeast(0).toString())
                .addQueryParameter("isInteractive", "true")
                .build()
            val requestBuilder = Request.Builder()
                .url(url)
                .post(ByteArray(0).toRequestBody(null))
            applyStandardHeaders(requestBuilder, mapOf("X-Yandex-Music-Device" to DEVICE_HEADER))
            executeRaw(requestBuilder.build())
        }
    }

    suspend fun getLatestCloudQueue(): Triple<String, Int, List<String>>? = withContext(Dispatchers.IO) {
        runCatching {
            val listDto = getJson<QueuesListDto>(
                path = "/queues",
                extraHeaders = mapOf("X-Yandex-Music-Device" to DEVICE_HEADER),
            )
            val latestId = listDto.queues.firstOrNull { !it.id.isNullOrBlank() }?.id ?: return@runCatching null
            val detail = getJson<QueueDetailDto>(
                path = "/queues/$latestId",
                extraHeaders = mapOf("X-Yandex-Music-Device" to DEVICE_HEADER),
            )
            val ids = detail.tracks.mapNotNull { t ->
                t.trackId.takeIf { it.isNotBlank() }?.let { tid ->
                    if (!t.albumId.isNullOrBlank()) "$tid:${t.albumId}" else tid
                }
            }
            if (ids.isEmpty()) return@runCatching null
            val title = detail.context?.description?.takeIf { it.isNotBlank() } ?: "Яндекс Музыка"
            val idx = (detail.currentIndex ?: 0).coerceIn(0, ids.lastIndex)
            Triple(title, idx, ids)
        }.getOrNull()
    }

    private suspend inline fun <reified T> getJson(
        path: String,
        query: Map<String, String> = emptyMap(),
        extraHeaders: Map<String, String> = emptyMap(),
    ): T {
        val urlBuilder = (normalizedBaseUrl + path).toHttpUrl().newBuilder()
        query.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        return getJsonByUrl(urlBuilder.build(), extraHeaders)
    }

    private suspend inline fun <reified T> getJsonByUrl(
        url: okhttp3.HttpUrl,
        extraHeaders: Map<String, String> = emptyMap(),
    ): T {
        val requestBuilder = Request.Builder().url(url).get()
        applyStandardHeaders(requestBuilder, extraHeaders)
        return executeAndDecode(requestBuilder.build())
    }

    private suspend inline fun <reified T> postFormJson(
        path: String,
        form: FormBody,
        extraHeaders: Map<String, String> = emptyMap(),
        noRetry: Boolean = false,
    ): T {
        val requestBuilder = Request.Builder()
            .url(normalizedBaseUrl + path)
            .post(form)
        applyStandardHeaders(requestBuilder, extraHeaders)
        return executeAndDecode(requestBuilder.build(), noRetry = noRetry)
    }

    private suspend fun postFormRaw(
        path: String,
        form: FormBody,
        extraHeaders: Map<String, String> = emptyMap(),
        noRetry: Boolean = false,
    ) {
        val requestBuilder = Request.Builder()
            .url(normalizedBaseUrl + path)
            .post(form)
        applyStandardHeaders(requestBuilder, extraHeaders)
        executeRaw(requestBuilder.build(), noRetry = noRetry)
    }

    private suspend inline fun <reified T> postJsonBody(
        path: String,
        bodyJson: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ): T {
        val requestBuilder = Request.Builder()
            .url(normalizedBaseUrl + path)
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
        applyStandardHeaders(requestBuilder, extraHeaders)
        return executeAndDecode(requestBuilder.build())
    }

    private suspend fun fetchTextAbsolute(url: String, authenticated: Boolean): String {
        val builder = Request.Builder().url(url).get()
        if (authenticated) {
            applyStandardHeaders(builder)
        }
        httpClient.newCall(builder.build()).await().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw YandexApiException(response.code, "HTTP ${response.code}: $body")
            }
            return body
        }
    }

    private fun applyStandardHeaders(
        builder: Request.Builder,
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val token = tokenProvider()
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "OAuth $token")
        }
        builder.header("Accept-Language", currentLanguage())
        builder.header("X-Yandex-Music-Client", YandexSigner.ANDROID_CLIENT)
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
    }

    private suspend fun executeRaw(request: Request, noRetry: Boolean = false): String {
        val clientToUse = if (noRetry) mutationClient else httpClient
        clientToUse.newCall(request).await().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                if (response.code == 401 && request.header("Authorization") != null) {
                    onAuthInvalidated?.invoke()
                }
                throw YandexApiException(response.code, extractErrorMessage(response.code, raw))
            }
            return raw
        }
    }

    private suspend inline fun <reified T> executeAndDecode(request: Request, noRetry: Boolean = false): T {
        val raw = executeRaw(request, noRetry = noRetry)
        val envelope = json.decodeFromString<ApiEnvelope<T>>(raw)
        if (envelope.error != null) {
            throw YandexApiException(400, envelope.error.message ?: envelope.error.name ?: "API error")
        }
        return envelope.result
            ?: throw YandexApiException(500, "Пустой ответ от сервера для ${request.url.encodedPath}")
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
                        cont.resume(response)
                    } else {
                        response.close()
                    }
                }
            },
        )
    }

    private fun validatePathSegment(segment: String, fieldName: String): String {
        val cleaned = segment.trim()
        require(SAFE_PATH_SEGMENT.matches(cleaned)) { "Invalid $fieldName path segment" }
        return cleaned
    }

    private fun extractErrorMessage(code: Int, raw: String): String {
        val parsed = runCatching {
            json.decodeFromString<ApiEnvelope<Unit>>(raw).error
        }.getOrNull()
        return parsed?.message ?: parsed?.name ?: "Ошибка Яндекс Музыки ($code)"
    }

    private data class DownloadXml(
        val host: String,
        val path: String,
        val ts: String,
        val s: String,
    )

    private fun parseDownloadInfoXml(xml: String): DownloadXml {
        val factory = DocumentBuilderFactory.newInstance().apply {
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            isXIncludeAware = false
            isExpandEntityReferences = false
        }
        val doc = factory
            .newDocumentBuilder()
            .parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        val root = doc.documentElement
        fun tag(name: String): String =
            root.getElementsByTagName(name).item(0)?.textContent?.trim().orEmpty()
        val host = tag("host")
        val path = tag("path")
        val ts = tag("ts")
        val s = tag("s")
        if (host.isBlank() || path.isBlank() || ts.isBlank() || s.isBlank()) {
            throw YandexApiException(502, "Неполные параметры загрузки аудиопотока")
        }
        return DownloadXml(host = host, path = path, ts = ts, s = s)
    }

    private fun TrackDto.toDomain(
        playCount: Int = 0,
        isPopularOverride: Boolean = false,
        albumYearOverride: Int? = null,
    ): Track {
        val firstAlbum = albums.firstOrNull()
        val refs = artists.mapNotNull { a ->
            val aid = a.id
            val aname = a.name?.takeIf(String::isNotBlank)
            if (aid != null && aname != null) ArtistRef(aid, aname) else null
        }
        val artistNames = artists.mapNotNull { it.name?.takeIf(String::isNotBlank) }
            .joinToString(", ")
            .ifBlank { "Неизвестный исполнитель" }
        val isUgc = trackSource.equals("OWN", ignoreCase = true) ||
            trackSource.equals("UGC", ignoreCase = true) ||
            !filename.isNullOrBlank()
        val resolvedId = id.ifBlank { realId.orEmpty() }
        val fallbackTitle = filename
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }
            ?: "Без названия"
        val resolvedTitle = formatTitleWithVersion(title, version, fallbackTitle)
        val inBests = resolvedId.toLongOrNull()?.let { numericId ->
            albums.any { alb -> numericId in alb.bests }
        } == true
        return Track(
            id = resolvedId,
            albumId = firstAlbum?.id?.toString(),
            title = resolvedTitle,
            artists = artistNames,
            artistRefs = refs,
            albumTitle = firstAlbum?.let { formatTitleWithVersion(it.title, it.version, "") }
                ?.takeIf { it.isNotBlank() },
            durationMs = durationMs,
            coverUri = coverUri ?: ogImage ?: firstAlbum?.coverUri,
            available = available || isUgc || availableForPremiumUsers == true,
            isPopular = isPopularOverride || best || inBests,
            playCount = playCount,
            year = firstAlbum?.year ?: firstAlbum?.releaseDate?.take(4)?.toIntOrNull() ?: albumYearOverride,
        )
    }

    private fun PlaylistDto.toCrate(defaultType: CrateType): Crate {
        val resolvedType = if (generatedPlaylistType != null) CrateType.SMART_PLAYLIST else defaultType
        val resolvedOwnerUid = uid.takeIf { it > 0L } ?: owner?.uid?.takeIf { it > 0L }
        val cover = cover?.uri ?: cover?.itemsUri?.firstOrNull() ?: ogImage
        val sub = when {
            !description.isNullOrBlank() -> description
            owner?.name?.isNotBlank() == true -> owner.name
            else -> "$trackCount треков"
        }
        val crateId = when {
            resolvedOwnerUid != null -> "pl_${resolvedOwnerUid}_$kind"
            !playlistUuid.isNullOrBlank() -> "pl_uuid_$playlistUuid"
            else -> "pl_${uid}_$kind"
        }
        val extraSeeds = listOfNotNull(
            playlistUuid?.takeIf { it.isNotBlank() }?.let { "uuid:$it" },
        )
        return Crate(
            id = crateId,
            type = resolvedType,
            title = title.ifBlank { "Плейлист" },
            subtitle = sub,
            coverUri = cover,
            trackCount = trackCount.takeIf { it > 0 } ?: tracks.size,
            ownerUid = resolvedOwnerUid ?: uid.takeIf { it > 0L },
            kind = kind,
            revision = revision,
            isPopular = likesCount >= 5_000,
            seeds = extraSeeds,
        )
    }

    private fun AlbumDto.toCrate(isLiked: Boolean = false): Crate {
        val albumId = id ?: 0L
        val artistText = artists.mapNotNull { it.name }.joinToString(", ")
        val resolvedYear = year ?: releaseDate?.take(4)?.toIntOrNull()
        val yearSuffix = resolvedYear?.let { " · $it" }.orEmpty()
        return Crate(
            id = "alb_$albumId",
            type = CrateType.ALBUM,
            title = formatTitleWithVersion(title, version, "Альбом"),
            subtitle = "$artistText$yearSuffix".trim(' ', '·'),
            coverUri = coverUri,
            trackCount = trackCount,
            ownerUid = albumId,
            isPopular = likesCount >= 5_000,
            isLiked = isLiked,
            year = resolvedYear,
            releaseDate = releaseDate,
        )
    }

    private fun ArtistDto.toCrate(): Crate {
        val artistId = id ?: 0L
        return Crate(
            id = "art_$artistId",
            type = CrateType.ARTIST,
            title = name.orEmpty().ifBlank { "Исполнитель" },
            subtitle = "Исполнитель",
            coverUri = resolvedAvatarUri(),
            ownerUid = artistId,
            seeds = listOf("artist:$artistId"),
        )
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.music.yandex.net"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val SAFE_PATH_SEGMENT = Regex("^[A-Za-z0-9._:@-]{1,128}$")
        private const val DEVICE_HEADER =
            "os=Android; os_version=15; manufacturer=Platter; model=VinylDeck; clid=0; device_id=platter-android; uuid=platter-android"
    }
}

internal fun albumReleaseSortKey(crate: Crate): String {
    val isoPrefix = crate.releaseDate?.trim()?.take(10)?.takeIf {
        it.length >= 4 && it.take(4).all(Char::isDigit)
    }
    if (isoPrefix != null) {
        val parts = isoPrefix.split('-')
        val yyyy = parts.getOrNull(0)?.padStart(4, '0') ?: "0000"
        val mm = parts.getOrNull(1)?.padStart(2, '0') ?: "00"
        val dd = parts.getOrNull(2)?.padStart(2, '0') ?: "00"
        return "$yyyy-$mm-$dd"
    }
    val yearFromSubtitle = crate.year ?: Regex("""\b(19|20)\d{2}\b""")
        .findAll(crate.subtitle)
        .lastOrNull()
        ?.value
        ?.toIntOrNull()
    return yearFromSubtitle?.let { "%04d-00-00".format(it) } ?: "0000-00-00"
}

internal fun compareAlbumsNewestFirst(a: Crate, b: Crate): Int =
    albumReleaseSortKey(b).compareTo(albumReleaseSortKey(a))

internal fun formatTitleWithVersion(
    title: String?,
    version: String?,
    fallback: String,
): String {
    val base = title?.trim()?.takeIf { it.isNotBlank() } ?: fallback
    val ver = version?.trim()?.takeIf { it.isNotBlank() } ?: return base
    return if (base.contains(ver, ignoreCase = true)) base else "$base ($ver)"
}
