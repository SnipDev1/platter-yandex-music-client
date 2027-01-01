package com.platter.music.ui.components

import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.TrackMood
import com.platter.music.domain.model.computeTopMoods
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsShareCardTest {

    @Test
    fun extractShareableLyricLines_handlesSyncedPlainAndUnavailable() {
        val synced = LyricsResult.Synced(
            listOf(
                LrcLine(0L, "  First line "),
                LrcLine(1000L, "   "),
                LrcLine(2000L, "Second line"),
            ),
        )
        assertEquals(listOf("First line", "Second line"), extractShareableLyricLines(synced))

        val plain = LyricsResult.Plain("Line A\n\n  Line B  \n")
        assertEquals(listOf("Line A", "Line B"), extractShareableLyricLines(plain))

        assertTrue(extractShareableLyricLines(LyricsResult.Unavailable).isEmpty())
    }

    @Test
    fun toggleLyricLineSelection_enforcesMaxAndAllowsDeselect() {
        var sel = emptySet<Int>()
        for (i in 0 until 10) {
            sel = toggleLyricLineSelection(sel, i, maxLines = 8)
        }
        assertEquals((0..7).toSet(), sel)

        sel = toggleLyricLineSelection(sel, 3, maxLines = 8)
        assertEquals(7, sel.size)
        assertTrue(3 !in sel)

        sel = toggleLyricLineSelection(sel, 9, maxLines = 8)
        assertEquals(8, sel.size)
        assertTrue(9 in sel)
    }

    @Test
    fun formatSelectedLyricsQuote_ordersByTrackIndex() {
        val lines = listOf("Zero", "One", "Two", "Three")
        assertEquals("One\nThree", formatSelectedLyricsQuote(lines, setOf(3, 1)))
    }

    @Test
    fun formatLyricsCardFileName_sanitizesSpecialChars() {
        val track = Track(
            id = "12345",
            title = "Hello / World?! #2027",
            artists = "Artist",
        )
        val name = formatLyricsCardFileName(track, timestampSec = 999L)
        assertEquals("platter_lyrics_hello_world_2027_999.png", name)
    }

    @Test
    fun mapRootDropToCardFraction_clampsInsideAndRejectsOutside() {
        val card = Rect(left = 100f, top = 200f, right = 300f, bottom = 500f)
        assertNull(mapRootDropToCardFraction(Offset(50f, 300f), card))
        val inside = mapRootDropToCardFraction(Offset(200f, 350f), card)!!
        assertEquals(0.5f, inside.first, 0.001f)
        assertEquals(0.5f, inside.second, 0.001f)
        val nearEdge = mapRootDropToCardFraction(Offset(101f, 499f), card)!!
        assertEquals(0.06f, nearEdge.first, 0.001f)
        assertEquals(0.94f, nearEdge.second, 0.001f)
    }

    @Test
    fun computeTopMoods_prefersCachedGroqAndWeightsByPlays() {
        val t1 = Track(id = "1", title = "Rainy Window", artists = "Artist A")
        val t2 = Track(id = "2", title = "Generic Track", artists = "Artist B")
        val tracks = mapOf("1" to t1, "2" to t2)
        val counts = mapOf("1" to 2, "2" to 8)
        val cached = mapOf("2" to TrackMood.MYSTIC_AURORA)
        val top = computeTopMoods(tracks, counts, cached, limit = 3)
        assertEquals(2, top.size)
        assertEquals(TrackMood.MYSTIC_AURORA, top[0].mood)
        assertEquals(80, top[0].sharePercent)
        assertEquals(TrackMood.MELANCHOLIC_RAIN, top[1].mood)
        assertEquals(20, top[1].sharePercent)
    }
}
