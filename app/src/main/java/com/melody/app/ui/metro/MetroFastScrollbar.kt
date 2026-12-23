package com.melody.app.ui.metro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val SCROLLBAR_IDLE_HIDE_DELAY_MS = 1500L
private const val SCROLLBAR_FADE_IN_MS = 140
private const val SCROLLBAR_FADE_OUT_MS = 280
private const val SCROLLBAR_CALLOUT_FADE_OUT_MS = 90
private const val THUMB_EXPAND_MS = 120
private const val TRACK_ALPHA_FACTOR = 0.25f
private val TRACK_THICKNESS_DP = 1.dp
private val THUMB_THICKNESS_IDLE_DP = 3.dp
private val THUMB_THICKNESS_DRAG_DP = 5.dp
private val TOUCH_TARGET_SIZE_DP = 28.dp
private val MIN_THUMB_VERTICAL_DP = 36.dp
private val MIN_THUMB_HORIZONTAL_DP = 44.dp
private val CALLOUT_SIZE_DP = 44.dp
private val CALLOUT_GAP_DP = 12.dp
private val HORIZONTAL_TRACK_INSET_DP = 12.dp

enum class CollectionScrollbarPosition(val key: String, val label: String) {
    RIGHT("right", "right (inside tab)"),
    LEFT("left", "left"),
    BOTTOM("bottom", "bottom");

    companion object {
        fun fromKey(key: String?): CollectionScrollbarPosition =
            entries.firstOrNull { it.key == key }
                ?: entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
                ?: entries.firstOrNull { it.name.equals(key, ignoreCase = true) }
                ?: RIGHT
    }
}

@Stable
sealed interface MetroScrollTarget {
    val canScroll: Boolean
    val isScrollInProgress: Boolean
    val totalItemsCount: Int
    val firstVisibleItemIndex: Int
    fun scrollFraction(): Float
    fun thumbSizeFraction(trackLengthPx: Float, minThumbPx: Float): Float
    fun representativeIndexForFraction(fraction: Float): Int
    suspend fun scrollToFraction(fraction: Float)
}

@Stable
private class MetroListScrollTarget(
    private val state: LazyListState
) : MetroScrollTarget {
    override val canScroll: Boolean
        get() = state.canScrollForward || state.canScrollBackward

    override val isScrollInProgress: Boolean
        get() = state.isScrollInProgress

    override val totalItemsCount: Int
        get() = state.layoutInfo.totalItemsCount

    override val firstVisibleItemIndex: Int
        get() = state.firstVisibleItemIndex

    private fun metrics(): ListScrollMetrics? {
        val info = state.layoutInfo
        val total = info.totalItemsCount
        val visible = info.visibleItemsInfo
        if (total <= 0 || visible.isEmpty()) return null
        val spacing = info.mainAxisItemSpacing.toFloat().coerceAtLeast(0f)
        val avgItemSize = visible.sumOf { it.size }.toFloat() / visible.size.toFloat()
        val avgStride = (avgItemSize + spacing).coerceAtLeast(1f)
        val viewport = (info.viewportEndOffset - info.viewportStartOffset).toFloat().coerceAtLeast(1f)
        val estimatedTotal = (avgStride * total - spacing + info.beforeContentPadding + info.afterContentPadding)
            .coerceAtLeast(viewport)
        val maxScroll = (estimatedTotal - viewport).coerceAtLeast(1f)
        return ListScrollMetrics(
            totalItems = total,
            avgStride = avgStride,
            viewport = viewport,
            estimatedTotal = estimatedTotal,
            maxScroll = maxScroll,
            beforePadding = info.beforeContentPadding.toFloat(),
            afterPadding = info.afterContentPadding.toFloat()
        )
    }

    override fun scrollFraction(): Float {
        if (!canScroll) return 0f
        if (!state.canScrollBackward) return 0f
        if (!state.canScrollForward) return 1f
        val m = metrics() ?: return 0f
        val currentOffset = state.firstVisibleItemIndex * m.avgStride + state.firstVisibleItemScrollOffset
        return (currentOffset / m.maxScroll).coerceIn(0f, 1f)
    }

    override fun thumbSizeFraction(trackLengthPx: Float, minThumbPx: Float): Float {
        val safeTrack = trackLengthPx.coerceAtLeast(1f)
        val minFrac = (minThumbPx / safeTrack).coerceIn(0.05f, 0.45f)
        val m = metrics() ?: return minFrac
        return (m.viewport / m.estimatedTotal).coerceIn(minFrac, 0.45f)
    }

    override fun representativeIndexForFraction(fraction: Float): Int {
        val total = totalItemsCount
        if (total <= 0) return 0
        return (fraction.coerceIn(0f, 1f) * (total - 1)).roundToInt().coerceIn(0, total - 1)
    }

    override suspend fun scrollToFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val m = metrics() ?: return
        if (clamped <= 0.001f) {
            state.scrollToItem(0, 0)
            return
        }
        if (clamped >= 0.999f) {
            state.scrollToItem(
                index = (m.totalItems - 1).coerceAtLeast(0),
                scrollOffset = (m.avgStride + m.afterPadding).roundToInt().coerceAtLeast(10_000)
            )
            return
        }
        val targetPx = clamped * m.maxScroll
        val contentPx = (targetPx - m.beforePadding).coerceAtLeast(0f)
        val targetIndex = (contentPx / m.avgStride).toInt().coerceIn(0, m.totalItems - 1)
        val targetOffset = (contentPx - targetIndex * m.avgStride).roundToInt().coerceAtLeast(0)
        state.scrollToItem(targetIndex, targetOffset)
    }
}

