package com.platter.music.data.local

import coil3.intercept.Interceptor
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ErrorResult
import coil3.request.ImageResult
import com.platter.music.data.api.PlatterStatsApi
import com.platter.music.domain.model.SoundCloudRoutingMode
import java.net.URI

/**
 * Loads `*.sndcdn.com` SoundCloud artwork via direct HTTP / custom proxy or Platter image relay,
 * with automatic `-large` downgrade and 5-minute circuit-breaker fallback to relay when `sndcdn.com`
 * fails directly. Preserves the original artwork URL as Coil's memory & disk cache key.
 */
class SoundCloudCoverCoilInterceptor(
    private val prefs: AppPreferences,
    private val statsApi: PlatterStatsApi,
    private val statsJwtProvider: suspend (Boolean) -> String?,
) : Interceptor {
    @Volatile
    private var directSndcdnBlockedUntilMs: Long = 0L

    @Volatile
    private var lastObservedMode: SoundCloudRoutingMode? = null

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val rawUrl = chain.request.data as? String ?: return chain.proceed()
        if (!isSndcdnImageUrl(rawUrl)) return chain.proceed()

        val mode = prefs.settings.value.soundCloudRoutingMode
        if (lastObservedMode != mode) {
            lastObservedMode = mode
            directSndcdnBlockedUntilMs = 0L
        }

        val now = System.currentTimeMillis()
        val useRelayFirst = mode == SoundCloudRoutingMode.PLATTER_RELAY ||
            (mode == SoundCloudRoutingMode.DIRECT && now < directSndcdnBlockedUntilMs)

        if (useRelayFirst) {
            proceedViaRelayWithSizeFallback(chain, originalKey = rawUrl, targetUrl = rawUrl)?.let { res ->
                if (res !is ErrorResult) return res
            }
        }

        val directResult = chain.proceed()
        if (directResult !is ErrorResult) return directResult

        val largeUrl = toLargeFallbackUrl(rawUrl)
        if (largeUrl != null) {
            val directLargeResult = chain.withRequest(
                chain.request.newBuilder()
                    .data(largeUrl)
                    .memoryCacheKey(rawUrl)
                    .diskCacheKey(rawUrl)
                    .build(),
            ).proceed()
            if (directLargeResult !is ErrorResult) return directLargeResult
        }

        if (!useRelayFirst) {
            val relayResult = proceedViaRelayWithSizeFallback(chain, originalKey = rawUrl, targetUrl = rawUrl)
            if (relayResult != null && relayResult !is ErrorResult) {
                if (mode == SoundCloudRoutingMode.DIRECT) {
                    directSndcdnBlockedUntilMs = System.currentTimeMillis() + RELAY_CIRCUIT_BREAKER_MS
                }
                return relayResult
            }
        }

        return directResult
    }

    private suspend fun proceedViaRelayWithSizeFallback(
        chain: Interceptor.Chain,
        originalKey: String,
        targetUrl: String,
    ): ImageResult? {
        val jwt = runCatching { statsJwtProvider(false) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val first = proceedViaRelay(chain, originalKey, targetUrl, jwt)
        if (first !is ErrorResult) return first

        val largeUrl = toLargeFallbackUrl(targetUrl) ?: return first
        return proceedViaRelay(chain, originalKey, largeUrl, jwt)
    }

    private suspend fun proceedViaRelay(
        chain: Interceptor.Chain,
        originalKey: String,
        targetUrl: String,
        jwt: String,
    ): ImageResult {
        val relayUrl = statsApi.buildSoundCloudImageRelayUrl(targetUrl)
        val headers = NetworkHeaders.Builder()
            .set("Authorization", "Bearer $jwt")
            .build()
        return chain.withRequest(
            chain.request.newBuilder()
                .data(relayUrl)
                .memoryCacheKey(originalKey)
                .diskCacheKey(originalKey)
                .httpHeaders(headers)
                .build(),
        ).proceed()
    }

    internal companion object {
        private const val RELAY_CIRCUIT_BREAKER_MS = 5 * 60_000L
        private val SC_LARGE_DOWNGRADE_REGEX = Regex("-(t500x500|t300x300)(\\.[a-zA-Z0-9]+)$", RegexOption.IGNORE_CASE)

        fun isSndcdnImageUrl(url: String): Boolean {
            if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                return false
            }
            val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return false
            return host.endsWith(".sndcdn.com")
        }

        fun toLargeFallbackUrl(url: String): String? {
            if (!isSndcdnImageUrl(url)) return null
            val replaced = SC_LARGE_DOWNGRADE_REGEX.replace(url, "-large$2")
            return replaced.takeIf { it != url }
        }
    }
}
