package com.platter.music

import com.platter.music.data.api.FriendsLinkRules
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
}
