package com.melody.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.melody.app.data.AppUpdateManager
import com.melody.app.data.ReleaseInfo
import com.melody.app.navigation.MelodyRoute
import com.melody.app.navigation.MelodyRouteBackStackSaver
import com.melody.app.navigation.allowsMiniPlayer
import com.melody.app.navigation.hasBottomAppBar
import com.melody.app.ui.metro.LaunchEntranceTracker
import com.melody.app.ui.metro.LocalMetroBackdropHosted
import com.melody.app.ui.metro.LocalMetroBottomBarRegistrar
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melody.app.audio.BackgroundPowerIntents
import com.melody.app.audio.BackgroundPowerPolicy
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.MetroAppBar
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroBottomBarConfig
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroCollectionListSheet
import com.melody.app.ui.metro.MetroEyebrowStyle
import com.melody.app.ui.metro.MetroSleepTimerSheet
import com.melody.app.ui.metro.MetroSortSheet
import com.melody.app.ui.metro.MetroMiniPlayer
import com.melody.app.ui.metro.MetroMotionConfig
import com.melody.app.ui.metro.MetroOverlayHost
import com.melody.app.ui.metro.MetroTheme
import com.melody.app.ui.metro.MetroWp8PanoramaEaseOut
import com.melody.app.ui.metro.TurnstileAppBarMotionState
import com.melody.app.ui.metro.TurnstilePhase
import com.melody.app.ui.metro.TurnstileTransition
import com.melody.app.ui.metro.WP8_ENTRANCE_BAR_DELAY_MS
import com.melody.app.ui.metro.WP8_ENTRANCE_BAR_MS
import com.melody.app.ui.metro.metroAmbientBackdrop
import com.melody.app.ui.metro.metroAppLaunchEntrance
import com.melody.app.ui.metro.metroSwivelEntrance
import com.melody.app.ui.metro.metroTilt
import com.melody.app.ui.metro.rememberIsCompactLandscape
import com.decent.usbaudio.UsbAudioPermissionHelper
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import com.melody.app.quickplayer.QuickPlayerContract
import com.melody.app.widget.MelodyWidgetContract
import com.melody.app.ui.screens.AudioInspectionScreen
import com.melody.app.ui.screens.EqualizerDspScreen
import com.melody.app.ui.screens.FolderDetailScreen
import com.melody.app.ui.screens.HomeInstantSearchOverlay
import com.melody.app.ui.screens.AlbumSortOption
import com.melody.app.ui.screens.ArtistSortOption
import com.melody.app.ui.screens.GenreSortOption
import com.melody.app.ui.screens.HomePanoramaScreen
import com.melody.app.ui.screens.LibraryPivotScreen
import com.melody.app.ui.screens.LyricsScreen
import com.melody.app.ui.screens.MetroScanProgressStrip
import com.melody.app.ui.screens.PlaylistSortOption
import com.melody.app.ui.screens.TrackSortOption
import com.melody.app.ui.screens.MetroQueueBottomSheet
import com.melody.app.ui.screens.NowPlayingScreen
import com.melody.app.ui.screens.PlaylistCoverArt
import com.melody.app.ui.screens.PlaylistDetailScreen
import com.melody.app.ui.screens.QueueScreen
import com.melody.app.ui.screens.SettingsCategory
import com.melody.app.ui.screens.SettingsCategoryCallbacks
import com.melody.app.ui.screens.SettingsCategoryScreen
import com.melody.app.ui.screens.SettingsCategoryState
import com.melody.app.ui.screens.SettingsHubScreen
import com.melody.app.ui.screens.TrackCollectionScreen
import com.melody.app.ui.screens.splitArtistNames
import com.melody.app.ui.viewmodel.AppUpdateUiState
import com.melody.app.ui.viewmodel.MelodyViewModel
import dagger.hilt.android.AndroidEntryPoint
import java.io.File

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MelodyViewModel by viewModels()
    private val pendingWidgetDestination = MutableStateFlow<String?>(null)
    private val pendingShortcutAction = MutableStateFlow<String?>(null)
    private val pendingOpenNowPlaying = MutableStateFlow(false)

    companion object {
        const val ACTION_SHORTCUT_SEARCH = "com.melody.app.shortcut.SEARCH"
        const val ACTION_SHORTCUT_FAVOURITES = "com.melody.app.shortcut.FAVOURITES"
        const val ACTION_SHORTCUT_MOST_PLAYED = "com.melody.app.shortcut.MOST_PLAYED"
    }

    private fun applyThemeEdgeToEdge(isDark: Boolean) {
        if (isDark) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK)
            )
        } else {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                ),
                navigationBarStyle = SystemBarStyle.light(
                    android.graphics.Color.WHITE,
                    android.graphics.Color.WHITE
                )
            )
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setUiForegroundActive(true)
    }

    override fun onStop() {
        viewModel.setUiForegroundActive(false)
        super.onStop()
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (viewModel.isDirectUsbActive() &&
            (event.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP ||
                event.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (event.action == android.view.KeyEvent.ACTION_DOWN) {
                val delta = if (event.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) 5 else -5
                viewModel.adjustDirectUsbVolumeByDelta(delta)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDirectUsbIntent(intent)
        handleWidgetDestinationIntent(intent)
        handleOpenNowPlayingIntent(intent)
        handleLauncherShortcutIntent(intent)
    }

    private fun handleOpenNowPlayingIntent(intent: Intent?) {
        val shouldOpen = intent?.getBooleanExtra(QuickPlayerContract.EXTRA_OPEN_NOW_PLAYING, false) == true
        if (!shouldOpen) return
        intent?.removeExtra(QuickPlayerContract.EXTRA_OPEN_NOW_PLAYING)
        pendingOpenNowPlaying.value = true
    }

    private fun handleWidgetDestinationIntent(intent: Intent?) {
        val destination = intent?.getStringExtra(MelodyWidgetContract.EXTRA_WIDGET_DESTINATION)
            ?.takeIf { it.isNotBlank() }
            ?: return
        intent.removeExtra(MelodyWidgetContract.EXTRA_WIDGET_DESTINATION)
        pendingWidgetDestination.value = destination
    }

    private fun handleLauncherShortcutIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action == ACTION_SHORTCUT_SEARCH ||
            action == ACTION_SHORTCUT_FAVOURITES ||
            action == ACTION_SHORTCUT_MOST_PLAYED
        ) {
            intent.action = null
            pendingShortcutAction.value = action
        }
    }

    private fun handleDirectUsbIntent(intent: Intent?) {
        if (intent == null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED &&
            viewModel.directUsbDriverEnabled.value
        ) {
            UsbAudioPermissionHelper.handleIntent(this, intent)
            viewModel.onDirectUsbDeviceAttached()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { !viewModel.uiReady.value }
        handleDirectUsbIntent(intent)
        handleWidgetDestinationIntent(intent)
        handleOpenNowPlayingIntent(intent)
        handleLauncherShortcutIntent(intent)
        val isSystemNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        applyThemeEdgeToEdge(isDark = isSystemNight)

        setContent {
            val vm = viewModel
            val uiReady by vm.uiReady.collectAsState()
            val themeMode by vm.themeMode.collectAsState()
            val accent by vm.accent.collectAsState()
            val customAccentHex by vm.customAccentHex.collectAsState()
            val amoledPureBlack by vm.amoledPureBlack.collectAsState()
            val albumGradientEnabled by vm.albumGradientEnabled.collectAsState()
            val animationsEnabled by vm.animationsEnabled.collectAsState()
            val animationType by vm.animationType.collectAsState()

            var appOpenTrigger by rememberSaveable { mutableIntStateOf(0) }
            var wasBackgrounded by rememberSaveable { mutableStateOf(false) }
            DisposableEffect(this) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            if (!isChangingConfigurations) {
                                wasBackgrounded = true
                            }
                        }
                        Lifecycle.Event.ON_START -> {
                            if (wasBackgrounded) {
                                wasBackgrounded = false
                                appOpenTrigger += 1
                            }
                        }
                        else -> Unit
                    }
                }
                lifecycle.addObserver(observer)
                onDispose {
                    lifecycle.removeObserver(observer)
                }
            }

            val motionConfig = remember(
                animationsEnabled,
                animationType
            ) {
                MetroMotionConfig(
                    enabled = animationsEnabled,
                    animationType = animationType
                )
            }
            val nowPlayingControlStyle by vm.nowPlayingControlStyle.collectAsState()
            val showAudioQualityBadge by vm.showAudioQualityBadge.collectAsState()
            val keepScreenOn by vm.keepScreenOn.collectAsState()
            val swipeMiniPlayerToSkip by vm.swipeMiniPlayerToSkip.collectAsState()
            val hapticFeedback by vm.hapticFeedback.collectAsState()

            var libraryStatusMessage by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(libraryStatusMessage) {
                if (libraryStatusMessage != null) {
                    kotlinx.coroutines.delay(3000L)
                    libraryStatusMessage = null
                }
            }

            var backStack by rememberSaveable(stateSaver = MelodyRouteBackStackSaver) {
                mutableStateOf<List<MelodyRoute>>(listOf(MelodyRoute.Home))
            }
            val route = backStack.last()
            var forwardNav by remember { mutableStateOf(true) }

            val shouldKeepScreenOn = keepScreenOn && (route is MelodyRoute.NowPlaying || route is MelodyRoute.Lyrics)
            DisposableEffect(shouldKeepScreenOn) {
                if (shouldKeepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            val audioPerm = if (Build.VERSION.SDK_INT >= 33) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }

            val permLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val hasAudioPerm = results[audioPerm] == true ||
                    ContextCompat.checkSelfPermission(this@MainActivity, audioPerm) == PackageManager.PERMISSION_GRANTED
                if (hasAudioPerm) {
                    vm.onAudioPermissionGranted()
                }
            }

            val safLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                if (uri != null) {
                    val persisted = runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }.isSuccess
                    if (!persisted) {
                        libraryStatusMessage = "folder does not grant persistent access"
                        return@rememberLauncherForActivityResult
                    }
                    val name = runCatching { DocumentFile.fromTreeUri(this, uri)?.name }.getOrNull()
                        ?: "Music Folder"
                    vm.addSafFolder(uri, name)
                }
            }

            val excludeFolderLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                if (uri != null) {
                    val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
                    val resolvedPath = when {
                        docId == null -> runCatching { DocumentFile.fromTreeUri(this, uri)?.name }.getOrNull() ?: uri.toString()
                        docId.startsWith("primary:") -> "/storage/emulated/0/" + docId.removePrefix("primary:").trimStart('/')
                        docId.contains(":") -> {
                            val parts = docId.split(":", limit = 2)
                            "/storage/${parts[0]}/${parts[1].trimStart('/')}"
                        }
                        else -> docId
                    }
                    vm.addExcludedFolder(resolvedPath)
                }
            }

            var pendingPlaylistArtTargetId by remember { mutableStateOf<Long?>(null) }
            val playlistArtLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.GetContent()
            ) { uri ->
                val targetId = pendingPlaylistArtTargetId
                pendingPlaylistArtTargetId = null
                if (uri != null && targetId != null) {
                    vm.setPlaylistArtFromUri(targetId, uri)
                }
            }

            val exportBackupLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) {
                    vm.exportBackupToUri(uri) { msg -> libraryStatusMessage = msg }
                }
            }

            val importBackupLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    vm.importBackupFromUri(uri) { msg -> libraryStatusMessage = msg }
                }
            }

            val exportPlaylistsM3uLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                if (uri != null) {
                    vm.exportAllPlaylistsToTreeUri(uri) { msg -> libraryStatusMessage = msg }
                }
            }

            val importPlaylistsM3uLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    vm.importPlaylistsFromUris(uris) { msg -> libraryStatusMessage = msg }
                }
            }

            val importLrcLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    vm.importLrcForCurrentTrack(uri)
                }
            }

            val updateState by vm.updateState.collectAsState()
            var pendingInstallApkPath by rememberSaveable { mutableStateOf<String?>(null) }
            var lastHandledInstallTrigger by rememberSaveable { mutableIntStateOf(0) }

            val unknownSourcesLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) {
                val path = pendingInstallApkPath
                pendingInstallApkPath = null
                if (path != null) {
                    val file = File(path)
                    if (!file.exists()) {
                        vm.setUpdateErrorMessage("downloaded installer not found — tap DOWNLOAD again")
                    } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()) {
                        vm.setUpdateErrorMessage(null)
                        AppUpdateManager.installApk(this@MainActivity, file).onFailure {
                            vm.setUpdateErrorMessage("unable to launch package installer")
                        }
                    } else {
                        vm.setUpdateErrorMessage("allow 'install unknown apps' permission, then tap INSTALL")
                    }
                }
            }

            fun attemptApkInstall(apkPath: String) {
                val apkFile = File(apkPath)
                if (!apkFile.exists()) {
                    vm.onDownloadUpdate()
                    return
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
                    pendingInstallApkPath = apkPath
                    val permIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName")
                    )
                    runCatching {
                        unknownSourcesLauncher.launch(permIntent)
                    }.onFailure {
                        pendingInstallApkPath = null
                        vm.setUpdateErrorMessage("allow 'install unknown apps' permission, then tap INSTALL")
                    }
                } else {
                    vm.setUpdateErrorMessage(null)
                    AppUpdateManager.installApk(this@MainActivity, apkFile).onFailure {
                        vm.setUpdateErrorMessage("unable to launch package installer")
                    }
                }
            }

            LaunchedEffect(updateState.installTrigger) {
                val trigger = updateState.installTrigger
                val path = updateState.downloadedApkPath
                if (trigger > lastHandledInstallTrigger && path != null) {
                    lastHandledInstallTrigger = trigger
                    attemptApkInstall(path)
                }
            }

            if (!uiReady) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isSystemNight) Color.Black else Color.White)
                )
                return@setContent
            }

            var homePage by rememberSaveable { mutableIntStateOf(vm.startupTab.value.pageIndex) }
            var hasUserSwipedHome by rememberSaveable { mutableStateOf(false) }
            var libraryTab by rememberSaveable { mutableIntStateOf(0) }
            val launchTracker = rememberSaveable(
                saver = Saver(
                    save = { it.lastConsumedTrigger },
                    restore = { LaunchEntranceTracker(it) }
                )
            ) { LaunchEntranceTracker() }
            var startupScanTriggered by rememberSaveable { mutableStateOf(false) }

            var slideUpFromBottomNext by remember { mutableStateOf(false) }
            var slideDownToBottomNext by remember { mutableStateOf(false) }

            fun navigateTo(target: MelodyRoute, fromMiniPlayer: Boolean = false) {
                if (target == MelodyRoute.Home) {
                    forwardNav = false
                    slideUpFromBottomNext = false
                    slideDownToBottomNext = false
                    backStack = listOf(MelodyRoute.Home)
                } else if (target != backStack.lastOrNull()) {
                    forwardNav = true
                    slideUpFromBottomNext = fromMiniPlayer && target is MelodyRoute.NowPlaying
                    slideDownToBottomNext = false
                    backStack = backStack + target
                }
            }

            fun navigateBack() {
                if (backStack.size > 1) {
                    forwardNav = false
                    slideUpFromBottomNext = false
                    slideDownToBottomNext = false
                    backStack = backStack.dropLast(1)
                }
            }

            fun navigateBackSlideDown() {
                if (backStack.size > 1) {
                    forwardNav = false
                    slideUpFromBottomNext = false
                    slideDownToBottomNext = true
                    backStack = backStack.dropLast(1)
                }
            }

            BackHandler(enabled = backStack.size > 1) {
                navigateBack()
            }

            val widgetDestination by pendingWidgetDestination.collectAsState()
            LaunchedEffect(uiReady, widgetDestination) {
                val dest = widgetDestination ?: return@LaunchedEffect
                if (!uiReady) return@LaunchedEffect
                pendingWidgetDestination.value = null
                val targetRoute = when (dest) {
                    MelodyWidgetContract.WIDGET_DEST_NOW_PLAYING -> MelodyRoute.NowPlaying
                    MelodyWidgetContract.WIDGET_DEST_HOME -> MelodyRoute.Home
                    else -> MelodyRoute.Home
                }
                if (targetRoute != MelodyRoute.Home) {
                    startupScanTriggered = true
                    vm.markStartupAutoScanConsumed()
                    vm.onHomeEntranceComplete()
                }
                navigateTo(targetRoute)
            }

            val openNowPlayingFromQuickPlayer by pendingOpenNowPlaying.collectAsState()
            LaunchedEffect(uiReady, openNowPlayingFromQuickPlayer) {
                if (!uiReady || !openNowPlayingFromQuickPlayer) return@LaunchedEffect
                pendingOpenNowPlaying.value = false
                startupScanTriggered = true
                vm.markStartupAutoScanConsumed()
                vm.onHomeEntranceComplete()
                vm.syncExternalPlaybackFromService()
                navigateTo(MelodyRoute.NowPlaying)
            }

            MetroTheme(
                themeMode = themeMode,
                accent = accent,
                customAccentHex = customAccentHex,
                amoledPureBlack = amoledPureBlack,
                albumDominantColorFlow = vm.albumDominantColor,
                albumGradientEnabled = albumGradientEnabled,
                animationsEnabled = animationsEnabled,
                hapticsEnabled = hapticFeedback,
                motionConfig = motionConfig
            ) {
                val onOpenNowPlaying = remember { { navigateTo(MelodyRoute.NowPlaying) } }
                val onOpenNowPlayingFromMiniPlayer = remember { { navigateTo(MelodyRoute.NowPlaying, fromMiniPlayer = true) } }
                val onOpenLibraryTab = remember {
                    { tab: Int ->
                        libraryTab = tab
                        navigateTo(MelodyRoute.Library(tab))
                    }
                }
                val onOpenPlaylist = remember { { id: Long -> navigateTo(MelodyRoute.PlaylistDetail(id)) } }
                val onOpenFavourites = remember { { navigateTo(MelodyRoute.Favourites) } }
                val onOpenMostPlayed = remember { { navigateTo(MelodyRoute.MostPlayed) } }
                val onOpenHistory = remember { { navigateTo(MelodyRoute.History) } }
                val onOpenEqualizer = remember { { navigateTo(MelodyRoute.Equalizer) } }
                var showQueueSheet by remember { mutableStateOf(false) }
                val onOpenQueue = remember { { showQueueSheet = true } }
                var showSleepTimerSheet by remember { mutableStateOf(false) }
                val onOpenSleepTimer = remember { { showSleepTimerSheet = true } }
                var showCollectionListSheet by remember { mutableStateOf(false) }
                val onOpenCollectionListSheet = remember { { showCollectionListSheet = true } }
                var sortSheetTab by remember { mutableStateOf<Int?>(null) }
                val onOpenSettings = remember { { navigateTo(MelodyRoute.Settings) } }
                val onExitApp = remember(vm) {
                    {
                        vm.stopPlaybackAndExit()
                        finish()
                    }
                }
                val onPlayAndOpen = remember(vm) {
                    { list: List<com.melody.app.data.db.TrackEntity>, idx: Int ->
                        vm.playTracks(list, idx)
                        navigateTo(MelodyRoute.NowPlaying)
                    }
                }
                val onTapTrack = remember(vm) {
                    { list: List<com.melody.app.data.db.TrackEntity>, idx: Int ->
                        vm.handleTrackTap(list, idx)
                    }
                }
                val onPickSafFolder = remember { { safLauncher.launch(null) } }
                val miniPlayerSlot: @Composable () -> Unit = {
                    val currentPlayback by vm.playback.collectAsState()
                    MetroMiniPlayer(
                        visible = currentPlayback.currentTrack != null,
                        playback = currentPlayback,
                        positionMsFlow = vm.positionMs,
                        swipeToSkipEnabled = swipeMiniPlayerToSkip,
                        controlStyle = nowPlayingControlStyle,
                        onOpenNowPlaying = onOpenNowPlayingFromMiniPlayer,
                        onTogglePlayPause = vm::togglePlayPause,
                        onPrevious = vm::skipPrevious,
                        onNext = vm::skipNext
                    )
                }

                val metroColors = LocalMetroColors.current
                LaunchedEffect(metroColors.isDark) {
                    applyThemeEdgeToEdge(isDark = metroColors.isDark)
                }

                val displayedRouteState = remember { mutableStateOf(route) }
                val hasAppBar by remember { androidx.compose.runtime.derivedStateOf { displayedRouteState.value.hasBottomAppBar() } }
                val appBarMotionState = remember { TurnstileAppBarMotionState() }
                val bottomBarConfigState = remember { mutableStateOf(MetroBottomBarConfig()) }
                val collapseSignalState = remember { mutableIntStateOf(0) }
                val isAppBarExpandedState = remember { mutableStateOf(false) }
                var showHomeSearch by remember { mutableStateOf(false) }
                val miniPlayerHeightPxState = remember { mutableIntStateOf(0) }

                val shortcutAction by pendingShortcutAction.collectAsState()
                LaunchedEffect(uiReady, shortcutAction) {
                    val action = shortcutAction ?: return@LaunchedEffect
                    if (!uiReady) return@LaunchedEffect
                    pendingShortcutAction.value = null
                    startupScanTriggered = true
                    vm.markStartupAutoScanConsumed()
                    vm.onHomeEntranceComplete()
                    when (action) {
                        ACTION_SHORTCUT_SEARCH -> {
                            navigateTo(MelodyRoute.Home)
                            showHomeSearch = true
                        }
                        ACTION_SHORTCUT_FAVOURITES -> {
                            showHomeSearch = false
                            navigateTo(MelodyRoute.Favourites)
                        }
                        ACTION_SHORTCUT_MOST_PLAYED -> {
                            showHomeSearch = false
                            navigateTo(MelodyRoute.MostPlayed)
                        }
                    }
                }

                LaunchedEffect(hasAppBar) {
                    if (!hasAppBar) {
                        isAppBarExpandedState.value = false
                    }
                }

                BackHandler(enabled = showHomeSearch) {
                    showHomeSearch = false
                }

                CompositionLocalProvider(
                    LocalMetroBottomBarRegistrar provides { bottomBarConfigState.value = it },
                    LocalMetroBackdropHosted provides true
                ) {
                    val shouldAnimateHostedBar = remember(appOpenTrigger) {
                        launchTracker.shouldPlay(appOpenTrigger, animationsEnabled)
                    }
                    val launchBarAnim = remember(appOpenTrigger, shouldAnimateHostedBar) {
                        Animatable(if (shouldAnimateHostedBar) 0f else 1f)
                    }
                    LaunchedEffect(uiReady, appOpenTrigger, shouldAnimateHostedBar) {
                        if (!uiReady || !shouldAnimateHostedBar || !animationsEnabled) {
                            launchBarAnim.snapTo(1f)
                            return@LaunchedEffect
                        }
                        try {
                            val barDelayMs = motionConfig.scaleDelay(
                                WP8_ENTRANCE_BAR_DELAY_MS,
                                isLaunch = true
                            )
                            val barMs = motionConfig.scaleDuration(
                                WP8_ENTRANCE_BAR_MS,
                                isLaunch = true
                            )
                            withFrameNanos { }
                            if (barDelayMs > 0L) delay(barDelayMs)
                            if (barMs > 0) {
                                launchBarAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(
                                        durationMillis = barMs,
                                        easing = MetroWp8PanoramaEaseOut
                                    )
                                )
                            } else {
                                launchBarAnim.snapTo(1f)
                            }
                        } finally {
                            withContext(NonCancellable) {
                                launchBarAnim.snapTo(1f)
                            }
                        }
                    }

                    val activeRelease = updateState.release
                    MetroOverlayHost(
                        updateWindowVisible = updateState.showOverlay && activeRelease != null,
                        onDismissUpdateWindow = vm::onCancelUpdate,
                        updateWindowContent = { dismissWithAction ->
                            val release = activeRelease ?: return@MetroOverlayHost
                            MetroUpdateWindowCard(
                                release = release,
                                updateState = updateState,
                                animationsEnabled = animationsEnabled,
                                onCancel = { dismissWithAction(vm::onCancelUpdate) },
                                onIgnoreVersion = { dismissWithAction(vm::onIgnoreUpdateVersion) },
                                onOpenChangelogs = {
                                    dismissWithAction {
                                        vm.onCancelUpdate()
                                        if (route !is MelodyRoute.SettingsDetail || route.category != SettingsCategory.ABOUT) {
                                            navigateTo(MelodyRoute.SettingsDetail(SettingsCategory.ABOUT))
                                        }
                                    }
                                },
                                onPrimaryAction = {
                                    val readyPath = updateState.downloadedApkPath
                                    if (readyPath != null && File(readyPath).exists()) {
                                        attemptApkInstall(readyPath)
                                    } else if (release.apkDownloadUrl.isNullOrBlank()) {
                                        AppUpdateManager.openReleasePage(this@MainActivity, release.htmlUrl)
                                            .onFailure {
                                                vm.setUpdateErrorMessage("unable to open release page")
                                            }
                                    } else {
                                        vm.onDownloadUpdate()
                                    }
                                }
                            )
                        }
                    ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val isCompactLandscape = rememberIsCompactLandscape()
                        val useVerticalAppBar = isCompactLandscape && hasAppBar

                        val contentAndMiniPlayerSlot: @Composable (Modifier) -> Unit = { contentBoxModifier ->
                            Box(modifier = contentBoxModifier) {

                            TurnstileTransition(
                                targetState = route,
                                forward = forwardNav,
                                enabled = animationsEnabled,
                                slideUpFromBottom = slideUpFromBottomNext,
                                slideDownToBottom = slideDownToBottomNext,
                                animationType = animationType,
                                motionConfig = motionConfig,
                                backgroundColor = Color.Transparent,
                                onPhaseChanged = {
                                    if (it == TurnstilePhase.Exiting) {
                                        collapseSignalState.intValue++
                                    }
                                },
                                appBarMotionState = appBarMotionState,
                                onDisplayedStateChanged = { displayedRouteState.value = it },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .metroAppLaunchEntrance(
                                        enabled = animationsEnabled,
                                        trigger = appOpenTrigger,
                                        shouldPlay = route !is MelodyRoute.Home &&
                                            launchTracker.shouldPlay(appOpenTrigger, animationsEnabled),
                                        skipColdBeat = appOpenTrigger > 0,
                                        onConsumed = { launchTracker.markConsumed(it) }
                                    )
                            ) { screen ->
                                when (screen) {
                                    is MelodyRoute.Home -> {
                                        val playback by vm.playback.collectAsState()
                                        val albums by vm.albums.collectAsState()
                                        val allTracks by vm.allTracks.collectAsState()
                                        val recentlyAdded by vm.recentlyAdded.collectAsState()
                                        val favourites by vm.favourites.collectAsState()
                                        val mostPlayed by vm.mostPlayed.collectAsState()
                                        val playlists by vm.playlists.collectAsState()
                                        val sleepTimerRemainingSec by vm.sleepTimerRemainingSec.collectAsState()
                                        val scanProgress by vm.scanProgress.collectAsState()
                                        val artistWatermarkEnabled by vm.artistWatermarkEnabled.collectAsState()
                                        val defaultSleepTimer by vm.defaultSleepTimer.collectAsState()
                                        val fadeOutOnSleepTimer by vm.fadeOutOnSleepTimer.collectAsState()
                                        val sleepTimerFinishCurrentSong by vm.sleepTimerFinishCurrentSong.collectAsState()
                                        val hiddenCollectionItems by vm.hiddenCollectionItems.collectAsState()
                                        HomePanoramaScreen(
                                            playback = playback,
                                            positionMsFlow = vm.positionMs,
                                            albums = albums,
                                            allTracks = allTracks,
                                            recentlyAdded = recentlyAdded,
                                            favourites = favourites,
                                            mostPlayed = mostPlayed,
                                            playlists = playlists,
                                            animationsEnabled = animationsEnabled,
                                            artistWatermarkEnabled = artistWatermarkEnabled,
                                            nowPlayingControlStyle = nowPlayingControlStyle,
                                            sleepTimerRemainingSec = sleepTimerRemainingSec,
                                            defaultSleepTimerOption = defaultSleepTimer,
                                            fadeOutOnSleepTimer = fadeOutOnSleepTimer,
                                            sleepTimerFinishCurrentSong = sleepTimerFinishCurrentSong,
                                            onToggleFadeOutOnSleepTimer = vm::setFadeOutOnSleepTimer,
                                            onToggleSleepTimerFinishCurrentSong = vm::setSleepTimerFinishCurrentSong,
                                            onStartSleepTimer = { mins, finish -> vm.setSleepTimer(mins, finish) },
                                            onCancelSleepTimer = { vm.setSleepTimer(0, finishCurrentSong = false) },
                                            onOpenSleepTimer = onOpenSleepTimer,
                                            onOpenNowPlaying = onOpenNowPlaying,
                                            onOpenLibraryTab = onOpenLibraryTab,
                                            onOpenSearch = { showHomeSearch = true },
                                            onOpenPlaylist = onOpenPlaylist,
                                            onOpenFavourites = onOpenFavourites,
                                            onOpenMostPlayed = onOpenMostPlayed,
                                            onOpenHistory = onOpenHistory,
                                            onOpenEqualizer = onOpenEqualizer,
                                            onOpenQueue = onOpenQueue,
                                            onOpenSettings = onOpenSettings,
                                            showUpdateIcon = updateState.showHeaderUpdateIcon,
                                            onOpenUpdateWindow = vm::openUpdateOverlay,
                                            scanProgress = scanProgress,
                                            hiddenCollectionItems = hiddenCollectionItems,
                                            onPlayTracks = onPlayAndOpen,
                                            onTogglePlayPause = vm::togglePlayPause,
                                            onPrevious = vm::skipPrevious,
                                            onNext = vm::skipNext,
                                            onSeek = vm::seekTo,
                                            onToggleShuffle = vm::toggleShuffle,
                                            onCycleRepeat = vm::cycleRepeatMode,
                                            onToggleFavourite = vm::toggleFavourite,
                                            onRescan = vm::rescanLibrary,
                                            onPickSafFolder = onPickSafFolder,
                                            onSetSleepTimer = { vm.setSleepTimer(it) },
                                            initialPage = homePage,
                                            onPageChanged = {
                                                homePage = it
                                                hasUserSwipedHome = true
                                            },
                                            uiReady = uiReady,
                                            launchTrigger = appOpenTrigger,
                                            playLaunchEntrance = launchTracker.shouldPlay(
                                                appOpenTrigger,
                                                animationsEnabled
                                            ),
                                            onLaunchEntranceConsumed = {
                                                launchTracker.markConsumed(appOpenTrigger)
                                            },
                                            onEntranceComplete = {
                                                vm.onHomeEntranceComplete()
                                                if (!startupScanTriggered) {
                                                    startupScanTriggered = true
                                                    val hasAudioPerm = ContextCompat.checkSelfPermission(this@MainActivity, audioPerm) == PackageManager.PERMISSION_GRANTED
                                                    val needed = mutableListOf<String>()
                                                    if (!hasAudioPerm) {
                                                        needed.add(audioPerm)
                                                    }
                                                    if (Build.VERSION.SDK_INT >= 33 &&
                                                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                                    ) {
                                                        needed.add(Manifest.permission.POST_NOTIFICATIONS)
                                                    }
                                                    if (hasAudioPerm) {
                                                        vm.autoScanIfEnabled()
                                                    }
                                                    if (needed.isNotEmpty()) {
                                                        permLauncher.launch(needed.toTypedArray())
                                                    }
                                                }
                                            }
                                        )
                                    }

                                    is MelodyRoute.Library -> {
                                        val playback by vm.playback.collectAsState()
                                        val albums by vm.albums.collectAsState()
                                        val artists by vm.artists.collectAsState()
                                        val tracks by vm.filteredTracks.collectAsState()
                                        val favourites by vm.favourites.collectAsState()
                                        val genres by vm.genres.collectAsState()
                                        val playlists by vm.playlists.collectAsState()
                                        val safFolders by vm.safFolders.collectAsState()
                                        val searchQuery by vm.searchQuery.collectAsState()
                                        val albumsIsGrid by vm.albumsIsGrid.collectAsState()
                                        val artistsIsGrid by vm.artistsIsGrid.collectAsState()
                                        val genresIsGrid by vm.genresIsGrid.collectAsState()
                                        val albumSort by vm.albumSort.collectAsState()
                                        val artistSort by vm.artistSort.collectAsState()
                                        val trackSort by vm.trackSort.collectAsState()
                                        val genreSort by vm.genreSort.collectAsState()
                                        val playlistSort by vm.playlistSort.collectAsState()
                                        val albumSortAsc by vm.albumSortAsc.collectAsState()
                                        val artistSortAsc by vm.artistSortAsc.collectAsState()
                                        val trackSortAsc by vm.trackSortAsc.collectAsState()
                                        val genreSortAsc by vm.genreSortAsc.collectAsState()
                                        val playlistSortAsc by vm.playlistSortAsc.collectAsState()
                                        val scanProgress by vm.scanProgress.collectAsState()
                                        val artistWatermarkEnabled by vm.artistWatermarkEnabled.collectAsState()
                                        val ignoreLeadingArticles by vm.ignoreLeadingArticles.collectAsState()
                                        val scrollbarPosition by vm.scrollbarPosition.collectAsState()
                                        val playlistTrackCounts by vm.playlistTrackCounts.collectAsState()
                                        val libraryDerivedState by vm.libraryDerivedState.collectAsState()
                                        LibraryPivotScreen(
                                            initialTab = libraryTab,
                                            initialSearchOpen = screen.openSearch,
                                            albums = albums,
                                            artists = artists,
                                            tracks = tracks,
                                            favourites = favourites,
                                            genres = genres,
                                            playlists = playlists,
                                            playlistTrackCounts = playlistTrackCounts,
                                            safFolders = safFolders,
                                            searchQuery = searchQuery,
                                            animationsEnabled = animationsEnabled,
                                            watermarkArtist = if (artistWatermarkEnabled) playback.currentTrack?.artist else null,
                                            albumsIsGrid = albumsIsGrid,
                                            artistsIsGrid = artistsIsGrid,
                                            genresIsGrid = genresIsGrid,
                                            albumSort = albumSort,
                                            artistSort = artistSort,
                                            trackSort = trackSort,
                                            genreSort = genreSort,
                                            playlistSort = playlistSort,
                                            albumSortAsc = albumSortAsc,
                                            artistSortAsc = artistSortAsc,
                                            trackSortAsc = trackSortAsc,
                                            genreSortAsc = genreSortAsc,
                                            playlistSortAsc = playlistSortAsc,
                                            isSortSheetOpen = sortSheetTab != null,
                                            onOpenSortSheet = { tab -> if (tab in 1..5) sortSheetTab = tab },
                                            onToggleAlbumsGrid = vm::setAlbumsIsGrid,
                                            onToggleArtistsGrid = vm::setArtistsIsGrid,
                                            onToggleGenresGrid = vm::setGenresIsGrid,
                                            onSetAlbumSort = { vm.setAlbumSort(it) },
                                            onSetArtistSort = { vm.setArtistSort(it) },
                                            onSetTrackSort = { vm.setTrackSort(it) },
                                            onSetGenreSort = { vm.setGenreSort(it) },
                                            onSetPlaylistSort = { vm.setPlaylistSort(it) },
                                            onSearchChange = vm::setSearchQuery,
                                            onOpenSearch = { showHomeSearch = true },
                                            onBack = ::navigateBack,
                                            onPlayTracks = onPlayAndOpen,
                                            onTapTrack = onTapTrack,
                                            onPlayNext = vm::playNext,
                                            onAddToQueue = vm::addToQueue,
                                            onOpenAlbum = { album -> navigateTo(MelodyRoute.AlbumDetail(album.album, album.albumArtist)) },
                                            onOpenAlbumByName = { albumName -> navigateTo(MelodyRoute.AlbumDetail(albumName)) },
                                            onOpenArtist = { artistName -> navigateTo(MelodyRoute.ArtistDetail(artistName)) },
                                            onOpenGenre = { genreName -> navigateTo(MelodyRoute.GenreDetail(genreName)) },
                                            onOpenPlaylist = { playlist -> navigateTo(MelodyRoute.PlaylistDetail(playlist.id)) },
                                            onOpenFolder = { folderPath, displayName, safTreeUri ->
                                                navigateTo(MelodyRoute.FolderDetail(folderPath, displayName, safTreeUri))
                                            },
                                            onPickSafFolder = onPickSafFolder,
                                            onRemoveSafFolder = vm::removeSafFolder,
                                            scanProgress = scanProgress,
                                            onRescanLibrary = vm::rescanLibrary,
                                            onOpenQueue = onOpenQueue,
                                            onOpenEqualizer = onOpenEqualizer,
                                            onOpenSettings = onOpenSettings,
                                            onCreatePlaylist = { name, ids ->
                                                vm.createPlaylist(name, ids) { newId ->
                                                    if (ids.isEmpty()) navigateTo(MelodyRoute.PlaylistDetail(newId))
                                                }
                                            },
                                            onRenamePlaylist = vm::renamePlaylist,
                                            onDeletePlaylist = vm::deletePlaylist,
                                            onSetPlaylistPinned = vm::setPlaylistPinned,
                                            onRemoveFavourites = vm::removeFavourites,
                                            onReorderFavourites = vm::reorderFavourites,
                                            playlistTracksFlow = vm::playlistTracks,
                                            onAddTracksToPlaylist = vm::addTracksToPlaylist,
                                            miniPlayer = miniPlayerSlot,
                                            onTabChanged = { libraryTab = it },
                                            ignoreLeadingArticles = ignoreLeadingArticles,
                                            scrollbarPosition = scrollbarPosition,
                                            miniPlayerBottomInsetPx = { miniPlayerHeightPxState.intValue },
                                            currentTrackId = playback.currentTrack?.id,
                                            isPlaying = playback.isPlaying,
                                            initialScrollAnchor = vm::getCollectionScrollAnchor,
                                            onSaveScrollAnchor = vm::saveCollectionScrollAnchor,
                                            derivedState = libraryDerivedState
                                        )
                                    }

                                    is MelodyRoute.PlaylistDetail -> {
                                        val playlists by vm.playlists.collectAsState()
                                        val allTracks by vm.allTracks.collectAsState()
                                        val playback by vm.playback.collectAsState()
                                        val playlist = remember(playlists, screen.playlistId) {
                                            playlists.find { it.id == screen.playlistId }
                                        }
                                        var playlistEverLoaded by remember(screen.playlistId) { mutableStateOf(false) }
                                        LaunchedEffect(playlist != null) {
                                            if (playlist != null) {
                                                playlistEverLoaded = true
                                            }
                                        }
                                        val playlistTracks by remember(screen.playlistId) {
                                            vm.playlistTracks(screen.playlistId)
                                        }.collectAsState(initial = emptyList())
                                        if (playlist != null) {
                                            PlaylistDetailScreen(
                                                playlist = playlist,
                                                playlistTracks = playlistTracks,
                                                allTracks = allTracks,
                                                animationsEnabled = animationsEnabled,
                                                onBack = ::navigateBack,
                                                onPlayAt = { idx -> onTapTrack(playlistTracks, idx) },
                                                onPlayAll = { onPlayAndOpen(playlistTracks, 0) },
                                                onShuffleAll = { onPlayAndOpen(playlistTracks.shuffled(), 0) },
                                                onAddTracks = { ids -> vm.addTracksToPlaylist(playlist.id, ids) },
                                                onRemoveTrack = { track -> vm.removeTrackFromPlaylist(playlist.id, track.id) },
                                                onRemoveTracks = { ids -> vm.removeTracksFromPlaylist(playlist.id, ids) },
                                                onReorderTracks = { ids -> vm.reorderPlaylistTracks(playlist.id, ids) },
                                                onPlayNext = vm::playNext,
                                                onAddToQueue = vm::addToQueue,
                                                onChangeArt = {
                                                    pendingPlaylistArtTargetId = playlist.id
                                                    playlistArtLauncher.launch("image/*")
                                                },
                                                onResetArt = { vm.clearPlaylistArt(playlist.id) },
                                                onRenamePlaylist = { newName -> vm.renamePlaylist(playlist.id, newName) },
                                                onDeletePlaylist = {
                                                    vm.deletePlaylist(playlist.id)
                                                    navigateBack()
                                                },
                                                miniPlayer = miniPlayerSlot,
                                                currentTrackId = playback.currentTrack?.id,
                                                isPlaying = playback.isPlaying
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(metroColors.background)
                                            )
                                            LaunchedEffect(screen.playlistId, playlistEverLoaded) {
                                                if (!playlistEverLoaded) {
                                                    delay(500L)
                                                }
                                                navigateBack()
                                            }
                                        }
                                    }

                                    is MelodyRoute.AlbumDetail -> {
                                        val allTracks by vm.allTracks.collectAsState()
                                        val playback by vm.playback.collectAsState()
                                        val albumTracks = remember(allTracks, screen.albumName, screen.albumArtist) {
                                            allTracks
                                                .filter { track ->
                                                    track.album == screen.albumName &&
                                                        (screen.albumArtist == null || track.albumArtist == screen.albumArtist)
                                                }
                                                .sortedWith(
                                                    compareBy<com.melody.app.data.db.TrackEntity> { it.discNumber }
                                                        .thenBy { it.trackNumber }
                                                        .thenBy { it.title.lowercase() }
                                                )
                                        }
                                        val firstTrack = albumTracks.firstOrNull()
                                        val albumArtist = screen.albumArtist?.ifBlank { null }
                                            ?: firstTrack?.albumArtist?.ifBlank { firstTrack.artist }
                                        val subtitle = if (albumTracks.isNotEmpty()) {
                                            listOfNotNull(albumArtist, "${albumTracks.size} tracks").joinToString(" · ")
                                        } else null
                                        TrackCollectionScreen(
                                            title = screen.albumName,
                                            emptyMessage = "no tracks found in this album",
                                            tracks = albumTracks,
                                            animationsEnabled = animationsEnabled,
                                            showAlbumHeader = true,
                                            headerArtUri = firstTrack?.albumArtUri,
                                            headerSubtitle = subtitle,
                                            landscapeDualPane = true,
                                            landscapeEyebrow = "ALBUMS",
                                            miniPlayer = miniPlayerSlot,
                                            currentTrackId = playback.currentTrack?.id,
                                            isPlaying = playback.isPlaying,
                                            onBack = ::navigateBack,
                                            onPlayAt = { idx -> onTapTrack(albumTracks, idx) },
                                            onPlayAll = { onPlayAndOpen(albumTracks, 0) },
                                            onShuffleAll = { onPlayAndOpen(albumTracks.shuffled(), 0) }
                                        )
                                    }

                                    is MelodyRoute.ArtistDetail -> {
                                        val allTracks by vm.allTracks.collectAsState()
                                        val splitMultiArtist by vm.splitMultiArtist.collectAsState()
                                        val playback by vm.playback.collectAsState()
                                        val artistTracks = remember(allTracks, screen.artistName, splitMultiArtist) {
                                            allTracks
                                                .filter { track ->
                                                    if (splitMultiArtist) {
                                                        screen.artistName in splitArtistNames(track.artist)
                                                    } else {
                                                        track.artist == screen.artistName
                                                    }
                                                }
                                                .sortedWith(
                                                    compareBy<com.melody.app.data.db.TrackEntity> { it.album.lowercase() }
                                                        .thenBy { it.trackNumber }
                                                        .thenBy { it.title.lowercase() }
                                                )
                                        }
                                        TrackCollectionScreen(
                                            title = screen.artistName,
                                            emptyMessage = "no tracks found for this artist",
                                            tracks = artistTracks,
                                            animationsEnabled = animationsEnabled,
                                            showAlbumHeader = false,
                                            headerSubtitle = if (artistTracks.isNotEmpty()) "${artistTracks.size} tracks" else null,
                                            heroContent = { mod ->
                                                PlaylistCoverArt(
                                                    title = screen.artistName,
                                                    customArtUri = null,
                                                    tracks = artistTracks,
                                                    imageSizePx = 384,
                                                    placeholderIconSize = 36.dp,
                                                    modifier = mod.metroTilt(onClick = {
                                                        if (artistTracks.isNotEmpty()) onPlayAndOpen(artistTracks, 0)
                                                    })
                                                )
                                            },
                                            landscapeDualPane = true,
                                            landscapeEyebrow = "ARTISTS",
                                            miniPlayer = miniPlayerSlot,
                                            currentTrackId = playback.currentTrack?.id,
                                            isPlaying = playback.isPlaying,
                                            onBack = ::navigateBack,
                                            onPlayAt = { idx -> onTapTrack(artistTracks, idx) },
                                            onPlayAll = { onPlayAndOpen(artistTracks, 0) },
                                            onShuffleAll = { onPlayAndOpen(artistTracks.shuffled(), 0) }
                                        )
                                    }

                                    is MelodyRoute.GenreDetail -> {
                                        val allTracks by vm.allTracks.collectAsState()
                                        val playback by vm.playback.collectAsState()
                                        val genreTracks = remember(allTracks, screen.genreName) {
                                            allTracks
                                                .filter { it.genre.ifBlank { "Unknown Genre" } == screen.genreName }
                                                .sortedWith(
                                                    compareBy<com.melody.app.data.db.TrackEntity> { it.artist.lowercase() }
                                                        .thenBy { it.album.lowercase() }
                                                        .thenBy { it.trackNumber }
                                                        .thenBy { it.title.lowercase() }
                                                )
                                        }
                                        TrackCollectionScreen(
                                            title = screen.genreName,
                                            emptyMessage = "no tracks found in this genre",
                                            tracks = genreTracks,
                                            animationsEnabled = animationsEnabled,
                                            showAlbumHeader = false,
                                            headerSubtitle = if (genreTracks.isNotEmpty()) "${genreTracks.size} tracks" else null,
                                            heroContent = { mod ->
                                                PlaylistCoverArt(
                                                    title = screen.genreName,
                                                    customArtUri = null,
                                                    tracks = genreTracks,
                                                    imageSizePx = 384,
                                                    placeholderIconSize = 36.dp,
                                                    modifier = mod.metroTilt(onClick = {
                                                        if (genreTracks.isNotEmpty()) onPlayAndOpen(genreTracks, 0)
                                                    })
                                                )
                                            },
                                            landscapeDualPane = true,
                                            landscapeEyebrow = "GENRES",
                                            miniPlayer = miniPlayerSlot,
                                            currentTrackId = playback.currentTrack?.id,
                                            isPlaying = playback.isPlaying,
                                            onBack = ::navigateBack,
                                            onPlayAt = { idx -> onTapTrack(genreTracks, idx) },
                                            onPlayAll = { onPlayAndOpen(genreTracks, 0) },
                                            onShuffleAll = { onPlayAndOpen(genreTracks.shuffled(), 0) }
                                        )
                                    }

                                    is MelodyRoute.FolderDetail -> {
                                        val allTracks by vm.allTracks.collectAsState()
                                        val playback by vm.playback.collectAsState()
                                        val folderTracks = remember(allTracks, screen.folderPath) {
                                            allTracks
                                                .filter { it.folderPath == screen.folderPath }
                                                .sortedWith(
                                                    compareBy<com.melody.app.data.db.TrackEntity> { it.album.lowercase() }
                                                        .thenBy { it.trackNumber }
                                                        .thenBy { it.title.lowercase() }
                                                )
                                        }
                                        FolderDetailScreen(
                                            folderName = screen.displayName,
                                            tracks = folderTracks,
                                            animationsEnabled = animationsEnabled,
                                            onBack = ::navigateBack,
                                            onPlayAt = { idx -> onTapTrack(folderTracks, idx) },
                                            onPlayAll = { onPlayAndOpen(folderTracks, 0) },
                                            onShuffleAll = { onPlayAndOpen(folderTracks.shuffled(), 0) },
                                            onPlayNext = vm::playNext,
                                            onAddToQueue = vm::addToQueue,
                                            onRemoveSafFolder = screen.safTreeUri?.let { uri ->
                                                {
                                                    vm.removeSafFolder(uri)
                                                    navigateBack()
                                                }
                                            },
                                            miniPlayer = miniPlayerSlot,
                                            currentTrackId = playback.currentTrack?.id,
                                            isPlaying = playback.isPlaying
                                        )
                                    }

                                    is MelodyRoute.Favourites -> {
                                        val favourites by vm.favourites.collectAsState()
                                        val playback by vm.playback.collectAsState()
                                        TrackCollectionScreen(
                                            title = "favourites",
                                            emptyMessage = "no favourite tracks yet\ntap the heart icon in now playing",
                                            tracks = favourites,
                                            animationsEnabled = animationsEnabled,
                                            enableSelectionReorder = true,
                                            onRemoveTracks = vm::removeFavourites,
                                            onReorderTracks = vm::reorderFavourites,
                                            onBack = ::navigateBack,
                                            onPlayAt = { idx -> onTapTrack(favourites, idx) },
                                            onPlayAll = { onPlayAndOpen(favourites, 0) },
                                            onShuffleAll = { onPlayAndOpen(favourites.shuffled(), 0) },
                                            miniPlayer = miniPlayerSlot,
                                            currentTrackId = playback.currentTrack?.id,
                                            isPlaying = playback.isPlaying
                                        )
                                    }

                                    is MelodyRoute.MostPlayed -> {
                                        val mostPlayed by vm.mostPlayed.collectAsState()
                                        val playback by vm.playback.collectAsState()
                                        val clearMostPlayedAction = remember(mostPlayed.isNotEmpty()) {
                                            listOf(
                                                MetroAppBarAction(
                                                    icon = Icons.Default.DeleteSweep,
                                                    label = "clear history",
                                                    onClick = {
                                                        if (mostPlayed.isNotEmpty()) {
                                                            vm.resetPlayCounts {}
                                                        }
                                                    }
                                                )
                                            )
                                        }
                                        val mostPlayedSecondaryActions = remember(onOpenQueue, onOpenSleepTimer, onOpenSettings) {
                                            listOf(
                                                MetroAppBarAction(Icons.AutoMirrored.Filled.QueueMusic, "queue", onOpenQueue),
                                                MetroAppBarAction(Icons.Default.Timer, "sleep timer", onOpenSleepTimer),
                                                MetroAppBarAction(Icons.Default.Settings, "settings", onOpenSettings)
                                            )
                                        }
                                        TrackCollectionScreen(
                                            title = "most played",
                                            emptyMessage = "no played tracks yet\nstart listening to build your rotation",
                                            tracks = mostPlayed,
                                            animationsEnabled = animationsEnabled,
                                            showPlayCount = true,
                                            extraPrimaryActions = clearMostPlayedAction,
                                            secondaryActions = mostPlayedSecondaryActions,
                                            miniPlayer = miniPlayerSlot,
                                            currentTrackId = playback.currentTrack?.id,
                                            isPlaying = playback.isPlaying,
                                            onBack = ::navigateBack,
                                            onPlayAt = { idx -> onTapTrack(mostPlayed, idx) },
                                            onPlayAll = { onPlayAndOpen(mostPlayed, 0) },
                                            onShuffleAll = { onPlayAndOpen(mostPlayed.shuffled(), 0) }
                                        )
                                    }

                                    is MelodyRoute.History -> {
                                        val playHistory by vm.playHistory.collectAsState()
                                        val playback by vm.playback.collectAsState()
                                        val clearHistoryAction = remember(playHistory.isNotEmpty()) {
                                            listOf(
                                                MetroAppBarAction(
                                                    icon = Icons.Default.DeleteSweep,
                                                    label = "clear history",
                                                    onClick = {
                                                        if (playHistory.isNotEmpty()) {
                                                            vm.clearRecentlyPlayed {}
                                                        }
                                                    }
                                                )
                                            )
                                        }
                                        val historySecondaryActions = remember(onOpenQueue, onOpenSleepTimer, onOpenSettings) {
                                            listOf(
                                                MetroAppBarAction(Icons.AutoMirrored.Filled.QueueMusic, "queue", onOpenQueue),
                                                MetroAppBarAction(Icons.Default.Timer, "sleep timer", onOpenSleepTimer),
                                                MetroAppBarAction(Icons.Default.Settings, "settings", onOpenSettings)
                                            )
                                        }
                                        TrackCollectionScreen(
                                            title = "recently played",
                                            emptyMessage = "no recently played tracks yet\nstart playing tracks to see them here",
                                            tracks = playHistory,
                                            animationsEnabled = animationsEnabled,
                                            extraPrimaryActions = clearHistoryAction,
                                            secondaryActions = historySecondaryActions,
                                            miniPlayer = miniPlayerSlot,
                                            currentTrackId = playback.currentTrack?.id,
                                            isPlaying = playback.isPlaying,
                                            onBack = ::navigateBack,
                                            onPlayAt = { idx -> onTapTrack(playHistory, idx) },
                                            onPlayAll = { onPlayAndOpen(playHistory, 0) },
                                            onShuffleAll = { onPlayAndOpen(playHistory.shuffled(), 0) }
                                        )
                                    }

                                    is MelodyRoute.NowPlaying -> {
                                        val playback by vm.playback.collectAsState()
                                        val outputDevice by vm.outputDevice.collectAsState()
                                        val dspConfig by vm.dspConfig.collectAsState()
                                        val wp10ButtonPlacement by vm.wp10ButtonPlacement.collectAsState()
                                        val nowPlayingArtworkGestures by vm.nowPlayingArtworkGestures.collectAsState()
                                        val showRemainingTime by vm.showRemainingTime.collectAsState()
                                        val defaultSleepTimer by vm.defaultSleepTimer.collectAsState()
                                        val fadeOutOnSleepTimer by vm.fadeOutOnSleepTimer.collectAsState()
                                        val sleepTimerFinishCurrentSong by vm.sleepTimerFinishCurrentSong.collectAsState()
                                        NowPlayingScreen(
                                            playback = playback,
                                            positionMsFlow = vm.positionMs,
                                            sleepTimerRemainingSecFlow = vm.sleepTimerRemainingSec,
                                            outputDevice = outputDevice,
                                            dspConfig = dspConfig,
                                            showAudioQualityBadge = showAudioQualityBadge,
                                            controlStyle = nowPlayingControlStyle,
                                            wp10ButtonPlacement = wp10ButtonPlacement,
                                            artworkGesturesEnabled = nowPlayingArtworkGestures,
                                            showRemainingTime = showRemainingTime,
                                            defaultSleepTimerOption = defaultSleepTimer,
                                            fadeOutOnSleepTimer = fadeOutOnSleepTimer,
                                            sleepTimerFinishCurrentSong = sleepTimerFinishCurrentSong,
                                            onToggleFadeOutOnSleepTimer = vm::setFadeOutOnSleepTimer,
                                            onToggleSleepTimerFinishCurrentSong = vm::setSleepTimerFinishCurrentSong,
                                            onStartSleepTimer = { mins, finish -> vm.setSleepTimer(mins, finish) },
                                            onCancelSleepTimer = { vm.setSleepTimer(0, finishCurrentSong = false) },
                                            onOpenSleepTimer = onOpenSleepTimer,
                                            onBack = ::navigateBack,
                                            onSwipeDownDismiss = ::navigateBackSlideDown,
                                            onTogglePlayPause = vm::togglePlayPause,
                                            onNext = vm::skipNext,
                                            onPrevious = vm::skipPrevious,
                                            onSeek = vm::seekTo,
                                            onToggleShuffle = vm::toggleShuffle,
                                            onCycleRepeat = vm::cycleRepeatMode,
                                            onToggleFavourite = vm::toggleFavourite,
                                            onOpenQueue = onOpenQueue,
                                            onOpenEqualizer = onOpenEqualizer,
                                            onOpenLyrics = { navigateTo(MelodyRoute.Lyrics) },
                                            onImportLrc = { importLrcLauncher.launch(arrayOf("*/*")) },
                                            onSetSleepTimer = { vm.setSleepTimer(it) },
                                            onSelectQueueIndex = vm::skipToQueueIndex
                                        )
                                    }

                                    is MelodyRoute.Lyrics -> {
                                        val playback by vm.playback.collectAsState()
                                        LyricsScreen(
                                            playback = playback,
                                            positionMsFlow = vm.positionMs,
                                            onBack = ::navigateBack,
                                            onSeek = vm::seekTo,
                                            onImportLrc = { importLrcLauncher.launch(arrayOf("*/*")) }
                                        )
                                    }

                                    is MelodyRoute.Equalizer -> {
                                        val eqLifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
                                        DisposableEffect(eqLifecycleOwner) {
                                            vm.setVisualizerActive(true)
                                            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                                                when (event) {
                                                    androidx.lifecycle.Lifecycle.Event.ON_RESUME -> vm.setVisualizerActive(true)
                                                    androidx.lifecycle.Lifecycle.Event.ON_PAUSE,
                                                    androidx.lifecycle.Lifecycle.Event.ON_STOP -> vm.setVisualizerActive(false)
                                                    else -> Unit
                                                }
                                            }
                                            eqLifecycleOwner.lifecycle.addObserver(observer)
                                            onDispose {
                                                eqLifecycleOwner.lifecycle.removeObserver(observer)
                                                vm.setVisualizerActive(false)
                                            }
                                        }
                                        val dspConfig by vm.dspConfig.collectAsState()
                                        val presets by vm.eqPresets.collectAsState()
                                        val activePresetName by vm.activePresetName.collectAsState()
                                        val parametricPresets by vm.parametricPresets.collectAsState()
                                        val activeParametricPresetName by vm.activeParametricPresetName.collectAsState()
                                        val autoHeadroomDb by vm.autoHeadroomDb.collectAsState()
                                        EqualizerDspScreen(
                                            dspConfig = dspConfig,
                                            spectrumBarsFlow = vm.spectrumBars,
                                            presets = presets,
                                            activePresetName = activePresetName,
                                            parametricPresets = parametricPresets,
                                            activeParametricPresetName = activeParametricPresetName,
                                            autoHeadroomDb = autoHeadroomDb,
                                            onBack = ::navigateBack,
                                            onToggleEqEnabled = vm::setEqEnabled,
                                            onSetEqMode = vm::setEqMode,
                                            onBandGainChange = vm::setEqBandGain,
                                            onPreAmpChange = vm::setPreAmpDb,
                                            onResetEq = vm::resetEq,
                                            onSavePreset = vm::saveEqPreset,
                                            onRenamePreset = vm::renameCurrentEqPreset,
                                            onApplyPreset = vm::applyEqPreset,
                                            onApplyBuiltInPreset = vm::applyBuiltInEqPreset,
                                            onDeletePreset = vm::deleteEqPreset,
                                            onImportEq = vm::importEqFromUri,
                                            onExportEq = vm::exportCurrentEqToUri,
                                            onSetParametricBypass = vm::setParametricBypass,
                                            onSetParametricPreAmpDb = vm::setParametricPreAmpDb,
                                            onAddParametricBand = vm::addParametricBand,
                                            onRemoveParametricBand = vm::removeParametricBand,
                                            onUpdateParametricBand = vm::updateParametricBand,
                                            onResetParametricEq = vm::resetParametricEq,
                                            onApplyParametricPreset = vm::applyParametricPreset,
                                            onSaveParametricPreset = vm::saveParametricPreset,
                                            onDeleteParametricPreset = vm::deleteParametricPreset,
                                            onImportParametricEq = vm::importParametricEqFromUri,
                                            onExportParametricEq = vm::exportParametricEqToUri,
                                            onOpenAudioSettings = {
                                                navigateTo(MelodyRoute.SettingsDetail(SettingsCategory.AUDIO_PLAYBACK))
                                            },
                                            onToggleAutoPreAmp = vm::setAutoPreAmpEnabled,
                                            onSetReplayGainMode = vm::setReplayGainMode,
                                            onSetReplayGainPreAmpDb = vm::setReplayGainPreAmpDb,
                                            onSetSoftLimiterEnabled = vm::setSoftLimiterEnabled,
                                            onSetCrossfeedEnabled = vm::setCrossfeedEnabled,
                                            onSetCrossfeedLevel = vm::setCrossfeedLevel,
                                            onSetBalance = vm::setStereoBalance,
                                            onSetMonoDownmixEnabled = vm::setMonoDownmixEnabled,
                                            onResetEffects = vm::resetEffects
                                        )
                                    }

                                    is MelodyRoute.Queue -> {
                                        val playback by vm.playback.collectAsState()
                                        QueueScreen(
                                            queue = playback.queue,
                                            queueItemIds = playback.queueItemIds,
                                            currentIndex = playback.currentIndex,
                                            isPlaying = playback.isPlaying,
                                            onBack = ::navigateBack,
                                            onPlayAt = vm::skipToQueueIndex,
                                            onRemoveAt = vm::removeFromQueue,
                                            onMoveItem = vm::moveQueueItem,
                                            onUndoRemove = vm::insertQueueItem,
                                            onClearAfterCurrent = vm::clearQueueAfterCurrent,
                                            onClearQueue = vm::clearQueue,
                                            onSaveAsPlaylist = vm::saveQueueAsPlaylist
                                        )
                                    }

                                    is MelodyRoute.Settings -> {
                                        val savedCustomAccents by vm.savedCustomAccents.collectAsState()
                                        val outputDevice by vm.outputDevice.collectAsState()
                                        val dspConfig by vm.dspConfig.collectAsState()
                                        val bitPerfectOutputMode by vm.bitPerfectOutputMode.collectAsState()
                                        val dsdOutputMode by vm.dsdOutputMode.collectAsState()
                                        val dsdConversionQuality by vm.dsdConversionQuality.collectAsState()
                                        val dsdTargetPcmRate by vm.dsdTargetPcmRate.collectAsState()
                                        val gaplessPlayback by vm.gaplessPlayback.collectAsState()
                                        val crossfadeSec by vm.crossfadeSec.collectAsState()
                                        val nowPlayingArtworkGestures by vm.nowPlayingArtworkGestures.collectAsState()
                                        val headsetButtonBehavior by vm.headsetButtonBehavior.collectAsState()
                                        val defaultSleepTimer by vm.defaultSleepTimer.collectAsState()
                                        val autoScanOnStartup by vm.autoScanOnStartup.collectAsState()
                                        val excludedFolders by vm.excludedFolders.collectAsState()
                                        val localLyrics by vm.localLyrics.collectAsState()
                                        val artworkCacheSizeBytes by vm.artworkCacheSizeBytes.collectAsState()
                                        SettingsHubScreen(
                                            themeMode = themeMode,
                                            accent = accent,
                                            customAccentHex = customAccentHex,
                                            savedCustomAccents = savedCustomAccents,
                                            animationType = animationType,
                                            outputDevice = outputDevice,
                                            dspConfig = dspConfig,
                                            bitPerfectOutputMode = bitPerfectOutputMode,
                                            dsdOutputMode = dsdOutputMode,
                                            dsdConversionQuality = dsdConversionQuality,
                                            dsdTargetPcmRate = dsdTargetPcmRate,
                                            gaplessPlayback = gaplessPlayback,
                                            crossfadeSec = crossfadeSec,
                                            nowPlayingArtworkGestures = nowPlayingArtworkGestures,
                                            headsetButtonBehavior = headsetButtonBehavior,
                                            defaultSleepTimer = defaultSleepTimer,
                                            autoScanOnStartup = autoScanOnStartup,
                                            excludedFoldersCount = excludedFolders.size,
                                            localLyrics = localLyrics,
                                            artworkCacheSizeBytes = artworkCacheSizeBytes,
                                            onOpenCategory = { category ->
                                                navigateTo(MelodyRoute.SettingsDetail(category))
                                            },
                                            onOpenEqualizer = onOpenEqualizer
                                        )
                                    }

                                    is MelodyRoute.SettingsDetail -> {
                                        val savedCustomAccents by vm.savedCustomAccents.collectAsState()
                                        val artistWatermarkEnabled by vm.artistWatermarkEnabled.collectAsState()
                                        val startupTab by vm.startupTab.collectAsState()
                                        val wp10ButtonPlacement by vm.wp10ButtonPlacement.collectAsState()
                                        val showRemainingTime by vm.showRemainingTime.collectAsState()
                                        val outputDevice by vm.outputDevice.collectAsState()
                                        val audioInspectionState by vm.audioInspectionState.collectAsState()
                                        val dspConfig by vm.dspConfig.collectAsState()
                                        val gaplessPlayback by vm.gaplessPlayback.collectAsState()
                                        val crossfadeSec by vm.crossfadeSec.collectAsState()
                                        val audioFocusMode by vm.audioFocusMode.collectAsState()
                                        val decoderPriority by vm.decoderPriority.collectAsState()
                                        val fadeOnPauseResume by vm.fadeOnPauseResume.collectAsState()
                                        val trackTapBehavior by vm.trackTapBehavior.collectAsState()
                                        val playbackSpeed by vm.playbackSpeed.collectAsState()
                                        val resetSpeedOnNextTrack by vm.resetSpeedOnNextTrack.collectAsState()
                                        val dsdConversionQuality by vm.dsdConversionQuality.collectAsState()
                                        val dsdTargetPcmRate by vm.dsdTargetPcmRate.collectAsState()
                                        val dsdOutputMode by vm.dsdOutputMode.collectAsState()
                                        val bitPerfectOutputMode by vm.bitPerfectOutputMode.collectAsState()
                                        val renegotiateOnDacConnect by vm.renegotiateOnDacConnect.collectAsState()
                                        val oemBackgroundActivityConfirmed by vm.oemBackgroundActivityConfirmed.collectAsState()
                                        val autoSwitchDsp by vm.autoSwitchDsp.collectAsState()
                                        val deviceProfiles by vm.deviceProfiles.collectAsState()
                                        val resumeOnLaunch by vm.resumeOnLaunch.collectAsState()
                                        val pauseOnDisconnect by vm.pauseOnDisconnect.collectAsState()
                                        val autoPlayOnConnect by vm.autoPlayOnConnect.collectAsState()
                                        val nowPlayingArtworkGestures by vm.nowPlayingArtworkGestures.collectAsState()
                                        val headsetButtonBehavior by vm.headsetButtonBehavior.collectAsState()
                                        val notificationActionStyle by vm.notificationActionStyle.collectAsState()
                                        val defaultSleepTimer by vm.defaultSleepTimer.collectAsState()
                                        val fadeOutOnSleepTimer by vm.fadeOutOnSleepTimer.collectAsState()
                                        val isScanning by vm.isScanning.collectAsState()
                                        val minTrackDurationSec by vm.minTrackDurationSec.collectAsState()
                                        val excludedFolders by vm.excludedFolders.collectAsState()
                                        val autoScanOnStartup by vm.autoScanOnStartup.collectAsState()
                                        val albumArtPriority by vm.albumArtPriority.collectAsState()
                                        val splitMultiArtist by vm.splitMultiArtist.collectAsState()
                                        val localLyrics by vm.localLyrics.collectAsState()
                                        val ignoreLeadingArticles by vm.ignoreLeadingArticles.collectAsState()
                                        val hideCueBackingFiles by vm.hideCueBackingFiles.collectAsState()
                                        val includeSettingsInBackup by vm.includeSettingsInBackup.collectAsState()
                                        val artworkCacheSizeBytes by vm.artworkCacheSizeBytes.collectAsState()
                                        val hiddenCollectionItems by vm.hiddenCollectionItems.collectAsState()
                                        val scrollbarPosition by vm.scrollbarPosition.collectAsState()
                                        SettingsCategoryScreen(
                                            category = screen.category,
                                            state = SettingsCategoryState(
                                                themeMode = themeMode,
                                                accent = accent,
                                                customAccentHex = customAccentHex,
                                                savedCustomAccents = savedCustomAccents,
                                                amoledPureBlack = amoledPureBlack,
                                                albumGradientEnabled = albumGradientEnabled,
                                                artistWatermarkEnabled = artistWatermarkEnabled,
                                                animationsEnabled = animationsEnabled,
                                                animationType = animationType,
                                                startupTab = startupTab,
                                                nowPlayingControlStyle = nowPlayingControlStyle,
                                                wp10ButtonPlacement = wp10ButtonPlacement,
                                                showAudioQualityBadge = showAudioQualityBadge,
                                                keepScreenOn = keepScreenOn,
                                                showRemainingTime = showRemainingTime,
                                                hiddenCollectionItems = hiddenCollectionItems,
                                                scrollbarPosition = scrollbarPosition,
                                                outputDevice = outputDevice,
                                                isBitExact = audioInspectionState.isBitExact,
                                                isDirectUsbActive = audioInspectionState.directUsbActive,
                                                dspConfig = dspConfig,
                                                autoSwitchDsp = autoSwitchDsp,
                                                linkedProfile = deviceProfiles[outputDevice.deviceKey],
                                                gaplessPlayback = gaplessPlayback,
                                                crossfadeSec = crossfadeSec,
                                                audioFocusMode = audioFocusMode,
                                                decoderPriority = decoderPriority,
                                                fadeOnPauseResume = fadeOnPauseResume,
                                                trackTapBehavior = trackTapBehavior,
                                                playbackSpeed = playbackSpeed,
                                                resetSpeedOnNextTrack = resetSpeedOnNextTrack,
                                                dsdConversionQuality = dsdConversionQuality,
                                                dsdTargetPcmRate = dsdTargetPcmRate,
                                                dsdOutputMode = dsdOutputMode,
                                                bitPerfectOutputMode = bitPerfectOutputMode,
                                                renegotiateOnDacConnect = renegotiateOnDacConnect,
                                                oemBackgroundActivityConfirmed = oemBackgroundActivityConfirmed,
                                                resumeOnLaunch = resumeOnLaunch,
                                                pauseOnDisconnect = pauseOnDisconnect,
                                                autoPlayOnConnect = autoPlayOnConnect,
                                                swipeMiniPlayerToSkip = swipeMiniPlayerToSkip,
                                                nowPlayingArtworkGestures = nowPlayingArtworkGestures,
                                                hapticFeedback = hapticFeedback,
                                                headsetButtonBehavior = headsetButtonBehavior,
                                                notificationActionStyle = notificationActionStyle,
                                                defaultSleepTimer = defaultSleepTimer,
                                                fadeOutOnSleepTimer = fadeOutOnSleepTimer,
                                                isScanning = isScanning,
                                                minTrackDurationSec = minTrackDurationSec,
                                                excludedFolders = excludedFolders,
                                                autoScanOnStartup = autoScanOnStartup,
                                                albumArtPriority = albumArtPriority,
                                                splitMultiArtist = splitMultiArtist,
                                                localLyrics = localLyrics,
                                                ignoreLeadingArticles = ignoreLeadingArticles,
                                                hideCueBackingFiles = hideCueBackingFiles,
                                                includeSettingsInBackup = includeSettingsInBackup,
                                                artworkCacheSizeBytes = artworkCacheSizeBytes,
                                                libraryStatusMessage = libraryStatusMessage,
                                                isCheckingForUpdate = updateState.isChecking,
                                                updateAboutStatusMessage = updateState.aboutStatusMessage,
                                                changelogVersionLabel = updateState.release
                                                    ?.takeIf { it.changelog.isNotBlank() }
                                                    ?.displayVersion
                                                    ?: BuildConfig.VERSION_NAME,
                                                changelogText = updateState.release
                                                    ?.takeIf { it.changelog.isNotBlank() }
                                                    ?.changelog
                                                    ?: updateState.currentVersionChangelog,
                                                isChangelogForPendingUpdate = updateState.release
                                                    ?.changelog
                                                    ?.isNotBlank() == true
                                            ),
                                            callbacks = SettingsCategoryCallbacks(
                                                onBack = ::navigateBack,
                                                onSetThemeMode = vm::setThemeMode,
                                                onSetAccent = vm::selectPresetAccent,
                                                onAddCustomAccent = vm::addCustomAccent,
                                                onSelectCustomAccent = vm::selectCustomAccent,
                                                onRemoveCustomAccent = vm::removeCustomAccent,
                                                onSetAmoledPureBlack = vm::setAmoledPureBlack,
                                                onSetAlbumGradientEnabled = vm::setAlbumGradientEnabled,
                                                onSetArtistWatermarkEnabled = vm::setArtistWatermarkEnabled,
                                                onSetAnimationType = vm::setAnimationType,
                                                onSetStartupTab = vm::setStartupTab,
                                                onSetNowPlayingControlStyle = vm::setNowPlayingControlStyle,
                                                onSetWp10ButtonPlacement = vm::setWp10ButtonPlacement,
                                                onSetShowAudioQualityBadge = vm::setShowAudioQualityBadge,
                                                onSetKeepScreenOn = vm::setKeepScreenOn,
                                                onSetShowRemainingTime = vm::setShowRemainingTime,
                                                onOpenCollectionListSheet = onOpenCollectionListSheet,
                                                onSetScrollbarPosition = vm::setScrollbarPosition,
                                                onSelectBitPerfectOutputMode = vm::setBitPerfectOutputMode,
                                                onSetRenegotiateOnDacConnect = vm::setRenegotiateOnDacConnect,
                                                onUpdateDspConfig = vm::updateDspConfig,
                                                onSetCrossfeedEnabled = vm::setCrossfeedEnabled,
                                                onSetCrossfeedLevel = vm::setCrossfeedLevel,
                                                onSetBalance = vm::setStereoBalance,
                                                onSetAutoSwitchDsp = vm::setAutoSwitchDsp,
                                                onToggleLinkCurrentDevice = vm::toggleLinkCurrentDevice,
                                                onSetGaplessPlayback = vm::setGaplessPlayback,
                                                onSetReplayGainMode = vm::setReplayGainMode,
                                                onSetReplayGainPreAmpDb = vm::setReplayGainPreAmpDb,
                                                onSetCrossfadeSec = vm::setCrossfadeSec,
                                                onSetAudioFocusMode = vm::setAudioFocusMode,
                                                onSetDecoderPriority = vm::setDecoderPriority,
                                                onSetFadeOnPauseResume = vm::setFadeOnPauseResume,
                                                onSetTrackTapBehavior = vm::setTrackTapBehavior,
                                                onSetPlaybackSpeed = vm::setPlaybackSpeed,
                                                onSetResetSpeedOnNextTrack = vm::setResetSpeedOnNextTrack,
                                                onSetDsdConversionQuality = vm::setDsdConversionQuality,
                                                onSetDsdTargetPcmRate = vm::setDsdTargetPcmRate,
                                                onSetDsdOutputMode = vm::setDsdOutputMode,
                                                onSetResumeOnLaunch = vm::setResumeOnLaunch,
                                                onSetPauseOnDisconnect = vm::setPauseOnDisconnect,
                                                onSetAutoPlayOnConnect = vm::setAutoPlayOnConnect,
                                                onSetSwipeMiniPlayerToSkip = vm::setSwipeMiniPlayerToSkip,
                                                onSetNowPlayingArtworkGestures = vm::setNowPlayingArtworkGestures,
                                                onSetHapticFeedback = vm::setHapticFeedback,
                                                onSetHeadsetButtonBehavior = vm::setHeadsetButtonBehavior,
                                                onSetNotificationActionStyle = vm::setNotificationActionStyle,
                                                onSetDefaultSleepTimer = vm::setDefaultSleepTimer,
                                                onSetFadeOutOnSleepTimer = vm::setFadeOutOnSleepTimer,
                                                onRescanLibrary = vm::rescanLibrary,
                                                onPickSafFolder = onPickSafFolder,
                                                onSetMinTrackDurationSec = vm::setMinTrackDurationSec,
                                                onPickExcludeFolder = { excludeFolderLauncher.launch(null) },
                                                onRemoveExcludedFolder = vm::removeExcludedFolder,
                                                onSetAutoScanOnStartup = vm::setAutoScanOnStartup,
                                                onSetAlbumArtPriority = vm::setAlbumArtPriority,
                                                onSetSplitMultiArtist = vm::setSplitMultiArtist,
                                                onSetLocalLyrics = vm::setLocalLyrics,
                                                onSetIgnoreLeadingArticles = vm::setIgnoreLeadingArticles,
                                                onSetHideCueBackingFiles = vm::setHideCueBackingFiles,
                                                onSetIncludeSettingsInBackup = vm::setIncludeSettingsInBackup,
                                                onExportBackup = { exportBackupLauncher.launch("melody_backup.json") },
                                                onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                                onExportPlaylistsM3u = { exportPlaylistsM3uLauncher.launch(null) },
                                                onImportPlaylistsM3u = { importPlaylistsM3uLauncher.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "*/*")) },
                                                onClearRecentlyPlayed = {
                                                    vm.clearRecentlyPlayed { msg -> libraryStatusMessage = msg }
                                                },
                                                onResetPlayCounts = {
                                                    vm.resetPlayCounts { msg -> libraryStatusMessage = msg }
                                                },
                                                onClearArtworkCache = {
                                                    vm.clearArtworkCache { msg -> libraryStatusMessage = msg }
                                                },
                                                onExportDebugLog = vm::buildDebugLog,
                                                onCheckForUpdate = vm::checkForUpdatesManually,
                                                onOpenAudioInspection = { navigateTo(MelodyRoute.AudioInspection) }
                                            )
                                        )
                                    }

                                    is MelodyRoute.AudioInspection -> {
                                        val inspectionState by vm.audioInspectionState.collectAsState()
                                        val bitPerfectMode by vm.bitPerfectOutputMode.collectAsState()
                                        val softLimiterEnabled by vm.softLimiterEnabled.collectAsState()
                                        val renegotiateOnDacConnect by vm.renegotiateOnDacConnect.collectAsState()
                                        val oemBackgroundActivityConfirmed by vm.oemBackgroundActivityConfirmed.collectAsState()
                                        val audioInspectionBanner by vm.audioInspectionBanner.collectAsState()
                                        AudioInspectionScreen(
                                            state = inspectionState,
                                            bitPerfectOutputMode = bitPerfectMode,
                                            softLimiterEnabled = softLimiterEnabled,
                                            renegotiateOnDacConnect = renegotiateOnDacConnect,
                                            oemBackgroundActivityConfirmed = oemBackgroundActivityConfirmed,
                                            bannerMessage = audioInspectionBanner,
                                            onSelectBitPerfectOutputMode = vm::setBitPerfectOutputMode,
                                            onSetRenegotiateOnDacConnect = vm::setRenegotiateOnDacConnect,
                                            onSetOemBackgroundActivityConfirmed = vm::setOemBackgroundActivityConfirmed,
                                            onSetSoftLimiterEnabled = vm::setSoftLimiterEnabled,
                                            onSetMediaVolumePercent = vm::setMediaVolumePercent,
                                            onRefreshVolume = vm::refreshMediaVolume,
                                            onRenegotiateNow = vm::renegotiateAudioOutputNow,
                                            onResetBitPerfectRoute = vm::resetBitPerfectRoute,
                                            onReadUsbDescriptors = vm::readUsbDescriptors,
                                            onBuildReport = vm::buildAudioInspectionReportText,
                                            onShowBanner = vm::showAudioInspectionBanner
                                        )
                                    }
                                }
                            }

                            HostedMiniPlayerOverlay(
                                vm = vm,
                                displayedRouteState = displayedRouteState,
                                homePage = homePage,
                                swipeMiniPlayerToSkip = swipeMiniPlayerToSkip,
                                nowPlayingControlStyle = nowPlayingControlStyle,
                                useVerticalAppBar = useVerticalAppBar,
                                appBarMotionState = appBarMotionState,
                                launchBarAnim = launchBarAnim,
                                onHeightMeasured = { miniPlayerHeightPxState.intValue = it },
                                onOpenNowPlayingFromMiniPlayer = onOpenNowPlayingFromMiniPlayer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                            )

                            HostedAppBarDismissScrim(
                                hasAppBar = hasAppBar,
                                isAppBarExpandedState = isAppBarExpandedState,
                                onDismiss = { collapseSignalState.intValue++ }
                            )
                            }
                        }

                        val appBarSlot: @Composable (Boolean) -> Unit = { vertical ->
                            if (hasAppBar) {
                                HostedMetroAppBar(
                                    bottomBarConfigState = bottomBarConfigState,
                                    displayedRouteState = displayedRouteState,
                                    appBarMotionState = appBarMotionState,
                                    launchBarAnim = launchBarAnim,
                                    collapseSignalState = collapseSignalState,
                                    onExpandedChange = { isAppBarExpandedState.value = it },
                                    onOpenSettings = onOpenSettings,
                                    onExitApp = onExitApp,
                                    vertical = vertical
                                )
                            }
                        }

                        if (isCompactLandscape) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .metroAmbientBackdrop()
                            ) {
                                contentAndMiniPlayerSlot(
                                    Modifier
                                        .fillMaxHeight()
                                        .weight(1f)
                                        .windowInsetsPadding(
                                            WindowInsets.safeDrawing.only(
                                                if (hasAppBar) WindowInsetsSides.Start else WindowInsetsSides.Horizontal
                                            )
                                        )
                                )
                                appBarSlot(true)
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .metroAmbientBackdrop()
                            ) {
                                contentAndMiniPlayerSlot(
                                    Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                                )
                                appBarSlot(false)
                            }
                        }

                        // Global WP8 system-tray scan progress strip (isolated in its own composable scope)
                        HostedScanProgressOverlay(
                            scanProgressFlow = vm.scanProgress,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                        )

                        if (showHomeSearch) {
                            HostedHomeSearchOverlay(
                                vm = vm,
                                onDismiss = { showHomeSearch = false }
                            )
                        }

                        if (showQueueSheet) {
                            HostedQueueSheet(
                                vm = vm,
                                onDismiss = { showQueueSheet = false }
                            )
                        }

                        if (showSleepTimerSheet) {
                            HostedSleepTimerSheet(
                                vm = vm,
                                onDismiss = { showSleepTimerSheet = false }
                            )
                        }

                        if (showCollectionListSheet) {
                            HostedCollectionListSheet(
                                vm = vm,
                                onDismiss = { showCollectionListSheet = false }
                            )
                        }

                        sortSheetTab?.let { activeSortTab ->
                            HostedSortSheet(
                                vm = vm,
                                activeSortTab = activeSortTab,
                                onDismiss = { sortSheetTab = null }
                            )
                        }

                        val showDirectUsbOemPrompt by vm.showDirectUsbOemPrompt.collectAsState()
                        if (showDirectUsbOemPrompt) {
                            val oemProfile = remember { BackgroundPowerPolicy.detectOemProfile() }
                            val metroColors = LocalMetroColors.current
                            val isCompactLandscape = rememberIsCompactLandscape()
                            Dialog(
                                onDismissRequest = { vm.dismissDirectUsbOemPrompt(markConfigured = false) },
                                properties = DialogProperties(usePlatformDefaultWidth = false)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = if (isCompactLandscape) 12.dp else 20.dp)
                                        .border(2.dp, metroColors.accent, RectangleShape)
                                        .background(metroColors.background, RectangleShape)
                                        .verticalScroll(rememberScrollState())
                                        .padding(if (isCompactLandscape) 16.dp else 20.dp),
                                    verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 10.dp else 14.dp)
                                ) {
                                    Text(
                                        text = oemProfile.displayName.uppercase(),
                                        style = MetroEyebrowStyle,
                                        color = metroColors.accent
                                    )
                                    Text(
                                        text = "allow background activity",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = metroColors.onBackground
                                    )
                                    Text(
                                        text = "Direct USB bypasses Android's audio mixer, so ${oemProfile.displayName} may pause playback seconds after the screen turns off.\n\n${oemProfile.instructions}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = metroColors.onBackgroundMuted
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        MetroButton(
                                            text = "later",
                                            onClick = { vm.dismissDirectUsbOemPrompt(markConfigured = false) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        MetroButton(
                                            text = "open app info",
                                            accent = true,
                                            onClick = {
                                                vm.dismissDirectUsbOemPrompt(markConfigured = false)
                                                BackgroundPowerIntents.openAppPowerSettings(this@MainActivity)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    MetroButton(
                                        text = "already enabled",
                                        onClick = { vm.dismissDirectUsbOemPrompt(markConfigured = true) },
                                        modifier = Modifier.fillMaxWidth()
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
}

@Composable
private fun MetroUpdateWindowCard(
    release: ReleaseInfo,
    updateState: AppUpdateUiState,
    animationsEnabled: Boolean,
    onCancel: () -> Unit,
    onIgnoreVersion: () -> Unit,
    onOpenChangelogs: () -> Unit,
    onPrimaryAction: () -> Unit
) {
    val metroColors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    val readyFileExists = remember(updateState.downloadedApkPath) {
        updateState.downloadedApkPath?.let { File(it).exists() } == true
    }
    val primaryLabel = when {
        updateState.isDownloading -> "downloading..."
        readyFileExists -> "install update"
        else -> "download update"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(metroColors.appBarBackground, RectangleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(
                    horizontal = 20.dp,
                    vertical = if (isCompactLandscape) 14.dp else 18.dp
                )
        ) {
            if (isCompactLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "An update is ready for download",
                            style = MaterialTheme.typography.headlineSmall,
                            color = metroColors.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "version ${BuildConfig.VERSION_NAME} → ${release.displayVersion}",
                            style = MaterialTheme.typography.titleSmall,
                            color = metroColors.accent
                        )
                        Text(
                            text = "A new version of Melody is available. View changelogs in about or download now.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = metroColors.onBackgroundMuted
                        )
                        MetroUpdateStatusBlock(updateState = updateState)
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        MetroUpdateActionButtons(
                            primaryLabel = primaryLabel,
                            isDownloading = updateState.isDownloading,
                            animationsEnabled = animationsEnabled,
                            onCancel = onCancel,
                            onIgnoreVersion = onIgnoreVersion,
                            onOpenChangelogs = onOpenChangelogs,
                            onPrimaryAction = onPrimaryAction
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "An update is ready for download",
                            style = MaterialTheme.typography.headlineMedium,
                            color = metroColors.onBackground
                        )
                        Text(
                            text = "version ${BuildConfig.VERSION_NAME} → ${release.displayVersion}",
                            style = MaterialTheme.typography.titleSmall,
                            color = metroColors.accent
                        )
                    }

                    Text(
                        text = "A new version of Melody is available. View changelogs in about or download the update now.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = metroColors.onBackgroundMuted
                    )

                    MetroUpdateStatusBlock(updateState = updateState)

                    MetroUpdateActionButtons(
                        primaryLabel = primaryLabel,
                        isDownloading = updateState.isDownloading,
                        animationsEnabled = animationsEnabled,
                        onCancel = onCancel,
                        onIgnoreVersion = onIgnoreVersion,
                        onOpenChangelogs = onOpenChangelogs,
                        onPrimaryAction = onPrimaryAction
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(metroColors.border)
        )
    }
}

@Composable
private fun MetroUpdateStatusBlock(
    updateState: AppUpdateUiState
) {
    val metroColors = LocalMetroColors.current
    if (updateState.isDownloading) {
        val totalBytes = updateState.totalBytes.coerceAtLeast(0L)
        val downloadedBytes = updateState.downloadedBytes.coerceAtLeast(0L)
        val fraction = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            updateState.downloadProgress.coerceIn(0f, 1f)
        }
        val downloadedMb = downloadedBytes / (1024.0 * 1024.0)
        val totalMb = totalBytes / (1024.0 * 1024.0)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(metroColors.miniPlayerProgressTrack, RectangleShape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .background(metroColors.accent, RectangleShape)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (totalBytes > 0L) "${(fraction * 100f).toInt()}%" else "downloading...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = metroColors.accent
                )
                Text(
                    text = if (totalBytes > 0L) {
                        String.format("%.1f / %.1f MB", downloadedMb, totalMb)
                    } else {
                        String.format("%.1f MB", downloadedMb)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = metroColors.onBackgroundMuted
                )
            }
        }
    }

    if (!updateState.errorMessage.isNullOrBlank()) {
        Text(
            text = updateState.errorMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = metroColors.accent
        )
    }
}

@Composable
private fun MetroUpdateActionButtons(
    primaryLabel: String,
    isDownloading: Boolean,
    animationsEnabled: Boolean,
    onCancel: () -> Unit,
    onIgnoreVersion: () -> Unit,
    onOpenChangelogs: () -> Unit,
    onPrimaryAction: () -> Unit
) {
    val metroColors = LocalMetroColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .border(2.dp, metroColors.onBackground, RectangleShape)
                    .metroTilt(enabled = animationsEnabled, onClick = onCancel)
                    .padding(horizontal = 10.dp)
            ) {
                Text(
                    text = "later",
                    style = MaterialTheme.typography.bodyLarge,
                    color = metroColors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .border(2.dp, metroColors.onBackground, RectangleShape)
                    .metroTilt(enabled = animationsEnabled, onClick = onIgnoreVersion)
                    .padding(horizontal = 10.dp)
            ) {
                Text(
                    text = "skip this version",
                    style = MaterialTheme.typography.bodyLarge,
                    color = metroColors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .border(2.dp, metroColors.onBackground, RectangleShape)
                    .metroTilt(enabled = animationsEnabled, onClick = onOpenChangelogs)
                    .padding(horizontal = 10.dp)
            ) {
                Text(
                    text = "changelogs",
                    style = MaterialTheme.typography.bodyLarge,
                    color = metroColors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .background(
                        if (isDownloading) metroColors.surfaceElevated else metroColors.accent,
                        RectangleShape
                    )
                    .metroTilt(
                        enabled = animationsEnabled && !isDownloading,
                        onClick = if (!isDownloading) onPrimaryAction else null
                    )
                    .padding(horizontal = 10.dp)
            ) {
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isDownloading) metroColors.onBackgroundDisabled else metroColors.onAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HostedMiniPlayerOverlay(
    vm: MelodyViewModel,
    displayedRouteState: androidx.compose.runtime.State<MelodyRoute>,
    homePage: Int,
    swipeMiniPlayerToSkip: Boolean,
    nowPlayingControlStyle: com.melody.app.ui.metro.NowPlayingControlStyle,
    useVerticalAppBar: Boolean,
    appBarMotionState: TurnstileAppBarMotionState,
    launchBarAnim: Animatable<Float, *>,
    onHeightMeasured: (Int) -> Unit,
    onOpenNowPlayingFromMiniPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentPlayback by vm.playback.collectAsState()
    val showMini = currentPlayback.currentTrack != null &&
        displayedRouteState.value.allowsMiniPlayer(homePage)
    Box(
        modifier = modifier
            .onSizeChanged { onHeightMeasured(it.height) }
            .graphicsLayer {
                val barP = launchBarAnim.value
                alpha = appBarMotionState.alpha() * barP
                translationY = (
                    appBarMotionState.translationYDp() +
                        (1f - barP) * 18f
                    ).dp.toPx()
            }
    ) {
        MetroMiniPlayer(
            visible = showMini,
            playback = currentPlayback,
            positionMsFlow = vm.positionMs,
            swipeToSkipEnabled = swipeMiniPlayerToSkip,
            controlStyle = nowPlayingControlStyle,
            onOpenNowPlaying = onOpenNowPlayingFromMiniPlayer,
            onTogglePlayPause = vm::togglePlayPause,
            onPrevious = vm::skipPrevious,
            onNext = vm::skipNext,
            trailingAppBarDocked = useVerticalAppBar
        )
    }
}

@Composable
private fun HostedAppBarDismissScrim(
    hasAppBar: Boolean,
    isAppBarExpandedState: androidx.compose.runtime.State<Boolean>,
    onDismiss: () -> Unit
) {
    if (isAppBarExpandedState.value && hasAppBar) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }
}

@Composable
private fun HostedMetroAppBar(
    bottomBarConfigState: androidx.compose.runtime.State<MetroBottomBarConfig>,
    displayedRouteState: androidx.compose.runtime.State<MelodyRoute>,
    appBarMotionState: TurnstileAppBarMotionState,
    launchBarAnim: Animatable<Float, *>,
    collapseSignalState: androidx.compose.runtime.IntState,
    onExpandedChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onExitApp: () -> Unit,
    vertical: Boolean
) {
    val bottomBarConfig = bottomBarConfigState.value
    val hideOverflow = bottomBarConfig.hideOverflow ||
        displayedRouteState.value is MelodyRoute.AudioInspection
    val effectiveSecondaryActions = remember(
        bottomBarConfig.secondaryActions,
        hideOverflow,
        onOpenSettings,
        onExitApp
    ) {
        if (hideOverflow) {
            emptyList()
        } else {
            val withSettings = if (bottomBarConfig.secondaryActions.any { it.label.equals("settings", ignoreCase = true) }) {
                bottomBarConfig.secondaryActions
            } else {
                bottomBarConfig.secondaryActions + MetroAppBarAction(
                    icon = Icons.Default.Settings,
                    label = "settings",
                    onClick = onOpenSettings
                )
            }
            if (withSettings.any { it.label.equals("exit", ignoreCase = true) }) {
                withSettings
            } else {
                withSettings + MetroAppBarAction(
                    icon = Icons.AutoMirrored.Filled.ExitToApp,
                    label = "exit",
                    onClick = onExitApp
                )
            }
        }
    }
    MetroAppBar(
        primaryActions = bottomBarConfig.primaryActions,
        secondaryActions = effectiveSecondaryActions,
        hideOverflow = hideOverflow,
        iconAlpha = { appBarMotionState.alpha() * launchBarAnim.value },
        iconTranslationYDp = {
            appBarMotionState.translationYDp() +
                (1f - launchBarAnim.value) * 18f
        },
        collapseSignal = collapseSignalState.intValue,
        onExpandedChange = onExpandedChange,
        vertical = vertical,
        suppressSlotTransitions = appBarMotionState.isTransitioning
    )
}

@Composable
private fun HostedScanProgressOverlay(
    scanProgressFlow: kotlinx.coroutines.flow.StateFlow<com.melody.app.ui.viewmodel.ScanProgress>,
    modifier: Modifier = Modifier
) {
    val metroColors = LocalMetroColors.current
    val globalScanProgress by scanProgressFlow.collectAsState()
    androidx.compose.animation.AnimatedVisibility(
        visible = globalScanProgress.isScanning,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)) +
            androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(180)) { -it },
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180)) +
            androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(180)) { -it },
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(metroColors.background.copy(alpha = 0.94f), RectangleShape)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 4.dp)
        ) {
            MetroScanProgressStrip(scanProgress = globalScanProgress)
        }
    }
}

