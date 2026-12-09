package com.platter.music.data.local

import com.platter.music.domain.model.Track
import kotlin.math.abs

/**
 * Cross-platform fuzzy matcher linking local audio files cleanly against online tracks.
 */
object LocalAudioScanner {
    private val BRACKETS_REGEX = Regex("""\s*[\(\[]([^\)\]]*)[\)\]]""")
    private val PUNCT_REGEX = Regex("""[^\p{L}\p{N}\s]""")
    private val SPACE_REGEX = Regex("""\s+""")
    private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:,|&|/|;|\bfeat\.?|\bft\.?|\bwith|\bx)\s*""", RegexOption.IGNORE_CASE)
    private val EDITION_KEYWORDS = listOf("remix", "live", "acoustic", "instrumental", "slowed", "reverb", "vip")

    data class IndexedTrack(
        val track: Track,
        val normalizedTitle: String,
        val artistTokens: Set<String>,
    )

    class LocalTrackIndex(
        private val byTitle: Map<String, List<IndexedTrack>>,
    ) {
        fun findMatch(target: Track): Track? {
            if (byTitle.isEmpty()) return null
            val targetTitle = normalizeTitle(target.title)
            if (targetTitle.isBlank()) return null
            val candidates = byTitle[targetTitle] ?: return null
            val targetArtists = normalizeArtistTokens(target.artists)
            return candidates.firstOrNull { candidate ->
                val artistMatches = targetArtists.isEmpty() ||
                    candidate.artistTokens.isEmpty() ||
                    candidate.artistTokens.any { it in targetArtists }
                if (!artistMatches) return@firstOrNull false
                if (target.durationMs > 0L && candidate.track.durationMs > 0L) {
                    abs(target.durationMs - candidate.track.durationMs) <= 4_000L
                } else {
                    true
                }
            }?.track
        }
    }

    fun buildIndex(localTracks: List<Track>): LocalTrackIndex {
        if (localTracks.isEmpty()) return LocalTrackIndex(emptyMap())
        val map = HashMap<String, MutableList<IndexedTrack>>(localTracks.size)
        for (track in localTracks) {
            val titleKey = normalizeTitle(track.title)
            if (titleKey.isBlank()) continue
            map.getOrPut(titleKey) { ArrayList(2) }.add(
                IndexedTrack(
                    track = track,
                    normalizedTitle = titleKey,
                    artistTokens = normalizeArtistTokens(track.artists),
                ),
            )
        }
        return LocalTrackIndex(map)
    }

    fun findMatchingLocalTrack(target: Track, localTracks: List<Track>): Track? {
        if (localTracks.isEmpty()) return null
        return buildIndex(localTracks).findMatch(target)
    }

    private fun normalizeTitle(input: String): String {
        val transformed = BRACKETS_REGEX.replace(input.lowercase()) { match ->
            val inner = match.groupValues[1]
            if (EDITION_KEYWORDS.any { kw -> inner.contains(kw) }) " $inner" else " "
        }
        val clean = PUNCT_REGEX.replace(transformed, " ")
        return SPACE_REGEX.replace(clean, " ").trim()
    }

    private fun normalizeArtistTokens(artists: String): Set<String> =
        ARTIST_SPLIT_REGEX.split(artists.lowercase())
            .map { part ->
                val clean = PUNCT_REGEX.replace(part, " ")
                SPACE_REGEX.replace(clean, " ").trim()
            }
            .filter { it.isNotBlank() }
            .toSet()
}
