package com.platter.music.data.api

import com.platter.music.domain.DatedPlayRecord
import com.platter.music.domain.model.AccountInfo
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.StreamSource
import com.platter.music.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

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

data class GlobalSearchResults(
    val tracks: List<Track>,
    val albums: List<Crate>,
    val artists: List<Crate>,
    val playlists: List<Crate>,
)

data class ArtistPageData(
    val artistId: Long,
    val name: String,
    val coverUri: String?,
    val popularTracks: List<Track>,
    val albums: List<Crate>,
    val similarArtists: List<Crate>,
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
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun getAccountStatus(): AccountInfo = withContext(Dispatchers.IO) {
        val dto = getJson<AccountStatusDto>("/account/status")
        val acc = dto.account ?: throw YandexApiException(401, "Не удалось получить профиль аккаунта")
        val uid = acc.uid ?: throw YandexApiException(401, "Отсутствует UID пользователя")
        AccountInfo(
            uid = uid,
            login = acc.login.orEmpty(),
            displayName = acc.displayName?.takeIf { it.isNotBlank() }
                ?: acc.fullName?.takeIf { it.isNotBlank() }
                ?: acc.login.orEmpty(),
            hasPlus = dto.plus?.hasPlus == true,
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
        val semaphore = Semaphore(4)
        val chunks = ids.chunked(100)
        coroutineScope {
            chunks.map { chunk ->
                async {
                    semaphore.withPermit {
                        val form = FormBody.Builder()
                            .add("track-ids", chunk.joinToString(","))
                            .add("with-positions", "false")
                            .build()
                        postFormJson<List<TrackDto>>("/tracks", form).map { it.toDomain() }
                    }
                }
            }.awaitAll().flatten()
        }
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

    suspend fun getPlaylistTracks(ownerUid: Long, kind: Int): Pair<Crate, List<Track>> =
        withContext(Dispatchers.IO) {
            val dto = getJson<PlaylistDto>("/users/$ownerUid/playlists/$kind")
            val crate = dto.toCrate(
                if (dto.generatedPlaylistType != null) CrateType.SMART_PLAYLIST else CrateType.USER_PLAYLIST,
            )
            val embeddedTracks = dto.tracks.mapNotNull { item ->
                item.track?.toDomain(playCount = item.playCount)
            }
            if (embeddedTracks.size == dto.tracks.size) {
                return@withContext crate to embeddedTracks
            }
            val missingIds = dto.tracks.mapNotNull { item ->
                val t = item.track
                if (t != null) null else item.id?.let { id ->
                    if (item.albumId != null) "$id:${item.albumId}" else id.toString()
                }
            }
            val fetched = if (missingIds.isNotEmpty()) getTracksByIds(missingIds) else emptyList()
            val byId = fetched.associateBy { it.id }
            val combined = dto.tracks.mapNotNull { item ->
                item.track?.toDomain(playCount = item.playCount)
                    ?: item.id?.toString()?.let { tid -> byId[tid]?.copy(playCount = item.playCount) }
            }
            crate to combined
        }

    suspend fun createPlaylist(uid: Long, title: String): Crate = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("title", title.trim())
            .add("visibility", "private")
            .build()
        val dto = postFormJson<PlaylistDto>("/users/$uid/playlists/create", form)
        dto.toCrate(CrateType.USER_PLAYLIST)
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
        val dto = postFormJson<PlaylistDto>("/users/$uid/playlists/$kind/change", form)
        dto.toCrate(CrateType.USER_PLAYLIST)
    }

    suspend fun removeTrackFromPlaylist(
        uid: Long,
        kind: Int,
        revision: Int,
        index: Int,
    ): Crate = withContext(Dispatchers.IO) {
        val diffJson = json.encodeToString(
            listOf(DiffDeleteOp(from = index, to = index + 1)),
        )
        val form = FormBody.Builder()
            .add("kind", kind.toString())
            .add("revision", revision.toString())
            .add("diff", diffJson)
            .build()
        val dto = postFormJson<PlaylistDto>("/users/$uid/playlists/$kind/change", form)
        dto.toCrate(CrateType.USER_PLAYLIST)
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
        val bestSet = album.bests.toSet()
        val tracks = album.volumes.flatten().map { t ->
            val isPop = t.id.toLongOrNull()?.let { it in bestSet } == true
            t.toDomain(isPopularOverride = isPop)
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
        val items = getJson<List<LikedArtistItemDto>>("/users/$uid/likes/artists")
        items.mapNotNull { it.artist?.toCrate() }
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
        val missingIds = ArrayList<String>()
        val countsById = HashMap<String, Int>()
        val rawEvents = ArrayList<Pair<String, Long>>()

        for (tab in dto.historyTabs) {
            val tabDate = tab.date?.take(10)?.let { raw -> runCatching { LocalDate.parse(raw) }.getOrNull() }
            val inWindow = tabDate == null || !tabDate.isBefore(windowCutoff)
            val eventMs = tabDate?.atTime(12, 0)?.toInstant(ZoneOffset.UTC)?.toEpochMilli() ?: nowMs
            val tabItems = tab.items
                .flatMap { it.tracks }
                .filter { it.type == null || it.type == "track" }

            for (item in tabItems) {
                val fullTrack = item.data?.fullModel?.toDomain()
                if (fullTrack != null) {
                    if (inWindow) countsById[fullTrack.id] = (countsById[fullTrack.id] ?: 0) + 1
                    rawEvents += fullTrack.id to eventMs
                    if (!embeddedById.containsKey(fullTrack.id)) {
                        embeddedById[fullTrack.id] = fullTrack
                        orderedIds += fullTrack.id
                    }
                } else {
                    val idObj = item.data?.itemId
                    val tid = idObj?.trackId?.takeIf { it.isNotBlank() } ?: continue
                    val numericId = tid.substringBefore(":")
                    if (inWindow) countsById[numericId] = (countsById[numericId] ?: 0) + 1
                    rawEvents += numericId to eventMs
                    if (!embeddedById.containsKey(numericId) && orderedIds.none { it == numericId }) {
                        orderedIds += numericId
                        val reqId = if (!idObj.albumId.isNullOrBlank()) "$numericId:${idObj.albumId}" else numericId
                        missingIds += reqId
                    }
                }
            }
        }

        if (missingIds.isNotEmpty()) {
            val fetched = runCatching { getTracksByIds(missingIds.take(100)) }.getOrDefault(emptyList())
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
                query = mapOf("page" to page.toString(), "page-size" to pageSize.toString()),
            )
            dto.tracks.map { it.toDomain() }
        }

    suspend fun getArtistBriefInfo(artistId: Long): ArtistPageData = withContext(Dispatchers.IO) {
        val dto = getJson<ArtistBriefInfoDto>("/artists/$artistId/brief-info")
        val combinedAlbums = (dto.albums + dto.alsoAlbums)
            .distinctBy { it.id }
            .map { it.toCrate() }
        ArtistPageData(
            artistId = dto.artist?.id ?: artistId,
            name = dto.artist?.name?.takeIf { it.isNotBlank() } ?: "Исполнитель",
            coverUri = dto.artist?.cover?.uri,
            popularTracks = dto.popularTracks.map { it.toDomain() },
            albums = combinedAlbums,
            similarArtists = dto.similarArtists.map { it.toCrate() },
        )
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
        val body = json.encodeToString(RotorSessionTracksRequest(queue = queue))
        val dto = postJsonBody<RotorSessionTracksDto>("/rotor/session/$sessionId/tracks", body)
        RotorBatch(
            sessionId = sessionId,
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
            postJsonBodyRaw("/rotor/session/$sessionId/feedback", json.encodeToString(payload))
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
        val infos = getJson<List<LegacyDownloadInfoDto>>("/tracks/$trackId/download-info")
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

        val xmlText = fetchTextAbsolute(selected.downloadInfoUrl, authenticated = false)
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
            getJson<TrackLyricsDto>(
                path = "/tracks/$trackId/lyrics",
                query = mapOf(
                    "format" to format,
                    "timeStamp" to signed.timestampSec.toString(),
                    "sign" to signed.sign,
                ),
            )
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
            val payload = QueueCreateRequest(
                context = QueueContextDto(
                    type = contextType,
                    id = crate.id,
                    description = crate.title,
                ),
                tracks = tracks.take(100).map {
                    QueueTrackRefDto(trackId = it.id, albumId = it.albumId)
                },
                currentIndex = currentIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0)),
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
            val url = (normalizedBaseUrl + "/queues/$queueId/update-position").toHttpUrl().newBuilder()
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
        val requestBuilder = Request.Builder().url(urlBuilder.build()).get()
        applyStandardHeaders(requestBuilder, extraHeaders)
        return executeAndDecode(requestBuilder.build())
    }

    private suspend inline fun <reified T> postFormJson(
        path: String,
        form: FormBody,
        extraHeaders: Map<String, String> = emptyMap(),
    ): T {
        val requestBuilder = Request.Builder()
            .url(normalizedBaseUrl + path)
            .post(form)
        applyStandardHeaders(requestBuilder, extraHeaders)
        return executeAndDecode(requestBuilder.build())
    }

    private fun postFormRaw(
        path: String,
        form: FormBody,
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val requestBuilder = Request.Builder()
            .url(normalizedBaseUrl + path)
            .post(form)
        applyStandardHeaders(requestBuilder, extraHeaders)
        executeRaw(requestBuilder.build())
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

    private fun postJsonBodyRaw(
        path: String,
        bodyJson: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val requestBuilder = Request.Builder()
            .url(normalizedBaseUrl + path)
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
        applyStandardHeaders(requestBuilder, extraHeaders)
        executeRaw(requestBuilder.build())
    }

    private fun fetchTextAbsolute(url: String, authenticated: Boolean): String {
        val builder = Request.Builder().url(url).get()
        if (authenticated) {
            applyStandardHeaders(builder)
        }
        httpClient.newCall(builder.build()).execute().use { response ->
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
        builder.header("Accept-Language", "ru")
        builder.header("X-Yandex-Music-Client", YandexSigner.ANDROID_CLIENT)
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
    }

    private fun executeRaw(request: Request): String {
        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw YandexApiException(response.code, extractErrorMessage(response.code, raw))
            }
            return raw
        }
    }

    private inline fun <reified T> executeAndDecode(request: Request): T {
        val raw = executeRaw(request)
        val envelope = json.decodeFromString<ApiEnvelope<T>>(raw)
        if (envelope.error != null) {
            throw YandexApiException(400, envelope.error.message ?: envelope.error.name ?: "API error")
        }
        return envelope.result
            ?: throw YandexApiException(500, "Пустой ответ от сервера для ${request.url.encodedPath}")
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
        val doc = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        val root = doc.documentElement
        fun tag(name: String): String =
            root.getElementsByTagName(name).item(0)?.textContent?.trim().orEmpty()
        return DownloadXml(
            host = tag("host"),
            path = tag("path"),
            ts = tag("ts"),
            s = tag("s"),
        )
    }

    private fun TrackDto.toDomain(
        playCount: Int = 0,
        isPopularOverride: Boolean = false,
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
        val inBests = id.toLongOrNull()?.let { numericId ->
            albums.any { alb -> numericId in alb.bests }
        } == true
        return Track(
            id = id,
            albumId = firstAlbum?.id?.toString(),
            title = title?.takeIf { it.isNotBlank() } ?: "Без названия",
            artists = artistNames,
            artistRefs = refs,
            albumTitle = firstAlbum?.title,
            durationMs = durationMs,
            coverUri = coverUri ?: ogImage ?: firstAlbum?.coverUri,
            available = available,
            isPopular = isPopularOverride || best || inBests,
            playCount = playCount,
        )
    }

    private fun PlaylistDto.toCrate(defaultType: CrateType): Crate {
        val resolvedType = if (generatedPlaylistType != null) CrateType.SMART_PLAYLIST else defaultType
        val cover = cover?.uri ?: cover?.itemsUri?.firstOrNull() ?: ogImage
        val sub = when {
            !description.isNullOrBlank() -> description
            owner?.name?.isNotBlank() == true -> owner.name
            else -> "$trackCount треков"
        }
        return Crate(
            id = "pl_${uid}_$kind",
            type = resolvedType,
            title = title.ifBlank { "Плейлист" },
            subtitle = sub,
            coverUri = cover,
            trackCount = trackCount.takeIf { it > 0 } ?: tracks.size,
            ownerUid = uid,
            kind = kind,
            revision = revision,
        )
    }

    private fun AlbumDto.toCrate(isLiked: Boolean = false): Crate {
        val albumId = id ?: 0L
        val artistText = artists.mapNotNull { it.name }.joinToString(", ")
        val yearSuffix = year?.let { " · $it" }.orEmpty()
        return Crate(
            id = "alb_$albumId",
            type = CrateType.ALBUM,
            title = title.orEmpty().ifBlank { "Альбом" },
            subtitle = "$artistText$yearSuffix".trim(' ', '·'),
            coverUri = coverUri,
            trackCount = trackCount,
            ownerUid = albumId,
            isPopular = likesCount >= 5_000,
            isLiked = isLiked,
        )
    }

    private fun ArtistDto.toCrate(): Crate {
        val artistId = id ?: 0L
        return Crate(
            id = "art_$artistId",
            type = CrateType.ARTIST,
            title = name.orEmpty().ifBlank { "Исполнитель" },
            subtitle = "Исполнитель",
            coverUri = cover?.uri,
            ownerUid = artistId,
            seeds = listOf("artist:$artistId"),
        )
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.music.yandex.net"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private const val DEVICE_HEADER =
            "os=Android; os_version=15; manufacturer=Platter; model=VinylDeck; clid=0; device_id=platter-android; uuid=platter-android"
    }
}
