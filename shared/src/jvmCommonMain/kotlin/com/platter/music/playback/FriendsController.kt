package com.platter.music.playback

import com.platter.music.data.api.CloudPlaybackSyncClient
import com.platter.music.data.api.FriendDetailProfileDto
import com.platter.music.data.api.FriendInboxItemDto
import com.platter.music.data.api.FriendPrivacySettings
import com.platter.music.data.api.FriendProfileUpdateBody
import com.platter.music.data.api.FriendRequestItemDto
import com.platter.music.data.api.FriendSearchResultDto
import com.platter.music.data.api.FriendSelfProfileDto
import com.platter.music.data.api.FriendSummaryDto
import com.platter.music.data.api.FriendsApi
import com.platter.music.data.api.FriendsApiException
import com.platter.music.data.api.SyncedPlaylistDto
import com.platter.music.data.api.YandexMusicApi
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FriendsUiState(
    val me: FriendSelfProfileDto? = null,
    val friends: List<FriendSummaryDto> = emptyList(),
    val incoming: List<FriendRequestItemDto> = emptyList(),
    val outgoing: List<FriendRequestItemDto> = emptyList(),
    val inbox: List<FriendInboxItemDto> = emptyList(),
    val unreadInboxCount: Int = 0,
    val searchResults: List<FriendSearchResultDto> = emptyList(),
    val isLoading: Boolean = false,
    val isSearching: Boolean = false,
    val isUpdatingProfile: Boolean = false,
    val error: String? = null,
) {
    val badgeCount: Int
        get() = incoming.size + unreadInboxCount
}

data class FriendLoadedProfile(
    val profile: FriendDetailProfileDto,
    val hydratedTopTracks: List<Track> = emptyList(),
    val supplementalPlaylists: List<Crate> = emptyList(),
)

