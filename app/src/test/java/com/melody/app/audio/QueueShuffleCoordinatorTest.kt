package com.melody.app.audio

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.random.Random

class QueueShuffleCoordinatorTest {

    private fun applyPlan(queue: MutableList<String>, plan: ShuffleReorderPlan): MutableList<String> {
        val snapshot = queue.toList()
        val beforeItems = plan.insertBeforeIndices.map { snapshot[it] }
        val afterItems = plan.insertAfterIndices.map { snapshot[it] }
        if (plan.removeAfterFrom < plan.removeAfterTo) {
            queue.subList(plan.removeAfterFrom, plan.removeAfterTo).clear()
        }
        if (plan.removeBeforeCount > 0) {
            queue.subList(0, plan.removeBeforeCount).clear()
        }
        if (beforeItems.isNotEmpty()) {
            queue.addAll(0, beforeItems)
        }
        if (afterItems.isNotEmpty()) {
            queue.addAll(beforeItems.size + 1, afterItems)
        }
        return queue
    }

    @Test
    fun enableShuffle_keepsCurrentTrackFirst_andShufflesRemaining() {
        val coordinator = QueueShuffleCoordinator(random = Random(42))
        val queue = mutableListOf("A", "B", "C", "D", "E")
        coordinator.onSetItems(queue.size, 2)

        val plan = coordinator.onToggleShuffle(enable = true, currentIndex = 2, actualCount = queue.size)
        assertThat(plan).isNotNull()
        applyPlan(queue, plan!!)

        assertThat(coordinator.isShuffleEnabled).isTrue()
        assertThat(queue.first()).isEqualTo("C")
        assertThat(queue).containsExactly("A", "B", "C", "D", "E")
        assertThat(queue).isNotEqualTo(listOf("C", "A", "B", "D", "E"))
    }

    @Test
    fun disableShuffle_restoresOriginalOrder_aroundNewCurrentTrack() {
        val coordinator = QueueShuffleCoordinator(random = Random(7))
        val queue = mutableListOf("A", "B", "C", "D", "E")
        coordinator.onSetItems(queue.size, 1)

        val shufflePlan = coordinator.onToggleShuffle(enable = true, currentIndex = 1, actualCount = queue.size)!!
        applyPlan(queue, shufflePlan)

        // Simulate user skipping to "D" in the shuffled queue.
        val currentIdxAfterSkip = queue.indexOf("D")
        val unshufflePlan = coordinator.onToggleShuffle(
            enable = false,
            currentIndex = currentIdxAfterSkip,
            actualCount = queue.size
        )!!
        applyPlan(queue, unshufflePlan)

        assertThat(coordinator.isShuffleEnabled).isFalse()
        assertThat(queue).containsExactly("A", "B", "C", "D", "E").inOrder()
        // Current track stays at index 3 ("D") without being removed during plan application.
        assertThat(unshufflePlan.insertBeforeIndices.size).isEqualTo(3)
    }

    @Test
    fun disableShuffle_preservesAddedAndRemovedItems() {
        val coordinator = QueueShuffleCoordinator(random = Random(13))
        val queue = mutableListOf("A", "B", "C", "D")
        coordinator.onSetItems(queue.size, 0)

        val shufflePlan = coordinator.onToggleShuffle(enable = true, currentIndex = 0, actualCount = queue.size)!!
        applyPlan(queue, shufflePlan)

        // Remove "B" and add "E" right after current track while shuffled.
        val bIdx = queue.indexOf("B")
        coordinator.onRemoveRange(bIdx, bIdx + 1)
        queue.removeAt(bIdx)

        coordinator.onAddItems(1, 1)
        queue.add(1, "E")

        val unshufflePlan = coordinator.onToggleShuffle(
            enable = false,
            currentIndex = 0,
            actualCount = queue.size
        )!!
        applyPlan(queue, unshufflePlan)

        assertThat(queue).containsExactly("A", "C", "D", "E").inOrder()
    }

    @Test
    fun setItemsWhileShuffleEnabled_putsStartTrackFirstAndShufflesOthers() {
        val coordinator = QueueShuffleCoordinator(random = Random(99))
        coordinator.onSetItems(1, 0)
        coordinator.onToggleShuffle(enable = true, currentIndex = 0, actualCount = 1)

        val input = listOf("T0", "T1", "T2", "T3", "T4", "T5")
        val order = coordinator.onSetItems(input.size, 3)
        assertThat(order).isNotNull()

        val shuffled = order!!.map { input[it] }.toMutableList()
        assertThat(shuffled.first()).isEqualTo("T3")
        assertThat(shuffled).containsExactlyElementsIn(input)

        val unshufflePlan = coordinator.onToggleShuffle(enable = false, currentIndex = 0, actualCount = shuffled.size)!!
        applyPlan(shuffled, unshufflePlan)
        assertThat(shuffled).containsExactlyElementsIn(input).inOrder()
    }

    @Test
    fun duplicateTracks_areTrackedIndependentlyAcrossShuffleAndUnshuffle() {
        val coordinator = QueueShuffleCoordinator(random = Random(5))
        val queue = mutableListOf("A", "X", "B", "X", "C")
        coordinator.onSetItems(queue.size, 1)

        val shufflePlan = coordinator.onToggleShuffle(enable = true, currentIndex = 1, actualCount = queue.size)!!
        applyPlan(queue, shufflePlan)
        assertThat(queue.first()).isEqualTo("X")
        assertThat(queue.count { it == "X" }).isEqualTo(2)

        val unshufflePlan = coordinator.onToggleShuffle(enable = false, currentIndex = 0, actualCount = queue.size)!!
        applyPlan(queue, unshufflePlan)
        assertThat(queue).containsExactly("A", "X", "B", "X", "C").inOrder()
    }

    @Test
    fun moveItemWhileShuffled_keepsSlotTokensAligned() {
        val coordinator = QueueShuffleCoordinator(random = Random(11))
        val queue = mutableListOf("A", "B", "C", "D")
        coordinator.onSetItems(queue.size, 0)

        val shufflePlan = coordinator.onToggleShuffle(enable = true, currentIndex = 0, actualCount = queue.size)!!
        applyPlan(queue, shufflePlan)

        val moved = queue.removeAt(1)
        queue.add(3, moved)
        coordinator.onMoveItem(1, 3)

        val unshufflePlan = coordinator.onToggleShuffle(enable = false, currentIndex = 0, actualCount = queue.size)
        if (unshufflePlan != null) {
            applyPlan(queue, unshufflePlan)
        }
        assertThat(queue).containsExactly("A", "B", "C", "D").inOrder()
    }
}
