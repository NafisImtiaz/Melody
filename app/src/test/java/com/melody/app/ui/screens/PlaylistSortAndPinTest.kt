package com.melody.app.ui.screens

import com.google.common.truth.Truth.assertThat
import com.melody.app.data.db.PlaylistEntity
import org.junit.Test

class PlaylistSortAndPinTest {

    private fun playlist(
        id: Long,
        name: String,
        createdAtMs: Long,
        modifiedAtMs: Long = createdAtMs,
        pinnedAtMs: Long = 0L
    ) = PlaylistEntity(
        id = id,
        name = name,
        createdAtMs = createdAtMs,
        modifiedAtMs = modifiedAtMs,
        pinnedAtMs = pinnedAtMs
    )

    private val samplePlaylists = listOf(
        playlist(id = 1L, name = "Chill", createdAtMs = 1000L, modifiedAtMs = 5000L),
        playlist(id = 2L, name = "ambient", createdAtMs = 3000L, modifiedAtMs = 2000L),
        playlist(id = 3L, name = "Beats", createdAtMs = 2000L, modifiedAtMs = 4000L),
        playlist(id = 4L, name = "Drive", createdAtMs = 4000L, modifiedAtMs = 1000L)
    )

    private val sampleCounts = mapOf(
        1L to 12,
        2L to 4,
        3L to 25
        // id 4 intentionally omitted -> defaults to 0 tracks
    )

    @Test
    fun sortByName_ascendingAndDescending_isCaseInsensitive() {
        val asc = sortPlaylists(samplePlaylists, sampleCounts, PlaylistSortOption.NAME_ASC, ascending = true)
        assertThat(asc.map { it.name }).containsExactly("ambient", "Beats", "Chill", "Drive").inOrder()

        val desc = sortPlaylists(samplePlaylists, sampleCounts, PlaylistSortOption.NAME_ASC, ascending = false)
        assertThat(desc.map { it.name }).containsExactly("Drive", "Chill", "Beats", "ambient").inOrder()

        val descEnum = sortPlaylists(samplePlaylists, sampleCounts, PlaylistSortOption.NAME_DESC, ascending = false)
        assertThat(descEnum.map { it.name }).containsExactly("Drive", "Chill", "Beats", "ambient").inOrder()
    }

    @Test
    fun sortBySongCount_ascendingAndDescending_usesTrackCountsAndDefaultsMissingToZero() {
        val asc = sortPlaylists(samplePlaylists, sampleCounts, PlaylistSortOption.TRACK_COUNT, ascending = true)
        assertThat(asc.map { it.id }).containsExactly(4L, 2L, 1L, 3L).inOrder()

        val desc = sortPlaylists(samplePlaylists, sampleCounts, PlaylistSortOption.TRACK_COUNT, ascending = false)
        assertThat(desc.map { it.id }).containsExactly(3L, 1L, 2L, 4L).inOrder()
    }

    @Test
    fun sortByDateModified_ascendingAndDescending() {
        val asc = sortPlaylists(samplePlaylists, sampleCounts, PlaylistSortOption.DATE_MODIFIED, ascending = true)
        assertThat(asc.map { it.id }).containsExactly(4L, 2L, 3L, 1L).inOrder()

        val desc = sortPlaylists(samplePlaylists, sampleCounts, PlaylistSortOption.DATE_MODIFIED, ascending = false)
        assertThat(desc.map { it.id }).containsExactly(1L, 3L, 2L, 4L).inOrder()
    }

    @Test
    fun sortByDateAdded_ascendingAndDescending() {
        val asc = sortPlaylists(samplePlaylists, sampleCounts, PlaylistSortOption.DATE_CREATED, ascending = true)
        assertThat(asc.map { it.id }).containsExactly(1L, 3L, 2L, 4L).inOrder()

        val desc = sortPlaylists(samplePlaylists, sampleCounts, PlaylistSortOption.DATE_CREATED, ascending = false)
        assertThat(desc.map { it.id }).containsExactly(4L, 2L, 3L, 1L).inOrder()
    }

