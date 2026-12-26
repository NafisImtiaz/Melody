package com.melody.app.ui.metro

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

internal const val TURNSTILE_ITEM_EXIT_MS = 180f
internal const val TURNSTILE_ITEM_STAGGER_MS = 30f
internal const val TURNSTILE_ITEM_MAX_STAGGER_MS = 240f
internal const val TURNSTILE_ITEM_TAPPED_DELAY_MS = 80f

private const val TURNSTILE_ITEM_TAP_RECENCY_MS = 450L
private const val TURNSTILE_ITEM_EXIT_ANGLE_DEG = -58f
private const val TURNSTILE_ITEM_CAMERA_DISTANCE = 8.0f
private const val TURNSTILE_ITEM_ROW_BUCKET_PX = 16f
private const val TURNSTILE_ITEM_TRAVERSE_KEY = "com.melody.app.ui.metro.TurnstileItemNode"

internal class TurnstileItemExitPlan(
    val itemStartMs: Map<Int, Float>,
    val itemDurationMs: Float,
    val totalDurationMs: Float,
    val progress: () -> Float
)

@Stable
internal class TurnstileItemCoordinator {
    private val nodes = LinkedHashMap<Int, TurnstileItemModifierNode>()
    private var nextItemId = 1
    private var lastTappedItemId = -1
    private var lastTapUptimeMs = 0L

    var activeExitPlan by mutableStateOf<TurnstileItemExitPlan?>(null)
        private set

    fun allocateId(): Int = nextItemId++

    fun register(node: TurnstileItemModifierNode) {
        if (node.itemId > 0) {
            nodes[node.itemId] = node
        }
    }

    fun unregister(node: TurnstileItemModifierNode) {
        if (node.itemId > 0) {
            nodes.remove(node.itemId)
            if (lastTappedItemId == node.itemId) {
                lastTappedItemId = -1
                lastTapUptimeMs = 0L
            }
        }
    }

    fun recordTap(itemId: Int) {
        if (itemId <= 0) return
        lastTappedItemId = itemId
        lastTapUptimeMs = SystemClock.uptimeMillis()
    }

    fun clearTap() {
        lastTappedItemId = -1
        lastTapUptimeMs = 0L
    }

    fun clearExit() {
        activeExitPlan = null
        clearTap()
    }

