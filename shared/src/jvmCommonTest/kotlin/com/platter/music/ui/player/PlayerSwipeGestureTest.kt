package com.platter.music.ui.player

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
}
