package com.melody.app.data.parser

data class CueTrack(
    val trackNumber: Int,
    val title: String,
    val performer: String,
    val albumTitle: String,
    val fileName: String,
    val startMs: Long
)

/**
 * Parses .cue sheets for single-file lossless album images (FLAC/WAV/WV)
 * converting INDEX 01 mm:ss:ff (75 frames/sec) into millisecond offsets.
 */
object CueParser {

    private val INDEX_01_REGEX = Regex("""^INDEX\s+01\s+(.+)$""", RegexOption.IGNORE_CASE)

    fun parse(content: String): List<CueTrack> {
        val normalized = content.removePrefix("\uFEFF")
        if (normalized.isBlank()) return emptyList()

        var albumTitle = "Unknown Album"
        var albumPerformer = "Unknown Artist"
        var currentFile = ""
        var currentTrackNum = -1
        var currentTitle = ""
        var currentPerformer = ""
        val tracks = mutableListOf<CueTrack>()

        fun unquote(s: String): String = s.trim().removeSurrounding("\"")

        normalized.lineSequence().forEach { raw ->
            val line = raw.trim()
            val index01Match = if (currentTrackNum > 0) INDEX_01_REGEX.matchEntire(line) else null
            when {
                line.startsWith("PERFORMER ", ignoreCase = true) -> {
                    val value = unquote(line.substringAfter(' '))
                    if (currentTrackNum < 0) albumPerformer = value else currentPerformer = value
                }
                line.startsWith("TITLE ", ignoreCase = true) -> {
                    val value = unquote(line.substringAfter(' '))
                    if (currentTrackNum < 0) albumTitle = value else currentTitle = value
                }
                line.startsWith("FILE ", ignoreCase = true) -> {
                    val afterFile = line.substringAfter(' ').trim()
                    currentFile = if (afterFile.startsWith("\"")) {
                        afterFile.substringAfter("\"").substringBefore("\"")
                    } else {
                        afterFile.substringBeforeLast(' ')
                    }
                }
                line.startsWith("TRACK ", ignoreCase = true) -> {
                    val parts = line.split(Regex("\\s+"))
                    currentTrackNum = parts.getOrNull(1)?.toIntOrNull() ?: (tracks.size + 1)
                    currentTitle = "Track $currentTrackNum"
                    currentPerformer = albumPerformer
                }
                index01Match != null -> {
                    val timePart = index01Match.groupValues[1].trim()
                    val ms = parseCueTimestampMs(timePart)
                    tracks.add(
                        CueTrack(
                            trackNumber = currentTrackNum,
                            title = currentTitle.ifBlank { "Track $currentTrackNum" },
                            performer = currentPerformer.ifBlank { albumPerformer },
                            albumTitle = albumTitle,
                            fileName = currentFile,
                            startMs = ms
                        )
                    )
                }
            }
        }
        return tracks
    }

    fun parseCueTimestampMs(mmSsFf: String): Long {
        val parts = mmSsFf.trim().split(":")
        if (parts.size != 3) return 0L
        val mm = parts[0].toLongOrNull() ?: 0L
        val ss = parts[1].toLongOrNull() ?: 0L
        val ff = parts[2].toLongOrNull() ?: 0L
        return (mm * 60_000L) + (ss * 1_000L) + ((ff * 1_000L) / 75L)
    }
}
