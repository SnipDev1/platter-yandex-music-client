package com.platter.music

import com.platter.music.data.local.LocalAudioScanner
import com.platter.music.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalAudioMatcherTest {
    @Test
    fun `findMatchingLocalTrack matches normalized title artist and duration`() {
        val local = listOf(
            Track(
                id = "local_1",
                title = "Happier Than Ever (Edit)",
                artists = "Billie Eilish",
                durationMs = 298_000L,
                localUri = "content://media/external/audio/media/1",
            ),
        )

        val yandex = Track(
            id = "99999",
            title = "Happier Than Ever!",
            artists = "Billie Eilish, Finneas",
            durationMs = 299_500L,
        )

        val match = LocalAudioScanner.findMatchingLocalTrack(yandex, local)
        assertEquals("local_1", match?.id)
    }

    @Test
    fun `findMatchingLocalTrack rejects distant durations`() {
        val local = listOf(
            Track(
                id = "local_1",
                title = "Song",
                artists = "Artist",
                durationMs = 180_000L,
                localUri = "content://media/external/audio/media/1",
            ),
        )
        val yandex = Track(
            id = "11",
            title = "Song",
            artists = "Artist",
            durationMs = 210_000L,
        )
        assertNull(LocalAudioScanner.findMatchingLocalTrack(yandex, local))
    }
}
