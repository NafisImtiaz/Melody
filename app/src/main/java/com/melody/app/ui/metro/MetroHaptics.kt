package com.melody.app.ui.metro

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Centralized Windows Phone / Metro tactile feedback controller backed by native
 * Android [HapticFeedbackConstants] and strictly gated by [LocalMetroHapticsEnabled].
 */
@Stable
class MetroHapticsController(
    private val view: View,
    private val isEnabled: () -> Boolean
) {
    private fun perform(constant: Int) {
        if (!isEnabled()) return
        view.performHapticFeedback(constant)
    }

    /** Soft micro-tick for slider steps, seekbar scrubbing, and tab snaps. */
    fun tick() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        perform(code)
    }

    /** Firmer detent tick when snapping onto a neutral center/default value (0 dB, Center, 1.0x). */
    fun detent() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.SEGMENT_TICK
        } else {
            HapticFeedbackConstants.CONTEXT_CLICK
        }
        perform(code)
    }

    /** Subtle boundary bump when reaching slider min/max endpoints. */
    fun edge() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.GESTURE_END
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        perform(code)
    }

    /** Distinct on/off click for WP8 toggle switches and stateful controls (shuffle, repeat, favourite). */
    fun toggle(checked: Boolean) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (checked) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        perform(code)
    }

    /** Crisp light tap for transport skip, app bar circular buttons, and list actions. */
    fun tap() {
        perform(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    /** Satisfying commit feedback for Play/Pause, swipe-to-skip, Save, Start, and Apply. */
    fun confirm() {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        perform(code)
    }

    /** Long-press / drag-reorder pickup feedback. */
    fun longPress() {
        perform(HapticFeedbackConstants.LONG_PRESS)
    }
}

@Composable
fun rememberMetroHaptics(): MetroHapticsController {
    val view = LocalView.current
    val enabled by rememberUpdatedState(LocalMetroHapticsEnabled.current)
    return remember(view) {
        MetroHapticsController(view = view, isEnabled = { enabled })
    }
}

/**
 * Non-state tracker (zero recomposition overhead) for hybrid slider/seekbar haptics:
 * - Soft [MetroHapticsController.tick] on discrete step crossings
 * - Distinct [MetroHapticsController.detent] when crossing/landing on [detentFraction]
 * - Subtle [MetroHapticsController.edge] when hitting 0f or 1f bounds
 */
class SliderHapticTracker {
    private var lastStep: Int = Int.MIN_VALUE
    private var atDetent: Boolean = false
    private var lastEdge: Int = 0 // -1 = min, 0 = middle, +1 = max

    fun reset(initialFraction: Float, steps: Int, detentFraction: Float? = null) {
        val clamped = initialFraction.coerceIn(0f, 1f)
        val safeSteps = steps.coerceAtLeast(1)
        lastStep = (clamped * safeSteps).roundToInt()
        atDetent = detentFraction != null && abs(clamped - detentFraction) <= 0.025f
        lastEdge = when {
            clamped <= 0.005f -> -1
            clamped >= 0.995f -> 1
            else -> 0
        }
    }

    fun onDragFraction(
        fraction: Float,
        steps: Int,
        detentFraction: Float? = null,
        haptics: MetroHapticsController
    ) {
        val clamped = fraction.coerceIn(0f, 1f)
        val safeSteps = steps.coerceAtLeast(1)
        val step = (clamped * safeSteps).roundToInt()
        val edge = when {
            clamped <= 0.005f -> -1
            clamped >= 0.995f -> 1
            else -> 0
        }
        val nowAtDetent = detentFraction != null && abs(clamped - detentFraction) <= 0.025f

        when {
            edge != 0 && edge != lastEdge -> {
                haptics.edge()
            }
            nowAtDetent && !atDetent -> {
                haptics.detent()
            }
            step != lastStep -> {
                haptics.tick()
            }
        }
        lastStep = step
        atDetent = nowAtDetent
        lastEdge = edge
    }
}