@Composable
private fun HostedHomeSearchOverlay(
    vm: MelodyViewModel,
    onDismiss: () -> Unit
) {
    val allTracks by vm.allTracks.collectAsState()
    HomeInstantSearchOverlay(
        allTracks = allTracks,
        onPlayTrack = { list, idx -> vm.playTracks(list, idx) },
        onDismiss = onDismiss
    )
}

@Composable
private fun HostedQueueSheet(
    vm: MelodyViewModel,
    onDismiss: () -> Unit
) {
    val playback by vm.playback.collectAsState()
    MetroQueueBottomSheet(
        queue = playback.queue,
        queueItemIds = playback.queueItemIds,
        currentIndex = playback.currentIndex,
        isPlaying = playback.isPlaying,
        onDismiss = onDismiss,
        onPlayAt = vm::skipToQueueIndex,
        onRemoveAt = vm::removeFromQueue,
        onMoveItem = vm::moveQueueItem,
        onUndoRemove = vm::insertQueueItem,
        onClearAfterCurrent = vm::clearQueueAfterCurrent,
        onClearQueue = vm::clearQueue,
        onSaveAsPlaylist = vm::saveQueueAsPlaylist
    )
}

@Composable
private fun HostedSleepTimerSheet(
    vm: MelodyViewModel,
    onDismiss: () -> Unit
) {
    val playback by vm.playback.collectAsState()
    val positionMs by vm.positionMs.collectAsState()
    val sleepTimerRemainingSec by vm.sleepTimerRemainingSec.collectAsState()
    val defaultSleepTimer by vm.defaultSleepTimer.collectAsState()
    val fadeOutOnSleepTimer by vm.fadeOutOnSleepTimer.collectAsState()
    val sleepTimerFinishCurrentSong by vm.sleepTimerFinishCurrentSong.collectAsState()
    val currentTrackRemainingSec = if (playback.currentTrack != null && playback.durationMs > 0L) {
        (((playback.durationMs - positionMs).coerceAtLeast(0L) + 999L) / 1000L).toInt()
    } else {
        0
    }
    MetroSleepTimerSheet(
        sleepTimerRemainingSec = sleepTimerRemainingSec,
        currentTrackRemainingSec = currentTrackRemainingSec,
        defaultSleepTimerOption = defaultSleepTimer,
        fadeOutOnSleepTimer = fadeOutOnSleepTimer,
        finishCurrentSong = sleepTimerFinishCurrentSong,
        onToggleFadeOut = vm::setFadeOutOnSleepTimer,
        onToggleFinishCurrentSong = vm::setSleepTimerFinishCurrentSong,
        onStartSleepTimer = { mins, finish -> vm.setSleepTimer(mins, finish) },
        onCancelSleepTimer = { vm.setSleepTimer(0, finishCurrentSong = false) },
        onDismissRequest = onDismiss
    )
}

