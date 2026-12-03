package com.platter.music.domain

import com.platter.music.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalTopCalculatorTest {

    @Test
    fun `computeGlobalTop selects top 10 percent above minimum plays`() {
        val scores = (1..20).associate { idx -> "t$idx" to (idx + 1) } // 20 tracks with counts 2..21
        val top = PersonalTopCalculator.computeGlobalTop(scores, topPercent = 0.10, minPlays = 2)
        assertEquals(setOf("t20", "t19"), top)
    }

    @Test
    fun `computeGlobalTop returns at least one when eligible and empty when below threshold`() {
        assertTrue(PersonalTopCalculator.computeGlobalTop(mapOf("a" to 1, "b" to 1), minPlays = 2).isEmpty())
        assertEquals(
            setOf("single"),
            PersonalTopCalculator.computeGlobalTop(mapOf("single" to 3, "low" to 1), topPercent = 0.10, minPlays = 2),
        )
    }

    @Test
    fun `computeAlbumTop selects top tracks strictly within the given album`() {
        val scores = mapOf(
            "other_huge" to 999,
            "alb_1" to 4,
            "alb_2" to 9,
            "alb_3" to 2,
            "alb_4" to 1,
        )
        val albumTop = PersonalTopCalculator.computeAlbumTop(
            albumTrackIds = listOf("alb_1", "alb_2", "alb_3", "alb_4"),
            playScores = scores,
            minPlays = 2,
            maxCount = 2,
        )
        assertEquals(setOf("alb_2", "alb_1"), albumTop)
    }

    @Test
    fun `mergeHistoryOrder puts local plays first and removes duplicates`() {
        fun track(id: String) = Track(id = id, title = "Track $id", artists = "Artist")
        val local = listOf(track("10"), track("20"))
        val remote = listOf(track("30"), track("10"), track("40"))

        val merged = PersonalTopCalculator.mergeHistoryOrder(local, remote, limit = 10)
        assertEquals(listOf("10", "20", "30", "40"), merged.map { it.id })
    }
}
