package com.platter.music.playback

import com.platter.music.domain.model.Track

data class QueueRemovalResult(
    val queue: List<Track>,
    val newCurrentIndex: Int,
    val removedWasCurrent: Boolean,
)

fun computeQueueAfterRemoval(
    queue: List<Track>,
    currentIndex: Int,
    removeIndex: Int,
): QueueRemovalResult? {
    if (removeIndex !in queue.indices) return null
    val updated = queue.toMutableList().apply { removeAt(removeIndex) }
    if (updated.isEmpty()) {
        return QueueRemovalResult(
            queue = emptyList(),
            newCurrentIndex = -1,
            removedWasCurrent = removeIndex == currentIndex,
        )
    }
    val removedCurrent = removeIndex == currentIndex
    val nextCurrent = when {
        removeIndex < currentIndex -> currentIndex - 1
        removedCurrent -> removeIndex.coerceAtMost(updated.lastIndex)
        else -> currentIndex
    }
    return QueueRemovalResult(
        queue = updated,
        newCurrentIndex = nextCurrent,
        removedWasCurrent = removedCurrent,
    )
}

fun computeQueueWithPlayNext(
    queue: List<Track>,
    currentIndex: Int,
    track: Track,
): Pair<List<Track>, Int> {
    if (queue.isEmpty() || currentIndex !in queue.indices) {
        return listOf(track) to 0
    }
    val insertAt = (currentIndex + 1).coerceIn(0, queue.size)
    val updated = queue.toMutableList().apply { add(insertAt, track) }
    return updated to currentIndex
}

fun computeQueueWithAddToQueue(
    queue: List<Track>,
    currentIndex: Int,
    track: Track,
): Pair<List<Track>, Int> {
    if (queue.isEmpty() || currentIndex !in queue.indices) {
        return listOf(track) to 0
    }
    return (queue + track) to currentIndex
}

fun computeQueueWithMovedIndex(
    queue: List<Track>,
    currentIndex: Int,
    fromIndex: Int,
    toIndex: Int,
): Pair<List<Track>, Int> {
    if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) {
        return queue to currentIndex
    }
    val updated = queue.toMutableList().apply {
        val moved = removeAt(fromIndex)
        add(toIndex, moved)
    }
    val newCurrentIndex = when {
        currentIndex == fromIndex -> toIndex
        fromIndex < currentIndex && toIndex >= currentIndex -> currentIndex - 1
        fromIndex > currentIndex && toIndex <= currentIndex -> currentIndex + 1
        else -> currentIndex
    }
    return updated to newCurrentIndex
}

fun computeShuffledQueueKeepingCurrent(
    queue: List<Track>,
    currentIndex: Int,
    shuffledRest: List<Track>? = null,
): Pair<List<Track>, Int> {
    if (queue.size <= 1 || currentIndex !in queue.indices) {
        return queue to currentIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
    }
    val current = queue[currentIndex]
    val rest = queue.filterIndexed { idx, _ -> idx != currentIndex }
    val nextRest = shuffledRest ?: rest.shuffled()
    return (listOf(current) + nextRest) to 0
}

fun computeReversedQueue(
    queue: List<Track>,
    currentIndex: Int,
): Pair<List<Track>, Int> {
    if (queue.size <= 1 || currentIndex !in queue.indices) {
        return queue to currentIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
    }
    return queue.asReversed() to (queue.lastIndex - currentIndex)
}

internal enum class QueueOrderAction {
    TOGGLE_SHUFFLE,
    TOGGLE_REVERSE,
}

internal data class QueueOrderTransition(
    val queue: List<Track>,
    val currentIndex: Int,
    val originalQueue: List<Track>,
    val isShuffleEnabled: Boolean,
    val isReverseOrderEnabled: Boolean,
)

internal fun computeQueueOrderTransition(
    queue: List<Track>,
    originalQueue: List<Track>,
    currentIndex: Int,
    isShuffleEnabled: Boolean,
    isReverseOrderEnabled: Boolean,
    action: QueueOrderAction,
    shuffledRest: List<Track>? = null,
): QueueOrderTransition {
    val activeUnique = queue.distinctBy { it.id }
    val safeActiveIdx = currentIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
    val currentTrack = queue.getOrNull(safeActiveIdx)
    val activeById = activeUnique.associateBy { it.id }

    // Canonical baseline keeps pre-shuffle / pre-reverse order while preserving reaction updates.
    val baseOriginal = when {
        originalQueue.isNotEmpty() && (isShuffleEnabled || isReverseOrderEnabled) -> {
            val base = originalQueue.distinctBy { it.id }.map { activeById[it.id] ?: it }
            val seenIds = base.mapTo(HashSet()) { it.id }
            base + activeUnique.filter { seenIds.add(it.id) }
        }
        isReverseOrderEnabled -> activeUnique.asReversed()
        else -> activeUnique
    }

    if (baseOriginal.size <= 1) {
        return QueueOrderTransition(
            queue = baseOriginal,
            currentIndex = if (baseOriginal.isEmpty()) -1 else 0,
            originalQueue = baseOriginal,
            isShuffleEnabled = action == QueueOrderAction.TOGGLE_SHUFFLE && !isShuffleEnabled,
            isReverseOrderEnabled = action == QueueOrderAction.TOGGLE_REVERSE && !isReverseOrderEnabled,
        )
    }

    fun indexOfCurrent(list: List<Track>): Int {
        val id = currentTrack?.id ?: return 0
        return list.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: 0
    }

    return when (action) {
        QueueOrderAction.TOGGLE_SHUFFLE -> {
            if (isShuffleEnabled) {
                QueueOrderTransition(
                    queue = baseOriginal,
                    currentIndex = indexOfCurrent(baseOriginal),
                    originalQueue = baseOriginal,
                    isShuffleEnabled = false,
                    isReverseOrderEnabled = false,
                )
            } else {
                val (shuffled, nextIdx) = computeShuffledQueueKeepingCurrent(
                    queue = baseOriginal,
                    currentIndex = indexOfCurrent(baseOriginal),
                    shuffledRest = shuffledRest,
                )
                QueueOrderTransition(
                    queue = shuffled,
                    currentIndex = nextIdx,
                    originalQueue = baseOriginal,
                    isShuffleEnabled = true,
                    isReverseOrderEnabled = false,
                )
            }
        }
        QueueOrderAction.TOGGLE_REVERSE -> {
            if (isReverseOrderEnabled) {
                QueueOrderTransition(
                    queue = baseOriginal,
                    currentIndex = indexOfCurrent(baseOriginal),
                    originalQueue = baseOriginal,
                    isShuffleEnabled = false,
                    isReverseOrderEnabled = false,
                )
            } else {
                val (reversed, nextIdx) = computeReversedQueue(
                    queue = baseOriginal,
                    currentIndex = indexOfCurrent(baseOriginal),
                )
                QueueOrderTransition(
                    queue = reversed,
                    currentIndex = nextIdx,
                    originalQueue = baseOriginal,
                    isShuffleEnabled = false,
                    isReverseOrderEnabled = true,
                )
            }
        }
    }
}
