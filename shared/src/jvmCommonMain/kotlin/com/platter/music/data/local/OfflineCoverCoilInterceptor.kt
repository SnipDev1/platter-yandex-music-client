package com.platter.music.data.local

import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult

/**
 * Falls back to permanently cached offline covers (`filesDir/offline_covers`) when HTTP cover
 * loading fails while offline, keeping online Coil memory/disk cache keys intact.
 */
class OfflineCoverCoilInterceptor(
    private val offlineManager: OfflineDownloadManager,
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
        }
        return result
    }
}
