package com.melody.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.melody.app.data.db.PlaylistEntity
import com.melody.app.data.db.TrackEntity
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.MetroAnimationType
import com.melody.app.ui.metro.MetroAppBar
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.metroListEntrance
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.metro.metroTilt

/**
 * Shared Windows Phone Metro track list screen used for Albums, Playlists, Favourites, and Most Played.
 */
@Composable
fun TrackCollectionScreen(
    title: String,
    emptyMessage: String,
    tracks: List<TrackEntity>,
    animationsEnabled: Boolean,
    showPlayCount: Boolean = false,
    showAlbumHeader: Boolean = false,
    headerArtUri: String? = null,
    headerSubtitle: String? = null,
    heroContent: (@Composable (Modifier) -> Unit)? = null,
    onRemoveTrack: ((TrackEntity) -> Unit)? = null,
    extraPrimaryActions: List<MetroAppBarAction> = emptyList(),
    secondaryActions: List<MetroAppBarAction> = emptyList(),
    miniPlayer: (@Composable () -> Unit)? = null,
    onBack: () -> Unit,
    onPlayAt: (Int) -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val effectiveAnimationsEnabled = animationsEnabled && motionConfig.enabled
    val featherEnabled = effectiveAnimationsEnabled &&
        motionConfig.animationType != MetroAnimationType.TURNSTILE_WHOLE_PAGE
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .metroScreenBackground()
            .statusBarsPadding()
    ) {
        Text(
            text = title.lowercase(),
            style = MaterialTheme.typography.headlineLarge,
            color = colors.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                start = 20.dp,
                end = 20.dp,
                top = 8.dp,
                bottom = if (headerSubtitle != null) 2.dp else 10.dp
            )
        )
        if (headerSubtitle != null) {
            Text(
                text = headerSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackgroundMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
            )
        }

        val listState = rememberLazyListState()
        val heroHeightPx = with(LocalDensity.current) { 232.dp.toPx() }

        if (tracks.isEmpty()) {
            if (showAlbumHeader) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(232.dp)
                ) {
                    if (heroContent != null) {
                        heroContent(Modifier.size(220.dp))
                    } else {
                        AlbumArtHeroBox(
                            title = title,
                            headerArtUri = headerArtUri,
                            animationsEnabled = featherEnabled,
                            onPlayAll = onPlayAll,
                            modifier = Modifier.size(220.dp)
                        )
                    }
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
            ) {
                Text(
                    text = emptyMessage.lowercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackgroundMuted,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (showAlbumHeader) {
                    item(key = "hero_header", contentType = "hero_header") {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(232.dp)
                                .padding(bottom = 6.dp)
                                .graphicsLayer {
                                    val scrollFraction = if (listState.firstVisibleItemIndex == 0) {
                                        (listState.firstVisibleItemScrollOffset / heroHeightPx).coerceIn(0f, 1f)
                                    } else {
                                        1f
                                    }
                                    alpha = 1f - scrollFraction * 0.85f
                                    val s = 1f - scrollFraction * 0.10f
                                    scaleX = s
                                    scaleY = s
                                }
                        ) {
                            if (heroContent != null) {
                                heroContent(Modifier.size(220.dp))
                            } else {
                                AlbumArtHeroBox(
                                    title = title,
                                    headerArtUri = headerArtUri,
                                    animationsEnabled = featherEnabled,
                                    onPlayAll = onPlayAll,
                                    modifier = Modifier.size(220.dp)
                                )
                            }
                        }
                    }
                }
                itemsIndexed(
                    items = tracks,
                    key = { idx, t -> "${t.id}_$idx" },
                    contentType = { _, _ -> "collection_track" }
                ) { idx, track ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .metroListEntrance(idx, featherEnabled)
                            .metroTilt { onPlayAt(idx) }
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
                                color = colors.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = if (showPlayCount && track.playCount > 0) {
                                "${track.playCount} plays · ${track.artist} · ${track.format}"
                            } else {
                                "${track.artist} · ${track.format}"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onBackgroundMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (onRemoveTrack != null) {
                            IconButton(onClick = { onRemoveTrack(track) }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "remove track",
                                    tint = colors.onBackgroundMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        val appBarActions = remember(tracks.isNotEmpty(), extraPrimaryActions, onPlayAll, onShuffleAll) {
            listOf(
                MetroAppBarAction(
                    icon = Icons.Default.PlayArrow,
                    label = "play all",
                    onClick = { if (tracks.isNotEmpty()) onPlayAll() }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Shuffle,
                    label = "shuffle",
                    onClick = { if (tracks.isNotEmpty()) onShuffleAll() }
                )
            ) + extraPrimaryActions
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
}

/**
 * Full playlist detail page matching the Album detail layout:
 * collapsing square hero cover (custom image or top-4 tracks 2x2 collage),
 * track list with inline remove, and AppBar actions to play, shuffle, add tracks, or change art.
 */
@Composable
fun PlaylistDetailScreen(
    playlist: PlaylistEntity,
    playlistTracks: List<TrackEntity>,
    allTracks: List<TrackEntity>,
    animationsEnabled: Boolean,
    onBack: () -> Unit,
    onPlayAt: (Int) -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onAddTracks: (List<Long>) -> Unit,
    onRemoveTrack: (TrackEntity) -> Unit,
    onChangeArt: () -> Unit,
    onResetArt: () -> Unit,
    onDeletePlaylist: () -> Unit,
    miniPlayer: (@Composable () -> Unit)? = null
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val effectiveAnimationsEnabled = animationsEnabled && motionConfig.enabled
    val featherEnabled = effectiveAnimationsEnabled &&
        motionConfig.animationType != MetroAnimationType.TURNSTILE_WHOLE_PAGE
    var showAddTracksDialog by remember { mutableStateOf(false) }
    var selectedTrackIds by remember { mutableStateOf(emptySet<Long>()) }

    val subtitle = remember(playlistTracks.size) {
        "${playlistTracks.size} ${if (playlistTracks.size == 1) "track" else "tracks"}"
    }

    val extraActions = remember(onChangeArt) {
        listOf(
            MetroAppBarAction(
                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                label = "add tracks",
                onClick = {
                    selectedTrackIds = emptySet()
                    showAddTracksDialog = true
                }
            ),
            MetroAppBarAction(
                icon = Icons.Default.Image,
                label = "change art",
                onClick = onChangeArt
            )
        )
    }

    val secondaryActions = remember(playlist.coverArtUri, onResetArt, onDeletePlaylist) {
        buildList {
            if (playlist.coverArtUri != null) {
                add(
                    MetroAppBarAction(
                        icon = Icons.Default.RestartAlt,
                        label = "use top 4 collage",
                        onClick = onResetArt
                    )
                )
            }
            add(
                MetroAppBarAction(
                    icon = Icons.Default.Delete,
                    label = "delete playlist",
                    onClick = onDeletePlaylist
                )
            )
        }
    }

    TrackCollectionScreen(
        title = playlist.name,
        emptyMessage = "no tracks in this playlist yet\ntap add tracks in the bar below",
        tracks = playlistTracks,
        animationsEnabled = effectiveAnimationsEnabled,
        showAlbumHeader = true,
        headerSubtitle = subtitle,
        heroContent = { heroModifier ->
            PlaylistCoverArt(
                title = playlist.name,
                customArtUri = playlist.coverArtUri,
                tracks = playlistTracks,
                modifier = heroModifier
                    .metroListEntrance(0, featherEnabled)
                    .metroTilt(onClick = {
                        if (playlistTracks.isNotEmpty()) onPlayAll() else onChangeArt()
                    })
            )
        },
        onRemoveTrack = onRemoveTrack,
        extraPrimaryActions = extraActions,
        secondaryActions = secondaryActions,
        miniPlayer = miniPlayer,
        onBack = onBack,
        onPlayAt = onPlayAt,
        onPlayAll = onPlayAll,
        onShuffleAll = onShuffleAll
    )

    if (showAddTracksDialog) {
        val existingIds = remember(playlistTracks) { playlistTracks.map { it.id }.toSet() }
        val availableTracks = remember(allTracks, existingIds) { allTracks.filter { it.id !in existingIds } }

        AlertDialog(
            onDismissRequest = { showAddTracksDialog = false },
            shape = RectangleShape,
            title = { Text("add tracks to ${playlist.name.lowercase()}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (availableTracks.isEmpty()) {
                        Text(
                            text = "all available tracks are already in this playlist.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                    } else {
                        Text(
                            text = "${selectedTrackIds.size} selected",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onBackgroundMuted
                        )
                        TrackSelectionList(
                            tracks = availableTracks,
                            selectedTrackIds = selectedTrackIds,
                            onToggleTrack = { id ->
                                selectedTrackIds = if (id in selectedTrackIds) {
                                    selectedTrackIds - id
                                } else {
                                    selectedTrackIds + id
                                }
                            }
                        )
                    }
                }
            },
            confirmButton = {
                MetroButton(
                    text = "add (${selectedTrackIds.size})",
                    accent = true,
                    enabled = selectedTrackIds.isNotEmpty(),
                    onClick = {
                        onAddTracks(selectedTrackIds.toList())
                        selectedTrackIds = emptySet()
                        showAddTracksDialog = false
                    }
                )
            },
            dismissButton = {
                MetroButton(
                    text = "cancel",
                    onClick = { showAddTracksDialog = false }
                )
            }
        )
    }
}

/**
 * Displays a playlist's custom cover art, or automatically builds a sharp 2x2 collage
 * from up to the top 4 distinct album covers in [tracks].
 */
@Composable
fun PlaylistCoverArt(
    title: String,
    customArtUri: String?,
    tracks: List<TrackEntity>,
    modifier: Modifier = Modifier,
    imageSizePx: Int = 512,
    placeholderIconSize: Dp = 56.dp
) {
    val colors = LocalMetroColors.current
    val context = LocalContext.current
    val collageArts = remember(customArtUri, tracks) {
        if (customArtUri != null) {
            emptyList()
        } else {
            tracks.take(12).mapNotNull { it.albumArtUri }.distinct().take(4)
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.background(colors.surfaceElevated)
    ) {
        when {
            customArtUri != null -> {
                val req = remember(customArtUri, imageSizePx, context) {
                    ImageRequest.Builder(context)
                        .data(customArtUri)
                        .size(imageSizePx)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            collageArts.size >= 2 -> {
                val cellSizePx = (imageSizePx / 2).coerceAtLeast(96)
                val gridUris = remember(collageArts) {
                    List(4) { i -> collageArts[i % collageArts.size] }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.fillMaxSize().background(Color.Black)
                ) {
                    for (row in 0..1) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            for (col in 0..1) {
                                val uri = gridUris[row * 2 + col]
                                val cellReq = remember(uri, cellSizePx, context) {
                                    ImageRequest.Builder(context)
                                        .data(uri)
                                        .size(cellSizePx)
                                        .crossfade(false)
                                        .build()
                                }
                                AsyncImage(
                                    model = cellReq,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        }
                    }
                }
            }

            collageArts.size == 1 -> {
                val singleUri = collageArts[0]
                val req = remember(singleUri, imageSizePx, context) {
                    ImageRequest.Builder(context)
                        .data(singleUri)
                        .size(imageSizePx)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = title,
                    tint = colors.onBackgroundMuted,
                    modifier = Modifier.size(placeholderIconSize)
                )
            }
        }
    }
}

@Composable
internal fun TrackSelectionList(
    tracks: List<TrackEntity>,
    selectedTrackIds: Set<Long>,
    onToggleTrack: (Long) -> Unit
) {
    val colors = LocalMetroColors.current
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 240.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(items = tracks, key = { it.id }) { track ->
            val isSelected = track.id in selectedTrackIds
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isSelected) colors.accent.copy(alpha = 0.18f) else colors.surfaceElevated)
                    .clickable { onToggleTrack(track.id) }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onBackgroundMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "selected",
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumArtHeroBox(
    title: String,
    headerArtUri: String?,
    animationsEnabled: Boolean,
    onPlayAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val context = LocalContext.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .metroListEntrance(0, animationsEnabled)
            .metroTilt(onClick = onPlayAll)
            .background(colors.surfaceElevated)
    ) {
        if (headerArtUri != null) {
            val heroReq = remember(headerArtUri, context) {
                ImageRequest.Builder(context)
                    .data(headerArtUri)
                    .size(512)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = heroReq,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Default.Album,
                contentDescription = title,
                tint = colors.onBackgroundMuted,
                modifier = Modifier.size(56.dp)
            )
        }
    }
}