    fun prepareForwardExit(
        containerBounds: Rect,
        progressProvider: () -> Float,
        motionConfig: MetroMotionConfig
    ): TurnstileItemExitPlan? {
        val tappedId = lastTappedItemId
        val tapAgeMs = SystemClock.uptimeMillis() - lastTapUptimeMs
        clearTap()

        if (tappedId <= 0 || tapAgeMs < 0L || tapAgeMs > TURNSTILE_ITEM_TAP_RECENCY_MS) {
            return null
        }

        val itemDurationMs = motionConfig
            .scaleDuration(TURNSTILE_ITEM_EXIT_MS.roundToInt(), isPage = true)
            .toFloat()
        if (itemDurationMs <= 0f) {
            return null
        }

        val hasViewport = !containerBounds.isEmpty && containerBounds.width > 1f && containerBounds.height > 1f
        val visible = ArrayList<VisibleNode>(nodes.size)
        var tappedVisible = false

        for (node in nodes.values) {
            val bounds = node.currentBoundsInRoot() ?: continue
            if (bounds.width <= 1f || bounds.height <= 1f) continue
            if (hasViewport) {
                val intersects = bounds.right > containerBounds.left + 2f &&
                    bounds.left < containerBounds.right - 2f &&
                    bounds.bottom > containerBounds.top + 2f &&
                    bounds.top < containerBounds.bottom - 2f
                if (!intersects) continue
            }
            if (node.itemId == tappedId) {
                tappedVisible = true
            }
            visible.add(VisibleNode(node.itemId, bounds))
        }

        if (!tappedVisible) {
            val tappedNode = nodes[tappedId]
            val tappedBounds = tappedNode?.currentBoundsInRoot()
            if (tappedBounds == null || tappedBounds.width <= 1f || tappedBounds.height <= 1f) {
                return null
            }
            visible.add(VisibleNode(tappedId, tappedBounds))
        }

        val others = visible
            .filter { it.id != tappedId }
            .sortedWith(
                compareBy<VisibleNode>(
                    { (it.bounds.top / TURNSTILE_ITEM_ROW_BUCKET_PX).roundToInt() },
                    { it.bounds.left },
                    { it.bounds.top }
                )
            )

        val scale = itemDurationMs / TURNSTILE_ITEM_EXIT_MS
        val staggerMs = TURNSTILE_ITEM_STAGGER_MS * scale
        val maxStaggerMs = TURNSTILE_ITEM_MAX_STAGGER_MS * scale
        val tappedDelayMs = TURNSTILE_ITEM_TAPPED_DELAY_MS * scale

        val startMsMap = HashMap<Int, Float>(visible.size * 2)
        val tappedStartMs = when (others.size) {
            0 -> 0f
            1 -> {
                startMsMap[others[0].id] = 0f
                tappedDelayMs
            }
            else -> {
                val rawSpan = (others.size - 1) * staggerMs
                if (rawSpan <= maxStaggerMs) {
                    others.forEachIndexed { idx, entry ->
                        startMsMap[entry.id] = idx * staggerMs
                    }
                    rawSpan + tappedDelayMs
                } else {
                    val denom = (others.size - 1).toFloat()
                    others.forEachIndexed { idx, entry ->
                        startMsMap[entry.id] = (idx.toFloat() / denom) * maxStaggerMs
                    }
                    maxStaggerMs + tappedDelayMs
                }
            }
        }
        startMsMap[tappedId] = tappedStartMs

        val totalDurationMs = tappedStartMs + itemDurationMs
        val plan = TurnstileItemExitPlan(
            itemStartMs = startMsMap,
            itemDurationMs = itemDurationMs,
            totalDurationMs = totalDurationMs,
            progress = progressProvider
        )
        activeExitPlan = plan
        return plan
    }

    private data class VisibleNode(
        val id: Int,
        val bounds: Rect
    )
}

internal val LocalTurnstileItemCoordinator = staticCompositionLocalOf<TurnstileItemCoordinator?> { null }

/**
 * Marks a visible UI element (header, title, tile, row, artwork, button) to participate in
 * Windows Phone-style per-element Turnstile forward exit:
 * - All other visible elements rotate out top-to-bottom, left-to-right (180ms each, 30ms stagger capped at 240ms).
 * - The tapped element starts 80ms after the last other element and disappears last.
 * - Nested [metroTurnstileItem] modifiers automatically defer to the outermost ancestor so elements never rotate twice.
 * - Animation values are read strictly inside the draw/layer phase (zero per-frame recompositions).
 */
fun Modifier.metroTurnstileItem(enabled: Boolean = true): Modifier =
    if (!enabled) this else this then TurnstileItemElement

private object TurnstileItemElement : ModifierNodeElement<TurnstileItemModifierNode>() {
    override fun create(): TurnstileItemModifierNode = TurnstileItemModifierNode()
    override fun update(node: TurnstileItemModifierNode) = Unit
    override fun InspectorInfo.inspectableProperties() {
        name = "metroTurnstileItem"
    }
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = System.identityHashCode(this)
}

