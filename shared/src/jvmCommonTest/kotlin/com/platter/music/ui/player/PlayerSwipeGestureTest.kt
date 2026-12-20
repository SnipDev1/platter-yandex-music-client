package com.platter.music.ui.player

import com.platter.music.ui.resolveAmbientSwipeCrossfadeAlphas
import com.platter.music.ui.theme.resolveLiveSwipeDarkMix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSwipeGestureTest {
    @Test
    fun waitsUntilDistanceCrossesTouchSlop() {
        val action = evaluateDownwardQueueSwipe(
            dx = 4f,
            dy = 8f,
            touchSlopPx = 16f,
            triggerDistancePx = 140f,
        )
        assertEquals(VerticalSwipeAction.WAIT_FOR_SLOP, action)
    }

    @Test
    fun rejectsUpwardAndHorizontalSwipesPastTouchSlop() {
        assertEquals(
            VerticalSwipeAction.IGNORE_HORIZONTAL,
            evaluateDownwardQueueSwipe(dx = 40f, dy = 10f, touchSlopPx = 16f, triggerDistancePx = 140f),
        )
        assertEquals(
            VerticalSwipeAction.IGNORE_HORIZONTAL,
            evaluateDownwardQueueSwipe(dx = 2f, dy = -30f, touchSlopPx = 16f, triggerDistancePx = 140f),
        )
    }

    @Test
    fun tracksAndTriggersOnceDownwardThresholdIsReached() {
        assertEquals(
            VerticalSwipeAction.TRACK_DOWN,
            evaluateDownwardQueueSwipe(dx = 6f, dy = 50f, touchSlopPx = 16f, triggerDistancePx = 140f),
        )
        assertEquals(
            VerticalSwipeAction.TRIGGER_OPEN,
            evaluateDownwardQueueSwipe(dx = 12f, dy = 145f, touchSlopPx = 16f, triggerDistancePx = 140f),
        )
    }

    @Test
    fun commitsLockedFlingOnReleaseWhenVelocityIsHighEnough() {
        assertTrue(
            shouldCommitLockedDownwardSwipe(
                dy = 42f,
                vyPxPerSec = 700f,
                triggerDistancePx = 140f,
                minFlingDistancePx = 28f,
            ),
        )
        assertFalse(
            shouldCommitLockedDownwardSwipe(
                dy = 42f,
                vyPxPerSec = 200f,
                triggerDistancePx = 140f,
                minFlingDistancePx = 28f,
            ),
        )
    }

    @Test
    fun recognizesBottomUpSwipeForTrackMenu() {
        assertEquals(
            PlayerVerticalSwipeAction.TRACK_UP,
            evaluatePlayerVerticalSwipe(dx = 4f, dy = -48f, touchSlopPx = 16f, triggerDistancePx = 140f),
        )
        assertEquals(
            PlayerVerticalSwipeAction.TRIGGER_UP,
            evaluatePlayerVerticalSwipe(dx = 6f, dy = -148f, touchSlopPx = 16f, triggerDistancePx = 140f),
        )
        assertTrue(
            shouldCommitLockedUpwardSwipe(
                dy = -42f,
                vyPxPerSec = -700f,
                triggerDistancePx = 140f,
                minFlingDistancePx = 28f,
            ),
        )
        assertFalse(
            shouldCommitLockedUpwardSwipe(
                dy = -42f,
                vyPxPerSec = -200f,
                triggerDistancePx = 140f,
                minFlingDistancePx = 28f,
            ),
        )
    }

    @Test
    fun `resolveAmbientSwipeCrossfadeAlphas preserves exact base cover opacity without dips or edge fade`() {
        val base = 0.44f
        val (cur0, prev0, next0) = resolveAmbientSwipeCrossfadeAlphas(0f, hasPrevCover = true, hasNextCover = true, baseAlpha = base)
        assertEquals(base, cur0, 1e-4f)
        assertEquals(0f, prev0, 1e-4f)
        assertEquals(0f, next0, 1e-4f)

        // Rubber-band swipe past edge without neighbor must not fade out current cover
        val (curEdge, prevEdge, nextEdge) = resolveAmbientSwipeCrossfadeAlphas(0.16f, hasPrevCover = false, hasNextCover = true, baseAlpha = base)
        assertEquals(base, curEdge, 1e-4f)
        assertEquals(0f, prevEdge, 1e-4f)
        assertEquals(0f, nextEdge, 1e-4f)

        // Mid-drag left (-0.4 on A -> B) matches settled handoff (+0.6 on B -> A): 0.6*A + 0.4*B
        val (curA, prevA, nextB) = resolveAmbientSwipeCrossfadeAlphas(-0.4f, hasPrevCover = true, hasNextCover = true, baseAlpha = base)
        assertEquals(0f, prevA, 1e-4f)
        val effCurA = curA * (1f - nextB)
        assertEquals(0.6f * base, effCurA, 1e-4f)
        assertEquals(0.4f * base, nextB, 1e-4f)

        val (curB, prevA2, nextC) = resolveAmbientSwipeCrossfadeAlphas(0.6f, hasPrevCover = true, hasNextCover = true, baseAlpha = base)
        assertEquals(0f, nextC, 1e-4f)
        val effCurB = curB * (1f - prevA2)
        assertEquals(0.4f * base, effCurB, 1e-4f)
        assertEquals(0.6f * base, prevA2, 1e-4f)
    }

    @Test
    fun `resolveLiveSwipeDarkMix interpolates dark and light themes smoothly across swipe`() {
        assertEquals(0.75f, resolveLiveSwipeDarkMix(currentIsDark = true, neighborCoverIsLight = true, autoThemeFromCover = true, swipeFraction = 0.25f), 1e-4f)
        assertEquals(0.0f, resolveLiveSwipeDarkMix(currentIsDark = true, neighborCoverIsLight = true, autoThemeFromCover = true, swipeFraction = 1.0f), 1e-4f)
        assertEquals(0.6f, resolveLiveSwipeDarkMix(currentIsDark = false, neighborCoverIsLight = false, autoThemeFromCover = true, swipeFraction = 0.6f), 1e-4f)
        // Without auto-theme-from-cover or neighbor luminance, keep current polarity steady
        assertEquals(1.0f, resolveLiveSwipeDarkMix(currentIsDark = true, neighborCoverIsLight = true, autoThemeFromCover = false, swipeFraction = 0.7f), 1e-4f)
        assertEquals(0.0f, resolveLiveSwipeDarkMix(currentIsDark = false, neighborCoverIsLight = null, autoThemeFromCover = true, swipeFraction = 0.7f), 1e-4f)
    }

    @Test
    fun `disc menu flip halo alpha fades smoothly through full tilt and rim scales thicker`() {
        assertEquals(1f, computeDiscFlipHaloAlpha(0f), 1e-4f)
        val midAlpha = computeDiscFlipHaloAlpha(0.25f)
        val lateAlpha = computeDiscFlipHaloAlpha(0.35f)
        assertTrue("Expected halo still visible past p=0.35, got $lateAlpha", lateAlpha > 0.45f && lateAlpha < midAlpha && midAlpha < 1f)
        assertEquals(0f, computeDiscFlipHaloAlpha(0.50f), 1e-4f)
        assertEquals(0f, computeDiscFlipHaloAlpha(0.85f), 1e-4f)

        val smallRim = computeDiscFlipThicknessPx(platterRadiusPx = 90f, minPx = 7.5f, maxPx = 13.5f)
        val typicalRim = computeDiscFlipThicknessPx(platterRadiusPx = 160f, minPx = 7.5f, maxPx = 13.5f)
        val hugeRim = computeDiscFlipThicknessPx(platterRadiusPx = 400f, minPx = 7.5f, maxPx = 13.5f)
        assertEquals(7.5f, smallRim, 1e-4f)
        assertEquals(10.88f, typicalRim, 1e-2f)
        assertEquals(13.5f, hugeRim, 1e-4f)
    }
}
