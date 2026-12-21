package com.platter.music

import com.platter.music.data.local.OfflineDownloadManager
import com.platter.music.data.local.PlayEventEntity
import com.platter.music.data.repository.FckCensorParser
import com.platter.music.domain.ListeningRecapCalculator
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.MonthlyBucket
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.TrackListeningStats
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Track
import com.platter.music.playback.AudioRhythmAnalyzer
import com.platter.music.playback.AudioRhythmSnapshot
import com.platter.music.ui.holiday.HolidaySnowfallSimulation
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.sin
import kotlin.system.measureNanoTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerfStressAndBenchmarkTest {

    @Test
    fun `benchmark AudioRhythmAnalyzer steady PCM chunks with small decoder frames`() {
        val analyzer = AudioRhythmAnalyzer()
        val sampleRate = 44_100
        // 256 samples ≈ 5.8 ms codec chunk: exercises sub-hop snapshot churn & spectrum pool wrap
        val chunk = ShortArray(256) { i ->
            val t = i.toDouble() / sampleRate
            ((sin(2.0 * PI * 90.0 * t) * 0.65 + sin(2.0 * PI * 820.0 * t) * 0.25) * 24_000.0).toInt().toShort()
        }
        repeat(500) { analyzer.analyzePcm16(chunk, chunk.size, sampleRate, fullSpectrumAndTempo = true) }

        var distinctRefs = 0
        var prev: AudioRhythmSnapshot? = null
        val iterations = 4_000
        val ns = measureNanoTime {
            repeat(iterations) {
                val snap = analyzer.analyzePcm16(chunk, chunk.size, sampleRate, fullSpectrumAndTempo = true)
                if (snap !== prev) {
                    distinctRefs++
                    prev = snap
                }
                assertTrue(snap.energy.isFinite() && snap.bassPulse.isFinite())
            }
        }
        val silence = ShortArray(256)
        repeat(100) { analyzer.analyzePcm16(silence, silence.size, sampleRate, fullSpectrumAndTempo = false) }
        val quietSnap = analyzer.currentSnapshot(includeSpectrum = false)
        assertTrue(quietSnap.energy.isFinite() && quietSnap.spectrum.all { it == 0f })

        println(
            "BENCH AudioRhythmAnalyzer(256f): avg=${ns / iterations}ns/call " +
                "total=${ns / 1_000_000}ms distinctSnapshots=$distinctRefs/$iterations",
        )
    }

    @Test
    fun `benchmark HolidaySnowfallSimulation calm and storm frames`() {
        val simPortrait = HolidaySnowfallSimulation(isLandscape = false)
        val simLandscape = HolidaySnowfallSimulation(isLandscape = true)
        val loud = AudioRhythmSnapshot(energy = 0.9f, bassPulse = 0.95f, dynamism = 0.85f)
        repeat(200) { simPortrait.step(0.016f, isPlaying = false, rhythm = AudioRhythmSnapshot.ZERO) }

        val iters = 5_000
        val calmNs = measureNanoTime {
            repeat(iters) { simPortrait.step(0.016f, isPlaying = false, rhythm = AudioRhythmSnapshot.ZERO) }
        }
        val stormNs = measureNanoTime {
            repeat(iters) { simLandscape.step(0.016f, isPlaying = true, rhythm = loud) }
        }
        for (i in 0 until simPortrait.count) {
            assertTrue(simPortrait.x[i].isFinite() && simPortrait.y[i].isFinite())
            assertTrue(simLandscape.x[i].isFinite() && simLandscape.y[i].isFinite())
        }
        println(
            "BENCH Snowfall.step: calm=${calmNs / iters}ns/step storm=${stormNs / iters}ns/step",
        )
    }

    @Test
    fun `benchmark ListeningRecapCalculator compute and computeTrackDetails on heavy library`() {
        val today = LocalDate.of(2026, 12, 21)
        val zone = ZoneId.of("UTC")
        val trackCount = 1_200
        val tracksById = HashMap<String, Track>(trackCount)
        val trackStats = HashMap<String, TrackListeningStats>(trackCount)
        val events = ArrayList<PlayEventEntity>(12_000)

        for (i in 0 until trackCount) {
            val tid = "t_$i"
            val aid = (i % 150).toLong() + 1L
            val albId = "alb_${i % 240}"
            tracksById[tid] = Track(
                id = tid,
                title = "Track Title $i",
                artists = "Artist $aid",
                durationMs = 180_000L + (i % 90) * 1_000L,
                albumId = albId,
                albumTitle = "Album $albId",
                coverUri = "https://avatars.yandex.net/get-music-content/1/$i/%%",
                artistRefs = listOf(ArtistRef(id = aid, name = "Artist $aid")),
            )
            val allPlays = (i % 30) + 1
            val monthPlays = if (i % 3 == 0) allPlays else 0
            val baseMs = today.minusDays((i % 180).toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
            trackStats[tid] = TrackListeningStats(
                trackId = tid,
                weekCount = if (i % 10 == 0) 2 else 0,
                monthCount = monthPlays,
                yearCount = allPlays,
                allTimeCount = allPlays,
                monthlyBuckets = listOf(
                    MonthlyBucket(11, "Ноябрь", (allPlays / 2).toDouble()),
                    MonthlyBucket(12, "Декабрь", (allPlays - allPlays / 2).toDouble()),
                ),
                totalListenedMs = allPlays * 180_000L,
                firstPlayedAtMs = baseMs,
                lastPlayedAtMs = baseMs + 60_000L,
            )
        }
        val startEpochMs = today.minusDays(45).atStartOfDay(zone).toInstant().toEpochMilli()
        for (e in 0 until 12_000) {
            val tid = "t_${e % trackCount}"
            val aid = (e % 150) + 1
            events.add(
                PlayEventEntity(
                    id = e.toLong() + 1L,
                    trackId = tid,
                    albumId = "alb_${e % 240}",
                    playedAtMs = startEpochMs + e * 300_000L,
                    artistsJson = """[{"id":$aid,"name":"Artist $aid"}]""",
                    playId = "p_$e",
                    listenedMs = 150_000L,
                ),
            )
        }
        val snapshot = ListeningStatsSnapshot(
            periodRangeLabel = "2026",
            trackStats = trackStats,
            topArtists = emptyList(),
        )

        // Warmup
        ListeningRecapCalculator.compute(PlayStatsPeriod.YEAR, snapshot, tracksById, events, today = today, zoneId = zone)

        val computeRuns = 5
        val computeNs = measureNanoTime {
            repeat(computeRuns) {
                val recap = ListeningRecapCalculator.compute(
                    PlayStatsPeriod.YEAR,
                    snapshot,
                    tracksById,
                    events,
                    today = today,
                    zoneId = zone,
                )
                assertTrue(recap.totalPlays > 0 && recap.topTracks.size == 50)
            }
        }
        val sampleTrack = tracksById["t_0"]!!
        val trackEvents = events.filter { it.trackId == "t_0" }
        val detailsRuns = 200
        val detailsNs = measureNanoTime {
            repeat(detailsRuns) {
                val d = ListeningRecapCalculator.computeTrackDetails(sampleTrack, snapshot, trackEvents, zoneId = zone)
                assertEquals(sampleTrack.id, "t_0")
                assertTrue(d.allTimeCount > 0)
            }
        }
        println(
            "BENCH ListeningRecap(1200t,12000ev): compute=${computeNs / computeRuns / 1_000_000}ms " +
                "trackDetails=${detailsNs / detailsRuns / 1_000}us",
        )
    }

    @Test
    fun `benchmark OfflineDownloadManager canonicalCoverKey`() {
        val urls = Array(64) { i ->
            "https://avatars.yandex.net/get-music-content/12345/abc.$i/400x400?foo=bar#baz"
        }
        repeat(500) { OfflineDownloadManager.canonicalCoverKey(urls[it and 63]) }
        val iters = 30_000
        var lastKey: String? = null
        val ns = measureNanoTime {
            repeat(iters) { i ->
                lastKey = OfflineDownloadManager.canonicalCoverKey(urls[i and 63])
            }
        }
        assertEquals(24, lastKey?.length)
        assertEquals(
            OfflineDownloadManager.canonicalCoverKey("https://avatars.yandex.net/get-music-content/1/a/200x200"),
            OfflineDownloadManager.canonicalCoverKey("http://avatars.yandex.net/get-music-content/1/a/1000x1000?x=1"),
        )
        println("BENCH canonicalCoverKey: avg=${ns / iters}ns/call total=${ns / 1_000_000}ms")
    }

    @Test
    fun `benchmark FckCensorParser parse large catalog`() {
        val sb = StringBuilder()
        sb.append("""{"sources":[{"tracks":{""")
        val count = 800
        for (i in 0 until count) {
            if (i > 0) sb.append(',')
            sb.append(""""$i":{"title":"T$i","artists":[{"id":${(i % 200) + 1},"name":"A${i % 200}"}],"albums":["alb_${i % 200}"]}""")
        }
        sb.append("""},"albums":{""")
        for (i in 0 until 200) {
            if (i > 0) sb.append(',')
            sb.append(""""alb_$i":{"title":"Alb$i","artists":[{"id":${i + 1},"name":"A$i"}],"trackIds":["$i","${i + 200}","${i + 400}"]}""")
        }
        sb.append("""},"artists":{""")
        for (i in 0 until 200) {
            if (i > 0) sb.append(',')
            sb.append(""""${i + 1}":{"name":"A$i"}""")
        }
        sb.append("""}}]}""")
        val json = sb.toString()

        FckCensorParser.parse(json)
        val runs = 10
        val ns = measureNanoTime {
            repeat(runs) {
                val cat = FckCensorParser.parse(json)
                assertTrue(cat.tracksById.size == count)
            }
        }
        println("BENCH FckCensorParser(800t,200alb,200art): avg=${ns / runs / 1_000_000}ms/parse")
    }

    @Test
    fun `AudioRhythmAnalyzer reuses cached snapshot between hops`() {
        val analyzer = AudioRhythmAnalyzer()
        val tiny = ShortArray(64) { 1200 }
        val s1 = analyzer.analyzePcm16(tiny, tiny.size, 44_100, fullSpectrumAndTempo = true)
        val s2 = analyzer.analyzePcm16(tiny, tiny.size, 44_100, fullSpectrumAndTempo = true)
        assertTrue("Expected cached AudioRhythmSnapshot instance when no hop committed", s1 === s2)
    }
}
