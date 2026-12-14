package com.platter.music.data.local

import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult

/**
 * Falls back to permanently cached offline covers (`filesDir/offline_covers`) and sibling
 * cover sizes already stored in Coil's disk cache when high-res network loading fails while offline.
 */
class OfflineCoverCoilInterceptor(
    private val offlineManager: OfflineDownloadManager,
    private val diskCacheProvider: () -> DiskCache? = { null },
) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val rawUrl = chain.request.data as? String
        if (!rawUrl.isNullOrBlank() && (rawUrl.startsWith("http://") || rawUrl.startsWith("https://"))) {
            val localFile = runCatching { offlineManager.resolveOfflineCoverFile(rawUrl) }.getOrNull()
            if (localFile != null) {
                return chain.withRequest(
                    chain.request.newBuilder()
                        .data(localFile)
                        .memoryCacheKey(rawUrl)
                        .build(),
                ).proceed()
            }
        }
        val result = chain.proceed()
        if (result is ErrorResult && !rawUrl.isNullOrBlank() &&
            (rawUrl.startsWith("http://") || rawUrl.startsWith("https://"))
        ) {
            val localFile = runCatching { offlineManager.resolveOfflineCoverFile(rawUrl) }.getOrNull()
            if (localFile != null) {
                return chain.withRequest(
                    chain.request.newBuilder()
                        .data(localFile)
                        .memoryCacheKey(rawUrl)
                        .build(),
                ).proceed()
            }
            val siblingCachedFile = findSiblingInDiskCache(rawUrl)
            if (siblingCachedFile != null) {
                return chain.withRequest(
                    chain.request.newBuilder()
                        .data(siblingCachedFile)
                        .memoryCacheKey(rawUrl)
                        .build(),
                ).proceed()
            }
        }
        return result
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun findSiblingInDiskCache(rawUrl: String): java.io.File? {
        val diskCache = runCatching { diskCacheProvider() }.getOrNull() ?: return null
        if (!SIZE_REGEX.containsMatchIn(rawUrl)) return null
        for (size in FALLBACK_SIZES) {
            val candidateUrl = SIZE_REGEX.replace(rawUrl, "/${size}x${size}")
            if (candidateUrl == rawUrl) continue
            val snap = runCatching { diskCache.openSnapshot(candidateUrl) }.getOrNull()
            if (snap != null) {
                try {
                    val file = snap.data.toFile()
                    if (file.isFile && file.length() > 0L) {
                        return file
                    }
                } finally {
                    runCatching { snap.close() }
                }
            }
        }
        return null
    }

    private companion object {
        val SIZE_REGEX = Regex("/(?:%%|orig|m?\\d+x\\d+)$", RegexOption.IGNORE_CASE)
        val FALLBACK_SIZES = intArrayOf(600, 400, 300, 200, 800, 1000)
    }
}
