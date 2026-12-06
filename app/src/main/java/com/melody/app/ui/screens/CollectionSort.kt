package com.melody.app.ui.screens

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
    DATE_CREATED("date created"),
    TRACK_COUNT("track count")
}
