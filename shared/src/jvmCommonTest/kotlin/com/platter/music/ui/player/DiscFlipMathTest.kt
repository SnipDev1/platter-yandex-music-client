package com.platter.music.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DiscFlipMathTest {
    @Test
    fun frontPoseMonotonicClosingTowardViewer() {
        val rest = computeDiscFlipFrontPose(progress = 0f, halfThicknessPx = 6f)
        assertEquals(0f, rest.rotationX, 1e-4f)
        assertEquals(0f, rest.translationY, 1e-4f)
        assertEquals(1f, rest.scale, 1e-4f)
        assertEquals(1f, rest.alpha, 1e-4f)

        val mid = computeDiscFlipFrontPose(progress = 0.25f, halfThicknessPx = 6f)
        assertEquals(-45f, mid.rotationX, 1e-4f)
        assertTrue(mid.translationY > 0f)
        assertEquals(1f, mid.alpha, 1e-4f)

        val edge = computeDiscFlipFrontPose(progress = 0.5f, halfThicknessPx = 6f)
        assertEquals(0f, edge.alpha, 1e-4f)
    }

    @Test
    fun backPoseMonotonicUnfoldAndClose() {
        val hidden = computeDiscFlipBackPose(progress = 0.5f, halfThicknessPx = 6f)
        assertEquals(0f, hidden.alpha, 1e-4f)
        assertEquals(90f, hidden.rotationX, 1e-4f)

        val mid = computeDiscFlipBackPose(progress = 0.75f, halfThicknessPx = 6f)
        assertEquals(45f, mid.rotationX, 1e-4f)
        assertTrue(mid.translationY < 0f)
        assertEquals(1f, mid.alpha, 1e-4f)

        val flat = computeDiscFlipBackPose(progress = 1f, halfThicknessPx = 6f)
        assertEquals(0f, flat.rotationX, 1e-4f)
        assertEquals(0f, flat.translationY, 1e-4f)
        assertEquals(1f, flat.scale, 1e-4f)
        assertEquals(1f, flat.alpha, 1e-4f)
    }

    @Test
    fun cornerMorphsFromCircleToRoundedSquare() {
        val side = 300f
        val start = computeDiscToSquareCornerDp(menuFrac = 0f, sideDp = side, targetCornerDp = 26f)
        val mid = computeDiscToSquareCornerDp(menuFrac = 0.5f, sideDp = side, targetCornerDp = 26f)
        val end = computeDiscToSquareCornerDp(menuFrac = 1f, sideDp = side, targetCornerDp = 26f)

        assertEquals(150f, start, 1e-3f)
        assertEquals(26f, end, 1e-3f)
        assertTrue(start > mid && mid > end)
    }

    @Test
    fun settleTargetResolvesAtThresholdAndFlingVelocity() {
        assertEquals(0f, resolveDiscFlipSettleTarget(0f), 1e-4f)
        assertEquals(0f, resolveDiscFlipSettleTarget(0.64f), 1e-4f)
        assertEquals(1f, resolveDiscFlipSettleTarget(0.65f), 1e-4f)
        assertEquals(1f, resolveDiscFlipSettleTarget(0.95f), 1e-4f)
        assertEquals(0f, resolveDiscFlipSettleTarget(0.85f, velocityYPxPerSec = 500f), 1e-4f)
        assertEquals(1f, resolveDiscFlipSettleTarget(0.95f, velocityYPxPerSec = 500f), 1e-4f)
        assertEquals(1f, resolveDiscFlipSettleTarget(0.80f, velocityYPxPerSec = 150f), 1e-4f)
    }
}
