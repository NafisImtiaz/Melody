package com.melody.app.ui.metro

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class MetroAnimationType(val key: String, val label: String) {
    TURNSTILE("turnstile", "turnstile"),
    CLASSIC("classic", "classic"),
    ZOOM("zoom", "zoom"),
    FADE("fade", "fade");

    companion object {
        fun fromKey(key: String?): MetroAnimationType = when {
            key.equals("turnstile_whole_page", ignoreCase = true) -> TURNSTILE
            else -> entries.firstOrNull { it.key == key }
                ?: entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
                ?: TURNSTILE
        }
    }
}

private const val DEFAULT_PAGE_ANIMATION_SPEED = 1.0f
internal const val WP8_DEFAULT_PARALLAX_MULTIPLIER = 1.35f

@Immutable
data class MetroMotionConfig(
    val enabled: Boolean = true,
    val animationType: MetroAnimationType = MetroAnimationType.TURNSTILE
) {
    fun effectiveOverallSpeed(): Float = if (enabled) 1.0f else 0f

    fun effectivePageSpeed(): Float = if (enabled) DEFAULT_PAGE_ANIMATION_SPEED else 0f

    fun scaleDuration(ms: Int, isLaunch: Boolean = false, isPage: Boolean = false): Int {
        if (ms <= 0 || !enabled) return 0
        val factor = if (isPage) DEFAULT_PAGE_ANIMATION_SPEED else 1f
        if (factor <= 0.01f) return 0
        return (ms / factor).roundToInt().coerceAtLeast(1)
    }

    fun scaleDelay(ms: Long, isLaunch: Boolean = false, isPage: Boolean = false): Long {
        if (ms <= 0L || !enabled) return 0L
        val factor = if (isPage) DEFAULT_PAGE_ANIMATION_SPEED else 1f
        if (factor <= 0.01f) return 0L
        return (ms / factor).roundToLong().coerceAtLeast(1L)
    }
}

val LocalMetroMotionConfig = staticCompositionLocalOf { MetroMotionConfig() }

/**
 * Windows Phone Expo-Out easing curve for snappy micro-controls (switches, etc.).
 */
val MetroEaseOut = CubicBezierEasing(0.16f, 0.84f, 0.30f, 1.00f)

/**
 * Windows Phone Expo-In easing curve for crisp exits.
 */
val MetroEaseIn = CubicBezierEasing(0.55f, 0.00f, 0.85f, 0.35f)

/**
 * Authentic Windows Phone 8.1 Turnstile-In deceleration curve:
 * visibly carries the 3D swing smoothly to a gradual rest instead of snapping in the first 50ms.
 */
val MetroTurnstileEaseOut = CubicBezierEasing(0.20f, 0.62f, 0.30f, 1.00f)

/**
 * Authentic Windows Phone 8.1 Turnstile-Out acceleration curve:
 * matches the smooth ~220ms 3D swing into depth before clearing to black.
 */
val MetroTurnstileEaseIn = CubicBezierEasing(0.42f, 0.00f, 0.90f, 0.72f)

/**
 * Authentic Windows Phone 8 Panorama exponential deceleration curve (METROV empirical fit):
 * front-loaded ease-out that settles asymptotically over 778–836ms with zero overshoot.
 */
val MetroWp8PanoramaEaseOut = CubicBezierEasing(0.14f, 0.78f, 0.24f, 1.0f)

/**
 * Anticipation pull-back + overshoot settle easing curve (MetroSlowBackCurve)
 * for launch/tile bounce transitions without affecting zero-overshoot Panorama swipes.
 */
fun MetroSlowBackEasing(
    anticipation: Float = 0.08f,
    overshoot: Float = 0.12f
): Easing {
    val a = anticipation.coerceAtLeast(0f)
    val o = overshoot.coerceAtLeast(0f)
    return Easing { fraction ->
        when {
            fraction <= 0f -> 0f
            fraction >= 1f -> 1f
            a > 0f && o > 0f -> {
                val t1 = 0.18f
                val t2 = 0.72f
                when {
                    fraction <= t1 -> {
                        val k = fraction / t1
                        val s = k * k * (3f - 2f * k)
                        -a * s
                    }
                    fraction <= t2 -> {
                        val k = (fraction - t1) / (t2 - t1)
                        val s = k * k * (3f - 2f * k)
                        -a + (1f + a + o) * s
                    }
                    else -> {
                        val k = (fraction - t2) / (1f - t2)
                        val s = k * k * (3f - 2f * k)
                        (1f + o) - o * s
                    }
                }
            }
            a > 0f -> {
                val t1 = 0.18f
                if (fraction <= t1) {
                    val k = fraction / t1
                    -a * (k * k * (3f - 2f * k))
                } else {
                    val k = (fraction - t1) / (1f - t1)
                    -a + (1f + a) * (k * k * (3f - 2f * k))
                }
            }
            o > 0f -> {
                val t2 = 0.72f
                if (fraction <= t2) {
                    val k = fraction / t2
                    (1f + o) * (k * k * (3f - 2f * k))
                } else {
                    val k = (fraction - t2) / (1f - t2)
                    (1f + o) - o * (k * k * (3f - 2f * k))
                }
            }
            else -> fraction * fraction * (3f - 2f * fraction)
        }
    }
}

internal const val WP8_ENTRANCE_SCALE_ALPHA_MS = 260
internal const val WP8_ENTRANCE_GLIDE_MS = 720
internal const val WP8_ENTRANCE_BAR_DELAY_MS = 120L
internal const val WP8_ENTRANCE_BAR_MS = 95
// Deterministic 320ms WP8 ExpoOut settle so HorizontalPager releases isScrollInProgress cleanly on landing.
internal const val WP8_PANORAMA_SWIPE_SETTLE_MS = 320
internal const val WP8_PIVOT_SWIPE_SETTLE_MS = 380
val MetroPivotEaseOut = CubicBezierEasing(0.18f, 0.80f, 0.28f, 1.0f)
internal const val WP8_ENTRANCE_INITIAL_SCALE = 0.86f
internal const val WP8_PARALLAX_TITLE_GLIDE_RATIO = 0.85f
internal const val WP8_PARALLAX_FOREGROUND_GLIDE_RATIO = 0.55f
internal const val WP8_PARALLAX_BACKGROUND_GLIDE_RATIO = 0.18f
internal const val WP8_PARALLAX_TITLE_SWIPE_RATIO = 0.15f
internal const val WP8_PARALLAX_BACKGROUND_SWIPE_RATIO = 0.3351f

val TurnstileAccelerateEasing = CubicBezierEasing(0.45f, 0.0f, 0.85f, 0.55f)
val TurnstileDecelerateEasing = CubicBezierEasing(0.18f, 0.72f, 0.28f, 1.0f)

private const val TURNSTILE_FORWARD_OUT_MS = 240
private const val TURNSTILE_FORWARD_OUT_OPAQUE_MS = 240L
private const val TURNSTILE_FORWARD_OUT_FADE_MS = 0
private const val TURNSTILE_FORWARD_GAP_MS = 55L
private const val TURNSTILE_FORWARD_IN_MS = 460
private const val TURNSTILE_ENTER_ALPHA_MS = 24

