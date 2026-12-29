package com.melody.app.data.parser

import com.google.common.truth.Truth.assertThat
import com.melody.app.data.db.TrackEntity
import org.junit.Test

class M3uSerializerTest {

    @Test
    fun exportAndParseUris_roundTripsTrackUris() {
        val track = TrackEntity(
            id = 1L,
            uri = "content://media/external/audio/media/42",
            title = "Track One",
            artist = "Artist",
            albumArtist = "Artist",
            album = "Album",
            genre = "Rock",
            year = 2024,
            trackNumber = 1,
            discNumber = 1,
            durationMs = 180_000L,
            sampleRateHz = 96000,
            bitDepth = 24,
            bitrateKbps = 2500,
            format = "FLAC",
            folderPath = "/Music",
            albumArtUri = null
        )
        val m3u = M3uSerializer.export(listOf(track))
        assertThat(m3u).contains("#EXTM3U")
        assertThat(m3u).contains("#EXTINF:180,Artist - Track One")
        val uris = M3uSerializer.parseUris(m3u)
        assertThat(uris).containsExactly("content://media/external/audio/media/42")

        val entries = M3uSerializer.parseEntries(m3u)
        assertThat(entries).containsExactly(
            M3uSerializer.M3uEntry(
                uriOrPath = "content://media/external/audio/media/42",
                extinfArtist = "Artist",
                extinfTitle = "Track One"
            )
        )
    }
}
