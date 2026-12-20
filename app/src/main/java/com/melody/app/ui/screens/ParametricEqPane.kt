package com.melody.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melody.app.audio.BiquadFilter
import com.melody.app.audio.DspConfig
import com.melody.app.audio.EqBandConfig
import com.melody.app.audio.EqFilterType
import com.melody.app.audio.EqMode
import com.melody.app.data.parser.ParametricEqPreset
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroHapticsEnabled
import com.melody.app.ui.metro.MetroEyebrowStyle
import com.melody.app.ui.metro.MetroSlider
import com.melody.app.ui.metro.MetroToggleSwitch
import com.melody.app.ui.metro.rememberIsCompactLandscape
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private const val PEQ_MIN_FREQ = 20.0
private const val PEQ_MAX_FREQ = 20000.0
private const val PEQ_FREQ_RATIO = PEQ_MAX_FREQ / PEQ_MIN_FREQ // 1000.0
private const val PEQ_MIN_Q = 0.1
private const val PEQ_MAX_Q = 18.0
private const val PEQ_Q_RATIO = PEQ_MAX_Q / PEQ_MIN_Q // 180.0
private const val PEQ_MAX_GAIN_DB = 15f
private val PEQ_GRID_FREQS = floatArrayOf(20f, 50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f, 20000f)

private fun freqToNorm(freqHz: Float): Float {
    val clamped = freqHz.toDouble().coerceIn(PEQ_MIN_FREQ, PEQ_MAX_FREQ)
    return (ln(clamped / PEQ_MIN_FREQ) / ln(PEQ_FREQ_RATIO)).toFloat().coerceIn(0f, 1f)
}

private fun normToFreq(norm: Float): Float {
    val clamped = norm.coerceIn(0f, 1f).toDouble()
    val raw = PEQ_MIN_FREQ * PEQ_FREQ_RATIO.pow(clamped)
    return when {
        raw < 100.0 -> (raw * 2.0).roundToInt() / 2f
        raw < 1000.0 -> raw.roundToInt().toFloat()
        else -> (raw / 10.0).roundToInt() * 10f
    }.coerceIn(20f, 20000f)
}

private fun qToNorm(q: Float): Float {
    val clamped = q.toDouble().coerceIn(PEQ_MIN_Q, PEQ_MAX_Q)
    return (ln(clamped / PEQ_MIN_Q) / ln(PEQ_Q_RATIO)).toFloat().coerceIn(0f, 1f)
}

private fun normToQ(norm: Float): Float {
    val clamped = norm.coerceIn(0f, 1f).toDouble()
    val raw = PEQ_MIN_Q * PEQ_Q_RATIO.pow(clamped)
    return ((raw * 100.0).roundToInt() / 100f).coerceIn(0.1f, 18.0f)
}

private fun formatPeqFreqReadout(freqHz: Float): String {
    return if (freqHz >= 1000f) {
        val khz = freqHz / 1000f
        if (khz >= 10f) String.format(Locale.US, "%.1f kHz", khz)
        else String.format(Locale.US, "%.2f kHz", khz)
    } else {
        if (freqHz == freqHz.roundToInt().toFloat()) "${freqHz.roundToInt()} Hz"
        else String.format(Locale.US, "%.1f Hz", freqHz)
    }
}

private fun formatPeqFreqChip(freqHz: Float): String {
    return if (freqHz >= 1000f) {
        val khz = freqHz / 1000f
        if (khz == khz.roundToInt().toFloat()) "${khz.roundToInt()}k"
        else String.format(Locale.US, "%.1fk", khz)
    } else {
        "${freqHz.roundToInt()}Hz"
    }
}

