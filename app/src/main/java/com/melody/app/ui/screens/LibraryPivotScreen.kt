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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.melody.app.data.db.AlbumSummary
import com.melody.app.data.db.ArtistSummary
import com.melody.app.data.db.GenreSummary
import com.melody.app.data.db.PlaylistEntity
import com.melody.app.data.db.SafFolderEntity
import com.melody.app.data.db.TrackEntity
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.MetroAddToPlaylistDialog
import com.melody.app.ui.metro.MetroAlbumLiveTile
import com.melody.app.ui.metro.MetroAlphabetJumpList
import com.melody.app.ui.metro.MetroAnimationType
import com.melody.app.ui.metro.MetroAppBar
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroEaseOut
import com.melody.app.ui.metro.MetroMenuOption
import com.melody.app.ui.metro.MetroPivotEaseOut
import com.melody.app.ui.metro.MetroPivotHeader
import com.melody.app.ui.metro.MetroTrackInfoDialog
import com.melody.app.ui.metro.MetroTurnstileEaseOut
import com.melody.app.ui.metro.WP8_PIVOT_SWIPE_SETTLE_MS
import com.melody.app.ui.metro.metroContextMenuAnchor
import com.melody.app.ui.metro.rememberMetroPivotFlingBehavior
import com.melody.app.ui.metro.metroListEntrance
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.metro.metroTilt
import com.melody.app.ui.metro.rememberIsCompactLandscape
import com.melody.app.ui.metro.wrapPanoramaPageIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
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
    genres: List<GenreSummary>,
    playlists: List<PlaylistEntity>,
    safFolders: List<SafFolderEntity>,
    searchQuery: String,
    animationsEnabled: Boolean,
    watermarkArtist: String? = null,
    albumsIsGrid: Boolean = true,
    albumSort: AlbumSortOption = AlbumSortOption.NAME_ASC,
    artistSort: ArtistSortOption = ArtistSortOption.NAME_ASC,
    trackSort: TrackSortOption = TrackSortOption.TITLE_ASC,
    genreSort: GenreSortOption = GenreSortOption.NAME_ASC,
    playlistSort: PlaylistSortOption = PlaylistSortOption.NAME_ASC,
    onToggleAlbumsGrid: (Boolean) -> Unit = {},
    onSetAlbumSort: (AlbumSortOption) -> Unit = {},
    onSetArtistSort: (ArtistSortOption) -> Unit = {},
    onSetTrackSort: (TrackSortOption) -> Unit = {},
    onSetGenreSort: (GenreSortOption) -> Unit = {},
    onSetPlaylistSort: (PlaylistSortOption) -> Unit = {},
    onSearchChange: (String) -> Unit,
    onOpenSearch: () -> Unit = {},
    onBack: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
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
    playlistTracksFlow: (Long) -> Flow<List<TrackEntity>> = { flowOf(emptyList()) },
    onAddTracksToPlaylist: (Long, List<Long>) -> Unit = { _, _ -> },
    miniPlayer: (@Composable () -> Unit)? = null,
    onTabChanged: (Int) -> Unit = {}
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val effectiveAnimationsEnabled = animationsEnabled && motionConfig.enabled
    val featherEnabled = effectiveAnimationsEnabled &&
        motionConfig.animationType != MetroAnimationType.TURNSTILE_WHOLE_PAGE
    val tabs = remember { listOf("albums", "artists", "tracks", "genres", "playlists", "folders") }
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
    var showSortDialog by remember { mutableStateOf(false) }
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
    val albumListState = rememberLazyListState()
    val artistListState = rememberLazyListState()
    val trackListState = rememberLazyListState()

    val sortedAlbums = remember(albums, albumSort, searchQuery) {
        val base = if (searchQuery.isBlank()) albums else albums.filter {
            it.album.contains(searchQuery, ignoreCase = true) ||
                it.albumArtist.contains(searchQuery, ignoreCase = true)
        }
        when (albumSort) {
            AlbumSortOption.NAME_ASC -> base.sortedBy { it.album.lowercase() }
            AlbumSortOption.NAME_DESC -> base.sortedByDescending { it.album.lowercase() }
            AlbumSortOption.ARTIST -> base.sortedBy { it.albumArtist.lowercase() }
            AlbumSortOption.YEAR -> base.sortedByDescending { it.year }
            AlbumSortOption.TRACK_COUNT -> base.sortedByDescending { it.trackCount }
        }
    }

    val sortedArtists = remember(artists, artistSort, searchQuery) {
        val base = if (searchQuery.isBlank()) artists else artists.filter {
            it.artist.contains(searchQuery, ignoreCase = true)
        }
        when (artistSort) {
            ArtistSortOption.NAME_ASC -> base.sortedBy { it.artist.lowercase() }
            ArtistSortOption.NAME_DESC -> base.sortedByDescending { it.artist.lowercase() }
            ArtistSortOption.ALBUM_COUNT -> base.sortedByDescending { it.albumCount }
            ArtistSortOption.TRACK_COUNT -> base.sortedByDescending { it.trackCount }
        }
    }

    val sortedTracks = remember(tracks, trackSort) {
        when (trackSort) {
            TrackSortOption.TITLE_ASC -> tracks.sortedBy { it.title.lowercase() }
            TrackSortOption.TITLE_DESC -> tracks.sortedByDescending { it.title.lowercase() }
            TrackSortOption.ARTIST -> tracks.sortedBy { it.artist.lowercase() }
            TrackSortOption.ALBUM -> tracks.sortedBy { it.album.lowercase() }
            TrackSortOption.DATE_ADDED -> tracks.sortedByDescending { it.dateAddedSec }
            TrackSortOption.DURATION -> tracks.sortedByDescending { it.durationMs }
        }
    }

    val sortedGenres = remember(genres, genreSort, searchQuery) {
        val base = if (searchQuery.isBlank()) genres else genres.filter {
            it.genre.contains(searchQuery, ignoreCase = true)
        }
        when (genreSort) {
            GenreSortOption.NAME_ASC -> base.sortedBy { it.genre.lowercase() }
            GenreSortOption.NAME_DESC -> base.sortedByDescending { it.genre.lowercase() }
            GenreSortOption.TRACK_COUNT -> base.sortedByDescending { it.trackCount }
        }
    }

    val sortedPlaylists = remember(playlists, playlistSort, searchQuery) {
        val base = if (searchQuery.isBlank()) playlists else playlists.filter {
            it.name.contains(searchQuery, ignoreCase = true)
        }
        when (playlistSort) {
            PlaylistSortOption.NAME_ASC -> base.sortedBy { it.name.lowercase() }
            PlaylistSortOption.NAME_DESC -> base.sortedByDescending { it.name.lowercase() }
            PlaylistSortOption.DATE_CREATED -> base.sortedByDescending { it.createdAtMs }
            PlaylistSortOption.TRACK_COUNT -> base.sortedByDescending { it.id }
        }
    }

    val albumsAlphabetical = !albumsIsGrid && (albumSort == AlbumSortOption.NAME_ASC || albumSort == AlbumSortOption.NAME_DESC)
    val artistsAlphabetical = artistSort == ArtistSortOption.NAME_ASC || artistSort == ArtistSortOption.NAME_DESC
    val tracksAlphabetical = trackSort == TrackSortOption.TITLE_ASC || trackSort == TrackSortOption.TITLE_DESC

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

    val activeHeaderMap = when (currentLogicalTab) {
        0 -> if (!albumsIsGrid) albumHeaderIndices else emptyMap()
        1 -> artistHeaderIndices
        2 -> trackHeaderIndices
        else -> emptyMap()
    }
    val activeListState = when (currentLogicalTab) {
        0 -> albumListState
        1 -> artistListState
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

    BackHandler(enabled = jumpListMounted) {
        dismissJumpList()
    }

    androidx.compose.runtime.LaunchedEffect(albumsIsGrid, currentLogicalTab) {
        if ((currentLogicalTab == 0 && albumsIsGrid) || currentLogicalTab !in 0..2) {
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

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                contentPadding = PaddingValues(end = 32.dp),
                flingBehavior = rememberMetroPivotFlingBehavior(pagerState, motionConfig),
                modifier = Modifier.weight(1f)
            ) { page ->
                when (wrapPanoramaPageIndex(page, tabs.size)) {
                    0 -> AlbumsPane(
                        albums = sortedAlbums,
                        isGrid = albumsIsGrid,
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
                    1 -> ArtistsPane(
                        artists = sortedArtists,
                        listState = artistListState,
                        showAlphabetHeaders = artistsAlphabetical,
                        animationsEnabled = featherEnabled,
                        onOpenJumpList = ::openJumpList,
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
                    2 -> TracksPane(
                        tracks = sortedTracks,
                        listState = trackListState,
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
                        onPlay = { idx -> onPlayTracks(sortedTracks, idx) },
                        onPickSafFolder = onPickSafFolder,
                        onRescan = onRescanLibrary
                    )
                    3 -> GenresPane(
                        genres = sortedGenres,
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
                    4 -> PlaylistsPane(
                        playlists = sortedPlaylists,
                        tracks = tracks,
                        animationsEnabled = featherEnabled,
                        showCreateDialog = showCreatePlaylistDialog,
                        onShowCreateDialogChange = { showCreatePlaylistDialog = it },
                        playlistTracksFlow = playlistTracksFlow,
                        onOpenPlaylist = onOpenPlaylist,
                        playlistContextActions = { pl, plTracks ->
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
                    5 -> FoldersPane(
                        safFolders = safFolders,
                        tracks = tracks,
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
            }

            val appBarActions = remember(
                currentLogicalTab,
                albumsIsGrid,
                sortedTracks,
                onOpenSearch,
                onPickSafFolder,
                onRescanLibrary
            ) {
                val searchAction = MetroAppBarAction(
                    icon = Icons.Default.Search,
                    label = "search",
                    onClick = onOpenSearch
                )
                val sortAction = MetroAppBarAction(
                    icon = Icons.AutoMirrored.Filled.Sort,
                    label = "sort",
                    onClick = { showSortDialog = true }
                )
                val shuffleAction = MetroAppBarAction(
                    icon = Icons.Default.Shuffle,
                    label = "shuffle",
                    onClick = {
                        if (sortedTracks.isNotEmpty()) onPlayTracks(sortedTracks.shuffled(), 0)
                    }
                )
                when (currentLogicalTab) {
                    0 -> listOf(
                        MetroAppBarAction(
                            icon = if (albumsIsGrid) Icons.Default.ViewList else Icons.Default.GridView,
                            label = if (albumsIsGrid) "list" else "grid",
                            onClick = { onToggleAlbumsGrid(!albumsIsGrid) }
                        ),
                        searchAction,
                        sortAction
                    )
                    1 -> listOf(shuffleAction, searchAction, sortAction)
                    2 -> listOf(shuffleAction, searchAction, sortAction)
                    3 -> listOf(shuffleAction, searchAction, sortAction)
                    4 -> listOf(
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
            val secondaryActions = remember(onOpenQueue, onOpenEqualizer, onPickSafFolder, onRescanLibrary, onOpenSettings) {
                listOf(
                    MetroAppBarAction(Icons.Default.QueueMusic, "queue", onOpenQueue),
                    MetroAppBarAction(Icons.Default.Equalizer, "dsp & eq", onOpenEqualizer),
                    MetroAppBarAction(Icons.Default.CreateNewFolder, "add music folder", onPickSafFolder),
                    MetroAppBarAction(Icons.Default.Refresh, "rescan library", onRescanLibrary),
                    MetroAppBarAction(Icons.Default.Settings, "settings", onOpenSettings)
                )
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

        if (showSortDialog && currentLogicalTab in 0..4) {
            MetroSortDialog(
                page = currentLogicalTab,
                albumSort = albumSort,
                artistSort = artistSort,
                trackSort = trackSort,
                genreSort = genreSort,
                playlistSort = playlistSort,
                onSelectAlbumSort = { onSetAlbumSort(it); showSortDialog = false },
                onSelectArtistSort = { onSetArtistSort(it); showSortDialog = false },
                onSelectTrackSort = { onSetTrackSort(it); showSortDialog = false },
                onSelectGenreSort = { onSetGenreSort(it); showSortDialog = false },
                onSelectPlaylistSort = { onSetPlaylistSort(it); showSortDialog = false },
                onDismiss = { showSortDialog = false }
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
private fun AlbumsPane(
    albums: List<AlbumSummary>,
    isGrid: Boolean,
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
            columns = GridCells.Fixed(if (isCompactLandscape) 4 else 2),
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
        val rows = remember(albums, showAlphabetHeaders) {
            buildGroupedRows(albums, showAlphabetHeaders) { it.album }
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = rows,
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
    val rows = remember(artists, showAlphabetHeaders) {
        buildGroupedRows(artists, showAlphabetHeaders) { it.artist }
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(
            items = rows,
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

@Composable
private fun TracksPane(
    tracks: List<TrackEntity>,
    listState: androidx.compose.foundation.lazy.LazyListState,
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
    val rows = remember(tracks, showAlphabetHeaders) {
        buildGroupedRows(tracks, showAlphabetHeaders) { it.title }
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(
            items = rows,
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
                    val rowContent: @Composable () -> Unit = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.titleMedium, color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 84.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

@Composable
private fun PlaylistsPane(
    playlists: List<PlaylistEntity>,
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
                                text = "${plTracks.size} ${if (plTracks.size == 1) "track" else "tracks"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onBackgroundMuted,
                                maxLines = 1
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
    safFolders: List<SafFolderEntity>,
    tracks: List<TrackEntity>,
    animationsEnabled: Boolean,
    folderContextActions: (FolderRowModel) -> List<MetroMenuOption>,
    onOpenFolder: (FolderRowModel) -> Unit,
    onPickSafFolder: () -> Unit = {},
    onRescan: () -> Unit = {}
) {
    val colors = LocalMetroColors.current
    val folders by produceState(
        initialValue = emptyList<FolderRowModel>(),
        key1 = tracks,
        key2 = safFolders
    ) {
        value = withContext(Dispatchers.Default) {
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
    }

    if (folders.isEmpty()) {
        EmptyLibraryFolderPrompt(
            message = "no folders found",
            onPickSafFolder = onPickSafFolder,
            onRescan = onRescan,
            animationsEnabled = animationsEnabled
        )
    } else {
        LazyColumn(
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

@Composable
private fun MetroSortDialog(
    page: Int,
    albumSort: AlbumSortOption,
    artistSort: ArtistSortOption,
    trackSort: TrackSortOption,
    genreSort: GenreSortOption,
    playlistSort: PlaylistSortOption,
    onSelectAlbumSort: (AlbumSortOption) -> Unit,
    onSelectArtistSort: (ArtistSortOption) -> Unit,
    onSelectTrackSort: (TrackSortOption) -> Unit,
    onSelectGenreSort: (GenreSortOption) -> Unit,
    onSelectPlaylistSort: (PlaylistSortOption) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMetroColors.current
    val title = when (page) {
        0 -> "sort albums"
        1 -> "sort artists"
        2 -> "sort tracks"
        3 -> "sort genres"
        else -> "sort playlists"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .border(2.dp, colors.accent)
                .background(colors.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground
            )

            when (page) {
                0 -> AlbumSortOption.entries.forEach { opt ->
                    MetroSortOptionRow(
                        label = opt.label,
                        selected = opt == albumSort,
                        onClick = { onSelectAlbumSort(opt) }
                    )
                }
                1 -> ArtistSortOption.entries.forEach { opt ->
                    MetroSortOptionRow(
                        label = opt.label,
                        selected = opt == artistSort,
                        onClick = { onSelectArtistSort(opt) }
                    )
                }
                2 -> TrackSortOption.entries.forEach { opt ->
                    MetroSortOptionRow(
                        label = opt.label,
                        selected = opt == trackSort,
                        onClick = { onSelectTrackSort(opt) }
                    )
                }
                3 -> GenreSortOption.entries.forEach { opt ->
                    MetroSortOptionRow(
                        label = opt.label,
                        selected = opt == genreSort,
                        onClick = { onSelectGenreSort(opt) }
                    )
                }
                4 -> PlaylistSortOption.entries.forEach { opt ->
                    MetroSortOptionRow(
                        label = opt.label,
                        selected = opt == playlistSort,
                        onClick = { onSelectPlaylistSort(opt) }
                    )
                }
            }

            MetroButton(
                text = "close",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun MetroSortOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalMetroColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) colors.accent else colors.surfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) colors.onAccent else colors.onBackground
        )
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
