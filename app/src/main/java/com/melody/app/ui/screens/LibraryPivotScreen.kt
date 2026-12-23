package com.melody.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.melody.app.data.db.AlbumSummary
import com.melody.app.data.db.ArtistSummary
import com.melody.app.data.db.GenreSummary
import com.melody.app.data.db.PlaylistEntity
import com.melody.app.data.db.SafFolderEntity
import com.melody.app.data.db.TrackEntity
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.melody.app.ui.metro.CollectionScrollbarPosition
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.viewmodel.CollectionScrollAnchor
import com.melody.app.ui.viewmodel.CollectionScrollSlot
import com.melody.app.ui.viewmodel.ScanProgress
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.MetroAddToPlaylistDialog
import com.melody.app.ui.metro.MetroAlbumLiveTile
import com.melody.app.ui.metro.MetroAlphabetJumpList
import com.melody.app.ui.metro.MetroAppBar
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroCollectionLiveTile
import com.melody.app.ui.metro.MetroEaseOut
import com.melody.app.ui.metro.MetroFastScrollbar
import com.melody.app.ui.metro.MetroMenuOption
import com.melody.app.ui.metro.MetroPinIcon
import com.melody.app.ui.metro.MetroPivotEaseOut
import com.melody.app.ui.metro.MetroPivotHeader
import com.melody.app.ui.metro.MetroTrackInfoDialog
import com.melody.app.ui.metro.MetroTurnstileEaseOut
import com.melody.app.ui.metro.WP8_PIVOT_SWIPE_SETTLE_MS
import com.melody.app.ui.metro.metroContextMenuAnchor
import com.melody.app.ui.metro.rememberMetroPivotFlingBehavior
import com.melody.app.ui.metro.rememberMetroScrollTarget
import com.melody.app.ui.metro.metroListEntrance
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.metro.metroTilt
import com.melody.app.ui.metro.rememberIsCompactLandscape
import com.melody.app.ui.metro.wrapPanoramaPageIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LibraryPivotScreen(
    initialTab: Int,
    initialSearchOpen: Boolean = false,
    albums: List<AlbumSummary>,
    artists: List<ArtistSummary>,
    tracks: List<TrackEntity>,
    favourites: List<TrackEntity> = emptyList(),
    genres: List<GenreSummary>,
    playlists: List<PlaylistEntity>,
    playlistTrackCounts: Map<Long, Int> = emptyMap(),
    safFolders: List<SafFolderEntity>,
    searchQuery: String,
    animationsEnabled: Boolean,
    watermarkArtist: String? = null,
    albumsIsGrid: Boolean = true,
    artistsIsGrid: Boolean = true,
    genresIsGrid: Boolean = true,
    albumSort: AlbumSortOption = AlbumSortOption.NAME_ASC,
    artistSort: ArtistSortOption = ArtistSortOption.NAME_ASC,
    trackSort: TrackSortOption = TrackSortOption.TITLE_ASC,
    genreSort: GenreSortOption = GenreSortOption.NAME_ASC,
    playlistSort: PlaylistSortOption = PlaylistSortOption.NAME_ASC,
    albumSortAsc: Boolean = true,
    artistSortAsc: Boolean = true,
    trackSortAsc: Boolean = true,
    genreSortAsc: Boolean = true,
    playlistSortAsc: Boolean = true,
    isSortSheetOpen: Boolean = false,
    onOpenSortSheet: (Int) -> Unit = {},
    onToggleAlbumsGrid: (Boolean) -> Unit = {},
    onToggleArtistsGrid: (Boolean) -> Unit = {},
    onToggleGenresGrid: (Boolean) -> Unit = {},
    onSetAlbumSort: (AlbumSortOption) -> Unit = {},
    onSetArtistSort: (ArtistSortOption) -> Unit = {},
    onSetTrackSort: (TrackSortOption) -> Unit = {},
    onSetGenreSort: (GenreSortOption) -> Unit = {},
    onSetPlaylistSort: (PlaylistSortOption) -> Unit = {},
    onSearchChange: (String) -> Unit,
    onOpenSearch: () -> Unit = {},
    onBack: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onTapTrack: (List<TrackEntity>, Int) -> Unit = onPlayTracks,
    onPlayNext: (List<TrackEntity>) -> Unit = {},
    onAddToQueue: (List<TrackEntity>) -> Unit = {},
    onOpenAlbum: (AlbumSummary) -> Unit = {},
    onOpenAlbumByName: (String) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenGenre: (String) -> Unit = {},
    onOpenPlaylist: (PlaylistEntity) -> Unit = {},
    onOpenFolder: (folderPath: String, displayName: String, safTreeUri: String?) -> Unit = { _, _, _ -> },
    onPickSafFolder: () -> Unit,
    onRemoveSafFolder: (String) -> Unit = {},
    onRescanLibrary: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onCreatePlaylist: (String, List<Long>) -> Unit = { _, _ -> },
    onRenamePlaylist: (Long, String) -> Unit = { _, _ -> },
    onDeletePlaylist: (Long) -> Unit = {},
    onSetPlaylistPinned: (Long, Boolean, (Boolean) -> Unit) -> Unit = { _, _, _ -> },
    onRemoveFavourites: (List<Long>) -> Unit = {},
    onReorderFavourites: (List<Long>) -> Unit = {},
    playlistTracksFlow: (Long) -> Flow<List<TrackEntity>> = { flowOf(emptyList()) },
    onAddTracksToPlaylist: (Long, List<Long>) -> Unit = { _, _ -> },
    miniPlayer: (@Composable () -> Unit)? = null,
    onTabChanged: (Int) -> Unit = {},
    scanProgress: ScanProgress = ScanProgress(),
    ignoreLeadingArticles: Boolean = true,
    albumGridColumns: Int = 2,
    scrollbarPosition: CollectionScrollbarPosition = CollectionScrollbarPosition.RIGHT,
    miniPlayerBottomInsetPx: () -> Int = { 0 },
    currentTrackId: Long? = null,
    initialScrollAnchor: (CollectionScrollSlot) -> CollectionScrollAnchor = { CollectionScrollAnchor() },
    onSaveScrollAnchor: (CollectionScrollSlot, Int, Int) -> Unit = { _, _, _ -> }
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val effectiveAnimationsEnabled = animationsEnabled && motionConfig.enabled
    val featherEnabled = effectiveAnimationsEnabled
    val tabs = remember { listOf("favorites", "albums", "artists", "tracks", "genres", "playlists", "folders") }
    val virtualCycles = 2000
    val startCycle = virtualCycles / 2
    val virtualPageCount = tabs.size * virtualCycles
    val initialLogicalTab = initialTab.coerceIn(0, tabs.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = startCycle * tabs.size + initialLogicalTab,
        pageCount = { virtualPageCount }
    )
    val currentLogicalTab = wrapPanoramaPageIndex(pagerState.currentPage, tabs.size)
    androidx.compose.runtime.LaunchedEffect(currentLogicalTab) {
        onTabChanged(currentLogicalTab)
    }
    val scope = rememberCoroutineScope()
    var tabScrollJob by remember { mutableStateOf<Job?>(null) }

    fun scrollToLogicalTab(targetLogical: Int) {
        val safeTarget = targetLogical.coerceIn(0, tabs.lastIndex)
        val baseVirtual = pagerState.targetPage
        val baseLogical = wrapPanoramaPageIndex(baseVirtual, tabs.size)
        val rawDelta = safeTarget - baseLogical
        val half = tabs.size / 2
        val shortestDelta = when {
            rawDelta > half -> rawDelta - tabs.size
            rawDelta < -half -> rawDelta + tabs.size
            else -> rawDelta
        }
        val destVirtual = (baseVirtual + shortestDelta).coerceIn(0, virtualPageCount - 1)
        tabScrollJob?.cancel()
        tabScrollJob = scope.launch {
            val pageMs = motionConfig.scaleDuration(WP8_PIVOT_SWIPE_SETTLE_MS, isPage = true)
            if (effectiveAnimationsEnabled && pageMs > 0) {
                pagerState.animateScrollToPage(
                    destVirtual,
                    animationSpec = tween(durationMillis = pageMs, easing = MetroPivotEaseOut)
                )
            } else {
                pagerState.scrollToPage(destVirtual)
            }
        }
    }

    var jumpListMounted by remember { mutableStateOf(false) }
    var isJumpListClosing by remember { mutableStateOf(false) }
    var jumpZoomOrigin by remember { mutableStateOf(TransformOrigin.Center) }
    var jumpZoomJob by remember { mutableStateOf<Job?>(null) }
    val jumpZoomProgress = remember { Animatable(0f) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var playlistPendingRename by remember { mutableStateOf<PlaylistEntity?>(null) }
    var tracksPendingPlaylist by remember { mutableStateOf<List<TrackEntity>?>(null) }
    var trackInfoTarget by remember { mutableStateOf<TrackEntity?>(null) }
    var actionFeedback by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(actionFeedback) {
        if (actionFeedback != null) {
            kotlinx.coroutines.delay(2500L)
            actionFeedback = null
        }
    }

    val favInit = remember { initialScrollAnchor(CollectionScrollSlot.FAVORITES) }
    val albGridInit = remember { initialScrollAnchor(CollectionScrollSlot.ALBUMS_GRID) }
    val albListInit = remember { initialScrollAnchor(CollectionScrollSlot.ALBUMS_LIST) }
    val artGridInit = remember { initialScrollAnchor(CollectionScrollSlot.ARTISTS_GRID) }
    val artListInit = remember { initialScrollAnchor(CollectionScrollSlot.ARTISTS_LIST) }
    val trkInit = remember { initialScrollAnchor(CollectionScrollSlot.TRACKS) }
    val genGridInit = remember { initialScrollAnchor(CollectionScrollSlot.GENRES_GRID) }
    val genListInit = remember { initialScrollAnchor(CollectionScrollSlot.GENRES_LIST) }
    val plInit = remember { initialScrollAnchor(CollectionScrollSlot.PLAYLISTS) }
    val fldInit = remember { initialScrollAnchor(CollectionScrollSlot.FOLDERS) }

    val favoriteListState = rememberLazyListState(favInit.index, favInit.offset)
    val albumGridState = rememberLazyGridState(albGridInit.index, albGridInit.offset)
    val albumListState = rememberLazyListState(albListInit.index, albListInit.offset)
    val artistGridState = rememberLazyGridState(artGridInit.index, artGridInit.offset)
    val artistListState = rememberLazyListState(artListInit.index, artListInit.offset)
    val trackListState = rememberLazyListState(trkInit.index, trkInit.offset)
    val genreGridState = rememberLazyGridState(genGridInit.index, genGridInit.offset)
    val genreListState = rememberLazyListState(genListInit.index, genListInit.offset)
    val playlistListState = rememberLazyListState(plInit.index, plInit.offset)
    val folderListState = rememberLazyListState(fldInit.index, fldInit.offset)

    PersistListScrollAnchor(CollectionScrollSlot.FAVORITES, favoriteListState, onSaveScrollAnchor)
    PersistGridScrollAnchor(CollectionScrollSlot.ALBUMS_GRID, albumGridState, onSaveScrollAnchor)
    PersistListScrollAnchor(CollectionScrollSlot.ALBUMS_LIST, albumListState, onSaveScrollAnchor)
    PersistGridScrollAnchor(CollectionScrollSlot.ARTISTS_GRID, artistGridState, onSaveScrollAnchor)
    PersistListScrollAnchor(CollectionScrollSlot.ARTISTS_LIST, artistListState, onSaveScrollAnchor)
    PersistListScrollAnchor(CollectionScrollSlot.TRACKS, trackListState, onSaveScrollAnchor)
    PersistGridScrollAnchor(CollectionScrollSlot.GENRES_GRID, genreGridState, onSaveScrollAnchor)
    PersistListScrollAnchor(CollectionScrollSlot.GENRES_LIST, genreListState, onSaveScrollAnchor)
    PersistListScrollAnchor(CollectionScrollSlot.PLAYLISTS, playlistListState, onSaveScrollAnchor)
    PersistListScrollAnchor(CollectionScrollSlot.FOLDERS, folderListState, onSaveScrollAnchor)

    val prevAlbumSort = remember { mutableStateOf(albumSort to albumSortAsc) }
    LaunchedEffect(albumSort, albumSortAsc) {
        val next = albumSort to albumSortAsc
        if (prevAlbumSort.value != next) {
            prevAlbumSort.value = next
            albumGridState.scrollToItem(0, 0)
            albumListState.scrollToItem(0, 0)
        }
    }
    val prevArtistSort = remember { mutableStateOf(artistSort to artistSortAsc) }
    LaunchedEffect(artistSort, artistSortAsc) {
        val next = artistSort to artistSortAsc
        if (prevArtistSort.value != next) {
            prevArtistSort.value = next
            artistGridState.scrollToItem(0, 0)
            artistListState.scrollToItem(0, 0)
        }
    }
    val prevTrackSort = remember { mutableStateOf(trackSort to trackSortAsc) }
    LaunchedEffect(trackSort, trackSortAsc) {
        val next = trackSort to trackSortAsc
        if (prevTrackSort.value != next) {
            prevTrackSort.value = next
            trackListState.scrollToItem(0, 0)
        }
    }
    val prevGenreSort = remember { mutableStateOf(genreSort to genreSortAsc) }
    LaunchedEffect(genreSort, genreSortAsc) {
        val next = genreSort to genreSortAsc
        if (prevGenreSort.value != next) {
            prevGenreSort.value = next
            genreGridState.scrollToItem(0, 0)
            genreListState.scrollToItem(0, 0)
        }
    }
    val prevPlaylistSort = remember { mutableStateOf(playlistSort to playlistSortAsc) }
    LaunchedEffect(playlistSort, playlistSortAsc) {
        val next = playlistSort to playlistSortAsc
        if (prevPlaylistSort.value != next) {
            prevPlaylistSort.value = next
            playlistListState.scrollToItem(0, 0)
        }
    }
    val prevSearchQuery = remember { mutableStateOf(searchQuery) }
    LaunchedEffect(searchQuery) {
        if (prevSearchQuery.value != searchQuery) {
            prevSearchQuery.value = searchQuery
            albumGridState.scrollToItem(0, 0)
            albumListState.scrollToItem(0, 0)
            artistGridState.scrollToItem(0, 0)
            artistListState.scrollToItem(0, 0)
            trackListState.scrollToItem(0, 0)
            genreGridState.scrollToItem(0, 0)
            genreListState.scrollToItem(0, 0)
            playlistListState.scrollToItem(0, 0)
        }
    }

    fun sortKey(raw: String): String {
        val lower = raw.trim().lowercase()
        if (!ignoreLeadingArticles) return lower
        return when {
            lower.startsWith("the ") && lower.length > 4 -> lower.removePrefix("the ").trimStart()
            lower.startsWith("a ") && lower.length > 2 -> lower.removePrefix("a ").trimStart()
            else -> lower
        }
    }

    val sortedAlbums = remember(albums, albumSort, albumSortAsc, searchQuery, ignoreLeadingArticles) {
        val base = if (searchQuery.isBlank()) albums else albums.filter {
            it.album.contains(searchQuery, ignoreCase = true) ||
                it.albumArtist.contains(searchQuery, ignoreCase = true)
        }
        when (albumSort) {
            AlbumSortOption.NAME_ASC, AlbumSortOption.NAME_DESC ->
                if (albumSortAsc) base.sortedBy { sortKey(it.album) } else base.sortedByDescending { sortKey(it.album) }
            AlbumSortOption.ARTIST ->
                if (albumSortAsc) base.sortedBy { sortKey(it.albumArtist) } else base.sortedByDescending { sortKey(it.albumArtist) }
            AlbumSortOption.YEAR ->
                if (albumSortAsc) base.sortedBy { it.year } else base.sortedByDescending { it.year }
            AlbumSortOption.TRACK_COUNT ->
                if (albumSortAsc) base.sortedBy { it.trackCount } else base.sortedByDescending { it.trackCount }
        }
    }

    val sortedArtists = remember(artists, artistSort, artistSortAsc, searchQuery, ignoreLeadingArticles) {
        val base = if (searchQuery.isBlank()) artists else artists.filter {
            it.artist.contains(searchQuery, ignoreCase = true)
        }
        when (artistSort) {
            ArtistSortOption.NAME_ASC, ArtistSortOption.NAME_DESC ->
                if (artistSortAsc) base.sortedBy { sortKey(it.artist) } else base.sortedByDescending { sortKey(it.artist) }
            ArtistSortOption.ALBUM_COUNT ->
                if (artistSortAsc) base.sortedBy { it.albumCount } else base.sortedByDescending { it.albumCount }
            ArtistSortOption.TRACK_COUNT ->
                if (artistSortAsc) base.sortedBy { it.trackCount } else base.sortedByDescending { it.trackCount }
        }
    }

    val sortedTracks = remember(tracks, trackSort, trackSortAsc) {
        when (trackSort) {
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
    }

    val sortedGenres = remember(genres, genreSort, genreSortAsc, searchQuery) {
        val base = if (searchQuery.isBlank()) genres else genres.filter {
            it.genre.contains(searchQuery, ignoreCase = true)
        }
        when (genreSort) {
            GenreSortOption.NAME_ASC, GenreSortOption.NAME_DESC ->
                if (genreSortAsc) base.sortedBy { it.genre.lowercase() } else base.sortedByDescending { it.genre.lowercase() }
            GenreSortOption.TRACK_COUNT ->
                if (genreSortAsc) base.sortedBy { it.trackCount } else base.sortedByDescending { it.trackCount }
        }
    }

    val sortedPlaylists = remember(playlists, playlistTrackCounts, playlistSort, playlistSortAsc, searchQuery) {
        sortPlaylists(
            playlists = playlists,
            trackCounts = playlistTrackCounts,
            sortOption = playlistSort,
            ascending = playlistSortAsc,
            searchQuery = searchQuery
        )
    }

    val albumsAlphabetical = !albumsIsGrid && (albumSort == AlbumSortOption.NAME_ASC || albumSort == AlbumSortOption.NAME_DESC)
    val artistsAlphabetical = !artistsIsGrid && (artistSort == ArtistSortOption.NAME_ASC || artistSort == ArtistSortOption.NAME_DESC)
    val tracksAlphabetical = trackSort == TrackSortOption.TITLE_ASC || trackSort == TrackSortOption.TITLE_DESC

    val artistArtUris = remember(tracks) {
        val map = LinkedHashMap<String, LinkedHashSet<String>>()
        tracks.forEach { tr ->
            val art = tr.albumArtUri
            if (!art.isNullOrBlank()) {
                val set = map.getOrPut(tr.artist) { LinkedHashSet() }
                if (set.size < 6) set.add(art)
            }
        }
        map.mapValues { it.value.toList() }
    }
    val genreArtUris = remember(tracks) {
        val map = LinkedHashMap<String, LinkedHashSet<String>>()
        tracks.forEach { tr ->
            val art = tr.albumArtUri
            if (!art.isNullOrBlank()) {
                val key = tr.genre.ifBlank { "Unknown Genre" }
                val set = map.getOrPut(key) { LinkedHashSet() }
                if (set.size < 6) set.add(art)
            }
        }
        map.mapValues { it.value.toList() }
    }

    val albumHeaderIndices = remember(sortedAlbums, albumsAlphabetical) {
        if (!albumsAlphabetical) emptyMap()
        else buildSectionHeaderIndexMap(sortedAlbums) { it.album }
    }
    val artistHeaderIndices = remember(sortedArtists, artistsAlphabetical) {
        if (!artistsAlphabetical) emptyMap()
        else buildSectionHeaderIndexMap(sortedArtists) { it.artist }
    }
    val trackHeaderIndices = remember(sortedTracks, tracksAlphabetical) {
        if (!tracksAlphabetical) emptyMap()
        else buildSectionHeaderIndexMap(sortedTracks) { it.title }
    }

    val albumRows = remember(sortedAlbums, albumsAlphabetical) {
        buildGroupedRows(sortedAlbums, albumsAlphabetical) { it.album }
    }
    val artistRows = remember(sortedArtists, artistsAlphabetical) {
        buildGroupedRows(sortedArtists, artistsAlphabetical) { it.artist }
    }
    val trackRows = remember(sortedTracks, tracksAlphabetical) {
        buildGroupedRows(sortedTracks, tracksAlphabetical) { it.title }
    }
    val folderModels = remember(tracks, safFolders) {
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
        rows.sortedWith(
            compareBy<FolderRowModel> { it.leafName.lowercase() }
                .thenBy { it.parentLabel.lowercase() }
        )
    }

    val isCompactLandscapeForGrid = rememberIsCompactLandscape()
    val effectiveAlbumGridColumns = if (isCompactLandscapeForGrid) 4 else albumGridColumns.coerceIn(2, 3)

    val favoriteScrollTarget = rememberMetroScrollTarget(favoriteListState)
    val albumGridScrollTarget = rememberMetroScrollTarget(albumGridState, columns = effectiveAlbumGridColumns)
    val albumListScrollTarget = rememberMetroScrollTarget(albumListState)
    val artistGridScrollTarget = rememberMetroScrollTarget(artistGridState, columns = effectiveAlbumGridColumns)
    val artistListScrollTarget = rememberMetroScrollTarget(artistListState)
    val trackScrollTarget = rememberMetroScrollTarget(trackListState)
    val genreGridScrollTarget = rememberMetroScrollTarget(genreGridState, columns = effectiveAlbumGridColumns)
    val genreListScrollTarget = rememberMetroScrollTarget(genreListState)
    val playlistScrollTarget = rememberMetroScrollTarget(playlistListState)
    val folderScrollTarget = rememberMetroScrollTarget(folderListState)

    val shortDateFormat = remember { SimpleDateFormat("MMM ''yy", Locale.US) }

    fun letterLabel(raw: String): String = jumpCharFor(raw).lowercaseChar().toString()

    fun dateLabelMs(epochMs: Long): String {
        if (epochMs <= 0L) return "?"
        return shortDateFormat.format(Date(epochMs)).lowercase(Locale.US)
    }

    fun labelForTabIndex(logicalTab: Int, index: Int): String = when (logicalTab) {
        0 -> favourites.getOrNull(index)?.title?.let(::letterLabel).orEmpty()
        1 -> {
            val album = if (albumsIsGrid) {
                sortedAlbums.getOrNull(index)
            } else {
                when (val row = albumRows.getOrNull(index)) {
                    is GroupedRow.Header -> return row.letter.lowercaseChar().toString()
                    is GroupedRow.Entry -> row.item
                    null -> null
                }
            }
            if (album == null) "" else when (albumSort) {
                AlbumSortOption.NAME_ASC, AlbumSortOption.NAME_DESC -> letterLabel(sortKey(album.album))
                AlbumSortOption.ARTIST -> letterLabel(sortKey(album.albumArtist))
                AlbumSortOption.YEAR -> if (album.year > 0) album.year.toString() else "?"
                AlbumSortOption.TRACK_COUNT -> "${album.trackCount}t"
            }
        }
        2 -> {
            val artist = if (artistsIsGrid) {
                sortedArtists.getOrNull(index)
            } else {
                when (val row = artistRows.getOrNull(index)) {
                    is GroupedRow.Header -> return row.letter.lowercaseChar().toString()
                    is GroupedRow.Entry -> row.item
                    null -> null
                }
            }
            if (artist == null) "" else when (artistSort) {
                ArtistSortOption.NAME_ASC, ArtistSortOption.NAME_DESC -> letterLabel(sortKey(artist.artist))
                ArtistSortOption.ALBUM_COUNT -> "${artist.albumCount}a"
                ArtistSortOption.TRACK_COUNT -> "${artist.trackCount}t"
            }
        }
        3 -> {
            val track = when (val row = trackRows.getOrNull(index)) {
                is GroupedRow.Header -> return row.letter.lowercaseChar().toString()
                is GroupedRow.Entry -> row.item
                null -> null
            }
            if (track == null) "" else when (trackSort) {
                TrackSortOption.TITLE_ASC, TrackSortOption.TITLE_DESC -> letterLabel(track.title)
                TrackSortOption.ARTIST -> letterLabel(track.artist)
                TrackSortOption.ALBUM -> letterLabel(track.album)
                TrackSortOption.DATE_ADDED -> dateLabelMs(track.dateAddedSec * 1000L)
                TrackSortOption.DURATION -> formatDurationMs(track.durationMs)
            }
        }
        4 -> sortedGenres.getOrNull(index)?.let { genre ->
            when (genreSort) {
                GenreSortOption.NAME_ASC, GenreSortOption.NAME_DESC -> letterLabel(genre.genre)
                GenreSortOption.TRACK_COUNT -> "${genre.trackCount}t"
            }
        }.orEmpty()
        5 -> sortedPlaylists.getOrNull(index)?.let { pl ->
            if (pl.isPinned) "pin" else when (playlistSort) {
                PlaylistSortOption.NAME_ASC, PlaylistSortOption.NAME_DESC -> letterLabel(pl.name)
                PlaylistSortOption.TRACK_COUNT -> "${playlistTrackCounts[pl.id] ?: 0}t"
                PlaylistSortOption.DATE_MODIFIED -> dateLabelMs(pl.modifiedAtMs)
                PlaylistSortOption.DATE_CREATED -> dateLabelMs(pl.createdAtMs)
            }
        }.orEmpty()
        6 -> folderModels.getOrNull(index)?.leafName?.let(::letterLabel).orEmpty()
        else -> ""
    }

    fun scrollTargetForTab(logicalTab: Int) = when (logicalTab) {
        0 -> favoriteScrollTarget
        1 -> if (albumsIsGrid) albumGridScrollTarget else albumListScrollTarget
        2 -> if (artistsIsGrid) artistGridScrollTarget else artistListScrollTarget
        3 -> trackScrollTarget
        4 -> if (genresIsGrid) genreGridScrollTarget else genreListScrollTarget
        5 -> playlistScrollTarget
        else -> folderScrollTarget
    }

    val activeHeaderMap = when (currentLogicalTab) {
        1 -> if (!albumsIsGrid) albumHeaderIndices else emptyMap()
        2 -> if (!artistsIsGrid) artistHeaderIndices else emptyMap()
        3 -> trackHeaderIndices
        else -> emptyMap()
    }
    val activeListState = when (currentLogicalTab) {
        1 -> albumListState
        2 -> artistListState
        else -> trackListState
    }

    fun openJumpList() {
        jumpZoomJob?.cancel()
        isJumpListClosing = false
        jumpZoomOrigin = TransformOrigin.Center
        jumpListMounted = true
        jumpZoomJob = scope.launch {
            val openMs = motionConfig.scaleDuration(170, isPage = true)
            if (effectiveAnimationsEnabled && openMs > 0) {
                jumpZoomProgress.snapTo(0f)
                jumpZoomProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = openMs, easing = MetroEaseOut)
                )
            } else {
                jumpZoomProgress.snapTo(1f)
            }
        }
    }

    fun selectJumpLetter(letter: Char, origin: TransformOrigin) {
        if (isJumpListClosing) return
        val targetIdx = activeHeaderMap[letter] ?: return
        jumpZoomJob?.cancel()
        jumpZoomOrigin = origin
        isJumpListClosing = true
        jumpZoomJob = scope.launch {
            try {
                activeListState.scrollToItem(targetIdx)
                val closeMs = motionConfig.scaleDuration(180, isPage = true)
                if (effectiveAnimationsEnabled && closeMs > 0) {
                    jumpZoomProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = closeMs, easing = MetroTurnstileEaseOut)
                    )
                } else {
                    jumpZoomProgress.snapTo(0f)
                }
            } finally {
                withContext(NonCancellable) {
                    jumpZoomProgress.snapTo(0f)
                    isJumpListClosing = false
                    jumpListMounted = false
                }
            }
        }
    }

    fun dismissJumpList() {
        if (!jumpListMounted || isJumpListClosing) return
        jumpZoomJob?.cancel()
        jumpZoomOrigin = TransformOrigin.Center
        isJumpListClosing = true
        jumpZoomJob = scope.launch {
            try {
                val closeMs = motionConfig.scaleDuration(180, isPage = true)
                if (effectiveAnimationsEnabled && closeMs > 0) {
                    jumpZoomProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = closeMs, easing = MetroTurnstileEaseOut)
                    )
                } else {
                    jumpZoomProgress.snapTo(0f)
                }
            } finally {
                withContext(NonCancellable) {
                    jumpZoomProgress.snapTo(0f)
                    isJumpListClosing = false
                    jumpListMounted = false
                }
            }
        }
    }

    var isFavSelectionMode by remember { mutableStateOf(false) }
    var selectedFavRemoveIds by remember { mutableStateOf(emptySet<Long>()) }

    LaunchedEffect(currentLogicalTab, favourites.isEmpty()) {
        if (currentLogicalTab != 0 || favourites.isEmpty()) {
            isFavSelectionMode = false
            selectedFavRemoveIds = emptySet()
        }
    }

    BackHandler(enabled = currentLogicalTab == 0 && isFavSelectionMode) {
        selectedFavRemoveIds = emptySet()
        isFavSelectionMode = false
    }

    BackHandler(enabled = jumpListMounted) {
        dismissJumpList()
    }

    androidx.compose.runtime.LaunchedEffect(albumsIsGrid, artistsIsGrid, currentLogicalTab) {
        if ((currentLogicalTab == 1 && albumsIsGrid) || (currentLogicalTab == 2 && artistsIsGrid) || currentLogicalTab !in 1..3) {
            jumpZoomJob?.cancel()
            jumpZoomProgress.snapTo(0f)
            isJumpListClosing = false
            jumpListMounted = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .metroScreenBackground()
    ) {
        if (!watermarkArtist.isNullOrBlank()) {
            Text(
                text = watermarkArtist.uppercase(),
                style = MaterialTheme.typography.displayLarge,
                color = colors.onBackground,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 100.dp)
                    .graphicsLayer {
                        alpha = if (colors.isDark) 0.055f else 0.045f
                        translationX = 16f * density
                        scaleX = 2.1f
                        scaleY = 2.1f
                    }
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(
                    if (jumpListMounted || jumpZoomProgress.value > 0.001f) {
                        Modifier.graphicsLayer {
                            val p = jumpZoomProgress.value
                            val s = 1f - 0.14f * p
                            scaleX = s
                            scaleY = s
                            alpha = if (isJumpListClosing) {
                                ((1f - p - 0.18f) / 0.82f).coerceIn(0f, 1f)
                            } else {
                                (1f - p * 1.35f).coerceIn(0f, 1f)
                            }
                            transformOrigin = TransformOrigin.Center
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            val isCompactLandscape = rememberIsCompactLandscape()
            MetroPivotHeader(
                title = "COLLECTION",
                tabs = tabs,
                pagerState = pagerState,
                onSelectTab = ::scrollToLogicalTab,
                onBack = null,
                circular = true,
                modifier = Modifier.padding(top = if (isCompactLandscape) 2.dp else 6.dp)
            )

            var lastPivotPage by remember { mutableIntStateOf(pagerState.currentPage) }
            val pivotBodyLagDp = remember { Animatable(0f) }
            LaunchedEffect(pagerState.currentPage, effectiveAnimationsEnabled) {
                val delta = pagerState.currentPage - lastPivotPage
                lastPivotPage = pagerState.currentPage
                if (effectiveAnimationsEnabled && delta != 0) {
                    val dir = if (delta > 0) 1f else -1f
                    pivotBodyLagDp.snapTo(dir * 44f)
                    pivotBodyLagDp.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 260, easing = MetroPivotEaseOut)
                    )
                } else {
                    pivotBodyLagDp.snapTo(0f)
                }
            }

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                contentPadding = PaddingValues(end = 32.dp),
                flingBehavior = rememberMetroPivotFlingBehavior(pagerState, motionConfig),
                modifier = Modifier.weight(1f)
            ) { page ->
                val lagModifier = if (page == pagerState.currentPage && kotlin.math.abs(pivotBodyLagDp.value) > 0.05f) {
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = pivotBodyLagDp.value * density
                        }
                } else {
                    Modifier.fillMaxSize()
                }
                Box(modifier = lagModifier) {
                val logicalTab = wrapPanoramaPageIndex(page, tabs.size)
                when (logicalTab) {
                    0 -> FavoritesPane(
                        favourites = favourites,
                        listState = favoriteListState,
                        currentTrackId = currentTrackId,
                        isSelectionMode = isFavSelectionMode,
                        selectedIds = selectedFavRemoveIds,
                        animationsEnabled = featherEnabled,
                        onToggleSelect = { id ->
                            selectedFavRemoveIds = if (id in selectedFavRemoveIds) {
                                selectedFavRemoveIds - id
                            } else {
                                selectedFavRemoveIds + id
                            }
                        },
                        onReorderFavourites = onReorderFavourites,
                        onPlay = { list, idx -> onTapTrack(list, idx) },
                        trackContextActions = { tr ->
                            listOf(
                                MetroMenuOption("play next") {
                                    onPlayNext(listOf(tr))
                                    actionFeedback = "playing next: ${tr.title.lowercase()}"
                                },
                                MetroMenuOption("add to queue") {
                                    onAddToQueue(listOf(tr))
                                    actionFeedback = "added to queue: ${tr.title.lowercase()}"
                                },
                                MetroMenuOption("add to playlist") {
                                    tracksPendingPlaylist = listOf(tr)
                                },
                                MetroMenuOption("remove from favorites") {
                                    onRemoveFavourites(listOf(tr.id))
                                    actionFeedback = "removed from favorites"
                                }
                            )
                        }
                    )
                    1 -> AlbumsPane(
                        albums = sortedAlbums,
                        albumRows = albumRows,
                        isGrid = albumsIsGrid,
                        gridColumns = albumGridColumns,
                        gridState = albumGridState,
                        listState = albumListState,
                        showAlphabetHeaders = albumsAlphabetical,
                        animationsEnabled = effectiveAnimationsEnabled,
                        featherEnabled = featherEnabled,
                        onOpenJumpList = { if (!albumsIsGrid) openJumpList() },
                        albumContextActions = { album ->
                            val albumTracks = tracks.filter { it.album == album.album }.sortedBy { it.trackNumber }
                            if (albumTracks.isEmpty()) emptyList() else listOf(
                                MetroMenuOption("play") { onPlayTracks(albumTracks, 0) },
                                MetroMenuOption("shuffle") { onPlayTracks(albumTracks.shuffled(), 0) },
                                MetroMenuOption("play next") {
                                    onPlayNext(albumTracks)
                                    actionFeedback = "playing next: ${album.album.lowercase()}"
                                },
                                MetroMenuOption("add to queue") {
                                    onAddToQueue(albumTracks)
                                    actionFeedback = "added ${albumTracks.size} tracks to queue"
                                },
                                MetroMenuOption("add to playlist") {
                                    tracksPendingPlaylist = albumTracks
                                }
                            )
                        },
                        onSelectAlbum = { album -> onOpenAlbum(album) },
                        onPickSafFolder = onPickSafFolder,
                        onRescan = onRescanLibrary
                    )
                    2 -> ArtistsPane(
                        artists = sortedArtists,
                        artistRows = artistRows,
                        artistArtUris = artistArtUris,
                        isGrid = artistsIsGrid,
                        gridColumns = albumGridColumns,
                        gridState = artistGridState,
                        listState = artistListState,
                        showAlphabetHeaders = artistsAlphabetical,
                        animationsEnabled = featherEnabled,
                        onOpenJumpList = { if (!artistsIsGrid) openJumpList() },
                        artistContextActions = { artist ->
                            val artistTracks = tracks.filter { it.artist == artist.artist }
                            if (artistTracks.isEmpty()) emptyList() else listOf(
                                MetroMenuOption("play") { onPlayTracks(artistTracks, 0) },
                                MetroMenuOption("shuffle") { onPlayTracks(artistTracks.shuffled(), 0) },
                                MetroMenuOption("play next") {
                                    onPlayNext(artistTracks)
                                    actionFeedback = "playing next: ${artist.artist.lowercase()}"
                                },
                                MetroMenuOption("add to queue") {
                                    onAddToQueue(artistTracks)
                                    actionFeedback = "added ${artistTracks.size} tracks to queue"
                                },
                                MetroMenuOption("add to playlist") {
                                    tracksPendingPlaylist = artistTracks
                                }
                            )
                        },
                        onSelectArtist = { artist ->
                            onOpenArtist(artist.artist)
                        },
                        onPickSafFolder = onPickSafFolder,
                        onRescan = onRescanLibrary
                    )
                    3 -> TracksPane(
                        tracks = sortedTracks,
                        trackRows = trackRows,
                        listState = trackListState,
                        currentTrackId = currentTrackId,
                        showAlphabetHeaders = tracksAlphabetical,
                        animationsEnabled = featherEnabled,
                        onOpenJumpList = ::openJumpList,
                        trackContextActions = { tr ->
                            listOf(
                                MetroMenuOption("play next") {
                                    onPlayNext(listOf(tr))
                                    actionFeedback = "playing next: ${tr.title.lowercase()}"
                                },
                                MetroMenuOption("add to queue") {
                                    onAddToQueue(listOf(tr))
                                    actionFeedback = "added to queue: ${tr.title.lowercase()}"
                                },
                                MetroMenuOption("add to playlist") {
                                    tracksPendingPlaylist = listOf(tr)
                                },
                                MetroMenuOption("go to album") {
                                    onOpenAlbumByName(tr.album)
                                },
                                MetroMenuOption("go to artist") {
                                    onOpenArtist(tr.artist)
                                },
                                MetroMenuOption("track info") {
                                    trackInfoTarget = tr
                                }
                            )
                        },
                        onPlay = { idx -> onTapTrack(sortedTracks, idx) },
                        onPickSafFolder = onPickSafFolder,
                        onRescan = onRescanLibrary
                    )
                    4 -> GenresPane(
                        genres = sortedGenres,
                        genreArtUris = genreArtUris,
                        isGrid = genresIsGrid,
                        gridColumns = albumGridColumns,
                        gridState = genreGridState,
                        listState = genreListState,
                        animationsEnabled = featherEnabled,
                        genreContextActions = { genre ->
                            val gTracks = tracks.filter { it.genre.ifBlank { "Unknown Genre" } == genre.genre }
                            if (gTracks.isEmpty()) emptyList() else listOf(
                                MetroMenuOption("play") { onPlayTracks(gTracks, 0) },
                                MetroMenuOption("shuffle") { onPlayTracks(gTracks.shuffled(), 0) },
                                MetroMenuOption("play next") {
                                    onPlayNext(gTracks)
                                    actionFeedback = "playing next: ${genre.genre.lowercase()}"
                                },
                                MetroMenuOption("add to queue") {
                                    onAddToQueue(gTracks)
                                    actionFeedback = "added ${gTracks.size} tracks to queue"
                                },
                                MetroMenuOption("add to playlist") {
                                    tracksPendingPlaylist = gTracks
                                }
                            )
                        },
                        onPickSafFolder = onPickSafFolder,
                        onRescan = onRescanLibrary
                    ) { genre ->
                        onOpenGenre(genre.genre)
                    }
                    5 -> PlaylistsPane(
                        playlists = sortedPlaylists,
                        playlistTrackCounts = playlistTrackCounts,
                        listState = playlistListState,
                        tracks = tracks,
                        animationsEnabled = featherEnabled,
                        showCreateDialog = showCreatePlaylistDialog,
                        onShowCreateDialogChange = { showCreatePlaylistDialog = it },
                        playlistTracksFlow = playlistTracksFlow,
                        onOpenPlaylist = onOpenPlaylist,
                        playlistContextActions = { pl, plTracks ->
                            val pinnedCount = playlists.count { it.isPinned }
                            buildList {
                                if (plTracks.isNotEmpty()) {
                                    add(MetroMenuOption("play") { onPlayTracks(plTracks, 0) })
                                    add(MetroMenuOption("shuffle") { onPlayTracks(plTracks.shuffled(), 0) })
                                    add(MetroMenuOption("play next") {
                                        onPlayNext(plTracks)
                                        actionFeedback = "playing next: ${pl.name.lowercase()}"
                                    })
                                    add(MetroMenuOption("add to queue") {
                                        onAddToQueue(plTracks)
                                        actionFeedback = "added ${plTracks.size} tracks to queue"
                                    })
                                }
                                if (pl.isPinned) {
                                    add(MetroMenuOption("unpin playlist") {
                                        onSetPlaylistPinned(pl.id, false) { ok ->
                                            if (ok) actionFeedback = "unpinned ${pl.name.lowercase()}"
                                        }
                                    })
                                } else {
                                    add(MetroMenuOption("pin playlist") {
                                        if (pinnedCount >= PlaylistEntity.MAX_PINNED_PLAYLISTS) {
                                            actionFeedback = "max ${PlaylistEntity.MAX_PINNED_PLAYLISTS} pinned playlists"
                                        } else {
                                            onSetPlaylistPinned(pl.id, true) { ok ->
                                                actionFeedback = if (ok) {
                                                    "pinned ${pl.name.lowercase()}"
                                                } else {
                                                    "max ${PlaylistEntity.MAX_PINNED_PLAYLISTS} pinned playlists"
                                                }
                                            }
                                        }
                                    })
                                }
                                add(MetroMenuOption("rename playlist") {
                                    playlistPendingRename = pl
                                })
                                add(MetroMenuOption("delete playlist") {
                                    onDeletePlaylist(pl.id)
                                    actionFeedback = "deleted ${pl.name.lowercase()}"
                                })
                            }
                        },
                        onCreatePlaylist = onCreatePlaylist,
                        onDeletePlaylist = onDeletePlaylist,
                        onAddTracksToPlaylist = onAddTracksToPlaylist
                    )
                    6 -> FoldersPane(
                        folders = folderModels,
                        listState = folderListState,
                        animationsEnabled = featherEnabled,
                        folderContextActions = { folderInfo ->
                            buildList {
                                if (folderInfo.tracks.isNotEmpty()) {
                                    add(MetroMenuOption("play") { onPlayTracks(folderInfo.tracks, 0) })
                                    add(MetroMenuOption("shuffle") { onPlayTracks(folderInfo.tracks.shuffled(), 0) })
                                    add(MetroMenuOption("play next") {
                                        onPlayNext(folderInfo.tracks)
                                        actionFeedback = "playing next: ${folderInfo.leafName.lowercase()}"
                                    })
                                    add(MetroMenuOption("add to queue") {
                                        onAddToQueue(folderInfo.tracks)
                                        actionFeedback = "added ${folderInfo.tracks.size} tracks to queue"
                                    })
                                }
                                folderInfo.safTreeUri?.let { treeUri ->
                                    add(MetroMenuOption("remove folder") {
                                        onRemoveSafFolder(treeUri)
                                        actionFeedback = "removed ${folderInfo.leafName.lowercase()}"
                                    })
                                }
                            }
                        },
                        onOpenFolder = { folderInfo ->
                            onOpenFolder(folderInfo.rawPath, folderInfo.leafName, folderInfo.safTreeUri)
                        },
                        onPickSafFolder = onPickSafFolder,
                        onRescan = onRescanLibrary
                    )
                }

                if (scrollbarPosition != CollectionScrollbarPosition.BOTTOM) {
                    val densityForBar = androidx.compose.ui.platform.LocalDensity.current
                    val verticalBottomPad = with(densityForBar) {
                        miniPlayerBottomInsetPx().toDp()
                    } + 8.dp
                    MetroFastScrollbar(
                        scrollTarget = scrollTargetForTab(logicalTab),
                        position = scrollbarPosition,
                        labelForIndex = { idx -> labelForTabIndex(logicalTab, idx) },
                        modifier = Modifier
                            .align(
                                if (scrollbarPosition == CollectionScrollbarPosition.RIGHT) {
                                    Alignment.CenterEnd
                                } else {
                                    Alignment.CenterStart
                                }
                            )
                            .padding(top = 8.dp, bottom = verticalBottomPad)
                    )
                }
                }
            }

            val appBarActions = remember(
                currentLogicalTab,
                albumsIsGrid,
                artistsIsGrid,
                genresIsGrid,
                sortedTracks,
                favourites,
                isFavSelectionMode,
                selectedFavRemoveIds,
                isSortSheetOpen,
                onOpenSortSheet,
                onOpenSearch,
                onPickSafFolder,
                onRescanLibrary,
                onRemoveFavourites,
                onToggleAlbumsGrid,
                onToggleArtistsGrid,
                onToggleGenresGrid
            ) {
                val searchAction = MetroAppBarAction(
                    icon = Icons.Default.Search,
                    label = "search",
                    onClick = onOpenSearch
                )
                val sortAction = MetroAppBarAction(
                    icon = Icons.AutoMirrored.Filled.Sort,
                    label = "sort",
                    active = isSortSheetOpen,
                    onClick = { onOpenSortSheet(currentLogicalTab) }
                )
                val shuffleAction = MetroAppBarAction(
                    icon = Icons.Default.Shuffle,
                    label = "shuffle",
                    onClick = {
                        if (sortedTracks.isNotEmpty()) onPlayTracks(sortedTracks.shuffled(), 0)
                    }
                )
                when (currentLogicalTab) {
                    0 -> if (isFavSelectionMode) {
                        listOf(
                            MetroAppBarAction(
                                icon = Icons.Default.Delete,
                                label = "remove",
                                active = selectedFavRemoveIds.isNotEmpty(),
                                onClick = {
                                    if (selectedFavRemoveIds.isNotEmpty()) {
                                        onRemoveFavourites(selectedFavRemoveIds.toList())
                                    }
                                    selectedFavRemoveIds = emptySet()
                                    isFavSelectionMode = false
                                }
                            ),
                            MetroAppBarAction(
                                icon = Icons.Default.Close,
                                label = "cancel",
                                onClick = {
                                    selectedFavRemoveIds = emptySet()
                                    isFavSelectionMode = false
                                }
                            )
                        )
                    } else {
                        listOf(
                            MetroAppBarAction(
                                icon = Icons.AutoMirrored.Filled.PlaylistAddCheck,
                                label = "select",
                                onClick = {
                                    if (favourites.isNotEmpty()) {
                                        selectedFavRemoveIds = emptySet()
                                        isFavSelectionMode = true
                                    }
                                }
                            ),
                            MetroAppBarAction(
                                icon = Icons.Default.Shuffle,
                                label = "shuffle",
                                onClick = {
                                    if (favourites.isNotEmpty()) onPlayTracks(favourites.shuffled(), 0)
                                }
                            ),
                            searchAction
                        )
                    }
                    1 -> listOf(
                        MetroAppBarAction(
                            icon = if (albumsIsGrid) Icons.Default.ViewList else Icons.Default.GridView,
                            label = if (albumsIsGrid) "list" else "grid",
                            onClick = { onToggleAlbumsGrid(!albumsIsGrid) }
                        ),
                        searchAction,
                        sortAction
                    )
                    2 -> listOf(
                        MetroAppBarAction(
                            icon = if (artistsIsGrid) Icons.Default.ViewList else Icons.Default.GridView,
                            label = if (artistsIsGrid) "list" else "grid",
                            onClick = { onToggleArtistsGrid(!artistsIsGrid) }
                        ),
                        searchAction,
                        sortAction
                    )
                    3 -> listOf(shuffleAction, searchAction, sortAction)
                    4 -> listOf(
                        MetroAppBarAction(
                            icon = if (genresIsGrid) Icons.Default.ViewList else Icons.Default.GridView,
                            label = if (genresIsGrid) "list" else "grid",
                            onClick = { onToggleGenresGrid(!genresIsGrid) }
                        ),
                        searchAction,
                        sortAction
                    )
                    5 -> listOf(
                        MetroAppBarAction(
                            icon = Icons.Default.Add,
                            label = "new",
                            onClick = { showCreatePlaylistDialog = true }
                        ),
                        searchAction,
                        sortAction
                    )
                    else -> listOf(
                        MetroAppBarAction(
                            icon = Icons.Default.Add,
                            label = "add folder",
                            onClick = onPickSafFolder
                        ),
                        searchAction,
                        MetroAppBarAction(
                            icon = Icons.Default.Refresh,
                            label = "rescan",
                            onClick = onRescanLibrary
                        )
                    )
                }
            }
            val secondaryActions = remember(
                currentLogicalTab,
                isFavSelectionMode,
                onOpenQueue,
                onOpenEqualizer,
                onRescanLibrary,
                onOpenSettings
            ) {
                if (currentLogicalTab == 0 && isFavSelectionMode) {
                    emptyList()
                } else {
                    listOf(
                        MetroAppBarAction(Icons.Default.QueueMusic, "queue", onOpenQueue),
                        MetroAppBarAction(Icons.Default.Equalizer, "DSP + EQ", onOpenEqualizer),
                        MetroAppBarAction(Icons.Default.Refresh, "rescan library", onRescanLibrary),
                        MetroAppBarAction(Icons.Default.Settings, "settings", onOpenSettings)
                    )
                }
            }

            val feedbackFadeMs = motionConfig.scaleDuration(180)
            AnimatedVisibility(
                visible = !actionFeedback.isNullOrBlank(),
                enter = if (!effectiveAnimationsEnabled || feedbackFadeMs <= 0) EnterTransition.None else fadeIn(tween(feedbackFadeMs)),
                exit = if (!effectiveAnimationsEnabled || feedbackFadeMs <= 0) ExitTransition.None else fadeOut(tween(feedbackFadeMs))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.accent)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = actionFeedback.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val registerBottomBar = com.melody.app.ui.metro.LocalMetroBottomBarRegistrar.current
            if (registerBottomBar != null) {
                androidx.compose.runtime.LaunchedEffect(appBarActions, secondaryActions) {
                    registerBottomBar(
                        com.melody.app.ui.metro.MetroBottomBarConfig(
                            primaryActions = appBarActions,
                            secondaryActions = secondaryActions
                        )
                    )
                }
            } else {
                miniPlayer?.invoke()
                MetroAppBar(
                    primaryActions = appBarActions,
                    secondaryActions = secondaryActions
                )
            }
        }

        if (scrollbarPosition == CollectionScrollbarPosition.BOTTOM && !jumpListMounted) {
            MetroFastScrollbar(
                scrollTarget = scrollTargetForTab(currentLogicalTab),
                position = CollectionScrollbarPosition.BOTTOM,
                labelForIndex = { idx -> labelForTabIndex(currentLogicalTab, idx) },
                bottomInsetPx = miniPlayerBottomInsetPx,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        if (jumpListMounted) {
            MetroAlphabetJumpList(
                availableLetters = activeHeaderMap.keys,
                onSelectLetter = { letter -> selectJumpLetter(letter, TransformOrigin.Center) },
                onDismiss = ::dismissJumpList,
                zoomProgress = { jumpZoomProgress.value },
                isClosing = isJumpListClosing,
                pivotOrigin = jumpZoomOrigin,
                onSelectLetterWithOrigin = ::selectJumpLetter
            )
        }

        playlistPendingRename?.let { target ->
            MetroPlaylistNameSheet(
                title = "rename playlist",
                initialName = target.name,
                onSave = { newName ->
                    onRenamePlaylist(target.id, newName)
                    actionFeedback = "renamed to ${newName.lowercase()}"
                    playlistPendingRename = null
                },
                onDismiss = { playlistPendingRename = null }
            )
        }

        tracksPendingPlaylist?.let { pending ->
            val countLabel = if (pending.size == 1) "1 track" else "${pending.size} tracks"
            MetroAddToPlaylistDialog(
                playlists = playlists,
                trackCountLabel = countLabel,
                onSelectPlaylist = { pl ->
                    onAddTracksToPlaylist(pl.id, pending.map { it.id })
                    actionFeedback = "added $countLabel to ${pl.name.lowercase()}"
                },
                onCreateNewPlaylist = { newName ->
                    onCreatePlaylist(newName, pending.map { it.id })
                    actionFeedback = "created ${newName.lowercase()}"
                },
                onDismiss = { tracksPendingPlaylist = null }
            )
        }

        trackInfoTarget?.let { infoTrack ->
            MetroTrackInfoDialog(
                track = infoTrack,
                onDismiss = { trackInfoTarget = null }
            )
        }
    }
}

@Composable
private fun EmptyLibraryFolderPrompt(
    message: String,
    onPickSafFolder: () -> Unit,
    onRescan: () -> Unit,
    animationsEnabled: Boolean
) {
    val colors = LocalMetroColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = message.lowercase(),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onBackgroundMuted
        )
        Text(
            text = "tap below to pick your music folder or rescan",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onBackgroundMuted.copy(alpha = 0.78f)
        )
        Spacer(Modifier.height(4.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .background(colors.accent, androidx.compose.ui.graphics.RectangleShape)
                    .metroTilt(enabled = animationsEnabled, onClick = onPickSafFolder)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "pick music folder",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .border(1.5.dp, colors.onBackground, androidx.compose.ui.graphics.RectangleShape)
                    .metroTilt(enabled = animationsEnabled, onClick = onRescan)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "rescan",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onBackground,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun FavoritesPane(
    favourites: List<TrackEntity>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    currentTrackId: Long? = null,
    isSelectionMode: Boolean,
    selectedIds: Set<Long>,
    animationsEnabled: Boolean,
    onToggleSelect: (Long) -> Unit,
    onReorderFavourites: (List<Long>) -> Unit,
    onPlay: (List<TrackEntity>, Int) -> Unit,
    trackContextActions: (TrackEntity) -> List<MetroMenuOption>
) {
    val colors = LocalMetroColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reorderController = rememberTrackReorderController(
        tracks = favourites,
        headerItemCount = 0,
        listState = listState,
        onCommitOrder = onReorderFavourites
    )
    val displayTracks = reorderController.orderedTracks

    if (displayTracks.isEmpty()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp)
        ) {
            Text(
                text = "no favourite tracks yet\ntap the heart icon in now playing",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackgroundMuted,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(
            items = displayTracks,
            key = { _, t -> t.id },
            contentType = { _, _ -> "favorite_track" }
        ) { idx, track ->
            val isChecked = track.id in selectedIds
            val isCurrentTrack = currentTrackId != null && track.id == currentTrackId
            val isDragged = reorderController.draggedTrackId == track.id
            val rowContent: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .background(colors.surfaceElevated)
                    ) {
                        if (track.albumArtUri != null) {
                            val thumbReq = remember(track.albumArtUri, context) {
                                ImageRequest.Builder(context)
                                    .data(track.albumArtUri)
                                    .size(160)
                                    .crossfade(false)
                                    .build()
                            }
                            AsyncImage(
                                model = thumbReq,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.LibraryMusic,
                                contentDescription = null,
                                tint = colors.onBackgroundMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isCurrentTrack) colors.accent else colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${track.artist} · ${track.format}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = formatDurationMs(track.durationMs),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onBackgroundMuted
                    )
                    if (isSelectionMode && !reorderController.isDragging) {
                        Spacer(Modifier.width(12.dp))
                        MetroSquareCheckbox(checked = isChecked)
                    }
                }
            }
            val rowInteractionModifier = if (isSelectionMode) {
                Modifier
                    .pointerInput(track.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                reorderController.startDrag(track.id)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                reorderController.dragBy(dragAmount.y) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = { reorderController.finishDrag() },
                            onDragCancel = { reorderController.finishDrag() }
                        )
                    }
                    .clickable {
                        if (!reorderController.isDragging) {
                            onToggleSelect(track.id)
                        }
                    }
            } else {
                Modifier
                    .metroContextMenuAnchor(
                        actions = { trackContextActions(track) },
                        anchorContent = rowContent
                    )
                    .metroTilt(onClick = { onPlay(displayTracks, idx) })
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!isDragged) Modifier.animateItem() else Modifier)
                    .zIndex(if (isDragged) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (isDragged) reorderController.dragOffsetY else 0f
                        val scale = if (isDragged) 1.02f else 1f
                        scaleX = scale
                        scaleY = scale
                    }
                    .then(
                        if (isDragged) {
                            Modifier
                                .background(colors.surfaceElevated, RectangleShape)
                                .border(1.dp, colors.accent, RectangleShape)
                        } else {
                            Modifier
                        }
                    )
                    .metroListEntrance(idx, animationsEnabled)
                    .then(rowInteractionModifier)
            ) {
                rowContent()
            }
        }
    }
}