private const val TURNSTILE_BACK_OUT_MS = 260
private const val TURNSTILE_BACK_OUT_OPAQUE_MS = 260L
private const val TURNSTILE_BACK_OUT_FADE_MS = 0
private const val TURNSTILE_BACK_GAP_MS = 50L
private const val TURNSTILE_BACK_IN_MS = 500

private const val TURNSTILE_APPBAR_DROP_MS = 95
private const val TURNSTILE_APPBAR_RISE_MS = 95
private const val TURNSTILE_APPBAR_ENTER_DELAY_MS = 140L
private const val TURNSTILE_APPBAR_OFFSET_DP = 48f

private const val CLASSIC_EXIT_MS = 220
private const val CLASSIC_IN_MS = 440
private const val ZOOM_EXIT_MS = 220
private const val ZOOM_IN_MS = 440
private const val FADE_EXIT_MS = 200
private const val FADE_IN_MS = 320
private const val MINI_PLAYER_SLIDE_UP_MS = 380

private const val MAX_FEATHER_INDEX = 15
private const val FEATHER_STAGGER_MS = 24L
private const val FEATHER_DURATION_MS = 300
private const val FEATHER_EXIT_DURATION_MS = 220
private const val FEATHER_CONTINUUM_DELAY_MS = 75L
private const val FEATHER_STAGGER_FRAC = 0.032f
private const val FEATHER_WINDOW_FRAC = 0.52f
private const val FEATHER_ALPHA_RAMP_FRAC = 0.16f
private const val FEATHER_ENTER_FWD_ROTATION_DEG = 0f
private const val FEATHER_ENTER_BACK_ROTATION_DEG = 0f
private const val FEATHER_ENTER_FWD_SLIDE_DP = 24f
private const val FEATHER_ENTER_BACK_SLIDE_DP = -24f

private const val TURNSTILE_EXIT_MS = 240
private const val TURNSTILE_ENTER_DELAY_MS = 260
private const val TURNSTILE_ENTER_MS = 480
private const val TURNSTILE_LAUNCH_BEAT_MS = 65L
private const val TURNSTILE_LAUNCH_MS = 480
private const val TURNSTILE_LAUNCH_ANGLE_DEG = 52f
private const val TURNSTILE_ANGLE_DEG = 82f
private const val TURNSTILE_PAGE_CAMERA_DISTANCE = 8.0f
private const val TURNSTILE_CAMERA_DISTANCE = 9.0f
private const val TURNSTILE_INPUT_UNLOCK_PROGRESS = 0.85f
private const val TILT_RELEASE_HOLD_MS = 200L

enum class TurnstilePhase {
    Idle,
    Exiting,
    PreEnter,
    Entering
}

data class TurnstileAppBarState(
    val alpha: Float = 1f,
    val translationYDp: Float = 0f,
    val isTransitioning: Boolean = false
)

/**
 * Draw-phase motion holder for the Bottom App Bar and Mini-Player during page transitions.
 * Reading [alpha] and [translationYDp] strictly inside `Modifier.graphicsLayer { ... }`
 * eliminates per-frame root recompositions across the 75ms drop and 65ms rise.
 */
@Stable
class TurnstileAppBarMotionState {
    internal val anim = Animatable(1f)
    internal var offsetDp: Float = TURNSTILE_APPBAR_OFFSET_DP
    var isTransitioning by mutableStateOf(false)
        internal set

    fun alpha(): Float = anim.value
    fun translationYDp(): Float = offsetDp * (1f - anim.value)
}

val LocalMetroAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }
val LocalMetroTurnstilePhase = staticCompositionLocalOf<TurnstilePhase?> { null }
val LocalMetroTurnstileEnterProgress = staticCompositionLocalOf<(() -> Float)?> { null }
val LocalMetroTurnstileForward = staticCompositionLocalOf<Boolean> { true }

/**
 * 1:1 Windows Phone 8 / METROV sequential 3D Turnstile page transition engine:
 * - Renders active and outgoing screens in one stable keyed loop so neither the exiting screen
 *   nor the pre-composed incoming screen is ever disposed and recreated mid-transition.
 * - Pre-composes incoming screen at alpha = 0f during Exit so layout finishes before frame 1 of Enter.
 * - Supports Turnstile (deep whole-page exit + deep swing with subtle row feather on enter), Classic slide, Zoom, and Fade.
 * - Uses empirical METROV timings: Forward 109ms exit / 17ms gap / 238ms enter; Back 224ms exit / 10ms gap / 505ms enter.
 * - Drives decoupled Bottom App Bar icon drop (75ms) and rise (+124ms post-enter over 65ms) purely in draw phase.
 */
