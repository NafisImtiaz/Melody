package com.melody.app.ui.metro

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reusable Windows Phone 8.1 Metro sort sheet mirroring [MetroSleepTimerSheet]:
 * - Portrait: bottom-anchored sheet with Option A bottom-hinged rise animation.
 * - Compact landscape: right-docked side panel (~48% width) with right-hinged 3D slide-in.
 * - Hosted directly in the root overlay layer (no Android Dialog) so buttons never clip.
 */
@Composable
fun <T> MetroSortSheet(
    title: String,
    options: List<Pair<T, String>>,
    selectedOption: T,
    ascending: Boolean,
    showOrderToggle: Boolean = true,
    onApply: (T, Boolean) -> Unit,
    onDismissRequest: () -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val haptics = rememberMetroHaptics()
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val isFadeOnly = motionConfig.animationType == MetroAnimationType.FADE
    val isCompactLandscape = rememberIsCompactLandscape()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var draftOption by remember(selectedOption) { mutableStateOf(selectedOption) }
    var draftAscending by remember(ascending) { mutableStateOf(ascending) }

    val selectedLabel = remember(options, draftOption) {
        options.firstOrNull { it.first == draftOption }?.second
            ?: options.firstOrNull()?.second.orEmpty()
    }

    val sheetSizePx = remember { floatArrayOf(0f, 0f) }
    val fallbackHeightPx = with(density) { 420.dp.toPx() }
    val fallbackWidthPx = with(density) { 400.dp.toPx() }
    val innerOffsetPx = with(density) { 12.dp.toPx() }

    val sheetProgress = remember { Animatable(if (animationsActive) 0f else 1f) }
    val scrimAlpha = remember { Animatable(if (animationsActive) 0f else 0.72f) }
    val innerProgress = remember { Animatable(if (animationsActive) 0f else 1f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!animationsActive) {
            sheetProgress.snapTo(1f)
            scrimAlpha.snapTo(0.72f)
            innerProgress.snapTo(1f)
            return@LaunchedEffect
        }
        val openSheetMs = motionConfig.scaleDuration(320, isPage = false)
        val openScrimMs = motionConfig.scaleDuration(200, isPage = false)
        val innerDelayMs = motionConfig.scaleDuration(40, isPage = false).toLong()
        val innerMs = motionConfig.scaleDuration(280, isPage = false)

        coroutineScope {
            launch {
                scrimAlpha.animateTo(
                    targetValue = 0.72f,
                    animationSpec = tween(durationMillis = openScrimMs.coerceAtLeast(1), easing = MetroEaseOut)
                )
            }
            launch {
                sheetProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = openSheetMs.coerceAtLeast(1), easing = MetroTurnstileEaseOut)
                )
            }
            launch {
                if (innerDelayMs > 0L) delay(innerDelayMs)
                innerProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = innerMs.coerceAtLeast(1), easing = MetroTurnstileEaseOut)
                )
            }
        }
    }

    fun dismissAnimated(onAfterDismiss: (() -> Unit)? = null) {
        if (isClosing) return
        isClosing = true
        if (!animationsActive) {
            onAfterDismiss?.invoke()
            onDismissRequest()
            return
        }
        scope.launch {
            try {
                val closeMs = motionConfig.scaleDuration(200, isPage = false).coerceAtLeast(1)
                coroutineScope {
                    launch {
                        scrimAlpha.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = closeMs, easing = TurnstileAccelerateEasing)
                        )
                    }
                    launch {
                        sheetProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = closeMs, easing = TurnstileAccelerateEasing)
                        )
                    }
                    launch {
                        innerProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = closeMs, easing = TurnstileAccelerateEasing)
                        )
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    onAfterDismiss?.invoke()
                    onDismissRequest()
                }
            }
        }
    }

    BackHandler(enabled = !isClosing) {
        dismissAnimated()
    }

    val effectiveScrimAlpha = if (colors.isDark) scrimAlpha.value else scrimAlpha.value * 0.45f

    val sheetInnerContent: @Composable (Modifier) -> Unit = { contentModifier ->
        Column(
            verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 10.dp else 14.dp),
            modifier = contentModifier
        ) {
            // Header Row (pinned above scrollable body)
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title.lowercase(),
                    style = if (isCompactLandscape) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(10.dp))
                val summaryText = if (showOrderToggle) {
                    "$selectedLabel · ${if (draftAscending) "asc ↑" else "desc ↓"}"
                } else {
                    selectedLabel
                }
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Scrollable Middle Body
            Column(
                verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 10.dp else 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .graphicsLayer {
                        val ip = innerProgress.value
                        alpha = ip
                        if (!isFadeOnly) {
                            if (isCompactLandscape) {
                                translationX = (1f - ip) * innerOffsetPx
                            } else {
                                translationY = (1f - ip) * innerOffsetPx
                            }
                        }
                    }
            ) {
                if (showOrderToggle) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "order",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onBackgroundMuted
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            MetroSortTile(
                                label = "ascending ↑",
                                selected = draftAscending,
                                heightDp = 40,
                                onClick = { draftAscending = true },
                                modifier = Modifier.weight(1f)
                            )
                            MetroSortTile(
                                label = "descending ↓",
                                selected = !draftAscending,
                                heightDp = 40,
                                onClick = { draftAscending = false },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "sort by",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onBackgroundMuted
                    )
                    val rows = remember(options) { options.chunked(2) }
                    rows.forEach { rowItems ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            rowItems.forEach { (opt, label) ->
                                MetroSortTile(
                                    label = label.lowercase(),
                                    selected = opt == draftOption,
                                    heightDp = 46,
                                    onClick = { draftOption = opt },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Pinned Bottom Action Row (cancel / apply)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
            ) {
                MetroButton(
                    text = "cancel",
                    accent = false,
                    onClick = { dismissAnimated() },
                    modifier = Modifier.weight(1f)
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .background(colors.accent, RectangleShape)
                        .border(2.dp, colors.accent, RectangleShape)
                        .metroTilt(
                            onClick = {
                                haptics.confirm()
                                dismissAnimated {
                                    onApply(draftOption, draftAscending)
                                }
                            }
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "apply",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = effectiveScrimAlpha.coerceIn(0f, 1f)))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                dismissAnimated()
            }
    ) {
        if (isCompactLandscape) {
            // Compact landscape: right-docked Metro side panel (~48% width) sliding in from right
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .fillMaxWidth(0.48f)
                    .onSizeChanged {
                        sheetSizePx[0] = it.width.toFloat()
                        sheetSizePx[1] = it.height.toFloat()
                    }
                    .graphicsLayer {
                        val p = sheetProgress.value
                        if (isFadeOnly) {
                            alpha = p
                        } else {
                            val w = if (sheetSizePx[0] > 0f) sheetSizePx[0] else fallbackWidthPx
                            translationX = (1f - p) * w
                            rotationY = -(1f - p) * 18f
                            transformOrigin = TransformOrigin(1.0f, 0.5f)
                            cameraDistance = 12f * density.density
                        }
                    }
                    .background(colors.background, RectangleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* consume taps inside panel */ }
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Crisp 2dp vertical accent edge bar on the left side
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(colors.accent, RectangleShape)
                )
                sheetInnerContent(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 12.dp)
                )
            }
        } else {
            // Portrait: bottom-anchored WP8.1 sheet with Option A bottom-hinged rise
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged {
                        sheetSizePx[0] = it.width.toFloat()
                        sheetSizePx[1] = it.height.toFloat()
                    }
                    .graphicsLayer {
                        val p = sheetProgress.value
                        if (isFadeOnly) {
                            alpha = p
                        } else {
                            val h = if (sheetSizePx[1] > 0f) sheetSizePx[1] else fallbackHeightPx
                            translationY = (1f - p) * h
                            rotationX = (1f - p) * 18f
                            transformOrigin = TransformOrigin(0.5f, 1.0f)
                            cameraDistance = 12f * density.density
                        }
                    }
                    .background(colors.background, RectangleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* consume taps inside sheet */ }
                    .navigationBarsPadding()
            ) {
                // Crisp 2dp accent top edge bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(colors.accent, RectangleShape)
                )
                sheetInnerContent(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 20.dp)
                )
            }
        }
    }
}

@Composable
private fun MetroSortTile(
    label: String,
    selected: Boolean,
    heightDp: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val bgColor = if (selected) colors.accent else colors.surfaceElevated
    val fgColor = if (selected) colors.onAccent else colors.onBackground

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(heightDp.dp)
            .background(bgColor, RectangleShape)
            .metroTilt(onClick = onClick)
            .padding(horizontal = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
