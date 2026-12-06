package com.platter.music.playback

import com.platter.music.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverAccentTest {
    @Test
    fun `muted chromatic color gets stronger saturation within target lightness`() {
        // Muted warm slate (RGB: 130, 100, 95) -> should become visibly warmer/more saturated
        val muted = (0xFF shl 24) or (130 shl 16) or (100 shl 8) or 95
        val boosted = boostCoverColorRgb(muted)
        val br = (boosted ushr 16) and 0xFF
        val bg = (boosted ushr 8) and 0xFF
        val bb = boosted and 0xFF
        val origSpread = 130 - 95
        val newSpread = maxOf(br, bg, bb) - minOf(br, bg, bb)
        assertTrue("Expected boosted chroma spread ($newSpread) > original ($origSpread)", newSpread > origSpread)
        assertTrue("Expected red channel to remain dominant", br > bg && br > bb)
    }

    @Test
    fun `achromatic grayscale cover remains neutral gray`() {
        val gray = (0xFF shl 24) or (120 shl 16) or (120 shl 8) or 120
        val boosted = boostCoverColorRgb(gray)
        val r = (boosted ushr 16) and 0xFF
        val g = (boosted ushr 8) and 0xFF
        val b = boosted and 0xFF
        assertEquals(r, g)
        assertEquals(g, b)
    }

    @Test
    fun `matchesTrackCoverUrl accepts both 300 and 600 cover variants and rejects mismatches`() {
        val track = Track(
            id = "t1",
            title = "Song",
            artists = "Artist",
            coverUri = "avatars.yandex.net/get-music-content/123/456/%%",
        )
        val other = track.copy(id = "t2", coverUri = "avatars.yandex.net/get-music-content/999/888/%%")

        assertTrue(matchesTrackCoverUrl(track, track.coverUrl(300)))
        assertTrue(matchesTrackCoverUrl(track, track.coverUrl(600)))
        assertFalse(matchesTrackCoverUrl(track, other.coverUrl(300)))
        assertFalse(matchesTrackCoverUrl(track, null))
        assertFalse(matchesTrackCoverUrl(null, track.coverUrl(300)))
    }
}
