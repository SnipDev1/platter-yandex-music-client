package com.platter.music.ui.player

import com.platter.music.ui.theme.formatTrackCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TonearmGeometryTest {

    @Test
    fun `progressToTonearmAngle maps parked and groove bounds accurately`() {
        assertEquals(TonearmGeometry.PARKED_ANGLE_DEG, TonearmGeometry.progressToTonearmAngle(0.5f, isParked = true), 0.01f)
        assertEquals(TonearmGeometry.OUTER_GROOVE_ANGLE_DEG, TonearmGeometry.progressToTonearmAngle(0f, isParked = false), 0.01f)
        assertEquals(TonearmGeometry.INNER_GROOVE_ANGLE_DEG, TonearmGeometry.progressToTonearmAngle(1f, isParked = false), 0.01f)
    }

    @Test
    fun `tonearmAngleToProgress returns null in park zone and clamps inside grooves`() {
        assertNull(TonearmGeometry.tonearmAngleToProgress(TonearmGeometry.PARKED_ANGLE_DEG))
        assertNull(TonearmGeometry.tonearmAngleToProgress(TonearmGeometry.PARK_SNAP_THRESHOLD_DEG))
        assertEquals(0f, TonearmGeometry.tonearmAngleToProgress(TonearmGeometry.OUTER_GROOVE_ANGLE_DEG)!!, 0.01f)
        val midAngle = (TonearmGeometry.OUTER_GROOVE_ANGLE_DEG + TonearmGeometry.INNER_GROOVE_ANGLE_DEG) / 2f
        assertEquals(0.5f, TonearmGeometry.tonearmAngleToProgress(midAngle)!!, 0.01f)
        assertEquals(1f, TonearmGeometry.tonearmAngleToProgress(TonearmGeometry.INNER_GROOVE_ANGLE_DEG)!!, 0.01f)
    }

    @Test
    fun `stylus travels strictly from outer edge to inner groove without touching cover label`() {
        val parkedFrac = TonearmGeometry.stylusRadiusFraction(TonearmGeometry.PARKED_ANGLE_DEG)
        val outerFrac = TonearmGeometry.stylusRadiusFraction(TonearmGeometry.OUTER_GROOVE_ANGLE_DEG)
        val innerFrac = TonearmGeometry.stylusRadiusFraction(TonearmGeometry.INNER_GROOVE_ANGLE_DEG)

        assertTrue("Parked stylus should sit outside platter rim: $parkedFrac", parkedFrac > 1.10f)
        assertTrue("Outer groove should start near platter edge: $outerFrac", outerFrac in 0.93f..0.97f)
        assertTrue("Inner groove should stop at final groove: $innerFrac", innerFrac in 0.44f..0.47f)
        assertTrue(
            "Inner groove ($innerFrac) must stay outside cover label (${TonearmGeometry.LABEL_RADIUS_FRAC})",
            innerFrac > TonearmGeometry.LABEL_RADIUS_FRAC + 0.08f,
        )
    }

    @Test
    fun `computePivotAngleDeg round-trips stylusPositionNormalized with zero jump`() {
        val size = 1000f
        val px = size * TonearmGeometry.PIVOT_X
        val py = size * TonearmGeometry.PIVOT_Y

        listOf(
            TonearmGeometry.PARKED_ANGLE_DEG,
            TonearmGeometry.OUTER_GROOVE_ANGLE_DEG,
            19.75f,
            TonearmGeometry.INNER_GROOVE_ANGLE_DEG,
        ).forEach { expectedAngle ->
            val stylus = TonearmGeometry.stylusPositionNormalized(expectedAngle)
            val recovered = TonearmGeometry.computePivotAngleDeg(px, py, stylus.x * size, stylus.y * size)
            assertEquals(expectedAngle, recovered, 0.1f)
        }
    }

    @Test
    fun `applyPlatterRotationDelta handles full spin and atan2 wraparound`() {
        val forward = TonearmGeometry.applyPlatterRotationDelta(
            currentMs = 30_000L,
            durationMs = 180_000L,
            rawDeltaDeg = 180f,
        )
        assertEquals(40_000L, forward)

        val wrapDelta = TonearmGeometry.normalizeAngleDelta(-175f - 175f)
        assertEquals(10f, wrapDelta, 0.01f)

        assertEquals(0L, TonearmGeometry.applyPlatterRotationDelta(1_000L, 100_000L, -90f))
        assertEquals(100_000L, TonearmGeometry.applyPlatterRotationDelta(99_000L, 100_000L, 90f))
    }

    @Test
    fun `formatTrackCount uses proper Russian pluralization`() {
        assertEquals("0 треков", formatTrackCount(0))
        assertEquals("1 трек", formatTrackCount(1))
        assertEquals("2 трека", formatTrackCount(2))
        assertEquals("5 треков", formatTrackCount(5))
        assertEquals("11 треков", formatTrackCount(11))
        assertEquals("21 трек", formatTrackCount(21))
        assertEquals("24 трека", formatTrackCount(24))
    }

    @Test
    fun `stepInertialScrub decays velocity proportional to speed and preserves sign`() {
        fun simulateTotalDeg(initialVel: Float): Pair<Float, Int> {
            var vel = initialVel
            var total = 0f
            var steps = 0
            while (steps < 300) {
                val step = TonearmGeometry.stepInertialScrub(vel, 1f / 60f)
                total += step.deltaDeg
                vel = step.nextVelocityDegPerSec
                steps++
                if (step.stopped) break
            }
            return total to steps
        }

        val (slowDeg, slowSteps) = simulateTotalDeg(160f)
        val (fastDeg, fastSteps) = simulateTotalDeg(900f)
        val (revDeg, _) = simulateTotalDeg(-600f)

        assertTrue("Fast spin ($fastDeg) should travel farther than slow ($slowDeg)", fastDeg > slowDeg * 4f)
        assertTrue("Fast spin ($fastSteps) should coast longer than slow ($slowSteps)", fastSteps > slowSteps)
        assertTrue("Reverse spin ($revDeg) should stay negative", revDeg < -80f)
    }

    @Test
    fun `resolveHoldSeekVelocityDegPerSec returns signed 6x velocity and zeroes at track bounds`() {
        val fwd = TonearmGeometry.resolveHoldSeekVelocityDegPerSec(holdDir = 1, currentPositionMs = 20_000L, durationMs = 120_000L)
        val rev = TonearmGeometry.resolveHoldSeekVelocityDegPerSec(holdDir = -1, currentPositionMs = 20_000L, durationMs = 120_000L)
        assertEquals(TonearmGeometry.RPM_33_DEG_PER_SEC * 6f, fwd, 1e-4f)
        assertEquals(-TonearmGeometry.RPM_33_DEG_PER_SEC * 6f, rev, 1e-4f)
        assertEquals(0f, TonearmGeometry.resolveHoldSeekVelocityDegPerSec(holdDir = -1, currentPositionMs = 0L, durationMs = 120_000L), 1e-4f)
        assertEquals(0f, TonearmGeometry.resolveHoldSeekVelocityDegPerSec(holdDir = 1, currentPositionMs = 120_000L, durationMs = 120_000L), 1e-4f)
        assertEquals(0f, TonearmGeometry.resolveHoldSeekVelocityDegPerSec(holdDir = 0, currentPositionMs = 20_000L, durationMs = 120_000L), 1e-4f)
    }
}
