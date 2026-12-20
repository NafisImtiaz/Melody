package com.melody.app.ui.screens

import com.google.common.truth.Truth.assertThat
import com.melody.app.data.db.TrackEntity
import org.junit.Test

class PlaylistKeyTest {

    private fun track(id: Long, title: String = "Track $id") = TrackEntity(
        id = id,
        uri = "content://media/$id",
        title = title,
        artist = "Artist",
        albumArtist = "Artist",
        album = "Album",
        genre = "Rock",
        year = 2024,
        trackNumber = id.toInt(),
        discNumber = 1,
        durationMs = 180_000L,
        sampleRateHz = 44_100,
        bitDepth = 16,
        bitrateKbps = 1000,
        format = "FLAC",
        folderPath = "/Music",
        albumArtUri = null
    )

    @Test
    fun buildUniqueTrackKeys_producesUniqueKeysForDuplicateIds() {
        val tracks = listOf(track(10L), track(20L), track(10L), track(10L), track(20L))
        val keys = buildUniqueTrackKeys(tracks)

        assertThat(keys).containsExactly("10_0", "20_0", "10_1", "10_2", "20_1").inOrder()
        assertThat(keys.distinct()).hasSize(tracks.size)
    }

    @Test
    fun buildUniqueTrackKeys_keepsKeysStableWhenUniqueTracksAreReordered() {
        val original = listOf(track(1L), track(2L), track(3L))
        val reordered = listOf(track(3L), track(1L), track(2L))

        val originalKeys = buildUniqueTrackKeys(original)
        val reorderedKeys = buildUniqueTrackKeys(reordered)

        assertThat(originalKeys).containsExactly("1_0", "2_0", "3_0").inOrder()
        assertThat(reorderedKeys).containsExactly("3_0", "1_0", "2_0").inOrder()
    }
}
