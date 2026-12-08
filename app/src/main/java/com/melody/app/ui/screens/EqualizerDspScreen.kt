package com.melody.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melody.app.audio.BiquadFilter
import com.melody.app.audio.DspConfig
import com.melody.app.audio.EqBandConfig
import com.melody.app.audio.EqFilterType
import com.melody.app.data.db.EqPresetEntity
import com.melody.app.ui.metro.LocalMetroBottomBarRegistrar
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.MetroAppBar
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroBottomBarConfig
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroSlider
import com.melody.app.ui.metro.MetroToggleSwitch
import com.melody.app.ui.metro.metroScreenBackground
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private enum class EqTabMode(val label: String) {
    GRAPHIC("graphic"),
    PARAMETRIC("parametric")
}

private data class BuiltInEqPreset(
    val name: String,
    val gains: FloatArray
)

private val BUILT_IN_EQ_PRESETS = listOf(
    BuiltInEqPreset("Flat", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    BuiltInEqPreset("Bass Boost", floatArrayOf(6.0f, 5.0f, 3.5f, 1.5f, 0f, 0f, 0f, 0f, 0.5f, 1.0f)),
    BuiltInEqPreset("Treble Boost", floatArrayOf(0f, 0f, 0f, 0f, 0f, 1.0f, 2.5f, 4.0f, 5.5f, 6.0f)),
    BuiltInEqPreset("Vocal", floatArrayOf(-2.0f, -1.5f, -0.5f, 1.5f, 3.5f, 4.0f, 3.0f, 1.5f, 0f, -1.0f)),
    BuiltInEqPreset("Rock", floatArrayOf(4.5f, 3.5f, 1.5f, -1.0f, -1.5f, 0.5f, 2.5f, 4.0f, 4.5f, 3.5f)),
    BuiltInEqPreset("Jazz", floatArrayOf(3.0f, 2.0f, 1.0f, 2.0f, -1.0f, -1.0f, 0.5f, 2.0f, 3.0f, 3.5f)),
    BuiltInEqPreset("Classical", floatArrayOf(3.5f, 2.5f, 1.5f, 0.5f, -0.5f, -0.5f, 0.5f, 2.0f, 3.0f, 4.0f)),
    BuiltInEqPreset("Electronic", floatArrayOf(5.5f, 4.5f, 2.0f, 0f, -1.5f, 1.0f, 2.0f, 3.5f, 4.5f, 5.0f)),
    BuiltInEqPreset("Acoustic", floatArrayOf(2.5f, 2.0f, 1.5f, 0.5f, 1.5f, 1.5f, 2.0f, 2.5f, 2.0f, 1.5f)),
    BuiltInEqPreset("V-Shape", floatArrayOf(5.0f, 4.0f, 2.0f, -1.0f, -2.5f, -2.0f, 0f, 2.5f, 4.5f, 5.5f))
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerDspScreen(
    dspConfig: DspConfig,
    spectrumBars: FloatArray,
    presets: List<EqPresetEntity>,
    activePresetName: String? = null,
    onBack: () -> Unit,
    onToggleEqEnabled: (Boolean) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    onBandFrequencyChange: (Int, Float) -> Unit,
    onBandQChange: (Int, Float) -> Unit,
    onBandTypeChange: (Int, EqFilterType) -> Unit,
    onBandEnabledChange: (Int, Boolean) -> Unit,
    onPreAmpChange: (Float) -> Unit,
    onAutoPreAmpChange: (Boolean) -> Unit,
    onResetEq: () -> Unit,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (EqPresetEntity) -> Unit,
    onApplyBuiltInPreset: (String, FloatArray) -> Unit,
    onDeletePreset: (EqPresetEntity) -> Unit,
    onOpenAudioSettings: () -> Unit = {}
) {
    val colors = LocalMetroColors.current
    var activeTab by remember { mutableStateOf(EqTabMode.GRAPHIC) }
    var selectedBandIndex by remember { mutableIntStateOf(0) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }

    val eqControlsEnabled = dspConfig.eqEnabled && !dspConfig.bitPerfectMode

    val eqPrimaryActions = remember(dspConfig.eqEnabled, dspConfig.bitPerfectMode, onResetEq, onToggleEqEnabled) {
        listOf(
            MetroAppBarAction(
                icon = Icons.Default.GraphicEq,
                label = if (dspConfig.eqEnabled) "eq on" else "eq off",
                active = dspConfig.eqEnabled && !dspConfig.bitPerfectMode,
                onClick = { if (!dspConfig.bitPerfectMode) onToggleEqEnabled(!dspConfig.eqEnabled) }
            ),
            MetroAppBarAction(
                icon = Icons.Default.Save,
                label = "save preset",
                onClick = { showSaveDialog = true }
            ),
            MetroAppBarAction(
                icon = Icons.Default.RestartAlt,
                label = "reset eq",
                onClick = onResetEq
            )
        )
    }

    val registerBottomBar = LocalMetroBottomBarRegistrar.current
    if (registerBottomBar != null) {
        LaunchedEffect(eqPrimaryActions) {
            registerBottomBar(
                MetroBottomBarConfig(
                    primaryActions = eqPrimaryActions,
                    secondaryActions = emptyList()
                )
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .metroScreenBackground()
            .statusBarsPadding()
    ) {
        // Header + inline Master EQ switch
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 6.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "10-BAND EQUALIZER",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    color = colors.onBackgroundMuted
                )
                Text(
                    text = "equalizer",
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.onBackground
                )
            }
            MetroToggleSwitch(
                checked = dspConfig.eqEnabled,
                enabled = !dspConfig.bitPerfectMode,
                onCheckedChange = onToggleEqEnabled
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Read-only Bit-Perfect bypass notice (keeps DAC/bit-perfect settings separated in Settings)
            if (dspConfig.bitPerfectMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.accent, RectangleShape)
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "bit-perfect mode is active — eq is bypassed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "settings",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accent,
                        modifier = Modifier.clickable(onClick = onOpenAudioSettings)
                    )
                }
            }

            // Live FFT Spectrum + Interactive Combined EQ Response Graph
            EqResponseGraph(
                dspConfig = dspConfig,
                spectrumBars = spectrumBars,
                selectedBandIndex = selectedBandIndex,
                accentColor = colors.accent,
                gridColor = colors.border,
                labelColor = colors.onBackgroundMuted,
                surfaceColor = colors.surface
            )

            // 2-Tab Mode Switcher: graphic | parametric
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                EqTabMode.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .border(
                                2.dp,
                                if (selected) colors.accent else colors.border,
                                RectangleShape
                            )
                            .background(if (selected) colors.accent else Color.Transparent)
                            .clickable { activeTab = tab }
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selected) colors.onAccent else colors.onBackground
                        )
                    }
                }
            }

            when (activeTab) {
                EqTabMode.GRAPHIC -> {
                    // Pre-Amp + Auto Headroom strip
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, colors.border, RectangleShape)
                            .background(colors.surfaceElevated)
                            .padding(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "pre-amp",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackground
                            )
                            Text(
                                text = String.format(Locale.US, "%+.1f dB", dspConfig.preAmpDb),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.accent
                            )
                        }
                        MetroSlider(
                            value = dspConfig.preAmpDb.coerceIn(-15f, 15f),
                            onValueChange = { raw ->
                                val snapped = (raw * 2f).roundToInt() / 2f
                                onPreAmpChange(snapped.coerceIn(-15f, 15f))
                            },
                            valueRange = -15f..15f,
                            enabled = eqControlsEnabled
                        )
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(
                                    text = "auto headroom",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onBackground
                                )
                                Text(
                                    text = "Automatically attenuate by peak boost to prevent clipping",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onBackgroundMuted
                                )
                            }
                            MetroToggleSwitch(
                                checked = dspConfig.autoPreAmpEnabled,
                                enabled = eqControlsEnabled,
                                onCheckedChange = onAutoPreAmpChange
                            )
                        }
                    }

                    // 10-Band Vertical Fader Rack (all 10 bands visible side-by-side)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "10-BAND GRAPHIC FADERS",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.accent
                            )
                            Text(
                                text = "double-tap fader to reset",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onBackgroundMuted
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.border, RectangleShape)
                                .background(colors.surface)
                                .padding(horizontal = 6.dp, vertical = 10.dp)
                        ) {
                            dspConfig.bands.forEach { band ->
                                VerticalEqFaderColumn(
                                    band = band,
                                    selected = selectedBandIndex == band.index,
                                    enabled = eqControlsEnabled && band.enabled,
                                    onSelect = { selectedBandIndex = band.index },
                                    onGainChange = { newGain ->
                                        selectedBandIndex = band.index
                                        onBandGainChange(band.index, newGain)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Built-In + Custom Presets Strip
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "PRESETS",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.accent
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            BUILT_IN_EQ_PRESETS.forEach { preset ->
                                MetroButton(
                                    text = preset.name,
                                    accent = activePresetName.equals(preset.name, ignoreCase = true),
                                    enabled = !dspConfig.bitPerfectMode,
                                    onClick = { onApplyBuiltInPreset(preset.name, preset.gains) }
                                )
                            }
                        }

                        if (presets.isNotEmpty()) {
                            Text(
                                text = "SAVED PRESETS",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.onBackgroundMuted
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                presets.forEach { preset ->
                                    val isSelected = activePresetName == preset.name
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .border(
                                                2.dp,
                                                if (isSelected) colors.accent else colors.onBackground,
                                                RectangleShape
                                            )
                                            .background(if (isSelected) colors.accent.copy(alpha = 0.14f) else Color.Transparent)
                                    ) {
                                        Text(
                                            text = preset.name.lowercase(),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (isSelected) colors.accent else colors.onBackground,
                                            modifier = Modifier
                                                .clickable(enabled = !dspConfig.bitPerfectMode) { onApplyPreset(preset) }
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Delete preset",
                                            tint = colors.onBackgroundMuted,
                                            modifier = Modifier
                                                .clickable { onDeletePreset(preset) }
                                                .padding(end = 8.dp)
                                                .size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                EqTabMode.PARAMETRIC -> {
                    val safeIdx = selectedBandIndex.coerceIn(0, (dspConfig.bands.size - 1).coerceAtLeast(0))
                    val band = dspConfig.bands.getOrNull(safeIdx)

                    // 10-band selector row
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        dspConfig.bands.forEach { b ->
                            val isSel = b.index == safeIdx
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .width(62.dp)
                                    .border(
                                        2.dp,
                                        when {
                                            isSel -> colors.accent
                                            !b.enabled -> colors.border
                                            else -> colors.onBackgroundMuted
                                        },
                                        RectangleShape
                                    )
                                    .background(if (isSel) colors.accent else Color.Transparent)
                                    .clickable { selectedBandIndex = b.index }
                                    .padding(vertical = 6.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "B${b.index + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSel) colors.onAccent else colors.onBackgroundMuted
                                    )
                                    Text(
                                        text = formatFreqCompact(b.frequencyHz),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSel) colors.onAccent else colors.onBackground,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (band != null) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.border, RectangleShape)
                                .background(colors.surfaceElevated)
                                .padding(14.dp)
                        ) {
                            // Band Enable toggle
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "band ${band.index + 1} enabled",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onBackground
                                )
                                MetroToggleSwitch(
                                    checked = band.enabled,
                                    enabled = eqControlsEnabled,
                                    onCheckedChange = { onBandEnabledChange(band.index, it) }
                                )
                            }

                            // Filter Type selector
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "FILTER TYPE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accent
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    EqFilterType.entries.forEach { type ->
                                        val isType = band.type == type
                                        Box(
                                            modifier = Modifier
                                                .border(
                                                    1.dp,
                                                    if (isType) colors.accent else colors.border,
                                                    RectangleShape
                                                )
                                                .background(if (isType) colors.accent else Color.Transparent)
                                                .clickable(enabled = eqControlsEnabled && band.enabled) {
                                                    onBandTypeChange(band.index, type)
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = type.label.lowercase(),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isType) colors.onAccent else colors.onBackground
                                            )
                                        }
                                    }
                                }
                            }

                            // Logarithmic Frequency slider (20 Hz .. 20 kHz)
                            val freqFraction = (ln(band.frequencyHz.coerceIn(20f, 20000f) / 20.0) / ln(1000.0)).toFloat().coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("frequency", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                                    Text(
                                        text = "${band.frequencyHz.roundToInt()} Hz",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.accent
                                    )
                                }
                                MetroSlider(
                                    value = freqFraction,
                                    onValueChange = { frac ->
                                        val hz = (20.0 * 1000.0.pow(frac.coerceIn(0f, 1f).toDouble())).toFloat()
                                        onBandFrequencyChange(band.index, hz.roundToInt().toFloat().coerceIn(20f, 20000f))
                                    },
                                    valueRange = 0f..1f,
                                    enabled = eqControlsEnabled && band.enabled
                                )
                            }

                            // Gain slider (-15 .. +15 dB)
                            val gainApplies = band.type == EqFilterType.PEAKING ||
                                band.type == EqFilterType.LOW_SHELF ||
                                band.type == EqFilterType.HIGH_SHELF
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("gain", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                                    Text(
                                        text = if (gainApplies) String.format(Locale.US, "%+.1f dB", band.gainDb) else "n/a",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (gainApplies) colors.accent else colors.onBackgroundMuted
                                    )
                                }
                                MetroSlider(
                                    value = band.gainDb.coerceIn(-15f, 15f),
                                    onValueChange = { raw ->
                                        val snapped = (raw * 2f).roundToInt() / 2f
                                        onBandGainChange(band.index, snapped.coerceIn(-15f, 15f))
                                    },
                                    valueRange = -15f..15f,
                                    enabled = eqControlsEnabled && band.enabled && gainApplies
                                )
                            }

                            // Q factor slider (0.30 .. 10.00)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("q factor", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                                    Text(
                                        text = String.format(Locale.US, "%.2f", band.q),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.accent
                                    )
                                }
                                MetroSlider(
                                    value = band.q.coerceIn(0.3f, 10.0f),
                                    onValueChange = { raw ->
                                        val snapped = (raw * 20f).roundToInt() / 20f
                                        onBandQChange(band.index, snapped.coerceIn(0.3f, 10.0f))
                                    },
                                    valueRange = 0.3f..10.0f,
                                    enabled = eqControlsEnabled && band.enabled
                                )
                            }
                        }
                    }
                }
            }
        }

        if (registerBottomBar == null) {
            MetroAppBar(primaryActions = eqPrimaryActions)
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            shape = RectangleShape,
            title = { Text("save eq preset") },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    placeholder = { Text("preset name") },
                    singleLine = true,
                    shape = RectangleShape
                )
            },
            confirmButton = {
                MetroButton(
                    text = "save",
                    accent = true,
                    onClick = {
                        onSavePreset(presetName)
                        presetName = ""
                        showSaveDialog = false
                    }
                )
            },
            dismissButton = {
                MetroButton(
                    text = "cancel",
                    onClick = { showSaveDialog = false }
                )
            }
        )
    }
}

