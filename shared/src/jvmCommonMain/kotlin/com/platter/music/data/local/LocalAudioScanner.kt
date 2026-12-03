package com.platter.music.data.local

import com.platter.music.domain.model.Track
import kotlin.math.abs

/**
 * Cross-platform fuzzy matcher linking local audio files cleanly against online tracks.
 */
object LocalAudioScanner {
    private val BRACKETS_REGEX = Regex("""\s*[\(\[].*?[\)\]]""")
    private val PUNCT_REGEX = Regex("""[^\p{L}\p{N}\s]""")
    private val SPACE_REGEX = Regex("""\s+""")

    fun findMatchingLocalTrack(target: Track, localTracks: List<Track>): Track? {
        if (localTracks.isEmpty()) return null
        val targetTitle = normalizeText(target.title)
        if (targetTitle.isBlank()) return null
        val targetPrimaryArtist = normalizePrimaryArtist(target.artists)

        return localTracks.firstOrNull { local ->
            if (normalizeText(local.title) != targetTitle) return@firstOrNull false
            val localPrimaryArtist = normalizePrimaryArtist(local.artists)
            val artistMatches = targetPrimaryArtist.isBlank() ||
                localPrimaryArtist.isBlank() ||
                localPrimaryArtist.contains(targetPrimaryArtist) ||
                targetPrimaryArtist.contains(localPrimaryArtist)
            if (!artistMatches) return@firstOrNull false

            if (target.durationMs > 0L && local.durationMs > 0L) {
                abs(target.durationMs - local.durationMs) <= 4_000L
            } else {
                true
            }
        }
    }

    private fun normalizeText(input: String): String {
        val noBrackets = BRACKETS_REGEX.replace(input.lowercase(), " ")
        val clean = PUNCT_REGEX.replace(noBrackets, " ")
        return SPACE_REGEX.replace(clean, " ").trim()
    }

    private fun normalizePrimaryArtist(artists: String): String {
        val first = artists.substringBefore(",").substringBefore("feat.").substringBefore("ft.")
        return normalizeText(first)
    }
}
