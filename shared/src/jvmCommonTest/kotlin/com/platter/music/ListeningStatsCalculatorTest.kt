package com.platter.music.domain

import com.platter.music.data.local.PlayEventEntity
import com.platter.music.data.repository.sanitizeTopArtistAvatars
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Track
import com.platter.music.playback.computeQueueAfterRemoval
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun `playCountThresholdMs follows Yandex 30s or 50 percent rule`() {
        assertEquals(30_000L, ListeningStatsCalculator.playCountThresholdMs(210_000L))
        assertEquals(30_000L, ListeningStatsCalculator.playCountThresholdMs(60_000L))
        assertEquals(20_000L, ListeningStatsCalculator.playCountThresholdMs(40_000L))
        assertEquals(5_000L, ListeningStatsCalculator.playCountThresholdMs(8_000L))
        assertEquals(3_000L, ListeningStatsCalculator.playCountThresholdMs(3_000L))
        assertEquals(30_000L, ListeningStatsCalculator.playCountThresholdMs(0L))
    }

    @Test
    fun `shouldCountPreviousPlayBeforeRestart counts completed or threshold plays only`() {
        assertTrue(ListeningStatsCalculator.shouldCountPreviousPlayBeforeRestart(180_000L, 12_000L, milestoneScrobbleSent = true))
        assertTrue(ListeningStatsCalculator.shouldCountPreviousPlayBeforeRestart(180_000L, 30_000L, milestoneScrobbleSent = false))
        assertTrue(ListeningStatsCalculator.shouldCountPreviousPlayBeforeRestart(40_000L, 20_000L, milestoneScrobbleSent = false))
        assertFalse(ListeningStatsCalculator.shouldCountPreviousPlayBeforeRestart(40_000L, 10_000L, milestoneScrobbleSent = false))
        assertFalse(ListeningStatsCalculator.shouldCountPreviousPlayBeforeRestart(180_000L, 5_000L, milestoneScrobbleSent = false))
    }

    @Test
    fun `computeQueueAfterRemoval shifts active index cleanly across cases`() {
        fun track(id: String) = Track(id = id, title = "Track $id", artists = "Artist")
        val q = listOf(track("t0"), track("t1"), track("t2"))

        // Removing upcoming track leaves current index untouched
        val rmUpcoming = computeQueueAfterRemoval(q, currentIndex = 1, removeIndex = 2)!!
        assertEquals(listOf("t0", "t1"), rmUpcoming.queue.map { it.id })
        assertEquals(1, rmUpcoming.newCurrentIndex)
        assertFalse(rmUpcoming.removedWasCurrent)

        // Removing earlier track decrements current index
        val rmEarlier = computeQueueAfterRemoval(q, currentIndex = 2, removeIndex = 0)!!
        assertEquals(listOf("t1", "t2"), rmEarlier.queue.map { it.id })
        assertEquals(1, rmEarlier.newCurrentIndex)
        assertFalse(rmEarlier.removedWasCurrent)

        // Removing current last track clamps index to new lastIndex and marks removedWasCurrent
        val rmCurrentLast = computeQueueAfterRemoval(q, currentIndex = 2, removeIndex = 2)!!
        assertEquals(listOf("t0", "t1"), rmCurrentLast.queue.map { it.id })
        assertEquals(1, rmCurrentLast.newCurrentIndex)
        assertTrue(rmCurrentLast.removedWasCurrent)

        // Removing sole track yields empty queue with index -1
        val rmSole = computeQueueAfterRemoval(listOf(track("only")), currentIndex = 0, removeIndex = 0)!!
        assertTrue(rmSole.queue.isEmpty())
        assertEquals(-1, rmSole.newCurrentIndex)
        assertTrue(rmSole.removedWasCurrent)

        // Out-of-bounds returns null
        assertNull(computeQueueAfterRemoval(q, currentIndex = 0, removeIndex = 5))
    }

    @Test
    fun `sanitizeTopArtistAvatars strips polluted album covers and applies only verified portraits`() {
        val polluted = ListeningStatsSnapshot(
            periodRangeLabel = "test",
            trackStats = emptyMap(),
            topArtists = listOf(
                ArtistListeningStats(1L, "Main", "polluted.album.cover/%%", 10.0, emptyList()),
                ArtistListeningStats(2L, "Featured", "other.album.cover/%%", 4.0, emptyList()),
            ),
        )
        val sanitized = sanitizeTopArtistAvatars(
            snapshot = polluted,
            verifiedAvatars = mapOf(1L to "verified.artist.portrait/%%"),
        )
        assertEquals("verified.artist.portrait/%%", sanitized.topArtists[0].coverUri)
        assertNull(sanitized.topArtists[1].coverUri)
    }
}
