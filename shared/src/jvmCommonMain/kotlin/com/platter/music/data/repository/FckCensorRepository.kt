package com.platter.music.data.repository

import androidx.compose.runtime.Immutable
import com.platter.music.data.api.ArtistPageData
import com.platter.music.data.api.GlobalSearchResults
import com.platter.music.data.api.LrcParser
import com.platter.music.data.api.compareAlbumsNewestFirst
import com.platter.music.data.api.formatTitleWithVersion
import com.platter.music.data.local.AppPreferences
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.StreamSource
import com.platter.music.domain.model.Track
import com.platter.music.platform.PlatformPaths
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

@Immutable
data class FckCensorStatus(
    val tracksCount: Int = 0,
    val albumsCount: Int = 0,
    val replacementsCount: Int = 0,
    val isRefreshing: Boolean = false,
    val lastUpdatedAtMs: Long = 0L,
    val lastError: String? = null,
)

internal data class FcTrackPatch(
    val id: String,
    val title: String? = null,
    val version: String? = null,
    val artists: List<ArtistRef> = emptyList(),
    val albumId: String? = null,
    val albumTitle: String? = null,
    val coverUri: String? = null,
    val durationMs: Long? = null,
    val lyricsUrl: String? = null,
    val insertionIndex: Int? = null,
)

internal data class FcAlbumPatch(
    val id: String,
    val title: String? = null,
    val version: String? = null,
    val coverUri: String? = null,
    val year: Int? = null,
    val releaseDate: String? = null,
    val type: String? = null,
    val artists: List<ArtistRef> = emptyList(),
    val volumes: List<List<String>> = emptyList(),
    val insertionIndex: Int? = null,
    val replaceArtistsInAlbumVolumes: Boolean = false,
)

internal data class FcArtistPatch(
    val id: String,
    val popularTrackIds: List<String> = emptyList(),
)

internal data class FcInsertionRef(
    val releaseId: String,
    val index: Int = -1,
)

internal data class FcArtistInsertions(
    val tracks: List<FcInsertionRef> = emptyList(),
    val albums: List<FcInsertionRef> = emptyList(),
)

internal data class FcAudioEntry(
    val url: String,
    val durationMs: Long? = null,
)

internal data class FckCensorCatalog(
    val tracksById: Map<String, FcTrackPatch> = emptyMap(),
    val albumsById: Map<String, FcAlbumPatch> = emptyMap(),
    val artistsById: Map<String, FcArtistPatch> = emptyMap(),
    val artistInsertionsById: Map<String, FcArtistInsertions> = emptyMap(),
    val audioByTrackId: Map<String, FcAudioEntry> = emptyMap(),
    val trackIdsByArtistId: Map<Long, List<String>> = emptyMap(),
    val albumIdsByArtistId: Map<Long, List<String>> = emptyMap(),
) {
    fun isTrackAffected(bareTrackId: String): Boolean =
        audioByTrackId.containsKey(bareTrackId) || tracksById.containsKey(bareTrackId)
}

internal object FckCensorParser {
    private val json = Json { ignoreUnknownKeys = true }
    const val CLIENT_SCHEMA_VERSION = "2.0.0"

