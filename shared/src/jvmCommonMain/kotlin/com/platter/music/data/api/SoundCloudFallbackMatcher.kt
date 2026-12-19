package com.platter.music.data.api

import com.platter.music.domain.model.Track
import kotlin.math.abs

/**
 * Pure matching logic for substituting 30s SoundCloud Go+ preview (`SNIP`) tracks
 * with full tracks on Yandex Music or alternative full SoundCloud uploads.
 */
object SoundCloudFallbackMatcher {
    private val PAREN_SUFFIX_REGEX = Regex("""\s*[\[(](feat\.?|ft\.?|prod\.?|official|audio|explicit|clean|snippet|preview|30s)[^)\]]*[\])]""", RegexOption.IGNORE_CASE)
    private val NON_ALNUM_REGEX = Regex("""[^\p{L}\p{N}\s]+""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun normalize(raw: String): String {
        val stripped = PAREN_SUFFIX_REGEX.replace(raw, " ")
        val alnum = NON_ALNUM_REGEX.replace(stripped.lowercase(), " ")
        return MULTI_SPACE_REGEX.replace(alnum, " ").trim()
    }

    private fun tokenize(raw: String): Set<String> =
        normalize(raw).split(' ').filter { it.length >= 2 }.toSet()

    fun isStrongMatch(source: Track, candidate: Track): Boolean {
        if (candidate.id == source.id || !candidate.available) return false
        if (candidate.durationMs in 1L..45_000L) return false

        val srcTitleNorm = normalize(source.title)
        val candTitleNorm = normalize(candidate.title)
        if (srcTitleNorm.isBlank() || candTitleNorm.isBlank()) return false

        val titleExact = srcTitleNorm == candTitleNorm ||
            (srcTitleNorm.length >= 4 && candTitleNorm.contains(srcTitleNorm)) ||
            (candTitleNorm.length >= 4 && srcTitleNorm.contains(candTitleNorm))

        val srcTitleTokens = tokenize(source.title)
        val candTitleTokens = tokenize(candidate.title)
        val titleOverlap = if (srcTitleTokens.isEmpty() || candTitleTokens.isEmpty()) {
            0.0
        } else {
            val shared = srcTitleTokens.intersect(candTitleTokens).size
            shared.toDouble() / maxOf(srcTitleTokens.size, candTitleTokens.size).toDouble()
        }
        if (!titleExact && titleOverlap < 0.6) return false

        val srcArtistTokens = tokenize(source.artists)
        val candArtistTokens = tokenize(candidate.artists)
        val candCombinedTokens = candArtistTokens + candTitleTokens
        val artistMatches = srcArtistTokens.isEmpty() ||
            srcArtistTokens.any { it in candCombinedTokens } ||
            normalize(candidate.artists).contains(normalize(source.artists).takeIf { it.length >= 3 } ?: "\u0000") ||
            normalize(source.artists).contains(normalize(candidate.artists).takeIf { it.length >= 3 } ?: "\u0000")

        if (!artistMatches && srcArtistTokens.isNotEmpty()) return false

        if (source.durationMs > 45_000L && candidate.durationMs > 45_000L) {
            val diff = abs(source.durationMs - candidate.durationMs)
            if (diff > maxOf(25_000L, source.durationMs / 3L)) return false
        }
        return true
    }
}