class FriendsController(
    private val friendsApi: FriendsApi,
    private val yandexApi: YandexMusicApi,
    cloudSyncClient: CloudPlaybackSyncClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(FriendsUiState())
    val state: StateFlow<FriendsUiState> = _state.asStateFlow()

    private var refreshDebounceJob: Job? = null
    private var lastSyncedHash: Int = 0
    private var lastLoadedAtMs: Long = 0L

    init {
        scope.launch {
            cloudSyncClient.friendEvents.collect {
                refreshDebounceJob?.cancel()
                refreshDebounceJob = scope.launch {
                    delay(350L)
                    refreshAll(silent = true)
                }
            }
        }
    }

    suspend fun refreshAll(silent: Boolean = false, includeInbox: Boolean = true): Result<Unit> {
        if (!silent) {
            _state.update { it.copy(isLoading = true, error = null) }
        }
        return runCatching {
            val overview = friendsApi.getOverview()
            val inboxResp = if (includeInbox) {
                runCatching { friendsApi.getInbox() }.getOrNull()
            } else {
                null
            }
            lastLoadedAtMs = System.currentTimeMillis()
            _state.update { cur ->
                cur.copy(
                    me = overview.me,
                    friends = overview.friends,
                    incoming = overview.incoming,
                    outgoing = overview.outgoing,
                    inbox = inboxResp?.items ?: cur.inbox,
                    unreadInboxCount = inboxResp?.unreadCount ?: overview.unreadInboxCount,
                    isLoading = false,
                    error = null,
                )
            }
        }.onFailure { err ->
            if (!silent) {
                _state.update { it.copy(isLoading = false, error = err.message) }
            }
        }
    }

    suspend fun ensureFresh(minIntervalMs: Long = 20_000L) {
        if (_state.value.me == null || System.currentTimeMillis() - lastLoadedAtMs >= minIntervalMs) {
            refreshAll(silent = _state.value.me != null)
        }
    }

    fun resetSession() {
        lastSyncedHash = 0
        lastLoadedAtMs = 0L
        _state.value = FriendsUiState()
    }

    fun syncMyProfileAndPlaylists(
        displayName: String?,
        accountUid: Long?,
        crates: List<Crate>,
    ) {
        if (accountUid == null || accountUid <= 0L) return
        val cleanName = displayName?.trim()?.takeIf { it.isNotEmpty() }
        val syncablePlaylists = buildList {
            crates.firstOrNull { it.type == CrateType.LIKES }?.let { likes ->
                add(
                    SyncedPlaylistDto(
                        kind = 3,
                        ownerUid = accountUid,
                        title = likes.title.ifBlank { "Мне нравится" },
                        coverUri = likes.coverUri,
                        trackCount = likes.trackCount,
                        isLikes = true,
                    ),
                )
            }
            crates.forEach { c ->
                val kind = c.kind ?: return@forEach
                val owner = c.ownerUid ?: accountUid
                if (c.type == CrateType.USER_PLAYLIST && kind > 0 && owner == accountUid) {
                    add(
                        SyncedPlaylistDto(
                            kind = kind,
                            ownerUid = owner,
                            title = c.title.ifBlank { "Playlist" },
                            coverUri = c.coverUri,
                            trackCount = c.trackCount,
                            isLikes = false,
                        ),
                    )
                }
            }
        }
        val sig = (cleanName ?: "").hashCode() * 31 + syncablePlaylists.hashCode()
        if (sig == lastSyncedHash) return
        lastSyncedHash = sig
        scope.launch {
            runCatching {
                friendsApi.updateProfile(
                    FriendProfileUpdateBody(
                        displayName = cleanName,
                        playlists = syncablePlaylists,
                    ),
                )
            }.onSuccess { updatedMe ->
                _state.update { it.copy(me = updatedMe) }
            }.onFailure {
                lastSyncedHash = 0
            }
        }
    }

    suspend fun updateProfile(displayName: String?, handle: String?): Result<FriendSelfProfileDto> {
        _state.update { it.copy(isUpdatingProfile = true, error = null) }
        return runCatching {
            val updated = friendsApi.updateProfile(
                FriendProfileUpdateBody(
                    displayName = displayName?.trim(),
                    handle = handle?.trim(),
                ),
            )
            _state.update { it.copy(me = updated, isUpdatingProfile = false) }
            updated
        }.onFailure { err ->
            _state.update {
                val msg = if (err is FriendsApiException && err.detail == "handle_taken") "handle_taken" else err.message
                it.copy(isUpdatingProfile = false, error = msg)
            }
        }
    }

    suspend fun updatePrivacy(privacy: FriendPrivacySettings): Result<FriendSelfProfileDto> {
        val prevMe = _state.value.me
        if (prevMe != null) {
            _state.update {
                it.copy(me = prevMe.copy(privacy = privacy, hiddenPlaylistKinds = privacy.hiddenPlaylistKinds))
            }
        }
        return runCatching {
            val updated = friendsApi.updateProfile(FriendProfileUpdateBody(privacy = privacy))
            _state.update { it.copy(me = updated) }
            updated
        }.onFailure { err ->
            if (prevMe != null) {
                _state.update { it.copy(me = prevMe, error = err.message) }
            }
        }
    }

    suspend fun toggleHiddenPlaylist(kind: Int): Result<FriendSelfProfileDto> {
        val curPrivacy = _state.value.me?.privacy ?: FriendPrivacySettings()
        val nextHidden = if (kind in curPrivacy.hiddenPlaylistKinds) {
            curPrivacy.hiddenPlaylistKinds - kind
        } else {
            curPrivacy.hiddenPlaylistKinds + kind
        }
        return updatePrivacy(curPrivacy.copy(hiddenPlaylistKinds = nextHidden))
    }

    suspend fun searchUsers(query: String): Result<List<FriendSearchResultDto>> {
        val q = query.trim()
        if (q.isEmpty()) {
            _state.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return Result.success(emptyList())
        }
        _state.update { it.copy(isSearching = true) }
        return runCatching {
            val res = friendsApi.searchUsers(q)
            _state.update { it.copy(searchResults = res, isSearching = false) }
            res
        }.onFailure {
            _state.update { it.copy(isSearching = false) }
        }
    }

    suspend fun sendRequest(targetUid: Long?, query: String?): Result<String> {
        return runCatching {
            val ack = friendsApi.sendRequest(targetUid, query)
            refreshAll(silent = true, includeInbox = false)
            _state.update { cur ->
                val updatedSearch = cur.searchResults.map { item ->
                    if (item.uid == ack.targetUid) {
                        item.copy(relation = if (ack.status == "accepted") "friend" else "outgoing")
                    } else {
                        item
                    }
                }
                cur.copy(searchResults = updatedSearch)
            }
            ack.status
        }
    }

    suspend fun acceptRequest(requesterUid: Long): Result<Unit> = runCatching {
        friendsApi.acceptRequest(requesterUid)
        refreshAll(silent = true)
    }

    suspend fun declineRequest(otherUid: Long): Result<Unit> = runCatching {
        friendsApi.declineOrCancel(otherUid)
        refreshAll(silent = true, includeInbox = false)
    }

    suspend fun removeFriend(friendUid: Long): Result<Unit> = runCatching {
        friendsApi.removeFriend(friendUid)
        refreshAll(silent = true, includeInbox = false)
    }

    suspend fun loadFriendProfile(friendUid: Long): Result<FriendLoadedProfile> = runCatching {
        val profile = friendsApi.getFriendProfile(friendUid)
        val missingTitleIds = profile.topTracks
            .filter { it.title.isBlank() && !it.trackId.startsWith("local_") }
            .map { it.trackId }
            .distinct()
        val hydratedById = if (missingTitleIds.isNotEmpty()) {
            runCatching { yandexApi.getTracksByIds(missingTitleIds) }
                .getOrDefault(emptyList())
                .associateBy { it.id }
        } else {
            emptyMap()
        }
        val resolvedTracks = profile.topTracks.mapNotNull { tt ->
            val fetched = hydratedById[tt.trackId]
            if (fetched != null) {
                fetched.copy(playCount = tt.plays)
            } else if (tt.title.isNotBlank()) {
                Track(
                    id = tt.trackId,
                    albumId = tt.albumId,
                    title = tt.title,
                    artists = tt.artists,
                    durationMs = 0L,
                    coverUri = tt.coverUri,
                    playCount = tt.plays,
                )
            } else {
                null
            }
        }
        FriendLoadedProfile(
            profile = profile,
            hydratedTopTracks = resolvedTracks,
            supplementalPlaylists = emptyList(),
        )
    }

    suspend fun markInboxRead() {
        if (_state.value.unreadInboxCount == 0 && _state.value.inbox.all { it.isRead }) return
        _state.update { cur ->
            cur.copy(
                unreadInboxCount = 0,
                inbox = cur.inbox.map { it.copy(isRead = true) },
            )
        }
        runCatching { friendsApi.markInboxRead() }
    }

    suspend fun shareTrack(friendUid: Long, track: Track, message: String): Result<Unit> = runCatching {
        friendsApi.shareTrack(friendUid, track, message)
    }

    suspend fun sendReaction(
        friendUid: Long,
        emoji: String,
        trackId: String?,
        trackTitle: String,
    ): Result<Unit> = runCatching {
        friendsApi.sendReaction(friendUid, emoji, trackId, trackTitle)
    }

    suspend fun inviteToRoom(friendUid: Long, roomCode: String): Result<Unit> = runCatching {
        friendsApi.inviteToRoom(friendUid, roomCode)
    }
}
