package com.melody.app.ui.screens

import androidx.compose.runtime.Immutable
import com.melody.app.data.db.AlbumSummary
import com.melody.app.data.db.ArtistSummary
import com.melody.app.data.db.GenreSummary
import com.melody.app.data.db.PlaylistEntity
import com.melody.app.data.db.SafFolderEntity
import com.melody.app.data.db.TrackEntity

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

sealed interface GroupedRow<out T> {
    data class Header(val letter: Char) : GroupedRow<Nothing>
    data class Entry<T>(val item: T, val flatIndex: Int) : GroupedRow<T>
}

@Immutable
data class FolderRowModel(
    val rawPath: String,
    val leafName: String,
    val parentLabel: String,
    val subtitle: String,
    val tracks: List<TrackEntity>,
    val isExternal: Boolean,
    val safTreeUri: String?
)

@Immutable
data class LibraryDerivedState(
    val sortedAlbums: List<AlbumSummary> = emptyList(),
    val sortedArtists: List<ArtistSummary> = emptyList(),
    val sortedTracks: List<TrackEntity> = emptyList(),
    val sortedGenres: List<GenreSummary> = emptyList(),
    val sortedPlaylists: List<PlaylistEntity> = emptyList(),
    val artistArtUris: Map<String, List<String>> = emptyMap(),
    val genreArtUris: Map<String, List<String>> = emptyMap(),
    val albumHeaderIndices: Map<Char, Int> = emptyMap(),
    val artistHeaderIndices: Map<Char, Int> = emptyMap(),
    val trackHeaderIndices: Map<Char, Int> = emptyMap(),
    val albumRows: List<GroupedRow<AlbumSummary>> = emptyList(),
    val artistRows: List<GroupedRow<ArtistSummary>> = emptyList(),
    val trackRows: List<GroupedRow<TrackEntity>> = emptyList(),
    val folderModels: List<FolderRowModel> = emptyList()
)

fun collectionSortKey(raw: String, ignoreLeadingArticles: Boolean): String {
    val lower = raw.trim().lowercase()
    if (!ignoreLeadingArticles) return lower
    return when {
        lower.startsWith("the ") && lower.length > 4 -> lower.removePrefix("the ").trimStart()
        lower.startsWith("a ") && lower.length > 2 -> lower.removePrefix("a ").trimStart()
        else -> lower
    }
}

fun jumpCharFor(name: String): Char {
    val c = name.trimStart().firstOrNull()?.uppercaseChar()
    return if (c != null && c in 'A'..'Z') c else '#'
}

fun <T> buildSectionHeaderIndexMap(items: List<T>, keySelector: (T) -> String): Map<Char, Int> {
    val map = LinkedHashMap<Char, Int>()
    var rowIdx = 0
    var lastLetter: Char? = null
    for (item in items) {
        val letter = jumpCharFor(keySelector(item))
        if (letter != lastLetter) {
            map.putIfAbsent(letter, rowIdx)
            rowIdx++
            lastLetter = letter
        }
        rowIdx++
    }
    return map
}

fun <T> buildGroupedRows(
    items: List<T>,
    showHeaders: Boolean,
    keySelector: (T) -> String
): List<GroupedRow<T>> {
    if (!showHeaders) {
        return items.mapIndexed { idx, item -> GroupedRow.Entry(item, idx) }
    }
    val rows = ArrayList<GroupedRow<T>>(items.size + 27)
    var lastLetter: Char? = null
    items.forEachIndexed { idx, item ->
        val letter = jumpCharFor(keySelector(item))
        if (letter != lastLetter) {
            rows.add(GroupedRow.Header(letter))
            lastLetter = letter
        }
        rows.add(GroupedRow.Entry(item, idx))
    }
    return rows
}

