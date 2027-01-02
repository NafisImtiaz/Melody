package com.melody.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.melody.app.BuildConfig
import com.melody.app.data.AppUpdateManager
import com.melody.app.audio.ActiveOutputDevice
import com.melody.app.audio.AospBatteryState
import com.melody.app.audio.AudioDecoderPriority
import com.melody.app.audio.AudioFocusMode
import com.melody.app.audio.BackgroundPowerIntents
import com.melody.app.audio.BackgroundPowerPolicy
import com.melody.app.audio.BitPerfectOutputMode
import com.melody.app.audio.DefaultSleepTimerOption
import com.melody.app.audio.DsdConversionQuality
import com.melody.app.audio.DsdOutputMode
import com.melody.app.audio.DsdTargetPcmRate
import com.melody.app.audio.DspConfig
import com.melody.app.audio.HeadsetButtonBehavior
import com.melody.app.audio.NotificationActionStyle
import com.melody.app.audio.ReplayGainMode
import com.melody.app.audio.TrackTapBehavior
import com.melody.app.data.db.ExcludedFolderEntity
import com.melody.app.data.scanner.AlbumArtPriority
import com.melody.app.ui.metro.BitPerfectOutputSelector
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.MetroAccent
import com.melody.app.ui.metro.MetroAccentsPickerOverlay
import com.melody.app.ui.metro.MetroAnimationType
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroEyebrowStyle
import com.melody.app.ui.metro.MetroSettingTitleStyle
import com.melody.app.ui.metro.MetroSlider
import com.melody.app.ui.metro.MetroStartupTab
import com.melody.app.ui.metro.MetroThemeMode
import com.melody.app.ui.metro.MetroToggleSwitch
import com.melody.app.ui.metro.MetroTurnstileEaseOut
import com.melody.app.ui.metro.NowPlayingControlStyle
import com.melody.app.ui.metro.Wp10ButtonPlacement
import com.melody.app.ui.metro.metroListEntrance
import androidx.compose.foundation.layout.heightIn
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.metro.metroTilt
import com.melody.app.ui.metro.rememberIsCompactLandscape
import com.melody.app.ui.viewmodel.DeviceDspProfile
import kotlin.math.roundToInt

enum class SettingsCategory(val title: String) {
    APPEARANCE("appearance"),
    TRUESOURCE("TrueSource"),
    DSD("DSD"),
    AUDIO_PLAYBACK("audio & playback"),
    CONTROLS_GESTURES("controls & gestures"),
    LIBRARY("library"),
    BACKUP_DATA("backup & data"),
    ABOUT("about")
}

