package com.platter.music.playback

import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveTuning

internal fun isWaveCrate(crate: Crate?): Boolean =
    crate?.type == CrateType.MY_WAVE || crate?.type == CrateType.CUSTOM_WAVE

internal data class WaveContinuationSpec(
    val seeds: List<String>,
    val waveCrate: Crate,
    val keepExistingSession: Boolean,
)

internal fun resolveWaveContinuationSpec(
    crate: Crate?,
    queue: List<Track>,
    currentTrack: Track?,
    waveTuning: WaveTuning,
    waveTitlePrefix: String = "",
    waveSubtitle: String = "",
): WaveContinuationSpec? {
    if (queue.isEmpty() && crate == null) return null
    if (isWaveCrate(crate)) {
        val currentCrate = crate!!
        val seeds = currentCrate.seeds.takeIf { it.isNotEmpty() } ?: waveTuning.toSeeds("user:onyourwave")
        return WaveContinuationSpec(
            seeds = seeds,
            waveCrate = currentCrate.copy(seeds = seeds),
            keepExistingSession = true,
        )
    }
    val nonLocalAnchor = currentTrack?.takeIf { !it.id.startsWith("local_") && !it.id.startsWith("up_") }
        ?: queue.lastOrNull { !it.id.startsWith("local_") && !it.id.startsWith("up_") }
    val seeds: List<String> = when {
        crate?.type == CrateType.ALBUM && (crate.ownerUid ?: 0L) > 0L ->
            listOf("album:${crate.ownerUid}")
        crate?.type == CrateType.ARTIST && (crate.ownerUid ?: 0L) > 0L ->
            listOf("artist:${crate.ownerUid}")
        (crate?.type == CrateType.USER_PLAYLIST || crate?.type == CrateType.SMART_PLAYLIST) &&
            (crate.ownerUid ?: 0L) > 0L && crate.kind != null ->
            listOf("playlist:${crate.ownerUid}_${crate.kind}")
        nonLocalAnchor != null ->
            listOf("track:${nonLocalAnchor.id}")
        else -> waveTuning.toSeeds("user:onyourwave")
    }
    val rawTitle = crate?.title?.takeIf { it.isNotBlank() } ?: nonLocalAnchor?.title ?: "My Wave"
    val waveTitle = if (waveTitlePrefix.isNotEmpty() && !rawTitle.startsWith(waveTitlePrefix)) {
        "$waveTitlePrefix$rawTitle"
    } else {
        rawTitle
    }
    val waveCrate = Crate(
        id = "wave_auto_${seeds.joinToString("_").hashCode()}",
        type = CrateType.CUSTOM_WAVE,
        title = waveTitle,
        subtitle = waveSubtitle,
        coverUri = crate?.coverUri ?: nonLocalAnchor?.coverUri,
        trackCount = queue.size,
        seeds = seeds,
    )
    return WaveContinuationSpec(
        seeds = seeds,
        waveCrate = waveCrate,
        keepExistingSession = false,
    )
}

internal fun buildWavePlayedIds(
    queue: List<Track>,
    excludedCompositeIds: Set<String>,
    maxCount: Int = 30,
): List<String> = (excludedCompositeIds.filterNot { it.startsWith("local_") || it.startsWith("up_") } +
    queue.filterNot { it.id.startsWith("local_") || it.id.startsWith("up_") }.map { it.compositeId })
    .distinct()
    .takeLast(maxCount)

internal fun filterFreshWaveTracks(
    incoming: List<Track>,
    existingQueue: List<Track>,
    excludedCompositeIds: Set<String>,
): List<Track> {
    val seenIds = existingQueue.mapTo(HashSet()) { it.id }
    return incoming.filter { track ->
        !excludedCompositeIds.contains(track.compositeId) && seenIds.add(track.id)
    }
}

internal fun trimWaveQueueHead(
    queue: List<Track>,
    currentIndex: Int,
    maxQueueSize: Int = 120,
    keepBehindCurrent: Int = 25,
): Pair<List<Track>, Int> {
    if (queue.size <= maxQueueSize || currentIndex <= keepBehindCurrent + 15) {
        return queue to currentIndex
    }
    val dropCount = minOf(
        currentIndex - keepBehindCurrent,
        queue.size - maxQueueSize,
    ).coerceAtLeast(0)
    if (dropCount <= 0) return queue to currentIndex
    return queue.subList(dropCount, queue.size).toList() to (currentIndex - dropCount)
}

internal fun buildWaveRecoveryAttempts(
    primarySeeds: List<String>,
    playedIds: List<String>,
    currentTrackCompositeId: String?,
    fallbackWaveSeeds: List<String>,
): List<Pair<List<String>, List<String>>> {
    val cleanPrimary = primarySeeds.ifEmpty { listOf("user:onyourwave") }
    val cleanFallback = fallbackWaveSeeds.ifEmpty { listOf("user:onyourwave") }
    val cleanTrackId = currentTrackCompositeId
        ?.substringBefore(":")
        ?.takeIf { it.isNotBlank() && !it.startsWith("local_") }
    val attempts = ArrayList<Pair<List<String>, List<String>>>(6)
    fun addUnique(seeds: List<String>, queue: List<String>) {
        val pair = seeds to queue
        if (pair !in attempts) attempts += pair
    }
    addUnique(cleanPrimary, playedIds)
    if (playedIds.isNotEmpty()) {
        addUnique(cleanPrimary, emptyList())
    }
    if (cleanTrackId != null) {
        val trackSeeds = listOf("track:$cleanTrackId")
        if (trackSeeds != cleanPrimary) {
            addUnique(trackSeeds, playedIds)
        }
        addUnique(trackSeeds, emptyList())
    }
    if (cleanFallback != cleanPrimary) {
        addUnique(cleanFallback, playedIds)
    }
    addUnique(cleanFallback, emptyList())
    return attempts
}
