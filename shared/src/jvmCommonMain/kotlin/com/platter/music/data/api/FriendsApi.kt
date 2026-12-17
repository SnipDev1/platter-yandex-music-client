package com.platter.music.data.api

import com.platter.music.domain.model.Track
import com.platter.music.platform.AppConfig
import java.io.IOException
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

object FriendsLinkRules {
    private val LINK_REGEX = Regex("(?:platter://friend/|https?://[^/]+/f/)([A-Za-z0-9]{6,12})", RegexOption.IGNORE_CASE)
    private val BARE_CODE_REGEX = Regex("^[A-Za-z0-9]{8}$")
    private val CHAT_LINK_REGEX = Regex("""platter://chat/(\d+)""", RegexOption.IGNORE_CASE)
    private val FRIEND_HUB_LINK_REGEX = Regex("""^platter://friend/(?:requests|inbox)/?$""", RegexOption.IGNORE_CASE)
    private val RESERVED_FRIEND_SLUGS = setOf("REQUESTS", "INBOX", "OPEN")

    fun parseChatIdInput(raw: String): Long? =
        CHAT_LINK_REGEX.find(raw.trim())?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }

    fun isFriendHubLink(raw: String): Boolean = FRIEND_HUB_LINK_REGEX.matches(raw.trim())

    fun parseFriendCodeInput(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || isFriendHubLink(trimmed)) return null
        LINK_REGEX.find(trimmed)?.let { m ->
            val candidate = m.groupValues[1].uppercase()
            return candidate.takeUnless { it in RESERVED_FRIEND_SLUGS }
        }
        val clean = trimmed.filter { it.isLetterOrDigit() }
        if (BARE_CODE_REGEX.matches(trimmed) && clean.length == 8 && clean.uppercase() !in RESERVED_FRIEND_SLUGS) {
            return clean.uppercase()
        }
        return null
    }
}

@Serializable
data class FriendPrivacySettings(
    @SerialName("show_now_playing") val showNowPlaying: Boolean = true,
    @SerialName("show_stats") val showStats: Boolean = true,
    @SerialName("show_playlists") val showPlaylists: Boolean = true,
    @SerialName("allow_wave") val allowWave: Boolean = true,
    @SerialName("allow_room_invites") val allowRoomInvites: Boolean = true,
    @SerialName("searchable_by_handle") val searchableByHandle: Boolean = true,
    @SerialName("hidden_playlist_kinds") val hiddenPlaylistKinds: List<Int> = emptyList(),
)

@Serializable
data class SyncedPlaylistDto(
    val kind: Int,
    @SerialName("owner_uid") val ownerUid: Long,
    val title: String,
    @SerialName("cover_uri") val coverUri: String? = null,
    @SerialName("track_count") val trackCount: Int = 0,
    @SerialName("is_likes") val isLikes: Boolean = false,
    @SerialName("playlist_uuid") val playlistUuid: String? = null,
    @SerialName("track_ids") val trackIds: List<String> = emptyList(),
)

@Serializable
data class FriendNowPlayingDto(
    @SerialName("track_id") val trackId: String,
    @SerialName("album_id") val albumId: String? = null,
    val title: String,
    val artists: String = "",
    @SerialName("cover_uri") val coverUri: String? = null,
    val paused: Boolean = false,
    @SerialName("updated_at_ms") val updatedAtMs: Long = 0L,
)

@Serializable
data class FriendSelfProfileDto(
    val uid: Long,
    @SerialName("display_name") val displayName: String = "",
    val handle: String? = null,
    @SerialName("friend_code") val friendCode: String = "",
    @SerialName("share_url") val shareUrl: String = "",
    @SerialName("deep_link") val deepLink: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val privacy: FriendPrivacySettings = FriendPrivacySettings(),
    @SerialName("playlists_count") val playlistsCount: Int = 0,
    @SerialName("hidden_playlist_kinds") val hiddenPlaylistKinds: List<Int> = emptyList(),
)

