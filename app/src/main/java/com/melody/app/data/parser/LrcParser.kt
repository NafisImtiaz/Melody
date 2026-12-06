package com.melody.app.data.parser

data class LrcLine(
    val timeMs: Long,
    val text: String
)

/**
 * Parses synchronized .lrc lyric files supporting [mm:ss.xx], [mm:ss.xxx],
 * multiple timestamps per line, and [offset:+/-ms].
 */
object LrcParser {

    private val TIME_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_REGEX = Regex("""\[offset:([+-]?\d+)]""", RegexOption.IGNORE_CASE)

    fun parse(content: String): List<LrcLine> {
        if (content.isBlank()) return emptyList()

        var offsetMs = 0L
        val lines = mutableListOf<LrcLine>()

        content.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach

            OFFSET_REGEX.find(trimmed)?.let { match ->
                offsetMs = match.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }

            val matches = TIME_REGEX.findAll(trimmed).toList()
            if (matches.isEmpty()) return@forEach

            val text = TIME_REGEX.replace(trimmed, "").trim()
            matches.forEach { m ->
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val fracMs = when (fracRaw.length) {
                    0 -> 0L
                    1 -> fracRaw.toLong() * 100L
                    2 -> fracRaw.toLong() * 10L
                    else -> fracRaw.take(3).toLong()
                }
                val timestamp = (min * 60_000L + sec * 1_000L + fracMs - offsetMs).coerceAtLeast(0L)
                lines.add(LrcLine(timeMs = timestamp, text = text))
            }
        }

        return lines.sortedBy { it.timeMs }
    }

    fun activeLineIndex(lines: List<LrcLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var idx = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) idx = i else break
        }
        return idx
    }
}