@Composable
private fun VerticalEqFaderColumn(
    band: EqBandConfig,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val density = LocalDensity.current
    val currentOnGainChange by rememberUpdatedState(onGainChange)
    val currentOnSelect by rememberUpdatedState(onSelect)
    var trackHeightPx by remember { mutableIntStateOf(1) }

    val clampedGain = band.gainDb.coerceIn(-15f, 15f)
    // fraction 0f = top (+15 dB), 0.5f = center (0 dB), 1f = bottom (-15 dB)
    val topFraction = (15f - clampedGain) / 30f
    val thumbHeightDp = 14.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
    val usablePx = (trackHeightPx.toFloat() - thumbHeightPx).coerceAtLeast(1f)
    val thumbTopPx = (topFraction * usablePx).roundToInt()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Text(
            text = if (clampedGain == 0f) "0" else String.format(Locale.US, "%+.0f", clampedGain),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = if (selected && enabled) colors.accent else colors.onBackgroundMuted,
            maxLines = 1,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(4.dp))

        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .onSizeChanged { trackHeightPx = it.height.coerceAtLeast(1) }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = { currentOnGainChange(0f) },
                        onTap = { offset ->
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val frac = (offset.y / h).coerceIn(0f, 1f)
                            val gain = ((15f - frac * 30f) * 2f).roundToInt() / 2f
                            currentOnGainChange(gain.coerceIn(-15f, 15f))
                        }
                    )
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = { currentOnSelect() }
                    ) { change, _ ->
                        change.consume()
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val frac = (change.position.y / h).coerceIn(0f, 1f)
                        val gain = ((15f - frac * 30f) * 2f).roundToInt() / 2f
                        currentOnGainChange(gain.coerceIn(-15f, 15f))
                    }
                }
        ) {
            // Vertical track rail
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(colors.border)
            )
            // Center 0 dB tick
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(10.dp)
                    .height(1.dp)
                    .background(colors.onBackgroundMuted.copy(alpha = 0.5f))
            )
            // Active fill from 0 dB center to thumb
            val halfH = trackHeightPx / 2f
            val centerY = thumbTopPx + thumbHeightPx / 2f
            val fillTop = minOf(halfH, centerY).roundToInt()
            val fillHeightPx = kotlin.math.abs(centerY - halfH).roundToInt()
            val fillHeightDp = with(density) { fillHeightPx.toDp() }
            if (fillHeightPx > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset { IntOffset(0, fillTop) }
                        .width(4.dp)
                        .height(fillHeightDp)
                        .background(if (enabled) colors.accent else colors.onBackgroundMuted)
                )
            }
            // Sharp rectangular thumb
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, thumbTopPx) }
                    .size(width = 20.dp, height = thumbHeightDp)
                    .background(
                        when {
                            !enabled -> colors.onBackgroundMuted
                            selected -> colors.accent
                            else -> colors.onBackground
                        }
                    )
            )
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = formatFreqCompact(band.frequencyHz),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = if (selected) colors.onBackground else colors.onBackgroundMuted,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun EqResponseGraph(
    dspConfig: DspConfig,
    spectrumBars: FloatArray,
    selectedBandIndex: Int,
    accentColor: Color,
    gridColor: Color,
    labelColor: Color,
    surfaceColor: Color
) {
    val previewFilters = remember(dspConfig) {
        dspConfig.bands.map { band ->
            BiquadFilter().apply {
                configure(
                    type = band.type,
                    sampleRateHz = 48000,
                    freqHz = band.frequencyHz,
                    gainDb = if (dspConfig.eqEnabled && !dspConfig.bitPerfectMode && band.enabled) band.gainDb else 0f,
                    q = band.q
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, gridColor, RectangleShape)
            .background(surfaceColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val midY = h / 2f

                // Horizontal dB gridlines (+15, +7.5, 0, -7.5, -15)
                listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                    val y = frac * h
                    drawLine(
                        color = if (frac == 0.5f) labelColor.copy(alpha = 0.55f) else gridColor.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (frac == 0.5f) 1.2.dp.toPx() else 0.75.dp.toPx()
                    )
                }

                // Vertical log-frequency gridlines for the 10 bands
                DspConfig.DEFAULT_FREQUENCIES.forEach { f ->
                    val xFrac = (ln(f / 20.0) / ln(1000.0)).toFloat().coerceIn(0f, 1f)
                    val x = xFrac * w
                    drawLine(
                        color = gridColor.copy(alpha = 0.35f),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 0.75.dp.toPx()
                    )
                }

                // 32-bar live FFT spectrum overlay
                val barWidth = w / spectrumBars.size.coerceAtLeast(1)
                spectrumBars.forEachIndexed { idx, mag ->
                    val barH = mag * h * 0.88f
                    drawRect(
                        color = accentColor.copy(alpha = 0.24f),
                        topLeft = Offset(idx * barWidth + 1f, h - barH),
                        size = Size((barWidth - 2f).coerceAtLeast(1f), barH)
                    )
                }

                // Combined EQ frequency response curve (20 Hz .. 20 kHz log scale)
                val path = Path()
                val steps = 96
                for (i in 0..steps) {
                    val frac = i / steps.toFloat()
                    val freq = 20.0 * 1000.0.pow(frac.toDouble())
                    var totalDb = 0.0
                    if (dspConfig.eqEnabled && !dspConfig.bitPerfectMode) {
                        previewFilters.forEachIndexed { idx, filter ->
                            val b = dspConfig.bands.getOrNull(idx)
                            if (b != null && b.enabled && (b.gainDb != 0f || b.type == EqFilterType.LOW_CUT || b.type == EqFilterType.HIGH_CUT || b.type == EqFilterType.NOTCH)) {
                                totalDb += filter.magnitudeDbAt(freq.toFloat(), 48000)
                            }
                        }
                    }
                    val y = (midY - (totalDb.toFloat() / 15f) * midY).coerceIn(0f, h)
                    val x = frac * w
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = if (dspConfig.eqEnabled && !dspConfig.bitPerfectMode) accentColor else labelColor,
                    style = Stroke(width = 2.5.dp.toPx())
                )

                // Band marker nodes
                dspConfig.bands.forEach { band ->
                    val xFrac = (ln(band.frequencyHz.coerceIn(20f, 20000f) / 20.0) / ln(1000.0)).toFloat().coerceIn(0f, 1f)
                    val gainForNode = if (dspConfig.eqEnabled && !dspConfig.bitPerfectMode && band.enabled) band.gainDb else 0f
                    val y = (midY - (gainForNode / 15f) * midY).coerceIn(4f, h - 4f)
                    val isSel = band.index == selectedBandIndex
                    val nodeSize = if (isSel) 9.dp.toPx() else 6.dp.toPx()
                    drawRect(
                        color = if (isSel) accentColor else labelColor,
                        topLeft = Offset(xFrac * w - nodeSize / 2f, y - nodeSize / 2f),
                        size = Size(nodeSize, nodeSize)
                    )
                }
            }

            // dB scale labels on the left
            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxHeight()
            ) {
                Text("+15", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = labelColor)
                Text("0 dB", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = labelColor)
                Text("-15", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp, color = labelColor)
            }
        }
    }
}

private fun formatFreqCompact(freqHz: Float): String {
    return if (freqHz >= 1000f) {
        val khz = freqHz / 1000f
        if (khz == khz.roundToInt().toFloat()) "${khz.roundToInt()}k" else String.format(Locale.US, "%.1fk", khz)
    } else {
        "${freqHz.roundToInt()}"
    }
}