@Serializable
data class FriendSummaryDto(
    val uid: Long,
    @SerialName("display_name") val displayName: String = "",
    val handle: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("last_seen_at_ms") val lastSeenAtMs: Long = 0L,
    @SerialName("now_playing") val nowPlaying: FriendNowPlayingDto? = null,
    @SerialName("active_room_code") val activeRoomCode: String? = null,
    @SerialName("allow_room_invites") val allowRoomInvites: Boolean = true,
    @SerialName("allow_wave") val allowWave: Boolean = true,
    @SerialName("show_stats") val showStats: Boolean = true,
    @SerialName("show_playlists") val showPlaylists: Boolean = true,
)

@Serializable
data class FriendRequestItemDto(
    val uid: Long,
    @SerialName("display_name") val displayName: String = "",
    val handle: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val direction: String = "incoming",
    @SerialName("created_at_ms") val createdAtMs: Long = 0L,
)

@Serializable
data class FriendsOverviewDto(
    val me: FriendSelfProfileDto,
    val friends: List<FriendSummaryDto> = emptyList(),
    val incoming: List<FriendRequestItemDto> = emptyList(),
    val outgoing: List<FriendRequestItemDto> = emptyList(),
    @SerialName("unread_inbox_count") val unreadInboxCount: Int = 0,
)

@Serializable
data class FriendSearchResultDto(
    val uid: Long,
    @SerialName("display_name") val displayName: String = "",
    val handle: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val relation: String = "none",
)

@Serializable
data class FriendTopTrackDto(
    @SerialName("track_id") val trackId: String,
    @SerialName("album_id") val albumId: String? = null,
    val title: String = "",
    val artists: String = "",
    @SerialName("cover_uri") val coverUri: String? = null,
    val plays: Int = 0,
)

@Serializable
data class CommonTrackDto(
    @SerialName("track_id") val trackId: String,
    val reason: String = "liked",
    @SerialName("my_plays") val myPlays: Int = 0,
    @SerialName("friend_plays") val friendPlays: Int = 0,
)

@Serializable
data class FriendDetailProfileDto(
    val uid: Long,
    @SerialName("display_name") val displayName: String = "",
    val handle: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("last_seen_at_ms") val lastSeenAtMs: Long = 0L,
    @SerialName("now_playing") val nowPlaying: FriendNowPlayingDto? = null,
    @SerialName("active_room_code") val activeRoomCode: String? = null,
    @SerialName("can_see_stats") val canSeeStats: Boolean = true,
    @SerialName("can_see_playlists") val canSeePlaylists: Boolean = true,
    @SerialName("can_play_wave") val canPlayWave: Boolean = true,
    @SerialName("can_invite_room") val canInviteRoom: Boolean = true,
    @SerialName("taste_match_percent") val tasteMatchPercent: Int? = null,
    @SerialName("common_artists") val commonArtists: List<CloudArtistStatsDto> = emptyList(),
    @SerialName("common_tracks_count") val commonTracksCount: Int = 0,
    @SerialName("total_plays") val totalPlays: Int = 0,
    @SerialName("current_streak_days") val currentStreakDays: Int = 0,
    @SerialName("top_artists") val topArtists: List<CloudArtistStatsDto> = emptyList(),
    @SerialName("top_tracks") val topTracks: List<FriendTopTrackDto> = emptyList(),
    @SerialName("top_albums") val topAlbums: List<CloudAlbumStatsDto> = emptyList(),
    @SerialName("common_tracks") val commonTracks: List<CommonTrackDto> = emptyList(),
    val playlists: List<SyncedPlaylistDto> = emptyList(),
    @SerialName("wave_seeds") val waveSeeds: List<String> = emptyList(),
)

@Serializable
data class UserPublicProfileDto(
    val uid: Long,
    @SerialName("display_name") val displayName: String = "",
    val handle: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("last_seen_at_ms") val lastSeenAtMs: Long = 0L,
    @SerialName("friendship_status") val friendshipStatus: String = "none",
)

@Serializable
data class FriendInboxItemDto(
    val id: Long,
    val kind: String,
    @SerialName("from_uid") val fromUid: Long,
    @SerialName("from_display_name") val fromDisplayName: String = "",
    @SerialName("from_handle") val fromHandle: String? = null,
    @SerialName("from_avatar_url") val fromAvatarUrl: String? = null,
    @SerialName("created_at_ms") val createdAtMs: Long = 0L,
    @SerialName("is_read") val isRead: Boolean = false,
    val track: CloudPlaybackTrackDto? = null,
    @SerialName("track_id") val trackId: String? = null,
    val message: String = "",
    val emoji: String? = null,
    @SerialName("track_title") val trackTitle: String = "",
    @SerialName("room_code") val roomCode: String? = null,
)

