package com.melody.app.ui.metro

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melody.app.data.db.PlaylistEntity
import com.melody.app.data.db.TrackEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val HOLD_DELAY_MS = 180L
private const val HAIRLINE_EXPAND_MS = 280
private const val RECEDE_OPEN_MS = 180
private const val RECEDE_SCALE = 0.95f
private const val SCRIM_MAX_ALPHA = 0.78f
private const val UNFOLD_DELAY_MS = 140L
private const val UNFOLD_DURATION_MS = 160
private const val DISMISS_FADE_MS = 110
private const val DISMISS_SLIDE_UP_MS = 200
private const val DISMISS_RESTORE_MS = 180
private val UNFOLD_EASING = CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f)
private val SLIDE_UP_EASING = CubicBezierEasing(0.45f, 0.0f, 0.85f, 0.55f)

data class MetroMenuOption(
    val label: String,
    val onClick: () -> Unit
)

data class MetroContextMenuRequest(
    val anchorBounds: Rect,
    val anchorContent: @Composable () -> Unit,
    val actions: List<MetroMenuOption>
)

interface MetroContextMenuController {
    fun showContextMenu(
        anchorBounds: Rect,
        anchorContent: @Composable () -> Unit,
        actions: List<MetroMenuOption>
    )

    fun dismiss()
}

val LocalMetroContextMenuController = compositionLocalOf<MetroContextMenuController?> { null }

private class AnchorBoundsHolder(var rect: Rect = Rect.Zero)

/**
 * Shared Windows Phone 8 overlay host coordinating:
 * - "root content": the main app container (`TurnstileTransition`, `MetroMiniPlayer`, and `MetroAppBar`).
 * - "scrim": the full-screen `Color.Black` dim layer.
 * - "context menu": the long-press action panel.
 * - "anchor row": the pressed list item rendered above the scrim.
 * - "hairline": the `1.5.dp` horizontal press-hold line.
 * - "update window": the centered Update Available overlay.
 */
