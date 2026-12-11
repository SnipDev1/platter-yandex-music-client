package com.platter.music

import com.platter.music.data.api.FriendsLinkRules
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.ui.components.toChatAttachment
import com.platter.music.ui.theme.computeCoverWhiteness
import org.junit.Assert.assertEquals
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
}
