package com.melody.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.melody.app.data.db.TrackEntity
import com.melody.app.ui.metro.LocalMetroAnimationsEnabled
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.MetroAppBar
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroEaseIn
import com.melody.app.ui.metro.MetroEaseOut
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.metro.metroTilt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun QueueScreen(
    queue: List<TrackEntity>,
    currentIndex: Int,
    onBack: () -> Unit,
    onPlayAt: (Int) -> Unit,
    onRemoveAt: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit = { _, _ -> },
    onUndoRemove: (Int, TrackEntity) -> Unit = { _, _ -> },
    onClearAfterCurrent: () -> Unit,
    onClearQueue: () -> Unit = {},
    onSaveAsPlaylist: (String) -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 100.dp.toPx() }
    val rowHeightPx = with(density) { 64.dp.toPx() }

    var showSaveDialog by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }

    var draggedIndex by remember { mutableIntStateOf(-1) }
    var settlingIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val settleOffsetY = remember { Animatable(0f) }

    var removedEntry by remember { mutableStateOf<Pair<Int, TrackEntity>?>(null) }
    LaunchedEffect(removedEntry) {
        if (removedEntry != null) {
            delay(3500L)
            removedEntry = null
        }
    }

    val currentQueueSize by rememberUpdatedState(queue.size)
    val currentAnimationsActive by rememberUpdatedState(animationsActive)
    val currentMotionConfig by rememberUpdatedState(motionConfig)

    fun finishDragReorder() {
        val dropIdx = draggedIndex
        val residualY = dragOffsetY
        draggedIndex = -1
        dragOffsetY = 0f
        if (currentAnimationsActive && dropIdx >= 0 && abs(residualY) > 0.5f) {
            settlingIndex = dropIdx
            scope.launch {
                settleOffsetY.snapTo(residualY)
                settleOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMedium
                    )
                )
                if (settlingIndex == dropIdx) {
                    settlingIndex = -1
                }
            }
        }
    }

    val itemKeys = remember(queue) {
        val seen = HashMap<Long, Int>(queue.size)
        queue.map { track ->
            val occ = seen.getOrDefault(track.id, 0)
            seen[track.id] = occ + 1
            "${track.id}_$occ"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .metroScreenBackground()
            .statusBarsPadding()
    ) {
        Text(
            text = "queue",
            style = MaterialTheme.typography.headlineLarge,
            color = colors.onBackground,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        )

        if (queue.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Text(
                    text = "queue is empty",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onBackgroundMuted
                )
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(
                    items = queue,
                    key = { idx, _ -> itemKeys[idx] },
                    contentType = { _, _ -> "queue_item" }
                ) { idx, track ->
                    val itemKey = itemKeys[idx]
                    val isCurrent = idx == currentIndex
                    val isDragging = idx == draggedIndex
                    val isSettling = idx == settlingIndex
                    val swipeOffsetX = remember(itemKey) { Animatable(0f) }
                    var isDismissing by remember(itemKey) { mutableStateOf(false) }
                    val itemWidthRef = remember { floatArrayOf(1080f) }
                    val latestIdx by rememberUpdatedState(idx)
                    val latestTrack by rememberUpdatedState(track)

                    fun dismissItem(targetX: Float) {
                        if (isDismissing) return
                        isDismissing = true
                        val removeIdx = latestIdx
                        val removeTrack = latestTrack
                        scope.launch {
                            val slideOutMs = currentMotionConfig.scaleDuration(160)
                            if (currentAnimationsActive && slideOutMs > 0) {
                                swipeOffsetX.animateTo(
                                    targetValue = targetX,
                                    animationSpec = tween(durationMillis = slideOutMs, easing = MetroEaseIn)
                                )
                            } else {
                                swipeOffsetX.snapTo(targetX)
                            }
                            removedEntry = removeIdx to removeTrack
                            onRemoveAt(removeIdx)
                        }
                    }

                    fun resetSwipeOffset() {
                        if (isDismissing) return
                        scope.launch {
                            val snapBackMs = currentMotionConfig.scaleDuration(180)
                            if (currentAnimationsActive && snapBackMs > 0) {
                                swipeOffsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(durationMillis = snapBackMs, easing = MetroEaseOut)
                                )
                            } else {
                                swipeOffsetX.snapTo(0f)
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = if (animationsActive) {
                                    tween(
                                        durationMillis = motionConfig.scaleDuration(180).coerceAtLeast(1),
                                        easing = MetroEaseOut
                                    )
                                } else null,
                                placementSpec = if (animationsActive && !isDragging && !isSettling) {
                                    spring<IntOffset>(
                                        dampingRatio = 0.82f,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                } else null,
                                fadeOutSpec = if (animationsActive) {
                                    tween(
                                        durationMillis = motionConfig.scaleDuration(140).coerceAtLeast(1),
                                        easing = MetroEaseIn
                                    )
                                } else null
                            )
                            .zIndex(if (isDragging || isSettling) 2f else 0f)
                            .onSizeChanged { if (it.width > 0) itemWidthRef[0] = it.width.toFloat() }
                            .graphicsLayer {
                                translationY = when {
                                    isDragging -> dragOffsetY
                                    isSettling -> settleOffsetY.value
                                    else -> 0f
                                }
                                translationX = swipeOffsetX.value
                                alpha = if (swipeOffsetX.value != 0f) {
                                    (1f - abs(swipeOffsetX.value) / itemWidthRef[0] * 0.7f).coerceIn(0.25f, 1f)
                                } else {
                                    1f
                                }
                            }
                            .background(
                                when {
                                    isDragging || isSettling -> colors.surface
                                    isCurrent -> colors.surfaceElevated
                                    else -> colors.background.copy(alpha = 0f)
                                }
                            )
                            .pointerInput(itemKey) {
                                var localSwipeX = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        localSwipeX = swipeOffsetX.value
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        if (isDragging || isDismissing) return@detectHorizontalDragGestures
                                        change.consume()
                                        localSwipeX += dragAmount
                                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                            swipeOffsetX.snapTo(localSwipeX)
                                        }
                                    },
                                    onDragEnd = {
                                        if (isDismissing) return@detectHorizontalDragGestures
                                        val dx = swipeOffsetX.value
                                        val widthPx = itemWidthRef[0]
                                        if (abs(dx) > swipeThresholdPx) {
                                            dismissItem(if (dx >= 0f) widthPx else -widthPx)
                                        } else {
                                            resetSwipeOffset()
                                        }
                                    },
                                    onDragCancel = { resetSwipeOffset() }
                                )
                            }
                            .metroTilt { if (!isDismissing) onPlayAt(latestIdx) }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = {
                                            settlingIndex = -1
                                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                                settleOffsetY.snapTo(0f)
                                            }
                                            draggedIndex = latestIdx
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetY += dragAmount.y
                                            val itemH = listState.layoutInfo.visibleItemsInfo
                                                .firstOrNull { it.index == draggedIndex }?.size?.toFloat()
                                                ?: rowHeightPx
                                            val step = (itemH * 0.65f).coerceAtLeast(32f)
                                            if (dragOffsetY > step && draggedIndex in 0 until (currentQueueSize - 1)) {
                                                val from = draggedIndex
                                                val to = from + 1
                                                onMoveItem(from, to)
                                                draggedIndex = to
                                                dragOffsetY -= itemH
                                            } else if (dragOffsetY < -step && draggedIndex > 0) {
                                                val from = draggedIndex
                                                val to = from - 1
                                                onMoveItem(from, to)
                                                draggedIndex = to
                                                dragOffsetY += itemH
                                            }
                                        },
                                        onDragEnd = { finishDragReorder() },
                                        onDragCancel = { finishDragReorder() }
                                    )
                                }
                        ) {
                            Icon(
                                imageVector = Icons.Default.DragHandle,
                                contentDescription = "Reorder",
                                tint = if (isCurrent) colors.accent else colors.onBackgroundMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isCurrent) colors.accent else colors.onBackgroundMuted
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isCurrent) colors.accent else colors.onBackground,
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
                        IconButton(onClick = { dismissItem(-itemWidthRef[0]) }) {
                            Icon(Icons.Default.Delete, "Remove", tint = colors.onBackgroundMuted)
                        }
                    }
                }
            }
        }

        val undoAnimMs = motionConfig.scaleDuration(180)
        AnimatedVisibility(
            visible = removedEntry != null,
            enter = if (animationsActive && undoAnimMs > 0) fadeIn(tween(undoAnimMs)) else EnterTransition.None,
            exit = if (animationsActive && undoAnimMs > 0) fadeOut(tween(undoAnimMs)) else ExitTransition.None
        ) {
            val entry = removedEntry
            if (entry != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.accent)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "removed ${entry.second.title.lowercase()}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                    )
                    Text(
                        text = "UNDO",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onAccent,
                        modifier = Modifier.clickable {
                            onUndoRemove(entry.first, entry.second)
                            removedEntry = null
                        }
                    )
                }
            }
        }

        val queuePrimaryActions = remember(onClearAfterCurrent) {
            listOf(
                MetroAppBarAction(Icons.Default.Save, "save playlist", onClick = { showSaveDialog = true }),
                MetroAppBarAction(Icons.Default.ClearAll, "clear upcoming", onClick = onClearAfterCurrent)
            )
        }
        val queueSecondaryActions = remember(onClearAfterCurrent, onClearQueue) {
            listOf(
                MetroAppBarAction(Icons.Default.ClearAll, "clear upcoming", onClick = onClearAfterCurrent),
                MetroAppBarAction(Icons.Default.DeleteSweep, "clear queue", onClick = onClearQueue)
            )
        }
        val registerBottomBar = com.melody.app.ui.metro.LocalMetroBottomBarRegistrar.current
        if (registerBottomBar != null) {
            LaunchedEffect(queuePrimaryActions, queueSecondaryActions) {
                registerBottomBar(
                    com.melody.app.ui.metro.MetroBottomBarConfig(
                        primaryActions = queuePrimaryActions,
                        secondaryActions = queueSecondaryActions
                    )
                )
            }
        } else {
            MetroAppBar(
                primaryActions = queuePrimaryActions,
                secondaryActions = queueSecondaryActions
            )
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            shape = RectangleShape,
            title = { Text("save queue as playlist") },
            text = {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    placeholder = { Text("playlist name") },
                    singleLine = true,
                    shape = RectangleShape
                )
            },
            confirmButton = {
                MetroButton(
                    text = "save",
                    accent = true,
                    onClick = {
                        onSaveAsPlaylist(playlistName)
                        playlistName = ""
                        showSaveDialog = false
                    }
                )
            },
            dismissButton = {
                MetroButton(
                    text = "cancel",
                    onClick = { showSaveDialog = false }
                )
            }
        )
    }
}
