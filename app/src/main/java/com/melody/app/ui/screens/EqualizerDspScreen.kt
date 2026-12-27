package com.melody.app.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melody.app.audio.BiquadFilter
import com.melody.app.audio.DspConfig
import com.melody.app.audio.EqBandConfig
import com.melody.app.audio.EqFilterType
import com.melody.app.audio.EqMode
import com.melody.app.audio.ReplayGainMode
import com.melody.app.data.db.EqPresetEntity
import com.melody.app.data.parser.ParametricEqPreset
import com.melody.app.ui.metro.LocalMetroAnimationsEnabled
import com.melody.app.ui.metro.LocalMetroBottomBarRegistrar
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroHapticsEnabled
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.LocalMetroTurnstilePhase
import com.melody.app.ui.metro.MetroAppBar
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroBottomBarConfig
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroEaseIn
import com.melody.app.ui.metro.MetroEaseOut
import com.melody.app.ui.metro.MetroEyebrowStyle
import com.melody.app.ui.metro.MetroPivotEaseOut
import com.melody.app.ui.metro.MetroPivotHeader
import com.melody.app.ui.metro.MetroSlider
import com.melody.app.ui.metro.MetroToggleSwitch
import com.melody.app.ui.metro.TurnstilePhase
import com.melody.app.ui.metro.WP8_PIVOT_SWIPE_SETTLE_MS
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.metro.rememberIsCompactLandscape
import com.melody.app.ui.metro.rememberMetroPivotFlingBehavior
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private data class BuiltInEqPreset(
    val name: String,
    val gains: FloatArray
)

private enum class SavedPresetsFlyoutMode {
    GRAPHIC,
    PARAMETRIC
}

private data class SavedPresetFlyoutItem(
    val key: String,
    val name: String,
    val subtitle: String? = null,
    val isActive: Boolean,
    val onApply: () -> Unit,
    val onDelete: () -> Unit
)

