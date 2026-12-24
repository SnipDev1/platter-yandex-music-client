package com.platter.music.ui.components

import androidx.compose.ui.unit.dp
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.Track
import com.platter.music.playback.SleepTimerState
import com.platter.music.ui.player.extractCopyableLyrics
import com.platter.music.ui.theme.EnglishStrings
import com.platter.music.ui.theme.RussianStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackMenuSheetTest {
    @Test
    fun buildTrackShareTextIncludesAlbumUrlWhenPresentAndOmitsUrlForLocalTracks() {
        val withAlbum = Track(
            id = "12345",
            albumId = "67890",
            title = "Blank Space",
            artists = "Taylor Swift",
            durationMs = 231_000L,
        )
        assertEquals(
            "Taylor Swift — Blank Space\nhttps://music.yandex.ru/album/67890/track/12345",
            buildTrackShareText(withAlbum),
        )

        val local = withAlbum.copy(id = "local_99", albumId = null)
        assertEquals("Taylor Swift — Blank Space", buildTrackShareText(local))

        val uploaded = withAlbum.copy(id = "up_abc123", albumId = null)
        assertEquals("Taylor Swift — Blank Space", buildTrackShareText(uploaded))

        val noAlbum = withAlbum.copy(albumId = null)
        assertEquals(
            "Taylor Swift — Blank Space\nhttps://music.yandex.ru/track/12345",
            buildTrackShareText(noAlbum),
        )
    }

    @Test
    fun extractCopyableLyricsHandlesSyncedPlainAndUnavailable() {
        val synced = LyricsResult.Synced(
            listOf(
                LrcLine(timeMs = 1_000L, text = "First line  "),
                LrcLine(timeMs = 4_500L, text = "Second line"),
            ),
        )
        assertEquals("First line\nSecond line", extractCopyableLyrics(synced))
        assertEquals("Plain verse", extractCopyableLyrics(LyricsResult.Plain("  Plain verse \n")))
        assertEquals("", extractCopyableLyrics(LyricsResult.Unavailable))
    }

    @Test
    fun sleepTimerStateAndRemainingFormattingCoverActiveModes() {
        assertFalse(SleepTimerState().isActive)
        assertTrue(SleepTimerState(remainingMs = 65_000L).isActive)
        assertTrue(SleepTimerState(untilTrackEnd = true).isActive)
        assertEquals("1:05", RussianStrings.formatSleepTimerRemaining(65_000L))
        assertEquals("1:01:00", RussianStrings.formatSleepTimerRemaining(3_660_000L))
    }

    @Test
    fun customTrackMenuVectorsMatchUnified24DpViewportAndNonEmptyNodes() {
        for (vector in listOf(DownloadedTrayIconVector, SleepMoonIconVector)) {
            assertEquals("Expected 24.dp defaultWidth for ${vector.name}", 24.dp, vector.defaultWidth)
            assertEquals("Expected 24.dp defaultHeight for ${vector.name}", 24.dp, vector.defaultHeight)
            assertEquals("Expected 24f viewportWidth for ${vector.name}", 24f, vector.viewportWidth, 1e-4f)
            assertEquals("Expected 24f viewportHeight for ${vector.name}", 24f, vector.viewportHeight, 1e-4f)
            assertTrue("Expected non-empty vector nodes for ${vector.name}", vector.root.size > 0)
        }
    }

    @Test
    fun trackMenuStringsPreserveActionLabelsAcrossModes() {
        assertTrue(EnglishStrings.shuffleModeLabel(true).isNotBlank())
        assertTrue(EnglishStrings.shuffleModeLabel(false).isNotBlank())
        for (mode in RepeatMode.entries) {
            assertTrue(EnglishStrings.repeatModeLabel(mode).isNotBlank())
            assertTrue(RussianStrings.repeatModeLabel(mode).isNotBlank())
        }
        assertTrue(EnglishStrings.openPlayer.isNotBlank())
        assertTrue(EnglishStrings.openAlbum.isNotBlank())
        assertTrue(EnglishStrings.trackCommentsTitle.isNotBlank())
        assertTrue(EnglishStrings.myVibeByTrack.isNotBlank())
        assertTrue(EnglishStrings.likeAction.isNotBlank())
        assertTrue(EnglishStrings.downloadAction.isNotBlank())
        assertTrue(EnglishStrings.shareAction.isNotBlank())
        assertTrue(EnglishStrings.addToPlaylistAction.isNotBlank())
        assertTrue(EnglishStrings.sendToChatAction.isNotBlank())
        assertTrue(EnglishStrings.playNextAction.isNotBlank())
        assertTrue(EnglishStrings.addToQueueAction.isNotBlank())
        assertTrue(EnglishStrings.showLyricsAction.isNotBlank())
        assertTrue(EnglishStrings.customLyricsTitle().isNotBlank())
        assertTrue(EnglishStrings.trackDetailsAction.isNotBlank())
        assertTrue(EnglishStrings.rztMenuAction.isNotBlank())
        assertTrue(EnglishStrings.sleepTimerTitle.isNotBlank())
        assertTrue(EnglishStrings.dislikeAction.isNotBlank())
        assertTrue(EnglishStrings.dislikeDesc.isNotBlank())
    }
}