@Stable
private class MetroGridScrollTarget(
    private val state: LazyGridState,
    private val columnsProvider: () -> Int
) : MetroScrollTarget {
    override val canScroll: Boolean
        get() = state.canScrollForward || state.canScrollBackward

    override val isScrollInProgress: Boolean
        get() = state.isScrollInProgress

    override val totalItemsCount: Int
        get() = state.layoutInfo.totalItemsCount

    override val firstVisibleItemIndex: Int
        get() = state.firstVisibleItemIndex

    private fun metrics(): GridScrollMetrics? {
        val info = state.layoutInfo
        val total = info.totalItemsCount
        val visible = info.visibleItemsInfo
        if (total <= 0 || visible.isEmpty()) return null
        val inferredCols = (visible.maxOfOrNull { it.column } ?: 0) + 1
        val columns = columnsProvider().coerceAtLeast(inferredCols).coerceAtLeast(1)
        val totalRows = (total + columns - 1) / columns
        val spacing = info.mainAxisItemSpacing.toFloat().coerceAtLeast(0f)
        val avgRowHeight = visible.sumOf { it.size.height }.toFloat() / visible.size.toFloat()
        val avgRowStride = (avgRowHeight + spacing).coerceAtLeast(1f)
        val viewport = (info.viewportEndOffset - info.viewportStartOffset).toFloat().coerceAtLeast(1f)
        val estimatedTotal = (avgRowStride * totalRows - spacing + info.beforeContentPadding + info.afterContentPadding)
            .coerceAtLeast(viewport)
        val maxScroll = (estimatedTotal - viewport).coerceAtLeast(1f)
        return GridScrollMetrics(
            totalItems = total,
            columns = columns,
            totalRows = totalRows,
            avgRowStride = avgRowStride,
            viewport = viewport,
            estimatedTotal = estimatedTotal,
            maxScroll = maxScroll,
            beforePadding = info.beforeContentPadding.toFloat(),
            afterPadding = info.afterContentPadding.toFloat()
        )
    }

    override fun scrollFraction(): Float {
        if (!canScroll) return 0f
        if (!state.canScrollBackward) return 0f
        if (!state.canScrollForward) return 1f
        val m = metrics() ?: return 0f
        val firstRow = state.firstVisibleItemIndex / m.columns
        val currentOffset = firstRow * m.avgRowStride + state.firstVisibleItemScrollOffset
        return (currentOffset / m.maxScroll).coerceIn(0f, 1f)
    }

    override fun thumbSizeFraction(trackLengthPx: Float, minThumbPx: Float): Float {
        val safeTrack = trackLengthPx.coerceAtLeast(1f)
        val minFrac = (minThumbPx / safeTrack).coerceIn(0.05f, 0.45f)
        val m = metrics() ?: return minFrac
        return (m.viewport / m.estimatedTotal).coerceIn(minFrac, 0.45f)
    }

    override fun representativeIndexForFraction(fraction: Float): Int {
        val total = totalItemsCount
        if (total <= 0) return 0
        return (fraction.coerceIn(0f, 1f) * (total - 1)).roundToInt().coerceIn(0, total - 1)
    }

    override suspend fun scrollToFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val m = metrics() ?: return
        if (clamped <= 0.001f) {
            state.scrollToItem(0, 0)
            return
        }
        if (clamped >= 0.999f) {
            val lastRowStart = ((m.totalRows - 1) * m.columns).coerceIn(0, m.totalItems - 1)
            state.scrollToItem(
                index = lastRowStart,
                scrollOffset = (m.avgRowStride + m.afterPadding).roundToInt().coerceAtLeast(10_000)
            )
            return
        }
        val targetPx = clamped * m.maxScroll
        val contentPx = (targetPx - m.beforePadding).coerceAtLeast(0f)
        val targetRow = (contentPx / m.avgRowStride).toInt().coerceIn(0, (m.totalRows - 1).coerceAtLeast(0))
        val targetOffset = (contentPx - targetRow * m.avgRowStride).roundToInt().coerceAtLeast(0)
        val targetItem = (targetRow * m.columns).coerceIn(0, m.totalItems - 1)
        state.scrollToItem(targetItem, targetOffset)
    }
}