@Composable
fun SettingsHubScreen(
    themeMode: MetroThemeMode,
    accent: MetroAccent,
    customAccentHex: String? = null,
    savedCustomAccents: List<String> = emptyList(),
    animationType: MetroAnimationType = MetroAnimationType.TURNSTILE,
    outputDevice: ActiveOutputDevice,
    dspConfig: DspConfig,
    bitPerfectOutputMode: BitPerfectOutputMode = BitPerfectOutputMode.OFF,
    dsdOutputMode: DsdOutputMode = DsdOutputMode.PCM,
    dsdConversionQuality: DsdConversionQuality = DsdConversionQuality.HIGH,
    dsdTargetPcmRate: DsdTargetPcmRate = DsdTargetPcmRate.RATE_88200,
    gaplessPlayback: Boolean = true,
    crossfadeSec: Int = 0,
    nowPlayingArtworkGestures: Boolean = true,
    headsetButtonBehavior: HeadsetButtonBehavior = HeadsetButtonBehavior.STANDARD,
    defaultSleepTimer: DefaultSleepTimerOption = DefaultSleepTimerOption.MIN_30,
    autoScanOnStartup: Boolean = true,
    excludedFoldersCount: Int = 0,
    localLyrics: Boolean = true,
    artworkCacheSizeBytes: Long = 0L,
    onOpenCategory: (SettingsCategory) -> Unit,
    onOpenEqualizer: () -> Unit = {}
) {
    val colors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    val activeAccentLabel = remember(accent, customAccentHex, savedCustomAccents) {
        val activeHex = customAccentHex
        if (activeHex == null) {
            accent.label.lowercase()
        } else {
            val customIdx = savedCustomAccents.indexOfFirst { it.equals(activeHex, ignoreCase = true) }
            if (customIdx >= 0) "custom${customIdx + 1}" else activeHex.lowercase()
        }
    }
    val categories = remember { SettingsCategory.entries }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .metroScreenBackground()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = if (isCompactLandscape) 4.dp else 8.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 12.dp else 20.dp)
        ) {
            item(key = "settings_hub_header") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.metroListEntrance(index = 0)
                ) {
                    Text(
                        text = "MELODY",
                        style = MetroEyebrowStyle,
                        color = colors.onBackgroundMuted
                    )
                    Text(
                        text = "settings",
                        style = if (isCompactLandscape) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium,
                        color = colors.onBackground
                    )
                }
            }

            itemsIndexed(
                items = categories,
                key = { _, category -> category.name }
            ) { idx, category ->
                val entranceIndex = if (idx >= 3) idx + 2 else idx + 1
                val subtitle = when (category) {
                    SettingsCategory.APPEARANCE ->
                        "${themeMode.label.lowercase()} · $activeAccentLabel · ${animationType.label}"
                    SettingsCategory.TRUESOURCE ->
                        "${bitPerfectOutputMode.label.lowercase()} · ${outputDevice.name} · ${if (dspConfig.bitPerfectMode) "dsp bypassed" else "os mixer"}"
                    SettingsCategory.DSD ->
                        if (dsdOutputMode == DsdOutputMode.DOP) {
                            "dop (dsd over pcm) · 100% digital vol"
                        } else {
                            "pcm conversion · ${dsdConversionQuality.label.lowercase()} · ${dsdTargetPcmRate.label.lowercase()}"
                        }
                    SettingsCategory.AUDIO_PLAYBACK ->
                        "${if (gaplessPlayback) "gapless" else "standard"} · replaygain ${dspConfig.replayGainMode.label.lowercase()} · crossfade ${if (crossfadeSec == 0) "off" else "${crossfadeSec}s"}"
                    SettingsCategory.CONTROLS_GESTURES ->
                        "${if (nowPlayingArtworkGestures) "gestures on" else "gestures off"} · headset ${headsetButtonBehavior.label} · sleep ${defaultSleepTimer.label}"
                    SettingsCategory.LIBRARY ->
                        "${if (autoScanOnStartup) "auto-scan on" else "manual scan"} · $excludedFoldersCount excluded · ${if (localLyrics) "local lyrics" else "lyrics off"}"
                    SettingsCategory.BACKUP_DATA ->
                        String.format("json & .m3u8 playlists · cache %.1f MB", artworkCacheSizeBytes / (1024.0 * 1024.0))
                    SettingsCategory.ABOUT ->
                        "melody v${BuildConfig.VERSION_NAME} · diagnostics & licenses"
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 12.dp else 20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .metroListEntrance(index = entranceIndex)
                            .metroTilt(onClick = { onOpenCategory(category) })
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = category.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.onBackground
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (category == SettingsCategory.DSD) {
                        val dspSubtitle = if (dspConfig.bitPerfectMode) {
                            "bypassed while TrueSource is active"
                        } else {
                            val eqLabel = if (dspConfig.eqEnabled) "eq on (${dspConfig.eqMode.name.lowercase()})" else "eq off"
                            "$eqLabel · preamp ${String.format("%+.1f dB", dspConfig.preAmpDb)}"
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .metroListEntrance(index = 4)
                                .metroTilt(onClick = onOpenEqualizer)
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = "DSP + EQ",
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.onBackground
                            )
                            Text(
                                text = dspSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onBackgroundMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

data class SettingsCategoryState(
    val themeMode: MetroThemeMode,
    val accent: MetroAccent,
    val customAccentHex: String? = null,
    val savedCustomAccents: List<String> = emptyList(),
    val amoledPureBlack: Boolean = false,
    val albumGradientEnabled: Boolean = true,
    val artistWatermarkEnabled: Boolean = true,
    val animationsEnabled: Boolean = true,
    val animationType: MetroAnimationType = MetroAnimationType.TURNSTILE,
    val startupTab: MetroStartupTab = MetroStartupTab.NOW_PLAYING,
    val nowPlayingControlStyle: NowPlayingControlStyle = NowPlayingControlStyle.WINDOWS_PHONE_8_1,
    val wp10ButtonPlacement: Wp10ButtonPlacement = Wp10ButtonPlacement.MIDDLE,
    val showAudioQualityBadge: Boolean = false,
    val keepScreenOn: Boolean = false,
    val showRemainingTime: Boolean = false,
    val hiddenCollectionItems: Set<String> = emptySet(),
    val scrollbarPosition: com.melody.app.ui.metro.CollectionScrollbarPosition = com.melody.app.ui.metro.CollectionScrollbarPosition.RIGHT,
    val outputDevice: ActiveOutputDevice,
    val isBitExact: Boolean = false,
    val isDirectUsbActive: Boolean = false,
    val dspConfig: DspConfig,
    val autoSwitchDsp: Boolean = true,
    val linkedProfile: DeviceDspProfile? = null,
    val gaplessPlayback: Boolean = true,
    val crossfadeSec: Int = 0,
    val audioFocusMode: AudioFocusMode = AudioFocusMode.DUCK,
    val decoderPriority: AudioDecoderPriority = AudioDecoderPriority.MEDIA_CODEC,
    val fadeOnPauseResume: Boolean = false,
    val trackTapBehavior: TrackTapBehavior = TrackTapBehavior.PLAY_ALL_FROM_HERE,
    val playbackSpeed: Float = 1.0f,
    val resetSpeedOnNextTrack: Boolean = true,
    val dsdConversionQuality: DsdConversionQuality = DsdConversionQuality.HIGH,
    val dsdTargetPcmRate: DsdTargetPcmRate = DsdTargetPcmRate.RATE_88200,
    val dsdOutputMode: DsdOutputMode = DsdOutputMode.PCM,
    val bitPerfectOutputMode: BitPerfectOutputMode = BitPerfectOutputMode.OFF,
    val renegotiateOnDacConnect: Boolean = true,
    val oemBackgroundActivityConfirmed: Boolean = false,
    val resumeOnLaunch: Boolean = true,
    val pauseOnDisconnect: Boolean = true,
    val autoPlayOnConnect: Boolean = false,
    val swipeMiniPlayerToSkip: Boolean = true,
    val nowPlayingArtworkGestures: Boolean = true,
    val hapticFeedback: Boolean = true,
    val headsetButtonBehavior: HeadsetButtonBehavior = HeadsetButtonBehavior.STANDARD,
    val notificationActionStyle: NotificationActionStyle = NotificationActionStyle.STANDARD,
    val defaultSleepTimer: DefaultSleepTimerOption = DefaultSleepTimerOption.MIN_30,
    val fadeOutOnSleepTimer: Boolean = true,
    val isScanning: Boolean = false,
    val minTrackDurationSec: Int = 0,
    val excludedFolders: List<ExcludedFolderEntity> = emptyList(),
    val autoScanOnStartup: Boolean = true,
    val albumArtPriority: AlbumArtPriority = AlbumArtPriority.EMBEDDED_FIRST,
    val splitMultiArtist: Boolean = false,
    val localLyrics: Boolean = true,
    val ignoreLeadingArticles: Boolean = true,
    val hideCueBackingFiles: Boolean = true,
    val includeSettingsInBackup: Boolean = true,
    val artworkCacheSizeBytes: Long = 0L,
    val libraryStatusMessage: String? = null,
    val isCheckingForUpdate: Boolean = false,
    val updateAboutStatusMessage: String? = null,
    val changelogVersionLabel: String? = null,
    val changelogText: String? = null,
    val isChangelogForPendingUpdate: Boolean = false
)

class SettingsCategoryCallbacks(
    val onBack: () -> Unit,
    val onSetThemeMode: (MetroThemeMode) -> Unit,
    val onSetAccent: (MetroAccent) -> Unit,
    val onAddCustomAccent: (String) -> Unit = {},
    val onSelectCustomAccent: (String) -> Unit = {},
    val onRemoveCustomAccent: (String) -> Unit = {},
    val onSetAmoledPureBlack: (Boolean) -> Unit = {},
    val onSetAlbumGradientEnabled: (Boolean) -> Unit = {},
    val onSetArtistWatermarkEnabled: (Boolean) -> Unit = {},
    val onSetAnimationType: (MetroAnimationType) -> Unit = {},
    val onSetStartupTab: (MetroStartupTab) -> Unit = {},
    val onSetNowPlayingControlStyle: (NowPlayingControlStyle) -> Unit = {},
    val onSetWp10ButtonPlacement: (Wp10ButtonPlacement) -> Unit = {},
    val onSetShowAudioQualityBadge: (Boolean) -> Unit = {},
    val onSetKeepScreenOn: (Boolean) -> Unit = {},
    val onSetShowRemainingTime: (Boolean) -> Unit = {},
    val onOpenCollectionListSheet: () -> Unit = {},
    val onSetScrollbarPosition: (com.melody.app.ui.metro.CollectionScrollbarPosition) -> Unit = {},
    val onSelectBitPerfectOutputMode: (BitPerfectOutputMode) -> Unit = {},
    val onSetRenegotiateOnDacConnect: (Boolean) -> Unit = {},
    val onUpdateDspConfig: (DspConfig) -> Unit = {},
    val onSetCrossfeedEnabled: (Boolean) -> Unit = {},
    val onSetCrossfeedLevel: (Float) -> Unit = {},
    val onSetBalance: (Float) -> Unit = {},
    val onSetAutoSwitchDsp: (Boolean) -> Unit = {},
    val onToggleLinkCurrentDevice: (Boolean) -> Unit = {},
    val onSetGaplessPlayback: (Boolean) -> Unit = {},
    val onSetReplayGainMode: (ReplayGainMode) -> Unit = {},
    val onSetReplayGainPreAmpDb: (Float) -> Unit = {},
    val onSetCrossfadeSec: (Int) -> Unit = {},
    val onSetAudioFocusMode: (AudioFocusMode) -> Unit = {},
    val onSetDecoderPriority: (AudioDecoderPriority) -> Unit = {},
    val onSetFadeOnPauseResume: (Boolean) -> Unit = {},
    val onSetTrackTapBehavior: (TrackTapBehavior) -> Unit = {},
    val onSetPlaybackSpeed: (Float) -> Unit = {},
    val onSetResetSpeedOnNextTrack: (Boolean) -> Unit = {},
    val onSetDsdConversionQuality: (DsdConversionQuality) -> Unit = {},
    val onSetDsdTargetPcmRate: (DsdTargetPcmRate) -> Unit = {},
    val onSetDsdOutputMode: (DsdOutputMode) -> Unit = {},
    val onSetResumeOnLaunch: (Boolean) -> Unit = {},
    val onSetPauseOnDisconnect: (Boolean) -> Unit = {},
    val onSetAutoPlayOnConnect: (Boolean) -> Unit = {},
    val onSetSwipeMiniPlayerToSkip: (Boolean) -> Unit = {},
    val onSetNowPlayingArtworkGestures: (Boolean) -> Unit = {},
    val onSetHapticFeedback: (Boolean) -> Unit = {},
    val onSetHeadsetButtonBehavior: (HeadsetButtonBehavior) -> Unit = {},
    val onSetNotificationActionStyle: (NotificationActionStyle) -> Unit = {},
    val onSetDefaultSleepTimer: (DefaultSleepTimerOption) -> Unit = {},
    val onSetFadeOutOnSleepTimer: (Boolean) -> Unit = {},
    val onRescanLibrary: () -> Unit,
    val onPickSafFolder: () -> Unit,
    val onSetMinTrackDurationSec: (Int) -> Unit = {},
    val onPickExcludeFolder: () -> Unit = {},
    val onRemoveExcludedFolder: (String) -> Unit = {},
    val onSetAutoScanOnStartup: (Boolean) -> Unit = {},
    val onSetAlbumArtPriority: (AlbumArtPriority) -> Unit = {},
    val onSetSplitMultiArtist: (Boolean) -> Unit = {},
    val onSetLocalLyrics: (Boolean) -> Unit = {},
    val onSetIgnoreLeadingArticles: (Boolean) -> Unit = {},
    val onSetHideCueBackingFiles: (Boolean) -> Unit = {},
    val onSetIncludeSettingsInBackup: (Boolean) -> Unit = {},
    val onExportBackup: () -> Unit = {},
    val onImportBackup: () -> Unit = {},
    val onExportPlaylistsM3u: () -> Unit = {},
    val onImportPlaylistsM3u: () -> Unit = {},
    val onClearArtworkCache: () -> Unit = {},
    val onClearRecentlyPlayed: () -> Unit = {},
    val onResetPlayCounts: () -> Unit = {},
    val onExportDebugLog: () -> String = { "" },
    val onCheckForUpdate: () -> Unit = {},
    val onOpenAudioInspection: () -> Unit = {}
)

@Composable
fun SettingsCategoryScreen(
    category: SettingsCategory,
    state: SettingsCategoryState,
    callbacks: SettingsCategoryCallbacks
) {
    val themeMode = state.themeMode
    val accent = state.accent
    val customAccentHex = state.customAccentHex
    val savedCustomAccents = state.savedCustomAccents
    val amoledPureBlack = state.amoledPureBlack
    val albumGradientEnabled = state.albumGradientEnabled
    val artistWatermarkEnabled = state.artistWatermarkEnabled
    val animationsEnabled = state.animationsEnabled
    val animationType = state.animationType
    val startupTab = state.startupTab
    val nowPlayingControlStyle = state.nowPlayingControlStyle
    val wp10ButtonPlacement = state.wp10ButtonPlacement
    val showAudioQualityBadge = state.showAudioQualityBadge
    val keepScreenOn = state.keepScreenOn
    val showRemainingTime = state.showRemainingTime
    val hiddenCollectionItems = state.hiddenCollectionItems
    val scrollbarPosition = state.scrollbarPosition
    val outputDevice = state.outputDevice
    val isBitExact = state.isBitExact
    val isDirectUsbActive = state.isDirectUsbActive
    val dspConfig = state.dspConfig
    val autoSwitchDsp = state.autoSwitchDsp
    val linkedProfile = state.linkedProfile
    val gaplessPlayback = state.gaplessPlayback
    val crossfadeSec = state.crossfadeSec
    val audioFocusMode = state.audioFocusMode
    val decoderPriority = state.decoderPriority
    val fadeOnPauseResume = state.fadeOnPauseResume
    val trackTapBehavior = state.trackTapBehavior
    val playbackSpeed = state.playbackSpeed
    val resetSpeedOnNextTrack = state.resetSpeedOnNextTrack
    val dsdConversionQuality = state.dsdConversionQuality
    val dsdTargetPcmRate = state.dsdTargetPcmRate
    val dsdOutputMode = state.dsdOutputMode
    val bitPerfectOutputMode = state.bitPerfectOutputMode
    val renegotiateOnDacConnect = state.renegotiateOnDacConnect
    val resumeOnLaunch = state.resumeOnLaunch
    val pauseOnDisconnect = state.pauseOnDisconnect
    val autoPlayOnConnect = state.autoPlayOnConnect
    val swipeMiniPlayerToSkip = state.swipeMiniPlayerToSkip
    val nowPlayingArtworkGestures = state.nowPlayingArtworkGestures
    val hapticFeedback = state.hapticFeedback
    val headsetButtonBehavior = state.headsetButtonBehavior
    val notificationActionStyle = state.notificationActionStyle
    val defaultSleepTimer = state.defaultSleepTimer
    val fadeOutOnSleepTimer = state.fadeOutOnSleepTimer
    val isScanning = state.isScanning
    val minTrackDurationSec = state.minTrackDurationSec
    val excludedFolders = state.excludedFolders
    val autoScanOnStartup = state.autoScanOnStartup
    val albumArtPriority = state.albumArtPriority
    val splitMultiArtist = state.splitMultiArtist
    val localLyrics = state.localLyrics
    val ignoreLeadingArticles = state.ignoreLeadingArticles
    val hideCueBackingFiles = state.hideCueBackingFiles
    val includeSettingsInBackup = state.includeSettingsInBackup
    val artworkCacheSizeBytes = state.artworkCacheSizeBytes
    val libraryStatusMessage = state.libraryStatusMessage
    val isCheckingForUpdate = state.isCheckingForUpdate
    val updateAboutStatusMessage = state.updateAboutStatusMessage
    val changelogVersionLabel = state.changelogVersionLabel
    val changelogText = state.changelogText
    val isChangelogForPendingUpdate = state.isChangelogForPendingUpdate

    val onBack = callbacks.onBack
    val onSetThemeMode = callbacks.onSetThemeMode
    val onSetAccent = callbacks.onSetAccent
    val onAddCustomAccent = callbacks.onAddCustomAccent
    val onSelectCustomAccent = callbacks.onSelectCustomAccent
    val onRemoveCustomAccent = callbacks.onRemoveCustomAccent
    val onSetAmoledPureBlack = callbacks.onSetAmoledPureBlack
    val onSetAlbumGradientEnabled = callbacks.onSetAlbumGradientEnabled
    val onSetArtistWatermarkEnabled = callbacks.onSetArtistWatermarkEnabled
    val onSetAnimationType = callbacks.onSetAnimationType
    val onSetStartupTab = callbacks.onSetStartupTab
    val onSetNowPlayingControlStyle = callbacks.onSetNowPlayingControlStyle
    val onSetWp10ButtonPlacement = callbacks.onSetWp10ButtonPlacement
    val onSetShowAudioQualityBadge = callbacks.onSetShowAudioQualityBadge
    val onSetKeepScreenOn = callbacks.onSetKeepScreenOn
    val onSetShowRemainingTime = callbacks.onSetShowRemainingTime
    val onSelectBitPerfectOutputMode = callbacks.onSelectBitPerfectOutputMode
    val onSetRenegotiateOnDacConnect = callbacks.onSetRenegotiateOnDacConnect
    val oemBackgroundActivityConfirmed = state.oemBackgroundActivityConfirmed
    val onUpdateDspConfig = callbacks.onUpdateDspConfig
    val onSetCrossfeedEnabled = callbacks.onSetCrossfeedEnabled
    val onSetCrossfeedLevel = callbacks.onSetCrossfeedLevel
    val onSetBalance = callbacks.onSetBalance
    val onSetAutoSwitchDsp = callbacks.onSetAutoSwitchDsp
    val onToggleLinkCurrentDevice = callbacks.onToggleLinkCurrentDevice
    val onSetGaplessPlayback = callbacks.onSetGaplessPlayback
    val onSetReplayGainMode = callbacks.onSetReplayGainMode
    val onSetReplayGainPreAmpDb = callbacks.onSetReplayGainPreAmpDb
    val onSetCrossfadeSec = callbacks.onSetCrossfadeSec
    val onSetAudioFocusMode = callbacks.onSetAudioFocusMode
    val onSetDecoderPriority = callbacks.onSetDecoderPriority
    val onSetFadeOnPauseResume = callbacks.onSetFadeOnPauseResume
    val onSetTrackTapBehavior = callbacks.onSetTrackTapBehavior
    val onSetPlaybackSpeed = callbacks.onSetPlaybackSpeed
    val onSetResetSpeedOnNextTrack = callbacks.onSetResetSpeedOnNextTrack
    val onSetDsdConversionQuality = callbacks.onSetDsdConversionQuality
    val onSetDsdTargetPcmRate = callbacks.onSetDsdTargetPcmRate
    val onSetDsdOutputMode = callbacks.onSetDsdOutputMode
    val onSetResumeOnLaunch = callbacks.onSetResumeOnLaunch
    val onSetPauseOnDisconnect = callbacks.onSetPauseOnDisconnect
    val onSetAutoPlayOnConnect = callbacks.onSetAutoPlayOnConnect
    val onSetSwipeMiniPlayerToSkip = callbacks.onSetSwipeMiniPlayerToSkip
    val onSetNowPlayingArtworkGestures = callbacks.onSetNowPlayingArtworkGestures
    val onSetHapticFeedback = callbacks.onSetHapticFeedback
    val onSetHeadsetButtonBehavior = callbacks.onSetHeadsetButtonBehavior
    val onSetNotificationActionStyle = callbacks.onSetNotificationActionStyle
    val onSetDefaultSleepTimer = callbacks.onSetDefaultSleepTimer
    val onSetFadeOutOnSleepTimer = callbacks.onSetFadeOutOnSleepTimer
    val onRescanLibrary = callbacks.onRescanLibrary
    val onPickSafFolder = callbacks.onPickSafFolder
    val onSetMinTrackDurationSec = callbacks.onSetMinTrackDurationSec
    val onPickExcludeFolder = callbacks.onPickExcludeFolder
    val onRemoveExcludedFolder = callbacks.onRemoveExcludedFolder
    val onSetAutoScanOnStartup = callbacks.onSetAutoScanOnStartup
    val onSetAlbumArtPriority = callbacks.onSetAlbumArtPriority
    val onSetSplitMultiArtist = callbacks.onSetSplitMultiArtist
    val onSetLocalLyrics = callbacks.onSetLocalLyrics
    val onSetIgnoreLeadingArticles = callbacks.onSetIgnoreLeadingArticles
    val onSetHideCueBackingFiles = callbacks.onSetHideCueBackingFiles
    val onSetIncludeSettingsInBackup = callbacks.onSetIncludeSettingsInBackup
    val onExportBackup = callbacks.onExportBackup
    val onImportBackup = callbacks.onImportBackup
    val onExportPlaylistsM3u = callbacks.onExportPlaylistsM3u
    val onImportPlaylistsM3u = callbacks.onImportPlaylistsM3u
    val onClearArtworkCache = callbacks.onClearArtworkCache
    val onClearRecentlyPlayed = callbacks.onClearRecentlyPlayed
    val onResetPlayCounts = callbacks.onResetPlayCounts
    val onExportDebugLog = callbacks.onExportDebugLog
    val onCheckForUpdate = callbacks.onCheckForUpdate
    val onOpenAudioInspection = callbacks.onOpenAudioInspection
    val colors = LocalMetroColors.current
    val clipboardManager = LocalClipboardManager.current
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showAccentsPicker by remember { mutableStateOf(false) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }
    var showResetPlayCountsConfirm by remember { mutableStateOf(false) }
    var aboutStatusMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(aboutStatusMessage) {
        if (aboutStatusMessage != null) {
            kotlinx.coroutines.delay(2500L)
            aboutStatusMessage = null
        }
    }

    val isCompactLandscape = rememberIsCompactLandscape()
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .metroScreenBackground()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = if (isCompactLandscape) 4.dp else 8.dp,
                    bottom = 32.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 12.dp else 18.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.metroListEntrance(index = 0)
            ) {
                Text(
                    text = "SETTINGS",
                    style = MetroEyebrowStyle,
                    color = colors.onBackgroundMuted
                )
                Text(
                    text = category.title,
                    style = if (isCompactLandscape) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium,
                    color = colors.onBackground
                )
            }

            when (category) {
                SettingsCategory.APPEARANCE -> {
                    val activeAccentLabel = remember(accent, customAccentHex, savedCustomAccents) {
                        val activeHex = customAccentHex
                        if (activeHex == null) {
                            accent.label.lowercase()
                        } else {
                            val customIdx = savedCustomAccents.indexOfFirst { it.equals(activeHex, ignoreCase = true) }
                            if (customIdx >= 0) "custom${customIdx + 1}" else activeHex.lowercase()
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        // Group 1 (no top section header)
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Box(modifier = Modifier.metroListEntrance(index = 1)) {
                                MetroDropdownSelector(
                                    label = "background theme",
                                    selectedLabel = themeMode.label.lowercase(),
                                    options = MetroThemeMode.entries,
                                    optionLabel = { it.label.lowercase() },
                                    selectedOption = themeMode,
                                    onSelect = onSetThemeMode
                                )
                            }

                            Box(modifier = Modifier.metroListEntrance(index = 2)) {
                                MetroAccentSelectorBox(
                                    label = "accent colour",
                                    activeLabel = activeAccentLabel,
                                    accentColor = colors.accent,
                                    onClick = { showAccentsPicker = true }
                                )
                            }

                            Box(modifier = Modifier.metroListEntrance(index = 3)) {
                                MetroToggleSettingRow(
                                    title = "amoled mode",
                                    subtitle = if (colors.isDark) {
                                        "Uses true black canvas in dark mode"
                                    } else {
                                        "Available in dark mode only"
                                    },
                                    checked = amoledPureBlack,
                                    enabled = colors.isDark,
                                    onCheckedChange = onSetAmoledPureBlack
                                )
                            }

                            val isAmoledActive = colors.isDark && amoledPureBlack
                            Box(modifier = Modifier.metroListEntrance(index = 4)) {
                                MetroToggleSettingRow(
                                    title = "album art gradient",
                                    subtitle = if (isAmoledActive) {
                                        "Overridden while amoled mode is on"
                                    } else {
                                        "Subtle background tint from current album art"
                                    },
                                    checked = albumGradientEnabled,
                                    enabled = !isAmoledActive,
                                    onCheckedChange = onSetAlbumGradientEnabled
                                )
                            }

                            Box(modifier = Modifier.metroListEntrance(index = 5)) {
                                MetroToggleSettingRow(
                                    title = "artist background watermark",
                                    subtitle = "Subtle faded artist name behind Home and Collection",
                                    checked = artistWatermarkEnabled,
                                    onCheckedChange = onSetArtistWatermarkEnabled
                                )
                            }
                        }

                        // Group 2 (MOTION)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(modifier = Modifier.metroListEntrance(index = 6)) {
                                MetroSectionHeader("MOTION")
                            }

                            Box(modifier = Modifier.metroListEntrance(index = 7)) {
                                MetroDropdownSelector(
                                    label = "animation type",
                                    selectedLabel = animationType.label,
                                    options = MetroAnimationType.entries,
                                    optionLabel = { it.label },
                                    selectedOption = animationType,
                                    onSelect = onSetAnimationType
                                )
                            }
                        }

                        // Group 3 (NOW PLAYING & LAYOUT)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(modifier = Modifier.metroListEntrance(index = 8)) {
                                MetroSectionHeader("NOW PLAYING & LAYOUT")
                            }

                            Box(modifier = Modifier.metroListEntrance(index = 9)) {
                                MetroDropdownSelector(
                                    label = "startup tab",
                                    selectedLabel = startupTab.label.lowercase(),
                                    options = MetroStartupTab.entries,
                                    optionLabel = { it.label.lowercase() },
                                    selectedOption = startupTab,
                                    onSelect = onSetStartupTab
                                )
                            }

                            Box(modifier = Modifier.metroListEntrance(index = 10)) {
                                MetroDropdownSelector(
                                    label = "now playing controls",
                                    selectedLabel = nowPlayingControlStyle.label,
                                    options = NowPlayingControlStyle.entries,
                                    optionLabel = { it.label },
                                    selectedOption = nowPlayingControlStyle,
                                    onSelect = onSetNowPlayingControlStyle
                                )
                            }

                            if (nowPlayingControlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .metroListEntrance(index = 11)
                                ) {
                                    Text(
                                        text = "button placement",
                                        style = metroSettingTitleStyle(),
                                        color = colors.onBackground
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(46.dp)
                                            .border(2.dp, colors.onBackground, RectangleShape)
                                    ) {
                                        val isOriginal = wp10ButtonPlacement == Wp10ButtonPlacement.ORIGINAL
                                        val isMiddle = wp10ButtonPlacement == Wp10ButtonPlacement.MIDDLE
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .background(if (isOriginal) colors.accent else colors.background)
                                                .metroTilt(onClick = { onSetWp10ButtonPlacement(Wp10ButtonPlacement.ORIGINAL) })
                                        ) {
                                            Text(
                                                text = Wp10ButtonPlacement.ORIGINAL.label,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (isOriginal) colors.onAccent else colors.onBackground,
                                                maxLines = 1
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(2.dp)
                                                .fillMaxHeight()
                                                .background(colors.onBackground)
                                        )
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .background(if (isMiddle) colors.accent else colors.background)
                                                .metroTilt(onClick = { onSetWp10ButtonPlacement(Wp10ButtonPlacement.MIDDLE) })
                                        ) {
                                            Text(
                                                text = Wp10ButtonPlacement.MIDDLE.label,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = if (isMiddle) colors.onAccent else colors.onBackground,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            Box(modifier = Modifier.metroListEntrance(index = 11)) {
                                MetroToggleSettingRow(
                                    title = "show audio quality badge",
                                    subtitle = "Show codec and sample rate on Now Playing",
                                    checked = showAudioQualityBadge,
                                    onCheckedChange = onSetShowAudioQualityBadge
                                )
                            }

                            Box(modifier = Modifier.metroListEntrance(index = 12)) {
                                MetroToggleSettingRow(
                                    title = "keep screen on",
                                    subtitle = "Prevent display sleep while viewing Now Playing",
                                    checked = keepScreenOn,
                                    onCheckedChange = onSetKeepScreenOn
                                )
                            }

                            Box(modifier = Modifier.metroListEntrance(index = 13)) {
                                MetroToggleSettingRow(
                                    title = "show remaining time",
                                    subtitle = "Display -remaining time instead of total duration on Now Playing",
                                    checked = showRemainingTime,
                                    onCheckedChange = onSetShowRemainingTime
                                )
                            }

                            val hiddenCount = remember(hiddenCollectionItems) {
                                com.melody.app.ui.metro.HomeCollectionOptionalItem.entries.count { it.key in hiddenCollectionItems }
                            }
                            val collectionSummary = if (hiddenCount == 0) {
                                "all shown"
                            } else {
                                "$hiddenCount hidden"
                            }
                            MetroActionSelectorBox(
                                label = "collection list",
                                valueLabel = collectionSummary,
                                subtitle = "Show or hide recently played, most played, favorites, and folders on Home",
                                onClick = callbacks.onOpenCollectionListSheet
                            )

                            MetroDropdownSelector(
                                label = "scrollbar position",
                                selectedLabel = scrollbarPosition.label,
                                options = com.melody.app.ui.metro.CollectionScrollbarPosition.entries,
                                optionLabel = { it.label },
                                selectedOption = scrollbarPosition,
                                onSelect = callbacks.onSetScrollbarPosition
                            )
                        }
                    }
                }

                SettingsCategory.TRUESOURCE -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.metroListEntrance(index = 1)
                    ) {
                        Text("active output device", style = metroSettingTitleStyle(), color = colors.onBackground)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceElevated)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(outputDevice.name, style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                            Text("USB DAC: ${if (outputDevice.isUsbDac) "Connected" else "No"}", style = MaterialTheme.typography.bodyMedium, color = colors.onBackgroundMuted)
                            Text("Supported Rates: ${outputDevice.supportedSampleRates.joinToString { "${it / 1000f}kHz" }}", style = MaterialTheme.typography.bodyMedium, color = colors.onBackgroundMuted)
                            Text("Max Channels: ${outputDevice.maxChannelCount}", style = MaterialTheme.typography.bodyMedium, color = colors.onBackgroundMuted)
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.metroListEntrance(index = 2)
                    ) {
                        Text(
                            text = "audio inspection",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.onBackgroundMuted
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .border(2.dp, colors.onBackground, RectangleShape)
                                .background(colors.background)
                                .metroTilt(onClick = onOpenAudioInspection)
                                .padding(horizontal = 14.dp)
                        ) {
                            Text(
                                text = outputDevice.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackground,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            val badgeLabel = when {
                                isBitExact -> "TrueSource"
                                isDirectUsbActive -> "DIRECT USB"
                                else -> "OS MIXER"
                            }
                            val badgeAccent = isBitExact || isDirectUsbActive
                            Box(
                                modifier = Modifier
                                    .border(
                                        1.dp,
                                        if (badgeAccent) colors.accent else colors.onBackgroundMuted,
                                        RectangleShape
                                    )
                                    .background(if (isBitExact) colors.accent else Color.Transparent)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = badgeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when {
                                        isBitExact -> colors.onAccent
                                        isDirectUsbActive -> colors.accent
                                        else -> colors.onBackgroundMuted
                                    }
                                )
                            }
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .metroListEntrance(index = 3)
                    ) {
                        MetroSectionHeader("TrueSource OUTPUT")
                        BitPerfectOutputSelector(
                            selectedMode = bitPerfectOutputMode,
                            onSelectMode = onSelectBitPerfectOutputMode
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 4)) {
                        MetroToggleSettingRow(
                            title = "re-negotiate when dac connects",
                            subtitle = "Automatically re-initialize output path when a USB DAC attaches",
                            checked = renegotiateOnDacConnect,
                            onCheckedChange = onSetRenegotiateOnDacConnect
                        )
                    }

                    val context = LocalContext.current
                    val lifecycleOwner = LocalLifecycleOwner.current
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

                    Box(modifier = Modifier.metroListEntrance(index = 5)) {
                        BatteryOptimizationSettingRow(
                            snapshot = bgPowerSnapshot,
                            onRequestDozeExemption = { BackgroundPowerIntents.requestDozeExemption(context) },
                            onOpenAppInfo = { BackgroundPowerIntents.openAppPowerSettings(context) }
                        )
                    }

                    val showBackgroundActivityRow = bgPowerSnapshot.oemProfile.hasSeparateBackgroundControl ||
                        dspConfig.bitPerfectMode ||
                        bgPowerSnapshot.aospState == AospBatteryState.RESTRICTED
                    if (showBackgroundActivityRow) {
                        Box(modifier = Modifier.metroListEntrance(index = 6)) {
                            BackgroundActivitySettingRow(
                                snapshot = bgPowerSnapshot,
                                onOpenAppInfo = { BackgroundPowerIntents.openAppPowerSettings(context) }
                            )
                        }
                    }

                    if (dspConfig.bitPerfectMode) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .metroListEntrance(index = 7)
                                .border(1.dp, colors.accent, RectangleShape)
                                .background(colors.surfaceElevated)
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "TrueSource mode is active — EQ, DSP effects, ReplayGain, and Crossfade are bypassed.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onBackground
                            )
                        }
                    }
                }

                SettingsCategory.DSD -> {
                    val isDop = dsdOutputMode == DsdOutputMode.DOP

                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.metroListEntrance(index = 1)
                    ) {
                        MetroSectionHeader("DSD OUTPUT")
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MetroDropdownSelector(
                                label = "dsd output mode",
                                selectedLabel = dsdOutputMode.label,
                                options = DsdOutputMode.entries,
                                selectedOption = dsdOutputMode,
                                optionLabel = { it.label },
                                onSelect = onSetDsdOutputMode
                            )
                            Text(
                                text = dsdOutputMode.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onBackgroundMuted
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .metroListEntrance(index = 2)
                    ) {
                        MetroSectionHeader("PCM CONVERSION")
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 3)) {
                        MetroDropdownSelector(
                            label = "dsd conversion quality",
                            selectedLabel = dsdConversionQuality.label,
                            options = DsdConversionQuality.entries,
                            selectedOption = dsdConversionQuality,
                            optionLabel = { it.label },
                            onSelect = onSetDsdConversionQuality,
                            enabled = !isDop
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 4)) {
                        MetroDropdownSelector(
                            label = "dsd target pcm rate",
                            selectedLabel = dsdTargetPcmRate.label,
                            options = DsdTargetPcmRate.entries,
                            selectedOption = dsdTargetPcmRate,
                            optionLabel = { it.label },
                            onSelect = onSetDsdTargetPcmRate,
                            enabled = !isDop
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .metroListEntrance(index = 5)
                            .border(1.dp, colors.border, RectangleShape)
                            .background(colors.surfaceElevated)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "DoP requires TrueSource (direct usb or android native) at 100% digital volume and a DoP-capable DAC. PCM conversion works on all DACs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                    }
                }

                SettingsCategory.AUDIO_PLAYBACK -> {
                    val bitPerfect = dspConfig.bitPerfectMode
                    val replayGainActive = !bitPerfect && dspConfig.replayGainMode != ReplayGainMode.OFF

                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.metroListEntrance(index = 1)
                    ) {
                        MetroSectionHeader("PLAYBACK ENGINE")
                        MetroToggleSettingRow(
                            title = "gapless playback",
                            subtitle = "Seamless track-to-track transitions without silence gaps",
                            checked = gaplessPlayback,
                            onCheckedChange = onSetGaplessPlayback
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.metroListEntrance(index = 2)
                    ) {
                        MetroDropdownSelector(
                            label = "replaygain",
                            selectedLabel = dspConfig.replayGainMode.label,
                            options = ReplayGainMode.entries,
                            selectedOption = dspConfig.replayGainMode,
                            optionLabel = { it.label },
                            onSelect = onSetReplayGainMode,
                            enabled = !bitPerfect
                        )
                        if (bitPerfect) {
                            Text(
                                text = "ReplayGain and Crossfade are disabled while TrueSource playback is active",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onBackgroundMuted
                            )
                        }

                        if (dspConfig.replayGainMode != ReplayGainMode.OFF) {
                            MetroSliderSettingRow(
                                title = "replaygain pre-amp",
                                valueLabel = String.format("%+.1f dB", dspConfig.replayGainPreAmpDb),
                                subtitle = "Adjust target loudness gain before limiting",
                                value = dspConfig.replayGainPreAmpDb,
                                onValueChange = { raw ->
                                    val snapped = (raw * 2f).roundToInt() / 2f
                                    onSetReplayGainPreAmpDb(snapped.coerceIn(-6f, 6f))
                                },
                                valueRange = -6f..6f,
                                minLabel = "-6.0 dB",
                                maxLabel = "+6.0 dB",
                                enabled = replayGainActive,
                                hapticSteps = 24,
                                detentValue = 0f
                            )
                        }
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 3)) {
                        MetroSliderSettingRow(
                            title = "crossfade",
                            valueLabel = if (crossfadeSec == 0) "0s (off)" else "${crossfadeSec}s",
                            subtitle = "Smoothly fade out the ending track and fade in the next",
                            value = crossfadeSec.toFloat(),
                            onValueChange = { raw ->
                                onSetCrossfadeSec(raw.roundToInt().coerceIn(0, 12))
                            },
                            valueRange = 0f..12f,
                            minLabel = "0s (off)",
                            maxLabel = "12s",
                            enabled = !bitPerfect,
                            hapticSteps = 12
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 4)) {
                        MetroDropdownSelector(
                            label = "audio focus & ducking",
                            selectedLabel = audioFocusMode.label,
                            options = AudioFocusMode.entries,
                            selectedOption = audioFocusMode,
                            optionLabel = { it.label },
                            onSelect = onSetAudioFocusMode
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .metroListEntrance(index = 5)
                    ) {
                        Text(
                            text = "decoder priority",
                            style = metroSettingTitleStyle(),
                            color = colors.onBackground
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .border(2.dp, colors.onBackground, RectangleShape)
                        ) {
                            val isMediaCodec = decoderPriority == AudioDecoderPriority.MEDIA_CODEC
                            val isFfmpeg = decoderPriority == AudioDecoderPriority.FFMPEG
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(if (isMediaCodec) colors.accent else colors.background)
                                    .metroTilt(onClick = { onSetDecoderPriority(AudioDecoderPriority.MEDIA_CODEC) })
                            ) {
                                Text(
                                    text = AudioDecoderPriority.MEDIA_CODEC.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isMediaCodec) colors.onAccent else colors.onBackground,
                                    maxLines = 1
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .fillMaxHeight()
                                    .background(colors.onBackground)
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(if (isFfmpeg) colors.accent else colors.background)
                                    .metroTilt(onClick = { onSetDecoderPriority(AudioDecoderPriority.FFMPEG) })
                            ) {
                                Text(
                                    text = AudioDecoderPriority.FFMPEG.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isFfmpeg) colors.onAccent else colors.onBackground,
                                    maxLines = 1
                                )
                            }
                        }
                        Text(
                            text = decoderPriority.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onBackgroundMuted
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 6)) {
                        MetroToggleSettingRow(
                            title = "fade on pause & resume",
                            subtitle = if (bitPerfect) {
                                "Bypassed while TrueSource playback is active"
                            } else {
                                "Short 200 ms gain ramp to eliminate clicks and pops on sensitive IEMs"
                            },
                            checked = fadeOnPauseResume,
                            enabled = !bitPerfect,
                            onCheckedChange = onSetFadeOnPauseResume
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 7)) {
                        MetroDropdownSelector(
                            label = "track tap behavior",
                            selectedLabel = trackTapBehavior.label,
                            options = TrackTapBehavior.entries,
                            selectedOption = trackTapBehavior,
                            optionLabel = { it.label },
                            onSelect = onSetTrackTapBehavior
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 8)) {
                        MetroSliderSettingRow(
                            title = "playback speed",
                            valueLabel = String.format("%.2fx", playbackSpeed),
                            subtitle = if (bitPerfect) {
                                "Locked to 1.00x while TrueSource playback is active"
                            } else {
                                "Adjust playback tempo from 0.50x to 2.00x"
                            },
                            value = playbackSpeed.coerceIn(0.5f, 2.0f),
                            onValueChange = { raw ->
                                val snapped = (raw * 20f).roundToInt() / 20f
                                onSetPlaybackSpeed(snapped.coerceIn(0.5f, 2.0f))
                            },
                            valueRange = 0.5f..2.0f,
                            minLabel = "0.50x",
                            maxLabel = "2.00x",
                            enabled = !bitPerfect,
                            hapticSteps = 30,
                            detentValue = 1.0f
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 9)) {
                        MetroToggleSettingRow(
                            title = "reset speed on next track",
                            subtitle = "Automatically return playback speed to 1.00x when the track changes",
                            checked = resetSpeedOnNextTrack,
                            enabled = !bitPerfect,
                            onCheckedChange = onSetResetSpeedOnNextTrack
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    MetroSectionHeader("DSP & EFFECTS")

                    MetroToggleSettingRow(
                        title = "crossfeed",
                        subtitle = "Natural speaker-like headphone staging",
                        checked = dspConfig.crossfeedEnabled,
                        enabled = !bitPerfect,
                        onCheckedChange = onSetCrossfeedEnabled
                    )

                    if (dspConfig.crossfeedEnabled) {
                        MetroSliderSettingRow(
                            title = "crossfeed level",
                            valueLabel = "${(dspConfig.crossfeedLevel * 100f).roundToInt()}%",
                            subtitle = "Amount of cross-channel blending",
                            value = dspConfig.crossfeedLevel.coerceIn(0f, 0.75f),
                            onValueChange = { onSetCrossfeedLevel(it.coerceIn(0f, 0.75f)) },
                            valueRange = 0f..0.75f,
                            minLabel = "0%",
                            maxLabel = "75%",
                            enabled = !bitPerfect,
                            hapticSteps = 15
                        )
                    }

                    MetroSliderSettingRow(
                        title = "stereo balance",
                        valueLabel = when {
                            dspConfig.balance < -0.05f -> "L ${(-dspConfig.balance * 100f).roundToInt()}%"
                            dspConfig.balance > 0.05f -> "R ${(dspConfig.balance * 100f).roundToInt()}%"
                            else -> "Center"
                        },
                        subtitle = "Shift left/right output balance",
                        value = dspConfig.balance.coerceIn(-1f, 1f),
                        onValueChange = { onSetBalance(it.coerceIn(-1f, 1f)) },
                        valueRange = -1f..1f,
                        minLabel = "L 100%",
                        maxLabel = "R 100%",
                        enabled = !bitPerfect,
                        hapticSteps = 20,
                        detentValue = 0f
                    )

                    MetroToggleSettingRow(
                        title = "auto-assign eq/dsp to this device",
                        subtitle = if (linkedProfile != null) {
                            "Linked: ${linkedProfile.label}"
                        } else {
                            "Link current EQ/DSP profile to ${outputDevice.deviceKey}"
                        },
                        checked = linkedProfile != null,
                        onCheckedChange = onToggleLinkCurrentDevice
                    )

                    MetroToggleSettingRow(
                        title = "auto-switch profiles by device",
                        subtitle = "Automatically load saved EQ/DSP when output changes",
                        checked = autoSwitchDsp,
                        onCheckedChange = onSetAutoSwitchDsp
                    )
                }

                SettingsCategory.CONTROLS_GESTURES -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.metroListEntrance(index = 1)
                    ) {
                        MetroSectionHeader("GESTURES & FEEDBACK")

                        MetroToggleSettingRow(
                            title = "now playing artwork gestures",
                            subtitle = "Swipe artwork to skip, double-tap edges to seek ±10s, tap for lyrics",
                            checked = nowPlayingArtworkGestures,
                            onCheckedChange = onSetNowPlayingArtworkGestures
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 2)) {
                        MetroToggleSettingRow(
                            title = "swipe mini-player to skip",
                            subtitle = "Swipe left or right on the mini-player to change tracks",
                            checked = swipeMiniPlayerToSkip,
                            onCheckedChange = onSetSwipeMiniPlayerToSkip
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 3)) {
                        MetroToggleSettingRow(
                            title = "haptic feedback",
                            subtitle = "Subtle tactile feedback on sliders, switches, playback controls, and navigation",
                            checked = hapticFeedback,
                            onCheckedChange = onSetHapticFeedback
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .metroListEntrance(index = 4)
                    ) {
                        MetroSectionHeader("HEADSET & NOTIFICATIONS")

                        MetroToggleSettingRow(
                            title = "resume on app launch",
                            subtitle = "Restore last played track, queue, and exact position",
                            checked = resumeOnLaunch,
                            onCheckedChange = onSetResumeOnLaunch
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 5)) {
                        MetroToggleSettingRow(
                            title = "pause on disconnect",
                            subtitle = "Pause playback when headphones or Bluetooth disconnect",
                            checked = pauseOnDisconnect,
                            onCheckedChange = onSetPauseOnDisconnect
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 6)) {
                        MetroToggleSettingRow(
                            title = "auto-play on connect",
                            subtitle = "Resume playback when a wired headset or Bluetooth connects",
                            checked = autoPlayOnConnect,
                            onCheckedChange = onSetAutoPlayOnConnect
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 7)) {
                        MetroDropdownSelector(
                            label = "headset button behavior",
                            selectedLabel = headsetButtonBehavior.label,
                            options = HeadsetButtonBehavior.entries,
                            selectedOption = headsetButtonBehavior,
                            optionLabel = { it.label },
                            onSelect = onSetHeadsetButtonBehavior
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 8)) {
                        MetroDropdownSelector(
                            label = "notification actions",
                            selectedLabel = notificationActionStyle.label,
                            options = NotificationActionStyle.entries,
                            selectedOption = notificationActionStyle,
                            optionLabel = { it.label },
                            onSelect = onSetNotificationActionStyle
                        )
                    }
                }

                SettingsCategory.LIBRARY -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.metroListEntrance(index = 1)
                    ) {
                        MetroSectionHeader("SCANNING & FOLDERS")

                        MetroButton(
                            text = if (isScanning) "scanning music library..." else "rescan media library",
                            accent = true,
                            enabled = !isScanning,
                            onClick = onRescanLibrary,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .metroListEntrance(index = 2),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MetroButton(
                            text = "add music folder",
                            onClick = onPickSafFolder,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Grant folder access",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 3)) {
                        MetroToggleSettingRow(
                            title = "auto-scan on startup",
                            subtitle = "Check for new or removed audio files when Melody launches",
                            checked = autoScanOnStartup,
                            onCheckedChange = onSetAutoScanOnStartup
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 4)) {
                        MetroSliderSettingRow(
                            title = "minimum song length",
                            valueLabel = if (minTrackDurationSec == 0) "0s (off)" else "${minTrackDurationSec}s",
                            subtitle = if (minTrackDurationSec == 0) {
                                "Off (show all songs)"
                            } else {
                                "Hide songs shorter than ${minTrackDurationSec}s"
                            },
                            value = minTrackDurationSec.toFloat(),
                            onValueChange = { onSetMinTrackDurationSec(it.roundToInt().coerceIn(0, 60)) },
                            valueRange = 0f..60f,
                            minLabel = "0s (off)",
                            maxLabel = "60s max",
                            hapticSteps = 12
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.metroListEntrance(index = 5)
                    ) {
                        Text("excluded folders", style = metroSettingTitleStyle(), color = colors.onBackground)
                        MetroButton(
                            text = "pick folder to exclude",
                            onClick = onPickExcludeFolder,
                            modifier = Modifier.fillMaxWidth()
                        )
                        excludedFolders.forEach { folder ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.surfaceElevated)
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = folder.path,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onBackground,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onRemoveExcludedFolder(folder.path) }) {
                                    Icon(Icons.Default.Delete, "Remove excluded folder", tint = colors.onBackgroundMuted)
                                }
                            }
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .metroListEntrance(index = 6)
                    ) {
                        MetroSectionHeader("METADATA & LYRICS")

                        MetroDropdownSelector(
                            label = "album art priority",
                            selectedLabel = albumArtPriority.label,
                            options = AlbumArtPriority.entries,
                            optionLabel = { it.label },
                            selectedOption = albumArtPriority,
                            onSelect = onSetAlbumArtPriority
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 7)) {
                        MetroToggleSettingRow(
                            title = "split multi-artist tags",
                            subtitle = "Parse ,, ;, feat., and / delimiters to avoid duplicate Artists entries",
                            checked = splitMultiArtist,
                            onCheckedChange = onSetSplitMultiArtist
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 8)) {
                        MetroToggleSettingRow(
                            title = "local lyrics",
                            subtitle = "Read embedded lyrics tags and matching .lrc sidecar files",
                            checked = localLyrics,
                            onCheckedChange = onSetLocalLyrics
                        )
                    }

                    MetroToggleSettingRow(
                        title = "ignore leading articles",
                        subtitle = "Ignore leading \"The \" and \"A \" when sorting Artists and Albums",
                        checked = ignoreLeadingArticles,
                        onCheckedChange = onSetIgnoreLeadingArticles
                    )

                    MetroToggleSettingRow(
                        title = "hide cue backing files",
                        subtitle = "Hide raw .flac/.wav image files when a .cue sheet splits them into tracks",
                        checked = hideCueBackingFiles,
                        onCheckedChange = onSetHideCueBackingFiles
                    )
                }

                SettingsCategory.BACKUP_DATA -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.metroListEntrance(index = 1)
                    ) {
                        MetroSectionHeader("BACKUP & RESTORE")

                        MetroToggleSettingRow(
                            title = "include settings & eq in backup",
                            subtitle = "Include appearance, custom accents, EQ presets, and device DSP profiles",
                            checked = includeSettingsInBackup,
                            onCheckedChange = onSetIncludeSettingsInBackup
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .metroListEntrance(index = 2),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("backup & restore", style = metroSettingTitleStyle(), color = colors.onBackground)
                        Text(
                            text = if (includeSettingsInBackup) {
                                "Save or restore playlists, favourites, play counts, settings, and EQ as JSON"
                            } else {
                                "Save or restore playlists, favourites, and play counts as JSON"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetroButton(
                                text = "export backup",
                                onClick = onExportBackup,
                                modifier = Modifier.weight(1f)
                            )
                            MetroButton(
                                text = "import backup",
                                onClick = onImportBackup,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .metroListEntrance(index = 3)
                    ) {
                        MetroSectionHeader("PLAYLISTS")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetroButton(
                                text = "export all playlists (.m3u8)",
                                onClick = onExportPlaylistsM3u,
                                modifier = Modifier.weight(1f)
                            )
                            MetroButton(
                                text = "import playlists (.m3u8)",
                                onClick = onImportPlaylistsM3u,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .metroListEntrance(index = 4)
                    ) {
                        MetroSectionHeader("STORAGE & CACHE")
                        val cacheMb = artworkCacheSizeBytes / (1024.0 * 1024.0)
                        MetroButton(
                            text = String.format("clear artwork cache (%.1f MB)", cacheMb),
                            onClick = onClearArtworkCache,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .metroListEntrance(index = 5)
                    ) {
                        MetroSectionHeader("LISTENING HISTORY")
                        MetroButton(
                            text = "clear recently played",
                            onClick = { showClearHistoryConfirm = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                        MetroButton(
                            text = "reset play counts",
                            onClick = { showResetPlayCountsConfirm = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (!libraryStatusMessage.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .metroListEntrance(index = 6)
                                .border(1.dp, colors.accent)
                                .background(colors.surfaceElevated)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = libraryStatusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onBackground
                            )
                        }
                    }
                }

                SettingsCategory.ABOUT -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.metroListEntrance(index = 1)
                    ) {
                        Text(
                            text = "melody",
                            style = MaterialTheme.typography.displayMedium.copy(
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Light,
                                letterSpacing = (-0.5).sp
                            ),
                            color = colors.onBackground
                        )
                        Text(
                            text = "version ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .metroListEntrance(index = 2),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetroButton(
                            text = if (isCheckingForUpdate) "checking for updates..." else "check for update",
                            enabled = !isCheckingForUpdate,
                            onClick = onCheckForUpdate,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (!updateAboutStatusMessage.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, colors.accent)
                                    .background(colors.surfaceElevated)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = updateAboutStatusMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onBackground
                                )
                            }
                        }
                    }

                    val formattedAboutChangelog = remember(changelogText) {
                        changelogText?.takeIf { it.isNotBlank() }?.let { AppUpdateManager.formatChangelog(it) }
                    }
                    val changelogHeaderLabel = remember(changelogVersionLabel, isChangelogForPendingUpdate) {
                        val ver = changelogVersionLabel?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
                        if (isChangelogForPendingUpdate) "WHAT'S NEW · v$ver" else "CHANGELOG · v$ver"
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .metroListEntrance(index = 3)
                    ) {
                        MetroSectionHeader(changelogHeaderLabel)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceElevated)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (formattedAboutChangelog != null) {
                                Text(
                                    text = formattedAboutChangelog,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.onBackground
                                )
                            } else {
                                Text(
                                    text = "Check for updates to load release notes for v${BuildConfig.VERSION_NAME}.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onBackgroundMuted
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .metroListEntrance(index = 4)
                    ) {
                        MetroSectionHeader("DIAGNOSTICS & CREDITS")
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 5)) {
                        MetroButton(
                            text = "export debug log",
                            onClick = {
                                val logText = onExportDebugLog()
                                if (logText.isNotBlank()) {
                                    clipboardManager.setText(AnnotatedString(logText))
                                    aboutStatusMessage = "debug log copied to clipboard"
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 6)) {
                        MetroButton(
                            text = "open-source licenses",
                            onClick = { showLicensesDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    val aboutContext = LocalContext.current
                    val githubRepoUrl = remember { "https://github.com/${BuildConfig.GITHUB_REPO}" }
                    val contactEmail = "kazinafisimtiazmoon@gmail.com"

                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .metroListEntrance(index = 7)
                    ) {
                        MetroSectionHeader("LINKS")
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 8)) {
                        MetroButton(
                            text = "github repository",
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(githubRepoUrl)).apply {
                                    if (aboutContext !is Activity) {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                }
                                runCatching { aboutContext.startActivity(intent) }
                                    .onFailure {
                                        clipboardManager.setText(AnnotatedString(githubRepoUrl))
                                        aboutStatusMessage = "github link copied to clipboard"
                                    }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Box(modifier = Modifier.metroListEntrance(index = 9)) {
                        MetroButton(
                            text = "contact me",
                            onClick = {
                                val mailIntent = Intent(
                                    Intent.ACTION_SENDTO,
                                    Uri.fromParts("mailto", contactEmail, null)
                                ).apply {
                                    putExtra(Intent.EXTRA_EMAIL, arrayOf(contactEmail))
                                    if (aboutContext !is Activity) {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                }
                                runCatching { aboutContext.startActivity(mailIntent) }
                                    .onFailure {
                                        clipboardManager.setText(AnnotatedString(contactEmail))
                                        aboutStatusMessage = "email copied: $contactEmail"
                                    }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (!aboutStatusMessage.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .metroListEntrance(index = 10)
                                .border(1.dp, colors.accent)
                                .background(colors.surfaceElevated)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = aboutStatusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onBackground
                            )
                        }
                    }
                }
            }
        }

        if (showClearHistoryConfirm || showResetPlayCountsConfirm) {
            val isResetCounts = showResetPlayCountsConfirm
            Dialog(
                onDismissRequest = {
                    showClearHistoryConfirm = false
                    showResetPlayCountsConfirm = false
                },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .border(2.dp, colors.accent, RectangleShape)
                        .background(colors.background, RectangleShape)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = if (isResetCounts) "reset play counts" else "clear recently played",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.onBackground
                    )
                    Text(
                        text = if (isResetCounts) {
                            "Reset play count to 0 for every track in your library? This cannot be undone."
                        } else {
                            "Clear your recently played history? Track play counts and favourites will be kept."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onBackgroundMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetroButton(
                            text = "cancel",
                            onClick = {
                                showClearHistoryConfirm = false
                                showResetPlayCountsConfirm = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                        MetroButton(
                            text = if (isResetCounts) "reset" else "clear",
                            accent = true,
                            onClick = {
                                if (isResetCounts) {
                                    onResetPlayCounts()
                                } else {
                                    onClearRecentlyPlayed()
                                }
                                showClearHistoryConfirm = false
                                showResetPlayCountsConfirm = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (showLicensesDialog) {
        val licenses = remember {
            listOf(
                "AndroidX Media3 / ExoPlayer" to "Apache License 2.0",
                "Jetpack Compose & Material 3" to "Apache License 2.0",
                "AndroidX Room & DataStore" to "Apache License 2.0",
                "Dagger / Hilt" to "Apache License 2.0",
                "Coil Image Loading" to "Apache License 2.0",
                "Kotlin & Coroutines" to "Apache License 2.0",
                "Selawik Font Family" to "MIT License (Microsoft)"
            )
        }
        Dialog(
            onDismissRequest = { showLicensesDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .border(2.dp, colors.accent)
                    .background(colors.background)
                    .verticalScroll(rememberScrollState())
                    .padding(if (isCompactLandscape) 14.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 8.dp else 12.dp)
            ) {
                Text(
                    text = "open-source licenses",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.onBackground
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 80.dp, max = if (isCompactLandscape) 150.dp else 300.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    licenses.forEach { (name, license) ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceElevated)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(name, style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                            Text(license, style = MaterialTheme.typography.bodyMedium, color = colors.onBackgroundMuted)
                        }
                    }
                }
                MetroButton(
                    text = "close",
                    accent = true,
                    onClick = { showLicensesDialog = false },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showAccentsPicker) {
        MetroAccentsPickerOverlay(
            activePreset = accent,
            customAccentHex = customAccentHex,
            savedCustomAccents = savedCustomAccents,
            animationsEnabled = animationsEnabled,
            onSelectPreset = onSetAccent,
            onSelectCustomAccent = onSelectCustomAccent,
            onAddCustomAccent = onAddCustomAccent,
            onRemoveCustomAccent = onRemoveCustomAccent,
            onDismiss = { showAccentsPicker = false }
        )
    }
    }
}

@Composable
private fun MetroAccentSelectorBox(
    label: String,
    activeLabel: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    val colors = LocalMetroColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, style = metroSettingTitleStyle(), color = colors.onBackgroundMuted)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .border(2.dp, colors.onBackground)
                .background(if (isPressed) colors.accent else colors.background)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
                .padding(horizontal = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .background(accentColor)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = activeLabel,
                style = MaterialTheme.typography.titleMedium,
                color = if (isPressed) colors.onAccent else colors.onBackground
            )
        }
    }
}

@Composable
private fun MetroActionSelectorBox(
    label: String,
    valueLabel: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    val colors = LocalMetroColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = metroSettingTitleStyle(), color = colors.onBackground)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackgroundMuted
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .border(2.dp, colors.onBackground)
                .background(if (isPressed) colors.accent else colors.background)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
                .padding(horizontal = 14.dp)
        ) {
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.titleMedium,
                color = if (isPressed) colors.onAccent else colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "customize",
                style = MaterialTheme.typography.bodyMedium,
                color = if (isPressed) colors.onAccent else colors.onBackgroundMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BatteryOptimizationSettingRow(
    snapshot: com.melody.app.audio.BackgroundPowerSnapshot,
    onRequestDozeExemption: () -> Unit,
    onOpenAppInfo: () -> Unit
) {
    val isUnrestricted = snapshot.aospState == AospBatteryState.UNRESTRICTED
    val subtitle = when (snapshot.aospState) {
        AospBatteryState.RESTRICTED ->
            "Restricted — Android is blocking background playback; tap to open app info and lift restrictions"
        AospBatteryState.OPTIMIZED ->
            "Optimized — enable to exempt Melody from Android Doze throttling"
        AospBatteryState.UNRESTRICTED -> if (snapshot.oemProfile.hasSeparateBackgroundControl) {
            "Exempt from Android Doze — also set background activity below so screen-off TrueSource playback doesn't stop"
        } else {
            "Unrestricted — prevents Android from throttling background playback or Direct USB DAC streaming"
        }
    }

    MetroToggleSettingRow(
        title = "battery optimization",
        subtitle = subtitle,
        checked = isUnrestricted,
        onCheckedChange = { wantUnrestricted ->
            if (wantUnrestricted && snapshot.aospState == AospBatteryState.OPTIMIZED) {
                onRequestDozeExemption()
            } else {
                onOpenAppInfo()
            }
        }
    )
}

@Composable
private fun BackgroundActivitySettingRow(
    snapshot: com.melody.app.audio.BackgroundPowerSnapshot,
    onOpenAppInfo: () -> Unit
) {
    val colors = LocalMetroColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val valueLabel = when {
        snapshot.oemProfile.hasSeparateBackgroundControl && snapshot.oemBackgroundActivityConfirmed ->
            "configured · app info"
        else -> "app info · battery usage"
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("background activity", style = metroSettingTitleStyle(), color = colors.onBackground)
            Text(
                text = snapshot.oemProfile.instructions,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackgroundMuted
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .border(
                    width = 2.dp,
                    color = if (snapshot.needsOemBackgroundActivity || snapshot.aospState == AospBatteryState.RESTRICTED) {
                        colors.accent
                    } else {
                        colors.onBackground
                    },
                    shape = RectangleShape
                )
                .background(if (isPressed) colors.accent else colors.background)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onOpenAppInfo
                )
                .padding(horizontal = 14.dp)
        ) {
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.titleMedium,
                color = if (isPressed) colors.onAccent else colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "open",
                style = MaterialTheme.typography.bodyMedium,
                color = if (isPressed) colors.onAccent else colors.onBackgroundMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MetroSectionHeader(title: String) {
    val colors = LocalMetroColors.current
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = colors.accent
    )
}

@Composable
private fun <T> MetroDropdownSelector(
    label: String,
    selectedLabel: String,
    options: List<T>,
    optionLabel: (T) -> String,
    selectedOption: T,
    onSelect: (T) -> Unit,
    enabled: Boolean = true
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    var expanded by remember { mutableStateOf(false) }
    if (!enabled && expanded) expanded = false
    val arrowRotationState = animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(motionConfig.scaleDuration(220), easing = MetroTurnstileEaseOut),
        label = "dropdownArrow"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, style = metroSettingTitleStyle(), color = colors.onBackground)
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(2.dp, if (expanded) colors.accent else colors.onBackground)
                    .clickable(enabled = enabled) { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.onBackground,
                    modifier = Modifier.graphicsLayer { rotationZ = arrowRotationState.value }
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(motionConfig.scaleDuration(220), easing = MetroTurnstileEaseOut)) + fadeIn(tween(motionConfig.scaleDuration(180))),
                exit = shrinkVertically(tween(motionConfig.scaleDuration(180))) + fadeOut(tween(motionConfig.scaleDuration(140)))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(2.dp, colors.accent)
                        .background(colors.surface)
                ) {
                    options.forEach { option ->
                        val selected = option == selectedOption
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (selected) colors.accent else Color.Transparent)
                                .clickable {
                                    onSelect(option)
                                    expanded = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = optionLabel(option),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) colors.onAccent else colors.onBackground
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetroToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    val colors = LocalMetroColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = metroSettingTitleStyle(), color = colors.onBackground)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onBackgroundMuted)
        }
        MetroToggleSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun MetroSliderSettingRow(
    title: String,
    valueLabel: String,
    subtitle: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    minLabel: String,
    maxLabel: String,
    enabled: Boolean = true,
    hapticSteps: Int = 24,
    detentValue: Float? = null
) {
    val colors = LocalMetroColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = metroSettingTitleStyle(), color = colors.onBackground)
            Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = colors.accent)
        }
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onBackgroundMuted)
        MetroSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            hapticSteps = hapticSteps,
            detentValue = detentValue,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(minLabel, style = MaterialTheme.typography.labelMedium, color = colors.onBackgroundMuted)
            Text(maxLabel, style = MaterialTheme.typography.labelMedium, color = colors.onBackgroundMuted)
        }
    }
}

@Composable
private fun metroSettingTitleStyle() = MetroSettingTitleStyle