@androidx.compose.runtime.Composable
fun <T> TurnstileTransition(
    targetState: T,
    forward: Boolean,
    enabled: Boolean = true,
    slideUpFromBottom: Boolean = false,
    slideDownToBottom: Boolean = false,
    backgroundColor: Color = Color.Transparent,
    onPhaseChanged: (TurnstilePhase) -> Unit = {},
    appBarMotionState: TurnstileAppBarMotionState = remember { TurnstileAppBarMotionState() },
    onDisplayedStateChanged: (T) -> Unit = {},
    modifier: Modifier = Modifier,
    motionConfig: MetroMotionConfig = LocalMetroMotionConfig.current,
    animationType: MetroAnimationType = motionConfig.animationType,
    content: @androidx.compose.runtime.Composable (T) -> Unit
) {
    val globalEnabled = LocalMetroAnimationsEnabled.current
    val effectiveConfig = remember(motionConfig, enabled, globalEnabled, animationType) {
        motionConfig.copy(
            enabled = enabled && globalEnabled && motionConfig.enabled,
            animationType = animationType
        )
    }
    val animationsActive = effectiveConfig.enabled && effectiveConfig.effectiveOverallSpeed() > 0.01f
    val currentTargetState by rememberUpdatedState(targetState)
    val currentAnimationsActive by rememberUpdatedState(animationsActive)
    val currentForward by rememberUpdatedState(forward)
    val currentSlideUp by rememberUpdatedState(slideUpFromBottom)
    val currentSlideDown by rememberUpdatedState(slideDownToBottom)
    val currentConfig by rememberUpdatedState(effectiveConfig)
    val currentOnPhaseChanged by rememberUpdatedState(onPhaseChanged)
    val currentOnDisplayedStateChanged by rememberUpdatedState(onDisplayedStateChanged)

    var activeState by remember { mutableStateOf(targetState) }
    var visibleState by remember { mutableStateOf(targetState) }
    var outgoingState by remember { mutableStateOf<T?>(null) }
    var phase by remember { mutableStateOf(TurnstilePhase.Idle) }
    var activeForward by remember { mutableStateOf(forward) }
    var activeSlideUp by remember { mutableStateOf(false) }
    var activeSlideDown by remember { mutableStateOf(false) }
    var activeType by remember { mutableStateOf(animationType) }
    var activeItemExit by remember { mutableStateOf(false) }

    val animProgress = remember { Animatable(1f) }
    val enterTimeline = remember { Animatable(1f) }
    val alphaAnim = remember { Animatable(1f) }
    val animProgressProvider = remember(animProgress) { { animProgress.value } }
    val enterProgressProvider = remember(enterTimeline) { { enterTimeline.value } }
    val slotCoordinators = remember { mutableMapOf<T, TurnstileItemCoordinator>() }
    val containerBoundsRef = remember { arrayOf(Rect.Zero) }

    LaunchedEffect(Unit) {
        suspend fun settleIdle(settledState: T) {
            outgoingState = null
            activeSlideUp = false
            activeSlideDown = false
            activeItemExit = false
            slotCoordinators.values.forEach { it.clearExit() }
            slotCoordinators.keys.retainAll(setOf(settledState))
            activeState = settledState
            visibleState = settledState
            phase = TurnstilePhase.Idle
            animProgress.snapTo(1f)
            enterTimeline.snapTo(1f)
            alphaAnim.snapTo(1f)
            appBarMotionState.offsetDp = TURNSTILE_APPBAR_OFFSET_DP
            appBarMotionState.anim.snapTo(1f)
            appBarMotionState.isTransitioning = false
            currentOnPhaseChanged(TurnstilePhase.Idle)
            currentOnDisplayedStateChanged(settledState)
        }

        suspend fun settleOrHandoff(completedState: T) {
            if (currentTargetState == completedState || !currentAnimationsActive) {
                settleIdle(completedState)
            } else {
                outgoingState = null
                activeSlideUp = false
                activeSlideDown = false
                activeItemExit = false
                slotCoordinators.keys.retainAll(setOf(completedState, currentTargetState))
                activeState = completedState
                visibleState = completedState
                currentOnDisplayedStateChanged(completedState)
            }
        }

        snapshotFlow { currentTargetState to currentAnimationsActive }
            .distinctUntilChanged()
            .collect { (nextTarget, animOn) ->
                if (nextTarget == visibleState && nextTarget == activeState && outgoingState == null && phase == TurnstilePhase.Idle) {
                    return@collect
                }

                if (!animOn) {
                    settleIdle(nextTarget)
                    return@collect
                }

                // Rapid back-and-forth (e.g. A -> B -> A while A is still exiting):
                // skip re-exiting A and settle cleanly without flashing B or freezing mid-turn.
                if (nextTarget == visibleState) {
                    settleIdle(nextTarget)
                    return@collect
                }

                val cfg = currentConfig
                val dirForward = currentForward
                val style = cfg.animationType
                val useSlideUp = currentSlideUp && dirForward
                val useSlideDown = currentSlideDown && !dirForward
                val fromState = visibleState

                if (useSlideUp) {
                    activeSlideUp = true
                    activeSlideDown = false
                    activeForward = true
                    activeType = style
                    outgoingState = fromState
                    activeState = nextTarget
                    visibleState = nextTarget
                    currentOnDisplayedStateChanged(nextTarget)
                    animProgress.snapTo(0f)
                    alphaAnim.snapTo(1f)
                    phase = TurnstilePhase.Entering
                    currentOnPhaseChanged(TurnstilePhase.Entering)
                    appBarMotionState.offsetDp = TURNSTILE_APPBAR_OFFSET_DP
                    appBarMotionState.isTransitioning = true
                    appBarMotionState.anim.snapTo(0f)
                    val slideUpMs = cfg.scaleDuration(MINI_PLAYER_SLIDE_UP_MS)
                    val barDelayMs = cfg.scaleDelay(80L)
                    val barRiseMs = cfg.scaleDuration(140)
                    coroutineScope {
                        launch {
                            if (slideUpMs <= 0) {
                                animProgress.snapTo(1f)
                            } else {
                                animProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = slideUpMs, easing = TurnstileDecelerateEasing)
                                )
                            }
                        }
                        launch {
                            if (barDelayMs > 0L) delay(barDelayMs)
                            appBarMotionState.anim.snapTo(0f)
                            if (barRiseMs <= 0) {
                                appBarMotionState.anim.snapTo(1f)
                            } else {
                                appBarMotionState.anim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = barRiseMs, easing = FastOutSlowInEasing)
                                )
                            }
                            appBarMotionState.isTransitioning = false
                        }
                    }
                    settleOrHandoff(nextTarget)
                    return@collect
                }

                if (useSlideDown) {
                    activeSlideUp = false
                    activeSlideDown = true
                    activeForward = false
                    activeType = style
                    outgoingState = fromState
                    activeState = nextTarget
                    visibleState = nextTarget
                    currentOnDisplayedStateChanged(nextTarget)
                    animProgress.snapTo(0f)
                    alphaAnim.snapTo(1f)
                    phase = TurnstilePhase.Exiting
                    currentOnPhaseChanged(TurnstilePhase.Exiting)
                    appBarMotionState.offsetDp = TURNSTILE_APPBAR_OFFSET_DP
                    appBarMotionState.isTransitioning = true
                    appBarMotionState.anim.snapTo(0f)
                    val slideDownMs = cfg.scaleDuration(340, isPage = true)
                    val barDelayMs = cfg.scaleDelay(80L)
                    val barRiseMs = cfg.scaleDuration(140)
                    coroutineScope {
                        launch {
                            if (slideDownMs <= 0) {
                                animProgress.snapTo(1f)
                            } else {
                                animProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = slideDownMs, easing = TurnstileDecelerateEasing)
                                )
                            }
                        }
                        launch {
                            if (barDelayMs > 0L) delay(barDelayMs)
                            appBarMotionState.anim.snapTo(0f)
                            if (barRiseMs <= 0) {
                                appBarMotionState.anim.snapTo(1f)
                            } else {
                                appBarMotionState.anim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = barRiseMs, easing = FastOutSlowInEasing)
                                )
                            }
                            appBarMotionState.isTransitioning = false
                        }
                    }
                    settleOrHandoff(nextTarget)
                    return@collect
                }

                activeSlideUp = false
                activeSlideDown = false
                activeForward = dirForward
                activeType = style

                val isTurnstileStyle = style == MetroAnimationType.TURNSTILE
                val appBarOffsetDp = if (style == MetroAnimationType.FADE) 0f else TURNSTILE_APPBAR_OFFSET_DP
                val outgoingCoordinator = slotCoordinators[fromState]
                val itemExitPlan = if (isTurnstileStyle && dirForward) {
                    outgoingCoordinator?.prepareForwardExit(
                        containerBounds = containerBoundsRef[0],
                        progressProvider = animProgressProvider,
                        motionConfig = cfg
                    )
                } else {
                    outgoingCoordinator?.clearExit()
                    null
                }
                activeItemExit = itemExitPlan != null

                // Mount incoming screen at alpha = 0f immediately so Compose measures/lays it out in parallel during Exit.
                // visibleState remains fromState until Exiting completes and clears outgoingState.
                outgoingState = fromState
                activeState = nextTarget
                phase = TurnstilePhase.Exiting
                currentOnPhaseChanged(TurnstilePhase.Exiting)
                animProgress.snapTo(0f)
                alphaAnim.snapTo(1f)
                appBarMotionState.offsetDp = appBarOffsetDp
                appBarMotionState.isTransitioning = true
                appBarMotionState.anim.snapTo(1f)

                val exitMs = if (itemExitPlan != null) {
                    itemExitPlan.totalDurationMs.roundToInt().coerceAtLeast(1)
                } else {
                    when (style) {
                        MetroAnimationType.TURNSTILE ->
                            cfg.scaleDuration(if (dirForward) TURNSTILE_FORWARD_OUT_MS else TURNSTILE_BACK_OUT_MS, isPage = true)
                        MetroAnimationType.CLASSIC -> cfg.scaleDuration(CLASSIC_EXIT_MS, isPage = true)
                        MetroAnimationType.ZOOM -> cfg.scaleDuration(ZOOM_EXIT_MS, isPage = true)
                        MetroAnimationType.FADE -> cfg.scaleDuration(FADE_EXIT_MS, isPage = true)
                    }
                }
                val exitOpaqueMs = if (itemExitPlan != null) {
                    exitMs.toLong()
                } else {
                    when (style) {
                        MetroAnimationType.TURNSTILE ->
                            cfg.scaleDelay(if (dirForward) TURNSTILE_FORWARD_OUT_OPAQUE_MS else TURNSTILE_BACK_OUT_OPAQUE_MS, isPage = true)
                        MetroAnimationType.CLASSIC -> (exitMs * 0.65f).roundToLong()
                        MetroAnimationType.ZOOM, MetroAnimationType.FADE -> 0L
                    }
                }
                val exitFadeMs = if (itemExitPlan != null) {
                    0
                } else {
                    when (style) {
                        MetroAnimationType.TURNSTILE ->
                            cfg.scaleDuration(if (dirForward) TURNSTILE_FORWARD_OUT_FADE_MS else TURNSTILE_BACK_OUT_FADE_MS, isPage = true)
                        MetroAnimationType.CLASSIC -> (exitMs - exitOpaqueMs.toInt()).coerceAtLeast(1)
                        MetroAnimationType.ZOOM, MetroAnimationType.FADE -> exitMs
                    }
                }
                val gapMs = if (isTurnstileStyle) {
                    cfg.scaleDelay(if (dirForward) TURNSTILE_FORWARD_GAP_MS else TURNSTILE_BACK_GAP_MS, isPage = true)
                } else {
                    0L
                }
                val appBarDropMs = cfg.scaleDuration(TURNSTILE_APPBAR_DROP_MS, isPage = true)
                val exitEasing = when {
                    itemExitPlan != null -> LinearEasing
                    isTurnstileStyle -> TurnstileAccelerateEasing
                    else -> MetroEaseIn
                }

                try {
                    coroutineScope {
                        // Drop outgoing AppBar icons over 75ms (scaled)
                        launch {
                            if (appBarDropMs <= 0) {
                                appBarMotionState.anim.snapTo(0f)
                            } else {
                                appBarMotionState.anim.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(durationMillis = appBarDropMs, easing = LinearEasing)
                                )
                            }
                        }
                        if (itemExitPlan == null) {
                            launch {
                                if (exitOpaqueMs > 0L) delay(exitOpaqueMs)
                                if (exitFadeMs <= 0) {
                                    alphaAnim.snapTo(0f)
                                } else {
                                    alphaAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = tween(durationMillis = exitFadeMs, easing = LinearEasing)
                                    )
                                }
                            }
                        }
                        launch {
                            if (exitMs <= 0) {
                                animProgress.snapTo(1f)
                            } else {
                                animProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = exitMs, easing = exitEasing)
                                )
                            }
                        }
                    }
                } finally {
                    outgoingCoordinator?.clearExit()
                    activeItemExit = false
                }

                // Turnaround gap (17ms forward / 10ms back for Turnstile) while outgoing is cleared and incoming stays hidden
                outgoingState = null
                visibleState = nextTarget
                currentOnDisplayedStateChanged(nextTarget)
                if (gapMs > 0L) {
                    delay(gapMs)
                }

                val enterMs = when (style) {
                    MetroAnimationType.TURNSTILE ->
                        cfg.scaleDuration(if (dirForward) TURNSTILE_FORWARD_IN_MS else TURNSTILE_BACK_IN_MS, isPage = true)
                    MetroAnimationType.CLASSIC -> cfg.scaleDuration(CLASSIC_IN_MS, isPage = true)
                    MetroAnimationType.ZOOM -> cfg.scaleDuration(ZOOM_IN_MS, isPage = true)
                    MetroAnimationType.FADE -> cfg.scaleDuration(FADE_IN_MS, isPage = true)
                }
                val enterAlphaMs = cfg.scaleDuration(TURNSTILE_ENTER_ALPHA_MS, isPage = true)
                val appBarRiseMs = cfg.scaleDuration(TURNSTILE_APPBAR_RISE_MS, isPage = true)
                val rawEnterDelayMs = cfg.scaleDelay(TURNSTILE_APPBAR_ENTER_DELAY_MS, isPage = true)
                val appBarEnterDelayMs = if (isTurnstileStyle) {
                    rawEnterDelayMs.coerceAtMost((enterMs - appBarRiseMs).coerceAtLeast(0).toLong())
                } else {
                    (enterMs - appBarRiseMs).coerceAtLeast(0).toLong().coerceAtMost(rawEnterDelayMs)
                }
                val enterEasing = when (style) {
                    MetroAnimationType.TURNSTILE -> TurnstileDecelerateEasing
                    MetroAnimationType.CLASSIC, MetroAnimationType.ZOOM -> MetroEaseOut
                    MetroAnimationType.FADE -> FastOutSlowInEasing
                }

                animProgress.snapTo(0f)
                enterTimeline.snapTo(0f)
                alphaAnim.snapTo(0f)
                phase = TurnstilePhase.Entering
                currentOnPhaseChanged(TurnstilePhase.Entering)
                appBarMotionState.offsetDp = appBarOffsetDp
                appBarMotionState.isTransitioning = true
                appBarMotionState.anim.snapTo(0f)

                coroutineScope {
                    launch {
                        val targetAlphaDuration = if (style == MetroAnimationType.ZOOM || style == MetroAnimationType.FADE) {
                            enterMs
                        } else {
                            enterAlphaMs
                        }
                        if (targetAlphaDuration <= 0) {
                            alphaAnim.snapTo(1f)
                        } else {
                            alphaAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = targetAlphaDuration, easing = LinearEasing)
                            )
                        }
                    }
                    launch {
                        if (enterMs <= 0) {
                            animProgress.snapTo(1f)
                        } else {
                            animProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = enterMs, easing = enterEasing)
                            )
                        }
                    }
                    launch {
                        if (enterMs <= 0) {
                            enterTimeline.snapTo(1f)
                        } else {
                            enterTimeline.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = enterMs, easing = LinearEasing)
                            )
                        }
                    }
                    // Slide/fade new screen's circular AppBar icons in at +124ms post-enter over 65ms
                    launch {
                        if (appBarEnterDelayMs > 0L) delay(appBarEnterDelayMs)
                        appBarMotionState.anim.snapTo(0f)
                        if (appBarRiseMs <= 0) {
                            appBarMotionState.anim.snapTo(1f)
                        } else {
                            appBarMotionState.anim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = appBarRiseMs, easing = FastOutSlowInEasing)
                            )
                        }
                        appBarMotionState.isTransitioning = false
                    }
                }

                // Settled (or hand off directly to a queued target tapped during the unlocked Enter tail)
                settleOrHandoff(nextTarget)
            }
    }

    val colors = LocalMetroColors.current
    val ambientBackdrop = LocalMetroAmbientBackdrop.current
    val currentRegistrar = LocalMetroBottomBarRegistrar.current
    val out = outgoingState
    val mountedStates = remember(activeState, out) {
        if (out != null && out != activeState) {
            listOf(out, activeState)
        } else {
            listOf(activeState)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    containerBoundsRef[0] = coords.boundsInRoot()
                }
            }
            .then(if (backgroundColor != Color.Transparent) Modifier.background(backgroundColor) else Modifier)
    ) {
        for (slotState in mountedStates) {
            key(slotState) {
                val slotCoordinator = remember(slotState) {
                    slotCoordinators.getOrPut(slotState) { TurnstileItemCoordinator() }
                }
                val isOutgoing = out != null && slotState == out && slotState != activeState
                val slotZIndex = when {
                    isOutgoing && activeSlideUp && phase == TurnstilePhase.Entering -> 0f
                    isOutgoing -> 1f
                    activeSlideUp && phase == TurnstilePhase.Entering -> 1f
                    else -> 0f
                }
                val needsOpaqueBackdrop =
                    (!isOutgoing && activeSlideUp && phase == TurnstilePhase.Entering) ||
                        (isOutgoing && activeSlideDown && phase == TurnstilePhase.Exiting)
                val slotPhase = when {
                    isOutgoing -> if (activeSlideUp) TurnstilePhase.Idle else TurnstilePhase.Exiting
                    activeSlideDown -> TurnstilePhase.Idle
                    phase == TurnstilePhase.Exiting -> TurnstilePhase.PreEnter
                    else -> phase
                }
                val slotRegistrar = if (isOutgoing || slotPhase == TurnstilePhase.PreEnter) {
                    null
                } else {
                    currentRegistrar
                }
                val slotEnterProgress: (() -> Float)? =
                    if (!isOutgoing && phase == TurnstilePhase.Entering && !activeSlideUp && !activeSlideDown) {
                        enterProgressProvider
                    } else {
                        null
                    }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(slotZIndex)
                        .then(
                            if (phase != TurnstilePhase.Idle) {
                                Modifier.pointerInput(isOutgoing) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            val inputUnlocked = !isOutgoing &&
                                                phase == TurnstilePhase.Entering &&
                                                animProgress.value >= TURNSTILE_INPUT_UNLOCK_PROGRESS &&
                                                currentTargetState == activeState
                                            if (!inputUnlocked) {
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                        .graphicsLayer {
                            clip = false
                            alpha = 1f
                            translationX = 0f
                            translationY = 0f
                            scaleX = 1f
                            scaleY = 1f
                            rotationY = 0f
                            val w = size.width.coerceAtLeast(1f)
                            val h = size.height.coerceAtLeast(1f)
                            if (isOutgoing) {
                                when {
                                    activeSlideUp && phase == TurnstilePhase.Entering -> {
                                        alpha = 1f - 0.35f * animProgress.value
                                    }
                                    activeSlideDown && phase == TurnstilePhase.Exiting -> {
                                        translationY = h * animProgress.value
                                    }
                                    phase == TurnstilePhase.Exiting -> {
                                        val p = animProgress.value
                                        when (activeType) {
                                            MetroAnimationType.TURNSTILE -> {
                                                if (!activeItemExit) {
                                                    cameraDistance = TURNSTILE_PAGE_CAMERA_DISTANCE * density
                                                    transformOrigin = TransformOrigin(-0.1f, 0.5f)
                                                    if (activeForward) {
                                                        rotationY = -58f * p
                                                        translationX = -0.18f * w * p
                                                    } else {
                                                        rotationY = 82f * p
                                                        translationX = 0.12f * w * p
                                                        val s = 1f - 0.08f * p
                                                        scaleX = s
                                                        scaleY = s
                                                    }
                                                    alpha = alphaAnim.value
                                                }
                                            }
                                            MetroAnimationType.CLASSIC -> {
                                                translationX = if (activeForward) {
                                                    -0.35f * w * p
                                                } else {
                                                    0.95f * w * p
                                                }
                                                alpha = alphaAnim.value
                                            }
                                            MetroAnimationType.ZOOM -> {
                                                transformOrigin = TransformOrigin.Center
                                                val s = if (activeForward) {
                                                    1f + 0.08f * p
                                                } else {
                                                    1f - 0.10f * p
                                                }
                                                scaleX = s
                                                scaleY = s
                                                alpha = 1f - p
                                            }
                                            MetroAnimationType.FADE -> {
                                                alpha = 1f - p
                                            }
                                        }
                                    }
                                }
                            } else {
                                when (phase) {
                                    TurnstilePhase.Idle, TurnstilePhase.PreEnter -> Unit
                                    TurnstilePhase.Exiting -> {
                                        alpha = if (activeSlideDown) 0.65f + 0.35f * animProgress.value else 0f
                                    }
                                    TurnstilePhase.Entering -> {
                                        val p = animProgress.value
                                        if (activeSlideUp) {
                                            translationY = h * (1f - p)
                                        } else {
                                            when (activeType) {
                                                MetroAnimationType.TURNSTILE -> {
                                                    cameraDistance = TURNSTILE_PAGE_CAMERA_DISTANCE * density
                                                    transformOrigin = TransformOrigin(-0.1f, 0.5f)
                                                    if (activeForward) {
                                                        rotationY = 74f * (1f - p)
                                                        translationX = 0.16f * w * (1f - p)
                                                        val s = 0.95f + 0.05f * p
                                                        scaleX = s
                                                        scaleY = s
                                                    } else {
                                                        rotationY = -64f * (1f - p)
                                                        translationX = -0.18f * w * (1f - p)
                                                    }
                                                    alpha = alphaAnim.value
                                                }
                                                MetroAnimationType.CLASSIC -> {
                                                    translationX = if (activeForward) {
                                                        0.95f * w * (1f - p)
                                                    } else {
                                                        -0.35f * w * (1f - p)
                                                    }
                                                    alpha = alphaAnim.value
                                                }
                                                MetroAnimationType.ZOOM -> {
                                                    transformOrigin = TransformOrigin.Center
                                                    val s = if (activeForward) {
                                                        0.90f + 0.10f * p
                                                    } else {
                                                        1.08f - 0.08f * p
                                                    }
                                                    scaleX = s
                                                    scaleY = s
                                                    alpha = p
                                                }
                                                MetroAnimationType.FADE -> {
                                                    alpha = p
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        .drawBehind {
                            if (needsOpaqueBackdrop) {
                                val bg = colors.background
                                drawRect(color = bg)
                                if (ambientBackdrop != null && ambientBackdrop.enabled) {
                                    val top = ambientBackdrop.topTintState.value
                                    val mid = ambientBackdrop.midTintState.value
                                    if (top != bg || mid != bg) {
                                        drawRect(brush = Brush.verticalGradient(listOf(top, mid, bg)))
                                    }
                                }
                            }
                        }
                ) {
                    CompositionLocalProvider(
                        LocalMetroBottomBarRegistrar provides slotRegistrar,
                        LocalMetroMotionConfig provides effectiveConfig,
                        LocalMetroTurnstilePhase provides slotPhase,
                        LocalMetroTurnstileEnterProgress provides slotEnterProgress,
                        LocalMetroTurnstileForward provides activeForward,
                        LocalTurnstileItemCoordinator provides slotCoordinator
                    ) {
                        content(slotState)
                    }
                }
            }
        }
    }
}

/**
 * Container ContentTransform for AnimatedContent.
 * Combined with [Modifier.metroTurnstilePage] inside the AnimatedContent slot,
 * this produces 1:1 Windows Phone 8.1 sequential 3D Turnstile navigation:
 * - Outgoing page stays opaque during the bulk of its 220ms 3D turn, fading only near 82°.
 * - A crisp 30ms dark beat separates exit and entry.
 * - Incoming page fades in cleanly as it swings smoothly over 420ms to 0°.
 */
fun metroTurnstileTransition(
    forward: Boolean = true,
    enabled: Boolean = true
): ContentTransform {
    if (!enabled) {
        return EnterTransition.None togetherWith ExitTransition.None
    }
    return fadeIn(
        animationSpec = tween(
            durationMillis = 100,
            delayMillis = TURNSTILE_ENTER_DELAY_MS,
            easing = LinearEasing
        )
    ) togetherWith fadeOut(
        animationSpec = keyframes {
            durationMillis = TURNSTILE_EXIT_MS
            1f at 0
            1f at 165
            0f at TURNSTILE_EXIT_MS
        }
    )
}

/**
 * Authentic Windows Phone 8.1 3D Turnstile page rotation around the left vertical hinge.
 * Forward: outgoing right edge swings into depth (0° -> +82°), incoming swings in from front (-82° -> 0°).
 * Backward: outgoing swings out toward viewer (0° -> -82°), incoming swings in from depth (+82° -> 0°).
 * Detaches its graphicsLayer once settled at 0f.
 */
fun Modifier.metroTurnstilePage(
    forward: Boolean,
    enabled: Boolean = true
): Modifier = composed {
    val globalEnabled = LocalMetroAnimationsEnabled.current
    val animScope = LocalMetroAnimatedVisibilityScope.current
    if (!enabled || !globalEnabled || animScope == null) {
        return@composed this
    }

    val rotation by animScope.transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) {
                tween(
                    durationMillis = TURNSTILE_ENTER_MS,
                    delayMillis = TURNSTILE_ENTER_DELAY_MS,
                    easing = MetroTurnstileEaseOut
                )
            } else {
                tween(
                    durationMillis = TURNSTILE_EXIT_MS,
                    easing = MetroTurnstileEaseIn
                )
            }
        },
        label = "turnstileRotationY"
    ) { state ->
        when (state) {
            EnterExitState.PreEnter -> if (forward) -TURNSTILE_ANGLE_DEG else TURNSTILE_ANGLE_DEG
            EnterExitState.Visible -> 0f
            EnterExitState.PostExit -> if (forward) TURNSTILE_ANGLE_DEG else -TURNSTILE_ANGLE_DEG
        }
    }

    val isSettled = abs(rotation) < 0.01f &&
        animScope.transition.currentState == EnterExitState.Visible &&
        animScope.transition.targetState == EnterExitState.Visible

    if (isSettled) {
        this
    } else {
        this.graphicsLayer {
            cameraDistance = TURNSTILE_CAMERA_DISTANCE * density
            transformOrigin = TransformOrigin(-0.1f, 0.5f)
            rotationY = rotation
        }
    }
}

/**
 * Windows Phone 3D Swivel entrance (X-axis tumble) for overlays, Jump List, and dialogs.
 */
fun Modifier.metroSwivelEntrance(enabled: Boolean = true): Modifier = composed {
    val globalEnabled = LocalMetroAnimationsEnabled.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = enabled && globalEnabled && motionConfig.enabled &&
        motionConfig.effectiveOverallSpeed() > 0.01f
    if (!animationsActive) return@composed this

    val durationMs = motionConfig.scaleDuration(500, isPage = true)
    if (durationMs <= 0) return@composed this

    val isFade = motionConfig.animationType == MetroAnimationType.FADE
    val progress = remember { Animatable(0f) }
    LaunchedEffect(durationMs) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = MetroTurnstileEaseOut)
        )
    }

    this.graphicsLayer {
        val p = progress.value
        if (p < 0.999f) {
            alpha = p
            if (!isFade) {
                rotationX = (1f - p) * 62f
                cameraDistance = 10f * density
                transformOrigin = TransformOrigin(0.5f, 0.5f)
            }
        }
    }
}

/**
 * Tracks which app-open trigger has already played its launch entrance so that
 * cold start and warm resumes from background each animate once without re-triggering
 * on intra-app navigation or configuration changes.
 *
 * Intentionally uses a plain `var` (not Compose snapshot state) so marking a trigger
 * consumed inside `LaunchedEffect` never schedules a mid-animation recomposition.
 */
class LaunchEntranceTracker(var lastConsumedTrigger: Int = -1) {
    fun shouldPlay(trigger: Int, animationsEnabled: Boolean): Boolean =
        animationsEnabled && trigger >= 0 && trigger > lastConsumedTrigger

    fun markConsumed(trigger: Int) {
        if (trigger > lastConsumedTrigger) {
            lastConsumedTrigger = trigger
        }
    }
}

/**
 * Windows Phone Metro app-opening animation:
 * Holds pitch black for one frame + an 80ms cold-start settle beat (skipped on warm resume)
 * so layout/Room init doesn't eat the opening frames, then pairs a subtle whole-screen
 * Turnstile swing (-48° -> 0°) with staggered Turnstile Feather on the inner elements.
 * Detaches its graphicsLayer once settled so idle frames pay zero offscreen layer cost.
 */
fun Modifier.metroAppLaunchEntrance(
    enabled: Boolean = true,
    trigger: Int = 0,
    shouldPlay: Boolean = true,
    skipColdBeat: Boolean = false,
    onConsumed: (Int) -> Unit = {}
): Modifier = composed {
    val globalEnabled = LocalMetroAnimationsEnabled.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = enabled && globalEnabled && motionConfig.enabled &&
        motionConfig.effectiveOverallSpeed() > 0.01f
    val runKey = remember(trigger) {
        if (animationsActive && shouldPlay) trigger else -1
    }
    if (runKey < 0) return@composed this

    val beatMs = if (skipColdBeat) 0L else motionConfig.scaleDelay(TURNSTILE_LAUNCH_BEAT_MS, isLaunch = true)
    val durationMs = motionConfig.scaleDuration(TURNSTILE_LAUNCH_MS, isLaunch = true)
    if (durationMs <= 0) {
        LaunchedEffect(runKey) { onConsumed(runKey) }
        return@composed this
    }

    val progress = remember(runKey) { Animatable(0f) }
    val currentOnConsumed by rememberUpdatedState(onConsumed)
    LaunchedEffect(runKey) {
        try {
            currentOnConsumed(runKey)
            withFrameNanos { }
            if (beatMs > 0L) delay(beatMs)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = MetroTurnstileEaseOut)
            )
        } finally {
            withContext(NonCancellable) {
                progress.snapTo(1f)
            }
        }
    }

    this.graphicsLayer {
        val p = progress.value
        if (p < 0.999f) {
            alpha = (p / 0.16f).coerceIn(0f, 1f)
            when (motionConfig.animationType) {
                MetroAnimationType.FADE -> Unit
                MetroAnimationType.CLASSIC -> {
                    translationX = (1f - p) * (36f * density)
                }
                MetroAnimationType.ZOOM -> {
                    val scale = 0.92f + 0.08f * p
                    scaleX = scale
                    scaleY = scale
                }
                MetroAnimationType.TURNSTILE -> {
                    rotationY = (1f - p) * TURNSTILE_LAUNCH_ANGLE_DEG
                    translationX = (1f - p) * (24f * density)
                    cameraDistance = TURNSTILE_CAMERA_DISTANCE * density
                    transformOrigin = TransformOrigin(-0.1f, 0.5f)
                }
            }
        }
    }
}

