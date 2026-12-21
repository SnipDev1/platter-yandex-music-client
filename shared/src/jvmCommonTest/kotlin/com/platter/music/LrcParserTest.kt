package com.platter.music.data.api

import org.junit.Assert.assertEquals
import org.junit.Test

class LrcParserTest {

    @Test
    fun `parses timestamps, ignores metadata, and sorts multiple tags per line`() {
        val raw = """
            [ar:Тестовый Артист]
            [ti:Винил]
            [00:12.50][01:05.20]Крутится пластинка
            [00:05.00]Первая строка
            [00:25.123]Третья строка
        """.trimIndent()

        val lines = LrcParser.parse(raw)
        assertEquals(4, lines.size)
        assertEquals(5_000L, lines[0].timeMs)
        assertEquals("Первая строка", lines[0].text)
        assertEquals(12_500L, lines[1].timeMs)
        assertEquals(25_123L, lines[2].timeMs)
        assertEquals(65_200L, lines[3].timeMs)

        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 1_000L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 7_000L))
        assertEquals(2, LrcParser.findActiveLineIndex(lines, 30_000L))
        assertEquals(3, LrcParser.findActiveLineIndex(lines, 90_000L))
    }

    @Test
    fun `formatTimestamp handles zero, negative, standard, and long durations`() {
        assertEquals("00:00.00", LrcParser.formatTimestamp(0L))
        assertEquals("00:00.00", LrcParser.formatTimestamp(-500L))
        assertEquals("00:09.05", LrcParser.formatTimestamp(9_050L))
        assertEquals("01:05.43", LrcParser.formatTimestamp(65_439L))
        assertEquals("10:00.00", LrcParser.formatTimestamp(600_000L))
        assertEquals("105:12.34", LrcParser.formatTimestamp(6_312_340L))
    }
}
