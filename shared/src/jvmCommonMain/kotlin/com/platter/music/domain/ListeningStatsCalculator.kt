package com.platter.music.domain

import androidx.compose.runtime.Immutable
import com.platter.music.data.local.PlayEventEntity
import com.platter.music.domain.model.ArtistRef
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.serialization.json.Json

enum class PlayStatsPeriod(
    val shortLabel: String,
    val fullLabel: String,
) {
    WEEK("нед", "За неделю"),
    MONTH("мес", "За месяц"),
    YEAR("год", "За год"),
    ALL_TIME("всё", "За всё время");

    fun next(): PlayStatsPeriod = when (this) {
        WEEK -> MONTH
        MONTH -> YEAR
        YEAR -> ALL_TIME
        ALL_TIME -> WEEK
    }
}

data class DatedPlayRecord(
    val trackId: String,
    val artists: List<ArtistRef>,
    val coverUri: String?,
    val playedAtMs: Long,
)

@Immutable
data class MonthlyBucket(
    val monthIndex: Int,
    val monthName: String,
    val count: Double,
)

@Immutable
data class TrackListeningStats(
    val trackId: String,
    val weekCount: Int = 0,
    val monthCount: Int,
    val yearCount: Int,
    val allTimeCount: Int,
    val monthlyBuckets: List<MonthlyBucket>,
    val totalListenedMs: Long = 0L,
    val firstPlayedAtMs: Long = 0L,
    val lastPlayedAtMs: Long = 0L,
) {
    fun countFor(period: PlayStatsPeriod): Int = when (period) {
        PlayStatsPeriod.WEEK -> weekCount
        PlayStatsPeriod.MONTH -> monthCount
        PlayStatsPeriod.YEAR -> yearCount
        PlayStatsPeriod.ALL_TIME -> allTimeCount
    }
}

@Immutable
data class ArtistListeningStats(
    val artistId: Long,
    val name: String,
    val coverUri: String?,
    val weightedStreams: Double,
    val monthlyBuckets: List<MonthlyBucket>,
)

@Immutable
data class AlbumListeningStats(
    val albumId: String,
    val title: String? = null,
    val coverUri: String? = null,
    val plays: Int,
)

@Immutable
data class PeriodCloudAnalytics(
    val totalListenedMs: Long = 0L,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val activeDays: Int = 0,
    val hourlyCounts: List<Int> = emptyList(),
    val weekdayCounts: List<Int> = emptyList(),
    val skipCount: Int = 0,
    val sessionCount: Int = 0,
    val longestSessionMs: Long = 0L,
    val prevPeriodPlays: Int = 0,
    val topAlbums: List<AlbumListeningStats> = emptyList(),
)

@Immutable
data class ListeningStatsSnapshot(
    val periodRangeLabel: String,
    val trackStats: Map<String, TrackListeningStats>,
    val topArtists: List<ArtistListeningStats>,
    val periodAnalytics: Map<PlayStatsPeriod, PeriodCloudAnalytics> = emptyMap(),
) {
    fun countFor(
        trackId: String,
        period: PlayStatsPeriod,
        fallbackAllTime: Int = 0,
    ): Int {
        val st = trackStats[trackId]
        return when {
            st != null -> st.countFor(period).coerceAtLeast(if (period == PlayStatsPeriod.ALL_TIME) fallbackAllTime else 0)
            period == PlayStatsPeriod.ALL_TIME -> fallbackAllTime
            else -> 0
        }
    }

    companion object {
        val EMPTY = ListeningStatsSnapshot(
            periodRangeLabel = "",
            trackStats = emptyMap(),
            topArtists = emptyList(),
            periodAnalytics = emptyMap(),
        )
    }
}

/**
 * Computes monthly track histograms, period play counts (Month / Year / All-time),
 * and weighted artist streams across local Platter events and synced Yandex Music history.
 */
object ListeningStatsCalculator {
    private val lenientJson = Json { ignoreUnknownKeys = true }

    private val MONTH_NAMES_RU = arrayOf(
        "Январь",
        "Февраль",
        "Март",
        "Апрель",
        "Май",
        "Июнь",
        "Июль",
        "Август",
        "Сентябрь",
        "Октябрь",
        "Ноябрь",
        "Декабрь",
    )

    private val MONTH_GENITIVE_RU = arrayOf(
        "января",
        "февраля",
        "марта",
        "апреля",
        "мая",
        "июня",
        "июля",
        "августа",
        "сентября",
        "октября",
        "ноября",
        "декабря",
    )

    private data class TrackDayKey(
        val trackId: String,
        val date: LocalDate,
    )

    private data class DayAggregate(
        val count: Int,
        val artists: List<ArtistRef>,
    )

