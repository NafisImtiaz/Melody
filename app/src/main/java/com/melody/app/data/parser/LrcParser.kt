package com.melody.app.data.parser

data class LrcLine(
    val timeMs: Long,
    val text: String
)

/**
 * Parses synchronized .lrc and Enhanced LRC lyric files supporting [mm:ss.xx], [mm:ss.xxx],
 * inline <mm:ss.xxx> / <hh:mm:ss.xxx> timestamps, speaker prefixes, multiple timestamps per line,
 * and [offset:+/-ms].
 */
object LrcParser {

    private val TIME_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_REGEX = Regex("""\[offset:([+-]?\d+)]""", RegexOption.IGNORE_CASE)
    private val ENHANCED_TIME_REGEX = Regex("""<(?:\d{1,2}:)?\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")
    private val ENHANCED_TIME_CAPTURE_REGEX = Regex("""<(?:(\d{1,2}):)?(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")
    private val SYLLABLE_JOIN_REGEX = Regex("""(?<!\s)<(?:\d{1,2}:)?\d{1,3}:\d{2}(?:[.:]\d{1,3})?>\s+<(?:\d{1,2}:)?\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")
    private val SPEAKER_PREFIX_REGEX = Regex("""^(?:v\d+|bg|[mfd])\s*:\s*""", RegexOption.IGNORE_CASE)
    private val BG_WRAPPER_REGEX = Regex("""\[bg:\s*(.*?)]""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("""[ \t]{2,}""")

    fun cleanLineText(raw: String): String {
        var cleaned = TIME_REGEX.replace(raw.removePrefix("\uFEFF"), "")
        cleaned = BG_WRAPPER_REGEX.replace(cleaned, "$1")
        cleaned = cleaned.trim()
        while (true) {
            val stripped = SPEAKER_PREFIX_REGEX.replace(cleaned, "").trimStart()
            if (stripped == cleaned) break
            cleaned = stripped
        }
        cleaned = SYLLABLE_JOIN_REGEX.replace(cleaned, "")
        cleaned = ENHANCED_TIME_REGEX.replace(cleaned, "")
        return MULTI_SPACE_REGEX.replace(cleaned, " ").trim()
    }

    fun parse(content: String): List<LrcLine> {
        val normalized = content.removePrefix("\uFEFF")
        if (normalized.isBlank()) return emptyList()

        // Pre-scan [offset:+/-ms] so it applies globally regardless of line position
        var offsetMs = 0L
        val rawLines = normalized.lines()
        for (rawLine in rawLines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            OFFSET_REGEX.find(trimmed)?.let { match ->
                offsetMs = match.groupValues[1].toLongOrNull() ?: 0L
            }
        }

        val lines = mutableListOf<LrcLine>()
        rawLines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach

            if (OFFSET_REGEX.containsMatchIn(trimmed) && !TIME_REGEX.containsMatchIn(trimmed)) {
                return@forEach
            }

            val matches = TIME_REGEX.findAll(trimmed).toList()
            if (matches.isEmpty()) {
                val enhancedMatch = ENHANCED_TIME_CAPTURE_REGEX.find(trimmed) ?: return@forEach
                val text = cleanLineText(trimmed)
                val hours = enhancedMatch.groupValues[1].toLongOrNull() ?: 0L
                val min = enhancedMatch.groupValues[2].toLongOrNull() ?: 0L
                val sec = enhancedMatch.groupValues[3].toLongOrNull() ?: 0L
                val fracMs = parseFractionalMs(enhancedMatch.groupValues[4])
                val timestamp = (hours * 3_600_000L + min * 60_000L + sec * 1_000L + fracMs - offsetMs)
                    .coerceAtLeast(0L)
                lines.add(LrcLine(timeMs = timestamp, text = text))
                return@forEach
            }

            val text = cleanLineText(trimmed)
            matches.forEach { m ->
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracMs = parseFractionalMs(m.groupValues[3])
                val timestamp = (min * 60_000L + sec * 1_000L + fracMs - offsetMs).coerceAtLeast(0L)
                lines.add(LrcLine(timeMs = timestamp, text = text))
            }
        }

        return lines.sortedBy { it.timeMs }
    }

    private fun parseFractionalMs(fracRaw: String): Long = when (fracRaw.length) {
        0 -> 0L
        1 -> fracRaw.toLong() * 100L
        2 -> fracRaw.toLong() * 10L
        else -> fracRaw.take(3).toLong()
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
