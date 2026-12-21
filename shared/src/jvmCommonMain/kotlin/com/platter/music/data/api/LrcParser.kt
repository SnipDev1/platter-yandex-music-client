package com.platter.music.data.api

import com.platter.music.domain.model.LrcLine
import kotlin.math.roundToLong

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(rawLrc: String): List<LrcLine> {
        if (rawLrc.isBlank()) return emptyList()
        val parsed = mutableListOf<LrcLine>()

        rawLrc.lineSequence().forEach { line ->
            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isEmpty()) return@forEach

            val text = line.replace(TIMESTAMP_REGEX, "").trim()
            if (text.isBlank()) return@forEach

            matches.forEach { match ->
                val minutes = match.groupValues[1].toLongOrNull() ?: return@forEach
                val seconds = match.groupValues[2].toLongOrNull() ?: return@forEach
                val fracRaw = match.groupValues.getOrNull(3).orEmpty()
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val totalMs = minutes * 60_000L + seconds * 1_000L + millis
                parsed += LrcLine(timeMs = totalMs, text = text)
            }
        }

        return parsed.sortedBy { it.timeMs }
    }

    fun findActiveLineIndex(lines: List<LrcLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    fun formatTimestamp(timeMs: Long): String {
        val safe = timeMs.coerceAtLeast(0L)
        val totalSec = safe / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        val centis = (safe % 1000L) / 10L
        return buildString(8) {
            if (mins < 10L) append('0')
            append(mins)
            append(':')
            if (secs < 10L) append('0')
            append(secs)
            append('.')
            if (centis < 10L) append('0')
            append(centis)
        }
    }

    fun format(lines: List<LrcLine>): String =
        lines.sortedBy { it.timeMs }
            .joinToString("\n") { "[${formatTimestamp(it.timeMs)}] ${it.text}" }

    fun shift(lines: List<LrcLine>, deltaMs: Long): List<LrcLine> =
        lines.map { line -> line.copy(timeMs = (line.timeMs + deltaMs).coerceAtLeast(0L)) }
}
