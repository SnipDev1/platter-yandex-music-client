package com.platter.music.data.api

import com.platter.music.data.local.AppPreferences
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.SoundCloudAccountInfo
import com.platter.music.domain.model.SoundCloudRoutingMode
import com.platter.music.domain.model.StreamSource
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.fromSoundCloudTrackId
import com.platter.music.domain.model.toSoundCloudArtistId
import com.platter.music.domain.model.toSoundCloudTrackId
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.add
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class SoundCloudApiException(
    val statusCode: Int,
    override val message: String,
) : IOException(message)

sealed interface SoundCloudResolvedEntity {
    data class ResolvedTrack(val track: Track) : SoundCloudResolvedEntity
    data class ResolvedPlaylist(val crate: Crate, val tracks: List<Track>) : SoundCloudResolvedEntity
    data class ResolvedArtist(val artistId: Long, val name: String) : SoundCloudResolvedEntity
}

data class ResolvedSoundCloudStream(
    val streamSource: StreamSource,
    val isSnip: Boolean,
    val track: Track,
)

class SoundCloudApi(
    private val tokenProvider: () -> String?,
    private val prefs: AppPreferences,
    private val statsApi: PlatterStatsApi,
    private val statsJwtProvider: suspend (Boolean) -> String?,
    baseClient: OkHttpClient? = null,
    private val apiBaseUrl: String = DEFAULT_API_BASE_URL,
    private val webBaseUrl: String = DEFAULT_WEB_BASE_URL,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val clientIdMutex = Mutex()

    @Volatile
    private var cachedClientId: String? = prefs.getCachedSoundCloudClientId()

    @Volatile
    private var cachedAppVersion: String = DEFAULT_APP_VERSION

    val directHttpClient: OkHttpClient = (baseClient ?: OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 48
                maxRequestsPerHost = 12
            },
        )
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build())
        .newBuilder()
        .proxySelector(SoundCloudProxySupport.buildSoundCloudProxySelector { prefs.settings.value })
        .proxyAuthenticator(SoundCloudProxySupport.buildSoundCloudProxyAuthenticator { prefs.settings.value })
        .build()

    private suspend fun executeHttpRaw(
        url: String,
        method: String = "GET",
        scToken: String? = null,
        bodyJson: JsonElement? = null,
        useRelay: Boolean = prefs.settings.value.soundCloudRoutingMode == SoundCloudRoutingMode.PLATTER_RELAY,
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        if (useRelay) {
            var jwt = statsJwtProvider(false)
            if (jwt.isNullOrBlank()) {
                jwt = statsJwtProvider(true)
            }
            if (!jwt.isNullOrBlank()) {
                try {
                    val res = statsApi.proxySoundCloud(
                        jwt = jwt,
                        url = url,
                        method = method,
                        scToken = scToken,
                        bodyJson = bodyJson,
                        signMediaUrl = false,
                    )
                    return@withContext res.statusCode to res.body
                } catch (e: StatsApiException) {
                    if (e.code == 401) {
                        val fresh = statsJwtProvider(true)
                        if (!fresh.isNullOrBlank()) {
                            val res = statsApi.proxySoundCloud(
                                jwt = fresh,
                                url = url,
                                method = method,
                                scToken = scToken,
                                bodyJson = bodyJson,
                                signMediaUrl = false,
                            )
                            return@withContext res.statusCode to res.body
                        }
                    }
                    throw SoundCloudApiException(e.code, "Relay error: ${e.message}")
                }
            } else {
                // Before Platter JWT is issued (e.g. during initial SC login with relay mode),
                // if user explicitly selected Platter relay without YM, /v1/auth/soundcloud validates directly on server.
                if (prefs.settings.value.soundCloudRoutingMode == SoundCloudRoutingMode.PLATTER_RELAY &&
                    !url.contains("/me")
                ) {
                    throw SoundCloudApiException(401, "Platter session required for server relay")
                }
            }
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_UA)
            .header("Accept", "application/json, text/plain, */*")
            .header("Origin", "https://soundcloud.com")
            .header("Referer", "https://soundcloud.com/")
        scToken?.trim()?.takeIf { it.isNotEmpty() }?.let { tok ->
            reqBuilder.header("Authorization", "OAuth $tok")
        }
        val bodyStr = bodyJson?.let { json.encodeToString(JsonElement.serializer(), it) }
        val requestBody = bodyStr?.toRequestBody(JSON_MEDIA_TYPE) ?: EMPTY_BODY
        when (method.uppercase()) {
            "GET" -> reqBuilder.get()
            "DELETE" -> if (bodyStr != null) reqBuilder.delete(requestBody) else reqBuilder.delete()
            "POST" -> reqBuilder.post(requestBody)
            "PUT" -> reqBuilder.put(requestBody)
            else -> reqBuilder.method(method.uppercase(), if (bodyStr != null) requestBody else null)
        }
        directHttpClient.newCall(reqBuilder.build()).await().use { resp ->
            resp.code to (resp.body?.string().orEmpty())
        }
    }

    private suspend fun ensureClientId(
        forceRefresh: Boolean = false,
        failedClientId: String? = null,
    ): String {
        if (!forceRefresh) {
            cachedClientId?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return clientIdMutex.withLock {
            val currentCached = cachedClientId?.takeIf { it.isNotBlank() }
            if (currentCached != null && (!forceRefresh || (failedClientId != null && currentCached != failedClientId))) {
                return@withLock currentCached
            }
            val (code, html) = executeHttpRaw(webBaseUrl.trimEnd('/'), method = "GET")
            if (code >= 400 || html.isBlank()) {
                throw SoundCloudApiException(code, "Failed to load SoundCloud homepage for client_id ($code)")
            }
            APP_VERSION_REGEX.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { ver ->
                cachedAppVersion = ver
            }
            val scriptUrls = SCRIPT_ASSET_REGEX.findAll(html).map { it.value }.toList().takeLast(6).reversed()
            for (scriptUrl in scriptUrls) {
                val (scCode, jsBody) = runCatching { executeHttpRaw(scriptUrl, method = "GET") }.getOrDefault(0 to "")
                if (scCode in 200..299 && jsBody.isNotEmpty()) {
                    val found = CLIENT_ID_REGEX.find(jsBody)?.groupValues?.getOrNull(1)
                    if (!found.isNullOrBlank()) {
                        cachedClientId = found
                        prefs.saveCachedSoundCloudClientId(found)
                        return@withLock found
                    }
                }
            }
            throw SoundCloudApiException(502, "Could not extract SoundCloud client_id")
        }
    }

    private fun appendQueryParam(url: String, key: String, value: String): String {
        val sep = if ('?' in url) '&' else '?'
        return "$url${sep}${encodeParam(key)}=${encodeParam(value)}"
    }

    private suspend fun apiRequest(
        pathOrUrl: String,
        method: String = "GET",
        requireUserAuth: Boolean = false,
        includeUserAuth: Boolean = true,
        overrideToken: String? = null,
        bodyJson: JsonElement? = null,
    ): String {
        val initialToken = if (includeUserAuth || requireUserAuth) {
            (overrideToken ?: tokenProvider())?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }
        if (requireUserAuth && initialToken == null) {
            throw SoundCloudApiException(401, "SoundCloud login required")
        }
        val baseUrl = if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) {
            pathOrUrl
        } else {
            "${apiBaseUrl.trimEnd('/')}/${pathOrUrl.trimStart('/')}"
        }

        var activeToken = initialToken
        var refreshedClientId = false
        var lastClientId: String? = null
        for (attempt in 0..2) {
            val clientId = ensureClientId(
                forceRefresh = refreshedClientId && lastClientId != null,
                failedClientId = lastClientId,
            )
            lastClientId = clientId
            var fullUrl = if (baseUrl.contains("client_id=")) baseUrl else appendQueryParam(baseUrl, "client_id", clientId)
            if (fullUrl.contains("api-v2.soundcloud.com", ignoreCase = true)) {
                if (!fullUrl.contains("app_version=")) {
                    fullUrl = appendQueryParam(fullUrl, "app_version", cachedAppVersion)
                }
                if (!fullUrl.contains("app_locale=")) {
                    fullUrl = appendQueryParam(fullUrl, "app_locale", "en")
                }
            }
            val (code, body) = executeHttpRaw(
                url = fullUrl,
                method = method,
                scToken = activeToken,
                bodyJson = bodyJson,
            )
            if (code in 200..299) {
                return body
            }
            if (code == 401 || code == 403) {
                if (!requireUserAuth && activeToken != null) {
                    activeToken = null
                    continue
                }
                if (!refreshedClientId) {
                    refreshedClientId = true
                    continue
                }
            }
            val snippet = body.trim().replace(Regex("""\s+"""), " ").take(160)
            val msg = if (snippet.isNotEmpty()) "SoundCloud API HTTP $code: $snippet" else "SoundCloud API HTTP $code"
            throw SoundCloudApiException(code, msg)
        }
        throw SoundCloudApiException(502, "SoundCloud API failed after retry")
    }

    suspend fun getMe(overrideToken: String? = null): SoundCloudAccountInfo {
        val raw = apiRequest("/me", requireUserAuth = true, overrideToken = overrideToken)
        val dto = json.decodeFromString<ScUserDto>(raw)
        if (dto.id <= 0L) throw SoundCloudApiException(401, "Invalid SoundCloud user profile")
        val hasGo = dto.subscriptions.any { sub ->
            val pid = sub.product?.id.orEmpty().lowercase()
            pid.contains("high-tier") || pid.contains("go")
        } || dto.product?.id.orEmpty().lowercase().contains("high-tier")
        return SoundCloudAccountInfo(
            userId = dto.id,
            username = dto.username?.takeIf { it.isNotBlank() } ?: dto.permalink ?: "sc_${dto.id}",
            fullName = dto.fullName?.takeIf { it.isNotBlank() },
            avatarUrl = dto.avatarUrl?.takeIf { it.isNotBlank() },
            hasGoPlus = hasGo,
        )
    }

    suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cid = ensureClientId(forceRefresh = true)
            "OK (client_id=${cid.take(6)}…)"
        }
    }

    suspend fun getLikedTracks(scUserId: Long, limit: Int = 200): List<Track> {
        val tracks = mutableListOf<Track>()
        var nextUrl: String? = "/users/$scUserId/likes?limit=${limit.coerceIn(1, 200)}&linked_partitioning=1"
        var pages = 0
        while (!nextUrl.isNullOrBlank() && pages < 3 && tracks.size < limit) {
            val raw = apiRequest(nextUrl, requireUserAuth = true)
            val page = json.decodeFromString<ScCollectionPageDto>(raw)
            for (elem in page.collection) {
                val item = runCatching { json.decodeFromJsonElement<ScLikesCollectionItemDto>(elem) }.getOrNull()
                val dto = item?.track ?: continue
                if (dto.id > 0L && !dto.title.isNullOrBlank()) {
                    tracks += dto.toDomain(isLiked = true)
                }
            }
            nextUrl = page.nextHref
            pages++
        }
        return tracks.distinctBy { it.id }
    }

    suspend fun getStreamFeed(limit: Int = 60): List<Track> {
        val raw = apiRequest("/stream?limit=${limit.coerceIn(1, 80)}&linked_partitioning=1", requireUserAuth = true)
        val page = json.decodeFromString<ScCollectionPageDto>(raw)
        val tracks = mutableListOf<Track>()
        for (elem in page.collection) {
            val item = runCatching { json.decodeFromJsonElement<ScLikesCollectionItemDto>(elem) }.getOrNull() ?: continue
            item.track?.let { dto ->
                if (dto.id > 0L && !dto.title.isNullOrBlank()) tracks += dto.toDomain()
            }
            item.playlist?.tracks?.firstOrNull()?.let { dto ->
                if (dto.id > 0L && !dto.title.isNullOrBlank()) tracks += dto.toDomain()
            }
        }
        return tracks.distinctBy { it.id }
    }

    suspend fun getUserReposts(scUserId: Long, limit: Int = 100): List<Track> {
        val raw = apiRequest("/stream/users/$scUserId/reposts?limit=${limit.coerceIn(1, 100)}&linked_partitioning=1")
        val page = json.decodeFromString<ScCollectionPageDto>(raw)
        val tracks = mutableListOf<Track>()
        for (elem in page.collection) {
            val item = runCatching { json.decodeFromJsonElement<ScLikesCollectionItemDto>(elem) }.getOrNull() ?: continue
            item.track?.let { dto ->
                if (dto.id > 0L && !dto.title.isNullOrBlank()) tracks += dto.toDomain()
            }
        }
        return tracks.distinctBy { it.id }
    }

    suspend fun getUserPlaylists(scUserId: Long): List<Crate> {
        val raw = apiRequest("/users/$scUserId/playlists/liked_and_owned?limit=100&linked_partitioning=1", requireUserAuth = true)
        val page = json.decodeFromString<ScCollectionPageDto>(raw)
        return page.collection.mapNotNull { elem ->
            val wrapped = runCatching { json.decodeFromJsonElement<ScLikesCollectionItemDto>(elem) }.getOrNull()
            val pl = wrapped?.playlist ?: runCatching { json.decodeFromJsonElement<ScPlaylistDto>(elem) }.getOrNull()
            if (pl != null && pl.id > 0L) pl.toCrate() else null
        }.distinctBy { it.id }
    }

    suspend fun getFollowings(scUserId: Long, limit: Int = 100): List<Crate> {
        val raw = apiRequest("/users/$scUserId/followings?limit=${limit.coerceIn(1, 200)}&linked_partitioning=1", requireUserAuth = true)
        val page = json.decodeFromString<ScCollectionPageDto>(raw)
        return page.collection.mapNotNull { elem ->
            val u = runCatching { json.decodeFromJsonElement<ScUserDto>(elem) }.getOrNull() ?: return@mapNotNull null
            if (u.id > 0L) u.toArtistCrate(isLiked = true) else null
        }.distinctBy { it.id }
    }

    suspend fun getTracksByIds(numericIds: List<Long>): List<Track> {
        val distinctIds = numericIds.filter { it > 0L }.distinct()
        if (distinctIds.isEmpty()) return emptyList()
        val results = mutableListOf<Track>()
        for (chunk in distinctIds.chunked(50)) {
            val raw = apiRequest("/tracks?ids=${chunk.joinToString(",")}")
            val list = runCatching { json.decodeFromString<List<ScTrackDto>>(raw) }.getOrDefault(emptyList())
            list.forEach { dto ->
                if (dto.id > 0L && !dto.title.isNullOrBlank()) {
                    results += dto.toDomain()
                }
            }
        }
        val byId = results.associateBy { it.id }
        return distinctIds.mapNotNull { id -> byId[toSoundCloudTrackId(id)] }
    }

    suspend fun getPlaylistTracks(playlistId: Long): Pair<Crate, List<Track>> {
        val raw = apiRequest("/playlists/$playlistId")
        val dto = json.decodeFromString<ScPlaylistDto>(raw)
        val stubs = dto.tracks
        val hydratedMap = HashMap<Long, Track>()
        val missingIds = mutableListOf<Long>()
        for (t in stubs) {
            if (t.id <= 0L) continue
            if (!t.title.isNullOrBlank() && t.media != null) {
                hydratedMap[t.id] = t.toDomain()
            } else {
                missingIds += t.id
            }
        }
        if (missingIds.isNotEmpty()) {
            getTracksByIds(missingIds).forEach { tr ->
                fromSoundCloudTrackId(tr.id)?.let { numId -> hydratedMap[numId] = tr }
            }
        }
        val ordered = stubs.mapNotNull { hydratedMap[it.id] }
        return dto.toCrate(trackCountOverride = maxOf(dto.trackCount, ordered.size)) to ordered
    }

    suspend fun getUserArtistPage(scUserId: Long): ArtistPageData = coroutineScope {
        val userDef = async {
            val raw = apiRequest("/users/$scUserId")
            json.decodeFromString<ScUserDto>(raw)
        }
        val topTracksDef = async {
            runCatching {
                val raw = apiRequest("/users/$scUserId/toptracks?limit=15&linked_partitioning=1")
                parseTracksCollection(raw)
            }.getOrDefault(emptyList())
        }
        val allTracksDef = async {
            runCatching { getUserTracksPage(scUserId, offset = 0, limit = 50) }.getOrDefault(emptyList())
        }
        val setsDef = async {
            runCatching {
                val raw = apiRequest("/users/$scUserId/playlists_without_albums?limit=30&linked_partitioning=1")
                parsePlaylistsCollection(raw)
            }.getOrDefault(emptyList())
        }
        val albumsDef = async {
            runCatching {
                val raw = apiRequest("/users/$scUserId/albums?limit=30&linked_partitioning=1")
                parsePlaylistsCollection(raw)
            }.getOrDefault(emptyList())
        }
        val user = userDef.await()
        val topTracks = topTracksDef.await().ifEmpty { allTracksDef.await().take(15) }
        val combinedCrates = (albumsDef.await() + setsDef.await()).distinctBy { it.id }
        ArtistPageData(
            artistId = toSoundCloudArtistId(user.id),
            name = user.username?.takeIf { it.isNotBlank() } ?: user.fullName ?: "Artist",
            coverUri = user.avatarUrl,
            popularTracks = topTracks,
            albums = combinedCrates,
            similarArtists = emptyList(),
            description = user.description?.trim()?.takeIf { it.isNotEmpty() },
            followersCount = user.followersCount,
            tracksCount = user.trackCount,
        )
    }

    suspend fun getUserTracksPage(scUserId: Long, offset: Int, limit: Int = 50): List<Track> {
        val raw = apiRequest("/users/$scUserId/tracks?offset=$offset&limit=${limit.coerceIn(1, 50)}&linked_partitioning=1")
        return parseTracksCollection(raw)
    }

    suspend fun getRelatedTracks(numericTrackId: Long, limit: Int = 25): List<Track> {
        val raw = apiRequest("/tracks/$numericTrackId/related?limit=${limit.coerceIn(1, 50)}&linked_partitioning=1")
        return parseTracksCollection(raw)
    }

    private inline fun <T> runCatchingNonCancel(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }

    suspend fun search(query: String, type: String = "all"): GlobalSearchResults = coroutineScope {
        val encoded = encodeParam(query)
        val tracksDef = async {
            if (type == "all" || type == "track") {
                runCatchingNonCancel {
                    val raw = apiRequest("/search/tracks?q=$encoded&limit=30&linked_partitioning=1", includeUserAuth = false)
                    parseTracksCollection(raw)
                }
            } else null
        }
        val artistsDef = async {
            if (type == "all" || type == "artist") {
                runCatchingNonCancel {
                    val raw = apiRequest("/search/users?q=$encoded&limit=15&linked_partitioning=1", includeUserAuth = false)
                    val page = json.decodeFromString<ScCollectionPageDto>(raw)
                    page.collection.mapNotNull { elem ->
                        runCatching { json.decodeFromJsonElement<ScUserDto>(elem) }.getOrNull()
                            ?.takeIf { it.id > 0L }
                            ?.toArtistCrate(isLiked = false)
                    }
                }
            } else null
        }
        val playlistsDef = async {
            if (type == "all" || type == "playlist") {
                runCatchingNonCancel {
                    val raw = apiRequest("/search/playlists?q=$encoded&limit=15&linked_partitioning=1", includeUserAuth = false)
                    parsePlaylistsCollection(raw)
                }
            } else null
        }
        val albumsDef = async {
            if (type == "all" || type == "album") {
                runCatchingNonCancel {
                    val raw = apiRequest("/search/albums?q=$encoded&limit=15&linked_partitioning=1", includeUserAuth = false)
                    parsePlaylistsCollection(raw)
                }
            } else null
        }

        val tracksRes = tracksDef.await()
        val artistsRes = artistsDef.await()
        val playlistsRes = playlistsDef.await()
        val albumsRes = albumsDef.await()
        val activeResults = listOfNotNull(tracksRes, artistsRes, playlistsRes, albumsRes)
        if (activeResults.isNotEmpty() && activeResults.all { it.isFailure }) {
            throw activeResults.firstNotNullOf { it.exceptionOrNull() }
        }

        GlobalSearchResults(
            tracks = tracksRes?.getOrNull().orEmpty(),
            albums = albumsRes?.getOrNull().orEmpty(),
            artists = artistsRes?.getOrNull().orEmpty(),
            playlists = playlistsRes?.getOrNull().orEmpty(),
        )
    }

    suspend fun resolveUrl(rawUrl: String): SoundCloudResolvedEntity? {
        val target = rawUrl.trim()
        val raw = apiRequest("/resolve?url=${encodeParam(target)}")
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val kind = obj["kind"]?.toString()?.trim('"')?.lowercase().orEmpty()
        return when (kind) {
            "track" -> {
                val dto = json.decodeFromJsonElement<ScTrackDto>(obj)
                if (dto.id > 0L) SoundCloudResolvedEntity.ResolvedTrack(dto.toDomain()) else null
            }
            "playlist" -> {
                val dto = json.decodeFromJsonElement<ScPlaylistDto>(obj)
                if (dto.id > 0L) {
                    val (crate, tracks) = getPlaylistTracks(dto.id)
                    SoundCloudResolvedEntity.ResolvedPlaylist(crate, tracks)
                } else null
            }
            "user" -> {
                val dto = json.decodeFromJsonElement<ScUserDto>(obj)
                if (dto.id > 0L) {
                    SoundCloudResolvedEntity.ResolvedArtist(
                        artistId = toSoundCloudArtistId(dto.id),
                        name = dto.username?.takeIf { it.isNotBlank() } ?: dto.fullName ?: "Artist",
                    )
                } else null
            }
            else -> null
        }
    }

    suspend fun resolveStreamSource(numericTrackId: Long): ResolvedSoundCloudStream {
        val raw = apiRequest("/tracks/$numericTrackId")
        val trackDto = json.decodeFromString<ScTrackDto>(raw)
        if (trackDto.streamable == false || trackDto.policy.equals("BLOCK", ignoreCase = true)) {
            throw SoundCloudApiException(403, "Track is blocked or not streamable on SoundCloud")
        }
        val transcodings = trackDto.media?.transcodings.orEmpty()
        val selected = chooseBestTranscoding(transcodings)
            ?: if (transcodings.any { it.format?.protocol.orEmpty().contains("encrypted", ignoreCase = true) }) {
                throw SoundCloudApiException(451, "Track is DRM-encrypted on SoundCloud")
            } else {
                throw SoundCloudApiException(404, "No playable SoundCloud audio stream found")
            }

        val transcodingBase = selected.url ?: error("Missing transcoding url")
        val withAuth = trackDto.trackAuthorization?.takeIf { it.isNotBlank() }?.let { auth ->
            appendQueryParam(transcodingBase, "track_authorization", auth)
        } ?: transcodingBase

        val streamJsonRaw = apiRequest(withAuth)
        val directMediaUrl = json.decodeFromString<ScStreamUrlResponseDto>(streamJsonRaw).url
            ?.takeIf { it.isNotBlank() }
            ?: throw SoundCloudApiException(502, "Empty stream URL from SoundCloud transcoding endpoint")

        val protocol = selected.format?.protocol.orEmpty().lowercase()
        val mime = selected.format?.mimeType.orEmpty().lowercase()
        val isHls = protocol.contains("hls") || directMediaUrl.contains(".m3u8", ignoreCase = true)
        val isRelay = prefs.settings.value.soundCloudRoutingMode == SoundCloudRoutingMode.PLATTER_RELAY
        val finalUrl = if (isRelay) {
            val jwt = statsJwtProvider(false) ?: statsJwtProvider(true)
            if (!jwt.isNullOrBlank()) {
                val signed = statsApi.proxySoundCloud(
                    jwt = jwt,
                    url = directMediaUrl,
                    method = "GET",
                    signMediaUrl = true,
                ).signedUrl
                signed ?: directMediaUrl
            } else {
                directMediaUrl
            }
        } else {
            directMediaUrl
        }

        val codec = when {
            mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
            mime.contains("ogg") || mime.contains("opus") -> "opus"
            else -> "aac"
        }
        val isSnip = trackDto.policy.equals("SNIP", ignoreCase = true) || selected.snipped == true
        return ResolvedSoundCloudStream(
            streamSource = StreamSource(
                url = finalUrl,
                codec = codec,
                bitrate = if (selected.quality == "hq") 256 else 128,
                quality = if (selected.quality == "hq") "hq" else "sq",
                isOffline = false,
                isHls = isHls,
                isPreviewOnly = isSnip,
            ),
            isSnip = isSnip,
            track = trackDto.toDomain(),
        )
    }

    internal fun chooseBestTranscoding(transcodings: List<ScTranscodingDto>): ScTranscodingDto? =
        Companion.chooseBestTranscoding(transcodings)

    suspend fun likeTrack(scUserId: Long, numericTrackId: Long) {
        try {
            apiRequest("/users/$scUserId/track_likes/$numericTrackId", method = "PUT", requireUserAuth = true)
        } catch (err: SoundCloudApiException) {
            if (err.statusCode == 403) {
                apiRequest("/me/track_likes/$numericTrackId", method = "PUT", requireUserAuth = true)
            } else {
                throw err
            }
        }
    }

    suspend fun unlikeTrack(scUserId: Long, numericTrackId: Long) {
        try {
            apiRequest("/users/$scUserId/track_likes/$numericTrackId", method = "DELETE", requireUserAuth = true)
        } catch (err: SoundCloudApiException) {
            if (err.statusCode == 403) {
                apiRequest("/me/track_likes/$numericTrackId", method = "DELETE", requireUserAuth = true)
            } else {
                throw err
            }
        }
    }

    suspend fun repostTrack(numericTrackId: Long) {
        apiRequest("/me/track_reposts/$numericTrackId", method = "PUT", requireUserAuth = true)
    }

    suspend fun unrepostTrack(numericTrackId: Long) {
        apiRequest("/me/track_reposts/$numericTrackId", method = "DELETE", requireUserAuth = true)
    }

    suspend fun followUser(targetScUserId: Long) {
        apiRequest("/me/followings/$targetScUserId", method = "PUT", requireUserAuth = true)
    }

    suspend fun unfollowUser(targetScUserId: Long) {
        apiRequest("/me/followings/$targetScUserId", method = "DELETE", requireUserAuth = true)
    }

    suspend fun createPlaylist(title: String): Crate {
        val body = buildJsonObject {
            putJsonObject("playlist") {
                put("title", title.trim().ifEmpty { "Playlist" })
                put("sharing", "public")
                putJsonArray("tracks") {}
            }
        }
        val raw = apiRequest("/playlists", method = "POST", requireUserAuth = true, bodyJson = body)
        return json.decodeFromString<ScPlaylistDto>(raw).toCrate()
    }

    suspend fun renamePlaylist(playlistId: Long, newTitle: String): Crate {
        val body = buildJsonObject {
            putJsonObject("playlist") {
                put("title", newTitle.trim().ifEmpty { "Playlist" })
            }
        }
        val raw = apiRequest("/playlists/$playlistId", method = "PUT", requireUserAuth = true, bodyJson = body)
        return json.decodeFromString<ScPlaylistDto>(raw).toCrate()
    }

    suspend fun deletePlaylist(playlistId: Long) {
        apiRequest("/playlists/$playlistId", method = "DELETE", requireUserAuth = true)
    }

    suspend fun updatePlaylistTracks(playlistId: Long, numericTrackIds: List<Long>): Crate {
        val body = buildJsonObject {
            putJsonObject("playlist") {
                putJsonArray("tracks") {
                    numericTrackIds.forEach { add(it) }
                }
            }
        }
        val raw = apiRequest("/playlists/$playlistId", method = "PUT", requireUserAuth = true, bodyJson = body)
        return json.decodeFromString<ScPlaylistDto>(raw).toCrate()
    }

    private fun parseTracksCollection(raw: String): List<Track> {
        val page = json.decodeFromString<ScCollectionPageDto>(raw)
        return page.collection.mapNotNull { elem ->
            val dto = runCatching { json.decodeFromJsonElement<ScTrackDto>(elem) }.getOrNull()
            if (dto != null && dto.id > 0L && !dto.title.isNullOrBlank()) dto.toDomain() else null
        }
    }

    private fun parsePlaylistsCollection(raw: String): List<Crate> {
        val page = json.decodeFromString<ScCollectionPageDto>(raw)
        return page.collection.mapNotNull { elem ->
            val dto = runCatching { json.decodeFromJsonElement<ScPlaylistDto>(elem) }.getOrNull()
            if (dto != null && dto.id > 0L && !dto.title.isNullOrBlank()) dto.toCrate() else null
        }
    }

    private fun ScTrackDto.toDomain(isLiked: Boolean = false): Track {
        val artistName = user?.username?.takeIf { it.isNotBlank() }
            ?: user?.fullName?.takeIf { it.isNotBlank() }
            ?: "SoundCloud"
        val artistRefs = if (user != null && user.id > 0L) {
            listOf(ArtistRef(id = toSoundCloudArtistId(user.id), name = artistName))
        } else {
            emptyList()
        }
        val resolvedDuration = (fullDuration.takeIf { it > 0L } ?: duration).coerceAtLeast(0L)
        val cover = artworkUrl?.takeIf { it.isNotBlank() } ?: user?.avatarUrl?.takeIf { it.isNotBlank() }
        return Track(
            id = toSoundCloudTrackId(id),
            albumId = null,
            title = title?.trim().orEmpty().ifEmpty { "Track #$id" },
            artists = artistName,
            artistRefs = artistRefs,
            albumTitle = genre?.takeIf { it.isNotBlank() },
            durationMs = resolvedDuration,
            coverUri = cover,
            isLiked = isLiked,
            isDisliked = false,
            available = streamable != false && !policy.equals("BLOCK", ignoreCase = true),
            isPopular = (playbackCount ?: 0L) >= 1_000_000L,
            playCount = 0,
        )
    }

    private fun ScPlaylistDto.toCrate(trackCountOverride: Int? = null): Crate {
        val ownerName = user?.username?.takeIf { it.isNotBlank() } ?: ""
        val firstTrackCover = tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
        val count = trackCountOverride ?: trackCount
        val ownerScId = user?.id ?: userId ?: 0L
        return Crate(
            id = "sc_playlist_$id",
            type = if (isAlbum) CrateType.ALBUM else CrateType.USER_PLAYLIST,
            title = title?.trim().orEmpty().ifEmpty { "Playlist" },
            subtitle = ownerName,
            coverUri = artworkUrl ?: firstTrackCover ?: user?.avatarUrl,
            trackCount = count,
            ownerUid = if (ownerScId > 0L) toSoundCloudArtistId(ownerScId) else null,
            kind = id.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            revision = 1,
            seeds = listOf("sc_pl:$id"),
            year = releaseDate?.take(4)?.toIntOrNull(),
            releaseDate = releaseDate,
        )
    }

    private fun ScUserDto.toArtistCrate(isLiked: Boolean): Crate = Crate(
        id = "sc_artist_$id",
        type = CrateType.ARTIST,
        title = username?.takeIf { it.isNotBlank() } ?: fullName ?: "Artist",
        subtitle = "SoundCloud",
        coverUri = avatarUrl,
        ownerUid = toSoundCloudArtistId(id),
        seeds = listOf("sc_artist:$id"),
        isLiked = isLiked,
    )

    companion object {
        const val DEFAULT_API_BASE_URL = "https://api-v2.soundcloud.com"
        const val DEFAULT_WEB_BASE_URL = "https://soundcloud.com"
        private const val DEFAULT_APP_VERSION = "1797340839"
        private const val BROWSER_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val EMPTY_BODY = ByteArray(0).toRequestBody(null)
        private val SCRIPT_ASSET_REGEX = Regex("""https://a-v2\.sndcdn\.com/assets/[A-Za-z0-9._-]+\.js""")
        private val CLIENT_ID_REGEX = Regex("""client_id\s*:\s*["']([a-zA-Z0-9]{20,40})["']""")
        private val APP_VERSION_REGEX = Regex("""__sc_version\s*=\s*["']([0-9a-zA-Z_-]+)["']""")

        internal fun chooseBestTranscoding(transcodings: List<ScTranscodingDto>): ScTranscodingDto? {
            val candidates = transcodings.filter { tc ->
                val proto = tc.format?.protocol.orEmpty().lowercase()
                !tc.url.isNullOrBlank() && !proto.contains("encrypted")
            }
            if (candidates.isEmpty()) return null
            // Score higher is better: full tracks strongly beat snipped previews, progressive mp3 beats hls aac, etc.
            return candidates.maxByOrNull { tc ->
                val proto = tc.format?.protocol.orEmpty().lowercase()
                val mime = tc.format?.mimeType.orEmpty().lowercase()
                var score = 0
                if (tc.snipped != true) score += 1000
                if (tc.quality.equals("hq", ignoreCase = true)) score += 200
                score += when {
                    proto == "progressive" && (mime.contains("mpeg") || mime.contains("mp3")) -> 100
                    proto == "hls" && mime.contains("mp4") -> 80
                    proto == "hls" && (mime.contains("mpeg") || mime.contains("mp3")) -> 70
                    proto == "hls" && mime.contains("ogg") -> 60
                    proto == "progressive" -> 50
                    else -> 10
                }
                score
            }
        }

        private fun encodeParam(v: String): String = URLEncoder.encode(v, "UTF-8")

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
    }
}