@Composable
fun MetroOverlayHost(
    updateWindowVisible: Boolean = false,
    onDismissUpdateWindow: () -> Unit = {},
    updateWindowContent: (@Composable (dismissWithAction: (() -> Unit) -> Unit) -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = LocalMetroColors.current
    val animationsEnabled = LocalMetroAnimationsEnabled.current && LocalMetroMotionConfig.current.enabled
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val bgProgress = remember { Animatable(0f) }
    val panelUnfold = remember { Animatable(0f) }
    val panelAlpha = remember { Animatable(1f) }
    val updateSlideOut = remember { Animatable(0f) }

    var activeContextMenu by remember { mutableStateOf<MetroContextMenuRequest?>(null) }
    var mountedUpdateWindow by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    var openJob by remember { mutableStateOf<Job?>(null) }
    var dismissJob by remember { mutableStateOf<Job?>(null) }
    val hostBoundsHolder = remember { AnchorBoundsHolder() }

    val isAnyOverlayVisible = activeContextMenu != null || mountedUpdateWindow

    fun launchOpen() {
        openJob?.cancel()
        dismissJob?.cancel()
        isDismissing = false
        openJob = scope.launch {
            var completed = false
            try {
                panelUnfold.snapTo(0f)
                panelAlpha.snapTo(1f)
                updateSlideOut.snapTo(0f)
                if (!animationsEnabled) {
                    bgProgress.snapTo(1f)
                    panelUnfold.snapTo(1f)
                } else {
                    coroutineScope {
                        launch {
                            bgProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = RECEDE_OPEN_MS, easing = FastOutSlowInEasing)
                            )
                        }
                        launch {
                            delay(UNFOLD_DELAY_MS)
                            panelUnfold.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = UNFOLD_DURATION_MS, easing = UNFOLD_EASING)
                            )
                        }
                    }
                }
                completed = true
            } finally {
                if (openJob === coroutineContext[Job] && !completed && !isDismissing) {
                    withContext(NonCancellable) {
                        bgProgress.snapTo(0f)
                        panelUnfold.snapTo(0f)
                        panelAlpha.snapTo(1f)
                        updateSlideOut.snapTo(0f)
                        activeContextMenu = null
                        mountedUpdateWindow = false
                    }
                }
            }
        }
    }

    fun launchDismiss(onComplete: (() -> Unit)? = null) {
        if (!isAnyOverlayVisible || isDismissing) return
        isDismissing = true
        openJob?.cancel()
        dismissJob?.cancel()
        dismissJob = scope.launch {
            val isUpdateDismiss = mountedUpdateWindow
            try {
                if (!animationsEnabled) {
                    if (isUpdateDismiss) {
                        updateSlideOut.snapTo(1f)
                    } else {
                        panelAlpha.snapTo(0f)
                    }
                    bgProgress.snapTo(0f)
                } else {
                    // Slide up the top-anchored update panel; fade out context menu
                    coroutineScope {
                        launch {
                            if (isUpdateDismiss) {
                                updateSlideOut.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = DISMISS_SLIDE_UP_MS, easing = SLIDE_UP_EASING)
                                )
                            } else {
                                panelAlpha.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(durationMillis = DISMISS_FADE_MS, easing = LinearEasing)
                                )
                            }
                        }
                        launch {
                            bgProgress.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(
                                    durationMillis = if (isUpdateDismiss) DISMISS_SLIDE_UP_MS else DISMISS_RESTORE_MS,
                                    easing = FastOutSlowInEasing
                                )
                            )
                        }
                    }
                }
            } finally {
                if (dismissJob === coroutineContext[Job]) {
                    withContext(NonCancellable) {
                        bgProgress.snapTo(0f)
                        panelUnfold.snapTo(0f)
                        panelAlpha.snapTo(1f)
                        updateSlideOut.snapTo(0f)
                        activeContextMenu = null
                        mountedUpdateWindow = false
                        isDismissing = false
                        onComplete?.invoke()
                    }
                }
            }
        }
    }

    LaunchedEffect(updateWindowVisible) {
        if (updateWindowVisible && !mountedUpdateWindow) {
            activeContextMenu = null
            mountedUpdateWindow = true
            launchOpen()
        } else if (!updateWindowVisible && mountedUpdateWindow && !isDismissing) {
            launchDismiss()
        }
    }

    val controller = remember {
        object : MetroContextMenuController {
            override fun showContextMenu(
                anchorBounds: Rect,
                anchorContent: @Composable () -> Unit,
                actions: List<MetroMenuOption>
            ) {
                if (actions.isEmpty() || anchorBounds.width <= 0f || anchorBounds.height <= 0f) return
                mountedUpdateWindow = false
                activeContextMenu = MetroContextMenuRequest(
                    anchorBounds = anchorBounds,
                    anchorContent = anchorContent,
                    actions = actions
                )
                launchOpen()
            }

            override fun dismiss() {
                launchDismiss()
            }
        }
    }

    BackHandler(enabled = isAnyOverlayVisible) {
        launchDismiss(onComplete = if (mountedUpdateWindow) onDismissUpdateWindow else null)
    }

    CompositionLocalProvider(LocalMetroContextMenuController provides controller) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { hostBoundsHolder.rect = it.boundsInRoot() }
        ) {
            // Root content (TurnstileTransition, MetroMiniPlayer, and MetroAppBar)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = bgProgress.value
                        val scale = 1f - (1f - RECEDE_SCALE) * p
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    }
            ) {
                content()
            }

            // Scrim above the root content (opacity driven purely in draw phase — zero host recompositions)
            if (isAnyOverlayVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = bgProgress.value
                        }
                        .background(Color.Black.copy(alpha = SCRIM_MAX_ALPHA))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            launchDismiss(onComplete = if (mountedUpdateWindow) onDismissUpdateWindow else null)
                        }
                )
            }

            // Context menu + anchor row above the scrim
            val req = activeContextMenu
            if (req != null) {
                val panelBackground = if (colors.isDark) Color(0xFF1A1A1A) else Color(0xFFFFFFFF)
                val panelTextColor = if (colors.isDark) Color(0xFFFFFFFF) else Color(0xFF111111)
                val itemStyle = MaterialTheme.typography.headlineSmall
                val bottomInsetPx = WindowInsets.navigationBars.getBottom(density)
                val isCompactLandscape = rememberIsCompactLandscape()

                if (isCompactLandscape) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(min = 280.dp, max = 340.dp)
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                                    scaleY = panelUnfold.value
                                    alpha = panelAlpha.value
                                }
                                .border(1.5.dp, colors.onBackground, RectangleShape)
                                .background(panelBackground, RectangleShape)
                                .verticalScroll(rememberScrollState())
                        ) {
                            ContextMenuPanelContent(
                                actions = req.actions,
                                panelBackground = panelBackground,
                                panelTextColor = panelTextColor,
                                itemStyle = itemStyle,
                                animationsEnabled = animationsEnabled,
                                onActionTap = { action ->
                                    action.onClick()
                                    launchDismiss()
                                }
                            )
                        }
                    }
                } else {
                SubcomposeLayout(modifier = Modifier.fillMaxSize()) { constraints ->
                    val hostBounds = hostBoundsHolder.rect
                    val anchorTopPx = (req.anchorBounds.top - hostBounds.top).roundToInt()
                    val anchorBottomPx = (req.anchorBounds.bottom - hostBounds.top).roundToInt()
                    val anchorLeftPx = (req.anchorBounds.left - hostBounds.left).roundToInt()
                    val anchorWidthPx = req.anchorBounds.width.roundToInt().coerceAtLeast(1)
                    val anchorHeightPx = req.anchorBounds.height.roundToInt().coerceAtLeast(1)

                    val menuProbePlaceables = subcompose("context_menu_probe") {
                        ContextMenuPanelContent(
                            actions = req.actions,
                            panelBackground = panelBackground,
                            panelTextColor = panelTextColor,
                            itemStyle = itemStyle,
                            animationsEnabled = animationsEnabled,
                            onActionTap = { action ->
                                action.onClick()
                                launchDismiss()
                            }
                        )
                    }.map {
                        it.measure(
                            constraints.copy(
                                minWidth = constraints.maxWidth,
                                maxWidth = constraints.maxWidth,
                                minHeight = 0
                            )
                        )
                    }
                    val menuHeightPx = menuProbePlaceables.maxOfOrNull { it.height } ?: 0
                    val availableBelow = constraints.maxHeight - anchorBottomPx - bottomInsetPx
                    val opensBelow = availableBelow >= menuHeightPx

                    val menuPlaceables = subcompose("context_menu_panel") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0.5f, if (opensBelow) 0f else 1f)
                                    scaleY = panelUnfold.value
                                    alpha = panelAlpha.value
                                }
                        ) {
                            ContextMenuPanelContent(
                                actions = if (opensBelow) req.actions else req.actions.asReversed(),
                                panelBackground = panelBackground,
                                panelTextColor = panelTextColor,
                                itemStyle = itemStyle,
                                animationsEnabled = animationsEnabled,
                                onActionTap = { action ->
                                    action.onClick()
                                    launchDismiss()
                                }
                            )
                        }
                    }.map {
                        it.measure(
                            constraints.copy(
                                minWidth = constraints.maxWidth,
                                maxWidth = constraints.maxWidth,
                                minHeight = 0
                            )
                        )
                    }

                    val anchorRowPlaceables = subcompose("anchor_row") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.background)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        scaleX = 1f
                                        scaleY = 1f
                                        alpha = 1f
                                    }
                            ) {
                                SubcomposeLayout(modifier = Modifier.fillMaxWidth()) { innerConstraints ->
                                    val contentPlaceables = subcompose("anchor_inner") {
                                        req.anchorContent()
                                    }.map {
                                        it.measure(
                                            Constraints.fixed(
                                                width = anchorWidthPx,
                                                height = anchorHeightPx
                                            )
                                        )
                                    }
                                    layout(innerConstraints.maxWidth, anchorHeightPx) {
                                        contentPlaceables.forEach { it.placeRelative(anchorLeftPx, 0) }
                                    }
                                }
                            }
                            // Full-width 1.5dp hairline on the edge facing the context menu
                            Box(
                                modifier = Modifier
                                    .align(if (opensBelow) Alignment.BottomCenter else Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(1.5.dp)
                                    .background(colors.onBackground)
                            )
                        }
                    }.map {
                        it.measure(
                            Constraints.fixed(
                                width = constraints.maxWidth,
                                height = anchorHeightPx
                            )
                        )
                    }

                    layout(constraints.maxWidth, constraints.maxHeight) {
                        anchorRowPlaceables.forEach { it.placeRelative(0, anchorTopPx) }
                        val menuY = if (opensBelow) {
                            anchorBottomPx
                        } else {
                            (anchorTopPx - menuHeightPx).coerceAtLeast(0)
                        }
                        menuPlaceables.forEach { it.placeRelative(0, menuY) }
                    }
                }
                }
            }

            // Update window anchored to top edge inside MetroOverlayHost (WP8 MessageBox style)
            if (mountedUpdateWindow && updateWindowContent != null) {
                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0.5f, 0f)
                                scaleY = panelUnfold.value
                                translationY = -size.height * updateSlideOut.value
                                alpha = panelAlpha.value
                            }
                    ) {
                        updateWindowContent { afterDismiss ->
                            launchDismiss(onComplete = afterDismiss)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextMenuPanelContent(
    actions: List<MetroMenuOption>,
    panelBackground: Color,
    panelTextColor: Color,
    itemStyle: androidx.compose.ui.text.TextStyle,
    animationsEnabled: Boolean,
    onActionTap: (MetroMenuOption) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(panelBackground, RectangleShape)
            .padding(vertical = 14.dp)
    ) {
        actions.forEach { action ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .metroTilt(
                        enabled = animationsEnabled,
                        onClick = { onActionTap(action) }
                    )
                    .padding(horizontal = 24.dp, vertical = 10.dp)
            ) {
                Text(
                    text = action.label.lowercase(),
                    style = itemStyle,
                    color = panelTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Long-press anchor modifier for Metro list rows and grid tiles:
 * - Records bounds in root via non-state holder (zero scroll recomposition).
 * - Waits [HOLD_DELAY_MS], then expands a centered 1.5dp hairline over [HAIRLINE_EXPAND_MS].
 * - Cancels cleanly if pointer lifts or moves beyond touchSlop so LazyColumn/HorizontalPager scrolling stays unhindered.
 * - Triggers haptic feedback and opens the context menu in [MetroOverlayHost] on completion.
 */
fun Modifier.metroContextMenuAnchor(
    enabled: Boolean = true,
    actions: () -> List<MetroMenuOption>,
    anchorContent: @Composable () -> Unit
): Modifier = composed {
    if (!enabled) return@composed this

    val controller = LocalMetroContextMenuController.current
    val haptics = rememberMetroHaptics()
    val colors = LocalMetroColors.current
    val animationsEnabled = LocalMetroAnimationsEnabled.current && LocalMetroMotionConfig.current.enabled
    val scope = rememberCoroutineScope()
    val boundsHolder = remember { AnchorBoundsHolder() }
    val hairlineProgress = remember { Animatable(0f) }
    val currentActions by rememberUpdatedState(actions)
    val currentAnchorContent by rememberUpdatedState(anchorContent)

    this
        .onGloballyPositioned { coords ->
            boundsHolder.rect = coords.boundsInRoot()
        }
        .pointerInput(enabled, controller, animationsEnabled) {
            if (controller == null) return@pointerInput
            val touchSlop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val downPos = down.position

                // Phase 1: wait HOLD_DELAY_MS without blocking scroll
                val cancelledDuringDelay = withTimeoutOrNull(HOLD_DELAY_MS) {
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed || change.isConsumed ||
                            (change.position - downPos).getDistance() > touchSlop
                        ) {
                            return@withTimeoutOrNull true
                        }
                    }
                    true
                }

                if (cancelledDuringDelay == true) {
                    if (hairlineProgress.value > 0f) {
                        scope.launch { hairlineProgress.snapTo(0f) }
                    }
                    return@awaitEachGesture
                }

                // Phase 2: expand 1.5dp hairline from center over HAIRLINE_EXPAND_MS
                val triggered = if (!animationsEnabled) {
                    scope.launch { hairlineProgress.snapTo(1f) }
                    true
                } else {
                    val expandJob = scope.launch {
                        hairlineProgress.snapTo(0f)
                        hairlineProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = HAIRLINE_EXPAND_MS, easing = LinearEasing)
                        )
                    }
                    val cancelledDuringExpand = withTimeoutOrNull(HAIRLINE_EXPAND_MS.toLong()) {
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed || change.isConsumed ||
                                (change.position - downPos).getDistance() > touchSlop
                            ) {
                                return@withTimeoutOrNull true
                            }
                        }
                        true
                    }
                    if (cancelledDuringExpand == true) {
                        expandJob.cancel()
                        false
                    } else {
                        true
                    }
                }

                scope.launch { hairlineProgress.snapTo(0f) }

                if (triggered) {
                    val menuActions = currentActions()
                    if (menuActions.isNotEmpty()) {
                        haptics.longPress()
                        controller.showContextMenu(
                            anchorBounds = boundsHolder.rect,
                            anchorContent = currentAnchorContent,
                            actions = menuActions
                        )
                    }
                    // Consume pointer events until finger lifts so metroTilt onClick doesn't fire
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            }
        }
        .drawWithContent {
            drawContent()
            val p = hairlineProgress.value
            if (p > 0.001f) {
                val strokePx = 1.5.dp.toPx()
                val lineWidth = size.width * p
                val startX = (size.width - lineWidth) * 0.5f
                drawRect(
                    color = colors.onBackground,
                    topLeft = Offset(startX, size.height - strokePx),
                    size = Size(lineWidth, strokePx)
                )
            }
        }
}