    /**
     * Yandex Music / standard streaming play threshold:
     * 30 s for standard tracks, 50% for short tracks (< 60 s), floor 5 s (or full duration if < 5 s).
     */
    fun playCountThresholdMs(durationMs: Long): Long {
        if (durationMs <= 0L) return 30_000L
        val minFloor = minOf(5_000L, durationMs)
        return minOf(30_000L, (durationMs / 2L).coerceAtLeast(minFloor))
    }

    fun shouldCountPreviousPlayBeforeRestart(
        durationMs: Long,
        accumulatedPlayedMs: Long,
        milestoneScrobbleSent: Boolean,
    ): Boolean = milestoneScrobbleSent || accumulatedPlayedMs >= playCountThresholdMs(durationMs)

    fun formatWeightedStreams(value: Double): String {
        val roundedInt = value.roundToLong()
        return if (abs(value - roundedInt) < 0.05) {
            roundedInt.toString()
        } else {
            val oneDecimal = ((value * 10.0).roundToLong() / 10.0)
            if (abs(oneDecimal - oneDecimal.roundToLong()) < 0.05) {
                oneDecimal.roundToLong().toString()
            } else {
                String.format(Locale.US, "%.1f", oneDecimal)
            }
        }
    }

    fun compute(
        localEvents: List<PlayEventEntity>,
        remoteRecords: List<DatedPlayRecord>,
        likesPlayCounts: Map<String, Int>,
        trackArtistLookup: Map<String, List<ArtistRef>> = emptyMap(),
        artistCoverLookup: Map<Long, String> = emptyMap(),
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ListeningStatsSnapshot {
        val year = today.year
        val visibleMonthCount = today.monthValue.coerceIn(1, 12)
        val weekCutoff = today.minusDays(6)
        val monthCutoff = today.minusDays(30)

        fun toDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zoneId).toLocalDate()

        val trackListenedMs = HashMap<String, Long>()
        val trackFirstMs = HashMap<String, Long>()
        val trackLastMs = HashMap<String, Long>()
        fun noteEventTimestamps(trackId: String, ms: Long, listenedMs: Long) {
            if (ms <= 0L) return
            val prevFirst = trackFirstMs[trackId]
            if (prevFirst == null || ms < prevFirst) trackFirstMs[trackId] = ms
            val prevLast = trackLastMs[trackId]
            if (prevLast == null || ms > prevLast) trackLastMs[trackId] = ms
            if (listenedMs > 0L) {
                trackListenedMs[trackId] = (trackListenedMs[trackId] ?: 0L) + listenedMs
            }
        }

        val localByDay = HashMap<TrackDayKey, DayAggregate>()
        val jsonCache = HashMap<String, List<ArtistRef>>()
        for (ev in localEvents) {
            noteEventTimestamps(ev.trackId, ev.playedAtMs, ev.listenedMs)
            val date = toDate(ev.playedAtMs)
            val key = TrackDayKey(ev.trackId, date)
            val prev = localByDay[key]
            val existingArtists = prev?.artists
            val artists = if (!existingArtists.isNullOrEmpty()) {
                existingArtists
            } else {
                val parsedRefs = if (ev.artistsJson.length <= 2) {
                    emptyList()
                } else {
                    jsonCache.getOrPut(ev.artistsJson) {
                        runCatching {
                            lenientJson.decodeFromString<List<ArtistRef>>(ev.artistsJson)
                        }.getOrDefault(emptyList())
                    }
                }
                parsedRefs.ifEmpty { trackArtistLookup[ev.trackId].orEmpty() }
            }
            localByDay[key] = DayAggregate(
                count = (prev?.count ?: 0) + 1,
                artists = artists,
            )
        }

        val remoteByDay = HashMap<TrackDayKey, DayAggregate>()
        for (rec in remoteRecords) {
            noteEventTimestamps(rec.trackId, rec.playedAtMs, 0L)
            val date = toDate(rec.playedAtMs)
            val refs = rec.artists.ifEmpty { trackArtistLookup[rec.trackId].orEmpty() }
            val key = TrackDayKey(rec.trackId, date)
            val prev = remoteByDay[key]
            remoteByDay[key] = DayAggregate(
                count = (prev?.count ?: 0) + 1,
                artists = prev?.artists?.takeIf { it.isNotEmpty() } ?: refs,
            )
        }

        val allKeys = HashSet<TrackDayKey>(localByDay.size + remoteByDay.size).apply {
            addAll(localByDay.keys)
            addAll(remoteByDay.keys)
        }

        val trackWeekCounts = HashMap<String, Int>()
        val trackMonthCounts = HashMap<String, Int>()
        val trackYearCounts = HashMap<String, Int>()
        val trackAllDatedCounts = HashMap<String, Int>()
        val trackMonthlyArrays = HashMap<String, IntArray>()

        val artistNames = HashMap<Long, String>()
        val artistWeightedTotals = HashMap<Long, Double>()
        val artistMonthlyArrays = HashMap<Long, DoubleArray>()

        for (key in allKeys) {
            if (key.date.isAfter(today)) continue
            val l = localByDay[key]
            val r = remoteByDay[key]
            val dayCount = maxOf(l?.count ?: 0, r?.count ?: 0)
            if (dayCount <= 0) continue

            val refs = l?.artists?.takeIf { it.isNotEmpty() }
                ?: r?.artists?.takeIf { it.isNotEmpty() }
                ?: trackArtistLookup[key.trackId].orEmpty()

            trackAllDatedCounts[key.trackId] = (trackAllDatedCounts[key.trackId] ?: 0) + dayCount
            if (!key.date.isBefore(weekCutoff)) {
                trackWeekCounts[key.trackId] = (trackWeekCounts[key.trackId] ?: 0) + dayCount
            }
            if (!key.date.isBefore(monthCutoff)) {
                trackMonthCounts[key.trackId] = (trackMonthCounts[key.trackId] ?: 0) + dayCount
            }
            if (key.date.year == year) {
                trackYearCounts[key.trackId] = (trackYearCounts[key.trackId] ?: 0) + dayCount
                val arr = trackMonthlyArrays.getOrPut(key.trackId) { IntArray(visibleMonthCount) }
                val mIdx = (key.date.monthValue - 1).coerceIn(0, visibleMonthCount - 1)
                arr[mIdx] += dayCount
            }

            if (refs.isNotEmpty()) {
                val n = refs.size
                refs.forEachIndexed { idx, ref ->
                    val share = when {
                        n == 1 -> 1.0
                        idx == 0 -> 0.7
                        else -> 0.3 / (n - 1)
                    }
                    val weighted = dayCount * share
                    artistNames[ref.id] = ref.name
                    artistWeightedTotals[ref.id] = (artistWeightedTotals[ref.id] ?: 0.0) + weighted
                    if (key.date.year == year) {
                        val aArr = artistMonthlyArrays.getOrPut(ref.id) { DoubleArray(visibleMonthCount) }
                        val mIdx = (key.date.monthValue - 1).coerceIn(0, visibleMonthCount - 1)
                        aArr[mIdx] += weighted
                    }
                }
            }
        }

        val allTrackIds = HashSet<String>().apply {
            addAll(trackAllDatedCounts.keys)
            addAll(likesPlayCounts.keys)
        }
        val trackStatsMap = HashMap<String, TrackListeningStats>(allTrackIds.size)
        for (tid in allTrackIds) {
            val arr = trackMonthlyArrays[tid] ?: IntArray(visibleMonthCount)
            val buckets = (0 until visibleMonthCount).map { idx ->
                MonthlyBucket(
                    monthIndex = idx + 1,
                    monthName = MONTH_NAMES_RU[idx],
                    count = arr[idx].toDouble(),
                )
            }
            val datedAll = trackAllDatedCounts[tid] ?: 0
            val likeAll = likesPlayCounts[tid] ?: 0
            trackStatsMap[tid] = TrackListeningStats(
                trackId = tid,
                weekCount = trackWeekCounts[tid] ?: 0,
                monthCount = trackMonthCounts[tid] ?: 0,
                yearCount = trackYearCounts[tid] ?: 0,
                allTimeCount = maxOf(datedAll, likeAll),
                monthlyBuckets = buckets,
                totalListenedMs = trackListenedMs[tid] ?: 0L,
                firstPlayedAtMs = trackFirstMs[tid] ?: 0L,
                lastPlayedAtMs = trackLastMs[tid] ?: 0L,
            )
        }

        val topArtists = artistWeightedTotals.entries
            .filter { it.value > 0.0 }
            .sortedWith(compareByDescending<Map.Entry<Long, Double>> { it.value }.thenBy { artistNames[it.key].orEmpty() })
            .take(25)
            .map { (aid, total) ->
                val aArr = artistMonthlyArrays[aid] ?: DoubleArray(visibleMonthCount)
                val buckets = (0 until visibleMonthCount).map { idx ->
                    MonthlyBucket(
                        monthIndex = idx + 1,
                        monthName = MONTH_NAMES_RU[idx],
                        count = aArr[idx],
                    )
                }
                ArtistListeningStats(
                    artistId = aid,
                    name = artistNames[aid] ?: "Исполнитель",
                    coverUri = artistCoverLookup[aid],
                    weightedStreams = total,
                    monthlyBuckets = buckets,
                )
            }

        val rangeLabel = "1 января — ${today.dayOfMonth} ${MONTH_GENITIVE_RU[(today.monthValue - 1).coerceIn(0, 11)]}"
        return ListeningStatsSnapshot(
            periodRangeLabel = rangeLabel,
            trackStats = trackStatsMap,
            topArtists = topArtists,
        )
    }
}
