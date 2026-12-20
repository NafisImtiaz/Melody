package com.melody.app.audio

import kotlin.random.Random

/**
 * Index-based plan describing how to reorder an active queue around the currently playing item
 * without interrupting its playback slot.
 *
 * Indices in [insertBeforeIndices] and [insertAfterIndices] refer to the snapshot of the queue
 * taken *before* applying removals.
 */
internal data class ShuffleReorderPlan(
    val removeAfterFrom: Int,
    val removeAfterTo: Int,
    val removeBeforeCount: Int,
    val insertBeforeIndices: List<Int>,
    val insertAfterIndices: List<Int>
)

/**
 * Keeps queue order in sync with logical shuffle mode using stable per-slot tokens so that:
 * - Toggling shuffle ON keeps the currently playing item first and shuffles all remaining items.
 * - Toggling shuffle OFF restores the pre-shuffle order while preserving items added or removed
 *   during shuffle and keeping the currently playing item playing seamlessly.
 * - Duplicate tracks in the queue are tracked independently by slot token.
 */
internal class QueueShuffleCoordinator(
    private val random: Random = Random.Default
) {
    var isShuffleEnabled: Boolean = false
        private set

    private var nextToken: Long = 1L
    private var currentTokens: MutableList<Long> = ArrayList()
    private var preShuffleTokens: List<Long>? = null

    fun snapshotTokens(): List<Long> = currentTokens.toList()

    /**
     * Records a brand-new queue of [count] items starting at [startIndex].
     *
     * @return Source permutation (with [startIndex] placed at index 0) when shuffle is enabled
     * and [count] > 1, or `null` when the original order and [startIndex] should be kept.
     */
    fun onSetItems(count: Int, startIndex: Int): List<Int>? {
        if (count <= 0) {
            onClear()
            return null
        }
        val tokens = MutableList(count) { nextToken++ }
        if (isShuffleEnabled && count > 1) {
            val safeStart = startIndex.coerceIn(0, count - 1)
            preShuffleTokens = tokens.toList()
            val restIndices = (0 until count).filter { it != safeStart }.toMutableList()
            restIndices.shuffle(random)
            val order = ArrayList<Int>(count).apply {
                add(safeStart)
                addAll(restIndices)
            }
            currentTokens = order.mapTo(ArrayList(count)) { tokens[it] }
            return order
        }
        preShuffleTokens = null
        currentTokens = tokens
        return null
    }

    fun onAddItems(index: Int, count: Int) {
        if (count <= 0) return
        val safeIndex = index.coerceIn(0, currentTokens.size)
        val added = List(count) { nextToken++ }
        currentTokens.addAll(safeIndex, added)
        preShuffleTokens = preShuffleTokens?.let { it + added }
    }

    fun onRemoveRange(fromIndex: Int, toIndex: Int) {
        val safeFrom = fromIndex.coerceIn(0, currentTokens.size)
        val safeTo = toIndex.coerceIn(safeFrom, currentTokens.size)
        if (safeFrom == safeTo) return
        val removed = currentTokens.subList(safeFrom, safeTo).toHashSet()
        currentTokens.subList(safeFrom, safeTo).clear()
        preShuffleTokens = preShuffleTokens?.filter { it !in removed }
    }

    fun onMoveItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in currentTokens.indices || toIndex !in currentTokens.indices || fromIndex == toIndex) {
            return
        }
        val token = currentTokens.removeAt(fromIndex)
        currentTokens.add(toIndex, token)
    }

    fun onMoveItems(fromIndex: Int, toIndex: Int, newIndex: Int) {
        val safeFrom = fromIndex.coerceIn(0, currentTokens.size)
        val safeTo = toIndex.coerceIn(safeFrom, currentTokens.size)
        val rangeLen = safeTo - safeFrom
        if (rangeLen <= 0) return
        val safeNew = newIndex.coerceIn(0, currentTokens.size - rangeLen)
        if (safeNew == safeFrom) return
        val moved = currentTokens.subList(safeFrom, safeTo).toList()
        currentTokens.subList(safeFrom, safeTo).clear()
        currentTokens.addAll(safeNew, moved)
    }

    fun onClear() {
        currentTokens.clear()
        preShuffleTokens = null
    }

    fun resyncIfNeeded(actualCount: Int) {
        if (currentTokens.size != actualCount) {
            currentTokens = MutableList(actualCount.coerceAtLeast(0)) { nextToken++ }
            preShuffleTokens = null
        }
    }

    /**
     * Switches logical shuffle state and returns the reorder plan to apply around [currentIndex],
     * or `null` if no timeline changes are required.
     */
    fun onToggleShuffle(
        enable: Boolean,
        currentIndex: Int,
        actualCount: Int
    ): ShuffleReorderPlan? {
        resyncIfNeeded(actualCount)
        if (enable == isShuffleEnabled) return null
        isShuffleEnabled = enable

        if (actualCount <= 1) {
            if (!enable) preShuffleTokens = null
            return null
        }

        val safeCurrent = currentIndex.coerceIn(0, actualCount - 1)
        if (enable) {
            preShuffleTokens = currentTokens.toList()
            val currentToken = currentTokens[safeCurrent]
            val otherIndices = (0 until actualCount).filter { it != safeCurrent }.toMutableList()
            otherIndices.shuffle(random)
            val nextTokens = ArrayList<Long>(actualCount).apply {
                add(currentToken)
                otherIndices.forEach { add(currentTokens[it]) }
            }
            currentTokens = nextTokens
            return ShuffleReorderPlan(
                removeAfterFrom = safeCurrent + 1,
                removeAfterTo = actualCount,
                removeBeforeCount = safeCurrent,
                insertBeforeIndices = emptyList(),
                insertAfterIndices = otherIndices
            )
        }

        val saved = preShuffleTokens
        preShuffleTokens = null
        if (saved == null) return null

        val indexByToken = HashMap<Long, Int>(actualCount)
        currentTokens.forEachIndexed { idx, token -> indexByToken[token] = idx }

        val included = HashSet<Long>(actualCount)
        val restoredTokens = ArrayList<Long>(actualCount)
        for (token in saved) {
            if (token in indexByToken && included.add(token)) {
                restoredTokens.add(token)
            }
        }
        for (token in currentTokens) {
            if (included.add(token)) {
                restoredTokens.add(token)
            }
        }

        if (restoredTokens == currentTokens) return null

        val currentToken = currentTokens[safeCurrent]
        val restoredCurrentPos = restoredTokens.indexOf(currentToken)
        if (restoredCurrentPos < 0) return null

        val beforeIndices = restoredTokens.subList(0, restoredCurrentPos).map { indexByToken.getValue(it) }
        val afterIndices = restoredTokens.subList(restoredCurrentPos + 1, restoredTokens.size)
            .map { indexByToken.getValue(it) }

        currentTokens = restoredTokens
        return ShuffleReorderPlan(
            removeAfterFrom = safeCurrent + 1,
            removeAfterTo = actualCount,
            removeBeforeCount = safeCurrent,
            insertBeforeIndices = beforeIndices,
            insertAfterIndices = afterIndices
        )
    }
}
