package com.platter.music.playback

import com.platter.music.data.api.ChatAttachmentDto
import com.platter.music.data.api.ChatImageUploadResponseDto
import com.platter.music.data.api.ChatMessageDto
import com.platter.music.data.api.ChatMessagesPageDto
import com.platter.music.data.api.ChatReactionDto
import com.platter.music.data.api.ChatSummaryDto
import com.platter.music.data.api.CloudPlaybackSyncClient
import com.platter.music.data.api.CommonTrackDto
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
import com.platter.music.data.api.TrackCommentDto
import com.platter.music.data.api.YandexMusicApi
import com.platter.music.data.local.AppPreferences
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.platform.PlatformUiActions
import com.platter.music.platform.PlatterHaptic
import com.platter.music.ui.theme.PlatterStrings
import com.platter.music.ui.theme.RussianStrings
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IncomingReactionBurst(
    val id: Long,
    val fromUid: Long,
    val fromName: String,
    val fromAvatarUrl: String?,
    val emoji: String,
    val trackTitle: String,
    val createdAtMs: Long,
)

data class FriendsUiState(
    val me: FriendSelfProfileDto? = null,
    val friends: List<FriendSummaryDto> = emptyList(),
    val incoming: List<FriendRequestItemDto> = emptyList(),
    val outgoing: List<FriendRequestItemDto> = emptyList(),
    val inbox: List<FriendInboxItemDto> = emptyList(),
    val unreadInboxCount: Int = 0,
    val chats: List<ChatSummaryDto> = emptyList(),
    val activeChatId: Long? = null,
    val activeChatPage: ChatMessagesPageDto? = null,
    val isLoadingChat: Boolean = false,
    val searchResults: List<FriendSearchResultDto> = emptyList(),
    val trackCommentsByTrackId: Map<String, List<TrackCommentDto>> = emptyMap(),
    val loadingCommentTrackIds: Set<String> = emptySet(),
    val isLoading: Boolean = false,
    val isSearching: Boolean = false,
    val isUpdatingProfile: Boolean = false,
    val error: String? = null,
) {
    val unreadChatsCount: Int
        get() = chats.sumOf { it.unreadCount }

    val badgeCount: Int
        get() = incoming.size + unreadChatsCount + unreadInboxCount
}

data class FriendTopAlbumUi(
    val albumId: String,
    val title: String,
    val artistLine: String,
    val coverUri: String?,
    val plays: Int,
)

data class FriendLoadedProfile(
    val profile: FriendDetailProfileDto,
    val hydratedTopTracks: List<Track> = emptyList(),
    val hydratedCommonTracks: List<Pair<Track, CommonTrackDto>> = emptyList(),
    val hydratedTopAlbums: List<FriendTopAlbumUi> = emptyList(),
    val friendTrackPlays: Map<String, Int> = emptyMap(),
    val supplementalPlaylists: List<Crate> = emptyList(),
)

internal fun mergeFriendPresence(
    cur: FriendsUiState,
    uid: Long,
    online: Boolean?,
): FriendsUiState {
    val nextFriends = cur.friends.map { f ->
        if (f.uid != uid) {
            f
        } else {
            val nextOnline = online ?: f.isOnline
            f.copy(isOnline = nextOnline, nowPlaying = if (nextOnline) f.nowPlaying else null)
        }
    }
    val nextChats = cur.chats.map { c ->
        if (c.otherUid == uid) c.copy(isOnline = online ?: c.isOnline) else c
    }
    val nextPage = cur.activeChatPage?.let { page ->
        val nextMembers = page.members.map { m ->
            if (m.uid == uid) m.copy(isOnline = online ?: m.isOnline) else m
        }
        val nextChatSummary = if (page.chat.otherUid == uid) {
            page.chat.copy(isOnline = online ?: page.chat.isOnline)
        } else {
            page.chat.copy(isOnline = nextMembers.any { it.uid != cur.me?.uid && it.isOnline })
        }
        page.copy(chat = nextChatSummary, members = nextMembers)
    }
    return cur.copy(friends = nextFriends, chats = nextChats, activeChatPage = nextPage)
}