fun sortAlbums(
    albums: List<AlbumSummary>,
    albumSort: AlbumSortOption,
    albumSortAsc: Boolean,
    searchQuery: String,
    ignoreLeadingArticles: Boolean
): List<AlbumSummary> {
    val base = if (searchQuery.isBlank()) albums else albums.filter {
        it.album.contains(searchQuery, ignoreCase = true) ||
            it.albumArtist.contains(searchQuery, ignoreCase = true)
    }
    return when (albumSort) {
        AlbumSortOption.NAME_ASC, AlbumSortOption.NAME_DESC ->
            if (albumSortAsc) base.sortedBy { collectionSortKey(it.album, ignoreLeadingArticles) }
            else base.sortedByDescending { collectionSortKey(it.album, ignoreLeadingArticles) }
        AlbumSortOption.ARTIST ->
            if (albumSortAsc) base.sortedBy { collectionSortKey(it.albumArtist, ignoreLeadingArticles) }
            else base.sortedByDescending { collectionSortKey(it.albumArtist, ignoreLeadingArticles) }
        AlbumSortOption.YEAR ->
            if (albumSortAsc) base.sortedBy { it.year } else base.sortedByDescending { it.year }
        AlbumSortOption.TRACK_COUNT ->
            if (albumSortAsc) base.sortedBy { it.trackCount } else base.sortedByDescending { it.trackCount }
    }
}

fun sortArtists(
    artists: List<ArtistSummary>,
    artistSort: ArtistSortOption,
    artistSortAsc: Boolean,
    searchQuery: String,
    ignoreLeadingArticles: Boolean
): List<ArtistSummary> {
    val base = if (searchQuery.isBlank()) artists else artists.filter {
        it.artist.contains(searchQuery, ignoreCase = true)
    }
    return when (artistSort) {
        ArtistSortOption.NAME_ASC, ArtistSortOption.NAME_DESC ->
            if (artistSortAsc) base.sortedBy { collectionSortKey(it.artist, ignoreLeadingArticles) }
            else base.sortedByDescending { collectionSortKey(it.artist, ignoreLeadingArticles) }
        ArtistSortOption.ALBUM_COUNT ->
            if (artistSortAsc) base.sortedBy { it.albumCount } else base.sortedByDescending { it.albumCount }
        ArtistSortOption.TRACK_COUNT ->
            if (artistSortAsc) base.sortedBy { it.trackCount } else base.sortedByDescending { it.trackCount }
    }
}

fun sortTracks(
    tracks: List<TrackEntity>,
    trackSort: TrackSortOption,
    trackSortAsc: Boolean
): List<TrackEntity> = when (trackSort) {
    TrackSortOption.TITLE_ASC, TrackSortOption.TITLE_DESC ->
        if (trackSortAsc) tracks.sortedBy { it.title.lowercase() } else tracks.sortedByDescending { it.title.lowercase() }
    TrackSortOption.ARTIST ->
        if (trackSortAsc) tracks.sortedBy { it.artist.lowercase() } else tracks.sortedByDescending { it.artist.lowercase() }
    TrackSortOption.ALBUM ->
        if (trackSortAsc) tracks.sortedBy { it.album.lowercase() } else tracks.sortedByDescending { it.album.lowercase() }
    TrackSortOption.DATE_ADDED ->
        if (trackSortAsc) tracks.sortedBy { it.dateAddedSec } else tracks.sortedByDescending { it.dateAddedSec }
    TrackSortOption.DURATION ->
        if (trackSortAsc) tracks.sortedBy { it.durationMs } else tracks.sortedByDescending { it.durationMs }
}

fun sortGenres(
    genres: List<GenreSummary>,
    genreSort: GenreSortOption,
    genreSortAsc: Boolean,
    searchQuery: String
): List<GenreSummary> {
    val base = if (searchQuery.isBlank()) genres else genres.filter {
        it.genre.contains(searchQuery, ignoreCase = true)
    }
    return when (genreSort) {
        GenreSortOption.NAME_ASC, GenreSortOption.NAME_DESC ->
            if (genreSortAsc) base.sortedBy { it.genre.lowercase() } else base.sortedByDescending { it.genre.lowercase() }
        GenreSortOption.TRACK_COUNT ->
            if (genreSortAsc) base.sortedBy { it.trackCount } else base.sortedByDescending { it.trackCount }
    }
}

private val ARTIST_SPLIT_REGEX = Regex("""\s*(?:,|;|/|feat\.|ft\.)\s*""", RegexOption.IGNORE_CASE)

