package com.melody.app.ui.metro

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ACCENT_GRID_COLUMNS = 4
private const val TILE_ENTER_MS = 220
private const val TILE_ENTER_STAGGER_MS = 24L
private const val TILE_EXIT_MS = 160
private const val TILE_EXIT_STAGGER_MS = 18L

@Composable
fun MetroAccentsPickerOverlay(
    activePreset: MetroAccent,
    customAccentHex: String?,
    savedCustomAccents: List<String>,
    animationsEnabled: Boolean,
    onSelectPreset: (MetroAccent) -> Unit,
    onSelectCustomAccent: (String) -> Unit,
    onAddCustomAccent: (String) -> Unit,
    onRemoveCustomAccent: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = animationsEnabled && LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()

    var showCustomColorPicker by remember { mutableStateOf(false) }
    var scrollToEndTrigger by remember { mutableIntStateOf(0) }
    var isExiting by remember { mutableStateOf(false) }
    var exitMaxRow by remember { mutableIntStateOf(0) }

    val totalTileCount = MetroAccent.entries.size + savedCustomAccents.size + 1

    fun triggerExit(onCommit: () -> Unit) {
        if (isExiting) return
        val maxVisibleRow = gridState.layoutInfo.visibleItemsInfo
            .maxOfOrNull { it.index / ACCENT_GRID_COLUMNS }
            ?: ((totalTileCount - 1) / ACCENT_GRID_COLUMNS)
        exitMaxRow = maxVisibleRow.coerceAtLeast(0)
        isExiting = true
        scope.launch {
            try {
                if (animationsActive) {
                    val waitMs = exitMaxRow.coerceAtMost(8) * TILE_EXIT_STAGGER_MS + TILE_EXIT_MS
                    delay(waitMs)
                }
            } finally {
                withContext(NonCancellable) {
                    onCommit()
                    onDismiss()
                }
            }
        }
    }

    LaunchedEffect(scrollToEndTrigger) {
        if (scrollToEndTrigger > 0) {
            val lastIndex = (MetroAccent.entries.size + savedCustomAccents.size).coerceAtLeast(0)
            gridState.animateScrollToItem(lastIndex)
        }
    }

    BackHandler(enabled = !showCustomColorPicker && !isExiting) {
        triggerExit {}
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = "ACCENTS",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                ),
                color = colors.onBackground,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            )

            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(ACCENT_GRID_COLUMNS),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    items = MetroAccent.entries,
                    key = { _, preset -> "preset_${preset.name}" }
                ) { idx, preset ->
                    val isSelected = customAccentHex == null && activePreset == preset
                    SwivelAccentTile(
                        index = idx,
                        animationsActive = animationsActive,
                        isExiting = isExiting,
                        exitMaxRow = exitMaxRow
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .background(preset.color)
                                .then(
                                    if (isSelected) Modifier.border(2.dp, colors.onBackground)
                                    else Modifier
                                )
                                .clickable(enabled = !isExiting) {
                                    triggerExit { onSelectPreset(preset) }
                                }
                        )
                    }
                }

                itemsIndexed(
                    items = savedCustomAccents,
                    key = { _, hex -> "custom_$hex" }
                ) { offset, hex ->
                    val idx = MetroAccent.entries.size + offset
                    val tileColor = parseHexColor(hex) ?: colors.accent
                    val isSelected = customAccentHex.equals(hex, ignoreCase = true)
                    val iconTint = contrastOnColor(tileColor)
                    SwivelAccentTile(
                        index = idx,
                        animationsActive = animationsActive,
                        isExiting = isExiting,
                        exitMaxRow = exitMaxRow
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .background(tileColor)
                                .then(
                                    if (isSelected) Modifier.border(2.dp, colors.onBackground)
                                    else Modifier
                                )
                                .clickable(enabled = !isExiting) {
                                    triggerExit { onSelectCustomAccent(hex) }
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .clickable(enabled = !isExiting) {
                                        onRemoveCustomAccent(hex)
                                    }
                                    .padding(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "remove custom accent",
                                    tint = iconTint,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                item(key = "add_custom_accent") {
                    val idx = MetroAccent.entries.size + savedCustomAccents.size
                    SwivelAccentTile(
                        index = idx,
                        animationsActive = animationsActive,
                        isExiting = isExiting,
                        exitMaxRow = exitMaxRow
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.onBackgroundMuted.copy(alpha = 0.35f))
                                .clickable(enabled = !isExiting) {
                                    showCustomColorPicker = true
                                }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "add custom color",
                                tint = colors.onBackground,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showCustomColorPicker) {
            MetroCustomColorPickerOverlay(
                initialColor = colors.accent,
                onCancel = { showCustomColorPicker = false },
                onConfirm = { newHex ->
                    onAddCustomAccent(newHex)
                    showCustomColorPicker = false
                    scrollToEndTrigger++
                }
            )
        }
    }
}

@Composable
private fun SwivelAccentTile(
    index: Int,
    animationsActive: Boolean,
    isExiting: Boolean,
    exitMaxRow: Int,
    content: @Composable () -> Unit
) {
    val rowIndex = index / ACCENT_GRID_COLUMNS
    val enterProgress = remember { Animatable(if (animationsActive) 0f else 1f) }
    val exitProgress = remember { Animatable(0f) }

    LaunchedEffect(animationsActive) {
        if (!animationsActive) {
            enterProgress.snapTo(1f)
            return@LaunchedEffect
        }
        try {
            val stagger = TILE_ENTER_STAGGER_MS * rowIndex.coerceAtMost(8)
            if (stagger > 0L) delay(stagger)
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = TILE_ENTER_MS, easing = MetroTurnstileEaseOut)
            )
        } finally {
            withContext(NonCancellable) {
                enterProgress.snapTo(1f)
            }
        }
    }

    LaunchedEffect(isExiting, animationsActive) {
        if (!isExiting) {
            exitProgress.snapTo(0f)
            return@LaunchedEffect
        }
        if (!animationsActive) {
            exitProgress.snapTo(1f)
            return@LaunchedEffect
        }
        try {
            val reverseRow = (exitMaxRow - rowIndex).coerceAtLeast(0).coerceAtMost(8)
            val stagger = TILE_EXIT_STAGGER_MS * reverseRow
            if (stagger > 0L) delay(stagger)
            exitProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = TILE_EXIT_MS, easing = MetroEaseIn)
            )
        } finally {
            withContext(NonCancellable) {
                exitProgress.snapTo(1f)
            }
        }
    }

    Box(
        modifier = Modifier.graphicsLayer {
            cameraDistance = 12f * density
            transformOrigin = TransformOrigin(0.5f, 0f)
            if (isExiting) {
                val e = exitProgress.value
                rotationX = 65f * e
                alpha = 1f - e
            } else {
                val p = enterProgress.value
                rotationX = -65f * (1f - p)
                alpha = p
            }
        }
    ) {
        content()
    }
}

