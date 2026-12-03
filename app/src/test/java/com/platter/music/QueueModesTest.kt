package com.platter.music

import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.domain.model.normalizeYandexCoverSize
import com.platter.music.playback.PlayerState
import com.platter.music.playback.computeQueueWithAddToQueue
import com.platter.music.playback.computeQueueWithPlayNext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueModesTest {
    private fun sampleQueue(): List<Track> = listOf(
        Track(id = "1", title = "T1", artists = "A1"),
        Track(id = "2", title = "T2", artists = "A2"),
        Track(id = "3", title = "T3", artists = "A3"),
    )

    @Test
    fun `upcomingTracks stops at queue end when repeat is OFF`() {
        val state = PlayerState(
            queue = sampleQueue(),
            currentIndex = 1,
            repeatMode = RepeatMode.OFF,
        )
        assertTrue(state.hasNextTrack)
        assertTrue(state.hasPrevTrack)
        assertEquals(listOf(2 to "3"), state.upcomingTracks(5).map { it.first to it.second.id })

        val atEnd = state.copy(currentIndex = 2)
        assertFalse(atEnd.hasNextTrack)
        assertTrue(atEnd.upcomingTracks(5).isEmpty())
    }

    @Test
    fun `upcomingTracks wraps around when repeat is ALL without duplicating current`() {
        val state = PlayerState(
            queue = sampleQueue(),
            currentIndex = 2,
            repeatMode = RepeatMode.ALL,
        )
        assertTrue(state.hasNextTrack)
        assertTrue(state.hasPrevTrack)
        assertEquals(0, state.nextTrackIndex())
        assertEquals(1, state.prevTrackIndex())
        assertEquals(
            listOf(0 to "1", 1 to "2"),
            state.upcomingTracks(5).map { it.first to it.second.id },
        )
    }

    @Test
    fun `playNext inserts directly after currentIndex and addToQueue appends at end`() {
        val inserted = Track(id = "99", title = "Next", artists = "A99")
        val (nextQ, idx1) = computeQueueWithPlayNext(sampleQueue(), currentIndex = 0, track = inserted)
        assertEquals(0, idx1)
        assertEquals(listOf("1", "99", "2", "3"), nextQ.map { it.id })

        val appended = Track(id = "100", title = "Last", artists = "A100")
        val (appendedQ, idx2) = computeQueueWithAddToQueue(nextQ, currentIndex = 1, track = appended)
        assertEquals(1, idx2)
        assertEquals(listOf("1", "99", "2", "3", "100"), appendedQ.map { it.id })
    }

    @Test
    fun `normalizeYandexCoverSize snaps invalid sizes to CDN-supported dimensions`() {
        assertEquals(300, normalizeYandexCoverSize(240))
        assertEquals(200, normalizeYandexCoverSize(160))
        assertEquals(
            "https://avatars.yandex.net/get-music-content/1/2/300x300",
            formatYandexCoverUrl("avatars.yandex.net/get-music-content/1/2/%%", 240),
        )
        assertEquals(
            "content://media/external/audio/albumart/9",
            formatYandexCoverUrl("content://media/external/audio/albumart/9", 240),
        )
    }
}
