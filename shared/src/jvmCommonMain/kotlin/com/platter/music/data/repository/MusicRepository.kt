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
import com.platter.music.data.api.AsrJobInitRequestDto
import com.platter.music.data.api.CustomLyricsEntryDto
import com.platter.music.data.api.CustomLyricsListResponseDto
import com.platter.music.data.api.CustomLyricsPublishRequestDto
import com.platter.music.data.api.CustomLyricsVoteResponseDto
import com.platter.music.data.api.GlobalSearchResults
import com.platter.music.data.api.LrclibApi
import com.platter.music.data.api.MediaUploadInitRequestDto
import com.platter.music.data.api.PlaylistTrackPositionDto
import com.platter.music.data.api.PlatterStatsApi
import com.platter.music.data.api.RotorBatch
import com.platter.music.data.api.SharedLyricLineDto
import com.platter.music.data.api.SharedLyricsResponseDto
import com.platter.music.data.api.SharedLyricsUpsertRequestDto
import com.platter.music.data.api.StatsApiException
import com.platter.music.data.api.UserLyricsUpsertRequestDto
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
import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.LyricsSourceKind
import com.platter.music.domain.model.RepeatMode
import com.platter.music.domain.model.StreamSource
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WavePreset
import com.platter.music.domain.model.WaveTuning
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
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
    private val lrclibApi: LrclibApi = LrclibApi(api.httpClient),
    private val copyLocalAudioToTempFile: (String, File, Long) -> Boolean = { _, _, _ -> false },
    private val onClearOAuthSession: () -> Unit = {},
    private val onTrackListened: ((String) -> Unit)? = null,
) {
    private val failedFckCensorAudioIds = ConcurrentHashMap.newKeySet<String>()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val likeMutex = Mutex()
    private val playlistMutationMutex = Mutex()
    private val playlistAutoSyncMutex = Mutex()
    @Volatile private var playlistAutoSyncJob: Job? = null
    @Volatile private var playlistAutoSyncEpoch: Int = -1
    @Volatile private var lastPlaylistPreloadMs: Long = 0L
    private val unavailableLyricsUntilMs = ConcurrentHashMap<String, Long>()
    private val groqMoodCache = ConcurrentHashMap<String, com.platter.music.domain.model.TrackMoodResult>()
    private val _moodCacheVersion = MutableStateFlow(0)
    val moodCacheVersion: StateFlow<Int> = _moodCacheVersion.asStateFlow()
    private val moodPersistMutex = Mutex()
    private var lastPlaylistAddKey: String? = null
    private var lastPlaylistAddMonoNs: Long = 0L
    private val statsAuthMutex = Mutex()
    private val statsSyncMutex = Mutex()
    private val lenientJson = Json { ignoreUnknownKeys = true }

    private val _likedTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val likedIdsFlow: StateFlow<Set<String>> = _likedTrackIds.asStateFlow()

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

    @Volatile
    private var summaryRefreshInFlight: Boolean = false

    private val countedPlayIdsInCloud: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val pendingCloudSummaryEvents = ConcurrentHashMap<String, PlayEventEntity>()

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
            runCatching {
                prefs.loadCachedTrackMoodsJson()?.let { raw ->
                    val cachedMap = lenientJson.decodeFromString<Map<String, com.platter.music.data.api.TrackMoodResponseDto>>(raw)
                    var loaded = 0
                    cachedMap.forEach { (tid, dto) ->
                        val m = com.platter.music.domain.model.TrackMood.fromId(dto.mood) ?: return@forEach
                        if (dto.source == "groq" || dto.source == "groq_meta") {
                            groqMoodCache[tid] = com.platter.music.domain.model.TrackMoodResult(
                                mood = m,
                                valence = dto.valence.coerceIn(-1f, 1f),
                                arousal = dto.arousal.coerceIn(-1f, 1f),
                                confidence = dto.confidence.coerceIn(0f, 1f),
                                source = dto.source,
                            )
                            loaded++
                        }
                    }
                    if (loaded > 0) {
                        _moodCacheVersion.value = _moodCacheVersion.value + 1
                    }
                }
            }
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
        val yandexToken = tokenStore.getToken()?.takeIf { it.isNotBlank() } ?: return null
        if (forceRefresh) {
            return statsAuthMutex.withLock {
                tokenStore.clearStatsSession()
                fetchAndSaveStatsJwtLocked(uid, yandexToken)
            }
        }
        val cached = getValidCachedStatsJwt(uid)
        return cached ?: refreshStatsJwt(uid, yandexToken)
    }

    private fun getValidCachedStatsJwt(uid: Long): String? {
        val jwt = tokenStore.getStatsJwt(uid) ?: return null
        val expMs = tokenStore.getStatsJwtExpiresAtMs(uid)
        return if (expMs > 0L && System.currentTimeMillis() + 60_000L >= expMs) null else jwt
    }

    private suspend fun <T> withStatsJwt(block: suspend (jwt: String, uid: Long) -> T): T? {
        if (!prefs.settings.value.cloudStatsEnabled) return null
        val uid = prefs.settings.value.accountInfo?.uid ?: return null
        val yandexToken = tokenStore.getToken()?.takeIf { it.isNotBlank() } ?: return null
        val jwt = getValidCachedStatsJwt(uid) ?: refreshStatsJwt(uid, yandexToken) ?: return null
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
                    getValidCachedStatsJwt(uid) ?: fetchAndSaveStatsJwtLocked(uid, yandexToken)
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

    private suspend fun refreshStatsJwt(uid: Long, yandexToken: String): String? = statsAuthMutex.withLock {
        getValidCachedStatsJwt(uid)?.let { return it }
        fetchAndSaveStatsJwtLocked(uid, yandexToken)
    }

    private suspend fun fetchAndSaveStatsJwtLocked(uid: Long, yandexToken: String): String? {
        val auth = try {
            statsApi.authenticateWithYandexToken(yandexToken)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        } ?: return null
        if (auth.uid != uid) return null
        tokenStore.saveStatsSession(auth.uid, auth.accessToken, auth.expiresAtMs)
        return auth.accessToken
    }

    private fun storeCloudSummary(summary: CloudStatsSummaryDto, coveredPlayIds: Set<String> = emptySet()) {
        cachedCloudSummary = summary
        lastSummaryFetchMs = System.currentTimeMillis()
        if (coveredPlayIds.isNotEmpty()) {
            countedPlayIdsInCloud.addAll(coveredPlayIds)
            coveredPlayIds.forEach { pendingCloudSummaryEvents.remove(it) }
        }
        runCatching {
            prefs.saveCachedCloudStatsJson(summary.uid, statsApi.json.encodeToString(summary))
        }
    }

    private fun isCloudSummaryFromPreviousDay(summary: CloudStatsSummaryDto): Boolean {
        if (summary.generatedAtMs <= 0L) return true
        val zone = ZoneId.systemDefault()
        val generatedDay = Instant.ofEpochMilli(summary.generatedAtMs).atZone(zone).toLocalDate()
        return generatedDay != LocalDate.now(zone)
    }

    private fun scheduleCloudSummaryRefreshIfNeeded(force: Boolean = false) {
        if (!prefs.settings.value.cloudStatsEnabled || summaryRefreshInFlight) return
        val cloud = cachedCloudSummary
        val stale = force ||
            cloud == null ||
            isCloudSummaryFromPreviousDay(cloud) ||
            (System.currentTimeMillis() - lastSummaryFetchMs >= 5 * 60_000L)
        if (!stale) return
        summaryRefreshInFlight = true
        val epoch = sessionEpoch.get()
        repoScope.launch {
            try {
                flushUnsyncedEventsToCloud()
                val tzId = ZoneId.systemDefault().id
                val pendingSnapshot = pendingCloudSummaryEvents.keys.toSet()
                val summary = withStatsJwt { jwt, _ -> statsApi.getSummary(jwt, tzId) }
                if (summary != null && sessionEpoch.get() == epoch) {
                    storeCloudSummary(summary, pendingSnapshot)
                    recomputePersonalTop()
                }
            } finally {
                summaryRefreshInFlight = false
            }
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
            batch.forEach { ev ->
                val key = ev.playId.ifBlank { "local-${ev.id}-${ev.trackId}-${ev.playedAtMs}" }
                if (key !in countedPlayIdsInCloud) {
                    pendingCloudSummaryEvents[key] = ev
                }
            }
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

        val pendingBeforeSync = pendingCloudSummaryEvents.keys.toSet()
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

        storeCloudSummary(summary, pendingBeforeSync)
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
        if (cloud != null && isCloudSummaryFromPreviousDay(cloud)) {
            scheduleCloudSummaryRefreshIfNeeded(force = true)
        }
        val unsyncedRaw = runCatching { dao.getUnsyncedPlayEvents(500) }.getOrDefault(emptyList())
        val deltaEvents = if (cloud != null) {
            val byPlayId = LinkedHashMap<String, PlayEventEntity>()
            for (ev in pendingCloudSummaryEvents.values) {
                val key = ev.playId.ifBlank { "local-${ev.id}-${ev.trackId}-${ev.playedAtMs}" }
                if (key !in countedPlayIdsInCloud) byPlayId[key] = ev
            }
            for (ev in unsyncedRaw) {
                val key = ev.playId.ifBlank { "local-${ev.id}-${ev.trackId}-${ev.playedAtMs}" }
                // Skip events already counted in the cached cloud summary (e.g. re-queued only to update listenedMs).
                if (key in countedPlayIdsInCloud) continue
                if (cloud.generatedAtMs > 0L && ev.playedAtMs <= cloud.generatedAtMs - 10_000L) continue
                byPlayId[key] = ev
            }
            byPlayId.values.toList()
        } else {
            emptyList()
        }
        if (cloud != null && deltaEvents.isEmpty()) {
            val baseSnap = cloud.toListeningStatsSnapshot()
            _playScores.value = cloud.playScores
            _personalTopTrackIds.value = cloud.personalTopTrackIds.toSet()
            _listeningStats.value = applyKnownArtistAvatars(baseSnap, lastArtistAvatars)
            scheduleMissingArtistAvatarHydration()
            return@withContext
        }

        if (cloud != null && deltaEvents.isNotEmpty()) {
            val deltaIds = deltaEvents.map { it.trackId }.distinct().take(500)
            val deltaCached = if (deltaIds.isNotEmpty()) dao.getTracksByIds(deltaIds).map { it.toDomain() } else emptyList()
            val deltaLookup = deltaCached.associate { it.id to it.artistRefs }
            val delta = ListeningStatsCalculator.compute(
                localEvents = deltaEvents,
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
            .filter { it > 0L && known[it].isNullOrBlank() && attemptedAvatarHydrationIds.add(it) }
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

    fun hasToken(): Boolean = tokenStore.hasStoredToken()

    suspend fun authenticateWithToken(token: String): AccountInfo {
        tokenStore.saveToken(token)
        return try {
            val account = api.getAccountStatus()
            prefs.setAccountInfo(account)
            syncLibrary()
            account
        } catch (t: Throwable) {
            tokenStore.clearToken()
            prefs.setAccountInfo(null)
            throw t
        }
    }

    suspend fun logout() {
        sessionEpoch.incrementAndGet()
        playlistAutoSyncJob?.cancel()
        playlistAutoSyncJob = null
        repoScope.coroutineContext.cancelChildren()
        tokenStore.clearToken()
        tokenStore.clearStatsSession()
        runCatching { onClearOAuthSession() }
        prefs.setAccountInfo(null)
        _likedTrackIds.value = emptySet()
        _likedArtistIds.value = emptySet()
        _dislikedArtistIds.value = emptySet()
        _wavePresets.value = emptyList()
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
        lastSummaryFetchMs = 0L
        countedPlayIdsInCloud.clear()
        pendingCloudSummaryEvents.clear()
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
        if (scanned.isNotEmpty() && prefs.settings.value.accountInfo?.uid != null) {
            val epoch = sessionEpoch.get()
            repoScope.launch {
                val hasLocalPlaylists = runCatching {
                    dao.observeCrates().first().any { it.type == CrateType.LOCAL_PLAYLIST.name }
                }.getOrDefault(false)
                if (hasLocalPlaylists) {
                    launchExistingPlaylistsAutoSync(epoch)
                }
            }
        }
        scanned
    }

    private fun launchExistingPlaylistsAutoSync(epoch: Int) {
        if (playlistAutoSyncEpoch == epoch && playlistAutoSyncJob?.isActive == true) {
            return
        }
        if (playlistAutoSyncEpoch != epoch) {
            playlistAutoSyncJob?.cancel()
            lastPlaylistPreloadMs = 0L
        }
        playlistAutoSyncEpoch = epoch
        playlistAutoSyncJob = repoScope.launch {
            playlistAutoSyncMutex.withLock {
                if (sessionEpoch.get() != epoch) return@withLock
                val uid = prefs.settings.value.accountInfo?.uid ?: return@withLock
                val initialCrates = runCatching { dao.observeCrates().first().map { it.toDomain() } }.getOrDefault(emptyList())
                val localPlaylists = initialCrates.filter { it.type == CrateType.LOCAL_PLAYLIST }
                val ownUserPlaylists = initialCrates.filter {
                    it.type == CrateType.USER_PLAYLIST && (it.ownerUid == null || it.ownerUid == uid) && it.kind != null
                }

                // Collect cached tracks for local playlists & check if any local_* track needs URI hydration
                val localTracksByCrateId = HashMap<String, List<Track>>()
                var needsDeviceScan = false
                for (pl in localPlaylists) {
                    val cached = runCatching { dao.getTracksForCrate(pl.id).map { it.toDomain() } }.getOrDefault(emptyList())
                    localTracksByCrateId[pl.id] = cached
                    if (cached.any { it.id.startsWith("local_") && it.localUri.isNullOrBlank() }) {
                        needsDeviceScan = true
                    }
                }
                val userPlaylistsWithLocalTracks = ArrayList<Pair<Crate, List<Track>>>()
                for (pl in ownUserPlaylists) {
                    val cached = runCatching { dao.getTracksForCrate(pl.id).map { it.toDomain() } }.getOrDefault(emptyList())
                    if (cached.any { it.id.startsWith("local_") }) {
                        userPlaylistsWithLocalTracks += pl to cached
                        if (cached.any { it.id.startsWith("local_") && it.localUri.isNullOrBlank() }) {
                            needsDeviceScan = true
                        }
                    }
                }
                if (needsDeviceScan && _localDeviceTracks.value.isEmpty()) {
                    runCatching {
                        val scanned = localAudioProvider.scanDeviceAudio()
                        localTrackIndex = LocalAudioScanner.buildIndex(scanned)
                        _localDeviceTracks.value = scanned
                    }
                }
                val scannedById = _localDeviceTracks.value.associateBy { it.id }

                fun hydrateLocalTrack(t: Track): Track {
                    if (!t.id.startsWith("local_") || !t.localUri.isNullOrBlank()) return t
                    val match = scannedById[t.id] ?: return t
                    return t.copy(localUri = match.localUri, coverUri = t.coverUri ?: match.coverUri)
                }

                // Phase A1: Migrate pre-existing LOCAL_PLAYLIST crates to unified USER_PLAYLIST crates
                for (localCrate in localPlaylists) {
                    if (sessionEpoch.get() != epoch) return@withLock
                    val rawTracks = localTracksByCrateId[localCrate.id].orEmpty().map(::hydrateLocalTrack)
                    val migratedTracks = ArrayList<Track>(rawTracks.size)
                    var uploadFailed = false
                    for (t in rawTracks) {
                        if (sessionEpoch.get() != epoch) return@withLock
                        if (t.id.startsWith("local_")) {
                            val uploaded = runCatching { uploadDeviceTrackToServer(t) }.getOrNull()
                            if (uploaded == null) {
                                uploadFailed = true
                                break
                            }
                            migratedTracks += uploaded
                        } else {
                            migratedTracks += t
                        }
                    }
                    if (uploadFailed) continue

                    runCatching {
                        var created = api.createPlaylist(uid, localCrate.title)
                        val oldCustomCover = prefs.getCustomPlaylistCovers()[localCrate.id]
                        if (!oldCustomCover.isNullOrBlank()) {
                            prefs.setCustomPlaylistCover(created.id, oldCustomCover)
                        }
                        val ymEntries = migratedTracks.filterNot { it.id.startsWith("up_") }
                        // Insert in reverse at index 0 to preserve original playlist ordering.
                        var rev = created.revision
                        for (t in ymEntries.asReversed()) {
                            if (sessionEpoch.get() != epoch) return@runCatching
                            created = api.insertTrackToPlaylist(
                                uid = uid,
                                kind = created.kind ?: break,
                                revision = rev,
                                trackId = t.id,
                                albumId = t.albumId,
                                at = 0,
                            ).copy(id = created.id)
                            rev = created.revision
                        }
                        val serverKey = playlistServerKey(created)
                        val upEntries = migratedTracks.mapIndexedNotNull { idx, t ->
                            if (t.id.startsWith("up_")) idx to t else null
                        }
                        if (upEntries.isNotEmpty() && serverKey != null) {
                            for ((idx, t) in upEntries) {
                                if (sessionEpoch.get() != epoch) return@runCatching
                                withStatsJwt { jwt, _ ->
                                    statsApi.attachPlaylistUploadedTrack(jwt, serverKey, t.id, position = idx)
                                } ?: error("Sign in required to attach uploaded tracks")
                            }
                            val positions = upEntries.map { (idx, t) -> PlaylistTrackPositionDto(t.id, idx) }
                            runCatching {
                                withStatsJwt { jwt, _ ->
                                    statsApi.reorderPlaylistUploadedTracks(jwt, serverKey, positions)
                                }
                            }
                        }
                        val finalCrate = applyCustomPlaylistCover(
                            created.copy(
                                trackCount = migratedTracks.size,
                                coverUri = created.coverUri ?: localCrate.coverUri ?: migratedTracks.firstOrNull()?.coverUri,
                            ),
                        )
                        dao.replaceCrateTracks(created.id, migratedTracks.map { it.toEntity() })
                        upsertCratePreservingOrder(finalCrate, defaultSortOrder = 20)
                        prefs.clearCustomPlaylistCover(localCrate.id)
                        dao.deleteCrateAndRefs(localCrate.id)
                    }
                }

                // Phase A2: Upload any lingering local_* tracks inside own USER_PLAYLIST crates
                for ((pl, rawTracks) in userPlaylistsWithLocalTracks) {
                    if (sessionEpoch.get() != epoch) return@withLock
                    val serverKey = playlistServerKey(pl) ?: continue
                    var changed = false
                    val updatedTracks = rawTracks.mapIndexed { idx, raw ->
                        val t = hydrateLocalTrack(raw)
                        if (!t.id.startsWith("local_")) return@mapIndexed t
                        val uploaded = runCatching { uploadDeviceTrackToServer(t) }.getOrNull() ?: return@mapIndexed t
                        val attached = runCatching {
                            withStatsJwt { jwt, _ ->
                                statsApi.attachPlaylistUploadedTrack(jwt, serverKey, uploaded.id, position = idx)
                            }
                        }.getOrNull() != null
                        if (attached) {
                            changed = true
                            uploaded
                        } else {
                            t
                        }
                    }
                    if (changed) {
                        dao.replaceCrateTracks(pl.id, updatedTracks.map { it.toEntity() })
                    }
                }

                // Phase B: Auto-preload tracks for existing USER_PLAYLIST crates whose cache is empty or count changed
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastPlaylistPreloadMs >= 5 * 60_000L) {
                    lastPlaylistPreloadMs = nowMs
                    val userPlaylists = runCatching {
                        dao.observeCrates().first().map { it.toDomain() }
                            .filter { it.type == CrateType.USER_PLAYLIST }
                            .take(50)
                    }.getOrDefault(emptyList())
                    for (pl in userPlaylists) {
                        if (sessionEpoch.get() != epoch) return@withLock
                        val cachedCount = runCatching { dao.getCrateTrackCount(pl.id) }.getOrDefault(0)
                        if (pl.trackCount > 0 && cachedCount == pl.trackCount) continue
                        runCatching { loadCrateTracks(pl) }
                    }
                }
            }
        }
    }

    suspend fun syncLibrary(): AccountInfo = withContext(Dispatchers.IO) {
        initJob?.join()
        val epoch = sessionEpoch.get()
        coroutineScope {
        val account = api.getAccountStatus()
        prefs.setAccountInfo(account)

        val likedItemsDeferred = async { runCatching { api.getLikedTrackShortItems(account.uid) }.getOrNull() }
        val dislikedIdsDeferred = async { runCatching { api.getDislikedTrackIds(account.uid) }.getOrNull() }
        val historyDeferred = async { runCatching { api.getListeningHistoryDetailed(50) }.getOrNull() }
        val userPlaylistsDeferred = async { runCatching { api.getUserPlaylists(account.uid) }.getOrNull() }
        val likedPlaylistsDeferred = async { runCatching { api.getLikedPlaylists(account.uid) }.getOrNull() }
        val smartPlaylistsDeferred = async { runCatching { api.getSmartPlaylists() }.getOrNull() }
        val likedAlbumsDeferred = async { runCatching { api.getLikedAlbums(account.uid) }.getOrNull() }
        val likedArtistsDeferred = async { runCatching { api.getLikedArtists(account.uid) }.getOrNull() }
        val dislikedArtistsDeferred = async { runCatching { api.getDislikedArtistIds(account.uid) }.getOrNull() }
        val wavePresetsDeferred = async {
            if (!prefs.settings.value.cloudStatsEnabled) null
            else withStatsJwt { jwt, _ -> statsApi.getWavePresets(jwt).presets.map { it.toDomain() } }
        }

        val existingCrates = runCatching { dao.observeCrates().first().map { it.toDomain() } }.getOrDefault(emptyList())
        val likedItems = likedItemsDeferred.await()
        val likedShortIds = likedItems?.map { short ->
            if (!short.albumId.isNullOrBlank()) "${short.id}:${short.albumId}" else short.id
        }
        val playCountById = likedItems?.associate { it.id to it.playCount } ?: lastLikesPlayCounts
        val dislikedIdsResult = dislikedIdsDeferred.await()
        val dislikedIds = dislikedIdsResult ?: emptySet()
        val hiddenHistoryIds = prefs.getHiddenHistoryTrackIds()
        val historyTriple = historyDeferred.await()
        val historyTracks = historyTriple?.first.orEmpty().filterNot { it.id in hiddenHistoryIds }
        val historyCounts = historyTriple?.second.orEmpty().filterKeys { it !in hiddenHistoryIds }
        val historyDated = historyTriple?.third.orEmpty().filterNot { it.trackId in hiddenHistoryIds }
        val ownPlaylists = userPlaylistsDeferred.await()
        val likedPlaylists = likedPlaylistsDeferred.await()
        val userPlaylists = if (ownPlaylists != null || likedPlaylists != null) {
            val cachedUser = existingCrates.filter { it.type == CrateType.USER_PLAYLIST }
            val resolvedOwn = ownPlaylists ?: cachedUser.filter { it.ownerUid == account.uid }
            val resolvedLiked = likedPlaylists ?: cachedUser.filter { it.ownerUid != account.uid }
            (resolvedOwn + resolvedLiked).distinctBy { it.id }.map(::applyCustomPlaylistCover)
        } else {
            existingCrates.filter { it.type == CrateType.USER_PLAYLIST }
        }
        val smartPlaylists = smartPlaylistsDeferred.await()
            ?: existingCrates.filter { it.type == CrateType.SMART_PLAYLIST }
        val likedAlbums = likedAlbumsDeferred.await()
            ?: existingCrates.filter { it.type == CrateType.ALBUM }
        val likedArtists = likedArtistsDeferred.await()
            ?: existingCrates.filter { it.type == CrateType.ARTIST }
        _likedArtistIds.value = likedArtists.mapNotNull { it.ownerUid }.toSet()
        dislikedArtistsDeferred.await()?.let { _dislikedArtistIds.value = it }
        val localPresets = prefs.getWavePresets(account.uid)
        val cloudPresets = wavePresetsDeferred.await()
        val mergedPresets = if (cloudPresets != null) {
            mergeWavePresetsAndPushLocalOnly(account.uid, localPresets, cloudPresets)
        } else {
            localPresets
        }
        _wavePresets.value = mergedPresets
        prefs.saveWavePresets(account.uid, mergedPresets)
        val likedArtistAvatars = likedArtists.mapNotNull { art ->
            val aid = art.ownerUid
            val cov = art.coverUri?.takeIf { it.isNotBlank() }
            if (aid != null && cov != null) aid to cov else null
        }.toMap()
        val likedArtistNames = likedArtists.mapNotNull { art ->
            val aid = art.ownerUid
            if (aid != null && art.title.isNotBlank()) aid to art.title else null
        }.toMap()

        val verifiedAvatars = prefs.getCachedArtistAvatars(account.uid) + likedArtistAvatars
        if (verifiedAvatars.isNotEmpty()) {
            lastArtistAvatars = verifiedAvatars
            prefs.saveCachedArtistAvatars(account.uid, verifiedAvatars)
        }

        val likedNumericIds = if (likedShortIds != null) {
            likedShortIds.map { it.substringBefore(":") }.toSet().also {
                _likedTrackIds.value = it
                _hasSyncedLikes.value = true
            }
        } else {
            _likedTrackIds.value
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

        val existingLikesCrate = existingCrates.firstOrNull { it.id == LIKES_CRATE_ID }
        val resolvedLikesCount = likedShortIds?.size ?: existingLikesCrate?.trackCount ?: _likedTrackIds.value.size
        val myWaveCrate = Crate(
            id = MY_WAVE_CRATE_ID,
            type = CrateType.MY_WAVE,
            title = "Моя волна",
            subtitle = "",
            seeds = listOf("user:onyourwave"),
        )
        val likesCrate = Crate(
            id = LIKES_CRATE_ID,
            type = CrateType.LIKES,
            title = "Мне нравится",
            subtitle = com.platter.music.ui.theme.formatTrackCount(resolvedLikesCount),
            trackCount = resolvedLikesCount,
            ownerUid = account.uid,
        )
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
            add(likesCrate)
            add(historyCrate)
            add(offlineCrate)
            addAll(smartPlaylists)
            addAll(userPlaylists)
            addAll(likedAlbums)
            addAll(likedArtists)
        }.mapIndexed { idx, crate -> crate.toEntity(sortOrder = idx) }

        dao.replaceSyncedCrates(allCrates)

        if (mergedHistory.isNotEmpty()) {
            dao.replaceCrateTracks(
                HISTORY_CRATE_ID,
                mergedHistory.map { t ->
                    t.copy(
                        isLiked = likedNumericIds.contains(t.id),
                        isDisliked = dislikedIds.contains(t.id),
                    ).toEntity()
                },
            )
        } else if (historyTriple != null) {
            dao.clearCrateRefs(HISTORY_CRATE_ID)
        }

        // Hydrate initial liked tracks so the Likes list works right away offline too.
        if (sessionEpoch.get() != epoch) return@coroutineScope account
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
                    if (dao.getCrateTrackCount(LIKES_CRATE_ID) <= 100) {
                        dao.replaceCrateTracks(LIKES_CRATE_ID, tracks.map { it.toEntity() })
                    } else {
                        dao.upsertTracksPreservingFlags(tracks.map { it.toEntity() })
                    }
                }
            } else {
                dao.replaceCrateTracks(LIKES_CRATE_ID, emptyList())
            }
        }
        dao.syncLikedAndDislikedFlags(
            likedIds = if (likedShortIds != null) likedNumericIds else null,
            dislikedIds = dislikedIdsResult,
        )
        runCatching {
            dao.pruneOldSyncedPlayEvents(System.currentTimeMillis() - 400L * 24L * 60L * 60L * 1000L)
            dao.trimUncachedLyrics(200)
        }

        launchExistingPlaylistsAutoSync(epoch)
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
            CrateType.LOCAL_PLAYLIST -> {
                val missingLocalUri = cached.any { it.id.startsWith("local_") && it.localUri.isNullOrBlank() }
                val scannedById = if (missingLocalUri) {
                    val scanned = _localDeviceTracks.value.ifEmpty {
                        runCatching { refreshLocalDeviceTracks() }.getOrDefault(emptyList())
                    }
                    scanned.associateBy { it.id }
                } else {
                    emptyMap()
                }
                val hydrated = cached.map { t ->
                    if (t.id.startsWith("local_") && t.localUri.isNullOrBlank()) {
                        scannedById[t.id]?.let { s ->
                            t.copy(localUri = s.localUri, coverUri = t.coverUri ?: s.coverUri)
                        } ?: t
                    } else {
                        t
                    }
                }
                if (missingLocalUri && hydrated.isNotEmpty()) {
                    dao.upsertTracksPreservingFlags(hydrated.map { it.toEntity() })
                }
                crate.copy(trackCount = hydrated.size) to decorate(enrichPopularFlags(hydrated, cachedPopularIds))
            }
            CrateType.HISTORY -> {
                val hiddenHistoryIds = prefs.getHiddenHistoryTrackIds()
                val refreshed = runCatching { api.getListeningHistoryDetailed(50) }.getOrNull()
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
                val uid = prefs.settings.value.accountInfo?.uid ?: crate.ownerUid
                val refreshed = if (uid != null) {
                    runCatching {
                        val items = api.getLikedTrackShortItems(uid)
                        val ids = items.map { short ->
                            if (!short.albumId.isNullOrBlank()) "${short.id}:${short.albumId}" else short.id
                        }
                        val counts = items.associate { it.id to it.playCount }
                        _likedTrackIds.value = items.mapTo(HashSet()) { it.id }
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
            CrateType.USER_PLAYLIST, CrateType.SMART_PLAYLIST -> {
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
                        decorated
                    }
                    val serverKey = playlistServerKey(mergedCrate)
                    val uploadedEntries = if (crate.type == CrateType.USER_PLAYLIST && serverKey != null) {
                        runCatching {
                            withStatsJwt { jwt, _ ->
                                statsApi.getPlaylistUploadedTracks(jwt, serverKey).items.map { item ->
                                    item.position to item.track.toDomain(statsApi.baseServerUrl())
                                }
                            }
                        }.getOrNull().orEmpty()
                    } else {
                        emptyList()
                    }
                    val mergedTracks = if (uploadedEntries.isNotEmpty()) {
                        val hydratedUp = uploadedEntries.map { (pos, t) ->
                            val cachedLocal = dao.getTrackById(t.id)?.localUri
                            pos to t.copy(
                                isLiked = likedIds.contains(t.id),
                                isDisliked = dislikedIds.contains(t.id),
                                localUri = cachedLocal,
                            )
                        }
                        decorate(mergePlaylistTracksWithUploaded(safeTracks, hydratedUp))
                    } else {
                        safeTracks
                    }
                    val finalCrate = mergedCrate.copy(trackCount = mergedTracks.size)
                    if (!isExternalFriendPlaylist) {
                        upsertCratePreservingOrder(finalCrate, defaultSortOrder = 20)
                        dao.replaceCrateTracks(crate.id, mergedTracks.map { it.toEntity() })
                    }
                    finalCrate to mergedTracks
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
                    runCatching { api.getArtistTracks(artistId) }.getOrNull()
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
        if (track.id.startsWith("up_")) {
            return@withContext likeMutex.withLock {
                val currentlyLiked = _likedTrackIds.value.contains(track.id)
                val targetLiked = !currentlyLiked
                _likedTrackIds.update { if (targetLiked) it + track.id else it - track.id }
                if (!dao.trackExists(track.id)) {
                    dao.upsertTracks(
                        listOf(track.copy(isLiked = targetLiked, isDisliked = if (targetLiked) false else track.isDisliked).toEntity()),
                    )
                } else {
                    dao.updateLikeState(track.id, targetLiked)
                    if (targetLiked) dao.updateDislikeState(track.id, false)
                }
                track.copy(isLiked = targetLiked, isDisliked = if (targetLiked) false else track.isDisliked)
            }
        }
        likeMutex.withLock {
            val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
            val currentlyLiked = _likedTrackIds.value.contains(track.id)
            val targetLiked = !currentlyLiked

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
                val currentLikeIds = dao.getTrackIdsForCrate(LIKES_CRATE_ID).toMutableList()
                if (targetLiked) {
                    if (track.id !in currentLikeIds) {
                        currentLikeIds.add(0, track.id)
                    }
                } else {
                    currentLikeIds.removeAll { it == track.id }
                }
                dao.replaceCrateRefsOnly(LIKES_CRATE_ID, currentLikeIds)
                track.copy(isLiked = targetLiked, isDisliked = if (targetLiked) false else track.isDisliked)
            } catch (t: Throwable) {
                _likedTrackIds.update { if (currentlyLiked) it + track.id else it - track.id }
                dao.updateLikeState(track.id, currentlyLiked)
                dao.updateDislikeState(track.id, track.isDisliked)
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
        if (track.id.startsWith("up_")) {
            return@withContext likeMutex.withLock {
                val currentDisliked = dao.getTrackById(track.id)?.isDisliked ?: track.isDisliked
                val targetDisliked = !currentDisliked
                val wasLiked = _likedTrackIds.value.contains(track.id)
                dao.insertTracksIgnore(listOf(track.toEntity()))
                dao.updateDislikeState(track.id, targetDisliked)
                if (targetDisliked && wasLiked) {
                    _likedTrackIds.update { it - track.id }
                    dao.updateLikeState(track.id, false)
                }
                track.copy(isDisliked = targetDisliked, isLiked = if (targetDisliked) false else wasLiked)
            }
        }
        likeMutex.withLock {
            val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
            val currentDisliked = dao.getTrackById(track.id)?.isDisliked ?: track.isDisliked
            val targetDisliked = !currentDisliked
            val wasLiked = _likedTrackIds.value.contains(track.id)
            dao.insertTracksIgnore(listOf(track.toEntity()))
            dao.updateDislikeState(track.id, targetDisliked)
            try {
                if (targetDisliked) {
                    api.dislikeTrack(uid, track.compositeId)
                    if (wasLiked) {
                        api.unlikeTrack(uid, track.id)
                        _likedTrackIds.update { it - track.id }
                        dao.updateLikeState(track.id, false)
                        val currentLikeIds = dao.getTrackIdsForCrate(LIKES_CRATE_ID).toMutableList()
                        if (currentLikeIds.removeAll { it == track.id }) {
                            dao.replaceCrateRefsOnly(LIKES_CRATE_ID, currentLikeIds)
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
            pendingCloudSummaryEvents[resolvedPlayId] = playEvent
            onTrackListened?.invoke(track.id)
            recomputePersonalTop()
        }
        repoScope.launch {
            val flushed = flushUnsyncedEventsToCloud()
            if (flushed) {
                val tzId = ZoneId.systemDefault().id
                val coveredIds = pendingCloudSummaryEvents.keys.toSet()
                val summary = withStatsJwt { jwt, _ -> statsApi.getSummary(jwt, tzId) }
                if (summary != null) {
                    storeCloudSummary(summary, coveredIds)
                    recomputePersonalTop()
                }
            }
        }
    }

    suspend fun updatePlayEventListenedMs(playId: String, listenedMs: Long): Unit = withContext(Dispatchers.IO) {
        if (playId.isBlank() || listenedMs <= 0L) return@withContext
        runCatching { dao.updatePlayEventListenedMs(playId, listenedMs) }
        repoScope.launch {
            flushUnsyncedEventsToCloud()
        }
    }

    suspend fun removeFromHistory(trackId: String): Unit = withContext(Dispatchers.IO) {
        runCatching {
            prefs.hideHistoryTrack(trackId)
            pendingCloudSummaryEvents.entries.removeIf { it.value.trackId == trackId }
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
        lastSummaryFetchMs = 0L
        countedPlayIdsInCloud.clear()
        pendingCloudSummaryEvents.clear()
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
        val upIds = ids.map { it.substringBefore(":") }.filter { it.startsWith("up_") }.distinct()
        val ymIds = ids.filterNot { it.substringBefore(":").startsWith("up_") || it.startsWith("local_") }
        val ymFetched = if (ymIds.isNotEmpty()) {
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
        val upFetched = if (upIds.isNotEmpty()) {
            runCatching {
                withStatsJwt { jwt, _ ->
                    statsApi.getUploadedTracksBatch(jwt, upIds).tracks.map { dto ->
                        val domain = dto.toDomain(statsApi.baseServerUrl())
                        val cachedLocal = dao.getTrackById(domain.id)?.localUri
                        domain.copy(localUri = cachedLocal)
                    }
                }
            }.getOrNull().orEmpty()
        } else {
            emptyList()
        }
        if (upFetched.isEmpty()) return ymFetched
        if (ymFetched.isEmpty()) return upFetched
        val byId = (ymFetched + upFetched).associateBy { it.id }
        return ids.mapNotNull { byId[it.substringBefore(":")] }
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
        if (crate.type != CrateType.USER_PLAYLIST && crate.type != CrateType.LOCAL_PLAYLIST) return crate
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

    suspend fun createPlaylist(title: String): Crate = withContext(Dispatchers.IO) {
        val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
        val created = api.createPlaylist(uid, title)
        dao.upsertCrates(listOf(created.toEntity(sortOrder = 20)))
        created
    }

    suspend fun createLocalPlaylist(title: String): Crate = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifBlank { "Playlist" }
        val crate = Crate(
            id = "local_pl_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            type = CrateType.LOCAL_PLAYLIST,
            title = cleanTitle,
            subtitle = "",
            coverUri = null,
            trackCount = 0,
            ownerUid = null,
            kind = null,
            revision = 1,
        )
        dao.upsertCrates(listOf(crate.toEntity(sortOrder = 15)))
        crate
    }

    suspend fun renamePlaylist(crate: Crate, newTitle: String): Crate = withContext(Dispatchers.IO) {
        if (crate.type == CrateType.LOCAL_PLAYLIST) {
            val renamed = crate.copy(title = newTitle.trim().ifBlank { crate.title })
            upsertCratePreservingOrder(renamed, defaultSortOrder = 15)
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
        if (crate.type == CrateType.LOCAL_PLAYLIST) {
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
        val cachedIds = dao.getTrackIdsForCrate(crate.id)
        if (cachedIds.isNotEmpty()) {
            cachedIds.distinct().take(limit)
        } else if (crate.type == CrateType.LIKES) {
            _likedTrackIds.value.toList().take(limit)
        } else {
            emptyList()
        }
    }

    suspend fun isTrackInPlaylist(playlist: Crate, trackId: String): Boolean = withContext(Dispatchers.IO) {
        val cached = dao.getTrackIdsForCrate(playlist.id)
        if (cached.isNotEmpty()) {
            return@withContext cached.contains(trackId)
        }
        val fetched = runCatching { loadCrateTracks(playlist).second }.getOrDefault(emptyList())
        fetched.any { it.id == trackId }
    }

    private fun playlistServerKey(crate: Crate): String? = when {
        crate.ownerUid != null && crate.kind != null -> "ym:${crate.ownerUid}:${crate.kind}"
        crate.type == CrateType.LOCAL_PLAYLIST -> "pl:${crate.id}"
        else -> null
    }

    private fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun readOptionalCoverBytes(coverUri: String?): ByteArray? {
        val uri = coverUri?.takeIf { it.isNotBlank() } ?: return null
        val maxCoverBytes = 1_200_000L
        if (uri.startsWith("file://")) {
            val f = File(uri.removePrefix("file://"))
            return if (f.isFile && f.length() in 1..maxCoverBytes) runCatching { f.readBytes() }.getOrNull() else null
        }
        if (uri.startsWith("content://")) {
            val tmp = File(paths.cacheDir, "media_cov_${System.nanoTime()}.bin")
            return try {
                if (copyLocalAudioToTempFile(uri, tmp, maxCoverBytes) && tmp.length() in 1..maxCoverBytes) {
                    tmp.readBytes()
                } else {
                    null
                }
            } finally {
                runCatching { tmp.delete() }
            }
        }
        return null
    }

    suspend fun uploadDeviceTrackToServer(track: Track): Track = withContext(Dispatchers.IO) {
        if (!track.id.startsWith("local_")) return@withContext track
        val uri = track.localUri?.takeIf { it.isNotBlank() }
            ?: error("Local audio file URI is unavailable")
        val maxBytes = 35L * 1024L * 1024L
        var tempFile: File? = null
        try {
            val audioFile: File = if (uri.startsWith("content://")) {
                val tmp = File(paths.cacheDir, "media_up_${System.nanoTime()}.bin")
                tempFile = tmp
                if (!copyLocalAudioToTempFile(uri, tmp, maxBytes)) {
                    error("Unable to read local audio (or exceeds 35 MB)")
                }
                tmp
            } else {
                val f = File(uri.removePrefix("file://"))
                if (!f.isFile || f.length() > maxBytes) error("Local audio missing or exceeds 35 MB")
                f
            }
            val totalBytes = audioFile.length()
            if (totalBytes < 16L || totalBytes > maxBytes) {
                error("Invalid audio size for upload")
            }
            val sha = computeFileSha256(audioFile)
            val chunkSize = 1_250_000
            val totalChunks = ((totalBytes + chunkSize - 1) / chunkSize).toInt().coerceIn(1, 32)
            val initResp = withStatsJwt { jwt, _ ->
                statsApi.initMediaUpload(
                    jwt,
                    MediaUploadInitRequestDto(
                        sha256 = sha,
                        title = track.title.ifBlank { "Track" }.take(200),
                        artists = track.artists.ifBlank { "Unknown Artist" }.take(200),
                        albumTitle = track.albumTitle?.take(200),
                        durationMs = track.durationMs.coerceIn(0L, 3_600_000L),
                        totalChunks = totalChunks,
                        totalBytes = totalBytes,
                    ),
                )
            } ?: error("Sign in to upload tracks to playlists")

            val uploadedDto = if (initResp.status == "already_exists" && initResp.track != null) {
                initResp.track
            } else {
                val uploadId = initResp.uploadId.ifBlank { error("Upload initialization failed") }
                audioFile.inputStream().use { input ->
                    val buf = ByteArray(chunkSize)
                    for (idx in 0 until totalChunks) {
                        var filled = 0
                        while (filled < chunkSize) {
                            val n = input.read(buf, filled, chunkSize - filled)
                            if (n < 0) break
                            filled += n
                        }
                        if (filled <= 0) break
                        val chunk = if (filled == buf.size) buf else buf.copyOf(filled)
                        withStatsJwt { jwt, _ -> statsApi.uploadMediaChunk(jwt, uploadId, idx, chunk) }
                            ?: error("Session expired during upload")
                    }
                }
                val coverBytes = readOptionalCoverBytes(track.coverUri)
                if (coverBytes != null) {
                    runCatching {
                        withStatsJwt { jwt, _ -> statsApi.uploadMediaCover(jwt, uploadId, coverBytes) }
                    }
                }
                withStatsJwt { jwt, _ -> statsApi.commitMediaUpload(jwt, uploadId) }
                    ?: error("Session expired while finalizing upload")
            }
            val canonical = uploadedDto.toDomain(statsApi.baseServerUrl()).copy(
                localUri = track.localUri,
                isLiked = _likedTrackIds.value.contains(uploadedDto.trackId),
            )
            dao.upsertTracksPreservingFlags(listOf(canonical.toEntity()))
            canonical
        } finally {
            tempFile?.let { runCatching { it.delete() } }
        }
    }

    suspend fun resolveUploadedTrackStreamSource(trackId: String): StreamSource? = withContext(Dispatchers.IO) {
        if (!trackId.startsWith("up_")) return@withContext null
        val dto = withStatsJwt { jwt, _ -> statsApi.getUploadedTrackStreamUrl(jwt, trackId) } ?: return@withContext null
        StreamSource(
            url = statsApi.resolveMediaUrl(dto.url),
            codec = dto.codec.ifBlank { "mp3" },
            bitrate = 0,
            quality = "uploaded",
            isOffline = false,
        )
    }

    suspend fun addTrackToPlaylist(crate: Crate, track: Track): Crate = withContext(Dispatchers.IO) {
        val effectiveTrack = if (track.id.startsWith("local_")) {
            uploadDeviceTrackToServer(track)
        } else {
            track
        }
        playlistMutationMutex.withLock {
            if (crate.type == CrateType.LOCAL_PLAYLIST) {
                val existing = dao.getTracksForCrate(crate.id)
                val nextTracks = if (existing.any { it.id == effectiveTrack.id }) {
                    existing
                } else {
                    listOf(effectiveTrack.toEntity()) + existing
                }
                dao.replaceCrateTracks(crate.id, nextTracks)
                val updated = crate.copy(
                    trackCount = nextTracks.size,
                    coverUri = crate.coverUri ?: effectiveTrack.coverUri,
                    revision = crate.revision + 1,
                )
                upsertCratePreservingOrder(updated, defaultSortOrder = 15)
                return@withLock updated
            }
            val uid = crate.ownerUid ?: prefs.settings.value.accountInfo?.uid ?: error("No UID")
            val kind = crate.kind ?: error("Not a playlist")
            val dedupKey = "${crate.id}:${effectiveTrack.id}"
            val nowNs = System.nanoTime()
            if (dedupKey == lastPlaylistAddKey && (nowNs - lastPlaylistAddMonoNs) < 4_000_000_000L) {
                return@withLock crate
            }
            val serverKey = playlistServerKey(crate)
            if (effectiveTrack.id.startsWith("up_")) {
                if (serverKey == null) error("Playlist key unavailable")
                withStatsJwt { jwt, _ ->
                    statsApi.attachPlaylistUploadedTrack(jwt, serverKey, effectiveTrack.id, position = 0)
                } ?: error("Sign in to add uploaded tracks to playlists")
                val existing = dao.getTracksForCrate(crate.id)
                val nextTracks = listOf(effectiveTrack.toEntity()) + existing.filterNot { it.id == effectiveTrack.id }
                dao.replaceCrateTracks(crate.id, nextTracks)
                val updated = applyCustomPlaylistCover(
                    crate.copy(
                        trackCount = nextTracks.size,
                        coverUri = crate.coverUri ?: effectiveTrack.coverUri,
                        revision = crate.revision + 1,
                    ),
                )
                lastPlaylistAddKey = dedupKey
                lastPlaylistAddMonoNs = System.nanoTime()
                upsertCratePreservingOrder(updated, defaultSortOrder = 20)
                return@withLock updated
            }
            val rev = if (crate.revision > 0) {
                crate.revision
            } else {
                runCatching { api.getPlaylistTracks(uid, kind).first.revision }.getOrDefault(crate.revision)
            }
            val updatedYm = applyCustomPlaylistCover(
                api.insertTrackToPlaylist(
                    uid = uid,
                    kind = kind,
                    revision = rev,
                    trackId = effectiveTrack.id,
                    albumId = effectiveTrack.albumId,
                    at = 0,
                ).copy(id = crate.id),
            )
            lastPlaylistAddKey = dedupKey
            lastPlaylistAddMonoNs = System.nanoTime()
            val existing = dao.getTracksForCrate(crate.id)
            val nextTracks = if (existing.isNotEmpty()) {
                if (existing.firstOrNull()?.id == effectiveTrack.id) existing else listOf(effectiveTrack.toEntity()) + existing
            } else {
                dao.upsertTracksPreservingFlags(listOf(effectiveTrack.toEntity()))
                emptyList()
            }
            if (nextTracks.isNotEmpty()) {
                dao.replaceCrateTracks(crate.id, nextTracks)
                val upPositions = nextTracks.mapIndexedNotNull { idx, ent ->
                    if (ent.id.startsWith("up_")) PlaylistTrackPositionDto(ent.id, idx) else null
                }
                if (upPositions.isNotEmpty() && serverKey != null) {
                    runCatching {
                        withStatsJwt { jwt, _ ->
                            statsApi.reorderPlaylistUploadedTracks(jwt, serverKey, upPositions)
                        }
                    }
                }
            }
            val updated = updatedYm.copy(
                trackCount = if (nextTracks.isNotEmpty()) nextTracks.size else updatedYm.trackCount,
            )
            upsertCratePreservingOrder(updated, defaultSortOrder = 20)
            updated
        }
    }

    suspend fun removeTrackFromPlaylist(crate: Crate, index: Int): Crate = withContext(Dispatchers.IO) {
        if (crate.type == CrateType.LOCAL_PLAYLIST) {
            val existing = dao.getTracksForCrate(crate.id).toMutableList()
            if (index in existing.indices) {
                existing.removeAt(index)
                dao.replaceCrateTracks(crate.id, existing)
            }
            val updated = crate.copy(trackCount = existing.size, revision = crate.revision + 1)
            upsertCratePreservingOrder(updated, defaultSortOrder = 15)
            return@withContext updated
        }
        val uid = crate.ownerUid ?: prefs.settings.value.accountInfo?.uid ?: error("No UID")
        val kind = crate.kind ?: error("Not a playlist")
        val serverKey = playlistServerKey(crate)
        val existing = dao.getTracksForCrate(crate.id).toMutableList()
        val target = existing.getOrNull(index)
        if (target != null && target.id.startsWith("up_") && serverKey != null) {
            withStatsJwt { jwt, _ ->
                statsApi.detachPlaylistUploadedTrack(jwt, serverKey, target.id)
            } ?: error("Sign in to edit uploaded tracks")
            existing.removeAt(index)
            dao.replaceCrateTracks(crate.id, existing)
            val upPositions = existing.mapIndexedNotNull { idx, ent ->
                if (ent.id.startsWith("up_")) PlaylistTrackPositionDto(ent.id, idx) else null
            }
            if (upPositions.isNotEmpty()) {
                runCatching {
                    withStatsJwt { jwt, _ -> statsApi.reorderPlaylistUploadedTracks(jwt, serverKey, upPositions) }
                }
            }
            val updated = crate.copy(trackCount = existing.size, revision = crate.revision + 1)
            upsertCratePreservingOrder(updated, defaultSortOrder = 20)
            return@withContext updated
        }
        val ymIndex = if (existing.isNotEmpty()) {
            existing.take(index).count { !it.id.startsWith("up_") }
        } else {
            index
        }
        val updatedYm = applyCustomPlaylistCover(
            api.removeTrackFromPlaylist(
                uid = uid,
                kind = kind,
                revision = crate.revision,
                index = ymIndex,
            ).copy(id = crate.id),
        )
        if (index in existing.indices) {
            existing.removeAt(index)
            dao.replaceCrateTracks(crate.id, existing)
            val upPositions = existing.mapIndexedNotNull { idx, ent ->
                if (ent.id.startsWith("up_")) PlaylistTrackPositionDto(ent.id, idx) else null
            }
            if (upPositions.isNotEmpty() && serverKey != null) {
                runCatching {
                    withStatsJwt { jwt, _ -> statsApi.reorderPlaylistUploadedTracks(jwt, serverKey, upPositions) }
                }
            }
        }
        val updated = updatedYm.copy(trackCount = if (existing.isNotEmpty()) existing.size else updatedYm.trackCount)
        upsertCratePreservingOrder(updated, defaultSortOrder = 20)
        updated
    }

    suspend fun moveTrackInPlaylist(
        crate: Crate,
        track: Track,
        fromIndex: Int,
        toIndex: Int,
    ): Crate = withContext(Dispatchers.IO) {
        if (crate.type == CrateType.LOCAL_PLAYLIST) {
            val existing = dao.getTracksForCrate(crate.id).toMutableList()
            if (fromIndex in existing.indices && toIndex in existing.indices && fromIndex != toIndex) {
                val moved = existing.removeAt(fromIndex)
                existing.add(toIndex, moved)
                dao.replaceCrateTracks(crate.id, existing)
            }
            val updated = crate.copy(trackCount = existing.size, revision = crate.revision + 1)
            upsertCratePreservingOrder(updated, defaultSortOrder = 15)
            return@withContext updated
        }
        val uid = crate.ownerUid ?: prefs.settings.value.accountInfo?.uid ?: error("No UID")
        val kind = crate.kind ?: error("Not a playlist")
        val serverKey = playlistServerKey(crate)
        val existing = dao.getTracksForCrate(crate.id).toMutableList()
        if (fromIndex in existing.indices && toIndex in existing.indices && fromIndex != toIndex) {
            val ymFrom = existing.take(fromIndex).count { !it.id.startsWith("up_") }
            val moved = existing.removeAt(fromIndex)
            existing.add(toIndex, moved)
            val ymTo = existing.take(toIndex).count { !it.id.startsWith("up_") }
            var updated = crate
            if (!track.id.startsWith("up_") && ymFrom != ymTo) {
                updated = applyCustomPlaylistCover(
                    api.moveTrackInPlaylist(
                        uid = uid,
                        kind = kind,
                        revision = crate.revision,
                        trackId = track.id,
                        albumId = track.albumId,
                        fromIndex = ymFrom,
                        toIndex = ymTo,
                    ).copy(id = crate.id),
                )
            } else {
                updated = crate.copy(revision = crate.revision + 1)
            }
            dao.replaceCrateTracks(crate.id, existing)
            val upPositions = existing.mapIndexedNotNull { idx, ent ->
                if (ent.id.startsWith("up_")) PlaylistTrackPositionDto(ent.id, idx) else null
            }
            if (upPositions.isNotEmpty() && serverKey != null) {
                runCatching {
                    withStatsJwt { jwt, _ -> statsApi.reorderPlaylistUploadedTracks(jwt, serverKey, upPositions) }
                }
            }
            updated = updated.copy(trackCount = existing.size)
            upsertCratePreservingOrder(updated, defaultSortOrder = 20)
            return@withContext updated
        }
        crate
    }

    suspend fun updatePlaylistCover(crate: Crate, imageBytes: ByteArray): Crate = withContext(Dispatchers.IO) {
        val uid = crate.ownerUid ?: prefs.settings.value.accountInfo?.uid
        val kind = crate.kind
        val dir = File(paths.filesDir, "playlist_covers").apply { mkdirs() }
        val safeId = crate.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val outFile = File(dir, "${safeId}_${System.currentTimeMillis()}.jpg")
        outFile.writeBytes(imageBytes)
        deleteLocalCustomCoverFile(crate.id)

        val remote = if (uid != null && kind != null) {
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
        val sized = raw.replace("%%", "${size}x${size}")
        return if (sized.startsWith("http://") || sized.startsWith("https://")) sized else "https://$sized"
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

        if (!pushRemote || crate.type == CrateType.LOCAL_DEVICE || crate.type == CrateType.LOCAL_PLAYLIST) return@withContext
        val curTrack = queue[currentIndex]
        if (curTrack.id.startsWith("local_") || curTrack.id.startsWith("up_") || !curTrack.localUri.isNullOrBlank()) return@withContext

        val indexedWindow = windowQueue.withIndex()
            .filterNot { it.value.id.startsWith("local_") || it.value.id.startsWith("up_") || !it.value.localUri.isNullOrBlank() }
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

    suspend fun startWave(seeds: List<String>, queue: List<String> = emptyList()): RotorBatch = withContext(Dispatchers.IO) {
        val batch = api.startRotorSession(seeds, queue)
        batch.copy(tracks = enrichPopularFlags(batch.tracks))
    }

    suspend fun nextWaveTracks(sessionId: String, queue: List<String>): RotorBatch = withContext(Dispatchers.IO) {
        val batch = api.getRotorSessionTracks(sessionId, queue)
        batch.copy(tracks = enrichPopularFlags(batch.tracks))
    }

    suspend fun sendWaveFeedback(
        sessionId: String,
        type: String,
        trackCompositeId: String? = null,
        totalPlayedSeconds: Double? = null,
        batchId: String? = null,
    ) = api.sendRotorFeedback(sessionId, type, trackCompositeId, totalPlayedSeconds, batchId)

    suspend fun resolvePlayableSource(track: Track): StreamSource = withContext(Dispatchers.IO) {
        if (!track.localUri.isNullOrBlank()) {
            val uri = track.localUri
            val localReadable = uri.startsWith("content://") || File(uri.removePrefix("file://")).isFile
            if (localReadable) {
                return@withContext StreamSource(
                    url = uri,
                    codec = "local",
                    bitrate = 0,
                    quality = "local",
                    isOffline = true,
                )
            }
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
        if (track.id.startsWith("up_")) {
            return@withContext resolveUploadedTrackStreamSource(track.id)
                ?: error("Uploaded track stream unavailable")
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
        val domain = dao.getTrackById(trackId)?.toDomain()
        if (domain != null) {
            return@withContext fetchLyrics(domain)
        }
        val cachedEntity = dao.getTrackLyrics(trackId)
        val cached = cachedEntity?.let(offlineManager::decodeCachedLyrics)
        if (trackId.startsWith("local_")) return@withContext cached ?: LyricsResult.Unavailable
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
            else -> cached ?: LyricsResult.Unavailable
        }
    }

    private fun decodeVpsLyrics(dto: SharedLyricsResponseDto): Pair<LyricsResult, String>? {
        if (!dto.exists) return null
        val (kind, label, customId, cacheSource) = when (dto.origin ?: dto.source) {
            "personal" -> arrayOf<Any?>(LyricsSourceKind.PERSONAL, null, null, "personal")
            "custom" -> {
                val author = dto.authorHandle?.takeIf { it.isNotBlank() }?.let { "@$it" }
                    ?: dto.authorName?.takeIf { it.isNotBlank() }
                val cid = dto.customEntryId
                arrayOf<Any?>(LyricsSourceKind.CUSTOM, author, cid, "custom:${cid ?: 0}:${author.orEmpty()}")
            }
            "lrclib" -> arrayOf<Any?>(LyricsSourceKind.LRCLIB, "LRCLIB", null, "lrclib")
            "whisper" -> arrayOf<Any?>(LyricsSourceKind.AI, "AI", null, "whisper")
            else -> arrayOf<Any?>(LyricsSourceKind.OFFICIAL, null, null, dto.source ?: "yandex")
        }
        val k = kind as LyricsSourceKind
        val l = label as String?
        val cId = customId as Long?
        val cs = cacheSource as String
        val result = when {
            dto.isSynced && dto.lines.isNotEmpty() ->
                LyricsResult.Synced(
                    lines = dto.lines.map { LrcLine(it.timeMs, it.text) },
                    sourceKind = k,
                    sourceLabel = l,
                    customEntryId = cId,
                )
            dto.fullText.isNotBlank() ->
                LyricsResult.Plain(
                    text = dto.fullText,
                    sourceKind = k,
                    sourceLabel = l,
                    customEntryId = cId,
                )
            else -> return null
        }
        return result to cs
    }

    suspend fun fetchLyrics(track: Track): LyricsResult = withContext(Dispatchers.IO) {
        val trackId = track.id
        val cachedEntity = dao.getTrackLyrics(trackId)
        val cached = cachedEntity?.let(offlineManager::decodeCachedLyrics)
        val cachedSource = cachedEntity?.source.orEmpty()

        // Always consult VPS first for synced personal / selected custom lyrics override.
        val vpsResult = runCatching {
            withStatsJwt { jwt, _ -> statsApi.getSharedLyrics(jwt, trackId) }
        }.getOrNull()
        val vpsDecoded = vpsResult?.let(::decodeVpsLyrics)
        if (vpsDecoded != null && (vpsResult.origin == "personal" || vpsResult.origin == "custom")) {
            offlineManager.cacheTrackLyrics(trackId, vpsDecoded.first, source = vpsDecoded.second)
            return@withContext vpsDecoded.first
        }
        // Offline fallback preserves personal/custom cache.
        if (vpsResult == null && cached != null && (cachedSource == "personal" || cachedSource.startsWith("custom:"))) {
            return@withContext cached
        }

        if (trackId.startsWith("local_")) {
            if (cached != null && cachedSource == "lrclib") return@withContext cached
            val lrclib = runCatching { lrclibApi.getLyrics(track) }.getOrNull()
            if (lrclib is LyricsResult.Synced) {
                val res = lrclib.copy(sourceKind = LyricsSourceKind.LRCLIB, sourceLabel = "LRCLIB")
                offlineManager.cacheTrackLyrics(trackId, res, source = "lrclib")
                return@withContext res
            } else if (lrclib is LyricsResult.Plain) {
                val res = lrclib.copy(sourceKind = LyricsSourceKind.LRCLIB, sourceLabel = "LRCLIB")
                offlineManager.cacheTrackLyrics(trackId, res, source = "lrclib")
                return@withContext res
            }
            return@withContext cached ?: LyricsResult.Unavailable
        }

        val fcHasLyrics = fckCensor?.hasLyricsOverride(trackId) == true
        if (fcHasLyrics) {
            val fcRemote = runCatching { fckCensor?.fetchLyrics(trackId) }.getOrNull()
            if (fcRemote is LyricsResult.Synced || fcRemote is LyricsResult.Plain) {
                offlineManager.cacheTrackLyrics(trackId, fcRemote, source = "fckcensor")
                return@withContext fcRemote
            }
        }
        if (offlineManager.getLocalFileIfReady(trackId) != null && cached != null && (!fcHasLyrics || cachedSource == "fckcensor")) {
            return@withContext cached
        }
        if (cached != null && (cachedSource == "yandex" || cachedSource == "fckcensor" || cachedSource == "lrclib" || cachedSource == "whisper") && (!fcHasLyrics || cachedSource == "fckcensor")) {
            return@withContext cached
        }
        val negUntil = unavailableLyricsUntilMs[trackId] ?: 0L
        if (cached == null && negUntil > System.currentTimeMillis()) {
            return@withContext LyricsResult.Unavailable
        }
        val yandexRemote = if (trackId.startsWith("up_")) {
            null
        } else {
            runCatching { api.getTrackLyrics(trackId) }.getOrNull()
        }
        if (yandexRemote is LyricsResult.Synced || yandexRemote is LyricsResult.Plain) {
            unavailableLyricsUntilMs.remove(trackId)
            offlineManager.cacheTrackLyrics(trackId, yandexRemote, source = "yandex")
            return@withContext yandexRemote
        }

        if (vpsDecoded != null) {
            unavailableLyricsUntilMs.remove(trackId)
            offlineManager.cacheTrackLyrics(trackId, vpsDecoded.first, source = vpsDecoded.second)
            return@withContext vpsDecoded.first
        }

        val lrclib = runCatching { lrclibApi.getLyrics(track) }.getOrNull()
        when (lrclib) {
            is LyricsResult.Synced -> {
                unavailableLyricsUntilMs.remove(trackId)
                val res = lrclib.copy(sourceKind = LyricsSourceKind.LRCLIB, sourceLabel = "LRCLIB")
                offlineManager.cacheTrackLyrics(trackId, res, source = "lrclib")
                uploadSharedLrclibAsync(trackId, res)
                res
            }
            is LyricsResult.Plain -> {
                unavailableLyricsUntilMs.remove(trackId)
                val res = lrclib.copy(sourceKind = LyricsSourceKind.LRCLIB, sourceLabel = "LRCLIB")
                offlineManager.cacheTrackLyrics(trackId, res, source = "lrclib")
                uploadSharedLrclibAsync(trackId, res)
                res
            }
            else -> {
                if (cached == null) {
                    unavailableLyricsUntilMs[trackId] = System.currentTimeMillis() + 10 * 60_000L
                }
                cached ?: LyricsResult.Unavailable
            }
        }
    }

    private fun uploadSharedLrclibAsync(trackId: String, result: LyricsResult) {
        if (trackId.startsWith("local_")) return
        val payload = when (result) {
            is LyricsResult.Synced -> SharedLyricsUpsertRequestDto(
                isSynced = true,
                lines = result.lines.take(1500).map { SharedLyricLineDto(it.timeMs.coerceAtLeast(0L), it.text.take(300)) },
                fullText = "",
                source = "lrclib",
            )
            is LyricsResult.Plain -> SharedLyricsUpsertRequestDto(
                isSynced = false,
                lines = emptyList(),
                fullText = result.text.take(32_000),
                source = "lrclib",
            )
            LyricsResult.Unavailable -> return
        }
        repoScope.launch {
            runCatching {
                withStatsJwt { jwt, _ -> statsApi.putSharedLyrics(jwt, trackId, payload) }
            }
        }
    }

    suspend fun savePersonalLyrics(
        track: Track,
        isSynced: Boolean,
        lines: List<LrcLine>,
        fullText: String,
    ): LyricsResult = withContext(Dispatchers.IO) {
        val result: LyricsResult = if (isSynced) {
            LyricsResult.Synced(lines, sourceKind = LyricsSourceKind.PERSONAL)
        } else {
            LyricsResult.Plain(fullText, sourceKind = LyricsSourceKind.PERSONAL)
        }
        unavailableLyricsUntilMs.remove(track.id)
        offlineManager.cacheTrackLyrics(track.id, result, source = "personal")
        val dto = UserLyricsUpsertRequestDto(
            isSynced = isSynced,
            lines = if (isSynced) lines.take(1500).map { SharedLyricLineDto(it.timeMs.coerceAtLeast(0L), it.text.take(300)) } else emptyList(),
            fullText = if (isSynced) "" else fullText.take(32_000),
        )
        runCatching {
            withStatsJwt { jwt, _ -> statsApi.putUserLyrics(jwt, track.id, dto) }
        }
        result
    }

    suspend fun applyCustomLyrics(track: Track, entry: CustomLyricsEntryDto): LyricsResult = withContext(Dispatchers.IO) {
        val author = entry.authorHandle?.takeIf { it.isNotBlank() }?.let { "@$it" }
            ?: entry.authorName.takeIf { it.isNotBlank() }
        val result: LyricsResult = if (entry.isSynced && entry.lines.isNotEmpty()) {
            LyricsResult.Synced(
                lines = entry.lines.map { LrcLine(it.timeMs, it.text) },
                sourceKind = LyricsSourceKind.CUSTOM,
                sourceLabel = author,
                customEntryId = entry.id,
            )
        } else {
            LyricsResult.Plain(
                text = entry.fullText,
                sourceKind = LyricsSourceKind.CUSTOM,
                sourceLabel = author,
                customEntryId = entry.id,
            )
        }
        unavailableLyricsUntilMs.remove(track.id)
        offlineManager.cacheTrackLyrics(track.id, result, source = "custom:${entry.id}:${author.orEmpty()}")
        withStatsJwt { jwt, _ ->
            statsApi.putUserLyrics(jwt, track.id, UserLyricsUpsertRequestDto(customEntryId = entry.id))
        }
        result
    }

    suspend fun resetCustomOrPersonalLyrics(track: Track): LyricsResult = withContext(Dispatchers.IO) {
        unavailableLyricsUntilMs.remove(track.id)
        dao.deleteTrackLyrics(track.id)
        runCatching {
            withStatsJwt { jwt, _ -> statsApi.deleteUserLyrics(jwt, track.id) }
        }
        fetchLyrics(track)
    }

    suspend fun listCustomLyrics(trackId: String): CustomLyricsListResponseDto = withContext(Dispatchers.IO) {
        withStatsJwt { jwt, _ -> statsApi.getCustomLyrics(jwt, trackId) }
            ?: CustomLyricsListResponseDto(trackId = trackId)
    }

    suspend fun publishCustomLyrics(
        track: Track,
        isSynced: Boolean,
        lines: List<LrcLine>,
        fullText: String,
        note: String,
    ): CustomLyricsEntryDto = withContext(Dispatchers.IO) {
        val payload = CustomLyricsPublishRequestDto(
            isSynced = isSynced,
            lines = if (isSynced) lines.take(1500).map { SharedLyricLineDto(it.timeMs.coerceAtLeast(0L), it.text.take(300)) } else emptyList(),
            fullText = if (isSynced) "" else fullText.take(32_000),
            note = note.trim().take(160),
        )
        withStatsJwt { jwt, _ -> statsApi.publishCustomLyrics(jwt, track.id, payload) }
            ?: error("Sign in to publish Custom Lyrics")
    }

    suspend fun deleteCustomLyrics(trackId: String, entryId: Long) = withContext(Dispatchers.IO) {
        withStatsJwt { jwt, _ -> statsApi.deleteCustomLyrics(jwt, trackId, entryId) }
    }

    suspend fun voteCustomLyrics(entryId: Long, vote: Int): CustomLyricsVoteResponseDto = withContext(Dispatchers.IO) {
        withStatsJwt { jwt, _ -> statsApi.voteCustomLyrics(jwt, entryId, vote) }
            ?: error("Sign in to vote")
    }

    suspend fun cancelServerAsrJob(jobId: String) = withContext(Dispatchers.IO) {
        if (jobId.isBlank()) return@withContext
        runCatching {
            withStatsJwt { jwt, _ -> statsApi.cancelAsrJob(jwt, jobId) }
        }
    }

    data class BatchMoodSyncResult(
        val resolvedCount: Int,
        val pendingCount: Int,
        val rateLimited: Boolean,
    )

    fun getCachedGroqMood(trackId: String): com.platter.music.domain.model.TrackMoodResult? = groqMoodCache[trackId]

    fun snapshotCachedGroqMoods(): Map<String, com.platter.music.domain.model.TrackMood> =
        groqMoodCache.entries.associate { (k, v) -> k to v.mood }

    fun snapshotCachedGroqMoodSources(): Map<String, String> =
        groqMoodCache.entries.associate { (k, v) -> k to v.source }

    private suspend fun persistGroqMoodCache() {
        moodPersistMutex.withLock {
            runCatching {
                val entries = groqMoodCache.entries.toList().takeLast(1500)
                val dtoMap = entries.associate { (tid, r) ->
                    tid to com.platter.music.data.api.TrackMoodResponseDto(
                        trackId = tid,
                        mood = r.mood.id,
                        valence = r.valence,
                        arousal = r.arousal,
                        confidence = r.confidence,
                        source = r.source,
                    )
                }
                prefs.saveCachedTrackMoodsJson(statsApi.json.encodeToString(dtoMap))
            }
        }
    }

    private fun storeAiMoodInCache(trackId: String, result: com.platter.music.domain.model.TrackMoodResult): Boolean {
        if (result.source != "groq" && result.source != "groq_meta") return false
        val existing = groqMoodCache[trackId]
        // Never downgrade a full lyrics-based Groq mood to metadata-only.
        if (existing?.source == "groq" && result.source == "groq_meta") return false
        if (existing == result) return false
        if (groqMoodCache.size > 1500) {
            val dropKeys = groqMoodCache.keys.take(250)
            dropKeys.forEach { groqMoodCache.remove(it) }
        }
        groqMoodCache[trackId] = result
        return true
    }

    suspend fun batchSyncTrackMoods(
        tracks: List<Track>,
        maxAnalyze: Int,
    ): BatchMoodSyncResult? = withContext(Dispatchers.IO) {
        val candidates = tracks
            .filter { !it.id.startsWith("local_") }
            .distinctBy { it.id }
            .let { list ->
                if (maxAnalyze > 0) {
                    list.filter { tr ->
                        val s = groqMoodCache[tr.id]?.source
                        s != "groq" && s != "groq_meta"
                    }
                } else {
                    list
                }
            }
            .take(60)
        if (candidates.isEmpty()) return@withContext BatchMoodSyncResult(0, 0, false)
        val items = candidates.map { tr ->
            val snippet = if (maxAnalyze > 0) {
                runCatching {
                    val entity = dao.getTrackLyrics(tr.id)
                    val decoded = entity?.let(offlineManager::decodeCachedLyrics)
                    decoded?.let(com.platter.music.domain.model.MoodClassifier::extractLyricsSnippet)
                        ?.take(1200)
                        ?.ifBlank { null }
                }.getOrNull()
            } else {
                null
            }
            com.platter.music.data.api.TrackMoodBatchItemDto(
                trackId = tr.id,
                title = tr.title.take(200),
                artists = tr.artists.take(200),
                lyricsSnippet = snippet,
            )
        }
        val resp = runCatching {
            withStatsJwt { jwt, _ ->
                statsApi.batchTrackMoods(
                    jwt = jwt,
                    payload = com.platter.music.data.api.TrackMoodBatchRequestDto(
                        tracks = items,
                        maxAnalyze = maxAnalyze.coerceIn(0, 5),
                    ),
                )
            }
        }.getOrNull() ?: return@withContext null
        var changed = false
        for (dto in resp.results) {
            val mood = com.platter.music.domain.model.TrackMood.fromId(dto.mood) ?: continue
            val result = com.platter.music.domain.model.TrackMoodResult(
                mood = mood,
                valence = dto.valence.coerceIn(-1f, 1f),
                arousal = dto.arousal.coerceIn(-1f, 1f),
                confidence = dto.confidence.coerceIn(0f, 1f),
                source = dto.source,
            )
            if (storeAiMoodInCache(dto.trackId, result)) {
                changed = true
            }
        }
        if (changed) {
            _moodCacheVersion.value = _moodCacheVersion.value + 1
            persistGroqMoodCache()
        }
        BatchMoodSyncResult(
            resolvedCount = resp.results.size,
            pendingCount = resp.pendingCount,
            rateLimited = resp.rateLimited,
        )
    }

    suspend fun resolveTrackMood(
        track: Track,
        lyricsSnippet: String,
        rhythm: com.platter.music.playback.AudioRhythmSnapshot?,
    ): com.platter.music.domain.model.TrackMoodResult = withContext(Dispatchers.IO) {
        val fallback = com.platter.music.domain.model.MoodClassifier.classify(
            title = track.title,
            artists = track.artists,
            lyricsSnippet = lyricsSnippet,
            rhythm = rhythm,
        )
        groqMoodCache[track.id]?.let { cached ->
            if (cached.source == "groq" || lyricsSnippet.length < 30) {
                return@withContext cached
            }
        }
        if (track.id.startsWith("local_")) return@withContext fallback
        val hasDsp = rhythm != null && (rhythm.energy > 0.02f || rhythm.estimatedBpm > 30f)
        val remote = runCatching {
            withStatsJwt { jwt, _ ->
                statsApi.analyzeTrackMood(
                    jwt = jwt,
                    trackId = track.id,
                    payload = com.platter.music.data.api.TrackMoodRequestDto(
                        title = track.title.take(200),
                        artists = track.artists.take(200),
                        lyricsSnippet = lyricsSnippet.take(1200).ifBlank { null },
                        bpm = if (hasDsp && rhythm!!.estimatedBpm > 30f) rhythm.estimatedBpm else null,
                        energy = if (hasDsp) rhythm!!.energy else null,
                        bassEnergy = if (hasDsp) rhythm!!.bassEnergy else null,
                        midEnergy = if (hasDsp) rhythm!!.midEnergy else null,
                        highEnergy = if (hasDsp) rhythm!!.highEnergy else null,
                        dynamism = if (hasDsp) rhythm!!.dynamism else null,
                    ),
                )
            }
        }.getOrNull() ?: return@withContext fallback
        val parsedMood = com.platter.music.domain.model.TrackMood.fromId(remote.mood) ?: return@withContext fallback
        val result = com.platter.music.domain.model.TrackMoodResult(
            mood = parsedMood,
            valence = remote.valence.coerceIn(-1f, 1f),
            arousal = remote.arousal.coerceIn(-1f, 1f),
            confidence = remote.confidence.coerceIn(0f, 1f),
            source = remote.source,
        )
        if (storeAiMoodInCache(track.id, result)) {
            _moodCacheVersion.value = _moodCacheVersion.value + 1
            repoScope.launch { persistGroqMoodCache() }
        }
        result
    }

    suspend fun recognizeTrackLyricsOnServer(
        track: Track,
        onPreparing: () -> Unit = {},
        onUploading: (Int) -> Unit = {},
        onQueued: (jobId: String, position: Int, total: Int, etaSeconds: Int) -> Unit = { _, _, _, _ -> },
        onProcessing: (jobId: String, progressPct: Int, etaSeconds: Int) -> Unit = { _, _, _ -> },
    ): LyricsResult = withContext(Dispatchers.IO) {
        onPreparing()
        val maxBytes = 20L * 1024L * 1024L
        var tempFile: File? = null
        try {
            val audioFile: File = when {
                !track.localUri.isNullOrBlank() -> {
                    val uri = track.localUri!!
                    if (uri.startsWith("content://")) {
                        val tmp = File(paths.cacheDir, "asr_src_${System.nanoTime()}.bin")
                        tempFile = tmp
                        if (!copyLocalAudioToTempFile(uri, tmp, maxBytes)) {
                            error("Unable to read local audio (or >20 MB)")
                        }
                        tmp
                    } else {
                        val f = File(uri.removePrefix("file://"))
                        if (!f.isFile || f.length() > maxBytes) error("Local audio missing or >20 MB")
                        f
                    }
                }
                else -> {
                    val offlineFile = offlineManager.getLocalFileIfReady(track.id)?.localPath?.let(::File)
                    if (offlineFile != null && offlineFile.isFile && offlineFile.length() <= maxBytes) {
                        offlineFile
                    } else {
                        val stream = if (track.id.startsWith("up_")) {
                            resolveUploadedTrackStreamSource(track.id) ?: error("Uploaded track stream unavailable")
                        } else {
                            runCatching { api.resolveStreamSource(track.id, AudioQuality.NORMAL) }
                                .getOrElse { resolvePlayableSource(track) }
                        }
                        if (!stream.url.startsWith("http://") && !stream.url.startsWith("https://")) {
                            val f = File(stream.url.removePrefix("file://"))
                            if (f.isFile && f.length() <= maxBytes) f else error("Audio source missing or >20 MB")
                        } else {
                            val dl = File(paths.cacheDir, "asr_src_${System.nanoTime()}.bin")
                            tempFile = dl
                            val req = okhttp3.Request.Builder().url(stream.url).get().build()
                            val call = api.httpClient.newCall(req)
                            val resp = suspendCancellableCoroutine<okhttp3.Response> { cont ->
                                cont.invokeOnCancellation { call.cancel() }
                                call.enqueue(object : okhttp3.Callback {
                                    override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                                        if (cont.isActive) cont.resumeWithException(e)
                                    }

                                    override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                                        if (cont.isActive) {
                                            cont.resume(response) { _, _, _ -> response.close() }
                                        } else {
                                            response.close()
                                        }
                                    }
                                })
                            }
                            resp.use { r ->
                                if (!r.isSuccessful) error("Audio download failed (HTTP ${r.code})")
                                val body = r.body ?: error("Empty audio response")
                                dl.outputStream().use { out ->
                                    val buf = ByteArray(64 * 1024)
                                    var total = 0L
                                    val src = body.byteStream()
                                    while (true) {
                                        currentCoroutineContext().ensureActive()
                                        val n = src.read(buf)
                                        if (n < 0) break
                                        total += n
                                        if (total > maxBytes) error("Audio exceeds 20 MB server limit")
                                        out.write(buf, 0, n)
                                    }
                                }
                            }
                            dl
                        }
                    }
                }
            }

            val totalBytes = audioFile.length()
            if (totalBytes < 16L || totalBytes > maxBytes) {
                error("Invalid audio size for recognition")
            }
            val chunkSize = 1_250_000
            val totalChunks = ((totalBytes + chunkSize - 1) / chunkSize).toInt().coerceIn(1, 20)
            val initResp = withStatsJwt { jwt, _ ->
                statsApi.initAsrJob(
                    jwt,
                    AsrJobInitRequestDto(
                        trackId = track.id,
                        durationMs = track.durationMs.coerceIn(1_000L, 1_800_000L),
                        totalChunks = totalChunks,
                        totalBytes = totalBytes,
                    ),
                )
            } ?: error("Sign in to use server lyrics recognition")

            if (initResp.status == "already_cached" && initResp.lines.isNotEmpty()) {
                val res = LyricsResult.Synced(
                    lines = initResp.lines.map { LrcLine(it.timeMs, it.text) },
                    sourceKind = LyricsSourceKind.AI,
                    sourceLabel = "AI",
                )
                offlineManager.cacheTrackLyrics(track.id, res, source = "whisper")
                return@withContext res
            }

            val jobId = initResp.jobId
            if (initResp.status == "uploading") {
                audioFile.inputStream().use { input ->
                    val buf = ByteArray(chunkSize)
                    for (idx in 0 until totalChunks) {
                        currentCoroutineContext().ensureActive()
                        var readTotal = 0
                        while (readTotal < chunkSize) {
                            val n = input.read(buf, readTotal, chunkSize - readTotal)
                            if (n < 0) break
                            readTotal += n
                        }
                        if (readTotal <= 0) break
                        val chunk = if (readTotal == buf.size) buf else buf.copyOf(readTotal)
                        withStatsJwt { jwt, _ ->
                            statsApi.uploadAsrChunk(jwt, jobId, idx, chunk)
                        }
                        onUploading((((idx + 1) * 100) / totalChunks).coerceIn(1, 100))
                    }
                }
                val committed = withStatsJwt { jwt, _ -> statsApi.commitAsrJob(jwt, jobId) }
                    ?: error("Failed to enqueue job")
                onQueued(jobId, committed.queuePosition, committed.queueTotal, committed.etaSeconds)
            } else if (initResp.status == "queued") {
                onQueued(jobId, initResp.queuePosition, initResp.queueTotal, initResp.etaSeconds)
            } else if (initResp.status == "processing") {
                onProcessing(jobId, initResp.progressPct, initResp.etaSeconds)
            }

            val pollDeadlineMs = System.currentTimeMillis() + 10 * 60_000L
            var transientErrors = 0
            while (System.currentTimeMillis() < pollDeadlineMs) {
                kotlinx.coroutines.delay(2500L)
                val st = try {
                    withStatsJwt { jwt, _ -> statsApi.getAsrJobStatus(jwt, jobId) }
                        ?: error("Lost connection to server queue")
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    transientErrors++
                    if (transientErrors >= 3) throw t
                    continue
                }
                transientErrors = 0
                when (st.status) {
                    "queued" -> onQueued(jobId, st.queuePosition, st.queueTotal, st.etaSeconds)
                    "processing" -> onProcessing(jobId, st.progressPct, st.etaSeconds)
                    "completed" -> {
                        if (st.lines.isEmpty()) return@withContext LyricsResult.Unavailable
                        unavailableLyricsUntilMs.remove(track.id)
                        val lines = st.lines.map { LrcLine(it.timeMs, it.text) }
                        val res = if (track.id.startsWith("local_")) {
                            savePersonalLyrics(track, isSynced = true, lines = lines, fullText = "")
                        } else {
                            LyricsResult.Synced(lines, sourceKind = LyricsSourceKind.AI, sourceLabel = "AI").also {
                                offlineManager.cacheTrackLyrics(track.id, it, source = "whisper")
                            }
                        }
                        return@withContext res
                    }
                    "cancelled" -> throw CancellationException("Recognition cancelled")
                    "failed" -> error(st.errorMessage ?: "Server recognition failed")
                }
            }
            error("Server recognition timed out")
        } finally {
            tempFile?.let { runCatching { it.delete() } }
        }
    }

    suspend fun search(query: String, type: String = "all"): GlobalSearchResults = withContext(Dispatchers.IO) {
        val res = api.search(query, type)
        val augmented = fckCensor?.augmentSearchResults(query, type, res) ?: res
        augmented.copy(tracks = enrichPopularFlags(augmented.tracks))
    }

    suspend fun getArtistAvatar(artistId: Long): String? = withContext(Dispatchers.IO) {
        if (artistId <= 0L) return@withContext null
        lastArtistAvatars[artistId]?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        if (negativeArtistAvatarIds.contains(artistId)) return@withContext null
        val epoch = sessionEpoch.get()
        val fetched = runCatching { api.getArtistAvatarOnly(artistId) }.getOrNull()
        val avatar = fetched?.second?.takeIf { it.isNotBlank() }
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
        val info = api.getArtistBriefInfo(artistId)
        val resolvedId = info.artistId.takeIf { it > 0L } ?: artistId
        val patchedInfo = fckCensor?.applyArtistPagePatches(
            artistId = resolvedId,
            data = info,
            hydrateTracks = ::fetchTracksByIdsPatched,
        ) ?: info
        val avatar = patchedInfo.coverUri?.takeIf { it.isNotBlank() }
        if (avatar != null && sessionEpoch.get() == epoch) {
            negativeArtistAvatarIds.remove(resolvedId)
            lastArtistAvatars = lastArtistAvatars + (resolvedId to avatar)
            prefs.settings.value.accountInfo?.uid?.let { cachedUid ->
                prefs.saveCachedArtistAvatars(cachedUid, lastArtistAvatars)
            }
            _listeningStats.update { cur -> applyKnownArtistAvatars(cur, lastArtistAvatars) }
        }
        patchedInfo.copy(
            popularTracks = enrichPopularFlags(patchedInfo.popularTracks),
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
            val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
            val prevLiked = _likedArtistIds.value
            val prevDisliked = _dislikedArtistIds.value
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
        if (artistId <= 0L) return@withContext false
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
        val base = api.getArtistTracksPage(artistId, page, pageSize)
        val patched = fckCensor?.applyArtistTracksPagePatches(
            artistId = artistId,
            page = page,
            tracks = base,
            hydrateTracks = ::fetchTracksByIdsPatched,
        ) ?: base
        enrichPopularFlags(patched)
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
        if (track.id.startsWith("local_") || track.id.startsWith("up_")) return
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

    suspend fun syncQueue(crate: Crate, tracks: List<Track>, index: Int): String? =
        api.syncQueue(crate, tracks, index)

    suspend fun updateQueuePosition(queueId: String, index: Int) {
        api.updateQueuePosition(queueId, index)
    }

    companion object {
        const val MY_WAVE_CRATE_ID = "crate_my_wave"
        const val LIKES_CRATE_ID = "crate_likes"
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

/**
 * Merges Yandex Music playlist tracks with server-hosted uploaded tracks placed at their stored positions.
 */
internal fun mergePlaylistTracksWithUploaded(
    ymTracks: List<Track>,
    uploadedEntries: List<Pair<Int, Track>>,
): List<Track> {
    if (uploadedEntries.isEmpty()) return ymTracks
    val result = ymTracks.toMutableList()
    val sorted = uploadedEntries.sortedWith(compareBy<Pair<Int, Track>> { it.first }.thenBy { it.second.id })
    for ((rawPos, upTrack) in sorted) {
        if (result.any { it.id == upTrack.id }) continue
        val insertAt = rawPos.coerceIn(0, result.size)
        result.add(insertAt, upTrack)
    }
    return result
}
