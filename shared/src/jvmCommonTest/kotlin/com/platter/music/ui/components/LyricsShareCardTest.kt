package com.platter.music.ui.components

import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.Track
import org.junit.Assert.assertEquals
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
}
