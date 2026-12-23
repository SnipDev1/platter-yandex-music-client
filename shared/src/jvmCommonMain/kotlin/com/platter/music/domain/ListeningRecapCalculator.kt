package com.platter.music.domain

import androidx.compose.runtime.Immutable
import com.platter.music.data.local.PlayEventEntity
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Track
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json

enum class TimeOfDayVibe(
    val title: String,
    val subtitle: String,
) {
    MORNING("Утренний ритм", "Чаще всего вы слушали музыку по утрам"),
    DAY("Дневной поток", "Основная активность приходилась на дневные часы"),
    EVENING("Вечерний винил", "Больше всего треков звучало по вечерам"),
    NIGHT("Полуночный слушатель", "Музыка сопровождала вас поздней ночью"),
}

@Immutable
data class RecapPeakDay(
    val epochDay: Long,
    val plays: Int,
    val estimatedMinutes: Int,
    val topTrackTitle: String? = null,
)

@Immutable
data class RecapSeasonSummary(
    val seasonIndex: Int,
    val nameRu: String,
    val plays: Double,
    val sharePercent: Int,
    val topHighlight: String? = null,
)

@Immutable
data class RecapTrackEntry(
    val rank: Int,
    val trackId: String,
    val title: String,
    val artists: String,
    val coverUrl: String?,
    val plays: Int,
    val durationMs: Long,
    val isPersonalTop: Boolean,
    val track: Track?,
    val firstPlayedEpochDay: Long? = null,
)

@Immutable
data class RecapArtistEntry(
    val rank: Int,
    val artistId: Long,
    val name: String,
    val coverUrl: String?,
    val weightedStreams: Double,
    val sharePercent: Int,
    val monthlyBuckets: List<MonthlyBucket>,
    val topTrack: Track? = null,
    val topTrackTitle: String? = null,
    val topTrackCoverUrl: String? = null,
    val tracksCount: Int = 0,
    val estimatedMinutes: Int = 0,
    val peakMonthName: String? = null,
)

@Immutable
data class RecapAlbumEntry(
    val rank: Int,
    val albumId: String,
    val title: String,
    val artists: String,
    val coverUrl: String?,
    val plays: Int,
    val firstTrack: Track? = null,
)

@Immutable
data class RecapRepeatEntry(
    val trackId: String,
    val title: String,
    val artists: String,
    val coverUrl: String?,
    val maxDayPlays: Int,
    val totalPlays: Int,
    val track: Track? = null,
    val peakDayEpochDay: Long? = null,
)

@Immutable
data class TrackDetailedAnalytics(
    val weekCount: Int,
    val monthCount: Int,
    val yearCount: Int,
    val allTimeCount: Int,
    val totalListenedMinutes: Int,
    val isEstimatedTime: Boolean,
    val avgCompletionPercent: Int?,
    val skipCount: Int,
    val libraryRank: Int?,
    val librarySharePercent: Double,
    val firstPlayedAtMs: Long,
    val lastPlayedAtMs: Long,
    val peakDayEpochDay: Long?,
    val peakDayPlays: Int,
    val peakMonth: MonthlyBucket?,
    val monthlyBuckets: List<MonthlyBucket>,
)

@Immutable
data class ListeningRecap(
    val period: PlayStatsPeriod,
    val periodRangeLabel: String,
    val totalPlays: Int,
    val estimatedMinutes: Int,
    val uniqueTracks: Int,
    val uniqueArtists: Int,
    val activeDays: Int,
    val peakMonth: MonthlyBucket?,
    val monthlyActivity: List<MonthlyBucket>,
    val timeOfDayVibe: TimeOfDayVibe?,
    val topTracks: List<RecapTrackEntry>,
    val topArtists: List<RecapArtistEntry>,
    val hourlyCounts: List<Int> = List(24) { 0 },
    val weekdayCounts: List<Int> = List(7) { 0 },
    val peakHour: Int? = null,
    val peakWeekdayIndex: Int? = null,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val avgMinutesPerActiveDay: Int = 0,
    val avgPlaysPerActiveDay: Double = 0.0,
    val actualListenedMinutes: Int = 0,
    val avgCompletionPercent: Int? = null,
    val skipCount: Int = 0,
    val skipRatePercent: Int? = null,
    val sessionCount: Int = 0,
    val longestSessionMinutes: Int = 0,
    val avgTrackDurationSec: Int = 0,
    val topTrackDurationSec: Int? = null,
    val topAlbums: List<RecapAlbumEntry> = emptyList(),
    val newTracksDiscovered: Int = 0,
    val newTracksPercent: Int = 0,
    val newArtistsDiscovered: Int = 0,
    val diversityPercent: Int = 0,
    val repeatChampion: RecapRepeatEntry? = null,
    val periodDeltaPercent: Int? = null,
    val forgottenFavorites: List<RecapTrackEntry> = emptyList(),
    val peakDay: RecapPeakDay? = null,
    val seasons: List<RecapSeasonSummary> = emptyList(),
    val top5TracksSharePercent: Int = 0,
)

/**
 * Generates listening summaries and deep behavioral analytics for a selected period
 * from Platter's merged local + cloud stats snapshot, Room play events, and track metadata.
 */
object ListeningRecapCalculator {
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

    private const val DEFAULT_TRACK_DURATION_MS = 210_000L
    private const val SESSION_GAP_MS = 30L * 60L * 1000L
    private const val SKIP_THRESHOLD_MS = 25_000L