private data class ListScrollMetrics(
    val totalItems: Int,
    val avgStride: Float,
    val viewport: Float,
    val estimatedTotal: Float,
    val maxScroll: Float,
    val beforePadding: Float,
    val afterPadding: Float
)

private data class GridScrollMetrics(
    val totalItems: Int,
    val columns: Int,
    val totalRows: Int,
    val avgRowStride: Float,
    val viewport: Float,
    val estimatedTotal: Float,
    val maxScroll: Float,
    val beforePadding: Float,
    val afterPadding: Float
)

@Composable
fun rememberMetroScrollTarget(state: LazyListState): MetroScrollTarget =
    remember(state) { MetroListScrollTarget(state) }

@Composable
fun rememberMetroScrollTarget(
    state: LazyGridState,
    columns: Int
): MetroScrollTarget {
    val currentColumns by rememberUpdatedState(columns)
    return remember(state) { MetroGridScrollTarget(state) { currentColumns } }
}

/**
 * Sharp 0dp auto-hiding Metro fast-scrollbar supporting:
 * - [CollectionScrollbarPosition.RIGHT]: docked inside the active tab's right edge (left of the 32dp peek).
 * - [CollectionScrollbarPosition.LEFT]: docked along the left edge of the active tab.
 * - [CollectionScrollbarPosition.BOTTOM]: pinned full-width horizontal scrubber above the mini-player / AppBar.
 *
 * Only grabbable while visible so idle taps and HorizontalPager swipes pass through untouched.
 */
