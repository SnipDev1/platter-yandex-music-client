package com.platter.music.ui.holiday

import androidx.compose.ui.graphics.Color
import com.platter.music.domain.ListeningRecap
import com.platter.music.domain.MonthlyBucket
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.RecapAlbumEntry
import com.platter.music.domain.RecapArtistEntry
import com.platter.music.domain.RecapTrackEntry
import com.platter.music.domain.model.AppLanguage
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Track
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.ui.theme.EnglishStrings
import com.platter.music.ui.theme.RussianStrings
import com.platter.music.ui.theme.UkrainianStrings
import com.platter.music.ui.theme.shouldRecordBackdrop
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HolidayRecapSoundtrackTest {

    private fun track(id: String, title: String, artistId: Long = 1L, albumId: String = "alb_1", durMs: Long = 200_000L) =
        Track(
            id = id,
            title = title,
            artists = "Artist $artistId",
            artistRefs = listOf(ArtistRef(artistId, "Artist $artistId")),
            albumId = albumId,
            durationMs = durMs,
        )

    @Test
    fun `resolveRecapSoundtrackPlan maps slides to curated favorite tracks and deduplicates queue`() {
        val t1 = track("t1", "Top One", artistId = 10L, albumId = "a1")
        val t2 = track("t2", "Top Two", artistId = 20L, albumId = "a2")
        val t3 = track("t3", "Top Three", artistId = 30L, albumId = "a3")
        val t4 = track("t4", "Artist Hero Hit", artistId = 10L, albumId = "a1")
        val t5 = track("t5", "Fifth Song", artistId = 50L, albumId = "a5")

        val recap = ListeningRecap(
            period = PlayStatsPeriod.YEAR,
            periodRangeLabel = "2026",
            totalPlays = 100,
            estimatedMinutes = 340,
            uniqueTracks = 5,
            uniqueArtists = 4,
            activeDays = 20,
            peakMonth = null,
            monthlyActivity = emptyList(),
            timeOfDayVibe = null,
            topTracks = listOf(
                RecapTrackEntry(1, t1.id, t1.title, t1.artists, null, 30, t1.durationMs, true, t1),
                RecapTrackEntry(2, t2.id, t2.title, t2.artists, null, 20, t2.durationMs, false, t2),
                RecapTrackEntry(3, t3.id, t3.title, t3.artists, null, 15, t3.durationMs, false, t3),
                RecapTrackEntry(4, t4.id, t4.title, t4.artists, null, 12, t4.durationMs, false, t4),
                RecapTrackEntry(5, t5.id, t5.title, t5.artists, null, 10, t5.durationMs, false, t5),
            ),
            topArtists = listOf(
                RecapArtistEntry(
                    rank = 1,
                    artistId = 20L,
                    name = "Artist 20",
                    coverUrl = null,
                    weightedStreams = 45.0,
                    sharePercent = 45,
                    monthlyBuckets = emptyList(),
                    topTrack = t2,
                ),
            ),
            topAlbums = listOf(
                RecapAlbumEntry(1, "a3", "Album 3", "Artist 30", null, 15, firstTrack = t3),
            ),
        )

        val plan = resolveRecapSoundtrackPlan(recap)
        assertEquals(listOf("t1", "t2", "t3", "t4", "t5"), plan.queue.map { it.id })
        assertEquals("t1", plan.trackBySlide[FestiveRecapSlide.OPENING]?.id)
        assertEquals("t2", plan.trackBySlide[FestiveRecapSlide.TIME_MILESTONES]?.id)
        assertEquals("t3", plan.trackBySlide[FestiveRecapSlide.SEASONS_TIMELINE]?.id)
        assertEquals("t3", plan.trackBySlide[FestiveRecapSlide.SOUND_CLOCK]?.id)
        assertEquals("t2", plan.trackBySlide[FestiveRecapSlide.TOP_ARTIST]?.id)
        assertEquals("t1", plan.trackBySlide[FestiveRecapSlide.TOP_SONG]?.id)
        assertEquals("t1", plan.trackBySlide[FestiveRecapSlide.TOP_FIVE_SONGS]?.id)
        assertEquals("t3", plan.trackBySlide[FestiveRecapSlide.ALBUM_DISCOVERY]?.id)
        assertEquals("t5", plan.trackBySlide[FestiveRecapSlide.MUSICAL_AURA]?.id)
        assertEquals("t1", plan.trackBySlide[FestiveRecapSlide.WRAPPED_POSTER]?.id)
    }

    @Test
    fun `resolveRecapSoundtrackPlan handles sparse or null recaps cleanly`() {
        val emptyPlan = resolveRecapSoundtrackPlan(null)
        assertTrue(emptyPlan.queue.isEmpty())
        assertTrue(emptyPlan.trackBySlide.isEmpty())

        val solo = track("solo", "Only Song", durMs = 60_000L)
        val soloRecap = ListeningRecap(
            period = PlayStatsPeriod.YEAR,
            periodRangeLabel = "2026",
            totalPlays = 5,
            estimatedMinutes = 5,
            uniqueTracks = 1,
            uniqueArtists = 1,
            activeDays = 1,
            peakMonth = null,
            monthlyActivity = emptyList(),
            timeOfDayVibe = null,
            topTracks = listOf(RecapTrackEntry(1, solo.id, solo.title, solo.artists, null, 5, solo.durationMs, false, solo)),
            topArtists = emptyList(),
        )
        val soloPlan = resolveRecapSoundtrackPlan(soloRecap)
        assertEquals(listOf("solo"), soloPlan.queue.map { it.id })
        assertEquals("solo", soloPlan.trackBySlide[FestiveRecapSlide.MUSICAL_AURA]?.id)
    }

    @Test
    fun `computeRecapPreviewStartMs seeks to chorus window only for tracks 90s or longer`() {
        assertEquals(0L, computeRecapPreviewStartMs(0L))
        assertEquals(0L, computeRecapPreviewStartMs(75_000L))
        assertEquals(20_000L, computeRecapPreviewStartMs(90_000L))
        assertEquals(42_000L, computeRecapPreviewStartMs(240_000L))
        assertEquals(33_000L, computeRecapPreviewStartMs(150_000L))
    }

    @Test
    fun `computeRecapSinceLaunchDaySpan accounts for November 2026 app launch`() {
        val novDecRecap = ListeningRecap(
            period = PlayStatsPeriod.YEAR,
            periodRangeLabel = "2026",
            totalPlays = 42,
            estimatedMinutes = 140,
            uniqueTracks = 18,
            uniqueArtists = 7,
            activeDays = 19,
            peakMonth = null,
            monthlyActivity = listOf(
                MonthlyBucket(10, "Окт", 0.0),
                MonthlyBucket(11, "Ноя", 22.0),
                MonthlyBucket(12, "Дек", 20.0),
            ),
            timeOfDayVibe = null,
            topTracks = emptyList(),
            topArtists = emptyList(),
        )
        val (novSpan, isNovLaunch) = computeRecapSinceLaunchDaySpan(novDecRecap, LocalDate.of(2026, 12, 17))
        assertTrue(isNovLaunch)
        assertEquals(47, novSpan)

        val fullYearRecap = novDecRecap.copy(
            monthlyActivity = listOf(
                MonthlyBucket(3, "Мар", 12.0),
                MonthlyBucket(11, "Ноя", 22.0),
            ),
        )
        val (yearSpan, isLaunch) = computeRecapSinceLaunchDaySpan(fullYearRecap, LocalDate.of(2026, 12, 17))
        assertFalse(isLaunch)
        assertEquals(292, yearSpan)
    }

    @Test
    fun `holiday recap localization and full pluralized play counts cover RU EN UK cleanly`() {
        assertEquals("42 прослушивания", RussianStrings.formatPlaysCount(42))
        assertEquals("1 прослушивание", RussianStrings.formatPlaysCount(1))
        assertEquals("5 прослушиваний", RussianStrings.formatPlaysCount(5))
        assertEquals("42 plays", EnglishStrings.formatPlaysCount(42))
        assertEquals("1 play", EnglishStrings.formatPlaysCount(1))
        assertEquals("42 прослуховування", UkrainianStrings.formatPlaysCount(42))
        assertEquals("5 прослуховувань", UkrainianStrings.formatPlaysCount(5))

        assertEquals("17 дней", RussianStrings.formatDaysCount(17))
        assertEquals("2 дня", RussianStrings.formatDaysCount(2))
        assertEquals("2 дні", UkrainianStrings.formatDaysCount(2))
        assertEquals("2 days", EnglishStrings.formatDaysCount(2))
        assertEquals("4 сессии", RussianStrings.formatSessionsCount(4))
        assertEquals("4 sessions", EnglishStrings.formatSessionsCount(4))
        assertEquals("17 декабря", RussianStrings.formatDayMonth(LocalDate.of(2026, 12, 17).toEpochDay()))
        assertEquals("17 грудня", UkrainianStrings.formatDayMonth(LocalDate.of(2026, 12, 17).toEpochDay()))
        assertEquals("Dec 17", EnglishStrings.formatDayMonth(LocalDate.of(2026, 12, 17).toEpochDay()))

        val ru = holidayRecapCopy(AppLanguage.RUSSIAN)
        val en = holidayRecapCopy(AppLanguage.ENGLISH)
        val uk = holidayRecapCopy(AppLanguage.UKRAINIAN)
        assertNotEquals(ru.title2026Badge, en.title2026Badge)
        assertNotEquals(ru.title2026Badge, uk.title2026Badge)
        assertNotEquals(en.topFiveTitle, uk.topFiveTitle)
        assertFalse(ru.openingSubtitleLaunch.contains("просл."))
        assertFalse(uk.openingSubtitleLaunch.contains("просл."))
    }

    @Test
    fun `computeBeatStormTarget stays calm on pause and low energy and surges on strong beat`() {
        val heavyBeat = AudioRhythmSnapshot(
            energy = 0.85f,
            bassPulse = 0.90f,
            dynamism = 0.70f,
        )
        val calmBeat = AudioRhythmSnapshot(
            energy = 0.20f,
            bassPulse = 0.15f,
            dynamism = 0.10f,
        )
        assertEquals(0f, computeBeatStormTarget(isPlaying = false, rhythm = heavyBeat), 0.0001f)
        assertEquals(0f, computeBeatStormTarget(isPlaying = true, rhythm = calmBeat), 0.0001f)
        val activeIntensity = computeBeatStormTarget(isPlaying = true, rhythm = heavyBeat)
        assertTrue("Expected > 0.7f on strong beat, got $activeIntensity", activeIntensity > 0.7f)
        assertTrue("Expected <= 1f, got $activeIntensity", activeIntensity <= 1f)
    }

    @Test
    fun `snowfall simulation stays continuous with no backwards snap after long runtime`() {
        val sim = HolidaySnowfallSimulation(isLandscape = false)
        val dt = 1f / 60f
        val calmRhythm = AudioRhythmSnapshot(energy = 0.25f, bassPulse = 0.20f, dynamism = 0.15f)
        val heavyBeat = AudioRhythmSnapshot(energy = 0.90f, bassPulse = 0.95f, dynamism = 0.80f)
        val zeroBeat = AudioRhythmSnapshot.ZERO

        // Fast-forward 180 seconds of playback (previous implementation snapped wildly at large timeSec)
        for (frame in 0 until 180 * 60) {
            sim.step(dtSec = dt, isPlaying = true, rhythm = calmRhythm)
        }

        val prevX = FloatArray(sim.count) { sim.x[it] }
        val prevY = FloatArray(sim.count) { sim.y[it] }
        val prevActive = FloatArray(sim.count) { sim.activeAlpha[it] }

        // Alternate heavy kicks and drops every 0.25s for 5 seconds
        for (frame in 0 until 5 * 60) {
            val beatNow = if ((frame / 15) % 2 == 0) heavyBeat else zeroBeat
            sim.step(dtSec = dt, isPlaying = true, rhythm = beatNow)
            for (i in 0 until sim.count) {
                val active = sim.activeAlpha[i]
                if (active > 0.02f) {
                    assertTrue("Flake $i vy must stay downward, got ${sim.vy[i]}", sim.vy[i] > 0f)
                    if (sim.stormLevel > 0.35f) {
                        assertTrue("Flake $i vx should sweep forward during storm, got ${sim.vx[i]}", sim.vx[i] > 0f)
                    }
                    if (prevActive[i] > 0.02f) {
                        var dx = sim.x[i] - prevX[i]
                        if (dx < -0.5f) dx += 1.16f
                        if (dx > 0.5f) dx -= 1.16f
                        var dy = sim.y[i] - prevY[i]
                        if (dy < -0.5f) dy += 1.16f
                        assertTrue(
                            "Expected smooth per-frame step for flake $i, got dx=$dx dy=$dy",
                            kotlin.math.abs(dx) < 0.08f && kotlin.math.abs(dy) < 0.08f,
                        )
                    }
                }
                prevX[i] = sim.x[i]
                prevY[i] = sim.y[i]
                prevActive[i] = active
            }
        }
    }

    @Test
    fun `snowstorm holds intensity between beat kicks and winds down on pause`() {
        val sim = HolidaySnowfallSimulation(isLandscape = true)
        val dt = 1f / 60f
        val heavyBeat = AudioRhythmSnapshot(energy = 0.88f, bassPulse = 0.92f, dynamism = 0.78f)
        val drop = AudioRhythmSnapshot(energy = 0.15f, bassPulse = 0.10f, dynamism = 0.10f)

        // Periodic kicks (2 frames strong, rest lower) roughly every 0.45s (27 frames) for 4 seconds
        for (frame in 0 until 4 * 60) {
            val rhythm = if (frame % 27 < 6) heavyBeat else drop
            sim.step(dtSec = dt, isPlaying = true, rhythm = rhythm)
        }
        assertTrue("Expected sustained storm > 0.50f during active beat track, got ${sim.stormLevel}", sim.stormLevel > 0.50f)

        // Pause for 6 seconds and verify graceful decay
        for (frame in 0 until 6 * 60) {
            sim.step(dtSec = dt, isPlaying = false, rhythm = heavyBeat)
        }
        assertTrue("Expected calm decay < 0.15f after pause, got ${sim.stormLevel}", sim.stormLevel < 0.15f)
    }

    @Test
    fun `snowfall simulation populates all 4 UI depth planes with increasing fall speeds`() {
        val sim = HolidaySnowfallSimulation(isLandscape = false)
        val counts = IntArray(4)
        val fallSums = FloatArray(4)
        for (i in 0 until sim.count) {
            val p = sim.plane[i]
            assertTrue("Plane index out of 0..3: $p", p in 0..3)
            counts[p]++
            fallSums[p] += sim.baseFall[i]
        }
        for (p in 0..3) {
            assertTrue("Expected flakes on depth plane $p", counts[p] > 0)
        }
        val avg = FloatArray(4) { p -> fallSums[p] / counts[p] }
        assertTrue("Expected increasing fall speed across depth planes, got ${avg.toList()}", avg[0] < avg[1] && avg[1] < avg[2] && avg[2] < avg[3])
    }

    @Test
    fun `computeSnowParallaxCoord shifts proportionally to depth plane and wraps smoothly`() {
        val base = 0.62f
        for (p in 0..3) {
            assertEquals(base, computeSnowParallaxCoord(base, pageOffset = 0f, plane = p), 0.0001f)
        }
        val offset = 0.4f
        val shifts = FloatArray(4) { p -> base - computeSnowParallaxCoord(base, pageOffset = offset, plane = p) }
        assertTrue(
            "Expected stronger parallax shift on nearer planes, got ${shifts.toList()}",
            shifts[0] > 0f && shifts[0] < shifts[1] && shifts[1] < shifts[2] && shifts[2] < shifts[3],
        )

        // Wrap boundary check across full swipe and negative simulation edges
        val testEdges = floatArrayOf(-0.08f, -0.02f, 0.0f, 0.5f, 1.07f)
        for (edge in testEdges) {
            for (p in 0..3) {
                for (step in 0..10) {
                    val pageOff = step / 10f
                    val coord = computeSnowParallaxCoord(edge, pageOffset = pageOff, plane = p)
                    assertTrue(
                        "Wrapped coord out of [-0.08f, 1.08f]: $coord for edge=$edge p=$p off=$pageOff",
                        coord >= -0.0801f && coord <= 1.0801f,
                    )
                }
            }
        }
    }

    @Test
    fun `snowfall simulation precomputed fields stay finite and partition all planes in calm and storm steps`() {
        val sim = HolidaySnowfallSimulation(isLandscape = false)
        val seen = HashSet<Int>()
        for (p in 0..3) {
            for (idx in sim.planeIndices[p]) {
                assertTrue("Duplicate flake index $idx", seen.add(idx))
                assertEquals(p, sim.plane[idx])
                assertTrue(sim.depthWind[idx] > 0f && sim.depthFall[idx] > 0f)
            }
        }
        assertEquals(sim.count, seen.size)

        val initialY0 = sim.y[0]
        repeat(10) { sim.step(dtSec = 0.016f, isPlaying = false, rhythm = AudioRhythmSnapshot.ZERO) }
        assertTrue("Calm step should advance base flakes", sim.y[0] != initialY0)
        assertEquals(0f, sim.stormLevel, 0.0001f)

        val loud = AudioRhythmSnapshot(energy = 0.95f, bassPulse = 0.95f, dynamism = 0.9f)
        repeat(40) { sim.step(dtSec = 0.025f, isPlaying = true, rhythm = loud) }
        assertTrue("Expected storm ramp on loud beat, got ${sim.stormLevel}", sim.stormLevel > 0.2f)
        for (i in 0 until sim.count) {
            assertTrue("Non-finite position x[$i]=${sim.x[i]}", sim.x[i].isFinite())
            assertTrue("Non-finite position y[$i]=${sim.y[i]}", sim.y[i].isFinite())
            assertTrue("Non-finite rotDeg[$i]=${sim.rotDeg[i]}", sim.rotDeg[i].isFinite())
        }
    }

    @Test
    fun `quantizeRgb4 buckets near colors and keeps channels distinct`() {
        assertEquals(0x000, quantizeRgb4(Color(0xFF000000)))
        assertEquals(0xFFF, quantizeRgb4(Color(0xFFFFFFFF)))
        assertEquals(0xF00, quantizeRgb4(Color(0xFFFF0000)))
        assertEquals(0x0F0, quantizeRgb4(Color(0xFF00FF00)))
        assertEquals(0x00F, quantizeRgb4(Color(0xFF0000FF)))
        assertEquals(quantizeRgb4(Color(0xFF123456)), quantizeRgb4(Color(0xFF1E3A5F)))
        assertNotEquals(quantizeRgb4(Color(0xFF103050)), quantizeRgb4(Color(0xFF203050)))
    }

    @Test
    fun `shouldRecordBackdrop throttles steady frames and forces first or resized frame`() {
        assertTrue(shouldRecordBackdrop(isReady = false, sizeChanged = false, minRecordIntervalMs = 48L, lastRecordNanos = 100L, nowNs = 101L))
        assertTrue(shouldRecordBackdrop(isReady = true, sizeChanged = true, minRecordIntervalMs = 48L, lastRecordNanos = 100L, nowNs = 101L))
        assertTrue(shouldRecordBackdrop(isReady = true, sizeChanged = false, minRecordIntervalMs = 0L, lastRecordNanos = 100L, nowNs = 101L))
        assertTrue(shouldRecordBackdrop(isReady = true, sizeChanged = false, minRecordIntervalMs = 48L, lastRecordNanos = 0L, nowNs = 10_000_000L))
        assertFalse(shouldRecordBackdrop(isReady = true, sizeChanged = false, minRecordIntervalMs = 48L, lastRecordNanos = 100_000_000L, nowNs = 147_999_999L))
        assertTrue(shouldRecordBackdrop(isReady = true, sizeChanged = false, minRecordIntervalMs = 48L, lastRecordNanos = 100_000_000L, nowNs = 148_000_000L))
    }
}