fun splitArtistNames(raw: String): List<String> =
    raw.split(ARTIST_SPLIT_REGEX).map { it.trim() }.filter { it.isNotBlank() }.ifEmpty { listOf(raw) }

fun buildArtistArtUris(
    tracks: List<TrackEntity>,
    splitMultiArtist: Boolean = false
): Map<String, List<String>> {
    val map = LinkedHashMap<String, LinkedHashSet<String>>()
    tracks.forEach { tr ->
        val art = tr.albumArtUri
        if (!art.isNullOrBlank()) {
            val keys = if (splitMultiArtist) splitArtistNames(tr.artist) else listOf(tr.artist)
            keys.forEach { key ->
                val set = map.getOrPut(key) { LinkedHashSet() }
                if (set.size < 6) set.add(art)
            }
        }
    }
    return map.mapValues { it.value.toList() }
}

fun buildGenreArtUris(tracks: List<TrackEntity>): Map<String, List<String>> {
    val map = LinkedHashMap<String, LinkedHashSet<String>>()
    tracks.forEach { tr ->
        val art = tr.albumArtUri
        if (!art.isNullOrBlank()) {
            val key = tr.genre.ifBlank { "Unknown Genre" }
            val set = map.getOrPut(key) { LinkedHashSet() }
            if (set.size < 6) set.add(art)
        }
    }
    return map.mapValues { it.value.toList() }
}

fun parseFolderDisplayInfo(
    rawPath: String,
    tracks: List<TrackEntity>,
    matchedSaf: SafFolderEntity?
): FolderRowModel {
    val trimmed = rawPath.trim().trimEnd('/')
    val countLabel = if (tracks.size == 1) "1 track" else "${tracks.size} tracks"
    val leafName: String
    val parentLabel: String
    val isExternal: Boolean
    val safTreeUri: String?

    if (matchedSaf != null) {
        val segments = trimmed.split('/').filter { it.isNotBlank() }
        leafName = segments.lastOrNull() ?: matchedSaf.displayName.ifBlank { "External" }
        parentLabel = if (segments.size > 1) {
            segments.dropLast(1).joinToString("/")
        } else {
            "external"
        }
        isExternal = true
        safTreeUri = matchedSaf.treeUri
    } else {
        val lower = trimmed.lowercase()
        val stripped = when {
            lower.startsWith("/storage/emulated/0/") -> trimmed.substring("/storage/emulated/0/".length)
            lower == "/storage/emulated/0" -> ""
            lower.startsWith("/storage/self/primary/") -> trimmed.substring("/storage/self/primary/".length)
            lower == "/storage/self/primary" -> ""
            lower.startsWith("/sdcard/") -> trimmed.substring("/sdcard/".length)
            lower == "/sdcard" -> ""
            lower.startsWith("/storage/") -> {
                val afterStorage = trimmed.substring("/storage/".length)
                val slashIdx = afterStorage.indexOf('/')
                if (slashIdx >= 0) afterStorage.substring(slashIdx + 1) else ""
            }
            else -> trimmed.trimStart('/')
        }
        val isSdVolume = lower.startsWith("/storage/") &&
            !lower.startsWith("/storage/emulated/") &&
            !lower.startsWith("/storage/self/")
        val segments = stripped.split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) {
            leafName = if (isSdVolume) "SD card" else "Internal storage"
            parentLabel = if (isSdVolume) "external" else "internal"
        } else {
            leafName = segments.last()
            parentLabel = if (segments.size > 1) {
                segments.dropLast(1).joinToString("/")
            } else if (isSdVolume) {
                "SD card"
            } else {
                "internal"
            }
        }
        isExternal = false
        safTreeUri = null
    }

    return FolderRowModel(
        rawPath = rawPath,
        leafName = leafName,
        parentLabel = parentLabel,
        subtitle = "$countLabel · $parentLabel",
        tracks = tracks,
        isExternal = isExternal,
        safTreeUri = safTreeUri
    )
}

