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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melody.app.audio.DefaultSleepTimerOption
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private data class SleepTimerPreset(
    val minutes: Int,
    val label: String
)

private val SLEEP_PRESETS_ROW_1 = listOf(
    SleepTimerPreset(5, "5m"),
    SleepTimerPreset(10, "10m"),
    SleepTimerPreset(15, "15m"),
    SleepTimerPreset(30, "30m")
)

private val SLEEP_PRESETS_ROW_2 = listOf(
    SleepTimerPreset(45, "45m"),
    SleepTimerPreset(60, "1h"),
    SleepTimerPreset(90, "1h 30m")
)

/**
 * Unified Windows Phone 8.1 Metro sleep timer bottom sheet with Option A
 * bottom-hinged App-Bar rise animation, custom hours:mins stepper,
 * 7 flat preset tiles, and WP8.1 rectangular toggle switches.
 */
@Composable
fun MetroSleepTimerSheet(
    sleepTimerRemainingSec: Int,
    currentTrackRemainingSec: Int = 0,
    defaultSleepTimerOption: DefaultSleepTimerOption,
    fadeOutOnSleepTimer: Boolean,
    finishCurrentSong: Boolean,
    onToggleFadeOut: (Boolean) -> Unit,
    onToggleFinishCurrentSong: (Boolean) -> Unit,
    onStartSleepTimer: (totalMinutes: Int, finishCurrentSong: Boolean) -> Unit,
    onCancelSleepTimer: () -> Unit,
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

    val allPresetMinutes = remember {
        (SLEEP_PRESETS_ROW_1 + SLEEP_PRESETS_ROW_2).map { it.minutes }.toSet()
    }
    var selectedPresetMinutes by remember {
        mutableStateOf(
            defaultSleepTimerOption.minutes.takeIf { it in allPresetMinutes }
        )
    }
    var usingCustomTimer by remember { mutableStateOf(false) }
    var customHoursText by remember { mutableStateOf("") }
    var customMinsText by remember { mutableStateOf("") }

    val customHours = customHoursText.toIntOrNull()?.coerceIn(0, 12) ?: 0
    val customMins = customMinsText.toIntOrNull()?.coerceIn(0, 60) ?: 0
    val customTotalMinutes = customHours * 60 + customMins
    val effectiveMinutes = if (usingCustomTimer) customTotalMinutes else (selectedPresetMinutes ?: 0)
    val canStart = effectiveMinutes > 0 || (finishCurrentSong && currentTrackRemainingSec > 0)

    val sheetSizePx = remember { floatArrayOf(0f, 0f) }
    val fallbackHeightPx = with(density) { 480.dp.toPx() }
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
                    text = "sleep timer",
                    style = if (isCompactLandscape) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val headerStatusText = when {
                    sleepTimerRemainingSec > 0 -> formatSleepRemaining(sleepTimerRemainingSec)
                    finishCurrentSong && currentTrackRemainingSec > 0 -> "song: ${formatSleepRemaining(currentTrackRemainingSec)}"
                    else -> "not active"
                }
                val headerStatusActive = sleepTimerRemainingSec > 0 || (finishCurrentSong && currentTrackRemainingSec > 0)
                Text(
                    text = headerStatusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (headerStatusActive) colors.accent else colors.onBackgroundMuted,
                    maxLines = 1
                )
            }

            // Scrollable Middle Body (custom timer box + presets + toggles)
            Column(
                verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 10.dp else 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                // 1) Custom Timer Box
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 6.dp else 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface, RectangleShape)
                        .border(
                            1.dp,
                            if (usingCustomTimer) colors.accent else colors.border,
                            RectangleShape
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            usingCustomTimer = true
                            selectedPresetMinutes = null
                        }
                        .padding(if (isCompactLandscape) 10.dp else 12.dp)
                ) {
                    Text(
                        text = "custom timer",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (usingCustomTimer) colors.accent else colors.onBackgroundMuted
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SleepTimerUnitStepper(
                            text = customHoursText,
                            unitLabel = "hours",
                            maxValue = 12,
                            isActiveSource = usingCustomTimer,
                            onActivateCustom = {
                                usingCustomTimer = true
                                selectedPresetMinutes = null
                            },
                            onDecrement = {
                                usingCustomTimer = true
                                selectedPresetMinutes = null
                                val next = (customHours - 1).coerceAtLeast(0)
                                customHoursText = if (next == 0) "" else next.toString()
                            },
                            onIncrement = {
                                usingCustomTimer = true
                                selectedPresetMinutes = null
                                val next = (customHours + 1).coerceAtMost(12)
                                customHoursText = next.toString()
                            },
                            onTextChange = { raw ->
                                usingCustomTimer = true
                                selectedPresetMinutes = null
                                val digits = raw.filter { it.isDigit() }.take(2)
                                customHoursText = if (digits.isEmpty()) {
                                    ""
                                } else {
                                    val clamped = (digits.toIntOrNull() ?: 0).coerceIn(0, 12)
                                    if (clamped == 0) "" else clamped.toString()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = ":",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (usingCustomTimer) colors.onBackground else colors.onBackgroundDisabled
                        )
                        SleepTimerUnitStepper(
                            text = customMinsText,
                            unitLabel = "mins",
                            maxValue = 60,
                            isActiveSource = usingCustomTimer,
                            onActivateCustom = {
                                usingCustomTimer = true
                                selectedPresetMinutes = null
                            },
                            onDecrement = {
                                usingCustomTimer = true
                                selectedPresetMinutes = null
                                val next = if (customMins == 0) 60 else ((customMins - 1) / 5) * 5
                                customMinsText = if (next == 0) "" else next.toString()
                            },
                            onIncrement = {
                                usingCustomTimer = true
                                selectedPresetMinutes = null
                                val next = if (customMins >= 60) 0 else ((customMins / 5) + 1) * 5
                                val clamped = next.coerceAtMost(60)
                                customMinsText = if (clamped == 0) "" else clamped.toString()
                            },
                            onTextChange = { raw ->
                                usingCustomTimer = true
                                selectedPresetMinutes = null
                                val digits = raw.filter { it.isDigit() }.take(2)
                                customMinsText = if (digits.isEmpty()) {
                                    ""
                                } else {
                                    val clamped = (digits.toIntOrNull() ?: 0).coerceIn(0, 60)
                                    if (clamped == 0) "" else clamped.toString()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Inner preset grid + toggles with 40ms delayed settle
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 10.dp else 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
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
                    // 2) Preset Timers (7 Flat Metro Tiles, NO off tile)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "presets",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onBackgroundMuted
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SLEEP_PRESETS_ROW_1.forEach { preset ->
                                SleepPresetTile(
                                    preset = preset,
                                    selected = !usingCustomTimer && selectedPresetMinutes == preset.minutes,
                                    isDefault = defaultSleepTimerOption.minutes == preset.minutes,
                                    onClick = {
                                        usingCustomTimer = false
                                        selectedPresetMinutes = preset.minutes
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SLEEP_PRESETS_ROW_2.forEach { preset ->
                                SleepPresetTile(
                                    preset = preset,
                                    selected = !usingCustomTimer && selectedPresetMinutes == preset.minutes,
                                    isDefault = defaultSleepTimerOption.minutes == preset.minutes,
                                    onClick = {
                                        usingCustomTimer = false
                                        selectedPresetMinutes = preset.minutes
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Hairline divider
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(colors.border, RectangleShape)
                    )

                    // 3) Two WP8.1 Rectangular Metro Toggle Switches
                    Column(
                        verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 8.dp else 12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SleepTimerToggleRow(
                            title = "finish current song",
                            subtitle = "wait for active track to end before stopping",
                            checked = finishCurrentSong,
                            onCheckedChange = onToggleFinishCurrentSong
                        )
                        SleepTimerToggleRow(
                            title = "fade out",
                            subtitle = "smoothly fade volume over the last 10 sec",
                            checked = fadeOutOnSleepTimer,
                            onCheckedChange = onToggleFadeOut
                        )
                    }
                }
            }

            // 4) Bottom Action Row (pinned below scrollable body)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
            ) {
                MetroButton(
                    text = "cancel",
                    accent = false,
                    onClick = {
                        dismissAnimated {
                            onCancelSleepTimer()
                        }
                    },
                    modifier = Modifier.weight(1f)
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .background(
                            if (canStart) colors.accent else colors.surfaceElevated,
                            RectangleShape
                        )
                        .border(
                            2.dp,
                            if (canStart) colors.accent else colors.border,
                            RectangleShape
                        )
                        .metroTilt(
                            enabled = canStart,
                            onClick = if (canStart) {
                                {
                                    haptics.confirm()
                                    dismissAnimated {
                                        onStartSleepTimer(effectiveMinutes, finishCurrentSong)
                                    }
                                }
                            } else {
                                null
                            }
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "start",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (canStart) colors.onAccent else colors.onBackgroundDisabled,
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
                    .imePadding()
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
                    .imePadding()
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
private fun SleepTimerUnitStepper(
    text: String,
    unitLabel: String,
    maxValue: Int,
    isActiveSource: Boolean,
    onActivateCustom: () -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val numeralColor = if (text.isNotEmpty() && isActiveSource) {
        colors.onBackground
    } else {
        colors.onBackgroundDisabled
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(36.dp)
                .height(48.dp)
                .background(colors.surfaceElevated, RectangleShape)
                .metroTilt(onClick = onDecrement)
        ) {
            Text(
                text = "−",
                style = MaterialTheme.typography.titleLarge,
                color = colors.onBackground
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .background(colors.background, RectangleShape)
                .border(1.dp, colors.border, RectangleShape)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            BasicTextField(
                value = text,
                onValueChange = onTextChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                cursorBrush = SolidColor(colors.accent),
                textStyle = MaterialTheme.typography.titleLarge.copy(
                    color = numeralColor,
                    textAlign = TextAlign.Center
                ),
                decorationBox = { innerTextField ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (text.isEmpty()) {
                            Text(
                                text = "0",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.onBackgroundDisabled,
                                textAlign = TextAlign.Center
                            )
                        }
                        innerTextField()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) onActivateCustom() }
            )
            Text(
                text = unitLabel,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onBackgroundMuted,
                maxLines = 1
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(36.dp)
                .height(48.dp)
                .background(colors.surfaceElevated, RectangleShape)
                .metroTilt(onClick = onIncrement)
        ) {
            Text(
                text = "+",
                style = MaterialTheme.typography.titleLarge,
                color = colors.onBackground
            )
        }
    }
}

@Composable
private fun SleepPresetTile(
    preset: SleepTimerPreset,
    selected: Boolean,
    isDefault: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val bgColor = if (selected) colors.accent else colors.surfaceElevated
    val fgColor = if (selected) colors.onAccent else colors.onBackground
    val subColor = if (selected) colors.onAccent.copy(alpha = 0.8f) else colors.onBackgroundMuted

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(46.dp)
            .background(bgColor, RectangleShape)
            .metroTilt(onClick = onClick)
            .padding(horizontal = 6.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = preset.label,
                style = MaterialTheme.typography.titleMedium,
                color = fgColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isDefault) {
                Text(
                    text = "default",
                    style = MaterialTheme.typography.labelSmall,
                    color = subColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SleepTimerToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalMetroColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                style = MetroSettingTitleStyle,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackgroundMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        MetroToggleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

private fun formatSleepRemaining(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d left", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d left", m, s)
    }
}