@Composable
internal fun ParametricEqPane(
    dspConfig: DspConfig,
    activePresetName: String?,
    autoHeadroomDb: Float,
    selectedBandIndex: Int,
    statusBanner: String?,
    onSelectBand: (Int) -> Unit,
    onSetEqMode: (EqMode) -> Unit,
    onToggleEqEnabled: (Boolean) -> Unit,
    onUpdateBand: (Int, (EqBandConfig) -> EqBandConfig) -> Unit,
    onRemoveBand: (Int) -> Unit,
    onSetParametricPreAmpDb: (Float) -> Unit
) {
    val colors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    val bands = dspConfig.parametricBands.ifEmpty { DspConfig.defaultParametricBands() }
    val safeSelectedIdx = selectedBandIndex.coerceIn(0, bands.lastIndex)
    val selectedBand = bands[safeSelectedIdx]
    val peqIsActiveMode = dspConfig.eqMode == EqMode.PARAMETRIC
    val peqControlsEnabled = !dspConfig.bitPerfectMode
    val graphActive = dspConfig.eqEnabled && peqIsActiveMode && !dspConfig.bitPerfectMode && !dspConfig.parametricBypass
    val effectiveHeadroom = if (dspConfig.autoPreAmpEnabled && graphActive) autoHeadroomDb else 0f

    val topHeaderAndGraph: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 8.dp else 12.dp)) {
            // 1. Master PEQ switch + active preset eyebrow + A/B BYPASSED badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = (activePresetName?.takeIf { it.isNotBlank() } ?: "custom").uppercase(Locale.US),
                            style = MetroEyebrowStyle,
                            color = colors.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (dspConfig.parametricBypass) {
                            Box(
                                modifier = Modifier
                                    .border(1.dp, colors.accent, RectangleShape)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "A/B BYPASSED",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accent
                                )
                            }
                        }
                    }
                    Text(
                        text = "parametric eq",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onBackground
                    )
                }
                MetroToggleSwitch(
                    checked = dspConfig.eqEnabled && peqIsActiveMode,
                    enabled = peqControlsEnabled,
                    onCheckedChange = { checked ->
                        if (checked) {
                            onSetEqMode(EqMode.PARAMETRIC)
                        } else {
                            onToggleEqEnabled(false)
                        }
                    }
                )
            }

            // Mode transparency banner when Graphic EQ is currently active
            if (!peqIsActiveMode && !dspConfig.bitPerfectMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.border, RectangleShape)
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "graphic eq is currently active — adjust any control or tap activate to switch to parametric",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onBackgroundMuted,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "activate",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accent,
                        modifier = Modifier.clickable { onSetEqMode(EqMode.PARAMETRIC) }
                    )
                }
            }

            // 2. 64-Bit RBJ Frequency Response Graph + status strip
            ParametricResponseGraph(
                bands = bands,
                selectedBandIndex = safeSelectedIdx,
                graphActive = graphActive,
                controlsEnabled = peqControlsEnabled,
                graphHeightDp = if (isCompactLandscape) 152 else 196,
                onSelectBand = onSelectBand,
                onDragBand = { idx, newFreq, newGain ->
                    onUpdateBand(idx) { band ->
                        band.copy(
                            frequencyHz = newFreq,
                            gainDb = if (band.type.supportsGain) newGain else 0f
                        )
                    }
                }
            )

            // Compact live telemetry strip directly beneath graph
            ParametricStatusStrip(
                manualPreAmpDb = dspConfig.parametricPreAmpDb,
                autoPreAmpEnabled = dspConfig.autoPreAmpEnabled,
                autoHeadroomDb = effectiveHeadroom,
                softLimiterEnabled = dspConfig.softLimiterEnabled,
                bandCount = bands.size
            )

            // 3. Band Selector Strip
            ParametricBandSelectorStrip(
                bands = bands,
                selectedBandIndex = safeSelectedIdx,
                controlsEnabled = peqControlsEnabled,
                onSelectBand = onSelectBand,
                onRemoveSelectedBand = {
                    if (bands.size > 1) {
                        val nextSel = (safeSelectedIdx - 1).coerceAtLeast(0)
                        onRemoveBand(safeSelectedIdx)
                        onSelectBand(nextSel)
                    }
                }
            )
        }
    }

    val bandEditorPanel: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ParametricBandEditor(
                band = selectedBand,
                bandNumber = safeSelectedIdx + 1,
                controlsEnabled = peqControlsEnabled,
                manualPreAmpDb = dspConfig.parametricPreAmpDb,
                autoPreAmpEnabled = dspConfig.autoPreAmpEnabled,
                autoHeadroomDb = effectiveHeadroom,
                onUpdateBand = { transform -> onUpdateBand(safeSelectedIdx, transform) },
                onSetParametricPreAmpDb = onSetParametricPreAmpDb
            )

            if (statusBanner != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.accent, RectangleShape)
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = statusBanner,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.accent
                    )
                }
            }
        }
    }

    if (isCompactLandscape) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(0.52f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 96.dp)
            ) {
                topHeaderAndGraph()
            }
            Column(
                modifier = Modifier
                    .weight(0.48f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 96.dp)
            ) {
                bandEditorPanel()
            }
        }
    } else {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 96.dp)
        ) {
            topHeaderAndGraph()
            bandEditorPanel()
        }
    }
}

