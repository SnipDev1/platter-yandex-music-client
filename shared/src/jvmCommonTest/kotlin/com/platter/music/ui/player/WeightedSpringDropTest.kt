package com.platter.music.ui.player

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeightedSpringDropTest {
    @Test
    fun shouldUseSleeveDropTransition_matchesPlatformAndTriggerRules() {
        assertTrue(shouldUseSleeveDropTransition(isDesktop = true, fromQueueStrip = false))
        assertTrue(shouldUseSleeveDropTransition(isDesktop = true, fromQueueStrip = true))
        assertTrue(shouldUseSleeveDropTransition(isDesktop = false, fromQueueStrip = true))
        assertFalse(shouldUseSleeveDropTransition(isDesktop = false, fromQueueStrip = false))
    }

    @Test
    fun sleeveSpringStep_overshootsAndSettlesCleanly() {
        assertEquals(0f, sleeveSpringStep(0f, 320f, 0.68f), 1e-5f)
        val peak = (1..30).maxOf { i -> sleeveSpringStep(i * 0.015f, 320f, 0.68f) }
        assertTrue("Expected slight underdamped overshoot > 1.03, got $peak", peak > 1.03f && peak < 1.12f)
        val settled = sleeveSpringStep(0.8f, 260f, 0.72f)
        assertEquals(1f, settled, 0.02f)
    }

    @Test
    fun computeWeightedSpringDropPose_followsFourBeatChoreography() {
        val start = computeWeightedSpringDropPose(0f)
        assertEquals(0f, start.oldRetract, 1e-4f)
        assertEquals(1f, start.oldDiscAlpha, 1e-4f)
        assertEquals(0f, start.newDiscAlpha, 1e-4f)
        assertEquals(0f, start.newSleeveAngleDeg, 1e-4f)

        val retracted = computeWeightedSpringDropPose(0.32f)
        assertEquals(1f, retracted.oldRetract, 1e-3f)
        assertEquals(0f, retracted.oldDiscAlpha, 1e-3f)

        val flickPeak = (38..72).maxOf { i -> computeWeightedSpringDropPose(i / 100f).newSleeveAngleDeg }
        assertTrue("Expected sleeve CW flick overshoot >= 92 deg, got $flickPeak", flickPeak >= 92f)

        val ejectStart = computeWeightedSpringDropPose(0.40f)
        assertEquals(-110f, ejectStart.newDiscSpinDeg, 1e-2f)

        val end = computeWeightedSpringDropPose(1f)
        assertEquals(1f, end.newDiscAlpha, 1e-3f)
        assertTrue("Expected disc settled near 1.0, got ${end.newEject}", end.newEject in 0.96f..1.05f)
        assertTrue("Expected label spin settled near 0 deg, got ${end.newDiscSpinDeg}", kotlin.math.abs(end.newDiscSpinDeg) < 6f)
        assertTrue("Expected sleeve closed near 0 deg, got ${end.newSleeveAngleDeg}", end.newSleeveAngleDeg < 2f)
        assertTrue("Expected halo restored near 1.0, got ${end.haloAlpha}", end.haloAlpha > 0.95f)
    }

    @Test
    fun computeSleeveMouthWorld_rotatesRightEdgeToBottomAt90DegreesCw() {
        val center = Offset(200f, 100f)
        val closed = computeSleeveMouthWorld(center = center, sizePx = 60f, angleCwDeg = 0f, lift = 0f)
        assertEquals(230f, closed.x, 1e-3f)
        assertEquals(100f, closed.y, 1e-3f)

        val openDown = computeSleeveMouthWorld(center = center, sizePx = 60f, angleCwDeg = 90f, lift = 0f)
        assertEquals(200f, openDown.x, 1e-3f)
        assertEquals(130f, openDown.y, 1e-3f)
    }
}
