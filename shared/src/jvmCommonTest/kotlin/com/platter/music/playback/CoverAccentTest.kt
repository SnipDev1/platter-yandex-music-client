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

    @Test
    fun `dominant muted green beats tiny neon pink highlight`() {
        val darkGreen = (0xFF shl 24) or (34 shl 16) or (96 shl 8) or 58
        val neonPink = (0xFF shl 24) or (255 shl 16) or (28 shl 8) or 168
        val (primary, _) = selectDominantCoverColors(
            listOf(
                CoverSwatchSample(darkGreen, population = 800),
                CoverSwatchSample(neonPink, population = 50),
            ),
        )
        assertTrue(primary != null)
        val r = (primary!! ushr 16) and 0xFF
        val g = (primary ushr 8) and 0xFF
        val b = primary and 0xFF
        assertTrue("Expected green channel ($g) to dominate over red ($r) and blue ($b)", g > r && g > b)
    }

    @Test
    fun `gradient split dominant blue cluster beats smaller orange patch`() {
        val blue1 = (0xFF shl 24) or (32 shl 16) or (72 shl 8) or 148
        val blue2 = (0xFF shl 24) or (46 shl 16) or (98 shl 8) or 178
        val blue3 = (0xFF shl 24) or (58 shl 16) or (114 shl 8) or 196
        val orange = (0xFF shl 24) or (240 shl 16) or (120 shl 8) or 20
        val (primary, secondary) = selectDominantCoverColors(
            listOf(
                CoverSwatchSample(blue1, population = 320),
                CoverSwatchSample(blue2, population = 310),
                CoverSwatchSample(blue3, population = 290),
                CoverSwatchSample(orange, population = 400),
            ),
        )
        assertTrue(primary != null && secondary != null)
        val pr = (primary!! ushr 16) and 0xFF
        val pb = primary and 0xFF
        assertTrue("Expected blue ($pb) to dominate over red ($pr)", pb > pr)
        val sr = (secondary!! ushr 16) and 0xFF
        val sb = secondary and 0xFF
        assertTrue("Expected orange secondary ($sr > $sb)", sr > sb)
    }

    @Test
    fun `achromatic cover selection stays neutral`() {
        val gray = (0xFF shl 24) or (110 shl 16) or (110 shl 8) or 110
        val white = (0xFF shl 24) or (240 shl 16) or (240 shl 8) or 240
        val (primary, _) = selectDominantCoverColors(
            listOf(
                CoverSwatchSample(gray, population = 700),
                CoverSwatchSample(white, population = 300),
            ),
        )
        assertTrue(primary != null)
        val r = (primary!! ushr 16) and 0xFF
        val g = (primary ushr 8) and 0xFF
        val b = primary and 0xFF
        assertEquals(r, g)
        assertEquals(g, b)
    }

    @Test
    fun `off-white jpeg tint stays neutral gray`() {
        val warmOffWhite = (0xFF shl 24) or (246 shl 16) or (240 shl 8) or 232
        val coolOffWhite = (0xFF shl 24) or (235 shl 16) or (240 shl 8) or 248
        val (primary, secondary) = selectDominantCoverColors(
            listOf(
                CoverSwatchSample(warmOffWhite, population = 700),
                CoverSwatchSample(coolOffWhite, population = 300),
            ),
        )
        assertTrue(primary != null && secondary != null)
        val pr = (primary!! ushr 16) and 0xFF
        val pg = (primary ushr 8) and 0xFF
        val pb = primary and 0xFF
        assertEquals(pr, pg)
        assertEquals(pg, pb)
    }

    @Test
    fun `predominantly white cover ignores tiny blue text`() {
        val white = (0xFF shl 24) or (250 shl 16) or (250 shl 8) or 250
        val smallBlue = (0xFF shl 24) or (30 shl 16) or (90 shl 8) or 220
        val (primary, _) = selectDominantCoverColors(
            listOf(
                CoverSwatchSample(white, population = 880),
                CoverSwatchSample(smallBlue, population = 60),
                CoverSwatchSample((0xFF shl 24) or (40 shl 16) or (40 shl 8) or 40, population = 60),
            ),
        )
        assertTrue(primary != null)
        val pr = (primary!! ushr 16) and 0xFF
        val pg = (primary ushr 8) and 0xFF
        val pb = primary and 0xFF
        assertEquals(pr, pg)
        assertEquals(pg, pb)
    }

    @Test
    fun `white cover with large crimson graphic keeps crimson accent`() {
        val white = (0xFF shl 24) or (250 shl 16) or (250 shl 8) or 250
        val crimson = (0xFF shl 24) or (200 shl 16) or (24 shl 8) or 44
        val (primary, _) = selectDominantCoverColors(
            listOf(
                CoverSwatchSample(white, population = 750),
                CoverSwatchSample(crimson, population = 250),
            ),
        )
        assertTrue(primary != null)
        val pr = (primary!! ushr 16) and 0xFF
        val pg = (primary ushr 8) and 0xFF
        val pb = primary and 0xFF
        assertTrue("Expected crimson red ($pr) > green ($pg) and blue ($pb)", pr > pg && pr > pb)
    }
}
