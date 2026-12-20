package com.platter.music

import com.platter.music.data.api.LrcParser
import com.platter.music.data.api.LrclibApi
import com.platter.music.data.api.LrclibTrackDto
import com.platter.music.data.local.toEntity
import com.platter.music.data.repository.mergePlaylistTracksWithUploaded
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.Track
import com.platter.music.ui.artist.stepRouletteInertiaVelocity
import com.platter.music.ui.components.buildMessengerAttachCrates
import com.platter.music.ui.components.buildMessengerAttachQueueTracks
import com.platter.music.ui.player.computeDiscFlipThicknessPx
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
    fun lrcFormatAndShiftRoundTrip() {
        val lines = listOf(
            LrcLine(timeMs = 1_250L, text = "First"),
            LrcLine(timeMs = 65_400L, text = "Second"),
        )
        val formatted = LrcParser.format(lines)
        assertEquals("[00:01.25] First\n[01:05.40] Second", formatted)
        val shifted = LrcParser.shift(lines, -2_000L)
        assertEquals(0L, shifted[0].timeMs)
        assertEquals(63_400L, shifted[1].timeMs)
        val reparsed = LrcParser.parse(formatted)
        assertEquals(lines, reparsed)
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

    @Test
    fun mergePlaylistTracksWithUploadedPlacesAndClampsPositions() {
        val ym = listOf(
            Track(id = "1", title = "A", artists = "X"),
            Track(id = "2", title = "B", artists = "Y"),
        )
        val up = listOf(
            0 to Track(id = "up_first", title = "U1", artists = "Z"),
            99 to Track(id = "up_last", title = "U2", artists = "Z"),
        )
        val merged = mergePlaylistTracksWithUploaded(ym, up)
        assertEquals(listOf("up_first", "1", "2", "up_last"), merged.map { it.id })
    }

    @Test
    fun rouletteInertiaDecaysSmoothlyTowardAmbientDirection() {
        val nextPos = stepRouletteInertiaVelocity(currentVelDegPerSec = 300f, targetAmbientDegPerSec = 7.5f, dtSec = 0.2f)
        assertTrue(nextPos > 7.5f && nextPos < 300f)

        val nextNeg = stepRouletteInertiaVelocity(currentVelDegPerSec = -300f, targetAmbientDegPerSec = -7.5f, dtSec = 0.2f)
        assertTrue(nextNeg < -7.5f && nextNeg > -300f)
    }

    @Test
    fun discFlipThicknessScalesThickerWithinBounds() {
        val mid = computeDiscFlipThicknessPx(platterRadiusPx = 150f, minPx = 7.5f, maxPx = 13.5f)
        assertEquals(10.2f, mid, 0.01f)
        assertEquals(7.5f, computeDiscFlipThicknessPx(platterRadiusPx = 50f, minPx = 7.5f, maxPx = 13.5f), 0.01f)
        assertEquals(13.5f, computeDiscFlipThicknessPx(platterRadiusPx = 400f, minPx = 7.5f, maxPx = 13.5f), 0.01f)
    }

    @Test
    fun messengerAttachQueueDeduplicatesExcludesCurrentAndOrdersUpcoming() {
        val queue = listOf(
            Track(id = "a", title = "A", artists = "X"),
            Track(id = "b", title = "B", artists = "X"),
            Track(id = "c", title = "C", artists = "X"),
            Track(id = "b", title = "B dup", artists = "X"),
            Track(id = "d", title = "D", artists = "X"),
            Track(id = "a", title = "A dup", artists = "X"),
        )
        val picked = buildMessengerAttachQueueTracks(queue, currentTrackId = "b", limit = 8)
        assertEquals(listOf("c", "d", "a"), picked.map { it.id })
        assertEquals(listOf("c", "d"), buildMessengerAttachQueueTracks(queue, currentTrackId = "b", limit = 2).map { it.id })
    }

    @Test
    fun messengerAttachCratesFiltersShareableAndDeduplicates() {
        val crates = listOf(
            Crate(id = "wave", type = CrateType.MY_WAVE, title = "Wave"),
            Crate(id = "pl_1", type = CrateType.USER_PLAYLIST, title = "P1", ownerUid = 10L, kind = 1),
            Crate(id = "pl_1", type = CrateType.USER_PLAYLIST, title = "P1 dup", ownerUid = 10L, kind = 1),
            Crate(id = "loc_1", type = CrateType.LOCAL_PLAYLIST, title = "Local"),
            Crate(id = "alb_5", type = CrateType.ALBUM, title = "Album", ownerUid = 5L),
            Crate(id = "likes", type = CrateType.LIKES, title = "Likes", ownerUid = 10L),
        )
        val picked = buildMessengerAttachCrates(crates, limit = 10)
        assertEquals(listOf("pl_1", "alb_5", "likes"), picked.map { it.id })
        assertEquals(listOf("pl_1", "alb_5"), buildMessengerAttachCrates(crates, limit = 2).map { it.id })
    }
}
