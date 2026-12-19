package com.platter.music.data.local

import androidx.compose.runtime.Immutable
import com.platter.music.domain.model.LrcLine
import com.platter.music.platform.PlatformPaths
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request

@Immutable
data class WhisperModelDownloadState(
    val downloadingSize: WhisperModelSize? = null,
    val progressPct: Int = 0,
    val errorMessage: String? = null,
    val installedSizes: Set<WhisperModelSize> = emptySet(),
) {
    val isDownloading: Boolean get() = downloadingSize != null
}

class WhisperModelManager(
    paths: PlatformPaths,
    private val httpClient: OkHttpClient,
) {
    private val modelsDir = File(paths.filesDir, "whisper_models").apply { mkdirs() }
    private val downloadMutex = Mutex()
    private val activeCall = AtomicReference<Call?>(null)

    private val _state = MutableStateFlow(
        WhisperModelDownloadState(installedSizes = scanInstalledSizes()),
    )
    val state: StateFlow<WhisperModelDownloadState> = _state.asStateFlow()

    fun modelFile(size: WhisperModelSize): File = File(modelsDir, size.fileName)

    fun isModelInstalled(size: WhisperModelSize): Boolean {
        val f = modelFile(size)
        return f.isFile && f.length() > MIN_MODEL_BYTES
    }

    fun installedSizes(): Set<WhisperModelSize> = scanInstalledSizes()

    private fun scanInstalledSizes(): Set<WhisperModelSize> =
        WhisperModelSize.entries.filter(::isModelInstalled).toSet()

    fun cancelDownload() {
        activeCall.getAndSet(null)?.cancel()
    }

    fun deleteModel(size: WhisperModelSize) {
        if (_state.value.downloadingSize == size) cancelDownload()
        runCatching { modelFile(size).delete() }
        runCatching { File(modelsDir, "${size.fileName}.part").delete() }
        _state.value = _state.value.copy(
            installedSizes = scanInstalledSizes(),
            errorMessage = null,
        )
    }

    suspend fun downloadModel(
        size: WhisperModelSize,
        onProgress: (Int) -> Unit = {},
    ): File = downloadMutex.withLock {
        val target = modelFile(size)
        if (isModelInstalled(size)) {
            onProgress(100)
            _state.value = _state.value.copy(
                downloadingSize = null,
                progressPct = 100,
                errorMessage = null,
                installedSizes = scanInstalledSizes(),
            )
            return@withLock target
        }
        val partFile = File(modelsDir, "${size.fileName}.part")
        _state.value = _state.value.copy(
            downloadingSize = size,
            progressPct = 0,
            errorMessage = null,
        )
        try {
            withContext(Dispatchers.IO) {
                modelsDir.mkdirs()
                runCatching { partFile.delete() }
                val req = Request.Builder()
                    .url(size.downloadUrl)
                    .header("User-Agent", "PlatterMusicClient/1.21")
                    .get()
                    .build()
                val call = httpClient.newCall(req)
                activeCall.set(call)
                try {
                    call.execute().use { resp ->
                        if (!resp.isSuccessful) {
                            error("Model download failed (HTTP ${resp.code})")
                        }
                        val body = resp.body ?: error("Empty model response")
                        val totalBytes = body.contentLength()
                        var copied = 0L
                        var lastPct = -1
                        body.byteStream().use { input ->
                            FileOutputStream(partFile).use { output ->
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    output.write(buf, 0, n)
                                    copied += n
                                    val pct = if (totalBytes > 0L) {
                                        ((copied * 100L) / totalBytes).toInt().coerceIn(0, 99)
                                    } else {
                                        ((copied / (1024L * 1024L)) * 100L / size.approxMb).toInt().coerceIn(0, 99)
                                    }
                                    if (pct != lastPct) {
                                        lastPct = pct
                                        _state.value = _state.value.copy(progressPct = pct)
                                        onProgress(pct)
                                    }
                                }
                                output.flush()
                            }
                        }
                    }
                } finally {
                    activeCall.compareAndSet(call, null)
                }
                if (!partFile.isFile || partFile.length() <= MIN_MODEL_BYTES) {
                    runCatching { partFile.delete() }
                    error("Downloaded Whisper model is incomplete")
                }
                if (target.exists()) runCatching { target.delete() }
                if (!partFile.renameTo(target)) {
                    partFile.copyTo(target, overwrite = true)
                    runCatching { partFile.delete() }
                }
            }
            onProgress(100)
            _state.value = WhisperModelDownloadState(
                downloadingSize = null,
                progressPct = 100,
                errorMessage = null,
                installedSizes = scanInstalledSizes(),
            )
            target
        } catch (ce: CancellationException) {
            runCatching { partFile.delete() }
            _state.value = WhisperModelDownloadState(
                downloadingSize = null,
                progressPct = 0,
                errorMessage = null,
                installedSizes = scanInstalledSizes(),
            )
            throw ce
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            _state.value = WhisperModelDownloadState(
                downloadingSize = null,
                progressPct = 0,
                errorMessage = t.message ?: "Download failed",
                installedSizes = scanInstalledSizes(),
            )
            throw t
        }
    }

    companion object {
        private const val MIN_MODEL_BYTES = 10L * 1024L * 1024L

        private val BRACKET_NOISE_REGEX = Regex("""(\[[^]]*]|\([^)]*\)|♪|♫|♩|♬)""")
        private val MULTI_SPACE_REGEX = Regex("""\s+""")

        /**
         * Strips Whisper non-speech hallucinations (e.g. [музыка], (music), ♪)
         * and collapses 3+ identical consecutive lines.
         */
        fun cleanWhisperSegments(raw: List<LrcLine>): List<LrcLine> {
            val result = ArrayList<LrcLine>(raw.size)
            var lastNormalized = ""
            var repeatCount = 0
            var prevTimeMs = 0L
            for (seg in raw) {
                val stripped = seg.text
                    .replace(BRACKET_NOISE_REGEX, " ")
                    .replace(MULTI_SPACE_REGEX, " ")
                    .trim()
                if (stripped.isEmpty()) continue
                val lower = stripped.lowercase()
                if (lower == "музыка" || lower == "music" || lower == "applause" || lower == "аплодисменты" || lower == "субтитры сделал dimatorzok") {
                    continue
                }
                if (lower == lastNormalized) {
                    repeatCount++
                    if (repeatCount >= 3) continue
                } else {
                    lastNormalized = lower
                    repeatCount = 1
                }
                val safeTime = maxOf(seg.timeMs.coerceAtLeast(0L), prevTimeMs)
                prevTimeMs = safeTime
                result += LrcLine(timeMs = safeTime, text = stripped)
            }
            return result
        }
    }
}
