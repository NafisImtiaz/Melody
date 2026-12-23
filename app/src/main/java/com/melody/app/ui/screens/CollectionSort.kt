package com.melody.app.ui.screens

import com.melody.app.data.db.PlaylistEntity

enum class AlbumSortOption(val label: String) {
    NAME_ASC("name (a–z)"),
    NAME_DESC("name (z–a)"),
    ARTIST("artist"),
    YEAR("year"),
    TRACK_COUNT("track count")
}

enum class ArtistSortOption(val label: String) {
    NAME_ASC("name (a–z)"),
    NAME_DESC("name (z–a)"),
    ALBUM_COUNT("album count"),
    TRACK_COUNT("track count")
}

enum class TrackSortOption(val label: String) {
    TITLE_ASC("title (a–z)"),
    TITLE_DESC("title (z–a)"),
    ARTIST("artist"),
    ALBUM("album"),
    DATE_ADDED("date added"),
    DURATION("duration")
}

enum class GenreSortOption(val label: String) {
    NAME_ASC("name (a–z)"),
    NAME_DESC("name (z–a)"),
    TRACK_COUNT("track count")
}

enum class PlaylistSortOption(val label: String) {
    NAME_ASC("name (a–z)"),
    NAME_DESC("name (z–a)"),
    TRACK_COUNT("song count"),
    DATE_MODIFIED("date modified"),
    DATE_CREATED("date added")
}

fun sortPlaylists(
    playlists: List<PlaylistEntity>,
    trackCounts: Map<Long, Int>,
    sortOption: PlaylistSortOption,
    ascending: Boolean,
    searchQuery: String = ""
): List<PlaylistEntity> {
    val filtered = if (searchQuery.isBlank()) {
        playlists
    } else {
        playlists.filter { it.name.contains(searchQuery, ignoreCase = true) }
    }
    val (pinned, unpinned) = filtered.partition { it.isPinned }
    val sortedPinned = pinned.sortedWith(
        compareBy<PlaylistEntity> { it.pinnedAtMs }.thenBy { it.id }
    )
    val comparator = when (sortOption) {
        PlaylistSortOption.NAME_ASC, PlaylistSortOption.NAME_DESC -> {
            if (ascending) {
                compareBy<PlaylistEntity> { it.name.lowercase() }.thenBy { it.id }
            } else {
                compareByDescending<PlaylistEntity> { it.name.lowercase() }.thenBy { it.id }
            }
        }
        PlaylistSortOption.TRACK_COUNT -> {
            if (ascending) {
                compareBy<PlaylistEntity> { trackCounts[it.id] ?: 0 }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.id }
            } else {
                compareByDescending<PlaylistEntity> { trackCounts[it.id] ?: 0 }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.id }
            }
        }
        PlaylistSortOption.DATE_MODIFIED -> {
            if (ascending) {
                compareBy<PlaylistEntity> { it.modifiedAtMs }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.id }
            } else {
                compareByDescending<PlaylistEntity> { it.modifiedAtMs }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.id }
            }
        }
        PlaylistSortOption.DATE_CREATED -> {
            if (ascending) {
                compareBy<PlaylistEntity> { it.createdAtMs }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.id }
            } else {
                compareByDescending<PlaylistEntity> { it.createdAtMs }
                    .thenBy { it.name.lowercase() }
                    .thenBy { it.id }
            }
        }
    }
    return sortedPinned + unpinned.sortedWith(comparator)
}