@Composable
private fun AlbumsPane(
    albums: List<AlbumSummary>,
    albumRows: List<GroupedRow<AlbumSummary>>,
    isGrid: Boolean,
    gridColumns: Int = 2,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    showAlphabetHeaders: Boolean,
    animationsEnabled: Boolean,
    featherEnabled: Boolean,
    onOpenJumpList: () -> Unit,
    albumContextActions: (AlbumSummary) -> List<MetroMenuOption>,
    onSelectAlbum: (AlbumSummary) -> Unit,
    onPickSafFolder: () -> Unit = {},
    onRescan: () -> Unit = {}
) {
    if (albums.isEmpty()) {
        EmptyLibraryFolderPrompt(
            message = "no albums found yet",
            onPickSafFolder = onPickSafFolder,
            onRescan = onRescan,
            animationsEnabled = animationsEnabled
        )
        return
    }
    val colors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    val context = LocalContext.current
    if (isGrid) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(if (isCompactLandscape) 4 else gridColumns.coerceIn(2, 3)),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 8.dp,
                top = if (isCompactLandscape) 8.dp else 16.dp,
                bottom = 84.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            itemsIndexed(
                items = albums,
                key = { idx, a -> "${a.album}_${a.albumArtist}_$idx" },
                contentType = { _, _ -> "album_grid" }
            ) { idx, album ->
                MetroAlbumLiveTile(
                    albumTitle = album.album,
                    albumArtist = album.albumArtist,
                    trackCount = album.trackCount,
                    artUri = album.albumArtUri,
                    animationsEnabled = animationsEnabled,
                    onClick = { onSelectAlbum(album) },
                    modifier = Modifier
                        .metroListEntrance(idx, featherEnabled)
                        .metroContextMenuAnchor(
                            actions = { albumContextActions(album) },
                            anchorContent = {
                                MetroAlbumLiveTile(
                                    albumTitle = album.album,
                                    albumArtist = album.albumArtist,
                                    trackCount = album.trackCount,
                                    artUri = album.albumArtUri,
                                    animationsEnabled = false,
                                    onClick = {}
                                )
                            }
                        )
                )
            }
        }
    } else {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = albumRows,
                key = { idx, row ->
                    when (row) {
                        is GroupedRow.Header -> "hdr_${row.letter}_$idx"
                        is GroupedRow.Entry -> "alb_${row.item.album}_${row.item.albumArtist}_${row.flatIndex}"
                    }
                },
                contentType = { _, row -> if (row is GroupedRow.Header) "alpha_header" else "album_list" }
            ) { _, row ->
                when (row) {
                    is GroupedRow.Header -> MetroAlphabetSectionHeader(
                        letter = row.letter,
                        onClick = onOpenJumpList
                    )
                    is GroupedRow.Entry -> {
                        val album = row.item
                        val rowContent: @Composable () -> Unit = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val artReq = remember(album.albumArtUri, context) {
                                    ImageRequest.Builder(context).data(album.albumArtUri).size(180).crossfade(false).build()
                                }
                                AsyncImage(
                                    model = artReq,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(56.dp).background(colors.surfaceElevated)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(album.album, style = MaterialTheme.typography.titleMedium, color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${album.albumArtist} · ${album.trackCount} tracks", style = MaterialTheme.typography.bodyMedium, color = colors.onBackgroundMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .metroListEntrance(row.flatIndex, featherEnabled)
                                .metroContextMenuAnchor(
                                    actions = { albumContextActions(album) },
                                    anchorContent = rowContent
                                )
                                .metroTilt(onClick = { onSelectAlbum(album) })
                        ) {
                            rowContent()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistsPane(
    artists: List<ArtistSummary>,
    artistRows: List<GroupedRow<ArtistSummary>>,
    artistArtUris: Map<String, List<String>>,
    isGrid: Boolean,
    gridColumns: Int = 2,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    showAlphabetHeaders: Boolean,
    animationsEnabled: Boolean,
    onOpenJumpList: () -> Unit,
    artistContextActions: (ArtistSummary) -> List<MetroMenuOption>,
    onSelectArtist: (ArtistSummary) -> Unit,
    onPickSafFolder: () -> Unit = {},
    onRescan: () -> Unit = {}
) {
    if (artists.isEmpty()) {
        EmptyLibraryFolderPrompt(
            message = "no artists found yet",
            onPickSafFolder = onPickSafFolder,
            onRescan = onRescan,
            animationsEnabled = animationsEnabled
        )
        return
    }
    val colors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    if (isGrid) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(if (isCompactLandscape) 4 else gridColumns.coerceIn(2, 3)),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 8.dp,
                top = if (isCompactLandscape) 8.dp else 16.dp,
                bottom = 84.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            itemsIndexed(
                items = artists,
                key = { idx, a -> "art_grid_${a.artist}_$idx" },
                contentType = { _, _ -> "artist_grid" }
            ) { idx, artist ->
                val artList = artistArtUris[artist.artist].orEmpty()
                val subtitle = "${artist.albumCount} ${if (artist.albumCount == 1) "album" else "albums"} · ${artist.trackCount} ${if (artist.trackCount == 1) "track" else "tracks"}"
                MetroCollectionLiveTile(
                    title = artist.artist,
                    subtitle = subtitle,
                    artUris = artList,
                    animationsEnabled = animationsEnabled,
                    onClick = { onSelectArtist(artist) },
                    modifier = Modifier
                        .metroListEntrance(idx, animationsEnabled)
                        .metroContextMenuAnchor(
                            actions = { artistContextActions(artist) },
                            anchorContent = {
                                MetroCollectionLiveTile(
                                    title = artist.artist,
                                    subtitle = subtitle,
                                    artUris = artList,
                                    animationsEnabled = false,
                                    onClick = {}
                                )
                            }
                        )
                )
            }
        }
    } else {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(
                items = artistRows,
                key = { idx, row ->
                    when (row) {
                        is GroupedRow.Header -> "hdr_${row.letter}_$idx"
                        is GroupedRow.Entry -> "art_${row.item.artist}_${row.flatIndex}"
                    }
                },
                contentType = { _, row -> if (row is GroupedRow.Header) "alpha_header" else "artist" }
            ) { _, row ->
                when (row) {
                    is GroupedRow.Header -> MetroAlphabetSectionHeader(
                        letter = row.letter,
                        onClick = onOpenJumpList
                    )
                    is GroupedRow.Entry -> {
                        val artist = row.item
                        val rowContent: @Composable () -> Unit = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = artist.artist,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = colors.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${artist.albumCount} albums · ${artist.trackCount} tracks",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onBackgroundMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .metroListEntrance(row.flatIndex, animationsEnabled)
                                .metroContextMenuAnchor(
                                    actions = { artistContextActions(artist) },
                                    anchorContent = rowContent
                                )
                                .metroTilt(onClick = { onSelectArtist(artist) })
                        ) {
                            rowContent()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TracksPane(
    tracks: List<TrackEntity>,
    trackRows: List<GroupedRow<TrackEntity>>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    currentTrackId: Long? = null,
    showAlphabetHeaders: Boolean,
    animationsEnabled: Boolean,
    onOpenJumpList: () -> Unit,
    trackContextActions: (TrackEntity) -> List<MetroMenuOption>,
    onPlay: (Int) -> Unit,
    onPickSafFolder: () -> Unit = {},
    onRescan: () -> Unit = {}
) {
    if (tracks.isEmpty()) {
        EmptyLibraryFolderPrompt(
            message = "no music files found yet",
            onPickSafFolder = onPickSafFolder,
            onRescan = onRescan,
            animationsEnabled = animationsEnabled
        )
        return
    }
    val colors = LocalMetroColors.current
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(
            items = trackRows,
            key = { idx, row ->
                when (row) {
                    is GroupedRow.Header -> "hdr_${row.letter}_$idx"
                    is GroupedRow.Entry -> "trk_${row.item.id}"
                }
            },
            contentType = { _, row -> if (row is GroupedRow.Header) "alpha_header" else "track" }
        ) { _, row ->
            when (row) {
                is GroupedRow.Header -> MetroAlphabetSectionHeader(
                    letter = row.letter,
                    onClick = onOpenJumpList
                )
                is GroupedRow.Entry -> {
                    val track = row.item
                    val isCurrentTrack = currentTrackId != null && track.id == currentTrackId
                    val rowContent: @Composable () -> Unit = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleMedium, color = if (isCurrentTrack) colors.accent else colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${track.artist} · ${track.album}", style = MaterialTheme.typography.bodyMedium, color = colors.onBackgroundMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (track.isHiRes) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .background(colors.accent)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("HI-RES", style = MaterialTheme.typography.labelMedium, color = colors.onAccent)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formatTrackDurationMs(track.durationMs),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onBackgroundMuted
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .metroListEntrance(row.flatIndex, animationsEnabled)
                            .metroContextMenuAnchor(
                                actions = { trackContextActions(track) },
                                anchorContent = rowContent
                            )
                            .metroTilt(onClick = { onPlay(row.flatIndex) })
                    ) {
                        rowContent()
                    }
                }
            }
        }
    }
}

@Composable
private fun GenresPane(
    genres: List<GenreSummary>,
    genreArtUris: Map<String, List<String>>,
    isGrid: Boolean,
    gridColumns: Int = 2,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    animationsEnabled: Boolean,
    genreContextActions: (GenreSummary) -> List<MetroMenuOption>,
    onPickSafFolder: () -> Unit = {},
    onRescan: () -> Unit = {},
    onSelect: (GenreSummary) -> Unit
) {
    if (genres.isEmpty()) {
        EmptyLibraryFolderPrompt(
            message = "no genres found yet",
            onPickSafFolder = onPickSafFolder,
            onRescan = onRescan,
            animationsEnabled = animationsEnabled
        )
        return
    }
    val colors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    if (isGrid) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(if (isCompactLandscape) 4 else gridColumns.coerceIn(2, 3)),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 8.dp,
                top = if (isCompactLandscape) 8.dp else 16.dp,
                bottom = 84.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            itemsIndexed(
                items = genres,
                key = { _, g -> "gen_grid_${g.genre}" },
                contentType = { _, _ -> "genre_grid" }
            ) { idx, g ->
                val artList = genreArtUris[g.genre].orEmpty()
                val subtitle = "${g.trackCount} ${if (g.trackCount == 1) "track" else "tracks"}"
                MetroCollectionLiveTile(
                    title = g.genre,
                    subtitle = subtitle,
                    artUris = artList,
                    animationsEnabled = animationsEnabled,
                    onClick = { onSelect(g) },
                    modifier = Modifier
                        .metroListEntrance(idx, animationsEnabled)
                        .metroContextMenuAnchor(
                            actions = { genreContextActions(g) },
                            anchorContent = {
                                MetroCollectionLiveTile(
                                    title = g.genre,
                                    subtitle = subtitle,
                                    artUris = artList,
                                    animationsEnabled = false,
                                    onClick = {}
                                )
                            }
                        )
                )
            }
        }
    } else {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = genres,
                key = { _, g -> g.genre },
                contentType = { _, _ -> "genre" }
            ) { idx, g ->
                val rowContent: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    ) {
                        Text(g.genre, style = MaterialTheme.typography.headlineMedium, color = colors.onBackground)
                        Text("${g.trackCount} tracks", style = MaterialTheme.typography.bodyMedium, color = colors.onBackgroundMuted)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .metroListEntrance(idx, animationsEnabled)
                        .metroContextMenuAnchor(
                            actions = { genreContextActions(g) },
                            anchorContent = rowContent
                        )
                        .metroTilt(onClick = { onSelect(g) })
                ) {
                    rowContent()
                }
            }
        }
    }
}

@Composable
private fun PlaylistsPane(
    playlists: List<PlaylistEntity>,
    playlistTrackCounts: Map<Long, Int>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    tracks: List<TrackEntity>,
    animationsEnabled: Boolean,
    showCreateDialog: Boolean,
    onShowCreateDialogChange: (Boolean) -> Unit,
    playlistTracksFlow: (Long) -> Flow<List<TrackEntity>>,
    onOpenPlaylist: (PlaylistEntity) -> Unit,
    playlistContextActions: (PlaylistEntity, List<TrackEntity>) -> List<MetroMenuOption>,
    onCreatePlaylist: (String, List<Long>) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddTracksToPlaylist: (Long, List<Long>) -> Unit
) {
    val colors = LocalMetroColors.current
    var playlistName by remember { mutableStateOf("") }

    if (playlists.isEmpty()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = "no playlists yet",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackgroundMuted
            )
            Text(
                text = "tap + below to create one",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackgroundMuted.copy(alpha = 0.75f)
            )
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(
                items = playlists,
                key = { _, pl -> pl.id },
                contentType = { _, _ -> "playlist" }
            ) { idx, pl ->
                val plTracks by remember(pl.id) { playlistTracksFlow(pl.id) }.collectAsState(initial = emptyList())
                val trackCount = playlistTrackCounts[pl.id] ?: plTracks.size
                val rowContent: @Composable () -> Unit = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        PlaylistCoverArt(
                            title = pl.name,
                            customArtUri = pl.coverArtUri,
                            tracks = plTracks,
                            imageSizePx = 180,
                            placeholderIconSize = 22.dp,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$trackCount ${if (trackCount == 1) "track" else "tracks"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onBackgroundMuted,
                                maxLines = 1
                            )
                        }
                        if (pl.isPinned) {
                            Spacer(Modifier.width(12.dp))
                            Icon(
                                imageVector = MetroPinIcon,
                                contentDescription = "pinned",
                                tint = colors.accent,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(18.dp)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .metroListEntrance(idx, animationsEnabled)
                        .metroContextMenuAnchor(
                            actions = { playlistContextActions(pl, plTracks) },
                            anchorContent = rowContent
                        )
                        .metroTilt(onClick = { onOpenPlaylist(pl) })
                ) {
                    rowContent()
                }
            }
        }
    }

    if (showCreateDialog) {
        MetroPlaylistNameSheet(
            title = "create playlist",
            initialName = "",
            onSave = { trimmed ->
                onShowCreateDialogChange(false)
                onCreatePlaylist(trimmed, emptyList())
            },
            onDismiss = { onShowCreateDialogChange(false) }
        )
    }
}

