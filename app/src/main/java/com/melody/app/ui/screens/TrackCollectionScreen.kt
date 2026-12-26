package com.melody.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.melody.app.data.db.PlaylistEntity
import com.melody.app.data.db.TrackEntity
import com.melody.app.ui.metro.LocalMetroBottomBarRegistrar
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.MetroAppBar
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroBottomBarConfig
import com.melody.app.ui.metro.MetroEyebrowStyle
import com.melody.app.ui.metro.rememberMetroHaptics
import com.melody.app.ui.metro.MetroMenuOption
import com.melody.app.ui.metro.MetroPlayingEqIndicator
import com.melody.app.ui.metro.metroAmbientBackdrop
import com.melody.app.ui.metro.metroContextMenuAnchor
import com.melody.app.ui.metro.metroListEntrance
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.metro.metroTilt
import com.melody.app.ui.metro.metroTurnstileItem
import com.melody.app.ui.metro.rememberIsCompactLandscape

internal class TrackReorderController(
    initialTracks: List<TrackEntity>,
    private val headerItemCount: Int,
    private val fallbackRowHeightPx: Float,
    private val listState: LazyListState,
    private val onCommitOrder: (List<Long>) -> Unit
) {
    var orderedTracks by mutableStateOf(initialTracks)
        private set
    var draggedTrackId by mutableStateOf<Long?>(null)
        private set
    var draggedIndex by mutableIntStateOf(-1)
        private set
    var dragOffsetY by mutableFloatStateOf(0f)
        private set

    val isDragging: Boolean
        get() = draggedTrackId != null

    fun syncFromSource(source: List<TrackEntity>) {
        if (draggedTrackId == null) {
            orderedTracks = source
        }
    }

    fun startDrag(trackId: Long) {
        val idx = orderedTracks.indexOfFirst { it.id == trackId }
        if (idx < 0) return
        draggedTrackId = trackId
        draggedIndex = idx
        dragOffsetY = 0f
    }

    fun dragBy(deltaY: Float, onSwap: () -> Unit = {}) {
        val currentIdx = draggedIndex
        if (draggedTrackId == null || currentIdx !in orderedTracks.indices) return
        dragOffsetY += deltaY
        val itemH = listState.layoutInfo.visibleItemsInfo
            .firstOrNull { it.index == currentIdx + headerItemCount }
            ?.size
            ?.toFloat()
            ?: fallbackRowHeightPx
        val threshold = (itemH * 0.55f).coerceAtLeast(32f)

        var idx = currentIdx
        while (dragOffsetY > threshold && idx < orderedTracks.lastIndex) {
            val next = orderedTracks.toMutableList()
            val moved = next.removeAt(idx)
            next.add(idx + 1, moved)
            orderedTracks = next
            idx += 1
            draggedIndex = idx
            dragOffsetY -= itemH
            onSwap()
        }
        while (dragOffsetY < -threshold && idx > 0) {
            val next = orderedTracks.toMutableList()
            val moved = next.removeAt(idx)
            next.add(idx - 1, moved)
            orderedTracks = next
            idx -= 1
            draggedIndex = idx
            dragOffsetY += itemH
            onSwap()
        }
    }

    fun finishDrag() {
        if (draggedTrackId == null) return
        val finalIds = orderedTracks.map { it.id }
        draggedTrackId = null
        draggedIndex = -1
        dragOffsetY = 0f
        onCommitOrder(finalIds)
    }
}

