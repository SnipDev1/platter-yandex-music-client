package com.platter.music.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayRefreshRateHelperTest {
    @Test
    fun selectsHighestRefreshRateMatchingCurrentResolution() {
        val modes = listOf(
            DisplayModeSpec(modeId = 1, width = 1080, height = 2400, refreshRateHz = 60f),
            DisplayModeSpec(modeId = 2, width = 1080, height = 2400, refreshRateHz = 120f),
            DisplayModeSpec(modeId = 3, width = 1440, height = 3200, refreshRateHz = 60f),
        )
        val best = selectHighestRefreshRateMode(modes, currentModeId = 1)
        assertEquals(2, best?.modeId)
        assertEquals(120f, best?.refreshRateHz)
    }

    @Test
    fun ignoresHigherRefreshModeAtDifferentResolution() {
        val modes = listOf(
            DisplayModeSpec(modeId = 10, width = 1440, height = 3200, refreshRateHz = 90f),
            DisplayModeSpec(modeId = 11, width = 1080, height = 2400, refreshRateHz = 144f),
            DisplayModeSpec(modeId = 12, width = 1440, height = 3200, refreshRateHz = 60f),
        )
        val best = selectHighestRefreshRateMode(modes, currentModeId = 12)
        assertEquals(10, best?.modeId)
        assertEquals(90f, best?.refreshRateHz)
    }

    @Test
    fun returnsNullWhenNoModesAvailable() {
        assertNull(selectHighestRefreshRateMode(emptyList(), currentModeId = 1))
    }
}
