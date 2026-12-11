package com.platter.music

import com.platter.music.data.api.ChatMessageDto
import com.platter.music.data.api.ChatSummaryDto
import com.platter.music.data.api.FriendDetailProfileDto
import com.platter.music.data.api.FriendNowPlayingDto
import com.platter.music.data.api.FriendSummaryDto
import com.platter.music.data.api.FriendsLinkRules
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.TrackListeningStats
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.playback.FriendLoadedProfile
import com.platter.music.playback.FriendsUiState
import com.platter.music.playback.mergeFriendPresence
import com.platter.music.ui.components.toChatAttachment
import com.platter.music.ui.theme.computeCoverWhiteness
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendsAndWhitenessTest {

    @Test
    fun `parseFriendCodeInput parses bare codes and friend invite links`() {
        assertEquals("AB12CD34", FriendsLinkRules.parseFriendCodeInput("ab12cd34"))
        assertEquals(
            "AB12CD34",
            FriendsLinkRules.parseFriendCodeInput("https://platter.dmitry.dprits.ru/f/ab12cd34?utm=1"),
        )
        assertEquals(
            "AB12CD34",
            FriendsLinkRules.parseFriendCodeInput("platter://friend/AB12CD34"),
        )
        assertNull(FriendsLinkRules.parseFriendCodeInput("@my_handle"))
        assertNull(FriendsLinkRules.parseFriendCodeInput("not-a-valid-friend-code!!"))
        assertNull(FriendsLinkRules.parseFriendCodeInput("   "))
    }

    @Test
    fun `computeCoverWhiteness triggers only on bright low-chroma white covers`() {
        val pureWhite = computeCoverWhiteness(
            meanLuma = 0.95f,
            meanChroma = 0.03f,
            whitePixelFraction = 0.85f,
        )
        assertTrue("Expected high whiteness on pure white cover, got $pureWhite", pureWhite >= 0.7f)

        assertEquals(
            0f,
            computeCoverWhiteness(
                meanLuma = 0.20f,
                meanChroma = 0.05f,
                whitePixelFraction = 0.0f,
            ),
            0.001f,
        )
        assertEquals(
            0f,
            computeCoverWhiteness(
                meanLuma = 0.85f,
                meanChroma = 0.45f,
                whitePixelFraction = 0.10f,
            ),
            0.001f,
        )
    }

    @Test
    fun `parseChatIdInput parses chat notification deep links`() {
        assertEquals(42L, FriendsLinkRules.parseChatIdInput("platter://chat/42"))
        assertEquals(108L, FriendsLinkRules.parseChatIdInput("  platter://chat/108 "))
        assertNull(FriendsLinkRules.parseChatIdInput("platter://chat/0"))
        assertNull(FriendsLinkRules.parseChatIdInput("platter://friend/AB12CD34"))
        assertNull(FriendsLinkRules.parseChatIdInput(""))
    }

    @Test
    fun `toChatAttachment converts tracks, playlists, and albums`() {
        val track = Track(
            id = "991",
            albumId = "55",
            title = "Supercut",
            artists = "Lorde",
            durationMs = 277_000L,
            coverUri = "https://example.com/%%/cover",
        )
        val trackAtt = track.toChatAttachment()
        assertEquals("track", trackAtt.type)
        assertEquals("991", trackAtt.id)
        assertEquals("55", trackAtt.albumId)

        val album = Crate(
            id = "alb_777",
            type = CrateType.ALBUM,
            title = "Melodrama",
            subtitle = "Lorde",
            trackCount = 11,
            ownerUid = 777L,
        )
        val albumAtt = album.toChatAttachment()!!
        assertEquals("album", albumAtt.type)
        assertEquals("777", albumAtt.id)

        val playlist = Crate(
            id = "pl_12_3",
            type = CrateType.USER_PLAYLIST,
            title = "Night Drive",
            subtitle = "Platter",
            trackCount = 24,
            ownerUid = 12L,
            kind = 5,
        )
        val plAtt = playlist.toChatAttachment()!!
        assertEquals("playlist", plAtt.type)
        assertEquals(12L, plAtt.ownerUid)
        assertEquals(5, plAtt.kind)

        val searchCrate = Crate(
            id = "search",
            type = CrateType.SEARCH,
            title = "Search",
        )
        assertNull(searchCrate.toChatAttachment())
    }

    @Test
    fun `personal play count isolation ignores foreign track playCount when zero fallback is passed`() {
        val personalSnapshot = ListeningStatsSnapshot(
            periodRangeLabel = "all",
            trackStats = mapOf(
                "100" to TrackListeningStats(
                    trackId = "100",
                    weekCount = 1,
                    monthCount = 2,
                    yearCount = 3,
                    allTimeCount = 4,
                    monthlyBuckets = emptyList(),
                    firstPlayedAtMs = 1L,
                    lastPlayedAtMs = 2L,
                ),
            ),
            topArtists = emptyList(),
        )
        assertEquals(4, personalSnapshot.countFor("100", PlayStatsPeriod.ALL_TIME, 0))
        assertEquals(0, personalSnapshot.countFor("999", PlayStatsPeriod.ALL_TIME, 0))

        val loadedFriend = FriendLoadedProfile(
            profile = FriendDetailProfileDto(uid = 20L, displayName = "Max"),
            hydratedTopTracks = listOf(Track(id = "999", title = "Friend Hit", artists = "Artist", durationMs = 180_000L, playCount = 0)),
            friendTrackPlays = mapOf("999" to 47),
        )
        assertEquals(0, loadedFriend.hydratedTopTracks.first().playCount)
        assertEquals(47, loadedFriend.friendTrackPlays["999"])
    }

    @Test
    fun `chat v1_18 DTOs deserialize reply reactions listened activeRoomCode and myRole`() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val summary = json.decodeFromString<ChatSummaryDto>(
            """
            {
              "id": 77,
              "kind": "group",
              "title": "Night Crew",
              "members_count": 4,
              "unread_count": 2,
              "active_room_code": "ROOM42",
              "my_role": "admin"
            }
            """.trimIndent(),
        )
        assertEquals("ROOM42", summary.activeRoomCode)
        assertEquals("admin", summary.myRole)

        val msg = json.decodeFromString<ChatMessageDto>(
            """
            {
              "id": 501,
              "chat_id": 77,
              "sender_uid": 12,
              "sender_name": "Alice",
              "kind": "track",
              "text": "Listen this",
              "reply_to": {
                "id": 500,
                "sender_uid": 99,
                "sender_name": "Bob",
                "text": "prev",
                "attachment_title": null
              },
              "reactions": [
                {"emoji": "🔥", "count": 2, "reacted_by_me": true, "uids": [12, 99]}
              ],
              "listened": true,
              "listened_by_uids": [99]
            }
            """.trimIndent(),
        )
        assertNotNull(msg.replyTo)
        assertEquals("Bob", msg.replyTo?.senderName)
        assertEquals(1, msg.reactions.size)
        assertTrue(msg.reactions.first().reactedByMe)
        assertEquals(true, msg.listened)
        assertEquals(listOf(99L), msg.listenedByUids)
        assertFalse(msg.text.isBlank())
    }

    @Test
    fun `reserved friend links do not parse as invite codes and mergeFriendPresence preserves state when online is null`() {
        assertTrue(FriendsLinkRules.isFriendHubLink("platter://friend/requests"))
        assertTrue(FriendsLinkRules.isFriendHubLink("platter://friend/inbox"))
        assertNull(FriendsLinkRules.parseFriendCodeInput("platter://friend/requests"))
        assertNull(FriendsLinkRules.parseFriendCodeInput("platter://friend/inbox"))

        val np = FriendNowPlayingDto(trackId = "10", title = "Song", artists = "Artist")
        val initial = FriendsUiState(
            friends = listOf(FriendSummaryDto(uid = 202L, displayName = "Bob", isOnline = true, nowPlaying = np)),
            chats = listOf(ChatSummaryDto(id = 5L, otherUid = 202L, isOnline = true)),
        )
        // Missing online flag (null) must keep friend online & preserve nowPlaying
        val kept = mergeFriendPresence(initial, uid = 202L, online = null)
        assertTrue(kept.friends.single().isOnline)
        assertNotNull(kept.friends.single().nowPlaying)
        assertTrue(kept.chats.single().isOnline)

        // Explicit offline clears nowPlaying
        val off = mergeFriendPresence(kept, uid = 202L, online = false)
        assertFalse(off.friends.single().isOnline)
        assertNull(off.friends.single().nowPlaying)
        assertFalse(off.chats.single().isOnline)
    }
}