@Composable
internal fun rememberTrackReorderController(
    tracks: List<TrackEntity>,
    headerItemCount: Int,
    listState: LazyListState,
    onCommitOrder: (List<Long>) -> Unit
): TrackReorderController {
    val fallbackRowHeightPx = with(LocalDensity.current) { 64.dp.toPx() }
    val latestOnCommit by rememberUpdatedState(onCommitOrder)
    val controller = remember(headerItemCount, listState, fallbackRowHeightPx) {
        TrackReorderController(
            initialTracks = tracks,
            headerItemCount = headerItemCount,
            fallbackRowHeightPx = fallbackRowHeightPx,
            listState = listState,
            onCommitOrder = { latestOnCommit(it) }
        )
    }
    LaunchedEffect(tracks) {
        controller.syncFromSource(tracks)
    }
    return controller
}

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
    landscapeDualPane: Boolean = false,
    landscapeEyebrow: String? = null,
    enableSelectionReorder: Boolean = false,
    onRemoveTrack: ((TrackEntity) -> Unit)? = null,
    onRemoveTracks: ((List<Long>) -> Unit)? = null,
    onReorderTracks: ((List<Long>) -> Unit)? = null,
    extraPrimaryActions: List<MetroAppBarAction> = emptyList(),
    secondaryActions: List<MetroAppBarAction> = emptyList(),
    miniPlayer: (@Composable () -> Unit)? = null,
    currentTrackId: Long? = null,
    isPlaying: Boolean = false,
    onBack: () -> Unit,
    onPlayAt: (Int) -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit
) {
    val colors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    val motionConfig = LocalMetroMotionConfig.current
    val effectiveAnimationsEnabled = animationsEnabled && motionConfig.enabled
    val featherEnabled = effectiveAnimationsEnabled
    val context = LocalContext.current
    val haptics = rememberMetroHaptics()
    val heroBoxHeight = if (isCompactLandscape) 144.dp else 232.dp
    val heroArtSize = if (isCompactLandscape) 136.dp else 220.dp

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedRemoveIds by remember { mutableStateOf(emptySet<Long>()) }

    LaunchedEffect(tracks.isEmpty()) {
        if (tracks.isEmpty() && isSelectionMode) {
            isSelectionMode = false
            selectedRemoveIds = emptySet()
        }
    }

    BackHandler(enabled = enableSelectionReorder && isSelectionMode) {
        selectedRemoveIds = emptySet()
        isSelectionMode = false
    }

    val appBarActions = remember(
        tracks.isNotEmpty(),
        enableSelectionReorder,
        isSelectionMode,
        selectedRemoveIds,
        extraPrimaryActions,
        onPlayAll,
        onShuffleAll,
        onRemoveTracks
    ) {
        if (enableSelectionReorder && isSelectionMode) {
            listOf(
                MetroAppBarAction(
                    icon = Icons.Default.Delete,
                    label = "remove",
                    active = selectedRemoveIds.isNotEmpty(),
                    onClick = {
                        if (selectedRemoveIds.isNotEmpty()) {
                            onRemoveTracks?.invoke(selectedRemoveIds.toList())
                        }
                        selectedRemoveIds = emptySet()
                        isSelectionMode = false
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Close,
                    label = "cancel",
                    onClick = {
                        selectedRemoveIds = emptySet()
                        isSelectionMode = false
                    }
                )
            )
        } else {
            buildList {
                add(
                    MetroAppBarAction(
                        icon = Icons.Default.PlayArrow,
                        label = "play all",
                        onClick = { if (tracks.isNotEmpty()) onPlayAll() }
                    )
                )
                add(
                    MetroAppBarAction(
                        icon = Icons.Default.Shuffle,
                        label = "shuffle",
                        onClick = { if (tracks.isNotEmpty()) onShuffleAll() }
                    )
                )
                if (enableSelectionReorder) {
                    add(
                        MetroAppBarAction(
                            icon = Icons.AutoMirrored.Filled.PlaylistAddCheck,
                            label = "select",
                            onClick = {
                                if (tracks.isNotEmpty()) {
                                    selectedRemoveIds = emptySet()
                                    isSelectionMode = true
                                }
                            }
                        )
                    )
                }
                addAll(extraPrimaryActions)
            }
        }
    }
    val effectiveSecondaryActions = remember(enableSelectionReorder, isSelectionMode, secondaryActions) {
        if (enableSelectionReorder && isSelectionMode) emptyList() else secondaryActions
    }
    val registerBottomBar = com.melody.app.ui.metro.LocalMetroBottomBarRegistrar.current
    if (registerBottomBar != null) {
        androidx.compose.runtime.LaunchedEffect(appBarActions, effectiveSecondaryActions) {
            registerBottomBar(
                com.melody.app.ui.metro.MetroBottomBarConfig(
                    primaryActions = appBarActions,
                    secondaryActions = effectiveSecondaryActions
                )
            )
        }
    }

    if (isCompactLandscape && landscapeDualPane) {
        val listState = rememberLazyListState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .metroScreenBackground()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                // Unscrollable left pane: sharp 0dp cover/collage + title & subtitle clearing the bottom mini player
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.36f)
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 54.dp)
                ) {
                    if (!landscapeEyebrow.isNullOrBlank()) {
                        Text(
                            text = landscapeEyebrow.uppercase(),
                            style = MetroEyebrowStyle,
                            color = colors.onBackgroundMuted,
                            maxLines = 1
                        )
                    }
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .aspectRatio(1f, matchHeightConstraintsFirst = true)
                    ) {
                        if (heroContent != null) {
                            heroContent(Modifier.fillMaxSize())
                        } else {
                            AlbumArtHeroBox(
                                title = title,
                                headerArtUri = headerArtUri,
                                animationsEnabled = featherEnabled,
                                onPlayAll = onPlayAll,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Text(
                        text = title.lowercase(),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.metroTurnstileItem()
                    )
                    if (headerSubtitle != null) {
                        Text(
                            text = headerSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onBackgroundMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.metroTurnstileItem()
                        )
                    }
                }

                // Scrollable right pane: track list with mini player bottom clearance
                if (tracks.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 24.dp, vertical = 16.dp)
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
                        contentPadding = PaddingValues(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 72.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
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
                                        .size(44.dp)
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
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                val isCurrentTrack = currentTrackId != null && track.id == currentTrackId
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isCurrentTrack) colors.accent else colors.onBackground,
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
                                Spacer(Modifier.width(10.dp))
                                if (isCurrentTrack) {
                                    MetroPlayingEqIndicator(isPlaying = isPlaying)
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    text = formatDurationMs(track.durationMs),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isCurrentTrack) colors.accent else colors.onBackgroundMuted
                                )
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
            }

            if (registerBottomBar == null) {
                miniPlayer?.invoke()
                MetroAppBar(
                    primaryActions = appBarActions,
                    secondaryActions = secondaryActions
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .metroScreenBackground()
            .statusBarsPadding()
    ) {
        Text(
            text = title.lowercase(),
            style = if (isCompactLandscape) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
            color = colors.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .metroListEntrance(index = 0, enabled = featherEnabled)
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = if (isCompactLandscape) 4.dp else 8.dp,
                    bottom = if (headerSubtitle != null) 2.dp else if (isCompactLandscape) 4.dp else 10.dp
            )
        )
        if (headerSubtitle != null) {
            Text(
                text = headerSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackgroundMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = if (isCompactLandscape) 4.dp else 10.dp)
            )
        }

        val listState = rememberLazyListState()
        val reorderController = rememberTrackReorderController(
            tracks = tracks,
            headerItemCount = if (showAlbumHeader) 1 else 0,
            listState = listState,
            onCommitOrder = { orderedIds -> onReorderTracks?.invoke(orderedIds) }
        )
        val displayTracks = if (enableSelectionReorder) reorderController.orderedTracks else tracks
        val heroHeightPx = with(LocalDensity.current) { heroBoxHeight.toPx() }

        if (displayTracks.isEmpty()) {
            if (showAlbumHeader) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroBoxHeight)
                ) {
                    if (heroContent != null) {
                        heroContent(Modifier.size(heroArtSize))
                    } else {
                        AlbumArtHeroBox(
                            title = title,
                            headerArtUri = headerArtUri,
                            animationsEnabled = featherEnabled,
                            onPlayAll = onPlayAll,
                            modifier = Modifier.size(heroArtSize)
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
                                .height(heroBoxHeight)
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
                                heroContent(Modifier.size(heroArtSize))
                            } else {
                                AlbumArtHeroBox(
                                    title = title,
                                    headerArtUri = headerArtUri,
                                    animationsEnabled = featherEnabled,
                                    onPlayAll = onPlayAll,
                                    modifier = Modifier.size(heroArtSize)
                                )
                            }
                        }
                    }
                }
                itemsIndexed(
                    items = displayTracks,
                    key = { idx, t -> if (enableSelectionReorder) t.id else "${t.id}_$idx" },
                    contentType = { _, _ -> "collection_track" }
                ) { idx, track ->
                    val isChecked = track.id in selectedRemoveIds
                    val isDragged = enableSelectionReorder && reorderController.draggedTrackId == track.id
                    val dragModifier = if (enableSelectionReorder && isSelectionMode) {
                        Modifier
                            .pointerInput(track.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        haptics.longPress()
                                        reorderController.startDrag(track.id)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        reorderController.dragBy(dragAmount.y) {
                                            haptics.tick()
                                        }
                                    },
                                    onDragEnd = { reorderController.finishDrag() },
                                    onDragCancel = { reorderController.finishDrag() }
                                )
                            }
                            .clickable {
                                if (!reorderController.isDragging) {
                                    selectedRemoveIds = if (isChecked) {
                                        selectedRemoveIds - track.id
                                    } else {
                                        selectedRemoveIds + track.id
                                    }
                                }
                            }
                    } else {
                        Modifier.metroTilt { onPlayAt(idx) }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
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
                            .metroListEntrance(idx, featherEnabled)
                            .then(dragModifier)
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
                        val isCurrentTrack = currentTrackId != null && track.id == currentTrackId
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isCurrentTrack) colors.accent else colors.onBackground,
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
                        Spacer(Modifier.width(10.dp))
                        if (isCurrentTrack) {
                            MetroPlayingEqIndicator(isPlaying = isPlaying)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = formatDurationMs(track.durationMs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isCurrentTrack) colors.accent else colors.onBackgroundMuted
                        )
                        if (enableSelectionReorder && isSelectionMode && !reorderController.isDragging) {
                            Spacer(Modifier.width(12.dp))
                            MetroSquareCheckbox(checked = isChecked)
                        } else if (onRemoveTrack != null) {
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

        if (registerBottomBar == null) {
            miniPlayer?.invoke()
            MetroAppBar(
                primaryActions = appBarActions,
                secondaryActions = effectiveSecondaryActions
            )
        }
    }
}

