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
)

/**
 * Generates Spotify Wrapped / Monthly Recap style listening summaries for a selected period
 * directly from Platter's merged local + cloud stats snapshot, Room play events, and track metadata.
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
        val monthCutoff = today.minusDays(30)

        var totalPlays = 0
        var totalEstimatedMs = 0L
        var uniqueTracks = 0
        val monthTotals = DoubleArray(visibleMonths)

        val monthArtistTotals = HashMap<Long, Double>()
        val monthArtistNames = HashMap<Long, String>()
        val monthArtistCovers = HashMap<Long, String>()
        val snapshotArtistById = snapshot.topArtists.associateBy { it.artistId }

        val periodTrackList = ArrayList<Pair<TrackListeningStats, Int>>()
        val periodArtistIds = HashSet<Long>()

        for (st in snapshot.trackStats.values) {
            val plays = st.countFor(period)
            if (plays <= 0) continue

            totalPlays += plays
            uniqueTracks++
            periodTrackList.add(st to plays)

            val track = tracksById[st.trackId]
            val trackDur = track?.durationMs?.takeIf { it > 0L } ?: DEFAULT_TRACK_DURATION_MS
            totalEstimatedMs += trackDur * plays

            if (period != PlayStatsPeriod.MONTH) {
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
                    if (period == PlayStatsPeriod.MONTH) {
                        val share = when {
                            n == 1 -> 1.0
                            idx == 0 -> 0.7
                            else -> 0.3 / (n - 1)
                        }
                        monthArtistNames[ref.id] = ref.name
                        monthArtistTotals[ref.id] = (monthArtistTotals[ref.id] ?: 0.0) + plays * share
                        val cover = track?.coverUri ?: snapshotArtistById[ref.id]?.coverUri
                        if (cover != null && !monthArtistCovers.containsKey(ref.id)) {
                            monthArtistCovers[ref.id] = cover
                        }
                    }
                }
            }
        }

        // Analyze local play events within the selected period for exact listenedMs bonus, active days, and time-of-day vibe
        val activeDates = HashSet<LocalDate>()
        val slotCounts = IntArray(4) // 0=morning, 1=day, 2=evening, 3=night
        val eventTrackListenedMs = HashMap<String, Long>()
        val eventTrackCount = HashMap<String, Int>()
        val monthArtistsJsonCache = HashMap<String, List<ArtistRef>>()

        for (ev in playEvents) {
            val zdt = Instant.ofEpochMilli(ev.playedAtMs).atZone(zoneId)
            val d = zdt.toLocalDate()
            if (d.isAfter(today)) continue
            val inPeriod = when (period) {
                PlayStatsPeriod.MONTH -> !d.isBefore(monthCutoff)
                PlayStatsPeriod.YEAR -> d.year == year
                PlayStatsPeriod.ALL_TIME -> true
            }
            if (!inPeriod) continue
            activeDates.add(d)
            val h = zdt.hour
            val slot = when (h) {
                in 5..11 -> 0
                in 12..17 -> 1
                in 18..22 -> 2
                else -> 3
            }
            slotCounts[slot]++

            if (ev.listenedMs > 0L) {
                eventTrackListenedMs[ev.trackId] = (eventTrackListenedMs[ev.trackId] ?: 0L) + ev.listenedMs
                eventTrackCount[ev.trackId] = (eventTrackCount[ev.trackId] ?: 0) + 1
            }

            if (period == PlayStatsPeriod.MONTH && ev.artistsJson.length > 2) {
                val parsed = monthArtistsJsonCache.getOrPut(ev.artistsJson) {
                    runCatching {
                        lenientJson.decodeFromString<List<ArtistRef>>(ev.artistsJson)
                    }.getOrDefault(emptyList())
                }
                parsed.forEachIndexed { idx, ref ->
                    periodArtistIds.add(ref.id)
                    monthArtistNames.putIfAbsent(ref.id, ref.name)
                    if (!monthArtistCovers.containsKey(ref.id) && ev.coverUri != null && idx == 0) {
                        monthArtistCovers[ref.id] = ev.coverUri
                    }
                }
            }
        }

        // Replace default estimated duration for events where exact listenedMs was captured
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

        val monthlyActivity = if (period == PlayStatsPeriod.MONTH) {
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

        val timeOfDayVibe = if (slotCounts.sum() > 0) {
            val bestSlot = slotCounts.indices.maxByOrNull { slotCounts[it] } ?: 2
            TimeOfDayVibe.entries[bestSlot]
        } else {
            null
        }

        val topTracks = periodTrackList
            .sortedWith(
                compareByDescending<Pair<TrackListeningStats, Int>> { it.second }
                    .thenByDescending { it.first.allTimeCount }
                    .thenBy { tracksById[it.first.trackId]?.title ?: it.first.trackId },
            )
            .take(5)
            .mapIndexed { idx, (st, plays) ->
                val tr = tracksById[st.trackId]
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
                )
            }

        val topArtists = when (period) {
            PlayStatsPeriod.MONTH -> {
                val totalWeighted = monthArtistTotals.values.sum().coerceAtLeast(1.0)
                if (monthArtistTotals.isNotEmpty()) {
                    monthArtistTotals.entries
                        .filter { it.value > 0.0 }
                        .sortedByDescending { it.value }
                        .take(5)
                        .mapIndexed { idx, (aid, streams) ->
                            val snap = snapshotArtistById[aid]
                            val rawCover = snap?.coverUri ?: monthArtistCovers[aid]
                            RecapArtistEntry(
                                rank = idx + 1,
                                artistId = aid,
                                name = monthArtistNames[aid] ?: snap?.name ?: "Исполнитель",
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

        val resolvedUniqueArtists = maxOf(
            periodArtistIds.size,
            if (period != PlayStatsPeriod.MONTH) snapshot.topArtists.size else topArtists.size,
        )

        val estimatedMinutes = (totalEstimatedMs / 60_000L).toInt()
            .coerceAtLeast(if (totalPlays > 0) 1 else 0)

        val rangeLabel = when (period) {
            PlayStatsPeriod.MONTH -> {
                val startStr = "${monthCutoff.dayOfMonth} ${MONTH_GENITIVE_RU[(monthCutoff.monthValue - 1).coerceIn(0, 11)]}"
                val endStr = "${today.dayOfMonth} ${MONTH_GENITIVE_RU[(today.monthValue - 1).coerceIn(0, 11)]}"
                "$startStr — $endStr"
            }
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
            activeDays = activeDates.size,
            peakMonth = peakMonth,
            monthlyActivity = monthlyActivity,
            timeOfDayVibe = timeOfDayVibe,
            topTracks = topTracks,
            topArtists = topArtists,
        )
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
