package com.platter.music.data.update

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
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
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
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
        })
    }

    internal fun isAllowedDownloadUrl(rawUrl: String): Boolean {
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

        httpClient.newCall(req).awaitResponse().use { resp ->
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
                releaseNotes = dto.body,
                downloadUrl = asset?.browserDownloadUrl ?: "",
                sizeBytes = asset?.size ?: 0L,
                assetName = asset?.name ?: "",
                htmlUrl = dto.htmlUrl.ifBlank { RELEASES_PAGE_URL },
            )
        }
    }

    private suspend fun openValidatedResponse(initialUrl: String): Response {
        var currentUrl = initialUrl
        for (hop in 0..5) {
            require(isAllowedDownloadUrl(currentUrl)) { "Disallowed update URL: $currentUrl" }
            val call = httpClient.newCall(Request.Builder().url(currentUrl).get().build())
            val resp = call.awaitResponse()
            if (resp.code in listOf(301, 302, 303, 307, 308)) {
                val location = resp.header("Location")?.trim().orEmpty()
                val resolved = resp.request.url.resolve(location)?.toString().orEmpty()
                resp.close()
                require(resolved.isNotBlank() && isAllowedDownloadUrl(resolved)) {
                    "Disallowed update redirect target"
                }
                currentUrl = resolved
                continue
            }
            return resp
        }
        error("Too many redirects while downloading update")
    }

    suspend fun downloadFile(
        updatesDir: File,
        fileName: String,
        url: String,
        onProgress: (Float) -> Unit,
        expectedSizeBytes: Long = 0L,
    ): File = withContext(Dispatchers.IO) {
        require(isAllowedDownloadUrl(url)) { "Disallowed update URL" }
        updatesDir.mkdirs()
        val safeName = File(fileName).name
        require(safeName.isNotBlank() && safeName != "." && safeName != ".." && !safeName.contains("..")) {
            "Invalid update file name"
        }
        val basePath = updatesDir.canonicalFile.toPath()
        val tmpFile = File(updatesDir, "$safeName.tmp")
        val finalFile = File(updatesDir, safeName)
        require(
            tmpFile.canonicalFile.toPath().startsWith(basePath) &&
                finalFile.canonicalFile.toPath().startsWith(basePath),
        ) { "Invalid update file path" }

        try {
            openValidatedResponse(url).use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code} downloading update")
                val body = resp.body ?: error("Empty update response")
                val headerTotal = body.contentLength()
                val total = if (headerTotal > 0L) headerTotal else expectedSizeBytes
                var copied = 0L
                var lastPct = 0f
                var lastEmitMs = 0L
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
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
                if (copied <= 0L || tmpFile.length() <= 0L) error("Downloaded update file is empty")
                if (total > 0L && copied != total) error("Incomplete update download ($copied/$total)")
                if (expectedSizeBytes > 0L && copied != expectedSizeBytes) {
                    error("Update size mismatch ($copied/$expectedSizeBytes)")
                }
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
