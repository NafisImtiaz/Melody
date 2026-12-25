package com.melody.app.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import com.melody.app.ui.metro.rememberIsCompactLandscape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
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
import com.melody.app.ui.metro.MetroPlayingEqIndicator
import com.melody.app.ui.metro.MetroTurnstileEaseOut
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.metro.rememberMetroHaptics
import com.melody.app.ui.metro.metroTilt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

@Composable
fun QueueScreen(
    queue: List<TrackEntity>,
    currentIndex: Int,
    isPlaying: Boolean = true,
    onBack: () -> Unit,
    onPlayAt: (Int) -> Unit,
    onRemoveAt: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit = { _, _ -> },
    onUndoRemove: (Int, TrackEntity) -> Unit = { _, _ -> },
    onClearAfterCurrent: () -> Unit,
    onClearQueue: () -> Unit = {},
    onSaveAsPlaylist: (String) -> Unit,
    isSheet: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    queueItemIds: List<Long> = emptyList()
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val haptics = rememberMetroHaptics()
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val scope = rememberCoroutineScope()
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

    val itemKeys = remember(queue, queueItemIds) {
        if (queueItemIds.size == queue.size && queueItemIds.distinct().size == queue.size) {
            queueItemIds.map { "slot_$it" }
        } else {
            val seen = HashMap<Long, Int>(queue.size)
            queue.map { track ->
                val occ = seen.getOrDefault(track.id, 0)
                seen[track.id] = occ + 1
                "${track.id}_$occ"
            }
        }
    }
    val currentQueue by rememberUpdatedState(queue)
    val currentItemKeys by rememberUpdatedState(itemKeys)

    Column(
        modifier = if (isSheet) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxSize()
                .metroScreenBackground()
                .statusBarsPadding()
        }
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
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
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
                    val latestIsDragging by rememberUpdatedState(isDragging)

                    fun dismissItem(targetX: Float) {
                        if (isDismissing) return
                        isDismissing = true
                        val expectedKey = itemKey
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
                            val liveKeyIdx = currentItemKeys.indexOf(expectedKey)
                            val targetIdx = if (liveKeyIdx in currentQueue.indices) liveKeyIdx else latestIdx
                            if (targetIdx in currentQueue.indices && currentQueue[targetIdx].id == removeTrack.id) {
                                haptics.tap()
                                removedEntry = targetIdx to removeTrack
                                onRemoveAt(targetIdx)
                            } else {
                                isDismissing = false
                                swipeOffsetX.snapTo(0f)
                            }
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
                                        if (latestIsDragging || isDismissing) return@detectHorizontalDragGestures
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
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = {
                                            haptics.longPress()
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
                                                haptics.tick()
                                                onMoveItem(from, to)
                                                draggedIndex = to
                                                dragOffsetY -= itemH
                                            } else if (dragOffsetY < -step && draggedIndex > 0) {
                                                val from = draggedIndex
                                                val to = from - 1
                                                haptics.tick()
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
                        if (isCurrent) {
                            Spacer(Modifier.width(8.dp))
                            MetroPlayingEqIndicator(isPlaying = isPlaying)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .metroTilt(enabled = animationsActive) { dismissItem(-itemWidthRef[0]) }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove",
                                tint = colors.onBackgroundMuted,
                                modifier = Modifier.size(18.dp)
                            )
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
        val registerBottomBar = if (isSheet) null else com.melody.app.ui.metro.LocalMetroBottomBarRegistrar.current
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

/**
 * Partial-height (~75%) Windows Phone Metro slide-up bottom sheet hosting [QueueScreen].
 * Supports dimmed scrim tap-to-dismiss, Back dismiss, and interactive swipe-down-to-close
 * when dragging from the header or when the queue list is already at the top.
 */
@Composable
fun MetroQueueBottomSheet(
    queue: List<TrackEntity>,
    currentIndex: Int,
    isPlaying: Boolean = true,
    onDismiss: () -> Unit,
    onPlayAt: (Int) -> Unit,
    onRemoveAt: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit = { _, _ -> },
    onUndoRemove: (Int, TrackEntity) -> Unit = { _, _ -> },
    onClearAfterCurrent: () -> Unit,
    onClearQueue: () -> Unit = {},
    onSaveAsPlaylist: (String) -> Unit,
    queueItemIds: List<Long> = emptyList()
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val haptics = rememberMetroHaptics()
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val sheetProgress = remember { Animatable(if (animationsActive) 0f else 1f) }
    val dragOffsetY = remember { Animatable(0f) }
    var isDismissing by remember { mutableStateOf(false) }
    val sheetHeightPx = remember { IntArray(1) }
    val dismissThresholdPx = with(density) { 108.dp.toPx() }
    val flingVelocityThresholdPx = with(density) { 750.dp.toPx() }

    LaunchedEffect(Unit) {
        if (!animationsActive) {
            sheetProgress.snapTo(1f)
            return@LaunchedEffect
        }
        val enterMs = motionConfig.scaleDuration(260)
        if (enterMs > 0) {
            sheetProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = enterMs, easing = MetroTurnstileEaseOut)
            )
        } else {
            sheetProgress.snapTo(1f)
        }
    }

    fun isAtTop(): Boolean =
        queue.isEmpty() ||
            (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0)

    fun dismissAnimated() {
        if (isDismissing) return
        isDismissing = true
        scope.launch {
            try {
                if (animationsActive) {
                    val exitMs = motionConfig.scaleDuration(200)
                    if (exitMs > 0) {
                        val h = sheetHeightPx[0].takeIf { it > 0 }?.toFloat()
                            ?: with(density) { 520.dp.toPx() }
                        val remainingProgress = (1f - (dragOffsetY.value / h)).coerceIn(0f, 1f)
                        val scaledMs = (exitMs * remainingProgress).toInt().coerceAtLeast(80)
                        sheetProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = scaledMs, easing = MetroEaseIn)
                        )
                    } else {
                        sheetProgress.snapTo(0f)
                    }
                } else {
                    sheetProgress.snapTo(0f)
                }
            } finally {
                withContext(NonCancellable) {
                    onDismiss()
                }
            }
        }
    }

    fun springBack() {
        if (isDismissing) return
        scope.launch {
            if (animationsActive) {
                dragOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            } else {
                dragOffsetY.snapTo(0f)
            }
        }
    }

    BackHandler(enabled = !isDismissing) {
        dismissAnimated()
    }

    val pullToDismissConnection = remember(queue.size, animationsActive) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isDismissing) return available
                if (source == NestedScrollSource.UserInput && dragOffsetY.value > 0f && available.y < 0f) {
                    val next = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                    val consumedY = next - dragOffsetY.value
                    scope.launch { dragOffsetY.snapTo(next) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (isDismissing) return available
                if (source == NestedScrollSource.UserInput && available.y > 0f && isAtTop()) {
                    val next = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                    scope.launch { dragOffsetY.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetY.value > 0f) {
                    if (dragOffsetY.value >= dismissThresholdPx || available.y >= flingVelocityThresholdPx) {
                        dismissAnimated()
                    } else {
                        springBack()
                    }
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragOffsetY.value > 0f && !isDismissing) {
                    if (dragOffsetY.value >= dismissThresholdPx || available.y >= flingVelocityThresholdPx) {
                        dismissAnimated()
                    } else {
                        springBack()
                    }
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Dimmed scrim behind the 75% sheet
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val h = sheetHeightPx[0].takeIf { it > 0 }?.toFloat() ?: 1f
                    val dragFrac = (dragOffsetY.value / h).coerceIn(0f, 1f)
                    alpha = (sheetProgress.value * (1f - dragFrac * 0.6f)).coerceIn(0f, 1f)
                }
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { dismissAnimated() }
        )

        // Sharp 0dp WP8 Metro sheet (75% full-width in portrait, centered compact in landscape)
        val isCompactLandscape = rememberIsCompactLandscape()
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(
                    if (isCompactLandscape) {
                        Modifier
                            .fillMaxWidth(0.68f)
                            .widthIn(max = 520.dp)
                            .fillMaxHeight(0.85f)
                            .border(1.dp, colors.border, RectangleShape)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.75f)
                    }
                )
                .onSizeChanged { sheetHeightPx[0] = it.height }
                .graphicsLayer {
                    val h = size.height.coerceAtLeast(1f)
                    translationY = (1f - sheetProgress.value) * h + dragOffsetY.value
                }
                .background(colors.background)
                .nestedScroll(pullToDismissConnection)
                .pointerInput(animationsActive) {
                    var lastDragDeltaY = 0f
                    detectVerticalDragGestures(
                        onDragStart = { lastDragDeltaY = 0f },
                        onVerticalDrag = { change, dragAmount ->
                            if (isDismissing) return@detectVerticalDragGestures
                            if (dragAmount > 0f || dragOffsetY.value > 0f) {
                                change.consume()
                                lastDragDeltaY = dragAmount
                                val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                scope.launch { dragOffsetY.snapTo(next) }
                            }
                        },
                        onDragEnd = {
                            if (dragOffsetY.value > 0f && !isDismissing) {
                                if (dragOffsetY.value >= dismissThresholdPx || lastDragDeltaY > 18f) {
                                    dismissAnimated()
                                } else {
                                    springBack()
                                }
                            }
                        },
                        onDragCancel = {
                            if (dragOffsetY.value > 0f && !isDismissing) {
                                springBack()
                            }
                        }
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(colors.accent)
            )
            QueueScreen(
                queue = queue,
                queueItemIds = queueItemIds,
                currentIndex = currentIndex,
                isPlaying = isPlaying,
                onBack = ::dismissAnimated,
                onPlayAt = onPlayAt,
                onRemoveAt = onRemoveAt,
                onMoveItem = onMoveItem,
                onUndoRemove = onUndoRemove,
                onClearAfterCurrent = onClearAfterCurrent,
                onClearQueue = onClearQueue,
                onSaveAsPlaylist = onSaveAsPlaylist,
                isSheet = true,
                listState = listState
            )
        }
    }
}