    fun parse(rawJson: String, currentVersion: String = CLIENT_SCHEMA_VERSION): FckCensorCatalog {
        if (rawJson.isBlank()) return FckCensorCatalog()
        val root = json.parseToJsonElement(rawJson) as? JsonObject ?: return FckCensorCatalog()
        val sources = root["sources"] as? JsonArray ?: return FckCensorCatalog()
        val supported = sources.mapNotNull { it as? JsonObject }.filter { src ->
            isVersionSupported(src["supportedVersions"], currentVersion)
        }
        if (supported.isEmpty()) return FckCensorCatalog()

        val rawTracks = LinkedHashMap<String, FcTrackPatch>()
        val rawAlbums = LinkedHashMap<String, FcAlbumPatch>()
        val rawArtists = LinkedHashMap<String, FcArtistPatch>()
        val rawInsertions = LinkedHashMap<String, FcArtistInsertions>()
        val audioMap = LinkedHashMap<String, FcAudioEntry>()

        // Audio storages: iterate sources in reverse so later sources override earlier ones,
        // and inside a storage explicit `tracks` overrides `trackIds`.
        for (src in supported.asReversed()) {
            val storages = src["tracksStorages"] as? JsonArray ?: continue
            for (stEl in storages) {
                val storage = stEl as? JsonObject ?: continue
                val template = storage.str("urlTemplate")
                val trackIdsArr = storage["trackIds"] as? JsonArray
                if (trackIdsArr != null && !template.isNullOrBlank()) {
                    for (entry in trackIdsArr) {
                        when (entry) {
                            is JsonPrimitive -> {
                                val id = entry.content.trim()
                                if (id.isNotEmpty() && !audioMap.containsKey(id)) {
                                    audioMap[id] = FcAudioEntry(url = normalizeUrl(template.replace("%%", id), null))
                                }
                            }
                            is JsonObject -> {
                                val id = entry.str("id").orEmpty().trim()
                                if (id.isNotEmpty() && !audioMap.containsKey(id)) {
                                    val v = entry.str("v")
                                    val dur = entry.longVal("durationMs")?.takeIf { it > 0L }
                                    audioMap[id] = FcAudioEntry(
                                        url = normalizeUrl(template.replace("%%", id), v),
                                        durationMs = dur,
                                    )
                                }
                            }
                            else -> Unit
                        }
                    }
                }
                val explicitTracks = storage["tracks"] as? JsonObject
                if (explicitTracks != null) {
                    for ((tidRaw, valEl) in explicitTracks) {
                        val tid = tidRaw.trim()
                        if (tid.isEmpty()) continue
                        when (valEl) {
                            is JsonPrimitive -> {
                                val rawUrl = valEl.content.trim()
                                if (rawUrl.isNotEmpty()) {
                                    audioMap[tid] = FcAudioEntry(url = normalizeUrl(rawUrl, null))
                                }
                            }
                            is JsonObject -> {
                                val rawUrl = valEl.str("url")?.trim()
                                    ?: template?.takeIf { it.isNotBlank() }?.replace("%%", tid)
                                val v = valEl.str("v")
                                val dur = valEl.longVal("durationMs")?.takeIf { it > 0L }
                                if (!rawUrl.isNullOrBlank()) {
                                    audioMap[tid] = FcAudioEntry(
                                        url = normalizeUrl(rawUrl, v),
                                        durationMs = dur,
                                    )
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }

        // First-source-wins merge for tracks, albums, artists, and artistsInsertions (matching F_ckCensor).
        for (src in supported) {
            (src["tracks"] as? JsonObject)?.forEach { (idRaw, el) ->
                val id = idRaw.trim()
                val obj = el as? JsonObject ?: return@forEach
                if (id.isNotEmpty() && !rawTracks.containsKey(id)) {
                    rawTracks[id] = parseTrackPatch(id, obj)
                }
            }
            (src["albums"] as? JsonObject)?.forEach { (idRaw, el) ->
                val id = idRaw.trim()
                val obj = el as? JsonObject ?: return@forEach
                if (id.isNotEmpty() && !rawAlbums.containsKey(id)) {
                    rawAlbums[id] = parseAlbumPatch(id, obj)
                }
            }
            (src["artists"] as? JsonObject)?.forEach { (idRaw, el) ->
                val id = idRaw.trim()
                val obj = el as? JsonObject ?: return@forEach
                if (id.isNotEmpty() && !rawArtists.containsKey(id)) {
                    val fcObj = obj["__fckCensor"] as? JsonObject
                    val popular = (fcObj?.get("popular") as? JsonArray)
                        ?.mapNotNull { (it as? JsonPrimitive)?.content?.trim()?.takeIf(String::isNotEmpty) }
                        .orEmpty()
                    rawArtists[id] = FcArtistPatch(id = id, popularTrackIds = popular)
                }
            }
            (src["artistsInsertions"] as? JsonObject)?.forEach { (idRaw, el) ->
                val id = idRaw.trim()
                val obj = el as? JsonObject ?: return@forEach
                if (id.isNotEmpty() && !rawInsertions.containsKey(id)) {
                    rawInsertions[id] = FcArtistInsertions(
                        tracks = parseInsertionList(obj["tracks"] as? JsonArray),
                        albums = parseInsertionList(obj["albums"] as? JsonArray),
                    )
                }
            }
        }

        // Cross-enrich album <-> track metadata (coverUri, albumId, single metadata, durationMs, artists).
        val enrichedTracks = LinkedHashMap<String, FcTrackPatch>(rawTracks)
        for ((tid, audio) in audioMap) {
            if (audio.durationMs != null && !enrichedTracks.containsKey(tid)) {
                enrichedTracks[tid] = FcTrackPatch(id = tid, durationMs = audio.durationMs)
            } else if (audio.durationMs != null) {
                val existing = enrichedTracks[tid]!!
                if (existing.durationMs == null || existing.durationMs <= 0L) {
                    enrichedTracks[tid] = existing.copy(durationMs = audio.durationMs)
                }
            }
        }

        val enrichedAlbums = LinkedHashMap<String, FcAlbumPatch>(rawAlbums.size)
        for ((aid, album) in rawAlbums) {
            val allTrackIds = album.volumes.flatten()
            val singleTrack = if (allTrackIds.size == 1) enrichedTracks[allTrackIds.first()] else null
            val resolvedTitle = album.title?.takeIf { it.isNotBlank() } ?: singleTrack?.title
            val resolvedCover = album.coverUri?.takeIf { it.isNotBlank() } ?: singleTrack?.coverUri
            val resolvedArtists = album.artists.ifEmpty {
                allTrackIds.flatMap { enrichedTracks[it]?.artists.orEmpty() }.distinctBy { it.id }
            }
            val updatedAlbum = album.copy(
                title = resolvedTitle,
                coverUri = resolvedCover,
                artists = resolvedArtists,
            )
            enrichedAlbums[aid] = updatedAlbum

            for (tid in allTrackIds) {
                val cur = enrichedTracks[tid] ?: FcTrackPatch(id = tid)
                val nextArtists = when {
                    album.replaceArtistsInAlbumVolumes && resolvedArtists.isNotEmpty() -> resolvedArtists
                    cur.artists.isEmpty() && resolvedArtists.isNotEmpty() -> resolvedArtists
                    else -> cur.artists
                }
                enrichedTracks[tid] = cur.copy(
                    albumId = cur.albumId ?: aid,
                    albumTitle = cur.albumTitle ?: formatTitleWithVersion(updatedAlbum.title, updatedAlbum.version, "").ifBlank { null },
                    coverUri = cur.coverUri?.takeIf { it.isNotBlank() } ?: resolvedCover,
                    artists = nextArtists,
                )
            }
        }

        val trackIdsByArtistId = LinkedHashMap<Long, MutableSet<String>>()
        fun addArtistTrack(artistId: Long, trackId: String) {
            if (artistId <= 0L || trackId.isBlank()) return
            trackIdsByArtistId.getOrPut(artistId) { LinkedHashSet() }.add(trackId)
        }
        rawArtists.forEach { (aidStr, patch) ->
            val aid = aidStr.toLongOrNull() ?: return@forEach
            patch.popularTrackIds.forEach { addArtistTrack(aid, it) }
        }
        rawInsertions.forEach { (aidStr, ins) ->
            val aid = aidStr.toLongOrNull() ?: return@forEach
            ins.tracks.forEach { addArtistTrack(aid, it.releaseId) }
        }
        enrichedTracks.values.forEach { tr ->
            tr.artists.forEach { art -> addArtistTrack(art.id, tr.id) }
        }

        val albumIdsByArtistId = LinkedHashMap<Long, MutableSet<String>>()
        fun addArtistAlbum(artistId: Long, albumId: String) {
            if (artistId <= 0L || albumId.isBlank()) return
            albumIdsByArtistId.getOrPut(artistId) { LinkedHashSet() }.add(albumId)
        }
        rawInsertions.forEach { (aidStr, ins) ->
            val aid = aidStr.toLongOrNull() ?: return@forEach
            ins.albums.forEach { addArtistAlbum(aid, it.releaseId) }
        }
        enrichedAlbums.values.forEach { alb ->
            alb.artists.forEach { art -> addArtistAlbum(art.id, alb.id) }
        }

        return FckCensorCatalog(
            tracksById = enrichedTracks,
            albumsById = enrichedAlbums,
            artistsById = rawArtists,
            artistInsertionsById = rawInsertions,
            audioByTrackId = audioMap,
            trackIdsByArtistId = trackIdsByArtistId.mapValues { it.value.toList() },
            albumIdsByArtistId = albumIdsByArtistId.mapValues { it.value.toList() },
        )
    }

    private fun parseTrackPatch(id: String, obj: JsonObject): FcTrackPatch {
        val albumsArr = obj["albums"] as? JsonArray
        val firstAlbum = albumsArr?.firstOrNull() as? JsonObject
        val fcObj = obj["__fckCensor"] as? JsonObject
        val rawCover = obj.str("coverUri") ?: obj.str("ogImage") ?: firstAlbum?.str("coverUri")
        val rawLyrics = fcObj?.str("lyrics")?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { normalizeUrl(it, null) }
        return FcTrackPatch(
            id = id,
            title = obj.str("title"),
            version = obj.str("version"),
            artists = parseArtistRefs(obj["artists"] as? JsonArray),
            albumId = firstAlbum?.str("id"),
            albumTitle = firstAlbum?.let { formatTitleWithVersion(it.str("title"), it.str("version"), "").ifBlank { null } },
            coverUri = rawCover,
            durationMs = obj.longVal("durationMs")?.takeIf { it > 0L },
            lyricsUrl = rawLyrics,
            insertionIndex = fcObj?.intVal("insertionIndex"),
        )
    }

    private fun parseAlbumPatch(id: String, obj: JsonObject): FcAlbumPatch {
        val fcObj = obj["__fckCensor"] as? JsonObject
        val volumes = (obj["volumes"] as? JsonArray)?.map { volEl ->
            (volEl as? JsonArray)?.mapNotNull { itemEl ->
                when (itemEl) {
                    is JsonPrimitive -> itemEl.content.trim().takeIf { it.isNotEmpty() }
                    is JsonObject -> itemEl.str("id")?.trim()?.takeIf { it.isNotEmpty() }
                    else -> null
                }
            }.orEmpty()
        }.orEmpty()
        return FcAlbumPatch(
            id = id,
            title = obj.str("title"),
            version = obj.str("version"),
            coverUri = obj.str("coverUri"),
            year = obj.intVal("year"),
            releaseDate = obj.str("releaseDate"),
            type = obj.str("type"),
            artists = parseArtistRefs(obj["artists"] as? JsonArray),
            volumes = volumes,
            insertionIndex = fcObj?.intVal("insertionIndex"),
            replaceArtistsInAlbumVolumes = fcObj?.boolVal("replaceArtistsInAlbumVolumes") == true,
        )
    }

    private fun parseArtistRefs(arr: JsonArray?): List<ArtistRef> =
        arr?.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj.longVal("id") ?: return@mapNotNull null
            val name = obj.str("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            ArtistRef(id = id, name = name)
        }.orEmpty()

    private fun parseInsertionList(arr: JsonArray?): List<FcInsertionRef> =
        arr?.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val releaseId = obj.str("releaseId")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val index = obj.intVal("index") ?: -1
            FcInsertionRef(releaseId = releaseId, index = index)
        }.orEmpty()

    internal fun normalizeUrl(raw: String, versionParam: String?): String {
        val cleaned = raw.trim()
        val withScheme = when {
            cleaned.startsWith("http://", ignoreCase = true) -> cleaned
            cleaned.startsWith("https://", ignoreCase = true) -> cleaned
            else -> "https://$cleaned"
        }
        val v = versionParam?.trim()?.takeIf { it.isNotEmpty() } ?: return withScheme
        if (withScheme.contains("v=")) return withScheme
        val sep = if (withScheme.contains('?')) '&' else '?'
        return "$withScheme${sep}v=$v"
    }

    internal fun isVersionSupported(el: JsonElement?, current: String = CLIENT_SCHEMA_VERSION): Boolean {
        if (el == null) return true
        return when (el) {
            is JsonArray -> el.any { (it as? JsonPrimitive)?.content?.trim() == current }
            is JsonObject -> {
                val exact = el.str("exact")
                if (exact != null && exact != current) return false
                val min = el.str("min")
                if (min != null && compareSemVer(current, min) < 0) return false
                val max = el.str("max")
                if (max != null && compareSemVer(current, max) > 0) return false
                true
            }
            is JsonPrimitive -> el.content.trim() == current
        }
    }

    private fun compareSemVer(a: String, b: String): Int {
        val pa = a.split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = (pa.getOrElse(i) { 0 }) - (pb.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString || it.longOrNull != null }?.content

    private fun JsonObject.intVal(key: String): Int? =
        (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.content.toIntOrNull() }

    private fun JsonObject.longVal(key: String): Long? =
        (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.content.toLongOrNull() }

    private fun JsonObject.boolVal(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull
}

class FckCensorRepository(
    paths: PlatformPaths,
    httpClient: OkHttpClient,
    private val prefs: AppPreferences,
    autoRefreshOnInit: Boolean = true,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()
    private val cacheFile = File(paths.filesDir, CACHE_FILE_NAME)
    private val etagFile = File(paths.filesDir, ETAG_FILE_NAME)
    private val client = httpClient.newBuilder()
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    private val _catalog = MutableStateFlow(FckCensorCatalog())
    internal val catalogFlow: StateFlow<FckCensorCatalog> = _catalog.asStateFlow()

    private val _status = MutableStateFlow(FckCensorStatus())
    val status: StateFlow<FckCensorStatus> = _status.asStateFlow()

    init {
        scope.launch {
            if (!isEnabled()) return@launch
            loadFromDisk()
            if (autoRefreshOnInit) {
                ensureFresh()
            }
        }
    }

    fun isEnabled(): Boolean = prefs.settings.value.fckCensorEnabled

    fun isTrackAffected(trackId: String): Boolean {
        if (!isEnabled()) return false
        val bareId = trackId.substringBefore(":")
        return _catalog.value.isTrackAffected(bareId)
    }

    fun isAudioReplaced(trackId: String): Boolean {
        if (!isEnabled()) return false
        return _catalog.value.audioByTrackId.containsKey(trackId.substringBefore(":"))
    }

    fun hasLyricsOverride(trackId: String): Boolean {
        if (!isEnabled()) return false
        val bareId = trackId.substringBefore(":")
        return !_catalog.value.tracksById[bareId]?.lyricsUrl.isNullOrBlank()
    }

    fun resolveAudioStreamSource(trackId: String): StreamSource? {
        if (!isEnabled()) return null
        val bareId = trackId.substringBefore(":")
        val audio = _catalog.value.audioByTrackId[bareId] ?: return null
        val pathNoQuery = audio.url.substringBefore('?')
        val codec = when {
            pathNoQuery.endsWith(".flac", ignoreCase = true) -> "flac"
            pathNoQuery.endsWith(".m4a", ignoreCase = true) || pathNoQuery.endsWith(".aac", ignoreCase = true) -> "aac"
            pathNoQuery.endsWith(".ogg", ignoreCase = true) || pathNoQuery.endsWith(".opus", ignoreCase = true) -> "ogg"
            else -> "mp3"
        }
        return StreamSource(
            url = audio.url,
            codec = codec,
            bitrate = 0,
            quality = STREAM_QUALITY_FC,
        )
    }

    suspend fun fetchLyrics(trackId: String): LyricsResult? = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext null
        val bareId = trackId.substringBefore(":")
        val url = _catalog.value.tracksById[bareId]?.lyricsUrl ?: return@withContext null
        val raw = runCatching { fetchText(url) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@withContext null
        val synced = LrcParser.parse(raw)
        if (synced.isNotEmpty()) LyricsResult.Synced(synced) else LyricsResult.Plain(raw)
    }

    fun patchTrack(track: Track): Track {
        if (!isEnabled()) return track
        val catalog = _catalog.value
        val bareId = track.id.substringBefore(":")
        val patch = catalog.tracksById[bareId]
        val audio = catalog.audioByTrackId[bareId]
        if (patch == null && audio == null) return track

        val nextTitle = if (patch?.title != null || patch?.version != null) {
            formatTitleWithVersion(patch.title ?: track.title, patch.version, track.title)
        } else {
            track.title
        }
        val nextRefs = patch?.artists?.ifEmpty { null } ?: track.artistRefs
        val nextArtists = if (patch != null && patch.artists.isNotEmpty()) {
            patch.artists.joinToString(", ") { it.name }
        } else {
            track.artists
        }
        val nextDuration = patch?.durationMs ?: audio?.durationMs ?: track.durationMs
        val nextCover = patch?.coverUri?.takeIf { it.isNotBlank() } ?: track.coverUri
        val nextAlbumId = track.albumId?.takeIf { it.isNotBlank() } ?: patch?.albumId
        val nextAlbumTitle = track.albumTitle?.takeIf { it.isNotBlank() } ?: patch?.albumTitle
        return track.copy(
            title = nextTitle,
            artists = nextArtists,
            artistRefs = nextRefs,
            albumId = nextAlbumId,
            albumTitle = nextAlbumTitle,
            durationMs = if (nextDuration > 0L) nextDuration else track.durationMs,
            coverUri = nextCover,
            available = true,
        )
    }

    fun patchTracks(tracks: List<Track>): List<Track> =
        if (!isEnabled()) tracks else tracks.map(::patchTrack)

    fun buildRestoredTrack(trackId: String): Track? {
        if (!isEnabled()) return null
        val bareId = trackId.substringBefore(":")
        val catalog = _catalog.value
        val patch = catalog.tracksById[bareId]
        val audio = catalog.audioByTrackId[bareId]
        if (patch == null && audio == null) return null
        return Track(
            id = bareId,
            albumId = patch?.albumId,
            title = formatTitleWithVersion(patch?.title, patch?.version, "Трек $bareId"),
            artists = patch?.artists?.joinToString(", ") { it.name }.orEmpty().ifBlank { "Неизвестный исполнитель" },
            artistRefs = patch?.artists.orEmpty(),
            albumTitle = patch?.albumTitle,
            durationMs = patch?.durationMs ?: audio?.durationMs ?: 0L,
            coverUri = patch?.coverUri,
            available = true,
        )
    }

    fun buildRestoredAlbumCrate(albumId: Long): Crate? {
        if (!isEnabled()) return null
        val patch = _catalog.value.albumsById[albumId.toString()] ?: return null
        val artistText = patch.artists.joinToString(", ") { it.name }
        val resolvedYear = patch.year ?: patch.releaseDate?.take(4)?.toIntOrNull()
        val yearSuffix = resolvedYear?.let { " · $it" }.orEmpty()
        val count = patch.volumes.sumOf { it.size }
        return Crate(
            id = "alb_$albumId",
            type = CrateType.ALBUM,
            title = formatTitleWithVersion(patch.title, patch.version, "Альбом"),
            subtitle = "$artistText$yearSuffix".trim(' ', '·'),
            coverUri = patch.coverUri,
            trackCount = count,
            ownerUid = albumId,
            year = resolvedYear,
            releaseDate = patch.releaseDate,
        )
    }

    fun mergeAlbumWithTracks(
        albumId: Long,
        baseCrate: Crate?,
        baseTracks: List<Track>,
    ): Pair<Crate, List<Track>>? {
        val catalog = _catalog.value
        val patch = if (isEnabled()) catalog.albumsById[albumId.toString()] else null
        if (baseCrate == null && patch == null) return null
        val existingById = baseTracks.associateBy { it.id.substringBefore(":") }
        val mergedTracks = if (patch != null && patch.volumes.isNotEmpty()) {
            val orderedIds = patch.volumes.flatten().distinct()
            val ordered = orderedIds.mapNotNull { tid ->
                val raw = existingById[tid] ?: buildRestoredTrack(tid)
                raw?.let(::patchTrack)
            }
            val orderedIdSet = orderedIds.toHashSet()
            val extras = baseTracks.filter { it.id.substringBefore(":") !in orderedIdSet }.map(::patchTrack)
            ordered + extras
        } else {
            patchTracks(baseTracks)
        }

        val resolvedYear = patch?.year ?: patch?.releaseDate?.take(4)?.toIntOrNull() ?: baseCrate?.year
        val artistText = patch?.artists?.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.name }
        val subtitle = if (!artistText.isNullOrBlank()) {
            val yearSuffix = resolvedYear?.let { " · $it" }.orEmpty()
            "$artistText$yearSuffix".trim(' ', '·')
        } else {
            baseCrate?.subtitle.orEmpty()
        }
        val crate = (baseCrate ?: buildRestoredAlbumCrate(albumId) ?: return null).let { c ->
            c.copy(
                title = patch?.title?.let { formatTitleWithVersion(it, patch.version, c.title) } ?: c.title,
                subtitle = subtitle.ifBlank { c.subtitle },
                coverUri = patch?.coverUri?.takeIf { it.isNotBlank() } ?: c.coverUri,
                trackCount = maxOf(mergedTracks.size, c.trackCount),
                year = resolvedYear ?: c.year,
                releaseDate = patch?.releaseDate ?: c.releaseDate,
            )
        }
        return crate to mergedTracks
    }

    suspend fun applyArtistPagePatches(
        artistId: Long,
        data: ArtistPageData,
        hydrateTracks: suspend (List<String>) -> List<Track>,
    ): ArtistPageData {
        if (!isEnabled()) return data
        val catalog = _catalog.value
        val key = artistId.toString()
        val artistPatch = catalog.artistsById[key]
        val insertions = catalog.artistInsertionsById[key]

        // 1. Resolve all restored/inserted track IDs for this artist
        val existingIds = data.popularTracks.mapTo(HashSet()) { it.id.substringBefore(":") }
        val extraTrackRefs = buildList {
            artistPatch?.popularTrackIds.orEmpty().forEach { add(FcInsertionRef(it, 0)) }
            insertions?.tracks.orEmpty().forEach(::add)
            catalog.trackIdsByArtistId[artistId].orEmpty().forEach { add(FcInsertionRef(it, -1)) }
        }.distinctBy { it.releaseId }
        val missingIdsToFetch = extraTrackRefs.map { it.releaseId }.filter { it !in existingIds && !catalog.tracksById.containsKey(it) }
        val hydratedMap = if (missingIdsToFetch.isNotEmpty()) {
            runCatching { hydrateTracks(missingIdsToFetch) }.getOrDefault(emptyList())
                .associateBy { it.id.substringBefore(":") }
        } else {
            emptyMap()
        }

        val combinedTracks = patchTracks(data.popularTracks).toMutableList()
        val combinedIdSet = combinedTracks.mapTo(HashSet()) { it.id.substringBefore(":") }
        for (ref in extraTrackRefs) {
            if (!combinedIdSet.add(ref.releaseId)) continue
            val t = hydratedMap[ref.releaseId]?.let(::patchTrack) ?: buildRestoredTrack(ref.releaseId) ?: continue
            if (ref.index in 0..combinedTracks.size) {
                combinedTracks.add(ref.index, t)
            } else {
                combinedTracks.add(t)
            }
        }
        val finalPopular = if (!artistPatch?.popularTrackIds.isNullOrEmpty()) {
            val rank = artistPatch!!.popularTrackIds.withIndex().associate { (idx, tid) -> tid to idx }
            combinedTracks.sortedWith(compareBy<Track> { rank[it.id.substringBefore(":")] ?: Int.MAX_VALUE })
        } else {
            combinedTracks
        }

        // 2. Resolve restored/inserted albums for this artist
        val existingAlbumIds = data.albums.mapNotNullTo(HashSet()) { it.ownerUid?.toString() }
        val albumRefs = buildList {
            insertions?.albums.orEmpty().forEach(::add)
            catalog.albumIdsByArtistId[artistId].orEmpty().forEach { add(FcInsertionRef(it, -1)) }
        }.distinctBy { it.releaseId }

        val combinedAlbums = data.albums.toMutableList()
        var addedExplicitAlbum = false
        for (ref in albumRefs) {
            if (ref.releaseId in existingAlbumIds) continue
            val aid = ref.releaseId.toLongOrNull() ?: continue
            val crate = buildRestoredAlbumCrate(aid) ?: continue
            if (ref.index in 0..combinedAlbums.size) {
                combinedAlbums.add(ref.index, crate)
                addedExplicitAlbum = true
            } else {
                combinedAlbums.add(crate)
            }
        }
        val finalAlbums = if (addedExplicitAlbum) combinedAlbums else combinedAlbums.sortedWith(::compareAlbumsNewestFirst)

        return data.copy(
            popularTracks = finalPopular,
            albums = finalAlbums,
        )
    }

    suspend fun applyArtistTracksPagePatches(
        artistId: Long,
        page: Int,
        tracks: List<Track>,
        hydrateTracks: suspend (List<String>) -> List<Track>,
    ): List<Track> {
        if (!isEnabled()) return tracks
        val patched = patchTracks(tracks).toMutableList()
        if (page != 0) return patched

        val catalog = _catalog.value
        val candidateIds = catalog.trackIdsByArtistId[artistId].orEmpty()
        if (candidateIds.isEmpty()) return patched
        val present = patched.mapTo(HashSet()) { it.id.substringBefore(":") }
        val missingMetadata = candidateIds.filter { it !in present && !catalog.tracksById.containsKey(it) }
        val hydratedMap = if (missingMetadata.isNotEmpty()) {
            runCatching { hydrateTracks(missingMetadata) }.getOrDefault(emptyList())
                .associateBy { it.id.substringBefore(":") }
        } else {
            emptyMap()
        }
        val additions = candidateIds.mapNotNull { tid ->
            if (tid in present) null
            else hydratedMap[tid]?.let(::patchTrack) ?: buildRestoredTrack(tid)
        }
        return (additions + patched).distinctBy { it.id.substringBefore(":") }
    }

    fun augmentSearchResults(query: String, type: String, current: GlobalSearchResults): GlobalSearchResults {
        if (!isEnabled()) return current
        val q = query.trim().lowercase()
        if (q.length < 2) return current

        val patchedTracks = patchTracks(current.tracks)
        val includeTracks = type == "all" || type == "track"
        val includeAlbums = type == "all" || type == "album"
        val catalog = _catalog.value

        val existingTrackIds = patchedTracks.mapTo(HashSet()) { it.id.substringBefore(":") }
        val extraTracks = if (includeTracks) {
            catalog.tracksById.keys.asSequence()
                .filter { it !in existingTrackIds }
                .mapNotNull { buildRestoredTrack(it) }
                .filter { tr ->
                    tr.title.lowercase().contains(q) || tr.artists.lowercase().contains(q)
                }
                .take(25)
                .toList()
        } else {
            emptyList()
        }

        val existingAlbumIds = current.albums.mapNotNullTo(HashSet()) { it.ownerUid?.toString() }
        val extraAlbums = if (includeAlbums) {
            catalog.albumsById.keys.asSequence()
                .filter { it !in existingAlbumIds }
                .mapNotNull { aid -> aid.toLongOrNull()?.let(::buildRestoredAlbumCrate) }
                .filter { alb ->
                    alb.title.lowercase().contains(q) || alb.subtitle.lowercase().contains(q)
                }
                .take(15)
                .toList()
        } else {
            emptyList()
        }

        return current.copy(
            tracks = (patchedTracks + extraTracks).distinctBy { it.id.substringBefore(":") },
            albums = (current.albums + extraAlbums).distinctBy { it.id },
        )
    }

    suspend fun ensureFresh(minIntervalMs: Long = REFRESH_INTERVAL_MS) {
        if (!isEnabled()) return
        val curStatus = _status.value
        if (curStatus.lastUpdatedAtMs == 0L || System.currentTimeMillis() - curStatus.lastUpdatedAtMs >= minIntervalMs) {
            refreshInternal(force = false)
        }
    }

    suspend fun forceRefresh(): Result<FckCensorStatus> = refreshInternal(force = true)

    private suspend fun refreshInternal(force: Boolean): Result<FckCensorStatus> = refreshMutex.withLock {
        withContext(Dispatchers.IO) {
            _status.update { it.copy(isRefreshing = true, lastError = null) }
            try {
                val url = resolveListUrl()
                val currentEtag = if (!force && etagFile.isFile) {
                    runCatching { etagFile.readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
                val reqBuilder = Request.Builder().url(url).get()
                if (currentEtag != null) {
                    reqBuilder.header("If-None-Match", currentEtag)
                }
                client.newCall(reqBuilder.build()).await().use { response ->
                    when {
                        response.code == 304 && _catalog.value.tracksById.isNotEmpty() -> {
                            val now = System.currentTimeMillis()
                            val next = _status.value.copy(
                                isRefreshing = false,
                                lastUpdatedAtMs = now,
                                lastError = null,
                            )
                            _status.value = next
                            Result.success(next)
                        }
                        response.isSuccessful -> {
                            val bodyText = response.body?.string().orEmpty()
                            if (bodyText.isBlank()) error("Empty F_ckCensor response")
                            val parsed = FckCensorParser.parse(bodyText)
                            writeAtomic(cacheFile, bodyText)
                            val newEtag = response.header("ETag")?.trim()
                            if (!newEtag.isNullOrBlank()) {
                                writeAtomic(etagFile, newEtag)
                            }
                            _catalog.value = parsed
                            val next = FckCensorStatus(
                                tracksCount = parsed.tracksById.size,
                                albumsCount = parsed.albumsById.size,
                                replacementsCount = parsed.audioByTrackId.size,
                                isRefreshing = false,
                                lastUpdatedAtMs = System.currentTimeMillis(),
                                lastError = null,
                            )
                            _status.value = next
                            Result.success(next)
                        }
                        else -> error("HTTP ${response.code}")
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                val next = _status.value.copy(
                    isRefreshing = false,
                    lastError = err.message ?: "Refresh failed",
                )
                _status.value = next
                Result.failure(err)
            }
        }
    }

    private fun resolveListUrl(): String {
        val mirror = prefs.settings.value.fckCensorMirrorUrl.trim()
        return if (mirror.isNotEmpty()) FckCensorParser.normalizeUrl(mirror, null) else DEFAULT_LIST_URL
    }

    private fun loadFromDisk() {
        if (!cacheFile.isFile) return
        runCatching {
            val raw = cacheFile.readText()
            val parsed = FckCensorParser.parse(raw)
            _catalog.value = parsed
            _status.value = FckCensorStatus(
                tracksCount = parsed.tracksById.size,
                albumsCount = parsed.albumsById.size,
                replacementsCount = parsed.audioByTrackId.size,
                lastUpdatedAtMs = cacheFile.lastModified(),
            )
        }
    }

    private suspend fun fetchText(url: String): String {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).await().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return resp.body?.string().orEmpty()
        }
    }

    private fun writeAtomic(target: File, content: String) {
        runCatching {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(content)
            runCatching {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }.onFailure {
                Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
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
        })
    }

    companion object {
        const val DEFAULT_LIST_URL = "https://raw.githubusercontent.com/fcensor-data/FkCensorData/refs/heads/main/list_v2.json"
        const val STREAM_QUALITY_FC = "fc"
        const val REFRESH_INTERVAL_MS = 15L * 60_000L
        private const val CACHE_FILE_NAME = "fck_censor_list_v2.json"
        private const val ETAG_FILE_NAME = "fck_censor_list_v2.etag"
    }
}