@Serializable
data class FriendInboxResponseDto(
    val items: List<FriendInboxItemDto> = emptyList(),
    @SerialName("unread_count") val unreadCount: Int = 0,
)

@Serializable
data class FriendProfileUpdateBody(
    @SerialName("display_name") val displayName: String? = null,
    val handle: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val privacy: FriendPrivacySettings? = null,
    val playlists: List<SyncedPlaylistDto>? = null,
)

@Serializable
private data class FriendRequestCreateBody(
    @SerialName("target_uid") val targetUid: Long? = null,
    val query: String? = null,
)

@Serializable
data class FriendRequestAckDto(
    val status: String = "",
    @SerialName("target_uid") val targetUid: Long = 0L,
)

@Serializable
private data class FriendShareTrackBody(
    val track: CloudPlaybackTrackDto,
    val message: String = "",
)

@Serializable
private data class FriendReactBody(
    val emoji: String,
    @SerialName("track_id") val trackId: String? = null,
    @SerialName("track_title") val trackTitle: String = "",
)

@Serializable
private data class FriendInviteRoomBody(
    @SerialName("room_code") val roomCode: String,
)

@Serializable
data class ChatAttachmentDto(
    val type: String, // "track" | "playlist" | "album" | "room_invite" | "image"
    val id: String,
    val title: String,
    val subtitle: String = "",
    @SerialName("cover_uri") val coverUri: String? = null,
    @SerialName("owner_uid") val ownerUid: Long? = null,
    val kind: Int? = null,
    @SerialName("album_id") val albumId: String? = null,
    @SerialName("track_count") val trackCount: Int = 0,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    @SerialName("room_code") val roomCode: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    val width: Int? = null,
    val height: Int? = null,
)

@Serializable
data class ChatImageUploadResponseDto(
    @SerialName("image_id") val imageId: String,
    @SerialName("image_url") val imageUrl: String,
    @SerialName("content_type") val contentType: String = "image/jpeg",
    @SerialName("size_bytes") val sizeBytes: Int = 0,
)

@Serializable
data class ChatMemberDto(
    val uid: Long,
    @SerialName("display_name") val displayName: String = "",
    val handle: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("is_online") val isOnline: Boolean = false,
    val role: String = "member",
)

@Serializable
data class ChatReplyPreviewDto(
    val id: Long,
    @SerialName("sender_uid") val senderUid: Long,
    @SerialName("sender_name") val senderName: String = "",
    val text: String = "",
    @SerialName("attachment_title") val attachmentTitle: String? = null,
)

@Serializable
data class ChatReactionDto(
    val emoji: String,
    val count: Int = 1,
    @SerialName("reacted_by_me") val reactedByMe: Boolean = false,
    val uids: List<Long> = emptyList(),
)

@Serializable
data class ChatMessageDto(
    val id: Long,
    @SerialName("chat_id") val chatId: Long,
    @SerialName("sender_uid") val senderUid: Long,
    @SerialName("sender_name") val senderName: String = "",
    @SerialName("sender_avatar_url") val senderAvatarUrl: String? = null,
    val kind: String = "text",
    val text: String = "",
    val attachment: ChatAttachmentDto? = null,
    @SerialName("reply_to") val replyTo: ChatReplyPreviewDto? = null,
    val reactions: List<ChatReactionDto> = emptyList(),
    val listened: Boolean? = null,
    @SerialName("listened_by_uids") val listenedByUids: List<Long> = emptyList(),
    @SerialName("created_at_ms") val createdAtMs: Long = 0L,
)

@Serializable
data class ChatSummaryDto(
    val id: Long,
    val kind: String = "dm",
    val title: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("other_uid") val otherUid: Long? = null,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("members_count") val membersCount: Int = 2,
    @SerialName("unread_count") val unreadCount: Int = 0,
    @SerialName("active_room_code") val activeRoomCode: String? = null,
    @SerialName("my_role") val myRole: String = "member",
    @SerialName("last_message") val lastMessage: ChatMessageDto? = null,
    @SerialName("updated_at_ms") val updatedAtMs: Long = 0L,
)

