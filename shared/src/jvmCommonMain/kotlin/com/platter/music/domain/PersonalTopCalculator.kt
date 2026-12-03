package com.platter.music.domain

import com.platter.music.domain.model.Track
import kotlin.math.ceil

/**
 * Computes global percentage-based and per-album personal top track highlights,
 * plus merges local Platter plays with remote Yandex Music history.
 */
object PersonalTopCalculator {
    const val WINDOW_DAYS = 90L
    const val WINDOW_MS = WINDOW_DAYS * 24L * 60L * 60L * 1000L

    fun computeGlobalTop(
        playScores: Map<String, Int>,
        topPercent: Double = 0.10,
        minPlays: Int = 2,
        maxCount: Int = 50,
    ): Set<String> {
        val eligible = playScores.entries
            .filter { it.value >= minPlays }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        if (eligible.isEmpty()) return emptySet()
        val takeCount = ceil(eligible.size * topPercent).toInt().coerceIn(1, maxCount)
        return eligible.take(takeCount).mapTo(LinkedHashSet()) { it.key }
    }

    fun computeAlbumTop(
        albumTrackIds: List<String>,
        playScores: Map<String, Int>,
        minPlays: Int = 2,
        maxCount: Int = 2,
    ): Set<String> {
        val seen = HashSet<String>()
        return albumTrackIds
            .filter { seen.add(it) }
            .mapNotNull { id ->
                val score = playScores[id] ?: 0
                if (score >= minPlays) id to score else null
            }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
            .take(maxCount)
            .mapTo(LinkedHashSet()) { it.first }
    }

    fun mergeHistoryOrder(
        localRecentTracks: List<Track>,
        remoteHistoryTracks: List<Track>,
        limit: Int = 100,
    ): List<Track> {
        val seen = HashSet<String>()
        val merged = ArrayList<Track>(minOf(limit, localRecentTracks.size + remoteHistoryTracks.size))
        for (track in localRecentTracks) {
            if (seen.add(track.id)) {
                merged.add(track)
                if (merged.size >= limit) return merged
            }
        }
        for (track in remoteHistoryTracks) {
            if (seen.add(track.id)) {
                merged.add(track)
                if (merged.size >= limit) return merged
            }
        }
        return merged
    }
}
