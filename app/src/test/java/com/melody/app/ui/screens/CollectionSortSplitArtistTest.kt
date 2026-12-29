package com.melody.app.ui.screens

import com.google.common.truth.Truth.assertThat
import com.melody.app.data.db.TrackEntity
import org.junit.Test

class CollectionSortSplitArtistTest {

    @Test
    fun splitArtistNames_splitsDelimitersAndPreservesSingleArtist() {
        assertThat(splitArtistNames("Daft Punk feat. Pharrell Williams"))
            .containsExactly("Daft Punk", "Pharrell Williams").inOrder()
        assertThat(splitArtistNames("A; B / C, D ft. E"))
            .containsExactly("A", "B", "C", "D", "E").inOrder()
        assertThat(splitArtistNames("Solo Artist"))
            .containsExactly("Solo Artist")
    }

    @Test
    fun buildArtistArtUris_populatesSplitArtistsWhenEnabled() {
        val track = TrackEntity(
            id = 1L,
            uri = "content://media/external/audio/media/1",
            title = "Get Lucky",
            artist = "Daft Punk feat. Pharrell Williams",
            albumArtist = "Daft Punk",
            album = "Random Access Memories",
            genre = "Electronic",
            year = 2013,
            trackNumber = 8,
            discNumber = 1,
            durationMs = 248_000L,
            sampleRateHz = 44100,
            bitDepth = 16,
            bitrateKbps = 960,
            format = "FLAC",
            folderPath = "/storage/emulated/0/Music/RAM",
            albumArtUri = "content://art/ram"
        )

        val unsplit = buildArtistArtUris(listOf(track), splitMultiArtist = false)
        assertThat(unsplit.keys).containsExactly("Daft Punk feat. Pharrell Williams")

        val split = buildArtistArtUris(listOf(track), splitMultiArtist = true)
        assertThat(split["Daft Punk"]).containsExactly("content://art/ram")
        assertThat(split["Pharrell Williams"]).containsExactly("content://art/ram")
    }
}