@Serializable
data class ChatMessagesPageDto(
    val chat: ChatSummaryDto,
    val members: List<ChatMemberDto> = emptyList(),
    val messages: List<ChatMessageDto> = emptyList(),
)

@Serializable
private data class ChatCreateDmBody(
    @SerialName("friend_uid") val friendUid: Long,
)

@Serializable
private data class ChatCreateGroupBody(
    val title: String,
    @SerialName("member_uids") val memberUids: List<Long>,
)

@Serializable
private data class ChatSendMessageBody(
    val text: String = "",
    val attachment: ChatAttachmentDto? = null,
    @SerialName("reply_to_message_id") val replyToMessageId: Long? = null,
)

@Serializable
private data class ChatMessageReactBody(
    val emoji: String,
)

@Serializable
private data class ChatUpdateGroupBody(
    val title: String,
)

@Serializable
private data class ChatAddMembersBody(
    @SerialName("member_uids") val memberUids: List<Long>,
)

@Serializable
private data class ChatMemberRoleBody(
    val role: String,
)

@Serializable
private data class ChatRoomBindBody(
    @SerialName("room_code") val roomCode: String? = null,
)

@Serializable
private data class ChatReadBody(
    @SerialName("last_read_message_id") val lastReadMessageId: Long,
)

@Serializable
private data class PushTokenRegisterBody(
    @SerialName("device_id") val deviceId: String,
    @SerialName("fcm_token") val fcmToken: String,
    val platform: String = "android",
)

@Serializable
data class TrackCommentDto(
    val id: Long,
    @SerialName("track_id") val trackId: String,
    @SerialName("author_uid") val authorUid: Long,
    @SerialName("author_name") val authorName: String = "",
    @SerialName("author_handle") val authorHandle: String? = null,
    @SerialName("author_avatar_url") val authorAvatarUrl: String? = null,
    val body: String = "",
    @SerialName("created_at_ms") val createdAtMs: Long = 0L,
    @SerialName("can_delete") val canDelete: Boolean = false,
)

@Serializable
data class TrackCommentsResponseDto(
    @SerialName("track_id") val trackId: String,
    val comments: List<TrackCommentDto> = emptyList(),
)

@Serializable
private data class TrackCommentCreateBody(
    val body: String,
    @SerialName("track_title") val trackTitle: String = "",
    @SerialName("track_artists") val trackArtists: String = "",
    @SerialName("cover_uri") val coverUri: String? = null,
)

class FriendsApiException(
    val code: Int,
    override val message: String,
    val detail: String = "",
) : IOException(message)

