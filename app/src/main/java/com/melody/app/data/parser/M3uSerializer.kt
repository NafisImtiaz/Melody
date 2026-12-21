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

    fun parseUris(content: String): List<String> {
        return content.removePrefix("\uFEFF")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
    }
}