/**
 * Classic Windows Phone 3D Touch Tilt effect:
 * Pressing near any corner or edge tilts the tile/row in 3D space and depresses slightly.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.metroTilt(
    enabled: Boolean = true,
    maxTiltDegrees: Float = 10f,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
): Modifier = composed {
    val globalEnabled = LocalMetroAnimationsEnabled.current
    val hapticsEnabled = LocalMetroHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    val motionConfig = LocalMetroMotionConfig.current
    val overallSpeed = motionConfig.effectiveOverallSpeed()
    val animationsActive = enabled && globalEnabled && motionConfig.enabled && overallSpeed > 0.01f
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val hasClickHandler = onClick != null || onLongClick != null
    val interactionSource = remember { MutableInteractionSource() }

    if (!animationsActive) {
        return@composed if (hasClickHandler) {
            this.combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onLongClick = if (onLongClick != null) ({ currentOnLongClick?.invoke() }) else null,
                onClick = {
                    if (currentHapticsEnabled && currentOnClick != null) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    currentOnClick?.invoke()
                }
            )
        } else {
            this
        }
    }

    val sizeRef = remember { IntArray(2) }
    val targetTilt = remember { FloatArray(2) }
    val pressProgress = remember { Animatable(0f) }

    val pressDurationMs = motionConfig.scaleDuration(110)
    val releaseHoldMs = motionConfig.scaleDelay(TILT_RELEASE_HOLD_MS)
    val releaseDurationMs = motionConfig.scaleDuration(140)

    LaunchedEffect(interactionSource, pressDurationMs, releaseHoldMs, releaseDurationMs) {
        interactionSource.interactions.collectLatest { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    if (pressDurationMs <= 0) {
                        pressProgress.snapTo(1f)
                    } else {
                        pressProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = pressDurationMs, easing = MetroEaseOut)
                        )
                    }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    if (pressProgress.value < 0.9f) {
                        if (pressDurationMs <= 0) {
                            pressProgress.snapTo(1f)
                        } else {
                            val remainingMs = ((1f - pressProgress.value) * pressDurationMs)
                                .toInt()
                                .coerceAtLeast(16)
                            pressProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = remainingMs, easing = MetroEaseOut)
                            )
                        }
                    }
                    if (releaseHoldMs > 0L) delay(releaseHoldMs)
                    if (releaseDurationMs <= 0) {
                        pressProgress.snapTo(0f)
                    } else {
                        pressProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = releaseDurationMs, easing = MetroEaseOut)
                        )
                    }
                }
            }
        }
    }

    val base = this
        .metroTurnstileItem()
        .onSizeChanged {
            sizeRef[0] = it.width
            sizeRef[1] = it.height
        }
        .pointerInput(enabled, maxTiltDegrees) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val w = sizeRef[0].coerceAtLeast(1).toFloat()
                val h = sizeRef[1].coerceAtLeast(1).toFloat()
                val nx = ((down.position.x / w) - 0.5f) * 2f
                val ny = ((down.position.y / h) - 0.5f) * 2f
                targetTilt[0] = -ny * maxTiltDegrees
                targetTilt[1] = nx * maxTiltDegrees
            }
        }
        .let { mod ->
            if (hasClickHandler) {
                mod.combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    onLongClick = if (onLongClick != null) ({ currentOnLongClick?.invoke() }) else null,
                    onClick = {
                        if (currentHapticsEnabled && currentOnClick != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        currentOnClick?.invoke()
                    }
                )
            } else {
                mod
            }
        }

    base.graphicsLayer {
        val p = pressProgress.value
        if (p > 0.001f) {
            cameraDistance = 14f * density
            rotationX = targetTilt[0] * p
            rotationY = targetTilt[1] * p
            val s = 1f - 0.02f * p
            scaleX = s
            scaleY = s
        }
    }
}

/**
 * Synchronized layered Turnstile Feather entrance:
 * - Under [MetroAnimationType.TURNSTILE], up to 16 rows (index <= 15) add a subtle mirrored
 *   left-edge tilt + glide (right-to-left on forward enter, left-to-right on back enter)
 *   driven from the single shared [LocalMetroTurnstileEnterProgress] clock on top of the
 *   deep whole-page Turnstile hinge.
 * - Exits under [MetroAnimationType.TURNSTILE] swing as one solid whole page.
 * - Short-circuits immediately when disabled or index > 15 and detaches graphicsLayer when settled.
 */