class FriendsApi(
    httpClient: OkHttpClient,
    private val jwtProvider: suspend (forceRefresh: Boolean) -> String?,
    baseUrl: String = AppConfig.STATS_SERVER_URL,
) {
    private val normalizedBaseUrl = baseUrl.trimEnd('/')
    private val client = httpClient.newBuilder()
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        explicitNulls = false
    }

    suspend fun getOverview(): FriendsOverviewDto = requestJson("GET", "$normalizedBaseUrl/v1/friends")

    suspend fun getMe(): FriendSelfProfileDto = requestJson("GET", "$normalizedBaseUrl/v1/friends/me")

    suspend fun updateProfile(body: FriendProfileUpdateBody): FriendSelfProfileDto =
        requestJson("PATCH", "$normalizedBaseUrl/v1/friends/me", json.encodeToString(body))

    suspend fun searchUsers(query: String): List<FriendSearchResultDto> {
        val url = "$normalizedBaseUrl/v1/friends/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query.trim())
            .build()
        return requestJson("GET", url.toString())
    }

    suspend fun sendRequest(targetUid: Long?, query: String?): FriendRequestAckDto =
        requestJson(
            "POST",
            "$normalizedBaseUrl/v1/friends/requests",
            json.encodeToString(FriendRequestCreateBody(targetUid = targetUid, query = query?.trim()?.takeIf { it.isNotEmpty() })),
        )

    suspend fun acceptRequest(requesterUid: Long) {
        requestUnit("POST", "$normalizedBaseUrl/v1/friends/requests/$requesterUid/accept", "{}")
    }

    suspend fun declineOrCancel(otherUid: Long) {
        requestUnit("POST", "$normalizedBaseUrl/v1/friends/requests/$otherUid/decline", "{}")
    }

    suspend fun removeFriend(friendUid: Long) {
        requestUnit("DELETE", "$normalizedBaseUrl/v1/friends/$friendUid")
    }

    suspend fun getFriendProfile(friendUid: Long): FriendDetailProfileDto {
        val tzId = runCatching { TimeZone.getDefault().id }.getOrDefault("UTC").ifBlank { "UTC" }
        val url = "$normalizedBaseUrl/v1/friends/$friendUid/profile".toHttpUrl().newBuilder()
            .addQueryParameter("tz", tzId)
            .build()
        return requestJson("GET", url.toString())
    }

    suspend fun getUserPublicProfile(targetUid: Long): UserPublicProfileDto =
        requestJson("GET", "$normalizedBaseUrl/v1/users/$targetUid/profile")

    suspend fun getInbox(): FriendInboxResponseDto = requestJson("GET", "$normalizedBaseUrl/v1/friends/inbox")

    suspend fun markInboxRead() {
        requestUnit("POST", "$normalizedBaseUrl/v1/friends/inbox/read", "{}")
    }

    suspend fun shareTrack(friendUid: Long, track: Track, message: String) {
        val body = json.encodeToString(
            FriendShareTrackBody(
                track = track.toCloudPlaybackDto(),
                message = message.trim().take(160),
            ),
        )
        requestUnit("POST", "$normalizedBaseUrl/v1/friends/$friendUid/share-track", body)
    }

    suspend fun sendReaction(friendUid: Long, emoji: String, trackId: String?, trackTitle: String) {
        val body = json.encodeToString(
            FriendReactBody(
                emoji = emoji,
                trackId = trackId,
                trackTitle = trackTitle.take(200),
            ),
        )
        requestUnit("POST", "$normalizedBaseUrl/v1/friends/$friendUid/react", body)
    }

    suspend fun inviteToRoom(friendUid: Long, roomCode: String) {
        val body = json.encodeToString(FriendInviteRoomBody(roomCode = roomCode.trim().uppercase()))
        requestUnit("POST", "$normalizedBaseUrl/v1/friends/$friendUid/invite-room", body)
    }

    suspend fun uploadAvatar(jpegBytes: ByteArray): FriendSelfProfileDto = withContext(Dispatchers.IO) {
        val raw = executeBinaryWithAuthRetry("POST", "$normalizedBaseUrl/v1/friends/me/avatar", jpegBytes, JPEG_MEDIA_TYPE)
        json.decodeFromString<FriendSelfProfileDto>(raw)
    }

    suspend fun deleteAvatar(fallbackUrl: String? = null): FriendSelfProfileDto {
        val builder = "$normalizedBaseUrl/v1/friends/me/avatar".toHttpUrl().newBuilder()
        if (!fallbackUrl.isNullOrBlank()) {
            builder.addQueryParameter("fallback_url", fallbackUrl.trim())
        }
        return requestJson("DELETE", builder.build().toString())
    }

    suspend fun registerPushToken(deviceId: String, fcmToken: String, platform: String = "android") {
        val body = json.encodeToString(PushTokenRegisterBody(deviceId, fcmToken, platform))
        requestUnit("POST", "$normalizedBaseUrl/v1/push/register", body)
    }

    suspend fun unregisterPushToken(deviceId: String? = null) {
        val builder = "$normalizedBaseUrl/v1/push/register".toHttpUrl().newBuilder()
        if (!deviceId.isNullOrBlank()) {
            builder.addQueryParameter("device_id", deviceId)
        }
        requestUnit("DELETE", builder.build().toString())
    }

    suspend fun getChats(): List<ChatSummaryDto> = requestJson("GET", "$normalizedBaseUrl/v1/chats")

    suspend fun openDmChat(friendUid: Long): ChatSummaryDto = requestJson(
        "POST",
        "$normalizedBaseUrl/v1/chats/dm",
        json.encodeToString(ChatCreateDmBody(friendUid)),
    )

    suspend fun createGroupChat(title: String, memberUids: List<Long>): ChatSummaryDto = requestJson(
        "POST",
        "$normalizedBaseUrl/v1/chats/group",
        json.encodeToString(ChatCreateGroupBody(title.trim(), memberUids)),
    )

    suspend fun getChatMessages(chatId: Long, beforeId: Long? = null, limit: Int = 50): ChatMessagesPageDto {
        val builder = "$normalizedBaseUrl/v1/chats/$chatId/messages".toHttpUrl().newBuilder()
            .addQueryParameter("limit", limit.toString())
        if (beforeId != null && beforeId > 0L) {
            builder.addQueryParameter("before_id", beforeId.toString())
        }
        return requestJson("GET", builder.build().toString())
    }

    suspend fun sendChatMessage(
        chatId: Long,
        text: String,
        attachment: ChatAttachmentDto? = null,
        replyToMessageId: Long? = null,
    ): ChatMessageDto = requestJson(
        "POST",
        "$normalizedBaseUrl/v1/chats/$chatId/messages",
        json.encodeToString(
            ChatSendMessageBody(
                text = text.trim(),
                attachment = attachment,
                replyToMessageId = replyToMessageId,
            ),
        ),
    )

    suspend fun deleteChatMessage(chatId: Long, messageId: Long) {
        requestUnit("DELETE", "$normalizedBaseUrl/v1/chats/$chatId/messages/$messageId")
    }

    suspend fun toggleChatMessageReaction(
        chatId: Long,
        messageId: Long,
        emoji: String,
    ): List<ChatReactionDto> = requestJson(
        "POST",
        "$normalizedBaseUrl/v1/chats/$chatId/messages/$messageId/react",
        json.encodeToString(ChatMessageReactBody(emoji = emoji.trim())),
    )

    suspend fun uploadChatAvatar(chatId: Long, jpegBytes: ByteArray): ChatSummaryDto = withContext(Dispatchers.IO) {
        val raw = executeBinaryWithAuthRetry("POST", "$normalizedBaseUrl/v1/chats/$chatId/avatar", jpegBytes, JPEG_MEDIA_TYPE)
        json.decodeFromString<ChatSummaryDto>(raw)
    }

    suspend fun uploadChatImage(chatId: Long, imageBytes: ByteArray): ChatImageUploadResponseDto = withContext(Dispatchers.IO) {
        val raw = executeBinaryWithAuthRetry("POST", "$normalizedBaseUrl/v1/chats/$chatId/images", imageBytes, JPEG_MEDIA_TYPE)
        json.decodeFromString<ChatImageUploadResponseDto>(raw)
    }

    suspend fun updateGroupChat(chatId: Long, title: String): ChatSummaryDto = requestJson(
        "PATCH",
        "$normalizedBaseUrl/v1/chats/$chatId",
        json.encodeToString(ChatUpdateGroupBody(title = title.trim())),
    )

    suspend fun addGroupMembers(chatId: Long, memberUids: List<Long>): ChatSummaryDto = requestJson(
        "POST",
        "$normalizedBaseUrl/v1/chats/$chatId/members",
        json.encodeToString(ChatAddMembersBody(memberUids = memberUids)),
    )

    suspend fun updateGroupMemberRole(chatId: Long, targetUid: Long, role: String) {
        requestUnit(
            "PATCH",
            "$normalizedBaseUrl/v1/chats/$chatId/members/$targetUid/role",
            json.encodeToString(ChatMemberRoleBody(role = role)),
        )
    }

    suspend fun kickGroupMember(chatId: Long, targetUid: Long) {
        requestUnit("DELETE", "$normalizedBaseUrl/v1/chats/$chatId/members/$targetUid")
    }

    suspend fun bindGroupRoom(chatId: Long, roomCode: String?): ChatSummaryDto = requestJson(
        "POST",
        "$normalizedBaseUrl/v1/chats/$chatId/room",
        json.encodeToString(ChatRoomBindBody(roomCode = roomCode?.trim()?.uppercase()?.takeIf { it.isNotEmpty() })),
    )

    suspend fun markChatRead(chatId: Long, lastReadMessageId: Long) {
        requestUnit(
            "POST",
            "$normalizedBaseUrl/v1/chats/$chatId/read",
            json.encodeToString(ChatReadBody(lastReadMessageId)),
        )
    }

    suspend fun leaveChat(chatId: Long) {
        requestUnit("POST", "$normalizedBaseUrl/v1/chats/$chatId/leave", "{}")
    }

    suspend fun getTrackComments(trackId: String): TrackCommentsResponseDto =
        requestJson("GET", "$normalizedBaseUrl/v1/tracks/$trackId/comments")

    suspend fun postTrackComment(track: Track, body: String): TrackCommentDto =
        requestJson(
            "POST",
            "$normalizedBaseUrl/v1/tracks/${track.id}/comments",
            json.encodeToString(
                TrackCommentCreateBody(
                    body = body.trim().take(400),
                    trackTitle = track.title.take(200),
                    trackArtists = track.artists.take(200),
                    coverUri = track.coverUri,
                ),
            ),
        )

    suspend fun deleteTrackComment(trackId: String, commentId: Long) {
        requestUnit("DELETE", "$normalizedBaseUrl/v1/tracks/$trackId/comments/$commentId")
    }

    private suspend inline fun <reified T> requestJson(
        method: String,
        url: String,
        jsonBody: String? = null,
    ): T = withContext(Dispatchers.IO) {
        val raw = executeWithAuthRetry(method, url, jsonBody)
        json.decodeFromString<T>(raw)
    }

    private suspend fun requestUnit(
        method: String,
        url: String,
        jsonBody: String? = null,
    ): Unit = withContext(Dispatchers.IO) {
        executeWithAuthRetry(method, url, jsonBody)
    }

    private suspend fun executeWithAuthRetry(
        method: String,
        url: String,
        jsonBody: String?,
    ): String {
        val firstJwt = jwtProvider(false)
            ?: throw FriendsApiException(401, "No auth session")
        try {
            return executeRaw(method, url, jsonBody, firstJwt)
        } catch (err: FriendsApiException) {
            if (err.code != 401) throw err
            val freshJwt = jwtProvider(true) ?: throw err
            return executeRaw(method, url, jsonBody, freshJwt)
        }
    }

    private suspend fun executeBinaryWithAuthRetry(
        method: String,
        url: String,
        bytes: ByteArray,
        mediaType: okhttp3.MediaType,
    ): String {
        val firstJwt = jwtProvider(false)
            ?: throw FriendsApiException(401, "No auth session")
        try {
            return executeRawBody(method, url, bytes.toRequestBody(mediaType), firstJwt)
        } catch (err: FriendsApiException) {
            if (err.code != 401) throw err
            val freshJwt = jwtProvider(true) ?: throw err
            return executeRawBody(method, url, bytes.toRequestBody(mediaType), freshJwt)
        }
    }

    private suspend fun executeRaw(
        method: String,
        url: String,
        jsonBody: String?,
        jwt: String,
    ): String = executeRawBody(method, url, jsonBody?.toRequestBody(JSON_MEDIA_TYPE), jwt)

    private suspend fun executeRawBody(
        method: String,
        url: String,
        body: okhttp3.RequestBody?,
        jwt: String,
    ): String {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $jwt")
        when (method) {
            "GET" -> reqBuilder.get()
            "POST" -> reqBuilder.post(body ?: EMPTY_BODY)
            "PATCH" -> reqBuilder.patch(body ?: EMPTY_BODY)
            "PUT" -> reqBuilder.put(body ?: EMPTY_BODY)
            "DELETE" -> if (body != null) reqBuilder.delete(body) else reqBuilder.delete()
            else -> reqBuilder.method(method, body)
        }
        client.newCall(reqBuilder.build()).await().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val detail = runCatching {
                    json.parseToJsonElement(raw).jsonObject["detail"]?.jsonPrimitive?.content.orEmpty()
                }.getOrDefault("")
                throw FriendsApiException(resp.code, "Friends API HTTP ${resp.code}", detail)
            }
            return raw
        }
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) {
                        cont.resume(response) { _, _, _ -> response.close() }
                    } else {
                        response.close()
                    }
                }
            },
        )
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        val JPEG_MEDIA_TYPE = "image/jpeg".toMediaType()
        val EMPTY_BODY = ByteArray(0).toRequestBody(null)
    }
}