@Composable
private fun ParametricResponseGraph(
    bands: List<EqBandConfig>,
    selectedBandIndex: Int,
    graphActive: Boolean,
    controlsEnabled: Boolean,
    graphHeightDp: Int,
    onSelectBand: (Int) -> Unit,
    onDragBand: (Int, Float, Float) -> Unit
) {
    val colors = LocalMetroColors.current
    val hapticsEnabled = LocalMetroHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val nodeLabelStyle = MaterialTheme.typography.labelSmall

    val latestBands by rememberUpdatedState(bands)
    val latestSelectedIdx by rememberUpdatedState(selectedBandIndex)
    val latestOnSelectBand by rememberUpdatedState(onSelectBand)
    val latestOnDragBand by rememberUpdatedState(onDragBand)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    var activeDragBandIdx by remember { mutableIntStateOf(-1) }

    val previewFilters = remember(bands) {
        bands.map { band ->
            BiquadFilter().apply {
                configure(
                    type = band.type,
                    sampleRateHz = 48000,
                    freqHz = band.frequencyHz.coerceIn(20f, 20000f),
                    gainDb = if (band.type.supportsGain) band.gainDb.coerceIn(-PEQ_MAX_GAIN_DB, PEQ_MAX_GAIN_DB) else 0f,
                    q = band.q.coerceIn(0.1f, 18.0f)
                )
            }
        }
    }

    val hitRadiusPx = with(density) { 26.dp.toPx() }
    val nodeSizePx = with(density) { 20.dp.toPx() }
    val selectedNodeSizePx = with(density) { 24.dp.toPx() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.border, RectangleShape)
            .background(colors.surface)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(graphHeightDp.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(controlsEnabled) {
                        if (!controlsEnabled) return@pointerInput
                        detectTapGestures { offset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val midY = h / 2f
                            var bestIdx = -1
                            var bestDist = hitRadiusPx
                            latestBands.forEachIndexed { idx, band ->
                                val nx = freqToNorm(band.frequencyHz) * w
                                val gain = if (band.type.supportsGain) band.gainDb.coerceIn(-PEQ_MAX_GAIN_DB, PEQ_MAX_GAIN_DB) else 0f
                                val ny = (midY - (gain / PEQ_MAX_GAIN_DB) * midY).coerceIn(0f, h)
                                val d = hypot((offset.x - nx).toDouble(), (offset.y - ny).toDouble()).toFloat()
                                if (d <= bestDist) {
                                    bestDist = d
                                    bestIdx = idx
                                }
                            }
                            if (bestIdx >= 0) {
                                if (latestHapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                latestOnSelectBand(bestIdx)
                            }
                        }
                    }
                    .pointerInput(controlsEnabled) {
                        if (!controlsEnabled) return@pointerInput
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val midY = h / 2f
                                var bestIdx = -1
                                var bestDist = hitRadiusPx * 1.25f
                                latestBands.forEachIndexed { idx, band ->
                                    val nx = freqToNorm(band.frequencyHz) * w
                                    val gain = if (band.type.supportsGain) band.gainDb.coerceIn(-PEQ_MAX_GAIN_DB, PEQ_MAX_GAIN_DB) else 0f
                                    val ny = (midY - (gain / PEQ_MAX_GAIN_DB) * midY).coerceIn(0f, h)
                                    val d = hypot((startOffset.x - nx).toDouble(), (startOffset.y - ny).toDouble()).toFloat()
                                    if (d <= bestDist) {
                                        bestDist = d
                                        bestIdx = idx
                                    }
                                }
                                activeDragBandIdx = if (bestIdx >= 0) bestIdx else latestSelectedIdx
                                if (activeDragBandIdx in latestBands.indices) {
                                    latestOnSelectBand(activeDragBandIdx)
                                    if (latestHapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            },
                            onDragEnd = { activeDragBandIdx = -1 },
                            onDragCancel = { activeDragBandIdx = -1 }
                        ) { change, _ ->
                            val idx = activeDragBandIdx
                            if (idx !in latestBands.indices) return@detectDragGestures
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val midY = h / 2f
                            val xNorm = (change.position.x / w).coerceIn(0f, 1f)
                            val yNorm = ((midY - change.position.y) / midY).coerceIn(-1f, 1f)
                            val newFreq = normToFreq(xNorm)
                            val newGain = ((yNorm * PEQ_MAX_GAIN_DB) * 10f).roundToInt() / 10f
                            val prevGain = latestBands[idx].gainDb
                            if (latestHapticsEnabled && abs(newGain) < 0.05f && abs(prevGain) >= 0.05f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestOnDragBand(idx, newFreq, newGain.coerceIn(-PEQ_MAX_GAIN_DB, PEQ_MAX_GAIN_DB))
                        }
                    }
            ) {
                val w = size.width
                val h = size.height
                if (w <= 20f || h <= 24f) return@Canvas
                val midY = h / 2f

                // Horizontal dB gridlines (+15, +10, +5, 0, -5, -10, -15)
                val dbLines = intArrayOf(15, 10, 5, 0, -5, -10, -15)
                for (db in dbLines) {
                    val y = midY - (db.toFloat() / PEQ_MAX_GAIN_DB) * midY
                    drawLine(
                        color = if (db == 0) colors.onBackgroundMuted.copy(alpha = 0.6f) else colors.border.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (db == 0) 1.25.dp.toPx() else 0.75.dp.toPx()
                    )
                }

                // Vertical log-frequency gridlines
                for (freq in PEQ_GRID_FREQS) {
                    val x = freqToNorm(freq) * w
                    drawLine(
                        color = colors.border.copy(alpha = 0.35f),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 0.75.dp.toPx()
                    )
                }

                val steps = 128

                // Selected band individual translucent curve
                val selBand = bands.getOrNull(selectedBandIndex)
                val selFilter = previewFilters.getOrNull(selectedBandIndex)
                if (selBand != null && selFilter != null && selBand.enabled && graphActive) {
                    val selPath = Path()
                    val selFill = Path()
                    selFill.moveTo(0f, midY)
                    for (i in 0..steps) {
                        val frac = i / steps.toFloat()
                        val freq = (PEQ_MIN_FREQ * PEQ_FREQ_RATIO.pow(frac.toDouble())).toFloat()
                        val db = selFilter.magnitudeDbAt(freq, 48000).toFloat()
                        val y = (midY - (db / PEQ_MAX_GAIN_DB) * midY).coerceIn(0f, h)
                        val x = frac * w
                        if (i == 0) selPath.moveTo(x, y) else selPath.lineTo(x, y)
                        selFill.lineTo(x, y)
                    }
                    selFill.lineTo(w, midY)
                    selFill.close()
                    drawPath(
                        path = selFill,
                        color = colors.accent.copy(alpha = 0.16f)
                    )
                    drawPath(
                        path = selPath,
                        color = colors.accent.copy(alpha = 0.55f),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }

                // Summed total RBJ magnitude response curve
                val totalPath = Path()
                for (i in 0..steps) {
                    val frac = i / steps.toFloat()
                    val freq = (PEQ_MIN_FREQ * PEQ_FREQ_RATIO.pow(frac.toDouble())).toFloat()
                    var totalDb = 0.0
                    if (graphActive) {
                        for (bIdx in bands.indices) {
                            val b = bands[bIdx]
                            if (b.enabled && (b.gainDb != 0f || !b.type.supportsGain)) {
                                totalDb += previewFilters[bIdx].magnitudeDbAt(freq, 48000)
                            }
                        }
                    }
                    val y = (midY - (totalDb.toFloat() / PEQ_MAX_GAIN_DB) * midY).coerceIn(0f, h)
                    val x = frac * w
                    if (i == 0) totalPath.moveTo(x, y) else totalPath.lineTo(x, y)
                }
                drawPath(
                    path = totalPath,
                    color = if (graphActive) colors.accent else colors.onBackgroundDisabled,
                    style = Stroke(width = 2.5.dp.toPx())
                )

                // Interactive numbered band nodes (1..N), draw selected last on top
                val drawOrder = bands.indices.sortedBy { if (it == selectedBandIndex) 1 else 0 }
                for (idx in drawOrder) {
                    val band = bands[idx]
                    val isSel = idx == selectedBandIndex
                    val nx = (freqToNorm(band.frequencyHz) * w).coerceIn(10f, w - 10f)
                    val gainForNode = if (band.type.supportsGain && graphActive && band.enabled) {
                        band.gainDb.coerceIn(-PEQ_MAX_GAIN_DB, PEQ_MAX_GAIN_DB)
                    } else if (band.type.supportsGain && !graphActive) {
                        0f
                    } else {
                        0f
                    }
                    val ny = (midY - (gainForNode / PEQ_MAX_GAIN_DB) * midY).coerceIn(12f, h - 12f)
                    val boxSz = if (isSel) selectedNodeSizePx else nodeSizePx
                    val fillColor = when {
                        !band.enabled -> colors.surfaceElevated
                        isSel && graphActive -> colors.accent
                        isSel -> colors.onBackgroundMuted
                        else -> colors.surfaceElevated
                    }
                    val borderColor = when {
                        !band.enabled -> colors.onBackgroundDisabled
                        isSel -> colors.accent
                        else -> colors.onBackground
                    }
                    val textColor = when {
                        !band.enabled -> colors.onBackgroundDisabled
                        isSel && graphActive -> colors.onAccent
                        else -> colors.onBackground
                    }
                    drawRect(
                        color = fillColor,
                        topLeft = Offset(nx - boxSz / 2f, ny - boxSz / 2f),
                        size = Size(boxSz, boxSz)
                    )
                    drawRect(
                        color = borderColor,
                        topLeft = Offset(nx - boxSz / 2f, ny - boxSz / 2f),
                        size = Size(boxSz, boxSz),
                        style = Stroke(width = if (isSel) 1.5.dp.toPx() else 1.dp.toPx())
                    )
                    val measured = textMeasurer.measure(
                        text = "${idx + 1}",
                        style = nodeLabelStyle.copy(color = textColor)
                    )
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(
                            nx - measured.size.width / 2f,
                            ny - measured.size.height / 2f
                        )
                    )
                }
            }

            // Left dB scale labels
            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxHeight()
            ) {
                Text("+15", style = MaterialTheme.typography.labelSmall, color = colors.onBackgroundMuted)
                Text("0 dB", style = MaterialTheme.typography.labelSmall, color = colors.onBackgroundMuted)
                Text("-15", style = MaterialTheme.typography.labelSmall, color = colors.onBackgroundMuted)
            }
        }

        // Bottom log frequency scale ticks
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, bottom = 6.dp)
        ) {
            listOf("20", "100", "500", "1k", "5k", "20k").forEach { tick ->
                Text(
                    text = tick,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onBackgroundMuted
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParametricStatusStrip(
    manualPreAmpDb: Float,
    autoPreAmpEnabled: Boolean,
    autoHeadroomDb: Float,
    softLimiterEnabled: Boolean,
    bandCount: Int
) {
    val colors = LocalMetroColors.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.border, RectangleShape)
            .background(colors.surfaceElevated)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = String.format(Locale.US, "preamp: %+.1f dB", manualPreAmpDb),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onBackground
        )
        if (autoPreAmpEnabled) {
            Text(
                text = String.format(Locale.US, "auto headroom: %.1f dB", autoHeadroomDb),
                style = MaterialTheme.typography.labelSmall,
                color = colors.accent
            )
        }
        if (softLimiterEnabled) {
            Text(
                text = "limiter: -0.5 dB",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onBackgroundMuted
            )
        }
        Text(
            text = "bands: $bandCount / ${DspConfig.MAX_EQ_BANDS}",
            style = MaterialTheme.typography.labelSmall,
            color = colors.onBackgroundMuted
        )
    }
}