internal class TurnstileItemModifierNode :
    Modifier.Node(),
    LayoutModifierNode,
    LayoutAwareModifierNode,
    PointerInputModifierNode,
    CompositionLocalConsumerModifierNode,
    TraversableNode {

    override val traverseKey: Any = TURNSTILE_ITEM_TRAVERSE_KEY

    internal var itemId: Int = -1
        private set
    private var isNested: Boolean = false
    private var coordinator: TurnstileItemCoordinator? = null
    private var lastCoordinates: LayoutCoordinates? = null

    private var downPointerId: PointerId = PointerId(-1L)
    private var downPosition: Offset = Offset.Unspecified
    private var movedBeyondSlop: Boolean = false

    override fun onAttach() {
        coordinator = currentValueOf(LocalTurnstileItemCoordinator)
        val ancestor = findNearestAncestor(TURNSTILE_ITEM_TRAVERSE_KEY) as? TurnstileItemModifierNode
        isNested = ancestor != null
        if (!isNested) {
            val coord = coordinator
            if (coord != null) {
                itemId = coord.allocateId()
                coord.register(this)
            }
        } else {
            itemId = -1
        }
    }

    override fun onDetach() {
        if (!isNested) {
            coordinator?.unregister(this)
        }
        itemId = -1
        isNested = false
        coordinator = null
        lastCoordinates = null
        resetPointerTracking()
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        lastCoordinates = coordinates
    }

    fun currentBoundsInRoot(): Rect? {
        val coords = lastCoordinates ?: return null
        return if (coords.isAttached) coords.boundsInRoot() else null
    }

    private fun resolveRootNode(): TurnstileItemModifierNode {
        var current: TurnstileItemModifierNode = this
        while (current.isNested) {
            val parent = current.findNearestAncestor(TURNSTILE_ITEM_TRAVERSE_KEY) as? TurnstileItemModifierNode
                ?: break
            current = parent
        }
        return current
    }

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize
    ) {
        if (pass != PointerEventPass.Initial) return
        val changes = pointerEvent.changes
        if (changes.isEmpty()) return

        when (pointerEvent.type) {
            PointerEventType.Press -> {
                val first = changes.first()
                if (!first.isConsumed) {
                    downPointerId = first.id
                    downPosition = first.position
                    movedBeyondSlop = false
                }
            }
            PointerEventType.Move -> {
                if (downPosition != Offset.Unspecified && !movedBeyondSlop) {
                    val match = changes.firstOrNull { it.id == downPointerId }
                    if (match != null) {
                        val slop = currentValueOf(LocalViewConfiguration).touchSlop
                        if ((match.position - downPosition).getDistance() > slop) {
                            movedBeyondSlop = true
                        }
                    }
                }
            }
            PointerEventType.Release -> {
                val match = changes.firstOrNull { it.id == downPointerId }
                if (match != null && !movedBeyondSlop && !match.isConsumed) {
                    val root = resolveRootNode()
                    if (root.itemId > 0) {
                        root.coordinator?.recordTap(root.itemId)
                    }
                }
                resetPointerTracking()
            }
            else -> Unit
        }
    }

    override fun onCancelPointerInput() {
        resetPointerTracking()
    }

    private fun resetPointerTracking() {
        downPointerId = PointerId(-1L)
        downPosition = Offset.Unspecified
        movedBeyondSlop = false
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        if (isNested) {
            return layout(placeable.width, placeable.height) {
                placeable.place(0, 0)
            }
        }
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val plan = coordinator?.activeExitPlan ?: return@placeWithLayer
                val startMs = plan.itemStartMs[itemId]
                if (startMs == null) {
                    alpha = 0f
                    return@placeWithLayer
                }
                val elapsedMs = plan.progress() * plan.totalDurationMs
                val endMs = startMs + plan.itemDurationMs
                if (elapsedMs >= endMs) {
                    alpha = 0f
                } else if (elapsedMs > startMs) {
                    val raw = ((elapsedMs - startMs) / plan.itemDurationMs).coerceIn(0f, 1f)
                    val p = TurnstileAccelerateEasing.transform(raw)
                    cameraDistance = TURNSTILE_ITEM_CAMERA_DISTANCE * density
                    transformOrigin = TransformOrigin(-0.1f, 0.5f)
                    rotationY = TURNSTILE_ITEM_EXIT_ANGLE_DEG * p
                    alpha = 1f
                } else {
                    rotationY = 0f
                    alpha = 1f
                }
            }
        }
    }
}