@Composable
internal fun MetroPlaylistNameSheet(
    title: String,
    initialName: String = "",
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMetroColors.current
    var textValue by remember(initialName) { mutableStateOf(initialName) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    Dialog(
        onDismissRequest = {
            keyboardController?.hide()
            onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    keyboardController?.hide()
                    onDismiss()
                }
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .background(colors.background)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.onBackground
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .border(2.dp, colors.accent)
                            .background(colors.surface)
                            .padding(horizontal = 12.dp)
                    ) {
                        if (textValue.isEmpty()) {
                            Text(
                                text = "name",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onBackgroundMuted
                            )
                        }
                        BasicTextField(
                            value = textValue,
                            onValueChange = { textValue = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground),
                            cursorBrush = SolidColor(colors.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    val canSave = textValue.isNotBlank()
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .background(if (canSave) colors.accent else colors.surfaceElevated)
                                .then(
                                    if (canSave) {
                                        Modifier.clickable {
                                            val trimmed = textValue.trim()
                                            keyboardController?.hide()
                                            onSave(trimmed)
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Text(
                                text = "save",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (canSave) colors.onAccent else colors.onBackgroundMuted
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .border(1.5.dp, colors.onBackground)
                                .clickable {
                                    keyboardController?.hide()
                                    onDismiss()
                                }
                        ) {
                            Text(
                                text = "cancel",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackground
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.5.dp)
                        .background(colors.accent)
                )
            }
        }
    }
}

private data class FolderRowModel(
    val rawPath: String,
    val leafName: String,
    val parentLabel: String,
    val subtitle: String,
    val tracks: List<TrackEntity>,
    val isExternal: Boolean,
    val safTreeUri: String?
)

private fun parseFolderDisplayInfo(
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

@Composable
private fun FoldersPane(
    folders: List<FolderRowModel>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    animationsEnabled: Boolean,
    folderContextActions: (FolderRowModel) -> List<MetroMenuOption>,
    onOpenFolder: (FolderRowModel) -> Unit,
    onPickSafFolder: () -> Unit = {},
    onRescan: () -> Unit = {}
) {
    val colors = LocalMetroColors.current

    if (folders.isEmpty()) {
        EmptyLibraryFolderPrompt(
            message = "no folders found",
            onPickSafFolder = onPickSafFolder,
            onRescan = onRescan,
            animationsEnabled = animationsEnabled
        )
    } else {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(
                items = folders,
                key = { _, folder -> folder.rawPath },
                contentType = { _, _ -> "folder" }
            ) { idx, folder ->
                val rowContent: @Composable () -> Unit = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = if (folder.isExternal) {
                                Modifier
                                    .size(48.dp)
                                    .background(colors.accent.copy(alpha = 0.14f))
                                    .border(1.5.dp, colors.accent)
                            } else {
                                Modifier
                                    .size(48.dp)
                                    .background(colors.surfaceElevated)
                            }
                        ) {
                            Icon(
                                imageVector = if (folder.isExternal) Icons.Default.SdStorage else Icons.Default.Folder,
                                contentDescription = null,
                                tint = if (folder.isExternal) colors.accent else colors.onBackgroundMuted,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = folder.leafName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = colors.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (folder.isExternal) {
                                    Box(
                                        modifier = Modifier
                                            .border(1.dp, colors.accent)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "EXTERNAL",
                                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                            color = colors.accent
                                        )
                                    }
                                }
                            }
                            Text(
                                text = folder.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onBackgroundMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .metroListEntrance(idx, animationsEnabled)
                        .metroContextMenuAnchor(
                            actions = { folderContextActions(folder) },
                            anchorContent = rowContent
                        )
                        .metroTilt(onClick = { onOpenFolder(folder) })
                ) {
                    rowContent()
                }
            }
        }
    }
}



private fun formatTrackDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}

private sealed interface GroupedRow<out T> {
    data class Header(val letter: Char) : GroupedRow<Nothing>
    data class Entry<T>(val item: T, val flatIndex: Int) : GroupedRow<T>
}

private fun jumpCharFor(name: String): Char {
    val c = name.trimStart().firstOrNull()?.uppercaseChar()
    return if (c != null && c in 'A'..'Z') c else '#'
}

private fun <T> buildSectionHeaderIndexMap(items: List<T>, keySelector: (T) -> String): Map<Char, Int> {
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

private fun <T> buildGroupedRows(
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

@Composable
private fun MetroAlphabetSectionHeader(
    letter: Char,
    onClick: () -> Unit
) {
    val colors = LocalMetroColors.current
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(top = 6.dp, bottom = 2.dp)
    ) {
        Box(
            contentAlignment = Alignment.BottomStart,
            modifier = Modifier
                .size(38.dp)
                .background(colors.accent)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = letter.lowercaseChar().toString(),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onAccent
            )
        }
    }
}

@Composable
private fun PersistListScrollAnchor(
    slot: CollectionScrollSlot,
    state: androidx.compose.foundation.lazy.LazyListState,
    onSave: (CollectionScrollSlot, Int, Int) -> Unit
) {
    val currentOnSave by rememberUpdatedState(onSave)
    LaunchedEffect(slot, state) {
        snapshotFlow {
            Triple(
                state.firstVisibleItemIndex,
                state.firstVisibleItemScrollOffset,
                state.layoutInfo.totalItemsCount
            )
        }
            .distinctUntilChanged()
            .collect { (idx, offset, total) ->
                if (total > 0) {
                    currentOnSave(slot, idx, offset)
                }
            }
    }
    DisposableEffect(slot, state) {
        onDispose {
            if (state.layoutInfo.totalItemsCount > 0) {
                currentOnSave(slot, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
            }
        }
    }
}

@Composable
private fun PersistGridScrollAnchor(
    slot: CollectionScrollSlot,
    state: androidx.compose.foundation.lazy.grid.LazyGridState,
    onSave: (CollectionScrollSlot, Int, Int) -> Unit
) {
    val currentOnSave by rememberUpdatedState(onSave)
    LaunchedEffect(slot, state) {
        snapshotFlow {
            Triple(
                state.firstVisibleItemIndex,
                state.firstVisibleItemScrollOffset,
                state.layoutInfo.totalItemsCount
            )
        }
            .distinctUntilChanged()
            .collect { (idx, offset, total) ->
                if (total > 0) {
                    currentOnSave(slot, idx, offset)
                }
            }
    }
    DisposableEffect(slot, state) {
        onDispose {
            if (state.layoutInfo.totalItemsCount > 0) {
                currentOnSave(slot, state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
            }
        }
    }
}