@Composable
private fun ParametricBandSelectorStrip(
    bands: List<EqBandConfig>,
    selectedBandIndex: Int,
    controlsEnabled: Boolean,
    onSelectBand: (Int) -> Unit,
    onRemoveSelectedBand: () -> Unit
) {
    val colors = LocalMetroColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
        ) {
            bands.forEachIndexed { idx, band ->
                val isSelected = idx == selectedBandIndex
                val bg = when {
                    isSelected -> colors.accent
                    else -> colors.surfaceElevated
                }
                val borderColor = when {
                    isSelected -> colors.accent
                    !band.enabled -> colors.border
                    else -> colors.border
                }
                val primaryText = when {
                    isSelected -> colors.onAccent
                    !band.enabled -> colors.onBackgroundDisabled
                    else -> colors.onBackground
                }
                val secondaryText = when {
                    isSelected -> colors.onAccent
                    !band.enabled -> colors.onBackgroundDisabled
                    else -> colors.onBackgroundMuted
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .border(if (isSelected) 2.dp else 1.dp, borderColor, RectangleShape)
                        .background(bg, RectangleShape)
                        .clickable { onSelectBand(idx) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "${idx + 1} · ${band.type.shortCode}",
                        style = MaterialTheme.typography.labelMedium,
                        color = primaryText,
                        maxLines = 1
                    )
                    Text(
                        text = formatPeqFreqChip(band.frequencyHz),
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryText,
                        maxLines = 1
                    )
                }
            }
        }

        if (bands.size > 1) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .border(1.dp, colors.border, RectangleShape)
                    .background(colors.surfaceElevated, RectangleShape)
                    .clickable(enabled = controlsEnabled, onClick = onRemoveSelectedBand)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "delete selected band",
                    tint = if (controlsEnabled) colors.onBackground else colors.onBackgroundDisabled,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ParametricBandEditor(
    band: EqBandConfig,
    bandNumber: Int,
    controlsEnabled: Boolean,
    manualPreAmpDb: Float,
    autoPreAmpEnabled: Boolean,
    autoHeadroomDb: Float,
    onUpdateBand: ((EqBandConfig) -> EqBandConfig) -> Unit,
    onSetParametricPreAmpDb: (Float) -> Unit
) {
    val colors = LocalMetroColors.current
    val bandActive = controlsEnabled && band.enabled
    val gainSupported = band.type.supportsGain

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Band header + per-band enable toggle
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, colors.border, RectangleShape)
                .background(colors.surfaceElevated)
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "FILTER TYPE · ${band.type.label.uppercase(Locale.US)}",
                        style = MetroEyebrowStyle,
                        color = colors.onBackgroundMuted
                    )
                    Text(
                        text = "band $bandNumber",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onBackground
                    )
                }
                MetroToggleSwitch(
                    checked = band.enabled,
                    enabled = controlsEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateBand { it.copy(enabled = enabled) }
                    }
                )
            }

            // 7 Filter Type Chips: PK, LS, HS, HP, LP, NO, BP
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                EqFilterType.entries.forEach { type ->
                    val isSelected = band.type == type
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) colors.accent else colors.border,
                                shape = RectangleShape
                            )
                            .background(
                                color = if (isSelected) colors.accent else colors.surface,
                                shape = RectangleShape
                            )
                            .clickable(enabled = controlsEnabled) {
                                onUpdateBand { cur ->
                                    cur.copy(
                                        type = type,
                                        gainDb = if (type.supportsGain) cur.gainDb else 0f
                                    )
                                }
                            }
                            .padding(vertical = 8.dp)
                    ) {
                        Text(
                            text = type.shortCode,
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                isSelected -> colors.onAccent
                                !controlsEnabled -> colors.onBackgroundDisabled
                                else -> colors.onBackground
                            },
                            maxLines = 1
                        )
                    }
                }
            }

            // Frequency Slider (logarithmic 20 Hz .. 20 kHz)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "frequency",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (bandActive) colors.onBackground else colors.onBackgroundDisabled
                    )
                    Text(
                        text = formatPeqFreqReadout(band.frequencyHz),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (bandActive) colors.accent else colors.onBackgroundDisabled
                    )
                }
                MetroSlider(
                    value = freqToNorm(band.frequencyHz),
                    onValueChange = { norm ->
                        onUpdateBand { it.copy(frequencyHz = normToFreq(norm)) }
                    },
                    valueRange = 0f..1f,
                    enabled = bandActive
                )
            }

            // Gain Slider (-15.0 .. +15.0 dB, 0.1 dB precision; disabled for HP/LP/NO/BP)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "gain",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (bandActive && gainSupported) colors.onBackground else colors.onBackgroundDisabled
                    )
                    Text(
                        text = if (gainSupported) {
                            String.format(Locale.US, "%+.1f dB", band.gainDb.coerceIn(-PEQ_MAX_GAIN_DB, PEQ_MAX_GAIN_DB))
                        } else {
                            "n/a"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (bandActive && gainSupported) colors.accent else colors.onBackgroundDisabled,
                        modifier = Modifier.clickable(enabled = bandActive && gainSupported) {
                            onUpdateBand { it.copy(gainDb = 0f) }
                        }
                    )
                }
                MetroSlider(
                    value = if (gainSupported) band.gainDb.coerceIn(-PEQ_MAX_GAIN_DB, PEQ_MAX_GAIN_DB) else 0f,
                    onValueChange = { raw ->
                        val snapped = ((raw * 10f).roundToInt() / 10f).coerceIn(-PEQ_MAX_GAIN_DB, PEQ_MAX_GAIN_DB)
                        onUpdateBand { it.copy(gainDb = snapped) }
                    },
                    valueRange = -PEQ_MAX_GAIN_DB..PEQ_MAX_GAIN_DB,
                    enabled = bandActive && gainSupported
                )
            }

            // Q Factor Slider (logarithmic 0.10 .. 18.00, 0.01 precision)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "q factor",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (bandActive) colors.onBackground else colors.onBackgroundDisabled
                    )
                    Text(
                        text = String.format(Locale.US, "%.2f", band.q.coerceIn(0.1f, 18.0f)),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (bandActive) colors.accent else colors.onBackgroundDisabled,
                        modifier = Modifier.clickable(enabled = bandActive) {
                            val defaultQ = if (band.type == EqFilterType.PEAKING) 1.0f else 0.71f
                            onUpdateBand { it.copy(q = defaultQ) }
                        }
                    )
                }
                MetroSlider(
                    value = qToNorm(band.q),
                    onValueChange = { norm ->
                        onUpdateBand { it.copy(q = normToQ(norm)) }
                    },
                    valueRange = 0f..1f,
                    enabled = bandActive
                )
            }
        }

        // Manual Preamp Gain Slider (-18.0 .. +6.0 dB) with live effective preamp readout
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, colors.border, RectangleShape)
                .background(colors.surfaceElevated)
                .padding(12.dp)
        ) {
            val clampedManual = manualPreAmpDb.coerceIn(-18f, 6f)
            val effectivePreAmp = clampedManual + if (autoPreAmpEnabled) autoHeadroomDb else 0f
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "manual preamp",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (controlsEnabled) colors.onBackground else colors.onBackgroundDisabled
                )
                Text(
                    text = String.format(Locale.US, "%+.1f dB", clampedManual),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (controlsEnabled) colors.accent else colors.onBackgroundDisabled,
                    modifier = Modifier.clickable(enabled = controlsEnabled) {
                        onSetParametricPreAmpDb(0f)
                    }
                )
            }
            MetroSlider(
                value = clampedManual,
                onValueChange = { raw ->
                    val snapped = ((raw * 10f).roundToInt() / 10f).coerceIn(-18f, 6f)
                    onSetParametricPreAmpDb(snapped)
                },
                valueRange = -18f..6f,
                enabled = controlsEnabled
            )
            Text(
                text = if (autoPreAmpEnabled) {
                    String.format(
                        Locale.US,
                        "effective preamp: %+.1f dB (manual %+.1f + auto %.1f)",
                        effectivePreAmp,
                        clampedManual,
                        autoHeadroomDb
                    )
                } else {
                    String.format(Locale.US, "effective preamp: %+.1f dB (auto preamp off)", clampedManual)
                },
                style = MaterialTheme.typography.labelSmall,
                color = colors.onBackgroundMuted
            )
        }
    }
}

