package com.platter.music.data.local

import com.platter.music.data.api.YandexMusicApi
import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.Track
import com.platter.music.platform.PlatformPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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

/**
 * Downloads audio streams into private app storage (`filesDir/offline_audio`) for offline playback.
 */
class OfflineDownloadManager(
    paths: PlatformPaths,
    private val api: YandexMusicApi,
    private val dao: PlatterDao,
    private val prefs: AppPreferences,
) {
    private val offlineDir = File(paths.filesDir, "offline_audio").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        if (_progress.value.containsKey(track.id)) return
        scope.launch {
            downloadSingleTrack(track, prefs.settings.value.audioQuality)
        }
    }

    fun enqueueCrate(tracks: List<Track>) {
        scope.launch {
            val quality = prefs.settings.value.audioQuality
            tracks.forEach { track ->
                if (getLocalFileIfReady(track.id) == null) {
                    downloadSingleTrack(track, quality)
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
        offlineDir.listFiles()?.forEach { it.delete() }
        dao.clearOfflineFiles()
    }

    private suspend fun downloadSingleTrack(track: Track, quality: AudioQuality) {
        _progress.update { it + (track.id to 0.02f) }
        runCatching {
            dao.upsertTracks(listOf(track.toEntity()))
            val source = api.resolveStreamSource(track.id, quality)
            val ext = when {
                source.codec.contains("flac", ignoreCase = true) && !source.codec.contains("mp4") -> "flac"
                source.codec.contains("mp4") || source.codec.contains("aac") -> "m4a"
                else -> "mp3"
            }
            val tmpFile = File(offlineDir, "${track.id}.tmp")
            val finalFile = File(offlineDir, "${track.id}.$ext")

            val request = Request.Builder().url(source.url).get().build()
            api.httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body ?: error("Empty download body")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            if (total > 0L) {
                                val pct = (copied.toFloat() / total.toFloat()).coerceIn(0.05f, 0.99f)
                                _progress.update { it + (track.id to pct) }
                            }
                        }
                    }
                }
            }

            if (finalFile.exists()) finalFile.delete()
            tmpFile.renameTo(finalFile)
            dao.upsertOfflineFile(
                OfflineFileEntity(
                    trackId = track.id,
                    localPath = finalFile.absolutePath,
                    codec = source.codec,
                    sizeBytes = finalFile.length(),
                    downloadedAtMs = System.currentTimeMillis(),
                ),
            )
        }
        _progress.update { it - track.id }
    }
}
