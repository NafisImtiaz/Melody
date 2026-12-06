package com.melody.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.melody.app.audio.ActiveOutputDevice
import com.melody.app.audio.BiquadFilter
import com.melody.app.audio.DspConfig
import com.melody.app.audio.EqFilterType
import com.melody.app.audio.ReplayGainMode
import com.melody.app.data.db.EqPresetEntity
import com.melody.app.ui.metro.LocalMetroAnimationsEnabled
import com.melody.app.ui.metro.LocalMetroBottomBarRegistrar
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.MetroAppBar
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroBottomBarConfig
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroEaseIn
import com.melody.app.ui.metro.MetroEaseOut
import com.melody.app.ui.metro.MetroSlider
import com.melody.app.ui.metro.MetroToggleSwitch
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.viewmodel.DeviceDspProfile
import kotlin.math.ln
import kotlin.math.pow

@Composable
fun EqualizerDspScreen(
    dspConfig: DspConfig,
    spectrumBars: FloatArray,
    presets: List<EqPresetEntity>,
    outputDevice: ActiveOutputDevice = ActiveOutputDevice(),
    autoSwitchDsp: Boolean = true,
    linkedProfile: DeviceDspProfile? = null,
    activePresetName: String? = null,
    dspBannerMessage: String? = null,
    onBack: () -> Unit,
    onUpdateConfig: (DspConfig) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    onBandTypeChange: (Int, EqFilterType) -> Unit,
    onResetEq: () -> Unit,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (EqPresetEntity) -> Unit,
    onSetAutoSwitchDsp: (Boolean) -> Unit = {},
    onToggleLinkCurrentDevice: (Boolean) -> Unit = {}
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val bannerEnterMs = motionConfig.scaleDuration(220)
    val bannerExitMs = motionConfig.scaleDuration(180)
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }

    val eqPrimaryActions = remember(onResetEq) {
        listOf(
            MetroAppBarAction(Icons.Default.Save, "save preset", onClick = { showSaveDialog = true }),
            MetroAppBarAction(Icons.Default.RestartAlt, "reset eq", onClick = onResetEq)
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
        Text(
            text = "dsp & eq",
            style = MaterialTheme.typography.headlineLarge,
            color = colors.onBackground,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            AnimatedVisibility(
                visible = !dspBannerMessage.isNullOrBlank(),
                enter = if (animationsActive && bannerEnterMs > 0) {
                    expandVertically(tween(bannerEnterMs, easing = MetroEaseOut)) + fadeIn(tween(bannerEnterMs, easing = MetroEaseOut))
                } else {
                    EnterTransition.None
                },
                exit = if (animationsActive && bannerExitMs > 0) {
                    shrinkVertically(tween(bannerExitMs, easing = MetroEaseIn)) + fadeOut(tween(bannerExitMs, easing = MetroEaseIn))
                } else {
                    ExitTransition.None
                }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.accent)
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = dspBannerMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onBackground
                    )
                }
            }

            // Active Output Device Auto-Profile Strip (0dp sharp corners)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.border)
                    .background(colors.surfaceElevated)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ACTIVE OUTPUT",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent
                )
                Text(
                    text = outputDevice.deviceKey,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "auto-assign to this device",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onBackground
                        )
                        Text(
                            text = if (linkedProfile != null) {
                                "Linked: ${linkedProfile.label}"
                            } else {
                                "Link current EQ/DSP profile to ${outputDevice.deviceKey}"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                    }
                    MetroToggleSwitch(
                        checked = linkedProfile != null,
                        onCheckedChange = onToggleLinkCurrentDevice
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "auto-switch profiles by device",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onBackground
                        )
                        Text(
                            text = "Automatically load saved EQ/DSP when output changes",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                    }
                    MetroToggleSwitch(
                        checked = autoSwitchDsp,
                        onCheckedChange = onSetAutoSwitchDsp
                    )
                }
            }

            // Bit-Perfect Mode Toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (dspConfig.bitPerfectMode) colors.accent else colors.surfaceElevated)
                    .padding(14.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "bit-perfect mode",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (dspConfig.bitPerfectMode) colors.onAccent else colors.onBackground
                    )
                    Text(
                        text = "Bypasses all EQ, crossfeed, and volume DSP",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (dspConfig.bitPerfectMode) colors.onAccent.copy(alpha = 0.85f) else colors.onBackgroundMuted
                    )
                }
                MetroToggleSwitch(
                    checked = dspConfig.bitPerfectMode,
                    onCheckedChange = { onUpdateConfig(dspConfig.copy(bitPerfectMode = it)) }
                )
            }

            // Live FFT Spectrum + Combined EQ Frequency Curve
            EqSpectrumCanvas(
                dspConfig = dspConfig,
                spectrumBars = spectrumBars,
                accentColor = colors.accent,
                gridColor = colors.border,
                surfaceColor = colors.surface
            )

            // EQ Enable & Presets Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("10-band parametric eq", style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                MetroToggleSwitch(
                    checked = dspConfig.eqEnabled,
                    enabled = !dspConfig.bitPerfectMode,
                    onCheckedChange = { onUpdateConfig(dspConfig.copy(eqEnabled = it)) }
                )
            }

            if (presets.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    presets.forEach { preset ->
                        MetroButton(
                            text = preset.name,
                            accent = activePresetName == preset.name,
                            enabled = !dspConfig.bitPerfectMode,
                            onClick = { onApplyPreset(preset) }
                        )
                    }
                }
            }

            // 10-Band EQ Sliders
            dspConfig.bands.forEach { band ->
                val freqLabel = if (band.frequencyHz >= 1000f) "${(band.frequencyHz / 1000f).toInt()}kHz" else "${band.frequencyHz.toInt()}Hz"
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(freqLabel, style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                        Text(
                            text = band.type.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                            modifier = Modifier.clickable(enabled = !dspConfig.bitPerfectMode) {
                                val next = EqFilterType.entries[(band.type.ordinal + 1) % EqFilterType.entries.size]
                                onBandTypeChange(band.index, next)
                            }
                        )
                        Text(
                            text = "%+.1f dB".format(band.gainDb),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                    }
                    MetroSlider(
                        value = band.gainDb,
                        onValueChange = { onBandGainChange(band.index, it) },
                        valueRange = -12f..12f,
                        enabled = dspConfig.eqEnabled && !dspConfig.bitPerfectMode
                    )
                }
            }

            // Crossfeed
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("crossfeed", style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                    Text("Natural speaker-like headphone staging", style = MaterialTheme.typography.bodyMedium, color = colors.onBackgroundMuted)
                }
                MetroToggleSwitch(
                    checked = dspConfig.crossfeedEnabled,
                    enabled = !dspConfig.bitPerfectMode,
                    onCheckedChange = { onUpdateConfig(dspConfig.copy(crossfeedEnabled = it)) }
                )
            }
            if (dspConfig.crossfeedEnabled) {
                MetroSlider(
                    value = dspConfig.crossfeedLevel,
                    onValueChange = { onUpdateConfig(dspConfig.copy(crossfeedLevel = it)) },
                    valueRange = 0f..0.75f,
                    enabled = !dspConfig.bitPerfectMode
                )
            }

            // Stereo Balance
            Column {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("stereo balance", style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                    Text(
                        text = when {
                            dspConfig.balance < -0.05f -> "L ${( -dspConfig.balance * 100 ).toInt()}%"
                            dspConfig.balance > 0.05f -> "R ${( dspConfig.balance * 100 ).toInt()}%"
                            else -> "Center"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onBackgroundMuted
                    )
                }
                MetroSlider(
                    value = dspConfig.balance,
                    onValueChange = { onUpdateConfig(dspConfig.copy(balance = it)) },
                    valueRange = -1f..1f,
                    enabled = !dspConfig.bitPerfectMode
                )
            }

            // ReplayGain Mode
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("replay gain", style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReplayGainMode.entries.forEach { mode ->
                        MetroButton(
                            text = mode.label,
                            selected = dspConfig.replayGainMode == mode,
                            enabled = !dspConfig.bitPerfectMode,
                            onClick = { onUpdateConfig(dspConfig.copy(replayGainMode = mode)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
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
private fun EqSpectrumCanvas(
    dspConfig: DspConfig,
    spectrumBars: FloatArray,
    accentColor: Color,
    gridColor: Color,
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

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .background(surfaceColor)
            .padding(8.dp)
    ) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        // 0 dB center line
        drawLine(gridColor, Offset(0f, midY), Offset(w, midY), strokeWidth = 1.dp.toPx())

        // 32-bar FFT spectrum
        val barWidth = w / spectrumBars.size.coerceAtLeast(1)
        spectrumBars.forEachIndexed { idx, mag ->
            val barH = mag * h * 0.9f
            drawRect(
                color = accentColor.copy(alpha = 0.28f),
                topLeft = Offset(idx * barWidth + 1f, h - barH),
                size = Size((barWidth - 2f).coerceAtLeast(1f), barH)
            )
        }

        // Combined EQ frequency response curve (20Hz .. 20kHz log scale)
        val path = Path()
        val steps = 64
        for (i in 0..steps) {
            val frac = i / steps.toFloat()
            val freq = 20.0 * 1000.0.pow(frac.toDouble())
            var totalDb = 0.0
            previewFilters.forEach { totalDb += it.magnitudeDbAt(freq.toFloat(), 48000) }
            val y = (midY - (totalDb.toFloat() / 15f) * midY).coerceIn(0f, h)
            val x = frac * w
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = accentColor, style = Stroke(width = 2.5.dp.toPx()))
    }
}
