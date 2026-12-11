package com.platter.music.playback

import com.platter.music.data.api.ChatAttachmentDto
import com.platter.music.data.api.ChatMessageDto
import com.platter.music.data.api.ChatMessagesPageDto
import com.platter.music.data.api.ChatReactionDto
import com.platter.music.data.api.ChatSummaryDto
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
    val isLoading: Boolean = false,
    val isSearching: Boolean = false,
    val isUpdatingProfile: Boolean = false,
    val error: String? = null,
) {
    val unreadChatsCount: Int
        get() = chats.sumOf { it.unreadCount }

    val badgeCount: Int
        get() = incoming.size + unreadChatsCount
}

data class FriendLoadedProfile(
    val profile: FriendDetailProfileDto,
    val hydratedTopTracks: List<Track> = emptyList(),
    val friendTrackPlays: Map<String, Int> = emptyMap(),
    val supplementalPlaylists: List<Crate> = emptyList(),
)

class FriendsController(
    private val friendsApi: FriendsApi,
    private val yandexApi: YandexMusicApi,
    cloudSyncClient: CloudPlaybackSyncClient,
    private val uiActions: PlatformUiActions? = null,
    private val prefs: AppPreferences? = null,
    private val deviceIdProvider: () -> String = { "" },
    private val isAppInForeground: () -> Boolean = { true },
    private val stringsProvider: () -> PlatterStrings = { RussianStrings },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(FriendsUiState())
    val state: StateFlow<FriendsUiState> = _state.asStateFlow()

    private val _reactionBursts = MutableSharedFlow<IncomingReactionBurst>(extraBufferCapacity = 16)
    val reactionBursts: SharedFlow<IncomingReactionBurst> = _reactionBursts.asSharedFlow()

    private var refreshDebounceJob: Job? = null
    private var lastSyncedHash: Int = 0
    private var lastLoadedAtMs: Long = 0L

    init {
        scope.launch {
            cloudSyncClient.friendEvents.collect { ev ->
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
                        if (!isAppInForeground()) {
                            val title = "$senderName ${ev.emoji.ifBlank { "🔥" }}"
                            val body = if (ev.trackTitle.isNotBlank()) {
                                "${ev.trackTitle}"
                            } else {
                                stringsProvider().friendInboxReactionLabel(ev.emoji)
                            }
                            uiActions?.showLocalNotification(
                                id = abs("react_${ev.uid}_${ev.emoji}".hashCode()),
                                channel = "platter_reactions",
                                title = title,
                                body = body,
                                deepLink = "platter://open",
                            )
                        }
                    }
                    "chat_message" -> {
                        if (!isAppInForeground()) {
                            uiActions?.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                            uiActions?.showLocalNotification(
                                id = abs("chat_${ev.chatId}".hashCode()),
                                channel = "platter_chat",
                                title = ev.fromName.ifBlank { "Platter" },
                                body = ev.preview.ifBlank { "Новое сообщение" },
                                deepLink = if (ev.chatId > 0L) "platter://chat/${ev.chatId}" else "platter://open",
                            )
                        } else if (_state.value.activeChatId == ev.chatId && ev.chatId > 0L) {
                            uiActions?.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                        }
                    }
                    "pending", "request", "accepted" -> {
                        if (!isAppInForeground()) {
                            uiActions?.showLocalNotification(
                                id = abs("req_${ev.uid}".hashCode()),
                                channel = "platter_social",
                                title = ev.fromName.ifBlank { "Platter" },
                                body = if (ev.event == "accepted") {
                                    "Принял(а) вашу заявку в друзья"
                                } else {
                                    "Новая заявка в друзья"
                                },
                                deepLink = "platter://friend/requests",
                            )
                        }
                    }
                    "inbox" -> {
                        if (!isAppInForeground() && ev.roomCode.isNotBlank()) {
                            uiActions?.showLocalNotification(
                                id = abs("room_${ev.roomCode}".hashCode()),
                                channel = "platter_social",
                                title = ev.fromName.ifBlank { "Platter" },
                                body = "Приглашение в комнату ${ev.roomCode}",
                                deepLink = "platter://room/${ev.roomCode}",
                            )
                        }
                    }
                    "presence" -> {
                        val nextOnline = ev.online == true
                        _state.update { cur ->
                            val nextFriends = cur.friends.map { f ->
                                if (f.uid == ev.uid) f.copy(isOnline = nextOnline, nowPlaying = if (nextOnline) f.nowPlaying else null) else f
                            }
                            val nextChats = cur.chats.map { c ->
                                if (c.otherUid == ev.uid) c.copy(isOnline = nextOnline) else c
                            }
                            val nextPage = cur.activeChatPage?.let { page ->
                                val nextMembers = page.members.map { m ->
                                    if (m.uid == ev.uid) m.copy(isOnline = nextOnline) else m
                                }
                                val nextChatSummary = if (page.chat.otherUid == ev.uid) {
                                    page.chat.copy(isOnline = nextOnline)
                                } else {
                                    page.chat.copy(isOnline = nextMembers.any { it.uid != cur.me?.uid && it.isOnline })
                                }
                                page.copy(chat = nextChatSummary, members = nextMembers)
                            }
                            cur.copy(friends = nextFriends, chats = nextChats, activeChatPage = nextPage)
                        }
                    }
                }
                if (ev.event != "presence") {
                    refreshDebounceJob?.cancel()
                    refreshDebounceJob = scope.launch {
                        delay(220L)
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

    fun resetSession() {
        lastSyncedHash = 0
        lastLoadedAtMs = 0L
        _state.value = FriendsUiState()
    }

    fun syncMyProfileAndPlaylists(
        displayName: String?,
        accountUid: Long?,
        crates: List<Crate>,
        defaultAvatarUrl: String? = null,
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
        val currentAvatar = _state.value.me?.avatarUrl
        val isCustomUploaded = currentAvatar?.contains("/v1/avatars/") == true
        val avatarToSync = if (!isCustomUploaded && currentAvatar.isNullOrBlank()) {
            defaultAvatarUrl?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }
        val sig = ((cleanName ?: "").hashCode() * 31 + syncablePlaylists.hashCode()) * 31 + (avatarToSync ?: "").hashCode()
        if (sig == lastSyncedHash) return
        lastSyncedHash = sig
        scope.launch {
            runCatching {
                friendsApi.updateProfile(
                    FriendProfileUpdateBody(
                        displayName = cleanName,
                        avatarUrl = avatarToSync,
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

    suspend fun uploadMyAvatar(jpegBytes: ByteArray): Result<FriendSelfProfileDto> {
        _state.update { it.copy(isUpdatingProfile = true, error = null) }
        return runCatching {
            val updated = friendsApi.uploadAvatar(jpegBytes)
            _state.update { it.copy(me = updated, isUpdatingProfile = false) }
            uiActions?.triggerHaptic(PlatterHaptic.SUCCESS)
            updated
        }.onFailure { err ->
            _state.update { it.copy(isUpdatingProfile = false, error = err.message) }
        }
    }

    suspend fun resetMyAvatar(fallbackAvatarUrl: String?): Result<FriendSelfProfileDto> {
        _state.update { it.copy(isUpdatingProfile = true, error = null) }
        return runCatching {
            val updated = friendsApi.deleteAvatar(fallbackAvatarUrl)
            _state.update { it.copy(me = updated, isUpdatingProfile = false) }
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
        FriendLoadedProfile(
            profile = profile,
            hydratedTopTracks = resolvedTracks,
            friendTrackPlays = friendPlaysById,
            supplementalPlaylists = emptyList(),
        )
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
        return runCatching {
            val page = friendsApi.getChatMessages(chatId)
            val maxMsgId = page.messages.firstOrNull()?.id ?: 0L
            if (maxMsgId > 0L) {
                runCatching { friendsApi.markChatRead(chatId, maxMsgId) }
            }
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
    ): Result<Unit> = runCatching {
        val targetChatId = chatId ?: friendsApi.openDmChat(
            requireNotNull(friendUid) { "friendUid or chatId required" },
        ).id
        sendChatMessage(targetChatId, text, attachment).getOrThrow()
        refreshAll(silent = true, includeInbox = false)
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
}