@Composable
internal fun ParametricPresetsSheet(
    presets: List<ParametricEqPreset>,
    activePresetName: String?,
    controlsEnabled: Boolean,
    onApplyPreset: (ParametricEqPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMetroColors.current
    val builtIn = remember(presets) { presets.filter { it.isBuiltIn } }
    val custom = remember(presets) { presets.filterNot { it.isBuiltIn } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(onClick = onDismiss)
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.75f)
                    .border(2.dp, colors.border, RectangleShape)
                    .background(colors.surface)
                    .clickable(enabled = false) {}
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "PARAMETRIC EQ",
                            style = MetroEyebrowStyle,
                            color = colors.onBackgroundMuted
                        )
                        Text(
                            text = "presets",
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.onBackground
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .border(2.dp, colors.border, RectangleShape)
                            .clickable(onClick = onDismiss)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "close parametric presets",
                            tint = colors.onBackground,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    item(key = "peq_builtin_header") {
                        Text(
                            text = "BUILT-IN",
                            style = MetroEyebrowStyle,
                            color = colors.accent,
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                        )
                    }
                    items(builtIn, key = { it.id }) { preset ->
                        ParametricPresetRow(
                            preset = preset,
                            isActive = activePresetName.equals(preset.name, ignoreCase = true),
                            enabled = controlsEnabled,
                            onApply = {
                                onApplyPreset(preset)
                                onDismiss()
                            },
                            onDelete = null
                        )
                    }

                    if (custom.isNotEmpty()) {
                        item(key = "peq_custom_header") {
                            Text(
                                text = "SAVED CUSTOM",
                                style = MetroEyebrowStyle,
                                color = colors.accent,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                            )
                        }
                        items(custom, key = { it.id }) { preset ->
                            ParametricPresetRow(
                                preset = preset,
                                isActive = activePresetName.equals(preset.name, ignoreCase = true),
                                enabled = controlsEnabled,
                                onApply = {
                                    onApplyPreset(preset)
                                    onDismiss()
                                },
                                onDelete = { onDeletePreset(preset.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParametricPresetRow(
    preset: ParametricEqPreset,
    isActive: Boolean,
    enabled: Boolean,
    onApply: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val colors = LocalMetroColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 2.dp,
                color = if (isActive) colors.accent else colors.border,
                shape = RectangleShape
            )
            .background(colors.surfaceElevated, RectangleShape)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .clickable(enabled = enabled, onClick = onApply)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = preset.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isActive) colors.accent else colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = String.format(Locale.US, "%d bands · preamp %+.1f dB", preset.bands.size, preset.preAmpDb),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onBackgroundMuted,
                    maxLines = 1
                )
            }
            if (isActive) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "active",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accent
                )
            }
        }
        if (onDelete != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClick = onDelete)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "delete preset ${preset.name}",
                    tint = colors.onBackgroundMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
