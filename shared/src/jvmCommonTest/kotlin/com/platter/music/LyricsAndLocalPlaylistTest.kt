package com.platter.music

import com.platter.music.data.api.LrclibApi
import com.platter.music.data.api.LrclibTrackDto
import com.platter.music.data.local.WhisperModelManager
import com.platter.music.data.local.toEntity
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LyricsAndLocalPlaylistTest {
    @Test
    fun lrclibSelectsSyncedWithinTolerance() {
        val candidates = listOf(
            LrclibTrackDto(id = 1, duration = 200.0, plainLyrics = "plain close"),
            LrclibTrackDto(id = 2, duration = 203.0, syncedLyrics = "[00:01.00]Synced line"),
            LrclibTrackDto(id = 3, duration = 230.0, syncedLyrics = "[00:01.00]Wrong duration"),
            LrclibTrackDto(id = 4, duration = 200.0, instrumental = true, syncedLyrics = "[00:01.00]inst"),
        )
        val picked = LrclibApi.selectBestLrclibCandidate(candidates, targetDurationSec = 200.0)
        assertNotNull(picked)
        assertEquals(2L, picked.id)

        val decoded = LrclibApi.decodeLrclibDto(picked)
        val synced = assertIs<LyricsResult.Synced>(decoded)
        assertEquals(1, synced.lines.size)
        assertEquals("Synced line", synced.lines.first().text)
    }

    @Test
    fun lrclibRejectsOutOfToleranceCandidates() {
        val candidates = listOf(
            LrclibTrackDto(id = 1, duration = 180.0, syncedLyrics = "[00:01.00]Too short"),
            LrclibTrackDto(id = 2, duration = 220.0, plainLyrics = "Too long"),
        )
        assertNull(LrclibApi.selectBestLrclibCandidate(candidates, targetDurationSec = 200.0))
    }

    @Test
    fun cleanWhisperSegmentsDropsNoiseAndCollapsesRepeats() {
        val raw = listOf(
            LrcLine(0L, "[музыка]"),
            LrcLine(1000L, "♪ (music) ♪"),
            LrcLine(2000L, "Hello world"),
            LrcLine(4000L, "Hello world"),
            LrcLine(6000L, "Hello world"),
            LrcLine(8000L, "Hello world"),
            LrcLine(7000L, "Next line"),
            LrcLine(9000L, "аплодисменты"),
        )
        val cleaned = WhisperModelManager.cleanWhisperSegments(raw)
        assertEquals(3, cleaned.size)
        assertEquals("Hello world", cleaned[0].text)
        assertEquals("Hello world", cleaned[1].text)
        assertEquals("Next line", cleaned[2].text)
        assertEquals(7000L, cleaned[2].timeMs)
    }

    @Test
    fun trackEntityRoundTripsLocalUriAndLocalPlaylistEnumExists() {
        val track = Track(
            id = "local_abc",
            albumId = null,
            title = "My Demo",
            artists = "Me",
            durationMs = 123_000L,
            localUri = "content://media/external/audio/media/42",
        )
        val restored = track.toEntity(nowMs = 1000L).toDomain()
        assertEquals(track.localUri, restored.localUri)
        assertEquals(CrateType.LOCAL_PLAYLIST, CrateType.valueOf("LOCAL_PLAYLIST"))
    }
}