    @Test
    fun tieBreakers_sortDeterministicallyByNameThenId() {
        val tied = listOf(
            playlist(id = 10L, name = "Zed", createdAtMs = 500L, modifiedAtMs = 500L),
            playlist(id = 20L, name = "Alpha", createdAtMs = 500L, modifiedAtMs = 500L),
            playlist(id = 5L, name = "alpha", createdAtMs = 500L, modifiedAtMs = 500L)
        )
        val counts = mapOf(10L to 5, 20L to 5, 5L to 5)

        listOf(
            PlaylistSortOption.TRACK_COUNT,
            PlaylistSortOption.DATE_MODIFIED,
            PlaylistSortOption.DATE_CREATED
        ).forEach { opt ->
            val asc = sortPlaylists(tied, counts, opt, ascending = true)
            val desc = sortPlaylists(tied, counts, opt, ascending = false)
            assertThat(asc.map { it.id }).containsExactly(5L, 20L, 10L).inOrder()
            assertThat(desc.map { it.id }).containsExactly(5L, 20L, 10L).inOrder()
        }
    }

    @Test
    fun pinnedPlaylists_stayAtTopInPinOrderAcrossAllSortsAndDirections() {
        val withPins = listOf(
            playlist(id = 1L, name = "Zebra", createdAtMs = 100L, modifiedAtMs = 100L, pinnedAtMs = 200L),
            playlist(id = 2L, name = "Middle", createdAtMs = 200L, modifiedAtMs = 400L, pinnedAtMs = 0L),
            playlist(id = 3L, name = "Alpha", createdAtMs = 300L, modifiedAtMs = 200L, pinnedAtMs = 100L),
            playlist(id = 4L, name = "Bravo", createdAtMs = 400L, modifiedAtMs = 300L, pinnedAtMs = 300L),
            playlist(id = 5L, name = "Charlie", createdAtMs = 500L, modifiedAtMs = 500L, pinnedAtMs = 0L)
        )
        val counts = mapOf(1L to 1, 2L to 99, 3L to 2, 4L to 3, 5L to 10)

        for (opt in listOf(
            PlaylistSortOption.NAME_ASC,
            PlaylistSortOption.TRACK_COUNT,
            PlaylistSortOption.DATE_MODIFIED,
            PlaylistSortOption.DATE_CREATED
        )) {
            for (asc in listOf(true, false)) {
                val sorted = sortPlaylists(withPins, counts, opt, ascending = asc)
                assertThat(sorted.take(3).map { it.id }).containsExactly(3L, 1L, 4L).inOrder()
                assertThat(sorted.drop(3).map { it.id }).containsExactlyElementsIn(listOf(2L, 5L))
            }
        }
    }

    @Test
    fun searchQuery_filtersBothPinnedAndUnpinnedPlaylists() {
        val items = listOf(
            playlist(id = 1L, name = "Workout Mix", createdAtMs = 100L, pinnedAtMs = 10L),
            playlist(id = 2L, name = "Jazz", createdAtMs = 200L, pinnedAtMs = 20L),
            playlist(id = 3L, name = "Late Night Mix", createdAtMs = 300L)
        )
        val filtered = sortPlaylists(items, emptyMap(), PlaylistSortOption.NAME_ASC, ascending = true, searchQuery = "mix")
        assertThat(filtered.map { it.id }).containsExactly(1L, 3L).inOrder()
    }

    @Test
    fun playlistEntityConstantsAndSortLabels_matchRequirements() {
        assertThat(PlaylistEntity.MAX_PINNED_PLAYLISTS).isEqualTo(3)
        assertThat(playlist(1L, "A", 1L, pinnedAtMs = 0L).isPinned).isFalse()
        assertThat(playlist(1L, "A", 1L, pinnedAtMs = 123L).isPinned).isTrue()
        assertThat(PlaylistSortOption.TRACK_COUNT.label).isEqualTo("song count")
        assertThat(PlaylistSortOption.DATE_MODIFIED.label).isEqualTo("date modified")
        assertThat(PlaylistSortOption.DATE_CREATED.label).isEqualTo("date added")
    }
}