class FriendsController(
    private val friendsApi: FriendsApi,
    private val yandexApi: YandexMusicApi,
    cloudSyncClient: CloudPlaybackSyncClient,
    private val uiActions: PlatformUiActions? = null,
    private val prefs: AppPreferences? = null,
    private val deviceIdProvider: () -> String = { "" },
    private val isAppInForeground: () -> Boolean = { true },
    private val stringsProvider: () -> PlatterStrings = { RussianStrings },
    private val crateTrackIdsProvider: (suspend (Crate) -> List<String>)? = null,
    private val hydrateTracksByIds: (suspend (List<String>) -> List<Track>)? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(FriendsUiState())
    val state: StateFlow<FriendsUiState> = _state.asStateFlow()

    private val _reactionBursts = MutableSharedFlow<IncomingReactionBurst>(extraBufferCapacity = 16)
    val reactionBursts: SharedFlow<IncomingReactionBurst> = _reactionBursts.asSharedFlow()

    private var refreshDebounceJob: Job? = null
    private var presenceRefreshJob: Job? = null
    private var lastSyncedHash: Int = 0
    private var lastBaseSyncedHash: Int = 0
    private var lastLoadedAtMs: Long = 0L
    private var avatarResetByUser: Boolean = false

    init {
        val cachedUid = prefs?.settings?.value?.accountInfo?.uid?.takeIf { it > 0L }
        val cachedMe = cachedUid?.let { prefs.getCachedFriendProfile(it) }
        if (cachedMe != null) {
            _state.value = _state.value.copy(me = cachedMe)
        }
        scope.launch {
            cloudSyncClient.friendEvents.collect { ev ->
                val fcmRegistered = !uiActions?.getPushDeviceToken().isNullOrBlank()
                val shouldPostWsNotif = !isAppInForeground() && !fcmRegistered
                val evEventId = ev.eventId.ifBlank { null }
                when (ev.event) {
                    "reaction" -> {
                        val senderName = ev.fromName.ifBlank {
                            _state.value.friends.firstOrNull { it.uid == ev.uid }?.displayName ?: "Platter"
                        }
                        val senderAvatar = ev.fromAvatarUrl
                            ?: _state.value.friends.firstOrNull { it.uid == ev.uid }?.avatarUrl
                        _reactionBursts.tryEmit(
                            IncomingReactionBurst(
                                id = System.nanoTime(),
                                fromUid = ev.uid,
                                fromName = senderName,
                                fromAvatarUrl = senderAvatar,
                                emoji = ev.emoji.ifBlank { "🔥" },
                                trackTitle = ev.trackTitle,
                                createdAtMs = System.currentTimeMillis(),
                            ),
                        )
                        uiActions?.triggerHaptic(PlatterHaptic.REACTION_RECEIVED)
                    }
                    "track_comment" -> {
                        val tid = ev.trackId.trim()
                        if (tid.isNotEmpty() && _state.value.trackCommentsByTrackId.containsKey(tid)) {
                            scope.launch { loadTrackComments(tid, silent = true) }
                        }
                    }
                    "chat_message" -> {
                        if (shouldPostWsNotif) {
                            uiActions?.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                            val sender = ev.fromName.ifBlank { "Platter" }
                            uiActions?.showLocalNotification(
                                id = abs((evEventId ?: "chat_${ev.chatId}").hashCode()),
                                channel = "platter_chat",
                                title = sender,
                                body = ev.preview.ifBlank { "Новое сообщение" },
                                deepLink = if (ev.chatId > 0L) "platter://chat/${ev.chatId}" else "platter://open",
                                eventId = evEventId,
                                kind = "chat_message",
                                chatId = ev.chatId,
                                messageId = ev.messageId,
                                senderName = sender,
                            )
                        } else if (_state.value.activeChatId == ev.chatId && ev.chatId > 0L) {
                            uiActions?.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                        }
                    }
                    "pending", "request", "accepted" -> {
                        if (shouldPostWsNotif) {
                            uiActions?.showLocalNotification(
                                id = abs((evEventId ?: "req_${ev.uid}").hashCode()),
                                channel = "platter_social",
                                title = ev.fromName.ifBlank { "Platter" },
                                body = if (ev.event == "accepted") {
                                    "Принял(а) вашу заявку в друзья"
                                } else {
                                    "Новая заявка в друзья"
                                },
                                deepLink = "platter://friend/requests",
                                eventId = evEventId,
                                kind = if (ev.event == "accepted") "accepted" else "request",
                                requesterUid = ev.uid,
                            )
                        }
                    }
                    "inbox" -> {
                        if (shouldPostWsNotif && ev.roomCode.isNotBlank()) {
                            uiActions?.showLocalNotification(
                                id = abs((evEventId ?: "room_${ev.roomCode}").hashCode()),
                                channel = "platter_social",
                                title = ev.fromName.ifBlank { "Platter" },
                                body = "Приглашение в комнату ${ev.roomCode}",
                                deepLink = "platter://room/${ev.roomCode}",
                                eventId = evEventId,
                                kind = "room_invite",
                                roomCode = ev.roomCode,
                            )
                        }
                    }
                    "chat_read" -> {
                        if (ev.chatId > 0L) {
                            uiActions?.cancelChatNotification(ev.chatId)
                            _state.update { cur ->
                                cur.copy(
                                    chats = cur.chats.map { c ->
                                        if (c.id == ev.chatId) c.copy(unreadCount = 0) else c
                                    },
                                )
                            }
                        }
                    }
                    "presence" -> {
                        _state.update { cur -> mergeFriendPresence(cur, ev.uid, ev.online) }
                        if (ev.online != false && isAppInForeground()) {
                            presenceRefreshJob?.cancel()
                            presenceRefreshJob = scope.launch {
                                delay(450L)
                                if (isAppInForeground()) {
                                    refreshAll(silent = true, includeInbox = false)
                                }
                            }
                        }
                    }
                }
                if (ev.event != "presence" && ev.event != "chat_read" && isAppInForeground()) {
                    refreshDebounceJob?.cancel()
                    refreshDebounceJob = scope.launch {
                        delay(220L)
                        if (!isAppInForeground()) return@launch
                        refreshAll(silent = true)
                        val openChat = _state.value.activeChatId
                        if (openChat != null && (ev.chatId == openChat || ev.event == "chat_message" || ev.event == "chat_message_deleted" || ev.event == "chat_reaction" || ev.event == "chat_updated")) {
                            loadChat(openChat, silent = true)
                        }
                    }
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
            val chatsResp = runCatching { friendsApi.getChats() }.getOrNull()
            val inboxResp = if (includeInbox) {
                runCatching { friendsApi.getInbox() }.getOrNull()
            } else {
                null
            }
            lastLoadedAtMs = System.currentTimeMillis()
            applyLoadedMe(overview.me)
            chatsResp?.forEach { c ->
                if (c.unreadCount == 0) {
                    uiActions?.cancelChatNotification(c.id)
                }
            }
            _state.update { cur ->
                cur.copy(
                    me = overview.me,
                    friends = overview.friends,
                    incoming = overview.incoming,
                    outgoing = overview.outgoing,
                    inbox = inboxResp?.items ?: cur.inbox,
                    unreadInboxCount = inboxResp?.unreadCount ?: overview.unreadInboxCount,
                    chats = chatsResp ?: cur.chats,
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

    fun registerCurrentPushToken() {
        val tok = uiActions?.getPushDeviceToken()?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val devId = deviceIdProvider().trim().takeIf { it.isNotEmpty() } ?: return
        scope.launch {
            runCatching { friendsApi.registerPushToken(devId, tok, "android") }
        }
    }

    private fun applyLoadedMe(profile: FriendSelfProfileDto) {
        if (!profile.avatarUrl.isNullOrBlank()) {
            avatarResetByUser = false
        }
        prefs?.saveCachedFriendProfile(profile)
        _state.update { it.copy(me = profile) }
    }

    fun resetSession() {
        refreshDebounceJob?.cancel()
        refreshDebounceJob = null
        presenceRefreshJob?.cancel()
        presenceRefreshJob = null
        lastSyncedHash = 0
        lastBaseSyncedHash = 0
        lastLoadedAtMs = 0L
        avatarResetByUser = false
        prefs?.clearCachedFriendProfile()
        _state.value = FriendsUiState()
    }

    fun clearActiveChat() {
        _state.update { it.copy(activeChatId = null, activeChatPage = null) }
    }

    fun syncMyProfileAndPlaylists(
        displayName: String?,
        accountUid: Long?,
        crates: List<Crate>,
        defaultAvatarUrl: String? = null,
    ) {
        if (accountUid == null || accountUid <= 0L) return
        if (_state.value.me == null || _state.value.me?.uid != accountUid) {
            prefs?.getCachedFriendProfile(accountUid)?.let { cached ->
                _state.update { cur -> if (cur.me == null || cur.me.uid != accountUid) cur.copy(me = cached) else cur }
            }
        }
        scope.launch {
            syncMyProfileAndPlaylistsSuspend(
                displayName = displayName,
                accountUid = accountUid,
                crates = crates,
                defaultAvatarUrl = defaultAvatarUrl,
            )
        }
    }

    internal suspend fun syncMyProfileAndPlaylistsSuspend(
        displayName: String?,
        accountUid: Long?,
        crates: List<Crate>,
        defaultAvatarUrl: String? = null,
    ) {
        if (accountUid == null || accountUid <= 0L) return
        val cleanName = displayName?.trim()?.takeIf { it.isNotEmpty() }
        val cleanDefaultAvatar = defaultAvatarUrl?.trim()?.takeIf { it.isNotEmpty() }
        val candidateCrates = buildList {
            crates.firstOrNull { it.type == CrateType.LIKES }?.let { add(it to true) }
            crates.forEach { c ->
                val kind = c.kind ?: return@forEach
                val owner = c.ownerUid ?: accountUid
                if (c.type == CrateType.USER_PLAYLIST && kind > 0 && owner == accountUid) {
                    add(c to false)
                }
            }
        }
        val baseSig = accountUid.hashCode() * 31 + candidateCrates.map {
            it.first.id to it.first.revision to it.first.trackCount
        }.hashCode()
        if (baseSig == lastBaseSyncedHash && lastSyncedHash != 0) return
        val syncablePlaylists = candidateCrates.take(30).map { (c, isLikes) ->
            val kind = if (isLikes) 3 else (c.kind ?: 0)
            val owner = if (isLikes) accountUid else (c.ownerUid ?: accountUid)
            val uuid = c.seeds.firstOrNull { it.startsWith("uuid:") }?.removePrefix("uuid:")
            val ids = crateTrackIdsProvider?.invoke(c)?.take(300).orEmpty()
            SyncedPlaylistDto(
                kind = kind,
                ownerUid = owner,
                title = c.title.ifBlank { if (isLikes) "Мне нравится" else "Playlist" },
                coverUri = c.coverUri,
                trackCount = c.trackCount,
                isLikes = isLikes,
                playlistUuid = uuid,
                trackIds = ids,
            )
        }
        val sig = baseSig * 31 + syncablePlaylists.sumOf { it.trackIds.size }
        if (sig == lastSyncedHash) {
            lastBaseSyncedHash = baseSig
            return
        }
        lastSyncedHash = sig
        lastBaseSyncedHash = baseSig
        // Never send Yandex displayName/avatarUrl during playlist sync; custom Platter profile has priority.
        val updatedMe = runCatching {
            friendsApi.updateProfile(
                FriendProfileUpdateBody(
                    displayName = null,
                    avatarUrl = null,
                    playlists = syncablePlaylists,
                ),
            )
        }.onFailure {
            lastSyncedHash = 0
        lastBaseSyncedHash = 0
        }.getOrNull() ?: return

        applyLoadedMe(updatedMe)

        // Seed Yandex defaults ONLY if the server profile has blank displayName or blank avatarUrl.
        val seedName = if (updatedMe.displayName.isBlank()) cleanName else null
        val seedAvatar = if (updatedMe.avatarUrl.isNullOrBlank() && !avatarResetByUser) cleanDefaultAvatar else null
        if (seedName != null || seedAvatar != null) {
            runCatching {
                friendsApi.updateProfile(
                    FriendProfileUpdateBody(
                        displayName = seedName,
                        avatarUrl = seedAvatar,
                    ),
                )
            }.onSuccess { seededMe ->
                applyLoadedMe(seededMe)
            }
        }
    }

    suspend fun uploadMyAvatar(jpegBytes: ByteArray): Result<FriendSelfProfileDto> {
        _state.update { it.copy(isUpdatingProfile = true, error = null) }
        return runCatching {
            val updated = friendsApi.uploadAvatar(jpegBytes)
            avatarResetByUser = false
            applyLoadedMe(updated)
            _state.update { it.copy(isUpdatingProfile = false) }
            uiActions?.triggerHaptic(PlatterHaptic.SUCCESS)
            updated
        }.onFailure { err ->
            _state.update { it.copy(isUpdatingProfile = false, error = err.message) }
        }
    }

    suspend fun resetMyAvatar(fallbackAvatarUrl: String?): Result<FriendSelfProfileDto> {
        _state.update { it.copy(isUpdatingProfile = true, error = null) }
        return runCatching {
            avatarResetByUser = fallbackAvatarUrl.isNullOrBlank()
            val updated = friendsApi.deleteAvatar(fallbackAvatarUrl)
            applyLoadedMe(updated)
            _state.update { it.copy(isUpdatingProfile = false) }
            uiActions?.triggerHaptic(PlatterHaptic.LIGHT_TAP)
            updated
        }.onFailure { err ->
            _state.update { it.copy(isUpdatingProfile = false, error = err.message) }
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
            applyLoadedMe(updated)
            _state.update { it.copy(isUpdatingProfile = false) }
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
            applyLoadedMe(updated)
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
        uiActions?.triggerHaptic(PlatterHaptic.SUCCESS)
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
        val topMissingIds = profile.topTracks
            .filter { it.title.isBlank() && !it.trackId.startsWith("local_") }
            .map { it.trackId }
        val commonIds = profile.commonTracks
            .filter { !it.trackId.startsWith("local_") }
            .map { it.trackId }
        val idsToHydrate = (topMissingIds + commonIds).distinct()
        val hydratedById = if (idsToHydrate.isNotEmpty()) {
            val hydrator = hydrateTracksByIds
            val list = if (hydrator != null) {
                runCatching { hydrator(idsToHydrate) }.getOrDefault(emptyList())
            } else {
                runCatching { yandexApi.getTracksByIds(idsToHydrate) }.getOrDefault(emptyList())
            }
            list.associateBy { it.id }
        } else {
            emptyMap()
        }
        val friendPlaysById = LinkedHashMap<String, Int>(profile.topTracks.size)
        val resolvedTracks = profile.topTracks.mapNotNull { tt ->
            friendPlaysById[tt.trackId] = tt.plays
            val fetched = hydratedById[tt.trackId]
            if (fetched != null) {
                fetched.copy(playCount = 0)
            } else if (tt.title.isNotBlank()) {
                Track(
                    id = tt.trackId,
                    albumId = tt.albumId,
                    title = tt.title,
                    artists = tt.artists,
                    durationMs = 0L,
                    coverUri = tt.coverUri,
                    playCount = 0,
                )
            } else {
                null
            }
        }
        val resolvedCommon = profile.commonTracks.mapNotNull { ct ->
            hydratedById[ct.trackId]?.copy(playCount = 0)?.let { tr -> tr to ct }
        }
        val tracksByAlbumId = resolvedTracks.filter { !it.albumId.isNullOrBlank() }.groupBy { it.albumId!! }
        val resolvedAlbums = profile.topAlbums.mapNotNull { ca ->
            val albId = ca.albumId.trim()
            if (albId.isBlank()) return@mapNotNull null
            val matchingTrack = tracksByAlbumId[albId]?.firstOrNull()
            FriendTopAlbumUi(
                albumId = albId,
                title = matchingTrack?.albumTitle?.takeIf { it.isNotBlank() }
                    ?: matchingTrack?.title?.takeIf { it.isNotBlank() }
                    ?: albId,
                artistLine = matchingTrack?.artists.orEmpty(),
                coverUri = ca.coverUri ?: matchingTrack?.coverUri,
                plays = ca.plays,
            )
        }
        FriendLoadedProfile(
            profile = profile,
            hydratedTopTracks = resolvedTracks,
            hydratedCommonTracks = resolvedCommon,
            hydratedTopAlbums = resolvedAlbums,
            friendTrackPlays = friendPlaysById,
            supplementalPlaylists = emptyList(),
        )
    }

    suspend fun loadUserPublicProfile(targetUid: Long): Result<com.platter.music.data.api.UserPublicProfileDto> =
        runCatching { friendsApi.getUserPublicProfile(targetUid) }

    suspend fun sendFriendRequestToUid(targetUid: Long): Result<String> = runCatching {
        val ack = friendsApi.sendRequest(targetUid = targetUid, query = null)
        refreshAll(silent = true, includeInbox = false)
        ack.status
    }

    suspend fun openDmChat(friendUid: Long): Result<ChatSummaryDto> = runCatching {
        val summary = friendsApi.openDmChat(friendUid)
        loadChat(summary.id, silent = false)
        refreshAll(silent = true, includeInbox = false)
        summary
    }

    suspend fun createGroupChat(title: String, memberUids: List<Long>): Result<ChatSummaryDto> = runCatching {
        val summary = friendsApi.createGroupChat(title, memberUids)
        loadChat(summary.id, silent = false)
        refreshAll(silent = true, includeInbox = false)
        uiActions?.triggerHaptic(PlatterHaptic.SUCCESS)
        summary
    }

    suspend fun loadChat(chatId: Long, silent: Boolean = false): Result<ChatMessagesPageDto> {
        if (!silent) {
            _state.update { it.copy(activeChatId = chatId, isLoadingChat = true) }
        }
        uiActions?.cancelChatNotification(chatId)
        return runCatching {
            val page = friendsApi.getChatMessages(chatId)
            val maxMsgId = page.messages.maxOfOrNull { it.id } ?: 0L
            if (maxMsgId > 0L) {
                runCatching { friendsApi.markChatRead(chatId, maxMsgId) }
            }
            uiActions?.cancelChatNotification(chatId)
            _state.update { cur ->
                val updatedChats = cur.chats.map { c ->
                    if (c.id == chatId) page.chat.copy(unreadCount = 0) else c
                }
                val finalChats = if (updatedChats.any { it.id == chatId }) updatedChats else listOf(page.chat.copy(unreadCount = 0)) + updatedChats
                cur.copy(
                    activeChatId = chatId,
                    activeChatPage = page,
                    chats = finalChats,
                    isLoadingChat = false,
                )
            }
            page
        }.onFailure { err ->
            if (!silent) {
                _state.update { it.copy(isLoadingChat = false, error = err.message) }
            }
        }
    }

    fun closeChat() {
        _state.update { it.copy(activeChatId = null, activeChatPage = null, isLoadingChat = false) }
    }

    fun getChatDraft(chatId: Long): String = prefs?.getChatDraft(chatId).orEmpty()

    fun saveChatDraft(chatId: Long, text: String) {
        prefs?.setChatDraft(chatId, text)
    }

    fun markTrackListenedLocally(trackId: String) {
        val cleanId = trackId.trim()
        if (cleanId.isEmpty()) return
        val myUid = _state.value.me?.uid
        _state.update { cur ->
            val page = cur.activeChatPage ?: return@update cur
            var changed = false
            val updatedMsgs = page.messages.map { m ->
                val att = m.attachment
                if (att != null && att.type == "track" && att.id == cleanId && m.listened != true) {
                    changed = true
                    val nextUids = if (myUid != null && myUid !in m.listenedByUids) {
                        m.listenedByUids + myUid
                    } else {
                        m.listenedByUids
                    }
                    m.copy(listened = true, listenedByUids = nextUids)
                } else {
                    m
                }
            }
            if (!changed) cur else cur.copy(activeChatPage = page.copy(messages = updatedMsgs))
        }
    }

    suspend fun sendChatMessage(
        chatId: Long,
        text: String,
        attachment: ChatAttachmentDto? = null,
        replyToMessageId: Long? = null,
    ): Result<ChatMessageDto> = runCatching {
        val msg = friendsApi.sendChatMessage(chatId, text, attachment, replyToMessageId)
        prefs?.setChatDraft(chatId, "")
        uiActions?.triggerHaptic(PlatterHaptic.MESSAGE_SENT)
        _state.update { cur ->
            val nextPage = cur.activeChatPage?.let { page ->
                if (page.chat.id == chatId) {
                    val merged = (listOf(msg) + page.messages).distinctBy { it.id }
                    page.copy(
                        chat = page.chat.copy(lastMessage = msg, updatedAtMs = msg.createdAtMs, unreadCount = 0),
                        messages = merged,
                    )
                } else {
                    page
                }
            }
            val nextChats = cur.chats.map { c ->
                if (c.id == chatId) c.copy(lastMessage = msg, updatedAtMs = msg.createdAtMs, unreadCount = 0) else c
            }.sortedByDescending { it.updatedAtMs }
            cur.copy(activeChatPage = nextPage, chats = nextChats)
        }
        msg
    }

    suspend fun deleteChatMessage(chatId: Long, messageId: Long): Result<Unit> = runCatching {
        friendsApi.deleteChatMessage(chatId, messageId)
        _state.update { cur ->
            val nextPage = cur.activeChatPage?.let { page ->
                if (page.chat.id == chatId) {
                    val remaining = page.messages.filterNot { it.id == messageId }
                    page.copy(
                        chat = page.chat.copy(lastMessage = remaining.firstOrNull()),
                        messages = remaining,
                    )
                } else {
                    page
                }
            }
            val nextChats = cur.chats.map { c ->
                if (c.id == chatId && c.lastMessage?.id == messageId) {
                    c.copy(lastMessage = nextPage?.messages?.firstOrNull())
                } else {
                    c
                }
            }
            cur.copy(activeChatPage = nextPage, chats = nextChats)
        }
        uiActions?.triggerHaptic(PlatterHaptic.LIGHT_TAP)
    }

    suspend fun toggleChatMessageReaction(
        chatId: Long,
        messageId: Long,
        emoji: String,
    ): Result<List<ChatReactionDto>> = runCatching {
        val reactions = friendsApi.toggleChatMessageReaction(chatId, messageId, emoji)
        _state.update { cur ->
            val nextPage = cur.activeChatPage?.let { page ->
                if (page.chat.id == chatId) {
                    page.copy(
                        messages = page.messages.map { m ->
                            if (m.id == messageId) m.copy(reactions = reactions) else m
                        },
                    )
                } else {
                    page
                }
            }
            cur.copy(activeChatPage = nextPage)
        }
        uiActions?.triggerHaptic(PlatterHaptic.LIGHT_TAP)
        reactions
    }

    suspend fun uploadChatAvatar(chatId: Long, jpegBytes: ByteArray): Result<ChatSummaryDto> = runCatching {
        val updated = friendsApi.uploadChatAvatar(chatId, jpegBytes)
        applyUpdatedChatSummary(updated)
        updated
    }

    suspend fun uploadChatImage(chatId: Long, imageBytes: ByteArray): Result<ChatImageUploadResponseDto> = runCatching {
        friendsApi.uploadChatImage(chatId, imageBytes)
    }

    suspend fun updateGroupChat(chatId: Long, title: String): Result<ChatSummaryDto> = runCatching {
        val updated = friendsApi.updateGroupChat(chatId, title)
        applyUpdatedChatSummary(updated)
        updated
    }

    suspend fun addGroupMembers(chatId: Long, memberUids: List<Long>): Result<ChatSummaryDto> = runCatching {
        val updated = friendsApi.addGroupMembers(chatId, memberUids)
        applyUpdatedChatSummary(updated)
        loadChat(chatId, silent = true)
        updated
    }

    suspend fun updateGroupMemberRole(chatId: Long, targetUid: Long, role: String): Result<Unit> = runCatching {
        friendsApi.updateGroupMemberRole(chatId, targetUid, role)
        loadChat(chatId, silent = true)
    }

    suspend fun kickGroupMember(chatId: Long, targetUid: Long): Result<Unit> = runCatching {
        friendsApi.kickGroupMember(chatId, targetUid)
        loadChat(chatId, silent = true)
    }

    suspend fun bindGroupRoom(chatId: Long, roomCode: String?): Result<ChatSummaryDto> = runCatching {
        val updated = friendsApi.bindGroupRoom(chatId, roomCode)
        applyUpdatedChatSummary(updated)
        loadChat(chatId, silent = true)
        updated
    }

    private fun applyUpdatedChatSummary(updated: ChatSummaryDto) {
        _state.update { cur ->
            val nextChats = cur.chats.map { c -> if (c.id == updated.id) updated else c }
            val nextPage = cur.activeChatPage?.let { page ->
                if (page.chat.id == updated.id) page.copy(chat = updated) else page
            }
            cur.copy(chats = nextChats, activeChatPage = nextPage)
        }
    }

    suspend fun shareAttachmentToTarget(
        chatId: Long?,
        friendUid: Long?,
        text: String,
        attachment: ChatAttachmentDto,
    ): Result<Unit> = try {
        val targetChatId = chatId ?: friendsApi.openDmChat(
            requireNotNull(friendUid) { "friendUid or chatId required" },
        ).id
        sendChatMessage(targetChatId, text, attachment).getOrThrow()
        refreshAll(silent = true, includeInbox = false)
        Result.success(Unit)
    } catch (ce: kotlinx.coroutines.CancellationException) {
        throw ce
    } catch (t: Throwable) {
        Result.failure(t)
    }

    suspend fun leaveChat(chatId: Long): Result<Unit> = runCatching {
        friendsApi.leaveChat(chatId)
        _state.update { cur ->
            cur.copy(
                activeChatId = if (cur.activeChatId == chatId) null else cur.activeChatId,
                activeChatPage = if (cur.activeChatId == chatId) null else cur.activeChatPage,
                chats = cur.chats.filterNot { it.id == chatId },
            )
        }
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
        refreshAll(silent = true, includeInbox = false)
    }

    suspend fun sendReaction(
        friendUid: Long,
        emoji: String,
        trackId: String?,
        trackTitle: String,
    ): Result<Unit> = runCatching {
        friendsApi.sendReaction(friendUid, emoji, trackId, trackTitle)
        uiActions?.triggerHaptic(PlatterHaptic.SUCCESS)
    }

    suspend fun inviteToRoom(friendUid: Long, roomCode: String): Result<Unit> = runCatching {
        friendsApi.inviteToRoom(friendUid, roomCode)
    }

    suspend fun loadTrackComments(trackId: String, silent: Boolean = true): Result<List<TrackCommentDto>> {
        val cleanTid = trackId.trim()
        if (cleanTid.isEmpty() || cleanTid.startsWith("local_")) return Result.success(emptyList())
        if (!silent) {
            _state.update { it.copy(loadingCommentTrackIds = it.loadingCommentTrackIds + cleanTid) }
        }
        return runCatching {
            val resp = friendsApi.getTrackComments(cleanTid)
            _state.update { cur ->
                cur.copy(
                    trackCommentsByTrackId = putBoundedComments(cur.trackCommentsByTrackId, cleanTid, resp.comments),
                    loadingCommentTrackIds = cur.loadingCommentTrackIds - cleanTid,
                )
            }
            resp.comments
        }.onFailure {
            if (!silent) {
                _state.update { cur -> cur.copy(loadingCommentTrackIds = cur.loadingCommentTrackIds - cleanTid) }
            }
        }
    }

    suspend fun postTrackComment(track: Track, body: String): Result<TrackCommentDto> {
        val cleanBody = body.trim()
        if (track.id.startsWith("local_") || cleanBody.isEmpty()) {
            return Result.failure(IllegalArgumentException("Empty or local track"))
        }
        return runCatching {
            val comment = friendsApi.postTrackComment(track, cleanBody)
            _state.update { cur ->
                val existing = cur.trackCommentsByTrackId[track.id].orEmpty()
                val next = (listOf(comment) + existing).distinctBy { it.id }
                cur.copy(trackCommentsByTrackId = putBoundedComments(cur.trackCommentsByTrackId, track.id, next))
            }
            uiActions?.triggerHaptic(PlatterHaptic.MESSAGE_SENT)
            comment
        }
    }

    suspend fun deleteTrackComment(trackId: String, commentId: Long): Result<Unit> {
        val cleanTid = trackId.trim()
        return runCatching {
            friendsApi.deleteTrackComment(cleanTid, commentId)
            _state.update { cur ->
                val existing = cur.trackCommentsByTrackId[cleanTid].orEmpty()
                cur.copy(
                    trackCommentsByTrackId = putBoundedComments(cur.trackCommentsByTrackId, cleanTid, existing.filterNot { it.id == commentId }),
                )
            }
            uiActions?.triggerHaptic(PlatterHaptic.LIGHT_TAP)
        }
    }

    private fun putBoundedComments(
        existing: Map<String, List<TrackCommentDto>>,
        trackId: String,
        comments: List<TrackCommentDto>,
    ): Map<String, List<TrackCommentDto>> {
        val next = LinkedHashMap<String, List<TrackCommentDto>>(existing.size + 1)
        next.putAll(existing)
        next.remove(trackId)
        next[trackId] = comments
        while (next.size > 64) {
            val it = next.entries.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            } else {
                break
            }
        }
        return next
    }
}