private val BUILT_IN_EQ_PRESETS = listOf(
    BuiltInEqPreset("Flat", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    BuiltInEqPreset("Bass Boost", floatArrayOf(6.0f, 5.0f, 3.5f, 1.5f, 0f, 0f, 0f, 0f, 0.5f, 1.0f)),
    BuiltInEqPreset("Treble Boost", floatArrayOf(0f, 0f, 0f, 0f, 0f, 1.0f, 2.5f, 4.0f, 5.5f, 6.0f)),
    BuiltInEqPreset("Vocal", floatArrayOf(-2.0f, -1.5f, -0.5f, 1.5f, 3.5f, 4.0f, 3.0f, 1.5f, 0f, -1.0f)),
    BuiltInEqPreset("V-Shape", floatArrayOf(5.0f, 4.0f, 2.0f, -1.0f, -2.5f, -2.0f, 0f, 2.5f, 4.5f, 5.5f))
)

@Composable
fun EqualizerDspScreen(
    dspConfig: DspConfig,
    spectrumBarsFlow: StateFlow<FloatArray>,
    presets: List<EqPresetEntity>,
    activePresetName: String? = "Flat",
    parametricPresets: List<ParametricEqPreset> = emptyList(),
    activeParametricPresetName: String? = "flat",
    autoHeadroomDb: Float = 0f,
    onBack: () -> Unit,
    onToggleEqEnabled: (Boolean) -> Unit,
    onSetEqMode: (EqMode) -> Unit = {},
    onBandGainChange: (Int, Float) -> Unit,
    onPreAmpChange: (Float) -> Unit,
    onResetEq: () -> Unit,
    onSavePreset: (String) -> Unit,
    onRenamePreset: (EqPresetEntity?, String) -> Unit = { _, _ -> },
    onApplyPreset: (EqPresetEntity) -> Unit,
    onApplyBuiltInPreset: (String, FloatArray) -> Unit,
    onDeletePreset: (EqPresetEntity) -> Unit,
    onImportEq: (Uri, (String) -> Unit) -> Unit = { _, _ -> },
    onExportEq: (Uri, (String) -> Unit) -> Unit = { _, _ -> },
    onSetParametricBypass: (Boolean) -> Unit = {},
    onSetParametricPreAmpDb: (Float) -> Unit = {},
    onAddParametricBand: () -> Int = { -1 },
    onRemoveParametricBand: (Int) -> Unit = {},
    onUpdateParametricBand: (Int, (EqBandConfig) -> EqBandConfig) -> Unit = { _, _ -> },
    onResetParametricEq: () -> Unit = {},
    onApplyParametricPreset: (ParametricEqPreset) -> Unit = {},
    onSaveParametricPreset: (String) -> Unit = {},
    onDeleteParametricPreset: (String) -> Unit = {},
    onImportParametricEq: (Uri, (String) -> Unit) -> Unit = { _, _ -> },
    onExportParametricEq: (Uri, (String) -> Unit) -> Unit = { _, _ -> },
    onOpenAudioSettings: () -> Unit = {},
    onToggleAutoPreAmp: (Boolean) -> Unit = {},
    onSetReplayGainMode: (ReplayGainMode) -> Unit = {},
    onSetReplayGainPreAmpDb: (Float) -> Unit = {},
    onSetSoftLimiterEnabled: (Boolean) -> Unit = {},
    onSetCrossfeedEnabled: (Boolean) -> Unit = {},
    onSetCrossfeedLevel: (Float) -> Unit = {},
    onSetBalance: (Float) -> Unit = {},
    onSetMonoDownmixEnabled: (Boolean) -> Unit = {},
    onResetEffects: () -> Unit = {}
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val isCompactLandscape = rememberIsCompactLandscape()
    val scope = rememberCoroutineScope()
    val tabs = remember { listOf("graphic eq", "parametric", "effects") }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })

    var selectedBandIndex by remember { mutableIntStateOf(0) }
    var selectedPeqBandIndex by remember { mutableIntStateOf(0) }
    var slidersLocked by rememberSaveable { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }
    var showSavePeqDialog by remember { mutableStateOf(false) }
    var peqPresetName by remember { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf("") }
    var builtInMenuExpanded by remember { mutableStateOf(false) }
    var rgMenuExpanded by remember { mutableStateOf(false) }
    var activeFlyoutMode by remember { mutableStateOf<SavedPresetsFlyoutMode?>(null) }
    var renderedFlyoutMode by remember { mutableStateOf(SavedPresetsFlyoutMode.GRAPHIC) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(activeFlyoutMode) {
        if (activeFlyoutMode != null) {
            renderedFlyoutMode = activeFlyoutMode!!
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        activeFlyoutMode = null
    }

    BackHandler(enabled = activeFlyoutMode != null) {
        activeFlyoutMode = null
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(3000L)
            statusBanner = null
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportEq(uri) { msg -> statusBanner = msg }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            onExportEq(uri) { msg -> statusBanner = msg }
        }
    }

    val importPeqLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportParametricEq(uri) { msg ->
                selectedPeqBandIndex = 0
                statusBanner = msg
            }
        }
    }

    val exportPeqLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            onExportParametricEq(uri) { msg -> statusBanner = msg }
        }
    }

    val eqControlsEnabled = dspConfig.eqEnabled && !dspConfig.bitPerfectMode
    val eqSlidersEnabled = eqControlsEnabled && !slidersLocked
    val effectsEnabled = !dspConfig.bitPerfectMode
    val effectsSlidersEnabled = effectsEnabled && !slidersLocked

    val activeBuiltInMatch = BUILT_IN_EQ_PRESETS.firstOrNull {
        it.name.equals(activePresetName, ignoreCase = true)
    }
    val builtInDisplayLabel = (activeBuiltInMatch?.name ?: "custom").lowercase(Locale.US)

    val activeSavedMatch = presets.firstOrNull { it.name == activePresetName }

    val canRenameCurrent = activeBuiltInMatch == null && (activeSavedMatch == null || !activeSavedMatch.isBuiltIn)

    val currentEqEnabled by rememberUpdatedState(dspConfig.eqEnabled)
    val currentBitPerfect by rememberUpdatedState(dspConfig.bitPerfectMode)
    val currentAutoPreAmp by rememberUpdatedState(dspConfig.autoPreAmpEnabled)
    val currentSoftLimiter by rememberUpdatedState(dspConfig.softLimiterEnabled)
    val currentParametricBypass by rememberUpdatedState(dspConfig.parametricBypass)
    val currentToggleAutoPreAmp by rememberUpdatedState(onToggleAutoPreAmp)
    val currentSetSoftLimiter by rememberUpdatedState(onSetSoftLimiterEnabled)
    val currentSetParametricBypass by rememberUpdatedState(onSetParametricBypass)
    val currentAddParametricBand by rememberUpdatedState(onAddParametricBand)
    val currentResetParametricEq by rememberUpdatedState(onResetParametricEq)
    val currentResetEq by rememberUpdatedState(onResetEq)
    val currentResetEffects by rememberUpdatedState(onResetEffects)

    val currentPage = pagerState.currentPage
    val primaryActions = remember(
        currentPage,
        slidersLocked,
        dspConfig.autoPreAmpEnabled,
        dspConfig.bitPerfectMode,
        dspConfig.parametricBands.size
    ) {
        val lockAction = MetroAppBarAction(
            icon = if (slidersLocked) Icons.Default.Lock else Icons.Default.LockOpen,
            label = "lock",
            active = slidersLocked,
            onClick = { slidersLocked = !slidersLocked }
        )
        when (currentPage) {
            0 -> listOf(
                lockAction,
                MetroAppBarAction(
                    icon = Icons.Default.Shield,
                    label = "headroom",
                    active = dspConfig.autoPreAmpEnabled && !dspConfig.bitPerfectMode,
                    onClick = {
                        if (!currentBitPerfect) {
                            currentToggleAutoPreAmp(!currentAutoPreAmp)
                        } else {
                            statusBanner = "TrueSource mode is active — dsp is bypassed"
                        }
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Save,
                    label = "save preset",
                    onClick = { showSaveDialog = true }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.RestartAlt,
                    label = "reset eq",
                    onClick = currentResetEq
                )
            )
            1 -> listOf(
                lockAction,
                MetroAppBarAction(
                    icon = Icons.Default.Add,
                    label = "add band",
                    onClick = {
                        if (currentBitPerfect) {
                            statusBanner = "TrueSource mode is active — dsp is bypassed"
                        } else {
                            val newIdx = currentAddParametricBand()
                            if (newIdx >= 0) {
                                selectedPeqBandIndex = newIdx
                            } else {
                                statusBanner = "maximum 16 bands reached"
                            }
                        }
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Save,
                    label = "save",
                    onClick = { showSavePeqDialog = true }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.RestartAlt,
                    label = "reset",
                    onClick = {
                        currentResetParametricEq()
                        selectedPeqBandIndex = 0
                    }
                )
            )
            2 -> listOf(
                lockAction,
                MetroAppBarAction(
                    icon = Icons.Default.RestartAlt,
                    label = "reset effects",
                    onClick = currentResetEffects
                )
            )
            else -> emptyList()
        }
    }

    val secondaryActions = remember(
        currentPage,
        canRenameCurrent,
        activeSavedMatch,
        dspConfig.autoPreAmpEnabled,
        dspConfig.softLimiterEnabled,
        dspConfig.parametricBypass,
        dspConfig.bitPerfectMode
    ) {
        when (currentPage) {
            0 -> listOf(
                MetroAppBarAction(
                    icon = Icons.Default.Edit,
                    label = "rename preset",
                    onClick = {
                        if (canRenameCurrent) {
                            renameInput = activeSavedMatch?.name.orEmpty()
                            showRenameDialog = true
                        } else {
                            statusBanner = "default presets cannot be renamed"
                        }
                    }
                )
            )
            1 -> listOf(
                MetroAppBarAction(
                    icon = Icons.Default.FileDownload,
                    label = "import autoeq (.txt)",
                    onClick = {
                        if (currentBitPerfect) {
                            statusBanner = "TrueSource mode is active — dsp is bypassed"
                        } else {
                            importPeqLauncher.launch(arrayOf("text/plain", "*/*"))
                        }
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.FileUpload,
                    label = "export autoeq (.txt)",
                    onClick = { exportPeqLauncher.launch("melody_peq.txt") }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Shield,
                    label = if (dspConfig.autoPreAmpEnabled) "auto preamp: on" else "auto preamp: off",
                    onClick = {
                        if (currentBitPerfect) {
                            statusBanner = "TrueSource mode is active — dsp is bypassed"
                        } else {
                            currentToggleAutoPreAmp(!currentAutoPreAmp)
                        }
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.GraphicEq,
                    label = if (dspConfig.softLimiterEnabled) "soft limiter: on" else "soft limiter: off",
                    onClick = {
                        if (currentBitPerfect) {
                            statusBanner = "TrueSource mode is active — dsp is bypassed"
                        } else {
                            currentSetSoftLimiter(!currentSoftLimiter)
                        }
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.CompareArrows,
                    label = if (dspConfig.parametricBypass) "a/b bypass: on" else "a/b bypass: off",
                    onClick = {
                        if (currentBitPerfect) {
                            statusBanner = "TrueSource mode is active — dsp is bypassed"
                        } else {
                            currentSetParametricBypass(!currentParametricBypass)
                        }
                    }
                )
            )
            else -> emptyList()
        }
    }

    val registerBottomBar = LocalMetroBottomBarRegistrar.current
    if (registerBottomBar != null) {
        LaunchedEffect(primaryActions, secondaryActions) {
            registerBottomBar(
                MetroBottomBarConfig(
                    primaryActions = primaryActions,
                    secondaryActions = secondaryActions
                )
            )
        }
    }

    var tabScrollJob by remember { mutableStateOf<Job?>(null) }

    fun scrollToTab(targetPage: Int) {
        val safeTarget = targetPage.coerceIn(0, tabs.lastIndex)
        tabScrollJob?.cancel()
        tabScrollJob = scope.launch {
            val durationMs = motionConfig.scaleDuration(WP8_PIVOT_SWIPE_SETTLE_MS, isPage = true)
            if (durationMs <= 0) {
                pagerState.scrollToPage(safeTarget)
            } else {
                pagerState.animateScrollToPage(
                    safeTarget,
                    animationSpec = tween(durationMillis = durationMs, easing = MetroPivotEaseOut)
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .metroScreenBackground()
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                MetroPivotHeader(
                    title = "DSP",
                    tabs = tabs,
                    pagerState = pagerState,
                    onSelectTab = ::scrollToTab,
                    onBack = null,
                    circular = false
                )

                if (dspConfig.bitPerfectMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                            .border(1.dp, colors.accent, RectangleShape)
                            .background(colors.surfaceElevated)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "TrueSource mode is active — dsp is bypassed",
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

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    flingBehavior = rememberMetroPivotFlingBehavior(pagerState, motionConfig),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { page ->
                    when (page) {
                        // Pivot 0: 10-Band Graphic EQ
                        0 -> Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // 1. Master EQ Switch
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "equalizer",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.onBackground
                                )
                                MetroToggleSwitch(
                                    checked = dspConfig.eqEnabled && dspConfig.eqMode == EqMode.GRAPHIC,
                                    enabled = !dspConfig.bitPerfectMode,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            onSetEqMode(EqMode.GRAPHIC)
                                        } else {
                                            onToggleEqEnabled(false)
                                        }
                                    }
                                )
                            }

                            // 2. Live FFT Spectrum + Interactive Combined EQ Response Graph (+12 / 0 dB / -12)
                            EqResponseGraph(
                                dspConfig = dspConfig,
                                spectrumBarsFlow = spectrumBarsFlow,
                                selectedBandIndex = selectedBandIndex,
                                graphHeightDp = if (isCompactLandscape) 96 else 116,
                                accentColor = colors.accent,
                                gridColor = colors.border,
                                labelColor = colors.onBackgroundMuted,
                                surfaceColor = colors.surface
                            )

                            // 3. 10-Band Graphic EQ Vertical Faders (-12 dB to +12 dB)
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
                                        style = MetroEyebrowStyle,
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
                                            enabled = eqSlidersEnabled && band.enabled,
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

                            // 4. Pre-Amp Control (-12.0 dB to +12.0 dB)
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
                                        text = String.format(Locale.US, "%+.1f dB", dspConfig.preAmpDb.coerceIn(-12f, 12f)),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.accent
                                    )
                                }
                                MetroSlider(
                                    value = dspConfig.preAmpDb.coerceIn(-12f, 12f),
                                    onValueChange = { raw ->
                                        val snapped = (raw * 2f).roundToInt() / 2f
                                        onPreAmpChange(snapped.coerceIn(-12f, 12f))
                                    },
                                    valueRange = -12f..12f,
                                    enabled = eqSlidersEnabled
                                )
                            }

                            // 5. Dropdown: presets (5 built-in presets)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "PRESETS",
                                    style = MetroEyebrowStyle,
                                    color = colors.onBackgroundMuted
                                )
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(
                                                2.dp,
                                                if (builtInMenuExpanded) colors.accent else colors.border,
                                                RectangleShape
                                            )
                                            .background(colors.surfaceElevated)
                                            .clickable(enabled = !dspConfig.bitPerfectMode) {
                                                builtInMenuExpanded = true
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp)
                                    ) {
                                        Text(
                                            text = builtInDisplayLabel,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (!dspConfig.bitPerfectMode) colors.onBackground else colors.onBackgroundMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = if (builtInMenuExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = "Expand presets",
                                            tint = colors.onBackgroundMuted,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = builtInMenuExpanded,
                                        onDismissRequest = { builtInMenuExpanded = false },
                                        shape = RectangleShape,
                                        containerColor = colors.surfaceElevated,
                                        modifier = Modifier
                                            .fillMaxWidth(0.88f)
                                            .border(1.dp, colors.border, RectangleShape)
                                    ) {
                                        BUILT_IN_EQ_PRESETS.forEach { preset ->
                                            val isSelected = activeBuiltInMatch?.name == preset.name
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = preset.name.lowercase(Locale.US),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = if (isSelected) colors.accent else colors.onBackground
                                                    )
                                                },
                                                onClick = {
                                                    builtInMenuExpanded = false
                                                    onApplyBuiltInPreset(preset.name, preset.gains)
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // 6. Load Saved Preset (opens list-aware slide-up flyout above bottom app bar)
                            MetroActionRow(
                                label = "load saved preset",
                                trailing = "${presets.size}",
                                onClick = { activeFlyoutMode = SavedPresetsFlyoutMode.GRAPHIC }
                            )

                            // 7. Import EQ from text file
                            MetroActionRow(
                                label = "import eq",
                                enabled = !dspConfig.bitPerfectMode,
                                onClick = { importLauncher.launch(arrayOf("text/plain", "*/*")) }
                            )

                            // 8. Export current EQ as text file
                            MetroActionRow(
                                label = "export current eq as text",
                                onClick = { exportLauncher.launch("melody_eq.txt") }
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
                                        text = statusBanner.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.accent
                                    )
                                }
                            }
                        }

                        // Pivot 1: 16-Band Parametric EQ
                        1 -> ParametricEqPane(
                            dspConfig = dspConfig,
                            activePresetName = activeParametricPresetName,
                            autoHeadroomDb = autoHeadroomDb,
                            selectedBandIndex = selectedPeqBandIndex,
                            statusBanner = statusBanner,
                            onSelectBand = { selectedPeqBandIndex = it },
                            onSetEqMode = onSetEqMode,
                            onToggleEqEnabled = onToggleEqEnabled,
                            onUpdateBand = onUpdateParametricBand,
                            onRemoveBand = onRemoveParametricBand,
                            onSetParametricPreAmpDb = onSetParametricPreAmpDb,
                            presets = parametricPresets,
                            onApplyPreset = { preset ->
                                onApplyParametricPreset(preset)
                                selectedPeqBandIndex = 0
                            },
                            onOpenSavedPresetsFlyout = {
                                activeFlyoutMode = SavedPresetsFlyoutMode.PARAMETRIC
                            },
                            slidersLocked = slidersLocked
                        )

                // Pivot 2: Effects (Dynamics & Stereo Imaging)
                else -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "GAIN & DYNAMICS",
                        style = MetroEyebrowStyle,
                        color = colors.accent
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "REPLAYGAIN",
                            style = MetroEyebrowStyle,
                            color = colors.onBackgroundMuted
                        )
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        2.dp,
                                        if (rgMenuExpanded) colors.accent else colors.border,
                                        RectangleShape
                                    )
                                    .background(colors.surfaceElevated)
                                    .clickable(enabled = effectsEnabled) { rgMenuExpanded = true }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = dspConfig.replayGainMode.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (effectsEnabled) colors.onBackground else colors.onBackgroundMuted
                                )
                                Icon(
                                    imageVector = if (rgMenuExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = "Expand replaygain mode",
                                    tint = colors.onBackgroundMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = rgMenuExpanded,
                                onDismissRequest = { rgMenuExpanded = false },
                                shape = RectangleShape,
                                containerColor = colors.surfaceElevated,
                                modifier = Modifier
                                    .fillMaxWidth(0.88f)
                                    .border(1.dp, colors.border, RectangleShape)
                            ) {
                                ReplayGainMode.entries.forEach { mode ->
                                    val isSelected = dspConfig.replayGainMode == mode
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (isSelected) colors.accent else colors.onBackground
                                            )
                                        },
                                        onClick = {
                                            rgMenuExpanded = false
                                            onSetReplayGainMode(mode)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (dspConfig.replayGainMode != ReplayGainMode.OFF) {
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
                                    text = "replaygain pre-amp",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onBackground
                                )
                                Text(
                                    text = String.format(Locale.US, "%+.1f dB", dspConfig.replayGainPreAmpDb),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.accent
                                )
                            }
                            MetroSlider(
                                value = dspConfig.replayGainPreAmpDb.coerceIn(-6f, 6f),
                                onValueChange = { raw ->
                                    val snapped = (raw * 2f).roundToInt() / 2f
                                    onSetReplayGainPreAmpDb(snapped.coerceIn(-6f, 6f))
                                },
                                valueRange = -6f..6f,
                                enabled = effectsSlidersEnabled
                            )
                        }
                    }

                    DspMetroToggleRow(
                        title = "soft limiter",
                        subtitle = "smoothly prevents digital clipping on loud peaks",
                        checked = dspConfig.softLimiterEnabled,
                        enabled = effectsEnabled,
                        onCheckedChange = onSetSoftLimiterEnabled
                    )

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "STEREO & IMAGING",
                        style = MetroEyebrowStyle,
                        color = colors.accent
                    )

                    DspMetroToggleRow(
                        title = "crossfeed",
                        subtitle = "subtle left/right blend for natural headphone staging",
                        checked = dspConfig.crossfeedEnabled,
                        enabled = effectsEnabled,
                        onCheckedChange = onSetCrossfeedEnabled
                    )

                    if (dspConfig.crossfeedEnabled) {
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
                                    text = "crossfeed strength",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onBackground
                                )
                                Text(
                                    text = "${(dspConfig.crossfeedLevel * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.accent
                                )
                            }
                            MetroSlider(
                                value = dspConfig.crossfeedLevel.coerceIn(0f, 0.75f),
                                onValueChange = { onSetCrossfeedLevel(it.coerceIn(0f, 0.75f)) },
                                valueRange = 0f..0.75f,
                                enabled = effectsSlidersEnabled
                            )
                        }
                    }

                    // Channel Balance (-100% L .. center .. +100% R)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, colors.border, RectangleShape)
                            .background(colors.surfaceElevated)
                            .padding(12.dp)
                    ) {
                        val balanceText = when {
                            dspConfig.balance < -0.05f -> "L ${(-dspConfig.balance * 100f).roundToInt()}%"
                            dspConfig.balance > 0.05f -> "R ${(dspConfig.balance * 100f).roundToInt()}%"
                            else -> "center"
                        }
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "channel balance",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackground
                            )
                            Text(
                                text = balanceText,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.accent,
                                modifier = Modifier.clickable(enabled = effectsSlidersEnabled) {
                                    onSetBalance(0f)
                                }
                            )
                        }
                        MetroSlider(
                            value = dspConfig.balance.coerceIn(-1f, 1f),
                            onValueChange = { onSetBalance(it.coerceIn(-1f, 1f)) },
                            valueRange = -1f..1f,
                            enabled = effectsSlidersEnabled
                        )
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "-100% L",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onBackgroundMuted
                            )
                            Text(
                                text = "center",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onBackgroundMuted,
                                modifier = Modifier.clickable(enabled = effectsSlidersEnabled) {
                                    onSetBalance(0f)
                                }
                            )
                            Text(
                                text = "+100% R",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onBackgroundMuted
                            )
                        }
                    }

                    DspMetroToggleRow(
                        title = "mono downmix",
                        subtitle = "combines left and right channels into mono",
                        checked = dspConfig.monoDownmixEnabled,
                        enabled = effectsEnabled,
                        onCheckedChange = onSetMonoDownmixEnabled
                    )
                }
            }
        }
            }

            // Shared list-aware bottom flyout overlay (anchored above bottom app bar, never covering it)
            val flyoutEyebrow = when (renderedFlyoutMode) {
                SavedPresetsFlyoutMode.GRAPHIC -> "GRAPHIC EQ"
                SavedPresetsFlyoutMode.PARAMETRIC -> "PARAMETRIC EQ"
            }
            val flyoutItems = when (renderedFlyoutMode) {
                SavedPresetsFlyoutMode.GRAPHIC -> presets.map { preset ->
                    SavedPresetFlyoutItem(
                        key = "geq_${preset.id}",
                        name = preset.name,
                        subtitle = null,
                        isActive = activePresetName == preset.name,
                        onApply = {
                            onApplyPreset(preset)
                            activeFlyoutMode = null
                        },
                        onDelete = { onDeletePreset(preset) }
                    )
                }
                SavedPresetsFlyoutMode.PARAMETRIC -> parametricPresets
                    .filterNot { it.isBuiltIn }
                    .map { preset ->
                        SavedPresetFlyoutItem(
                            key = "peq_${preset.id}",
                            name = preset.name,
                            subtitle = String.format(
                                Locale.US,
                                "%d bands · preamp %+.1f dB",
                                preset.bands.size,
                                preset.preAmpDb
                            ),
                            isActive = activeParametricPresetName.equals(preset.name, ignoreCase = true),
                            onApply = {
                                onApplyParametricPreset(preset)
                                selectedPeqBandIndex = 0
                                activeFlyoutMode = null
                            },
                            onDelete = { onDeleteParametricPreset(preset.id) }
                        )
                    }
            }

            SavedPresetsBottomFlyout(
                visible = activeFlyoutMode != null,
                eyebrow = flyoutEyebrow,
                title = "load saved preset",
                items = flyoutItems,
                controlsEnabled = !dspConfig.bitPerfectMode,
                isCompactLandscape = isCompactLandscape,
                onDismiss = { activeFlyoutMode = null }
            )
        }

        if (registerBottomBar == null) {
            MetroAppBar(
                primaryActions = primaryActions,
                secondaryActions = secondaryActions
            )
        }
    }

    if (showSavePeqDialog) {
        AlertDialog(
            onDismissRequest = { showSavePeqDialog = false },
            shape = RectangleShape,
            title = { Text("save parametric preset") },
            text = {
                OutlinedTextField(
                    value = peqPresetName,
                    onValueChange = { peqPresetName = it },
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
                        val trimmed = peqPresetName.trim()
                        if (trimmed.isNotEmpty()) {
                            onSaveParametricPreset(trimmed)
                            statusBanner = "saved preset: $trimmed"
                        }
                        peqPresetName = ""
                        showSavePeqDialog = false
                    }
                )
            },
            dismissButton = {
                MetroButton(
                    text = "cancel",
                    onClick = { showSavePeqDialog = false }
                )
            }
        )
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

    if (showRenameDialog) {
        val trimmedRename = renameInput.trim()
        val conflictsWithBuiltIn = BUILT_IN_EQ_PRESETS.any {
            it.name.equals(trimmedRename, ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            shape = RectangleShape,
            containerColor = colors.surface,
            titleContentColor = colors.onBackground,
            title = { Text("rename eq preset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = renameInput,
                        onValueChange = { renameInput = it },
                        placeholder = { Text("new preset name") },
                        singleLine = true,
                        shape = RectangleShape
                    )
                    if (conflictsWithBuiltIn) {
                        Text(
                            text = "cannot use a default preset name",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent
                        )
                    }
                }
            },
            confirmButton = {
                MetroButton(
                    text = "rename",
                    accent = true,
                    enabled = trimmedRename.isNotEmpty() && !conflictsWithBuiltIn,
                    onClick = {
                        onRenamePreset(activeSavedMatch, trimmedRename)
                        statusBanner = "preset renamed to $trimmedRename"
                        renameInput = ""
                        showRenameDialog = false
                    }
                )
            },
            dismissButton = {
                MetroButton(
                    text = "cancel",
                    onClick = { showRenameDialog = false }
                )
            }
        )
    }
}