fun Modifier.metroListEntrance(
    index: Int,
    enabled: Boolean = true,
    initialDelayMs: Long = 0L,
    isSelectedExitItem: Boolean = false
): Modifier {
    val withExitItem = this.metroTurnstileItem()
    if (!enabled || index > MAX_FEATHER_INDEX) return withExitItem
    return withExitItem.composed {
        val globalEnabled = LocalMetroAnimationsEnabled.current
        val motionConfig = LocalMetroMotionConfig.current
        val turnstilePhase = LocalMetroTurnstilePhase.current
        val animationsActive = globalEnabled && motionConfig.enabled &&
            motionConfig.effectiveOverallSpeed() > 0.01f
        if (!animationsActive) return@composed this

        val animType = motionConfig.animationType
        val rowIndex = index.coerceIn(0, MAX_FEATHER_INDEX)

        if (animType == MetroAnimationType.TURNSTILE) {
            val enterProgress = LocalMetroTurnstileEnterProgress.current
            val isForward = LocalMetroTurnstileForward.current

            if (turnstilePhase != TurnstilePhase.Entering || enterProgress == null) {
                return@composed this
            }

            val rowStart = (rowIndex * FEATHER_STAGGER_FRAC).coerceAtMost(1f - FEATHER_WINDOW_FRAC)
            val targetRot = if (isForward) FEATHER_ENTER_FWD_ROTATION_DEG else FEATHER_ENTER_BACK_ROTATION_DEG
            val targetSlideDp = if (isForward) FEATHER_ENTER_FWD_SLIDE_DP else FEATHER_ENTER_BACK_SLIDE_DP

            return@composed this.graphicsLayer {
                val t = enterProgress()
                val rawT = ((t - rowStart) / FEATHER_WINDOW_FRAC).coerceIn(0f, 1f)
                if (rawT <= 0.001f) {
                    alpha = 0f
                    rotationY = targetRot
                    translationX = targetSlideDp * density
                    cameraDistance = TURNSTILE_PAGE_CAMERA_DISTANCE * density
                    transformOrigin = TransformOrigin(0f, 0.5f)
                } else if (rawT >= 0.999f) {
                    alpha = 1f
                    rotationY = 0f
                    translationX = 0f
                } else {
                    val rp = TurnstileDecelerateEasing.transform(rawT)
                    alpha = (rawT / FEATHER_ALPHA_RAMP_FRAC).coerceIn(0f, 1f)
                    rotationY = targetRot * (1f - rp)
                    translationX = targetSlideDp * density * (1f - rp)
                    cameraDistance = TURNSTILE_PAGE_CAMERA_DISTANCE * density
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
            }
        }

        var hasAnimated by rememberSaveable { mutableStateOf(false) }
        val startedIdle = remember { turnstilePhase == TurnstilePhase.Idle }
        val delayMs = motionConfig.scaleDelay(initialDelayMs + rowIndex * FEATHER_STAGGER_MS, isPage = true)
        val durationMs = motionConfig.scaleDuration(FEATHER_DURATION_MS, isPage = true)
        val exitDelayMs = motionConfig.scaleDelay(
            rowIndex * FEATHER_STAGGER_MS + if (isSelectedExitItem) FEATHER_CONTINUUM_DELAY_MS else 0L,
            isPage = true
        )
        val exitDurationMs = motionConfig.scaleDuration(FEATHER_EXIT_DURATION_MS, isPage = true)

        val progress = remember { Animatable(if (hasAnimated || startedIdle) 1f else 0f) }
        val exitProgress = remember { Animatable(0f) }

        LaunchedEffect(animationsActive, turnstilePhase) {
            when (turnstilePhase) {
                TurnstilePhase.PreEnter -> {
                    exitProgress.snapTo(0f)
                    if (!hasAnimated && !startedIdle) {
                        progress.snapTo(0f)
                    }
                }
                TurnstilePhase.Exiting -> {
                    if (progress.value < 1f) {
                        progress.snapTo(1f)
                    }
                    exitProgress.snapTo(0f)
                    if (exitDurationMs > 0) {
                        if (exitDelayMs > 0L) delay(exitDelayMs)
                        exitProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = exitDurationMs,
                                easing = TurnstileAccelerateEasing
                            )
                        )
                    }
                }
                TurnstilePhase.Idle -> {
                    exitProgress.snapTo(0f)
                    if (!hasAnimated || progress.value < 1f) {
                        progress.snapTo(1f)
                        hasAnimated = true
                    }
                }
                TurnstilePhase.Entering, null -> {
                    exitProgress.snapTo(0f)
                    if (!hasAnimated && !startedIdle) {
                        if (durationMs <= 0) {
                            progress.snapTo(1f)
                            hasAnimated = true
                        } else {
                            if (delayMs > 0L) {
                                withFrameNanos { }
                                delay(delayMs)
                            }
                            progress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = durationMs, easing = MetroTurnstileEaseOut)
                            )
                            hasAnimated = true
                        }
                    }
                }
            }
        }

        this.graphicsLayer {
            val ep = exitProgress.value
            val p = progress.value
            if (ep > 0.001f) {
                alpha = if (animType == MetroAnimationType.FADE) {
                    (1f - ep).coerceIn(0f, 1f)
                } else {
                    (1f - ((ep - 0.72f) / 0.28f)).coerceIn(0f, 1f)
                }
                when (animType) {
                    MetroAnimationType.CLASSIC -> {
                        translationX = -ep * (36f * density)
                    }
                    MetroAnimationType.ZOOM -> {
                        val s = 1f - 0.06f * ep
                        scaleX = s
                        scaleY = s
                    }
                    MetroAnimationType.TURNSTILE,
                    MetroAnimationType.FADE -> Unit
                }
            } else if (p < 0.999f) {
                alpha = if (animType == MetroAnimationType.FADE) {
                    p
                } else {
                    (p / 0.18f).coerceIn(0f, 1f)
                }
                when (animType) {
                    MetroAnimationType.CLASSIC -> {
                        translationX = (1f - p) * (36f * density)
                    }
                    MetroAnimationType.ZOOM -> {
                        val s = 0.94f + 0.06f * p
                        scaleX = s
                        scaleY = s
                    }
                    MetroAnimationType.TURNSTILE,
                    MetroAnimationType.FADE -> Unit
                }
            }
        }
    }
}

