package com.platter.music.ui.player

import androidx.compose.ui.graphics.Color
import com.platter.music.ui.components.advanceFloatingHeartClockSec
import com.platter.music.ui.components.computeOrbitalTransitionAlpha
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscTransitionAndEffectsTest {
    @Test
    fun computeDiscFlyStepPx_handlesPortraitAndWideLandscapeOffScreen() {
        assertEquals(0f, computeDiscFlyStepPx(deckWidthPx = 0f, viewportWidthPx = 1280f), 1e-4f)
        assertEquals(0f, computeDiscFlyStepPx(deckWidthPx = -100f, viewportWidthPx = 1280f), 1e-4f)

        // Portrait: viewportWidth <= deckWidth * 1.25 -> standard 1.04 * deckWidth
        assertEquals(312f, computeDiscFlyStepPx(deckWidthPx = 300f, viewportWidthPx = 360f), 1e-3f)

        // Wide PC / landscape: travels far enough to clear the full player viewport
        val pcStep = computeDiscFlyStepPx(deckWidthPx = 360f, viewportWidthPx = 1280f)
        assertTrue("Expected off-screen PC fly step > 1170, got $pcStep", pcStep > 1280f * 0.76f + 360f * 0.5f)
        assertEquals(1280f * 0.76f + 360f * 0.55f, pcStep, 1e-3f)

        val landscapeStep = computeDiscFlyStepPx(deckWidthPx = 300f, viewportWidthPx = 420f)
        assertEquals(maxOf(300f * 1.10f, 420f * 0.76f + 300f * 0.55f), landscapeStep, 1e-3f)
    }

    @Test
    fun computeOrbitalTransitionAlpha_dimsDuringSwipeOrSwapAndRestoresOnSettle() {
        assertEquals(1f, computeOrbitalTransitionAlpha(swipeFraction = 0f, swapProgress = 1f), 1e-4f)

        val midSwipeLeft = computeOrbitalTransitionAlpha(swipeFraction = -0.275f, swapProgress = 1f)
        val midSwipeRight = computeOrbitalTransitionAlpha(swipeFraction = 0.275f, swapProgress = 1f)
        assertEquals(midSwipeLeft, midSwipeRight, 1e-4f)
        assertTrue("Expected mid-swipe alpha strictly in (0, 1), got $midSwipeLeft", midSwipeLeft in 0.05f..0.95f)

        assertEquals(0f, computeOrbitalTransitionAlpha(swipeFraction = 0.55f, swapProgress = 1f), 1e-4f)
        assertEquals(0f, computeOrbitalTransitionAlpha(swipeFraction = -0.90f, swapProgress = 1f), 1e-4f)

        assertEquals(0f, computeOrbitalTransitionAlpha(swipeFraction = 0f, swapProgress = 0f), 1e-4f)
        assertEquals(0f, computeOrbitalTransitionAlpha(swipeFraction = 0f, swapProgress = 0.45f), 1e-4f)
        val settling = computeOrbitalTransitionAlpha(swipeFraction = 0f, swapProgress = 0.75f)
        assertTrue("Expected settling swap alpha in (0, 1), got $settling", settling in 0.05f..0.95f)
        assertEquals(1f, computeOrbitalTransitionAlpha(swipeFraction = 0f, swapProgress = 0.999f), 1e-4f)
        assertEquals(1f, computeOrbitalTransitionAlpha(swipeFraction = 0f, swapProgress = 1f), 1e-4f)
    }

    @Test
    fun advanceFloatingHeartClockSec_accumulatesMonotonicallyAndClampsPauseGaps() {
        val t0 = 12.5f
        assertEquals(t0, advanceFloatingHeartClockSec(t0, 0L), 1e-6f)
        assertEquals(t0, advanceFloatingHeartClockSec(t0, -16_000_000L), 1e-6f)

        val t1 = advanceFloatingHeartClockSec(t0, 32_000_000L)
        assertEquals(12.532f, t1, 1e-5f)

        // Simulating a 10-second pause/resume frame gap clamps dt to 0.05s without resetting clock
        val tAfterPause = advanceFloatingHeartClockSec(t1, 10_000_000_000L)
        assertTrue("Expected monotonic advance without reset, got $tAfterPause", tAfterPause > t1)
        assertEquals(t1 + 0.05f, tAfterPause, 1e-5f)
    }

    @Test
    fun shouldCaptureOutgoingSwapSnapshot_triggersOnTrackKeyOrEpochChange() {
        // Unchanged trackKey and swapEpoch should not recapture
        assertEquals(
            false,
            shouldCaptureOutgoingSwapSnapshot(
                trackKey = "t1",
                prevTrackKey = "t1",
                swapEpoch = 3,
                prevSwapEpoch = 3,
            ),
        )
        // Two different tracks sharing the same album coverUrl have distinct trackKeys -> triggers capture
        assertEquals(
            true,
            shouldCaptureOutgoingSwapSnapshot(
                trackKey = "t2",
                prevTrackKey = "t1",
                swapEpoch = 3,
                prevSwapEpoch = 3,
            ),
        )
        // RepeatMode.ONE / replay of same trackKey increments swapEpoch -> triggers capture
        assertEquals(
            true,
            shouldCaptureOutgoingSwapSnapshot(
                trackKey = "t1",
                prevTrackKey = "t1",
                swapEpoch = 4,
                prevSwapEpoch = 3,
            ),
        )
    }

    @Test
    fun selectOutgoingSwapCoverUrl_prefersNonBlankCachedSnapshotAndFallsBackOnBlankOrNull() {
        assertEquals(
            "https://cdn/cached.jpg",
            selectOutgoingSwapCoverUrl(
                cachedOutgoingCoverUrl = "https://cdn/cached.jpg",
                previousCoverUrl = "https://cdn/prev.jpg",
            ),
        )
        assertEquals(
            "https://cdn/prev.jpg",
            selectOutgoingSwapCoverUrl(
                cachedOutgoingCoverUrl = null,
                previousCoverUrl = "https://cdn/prev.jpg",
            ),
        )
        assertEquals(
            "https://cdn/prev.jpg",
            selectOutgoingSwapCoverUrl(
                cachedOutgoingCoverUrl = "",
                previousCoverUrl = "https://cdn/prev.jpg",
            ),
        )
        assertEquals(
            "https://cdn/prev.jpg",
            selectOutgoingSwapCoverUrl(
                cachedOutgoingCoverUrl = "   ",
                previousCoverUrl = "https://cdn/prev.jpg",
            ),
        )
    }

    @Test
    fun resolveLiveSwipeOutgoingSnap_handlesNormalConsecutiveAndRapidDoubleSwipes() {
        fun snap(url: String?, angle: Float = 0f) = SettlingDiscSnapshot(
            coverUrl = url,
            accentColor = Color.White,
            secondaryAccentColor = Color.Gray,
            coverWhiteness = 0f,
            medalStyle = null,
            engravingArtist = "",
            engravingTitle = "",
            engravingPlayCount = 0,
            angleDeg = angle,
        )

        val t1 = snap("https://cdn/1.jpg")
        val t2 = snap("https://cdn/2.jpg")
        val t0 = snap("https://cdn/0.jpg")

        // Normal swipe from t1 uses t1 with live platter angle
        val normal = resolveLiveSwipeOutgoingSnap(
            currentSnap = t1,
            currentAngleDeg = 42f,
            currentTrackKey = "0:t1",
            nextSnap = t2,
            prevSnap = t0,
            lastCommittedFromTrackKey = null,
            lastCommitDirection = 0,
        )
        assertEquals("https://cdn/1.jpg", normal.coverUrl)
        assertEquals(42f, normal.angleDeg, 1e-4f)

        // Rapid second swipe before Compose recomposes (trackKey still "0:t1") uses neighbor cover
        val rapidNext = resolveLiveSwipeOutgoingSnap(
            currentSnap = t1,
            currentAngleDeg = 42f,
            currentTrackKey = "0:t1",
            nextSnap = t2,
            prevSnap = t0,
            lastCommittedFromTrackKey = "0:t1",
            lastCommitDirection = 1,
        )
        assertEquals("https://cdn/2.jpg", rapidNext.coverUrl)
        assertEquals(0f, rapidNext.angleDeg, 1e-4f)

        val rapidPrev = resolveLiveSwipeOutgoingSnap(
            currentSnap = t1,
            currentAngleDeg = 42f,
            currentTrackKey = "0:t1",
            nextSnap = t2,
            prevSnap = t0,
            lastCommittedFromTrackKey = "0:t1",
            lastCommitDirection = -1,
        )
        assertEquals("https://cdn/0.jpg", rapidPrev.coverUrl)
        assertEquals(0f, rapidPrev.angleDeg, 1e-4f)

        // After recompose updates trackKey to "1:t2", normal capture resumes
        val afterRecompose = resolveLiveSwipeOutgoingSnap(
            currentSnap = t2,
            currentAngleDeg = 12f,
            currentTrackKey = "1:t2",
            nextSnap = snap("https://cdn/3.jpg"),
            prevSnap = t1,
            lastCommittedFromTrackKey = "0:t1",
            lastCommitDirection = 1,
        )
        assertEquals("https://cdn/2.jpg", afterRecompose.coverUrl)
        assertEquals(12f, afterRecompose.angleDeg, 1e-4f)
    }
}