    fun compute(
        period: PlayStatsPeriod,
        snapshot: ListeningStatsSnapshot,
        tracksById: Map<String, Track>,
        playEvents: List<PlayEventEntity>,
        personalTopTrackIds: Set<String> = emptySet(),
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ListeningRecap {
        val year = today.year
        val visibleMonths = today.monthValue.coerceIn(1, 12)
        val weekCutoff = today.minusDays(6)
        val monthCutoff = today.minusDays(30)
        val prevWeekCutoff = weekCutoff.minusDays(7)
        val prevMonthCutoff = monthCutoff.minusDays(30)
        val isShortPeriod = period == PlayStatsPeriod.WEEK || period == PlayStatsPeriod.MONTH

        var totalPlays = 0
        var totalEstimatedMs = 0L
        var weightedTrackDurMs = 0L
        var uniqueTracks = 0
        val monthTotals = DoubleArray(visibleMonths)

        val shortArtistTotals = HashMap<Long, Double>()
        val shortArtistNames = HashMap<Long, String>()
        val shortArtistCovers = HashMap<Long, String>()
        val snapshotArtistById = snapshot.topArtists.associateBy { it.artistId }

        val periodTrackList = ArrayList<Pair<TrackListeningStats, Int>>()
        val periodArtistIds = HashSet<Long>()
        val firstSeenMsByTrack = HashMap<String, Long>()
        val firstSeenMsByArtist = HashMap<Long, Long>()

        fun noteFirstTrackMs(tid: String, ms: Long) {
            if (ms <= 0L) return
            val prev = firstSeenMsByTrack[tid]
            if (prev == null || ms < prev) firstSeenMsByTrack[tid] = ms
        }

        fun noteFirstArtistMs(aid: Long, ms: Long) {
            if (ms <= 0L) return
            val prev = firstSeenMsByArtist[aid]
            if (prev == null || ms < prev) firstSeenMsByArtist[aid] = ms
        }

        for (st in snapshot.trackStats.values) {
            if (st.firstPlayedAtMs > 0L) noteFirstTrackMs(st.trackId, st.firstPlayedAtMs)
            val plays = st.countFor(period)
            if (plays <= 0) continue

            totalPlays += plays
            uniqueTracks++
            periodTrackList.add(st to plays)

            val track = tracksById[st.trackId]
            val trackDur = track?.durationMs?.takeIf { it > 0L } ?: DEFAULT_TRACK_DURATION_MS
            totalEstimatedMs += trackDur * plays
            weightedTrackDurMs += trackDur * plays

            if (!isShortPeriod) {
                st.monthlyBuckets.forEach { bucket ->
                    val idx = bucket.monthIndex - 1
                    if (idx in 0 until visibleMonths) {
                        monthTotals[idx] += bucket.count
                    }
                }
            }

            val refs = track?.artistRefs.orEmpty()
            if (refs.isNotEmpty()) {
                val n = refs.size
                refs.forEachIndexed { idx, ref ->
                    periodArtistIds.add(ref.id)
                    if (st.firstPlayedAtMs > 0L) noteFirstArtistMs(ref.id, st.firstPlayedAtMs)
                    if (isShortPeriod) {
                        val share = when {
                            n == 1 -> 1.0
                            idx == 0 -> 0.7
                            else -> 0.3 / (n - 1)
                        }
                        shortArtistNames[ref.id] = ref.name
                        shortArtistTotals[ref.id] = (shortArtistTotals[ref.id] ?: 0.0) + plays * share
                        val cover = track?.coverUri ?: snapshotArtistById[ref.id]?.coverUri
                        if (cover != null && !shortArtistCovers.containsKey(ref.id)) {
                            shortArtistCovers[ref.id] = cover
                        }
                    }
                }
            }
        }

        val activeDates = HashSet<LocalDate>()
        val slotCounts = IntArray(4)
        val localHourly = IntArray(24)
        val localWeekday = IntArray(7)
        val eventTrackListenedMs = HashMap<String, Long>()
        val eventTrackCount = HashMap<String, Int>()
        val periodEvents = ArrayList<PlayEventEntity>()
        val dayTrackCounts = HashMap<Pair<String, LocalDate>, Int>()
        val dayTotalPlays = HashMap<LocalDate, Int>()
        val dayListenedMs = HashMap<LocalDate, Long>()
        val albumPlayCounts = HashMap<String, Int>()
        val albumCovers = HashMap<String, String>()
        val albumFirstTrack = HashMap<String, Track>()
        val artistsJsonCache = HashMap<String, List<ArtistRef>>()

        var localListenedMsSum = 0L
        var measuredCompletionSum = 0.0
        var measuredCompletionCount = 0
        var localSkipCount = 0
        var localPrevPeriodPlays = 0

        fun isDateInPeriod(d: LocalDate): Boolean = when (period) {
            PlayStatsPeriod.WEEK -> !d.isBefore(weekCutoff)
            PlayStatsPeriod.MONTH -> !d.isBefore(monthCutoff)
            PlayStatsPeriod.YEAR -> d.year == year
            PlayStatsPeriod.ALL_TIME -> true
        }

        fun isDateInPrevPeriod(d: LocalDate): Boolean = when (period) {
            PlayStatsPeriod.WEEK -> !d.isBefore(prevWeekCutoff) && d.isBefore(weekCutoff)
            PlayStatsPeriod.MONTH -> !d.isBefore(prevMonthCutoff) && d.isBefore(monthCutoff)
            PlayStatsPeriod.YEAR -> d.year == year - 1
            PlayStatsPeriod.ALL_TIME -> false
        }

        for (ev in playEvents) {
            noteFirstTrackMs(ev.trackId, ev.playedAtMs)
            val parsedRefs = if (ev.artistsJson.length > 2) {
                artistsJsonCache.getOrPut(ev.artistsJson) {
                    runCatching { lenientJson.decodeFromString<List<ArtistRef>>(ev.artistsJson) }
                        .getOrDefault(emptyList())
                }
            } else {
                emptyList()
            }
            parsedRefs.forEach { ref -> noteFirstArtistMs(ref.id, ev.playedAtMs) }

            val zdt = Instant.ofEpochMilli(ev.playedAtMs).atZone(zoneId)
            val d = zdt.toLocalDate()
            if (d.isAfter(today)) continue
            if (!isDateInPeriod(d)) {
                if (isDateInPrevPeriod(d)) localPrevPeriodPlays++
                continue
            }

            periodEvents.add(ev)
            activeDates.add(d)
            val h = zdt.hour.coerceIn(0, 23)
            localHourly[h]++
            val weekdayIdx = (d.dayOfWeek.value - 1).coerceIn(0, 6)
            localWeekday[weekdayIdx]++
            val slot = when (h) {
                in 5..11 -> 0
                in 12..17 -> 1
                in 18..22 -> 2
                else -> 3
            }
            slotCounts[slot]++

            val dayKey = ev.trackId to d
            dayTrackCounts[dayKey] = (dayTrackCounts[dayKey] ?: 0) + 1
            dayTotalPlays[d] = (dayTotalPlays[d] ?: 0) + 1

            val track = tracksById[ev.trackId]
            val estDayUnitMs = ev.listenedMs.takeIf { it > 0L }
                ?: track?.durationMs?.takeIf { it > 0L }
                ?: DEFAULT_TRACK_DURATION_MS
            dayListenedMs[d] = (dayListenedMs[d] ?: 0L) + estDayUnitMs
            val aid = ev.albumId?.takeIf { it.isNotBlank() } ?: track?.albumId?.takeIf { it.isNotBlank() }
            if (aid != null) {
                albumPlayCounts[aid] = (albumPlayCounts[aid] ?: 0) + 1
                val cov = ev.coverUri ?: track?.coverUri
                if (!cov.isNullOrBlank() && !albumCovers.containsKey(aid)) albumCovers[aid] = cov
                if (track != null && !albumFirstTrack.containsKey(aid)) albumFirstTrack[aid] = track
            }

            if (ev.listenedMs > 0L) {
                localListenedMsSum += ev.listenedMs
                eventTrackListenedMs[ev.trackId] = (eventTrackListenedMs[ev.trackId] ?: 0L) + ev.listenedMs
                eventTrackCount[ev.trackId] = (eventTrackCount[ev.trackId] ?: 0) + 1

                val durMs = track?.durationMs ?: 0L
                val skipCutoff = if (durMs > 0L) minOf(SKIP_THRESHOLD_MS, (durMs / 2L).coerceAtLeast(5_000L)) else SKIP_THRESHOLD_MS
                if (ev.listenedMs < skipCutoff) localSkipCount++
                if (durMs > 0L) {
                    measuredCompletionSum += (ev.listenedMs.toDouble() / durMs.toDouble()).coerceIn(0.0, 1.0)
                    measuredCompletionCount++
                }
            }

            if (isShortPeriod && parsedRefs.isNotEmpty()) {
                parsedRefs.forEachIndexed { idx, ref ->
                    periodArtistIds.add(ref.id)
                    shortArtistNames.putIfAbsent(ref.id, ref.name)
                    if (!shortArtistCovers.containsKey(ref.id) && ev.coverUri != null && idx == 0) {
                        shortArtistCovers[ref.id] = ev.coverUri
                    }
                }
            }
        }

        for ((tid, sumMs) in eventTrackListenedMs) {
            val track = tracksById[tid]
            val recordedEvCount = eventTrackCount[tid] ?: 0
            val fallbackUnit = track?.durationMs?.takeIf { it > 0L } ?: DEFAULT_TRACK_DURATION_MS
            val statsCount = snapshot.trackStats[tid]?.countFor(period) ?: 0
            if (recordedEvCount > 0 && statsCount >= recordedEvCount) {
                val replacedFallback = fallbackUnit * recordedEvCount
                totalEstimatedMs = (totalEstimatedMs - replacedFallback + sumMs).coerceAtLeast(sumMs)
            }
        }

        // Sessions from sorted local events
        var localSessionCount = 0
        var localLongestSessionMs = 0L
        if (periodEvents.isNotEmpty()) {
            val sortedEv = periodEvents.sortedBy { it.playedAtMs }
            localSessionCount = 1
            var sessStart = sortedEv[0].playedAtMs
            var sessEnd = sortedEv[0].playedAtMs + sortedEv[0].listenedMs.coerceAtLeast(0L)
            for (i in 1 until sortedEv.size) {
                val ev = sortedEv[i]
                if (ev.playedAtMs - sessEnd > SESSION_GAP_MS) {
                    localLongestSessionMs = maxOf(localLongestSessionMs, (sessEnd - sessStart).coerceAtLeast(0L))
                    localSessionCount++
                    sessStart = ev.playedAtMs
                    sessEnd = ev.playedAtMs + ev.listenedMs.coerceAtLeast(0L)
                } else {
                    sessEnd = maxOf(sessEnd, ev.playedAtMs + ev.listenedMs.coerceAtLeast(0L))
                }
            }
            localLongestSessionMs = maxOf(localLongestSessionMs, (sessEnd - sessStart).coerceAtLeast(0L))
        }

        val (localCurrStreak, localLongestStreak) = streakMetrics(activeDates, today)
        val cloudPeriod = snapshot.periodAnalytics[period]

        val resolvedHourly = if (cloudPeriod != null &&
            cloudPeriod.hourlyCounts.size == 24 &&
            cloudPeriod.hourlyCounts.sum() > localHourly.sum()
        ) {
            cloudPeriod.hourlyCounts
        } else {
            localHourly.toList()
        }
        val resolvedWeekday = if (cloudPeriod != null &&
            cloudPeriod.weekdayCounts.size == 7 &&
            cloudPeriod.weekdayCounts.sum() > localWeekday.sum()
        ) {
            cloudPeriod.weekdayCounts
        } else {
            localWeekday.toList()
        }

        // Recompute time-of-day vibe from resolvedHourly when local slotCounts was empty (e.g. cloud-only)
        val timeOfDayVibe = if (slotCounts.sum() > 0) {
            TimeOfDayVibe.entries[slotCounts.indices.maxByOrNull { slotCounts[it] } ?: 2]
        } else if (resolvedHourly.sum() > 0) {
            val cloudSlots = intArrayOf(
                (5..11).sumOf { resolvedHourly[it] },
                (12..17).sumOf { resolvedHourly[it] },
                (18..22).sumOf { resolvedHourly[it] },
                listOf(23, 0, 1, 2, 3, 4).sumOf { resolvedHourly[it] },
            )
            TimeOfDayVibe.entries[cloudSlots.indices.maxByOrNull { cloudSlots[it] } ?: 2]
        } else {
            null
        }

        val peakHour = if (resolvedHourly.any { it > 0 }) {
            resolvedHourly.indices.maxByOrNull { resolvedHourly[it] }
        } else {
            null
        }
        val peakWeekdayIndex = if (resolvedWeekday.any { it > 0 }) {
            resolvedWeekday.indices.maxByOrNull { resolvedWeekday[it] }
        } else {
            null
        }

        val resolvedActiveDays = maxOf(activeDates.size, cloudPeriod?.activeDays ?: 0)
        val resolvedCurrStreak = maxOf(localCurrStreak, cloudPeriod?.currentStreakDays ?: 0)
        val resolvedLongestStreak = maxOf(localLongestStreak, cloudPeriod?.longestStreakDays ?: 0, resolvedCurrStreak)
        val resolvedActualListenedMs = maxOf(localListenedMsSum, cloudPeriod?.totalListenedMs ?: 0L)
        val actualListenedMinutes = (resolvedActualListenedMs / 60_000L).toInt()
        val resolvedSessionCount = maxOf(localSessionCount, cloudPeriod?.sessionCount ?: 0)
        val resolvedLongestSessionMs = maxOf(localLongestSessionMs, cloudPeriod?.longestSessionMs ?: 0L)
        val resolvedSkipCount = maxOf(localSkipCount, cloudPeriod?.skipCount ?: 0)
        val skipDenominator = maxOf(measuredCompletionCount, resolvedSkipCount)
        val skipRatePercent = if (skipDenominator > 0 && resolvedSkipCount > 0) {
            ((resolvedSkipCount * 100.0) / skipDenominator).roundToInt().coerceIn(0, 100)
        } else if (measuredCompletionCount > 0) {
            0
        } else {
            null
        }
        val avgCompletionPercent = if (measuredCompletionCount > 0) {
            ((measuredCompletionSum / measuredCompletionCount) * 100.0).roundToInt().coerceIn(1, 100)
        } else {
            null
        }

        val monthlyActivity = if (isShortPeriod) {
            emptyList()
        } else {
            (0 until visibleMonths).map { idx ->
                MonthlyBucket(
                    monthIndex = idx + 1,
                    monthName = MONTH_NAMES_RU[idx],
                    count = monthTotals[idx],
                )
            }
        }
        val peakMonth = monthlyActivity.filter { it.count > 0.0 }.maxByOrNull { it.count }

        val sortedPeriodTracks = periodTrackList
            .map { pair -> Triple(pair.first, pair.second, tracksById[pair.first.trackId]?.title ?: pair.first.trackId) }
            .sortedWith(
                compareByDescending<Triple<TrackListeningStats, Int, String>> { it.second }
                    .thenByDescending { it.first.allTimeCount }
                    .thenBy { it.third },
            )
            .map { (st, plays, _) -> st to plays }

        val topTracks = sortedPeriodTracks
            .take(50)
            .mapIndexed { idx, (st, plays) ->
                val tr = tracksById[st.trackId]
                val firstEpoch = firstSeenMsByTrack[st.trackId]
                    ?.takeIf { it > 0L }
                    ?.let { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate().toEpochDay() }
                RecapTrackEntry(
                    rank = idx + 1,
                    trackId = st.trackId,
                    title = tr?.title ?: "Трек #${st.trackId}",
                    artists = tr?.artists ?: "Яндекс Музыка",
                    coverUrl = tr?.coverUrl(400),
                    plays = plays,
                    durationMs = tr?.durationMs ?: 0L,
                    isPersonalTop = personalTopTrackIds.contains(st.trackId),
                    track = tr,
                    firstPlayedEpochDay = firstEpoch,
                )
            }

        val topArtistsRaw = when (period) {
            PlayStatsPeriod.WEEK, PlayStatsPeriod.MONTH -> {
                val totalWeighted = shortArtistTotals.values.sum().coerceAtLeast(1.0)
                if (shortArtistTotals.isNotEmpty()) {
                    shortArtistTotals.entries
                        .filter { it.value > 0.0 }
                        .sortedByDescending { it.value }
                        .take(5)
                        .mapIndexed { idx, (aid, streams) ->
                            val snap = snapshotArtistById[aid]
                            val rawCover = snap?.coverUri ?: shortArtistCovers[aid]
                            RecapArtistEntry(
                                rank = idx + 1,
                                artistId = aid,
                                name = shortArtistNames[aid] ?: snap?.name ?: "Исполнитель",
                                coverUrl = formatCoverUrl(rawCover, 400),
                                weightedStreams = streams,
                                sharePercent = ((streams / totalWeighted) * 100.0).roundToInt().coerceIn(1, 100),
                                monthlyBuckets = snap?.monthlyBuckets.orEmpty(),
                            )
                        }
                } else {
                    snapshotToRecapArtists(snapshot.topArtists)
                }
            }
            PlayStatsPeriod.YEAR, PlayStatsPeriod.ALL_TIME -> {
                if (period == PlayStatsPeriod.YEAR && snapshot.topArtists.any { a -> a.monthlyBuckets.any { it.count > 0.0 } }) {
                    val yearArtists = snapshot.topArtists.mapNotNull { a ->
                        val yearSum = a.monthlyBuckets.sumOf { it.count }
                        if (yearSum > 0.0) a.copy(weightedStreams = yearSum) else null
                    }.sortedByDescending { it.weightedStreams }
                    snapshotToRecapArtists(yearArtists)
                } else {
                    snapshotToRecapArtists(snapshot.topArtists)
                }
            }
        }

        // Merge cloud & local album counts
        cloudPeriod?.topAlbums?.forEach { ca ->
            val cur = albumPlayCounts[ca.albumId] ?: 0
            if (ca.plays > cur) albumPlayCounts[ca.albumId] = ca.plays
            if (!ca.coverUri.isNullOrBlank() && !albumCovers.containsKey(ca.albumId)) {
                albumCovers[ca.albumId] = ca.coverUri
            }
        }
        val tracksByAlbumId: Map<String, List<Track>> by lazy(LazyThreadSafetyMode.NONE) {
            tracksById.values
                .filter { !it.albumId.isNullOrBlank() }
                .groupBy { it.albumId!! }
        }
        val topAlbums = albumPlayCounts.entries
            .filter { it.value > 0 }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(50)
            .mapIndexed { idx, (aid, plays) ->
                val sample = albumFirstTrack[aid] ?: tracksByAlbumId[aid]?.firstOrNull()
                RecapAlbumEntry(
                    rank = idx + 1,
                    albumId = aid,
                    title = sample?.albumTitle?.takeIf { it.isNotBlank() } ?: "Альбом #$aid",
                    artists = sample?.artists?.takeIf { it.isNotBlank() } ?: "Яндекс Музыка",
                    coverUrl = formatCoverUrl(albumCovers[aid] ?: sample?.coverUri, 400),
                    plays = plays,
                    firstTrack = sample,
                )
            }

        // Discovery & diversity metrics
        var newTracksCount = 0
        for ((st, _) in periodTrackList) {
            val firstMs = firstSeenMsByTrack[st.trackId] ?: continue
            val firstDate = Instant.ofEpochMilli(firstMs).atZone(zoneId).toLocalDate()
            if (isDateInPeriod(firstDate)) newTracksCount++
        }
        var newArtistsCount = 0
        for (aid in periodArtistIds) {
            val firstMs = firstSeenMsByArtist[aid] ?: continue
            val firstDate = Instant.ofEpochMilli(firstMs).atZone(zoneId).toLocalDate()
            if (isDateInPeriod(firstDate)) newArtistsCount++
        }
        val newTracksPercent = if (uniqueTracks > 0) {
            ((newTracksCount * 100.0) / uniqueTracks).roundToInt().coerceIn(0, 100)
        } else {
            0
        }
        val diversityPercent = if (totalPlays > 0) {
            ((uniqueTracks * 100.0) / totalPlays).roundToInt().coerceIn(0, 100)
        } else {
            0
        }

        // Repeat champion: highest single-day play burst >= 2, else #1 track when >= 3 plays
        var bestDayEntry: Map.Entry<Pair<String, LocalDate>, Int>? = null
        var bestDayTotal = -1
        for (entry in dayTrackCounts.entries) {
            val total = snapshot.trackStats[entry.key.first]?.countFor(period) ?: 0
            val best = bestDayEntry
            if (best == null || entry.value > best.value || (entry.value == best.value && total > bestDayTotal)) {
                bestDayEntry = entry
                bestDayTotal = total
            }
        }
        bestDayEntry = bestDayEntry?.takeIf { it.value >= 2 }
        val repeatChampion = if (bestDayEntry != null) {
            val tid = bestDayEntry.key.first
            val tr = tracksById[tid]
            RecapRepeatEntry(
                trackId = tid,
                title = tr?.title ?: "Трек #$tid",
                artists = tr?.artists ?: "Яндекс Музыка",
                coverUrl = tr?.coverUrl(400),
                maxDayPlays = bestDayEntry.value,
                totalPlays = snapshot.trackStats[tid]?.countFor(period) ?: bestDayEntry.value,
                track = tr,
                peakDayEpochDay = bestDayEntry.key.second.toEpochDay(),
            )
        } else {
            topTracks.firstOrNull()?.takeIf { it.plays >= 3 }?.let { top ->
                RecapRepeatEntry(
                    trackId = top.trackId,
                    title = top.title,
                    artists = top.artists,
                    coverUrl = top.coverUrl,
                    maxDayPlays = top.plays,
                    totalPlays = top.plays,
                    track = top.track,
                )
            }
        }

        // Forgotten favorites: >= 5 all-time plays, 0 plays in last 30 days
        val forgottenFavorites = snapshot.trackStats.values
            .filter { it.allTimeCount >= 5 && it.monthCount == 0 }
            .map { st -> st to (tracksById[st.trackId]?.title ?: st.trackId) }
            .sortedWith(
                compareByDescending<Pair<TrackListeningStats, String>> { it.first.allTimeCount }
                    .thenBy { it.second },
            )
            .take(5)
            .mapIndexed { idx, (st, _) ->
                val tr = tracksById[st.trackId]
                RecapTrackEntry(
                    rank = idx + 1,
                    trackId = st.trackId,
                    title = tr?.title ?: "Трек #${st.trackId}",
                    artists = tr?.artists ?: "Яндекс Музыка",
                    coverUrl = tr?.coverUrl(400),
                    plays = st.allTimeCount,
                    durationMs = tr?.durationMs ?: 0L,
                    isPersonalTop = personalTopTrackIds.contains(st.trackId),
                    track = tr,
                )
            }

        val prevPeriodPlays = maxOf(localPrevPeriodPlays, cloudPeriod?.prevPeriodPlays ?: 0)
        val periodDeltaPercent = if (period != PlayStatsPeriod.ALL_TIME && prevPeriodPlays > 0 && totalPlays > 0) {
            val currentComparisonPlays = maxOf(totalPlays, periodEvents.size)
            (((currentComparisonPlays - prevPeriodPlays) * 100.0) / prevPeriodPlays).roundToInt()
        } else {
            null
        }

        val resolvedUniqueArtists = maxOf(
            periodArtistIds.size,
            if (!isShortPeriod) snapshot.topArtists.size else topArtistsRaw.size,
        )

        val estimatedMinutes = maxOf(
            actualListenedMinutes,
            (totalEstimatedMs / 60_000L).toInt(),
        ).coerceAtLeast(if (totalPlays > 0) 1 else 0)

        val peakDay = dayTotalPlays.entries.maxWithOrNull(
            compareBy<Map.Entry<LocalDate, Int>> { it.value }
                .thenBy { dayListenedMs[it.key] ?: 0L }
                .thenBy { it.key.toEpochDay() },
        )?.let { (bestDate, dayPlays) ->
            val topTidOnDay = dayTrackCounts.entries
                .asSequence()
                .filter { it.key.second == bestDate }
                .maxWithOrNull(
                    compareBy<Map.Entry<Pair<String, LocalDate>, Int>> { it.value }
                        .thenBy { tracksById[it.key.first]?.title ?: "" },
                )
                ?.key
                ?.first
            RecapPeakDay(
                epochDay = bestDate.toEpochDay(),
                plays = dayPlays,
                estimatedMinutes = ((dayListenedMs[bestDate] ?: 0L) / 60_000L).toInt().coerceAtLeast(1),
                topTrackTitle = topTidOnDay?.let { tracksById[it]?.title },
            )
        }

        val topArtists = topArtistsRaw.map { artist ->
            val matched = sortedPeriodTracks.mapNotNull { (st, plays) ->
                val tr = tracksById[st.trackId] ?: return@mapNotNull null
                val matchesRef = tr.artistRefs.any { it.id == artist.artistId }
                val matchesName = tr.artistRefs.isEmpty() && artist.name.isNotBlank() &&
                    tr.artists.contains(artist.name, ignoreCase = true)
                if (matchesRef || matchesName) tr to plays else null
            }
            val heroTrack = matched.firstOrNull()?.first
            val matchedMinutes = matched.sumOf { (tr, plays) ->
                val dur = tr.durationMs.takeIf { it > 0L } ?: DEFAULT_TRACK_DURATION_MS
                (dur * plays) / 60_000L
            }.toInt()
            val resolvedArtistMinutes = if (matchedMinutes > 0) {
                matchedMinutes
            } else if (estimatedMinutes > 0 && artist.sharePercent > 0) {
                ((estimatedMinutes * artist.sharePercent) / 100.0).roundToInt()
            } else {
                0
            }
            artist.copy(
                topTrack = heroTrack,
                topTrackTitle = heroTrack?.title,
                topTrackCoverUrl = heroTrack?.coverUrl(400),
                tracksCount = matched.size,
                estimatedMinutes = resolvedArtistMinutes,
                peakMonthName = artist.monthlyBuckets.filter { it.count > 0.0 }.maxByOrNull { it.count }?.monthName,
            )
        }

        val seasons = if (!isShortPeriod && monthlyActivity.any { it.count > 0.0 }) {
            val seasonSpecs = listOf(
                Triple(0, "Зима", setOf(12, 1, 2)),
                Triple(1, "Весна", setOf(3, 4, 5)),
                Triple(2, "Лето", setOf(6, 7, 8)),
                Triple(3, "Осень", setOf(9, 10, 11)),
            )
            val seasonTotals = seasonSpecs.map { (_, _, months) ->
                monthlyActivity.filter { it.monthIndex in months }.sumOf { it.count }
            }
            val totalSeasonal = seasonTotals.sum().coerceAtLeast(1.0)
            seasonSpecs.mapIndexed { idx, (seasonIdx, seasonName, months) ->
                val plays = seasonTotals[idx]
                val highlight = if (plays > 0.0) {
                    val topArtHighlight = topArtists
                        .map { a -> a.name to a.monthlyBuckets.filter { it.monthIndex in months }.sumOf { it.count } }
                        .filter { it.second > 0.0 }
                        .maxByOrNull { it.second }
                        ?.first
                    topArtHighlight ?: run {
                        var bestTitle: String? = null
                        var bestCount = 0.0
                        for ((st, _) in periodTrackList) {
                            val tr = tracksById[st.trackId] ?: continue
                            var c = 0.0
                            for (b in st.monthlyBuckets) {
                                if (b.monthIndex in months) c += b.count
                            }
                            if (c > bestCount) {
                                bestCount = c
                                bestTitle = tr.title
                            }
                        }
                        bestTitle
                    }
                } else {
                    null
                }
                RecapSeasonSummary(
                    seasonIndex = seasonIdx,
                    nameRu = seasonName,
                    plays = plays,
                    sharePercent = if (plays > 0.0) ((plays * 100.0) / totalSeasonal).roundToInt().coerceIn(1, 100) else 0,
                    topHighlight = highlight,
                )
            }.filter { it.plays > 0.0 }
        } else {
            emptyList()
        }

        val top5TracksSharePercent = if (totalPlays > 0 && topTracks.isNotEmpty()) {
            ((topTracks.take(5).sumOf { it.plays } * 100.0) / totalPlays).roundToInt().coerceIn(1, 100)
        } else {
            0
        }

        val activeDayDiv = resolvedActiveDays.coerceAtLeast(1)
        val avgMinutesPerActiveDay = if (totalPlays > 0) (estimatedMinutes / activeDayDiv).coerceAtLeast(1) else 0
        val avgPlaysPerActiveDay = if (totalPlays > 0) ((totalPlays * 10.0) / activeDayDiv).roundToInt() / 10.0 else 0.0
        val avgTrackDurationSec = if (totalPlays > 0) ((weightedTrackDurMs / totalPlays) / 1000L).toInt() else 0
        val topTrackDurations = topTracks.mapNotNull { it.durationMs.takeIf { d -> d > 0L } }
        val topTrackDurationSec = if (topTrackDurations.isNotEmpty()) {
            (topTrackDurations.average() / 1000.0).roundToInt()
        } else {
            null
        }

        val rangeLabel = when (period) {
            PlayStatsPeriod.WEEK -> formatDateRangeRu(weekCutoff, today)
            PlayStatsPeriod.MONTH -> formatDateRangeRu(monthCutoff, today)
            PlayStatsPeriod.YEAR -> snapshot.periodRangeLabel.ifBlank {
                "1 января — ${today.dayOfMonth} ${MONTH_GENITIVE_RU[(today.monthValue - 1).coerceIn(0, 11)]} $year"
            }
            PlayStatsPeriod.ALL_TIME -> "За всё время в Platter и ЯМ"
        }

        return ListeningRecap(
            period = period,
            periodRangeLabel = rangeLabel,
            totalPlays = totalPlays,
            estimatedMinutes = estimatedMinutes,
            uniqueTracks = uniqueTracks,
            uniqueArtists = resolvedUniqueArtists,
            activeDays = resolvedActiveDays,
            peakMonth = peakMonth,
            monthlyActivity = monthlyActivity,
            timeOfDayVibe = timeOfDayVibe,
            topTracks = topTracks,
            topArtists = topArtists,
            hourlyCounts = resolvedHourly,
            weekdayCounts = resolvedWeekday,
            peakHour = peakHour,
            peakWeekdayIndex = peakWeekdayIndex,
            currentStreakDays = resolvedCurrStreak,
            longestStreakDays = resolvedLongestStreak,
            avgMinutesPerActiveDay = avgMinutesPerActiveDay,
            avgPlaysPerActiveDay = avgPlaysPerActiveDay,
            actualListenedMinutes = actualListenedMinutes,
            avgCompletionPercent = avgCompletionPercent,
            skipCount = resolvedSkipCount,
            skipRatePercent = skipRatePercent,
            sessionCount = resolvedSessionCount,
            longestSessionMinutes = (resolvedLongestSessionMs / 60_000L).toInt(),
            avgTrackDurationSec = avgTrackDurationSec,
            topTrackDurationSec = topTrackDurationSec,
            topAlbums = topAlbums,
            newTracksDiscovered = newTracksCount,
            newTracksPercent = newTracksPercent,
            newArtistsDiscovered = newArtistsCount,
            diversityPercent = diversityPercent,
            repeatChampion = repeatChampion,
            periodDeltaPercent = periodDeltaPercent,
            forgottenFavorites = forgottenFavorites,
            peakDay = peakDay,
            seasons = seasons,
            top5TracksSharePercent = top5TracksSharePercent,
        )
    }

    fun computeTrackDetails(
        track: Track,
        snapshot: ListeningStatsSnapshot,
        trackEvents: List<PlayEventEntity>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): TrackDetailedAnalytics {
        val st = snapshot.trackStats[track.id]
        val weekCount = st?.weekCount ?: 0
        val monthCount = st?.monthCount ?: 0
        val yearCount = st?.yearCount ?: 0
        val allTimeCount = maxOf(st?.allTimeCount ?: 0, track.playCount)
        val buckets = st?.monthlyBuckets.orEmpty()
        val peakMonth = buckets.filter { it.count > 0.0 }.maxByOrNull { it.count }

        val localListenedMs = trackEvents.sumOf { it.listenedMs.coerceAtLeast(0L) }
        val resolvedListenedMs = maxOf(localListenedMs, st?.totalListenedMs ?: 0L)
        val isEstimated = resolvedListenedMs <= 0L
        val displayMs = if (!isEstimated) {
            resolvedListenedMs
        } else {
            val unitMs = track.durationMs.takeIf { it > 0L } ?: DEFAULT_TRACK_DURATION_MS
            unitMs * allTimeCount
        }
        val totalListenedMinutes = (displayMs / 60_000L).toInt().coerceAtLeast(if (allTimeCount > 0) 1 else 0)

        var completionSum = 0.0
        var completionCount = 0
        var skips = 0
        val dayCounts = HashMap<LocalDate, Int>()
        val durMs = track.durationMs
        val skipCutoff = if (durMs > 0L) minOf(SKIP_THRESHOLD_MS, (durMs / 2L).coerceAtLeast(5_000L)) else SKIP_THRESHOLD_MS

        for (ev in trackEvents) {
            val d = Instant.ofEpochMilli(ev.playedAtMs).atZone(zoneId).toLocalDate()
            dayCounts[d] = (dayCounts[d] ?: 0) + 1
            if (ev.listenedMs > 0L) {
                if (ev.listenedMs < skipCutoff) skips++
                if (durMs > 0L) {
                    completionSum += (ev.listenedMs.toDouble() / durMs.toDouble()).coerceIn(0.0, 1.0)
                    completionCount++
                }
            }
        }
        val avgCompletion = if (completionCount > 0) {
            ((completionSum / completionCount) * 100.0).roundToInt().coerceIn(1, 100)
        } else {
            null
        }

        val peakDayEntry = dayCounts.entries.maxByOrNull { it.value }
        var totalLibraryPlays = 0
        var higherCount = 0
        for (item in snapshot.trackStats.values) {
            if (item.allTimeCount > 0) totalLibraryPlays += item.allTimeCount
            if (allTimeCount > 0 && item.trackId != track.id && item.allTimeCount > allTimeCount) {
                higherCount++
            }
        }
        val rank = if (allTimeCount > 0 && snapshot.trackStats.isNotEmpty()) higherCount + 1 else null
        val sharePercent = if (totalLibraryPlays > 0 && allTimeCount > 0) {
            ((allTimeCount * 1000.0) / maxOf(totalLibraryPlays, allTimeCount)).roundToInt() / 10.0
        } else {
            0.0
        }

        val eventFirst = trackEvents.minOfOrNull { it.playedAtMs } ?: 0L
        val eventLast = trackEvents.maxOfOrNull { it.playedAtMs } ?: 0L
        val firstMs = listOf(eventFirst, st?.firstPlayedAtMs ?: 0L).filter { it > 0L }.minOrNull() ?: 0L
        val lastMs = maxOf(eventLast, st?.lastPlayedAtMs ?: 0L)

        return TrackDetailedAnalytics(
            weekCount = weekCount,
            monthCount = monthCount,
            yearCount = yearCount,
            allTimeCount = allTimeCount,
            totalListenedMinutes = totalListenedMinutes,
            isEstimatedTime = isEstimated,
            avgCompletionPercent = avgCompletion,
            skipCount = skips,
            libraryRank = rank,
            librarySharePercent = sharePercent,
            firstPlayedAtMs = firstMs,
            lastPlayedAtMs = lastMs,
            peakDayEpochDay = peakDayEntry?.key?.toEpochDay(),
            peakDayPlays = peakDayEntry?.value ?: 0,
            peakMonth = peakMonth,
            monthlyBuckets = buckets,
        )
    }

    private fun streakMetrics(activeDates: Set<LocalDate>, today: LocalDate): Pair<Int, Int> {
        if (activeDates.isEmpty()) return 0 to 0
        val sorted = activeDates.sorted()
        var longest = 1
        var run = 1
        for (i in 1 until sorted.size) {
            if (sorted[i].toEpochDay() - sorted[i - 1].toEpochDay() == 1L) {
                run++
                if (run > longest) longest = run
            } else {
                run = 1
            }
        }
        var anchor = if (activeDates.contains(today)) today else today.minusDays(1)
        var current = 0
        while (activeDates.contains(anchor)) {
            current++
            anchor = anchor.minusDays(1)
        }
        return current to longest
    }

    private fun formatDateRangeRu(start: LocalDate, end: LocalDate): String {
        val startStr = "${start.dayOfMonth} ${MONTH_GENITIVE_RU[(start.monthValue - 1).coerceIn(0, 11)]}"
        val endStr = "${end.dayOfMonth} ${MONTH_GENITIVE_RU[(end.monthValue - 1).coerceIn(0, 11)]}"
        return "$startStr — $endStr"
    }

    fun formatDayMonthRu(epochDay: Long): String {
        val date = LocalDate.ofEpochDay(epochDay)
        return "${date.dayOfMonth} ${MONTH_GENITIVE_RU[(date.monthValue - 1).coerceIn(0, 11)]}"
    }

    private fun snapshotToRecapArtists(artists: List<ArtistListeningStats>): List<RecapArtistEntry> {
        if (artists.isEmpty()) return emptyList()
        val totalWeighted = artists.sumOf { it.weightedStreams }.coerceAtLeast(1.0)
        return artists.take(5).mapIndexed { idx, art ->
            RecapArtistEntry(
                rank = idx + 1,
                artistId = art.artistId,
                name = art.name,
                coverUrl = formatCoverUrl(art.coverUri, 400),
                weightedStreams = art.weightedStreams,
                sharePercent = ((art.weightedStreams / totalWeighted) * 100.0).roundToInt().coerceIn(1, 100),
                monthlyBuckets = art.monthlyBuckets,
            )
        }
    }

    private fun formatCoverUrl(raw: String?, size: Int): String? {
        if (raw.isNullOrBlank()) return null
        val sized = raw.replace("%%", "${size}x$size")
        return if (sized.startsWith("http")) sized else "https://$sized"
    }

    fun formatListeningTimeRu(totalMinutes: Int): String {
        if (totalMinutes <= 0) return "0 мин"
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours > 0 && mins > 0 -> "$hours ч $mins мин"
            hours > 0 -> "$hours ч"
            else -> "$mins мин"
        }
    }

    fun formatPlaysRu(count: Int): String {
        val absCount = kotlin.math.abs(count)
        val mod100 = absCount % 100
        val mod10 = absCount % 10
        val word = when {
            mod100 in 11..14 -> "прослушиваний"
            mod10 == 1 -> "прослушивание"
            mod10 in 2..4 -> "прослушивания"
            else -> "прослушиваний"
        }
        return "$count $word"
    }
}