/**
 * Full playlist detail page matching 1:1 Windows Phone 8 Metro UI:
 * - Left-aligned uppercase PLAYLISTS eyebrow, large Light playlist title, and track/duration subtitle
 * - Compact 168dp centered sharp 0dp cover/collage art
 * - Clean track rows with long-press context menu and multi-select edit mode
 * - Dedicated full-screen Metro "add songs" picker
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
    onRemoveTracks: (List<Long>) -> Unit = { ids ->
        ids.forEach { id -> playlistTracks.find { it.id == id }?.let(onRemoveTrack) }
    },
    onReorderTracks: (List<Long>) -> Unit = {},
    onPlayNext: (List<TrackEntity>) -> Unit = {},
    onAddToQueue: (List<TrackEntity>) -> Unit = {},
    onChangeArt: () -> Unit,
    onResetArt: () -> Unit,
    onRenamePlaylist: (String) -> Unit = {},
    onDeletePlaylist: () -> Unit,
    miniPlayer: (@Composable () -> Unit)? = null,
    currentTrackId: Long? = null,
    isPlaying: Boolean = false
) {
    val colors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    val context = LocalContext.current
    val motionConfig = LocalMetroMotionConfig.current
    val effectiveAnimationsEnabled = animationsEnabled && motionConfig.enabled
    val featherEnabled = effectiveAnimationsEnabled

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedRemoveIds by remember { mutableStateOf(emptySet<Long>()) }
    var showAddSongsPicker by remember { mutableStateOf(false) }
    var addSongSelectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var showRenameSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = showAddSongsPicker) {
        addSongSelectedIds = emptySet()
        showAddSongsPicker = false
    }

    BackHandler(enabled = isSelectionMode && !showAddSongsPicker) {
        selectedRemoveIds = emptySet()
        isSelectionMode = false
    }

    val subtitle = remember(playlistTracks) {
        val countLabel = "${playlistTracks.size} ${if (playlistTracks.size == 1) "track" else "tracks"}"
        if (playlistTracks.isEmpty()) {
            countLabel
        } else {
            val totalMs = playlistTracks.sumOf { it.durationMs.coerceAtLeast(0L) }
            "$countLabel · ${formatDurationMs(totalMs)}"
        }
    }

    val primaryActions = remember(
        showAddSongsPicker,
        isSelectionMode,
        playlistTracks,
        selectedRemoveIds,
        addSongSelectedIds,
        onPlayAll
    ) {
        when {
            showAddSongsPicker -> listOf(
                MetroAppBarAction(
                    icon = Icons.Default.Check,
                    label = "save",
                    active = addSongSelectedIds.isNotEmpty(),
                    onClick = {
                        if (addSongSelectedIds.isNotEmpty()) {
                            onAddTracks(addSongSelectedIds.toList())
                        }
                        addSongSelectedIds = emptySet()
                        showAddSongsPicker = false
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Close,
                    label = "cancel",
                    onClick = {
                        addSongSelectedIds = emptySet()
                        showAddSongsPicker = false
                    }
                )
            )
            isSelectionMode -> listOf(
                MetroAppBarAction(
                    icon = Icons.Default.Delete,
                    label = "remove",
                    active = selectedRemoveIds.isNotEmpty(),
                    onClick = {
                        if (selectedRemoveIds.isNotEmpty()) {
                            onRemoveTracks(selectedRemoveIds.toList())
                        }
                        selectedRemoveIds = emptySet()
                        isSelectionMode = false
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Close,
                    label = "cancel",
                    onClick = {
                        selectedRemoveIds = emptySet()
                        isSelectionMode = false
                    }
                )
            )
            else -> listOf(
                MetroAppBarAction(
                    icon = Icons.Default.Add,
                    label = "add songs",
                    onClick = {
                        addSongSelectedIds = emptySet()
                        showAddSongsPicker = true
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.AutoMirrored.Filled.PlaylistAddCheck,
                    label = "select",
                    onClick = {
                        if (playlistTracks.isNotEmpty()) {
                            selectedRemoveIds = emptySet()
                            isSelectionMode = true
                        }
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.PlayArrow,
                    label = "play",
                    onClick = { if (playlistTracks.isNotEmpty()) onPlayAll() }
                )
            )
        }
    }

    val secondaryActions = remember(
        showAddSongsPicker,
        isSelectionMode,
        playlistTracks.isNotEmpty(),
        playlist.coverArtUri,
        onShuffleAll,
        onChangeArt,
        onResetArt,
        onDeletePlaylist
    ) {
        if (showAddSongsPicker || isSelectionMode) {
            emptyList()
        } else {
            buildList {
                add(
                    MetroAppBarAction(
                        icon = Icons.Default.Shuffle,
                        label = "shuffle",
                        onClick = { if (playlistTracks.isNotEmpty()) onShuffleAll() }
                    )
                )
                add(
                    MetroAppBarAction(
                        icon = Icons.Default.Edit,
                        label = "rename playlist",
                        onClick = { showRenameSheet = true }
                    )
                )
                add(
                    MetroAppBarAction(
                        icon = Icons.Default.Image,
                        label = "change cover",
                        onClick = onChangeArt
                    )
                )
                if (playlist.coverArtUri != null) {
                    add(
                        MetroAppBarAction(
                            icon = Icons.Default.RestartAlt,
                            label = "reset cover",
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
    }

    val registerBottomBar = LocalMetroBottomBarRegistrar.current
    if (registerBottomBar != null) {
        androidx.compose.runtime.LaunchedEffect(primaryActions, secondaryActions) {
            registerBottomBar(
                MetroBottomBarConfig(
                    primaryActions = primaryActions,
                    secondaryActions = secondaryActions
                )
            )
        }
    }

    if (showAddSongsPicker) {
        val existingIds = remember(playlistTracks) { playlistTracks.map { it.id }.toSet() }
        val availableTracks = remember(allTracks, existingIds) { allTracks.filter { it.id !in existingIds } }
        AddSongsToPlaylistView(
            availableTracks = availableTracks,
            selectedTrackIds = addSongSelectedIds,
            onToggleTrack = { id ->
                addSongSelectedIds = if (id in addSongSelectedIds) {
                    addSongSelectedIds - id
                } else {
                    addSongSelectedIds + id
                }
            },
            bottomBar = if (registerBottomBar == null) {
                {
                    MetroAppBar(
                        primaryActions = primaryActions,
                        secondaryActions = secondaryActions
                    )
                }
            } else {
                null
            }
        )
    } else if (isCompactLandscape) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .metroScreenBackground()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                // Unscrollable left pane: PLAYLISTS eyebrow + cover/collage + name & subtitle clearing bottom mini player
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.36f)
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 54.dp)
                ) {
                    Text(
                        text = "PLAYLISTS",
                        style = MetroEyebrowStyle,
                        color = colors.onBackgroundMuted,
                        maxLines = 1
                    )
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .aspectRatio(1f, matchHeightConstraintsFirst = true)
                    ) {
                        PlaylistCoverArt(
                            title = playlist.name,
                            customArtUri = playlist.coverArtUri,
                            tracks = playlistTracks,
                            imageSizePx = 384,
                            placeholderIconSize = 34.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .metroListEntrance(0, featherEnabled)
                                .metroTilt(onClick = {
                                    if (playlistTracks.isNotEmpty()) onPlayAll() else onChangeArt()
                                })
                        )
                    }
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onBackgroundMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Scrollable right pane: playlist tracks (with selection mode, drag-to-reorder & long-press context menu)
                val landscapeListState = rememberLazyListState()
                val landscapeHaptics = rememberMetroHaptics()
                val landscapeReorder = rememberTrackReorderController(
                    tracks = playlistTracks,
                    headerItemCount = 0,
                    listState = landscapeListState,
                    onCommitOrder = onReorderTracks
                )
                LazyColumn(
                    state = landscapeListState,
                    contentPadding = PaddingValues(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 72.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    if (landscapeReorder.orderedTracks.isEmpty()) {
                        item(key = "playlist_empty_landscape") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                            ) {
                                Text(
                                    text = "no songs in this playlist yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onBackgroundMuted
                                )
                                Text(
                                    text = "tap + to add songs",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onBackgroundMuted.copy(alpha = 0.75f)
                                )
                            }
                        }
                    } else {
                        val landscapeItemKeys = buildUniqueTrackKeys(landscapeReorder.orderedTracks)
                        itemsIndexed(
                            items = landscapeReorder.orderedTracks,
                            key = { idx, _ -> landscapeItemKeys[idx] },
                            contentType = { _, _ -> "playlist_track" }
                        ) { idx, track ->
                            val isChecked = track.id in selectedRemoveIds
                            val isDragged = landscapeReorder.draggedTrackId == track.id
                            val rowContent: @Composable () -> Unit = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                ) {
                                    val thumbReq = remember(track.albumArtUri, context) {
                                        ImageRequest.Builder(context)
                                            .data(track.albumArtUri)
                                            .size(144)
                                            .crossfade(false)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = thumbReq,
                                        contentDescription = track.album,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .background(colors.surfaceElevated)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    val isCurrentTrack = currentTrackId != null && track.id == currentTrackId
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
                                    if (isCurrentTrack) {
                                        MetroPlayingEqIndicator(isPlaying = isPlaying)
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text(
                                        text = formatDurationMs(track.durationMs),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isCurrentTrack) colors.accent else colors.onBackgroundMuted
                                    )
                                    if (isSelectionMode && !landscapeReorder.isDragging) {
                                        Spacer(Modifier.width(12.dp))
                                        MetroSquareCheckbox(checked = isChecked)
                                    }
                                }
                            }
                            val rowClickModifier = if (isSelectionMode) {
                                Modifier
                                    .pointerInput(track.id) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                landscapeHaptics.longPress()
                                                landscapeReorder.startDrag(track.id)
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                landscapeReorder.dragBy(dragAmount.y) {
                                                    landscapeHaptics.tick()
                                                }
                                            },
                                            onDragEnd = { landscapeReorder.finishDrag() },
                                            onDragCancel = { landscapeReorder.finishDrag() }
                                        )
                                    }
                                    .clickable {
                                        if (!landscapeReorder.isDragging) {
                                            selectedRemoveIds = if (isChecked) {
                                                selectedRemoveIds - track.id
                                            } else {
                                                selectedRemoveIds + track.id
                                            }
                                        }
                                    }
                            } else {
                                Modifier
                                    .metroContextMenuAnchor(
                                        actions = {
                                            listOf(
                                                MetroMenuOption("play next") { onPlayNext(listOf(track)) },
                                                MetroMenuOption("add to queue") { onAddToQueue(listOf(track)) },
                                                MetroMenuOption("remove from playlist") { onRemoveTrack(track) }
                                            )
                                        },
                                        anchorContent = rowContent
                                    )
                                    .metroTilt(onClick = { onPlayAt(idx) })
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (!isDragged) Modifier.animateItem() else Modifier)
                                    .zIndex(if (isDragged) 1f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragged) landscapeReorder.dragOffsetY else 0f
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
                                    .metroListEntrance(idx, featherEnabled)
                                    .then(rowClickModifier)
                            ) {
                                rowContent()
                            }
                        }
                    }
                }
            }

            if (registerBottomBar == null) {
                miniPlayer?.invoke()
                MetroAppBar(
                    primaryActions = primaryActions,
                    secondaryActions = secondaryActions
                )
            }
        }
    } else {
        val portraitListState = rememberLazyListState()
        val portraitHaptics = rememberMetroHaptics()
        val portraitReorder = rememberTrackReorderController(
            tracks = playlistTracks,
            headerItemCount = 1,
            listState = portraitListState,
            onCommitOrder = onReorderTracks
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .metroScreenBackground()
                .statusBarsPadding()
        ) {
            LazyColumn(
                state = portraitListState,
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 84.dp),
                modifier = Modifier.weight(1f)
            ) {
                item(key = "playlist_detail_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .metroListEntrance(index = 0, enabled = featherEnabled)
                    ) {
                        Text(
                            text = "PLAYLISTS",
                            style = MetroEyebrowStyle,
                            color = colors.onBackgroundMuted
                        )
                        Text(
                            text = playlist.name,
                            style = if (isCompactLandscape) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium,
                            color = colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                        Spacer(Modifier.height(if (isCompactLandscape) 8.dp else 12.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            PlaylistCoverArt(
                                title = playlist.name,
                                customArtUri = playlist.coverArtUri,
                                tracks = playlistTracks,
                                imageSizePx = 384,
                                placeholderIconSize = if (isCompactLandscape) 34.dp else 44.dp,
                                modifier = Modifier
                                    .size(if (isCompactLandscape) 124.dp else 168.dp)
                                    .metroListEntrance(0, featherEnabled)
                                    .metroTilt(onClick = {
                                        if (playlistTracks.isNotEmpty()) onPlayAll() else onChangeArt()
                                    })
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }

                if (portraitReorder.orderedTracks.isEmpty()) {
                    item(key = "playlist_empty") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                        ) {
                            Text(
                                text = "no songs in this playlist yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackgroundMuted
                            )
                            Text(
                                text = "tap + below to add songs",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onBackgroundMuted.copy(alpha = 0.75f)
                            )
                        }
                    }
                } else {
                    val portraitItemKeys = buildUniqueTrackKeys(portraitReorder.orderedTracks)
                    itemsIndexed(
                        items = portraitReorder.orderedTracks,
                        key = { idx, _ -> portraitItemKeys[idx] },
                        contentType = { _, _ -> "playlist_track" }
                    ) { idx, track ->
                        val isChecked = track.id in selectedRemoveIds
                        val isDragged = portraitReorder.draggedTrackId == track.id
                        val rowContent: @Composable () -> Unit = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            ) {
                                val thumbReq = remember(track.albumArtUri, context) {
                                    ImageRequest.Builder(context)
                                        .data(track.albumArtUri)
                                        .size(144)
                                        .crossfade(false)
                                        .build()
                                }
                                AsyncImage(
                                    model = thumbReq,
                                    contentDescription = track.album,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(colors.surfaceElevated)
                                )
                                Spacer(Modifier.width(12.dp))
                                val isCurrentTrack = currentTrackId != null && track.id == currentTrackId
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
                                if (isCurrentTrack) {
                                    MetroPlayingEqIndicator(isPlaying = isPlaying)
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    text = formatDurationMs(track.durationMs),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isCurrentTrack) colors.accent else colors.onBackgroundMuted
                                )
                                if (isSelectionMode && !portraitReorder.isDragging) {
                                    Spacer(Modifier.width(12.dp))
                                    MetroSquareCheckbox(checked = isChecked)
                                }
                            }
                        }
                        val rowClickModifier = if (isSelectionMode) {
                            Modifier
                                .pointerInput(track.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            portraitHaptics.longPress()
                                            portraitReorder.startDrag(track.id)
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            portraitReorder.dragBy(dragAmount.y) {
                                                portraitHaptics.tick()
                                            }
                                        },
                                        onDragEnd = { portraitReorder.finishDrag() },
                                        onDragCancel = { portraitReorder.finishDrag() }
                                    )
                                }
                                .clickable {
                                    if (!portraitReorder.isDragging) {
                                        selectedRemoveIds = if (isChecked) {
                                            selectedRemoveIds - track.id
                                        } else {
                                            selectedRemoveIds + track.id
                                        }
                                    }
                                }
                        } else {
                            Modifier
                                .metroContextMenuAnchor(
                                    actions = {
                                        listOf(
                                            MetroMenuOption("play next") { onPlayNext(listOf(track)) },
                                            MetroMenuOption("add to queue") { onAddToQueue(listOf(track)) },
                                            MetroMenuOption("remove from playlist") { onRemoveTrack(track) }
                                        )
                                    },
                                    anchorContent = rowContent
                                )
                                .metroTilt(onClick = { onPlayAt(idx) })
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (!isDragged) Modifier.animateItem() else Modifier)
                                .zIndex(if (isDragged) 1f else 0f)
                                .graphicsLayer {
                                    translationY = if (isDragged) portraitReorder.dragOffsetY else 0f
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
                                .metroListEntrance(idx, featherEnabled)
                                .then(rowClickModifier)
                        ) {
                            rowContent()
                        }
                    }
                }
            }

            if (registerBottomBar == null) {
                miniPlayer?.invoke()
                MetroAppBar(
                    primaryActions = primaryActions,
                    secondaryActions = secondaryActions
                )
            }
        }
    }

    if (showRenameSheet) {
        MetroPlaylistNameSheet(
            title = "rename playlist",
            initialName = playlist.name,
            onSave = { newName ->
                onRenamePlaylist(newName)
                showRenameSheet = false
            },
            onDismiss = { showRenameSheet = false }
        )
    }
}

@Composable
private fun AddSongsToPlaylistView(
    availableTracks: List<TrackEntity>,
    selectedTrackIds: Set<Long>,
    onToggleTrack: (Long) -> Unit,
    bottomBar: (@Composable () -> Unit)? = null
) {
    val colors = LocalMetroColors.current
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }

    val filteredTracks = remember(availableTracks, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            availableTracks
        } else {
            availableTracks.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .metroAmbientBackdrop()
            .statusBarsPadding()
            .then(if (bottomBar == null) Modifier.imePadding() else Modifier.navigationBarsPadding().imePadding())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = "PLAYLISTS",
                style = MetroEyebrowStyle,
                color = colors.onBackgroundMuted
            )
            Text(
                text = "add songs",
                style = MaterialTheme.typography.displayMedium,
                color = colors.onBackground
            )
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, colors.accent)
                    .background(colors.surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = colors.onBackgroundMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "search",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onBackgroundMuted
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground),
                        cursorBrush = SolidColor(colors.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear",
                        tint = colors.onBackgroundMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { query = "" }
                    )
                }
            }
        }

        if (filteredTracks.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
            ) {
                Text(
                    text = if (availableTracks.isEmpty()) {
                        "all available tracks are already in this playlist"
                    } else {
                        "no matching tracks"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onBackgroundMuted,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 84.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(
                    items = filteredTracks,
                    key = { _, t -> t.id },
                    contentType = { _, _ -> "add_song_row" }
                ) { _, track ->
                    val isChecked = track.id in selectedTrackIds
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleTrack(track.id) }
                            .padding(vertical = 8.dp)
                    ) {
                        MetroSquareCheckbox(checked = isChecked)
                        Spacer(Modifier.width(12.dp))
                        val thumbReq = remember(track.albumArtUri, context) {
                            ImageRequest.Builder(context)
                                .data(track.albumArtUri)
                                .size(132)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = thumbReq,
                            contentDescription = track.album,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .background(colors.surfaceElevated)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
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
                    }
                }
            }
        }

        bottomBar?.invoke()
    }
}

@Composable
internal fun MetroSquareCheckbox(
    checked: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(22.dp)
            .border(2.dp, if (checked) colors.accent else colors.onBackgroundMuted)
            .background(if (checked) colors.accent else Color.Transparent)
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = colors.onAccent,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

internal fun buildUniqueTrackKeys(tracks: List<TrackEntity>): List<String> {
    val seen = HashMap<Long, Int>(tracks.size)
    return tracks.map { track ->
        val occ = seen.getOrDefault(track.id, 0)
        seen[track.id] = occ + 1
        "${track.id}_$occ"
    }
}

internal fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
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

/**
 * WP8 Metro folder drill-down screen displaying the clean leaf folder name,
 * track/duration summary, and 0dp sharp-cornered track rows.
 */
