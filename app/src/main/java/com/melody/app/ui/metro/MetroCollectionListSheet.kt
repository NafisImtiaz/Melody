package com.melody.app.ui.metro

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
 * Optional items on Home Panorama's Collection hub that the user can show/hide.
 * Core library categories (albums, artists, tracks, genres, playlists) always remain visible.
 */
enum class HomeCollectionOptionalItem(
    val key: String,
    val label: String,
    val subtitle: String
) {
    RECENTLY_PLAYED(
        key = "recently_played",
        label = "recently played",
        subtitle = "Show recently played history (app bar button stays active)"
    ),
    MOST_PLAYED(
        key = "most_played",
        label = "most played",
        subtitle = "Show tracks ranked by play count"
    ),
    FAVORITES(
        key = "favorites",
        label = "favorites",
        subtitle = "Show favorites in collection (app bar button stays active)"
    ),
    FOLDERS(
        key = "folders",
        label = "folders",
        subtitle = "Show storage folders in collection"
    );

    companion object {
        val validKeys: Set<String> = entries.map { it.key }.toSet()
    }
}

/**
 * Windows Phone 8.1 Metro bottom sheet (portrait) / right-docked side panel (compact landscape)
 * for customizing optional items in Home Panorama's Collection list.
 * Changes apply immediately as each switch is toggled.
 */
@Composable
fun MetroCollectionListSheet(
    hiddenItems: Set<String>,
    onSetItemVisible: (itemKey: String, visible: Boolean) -> Unit,
    onDismissRequest: () -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val isFadeOnly = motionConfig.animationType == MetroAnimationType.FADE
    val isCompactLandscape = rememberIsCompactLandscape()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val totalOptional = HomeCollectionOptionalItem.entries.size
    val hiddenCount = HomeCollectionOptionalItem.entries.count { it.key in hiddenItems }
    val shownCount = totalOptional - hiddenCount

    val sheetSizePx = remember { floatArrayOf(0f, 0f) }
    val fallbackHeightPx = with(density) { 420.dp.toPx() }
    val fallbackWidthPx = with(density) { 420.dp.toPx() }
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

    fun dismissAnimated() {
        if (isClosing) return
        isClosing = true
        if (!animationsActive) {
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
            // Header Row
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "collection list",
                    style = if (isCompactLandscape) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (hiddenCount == 0) "all shown" else "$shownCount of $totalOptional shown",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (hiddenCount > 0) colors.accent else colors.onBackgroundMuted,
                    maxLines = 1
                )
            }

            // Scrollable toggle list
            Column(
                verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 10.dp else 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .graphicsLayer {
                        if (!isFadeOnly) {
                            translationY = (1f - innerProgress.value) * innerOffsetPx
                        }
                        alpha = innerProgress.value
                    }
            ) {
                HomeCollectionOptionalItem.entries.forEach { item ->
                    val isVisible = item.key !in hiddenItems
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                onSetItemVisible(item.key, !isVisible)
                            }
                            .padding(vertical = 2.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = item.label,
                                style = MetroSettingTitleStyle,
                                color = colors.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onBackgroundMuted
                            )
                        }
                        MetroToggleSwitch(
                            checked = isVisible,
                            onCheckedChange = { onSetItemVisible(item.key, it) }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.border, RectangleShape)
                )

                Text(
                    text = "Albums, artists, tracks, genres, and playlists always stay visible in Collection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onBackgroundMuted
                )
            }

            // Pinned Done button
            MetroButton(
                text = "done",
                accent = true,
                onClick = { dismissAnimated() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
            )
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