/**
 * Windows Phone 8.1 AppBar launch entrance:
 * Rises cleanly upward from the bottom edge after the main Turnstile Feather begins.
 */
fun Modifier.metroAppBarEntrance(
    initialDelayMs: Long = 240L,
    enabled: Boolean = true
): Modifier = composed {
    val globalEnabled = LocalMetroAnimationsEnabled.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = enabled && globalEnabled && motionConfig.enabled &&
        motionConfig.effectiveOverallSpeed() > 0.01f
    var hasAnimated by rememberSaveable { mutableStateOf(!animationsActive) }
    if (hasAnimated || !animationsActive) return@composed this

    val delayMs = motionConfig.scaleDelay(initialDelayMs, isLaunch = true)
    val durationMs = motionConfig.scaleDuration(360, isLaunch = true)
    if (durationMs <= 0) return@composed this

    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        if (delayMs > 0L) delay(delayMs)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = MetroTurnstileEaseOut)
        )
        hasAnimated = true
    }

    this.graphicsLayer {
        val p = progress.value
        if (p < 0.999f) {
            alpha = (p / 0.25f).coerceIn(0f, 1f)
            if (motionConfig.animationType != MetroAnimationType.FADE) {
                translationY = (1f - p) * (60f * density)
            }
        }
    }
}
