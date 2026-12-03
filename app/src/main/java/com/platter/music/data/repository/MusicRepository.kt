package com.platter.music.data.repository

import android.content.Context
import com.platter.music.data.api.ArtistPageData
import com.platter.music.data.api.GlobalSearchResults
import com.platter.music.data.api.RotorBatch
import com.platter.music.data.api.YandexMusicApi
import com.platter.music.data.local.AppPreferences
import com.platter.music.data.local.LocalAudioScanner
import com.platter.music.data.local.OfflineDownloadManager
import com.platter.music.data.local.PlatterDao
import com.platter.music.data.local.PlayEventEntity
import com.platter.music.data.local.SecureTokenStore
import com.platter.music.data.local.toEntity
import com.platter.music.domain.DatedPlayRecord
import com.platter.music.domain.ListeningStatsCalculator
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PersonalTopCalculator
import com.platter.music.domain.model.AccountInfo
import com.platter.music.domain.model.ArtistRef
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.StreamSource
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.WaveTuning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MusicRepository(
    private val context: Context,
    private val api: YandexMusicApi,
    private val dao: PlatterDao,
    private val tokenStore: SecureTokenStore,
    private val prefs: AppPreferences,
    val offlineManager: OfflineDownloadManager,
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val likeMutex = Mutex()

    private val _likedTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val likedIdsFlow: StateFlow<Set<String>> = _likedTrackIds.asStateFlow()

    private val _personalTopTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val personalTopIdsFlow: StateFlow<Set<String>> = _personalTopTrackIds.asStateFlow()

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

    private val _localDeviceTracks = MutableStateFlow<List<Track>>(emptyList())
    val localDeviceTracksFlow: StateFlow<List<Track>> = _localDeviceTracks.asStateFlow()

    val cratesFlow: Flow<List<Crate>> = dao.observeCrates().map { list ->
        list.map { it.toDomain() }
    }

    val dislikedIdsFlow: Flow<Set<String>> = dao.observeDislikedTrackIds().map { it.toSet() }
    val likedAlbumIdsFlow: Flow<Set<String>> = dao.observeLikedAlbumIds().map { it.toSet() }
    val offlineTrackIdsFlow: Flow<Set<String>> = offlineManager.offlineTrackIds.map { it.toSet() }
    val offlineTracksFlow: Flow<List<Track>> = dao.observeOfflineTracks().map { list ->
        list.map { it.toDomain() }
    }

    init {
        repoScope.launch {
            runCatching { dao.observeLikedTrackIds().first().toSet() }
                .onSuccess { cached ->
                    if (_likedTrackIds.value.isEmpty() && cached.isNotEmpty()) {
                        _likedTrackIds.value = cached
                    }
                }
            runCatching { recomputePersonalTop() }
        }
    }

    suspend fun recomputePersonalTop(
        remoteHistoryCounts: Map<String, Int>? = null,
        likesPlayCounts: Map<String, Int>? = null,
        remoteDatedRecords: List<DatedPlayRecord>? = null,
        extraArtistAvatars: Map<Long, String>? = null,
    ) {
        if (remoteHistoryCounts != null) lastRemoteHistoryCounts = remoteHistoryCounts
        if (likesPlayCounts != null) lastLikesPlayCounts = likesPlayCounts
        if (remoteDatedRecords != null) lastRemoteDatedRecords = remoteDatedRecords
        if (extraArtistAvatars != null && extraArtistAvatars.isNotEmpty()) {
            lastArtistAvatars = lastArtistAvatars + extraArtistAvatars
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
            val allEvents = dao.getAllPlayEvents()
            val knownIds = (allEvents.map { it.trackId } + lastRemoteDatedRecords.map { it.trackId } + lastLikesPlayCounts.keys)
                .distinct()
                .take(800)
            val cachedTracks = if (knownIds.isNotEmpty()) {
                knownIds.chunked(500).flatMap { chunk -> dao.getTracksByIds(chunk) }.map { it.toDomain() }
            } else {
                emptyList()
            }
            val artistLookup = cachedTracks.associate { it.id to it.artistRefs }
            val avatars = HashMap<Long, String>(lastArtistAvatars)
            for (t in cachedTracks) {
                val cov = t.coverUri ?: continue
                t.artistRefs.firstOrNull()?.let { firstRef ->
                    avatars.putIfAbsent(firstRef.id, cov)
                }
            }
            for (rec in lastRemoteDatedRecords) {
                val cov = rec.coverUri ?: continue
                rec.artists.firstOrNull()?.let { firstRef ->
                    avatars.putIfAbsent(firstRef.id, cov)
                }
            }
            _listeningStats.value = ListeningStatsCalculator.compute(
                localEvents = allEvents,
                remoteRecords = lastRemoteDatedRecords,
                likesPlayCounts = lastLikesPlayCounts,
                trackArtistLookup = artistLookup,
                artistCoverLookup = avatars,
            )
        }
    }

    fun hasToken(): Boolean = !tokenStore.getToken().isNullOrBlank()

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
        tokenStore.clearToken()
        prefs.setAccountInfo(null)
        _likedTrackIds.value = emptySet()
        _personalTopTrackIds.value = emptySet()
        _playScores.value = emptyMap()
        _listeningStats.value = ListeningStatsSnapshot.EMPTY
        lastRemoteHistoryCounts = emptyMap()
        lastLikesPlayCounts = emptyMap()
        lastRemoteDatedRecords = emptyList()
        lastArtistAvatars = emptyMap()
        _localDeviceTracks.value = emptyList()
        prefs.clearHiddenHistoryTracks()
        offlineManager.clearAll()
        dao.clearPlayEvents()
        dao.clearAllCrateRefs()
        dao.clearAllCrates()
        dao.clearAllTracks()
    }

    suspend fun refreshLocalDeviceTracks(): List<Track> = withContext(Dispatchers.IO) {
        val scanned = LocalAudioScanner.scanDeviceAudio(context)
        _localDeviceTracks.value = scanned
        scanned
    }

    suspend fun syncLibrary(): AccountInfo = coroutineScope {
        val account = api.getAccountStatus()
        prefs.setAccountInfo(account)

        val likedItemsDeferred = async { runCatching { api.getLikedTrackShortItems(account.uid) }.getOrDefault(emptyList()) }
        val dislikedIdsDeferred = async { runCatching { api.getDislikedTrackIds(account.uid) }.getOrDefault(emptySet()) }
        val historyDeferred = async { runCatching { api.getListeningHistoryDetailed(50) }.getOrNull() }
        val userPlaylistsDeferred = async { runCatching { api.getUserPlaylists(account.uid) }.getOrDefault(emptyList()) }
        val smartPlaylistsDeferred = async { runCatching { api.getSmartPlaylists() }.getOrDefault(emptyList()) }
        val likedAlbumsDeferred = async { runCatching { api.getLikedAlbums(account.uid) }.getOrDefault(emptyList()) }
        val likedArtistsDeferred = async { runCatching { api.getLikedArtists(account.uid) }.getOrDefault(emptyList()) }

        val likedItems = likedItemsDeferred.await()
        val likedShortIds = likedItems.map { short ->
            if (!short.albumId.isNullOrBlank()) "${short.id}:${short.albumId}" else short.id
        }
        val playCountById = likedItems.associate { it.id to it.playCount }
        val dislikedIds = dislikedIdsDeferred.await()
        val hiddenHistoryIds = prefs.getHiddenHistoryTrackIds()
        val historyTriple = historyDeferred.await()
        val historyTracks = historyTriple?.first.orEmpty().filterNot { it.id in hiddenHistoryIds }
        val historyCounts = historyTriple?.second.orEmpty().filterKeys { it !in hiddenHistoryIds }
        val historyDated = historyTriple?.third.orEmpty().filterNot { it.trackId in hiddenHistoryIds }
        val userPlaylists = userPlaylistsDeferred.await()
        val smartPlaylists = smartPlaylistsDeferred.await()
        val likedAlbums = likedAlbumsDeferred.await()
        val likedArtists = likedArtistsDeferred.await()
        val likedArtistAvatars = likedArtists.mapNotNull { art ->
            val aid = art.ownerUid
            val cov = art.coverUri?.takeIf { it.isNotBlank() }
            if (aid != null && cov != null) aid to cov else null
        }.toMap()

        val likedNumericIds = likedShortIds.map { it.substringBefore(":") }.toSet()
        _likedTrackIds.value = likedNumericIds

        recomputePersonalTop(
            remoteHistoryCounts = historyCounts,
            likesPlayCounts = playCountById,
            remoteDatedRecords = historyDated,
            extraArtistAvatars = likedArtistAvatars,
        )

        val localRecentIds = runCatching { dao.getRecentLocalPlayedTrackIds(50) }
            .getOrDefault(emptyList())
            .filterNot { it in hiddenHistoryIds }
        val localRecentTracks = if (localRecentIds.isNotEmpty()) {
            val byId = dao.getTracksByIds(localRecentIds).associate { it.id to it.toDomain() }
            localRecentIds.mapNotNull { byId[it] }
        } else {
            emptyList()
        }
        val mergedHistory = PersonalTopCalculator.mergeHistoryOrder(localRecentTracks, historyTracks, limit = 100)

        val myWaveCrate = Crate(
            id = MY_WAVE_CRATE_ID,
            type = CrateType.MY_WAVE,
            title = "Моя волна",
            subtitle = "Бесконечный поток под ваш вкус",
            seeds = listOf("user:onyourwave"),
        )
        val likesCrate = Crate(
            id = LIKES_CRATE_ID,
            type = CrateType.LIKES,
            title = "Мне нравится",
            subtitle = com.platter.music.ui.theme.formatTrackCount(likedShortIds.size),
            trackCount = likedShortIds.size,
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

        dao.clearSyncedCrates()
        dao.upsertCrates(allCrates)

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
        } else {
            dao.clearCrateRefs(HISTORY_CRATE_ID)
        }

        // Hydrate initial liked tracks so the Likes list works right away offline too.
        if (likedShortIds.isNotEmpty()) {
            runCatching {
                val tracks = api.getTracksByIds(likedShortIds.take(100)).map { track ->
                    track.copy(
                        isLiked = true,
                        isDisliked = dislikedIds.contains(track.id),
                        playCount = playCountById[track.id] ?: track.playCount,
                    )
                }
                dao.replaceCrateTracks(LIKES_CRATE_ID, tracks.map { it.toEntity() })
            }
        } else {
            dao.replaceCrateTracks(LIKES_CRATE_ID, emptyList())
        }

        // Tag any existing cached tracks with current like/dislike flags.
        val existingCached = dao.getTracksForCrate(LIKES_CRATE_ID)
        if (existingCached.isNotEmpty() && likedNumericIds.isEmpty()) {
            dao.replaceCrateTracks(LIKES_CRATE_ID, emptyList())
        }

        account
    }

    suspend fun getCachedCrateTracks(crate: Crate): List<Track> {
        if (crate.type == CrateType.OFFLINE) {
            return offlineTracksFlow.first()
        }
        if (crate.type == CrateType.LOCAL_DEVICE) {
            return _localDeviceTracks.value
        }
        val cached = dao.getTracksForCrate(crate.id).map { it.toDomain() }
        val hidden = if (crate.type == CrateType.HISTORY) prefs.getHiddenHistoryTrackIds() else emptySet()
        val visible = if (hidden.isEmpty()) cached else cached.filterNot { it.id in hidden }
        if (visible.isEmpty()) return emptyList()
        val likedIds = _likedTrackIds.value
        val dislikedIds = dao.observeDislikedTrackIds().first().toSet()
        return visible.map { t ->
            t.copy(
                isLiked = likedIds.contains(t.id),
                isDisliked = t.isDisliked || dislikedIds.contains(t.id),
            )
        }
    }

    suspend fun loadCrateTracks(crate: Crate): Pair<Crate, List<Track>> {
        val cached = dao.getTracksForCrate(crate.id).map { it.toDomain() }
        val likedIds = _likedTrackIds.value
        val dislikedIds = dao.observeDislikedTrackIds().first().toSet()

        fun decorate(list: List<Track>): List<Track> = list.map { t ->
            t.copy(
                isLiked = likedIds.contains(t.id),
                isDisliked = t.isDisliked || dislikedIds.contains(t.id),
            )
        }

        return when (crate.type) {
            CrateType.OFFLINE -> {
                val offline = offlineTracksFlow.first()
                crate.copy(trackCount = offline.size) to decorate(offline)
            }
            CrateType.LOCAL_DEVICE -> {
                val local = refreshLocalDeviceTracks()
                crate.copy(trackCount = local.size) to local
            }
            CrateType.HISTORY -> {
                val hiddenHistoryIds = prefs.getHiddenHistoryTrackIds()
                val refreshed = runCatching { api.getListeningHistoryDetailed(50) }.getOrNull()
                if (refreshed != null) {
                    recomputePersonalTop(
                        remoteHistoryCounts = refreshed.second.filterKeys { it !in hiddenHistoryIds },
                        remoteDatedRecords = refreshed.third.filterNot { it.trackId in hiddenHistoryIds },
                    )
                }
                val localRecentIds = runCatching { dao.getRecentLocalPlayedTrackIds(50) }
                    .getOrDefault(emptyList())
                    .filterNot { it in hiddenHistoryIds }
                val localRecentTracks = if (localRecentIds.isNotEmpty()) {
                    val byId = dao.getTracksByIds(localRecentIds).associate { it.id to it.toDomain() }
                    localRecentIds.mapNotNull { byId[it] }
                } else {
                    emptyList()
                }
                val remoteFiltered = (refreshed?.first ?: cached).filterNot { it.id in hiddenHistoryIds }
                val merged = PersonalTopCalculator.mergeHistoryOrder(
                    localRecentTracks = localRecentTracks,
                    remoteHistoryTracks = remoteFiltered,
                    limit = 100,
                )
                val decorated = decorate(merged)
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
                        api.getTracksByIds(ids).map { t ->
                            t.copy(isLiked = true, playCount = counts[t.id] ?: t.playCount)
                        }
                    }.getOrNull()
                } else {
                    null
                }
                if (refreshed != null) {
                    dao.replaceCrateTracks(crate.id, refreshed.map { it.toEntity() })
                    crate.copy(trackCount = refreshed.size) to refreshed
                } else {
                    crate to decorate(cached)
                }
            }
            CrateType.USER_PLAYLIST, CrateType.SMART_PLAYLIST -> {
                val ownerUid = crate.ownerUid
                val kind = crate.kind
                val refreshed = if (ownerUid != null && kind != null) {
                    runCatching { api.getPlaylistTracks(ownerUid, kind) }.getOrNull()
                } else {
                    null
                }
                if (refreshed != null) {
                    val (updatedCrate, tracks) = refreshed
                    val mergedCrate = updatedCrate.copy(id = crate.id, type = crate.type)
                    dao.upsertCrates(listOf(mergedCrate.toEntity(sortOrder = 10)))
                    dao.replaceCrateTracks(crate.id, tracks.map { it.toEntity() })
                    mergedCrate to decorate(tracks)
                } else {
                    crate to decorate(cached)
                }
            }
            CrateType.ALBUM -> {
                val albumId = crate.ownerUid
                val refreshed = if (albumId != null) {
                    runCatching { api.getAlbumWithTracks(albumId) }.getOrNull()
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
                    dao.replaceCrateTracks(crate.id, tracks.map { it.toEntity() })
                    mergedCrate to decorate(tracks)
                } else {
                    crate to decorate(cached)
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
                    dao.replaceCrateTracks(crate.id, refreshed.map { it.toEntity() })
                    crate.copy(trackCount = refreshed.size) to decorate(refreshed)
                } else {
                    crate to decorate(cached)
                }
            }
            CrateType.MY_WAVE, CrateType.CUSTOM_WAVE, CrateType.SEARCH -> crate to decorate(cached)
        }
    }

    suspend fun toggleLike(track: Track): Track {
        if (track.id.startsWith("local_")) return track
        return likeMutex.withLock {
            val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
            val currentlyLiked = _likedTrackIds.value.contains(track.id)
            val targetLiked = !currentlyLiked

            _likedTrackIds.update { if (targetLiked) it + track.id else it - track.id }
            if (dao.getTrackById(track.id) == null) {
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
                val currentLikes = dao.getTracksForCrate(LIKES_CRATE_ID).toMutableList()
                if (targetLiked) {
                    if (currentLikes.none { it.id == track.id }) {
                        currentLikes.add(0, track.copy(isLiked = true, isDisliked = false).toEntity())
                    }
                } else {
                    currentLikes.removeAll { it.id == track.id }
                }
                dao.replaceCrateTracks(LIKES_CRATE_ID, currentLikes)
                track.copy(isLiked = targetLiked, isDisliked = if (targetLiked) false else track.isDisliked)
            } catch (t: Throwable) {
                _likedTrackIds.update { if (currentlyLiked) it + track.id else it - track.id }
                dao.updateLikeState(track.id, currentlyLiked)
                throw t
            }
        }
    }

    suspend fun toggleLikeAlbum(crate: Crate): Crate {
        val albumId = crate.ownerUid ?: error("No album ID")
        val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
        val currentlyLiked = crate.isLiked || dao.observeLikedAlbumIds().first().contains(crate.id)
        val targetLiked = !currentlyLiked
        dao.updateCrateLikeState(crate.id, targetLiked)
        return try {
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

    suspend fun toggleDislike(track: Track): Track {
        if (track.id.startsWith("local_")) return track
        val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
        val targetDisliked = !track.isDisliked
        val wasLiked = _likedTrackIds.value.contains(track.id)
        dao.updateDislikeState(track.id, targetDisliked)
        return try {
            if (targetDisliked) {
                api.dislikeTrack(uid, track.compositeId)
                if (wasLiked) {
                    api.unlikeTrack(uid, track.id)
                    _likedTrackIds.update { it - track.id }
                    dao.updateLikeState(track.id, false)
                }
            } else {
                api.undislikeTrack(uid, track.compositeId)
            }
            track.copy(isDisliked = targetDisliked, isLiked = if (targetDisliked) false else wasLiked)
        } catch (t: Throwable) {
            dao.updateDislikeState(track.id, track.isDisliked)
            throw t
        }
    }

    suspend fun recordPlayedInHistory(track: Track) {
        if (track.id.startsWith("local_")) return
        runCatching {
            prefs.unhideHistoryTrack(track.id)
            val liked = _likedTrackIds.value.contains(track.id)
            val entity = track.copy(isLiked = liked).toEntity()
            dao.upsertTracks(listOf(entity))
            dao.incrementTrackPlayCount(track.id)
            dao.insertPlayEvent(
                PlayEventEntity(
                    trackId = track.id,
                    albumId = track.albumId,
                    playedAtMs = System.currentTimeMillis(),
                    artistsJson = entity.artistsJson,
                    coverUri = track.coverUri,
                ),
            )
            val current = dao.getTracksForCrate(HISTORY_CRATE_ID).toMutableList()
            current.removeAll { it.id == track.id }
            current.add(0, entity)
            val trimmed = current.take(100)
            dao.replaceCrateTracks(HISTORY_CRATE_ID, trimmed)
            dao.updateCrateTrackCount(HISTORY_CRATE_ID, trimmed.size)
            recomputePersonalTop()
        }
    }

    suspend fun removeFromHistory(trackId: String) {
        runCatching {
            prefs.hideHistoryTrack(trackId)
            dao.removeTrackFromCrate(HISTORY_CRATE_ID, trackId)
            val remaining = dao.getTracksForCrate(HISTORY_CRATE_ID).size
            dao.updateCrateTrackCount(HISTORY_CRATE_ID, remaining)
            dao.deletePlayEventsForTrack(trackId)
            dao.resetTrackPlayCount(trackId)
            lastRemoteHistoryCounts = lastRemoteHistoryCounts - trackId
            lastRemoteDatedRecords = lastRemoteDatedRecords.filterNot { it.trackId == trackId }
            recomputePersonalTop()
        }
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
        val fetched = runCatching { api.getTracksByIds(ids) }.getOrDefault(emptyList())
        val likedIds = _likedTrackIds.value
        val byId = fetched.associateBy { it.id }
        ids.mapNotNull { raw ->
            val numeric = raw.substringBefore(":")
            byId[numeric]?.copy(isLiked = likedIds.contains(numeric))
        }
    }

    suspend fun createPlaylist(title: String): Crate {
        val uid = prefs.settings.value.accountInfo?.uid ?: api.getAccountStatus().uid
        val created = api.createPlaylist(uid, title)
        dao.upsertCrates(listOf(created.toEntity(sortOrder = 20)))
        return created
    }

    suspend fun addTrackToPlaylist(crate: Crate, track: Track): Crate {
        val uid = crate.ownerUid ?: prefs.settings.value.accountInfo?.uid ?: error("No UID")
        val kind = crate.kind ?: error("Not a playlist")
        val updated = api.insertTrackToPlaylist(
            uid = uid,
            kind = kind,
            revision = crate.revision,
            trackId = track.id,
            albumId = track.albumId,
            at = 0,
        ).copy(id = crate.id)
        dao.upsertCrates(listOf(updated.toEntity(sortOrder = 20)))
        val existing = dao.getTracksForCrate(crate.id)
        dao.replaceCrateTracks(crate.id, listOf(track.toEntity()) + existing)
        return updated
    }

    suspend fun removeTrackFromPlaylist(crate: Crate, index: Int): Crate {
        val uid = crate.ownerUid ?: prefs.settings.value.accountInfo?.uid ?: error("No UID")
        val kind = crate.kind ?: error("Not a playlist")
        val updated = api.removeTrackFromPlaylist(
            uid = uid,
            kind = kind,
            revision = crate.revision,
            index = index,
        ).copy(id = crate.id)
        dao.upsertCrates(listOf(updated.toEntity(sortOrder = 20)))
        val existing = dao.getTracksForCrate(crate.id).toMutableList()
        if (index in existing.indices) {
            existing.removeAt(index)
            dao.replaceCrateTracks(crate.id, existing)
        }
        return updated
    }

    suspend fun startWave(seeds: List<String>, queue: List<String> = emptyList()): RotorBatch =
        api.startRotorSession(seeds, queue)

    suspend fun nextWaveTracks(sessionId: String, queue: List<String>): RotorBatch =
        api.getRotorSessionTracks(sessionId, queue)

    suspend fun sendWaveFeedback(
        sessionId: String,
        type: String,
        trackCompositeId: String? = null,
        totalPlayedSeconds: Double? = null,
        batchId: String? = null,
    ) = api.sendRotorFeedback(sessionId, type, trackCompositeId, totalPlayedSeconds, batchId)

    suspend fun resolvePlayableSource(track: Track): StreamSource {
        if (!track.localUri.isNullOrBlank()) {
            return StreamSource(
                url = track.localUri,
                codec = "local",
                bitrate = 0,
                quality = "local",
                isOffline = true,
            )
        }
        val offline = offlineManager.getLocalFileIfReady(track.id)
        if (offline != null) {
            return StreamSource(
                url = "file://${offline.localPath}",
                codec = offline.codec,
                bitrate = 0,
                quality = "offline",
                isOffline = true,
            )
        }
        val localMatch = LocalAudioScanner.findMatchingLocalTrack(track, _localDeviceTracks.value)
        if (localMatch?.localUri != null) {
            return StreamSource(
                url = localMatch.localUri,
                codec = "local",
                bitrate = 0,
                quality = "local",
                isOffline = true,
            )
        }
        return api.resolveStreamSource(track.id, prefs.settings.value.audioQuality)
    }

    suspend fun fetchLyrics(trackId: String): LyricsResult = api.getTrackLyrics(trackId)

    suspend fun search(query: String, type: String = "all"): GlobalSearchResults =
        api.search(query, type)

    suspend fun getArtistBriefInfo(artistId: Long): ArtistPageData =
        api.getArtistBriefInfo(artistId)

    suspend fun getArtistTracksPage(artistId: Long, page: Int, pageSize: Int = 50): List<Track> =
        api.getArtistTracksPage(artistId, page, pageSize)

    suspend fun reportPlayAudio(
        track: Track,
        totalPlayedSeconds: Double,
        endPositionSeconds: Double,
        fromCache: Boolean,
        crate: Crate?,
        playId: String = java.util.UUID.randomUUID().toString(),
    ) {
        if (track.id.startsWith("local_")) return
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
