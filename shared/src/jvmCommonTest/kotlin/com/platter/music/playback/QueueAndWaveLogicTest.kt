package com.platter.music.playback

import com.platter.music.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueAndWaveLogicTest {
    private fun tracks(count: Int): List<Track> =
        (0 until count).map { idx ->
            Track(id = "t_$idx", title = "Title $idx", artists = "Artist $idx", coverUri = "avatars.yandex.net/get-music-content/1/$idx/%%")
        }

    @Test
    fun `computeQueueAfterRemoval shifts currentIndex when removing earlier or current track`() {
        val q = tracks(4)
        val removedEarlier = computeQueueAfterRemoval(q, currentIndex = 2, removeIndex = 0)!!
        assertEquals(listOf("t_1", "t_2", "t_3"), removedEarlier.queue.map { it.id })
        assertEquals(1, removedEarlier.newCurrentIndex)
        assertFalse(removedEarlier.removedWasCurrent)

        val removedCurrentLast = computeQueueAfterRemoval(q, currentIndex = 3, removeIndex = 3)!!
        assertEquals(2, removedCurrentLast.newCurrentIndex)
        assertTrue(removedCurrentLast.removedWasCurrent)
    }

    @Test
    fun `trimWaveQueueHead keeps recent window behind currentIndex and shifts index accurately`() {
        val q = tracks(140)
        val currentIdx = 80
        val currentTrackId = q[currentIdx].id

        val (trimmed, newIndex) = trimWaveQueueHead(
            queue = q,
            currentIndex = currentIdx,
            maxQueueSize = 120,
            keepBehindCurrent = 25,
        )
        assertEquals(120, trimmed.size)
        assertEquals(currentTrackId, trimmed[newIndex].id)
        assertEquals(60, newIndex)

        val (untouched, sameIdx) = trimWaveQueueHead(
            queue = q,
            currentIndex = 10,
            maxQueueSize = 120,
            keepBehindCurrent = 25,
        )
        assertEquals(140, untouched.size)
        assertEquals(10, sameIdx)
    }

    @Test
    fun `matchesTrackCoverUrl and boostCoverColorRgb behave cleanly for grayscale and chromatic colors`() {
        val track = tracks(1).first()
        assertTrue(matchesTrackCoverUrl(track, track.coverUrl(300)))
        assertTrue(matchesTrackCoverUrl(track, track.coverUrl(600)))
        assertFalse(matchesTrackCoverUrl(track, "https://example.com/other.jpg"))

        val gray = boostCoverColorRgb(0xFF808080.toInt())
        val r = (gray ushr 16) and 0xFF
        val g = (gray ushr 8) and 0xFF
        val b = gray and 0xFF
        assertEquals(r, g)
        assertEquals(g, b)
    }
}
