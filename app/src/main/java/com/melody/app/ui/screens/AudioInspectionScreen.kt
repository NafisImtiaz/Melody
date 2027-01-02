package com.melody.app.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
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
import com.melody.app.audio.AospBatteryState
import com.melody.app.audio.AudioInspectionLogic
import com.melody.app.audio.AudioInspectionState
import com.melody.app.audio.BackgroundPowerIntents
import com.melody.app.audio.BackgroundPowerPolicy
import com.melody.app.audio.BitPerfectOutputMode
import com.melody.app.audio.DirectUsbVolumeMode
import com.melody.app.ui.metro.BitPerfectOutputSelector
import com.melody.app.ui.metro.LocalMetroAnimationsEnabled
import com.melody.app.ui.metro.LocalMetroBottomBarRegistrar
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.LocalMetroTurnstilePhase
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroBottomBarConfig
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroEyebrowStyle
import com.melody.app.ui.metro.MetroSlider
import com.melody.app.ui.metro.MetroToggleSwitch
import com.melody.app.ui.metro.TurnstilePhase
import com.melody.app.ui.metro.metroScreenBackground
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

private data class SignalStage(
    val label: String,
    val value: String,
    val isAccent: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioInspectionScreen(
    state: AudioInspectionState,
    bitPerfectOutputMode: BitPerfectOutputMode = BitPerfectOutputMode.OFF,
    softLimiterEnabled: Boolean,
    renegotiateOnDacConnect: Boolean,
    oemBackgroundActivityConfirmed: Boolean = false,
    bannerMessage: String?,
    onSelectBitPerfectOutputMode: (BitPerfectOutputMode) -> Unit = {},
    onSetRenegotiateOnDacConnect: (Boolean) -> Unit,
    onSetOemBackgroundActivityConfirmed: (Boolean) -> Unit = {},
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
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboard = LocalClipboardManager.current
    val currentRefreshVolume by rememberUpdatedState(onRefreshVolume)
    var bgPowerSnapshot by remember(context, oemBackgroundActivityConfirmed) {
        mutableStateOf(BackgroundPowerPolicy.inspect(context, oemBackgroundActivityConfirmed))
    }

    DisposableEffect(lifecycleOwner, context, oemBackgroundActivityConfirmed) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                bgPowerSnapshot = BackgroundPowerPolicy.inspect(context, oemBackgroundActivityConfirmed)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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
                    style = MetroEyebrowStyle,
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

        // 5-Stage Chromeless Vertical Metro Signal Rail
        item {
            val sourceStageVal = if (!state.hasActiveTrack || state.sourceSampleRateHz <= 0) {
                "idle"
            } else if (state.sourceSampleRateHz >= 2_822_400) {
                val label = state.sourceCodecLabel.takeIf { it != "[UNKNOWN]" && it.isNotBlank() }?.uppercase() ?: "DSD"
                "$label · 1-bit"
            } else {
                val rateK = formatRateShort(state.sourceSampleRateHz)
                val bits = if (state.sourceBitDepth > 0) "${state.sourceBitDepth}-bit" else "?b"
                "$rateK · $bits"
            }

            val melodyStageVal = when {
                !state.hasActiveTrack -> "idle"
                state.directUsbActive -> "uac2 bypass"
                state.requestedBitPerfect && state.isBitExact && state.streamEncodingLabel != "[UNKNOWN]" ->
                    "uac2 ${state.streamEncodingLabel}"
                state.requestedBitPerfect && state.isBitExact -> "uac2 bypass"
                state.streamEncodingLabel != "[UNKNOWN]" && !state.requestedBitPerfect ->
                    "${state.streamEncodingLabel} dsp"
                state.streamEncodingLabel != "[UNKNOWN]" -> state.streamEncodingLabel
                else -> "float32 dsp"
            }

            val outputStageVal = when {
                !state.hasActiveTrack || state.streamSampleRateHz <= 0 -> "idle"
                state.directUsbActive || state.isBitExact -> "direct usb"
                else -> "audio track"
            }

            val androidStageVal = when {
                state.directUsbActive -> "uac2\nbypass"
                !state.hasActiveTrack || state.streamSampleRateHz <= 0 -> "idle"
                state.isBitExact -> "bit-exact"
                state.androidHardwareRateHz > 0 -> "${formatRateShort(state.androidHardwareRateHz)} mix"
                else -> "48k mix"
            }

            val deviceStageVal = if (state.isUsbDac) {
                "${state.deviceName} · usb dac"
            } else {
                state.deviceTypeLabel
            }

            val stages = listOf(
                SignalStage("SOURCE", sourceStageVal, isAccent = false),
                SignalStage("MELODY", melodyStageVal, isAccent = false),
                SignalStage("OUTPUT", outputStageVal, isAccent = (state.directUsbActive || state.isBitExact) && state.hasActiveTrack),
                SignalStage("ANDROID", androidStageVal, isAccent = (state.directUsbActive || state.isBitExact) && state.hasActiveTrack),
                SignalStage("DEVICE", deviceStageVal, isAccent = false)
            )

            VerticalSignalFlowRail(
                stages = stages,
                isPlaying = state.isPlaying,
                accentColor = colors.accent,
                baseColor = colors.onBackground
            )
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
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("[AVAILABLE] ") }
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
                val decoderText = if (!state.hasActiveTrack) {
                    "[UNKNOWN] no active track"
                } else {
                    state.activeDecoderLabel
                }
                TaggedLine(
                    if (state.hasActiveTrack && state.activeDecoderLabel != "[UNKNOWN]") "[VERIFIED]" else "[UNKNOWN]",
                    "active decoder: $decoderText"
                )
                TaggedLine(
                    "[REQUESTED]",
                    "by melody: ${
                        when {
                            state.directUsbActive -> "direct usb uac 2.0"
                            state.requestedBitPerfect -> "TrueSource passthrough"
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

        // 5. DSP / TrueSource
        item {
            InspectionSection(title = "DSP / TrueSource") {
                Text(
                    text = state.processingSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackground
                )
                TaggedLine("[VERIFIED]", "TrueSource path: ${if (state.isBitExact) "bit-exact" else "not bit-exact"}")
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
                val showBatteryNotice = bgPowerSnapshot.shouldShowTrueSourceNotice(
                    bitPerfectMode = bitPerfectOutputMode != BitPerfectOutputMode.OFF,
                    directUsbActive = state.directUsbActive
                )
                if (showBatteryNotice) {
                    if (bgPowerSnapshot.needsAospExemption) {
                        val isRestricted = bgPowerSnapshot.aospState == AospBatteryState.RESTRICTED
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.accent, RectangleShape)
                                .background(colors.surfaceElevated)
                                .clickable {
                                    if (isRestricted) {
                                        BackgroundPowerIntents.openAppPowerSettings(context)
                                    } else {
                                        BackgroundPowerIntents.requestDozeExemption(context)
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = if (isRestricted) {
                                    "background playback restricted — tap to open app info and allow unrestricted battery usage"
                                } else {
                                    "battery optimization active — tap to exempt melody from android doze"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onBackground
                            )
                        }
                    } else if (bgPowerSnapshot.needsOemBackgroundActivity) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.accent, RectangleShape)
                                .background(colors.surfaceElevated)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = bgPowerSnapshot.oemProfile.inspectionNotice,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onBackground
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                MetroButton(
                                    text = "open app info",
                                    accent = true,
                                    onClick = { BackgroundPowerIntents.openAppPowerSettings(context) },
                                    modifier = Modifier.weight(1f)
                                )
                                MetroButton(
                                    text = "done",
                                    onClick = { onSetOemBackgroundActivityConfirmed(true) }
                                )
                            }
                        }
                    }
                }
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
private fun VerticalSignalFlowRail(
    stages: List<SignalStage>,
    isPlaying: Boolean,
    accentColor: Color,
    baseColor: Color,
    modifier: Modifier = Modifier
) {
    val animationsEnabled = LocalMetroAnimationsEnabled.current && LocalMetroMotionConfig.current.enabled
    val turnstilePhase = LocalMetroTurnstilePhase.current
    val isTransitionIdle = turnstilePhase == null || turnstilePhase == TurnstilePhase.Idle
    val isFlowActive = isPlaying && animationsEnabled && isTransitionIdle

    val progressState: State<Float>? = if (isFlowActive) {
        val infiniteTransition = rememberInfiniteTransition(label = "signal_flow")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "signal_flow_progress"
        )
    } else {
        null
    }

    val lastIdx = (stages.size - 1).coerceAtLeast(1)
    val nodeY = remember(stages.size) { mutableStateListOf(*Array(stages.size) { -1f }) }

    val cascadeEnd = 0.78f
    val holdEnd = 0.88f

    Box(modifier = modifier.fillMaxWidth()) {
        // Left rail Canvas aligned pixel-accurately to each measured row center Y (reads progress strictly in draw phase)
        Canvas(modifier = Modifier.matchParentSize()) {
            val allMeasured = nodeY.all { it >= 0f }
            if (!allMeasured || stages.isEmpty()) return@Canvas

            val progress = progressState?.value ?: -1f
            val isAnimating = isFlowActive && progress >= 0f
            val headIndex = if (isAnimating) {
                (progress / cascadeEnd).coerceIn(0f, 1f) * lastIdx.toFloat()
            } else {
                -1f
            }
            val trailFade = when {
                !isAnimating -> 0f
                progress <= holdEnd -> 1f
                else -> (1f - (progress - holdEnd) / (1f - holdEnd)).coerceIn(0f, 1f)
            }

            val centerX = 12.dp.toPx()
            val circleRadius = 4.dp.toPx()
            val chevronHalfW = 4.dp.toPx()
            val chevronHalfH = 3.dp.toPx()
            val gap = 5.dp.toPx()
            val strokeWidth = 1.5.dp.toPx()
            val inactiveLineColor = baseColor.copy(alpha = if (isAnimating) 0.22f else 0.28f)

            // 1. Vertical connector lines between adjacent stages with 5.dp gap above/below nodes
            for (i in 0 until stages.lastIndex) {
                val yStart = nodeY[i] + gap
                val yEnd = nodeY[i + 1] - gap
                if (yEnd <= yStart) continue

                drawLine(
                    color = inactiveLineColor,
                    start = Offset(centerX, yStart),
                    end = Offset(centerX, yEnd),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Butt
                )

                if (isAnimating && headIndex > i.toFloat()) {
                    val segFrac = (headIndex - i.toFloat()).coerceIn(0f, 1f)
                    val activeEndY = yStart + (yEnd - yStart) * segFrac
                    drawLine(
                        color = accentColor.copy(alpha = 0.95f * trailFade),
                        start = Offset(centerX, yStart),
                        end = Offset(centerX, activeEndY),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Butt
                    )
                }
            }

            // 2. Stage nodes: circles on SOURCE (0) & DEVICE (last), sharp downward chevrons in between
            val chevronPath = Path()
            for (i in stages.indices) {
                val cy = nodeY[i]
                val stage = stages[i]
                val nodeColor = if (isAnimating) {
                    val baseNodeColor = if (stage.isAccent) accentColor else baseColor.copy(alpha = 0.22f)
                    if (i.toFloat() <= headIndex) {
                        lerp(baseNodeColor, accentColor.copy(alpha = 0.95f), trailFade)
                    } else {
                        baseNodeColor
                    }
                } else {
                    if (stage.isAccent) accentColor else baseColor.copy(alpha = 0.28f)
                }

                if (i == 0 || i == stages.lastIndex) {
                    drawCircle(
                        color = nodeColor,
                        radius = circleRadius,
                        center = Offset(centerX, cy)
                    )
                } else {
                    chevronPath.reset()
                    chevronPath.moveTo(centerX - chevronHalfW, cy - chevronHalfH)
                    chevronPath.lineTo(centerX + chevronHalfW, cy - chevronHalfH)
                    chevronPath.lineTo(centerX, cy + chevronHalfH)
                    chevronPath.close()
                    drawPath(path = chevronPath, color = nodeColor)
                }
            }

            // 3. Traveling glowing signal pulse (Phase A: 0.00..0.78)
            if (isAnimating && progress <= cascadeEnd) {
                val i0 = floor(headIndex).toInt().coerceIn(0, stages.lastIndex)
                val i1 = (i0 + 1).coerceIn(0, stages.lastIndex)
                val frac = (headIndex - i0.toFloat()).coerceIn(0f, 1f)
                val yHead = nodeY[i0] + (nodeY[i1] - nodeY[i0]) * frac
                val glowRadius = 6.5.dp.toPx() // 13.dp diameter soft radial glow
                val coreRadius = 3.dp.toPx()   // 6.dp diameter crisp core

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(centerX, yHead),
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = Offset(centerX, yHead)
                )
                drawCircle(
                    color = accentColor,
                    radius = coreRadius,
                    center = Offset(centerX, yHead)
                )
            }

            // 4. Subtle pulse ring at DEVICE during hold (Phase B: 0.78..0.88)
            if (isAnimating && progress > cascadeEnd && progress <= holdEnd) {
                val holdFrac = ((progress - cascadeEnd) / (holdEnd - cascadeEnd)).coerceIn(0f, 1f)
                val ringRadius = circleRadius + (7.dp.toPx() * holdFrac)
                val ringAlpha = (1f - holdFrac) * 0.65f
                drawCircle(
                    color = accentColor.copy(alpha = ringAlpha),
                    radius = ringRadius,
                    center = Offset(centerX, nodeY[stages.lastIndex]),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }

        // Right text rows + 24.dp left rail spacer
        Column(
            verticalArrangement = Arrangement.spacedBy(11.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            stages.forEachIndexed { index, stage ->
                val valueColor = if (stage.isAccent) accentColor else baseColor

                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            val centerY = coords.positionInParent().y + coords.size.height / 2f
                            if (index < nodeY.size && nodeY[index] != centerY) {
                                nodeY[index] = centerY
                            }
                        }
                ) {
                    Spacer(Modifier.width(24.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        SignalStageLabelText(
                            label = stage.label,
                            index = index,
                            lastIdx = lastIdx,
                            cascadeEnd = cascadeEnd,
                            holdEnd = holdEnd,
                            isFlowActive = isFlowActive,
                            progressState = progressState,
                            baseColor = baseColor,
                            accentColor = accentColor
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stage.value,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = valueColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalStageLabelText(
    label: String,
    index: Int,
    lastIdx: Int,
    cascadeEnd: Float,
    holdEnd: Float,
    isFlowActive: Boolean,
    progressState: State<Float>?,
    baseColor: Color,
    accentColor: Color
) {
    val progress = progressState?.value ?: -1f
    val isAnimating = isFlowActive && progress >= 0f
    val highlightFraction = if (isAnimating) {
        val headIndex = (progress / cascadeEnd).coerceIn(0f, 1f) * lastIdx.toFloat()
        val trailFade = if (progress <= holdEnd) 1f else (1f - (progress - holdEnd) / (1f - holdEnd)).coerceIn(0f, 1f)
        val dist = abs(headIndex - index.toFloat())
        (1f - dist / 0.45f).coerceIn(0f, 1f) * trailFade
    } else {
        0f
    }
    val labelColor = lerp(
        baseColor.copy(alpha = 0.55f),
        accentColor,
        highlightFraction
    )
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontSize = 10.sp,
        letterSpacing = 1.sp,
        color = labelColor,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis
    )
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
            style = MetroEyebrowStyle,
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
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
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
