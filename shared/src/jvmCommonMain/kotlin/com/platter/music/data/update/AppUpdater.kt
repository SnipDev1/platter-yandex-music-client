package com.platter.music.data.update

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

@Immutable
data class ReleaseUpdate(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val assetName: String,
    val htmlUrl: String = "",
)

/**
 * Checks GitHub Releases for newer builds and downloads release assets cleanly.
 */
object AppUpdater {
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/SnipDev1/platter-yandex-music-client/releases/latest"
    const val RELEASES_PAGE_URL =
        "https://github.com/SnipDev1/platter-yandex-music-client/releases/latest"

    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .followSslRedirects(false)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun isAllowedDownloadUrl(rawUrl: String): Boolean {
        val parsed = rawUrl.toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        val host = parsed.host.lowercase()
        return host == "github.com" ||
            host.endsWith(".github.com") ||
            host == "githubusercontent.com" ||
            host.endsWith(".githubusercontent.com")
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteTag)
        val currentParts = parseVersionParts(currentVersion)
        if (remoteParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
        return cleaned.split(".").mapNotNull { it.trim().toIntOrNull() }
    }

    suspend fun checkLatestRelease(
        currentVersion: String,
        userAgent: String = "Platter/$currentVersion",
        allowReleasePageFallback: Boolean = false,
        assetSelector: (List<GitHubAssetDto>) -> GitHubAssetDto? = { assets ->
            assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
        },
    ): ReleaseUpdate? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", userAgent)
            .get()
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val body = resp.body?.string().orEmpty()
            val dto = json.decodeFromString<GitHubReleaseDto>(body)
            if (!isNewerVersion(dto.tagName, currentVersion)) return@withContext null

            val asset = assetSelector(dto.assets)?.takeIf { it.browserDownloadUrl.isNotBlank() }
            if (asset == null && !allowReleasePageFallback) {
                return@withContext null
            }

            ReleaseUpdate(
                tagName = dto.tagName,
                versionName = dto.tagName.removePrefix("v").removePrefix("V"),
                releaseNotes = dto.body.ifBlank { "Доступна новая версия приложения" },
                downloadUrl = asset?.browserDownloadUrl ?: "",
                sizeBytes = asset?.size ?: 0L,
                assetName = asset?.name ?: "",
                htmlUrl = dto.htmlUrl.ifBlank { RELEASES_PAGE_URL },
            )
        }
    }

    suspend fun downloadFile(
        updatesDir: File,
        fileName: String,
        url: String,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        require(isAllowedDownloadUrl(url)) { "Недопустимый URL обновления" }
        updatesDir.mkdirs()
        val safeName = File(fileName).name
        require(safeName.isNotBlank() && safeName != "." && safeName != ".." && !safeName.contains("..")) {
            "Недопустимое имя файла обновления"
        }
        val basePath = updatesDir.canonicalFile.toPath()
        val tmpFile = File(updatesDir, "$safeName.tmp")
        val finalFile = File(updatesDir, safeName)
        require(
            tmpFile.canonicalFile.toPath().startsWith(basePath) &&
                finalFile.canonicalFile.toPath().startsWith(basePath),
        ) { "Недопустимый путь файла обновления" }

        val req = Request.Builder().url(url).get().build()
        try {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} при скачивании обновления")
                val body = resp.body ?: error("Пустой файл обновления")
                val total = body.contentLength()
                var copied = 0L
                var lastPct = 0f
                var lastEmitMs = 0L
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            copied += read
                            if (total > 0L) {
                                val pct = (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                val now = System.currentTimeMillis()
                                if (pct >= 1f || abs(pct - lastPct) >= 0.01f || now - lastEmitMs >= 100L) {
                                    lastPct = pct
                                    lastEmitMs = now
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                }
                if (total > 0L && copied != total) error("Файл обновления скачан не полностью ($copied/$total)")
            }
            Files.move(tmpFile.toPath(), finalFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            finalFile
        } catch (t: Throwable) {
            tmpFile.delete()
            if (t is CancellationException) throw t
            throw t
        }
    }
}
