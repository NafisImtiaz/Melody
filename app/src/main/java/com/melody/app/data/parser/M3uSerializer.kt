package com.melody.app.data.parser

import com.melody.app.data.db.TrackEntity

/**
 * Imports and exports M3U / M3U8 playlists.
 */
object M3uSerializer {

    fun export(tracks: List<TrackEntity>): String = buildString {
        appendLine("#EXTM3U")
        tracks.forEach { track ->
            val sec = (track.durationMs / 1000L).coerceAtLeast(0L)
            appendLine("#EXTINF:$sec,${track.artist} - ${track.title}")
            appendLine(track.uri)
        }
    }

    data class M3uEntry(
        val uriOrPath: String,
        val extinfArtist: String? = null,
        val extinfTitle: String? = null
    )

    fun parseUris(content: String): List<String> {
        return content.removePrefix("\uFEFF")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
    }

    fun parseEntries(content: String): List<M3uEntry> {
        val entries = ArrayList<M3uEntry>()
        var pendingArtist: String? = null
        var pendingTitle: String? = null
        content.removePrefix("\uFEFF").lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val display = line.substringAfter(',', "").trim()
                if (display.isNotEmpty()) {
                    val sep = display.indexOf(" - ")
                    if (sep > 0) {
                        pendingArtist = display.substring(0, sep).trim().takeIf { it.isNotEmpty() }
                        pendingTitle = display.substring(sep + 3).trim().takeIf { it.isNotEmpty() }
                    } else {
                        pendingArtist = null
                        pendingTitle = display
                    }
                }
            } else if (!line.startsWith("#")) {
                entries.add(M3uEntry(line, pendingArtist, pendingTitle))
                pendingArtist = null
                pendingTitle = null
            }
        }
        return entries
    }
}