@Composable
private fun SavedPresetsBottomFlyout(
    visible: Boolean,
    eyebrow: String,
    title: String,
    items: List<SavedPresetFlyoutItem>,
    controlsEnabled: Boolean,
    isCompactLandscape: Boolean,
    onDismiss: () -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val enterMs = motionConfig.scaleDuration(240, isPage = false)
    val exitMs = motionConfig.scaleDuration(190, isPage = false)
    val scrimColor = if (colors.isDark) {
        colors.background.copy(alpha = 0.65f)
    } else {
        colors.onBackground.copy(alpha = 0.40f)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        val maxSheetHeight = maxHeight * 0.75f

        AnimatedVisibility(
            visible = visible,
            enter = if (!animationsActive || enterMs <= 0) {
                EnterTransition.None
            } else {
                fadeIn(tween(durationMillis = enterMs, easing = MetroEaseOut))
            },
            exit = if (!animationsActive || exitMs <= 0) {
                ExitTransition.None
            } else {
                fadeOut(tween(durationMillis = exitMs, easing = MetroEaseIn))
            },
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = if (!animationsActive || enterMs <= 0) {
                EnterTransition.None
            } else {
                slideInVertically(
                    animationSpec = tween(durationMillis = enterMs, easing = MetroEaseOut),
                    initialOffsetY = { it }
                )
            },
            exit = if (!animationsActive || exitMs <= 0) {
                ExitTransition.None
            } else {
                slideOutVertically(
                    animationSpec = tween(durationMillis = exitMs, easing = MetroEaseIn),
                    targetOffsetY = { it }
                )
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 10.dp else 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .border(2.dp, colors.border, RectangleShape)
                    .background(colors.surface)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .then(if (isCompactLandscape) Modifier.navigationBarsPadding() else Modifier)
                    .padding(horizontal = 20.dp, vertical = if (isCompactLandscape) 14.dp else 18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = eyebrow.uppercase(Locale.US),
                            style = MetroEyebrowStyle,
                            color = colors.onBackgroundMuted
                        )
                        Text(
                            text = title,
                            style = if (isCompactLandscape) {
                                MaterialTheme.typography.headlineSmall
                            } else {
                                MaterialTheme.typography.headlineMedium
                            },
                            color = colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .border(2.dp, colors.border, RectangleShape)
                            .clickable(onClick = onDismiss)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "close saved presets",
                            tint = colors.onBackground,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (items.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = if (isCompactLandscape) 14.dp else 20.dp)
                    ) {
                        Text(
                            text = "no saved custom presets yet",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onBackgroundMuted
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                    ) {
                        items(items, key = { it.key }) { item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        2.dp,
                                        if (item.isActive) colors.accent else colors.border,
                                        RectangleShape
                                    )
                                    .background(colors.surfaceElevated)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable(enabled = controlsEnabled, onClick = item.onApply)
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = when {
                                                !controlsEnabled -> colors.onBackgroundDisabled
                                                item.isActive -> colors.accent
                                                else -> colors.onBackground
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.subtitle != null) {
                                            Text(
                                                text = item.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (controlsEnabled) {
                                                    colors.onBackgroundMuted
                                                } else {
                                                    colors.onBackgroundDisabled
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (item.isActive) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "active",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accent
                                        )
                                    }
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clickable(onClick = item.onDelete)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "delete preset ${item.name}",
                                        tint = colors.onBackgroundMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DspMetroToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalMetroColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.border, RectangleShape)
            .background(colors.surfaceElevated)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) colors.onBackground else colors.onBackgroundMuted
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onBackgroundMuted
            )
        }
        MetroToggleSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun MetroActionRow(
    label: String,
    trailing: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = LocalMetroColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .border(2.dp, if (enabled) colors.onBackground else colors.border, RectangleShape)
            .background(colors.surfaceElevated)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) colors.onBackground else colors.onBackgroundMuted
        )
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelLarge,
                color = colors.accent
            )
        }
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
    val hapticsEnabled = LocalMetroHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val currentOnGainChange by rememberUpdatedState(onGainChange)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val trackHeightDp = 172.dp
    val trackHeightPx = with(density) { trackHeightDp.toPx() }
    val lastGainRef = remember { floatArrayOf(band.gainDb) }
    lastGainRef[0] = band.gainDb

    val clampedGain = band.gainDb.coerceIn(-12f, 12f)
    // fraction 0f = top (+12 dB), 0.5f = center (0 dB), 1f = bottom (-12 dB)
    val topFraction = (12f - clampedGain) / 24f
    val thumbHeightDp = 14.dp
    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
    val usablePx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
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
                .height(trackHeightDp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = {
                            if (currentHapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            currentOnGainChange(0f)
                        },
                        onTap = { offset ->
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val frac = (offset.y / h).coerceIn(0f, 1f)
                            val gain = ((12f - frac * 24f) * 2f).roundToInt() / 2f
                            val clamped = gain.coerceIn(-12f, 12f)
                            if (currentHapticsEnabled && clamped == 0f && lastGainRef[0] != 0f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            currentOnGainChange(clamped)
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
                        val gain = ((12f - frac * 24f) * 2f).roundToInt() / 2f
                        val clamped = gain.coerceIn(-12f, 12f)
                        val prev = lastGainRef[0]
                        if (currentHapticsEnabled && ((clamped == 0f && prev != 0f) || (prev < 0f && clamped > 0f) || (prev > 0f && clamped < 0f))) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        lastGainRef[0] = clamped
                        currentOnGainChange(clamped)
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

private val EMPTY_SPECTRUM_BARS = FloatArray(0)

@Composable
private fun EqResponseGraph(
    dspConfig: DspConfig,
    spectrumBarsFlow: StateFlow<FloatArray>,
    selectedBandIndex: Int,
    graphHeightDp: Int,
    accentColor: Color,
    gridColor: Color,
    labelColor: Color,
    surfaceColor: Color
) {
    val turnstilePhase = LocalMetroTurnstilePhase.current
    val isTransitionIdle = turnstilePhase == null || turnstilePhase == TurnstilePhase.Idle
    val spectrumBarsState = spectrumBarsFlow.collectAsState()
    val previewFilters = remember(dspConfig) {
        dspConfig.bands.map { band ->
            BiquadFilter().apply {
                configure(
                    type = band.type,
                    sampleRateHz = 48000,
                    freqHz = band.frequencyHz,
                    gainDb = if (dspConfig.eqEnabled && !dspConfig.bitPerfectMode && band.enabled) {
                        band.gainDb.coerceIn(-12f, 12f)
                    } else {
                        0f
                    },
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
                .height(graphHeightDp.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 8f) return@Canvas
                val midY = h / 2f

                // Horizontal dB gridlines (+12, +6, 0, -6, -12)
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

                // 32-bar live FFT spectrum overlay (read strictly inside draw phase, paused mid-transition)
                val spectrumBars = if (isTransitionIdle) spectrumBarsState.value else EMPTY_SPECTRUM_BARS
                if (spectrumBars.isNotEmpty()) {
                    val barWidth = w / spectrumBars.size
                    spectrumBars.forEachIndexed { idx, mag ->
                        val barH = mag * h * 0.88f
                        drawRect(
                            color = accentColor.copy(alpha = 0.24f),
                            topLeft = Offset(idx * barWidth + 1f, h - barH),
                            size = Size((barWidth - 2f).coerceAtLeast(1f), barH)
                        )
                    }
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
                    val y = (midY - (totalDb.toFloat() / 12f) * midY).coerceIn(0f, h)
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
                    val gainForNode = if (dspConfig.eqEnabled && !dspConfig.bitPerfectMode && band.enabled) {
                        band.gainDb.coerceIn(-12f, 12f)
                    } else {
                        0f
                    }
                    val y = (midY - (gainForNode / 12f) * midY).coerceIn(4f, h - 4f)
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
                Text("+12", style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text("0 dB", style = MaterialTheme.typography.labelSmall, color = labelColor)
                Text("-12", style = MaterialTheme.typography.labelSmall, color = labelColor)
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