@Composable
fun FolderDetailScreen(
    folderName: String,
    tracks: List<TrackEntity>,
    animationsEnabled: Boolean,
    onBack: () -> Unit,
    onPlayAt: (Int) -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onPlayNext: (List<TrackEntity>) -> Unit = {},
    onAddToQueue: (List<TrackEntity>) -> Unit = {},
    onRemoveSafFolder: (() -> Unit)? = null,
    miniPlayer: (@Composable () -> Unit)? = null,
    currentTrackId: Long? = null,
    isPlaying: Boolean = false
) {
    val colors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    val context = LocalContext.current
    val motionConfig = LocalMetroMotionConfig.current
    val effectiveAnimationsEnabled = animationsEnabled && motionConfig.enabled
    val featherEnabled = effectiveAnimationsEnabled

    val subtitle = remember(tracks) {
        val countLabel = "${tracks.size} ${if (tracks.size == 1) "track" else "tracks"}"
        if (tracks.isEmpty()) {
            countLabel
        } else {
            val totalMs = tracks.sumOf { it.durationMs.coerceAtLeast(0L) }
            "$countLabel · ${formatDurationMs(totalMs)}"
        }
    }

    val primaryActions = remember(tracks, onPlayAll, onShuffleAll) {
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
        )
    }

    val secondaryActions = remember(onRemoveSafFolder) {
        if (onRemoveSafFolder != null) {
            listOf(
                MetroAppBarAction(
                    icon = Icons.Default.Delete,
                    label = "remove folder",
                    onClick = onRemoveSafFolder
                )
            )
        } else {
            emptyList()
        }
    }

    val registerBottomBar = LocalMetroBottomBarRegistrar.current
    if (registerBottomBar != null) {
        androidx.compose.runtime.LaunchedEffect(primaryActions, secondaryActions) {
            registerBottomBar(
                MetroBottomBarConfig(
                    primaryActions = primaryActions,
                    secondaryActions = secondaryActions
                )
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .metroScreenBackground()
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .metroListEntrance(index = 0, enabled = featherEnabled)
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = if (isCompactLandscape) 4.dp else 8.dp,
                    bottom = if (isCompactLandscape) 6.dp else 12.dp
                )
        ) {
            Text(
                text = "FOLDERS",
                style = MetroEyebrowStyle,
                color = colors.onBackgroundMuted
            )
            Text(
                text = folderName,
                style = if (isCompactLandscape) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackgroundMuted
            )
        }

        if (tracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "no tracks in this folder",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackgroundMuted
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    items = tracks,
                    key = { _, t -> t.id },
                    contentType = { _, _ -> "folder_track" }
                ) { idx, track ->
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
                                            .size(144)
                                            .crossfade(false)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = thumbReq,
                                        contentDescription = track.album,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Album,
                                        contentDescription = track.album,
                                        tint = colors.onBackgroundMuted,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            val isCurrentTrack = currentTrackId != null && track.id == currentTrackId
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
                            Spacer(Modifier.width(8.dp))
                            if (isCurrentTrack) {
                                MetroPlayingEqIndicator(isPlaying = isPlaying)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = formatDurationMs(track.durationMs),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCurrentTrack) colors.accent else colors.onBackgroundMuted
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .metroListEntrance(idx, featherEnabled)
                            .metroContextMenuAnchor(
                                actions = {
                                    listOf(
                                        MetroMenuOption("play") {
                                            val index = tracks.indexOfFirst { it.id == track.id }
                                            if (index >= 0) onPlayAt(index)
                                        },
                                        MetroMenuOption("play next") { onPlayNext(listOf(track)) },
                                        MetroMenuOption("add to queue") { onAddToQueue(listOf(track)) }
                                    )
                                },
                                anchorContent = rowContent
                            )
                            .metroTilt(onClick = { onPlayAt(idx) })
                    ) {
                        rowContent()
                    }
                }
            }
        }

        if (registerBottomBar == null) {
            miniPlayer?.invoke()
            MetroAppBar(
                primaryActions = primaryActions,
                secondaryActions = secondaryActions
            )
        }
    }
}
