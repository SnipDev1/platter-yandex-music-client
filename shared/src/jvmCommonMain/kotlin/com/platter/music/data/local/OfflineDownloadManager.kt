package com.platter.music.data.local

import com.platter.music.data.api.YandexMusicApi
import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.Track
import com.platter.music.platform.PlatformPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Downloads audio streams into private app storage (`filesDir/offline_audio`) for offline playback.
 */
class OfflineDownloadManager(
    paths: PlatformPaths,
    private val api: YandexMusicApi,
    private val dao: PlatterDao,
    private val prefs: AppPreferences,
) {
    private val offlineDir by lazy { File(paths.filesDir, "offline_audio").apply { mkdirs() } }
    private val offlineBasePath by lazy { offlineDir.canonicalFile.toPath() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeTrackIds = ConcurrentHashMap.newKeySet<String>()

    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()

    val offlineTrackIds: Flow<List<String>> = dao.observeOfflineTrackIds()
    val totalOfflineBytes: Flow<Long> = dao.observeTotalOfflineBytes()

    suspend fun getLocalFileIfReady(trackId: String): OfflineFileEntity? {
        val entity = dao.getOfflineFile(trackId) ?: return null
        val file = File(entity.localPath)
        return if (file.exists() && file.length() > 0L) entity else null
    }

    fun enqueueTrack(track: Track) {
        if (!SAFE_TRACK_ID_REGEX.matches(track.id)) return
        if (!activeTrackIds.add(track.id)) return
        scope.launch {
            try {
                downloadSingleTrack(track, prefs.settings.value.audioQuality)
            } finally {
                activeTrackIds.remove(track.id)
            }
        }
    }

    fun enqueueCrate(tracks: List<Track>) {
        scope.launch {
            val quality = prefs.settings.value.audioQuality
            tracks.forEach { track ->
                if (SAFE_TRACK_ID_REGEX.matches(track.id) &&
                    getLocalFileIfReady(track.id) == null &&
                    activeTrackIds.add(track.id)
                ) {
                    try {
                        downloadSingleTrack(track, quality)
                    } finally {
                        activeTrackIds.remove(track.id)
                    }
                }
            }
        }
    }

    suspend fun removeTrack(trackId: String) = withContext(Dispatchers.IO) {
        val existing = dao.getOfflineFile(trackId)
        if (existing != null) {
            File(existing.localPath).delete()
            dao.deleteOfflineFile(trackId)
        }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        scope.coroutineContext.cancelChildren()
        activeTrackIds.clear()
        _progress.value = emptyMap()
        offlineDir.listFiles()?.forEach { it.delete() }
        dao.clearOfflineFiles()
    }

    private fun resolveOfflineFile(name: String): File {
        val candidate = File(offlineDir, name)
        require(candidate.canonicalFile.toPath().startsWith(offlineBasePath)) { "Invalid offline path" }
        return candidate
    }

    private suspend fun downloadSingleTrack(track: Track, quality: AudioQuality) {
        if (!SAFE_TRACK_ID_REGEX.matches(track.id)) return
        _progress.update { it + (track.id to 0.02f) }
        var tmpFile: File? = null
        try {
            dao.insertTracksIgnore(listOf(track.toEntity()))
            val source = api.resolveStreamSource(track.id, quality)
            val ext = when {
                source.codec.contains("flac", ignoreCase = true) && !source.codec.contains("mp4") -> "flac"
                source.codec.contains("mp4") || source.codec.contains("aac") -> "m4a"
                else -> "mp3"
            }
            val tmp = resolveOfflineFile("${track.id}.tmp")
            tmpFile = tmp
            val finalFile = resolveOfflineFile("${track.id}.$ext")

            val request = Request.Builder().url(source.url).get().build()
            api.httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body ?: error("Empty download body")
                val total = body.contentLength()
                var copied = 0L
                var lastPct = 0.02f
                var lastEmitMs = System.currentTimeMillis()
                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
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

            Files.move(tmp.toPath(), finalFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            dao.upsertOfflineFile(
                OfflineFileEntity(
                    trackId = track.id,
                    localPath = finalFile.absolutePath,
                    codec = source.codec,
                    sizeBytes = finalFile.length(),
                    downloadedAtMs = System.currentTimeMillis(),
                ),
            )
        } catch (ce: CancellationException) {
            tmpFile?.delete()
            throw ce
        } catch (_: Throwable) {
            tmpFile?.delete()
        } finally {
            _progress.update { it - track.id }
        }
    }

    private companion object {
        val SAFE_TRACK_ID_REGEX = Regex("^[A-Za-z0-9:_-]{1,64}$")
    }
}
