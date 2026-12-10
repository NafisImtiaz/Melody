package com.melody.app.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.melody.app.audio.AudioInspectionLogic
import com.melody.app.audio.AudioInspectionState
import com.melody.app.audio.BitPerfectOutputMode
import com.melody.app.audio.DirectUsbVolumeMode
import com.melody.app.ui.metro.BitPerfectOutputSelector
import com.melody.app.ui.metro.LocalMetroBottomBarRegistrar
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroBottomBarConfig
import com.melody.app.ui.metro.MetroSlider
import com.melody.app.ui.metro.MetroToggleSwitch
import com.melody.app.ui.metro.metroScreenBackground
import java.util.Locale
import kotlin.math.roundToInt

private val MetroGreen = Color(0xFF2ECC71)
private val MetroAmber = Color(0xFFF39C12)
private val MetroCrimson = Color(0xFFE74C3C)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioInspectionScreen(
    state: AudioInspectionState,
    bitPerfectOutputMode: BitPerfectOutputMode = BitPerfectOutputMode.OFF,
    softLimiterEnabled: Boolean,
    renegotiateOnDacConnect: Boolean,
    bannerMessage: String?,
    onSelectBitPerfectOutputMode: (BitPerfectOutputMode) -> Unit = {},
    onSetRenegotiateOnDacConnect: (Boolean) -> Unit,
    onSetSoftLimiterEnabled: (Boolean) -> Unit,
    onSetMediaVolumePercent: (Int) -> Unit,
    onRefreshVolume: () -> Unit,
    onRenegotiateNow: () -> Unit,
    onResetBitPerfectRoute: () -> Unit,
    onReadUsbDescriptors: () -> Unit,
    onBuildReport: () -> String,
    onShowBanner: (String) -> Unit
) {
    val colors = LocalMetroColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val currentRefreshVolume by rememberUpdatedState(onRefreshVolume)

    LaunchedEffect(Unit) {
        currentRefreshVolume()
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                    currentRefreshVolume()
                }
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val registerBottomBar = LocalMetroBottomBarRegistrar.current
    if (registerBottomBar != null) {
        val primaryActions = remember(onRenegotiateNow, onResetBitPerfectRoute, onReadUsbDescriptors, onBuildReport) {
            listOf(
                MetroAppBarAction(
                    icon = Icons.Default.Sync,
                    label = "re-sync",
                    onClick = onRenegotiateNow
                ),
                MetroAppBarAction(
                    icon = Icons.Default.RestartAlt,
                    label = "reset",
                    onClick = onResetBitPerfectRoute
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Usb,
                    label = "usb info",
                    onClick = onReadUsbDescriptors
                ),
                MetroAppBarAction(
                    icon = Icons.Default.ContentCopy,
                    label = "copy",
                    onClick = {
                        clipboard.setText(AnnotatedString(onBuildReport()))
                        onShowBanner("audio report copied")
                    }
                )
            )
        }
        LaunchedEffect(primaryActions) {
            registerBottomBar(
                MetroBottomBarConfig(
                    primaryActions = primaryActions,
                    secondaryActions = emptyList(),
                    hideOverflow = true
                )
            )
        }
    }

    var volumeSliderValue by remember {
        mutableFloatStateOf(
            if (state.directUsbActive) state.directUsbVolumePercent.coerceIn(0, 100).toFloat()
            else state.volumePercent.coerceIn(0, 100).toFloat()
        )
    }
    LaunchedEffect(state.volumePercent, state.directUsbActive, state.directUsbVolumePercent) {
        volumeSliderValue = if (state.directUsbActive) {
            state.directUsbVolumePercent.coerceIn(0, 100).toFloat()
        } else {
            state.volumePercent.coerceIn(0, 100).toFloat()
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .metroScreenBackground()
            .statusBarsPadding()
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "AUDIO & PLAYBACK",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    color = colors.onBackgroundMuted
                )
                Text(
                    text = "audio inspection",
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.onBackground
                )
            }
        }

        if (!bannerMessage.isNullOrBlank()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.accent)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = bannerMessage.lowercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onAccent
                    )
                }
            }
        }

        // 5-Stage Signal Chain Strip
        item {
            val sourceStageVal = if (!state.hasActiveTrack || state.sourceSampleRateHz <= 0) {
                "?"
            } else if (state.sourceSampleRateHz >= 2_822_400) {
                "${state.sourceCodecLabel.lowercase()}\n1-bit"
            } else {
                val rateK = formatRateShort(state.sourceSampleRateHz)
                val bits = if (state.sourceBitDepth > 0) "${state.sourceBitDepth}-bit" else "?b"
                "$rateK\n$bits"
            }
            val sourceBarColor = if (state.hasActiveTrack) colors.accent else colors.onBackgroundMuted.copy(alpha = 0.35f)

            val melodyStageVal = when {
                !state.hasActiveTrack -> "idle"
                !state.directUsbActive && state.requestedBitPerfect && state.isBitExact -> "bypass"
                state.streamEncodingLabel != "[UNKNOWN]" -> state.streamEncodingLabel.replace(" ", "\n")
                else -> "float32"
            }
            val melodyBarColor = when {
                !state.hasActiveTrack -> colors.onBackgroundMuted.copy(alpha = 0.35f)
                melodyStageVal == "bypass" -> MetroGreen
                else -> MetroAmber
            }

            val outputStageVal = when {
                state.directUsbActive -> "direct\nusb"
                state.hasActiveTrack && state.streamSampleRateHz > 0 -> "audio\ntrack"
                else -> "idle"
            }
            val outputBarColor = when {
                state.directUsbActive -> MetroGreen
                state.hasActiveTrack && state.streamSampleRateHz > 0 -> MetroGreen
                else -> colors.onBackgroundMuted.copy(alpha = 0.35f)
            }

            val androidStageVal = when {
                state.directUsbActive -> "uac2\nbypass"
                !state.hasActiveTrack || state.streamSampleRateHz <= 0 -> "idle"
                state.isBitExact -> "bit-exact"
                state.androidHardwareRateHz > 0 -> "${formatRateShort(state.androidHardwareRateHz)}\nmix"
                else -> "os\nmix"
            }
            val androidBarColor = when {
                state.directUsbActive -> MetroGreen
                !state.hasActiveTrack || state.streamSampleRateHz <= 0 -> colors.onBackgroundMuted.copy(alpha = 0.35f)
                state.isBitExact -> MetroGreen
                else -> MetroCrimson
            }

            val deviceBarColor = when {
                state.isUsbDac -> MetroGreen
                state.deviceTypeLabel == "wired" || state.deviceTypeLabel == "bt" -> colors.accent
                else -> colors.onBackgroundMuted.copy(alpha = 0.35f)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                SignalStageTile("SOURCE", sourceStageVal, sourceBarColor, Modifier.weight(1f).fillMaxHeight())
                SignalStageTile("MELODY", melodyStageVal, melodyBarColor, Modifier.weight(1f).fillMaxHeight())
                SignalStageTile("OUTPUT", outputStageVal, outputBarColor, Modifier.weight(1f).fillMaxHeight())
                SignalStageTile("ANDROID", androidStageVal, androidBarColor, Modifier.weight(1f).fillMaxHeight())
                SignalStageTile("DEVICE", state.deviceTypeLabel, deviceBarColor, Modifier.weight(1f).fillMaxHeight())
            }
        }

        // 1. CONNECTION
        item {
            InspectionSection(title = "CONNECTION") {
                TaggedLine("[VERIFIED]", "${state.deviceName} · ${state.deviceTypeLabel} (type ${state.audioDeviceTypeInt})")
                TaggedLine("[VERIFIED]", "connect events ${state.connectEvents} · disconnect events ${state.disconnectEvents}")
            }
        }

        // 2. OUTPUT CAPABILITIES
        item {
            InspectionSection(title = "OUTPUT CAPABILITIES") {
                if (state.supportedSampleRatesHz.isEmpty()) {
                    TaggedLine("[UNKNOWN]", "no output capabilities reported.")
                } else {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("[AVAILABLE] ") }
                            append("sample rates")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onBackground
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        state.supportedSampleRatesHz.forEach { rate ->
                            val isActive = state.hasActiveTrack && state.streamSampleRateHz == rate
                            Box(
                                modifier = Modifier
                                    .border(
                                        1.dp,
                                        if (isActive) colors.accent else colors.onBackgroundMuted,
                                        RectangleShape
                                    )
                                    .background(if (isActive) colors.accent else Color.Transparent)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "${formatRateShort(rate)}Hz",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isActive) colors.onAccent else colors.onBackground
                                )
                            }
                        }
                    }
                }
                val bitsText = if (state.supportedBitDepths.isEmpty()) "[UNKNOWN]" else state.supportedBitDepths.joinToString(", ") { "${it}-bit" }
                val chText = if (state.maxChannelCount > 0) "${state.maxChannelCount} ch" else "[UNKNOWN]"
                TaggedLine(if (state.supportedBitDepths.isEmpty()) "[UNKNOWN]" else "[AVAILABLE]", "bit depths: $bitsText · max channels: $chText")
                Text(
                    text = state.bitPerfectSupportNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackgroundMuted
                )
            }
        }

        // 3. NEGOTIATION: REQUESTED vs ACTUAL
        item {
            InspectionSection(title = "NEGOTIATION: REQUESTED vs ACTUAL") {
                val srcText = if (!state.hasActiveTrack || state.sourceSampleRateHz <= 0) {
                    "[UNKNOWN] no active track"
                } else {
                    val b = if (state.sourceBitDepth > 0) "${state.sourceBitDepth}-bit" else "[UNKNOWN]"
                    "${state.sourceSampleRateHz} Hz / $b / ${state.sourceChannelCount}ch (${state.sourceCodecLabel})"
                }
                TaggedLine(if (state.hasActiveTrack && state.sourceSampleRateHz > 0) "[VERIFIED]" else "[UNKNOWN]", "source: $srcText")
                TaggedLine(
                    "[REQUESTED]",
                    "by melody: ${
                        when {
                            state.directUsbActive -> "direct usb uac 2.0"
                            state.requestedBitPerfect -> "bit-perfect passthrough"
                            else -> "os mixer (float32 dsp)"
                        }
                    }"
                )
                val grantedText = if (state.streamSampleRateHz > 0) {
                    "${state.streamSampleRateHz} Hz / ${state.streamChannelCount}ch (${state.streamEncodingLabel})"
                } else {
                    "[UNKNOWN] no active audiotrack"
                }
                TaggedLine(if (state.streamSampleRateHz > 0) "[VERIFIED]" else "[UNKNOWN]", "stream granted: $grantedText")
                val hwText = if (state.androidHardwareRateHz > 0) "${state.androidHardwareRateHz} Hz" else "[UNKNOWN]"
                TaggedLine(if (state.androidHardwareRateHz > 0) "[VERIFIED]" else "[UNKNOWN]", "android hardware rate: $hwText")
            }
        }

        // 4. RESAMPLING
        item {
            InspectionSection(title = "RESAMPLING") {
                Text(
                    text = state.resamplingSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackground
                )
            }
        }

        // 5. DSP / BIT-PERFECT
        item {
            InspectionSection(title = "DSP / BIT-PERFECT") {
                Text(
                    text = state.processingSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackground
                )
                TaggedLine("[VERIFIED]", "bit-perfect path: ${if (state.isBitExact) "bit-exact" else "not bit-exact"}")
                TaggedLine("[VERIFIED]", "dsp modified ${state.dspModifiedBlocks} of ${state.dspTotalBlocks} blocks")
                Text(
                    text = state.bitPerfectReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onBackgroundMuted
                )
            }
        }

        // 6. BUFFER & UNDERRUNS
        item {
            InspectionSection(title = "BUFFER & UNDERRUNS") {
                val burstText = if (state.hardwareFramesPerBuffer > 0) "${state.hardwareFramesPerBuffer} frames" else "[UNKNOWN]"
                TaggedLine(if (state.hardwareFramesPerBuffer > 0) "[VERIFIED]" else "[UNKNOWN]", "hardware burst $burstText")
                val trackBufText = if (state.audioTrackBufferBytes > 0) {
                    val msPart = state.audioTrackBufferMs?.let {
                        String.format(Locale.US, " (%.1f ms)", it)
                    } ?: ""
                    "${state.audioTrackBufferBytes} bytes$msPart"
                } else {
                    "[UNKNOWN]"
                }
                TaggedLine(if (state.audioTrackBufferBytes > 0) "[VERIFIED]" else "[UNKNOWN]", "track buffer $trackBufText")
                TaggedLine("[VERIFIED]", "audio underruns ${state.underrunCount}")
            }
        }

        // 7. VOLUME
        item {
            InspectionSection(title = "VOLUME") {
                if (state.directUsbActive) {
                    val db = AudioInspectionLogic.formatVolumeDb(state.directUsbVolumeDb)
                    val line = if (state.directUsbVolumeMode == DirectUsbVolumeMode.HARDWARE_UAC2) {
                        "direct usb hardware volume (uac2 feature unit) · ${state.directUsbVolumePercent}% ($db)"
                    } else {
                        "direct usb 32-bit digital volume · ${state.directUsbVolumePercent}% ($db)"
                    }
                    TaggedLine("[VERIFIED]", line)
                } else {
                    val dbText = AudioInspectionLogic.formatVolumeDb(state.volumeDb)
                    TaggedLine(
                        "[VERIFIED]",
                        "android media volume ${state.volumePercent}% ($dbText for this output)"
                    )
                    Text(
                        text = "melody cannot tell whether a dac applies this in hardware or android applies it in software.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onBackgroundMuted
                    )
                }
            }
        }

        // 8. CONTROLS
        item {
            InspectionSection(title = "CONTROLS") {
                BitPerfectOutputSelector(
                    selectedMode = bitPerfectOutputMode,
                    onSelectMode = onSelectBitPerfectOutputMode
                )
                InspectionToggleRow(
                    label = "re-negotiate when dac connects",
                    checked = renegotiateOnDacConnect,
                    onCheckedChange = onSetRenegotiateOnDacConnect
                )
                InspectionToggleRow(
                    label = "soft limiter",
                    checked = softLimiterEnabled,
                    onCheckedChange = onSetSoftLimiterEnabled
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (state.directUsbActive) "direct usb volume" else "android media volume",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onBackground
                        )
                        Text(
                            text = "${volumeSliderValue.roundToInt().coerceIn(0, 100)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent
                        )
                    }
                    MetroSlider(
                        value = volumeSliderValue.coerceIn(0f, 100f),
                        onValueChange = { raw ->
                            val clamped = raw.roundToInt().coerceIn(0, 100)
                            volumeSliderValue = clamped.toFloat()
                            onSetMediaVolumePercent(clamped)
                        },
                        valueRange = 0f..100f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 9. USB DESCRIPTORS (HARDWARE)
        item {
            InspectionSection(title = "USB DESCRIPTORS (HARDWARE)") {
                Text(
                    text = state.usbDescriptorsReport,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onBackground
                )
            }
        }

        // 10. EVENTS
        item {
            InspectionSection(title = "EVENTS") {
                if (state.events.isEmpty()) {
                    Text(
                        text = "no events recorded yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onBackgroundMuted
                    )
                } else {
                    state.events.forEach { entry ->
                        Text(
                            text = entry,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onBackground
                        )
                    }
                }
            }
        }

        // 11. Bottom Honesty Note
        item {
            Text(
                text = "what android cannot do: change a dac's digital filter, gain stage, or clock. usb audio only exposes playback formats and (on some dacs) a volume that android itself handles. melody sends no vendor commands to the dac. everything above is read back from android or usb descriptors; nothing is simulated.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onBackgroundMuted,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun SignalStageTile(
    label: String,
    value: String,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    Column(
        modifier = modifier
            .border(1.dp, colors.onBackgroundMuted.copy(alpha = 0.3f), RectangleShape)
            .background(colors.surfaceElevated)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 5.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                color = colors.onBackgroundMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 13.sp,
                color = colors.onBackground,
                maxLines = 2,
                softWrap = true
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(barColor)
        )
    }
}

@Composable
private fun InspectionSection(
    title: String,
    content: @Composable () -> Unit
) {
    val colors = LocalMetroColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = colors.accent
        )
        content()
        Spacer(Modifier.height(4.dp))
        HorizontalDivider(
            thickness = 1.dp,
            color = colors.onBackgroundMuted.copy(alpha = 0.18f)
        )
    }
}

@Composable
private fun TaggedLine(tag: String, text: String) {
    val colors = LocalMetroColors.current
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(tag)
                append(' ')
            }
            append(text)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onBackground
    )
}

@Composable
private fun InspectionToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalMetroColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = colors.onBackground,
            modifier = Modifier.weight(1f)
        )
        MetroToggleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

private fun formatRateShort(rateHz: Int): String {
    return if (rateHz % 1000 == 0) {
        "${rateHz / 1000}k"
    } else {
        String.format(Locale.US, "%.1fk", rateHz / 1000f)
    }
}