@Composable
private fun HostedCollectionListSheet(
    vm: MelodyViewModel,
    onDismiss: () -> Unit
) {
    val hiddenCollectionItems by vm.hiddenCollectionItems.collectAsState()
    MetroCollectionListSheet(
        hiddenItems = hiddenCollectionItems,
        onSetItemVisible = vm::setCollectionItemVisible,
        onDismissRequest = onDismiss
    )
}

@Composable
private fun HostedSortSheet(
    vm: MelodyViewModel,
    activeSortTab: Int,
    onDismiss: () -> Unit
) {
    when (activeSortTab) {
        1 -> {
            val currentSort by vm.albumSort.collectAsState()
            val currentAsc by vm.albumSortAsc.collectAsState()
            val normalized = if (currentSort == AlbumSortOption.NAME_DESC) AlbumSortOption.NAME_ASC else currentSort
            MetroSortSheet(
                title = "sort albums",
                options = listOf(
                    AlbumSortOption.NAME_ASC to "name",
                    AlbumSortOption.ARTIST to "artist",
                    AlbumSortOption.YEAR to "year",
                    AlbumSortOption.TRACK_COUNT to "track count"
                ),
                selectedOption = normalized,
                ascending = currentAsc,
                onApply = { opt, asc -> vm.setAlbumSort(opt, asc) },
                onDismissRequest = onDismiss
            )
        }
        2 -> {
            val currentSort by vm.artistSort.collectAsState()
            val currentAsc by vm.artistSortAsc.collectAsState()
            val normalized = if (currentSort == ArtistSortOption.NAME_DESC) ArtistSortOption.NAME_ASC else currentSort
            MetroSortSheet(
                title = "sort artists",
                options = listOf(
                    ArtistSortOption.NAME_ASC to "name",
                    ArtistSortOption.ALBUM_COUNT to "album count",
                    ArtistSortOption.TRACK_COUNT to "track count"
                ),
                selectedOption = normalized,
                ascending = currentAsc,
                onApply = { opt, asc -> vm.setArtistSort(opt, asc) },
                onDismissRequest = onDismiss
            )
        }
        3 -> {
            val currentSort by vm.trackSort.collectAsState()
            val currentAsc by vm.trackSortAsc.collectAsState()
            val normalized = if (currentSort == TrackSortOption.TITLE_DESC) TrackSortOption.TITLE_ASC else currentSort
            MetroSortSheet(
                title = "sort tracks",
                options = listOf(
                    TrackSortOption.TITLE_ASC to "title",
                    TrackSortOption.ARTIST to "artist",
                    TrackSortOption.ALBUM to "album",
                    TrackSortOption.DATE_ADDED to "date added",
                    TrackSortOption.DURATION to "duration"
                ),
                selectedOption = normalized,
                ascending = currentAsc,
                onApply = { opt, asc -> vm.setTrackSort(opt, asc) },
                onDismissRequest = onDismiss
            )
        }
        4 -> {
            val currentSort by vm.genreSort.collectAsState()
            val currentAsc by vm.genreSortAsc.collectAsState()
            val normalized = if (currentSort == GenreSortOption.NAME_DESC) GenreSortOption.NAME_ASC else currentSort
            MetroSortSheet(
                title = "sort genres",
                options = listOf(
                    GenreSortOption.NAME_ASC to "name",
                    GenreSortOption.TRACK_COUNT to "track count"
                ),
                selectedOption = normalized,
                ascending = currentAsc,
                onApply = { opt, asc -> vm.setGenreSort(opt, asc) },
                onDismissRequest = onDismiss
            )
        }
        5 -> {
            val currentSort by vm.playlistSort.collectAsState()
            val currentAsc by vm.playlistSortAsc.collectAsState()
            val normalized = if (currentSort == PlaylistSortOption.NAME_DESC) PlaylistSortOption.NAME_ASC else currentSort
            MetroSortSheet(
                title = "sort playlists",
                options = listOf(
                    PlaylistSortOption.NAME_ASC to "name",
                    PlaylistSortOption.TRACK_COUNT to "song count",
                    PlaylistSortOption.DATE_MODIFIED to "date modified",
                    PlaylistSortOption.DATE_CREATED to "date added"
                ),
                selectedOption = normalized,
                ascending = currentAsc,
                onApply = { opt, asc -> vm.setPlaylistSort(opt, asc) },
                onDismissRequest = onDismiss
            )
        }
    }
}