fun buildFolderRowModels(
    tracks: List<TrackEntity>,
    safFolders: List<SafFolderEntity>
): List<FolderRowModel> {
    val grouped = tracks.groupBy { it.folderPath }
    val matchedSafUris = mutableSetOf<String>()
    val rows = grouped.map { (rawPath, folderTracks) ->
        val matchedSaf = safFolders.firstOrNull { saf ->
            val root = saf.displayName.trim('/')
            root.isNotEmpty() && (rawPath == root || rawPath.startsWith("$root/") || rawPath == saf.treeUri)
        }
        if (matchedSaf != null) matchedSafUris.add(matchedSaf.treeUri)
        parseFolderDisplayInfo(rawPath, folderTracks, matchedSaf)
    }.toMutableList()
    safFolders.forEach { saf ->
        if (saf.treeUri !in matchedSafUris) {
            val rootName = saf.displayName.trim('/').ifBlank { "External" }
            rows.add(parseFolderDisplayInfo(rootName, emptyList(), saf))
        }
    }
    return rows.sortedWith(
        compareBy<FolderRowModel> { it.leafName.lowercase() }
            .thenBy { it.parentLabel.lowercase() }
    )
}

fun computeLibraryDerivedState(
    albums: List<AlbumSummary>,
    artists: List<ArtistSummary>,
    tracks: List<TrackEntity>,
    genres: List<GenreSummary>,
    playlists: List<PlaylistEntity>,
    playlistTrackCounts: Map<Long, Int>,
    safFolders: List<SafFolderEntity>,
    searchQuery: String,
    ignoreLeadingArticles: Boolean,
    albumsIsGrid: Boolean,
    artistsIsGrid: Boolean,
    albumSort: AlbumSortOption,
    artistSort: ArtistSortOption,
    trackSort: TrackSortOption,
    genreSort: GenreSortOption,
    playlistSort: PlaylistSortOption,
    albumSortAsc: Boolean,
    artistSortAsc: Boolean,
    trackSortAsc: Boolean,
    genreSortAsc: Boolean,
    playlistSortAsc: Boolean
): LibraryDerivedState {
    val sortedAlbums = sortAlbums(albums, albumSort, albumSortAsc, searchQuery, ignoreLeadingArticles)
    val sortedArtists = sortArtists(artists, artistSort, artistSortAsc, searchQuery, ignoreLeadingArticles)
    val sortedTracks = sortTracks(tracks, trackSort, trackSortAsc)
    val sortedGenres = sortGenres(genres, genreSort, genreSortAsc, searchQuery)
    val sortedPlaylists = sortPlaylists(playlists, playlistTrackCounts, playlistSort, playlistSortAsc, searchQuery)

    val albumsAlphabetical = !albumsIsGrid && (albumSort == AlbumSortOption.NAME_ASC || albumSort == AlbumSortOption.NAME_DESC)
    val artistsAlphabetical = !artistsIsGrid && (artistSort == ArtistSortOption.NAME_ASC || artistSort == ArtistSortOption.NAME_DESC)
    val tracksAlphabetical = trackSort == TrackSortOption.TITLE_ASC || trackSort == TrackSortOption.TITLE_DESC

    return LibraryDerivedState(
        sortedAlbums = sortedAlbums,
        sortedArtists = sortedArtists,
        sortedTracks = sortedTracks,
        sortedGenres = sortedGenres,
        sortedPlaylists = sortedPlaylists,
        artistArtUris = buildArtistArtUris(tracks),
        genreArtUris = buildGenreArtUris(tracks),
        albumHeaderIndices = if (albumsAlphabetical) buildSectionHeaderIndexMap(sortedAlbums) { it.album } else emptyMap(),
        artistHeaderIndices = if (artistsAlphabetical) buildSectionHeaderIndexMap(sortedArtists) { it.artist } else emptyMap(),
        trackHeaderIndices = if (tracksAlphabetical) buildSectionHeaderIndexMap(sortedTracks) { it.title } else emptyMap(),
        albumRows = buildGroupedRows(sortedAlbums, albumsAlphabetical) { it.album },
        artistRows = buildGroupedRows(sortedArtists, artistsAlphabetical) { it.artist },
        trackRows = buildGroupedRows(sortedTracks, tracksAlphabetical) { it.title },
        folderModels = buildFolderRowModels(tracks, safFolders)
    )
}