@Composable
fun MetroCustomColorPickerOverlay(
    initialColor: Color,
    onCancel: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val colors = LocalMetroColors.current
    val initialHsv = remember(initialColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialColor.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0].coerceIn(0f, 360f)) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1].coerceIn(0f, 1f)) }
    var value by remember { mutableFloatStateOf(initialHsv[2].coerceIn(0f, 1f)) }
    var hexText by remember { mutableStateOf(initialColor.toHexString()) }

    val selectedColor = remember(hue, saturation, value) {
        Color.hsv(hue.coerceIn(0f, 360f), saturation.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
    }

    fun syncHexFromHsv(h: Float, s: Float, v: Float) {
        hexText = Color.hsv(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)).toHexString()
    }

    BackHandler(enabled = true) {
        onCancel()
    }

    val hueGradient = remember {
        Brush.horizontalGradient(
            listOf(
                Color(0xFFFF0000),
                Color(0xFFFFFF00),
                Color(0xFF00FF00),
                Color(0xFF00FFFF),
                Color(0xFF0000FF),
                Color(0xFFFF00FF),
                Color(0xFFFF0000)
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp)
    ) {
        Text(
            text = "COLOR",
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            ),
            color = colors.onBackground,
            modifier = Modifier.padding(top = 14.dp, bottom = 18.dp)
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .background(selectedColor)
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = selectedColor.toHexString(),
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp),
                color = colors.onBackground
            )
        }

        Spacer(Modifier.height(22.dp))
        Text(
            text = "hue",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onBackground,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down: PointerInputChange = awaitFirstDown(requireUnconsumed = false)
                        val updateHue = { x: Float ->
                            val fraction = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            hue = fraction * 360f
                            syncHexFromHsv(hue, saturation, value)
                        }
                        updateHue(down.position.x)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) break
                            updateHue(change.position.x)
                            change.consume()
                        }
                    }
                }
        ) {
            drawRect(brush = hueGradient)
            val barWidth = 6.dp.toPx()
            val x = (hue / 360f).coerceIn(0f, 1f) * size.width
            val left = (x - barWidth * 0.5f).coerceIn(0f, (size.width - barWidth).coerceAtLeast(0f))
            drawRect(
                color = Color.White,
                topLeft = Offset(left, 0f),
                size = Size(barWidth, size.height)
            )
            drawRect(
                color = Color.Black,
                topLeft = Offset(left, 0f),
                size = Size(barWidth, size.height),
                style = Stroke(width = 1.dp.toPx())
            )
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "shade",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onBackground,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        val pureHueColor = Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down: PointerInputChange = awaitFirstDown(requireUnconsumed = false)
                        val updateSv = { pos: Offset ->
                            saturation = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            value = 1f - (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            syncHexFromHsv(hue, saturation, value)
                        }
                        updateSv(down.position)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) break
                            updateSv(change.position)
                            change.consume()
                        }
                    }
                }
        ) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.White, pureHueColor)
                )
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black)
                )
            )
            val reticleSize = 18.dp.toPx()
            val rx = saturation.coerceIn(0f, 1f) * size.width
            val ry = (1f - value.coerceIn(0f, 1f)) * size.height
            val half = reticleSize * 0.5f
            drawRect(
                color = Color.White,
                topLeft = Offset(rx - half, ry - half),
                size = Size(reticleSize, reticleSize),
                style = Stroke(width = 2.dp.toPx())
            )
            val innerInset = 2.dp.toPx()
            drawRect(
                color = Color.Black,
                topLeft = Offset(rx - half + innerInset, ry - half + innerInset),
                size = Size(reticleSize - innerInset * 2f, reticleSize - innerInset * 2f),
                style = Stroke(width = 1.dp.toPx())
            )
        }

        Spacer(Modifier.height(24.dp))
        val inputBg = if (colors.isDark) Color.White else colors.surface
        val inputText = if (colors.isDark) Color.Black else colors.onBackground
        BasicTextField(
            value = hexText,
            onValueChange = { raw ->
                val filtered = raw.uppercase().take(7)
                hexText = filtered
                parseHexColor(filtered)?.let { parsed ->
                    val hsv = FloatArray(3)
                    android.graphics.Color.colorToHSV(parsed.toArgb(), hsv)
                    hue = hsv[0].coerceIn(0f, 360f)
                    saturation = hsv[1].coerceIn(0f, 1f)
                    value = hsv[2].coerceIn(0f, 1f)
                }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(color = inputText),
            cursorBrush = SolidColor(selectedColor),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Done
            ),
            decorationBox = { innerTextField ->
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(inputBg)
                        .border(2.dp, selectedColor)
                        .padding(horizontal = 14.dp)
                ) {
                    innerTextField()
                }
            }
        )

        Spacer(Modifier.weight(1f))

        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .border(2.dp, colors.onBackground, CircleShape)
                    .clickable(onClick = onCancel)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "cancel",
                    tint = colors.onBackground,
                    modifier = Modifier.size(22.dp)
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .border(2.dp, colors.onBackground, CircleShape)
                    .clickable { onConfirm(selectedColor.toHexString()) }
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "save color",
                    tint = colors.onBackground,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
