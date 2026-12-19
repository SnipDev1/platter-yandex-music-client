package com.platter.music.data.repository

import com.platter.music.data.api.ArtistPageData
import com.platter.music.data.api.CloudArtistAvatarDto
import com.platter.music.data.api.CloudArtistRefDto
import com.platter.music.data.api.CloudBaselineCountDto
import com.platter.music.data.api.CloudHiddenTrackDto
import com.platter.music.data.api.CloudHistoryRecordDto
import com.platter.music.data.api.CloudPlayEventDto
import com.platter.music.data.api.CloudPlaybackStateUpsertRequest
import com.platter.music.data.api.CloudStatsSummaryDto
import com.platter.music.data.api.CloudSyncSnapshotRequest
import com.platter.music.data.api.GlobalSearchResults
import com.platter.music.data.api.PlatterStatsApi
import com.platter.music.data.api.RotorBatch
import com.platter.music.data.api.SoundCloudApi
import com.platter.music.data.api.SoundCloudApiException
import com.platter.music.data.api.SoundCloudFallbackMatcher
import com.platter.music.data.api.SoundCloudResolvedEntity
import com.platter.music.data.api.StatsApiException
import com.platter.music.data.api.YandexMusicApi
import com.platter.music.data.api.YandexMusicDeepLink
import com.platter.music.data.api.YandexMusicLinkParser
import com.platter.music.data.api.toCloudDto
import com.platter.music.data.api.toCloudPlaybackDto
import com.platter.music.data.local.AppPreferences
import com.platter.music.data.local.LocalAudioScanner
import com.platter.music.data.local.OfflineDownloadManager
import com.platter.music.data.local.PlatterDao
import com.platter.music.data.local.PlayEventEntity
import com.platter.music.data.local.PlaybackResumeSnapshot
import com.platter.music.data.local.toEntity
import com.platter.music.platform.LocalAudioProvider
import com.platter.music.platform.PlatformPaths
import com.platter.music.platform.SecureTokenStore
import com.platter.music.domain.ArtistListeningStats
import com.platter.music.domain.DatedPlayRecord
import com.platter.music.domain.ListeningStatsCalculator
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.MonthlyBucket
import com.platter.music.domain.PersonalTopCalculator
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.TrackListeningStats
import com.platter.music.domain.model.AccountInfo
import com.platter.music.domain.model.AppLanguage
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.SearchSourceFilter
import com.platter.music.domain.model.SoundCloudAccountInfo
import com.platter.music.domain.model.StreamSource
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.TrackProvider
import com.platter.music.domain.model.WavePreset
import com.platter.music.domain.model.WaveSourceMode
import com.platter.music.domain.model.WaveTuning
import com.platter.music.domain.model.fromSoundCloudArtistId
import com.platter.music.domain.model.fromSoundCloudTrackId
import com.platter.music.domain.model.isSoundCloudArtistId
import com.platter.music.domain.model.isSoundCloudTrackId
import com.platter.music.domain.model.toSoundCloudArtistId
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class MusicRepository(
    private val paths: PlatformPaths,
    private val localAudioProvider: LocalAudioProvider,
    private val api: YandexMusicApi,
    private val dao: PlatterDao,
    private val tokenStore: SecureTokenStore,
    private val prefs: AppPreferences,
    val offlineManager: OfflineDownloadManager,
    private val statsApi: PlatterStatsApi = PlatterStatsApi(api.httpClient),
    val fckCensor: FckCensorRepository? = null,
    val soundCloudApi: SoundCloudApi? = null,
    private val onClearOAuthSession: () -> Unit = {},
    private val onTrackListened: ((String) -> Unit)? = null,
) {
    private data class ScWaveSessionState(
        val seedTrackIds: MutableList<Long>,
        val seenTrackIds: MutableSet<Long>,
        var cursor: Int = 0,
        val mixYmSessionId: String? = null,
        val isMix: Boolean = false,
    )

    private val scWaveStates = ConcurrentHashMap<String, ScWaveSessionState>()
    private val failedFckCensorAudioIds = ConcurrentHashMap.newKeySet<String>()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val likeMutex = Mutex()
    private val playlistMutationMutex = Mutex()
    private var lastPlaylistAddKey: String? = null
    private var lastPlaylistAddMonoNs: Long = 0L
    private val statsAuthMutex = Mutex()
    private val statsSyncMutex = Mutex()
    private val lenientJson = Json { ignoreUnknownKeys = true }

    private val _likedTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val likedIdsFlow: StateFlow<Set<String>> = _likedTrackIds.asStateFlow()

    private val _repostedTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val repostedIdsFlow: StateFlow<Set<String>> = _repostedTrackIds.asStateFlow()

    private val _likedArtistIds = MutableStateFlow<Set<Long>>(emptySet())
    val likedArtistIdsFlow: StateFlow<Set<Long>> = _likedArtistIds.asStateFlow()

    private val _dislikedArtistIds = MutableStateFlow<Set<Long>>(emptySet())
    val dislikedArtistIdsFlow: StateFlow<Set<Long>> = _dislikedArtistIds.asStateFlow()

    private val _wavePresets = MutableStateFlow<List<WavePreset>>(emptyList())
    val wavePresetsFlow: StateFlow<List<WavePreset>> = _wavePresets.asStateFlow()

    @Volatile
    var onWarmCoverUrls: ((List<String>) -> Unit)? = null

    private val _hasSyncedLikes = MutableStateFlow(false)
    val hasSyncedLikesFlow: StateFlow<Boolean> = _hasSyncedLikes.asStateFlow()

    private val _personalTopTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val personalTopIdsFlow: StateFlow<Set<String>> = _personalTopTrackIds.asStateFlow()

    val popularTrackIdsFlow: StateFlow<Set<String>> = dao.observePopularTrackIds()
        .map { it.toSet() }
        .stateIn(repoScope, SharingStarted.Eagerly, emptySet())

    private val _playScores = MutableStateFlow<Map<String, Int>>(emptyMap())
    val playScoresFlow: StateFlow<Map<String, Int>> = _playScores.asStateFlow()

    private val _listeningStats = MutableStateFlow(ListeningStatsSnapshot.EMPTY)
    val listeningStatsFlow: StateFlow<ListeningStatsSnapshot> = _listeningStats.asStateFlow()

    @Volatile
    private var lastRemoteHistoryCounts: Map<String, Int> = emptyMap()

    @Volatile
    private var lastLikesPlayCounts: Map<String, Int> = emptyMap()

    @Volatile
    private var lastRemoteDatedRecords: List<DatedPlayRecord> = emptyList()

    @Volatile
    private var lastArtistAvatars: Map<Long, String> = emptyMap()

    @Volatile
    private var lastSummaryFetchMs: Long = 0L

    private val attemptedAvatarHydrationIds: MutableSet<Long> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val negativeArtistAvatarIds: MutableSet<Long> =
        java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val sessionEpoch = AtomicInteger(0)
    private var initJob: Job? = null

    private val _authInvalidated = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val authInvalidated: SharedFlow<Unit> = _authInvalidated.asSharedFlow()

    @Volatile
    private var localTrackIndex: LocalAudioScanner.LocalTrackIndex? = null

    @Volatile
    private var cachedCloudSummary: CloudStatsSummaryDto? = null

    private val _localDeviceTracks = MutableStateFlow<List<Track>>(emptyList())
    val localDeviceTracksFlow: StateFlow<List<Track>> = _localDeviceTracks.asStateFlow()

    val cratesFlow: Flow<List<Crate>> = dao.observeCrates()
        .map { list -> list.map { it.toDomain() } }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    val dislikedIdsFlow: Flow<Set<String>> = dao.observeDislikedTrackIds()
        .map { it.toSet() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
    val likedAlbumIdsFlow: Flow<Set<String>> = dao.observeLikedAlbumIds()
        .map { it.toSet() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
    val offlineTrackIdsFlow: Flow<Set<String>> = offlineManager.offlineTrackIds
        .map { it.toSet() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
    val offlineTracksFlow: Flow<List<Track>> = dao.observeOfflineTracks()
        .map { list ->
            val domains = list.map { it.toDomain() }
            fckCensor?.patchTracks(domains) ?: domains
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

    init {
        api.onAuthInvalidated = {
            if (tokenStore.hasStoredToken()) {
                _authInvalidated.tryEmit(Unit)
            }
        }
        api.languageProvider = {
            when (prefs.settings.value.appLanguage) {
                AppLanguage.ENGLISH -> "en"
                AppLanguage.RUSSIAN, AppLanguage.UKRAINIAN -> "ru"
                AppLanguage.SYSTEM -> if (Locale.getDefault().language.equals("en", ignoreCase = true)) "en" else "ru"
            }
        }
        initJob = repoScope.launch {
            runCatching { tokenStore.getToken() }
            runCatching { dao.observeLikedTrackIds().first().toSet() }
                .onSuccess { cached ->
                    if (_likedTrackIds.value.isEmpty() && cached.isNotEmpty()) {
                        _likedTrackIds.value = cached
                    }
                }
            prefs.settings.value.accountInfo?.uid?.let { uid ->
                val cachedAvatars = prefs.getCachedArtistAvatars(uid)
                if (cachedAvatars.isNotEmpty()) {
                    lastArtistAvatars = cachedAvatars
                }
                prefs.getCachedCloudStatsJson(uid)?.let { raw ->
                    runCatching { statsApi.json.decodeFromString<CloudStatsSummaryDto>(raw) }
                        .onSuccess { dto -> cachedCloudSummary = dto }
                }
                _wavePresets.value = prefs.getWavePresets(uid)
            }
            runCatching {
                dao.observeCrates().first()
                    .filter { it.type == CrateType.ARTIST.name }
                    .mapNotNull { it.ownerUid }
                    .toSet()
            }.onSuccess { cached ->
                if (_likedArtistIds.value.isEmpty() && cached.isNotEmpty()) {
                    _likedArtistIds.value = cached
                }
            }
            runCatching { recomputePersonalTop() }
        }
    }

    suspend fun getOrRefreshStatsJwt(forceRefresh: Boolean = false): String? {
        if (!prefs.settings.value.cloudStatsEnabled) return null
        val uid = prefs.settings.value.accountInfo?.uid ?: return null
        if (!hasToken()) return null
        if (forceRefresh) {
            return statsAuthMutex.withLock {
                tokenStore.clearStatsSession()
                fetchAndSaveStatsJwtLocked(uid)
            }
        }
        val cached = getValidCachedStatsJwt(uid)
        return cached ?: refreshStatsJwt(uid)
    }

    private fun getValidCachedStatsJwt(uid: Long): String? {
        val jwt = tokenStore.getStatsJwt(uid) ?: return null
        val expMs = tokenStore.getStatsJwtExpiresAtMs(uid)
        return if (expMs > 0L && System.currentTimeMillis() + 60_000L >= expMs) null else jwt
    }

    private suspend fun <T> withStatsJwt(block: suspend (jwt: String, uid: Long) -> T): T? {
        if (!prefs.settings.value.cloudStatsEnabled) return null
        val uid = prefs.settings.value.accountInfo?.uid ?: return null
        if (!hasToken()) return null
        val jwt = getValidCachedStatsJwt(uid) ?: refreshStatsJwt(uid) ?: return null
        return try {
            block(jwt, uid)
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: StatsApiException) {
            if (err.code == 401) {
                val fresh = statsAuthMutex.withLock {
                    if (tokenStore.getStatsJwt(uid) == jwt) {
                        tokenStore.clearStatsSession()
                    }
                    getValidCachedStatsJwt(uid) ?: fetchAndSaveStatsJwtLocked(uid)
                } ?: return null
                try {
                    block(fresh, uid)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun refreshStatsJwt(uid: Long): String? = statsAuthMutex.withLock {
        getValidCachedStatsJwt(uid)?.let { return it }
        fetchAndSaveStatsJwtLocked(uid)
    }

    private suspend fun fetchAndSaveStatsJwtLocked(uid: Long): String? {
        val yandexToken = tokenStore.getToken()?.takeIf { it.isNotBlank() }
        val scToken = tokenStore.getSoundCloudToken()?.takeIf { it.isNotBlank() }
        val auth = try {
            when {
                yandexToken != null -> statsApi.authenticateWithYandexToken(yandexToken)
                scToken != null -> statsApi.authenticateWithSoundCloudToken(scToken)
                else -> null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        } ?: return null
        if (uid > 0L && auth.uid != uid) {
            // If unified platter UID updated on server (e.g. linked account), still accept if matching
            if (prefs.settings.value.accountInfo?.uid != uid) return null
        }
        tokenStore.saveStatsSession(auth.uid, auth.accessToken, auth.expiresAtMs)
        return auth.accessToken
    }

    private fun storeCloudSummary(summary: CloudStatsSummaryDto) {
        cachedCloudSummary = summary
        lastSummaryFetchMs = System.currentTimeMillis()
        runCatching {
            prefs.saveCachedCloudStatsJson(summary.uid, statsApi.json.encodeToString(summary))
        }
    }

    private suspend fun flushUnsyncedEventsToCloud(): Boolean = statsSyncMutex.withLock {
        if (!prefs.settings.value.cloudStatsEnabled) return true
        while (true) {
            val batch = runCatching { dao.getUnsyncedPlayEvents(200) }.getOrDefault(emptyList())
            if (batch.isEmpty()) return true
            val payload = batch.map { ev ->
                val refs = runCatching {
                    lenientJson.decodeFromString<List<ArtistRef>>(ev.artistsJson)
                }.getOrDefault(emptyList())
                CloudPlayEventDto(
                    playId = ev.playId.ifBlank { "local-${ev.id}-${ev.trackId}-${ev.playedAtMs}" },
                    trackId = ev.trackId,
                    albumId = ev.albumId?.takeIf { it.isNotBlank() },
                    playedAtMs = ev.playedAtMs,
                    listenedMs = ev.listenedMs,
                    artists = refs.map { CloudArtistRefDto(it.id, it.name) },
                    // Never forward track album covers here; artist portraits are synced via artistAvatars
                    coverUri = null,
                )
            }
            val ack = withStatsJwt { jwt, _ -> statsApi.ingestEvents(jwt, payload) } ?: return false
            if (ack.accepted < 0) return false
            dao.markPlayEventsSynced(batch.map { it.id })
        }
        true
    }

    private suspend fun syncCloudStats(
        historyDated: List<DatedPlayRecord>,
        likesPlayCounts: Map<String, Int>,
        artistNamesById: Map<Long, String>,
        artistAvatars: Map<Long, String>,
    ): CloudStatsSummaryDto? = withContext(Dispatchers.IO) {
        if (!prefs.settings.value.cloudStatsEnabled) return@withContext null
        flushUnsyncedEventsToCloud()
        val tzId = ZoneId.systemDefault().id

        // Yandex tabs are newest-first; assign ordinals in chronological order per (date, trackId)
        val ordinalMap = HashMap<String, Int>()
        val historyRecords = historyDated.asReversed().takeLast(1400).map { rec ->
            val dateStr = Instant.ofEpochMilli(rec.playedAtMs).atZone(ZoneOffset.UTC).toLocalDate().toString()
            val key = "$dateStr|${rec.trackId}"
            val ord = ordinalMap[key] ?: 0
            ordinalMap[key] = ord + 1
            CloudHistoryRecordDto(
                trackId = rec.trackId,
                albumId = null,
                date = dateStr,
                ordinal = ord,
                playedAtMs = rec.playedAtMs,
                artists = rec.artists.map { CloudArtistRefDto(it.id, it.name) },
                coverUri = null,
            )
        }

        val baselines = likesPlayCounts.entries
            .filter { it.value > 0 }
            .take(2000)
            .map { (tid, cnt) -> CloudBaselineCountDto(trackId = tid, count = cnt) }

        val avatarPayloads = artistAvatars.entries
            .take(500)
            .map { (aid, uri) ->
                CloudArtistAvatarDto(
                    artistId = aid,
                    name = artistNamesById[aid] ?: "Исполнитель",
                    coverUri = uri,
                )
            }

        val hiddenPayloads = prefs.getHiddenHistoryTimestamps().entries
            .take(1000)
            .map { (tid, ts) ->
                val dStr = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate().toString()
                CloudHiddenTrackDto(trackId = tid, removedAtMs = ts, removedDate = dStr)
            }

        val summary = withStatsJwt { jwt, _ ->
            if (historyRecords.isNotEmpty() || baselines.isNotEmpty() || avatarPayloads.isNotEmpty() || hiddenPayloads.isNotEmpty()) {
                statsApi.syncSnapshot(
                    jwt = jwt,
                    tzId = tzId,
                    payload = CloudSyncSnapshotRequest(
                        historyRecords = historyRecords,
                        likesBaselines = baselines,
                        artistAvatars = avatarPayloads,
                        hiddenTracks = hiddenPayloads,
                    ),
                )
            }
            statsApi.getSummary(jwt = jwt, tzId = tzId)
        } ?: return@withContext null

        storeCloudSummary(summary)
        summary
    }

    private suspend fun loadRecentTracksForHistory(
        hiddenHistoryIds: Set<String>,
        cloudRecentIds: List<String>,
    ): List<Track> {
        val localRecentIds = runCatching { dao.getRecentLocalPlayedTrackIds(50) }
            .getOrDefault(emptyList())
            .filterNot { it in hiddenHistoryIds }
        val combinedRecentIds = (localRecentIds + cloudRecentIds)
            .filterNot { it in hiddenHistoryIds }
            .distinct()
            .take(50)
        if (combinedRecentIds.isEmpty()) return emptyList()
        val cachedById = dao.getTracksByIds(combinedRecentIds).associate { it.id to it.toDomain() }.toMutableMap()
        val missingCloudRecent = combinedRecentIds.filter { it !in cachedById }
        if (missingCloudRecent.isNotEmpty()) {
            fetchTracksByIdsPatched(missingCloudRecent)
                .forEach { cachedById[it.id] = it }
        }
        return combinedRecentIds.mapNotNull { cachedById[it] }
    }

    suspend fun recomputePersonalTop(
        remoteHistoryCounts: Map<String, Int>? = null,
        likesPlayCounts: Map<String, Int>? = null,
        remoteDatedRecords: List<DatedPlayRecord>? = null,
        extraArtistAvatars: Map<Long, String>? = null,
    ): Unit = withContext(Dispatchers.IO) {
        if (remoteHistoryCounts != null) lastRemoteHistoryCounts = remoteHistoryCounts
        if (likesPlayCounts != null) lastLikesPlayCounts = likesPlayCounts
        if (remoteDatedRecords != null) lastRemoteDatedRecords = remoteDatedRecords
        if (extraArtistAvatars != null && extraArtistAvatars.isNotEmpty()) {
            lastArtistAvatars = lastArtistAvatars + extraArtistAvatars
        }
        val cloud = cachedCloudSummary
        val unsynced = runCatching { dao.getUnsyncedPlayEvents(500) }.getOrDefault(emptyList())
        if (cloud != null && unsynced.isEmpty()) {
            val baseSnap = cloud.toListeningStatsSnapshot()
            _playScores.value = cloud.playScores
            _personalTopTrackIds.value = cloud.personalTopTrackIds.toSet()
            _listeningStats.value = applyKnownArtistAvatars(baseSnap, lastArtistAvatars)
            scheduleMissingArtistAvatarHydration()
            return@withContext
        }

        if (cloud != null && unsynced.isNotEmpty()) {
            val deltaIds = unsynced.map { it.trackId }.distinct().take(500)
            val deltaCached = if (deltaIds.isNotEmpty()) dao.getTracksByIds(deltaIds).map { it.toDomain() } else emptyList()
            val deltaLookup = deltaCached.associate { it.id to it.artistRefs }
            val delta = ListeningStatsCalculator.compute(
                localEvents = unsynced,
                remoteRecords = emptyList(),
                likesPlayCounts = emptyMap(),
                trackArtistLookup = deltaLookup,
                artistCoverLookup = lastArtistAvatars,
            )
            val baseSnap = cloud.toListeningStatsSnapshot()
            val mergedTrackStats = LinkedHashMap(baseSnap.trackStats)
            val mergedScores = LinkedHashMap(cloud.playScores)
            for ((tid, dStats) in delta.trackStats) {
                val prev = mergedTrackStats[tid]
                mergedTrackStats[tid] = if (prev == null) {
                    dStats
                } else {
                    val firstMs = listOf(prev.firstPlayedAtMs, dStats.firstPlayedAtMs).filter { it > 0L }.minOrNull() ?: 0L
                    TrackListeningStats(
                        trackId = tid,
                        weekCount = prev.weekCount + dStats.weekCount,
                        monthCount = prev.monthCount + dStats.monthCount,
                        yearCount = prev.yearCount + dStats.yearCount,
                        allTimeCount = prev.allTimeCount + dStats.allTimeCount,
                        monthlyBuckets = mergeMonthlyBuckets(prev.monthlyBuckets, dStats.monthlyBuckets),
                        totalListenedMs = prev.totalListenedMs + dStats.totalListenedMs,
                        firstPlayedAtMs = firstMs,
                        lastPlayedAtMs = maxOf(prev.lastPlayedAtMs, dStats.lastPlayedAtMs),
                    )
                }
                mergedScores[tid] = (mergedScores[tid] ?: 0) + dStats.yearCount.coerceAtLeast(dStats.allTimeCount)
            }
            val artistMap = LinkedHashMap<Long, ArtistListeningStats>()
            for (a in baseSnap.topArtists) artistMap[a.artistId] = a
            for (da in delta.topArtists) {
                val prev = artistMap[da.artistId]
                artistMap[da.artistId] = if (prev == null) {
                    da
                } else {
                    prev.copy(
                        weightedStreams = prev.weightedStreams + da.weightedStreams,
                        coverUri = prev.coverUri ?: da.coverUri,
                        monthlyBuckets = mergeMonthlyBuckets(prev.monthlyBuckets, da.monthlyBuckets),
                    )
                }
            }
            _playScores.value = mergedScores
            _personalTopTrackIds.value = PersonalTopCalculator.computeGlobalTop(mergedScores)
            val combinedSnap = ListeningStatsSnapshot(
                periodRangeLabel = baseSnap.periodRangeLabel.ifBlank { delta.periodRangeLabel },
                trackStats = mergedTrackStats,
                topArtists = artistMap.values
                    .sortedWith(compareByDescending<ArtistListeningStats> { it.weightedStreams }.thenBy { it.name })
                    .take(50),
                periodAnalytics = baseSnap.periodAnalytics,
            )
            _listeningStats.value = applyKnownArtistAvatars(combinedSnap, lastArtistAvatars)
            scheduleMissingArtistAvatarHydration()
            return@withContext
        }

        val cutoffMs = System.currentTimeMillis() - PersonalTopCalculator.WINDOW_MS
        val localCounts = runCatching {
            dao.getPlayCountsSince(cutoffMs).associate { it.trackId to it.count }
        }.getOrDefault(emptyMap())

        val combined = LinkedHashMap<String, Int>()
        fun mergeMax(src: Map<String, Int>) {
            src.forEach { (id, count) ->
                if (count > 0) combined[id] = maxOf(combined[id] ?: 0, count)
            }
        }
        mergeMax(localCounts)
        mergeMax(lastRemoteHistoryCounts)
        mergeMax(lastLikesPlayCounts)

        _playScores.value = combined
        _personalTopTrackIds.value = PersonalTopCalculator.computeGlobalTop(combined)

        runCatching {
            val yearAgoMs = System.currentTimeMillis() - 366L * 24L * 60L * 60L * 1000L
            val allEvents = dao.getPlayEventsSince(yearAgoMs)
            val knownIds = (allEvents.map { it.trackId } + lastRemoteDatedRecords.map { it.trackId } + lastLikesPlayCounts.keys)
                .distinct()
                .take(800)
            val cachedTracks = if (knownIds.isNotEmpty()) {
                knownIds.chunked(500).flatMap { chunk -> dao.getTracksByIds(chunk) }.map { it.toDomain() }
            } else {
                emptyList()
            }
            val artistLookup = cachedTracks.associate { it.id to it.artistRefs }
            _listeningStats.value = ListeningStatsCalculator.compute(
                localEvents = allEvents,
                remoteRecords = lastRemoteDatedRecords,
                likesPlayCounts = lastLikesPlayCounts,
                trackArtistLookup = artistLookup,
                artistCoverLookup = lastArtistAvatars,
            )
            scheduleMissingArtistAvatarHydration()
        }
    }

    private fun mergeMonthlyBuckets(
        first: List<MonthlyBucket>,
        second: List<MonthlyBucket>,
    ): List<MonthlyBucket> {
        val byMonthFirst = first.associateBy { it.monthIndex }
        val byMonthSecond = second.associateBy { it.monthIndex }
        return (byMonthFirst.keys + byMonthSecond.keys).sorted().map { mIdx ->
            val p = byMonthFirst[mIdx]
            val q = byMonthSecond[mIdx]
            MonthlyBucket(
                monthIndex = mIdx,
                monthName = p?.monthName?.takeIf { it.isNotBlank() } ?: q?.monthName.orEmpty(),
                count = (p?.count ?: 0.0) + (q?.count ?: 0.0),
            )
        }
    }

    private fun applyKnownArtistAvatars(
        snapshot: ListeningStatsSnapshot,
        avatars: Map<Long, String>,
    ): ListeningStatsSnapshot = sanitizeTopArtistAvatars(snapshot, avatars)

    private fun scheduleMissingArtistAvatarHydration() {
        if (!prefs.settings.value.cloudStatsEnabled) return
        val uid = prefs.settings.value.accountInfo?.uid ?: return
        val epoch = sessionEpoch.get()
        val known = lastArtistAvatars
        val missingIds = _listeningStats.value.topArtists
            .take(50)
            .map { it.artistId }
            .filter { it > 0L && !isSoundCloudArtistId(it) && known[it].isNullOrBlank() && attemptedAvatarHydrationIds.add(it) }
            .distinct()
        if (missingIds.isEmpty()) return

        repoScope.launch {
            val fetched = runCatching { api.getArtistAvatars(missingIds) }.getOrDefault(emptyMap())
            if (fetched.isEmpty() || sessionEpoch.get() != epoch) return@launch
            val newUris = fetched.mapValues { it.value.second }
            lastArtistAvatars = lastArtistAvatars + newUris
            prefs.saveCachedArtistAvatars(uid, lastArtistAvatars)
            _listeningStats.update { cur -> applyKnownArtistAvatars(cur, lastArtistAvatars) }

            val tzId = ZoneId.systemDefault().id
            val payloads = fetched.entries.map { (aid, pair) ->
                CloudArtistAvatarDto(
                    artistId = aid,
                    name = pair.first.ifBlank { "Исполнитель" },
                    coverUri = pair.second,
                )
            }
            withStatsJwt { jwt, _ ->
                statsApi.syncSnapshot(
                    jwt = jwt,
                    tzId = tzId,
                    payload = CloudSyncSnapshotRequest(artistAvatars = payloads),
                )
            }
        }
    }

    fun hasYandexAuth(): Boolean = tokenStore.hasStoredToken()

    fun hasSoundCloudAuth(): Boolean = tokenStore.hasSoundCloudToken()

    fun hasToken(): Boolean = hasYandexAuth() || hasSoundCloudAuth()

    suspend fun authenticateWithToken(token: String): AccountInfo {
        if (hasSoundCloudAuth() && !hasYandexAuth()) {
            return connectYandexToken(token)
        }
        tokenStore.saveToken(token)
        return try {
            val account = api.getAccountStatus()
            prefs.setAccountInfo(account)
            syncLibrary()
            account
        } catch (t: Throwable) {
            tokenStore.clearToken()
            if (!hasSoundCloudAuth()) prefs.setAccountInfo(null)
            throw t
        }
    }

    suspend fun authenticateWithSoundCloudToken(scToken: String): SoundCloudAccountInfo {
        val sc = soundCloudApi ?: error("SoundCloud API unavailable")
        val cleaned = com.platter.music.ui.auth.normalizeSoundCloudToken(scToken)
            ?: throw IllegalArgumentException("SoundCloud token cannot be empty")
        val prevScAccount = prefs.settings.value.soundCloudAccountInfo
        val prevScToken = tokenStore.getSoundCloudToken()
        val prevAccount = prefs.settings.value.accountInfo
        tokenStore.saveSoundCloudToken(cleaned)
        return try {
            val scInfo = sc.getMe(cleaned)
            prefs.setSoundCloudAccountInfo(scInfo)
            if (hasYandexAuth()) {
                val jwt = getOrRefreshStatsJwt()
                if (!jwt.isNullOrBlank()) {
                    try {
                        statsApi.linkSoundCloud(jwt, cleaned)
                    } catch (err: StatsApiException) {
                        if (err.code == 409) {
                            throw IllegalStateException("This SoundCloud account is already linked to another Platter user")
                        }
                    } catch (_: Throwable) {
                    }
                }
            } else {
                val cloudAuth = runCatching { statsApi.authenticateWithSoundCloudToken(cleaned) }.getOrNull()
                val platterUid = cloudAuth?.uid ?: (9_000_000_000_000_000L + scInfo.userId)
                if (cloudAuth != null) {
                    tokenStore.saveStatsSession(cloudAuth.uid, cloudAuth.accessToken, cloudAuth.expiresAtMs)
                }
                prefs.setAccountInfo(
                    AccountInfo(
                        uid = platterUid,
                        login = scInfo.username,
                        displayName = scInfo.fullName?.takeIf { it.isNotBlank() } ?: scInfo.username,
                        hasPlus = scInfo.hasGoPlus,
                        avatarUrl = scInfo.avatarUrl,
                    ),
                )
            }
            syncLibrary()
            scInfo
        } catch (t: Throwable) {
            if (prevScToken != null) tokenStore.saveSoundCloudToken(prevScToken) else tokenStore.clearSoundCloudToken()
            prefs.setSoundCloudAccountInfo(prevScAccount)
            if (!hasYandexAuth()) prefs.setAccountInfo(prevAccount)
            throw t
        }
    }

    suspend fun connectYandexToken(ymToken: String): AccountInfo {
        val cleaned = ymToken.trim()
        require(cleaned.isNotEmpty()) { "Yandex token cannot be empty" }
        val prevToken = tokenStore.getToken()
        val prevAccount = prefs.settings.value.accountInfo
        tokenStore.saveToken(cleaned)
        return try {
            val ymAccount = api.getAccountStatus()
            val curPlatterUid = prevAccount?.uid
            if (hasSoundCloudAuth() && curPlatterUid != null) {
                val jwt = getOrRefreshStatsJwt()
                if (!jwt.isNullOrBlank()) {
                    try {
                        statsApi.linkYandex(jwt, cleaned)
                    } catch (err: StatsApiException) {
                        if (err.code == 409) {
                            throw IllegalStateException("This Yandex account is already linked to another Platter user")
                        }
                    } catch (_: Throwable) {
                    }
                }
                prefs.setAccountInfo(ymAccount.copy(uid = curPlatterUid))
            } else {
                prefs.setAccountInfo(ymAccount)
            }
            syncLibrary()
            prefs.settings.value.accountInfo ?: ymAccount
        } catch (t: Throwable) {
            if (prevToken != null) tokenStore.saveToken(prevToken) else tokenStore.clearToken()
            prefs.setAccountInfo(prevAccount)
            throw t
        }
    }

    suspend fun disconnectSoundCloud() {
        check(hasYandexAuth()) { "Cannot disconnect the only connected music service" }
        withStatsJwt { jwt, _ -> runCatching { statsApi.unlinkProvider(jwt, "soundcloud") } }
        tokenStore.clearSoundCloudToken()
        prefs.setSoundCloudAccountInfo(null)
        _repostedTrackIds.value = emptySet()
        runCatching { syncLibrary() }
    }

    suspend fun disconnectYandex() {
        check(hasSoundCloudAuth()) { "Cannot disconnect the only connected music service" }
        withStatsJwt { jwt, _ -> runCatching { statsApi.unlinkProvider(jwt, "yandex") } }
        tokenStore.clearToken()
        val scInfo = prefs.settings.value.soundCloudAccountInfo
        if (scInfo != null) {
            val curUid = prefs.settings.value.accountInfo?.uid ?: (9_000_000_000_000_000L + scInfo.userId)
            prefs.setAccountInfo(
                AccountInfo(
                    uid = curUid,
                    login = scInfo.username,
                    displayName = scInfo.fullName?.takeIf { it.isNotBlank() } ?: scInfo.username,
                    hasPlus = scInfo.hasGoPlus,
                    avatarUrl = scInfo.avatarUrl,
                ),
            )
        }
        runCatching { syncLibrary() }
    }

    suspend fun logout() {
        sessionEpoch.incrementAndGet()
        repoScope.coroutineContext.cancelChildren()
        tokenStore.clearToken()
        tokenStore.clearSoundCloudToken()
        tokenStore.clearStatsSession()
        runCatching { onClearOAuthSession() }
        prefs.setAccountInfo(null)
        prefs.setSoundCloudAccountInfo(null)
        _likedTrackIds.value = emptySet()
        _repostedTrackIds.value = emptySet()
        _likedArtistIds.value = emptySet()
        _dislikedArtistIds.value = emptySet()
        _wavePresets.value = emptyList()
        scWaveStates.clear()
        _hasSyncedLikes.value = false
        _personalTopTrackIds.value = emptySet()
        _playScores.value = emptyMap()
        _listeningStats.value = ListeningStatsSnapshot.EMPTY
        lastRemoteHistoryCounts = emptyMap()
        lastLikesPlayCounts = emptyMap()
        lastRemoteDatedRecords = emptyList()
        lastArtistAvatars = emptyMap()
        attemptedAvatarHydrationIds.clear()
        negativeArtistAvatarIds.clear()
        localTrackIndex = null
        cachedCloudSummary = null
        _localDeviceTracks.value = emptyList()
        prefs.clearHiddenHistoryTracks()
        prefs.clearCachedCloudStats()
        prefs.clearCachedArtistAvatars()
        prefs.clearPlaybackResumeSnapshot()
        prefs.clearAllCustomPlaylistCovers()
        offlineManager.clearAll()
        withContext(Dispatchers.IO) {
            runCatching { File(paths.filesDir, "playlist_covers").deleteRecursively() }
            runCatching {
                paths.filesDir.listFiles { _, name ->
                    name.startsWith("wave_presets_") && name.endsWith(".json")
                }?.forEach { it.delete() }
            }
            dao.clearAllUserData()
        }
    }

    suspend fun refreshLocalDeviceTracks(): List<Track> = withContext(Dispatchers.IO) {
        val scanned = localAudioProvider.scanDeviceAudio()
        localTrackIndex = LocalAudioScanner.buildIndex(scanned)
        _localDeviceTracks.value = scanned
        scanned
    }

    suspend fun syncLibrary(): AccountInfo = withContext(Dispatchers.IO) {
        initJob?.join()
        val epoch = sessionEpoch.get()
        val ymAuthed = hasYandexAuth()
        val scAuthed = hasSoundCloudAuth() && soundCloudApi != null
        check(ymAuthed || scAuthed) { "Not authenticated" }

        coroutineScope {
        val existingCrates = runCatching { dao.observeCrates().first().map { it.toDomain() } }.getOrDefault(emptyList())

        val ymAccountDeferred = if (ymAuthed) async { api.getAccountStatus() } else null
        val scMeDeferred = if (scAuthed) async { runCatching { soundCloudApi!!.getMe() }.getOrNull() } else null

        val scMe = scMeDeferred?.await()
        if (scMe != null) {
            prefs.setSoundCloudAccountInfo(scMe)
        }
        val ymAccount = ymAccountDeferred?.await()
        val preservedUid = prefs.settings.value.accountInfo?.uid
        val account: AccountInfo = when {
            ymAccount != null -> {
                val unifiedUid = if (scAuthed && preservedUid != null && preservedUid > 0L) preservedUid else ymAccount.uid
                ymAccount.copy(uid = unifiedUid)
            }
            scMe != null -> {
                val scUid = preservedUid?.takeIf { it > 0L } ?: (9_000_000_000_000_000L + scMe.userId)
                AccountInfo(
                    uid = scUid,
                    login = scMe.username,
                    displayName = scMe.fullName?.takeIf { it.isNotBlank() } ?: scMe.username,
                    hasPlus = scMe.hasGoPlus,
                    avatarUrl = scMe.avatarUrl,
                )
            }
            else -> prefs.settings.value.accountInfo ?: error("Account info unavailable")
        }
        prefs.setAccountInfo(account)

        val ymUid = ymAccount?.uid
        val likedItemsDeferred = if (ymUid != null) async { runCatching { api.getLikedTrackShortItems(ymUid) }.getOrNull() } else null
        val dislikedIdsDeferred = if (ymUid != null) async { runCatching { api.getDislikedTrackIds(ymUid) }.getOrNull() } else null
        val historyDeferred = if (ymAuthed) async { runCatching { api.getListeningHistoryDetailed(50) }.getOrNull() } else null
        val userPlaylistsDeferred = if (ymUid != null) async { runCatching { api.getUserPlaylists(ymUid) }.getOrNull() } else null
        val likedPlaylistsDeferred = if (ymUid != null) async { runCatching { api.getLikedPlaylists(ymUid) }.getOrNull() } else null
        val smartPlaylistsDeferred = if (ymAuthed) async { runCatching { api.getSmartPlaylists() }.getOrNull() } else null
        val likedAlbumsDeferred = if (ymUid != null) async { runCatching { api.getLikedAlbums(ymUid) }.getOrNull() } else null
        val likedArtistsDeferred = if (ymUid != null) async { runCatching { api.getLikedArtists(ymUid) }.getOrNull() } else null
        val dislikedArtistsDeferred = if (ymUid != null) async { runCatching { api.getDislikedArtistIds(ymUid) }.getOrNull() } else null

        val scUserId = scMe?.userId ?: prefs.settings.value.soundCloudAccountInfo?.userId
        val scLikesDeferred = if (scAuthed && scUserId != null) async { runCatching { soundCloudApi!!.getLikedTracks(scUserId, 200) }.getOrNull() } else null
        val scFeedDeferred = if (scAuthed) async { runCatching { soundCloudApi!!.getStreamFeed(60) }.getOrNull() } else null
        val scRepostsDeferred = if (scAuthed && scUserId != null) async { runCatching { soundCloudApi!!.getUserReposts(scUserId, 100) }.getOrNull() } else null
        val scPlaylistsDeferred = if (scAuthed && scUserId != null) async { runCatching { soundCloudApi!!.getUserPlaylists(scUserId) }.getOrNull() } else null
        val scFollowingsDeferred = if (scAuthed && scUserId != null) async { runCatching { soundCloudApi!!.getFollowings(scUserId, 100) }.getOrNull() } else null

        val wavePresetsDeferred = async {
            if (!prefs.settings.value.cloudStatsEnabled) null
            else withStatsJwt { jwt, _ -> statsApi.getWavePresets(jwt).presets.map { it.toDomain() } }
        }

        val likedItems = likedItemsDeferred?.await()
        val likedShortIds = likedItems?.map { short ->
            if (!short.albumId.isNullOrBlank()) "${short.id}:${short.albumId}" else short.id
        }
        val playCountById = likedItems?.associate { it.id to it.playCount } ?: lastLikesPlayCounts
        val dislikedIdsResult = dislikedIdsDeferred?.await()
        val dislikedIds = dislikedIdsResult ?: emptySet()
        val hiddenHistoryIds = prefs.getHiddenHistoryTrackIds()
        val historyTriple = historyDeferred?.await()
        val historyTracks = historyTriple?.first.orEmpty().filterNot { it.id in hiddenHistoryIds }
        val historyCounts = historyTriple?.second.orEmpty().filterKeys { it !in hiddenHistoryIds }
        val historyDated = historyTriple?.third.orEmpty().filterNot { it.trackId in hiddenHistoryIds }
        val ownPlaylists = userPlaylistsDeferred?.await()
        val likedPlaylists = likedPlaylistsDeferred?.await()
        val ymUserPlaylists = if (ymAuthed) {
            if (ownPlaylists != null || likedPlaylists != null) {
                val cachedUser = existingCrates.filter { it.type == CrateType.USER_PLAYLIST && !it.isSoundCloud }
                val resolvedOwn = ownPlaylists ?: cachedUser.filter { it.ownerUid == ymUid }
                val resolvedLiked = likedPlaylists ?: cachedUser.filter { it.ownerUid != ymUid }
                (resolvedOwn + resolvedLiked).distinctBy { it.id }.map(::applyCustomPlaylistCover)
            } else {
                existingCrates.filter { it.type == CrateType.USER_PLAYLIST && !it.isSoundCloud }
            }
        } else emptyList()
        val smartPlaylists = if (ymAuthed) {
            smartPlaylistsDeferred?.await()
                ?: existingCrates.filter { it.type == CrateType.SMART_PLAYLIST && !it.isSoundCloud }
        } else emptyList()
        val likedAlbums = if (ymAuthed) {
            likedAlbumsDeferred?.await()
                ?: existingCrates.filter { it.type == CrateType.ALBUM && !it.isSoundCloud }
        } else emptyList()
        val ymLikedArtists = if (ymAuthed) {
            likedArtistsDeferred?.await()
                ?: existingCrates.filter { it.type == CrateType.ARTIST && !it.isSoundCloud }
        } else emptyList()

        val scLikes = scLikesDeferred?.await()
        val scFeed = scFeedDeferred?.await()
        val scReposts = scRepostsDeferred?.await()
        val scPlaylists = if (scAuthed) {
            (scPlaylistsDeferred?.await()
                ?: existingCrates.filter { it.type == CrateType.USER_PLAYLIST && it.isSoundCloud })
                .map(::applyCustomPlaylistCover)
        } else emptyList()
        val scFollowings = if (scAuthed) {
            scFollowingsDeferred?.await()
                ?: existingCrates.filter { it.type == CrateType.ARTIST && it.isSoundCloud }
        } else emptyList()

        val scLikedIds = scLikes?.mapTo(HashSet()) { it.id }
            ?: _likedTrackIds.value.filterTo(HashSet()) { isSoundCloudTrackId(it) }
        val repostedIds = scReposts?.mapTo(HashSet()) { it.id } ?: _repostedTrackIds.value
        _repostedTrackIds.value = repostedIds

        val allLikedArtists = (ymLikedArtists + scFollowings).distinctBy { it.id }
        _likedArtistIds.value = allLikedArtists.mapNotNull { it.ownerUid }.toSet()
        dislikedArtistsDeferred?.await()?.let { _dislikedArtistIds.value = it }

        val localPresets = prefs.getWavePresets(account.uid)
        val cloudPresets = wavePresetsDeferred.await()
        val mergedPresets = if (cloudPresets != null) {
            mergeWavePresetsAndPushLocalOnly(account.uid, localPresets, cloudPresets)
        } else {
            localPresets
        }
        _wavePresets.value = mergedPresets
        prefs.saveWavePresets(account.uid, mergedPresets)
        val likedArtistAvatars = allLikedArtists.mapNotNull { art ->
            val aid = art.ownerUid
            val cov = art.coverUri?.takeIf { it.isNotBlank() }
            if (aid != null && cov != null) aid to cov else null
        }.toMap()
        val likedArtistNames = allLikedArtists.mapNotNull { art ->
            val aid = art.ownerUid
            if (aid != null && art.title.isNotBlank()) aid to art.title else null
        }.toMap()

        val verifiedAvatars = prefs.getCachedArtistAvatars(account.uid) + likedArtistAvatars
        if (verifiedAvatars.isNotEmpty()) {
            lastArtistAvatars = verifiedAvatars
            prefs.saveCachedArtistAvatars(account.uid, verifiedAvatars)
        }

        val ymLikedIds = likedShortIds?.mapTo(HashSet()) { it.substringBefore(":") }
            ?: if (ymAuthed) _likedTrackIds.value.filterTo(HashSet()) { !isSoundCloudTrackId(it) } else emptySet()
        val combinedLikedIds = ymLikedIds + scLikedIds
        if (likedShortIds != null || scLikes != null) {
            _likedTrackIds.value = combinedLikedIds
            _hasSyncedLikes.value = true
        }

        val cloudSummary = syncCloudStats(
            historyDated = historyDated,
            likesPlayCounts = playCountById,
            artistNamesById = likedArtistNames,
            artistAvatars = verifiedAvatars,
        )

        recomputePersonalTop(
            remoteHistoryCounts = historyCounts,
            likesPlayCounts = playCountById,
            remoteDatedRecords = historyDated,
            extraArtistAvatars = verifiedAvatars,
        )

        val localRecentTracks = loadRecentTracksForHistory(hiddenHistoryIds, cloudSummary?.recentTrackIds.orEmpty())
        val mergedHistory = PersonalTopCalculator.mergeHistoryOrder(localRecentTracks, historyTracks, limit = 100)

        val existingAllLikesCrate = existingCrates.firstOrNull { it.id == ALL_LIKES_CRATE_ID }
        val existingLikesCrate = existingCrates.firstOrNull { it.id == LIKES_CRATE_ID }
        val resolvedYmLikesCount = likedShortIds?.size ?: existingLikesCrate?.trackCount ?: ymLikedIds.size
        val resolvedScLikesCount = scLikes?.size ?: existingCrates.firstOrNull { it.id == SC_LIKES_CRATE_ID }?.trackCount ?: scLikedIds.size
        val myWaveCrate = Crate(
            id = MY_WAVE_CRATE_ID,
            type = CrateType.MY_WAVE,
            title = "Моя волна",
            subtitle = "",
            seeds = listOf(if (ymAuthed) "user:onyourwave" else "sc:wave"),
        )
        val allLikesCrate = if (ymAuthed && scAuthed) {
            val totalLikes = (resolvedYmLikesCount + resolvedScLikesCount).coerceAtLeast(
                existingAllLikesCrate?.trackCount ?: 0,
            )
            Crate(
                id = ALL_LIKES_CRATE_ID,
                type = CrateType.LIKES,
                title = "Мне нравится",
                subtitle = com.platter.music.ui.theme.formatTrackCount(totalLikes),
                trackCount = totalLikes,
                ownerUid = account.uid,
            )
        } else null
        val likesCrate = if (ymAuthed) {
            Crate(
                id = LIKES_CRATE_ID,
                type = CrateType.LIKES,
                title = if (scAuthed) "Мне нравится YM" else "Мне нравится",
                subtitle = com.platter.music.ui.theme.formatTrackCount(resolvedYmLikesCount),
                trackCount = resolvedYmLikesCount,
                ownerUid = ymUid ?: account.uid,
            )
        } else null
        val scLikesCrate = if (scAuthed) {
            val cnt = resolvedScLikesCount
            Crate(
                id = SC_LIKES_CRATE_ID,
                type = CrateType.LIKES,
                title = if (ymAuthed) "Мне нравится SC" else "Мне нравится",
                subtitle = com.platter.music.ui.theme.formatTrackCount(cnt),
                trackCount = cnt,
                ownerUid = scUserId?.let(::toSoundCloudArtistId),
                seeds = listOf("sc_likes"),
            )
        } else null
        val scFeedCrate = if (scAuthed) {
            val cnt = scFeed?.size ?: existingCrates.firstOrNull { it.id == SC_FEED_CRATE_ID }?.trackCount ?: 0
            Crate(
                id = SC_FEED_CRATE_ID,
                type = CrateType.SMART_PLAYLIST,
                title = "Лента SoundCloud",
                subtitle = com.platter.music.ui.theme.formatTrackCount(cnt),
                trackCount = cnt,
                ownerUid = scUserId?.let(::toSoundCloudArtistId),
                seeds = listOf("sc_feed"),
            )
        } else null
        val scRepostsCrate = if (scAuthed) {
            val cnt = scReposts?.size ?: existingCrates.firstOrNull { it.id == SC_REPOSTS_CRATE_ID }?.trackCount ?: repostedIds.size
            Crate(
                id = SC_REPOSTS_CRATE_ID,
                type = CrateType.SMART_PLAYLIST,
                title = "Репосты SoundCloud",
                subtitle = com.platter.music.ui.theme.formatTrackCount(cnt),
                trackCount = cnt,
                ownerUid = scUserId?.let(::toSoundCloudArtistId),
                seeds = listOf("sc_reposts"),
            )
        } else null
        val historyCrate = Crate(
            id = HISTORY_CRATE_ID,
            type = CrateType.HISTORY,
            title = "История",
            subtitle = "Недавно прослушанные",
            trackCount = mergedHistory.size,
            ownerUid = account.uid,
        )
        val offlineCrate = Crate(
            id = OFFLINE_CRATE_ID,
            type = CrateType.OFFLINE,
            title = "Скачанные",
            subtitle = "Доступно без интернета",
        )

        val allCrates = buildList {
            add(myWaveCrate)
            allLikesCrate?.let(::add)
            likesCrate?.let(::add)
            scLikesCrate?.let(::add)
            add(historyCrate)
            add(offlineCrate)
            scFeedCrate?.let(::add)
            scRepostsCrate?.let(::add)
            addAll(smartPlaylists)
            addAll((ymUserPlaylists + scPlaylists).distinctBy { it.id })
            addAll(likedAlbums)
            addAll(allLikedArtists)
        }.mapIndexed { idx, crate -> crate.toEntity(sortOrder = idx) }

        dao.replaceSyncedCrates(allCrates)

        if (mergedHistory.isNotEmpty()) {
            dao.replaceCrateTracks(
                HISTORY_CRATE_ID,
                mergedHistory.map { t ->
                    t.copy(
                        isLiked = combinedLikedIds.contains(t.id),
                        isDisliked = dislikedIds.contains(t.id),
                    ).toEntity()
                },
            )
        } else if (historyTriple != null) {
            dao.clearCrateRefs(HISTORY_CRATE_ID)
        }

        if (scLikes != null) {
            dao.replaceCrateTracks(SC_LIKES_CRATE_ID, scLikes.map { it.copy(isLiked = true).toEntity() })
        }
        if (scFeed != null) {
            dao.replaceCrateTracks(SC_FEED_CRATE_ID, scFeed.map { it.copy(isLiked = combinedLikedIds.contains(it.id)).toEntity() })
        }
        if (scReposts != null) {
            dao.replaceCrateTracks(SC_REPOSTS_CRATE_ID, scReposts.map { it.copy(isLiked = combinedLikedIds.contains(it.id)).toEntity() })
        }

        // Hydrate initial Yandex liked tracks so the Likes list works right away offline too.
        if (sessionEpoch.get() != epoch) return@coroutineScope account
        var initialYmLikedTracks: List<Track>? = null
        if (likedShortIds != null) {
            if (likedShortIds.isNotEmpty()) {
                runCatching {
                    val tracks = fetchTracksByIdsPatched(likedShortIds.take(100)).map { track ->
                        track.copy(
                            isLiked = true,
                            isDisliked = dislikedIds.contains(track.id),
                            playCount = playCountById[track.id] ?: track.playCount,
                        )
                    }
                    initialYmLikedTracks = tracks
                    if (dao.getCrateTrackCount(LIKES_CRATE_ID) <= 100) {
                        dao.replaceCrateTracks(LIKES_CRATE_ID, tracks.map { it.toEntity() })
                    } else {
                        dao.upsertTracksPreservingFlags(tracks.map { it.toEntity() })
                    }
                }
            } else {
                initialYmLikedTracks = emptyList()
                dao.replaceCrateTracks(LIKES_CRATE_ID, emptyList())
            }
        }
        if (allLikesCrate != null) {
            val ymCachedOrFresh = initialYmLikedTracks ?: dao.getTracksForCrate(LIKES_CRATE_ID).map { it.toDomain() }
            val scCachedOrFresh = scLikes?.map { it.copy(isLiked = true) }
                ?: dao.getTracksForCrate(SC_LIKES_CRATE_ID).map { it.toDomain() }
            val combinedTracks = (ymCachedOrFresh + scCachedOrFresh).distinctBy { it.id }
            if (combinedTracks.isNotEmpty() || (initialYmLikedTracks != null && scLikes != null)) {
                dao.replaceCrateTracks(ALL_LIKES_CRATE_ID, combinedTracks.map { it.toEntity() })
            }
        }
        dao.syncLikedAndDislikedFlags(
            likedIds = if (likedShortIds != null || scLikes != null) combinedLikedIds else null,
            dislikedIds = dislikedIdsResult,
        )
        runCatching {
            dao.pruneOldSyncedPlayEvents(System.currentTimeMillis() - 400L * 24L * 60L * 60L * 1000L)
            dao.trimUncachedLyrics(200)
        }

        account
    } }

    private suspend fun enrichPopularFlags(
        list: List<Track>,
        extraPopularIds: Set<String> = emptySet(),
    ): List<Track> {
        if (list.isEmpty()) return list
        val patchedList = fckCensor?.patchTracks(list) ?: list
        val currentKnown = popularTrackIdsFlow.value
        val newlyPopular = patchedList.filter { it.isPopular && it.id !in currentKnown && !it.id.startsWith("local_") }
        if (newlyPopular.isNotEmpty()) {
            runCatching { dao.upsertTracksPreservingFlags(newlyPopular.map { it.toEntity() }) }
        }
        val missingPopIds = patchedList.asSequence().filter { !it.isPopular }.map { it.id }.distinct().toList()
        if (missingPopIds.isEmpty()) return patchedList
        val knownPop = HashSet<String>(currentKnown.size + extraPopularIds.size)
        knownPop.addAll(currentKnown)
        knownPop.addAll(extraPopularIds)
        val uncachedCheck = missingPopIds.filter { it !in knownPop }
        for (chunk in uncachedCheck.chunked(200)) {
            dao.getTracksByIds(chunk).forEach { entity ->
                if (entity.isPopular) knownPop.add(entity.id)
            }
        }
        if (knownPop.isEmpty()) return patchedList
        return patchedList.map { t -> if (!t.isPopular && t.id in knownPop) t.copy(isPopular = true) else t }
    }

    suspend fun getCachedCrateTracks(crate: Crate): List<Track> = withContext(Dispatchers.IO) {
        if (crate.type == CrateType.OFFLINE) {
            return@withContext enrichPopularFlags(offlineTracksFlow.first())
        }
        if (crate.type == CrateType.LOCAL_DEVICE) {
            return@withContext _localDeviceTracks.value
        }
        val cached = dao.getTracksForCrate(crate.id).map { it.toDomain() }
        val hidden = if (crate.type == CrateType.HISTORY) prefs.getHiddenHistoryTrackIds() else emptySet()
        val visible = if (hidden.isEmpty()) cached else cached.filterNot { it.id in hidden }
        if (visible.isEmpty()) return@withContext emptyList()
        val likedIds = _likedTrackIds.value
        val dislikedIds = dao.observeDislikedTrackIds().first().toSet()
        enrichPopularFlags(visible).map { t ->
            t.copy(
                isLiked = likedIds.contains(t.id),
                isDisliked = t.isDisliked || dislikedIds.contains(t.id),
            )
        }
    }

    suspend fun loadCrateTracks(crate: Crate): Pair<Crate, List<Track>> = withContext(Dispatchers.IO) {
        val cached = dao.getTracksForCrate(crate.id).map { it.toDomain() }
        val cachedPopularIds = cached.asSequence().filter { it.isPopular }.map { it.id }.toSet()
        val likedIds = _likedTrackIds.value
        val dislikedIds = dao.observeDislikedTrackIds().first().toSet()

        fun decorate(list: List<Track>): List<Track> = list.map { t ->
            t.copy(
                isLiked = likedIds.contains(t.id),
                isDisliked = t.isDisliked || dislikedIds.contains(t.id),
            )
        }

        when (crate.type) {
            CrateType.OFFLINE -> {
                val offline = offlineTracksFlow.first()
                crate.copy(trackCount = offline.size) to decorate(enrichPopularFlags(offline))
            }
            CrateType.LOCAL_DEVICE -> {
                val local = refreshLocalDeviceTracks()
                crate.copy(trackCount = local.size) to local
            }
            CrateType.HISTORY -> {
                val hiddenHistoryIds = prefs.getHiddenHistoryTrackIds()
                val refreshed = if (hasYandexAuth()) {
                    runCatching { api.getListeningHistoryDetailed(50) }.getOrNull()
                } else {
                    null
                }
                val datedFiltered = refreshed?.third?.filterNot { it.trackId in hiddenHistoryIds }.orEmpty()
                val cloudSummary = syncCloudStats(
                    historyDated = datedFiltered,
                    likesPlayCounts = lastLikesPlayCounts,
                    artistNamesById = emptyMap(),
                    artistAvatars = lastArtistAvatars,
                )
                if (refreshed != null) {
                    recomputePersonalTop(
                        remoteHistoryCounts = refreshed.second.filterKeys { it !in hiddenHistoryIds },
                        remoteDatedRecords = datedFiltered,
                    )
                } else if (cloudSummary != null) {
                    recomputePersonalTop()
                }
                val localRecentTracks = loadRecentTracksForHistory(
                    hiddenHistoryIds = hiddenHistoryIds,
                    cloudRecentIds = (cloudSummary ?: cachedCloudSummary)?.recentTrackIds.orEmpty(),
                )
                val remoteFiltered = (refreshed?.first ?: cached).filterNot { it.id in hiddenHistoryIds }
                val merged = PersonalTopCalculator.mergeHistoryOrder(
                    localRecentTracks = localRecentTracks,
                    remoteHistoryTracks = remoteFiltered,
                    limit = 100,
                )
                val decorated = decorate(enrichPopularFlags(merged, cachedPopularIds))
                if (decorated.isNotEmpty()) {
                    dao.replaceCrateTracks(HISTORY_CRATE_ID, decorated.map { it.toEntity() })
                } else {
                    dao.clearCrateRefs(HISTORY_CRATE_ID)
                }
                crate.copy(trackCount = decorated.size) to decorated
            }
            CrateType.LIKES -> {
                if (crate.id == ALL_LIKES_CRATE_ID) {
                    val uid = prefs.settings.value.accountInfo?.uid
                    val sc = soundCloudApi
                    val scUid = prefs.settings.value.soundCloudAccountInfo?.userId?.takeIf { it > 0L }
                    val (ymRefreshed, scRefreshed) = coroutineScope {
                        val ymDef = if (hasYandexAuth() && uid != null) {
                            async {
                                runCatching {
                                    val items = api.getLikedTrackShortItems(uid)
                                    val ids = items.map { short ->
                                        if (!short.albumId.isNullOrBlank()) "${short.id}:${short.albumId}" else short.id
                                    }
                                    val counts = items.associate { it.id to it.playCount }
                                    fetchTracksByIdsPatched(ids).map { t ->
                                        t.copy(isLiked = true, playCount = counts[t.id] ?: t.playCount)
                                    }
                                }.getOrNull()
                            }
                        } else null
                        val scDef = if (sc != null && hasSoundCloudAuth() && scUid != null) {
                            async { runCatching { sc.getLikedTracks(scUid, 200) }.getOrNull() }
                        } else null
                        ymDef?.await() to scDef?.await()
                    }
                    if (ymRefreshed != null || scRefreshed != null) {
                        val nonSc = ymRefreshed?.map { it.id } ?: _likedTrackIds.value.filter { !isSoundCloudTrackId(it) }
                        val scIds = scRefreshed?.map { it.id } ?: _likedTrackIds.value.filter { isSoundCloudTrackId(it) }
                        _likedTrackIds.value = (nonSc + scIds).toSet()
                        if (ymRefreshed != null) {
                            dao.replaceCrateTracks(LIKES_CRATE_ID, decorate(enrichPopularFlags(ymRefreshed, cachedPopularIds)).map { it.toEntity() })
                        }
                        if (scRefreshed != null) {
                            dao.replaceCrateTracks(SC_LIKES_CRATE_ID, decorate(enrichPopularFlags(scRefreshed, cachedPopularIds)).map { it.toEntity() })
                        }
                        val ymList = ymRefreshed ?: dao.getTracksForCrate(LIKES_CRATE_ID).map { it.toDomain() }
                        val scList = scRefreshed ?: dao.getTracksForCrate(SC_LIKES_CRATE_ID).map { it.toDomain() }
                        val combined = decorate(enrichPopularFlags((ymList + scList).distinctBy { it.id }, cachedPopularIds))
                        dao.replaceCrateTracks(ALL_LIKES_CRATE_ID, combined.map { it.toEntity() })
                        crate.copy(trackCount = combined.size) to combined
                    } else {
                        crate to decorate(enrichPopularFlags(cached, cachedPopularIds))
                    }
                } else if (crate.id == SC_LIKES_CRATE_ID) {
                    val sc = soundCloudApi
                    val scUid = prefs.settings.value.soundCloudAccountInfo?.userId
                        ?: crate.ownerUid?.takeIf(::isSoundCloudArtistId)?.let(::fromSoundCloudArtistId)
                    val refreshed = if (sc != null && scUid != null) {
                        runCatching {
                            val list = sc.getLikedTracks(scUid, 200)
                            val nonScLikes = _likedTrackIds.value.filterTo(HashSet()) { !isSoundCloudTrackId(it) }
                            _likedTrackIds.value = nonScLikes + list.map { it.id }
                            list
                        }.getOrNull()
                    } else null
                    if (refreshed != null) {
                        val decorated = decorate(enrichPopularFlags(refreshed, cachedPopularIds))
                        dao.replaceCrateTracks(crate.id, decorated.map { it.toEntity() })
                        crate.copy(trackCount = decorated.size) to decorated
                    } else {
                        crate to decorate(enrichPopularFlags(cached, cachedPopularIds))
                    }
                } else {
                    val uid = prefs.settings.value.accountInfo?.uid ?: crate.ownerUid
                    val refreshed = if (hasYandexAuth() && uid != null) {
                        runCatching {
                            val items = api.getLikedTrackShortItems(uid)
                            val ids = items.map { short ->
                                if (!short.albumId.isNullOrBlank()) "${short.id}:${short.albumId}" else short.id
                            }
                            val counts = items.associate { it.id to it.playCount }
                            val scLikesOnly = _likedTrackIds.value.filterTo(HashSet()) { isSoundCloudTrackId(it) }
                            _likedTrackIds.value = scLikesOnly + items.map { it.id }
                            fetchTracksByIdsPatched(ids).map { t ->
                                t.copy(isLiked = true, playCount = counts[t.id] ?: t.playCount)
                            }
                        }.getOrNull()
                    } else {
                        null
                    }
                    if (refreshed != null) {
                        val decorated = decorate(enrichPopularFlags(refreshed, cachedPopularIds))
                        dao.replaceCrateTracks(crate.id, decorated.map { it.toEntity() })
                        crate.copy(trackCount = decorated.size) to decorated
                    } else {
                        crate to decorate(enrichPopularFlags(cached, cachedPopularIds))
                    }
                }
            }
            CrateType.USER_PLAYLIST, CrateType.SMART_PLAYLIST -> {
                if (crate.id == SC_FEED_CRATE_ID || crate.id == SC_REPOSTS_CRATE_ID) {
                    val sc = soundCloudApi
                    val scUid = prefs.settings.value.soundCloudAccountInfo?.userId
                        ?: crate.ownerUid?.takeIf(::isSoundCloudArtistId)?.let(::fromSoundCloudArtistId)
                    val refreshed = if (sc != null && hasSoundCloudAuth()) {
                        runCatching {
                            if (crate.id == SC_FEED_CRATE_ID) {
                                sc.getStreamFeed(60)
                            } else {
                                val list = if (scUid != null) sc.getUserReposts(scUid, 100) else emptyList()
                                _repostedTrackIds.value = list.mapTo(HashSet()) { it.id }
                                list
                            }
                        }.getOrNull()
                    } else null
                    return@withContext if (refreshed != null) {
                        val decorated = decorate(enrichPopularFlags(refreshed, cachedPopularIds))
                        dao.replaceCrateTracks(crate.id, decorated.map { it.toEntity() })
                        crate.copy(trackCount = decorated.size) to decorated
                    } else {
                        crate to decorate(enrichPopularFlags(cached, cachedPopularIds))
                    }
                }
                if (crate.isSoundCloud) {
                    val sc = soundCloudApi
                    val plId = extractSoundCloudPlaylistId(crate)
                    val refreshed = if (sc != null && plId != null) {
                        runCatching { sc.getPlaylistTracks(plId) }.getOrNull()
                    } else null
                    return@withContext if (refreshed != null) {
                        val (updatedCrate, tracks) = refreshed
                        val mergedCrate = applyCustomPlaylistCover(updatedCrate.copy(id = crate.id, type = crate.type))
                        val decorated = decorate(enrichPopularFlags(tracks, cachedPopularIds))
                        upsertCratePreservingOrder(mergedCrate, defaultSortOrder = 20)
                        dao.replaceCrateTracks(crate.id, decorated.map { it.toEntity() })
                        mergedCrate to decorated
                    } else {
                        crate to decorate(enrichPopularFlags(cached, cachedPopularIds))
                    }
                }
                val ownerUid = crate.ownerUid?.takeIf { it > 0L }
                    ?: prefs.settings.value.accountInfo?.uid?.takeIf { crate.type == CrateType.SMART_PLAYLIST }
                val kind = crate.kind
                val playlistUuid = crate.seeds
                    .firstOrNull { it.startsWith("uuid:") }
                    ?.removePrefix("uuid:")
                val refreshed = if ((ownerUid != null && kind != null) || !playlistUuid.isNullOrBlank()) {
                    try {
                        api.getPlaylistTracks(
                            ownerUid = ownerUid ?: 0L,
                            kind = kind ?: 0,
                            playlistUuid = playlistUuid,
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        if (cached.isEmpty() && crate.syncedTrackIds.isEmpty()) throw t
                        null
                    }
                } else {
                    if (cached.isEmpty() && crate.syncedTrackIds.isEmpty()) error("Playlist identifier unavailable")
                    null
                }
                if (refreshed != null) {
                    val (updatedCrate, tracks) = refreshed
                    val mergedCrate = applyCustomPlaylistCover(updatedCrate.copy(id = crate.id, type = crate.type))
                    val decorated = decorate(enrichPopularFlags(tracks, cachedPopularIds))
                    val myUid = prefs.settings.value.accountInfo?.uid
                    val isExternalFriendPlaylist = crate.id.startsWith("friend_") ||
                        (myUid != null && ownerUid != null && ownerUid != myUid && dao.getCrateSortOrder(crate.id) == null)
                    val safeTracks = if (isExternalFriendPlaylist) {
                        decorated.map { it.copy(playCount = 0) }
                    } else {
                        upsertCratePreservingOrder(mergedCrate, defaultSortOrder = 20)
                        dao.replaceCrateTracks(crate.id, decorated.map { it.toEntity() })
                        decorated
                    }
                    mergedCrate to safeTracks
                } else if (crate.syncedTrackIds.isNotEmpty()) {
                    val hydrated = fetchTracksByIdsPatched(crate.syncedTrackIds.take(200))
                    val decorated = decorate(enrichPopularFlags(hydrated, cachedPopularIds))
                        .map { it.copy(playCount = 0) }
                    crate.copy(trackCount = maxOf(crate.trackCount, decorated.size)) to decorated
                } else {
                    crate to decorate(enrichPopularFlags(cached, cachedPopularIds))
                }
            }
            CrateType.ALBUM -> {
                if (crate.isSoundCloud) {
                    val sc = soundCloudApi
                    val plId = extractSoundCloudPlaylistId(crate)
                    val refreshed = if (sc != null && plId != null) {
                        runCatching { sc.getPlaylistTracks(plId) }.getOrNull()
                    } else null
                    return@withContext if (refreshed != null) {
                        val (updatedCrate, tracks) = refreshed
                        val mergedCrate = updatedCrate.copy(id = crate.id, type = CrateType.ALBUM)
                        val decorated = decorate(enrichPopularFlags(tracks, cachedPopularIds))
                        dao.replaceCrateTracks(crate.id, decorated.map { it.toEntity() })
                        mergedCrate to decorated
                    } else {
                        crate to decorate(enrichPopularFlags(cached, cachedPopularIds))
                    }
                }
                val albumId = crate.ownerUid
                val refreshed = if (albumId != null) {
                    runCatching { fetchAlbumWithTracksPatched(albumId) }.getOrNull()
                } else {
                    null
                }
                if (refreshed != null) {
                    val (apiAlbum, tracks) = refreshed
                    val likedAlbums = dao.observeLikedAlbumIds().first().toSet()
                    val mergedCrate = apiAlbum.copy(
                        id = crate.id,
                        isLiked = crate.isLiked || likedAlbums.contains(crate.id),
                    )
                    val decorated = decorate(enrichPopularFlags(tracks, cachedPopularIds))
                    dao.replaceCrateTracks(crate.id, decorated.map { it.toEntity() })
                    mergedCrate to decorated
                } else {
                    crate to decorate(enrichPopularFlags(cached, cachedPopularIds))
                }
            }
            CrateType.ARTIST -> {
                val artistId = crate.ownerUid
                val refreshed = if (artistId != null) {
                    if (isSoundCloudArtistId(artistId)) {
                        runCatching { soundCloudApi?.getUserTracksPage(fromSoundCloudArtistId(artistId), 0, 50) }.getOrNull()
                    } else {
                        runCatching { api.getArtistTracks(artistId) }.getOrNull()
                    }
                } else {
                    null
                }
                if (refreshed != null) {
                    val decorated = decorate(enrichPopularFlags(refreshed, cachedPopularIds))
                    dao.replaceCrateTracks(crate.id, decorated.map { it.toEntity() })
                    crate.copy(trackCount = decorated.size) to decorated
                } else {
                    crate to decorate(enrichPopularFlags(cached, cachedPopularIds))
                }
            }
            CrateType.MY_WAVE, CrateType.CUSTOM_WAVE, CrateType.SEARCH ->
                crate to decorate(enrichPopularFlags(cached, cachedPopularIds))
        }
    }

    suspend fun toggleLike(track: Track): Track = withContext(Dispatchers.IO) {
        if (track.id.startsWith("local_")) return@withContext track
        likeMutex.withLock {
            val currentlyLiked = _likedTrackIds.value.contains(track.id)
            val targetLiked = !currentlyLiked

            if (track.isSoundCloud) {
                val sc = soundCloudApi ?: error("SoundCloud API unavailable")
                check(hasSoundCloudAuth()) { "Войдите в SoundCloud, чтобы ставить лайки" }
                val numericId = fromSoundCloudTrackId(track.id) ?: error("Invalid SoundCloud track ID")
                val scUid = prefs.settings.value.soundCloudAccountInfo?.userId?.takeIf { it > 0L }
                    ?: sc.getMe().also { prefs.setSoundCloudAccountInfo(it) }.userId

                _likedTrackIds.update { if (targetLiked) it + track.id else it - track.id }
                if (!dao.trackExists(track.id)) {
                    dao.upsertTracks(listOf(track.copy(isLiked = targetLiked).toEntity()))
                } else {
                    dao.updateLikeState(track.id, targetLiked)
                }
                return@withLock try {
                    if (targetLiked) {
                        sc.likeTrack(scUid, numericId)
                    } else {
                        sc.unlikeTrack(scUid, numericId)
                    }
                    for (cid in listOfNotNull(SC_LIKES_CRATE_ID, if (hasYandexAuth()) ALL_LIKES_CRATE_ID else null)) {
                        val ids = dao.getTrackIdsForCrate(cid).toMutableList()
                        if (targetLiked) {
                            if (track.id !in ids) ids.add(0, track.id)
                        } else {
                            ids.removeAll { it == track.id }
                        }
                        dao.replaceCrateRefsOnly(cid, ids)
                    }
                    track.copy(isLiked = targetLiked)
                } catch (t: Throwable) {
                    _likedTrackIds.update { if (currentlyLiked) it + track.id else it - track.id }
                    dao.updateLikeState(track.id, currentlyLiked)
                    throw t
                }
            }

            check(hasYandexAuth()) { "Yandex Music authentication required" }
            val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
            _likedTrackIds.update { if (targetLiked) it + track.id else it - track.id }
            if (!dao.trackExists(track.id)) {
                dao.upsertTracks(
                    listOf(
                        track.copy(
                            isLiked = targetLiked,
                            isDisliked = if (targetLiked) false else track.isDisliked,
                        ).toEntity(),
                    ),
                )
            } else {
                dao.updateLikeState(track.id, targetLiked)
                if (targetLiked) {
                    dao.updateDislikeState(track.id, false)
                }
            }

            try {
                if (targetLiked) {
                    api.likeTrack(uid, track.compositeId)
                    if (track.isDisliked) {
                        api.undislikeTrack(uid, track.compositeId)
                    }
                } else {
                    api.unlikeTrack(uid, track.id)
                }
                // Keep Likes crate in sync locally.
                for (cid in listOfNotNull(LIKES_CRATE_ID, if (hasSoundCloudAuth()) ALL_LIKES_CRATE_ID else null)) {
                    val currentLikeIds = dao.getTrackIdsForCrate(cid).toMutableList()
                    if (targetLiked) {
                        if (track.id !in currentLikeIds) {
                            currentLikeIds.add(0, track.id)
                        }
                    } else {
                        currentLikeIds.removeAll { it == track.id }
                    }
                    dao.replaceCrateRefsOnly(cid, currentLikeIds)
                }
                track.copy(isLiked = targetLiked, isDisliked = if (targetLiked) false else track.isDisliked)
            } catch (t: Throwable) {
                _likedTrackIds.update { if (currentlyLiked) it + track.id else it - track.id }
                dao.updateLikeState(track.id, currentlyLiked)
                dao.updateDislikeState(track.id, track.isDisliked)
                throw t
            }
        }
    }

    suspend fun toggleRepost(track: Track): Boolean = withContext(Dispatchers.IO) {
        if (!track.isSoundCloud) return@withContext false
        val sc = soundCloudApi ?: error("SoundCloud API unavailable")
        check(hasSoundCloudAuth()) { "Войдите в SoundCloud, чтобы делать репосты" }
        val numericId = fromSoundCloudTrackId(track.id) ?: error("Invalid SoundCloud track ID")
        likeMutex.withLock {
            val wasReposted = _repostedTrackIds.value.contains(track.id)
            val targetReposted = !wasReposted
            _repostedTrackIds.update { if (targetReposted) it + track.id else it - track.id }
            try {
                if (targetReposted) {
                    sc.repostTrack(numericId)
                } else {
                    sc.unrepostTrack(numericId)
                }
                dao.upsertTracksPreservingFlags(listOf(track.toEntity()))
                val currentIds = dao.getTrackIdsForCrate(SC_REPOSTS_CRATE_ID).toMutableList()
                if (targetReposted) {
                    if (track.id !in currentIds) currentIds.add(0, track.id)
                } else {
                    currentIds.removeAll { it == track.id }
                }
                dao.replaceCrateRefsOnly(SC_REPOSTS_CRATE_ID, currentIds)
                targetReposted
            } catch (t: Throwable) {
                _repostedTrackIds.update { if (wasReposted) it + track.id else it - track.id }
                throw t
            }
        }
    }

    suspend fun toggleLikeAlbum(crate: Crate): Crate = withContext(Dispatchers.IO) {
        likeMutex.withLock {
            val albumId = crate.ownerUid ?: error("No album ID")
            val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
            val currentlyLiked = crate.isLiked || dao.observeLikedAlbumIds().first().contains(crate.id)
            val targetLiked = !currentlyLiked
            dao.updateCrateLikeState(crate.id, targetLiked)
            try {
                if (targetLiked) {
                    api.likeAlbum(uid, albumId)
                    val updated = crate.copy(isLiked = true)
                    dao.upsertCrates(listOf(updated.toEntity(sortOrder = 30)))
                    updated
                } else {
                    api.unlikeAlbum(uid, albumId)
                    dao.deleteCrateById(crate.id)
                    crate.copy(isLiked = false)
                }
            } catch (t: Throwable) {
                dao.updateCrateLikeState(crate.id, currentlyLiked)
                throw t
            }
        }
    }

    suspend fun toggleDislike(track: Track): Track = withContext(Dispatchers.IO) {
        if (track.id.startsWith("local_")) return@withContext track
        likeMutex.withLock {
            val currentDisliked = dao.getTrackById(track.id)?.isDisliked ?: track.isDisliked
            val targetDisliked = !currentDisliked
            val wasLiked = _likedTrackIds.value.contains(track.id)
            dao.insertTracksIgnore(listOf(track.toEntity()))
            dao.updateDislikeState(track.id, targetDisliked)
            if (track.isSoundCloud) {
                if (targetDisliked && wasLiked && hasSoundCloudAuth()) {
                    val scUid = prefs.settings.value.soundCloudAccountInfo?.userId
                    val numId = fromSoundCloudTrackId(track.id)
                    if (scUid != null && numId != null) {
                        runCatching { soundCloudApi?.unlikeTrack(scUid, numId) }
                    }
                    _likedTrackIds.update { it - track.id }
                    dao.updateLikeState(track.id, false)
                    for (cid in listOf(SC_LIKES_CRATE_ID, ALL_LIKES_CRATE_ID)) {
                        val currentLikeIds = dao.getTrackIdsForCrate(cid).toMutableList()
                        if (currentLikeIds.removeAll { it == track.id }) {
                            dao.replaceCrateRefsOnly(cid, currentLikeIds)
                        }
                    }
                }
                return@withLock track.copy(isDisliked = targetDisliked, isLiked = if (targetDisliked) false else wasLiked)
            }
            val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
            try {
                if (targetDisliked) {
                    api.dislikeTrack(uid, track.compositeId)
                    if (wasLiked) {
                        api.unlikeTrack(uid, track.id)
                        _likedTrackIds.update { it - track.id }
                        dao.updateLikeState(track.id, false)
                        for (cid in listOf(LIKES_CRATE_ID, ALL_LIKES_CRATE_ID)) {
                            val currentLikeIds = dao.getTrackIdsForCrate(cid).toMutableList()
                            if (currentLikeIds.removeAll { it == track.id }) {
                                dao.replaceCrateRefsOnly(cid, currentLikeIds)
                            }
                        }
                    }
                } else {
                    api.undislikeTrack(uid, track.compositeId)
                }
                track.copy(isDisliked = targetDisliked, isLiked = if (targetDisliked) false else wasLiked)
            } catch (t: Throwable) {
                dao.updateDislikeState(track.id, currentDisliked)
                if (wasLiked) {
                    _likedTrackIds.update { it + track.id }
                    dao.updateLikeState(track.id, true)
                }
                throw t
            }
        }
    }

    suspend fun recordPlayedInHistory(
        track: Track,
        playId: String = UUID.randomUUID().toString(),
        listenedMs: Long = 0L,
    ): Unit = withContext(Dispatchers.IO) {
        if (track.id.startsWith("local_")) return@withContext
        val resolvedPlayId = playId.ifBlank { UUID.randomUUID().toString() }
        runCatching {
            prefs.unhideHistoryTrack(track.id)
            warmTrackCover(track)
            val liked = _likedTrackIds.value.contains(track.id)
            val existingDisliked = dao.getTrackById(track.id)?.isDisliked ?: track.isDisliked
            val entity = track.copy(isLiked = liked, isDisliked = existingDisliked).toEntity()
            val playEvent = PlayEventEntity(
                trackId = track.id,
                albumId = track.albumId,
                playedAtMs = System.currentTimeMillis(),
                artistsJson = entity.artistsJson,
                coverUri = track.coverUri,
                playId = resolvedPlayId,
                listenedMs = listenedMs.coerceAtLeast(0L),
                syncedToCloud = false,
            )
            dao.recordPlayedInHistoryDb(entity, playEvent, HISTORY_CRATE_ID)
            onTrackListened?.invoke(track.id)
            recomputePersonalTop()
        }
        repoScope.launch {
            val flushed = flushUnsyncedEventsToCloud()
            if (flushed && System.currentTimeMillis() - lastSummaryFetchMs >= 5 * 60_000L) {
                val tzId = ZoneId.systemDefault().id
                val summary = withStatsJwt { jwt, _ -> statsApi.getSummary(jwt, tzId) }
                if (summary != null) {
                    storeCloudSummary(summary)
                    recomputePersonalTop()
                }
            }
        }
    }

    suspend fun updatePlayEventListenedMs(playId: String, listenedMs: Long): Unit = withContext(Dispatchers.IO) {
        if (playId.isBlank() || listenedMs <= 0L) return@withContext
        runCatching { dao.updatePlayEventListenedMs(playId, listenedMs) }
    }

    suspend fun removeFromHistory(trackId: String): Unit = withContext(Dispatchers.IO) {
        runCatching {
            prefs.hideHistoryTrack(trackId)
            dao.removeTrackFromHistoryDb(HISTORY_CRATE_ID, trackId)
            lastRemoteHistoryCounts = lastRemoteHistoryCounts - trackId
            lastRemoteDatedRecords = lastRemoteDatedRecords.filterNot { it.trackId == trackId }
            val tzId = ZoneId.systemDefault().id
            val updated = withStatsJwt { jwt, _ -> statsApi.deleteTrackStats(jwt, trackId, tzId) }
            if (updated != null) {
                storeCloudSummary(updated)
            } else {
                cachedCloudSummary?.let { cur ->
                    val stripped = cur.copy(
                        trackStats = cur.trackStats - trackId,
                        playScores = cur.playScores - trackId,
                        personalTopTrackIds = cur.personalTopTrackIds.filterNot { it == trackId },
                        recentTrackIds = cur.recentTrackIds.filterNot { it == trackId },
                    )
                    storeCloudSummary(stripped)
                }
            }
            recomputePersonalTop()
        }
    }

    suspend fun resolveTracksByIds(
        trackIds: Collection<String>,
        priorityFetchIds: List<String> = emptyList(),
    ): Map<String, Track> = withContext(Dispatchers.IO) {
        val uniqueIds = trackIds.filter { it.isNotBlank() }.distinct()
        val resultMap = HashMap<String, Track>(uniqueIds.size)
        for (chunk in uniqueIds.chunked(400)) {
            dao.getTracksByIds(chunk).forEach { entity ->
                resultMap[entity.id] = entity.toDomain()
            }
        }
        val missingPriority = priorityFetchIds
            .filter { it.isNotBlank() && !it.startsWith("local_") && !resultMap.containsKey(it) }
            .distinct()
            .take(50)
        if (missingPriority.isNotEmpty()) {
            val fetched = fetchTracksByIdsPatched(missingPriority)
            if (fetched.isNotEmpty()) {
                val likedIds = _likedTrackIds.value
                val enriched = fetched.map { it.copy(isLiked = likedIds.contains(it.id)) }
                dao.upsertTracksPreservingFlags(enriched.map { it.toEntity() })
                enriched.forEach { resultMap[it.id] = it }
            }
        }
        resultMap
    }

    suspend fun loadRecapContext(
        trackIds: Collection<String>,
        priorityTrackIds: List<String> = emptyList(),
        period: PlayStatsPeriod = PlayStatsPeriod.YEAR,
    ): Pair<Map<String, Track>, List<PlayEventEntity>> = withContext(Dispatchers.IO) {
        val resultMap = resolveTracksByIds(trackIds, priorityTrackIds)
        val sinceMs = when (period) {
            PlayStatsPeriod.ALL_TIME -> 0L
            PlayStatsPeriod.YEAR -> System.currentTimeMillis() - 735L * 24L * 60L * 60L * 1000L
            PlayStatsPeriod.MONTH, PlayStatsPeriod.WEEK -> System.currentTimeMillis() - 366L * 24L * 60L * 60L * 1000L
        }
        val events = runCatching { dao.getPlayEventsSince(sinceMs) }.getOrDefault(emptyList())
        resultMap to events
    }

    suspend fun loadPlayEventsForTrack(trackId: String): List<PlayEventEntity> = withContext(Dispatchers.IO) {
        if (trackId.isBlank()) return@withContext emptyList()
        runCatching { dao.getPlayEventsForTrack(trackId) }.getOrDefault(emptyList())
    }

    suspend fun clearCloudStats(): Unit = withContext(Dispatchers.IO) {
        withStatsJwt { jwt, _ -> statsApi.clearAccountStats(jwt) }
        dao.clearHistoryData(HISTORY_CRATE_ID)
        prefs.clearHiddenHistoryTracks()
        prefs.clearCachedCloudStats()
        prefs.clearCachedArtistAvatars()
        cachedCloudSummary = null
        lastRemoteHistoryCounts = emptyMap()
        lastLikesPlayCounts = emptyMap()
        lastRemoteDatedRecords = emptyList()
        attemptedAvatarHydrationIds.clear()
        recomputePersonalTop()
    }

    suspend fun fetchLatestCloudQueue(): Triple<Crate, Int, List<Track>>? = withContext(Dispatchers.IO) {
        val raw = api.getLatestCloudQueue() ?: return@withContext null
        val (title, currentIdx, compositeIds) = raw
        val tracks = hydrateTrackIds(compositeIds.take(40))
        if (tracks.isEmpty()) return@withContext null
        val safeIdx = currentIdx.coerceIn(0, tracks.lastIndex)
        val crate = Crate(
            id = "cloud_latest",
            type = CrateType.USER_PLAYLIST,
            title = title,
            subtitle = "Синхронизировано",
            coverUri = tracks[safeIdx].coverUri,
            trackCount = tracks.size,
        )
        Triple(crate, safeIdx, tracks)
    }

    suspend fun hydrateTrackIds(ids: List<String>): List<Track> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyList()
        val fetched = fetchTracksByIdsPatched(ids)
        val likedIds = _likedTrackIds.value
        val byId = fetched.associateBy { it.id }
        val resolved = ids.mapNotNull { raw ->
            val numeric = raw.substringBefore(":")
            byId[numeric]?.copy(isLiked = likedIds.contains(numeric))
        }
        enrichPopularFlags(resolved)
    }

    private suspend fun fetchTracksByIdsPatched(ids: List<String>): List<Track> {
        if (ids.isEmpty()) return emptyList()
        val scNumericIds = ids.mapNotNull { fromSoundCloudTrackId(it.substringBefore(":")) }.distinct()
        val ymIds = ids.filter { !isSoundCloudTrackId(it.substringBefore(":")) && !it.startsWith("local_") }

        val sc = soundCloudApi
        val scFetched = if (scNumericIds.isNotEmpty() && sc != null) {
            runCatching { sc.getTracksByIds(scNumericIds) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val ymFetchedPatched = if (ymIds.isNotEmpty()) {
            val fetched = runCatching { api.getTracksByIds(ymIds) }.getOrDefault(emptyList())
            val fc = fckCensor
            if (fc == null) {
                fetched
            } else {
                val present = fetched.mapTo(HashSet()) { it.id.substringBefore(":") }
                val restored = ymIds.mapNotNull { raw ->
                    val bare = raw.substringBefore(":")
                    if (bare !in present) fc.buildRestoredTrack(bare) else null
                }
                fc.patchTracks(fetched + restored)
            }
        } else {
            emptyList()
        }

        val combinedById = (scFetched + ymFetchedPatched).associateBy { it.id.substringBefore(":") }
        return ids.mapNotNull { raw -> combinedById[raw.substringBefore(":")] }.distinctBy { it.id }
    }

    private suspend fun fetchAlbumWithTracksPatched(albumId: Long): Pair<Crate, List<Track>> {
        val base = try {
            api.getAlbumWithTracks(albumId)
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            fckCensor?.mergeAlbumWithTracks(albumId, null, emptyList())?.let { return it }
            throw err
        }
        return fckCensor?.mergeAlbumWithTracks(albumId, base.first, base.second) ?: base
    }

    fun isFckCensorAudioActive(trackId: String): Boolean =
        fckCensor?.isAudioReplaced(trackId) == true &&
            !failedFckCensorAudioIds.contains(trackId.substringBefore(":"))

    fun isFckCensorTrackAffected(trackId: String): Boolean =
        fckCensor?.isTrackAffected(trackId) == true

    fun markFckCensorStreamFailed(trackId: String) {
        failedFckCensorAudioIds.add(trackId.substringBefore(":"))
    }

    fun clearFailedFckCensorAudioCache() {
        failedFckCensorAudioIds.clear()
    }

    suspend fun refreshFckCensorCatalog(): Result<FckCensorStatus> {
        failedFckCensorAudioIds.clear()
        return fckCensor?.forceRefresh() ?: Result.success(FckCensorStatus())
    }

    private fun applyCustomPlaylistCover(crate: Crate): Crate {
        if (crate.type != CrateType.USER_PLAYLIST) return crate
        val customUri = prefs.getCustomPlaylistCovers()[crate.id] ?: return crate
        if (customUri.startsWith("file://")) {
            val file = File(customUri.removePrefix("file://"))
            if (!file.exists()) {
                prefs.clearCustomPlaylistCover(crate.id)
                return crate
            }
        }
        return crate.copy(coverUri = customUri)
    }

    private fun deleteLocalCustomCoverFile(crateId: String) {
        val old = prefs.getCustomPlaylistCovers()[crateId]
        if (old != null && old.startsWith("file://")) {
            runCatching { File(old.removePrefix("file://")).delete() }
        }
    }

    private suspend fun upsertCratePreservingOrder(crate: Crate, defaultSortOrder: Int = 20) {
        val sortOrder = dao.getCrateSortOrder(crate.id) ?: defaultSortOrder
        dao.upsertCrates(listOf(crate.toEntity(sortOrder = sortOrder)))
    }

    private fun extractSoundCloudPlaylistId(crate: Crate): Long? {
        crate.seeds.firstOrNull { it.startsWith("sc_pl:") }?.removePrefix("sc_pl:")?.toLongOrNull()?.let { return it }
        if (crate.id.startsWith("sc_playlist_")) {
            return crate.id.removePrefix("sc_playlist_").toLongOrNull()
        }
        return crate.kind?.toLong()
    }

    suspend fun createPlaylist(
        title: String,
        targetProvider: TrackProvider? = null,
    ): Crate = withContext(Dispatchers.IO) {
        val useSc = when (targetProvider) {
            TrackProvider.SOUNDCLOUD -> true
            TrackProvider.YANDEX -> false
            else -> !hasYandexAuth() && hasSoundCloudAuth()
        }
        val created = if (useSc) {
            val sc = soundCloudApi ?: error("SoundCloud API unavailable")
            check(hasSoundCloudAuth()) { "Войдите в SoundCloud, чтобы создавать плейлисты" }
            sc.createPlaylist(title)
        } else {
            val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
            api.createPlaylist(uid, title)
        }
        dao.upsertCrates(listOf(created.toEntity(sortOrder = 20)))
        created
    }

    suspend fun renamePlaylist(crate: Crate, newTitle: String): Crate = withContext(Dispatchers.IO) {
        if (crate.isSoundCloud) {
            val sc = soundCloudApi ?: error("SoundCloud API unavailable")
            val scPlId = extractSoundCloudPlaylistId(crate) ?: error("Invalid SoundCloud playlist")
            val renamed = applyCustomPlaylistCover(sc.renamePlaylist(scPlId, newTitle).copy(id = crate.id, type = crate.type))
            upsertCratePreservingOrder(renamed, defaultSortOrder = 20)
            return@withContext renamed
        }
        val uid = crate.ownerUid ?: prefs.settings.value.accountInfo?.uid ?: error("No UID")
        val kind = crate.kind ?: error("Not a playlist")
        val renamed = applyCustomPlaylistCover(
            api.renamePlaylist(uid, kind, newTitle).copy(id = crate.id, type = crate.type),
        )
        upsertCratePreservingOrder(renamed, defaultSortOrder = 20)
        renamed
    }

    suspend fun deletePlaylist(crate: Crate) = withContext(Dispatchers.IO) {
        if (crate.isSoundCloud) {
            val sc = soundCloudApi ?: error("SoundCloud API unavailable")
            val scPlId = extractSoundCloudPlaylistId(crate) ?: error("Invalid SoundCloud playlist")
            sc.deletePlaylist(scPlId)
            deleteLocalCustomCoverFile(crate.id)
            prefs.clearCustomPlaylistCover(crate.id)
            dao.deleteCrateAndRefs(crate.id)
            return@withContext
        }
        val uid = crate.ownerUid ?: prefs.settings.value.accountInfo?.uid ?: error("No UID")
        val kind = crate.kind ?: error("Not a playlist")
        api.deletePlaylist(uid, kind)
        deleteLocalCustomCoverFile(crate.id)
        prefs.clearCustomPlaylistCover(crate.id)
        dao.deleteCrateAndRefs(crate.id)
    }

    suspend fun getSyncedTrackIdsForCrate(crate: Crate, limit: Int = 300): List<String> = withContext(Dispatchers.IO) {
        val cachedIds = dao.getTracksForCrate(crate.id).map { it.id }
        if (cachedIds.isNotEmpty()) {
            cachedIds.distinct().take(limit)
        } else if (crate.type == CrateType.LIKES) {
            _likedTrackIds.value.toList().take(limit)
        } else {
            emptyList()
        }
    }

    suspend fun isTrackInPlaylist(playlist: Crate, trackId: String): Boolean = withContext(Dispatchers.IO) {
        val cached = dao.getTracksForCrate(playlist.id)
        if (cached.isNotEmpty()) {
            return@withContext cached.any { it.id == trackId }
        }
        val fetched = runCatching { loadCrateTracks(playlist).second }.getOrDefault(emptyList())
        fetched.any { it.id == trackId }
    }

    suspend fun addTrackToPlaylist(crate: Crate, track: Track): Crate = withContext(Dispatchers.IO) {
        playlistMutationMutex.withLock {
            if (crate.isSoundCloud != track.isSoundCloud) {
                error(
                    if (crate.isSoundCloud) "Нельзя добавить трек Яндекс Музыки в плейлист SoundCloud"
                    else "Нельзя добавить трек SoundCloud в плейлист Яндекс Музыки",
                )
            }
            if (crate.isSoundCloud) {
                val sc = soundCloudApi ?: error("SoundCloud API unavailable")
                val scPlId = extractSoundCloudPlaylistId(crate) ?: error("Invalid SoundCloud playlist")
                val scTrackId = fromSoundCloudTrackId(track.id) ?: error("Invalid SoundCloud track ID")
                val (_, currentTracks) = sc.getPlaylistTracks(scPlId)
                val nextNumIds = listOf(scTrackId) + currentTracks.mapNotNull { fromSoundCloudTrackId(it.id) }.filter { it != scTrackId }
                val updated = applyCustomPlaylistCover(sc.updatePlaylistTracks(scPlId, nextNumIds).copy(id = crate.id))
                upsertCratePreservingOrder(updated, defaultSortOrder = 20)
                val existing = dao.getTracksForCrate(crate.id)
                if (existing.isNotEmpty()) {
                    val nextTracks = if (existing.firstOrNull()?.id == track.id) existing else listOf(track.toEntity()) + existing
                    dao.replaceCrateTracks(crate.id, nextTracks)
                } else {
                    dao.upsertTracksPreservingFlags(listOf(track.toEntity()))
                }
                return@withLock updated
            }
            val uid = crate.ownerUid ?: prefs.settings.value.accountInfo?.uid ?: error("No UID")
            val kind = crate.kind ?: error("Not a playlist")
            val dedupKey = "${crate.id}:${track.id}"
            val nowNs = System.nanoTime()
            if (dedupKey == lastPlaylistAddKey && (nowNs - lastPlaylistAddMonoNs) < 4_000_000_000L) {
                return@withLock crate
            }
            val rev = if (crate.revision > 0) {
                crate.revision
            } else {
                runCatching { api.getPlaylistTracks(uid, kind).first.revision }.getOrDefault(crate.revision)
            }
            val updated = applyCustomPlaylistCover(
                api.insertTrackToPlaylist(
                    uid = uid,
                    kind = kind,
                    revision = rev,
                    trackId = track.id,
                    albumId = track.albumId,
                    at = 0,
                ).copy(id = crate.id),
            )
            lastPlaylistAddKey = dedupKey
            lastPlaylistAddMonoNs = System.nanoTime()
            upsertCratePreservingOrder(updated, defaultSortOrder = 20)
            val existing = dao.getTracksForCrate(crate.id)
            if (existing.isNotEmpty()) {
                val nextTracks = if (existing.firstOrNull()?.id == track.id) existing else listOf(track.toEntity()) + existing
                dao.replaceCrateTracks(crate.id, nextTracks)
            } else {
                dao.upsertTracksPreservingFlags(listOf(track.toEntity()))
            }
            updated
        }
    }

    suspend fun removeTrackFromPlaylist(crate: Crate, index: Int): Crate = withContext(Dispatchers.IO) {
        if (crate.isSoundCloud) {
            val sc = soundCloudApi ?: error("SoundCloud API unavailable")
            val scPlId = extractSoundCloudPlaylistId(crate) ?: error("Invalid SoundCloud playlist")
            val (_, currentTracks) = sc.getPlaylistTracks(scPlId)
            val nextTracks = currentTracks.toMutableList()
            if (index in nextTracks.indices) nextTracks.removeAt(index)
            val updated = applyCustomPlaylistCover(
                sc.updatePlaylistTracks(scPlId, nextTracks.mapNotNull { fromSoundCloudTrackId(it.id) }).copy(id = crate.id),
            )
            upsertCratePreservingOrder(updated, defaultSortOrder = 20)
            dao.replaceCrateTracks(crate.id, nextTracks.map { it.toEntity() })
            return@withContext updated
        }
        val uid = crate.ownerUid ?: prefs.settings.value.accountInfo?.uid ?: error("No UID")
        val kind = crate.kind ?: error("Not a playlist")
        val updated = applyCustomPlaylistCover(
            api.removeTrackFromPlaylist(
                uid = uid,
                kind = kind,
                revision = crate.revision,
                index = index,
            ).copy(id = crate.id),
        )
        upsertCratePreservingOrder(updated, defaultSortOrder = 20)
        val existing = dao.getTracksForCrate(crate.id).toMutableList()
        if (index in existing.indices) {
            existing.removeAt(index)
            dao.replaceCrateTracks(crate.id, existing)
        }
        updated
    }

    suspend fun moveTrackInPlaylist(
        crate: Crate,
        track: Track,
        fromIndex: Int,
        toIndex: Int,
    ): Crate = withContext(Dispatchers.IO) {
        if (crate.isSoundCloud) {
            val sc = soundCloudApi ?: error("SoundCloud API unavailable")
            val scPlId = extractSoundCloudPlaylistId(crate) ?: error("Invalid SoundCloud playlist")
            val (_, currentTracks) = sc.getPlaylistTracks(scPlId)
            val nextTracks = currentTracks.toMutableList()
            if (fromIndex in nextTracks.indices && toIndex in nextTracks.indices && fromIndex != toIndex) {
                val moved = nextTracks.removeAt(fromIndex)
                nextTracks.add(toIndex, moved)
            }
            val updated = applyCustomPlaylistCover(
                sc.updatePlaylistTracks(scPlId, nextTracks.mapNotNull { fromSoundCloudTrackId(it.id) }).copy(id = crate.id),
            )
            upsertCratePreservingOrder(updated, defaultSortOrder = 20)
            dao.replaceCrateTracks(crate.id, nextTracks.map { it.toEntity() })
            return@withContext updated
        }
        val uid = crate.ownerUid ?: prefs.settings.value.accountInfo?.uid ?: error("No UID")
        val kind = crate.kind ?: error("Not a playlist")
        val updated = applyCustomPlaylistCover(
            api.moveTrackInPlaylist(
                uid = uid,
                kind = kind,
                revision = crate.revision,
                trackId = track.id,
                albumId = track.albumId,
                fromIndex = fromIndex,
                toIndex = toIndex,
            ).copy(id = crate.id),
        )
        upsertCratePreservingOrder(updated, defaultSortOrder = 20)
        val existing = dao.getTracksForCrate(crate.id).toMutableList()
        if (fromIndex in existing.indices && toIndex in existing.indices && fromIndex != toIndex) {
            val moved = existing.removeAt(fromIndex)
            existing.add(toIndex, moved)
            dao.replaceCrateTracks(crate.id, existing)
        }
        updated
    }

    suspend fun updatePlaylistCover(crate: Crate, imageBytes: ByteArray): Crate = withContext(Dispatchers.IO) {
        val uid = crate.ownerUid ?: prefs.settings.value.accountInfo?.uid
        val kind = crate.kind
        val dir = File(paths.filesDir, "playlist_covers").apply { mkdirs() }
        val safeId = crate.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val outFile = File(dir, "${safeId}_${System.currentTimeMillis()}.jpg")
        outFile.writeBytes(imageBytes)
        deleteLocalCustomCoverFile(crate.id)

        val remote = if (!crate.isSoundCloud && uid != null && kind != null) {
            runCatching { api.uploadPlaylistCover(uid, kind, imageBytes) }.getOrNull()
        } else {
            null
        }
        if (remote != null && !remote.coverUri.isNullOrBlank()) {
            prefs.clearCustomPlaylistCover(crate.id)
            runCatching { outFile.delete() }
            val merged = remote.copy(id = crate.id, type = crate.type)
            upsertCratePreservingOrder(merged, defaultSortOrder = 20)
            return@withContext merged
        }

        val fileUri = "file://${outFile.absolutePath}"
        prefs.setCustomPlaylistCover(crate.id, fileUri)
        val updated = crate.copy(coverUri = fileUri)
        upsertCratePreservingOrder(updated, defaultSortOrder = 20)
        updated
    }

    fun getKnownArtistAvatarUrl(artistId: Long, size: Int = 150): String? {
        val raw = lastArtistAvatars[artistId] ?: return null
        return com.platter.music.domain.model.formatYandexCoverUrl(raw, size)
    }

    suspend fun getLocalPlaybackSnapshot(): PlaybackResumeSnapshot? = withContext(Dispatchers.IO) {
        val uid = prefs.settings.value.accountInfo?.uid
        val snap = prefs.getPlaybackResumeSnapshot(expectedUid = uid) ?: return@withContext null
        snap.copy(queue = enrichPopularFlags(snap.queue))
    }

    suspend fun savePlaybackState(
        crate: Crate,
        queue: List<Track>,
        currentIndex: Int,
        positionMs: Long,
        repeatMode: RepeatMode,
        isShuffle: Boolean,
        isReverseOrder: Boolean = false,
        pushRemote: Boolean,
    ) = withContext(Dispatchers.IO) {
        val uid = prefs.settings.value.accountInfo?.uid ?: return@withContext
        if (queue.isEmpty() || currentIndex !in queue.indices) return@withContext
        val start = (currentIndex - 20).coerceAtLeast(0)
        val end = (start + 80).coerceAtMost(queue.size)
        val windowQueue = queue.subList(start, end)
        val windowIdx = (currentIndex - start).coerceIn(0, windowQueue.lastIndex)
        val nowMs = System.currentTimeMillis()
        val deviceId = prefs.getOrCreateDeviceId()

        val localSnapshot = PlaybackResumeSnapshot(
            uid = uid,
            deviceId = deviceId,
            updatedAtMs = nowMs,
            positionMs = positionMs.coerceAtLeast(0L),
            currentIndex = windowIdx,
            repeatMode = repeatMode,
            isShuffle = isShuffle,
            isReverseOrder = isReverseOrder,
            crate = crate,
            queue = windowQueue,
        )
        prefs.savePlaybackResumeSnapshot(localSnapshot)

        if (!pushRemote || crate.type == CrateType.LOCAL_DEVICE) return@withContext
        val curTrack = queue[currentIndex]
        if (curTrack.id.startsWith("local_") || !curTrack.localUri.isNullOrBlank()) return@withContext

        val indexedWindow = windowQueue.withIndex()
            .filterNot { it.value.id.startsWith("local_") || !it.value.localUri.isNullOrBlank() }
        if (indexedWindow.isEmpty()) return@withContext
        val cloudTracks = indexedWindow.map { it.value }
        val cloudIdx = indexedWindow.indexOfFirst { it.index == windowIdx }
            .takeIf { it >= 0 }
            ?: cloudTracks.indexOfFirst { it.id == curTrack.id }.coerceAtLeast(0)
        withStatsJwt { jwt, _ ->
            statsApi.putPlaybackState(
                jwt = jwt,
                payload = CloudPlaybackStateUpsertRequest(
                    deviceId = deviceId,
                    updatedAtMs = nowMs,
                    positionMs = positionMs.coerceAtLeast(0L),
                    currentIndex = cloudIdx,
                    repeatMode = repeatMode.name,
                    isShuffle = isShuffle,
                    crate = crate.toCloudPlaybackDto(),
                    queue = cloudTracks.map { it.toCloudPlaybackDto() },
                ),
            )
        }
    }

    suspend fun fetchCloudPlaybackState(): PlaybackResumeSnapshot? = withContext(Dispatchers.IO) {
        val remote = withStatsJwt { jwt, _ -> statsApi.getPlaybackState(jwt) } ?: return@withContext null
        if (!remote.exists || remote.crate == null || remote.queue.isEmpty()) return@withContext null
        val likedIds = _likedTrackIds.value
        val tracks = enrichPopularFlags(
            remote.queue.map { dto ->
                dto.toDomain().let { t ->
                    t.copy(isLiked = t.isLiked || likedIds.contains(t.id))
                }
            },
        )
        val safeIdx = remote.currentIndex.coerceIn(0, tracks.lastIndex)
        val repeat = RepeatMode.entries.firstOrNull { it.name == remote.repeatMode } ?: RepeatMode.OFF
        PlaybackResumeSnapshot(
            uid = remote.uid,
            deviceId = remote.deviceId,
            updatedAtMs = remote.updatedAtMs,
            positionMs = remote.positionMs.coerceAtLeast(0L),
            currentIndex = safeIdx,
            repeatMode = repeat,
            isShuffle = remote.isShuffle,
            crate = remote.crate.toDomain(),
            queue = tracks,
        )
    }

    private suspend fun buildScSeedIds(seeds: List<String>, queue: List<String>): MutableList<Long> {
        val sc = soundCloudApi
        val out = ArrayList<Long>()
        for (s in seeds) {
            when {
                s.startsWith("track:sc_") -> {
                    fromSoundCloudTrackId(s.removePrefix("track:").substringBefore(":"))?.let(out::add)
                }
                s.startsWith("artist:") -> {
                    val aid = s.removePrefix("artist:").toLongOrNull()
                    if (aid != null && isSoundCloudArtistId(aid) && sc != null) {
                        val tracks = runCatching { sc.getUserTracksPage(fromSoundCloudArtistId(aid), 0, 10) }.getOrDefault(emptyList())
                        tracks.mapNotNull { fromSoundCloudTrackId(it.id) }.forEach(out::add)
                    }
                }
            }
        }
        queue.mapNotNull { fromSoundCloudTrackId(it.substringBefore(":")) }.forEach(out::add)
        if (out.isEmpty()) {
            _likedTrackIds.value.asSequence().mapNotNull(::fromSoundCloudTrackId).take(8).forEach(out::add)
        }
        if (out.isEmpty() && hasSoundCloudAuth() && sc != null) {
            val scUid = prefs.settings.value.soundCloudAccountInfo?.userId
            if (scUid != null) {
                runCatching { sc.getLikedTracks(scUid, 15) }.getOrDefault(emptyList())
                    .mapNotNull { fromSoundCloudTrackId(it.id) }.forEach(out::add)
            }
        }
        if (out.isEmpty() && sc != null) {
            runCatching { sc.search("electronic", "track").tracks }.getOrDefault(emptyList())
                .mapNotNull { fromSoundCloudTrackId(it.id) }.take(5).forEach(out::add)
        }
        return out.distinct().toMutableList()
    }

    private suspend fun nextScWaveBatch(state: ScWaveSessionState, sessionId: String): List<Track> {
        val sc = soundCloudApi ?: return emptyList()
        val picked = mutableListOf<Track>()
        var attempts = 0
        while (picked.size < 10 && attempts < 4 && state.seedTrackIds.isNotEmpty()) {
            val seed = state.seedTrackIds[state.cursor % state.seedTrackIds.size]
            state.cursor++
            attempts++
            val related = runCatching { sc.getRelatedTracks(seed, 25) }.getOrDefault(emptyList())
            for (t in related) {
                val numId = fromSoundCloudTrackId(t.id) ?: continue
                if (state.seenTrackIds.add(numId)) {
                    picked += t
                    if (state.seedTrackIds.size < 40) state.seedTrackIds.add(numId)
                }
            }
        }
        val liked = _likedTrackIds.value
        return enrichPopularFlags(picked.map { it.copy(isLiked = liked.contains(it.id)) })
    }

    suspend fun startWave(seeds: List<String>, queue: List<String> = emptyList()): RotorBatch = withContext(Dispatchers.IO) {
        val hasScSeed = seeds.any { s ->
            s.startsWith("track:sc_") || s == "sc:wave" ||
                (s.startsWith("artist:") && s.removePrefix("artist:").toLongOrNull()?.let(::isSoundCloudArtistId) == true)
        }
        val waveSource = prefs.settings.value.waveSourceMode
        val canYm = hasYandexAuth()
        val canSc = soundCloudApi != null

        val useScOnly = when {
            hasScSeed && canSc -> true
            !canYm && canSc -> true
            waveSource == WaveSourceMode.SOUNDCLOUD && canSc -> true
            else -> false
        }
        val useMix = !hasScSeed && !useScOnly && canYm && canSc &&
            (waveSource == WaveSourceMode.MIX)

        if (useScOnly) {
            val seedIds = buildScSeedIds(seeds, queue)
            val sid = "sc_wave:${UUID.randomUUID().toString().take(8)}"
            val st = ScWaveSessionState(
                seedTrackIds = seedIds,
                seenTrackIds = seedIds.take(5).toMutableSet(),
            )
            scWaveStates[sid] = st
            val tracks = nextScWaveBatch(st, sid)
            return@withContext RotorBatch(sessionId = sid, batchId = null, tracks = tracks)
        }

        if (useMix) {
            coroutineScope {
                val ymDeferred = async { api.startRotorSession(seeds, queue) }
                val seedIds = buildScSeedIds(seeds, queue)
                val scState = ScWaveSessionState(seedTrackIds = seedIds, seenTrackIds = mutableSetOf(), isMix = true)
                val scDeferred = async { runCatching { nextScWaveBatch(scState, "mix") }.getOrDefault(emptyList()) }
                val ymBatch = ymDeferred.await()
                val scTracks = scDeferred.await()
                val mixSid = "mix_wave:${ymBatch.sessionId}"
                scWaveStates[mixSid] = scState.copy(mixYmSessionId = ymBatch.sessionId)
                val merged = ArrayList<Track>(ymBatch.tracks.size + scTracks.size)
                val maxLen = maxOf(ymBatch.tracks.size, scTracks.size)
                for (i in 0 until maxLen) {
                    ymBatch.tracks.getOrNull(i)?.let(merged::add)
                    scTracks.getOrNull(i)?.let(merged::add)
                }
                return@coroutineScope RotorBatch(
                    sessionId = mixSid,
                    batchId = ymBatch.batchId,
                    tracks = enrichPopularFlags(merged),
                )
            }
        }

        val batch = api.startRotorSession(seeds, queue)
        batch.copy(tracks = enrichPopularFlags(batch.tracks))
    }

    suspend fun nextWaveTracks(sessionId: String, queue: List<String>): RotorBatch = withContext(Dispatchers.IO) {
        if (sessionId.startsWith("sc_wave:")) {
            val st = scWaveStates[sessionId] ?: return@withContext RotorBatch(sessionId, null, emptyList(), unknownSession = true)
            val tracks = nextScWaveBatch(st, sessionId)
            return@withContext RotorBatch(sessionId = sessionId, batchId = null, tracks = tracks, terminated = tracks.isEmpty())
        }
        if (sessionId.startsWith("mix_wave:")) {
            val ymSid = sessionId.removePrefix("mix_wave:")
            val st = scWaveStates[sessionId]
            return@withContext coroutineScope {
                val ymDef = async { api.getRotorSessionTracks(ymSid, queue) }
                val scDef = async { if (st != null) runCatching { nextScWaveBatch(st, sessionId) }.getOrDefault(emptyList()) else emptyList() }
                val ymBatch = ymDef.await()
                val scTracks = scDef.await()
                val merged = ArrayList<Track>(ymBatch.tracks.size + scTracks.size)
                val maxLen = maxOf(ymBatch.tracks.size, scTracks.size)
                for (i in 0 until maxLen) {
                    ymBatch.tracks.getOrNull(i)?.let(merged::add)
                    scTracks.getOrNull(i)?.let(merged::add)
                }
                ymBatch.copy(sessionId = sessionId, tracks = enrichPopularFlags(merged))
            }
        }
        val batch = api.getRotorSessionTracks(sessionId, queue)
        batch.copy(tracks = enrichPopularFlags(batch.tracks))
    }

    suspend fun sendWaveFeedback(
        sessionId: String,
        type: String,
        trackCompositeId: String? = null,
        totalPlayedSeconds: Double? = null,
        batchId: String? = null,
    ) {
        if (sessionId.startsWith("sc_wave:")) return
        if (sessionId.startsWith("mix_wave:")) {
            if (trackCompositeId != null && isSoundCloudTrackId(trackCompositeId)) return
            api.sendRotorFeedback(sessionId.removePrefix("mix_wave:"), type, trackCompositeId, totalPlayedSeconds, batchId)
            return
        }
        api.sendRotorFeedback(sessionId, type, trackCompositeId, totalPlayedSeconds, batchId)
    }

    suspend fun resolveRemoteStreamForOffline(track: Track): StreamSource = withContext(Dispatchers.IO) {
        if (track.isSoundCloud) {
            return@withContext resolveSoundCloudStreamWithFallback(track)
        }
        if (!failedFckCensorAudioIds.contains(track.id.substringBefore(":"))) {
            fckCensor?.resolveAudioStreamSource(track.id)?.let { return@withContext it }
        }
        api.resolveStreamSource(track.id, prefs.settings.value.audioQuality)
    }

    private suspend fun resolveSoundCloudStreamWithFallback(track: Track): StreamSource {
        val sc = soundCloudApi ?: error("SoundCloud API unavailable")
        val numericId = fromSoundCloudTrackId(track.id) ?: error("Invalid SoundCloud track ID")
        val goFallbackEnabled = prefs.settings.value.soundCloudGoFallbackEnabled
        val resolved = try {
            sc.resolveStreamSource(numericId)
        } catch (err: SoundCloudApiException) {
            if (goFallbackEnabled && err.statusCode in setOf(403, 404, 451)) {
                findSoundCloudFallbackStream(track, sc)?.let { return it }
            }
            throw err
        }
        if (!resolved.isSnip || !goFallbackEnabled) {
            return resolved.streamSource
        }
        return findSoundCloudFallbackStream(track, sc) ?: resolved.streamSource.copy(isPreviewOnly = true)
    }

    private suspend fun findSoundCloudFallbackStream(track: Track, sc: SoundCloudApi): StreamSource? {
        val query = "${track.title} ${track.artists}".trim()
        if (query.isBlank()) return null
        if (hasYandexAuth()) {
            val ymMatch = runCatching {
                api.search(query, "track").tracks
                    .take(6)
                    .firstOrNull { cand -> SoundCloudFallbackMatcher.isStrongMatch(track, cand) }
            }.getOrNull()
            if (ymMatch != null) {
                val ymSrc = runCatching { api.resolveStreamSource(ymMatch.id, prefs.settings.value.audioQuality) }.getOrNull()
                if (ymSrc != null) {
                    return ymSrc.copy(fallbackSource = "yandex", isPreviewOnly = false)
                }
            }
        }
        val scAlts = runCatching {
            sc.search(query, "track").tracks
                .take(8)
                .filter { cand -> SoundCloudFallbackMatcher.isStrongMatch(track, cand) }
        }.getOrDefault(emptyList())
        for (cand in scAlts.take(4)) {
            val altNum = fromSoundCloudTrackId(cand.id) ?: continue
            val altRes = runCatching { sc.resolveStreamSource(altNum) }.getOrNull() ?: continue
            if (!altRes.isSnip) {
                return altRes.streamSource.copy(fallbackSource = "sc_alt", isPreviewOnly = false)
            }
        }
        return null
    }

    suspend fun resolvePlayableSource(track: Track): StreamSource = withContext(Dispatchers.IO) {
        if (!track.localUri.isNullOrBlank()) {
            return@withContext StreamSource(
                url = track.localUri,
                codec = "local",
                bitrate = 0,
                quality = "local",
                isOffline = true,
            )
        }
        val offline = offlineManager.getLocalFileIfReady(track.id)
        if (offline != null) {
            return@withContext StreamSource(
                url = "file://${offline.localPath}",
                codec = offline.codec,
                bitrate = 0,
                quality = "offline",
                isOffline = true,
            )
        }
        val currentLocalTracks = _localDeviceTracks.value
        val index = if (currentLocalTracks.isEmpty()) {
            null
        } else {
            localTrackIndex ?: LocalAudioScanner.buildIndex(currentLocalTracks).also { localTrackIndex = it }
        }
        val localMatch = index?.findMatch(track)
        if (localMatch?.localUri != null) {
            return@withContext StreamSource(
                url = localMatch.localUri,
                codec = "local",
                bitrate = 0,
                quality = "local",
                isOffline = true,
            )
        }
        if (track.isSoundCloud) {
            return@withContext resolveSoundCloudStreamWithFallback(track)
        }
        if (!failedFckCensorAudioIds.contains(track.id.substringBefore(":"))) {
            fckCensor?.resolveAudioStreamSource(track.id)?.let { return@withContext it }
        }
        api.resolveStreamSource(track.id, prefs.settings.value.audioQuality)
    }

    fun warmTrackCover(track: Track) {
        if (track.id.startsWith("local_")) return
        val callback = onWarmCoverUrls ?: return
        val urls = buildList {
            track.coverUrl(200)?.let(::add)
            track.coverUrl(300)?.let(::add)
            track.coverUrl(600)?.let(::add)
        }.distinct()
        if (urls.isEmpty()) return
        runCatching { callback(urls) }
    }

    suspend fun fetchLyrics(trackId: String): LyricsResult = withContext(Dispatchers.IO) {
        if (isSoundCloudTrackId(trackId)) return@withContext LyricsResult.Unavailable
        val cachedEntity = dao.getTrackLyrics(trackId)
        val cached = cachedEntity?.let(offlineManager::decodeCachedLyrics)
        val fcHasLyrics = fckCensor?.hasLyricsOverride(trackId) == true
        if (offlineManager.getLocalFileIfReady(trackId) != null && cached != null && (!fcHasLyrics || cachedEntity.source == "fckcensor")) {
            return@withContext cached
        }
        if (fcHasLyrics) {
            val fcRemote = runCatching { fckCensor?.fetchLyrics(trackId) }.getOrNull()
            if (fcRemote is LyricsResult.Synced || fcRemote is LyricsResult.Plain) {
                offlineManager.cacheTrackLyrics(trackId, fcRemote, source = "fckcensor")
                return@withContext fcRemote
            }
        }
        val remote = runCatching { api.getTrackLyrics(trackId) }.getOrNull()
        when (remote) {
            is LyricsResult.Synced, is LyricsResult.Plain -> {
                offlineManager.cacheTrackLyrics(trackId, remote, source = "yandex")
                remote
            }
            else -> cached ?: remote ?: LyricsResult.Unavailable
        }
    }

    suspend fun search(
        query: String,
        type: String = "all",
        sourceFilter: SearchSourceFilter = SearchSourceFilter.ALL,
    ): GlobalSearchResults = withContext(Dispatchers.IO) {
        val wantYm = hasYandexAuth() && sourceFilter != SearchSourceFilter.SOUNDCLOUD
        val wantSc = soundCloudApi != null && sourceFilter != SearchSourceFilter.YANDEX
        val scOnly = !hasYandexAuth() && sourceFilter == SearchSourceFilter.ALL

        coroutineScope {
            val ymDeferred = if (wantYm) {
                async<Result<GlobalSearchResults>> {
                    try {
                        val res = api.search(query, type)
                        Result.success(fckCensor?.augmentSearchResults(query, type, res) ?: res)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                }
            } else null
            val scDeferred = if (wantSc || scOnly) {
                async<Result<GlobalSearchResults>> {
                    try {
                        Result.success(soundCloudApi!!.search(query, type))
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                }
            } else null

            val ymResult = ymDeferred?.await()
            val scResult = scDeferred?.await()
            val ymRes = ymResult?.getOrNull()
            val scRes = scResult?.getOrNull()
            if (ymRes == null && scRes == null) {
                (ymResult?.exceptionOrNull() ?: scResult?.exceptionOrNull())?.let { throw it }
            }
            val likedIds = _likedTrackIds.value

            fun <T> interleave(a: List<T>, b: List<T>): List<T> {
                if (b.isEmpty()) return a
                if (a.isEmpty()) return b
                val out = ArrayList<T>(a.size + b.size)
                val maxLen = maxOf(a.size, b.size)
                for (i in 0 until maxLen) {
                    a.getOrNull(i)?.let(out::add)
                    b.getOrNull(i)?.let(out::add)
                }
                return out
            }

            val merged = when {
                ymRes != null && scRes != null -> GlobalSearchResults(
                    tracks = interleave(ymRes.tracks, scRes.tracks),
                    albums = interleave(ymRes.albums, scRes.albums),
                    artists = interleave(ymRes.artists, scRes.artists),
                    playlists = interleave(ymRes.playlists, scRes.playlists),
                )
                ymRes != null -> ymRes
                scRes != null -> scRes
                else -> GlobalSearchResults(emptyList(), emptyList(), emptyList(), emptyList())
            }
            merged.copy(
                tracks = enrichPopularFlags(
                    merged.tracks.map { t -> if (likedIds.contains(t.id)) t.copy(isLiked = true) else t },
                ),
            )
        }
    }

    suspend fun getArtistAvatar(artistId: Long): String? = withContext(Dispatchers.IO) {
        if (artistId <= 0L) return@withContext null
        lastArtistAvatars[artistId]?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        if (negativeArtistAvatarIds.contains(artistId)) return@withContext null
        val epoch = sessionEpoch.get()
        val avatar = if (isSoundCloudArtistId(artistId)) {
            runCatching { soundCloudApi?.getUserArtistPage(fromSoundCloudArtistId(artistId))?.coverUri }
                .getOrNull()?.takeIf { it.isNotBlank() }
        } else {
            runCatching { api.getArtistAvatarOnly(artistId) }.getOrNull()?.second?.takeIf { it.isNotBlank() }
        }
        if (avatar == null) {
            negativeArtistAvatarIds.add(artistId)
            return@withContext null
        }
        if (sessionEpoch.get() == epoch) {
            lastArtistAvatars = lastArtistAvatars + (artistId to avatar)
            prefs.settings.value.accountInfo?.uid?.let { cachedUid ->
                prefs.saveCachedArtistAvatars(cachedUid, lastArtistAvatars)
            }
            _listeningStats.update { cur -> applyKnownArtistAvatars(cur, lastArtistAvatars) }
        }
        avatar
    }

    suspend fun getArtistBriefInfo(artistId: Long): ArtistPageData = withContext(Dispatchers.IO) {
        val epoch = sessionEpoch.get()
        val patchedInfo = if (isSoundCloudArtistId(artistId)) {
            val sc = soundCloudApi ?: error("SoundCloud API unavailable")
            sc.getUserArtistPage(fromSoundCloudArtistId(artistId))
        } else {
            val info = api.getArtistBriefInfo(artistId)
            val resolvedId = info.artistId.takeIf { it > 0L } ?: artistId
            fckCensor?.applyArtistPagePatches(
                artistId = resolvedId,
                data = info,
                hydrateTracks = ::fetchTracksByIdsPatched,
            ) ?: info
        }
        val resolvedId = patchedInfo.artistId.takeIf { it > 0L } ?: artistId
        val avatar = patchedInfo.coverUri?.takeIf { it.isNotBlank() }
        if (avatar != null && sessionEpoch.get() == epoch) {
            negativeArtistAvatarIds.remove(resolvedId)
            lastArtistAvatars = lastArtistAvatars + (resolvedId to avatar)
            prefs.settings.value.accountInfo?.uid?.let { cachedUid ->
                prefs.saveCachedArtistAvatars(cachedUid, lastArtistAvatars)
            }
            _listeningStats.update { cur -> applyKnownArtistAvatars(cur, lastArtistAvatars) }
        }
        val liked = _likedTrackIds.value
        patchedInfo.copy(
            popularTracks = enrichPopularFlags(patchedInfo.popularTracks).map {
                if (liked.contains(it.id)) it.copy(isLiked = true) else it
            },
            isLiked = _likedArtistIds.value.contains(resolvedId),
            isDisliked = _dislikedArtistIds.value.contains(resolvedId),
        )
    }

    suspend fun setArtistLiked(
        artistId: Long,
        name: String,
        coverUri: String?,
        like: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        if (artistId <= 0L) return@withContext false
        likeMutex.withLock {
            val prevLiked = _likedArtistIds.value
            val prevDisliked = _dislikedArtistIds.value
            if (isSoundCloudArtistId(artistId)) {
                val sc = soundCloudApi ?: return@withContext false
                if (!hasSoundCloudAuth()) return@withContext false
                val scUserId = fromSoundCloudArtistId(artistId)
                _likedArtistIds.update { if (like) it + artistId else it - artistId }
                return@withLock runCatching {
                    if (like) {
                        sc.followUser(scUserId)
                        val crate = Crate(
                            id = "sc_artist_$scUserId",
                            type = CrateType.ARTIST,
                            title = name.ifBlank { "Artist" },
                            subtitle = "SoundCloud",
                            coverUri = coverUri,
                            ownerUid = artistId,
                            seeds = listOf("sc_artist:$scUserId"),
                            isLiked = true,
                        )
                        upsertCratePreservingOrder(crate, defaultSortOrder = 40)
                    } else {
                        sc.unfollowUser(scUserId)
                        dao.deleteCrateById("sc_artist_$scUserId")
                    }
                }.onFailure {
                    _likedArtistIds.value = prevLiked
                }.isSuccess
            }
            val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
            _likedArtistIds.update { if (like) it + artistId else it - artistId }
            if (like) _dislikedArtistIds.update { it - artistId }
            runCatching {
                if (like) {
                    api.likeArtist(uid, artistId)
                    if (prevDisliked.contains(artistId)) {
                        runCatching { api.undislikeArtist(uid, artistId) }
                    }
                    val crate = Crate(
                        id = "art_$artistId",
                        type = CrateType.ARTIST,
                        title = name.ifBlank { "Исполнитель" },
                        subtitle = "Исполнитель",
                        coverUri = coverUri,
                        ownerUid = artistId,
                        seeds = listOf("artist:$artistId"),
                        isLiked = true,
                    )
                    upsertCratePreservingOrder(crate, defaultSortOrder = 40)
                } else {
                    api.unlikeArtist(uid, artistId)
                    dao.deleteCrateById("art_$artistId")
                }
            }.onFailure {
                _likedArtistIds.value = prevLiked
                _dislikedArtistIds.value = prevDisliked
            }.isSuccess
        }
    }

    suspend fun setArtistDisliked(
        artistId: Long,
        dislike: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        if (artistId <= 0L || isSoundCloudArtistId(artistId)) return@withContext false
        likeMutex.withLock {
            val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
            val prevLiked = _likedArtistIds.value
            val prevDisliked = _dislikedArtistIds.value
            _dislikedArtistIds.update { if (dislike) it + artistId else it - artistId }
            if (dislike) _likedArtistIds.update { it - artistId }
            runCatching {
                if (dislike) {
                    api.dislikeArtist(uid, artistId)
                    if (prevLiked.contains(artistId)) {
                        runCatching {
                            api.unlikeArtist(uid, artistId)
                            dao.deleteCrateById("art_$artistId")
                        }
                    }
                } else {
                    api.undislikeArtist(uid, artistId)
                }
            }.onFailure {
                _likedArtistIds.value = prevLiked
                _dislikedArtistIds.value = prevDisliked
            }.isSuccess
        }
    }

    suspend fun saveWavePreset(name: String, tuning: WaveTuning): WavePreset = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val cleanedName = name.trim().ifEmpty { "My Vibe" }.take(60)
        val existingMatch = _wavePresets.value.firstOrNull {
            it.tuning == tuning && it.name.equals(cleanedName, ignoreCase = true)
        }
        val preset = existingMatch?.copy(name = cleanedName, updatedAtMs = nowMs)
            ?: WavePreset(
                id = UUID.randomUUID().toString().replace("-", "").take(16),
                name = cleanedName,
                tuning = tuning,
                updatedAtMs = nowMs,
            )
        val updatedLocal = (listOf(preset) + _wavePresets.value.filterNot { it.id == preset.id }).take(24)
        _wavePresets.value = updatedLocal
        prefs.settings.value.accountInfo?.uid?.let { uid -> prefs.saveWavePresets(uid, updatedLocal) }
        val cloudResp = withStatsJwt { jwt, _ -> statsApi.putWavePreset(jwt, preset.toCloudDto()) }
        if (cloudResp != null) {
            val cloudList = cloudResp.presets.map { it.toDomain() }
            _wavePresets.value = cloudList
            prefs.settings.value.accountInfo?.uid?.let { uid -> prefs.saveWavePresets(uid, cloudList) }
        }
        preset
    }

    suspend fun deleteWavePreset(presetId: String) = withContext(Dispatchers.IO) {
        val updatedLocal = _wavePresets.value.filterNot { it.id == presetId }
        _wavePresets.value = updatedLocal
        prefs.settings.value.accountInfo?.uid?.let { uid -> prefs.saveWavePresets(uid, updatedLocal) }
        val cloudResp = withStatsJwt { jwt, _ -> statsApi.deleteWavePreset(jwt, presetId) }
        if (cloudResp != null) {
            val cloudList = cloudResp.presets.map { it.toDomain() }
            _wavePresets.value = cloudList
            prefs.settings.value.accountInfo?.uid?.let { uid -> prefs.saveWavePresets(uid, cloudList) }
        }
    }

    private suspend fun mergeWavePresetsAndPushLocalOnly(
        uid: Long,
        local: List<WavePreset>,
        cloud: List<WavePreset>,
    ): List<WavePreset> {
        val mergedById = LinkedHashMap<String, WavePreset>()
        for (item in cloud) mergedById[item.id] = item
        val toUpload = mutableListOf<WavePreset>()
        for (item in local) {
            val remote = mergedById[item.id]
            if (remote == null || item.updatedAtMs > remote.updatedAtMs) {
                mergedById[item.id] = item
                toUpload += item
            }
        }
        if (toUpload.isNotEmpty()) {
            var latestCloud: List<WavePreset>? = null
            for (preset in toUpload) {
                val resp = withStatsJwt { jwt, _ -> statsApi.putWavePreset(jwt, preset.toCloudDto()) }
                if (resp != null) latestCloud = resp.presets.map { it.toDomain() }
            }
            if (latestCloud != null) {
                return latestCloud.sortedByDescending { it.updatedAtMs }.take(24)
            }
        }
        return mergedById.values.sortedByDescending { it.updatedAtMs }.take(24)
    }

    suspend fun getArtistTracksPage(artistId: Long, page: Int, pageSize: Int = 50): List<Track> = withContext(Dispatchers.IO) {
        val base = if (isSoundCloudArtistId(artistId)) {
            soundCloudApi?.getUserTracksPage(fromSoundCloudArtistId(artistId), offset = page * pageSize, limit = pageSize).orEmpty()
        } else {
            val ymBase = api.getArtistTracksPage(artistId, page, pageSize)
            fckCensor?.applyArtistTracksPagePatches(
                artistId = artistId,
                page = page,
                tracks = ymBase,
                hydrateTracks = ::fetchTracksByIdsPatched,
            ) ?: ymBase
        }
        val liked = _likedTrackIds.value
        enrichPopularFlags(base).map { if (liked.contains(it.id)) it.copy(isLiked = true) else it }
    }

    suspend fun resolveSoundCloudLink(url: String): SoundCloudResolvedEntity? = withContext(Dispatchers.IO) {
        val entity = soundCloudApi?.resolveUrl(url) ?: return@withContext null
        val liked = _likedTrackIds.value
        when (entity) {
            is SoundCloudResolvedEntity.ResolvedTrack ->
                entity.copy(track = enrichPopularFlags(listOf(entity.track.copy(isLiked = liked.contains(entity.track.id)))).first())
            is SoundCloudResolvedEntity.ResolvedPlaylist ->
                entity.copy(tracks = enrichPopularFlags(entity.tracks.map { it.copy(isLiked = liked.contains(it.id)) }))
            is SoundCloudResolvedEntity.ResolvedArtist -> entity
        }
    }

    suspend fun resolveYandexDeepLink(link: YandexMusicDeepLink): YandexMusicDeepLink? = withContext(Dispatchers.IO) {
        if (link !is YandexMusicDeepLink.DeferredRedirect) return@withContext link
        val resolvedUrl = runCatching { api.resolveExternalRedirectUrl(link.url) }.getOrNull() ?: return@withContext null
        val parsed = YandexMusicLinkParser.parse(resolvedUrl)
        if (parsed is YandexMusicDeepLink.DeferredRedirect) null else parsed
    }

    suspend fun loadExternalTrack(trackId: String, albumId: String?): Track? = withContext(Dispatchers.IO) {
        val reqId = if (!albumId.isNullOrBlank()) "$trackId:$albumId" else trackId
        val liked = _likedTrackIds.value
        val disliked = dao.observeDislikedTrackIds().first().toSet()
        val fetched = fetchTracksByIdsPatched(listOf(reqId)).firstOrNull()?.let { t ->
            t.copy(isLiked = liked.contains(t.id), isDisliked = disliked.contains(t.id))
        } ?: return@withContext null
        enrichPopularFlags(listOf(fetched)).firstOrNull()
    }

    suspend fun loadExternalAlbum(albumId: Long): Pair<Crate, List<Track>> = withContext(Dispatchers.IO) {
        val (crate, tracks) = fetchAlbumWithTracksPatched(albumId)
        val liked = _likedTrackIds.value
        val likedAlbums = dao.observeLikedAlbumIds().first().toSet()
        val disliked = dao.observeDislikedTrackIds().first().toSet()
        val outCrate = crate.copy(
            id = "alb_$albumId",
            isLiked = likedAlbums.contains("alb_$albumId"),
        )
        val outTracks = enrichPopularFlags(
            tracks.map { t ->
                t.copy(isLiked = liked.contains(t.id), isDisliked = t.isDisliked || disliked.contains(t.id))
            },
        )
        outCrate to outTracks
    }

    suspend fun loadExternalPlaylist(
        ownerLoginOrUid: String?,
        kind: Int?,
        playlistUuid: String?,
    ): Pair<Crate, List<Track>> = withContext(Dispatchers.IO) {
        val uid = ownerLoginOrUid?.toLongOrNull() ?: 0L
        val login = if (uid == 0L) ownerLoginOrUid else null
        val (crate, tracks) = api.getPlaylistTracks(
            ownerUid = uid,
            kind = kind ?: 0,
            playlistUuid = playlistUuid,
            ownerLogin = login,
        )
        val liked = _likedTrackIds.value
        val disliked = dao.observeDislikedTrackIds().first().toSet()
        val outTracks = enrichPopularFlags(
            tracks.map { t ->
                t.copy(isLiked = liked.contains(t.id), isDisliked = t.isDisliked || disliked.contains(t.id))
            },
        )
        crate to outTracks
    }

    suspend fun reportPlayAudio(
        track: Track,
        totalPlayedSeconds: Double,
        endPositionSeconds: Double,
        fromCache: Boolean,
        crate: Crate?,
        playId: String = java.util.UUID.randomUUID().toString(),
    ) {
        if (track.id.startsWith("local_") || track.isSoundCloud || !hasYandexAuth()) return
        val uid = prefs.settings.value.accountInfo?.uid ?: return
        val fromContext = when (crate?.type) {
            CrateType.MY_WAVE, CrateType.CUSTOM_WAVE -> "radio-mobile-user-onyourwave"
            CrateType.ALBUM -> "mobile-album"
            CrateType.USER_PLAYLIST, CrateType.SMART_PLAYLIST, CrateType.LIKES -> "mobile-playlist"
            CrateType.SEARCH -> "mobile-search"
            else -> "mobile-home"
        }
        val playlistId = if (crate?.ownerUid != null && crate.kind != null) {
            "${crate.ownerUid}:${crate.kind}"
        } else {
            null
        }
        api.reportPlayAudio(
            track = track,
            uid = uid,
            totalPlayedSeconds = totalPlayedSeconds,
            endPositionSeconds = endPositionSeconds,
            playId = playId,
            from = fromContext,
            playlistId = playlistId,
            fromCache = fromCache,
        )
    }

    suspend fun syncQueue(crate: Crate, tracks: List<Track>, index: Int): String? {
        if (!hasYandexAuth() || crate.isSoundCloud || tracks.getOrNull(index)?.isSoundCloud == true) return null
        return api.syncQueue(crate, tracks, index)
    }

    suspend fun updateQueuePosition(queueId: String, index: Int) {
        if (!hasYandexAuth()) return
        api.updateQueuePosition(queueId, index)
    }

    companion object {
        const val MY_WAVE_CRATE_ID = "crate_my_wave"
        const val ALL_LIKES_CRATE_ID = "crate_likes_all"
        const val LIKES_CRATE_ID = "crate_likes"
        const val SC_LIKES_CRATE_ID = "sc_likes"
        const val SC_FEED_CRATE_ID = "sc_feed"
        const val SC_REPOSTS_CRATE_ID = "sc_reposts"
        const val HISTORY_CRATE_ID = "crate_history"
        const val OFFLINE_CRATE_ID = "crate_offline"
        const val LOCAL_DEVICE_CRATE_ID = "crate_local_device"
    }
}

/**
 * Ensures top-artist entries only display verified artist portraits from [verifiedAvatars]
 * and never leak stale track/album cover URIs returned by remote history/play ingestion.
 */
internal fun sanitizeTopArtistAvatars(
    snapshot: ListeningStatsSnapshot,
    verifiedAvatars: Map<Long, String>,
): ListeningStatsSnapshot {
    if (snapshot.topArtists.isEmpty()) return snapshot
    return snapshot.copy(
        topArtists = snapshot.topArtists.map { artist ->
            val verified = verifiedAvatars[artist.artistId]?.takeIf { it.isNotBlank() }
            if (artist.coverUri != verified) artist.copy(coverUri = verified) else artist
        },
    )
}
