package com.platter.music.domain

import com.platter.music.data.local.PlayEventEntity
import com.platter.music.domain.model.ArtistRef
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ListeningStatsCalculatorTest {

    private fun msOn(date: LocalDate): Long =
        date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun `compute aggregates month year allTime deduplicating local and remote same day`() {
        val today = LocalDate.of(2026, 11, 15)
        val soloArtist = listOf(ArtistRef(1L, "Ariana Grande"))
        val json = Json.encodeToString(soloArtist)

        val local = listOf(
            PlayEventEntity(trackId = "t1", albumId = "a1", playedAtMs = msOn(LocalDate.of(2026, 11, 10)), artistsJson = json),
            PlayEventEntity(trackId = "t1", albumId = "a1", playedAtMs = msOn(LocalDate.of(2026, 11, 10)), artistsJson = json),
            PlayEventEntity(trackId = "t1", albumId = "a1", playedAtMs = msOn(LocalDate.of(2026, 8, 5)), artistsJson = json),
        )
        // Remote also contains one entry on Nov 10 (same calendar day -> max(2, 1) = 2, not 3), plus June 3
        val remote = listOf(
            DatedPlayRecord(trackId = "t1", artists = soloArtist, coverUri = null, playedAtMs = msOn(LocalDate.of(2026, 11, 10))),
            DatedPlayRecord(trackId = "t1", artists = soloArtist, coverUri = null, playedAtMs = msOn(LocalDate.of(2026, 6, 3))),
        )
        val likesCounts = mapOf("t1" to 12)

        val snapshot = ListeningStatsCalculator.compute(
            localEvents = local,
            remoteRecords = remote,
            likesPlayCounts = likesCounts,
            today = today,
            zoneId = ZoneOffset.UTC,
        )

        val st = snapshot.trackStats["t1"]!!
        assertEquals(2, st.monthCount) // Nov 10 (2 plays)
        assertEquals(4, st.yearCount)  // Jun 3 (1) + Aug 5 (1) + Nov 10 (2)
        assertEquals(12, st.allTimeCount) // max(4 dated, 12 likes)
        assertEquals(11, st.monthlyBuckets.size) // Jan..Nov
        assertEquals(1.0, st.monthlyBuckets[5].count, 0.001) // June (idx 5)
        assertEquals(1.0, st.monthlyBuckets[7].count, 0.001) // August (idx 7)
        assertEquals(2.0, st.monthlyBuckets[10].count, 0.001) // November (idx 10)
    }

    @Test
    fun `compute calculates weighted artist streams for solo and feat tracks`() {
        val today = LocalDate.of(2026, 11, 15)
        val dayMs = msOn(LocalDate.of(2026, 9, 1))
        val duo = listOf(ArtistRef(10L, "Primary"), ArtistRef(20L, "Featured"))
        val trio = listOf(ArtistRef(10L, "Primary"), ArtistRef(20L, "Featured"), ArtistRef(30L, "Third"))

        val remote = listOf(
            DatedPlayRecord(trackId = "s", artists = listOf(ArtistRef(10L, "Primary")), coverUri = null, playedAtMs = dayMs),
            DatedPlayRecord(trackId = "d", artists = duo, coverUri = null, playedAtMs = dayMs),
            DatedPlayRecord(trackId = "tr", artists = trio, coverUri = null, playedAtMs = dayMs),
        )

        val snapshot = ListeningStatsCalculator.compute(
            localEvents = emptyList(),
            remoteRecords = remote,
            likesPlayCounts = emptyMap(),
            today = today,
            zoneId = ZoneOffset.UTC,
        )

        val byId = snapshot.topArtists.associateBy { it.artistId }
        // Primary: 1.0 + 0.7 + 0.7 = 2.4
        assertEquals(2.4, byId[10L]!!.weightedStreams, 0.001)
        // Featured: 0.3 + 0.15 = 0.45
        assertEquals(0.45, byId[20L]!!.weightedStreams, 0.001)
        // Third: 0.15
        assertEquals(0.15, byId[30L]!!.weightedStreams, 0.001)
        assertEquals("516", ListeningStatsCalculator.formatWeightedStreams(516.0))
        assertEquals("508.5", ListeningStatsCalculator.formatWeightedStreams(508.5))
    }
}
