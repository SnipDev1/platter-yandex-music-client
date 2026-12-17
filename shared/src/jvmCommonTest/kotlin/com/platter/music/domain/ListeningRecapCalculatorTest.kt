package com.platter.music.domain

import com.platter.music.data.local.PlayEventEntity
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Track
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ListeningRecapCalculatorTest {

    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 3)

    private fun msOn(year: Int, month: Int, day: Int, hour: Int): Long =
        ZonedDateTime.of(year, month, day, hour, 15, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun `compute builds distinct month year and all time summaries with vibe and top tracks`() {
        val artistA = ArtistRef(1L, "Ariana Grande")
        val artistB = ArtistRef(2L, "Daft Punk")
        val t1 = Track(
            id = "t1",
            title = "into you",
            artists = "Ariana Grande",
            artistRefs = listOf(artistA),
            durationMs = 240_000L, // 4 min
            playCount = 12,
        )
        val t2 = Track(
            id = "t2",
            title = "Instant Crush",
            artists = "Daft Punk",
            artistRefs = listOf(artistB),
            durationMs = 300_000L, // 5 min
            playCount = 30,
        )

        val snapshot = ListeningStatsSnapshot(
            periodRangeLabel = "1 января — 3 декабря",
            trackStats = mapOf(
                "t1" to TrackListeningStats(
                    trackId = "t1",
                    monthCount = 8,
                    yearCount = 12,
                    allTimeCount = 12,
                    monthlyBuckets = listOf(
                        MonthlyBucket(8, "Август", 4.0),
                        MonthlyBucket(11, "Ноябрь", 8.0),
                    ),
                ),
                "t2" to TrackListeningStats(
                    trackId = "t2",
                    monthCount = 2,
                    yearCount = 10,
                    allTimeCount = 30,
                    monthlyBuckets = listOf(
                        MonthlyBucket(6, "Июнь", 8.0),
                        MonthlyBucket(12, "Декабрь", 2.0),
                    ),
                ),
            ),
            topArtists = listOf(
                ArtistListeningStats(2L, "Daft Punk", null, 30.0, listOf(MonthlyBucket(6, "Июнь", 8.0))),
                ArtistListeningStats(1L, "Ariana Grande", null, 12.0, listOf(MonthlyBucket(11, "Ноябрь", 8.0))),
            ),
        )

        val events = listOf(
            PlayEventEntity(
                trackId = "t1",
                albumId = null,
                playedAtMs = msOn(2026, 11, 20, 21), // evening
                listenedMs = 240_000L,
            ),
            PlayEventEntity(
                trackId = "t1",
                albumId = null,
                playedAtMs = msOn(2026, 11, 22, 20), // evening
                listenedMs = 240_000L,
            ),
        )

        val monthRecap = ListeningRecapCalculator.compute(
            period = PlayStatsPeriod.MONTH,
            snapshot = snapshot,
            tracksById = mapOf("t1" to t1, "t2" to t2),
            playEvents = events,
            personalTopTrackIds = setOf("t1"),
            today = today,
            zoneId = zone,
        )

        assertEquals(10, monthRecap.totalPlays)
        assertEquals(42, monthRecap.estimatedMinutes) // 8*4 + 2*5 = 42 min
        assertEquals(2, monthRecap.uniqueTracks)
        assertEquals(2, monthRecap.activeDays)
        assertEquals(TimeOfDayVibe.EVENING, monthRecap.timeOfDayVibe)
        assertEquals("t1", monthRecap.topTracks.first().trackId)
        assertEquals(true, monthRecap.topTracks.first().isPersonalTop)
        // In MONTH mode, Ariana Grande (8 plays) beats Daft Punk (2 plays)
        assertEquals("Ariana Grande", monthRecap.topArtists.first().name)

        val allRecap = ListeningRecapCalculator.compute(
            period = PlayStatsPeriod.ALL_TIME,
            snapshot = snapshot,
            tracksById = mapOf("t1" to t1, "t2" to t2),
            playEvents = events,
            today = today,
            zoneId = zone,
        )

        assertEquals(42, allRecap.totalPlays)
        assertEquals(198, allRecap.estimatedMinutes) // 12*4 + 30*5 = 198 min
        assertEquals("t2", allRecap.topTracks.first().trackId)
        assertEquals("Daft Punk", allRecap.topArtists.first().name)
        assertNotNull(allRecap.peakMonth)
        assertEquals("Июнь", allRecap.peakMonth?.monthName)
    }

    @Test
    fun `russian duration and play count formatting handles plurals`() {
        assertEquals("0 мин", ListeningRecapCalculator.formatListeningTimeRu(0))
        assertEquals("45 мин", ListeningRecapCalculator.formatListeningTimeRu(45))
        assertEquals("2 ч", ListeningRecapCalculator.formatListeningTimeRu(120))
        assertEquals("2 ч 15 мин", ListeningRecapCalculator.formatListeningTimeRu(135))

        assertEquals("1 прослушивание", ListeningRecapCalculator.formatPlaysRu(1))
        assertEquals("3 прослушивания", ListeningRecapCalculator.formatPlaysRu(3))
        assertEquals("11 прослушиваний", ListeningRecapCalculator.formatPlaysRu(11))
        assertEquals("24 прослушивания", ListeningRecapCalculator.formatPlaysRu(24))
    }

    @Test
    fun `year recap excludes zero-year artists and skips future or out-of-range buckets`() {
        val prevToday = LocalDate.of(2026, 4, 10)
        val snapshot = ListeningStatsSnapshot(
            periodRangeLabel = "1 января — 10 апреля",
            trackStats = mapOf(
                "t1" to TrackListeningStats(
                    trackId = "t1",
                    monthCount = 3,
                    yearCount = 3,
                    allTimeCount = 3,
                    monthlyBuckets = listOf(
                        MonthlyBucket(2, "Февраль", 3.0),
                        MonthlyBucket(12, "Декабрь", 99.0),
                    ),
                ),
            ),
            topArtists = listOf(
                ArtistListeningStats(1L, "Current Year", null, 3.0, listOf(MonthlyBucket(2, "Февраль", 3.0))),
                ArtistListeningStats(2L, "All-Time Only", null, 50.0, listOf(MonthlyBucket(2, "Февраль", 0.0))),
            ),
        )
        val futureEvent = PlayEventEntity(
            trackId = "t1",
            albumId = null,
            playedAtMs = msOn(2026, 4, 15, 18),
            listenedMs = 120_000L,
        )

        val yearRecap = ListeningRecapCalculator.compute(
            period = PlayStatsPeriod.YEAR,
            snapshot = snapshot,
            tracksById = emptyMap(),
            playEvents = listOf(futureEvent),
            today = prevToday,
            zoneId = zone,
        )

        assertEquals(listOf("Current Year"), yearRecap.topArtists.map { it.name })
        assertEquals(0, yearRecap.activeDays)
        assertEquals(3.0, yearRecap.monthlyActivity.sumOf { it.count }, 0.001)
    }

    @Test
    fun `week recap and expanded analytics compute streaks, depth, albums, discoveries, forgotten, and track details`() {
        val artistA = ArtistRef(10L, "Lana Del Rey")
        val artistB = ArtistRef(20L, "The Weeknd")
        val tRecent = Track(
            id = "t_new",
            albumId = "alb_1",
            title = "Say Yes To Heaven",
            artists = "Lana Del Rey",
            artistRefs = listOf(artistA),
            albumTitle = "Born To Die",
            durationMs = 200_000L,
            playCount = 3,
        )
        val tForgotten = Track(
            id = "t_old",
            albumId = "alb_2",
            title = "Starboy",
            artists = "The Weeknd",
            artistRefs = listOf(artistB),
            albumTitle = "Starboy",
            durationMs = 230_000L,
            playCount = 9,
        )
        val snapshot = ListeningStatsSnapshot(
            periodRangeLabel = "1 января — 3 декабря",
            trackStats = mapOf(
                "t_new" to TrackListeningStats(
                    trackId = "t_new",
                    weekCount = 3,
                    monthCount = 3,
                    yearCount = 3,
                    allTimeCount = 3,
                    monthlyBuckets = listOf(MonthlyBucket(12, "Декабрь", 3.0)),
                    firstPlayedAtMs = msOn(2026, 12, 1, 20),
                ),
                "t_old" to TrackListeningStats(
                    trackId = "t_old",
                    weekCount = 0,
                    monthCount = 0,
                    yearCount = 9,
                    allTimeCount = 9,
                    monthlyBuckets = listOf(MonthlyBucket(5, "Май", 9.0)),
                    firstPlayedAtMs = msOn(2026, 5, 10, 14),
                ),
            ),
            topArtists = emptyList(),
        )
        val events = listOf(
            PlayEventEntity(trackId = "t_new", albumId = "alb_1", playedAtMs = msOn(2026, 12, 1, 20), listenedMs = 180_000L),
            PlayEventEntity(trackId = "t_new", albumId = "alb_1", playedAtMs = msOn(2026, 12, 2, 20), listenedMs = 15_000L), // quick skip
            PlayEventEntity(trackId = "t_new", albumId = "alb_1", playedAtMs = msOn(2026, 12, 3, 20), listenedMs = 200_000L),
            PlayEventEntity(trackId = "t_new", albumId = "alb_1", playedAtMs = msOn(2026, 11, 24, 18), listenedMs = 120_000L), // prev week
        )
        val weekRecap = ListeningRecapCalculator.compute(
            period = PlayStatsPeriod.WEEK,
            snapshot = snapshot,
            tracksById = mapOf("t_new" to tRecent, "t_old" to tForgotten),
            playEvents = events,
            today = today,
            zoneId = zone,
        )

        assertEquals(3, weekRecap.totalPlays)
        assertEquals(3, weekRecap.currentStreakDays)
        assertEquals(3, weekRecap.longestStreakDays)
        assertEquals(20, weekRecap.peakHour)
        assertEquals(1, weekRecap.skipCount)
        assertEquals(3, weekRecap.sessionCount)
        assertEquals(33, weekRecap.diversityPercent)
        assertEquals(listOf("t_old"), weekRecap.forgottenFavorites.map { it.trackId })
        assertEquals("alb_1", weekRecap.topAlbums.firstOrNull()?.albumId)
        assertEquals(200, weekRecap.periodDeltaPercent) // 3 vs 1 prev-week play = +200%

        val trackDetails = ListeningRecapCalculator.computeTrackDetails(
            track = tRecent,
            snapshot = snapshot,
            trackEvents = events,
            zoneId = zone,
        )
        assertEquals(3, trackDetails.weekCount)
        assertEquals(1, trackDetails.skipCount)
        assertEquals(2, trackDetails.libraryRank)
        assertEquals(25.0, trackDetails.librarySharePercent, 0.1)
    }

    @Test
    fun `year recap computes peakDay, artist topTrack, firstPlayedEpochDay, seasons, and top5Share`() {
        val artistA = ArtistRef(100L, "Artist Alpha")
        val artistB = ArtistRef(200L, "Artist Beta")
        val t1 = Track(id = "s1", title = "Anthem One", artists = "Artist Alpha", artistRefs = listOf(artistA), durationMs = 180_000L, playCount = 6)
        val t2 = Track(id = "s2", title = "Summer Track", artists = "Artist Beta", artistRefs = listOf(artistB), durationMs = 240_000L, playCount = 4)

        val snapshot = ListeningStatsSnapshot(
            periodRangeLabel = "1 января — 3 декабря",
            trackStats = mapOf(
                "s1" to TrackListeningStats(
                    trackId = "s1",
                    monthCount = 6,
                    yearCount = 6,
                    allTimeCount = 6,
                    monthlyBuckets = listOf(MonthlyBucket(11, "Ноябрь", 6.0)),
                    firstPlayedAtMs = msOn(2026, 11, 14, 10),
                ),
                "s2" to TrackListeningStats(
                    trackId = "s2",
                    monthCount = 0,
                    yearCount = 4,
                    allTimeCount = 4,
                    monthlyBuckets = listOf(MonthlyBucket(7, "Июль", 4.0)),
                    firstPlayedAtMs = msOn(2026, 7, 3, 15),
                ),
            ),
            topArtists = listOf(
                ArtistListeningStats(100L, "Artist Alpha", null, 6.0, listOf(MonthlyBucket(11, "Ноябрь", 6.0))),
                ArtistListeningStats(200L, "Artist Beta", null, 4.0, listOf(MonthlyBucket(7, "Июль", 4.0))),
            ),
        )
        val events = listOf(
            PlayEventEntity(trackId = "s1", albumId = null, playedAtMs = msOn(2026, 11, 14, 20), listenedMs = 180_000L),
            PlayEventEntity(trackId = "s1", albumId = null, playedAtMs = msOn(2026, 11, 14, 21), listenedMs = 180_000L),
            PlayEventEntity(trackId = "s1", albumId = null, playedAtMs = msOn(2026, 11, 14, 22), listenedMs = 180_000L),
            PlayEventEntity(trackId = "s2", albumId = null, playedAtMs = msOn(2026, 7, 3, 15), listenedMs = 240_000L),
        )

        val yearRecap = ListeningRecapCalculator.compute(
            period = PlayStatsPeriod.YEAR,
            snapshot = snapshot,
            tracksById = mapOf("s1" to t1, "s2" to t2),
            playEvents = events,
            today = today,
            zoneId = zone,
        )

        assertNotNull(yearRecap.peakDay)
        assertEquals(LocalDate.of(2026, 11, 14).toEpochDay(), yearRecap.peakDay?.epochDay)
        assertEquals(3, yearRecap.peakDay?.plays)
        assertEquals("Anthem One", yearRecap.peakDay?.topTrackTitle)
        assertEquals(LocalDate.of(2026, 11, 14).toEpochDay(), yearRecap.repeatChampion?.peakDayEpochDay)
        assertEquals(LocalDate.of(2026, 11, 14).toEpochDay(), yearRecap.topTracks.first().firstPlayedEpochDay)
        assertEquals(100, yearRecap.top5TracksSharePercent)

        val alpha = yearRecap.topArtists.first()
        assertEquals("s1", alpha.topTrack?.id)
        assertEquals("Anthem One", alpha.topTrackTitle)
        assertEquals(1, alpha.tracksCount)
        assertEquals(18, alpha.estimatedMinutes)
        assertEquals("Ноябрь", alpha.peakMonthName)

        assertEquals(2, yearRecap.seasons.size)
        val summer = yearRecap.seasons.first { it.nameRu == "Лето" }
        val autumn = yearRecap.seasons.first { it.nameRu == "Осень" }
        assertEquals(40, summer.sharePercent)
        assertEquals("Artist Beta", summer.topHighlight)
        assertEquals(60, autumn.sharePercent)
        assertEquals("Artist Alpha", autumn.topHighlight)
        assertEquals("14 ноября", ListeningRecapCalculator.formatDayMonthRu(LocalDate.of(2026, 11, 14).toEpochDay()))
    }
}
