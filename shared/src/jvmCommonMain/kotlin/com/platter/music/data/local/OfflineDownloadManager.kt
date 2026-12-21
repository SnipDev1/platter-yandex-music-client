package com.platter.music.data.local

import com.platter.music.data.api.YandexMusicApi
import com.platter.music.data.repository.FckCensorRepository
import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.LyricsSourceKind
import com.platter.music.domain.model.StreamSource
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
    private val fckCensor: FckCensorRepository? = null,
) {
    @Volatile
    var uploadedTrackStreamResolver: (suspend (String) -> StreamSource?)? = null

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

    suspend fun cacheTrackLyrics(trackId: String, result: LyricsResult, source: String = "yandex") {
        if (!SAFE_TRACK_ID_REGEX.matches(trackId)) return
        when (result) {
            is LyricsResult.Synced -> dao.upsertTrackLyrics(
                TrackLyricsEntity(
                    trackId = trackId,
                    isSynced = true,
                    linesJson = lyricsJson.encodeToString(result.lines),
                    fullText = "",
                    source = source,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
            is LyricsResult.Plain -> dao.upsertTrackLyrics(
                TrackLyricsEntity(
                    trackId = trackId,
                    isSynced = false,
                    linesJson = "[]",
                    fullText = result.text,
                    source = source,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
            LyricsResult.Unavailable -> Unit
        }
    }

    fun decodeCachedLyrics(entity: TrackLyricsEntity): LyricsResult? {
        val rawSource = entity.source.orEmpty()
        val (kind, label, customId) = parseCachedSource(rawSource)
        return when {
            entity.isSynced -> {
                val lines = runCatching { lyricsJson.decodeFromString<List<LrcLine>>(entity.linesJson) }
                    .getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                lines?.let { LyricsResult.Synced(it, sourceKind = kind, sourceLabel = label, customEntryId = customId) }
            }
            entity.fullText.isNotBlank() -> LyricsResult.Plain(
                entity.fullText,
                sourceKind = kind,
                sourceLabel = label,
                customEntryId = customId,
            )
            else -> null
        }
    }

    private fun parseCachedSource(raw: String): Triple<LyricsSourceKind, String?, Long?> = when {
        raw == "personal" -> Triple(LyricsSourceKind.PERSONAL, null, null)
        raw.startsWith("custom:") -> {
            val rest = raw.removePrefix("custom:")
            val idStr = rest.substringBefore(":")
            val author = rest.substringAfter(":", "").takeIf { it.isNotBlank() }
            Triple(LyricsSourceKind.CUSTOM, author, idStr.toLongOrNull())
        }
        raw == "whisper" -> Triple(LyricsSourceKind.AI, "AI", null)
        raw == "lrclib" -> Triple(LyricsSourceKind.LRCLIB, "LRCLIB", null)
        else -> Triple(LyricsSourceKind.OFFICIAL, null, null)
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
        val urls = listOfNotNull(track.coverUrl(600), track.coverUrl(400), track.coverUrl(200)).distinct()
        val firstUrl = urls.firstOrNull() ?: return null
        val key = canonicalCoverKey(firstUrl) ?: return null
        val target = File(offlineCoversDir, "$key.img")
        val canonical = runCatching { target.canonicalFile }.getOrNull() ?: return null
        if (!canonical.toPath().startsWith(offlineCoversBasePath)) return null
        if (canonical.isFile && canonical.length() > 0L) {
            availableCoverKeys.add(key)
            return canonical.absolutePath
        }
        for (url in urls) {
            val tmp = File(offlineCoversDir, "$key.${UUID.randomUUID()}.tmp")
            val saved = try {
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
                true
            } catch (ce: CancellationException) {
                tmp.delete()
                throw ce
            } catch (_: Throwable) {
                tmp.delete()
                false
            }
            if (saved) return canonical.absolutePath
        }
        return null
    }

    private suspend fun downloadSingleTrack(track: Track, quality: AudioQuality) {
        if (!SAFE_TRACK_ID_REGEX.matches(track.id)) return
        _progress.update { it + (track.id to 0.02f) }
        var tmpFile: File? = null
        var activeCall: Call? = null
        try {
            dao.insertTracksIgnore(listOf(track.toEntity()))
            val prevOffline = dao.getOfflineFile(track.id)
            val tmp = resolveOfflineFile("${track.id}.${UUID.randomUUID()}.tmp")
            tmpFile = tmp

            suspend fun downloadSourceToTmp(src: StreamSource) {
                if (tmp.exists()) tmp.delete()
                val request = Request.Builder().url(src.url).get().build()
                val newCall = api.httpClient.newCall(request)
                activeCall = newCall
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
            }

            val isUploaded = track.id.startsWith("up_")
            val usedSource = if (isUploaded) {
                val upSrc = uploadedTrackStreamResolver?.invoke(track.id)
                    ?: error("Uploaded track stream unavailable")
                downloadSourceToTmp(upSrc)
                upSrc
            } else {
                val fcSource = fckCensor?.resolveAudioStreamSource(track.id)
                if (fcSource != null) {
                    try {
                        downloadSourceToTmp(fcSource)
                        fcSource
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        val yandexSource = api.resolveStreamSource(track.id, quality)
                        downloadSourceToTmp(yandexSource)
                        yandexSource
                    }
                } else {
                    val yandexSource = api.resolveStreamSource(track.id, quality)
                    downloadSourceToTmp(yandexSource)
                    yandexSource
                }
            }

            if (tmp.length() <= 0L) error("Zero-byte offline download")
            val (finalCodec, ext) = if (isUploaded || usedSource.quality == FckCensorRepository.STREAM_QUALITY_FC) {
                sniffCodecAndExtension(tmp, usedSource.codec)
            } else {
                val e = when {
                    usedSource.codec.contains("flac", ignoreCase = true) && !usedSource.codec.contains("mp4") -> "flac"
                    usedSource.codec.contains("mp4") || usedSource.codec.contains("aac") -> "m4a"
                    usedSource.codec.contains("ogg") || usedSource.codec.contains("opus") -> "ogg"
                    else -> "mp3"
                }
                usedSource.codec to e
            }
            val finalFile = resolveOfflineFile("${track.id}.$ext")
            Files.move(tmp.toPath(), finalFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            val finalSize = finalFile.length()
            if (finalSize <= 0L) error("Zero-byte offline file")
            val coverPath = runCatching { downloadCoverForTrack(track) }.getOrNull()
            runCatching {
                val cachedLyrics = dao.getTrackLyrics(track.id)
                val keepUserOverride = cachedLyrics?.source == "personal" || cachedLyrics?.source?.startsWith("custom:") == true
                if (!keepUserOverride) {
                    val fcLyrics = if (!isUploaded) fckCensor?.fetchLyrics(track.id) else null
                    if (fcLyrics != null) {
                        cacheTrackLyrics(track.id, fcLyrics, source = "fckcensor")
                    } else if (cachedLyrics == null && !isUploaded) {
                        val lyrics = api.getTrackLyrics(track.id)
                        cacheTrackLyrics(track.id, lyrics, source = "yandex")
                    }
                }
            }
            dao.upsertOfflineFile(
                OfflineFileEntity(
                    trackId = track.id,
                    localPath = finalFile.absolutePath,
                    codec = finalCodec,
                    sizeBytes = finalSize,
                    downloadedAtMs = System.currentTimeMillis(),
                    coverPath = coverPath,
                ),
            )
            if (prevOffline != null && prevOffline.localPath != finalFile.absolutePath) {
                runCatching { File(prevOffline.localPath).delete() }
            }
        } catch (ce: CancellationException) {
            activeCall?.cancel()
            tmpFile?.delete()
            throw ce
        } catch (_: Throwable) {
            activeCall?.cancel()
            tmpFile?.delete()
        } finally {
            _progress.update { it - track.id }
        }
    }

    private fun sniffCodecAndExtension(file: File, fallbackCodec: String): Pair<String, String> {
        val header = ByteArray(12)
        val n = runCatching {
            file.inputStream().use { it.read(header) }
        }.getOrDefault(0)
        return when {
            n >= 4 && header[0] == 'f'.code.toByte() && header[1] == 'L'.code.toByte() && header[2] == 'a'.code.toByte() && header[3] == 'C'.code.toByte() ->
                "flac" to "flac"
            n >= 8 && header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() && header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte() ->
                "aac" to "m4a"
            n >= 4 && header[0] == 'O'.code.toByte() && header[1] == 'g'.code.toByte() && header[2] == 'g'.code.toByte() && header[3] == 'S'.code.toByte() ->
                "ogg" to "ogg"
            fallbackCodec.contains("flac", ignoreCase = true) -> "flac" to "flac"
            fallbackCodec.contains("aac", ignoreCase = true) -> "aac" to "m4a"
            fallbackCodec.contains("ogg", ignoreCase = true) -> "ogg" to "ogg"
            else -> "mp3" to "mp3"
        }
    }

    internal companion object {
        val SAFE_TRACK_ID_REGEX = Regex("^[A-Za-z0-9:_-]{1,64}$")
        val SIZE_SUFFIX_REGEX = Regex("/(?:%%|orig|m?\\d+x\\d+)$", RegexOption.IGNORE_CASE)
        private val HEX_CHARS = charArrayOf('0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'a', 'b', 'c', 'd', 'e', 'f')
        private val SHA256_TL = ThreadLocal.withInitial { MessageDigest.getInstance("SHA-256") }

        fun canonicalCoverKey(rawUrlOrUri: String): String? {
            val trimmed = rawUrlOrUri.trim()
            val afterScheme = when {
                trimmed.startsWith("https://") -> trimmed.substring(8)
                trimmed.startsWith("http://") -> trimmed.substring(7)
                else -> trimmed
            }
            val qIdx = afterScheme.indexOf('?')
            val hIdx = afterScheme.indexOf('#')
            val cutEnd = when {
                qIdx >= 0 && hIdx >= 0 -> minOf(qIdx, hIdx)
                qIdx >= 0 -> qIdx
                hIdx >= 0 -> hIdx
                else -> afterScheme.length
            }
            var end = cutEnd
            while (end > 0 && afterScheme[end - 1] == '/') end--
            if (end == 0) return null
            val stripped = afterScheme.substring(0, end)
            val normalized = stripped.replace(SIZE_SUFFIX_REGEX, "").trimEnd('/')
            if (normalized.isBlank()) return null
            val md = SHA256_TL.get() ?: MessageDigest.getInstance("SHA-256").also { SHA256_TL.set(it) }
            md.reset()
            val digest = md.digest(normalized.toByteArray(Charsets.UTF_8))
            val out = CharArray(24)
            for (i in 0 until 12) {
                val v = digest[i].toInt() and 0xFF
                out[i * 2] = HEX_CHARS[v ushr 4]
                out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
            }
            return String(out)
        }
    }
}