@Composable
fun MetroAddToPlaylistDialog(
    playlists: List<PlaylistEntity>,
    trackCountLabel: String,
    onSelectPlaylist: (PlaylistEntity) -> Unit,
    onCreateNewPlaylist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    var newName by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .metroSwivelEntrance(enabled = motionConfig.enabled)
                .border(2.dp, colors.accent)
                .background(colors.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "add $trackCountLabel to playlist",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground
            )

            if (playlists.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(playlists, key = { it.id }) { pl ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceElevated)
                                .clickable {
                                    onSelectPlaylist(pl)
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                placeholder = { Text("or create new playlist") },
                singleLine = true,
                shape = RectangleShape,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MetroButton(
                    text = "cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                MetroButton(
                    text = "create & add",
                    accent = true,
                    enabled = newName.isNotBlank(),
                    onClick = {
                        onCreateNewPlaylist(newName.trim())
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun MetroTrackInfoDialog(
    track: TrackEntity,
    onDismiss: () -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val totalSec = (track.durationMs / 1000L).coerceAtLeast(0L)
    val durText = "%d:%02d".format(totalSec / 60L, totalSec % 60L)
    val rows = remember(track) {
        listOf(
            "Title" to track.title,
            "Artist" to track.artist,
            "Album" to track.album,
            "Format" to "${track.format} · ${track.bitDepth}-bit / ${track.sampleRateHz / 1000f} kHz",
            "Bitrate" to if (track.bitrateKbps > 0) "${track.bitrateKbps} kbps" else "Lossless / VBR",
            "Duration" to durText,
            "Folder" to track.folderPath
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .metroSwivelEntrance(enabled = motionConfig.enabled)
                .border(2.dp, colors.accent)
                .background(colors.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "track info",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground
            )
            rows.forEach { (k, v) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(k.uppercase(), style = MaterialTheme.typography.labelMedium, color = colors.accent)
                    Text(v, style = MaterialTheme.typography.bodyMedium, color = colors.onBackground)
                }
            }
            MetroButton(
                text = "close",
                accent = true,
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