@Composable
fun MetroFastScrollbar(
    scrollTarget: MetroScrollTarget,
    position: CollectionScrollbarPosition,
    labelForIndex: (Int) -> String,
    modifier: Modifier = Modifier,
    bottomInsetPx: () -> Int = { 0 }
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val hapticsEnabled = LocalMetroHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val currentTarget by rememberUpdatedState(scrollTarget)
    val currentLabelForIndex by rememberUpdatedState(labelForIndex)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var activeLabel by remember { mutableStateOf("") }
    var lastHapticLabel by remember { mutableStateOf<String?>(null) }
    var dragScrollJob by remember { mutableStateOf<Job?>(null) }

    val visibilityAlpha = remember { Animatable(0f) }
    val dragProgress = remember { Animatable(0f) }

    val canScroll by remember { derivedStateOf { currentTarget.canScroll } }

    LaunchedEffect(scrollTarget) {
        dragScrollJob?.cancel()
        dragScrollJob = null
        isDragging = false
        lastHapticLabel = null
        activeLabel = ""
        dragProgress.snapTo(0f)
        visibilityAlpha.snapTo(0f)
    }

    LaunchedEffect(scrollTarget, animationsActive) {
        snapshotFlow {
            Triple(currentTarget.canScroll, currentTarget.isScrollInProgress, isDragging)
        }
            .distinctUntilChanged()
            .collectLatest { (scrollable, scrolling, dragging) ->
                if (!scrollable) {
                    isDragging = false
                    lastHapticLabel = null
                    visibilityAlpha.snapTo(0f)
                    return@collectLatest
                }
                if (scrolling || dragging) {
                    val fadeInMs = if (animationsActive) motionConfig.scaleDuration(SCROLLBAR_FADE_IN_MS) else 0
                    if (fadeInMs > 0) {
                        visibilityAlpha.animateTo(1f, tween(fadeInMs, easing = MetroEaseOut))
                    } else {
                        visibilityAlpha.snapTo(1f)
                    }
                } else {
                    delay(SCROLLBAR_IDLE_HIDE_DELAY_MS)
                    val fadeOutMs = if (animationsActive) motionConfig.scaleDuration(SCROLLBAR_FADE_OUT_MS) else 0
                    if (fadeOutMs > 0) {
                        visibilityAlpha.animateTo(0f, tween(fadeOutMs, easing = MetroEaseIn))
                    } else {
                        visibilityAlpha.snapTo(0f)
                    }
                }
            }
    }

    LaunchedEffect(isDragging, animationsActive) {
        val target = if (isDragging) 1f else 0f
        val ms = if (animationsActive) {
            motionConfig.scaleDuration(if (isDragging) THUMB_EXPAND_MS else SCROLLBAR_CALLOUT_FADE_OUT_MS)
        } else {
            0
        }
        if (ms > 0) {
            dragProgress.animateTo(
                targetValue = target,
                animationSpec = tween(
                    durationMillis = ms,
                    easing = if (isDragging) MetroEaseOut else MetroEaseIn
                )
            )
        } else {
            dragProgress.snapTo(target)
        }
    }

    val isInteractive = canScroll && (isDragging || visibilityAlpha.value > 0.05f)
    if (!canScroll && visibilityAlpha.value <= 0.001f) {
        return
    }

    fun updateDragFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        dragFraction = clamped
        val repIndex = currentTarget.representativeIndexForFraction(clamped)
        val nextLabel = currentLabelForIndex(repIndex)
        activeLabel = nextLabel
        if (nextLabel.isNotBlank() && nextLabel != lastHapticLabel) {
            lastHapticLabel = nextLabel
            if (currentHapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
        dragScrollJob?.cancel()
        dragScrollJob = scope.launch {
            currentTarget.scrollToFraction(clamped)
        }
    }

    val isHorizontal = position == CollectionScrollbarPosition.BOTTOM

    if (isHorizontal) {
        val insetPx = with(density) { HORIZONTAL_TRACK_INSET_DP.toPx() }
        val minThumbPx = with(density) { MIN_THUMB_HORIZONTAL_DP.toPx() }
        val calloutGapPx = with(density) { CALLOUT_GAP_DP.toPx() }

        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .offset { IntOffset(0, -bottomInsetPx()) }
                .height(TOUCH_TARGET_SIZE_DP)
                .graphicsLayer { alpha = visibilityAlpha.value }
        ) {
            val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val usableTrackPx = (widthPx - insetPx * 2f).coerceAtLeast(1f)
            val thumbFrac = scrollTarget.thumbSizeFraction(usableTrackPx, minThumbPx)
            val thumbWidthPx = (usableTrackPx * thumbFrac).coerceIn(minThumbPx.coerceAtMost(usableTrackPx), usableTrackPx)
            val maxThumbOffsetPx = (usableTrackPx - thumbWidthPx).coerceAtLeast(0f)
            val displayFraction = if (isDragging) dragFraction else scrollTarget.scrollFraction()
            val thumbOffsetPx = displayFraction * maxThumbOffsetPx
            val trackThicknessPx = with(density) { TRACK_THICKNESS_DP.toPx() }
            val idleThumbPx = with(density) { THUMB_THICKNESS_IDLE_DP.toPx() }
            val dragThumbPx = with(density) { THUMB_THICKNESS_DRAG_DP.toPx() }
            val thumbThicknessPx = idleThumbPx + (dragThumbPx - idleThumbPx) * dragProgress.value
            val calloutSizePx = with(density) { CALLOUT_SIZE_DP.toPx() }

            val hitModifier = if (isInteractive) {
                Modifier.pointerInput(scrollTarget, usableTrackPx, insetPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        try {
                            isDragging = true
                            lastHapticLabel = null
                            val startFrac = ((down.position.x - insetPx) / usableTrackPx).coerceIn(0f, 1f)
                            updateDragFraction(startFrac)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                if (change == null || !change.pressed) break
                                change.consume()
                                val f = ((change.position.x - insetPx) / usableTrackPx).coerceIn(0f, 1f)
                                updateDragFraction(f)
                            }
                        } finally {
                            isDragging = false
                            lastHapticLabel = null
                        }
                    }
                }
            } else {
                Modifier
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(hitModifier)
            ) {
                // Hairline track
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(horizontal = HORIZONTAL_TRACK_INSET_DP)
                        .fillMaxWidth()
                        .height(TRACK_THICKNESS_DP)
                        .background(colors.onBackgroundMuted.copy(alpha = TRACK_ALPHA_FACTOR), RectangleShape)
                )

                // Sharp rectangular thumb
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset {
                            IntOffset(
                                x = (insetPx + thumbOffsetPx).roundToInt(),
                                y = 0
                            )
                        }
                        .width(with(density) { thumbWidthPx.toDp() })
                        .height(with(density) { thumbThicknessPx.coerceAtLeast(trackThicknessPx).toDp() })
                        .background(
                            if (isDragging) colors.accent else colors.onBackgroundMuted,
                            RectangleShape
                        )
                )

                // Floating Metro accent callout above the thumb while dragging
                if (dragProgress.value > 0.001f && activeLabel.isNotBlank()) {
                    val thumbCenterX = insetPx + thumbOffsetPx + thumbWidthPx * 0.5f
                    val calloutX = (thumbCenterX - calloutSizePx * 0.5f)
                        .coerceIn(insetPx, (widthPx - insetPx - calloutSizePx).coerceAtLeast(insetPx))
                    val calloutY = -(calloutSizePx + calloutGapPx)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset { IntOffset(calloutX.roundToInt(), calloutY.roundToInt()) }
                            .wrapContentWidth(unbounded = true, align = Alignment.Start)
                            .wrapContentHeight(unbounded = true, align = Alignment.Top)
                            .graphicsLayer { alpha = dragProgress.value }
                            .defaultMinSize(minWidth = CALLOUT_SIZE_DP, minHeight = CALLOUT_SIZE_DP)
                            .background(colors.accent, RectangleShape)
                            .padding(horizontal = 10.dp)
                    ) {
                        Text(
                            text = activeLabel,
                            style = if (activeLabel.length <= 2) {
                                MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Normal)
                            } else {
                                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            },
                            color = colors.onAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        }
    } else {
        val isRight = position == CollectionScrollbarPosition.RIGHT
        val minThumbPx = with(density) { MIN_THUMB_VERTICAL_DP.toPx() }
        val calloutSizePx = with(density) { CALLOUT_SIZE_DP.toPx() }
        val calloutGapPx = with(density) { CALLOUT_GAP_DP.toPx() }
        val trackCenterFromEdgePx = with(density) { 4.5.dp.toPx() }

        BoxWithConstraints(
            modifier = modifier
                .fillMaxHeight()
                .width(TOUCH_TARGET_SIZE_DP)
                .graphicsLayer { alpha = visibilityAlpha.value }
        ) {
            val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val thumbFrac = scrollTarget.thumbSizeFraction(heightPx, minThumbPx)
            val thumbHeightPx = (heightPx * thumbFrac).coerceIn(minThumbPx.coerceAtMost(heightPx), heightPx)
            val maxThumbOffsetPx = (heightPx - thumbHeightPx).coerceAtLeast(0f)
            val displayFraction = if (isDragging) dragFraction else scrollTarget.scrollFraction()
            val thumbOffsetPx = displayFraction * maxThumbOffsetPx
            val trackThicknessPx = with(density) { TRACK_THICKNESS_DP.toPx() }
            val idleThumbPx = with(density) { THUMB_THICKNESS_IDLE_DP.toPx() }
            val dragThumbPx = with(density) { THUMB_THICKNESS_DRAG_DP.toPx() }
            val thumbThicknessPx = idleThumbPx + (dragThumbPx - idleThumbPx) * dragProgress.value
            val thumbEdgeOffsetPx = (trackCenterFromEdgePx - thumbThicknessPx * 0.5f).coerceAtLeast(0f)
            val trackEdgeOffsetPx = (trackCenterFromEdgePx - trackThicknessPx * 0.5f).coerceAtLeast(0f)

            val hitModifier = if (isInteractive) {
                Modifier.pointerInput(scrollTarget, heightPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        try {
                            isDragging = true
                            lastHapticLabel = null
                            val startFrac = (down.position.y / heightPx).coerceIn(0f, 1f)
                            updateDragFraction(startFrac)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                if (change == null || !change.pressed) break
                                change.consume()
                                val f = (change.position.y / heightPx).coerceIn(0f, 1f)
                                updateDragFraction(f)
                            }
                        } finally {
                            isDragging = false
                            lastHapticLabel = null
                        }
                    }
                }
            } else {
                Modifier
            }

            val edgeAlign = if (isRight) Alignment.TopEnd else Alignment.TopStart
            val signedTrackX = if (isRight) -trackEdgeOffsetPx else trackEdgeOffsetPx
            val signedThumbX = if (isRight) -thumbEdgeOffsetPx else thumbEdgeOffsetPx

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(hitModifier)
            ) {
                // Hairline track
                Box(
                    modifier = Modifier
                        .align(edgeAlign)
                        .offset { IntOffset(signedTrackX.roundToInt(), 0) }
                        .width(TRACK_THICKNESS_DP)
                        .fillMaxHeight()
                        .background(colors.onBackgroundMuted.copy(alpha = TRACK_ALPHA_FACTOR), RectangleShape)
                )

                // Sharp rectangular thumb (expands symmetrically over track centerline)
                Box(
                    modifier = Modifier
                        .align(edgeAlign)
                        .offset {
                            IntOffset(
                                x = signedThumbX.roundToInt(),
                                y = thumbOffsetPx.roundToInt()
                            )
                        }
                        .width(with(density) { thumbThicknessPx.coerceAtLeast(trackThicknessPx).toDp() })
                        .height(with(density) { thumbHeightPx.toDp() })
                        .background(
                            if (isDragging) colors.accent else colors.onBackgroundMuted,
                            RectangleShape
                        )
                )

                // Floating Metro accent callout beside the thumb while dragging
                if (dragProgress.value > 0.001f && activeLabel.isNotBlank()) {
                    val thumbCenterY = thumbOffsetPx + thumbHeightPx * 0.5f
                    val calloutY = (thumbCenterY - calloutSizePx * 0.5f)
                        .coerceIn(0f, (heightPx - calloutSizePx).coerceAtLeast(0f))
                    val calloutOffsetX = if (isRight) {
                        -(trackCenterFromEdgePx + dragThumbPx * 0.5f + calloutGapPx)
                    } else {
                        trackCenterFromEdgePx + dragThumbPx * 0.5f + calloutGapPx
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(if (isRight) Alignment.TopEnd else Alignment.TopStart)
                            .offset { IntOffset(calloutOffsetX.roundToInt(), calloutY.roundToInt()) }
                            .wrapContentWidth(unbounded = true, align = if (isRight) Alignment.End else Alignment.Start)
                            .graphicsLayer { alpha = dragProgress.value }
                            .defaultMinSize(minWidth = CALLOUT_SIZE_DP, minHeight = CALLOUT_SIZE_DP)
                            .background(colors.accent, RectangleShape)
                            .padding(horizontal = 10.dp)
                    ) {
                        Text(
                            text = activeLabel,
                            style = if (activeLabel.length <= 2) {
                                MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Normal)
                            } else {
                                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            },
                            color = colors.onAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        }
    }
}
