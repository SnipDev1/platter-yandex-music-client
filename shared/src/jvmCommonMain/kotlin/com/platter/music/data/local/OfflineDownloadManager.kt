package com.platter.music.data.local

import com.platter.music.data.api.YandexMusicApi
import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.Track
import com.platter.music.platform.PlatformPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

/**
 * Downloads audio streams into private app storage (`filesDir/offline_audio`) for offline playback,
 * alongside deduplicated offline covers and cached lyrics.
 */
class OfflineDownloadManager(
    private val paths: PlatformPaths,
    private val api: YandexMusicApi,
    private val dao: PlatterDao,
    private val prefs: AppPreferences,
) {
    private val offlineDir by lazy { File(paths.filesDir, "offline_audio").apply { mkdirs() } }
    private val offlineBasePath by lazy { offlineDir.canonicalFile.toPath() }
    private val offlineCoversDir by lazy { File(paths.filesDir, "offline_covers").apply { mkdirs() } }
    private val offlineCoversBasePath by lazy { offlineCoversDir.canonicalFile.toPath() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val downloadSemaphore = Semaphore(3)
    private val availableCoverKeys = ConcurrentHashMap.newKeySet<String>()
    private val coverIndexReady = AtomicBoolean(false)
    private val lyricsJson = Json { ignoreUnknownKeys = true }

    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

    val offlineTrackIds: Flow<List<String>> = dao.observeOfflineTrackIds()
    val totalOfflineBytes: Flow<Long> = dao.observeTotalOfflineBytes()

    init {
        scope.launch {
            runCatching {
                offlineDir.listFiles { _, name -> name.endsWith(".tmp") }?.forEach { it.delete() }
                offlineCoversDir.listFiles()?.forEach { f ->
                    when {
                        f.name.endsWith(".tmp") -> f.delete()
                        f.isFile && f.name.endsWith(".img") && f.length() > 0L ->
                            availableCoverKeys.add(f.nameWithoutExtension)
                    }
                }
            }
            coverIndexReady.set(true)
        }
    }

    suspend fun getLocalFileIfReady(trackId: String): OfflineFileEntity? {
        val entity = dao.getOfflineFile(trackId) ?: return null
        val file = File(entity.localPath)
        return if (file.exists() && file.length() > 0L) entity else null
    }

    fun enqueueTrack(track: Track) {
        if (!SAFE_TRACK_ID_REGEX.matches(track.id)) return
        if (activeJobs.containsKey(track.id)) return
        val job = scope.launch {
            try {
                downloadSemaphore.withPermit {
                    downloadSingleTrack(track, prefs.settings.value.audioQuality)
                }
            } finally {
                activeJobs.remove(track.id)
            }
        }
        val prev = activeJobs.putIfAbsent(track.id, job)
        if (prev != null) job.cancel()
    }

    fun enqueueCrate(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        scope.launch {
            val quality = prefs.settings.value.audioQuality
            val readyTrackIds = dao.getAllOfflineFiles()
                .filter { ent ->
                    val f = File(ent.localPath)
                    f.exists() && f.length() > 0L
                }
                .mapTo(HashSet()) { it.trackId }
            coroutineScope {
                tracks.forEach { track ->
                    if (
                        SAFE_TRACK_ID_REGEX.matches(track.id) &&
                        !readyTrackIds.contains(track.id) &&
                        !activeJobs.containsKey(track.id)
                    ) {
                        val job = launch {
                            try {
                                downloadSemaphore.withPermit {
                                    downloadSingleTrack(track, quality)
                                }
                            } finally {
                                activeJobs.remove(track.id)
                            }
                        }
                        if (activeJobs.putIfAbsent(track.id, job) != null) {
                            job.cancel()
                        }
                    }
                }
            }
        }
    }

    suspend fun removeTrack(trackId: String) = withContext(Dispatchers.IO) {
        activeJobs.remove(trackId)?.cancel()
        _progress.update { it - trackId }
        val existing = dao.getOfflineFile(trackId)
        if (existing != null) {
            File(existing.localPath).delete()
            dao.deleteOfflineFile(trackId)
            val coverPath = existing.coverPath
            if (!coverPath.isNullOrBlank()) {
                val stillReferenced = dao.hasOtherOfflineCover(coverPath, trackId)
                if (!stillReferenced) {
                    runCatching {
                        val f = File(coverPath).canonicalFile
                        if (f.toPath().startsWith(offlineCoversBasePath)) {
                            availableCoverKeys.remove(f.nameWithoutExtension)
                            f.delete()
                        }
                    }
                }
            }
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        scope.coroutineContext.cancelChildren()
        activeJobs.clear()
        availableCoverKeys.clear()
        _progress.value = emptyMap()
        offlineDir.listFiles()?.forEach { it.delete() }
        offlineCoversDir.listFiles()?.forEach { it.delete() }
        dao.clearOfflineFiles()
        dao.clearAllTrackLyrics()
    }

    fun resolveOfflineCoverFile(rawUrlOrUri: String): File? {
        val key = canonicalCoverKey(rawUrlOrUri) ?: return null
        if (!availableCoverKeys.contains(key)) {
            if (coverIndexReady.get()) return null
            val early = File(paths.filesDir, "offline_covers/$key.img")
            if (early.isFile && early.length() > 0L) {
                availableCoverKeys.add(key)
                return early
            }
            return null
        }
        val candidate = File(paths.filesDir, "offline_covers/$key.img")
        return if (candidate.isFile && candidate.length() > 0L) {
            candidate
        } else {
            availableCoverKeys.remove(key)
            null
        }
    }

    fun findOfflineCoverFile(rawUrlOrUri: String): File? = resolveOfflineCoverFile(rawUrlOrUri)

    suspend fun cacheTrackLyrics(trackId: String, result: LyricsResult) {
        if (!SAFE_TRACK_ID_REGEX.matches(trackId)) return
        when (result) {
            is LyricsResult.Synced -> dao.upsertTrackLyrics(
                TrackLyricsEntity(
                    trackId = trackId,
                    isSynced = true,
                    linesJson = lyricsJson.encodeToString(result.lines),
                    fullText = "",
                    source = "yandex",
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
            is LyricsResult.Plain -> dao.upsertTrackLyrics(
                TrackLyricsEntity(
                    trackId = trackId,
                    isSynced = false,
                    linesJson = "[]",
                    fullText = result.text,
                    source = "yandex",
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
            LyricsResult.Unavailable -> Unit
        }
    }

    fun decodeCachedLyrics(entity: TrackLyricsEntity): LyricsResult? = when {
        entity.isSynced -> {
            val lines = runCatching { lyricsJson.decodeFromString<List<LrcLine>>(entity.linesJson) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
            lines?.let { LyricsResult.Synced(it) }
        }
        entity.fullText.isNotBlank() -> LyricsResult.Plain(entity.fullText)
        else -> null
    }

    private fun resolveOfflineFile(name: String): File {
        val candidate = File(offlineDir, name)
        require(candidate.canonicalFile.toPath().startsWith(offlineBasePath)) { "Invalid offline path" }
        return candidate
    }

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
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

    private suspend fun downloadCoverForTrack(track: Track): String? {
        val url = track.coverUrl(600) ?: return null
        val key = canonicalCoverKey(url) ?: return null
        val target = File(offlineCoversDir, "$key.img")
        val canonical = runCatching { target.canonicalFile }.getOrNull() ?: return null
        if (!canonical.toPath().startsWith(offlineCoversBasePath)) return null
        if (canonical.isFile && canonical.length() > 0L) {
            availableCoverKeys.add(key)
            return canonical.absolutePath
        }
        val tmp = File(offlineCoversDir, "$key.${UUID.randomUUID()}.tmp")
        return try {
            val req = Request.Builder().url(url).get().build()
            api.httpClient.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Empty cover body")
                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { output -> input.copyTo(output) }
                }
            }
            if (tmp.length() <= 0L) error("Zero-byte cover")
            runCatching {
                Files.move(tmp.toPath(), canonical.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }.onFailure {
                Files.move(tmp.toPath(), canonical.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            availableCoverKeys.add(key)
            canonical.absolutePath
        } catch (ce: CancellationException) {
            tmp.delete()
            throw ce
        } catch (_: Throwable) {
            tmp.delete()
            null
        }
    }

    private suspend fun downloadSingleTrack(track: Track, quality: AudioQuality) {
        if (!SAFE_TRACK_ID_REGEX.matches(track.id)) return
        _progress.update { it + (track.id to 0.02f) }
        var tmpFile: File? = null
        var call: Call? = null
        try {
            dao.insertTracksIgnore(listOf(track.toEntity()))
            val prevOffline = dao.getOfflineFile(track.id)
            val source = api.resolveStreamSource(track.id, quality)
            val ext = when {
                source.codec.contains("flac", ignoreCase = true) && !source.codec.contains("mp4") -> "flac"
                source.codec.contains("mp4") || source.codec.contains("aac") -> "m4a"
                else -> "mp3"
            }
            val tmp = resolveOfflineFile("${track.id}.${UUID.randomUUID()}.tmp")
            tmpFile = tmp
            val finalFile = resolveOfflineFile("${track.id}.$ext")

            val request = Request.Builder().url(source.url).get().build()
            val newCall = api.httpClient.newCall(request)
            call = newCall
            newCall.awaitResponse().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body ?: error("Empty download body")
                val total = body.contentLength()
                val minFreeBytes = maxOf(total, 0L) + 32L * 1024L * 1024L
                if (offlineDir.usableSpace < minFreeBytes) error("Insufficient storage space")
                var copied = 0L
                var lastPct = 0.02f
                var lastEmitMs = System.currentTimeMillis()
                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            if (total > 0L) {
                                val pct = (copied.toFloat() / total.toFloat()).coerceIn(0.05f, 0.99f)
                                val now = System.currentTimeMillis()
                                if (abs(pct - lastPct) >= 0.02f || now - lastEmitMs >= 100L) {
                                    lastPct = pct
                                    lastEmitMs = now
                                    _progress.update { it + (track.id to pct) }
                                }
                            }
                        }
                    }
                }
                if (total > 0L && copied != total) error("Incomplete offline download ($copied/$total)")
            }

            if (tmp.length() <= 0L) error("Zero-byte offline download")
            Files.move(tmp.toPath(), finalFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            val finalSize = finalFile.length()
            if (finalSize <= 0L) error("Zero-byte offline file")
            val coverPath = runCatching { downloadCoverForTrack(track) }.getOrNull()
            runCatching {
                if (dao.getTrackLyrics(track.id) == null) {
                    val lyrics = api.getTrackLyrics(track.id)
                    cacheTrackLyrics(track.id, lyrics)
                }
            }
            dao.upsertOfflineFile(
                OfflineFileEntity(
                    trackId = track.id,
                    localPath = finalFile.absolutePath,
                    codec = source.codec,
                    sizeBytes = finalSize,
                    downloadedAtMs = System.currentTimeMillis(),
                    coverPath = coverPath,
                ),
            )
            if (prevOffline != null && prevOffline.localPath != finalFile.absolutePath) {
                runCatching { File(prevOffline.localPath).delete() }
            }
        } catch (ce: CancellationException) {
            call?.cancel()
            tmpFile?.delete()
            throw ce
        } catch (_: Throwable) {
            call?.cancel()
            tmpFile?.delete()
        } finally {
            _progress.update { it - track.id }
        }
    }

    internal companion object {
        val SAFE_TRACK_ID_REGEX = Regex("^[A-Za-z0-9:_-]{1,64}$")
        val SIZE_SUFFIX_REGEX = Regex("/(?:%%|orig|m?\\d+x\\d+)$", RegexOption.IGNORE_CASE)

        fun canonicalCoverKey(rawUrlOrUri: String): String? {
            val stripped = rawUrlOrUri.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('?')
                .substringBefore('#')
                .trimEnd('/')
            val normalized = stripped.replace(SIZE_SUFFIX_REGEX, "").trimEnd('/')
            if (normalized.isBlank()) return null
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(normalized.toByteArray(Charsets.UTF_8))
            return digest.take(12).joinToString("") { b -> "%02x".format(b.toInt() and 0xFF) }
        }
    }
}
