package com.melody.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.melody.app.audio.DefaultSleepTimerOption
import com.melody.app.data.db.AlbumSummary
import com.melody.app.data.db.PlaylistEntity
import com.melody.app.data.db.TrackEntity
import com.melody.app.ui.metro.LocalMetroAnimationsEnabled
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.MetroEaseOut
import com.melody.app.ui.metro.MetroPivotEaseOut
import com.melody.app.ui.metro.WP8_PANORAMA_SWIPE_SETTLE_MS
import com.melody.app.ui.metro.MetroAppBar
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroEaseIn
import com.melody.app.ui.metro.MetroIcons
import com.melody.app.ui.metro.MetroMiniPlayer
import com.melody.app.ui.metro.MetroPanoramaScaffold
import com.melody.app.ui.metro.MetroSleepTimerSheet
import com.melody.app.ui.metro.MetroTurnstileEaseOut
import com.melody.app.ui.metro.MetroWp8PanoramaEaseOut
import com.melody.app.ui.metro.NowPlayingControlStyle
import com.melody.app.ui.metro.WP8_ENTRANCE_BAR_DELAY_MS
import com.melody.app.ui.metro.WP8_ENTRANCE_BAR_MS
import com.melody.app.ui.metro.WP8_ENTRANCE_GLIDE_MS
import com.melody.app.ui.metro.WP8_ENTRANCE_SCALE_ALPHA_MS
import com.melody.app.ui.metro.extractAlbumAccentColor
import com.melody.app.ui.metro.forMetroTileFace
import com.melody.app.ui.metro.metroListEntrance
import com.melody.app.ui.metro.metroSwivelEntrance
import com.melody.app.ui.metro.metroTilt
import com.melody.app.ui.metro.rememberIsCompactLandscape
import com.melody.app.ui.metro.wrapPanoramaPageIndex
import com.melody.app.ui.viewmodel.PlaybackUiState
import com.melody.app.ui.viewmodel.ScanProgress
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

@Composable
internal fun MetroScanProgressStrip(
    scanProgress: ScanProgress,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val trackColor = colors.onBackgroundMuted.copy(alpha = 0.2f)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (scanProgress.total > 0) {
            val fraction = (scanProgress.scanned.toFloat() / scanProgress.total.toFloat()).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(trackColor, RectangleShape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .background(colors.accent, RectangleShape)
                )
            }
        } else {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = colors.accent,
                trackColor = trackColor,
                strokeCap = StrokeCap.Butt
            )
        }
        Text(
            text = if (scanProgress.total > 0) {
                "scanning library \u00b7 ${scanProgress.scanned} / ${scanProgress.total}"
            } else {
                "scanning library..."
            },
            style = MaterialTheme.typography.labelSmall,
            color = colors.onBackgroundMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private const val HOME_PANORAMA_PAGE_COUNT = 3
private const val HOME_PANORAMA_VIRTUAL_CYCLES = 2000
private const val HOME_PANORAMA_VIRTUAL_PAGE_COUNT = HOME_PANORAMA_PAGE_COUNT * HOME_PANORAMA_VIRTUAL_CYCLES
private const val HOME_PANORAMA_START_CYCLE = HOME_PANORAMA_VIRTUAL_CYCLES / 2

@Composable
fun HomePanoramaScreen(
    playback: PlaybackUiState,
    positionMsFlow: StateFlow<Long> = remember { MutableStateFlow(playback.positionMs) },
    albums: List<AlbumSummary>,
    allTracks: List<TrackEntity>,
    recentlyAdded: List<TrackEntity>,
    favourites: List<TrackEntity> = emptyList(),
    mostPlayed: List<TrackEntity> = emptyList(),
    playlists: List<PlaylistEntity> = emptyList(),
    animationsEnabled: Boolean,
    artistWatermarkEnabled: Boolean = true,
    nowPlayingControlStyle: NowPlayingControlStyle = NowPlayingControlStyle.WINDOWS_PHONE_8_1,
    sleepTimerRemainingSec: Int = 0,
    defaultSleepTimerOption: DefaultSleepTimerOption = DefaultSleepTimerOption.MIN_30,
    fadeOutOnSleepTimer: Boolean = true,
    sleepTimerFinishCurrentSong: Boolean = false,
    onToggleFadeOutOnSleepTimer: (Boolean) -> Unit = {},
    onToggleSleepTimerFinishCurrentSong: (Boolean) -> Unit = {},
    onStartSleepTimer: ((Int, Boolean) -> Unit)? = null,
    onCancelSleepTimer: (() -> Unit)? = null,
    onOpenSleepTimer: (() -> Unit)? = null,
    onOpenNowPlaying: () -> Unit,
    onOpenLibraryTab: (Int) -> Unit,
    onOpenSearch: () -> Unit = {},
    onOpenPlaylist: (Long) -> Unit = {},
    onOpenFavourites: () -> Unit = {},
    onOpenMostPlayed: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenEqualizer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayTracks: (List<TrackEntity>, Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    onSeek: (Long) -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onToggleFavourite: (TrackEntity) -> Unit = {},
    onRescan: () -> Unit,
    onPickSafFolder: () -> Unit = {},
    onSetSleepTimer: (Int) -> Unit = {},
    initialPage: Int = 0,
    onPageChanged: (Int) -> Unit = {},
    uiReady: Boolean = true,
    launchTrigger: Int = 0,
    playLaunchEntrance: Boolean = false,
    onLaunchEntranceConsumed: () -> Unit = {},
    onEntranceComplete: () -> Unit = {},
    showUpdateIcon: Boolean = false,
    onOpenUpdateWindow: () -> Unit = {},
    scanProgress: ScanProgress = ScanProgress(),
    hiddenCollectionItems: Set<String> = emptySet()
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val isCompactLandscape = rememberIsCompactLandscape()
    val effectiveAnimationsEnabled = animationsEnabled && motionConfig.enabled
    val featherEnabled = effectiveAnimationsEnabled
    val initialLogicalPage = initialPage.coerceIn(0, HOME_PANORAMA_PAGE_COUNT - 1)
    val pagerState = rememberPagerState(
        initialPage = HOME_PANORAMA_START_CYCLE * HOME_PANORAMA_PAGE_COUNT + initialLogicalPage,
        pageCount = { HOME_PANORAMA_VIRTUAL_PAGE_COUNT }
    )
    val currentLogicalPage = wrapPanoramaPageIndex(pagerState.currentPage, HOME_PANORAMA_PAGE_COUNT)
    val panoramaTabs = remember { listOf("now playing", "collections", "recently added") }
    val pagerScope = rememberCoroutineScope()
    var tabScrollJob by remember { mutableStateOf<Job?>(null) }

    fun scrollToPanoramaTab(targetLogical: Int) {
        val safeTarget = targetLogical.coerceIn(0, HOME_PANORAMA_PAGE_COUNT - 1)
        val baseVirtual = pagerState.targetPage
        val baseLogical = wrapPanoramaPageIndex(baseVirtual, HOME_PANORAMA_PAGE_COUNT)
        val rawDelta = safeTarget - baseLogical
        val half = HOME_PANORAMA_PAGE_COUNT / 2
        val shortestDelta = when {
            rawDelta > half -> rawDelta - HOME_PANORAMA_PAGE_COUNT
            rawDelta < -half -> rawDelta + HOME_PANORAMA_PAGE_COUNT
            else -> rawDelta
        }
        val destVirtual = (baseVirtual + shortestDelta).coerceIn(0, HOME_PANORAMA_VIRTUAL_PAGE_COUNT - 1)
        tabScrollJob?.cancel()
        tabScrollJob = pagerScope.launch {
            val pageMs = motionConfig.scaleDuration(WP8_PANORAMA_SWIPE_SETTLE_MS, isPage = true)
            if (effectiveAnimationsEnabled && pageMs > 0) {
                pagerState.animateScrollToPage(
                    destVirtual,
                    animationSpec = tween(durationMillis = pageMs, easing = MetroPivotEaseOut)
                )
            } else {
                pagerState.scrollToPage(destVirtual)
            }
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { wrapPanoramaPageIndex(pagerState.settledPage, HOME_PANORAMA_PAGE_COUNT) }
            .distinctUntilChanged()
            .collect { onPageChanged(it) }
    }

    val entranceRunKey = remember(launchTrigger) {
        if (playLaunchEntrance && effectiveAnimationsEnabled) launchTrigger else -1
    }
    val entranceScaleAlpha = remember(entranceRunKey) { Animatable(if (entranceRunKey >= 0) 0f else 1f) }
    val entranceGlide = remember(entranceRunKey) { Animatable(if (entranceRunKey >= 0) 0f else 1f) }
    val entranceBottomBar = remember(entranceRunKey) { Animatable(if (entranceRunKey >= 0) 0f else 1f) }

    LaunchedEffect(uiReady, entranceRunKey) {
        if (!uiReady) return@LaunchedEffect
        if (entranceRunKey < 0 || !effectiveAnimationsEnabled) {
            entranceScaleAlpha.snapTo(1f)
            entranceGlide.snapTo(1f)
            entranceBottomBar.snapTo(1f)
            onLaunchEntranceConsumed()
            onEntranceComplete()
            return@LaunchedEffect
        }
        try {
            onLaunchEntranceConsumed()
            val scaleAlphaMs = motionConfig.scaleDuration(WP8_ENTRANCE_SCALE_ALPHA_MS, isLaunch = true)
            val glideMs = motionConfig.scaleDuration(WP8_ENTRANCE_GLIDE_MS, isLaunch = true)
            val barDelayMs = motionConfig.scaleDelay(WP8_ENTRANCE_BAR_DELAY_MS, isLaunch = true)
            val barMs = motionConfig.scaleDuration(WP8_ENTRANCE_BAR_MS, isLaunch = true)
            withFrameNanos { }
            if (entranceRunKey == 0) {
                withFrameNanos { }
            }
            coroutineScope {
                launch {
                    if (scaleAlphaMs > 0) {
                        entranceScaleAlpha.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = scaleAlphaMs,
                                easing = FastOutSlowInEasing
                            )
                        )
                    } else {
                        entranceScaleAlpha.snapTo(1f)
                    }
                }
                launch {
                    if (glideMs > 0) {
                        entranceGlide.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = glideMs,
                                easing = MetroWp8PanoramaEaseOut
                            )
                        )
                    } else {
                        entranceGlide.snapTo(1f)
                    }
                }
                launch {
                    delay(barDelayMs)
                    if (barMs > 0) {
                        entranceBottomBar.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = barMs,
                                easing = MetroWp8PanoramaEaseOut
                            )
                        )
                    } else {
                        entranceBottomBar.snapTo(1f)
                    }
                }
            }
            onEntranceComplete()
        } finally {
            withContext(NonCancellable) {
                entranceScaleAlpha.snapTo(1f)
                entranceGlide.snapTo(1f)
                entranceBottomBar.snapTo(1f)
            }
        }
    }

    LaunchedEffect(effectiveAnimationsEnabled) {
        if (!effectiveAnimationsEnabled) {
            entranceScaleAlpha.snapTo(1f)
            entranceGlide.snapTo(1f)
            entranceBottomBar.snapTo(1f)
        }
    }

    val hasTrack = playback.currentTrack != null
    var showSleepTimerDialog by remember { mutableStateOf(false) }

    val primaryActions = remember(
        currentLogicalPage,
        allTracks,
        recentlyAdded,
        onOpenHistory,
        onOpenSearch,
        onOpenFavourites,
        onRescan,
        onPlayTracks
    ) {
        when (currentLogicalPage) {
            0 -> listOf(
                MetroAppBarAction(
                    icon = MetroIcons.Recents,
                    label = "recents",
                    onClick = onOpenHistory
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Search,
                    label = "search",
                    onClick = onOpenSearch
                ),
                MetroAppBarAction(
                    icon = MetroIcons.Favorites,
                    label = "favorites",
                    onClick = onOpenFavourites
                )
            )
            1 -> listOf(
                MetroAppBarAction(
                    icon = Icons.Default.Shuffle,
                    label = "shuffle all",
                    onClick = {
                        if (allTracks.isNotEmpty()) onPlayTracks(allTracks.shuffled(), 0)
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Search,
                    label = "search",
                    onClick = onOpenSearch
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Refresh,
                    label = "rescan",
                    onClick = onRescan
                )
            )
            else -> listOf(
                MetroAppBarAction(
                    icon = Icons.Default.PlayArrow,
                    label = "play all",
                    onClick = {
                        if (recentlyAdded.isNotEmpty()) onPlayTracks(recentlyAdded, 0)
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Search,
                    label = "search",
                    onClick = onOpenSearch
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Shuffle,
                    label = "shuffle recent",
                    onClick = {
                        if (recentlyAdded.isNotEmpty()) onPlayTracks(recentlyAdded.shuffled(), 0)
                    }
                )
            )
        }
    }
    val secondaryActions = remember(currentLogicalPage, onOpenQueue, onOpenEqualizer, onRescan, onOpenSettings) {
        buildList {
            add(MetroAppBarAction(Icons.Default.QueueMusic, "queue", onOpenQueue))
            add(MetroAppBarAction(Icons.Default.Equalizer, "DSP + EQ", onOpenEqualizer))
            if (currentLogicalPage != 1) {
                add(MetroAppBarAction(Icons.Default.Refresh, "rescan library", onRescan))
            }
            add(MetroAppBarAction(Icons.Default.Settings, "settings", onOpenSettings))
        }
    }

    val registerBottomBar = com.melody.app.ui.metro.LocalMetroBottomBarRegistrar.current
    if (registerBottomBar != null) {
        LaunchedEffect(primaryActions, secondaryActions) {
            registerBottomBar(
                com.melody.app.ui.metro.MetroBottomBarConfig(
                    primaryActions = primaryActions,
                    secondaryActions = secondaryActions
                )
            )
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        com.melody.app.ui.metro.LocalMetroTurnstileEnterProgress provides null
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        MetroPanoramaScaffold(
            title = "melody",
            pagerState = pagerState,
            backgroundArtUrl = playback.currentTrack?.albumArtUri,
            watermarkText = if (artistWatermarkEnabled) playback.currentTrack?.artist else null,
            entranceScaleAlpha = { entranceScaleAlpha.value },
            entranceGlide = { entranceGlide.value },
            realPageCount = HOME_PANORAMA_PAGE_COUNT,
            circular = true,
            landscapeTabs = panoramaTabs,
            onSelectLandscapeTab = ::scrollToPanoramaTab,
            titleTrailingContent = if (showUpdateIcon) {
                {
                    val circleSize = if (isCompactLandscape) 28.dp else 34.dp
                    val iconSize = if (isCompactLandscape) 15.dp else 18.dp
                    val opticalTopPad = if (isCompactLandscape) 3.dp else 6.dp
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .padding(top = opticalTopPad)
                            .size(circleSize)
                            .border(1.5.dp, colors.accent, CircleShape)
                            .metroTilt(
                                enabled = effectiveAnimationsEnabled,
                                onClick = onOpenUpdateWindow
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = "Update available",
                            tint = colors.accent,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                }
            } else {
                null
            },
            bottomOverlay = {
                if (registerBottomBar == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val bar = entranceBottomBar.value
                                alpha = bar
                                translationY = (1f - bar) * (24.dp.toPx())
                            }
                    ) {
                        MetroMiniPlayer(
                            visible = hasTrack && currentLogicalPage != 0,
                            playback = playback,
                            positionMsFlow = positionMsFlow,
                            controlStyle = nowPlayingControlStyle,
                            onOpenNowPlaying = onOpenNowPlaying,
                            onTogglePlayPause = onTogglePlayPause,
                            onPrevious = onPrevious,
                            onNext = onNext
                        )

                        MetroAppBar(
                            primaryActions = primaryActions,
                            secondaryActions = secondaryActions
                        )
                    }
                }
            }
        ) { virtualPage ->
            when (wrapPanoramaPageIndex(virtualPage, HOME_PANORAMA_PAGE_COUNT)) {
                        // Pane 0: Now Playing (WP8 / Zune layout)
                        0 -> PanoramaNowPlayingPane(
                            playback = playback,
                            positionMsFlow = positionMsFlow,
                            allTracks = allTracks,
                            controlStyle = nowPlayingControlStyle,
                            onOpenNowPlaying = onOpenNowPlaying,
                            onOpenQueue = onOpenQueue,
                            onPlayAll = { onPlayTracks(allTracks, 0) },
                            onTogglePlayPause = onTogglePlayPause,
                            onPrevious = onPrevious,
                            onNext = onNext,
                            onSeek = onSeek,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onToggleFavourite = onToggleFavourite,
                            onPickSafFolder = onPickSafFolder
                        )
                        // Pane 1: Collection List Hub (WP8.1 Music style)
                        1 -> PanoramaCollectionPane(
                            animationsEnabled = featherEnabled,
                            hiddenCollectionItems = hiddenCollectionItems,
                            onOpenHistory = onOpenHistory,
                            onOpenMostPlayed = onOpenMostPlayed,
                            onOpenFavourites = onOpenFavourites,
                            onOpenLibraryTab = onOpenLibraryTab
                        )
                        // Pane 2: Recently Added / History
                        2 -> PanoramaRecentPane(
                            recentTracks = recentlyAdded,
                            animationsEnabled = effectiveAnimationsEnabled,
                            featherEnabled = featherEnabled,
                            onPlayTrack = { idx -> onPlayTracks(recentlyAdded, idx) }
                        )
                    }
        }

        if (showSleepTimerDialog) {
            MetroSleepTimerSheet(
                sleepTimerRemainingSec = sleepTimerRemainingSec,
                defaultSleepTimerOption = defaultSleepTimerOption,
                fadeOutOnSleepTimer = fadeOutOnSleepTimer,
                finishCurrentSong = sleepTimerFinishCurrentSong,
                onToggleFadeOut = onToggleFadeOutOnSleepTimer,
                onToggleFinishCurrentSong = onToggleSleepTimerFinishCurrentSong,
                onStartSleepTimer = { mins, finish ->
                    if (onStartSleepTimer != null) onStartSleepTimer(mins, finish) else onSetSleepTimer(mins)
                },
                onCancelSleepTimer = {
                    if (onCancelSleepTimer != null) onCancelSleepTimer() else onSetSleepTimer(0)
                },
                onDismissRequest = { showSleepTimerDialog = false }
            )
        }
    }
    }
}

@Composable
private fun NowPlayingProgressStrip(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val positionMs by positionMsFlow.collectAsState()
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(Color(0x33FFFFFF))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress)
                .height(3.dp)
                .background(accentColor)
        )
    }
}

@Composable
private fun PanoramaNowPlayingPane(
    playback: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    allTracks: List<TrackEntity>,
    controlStyle: NowPlayingControlStyle = NowPlayingControlStyle.WINDOWS_PHONE_8_1,
    onOpenNowPlaying: () -> Unit,
    onOpenQueue: () -> Unit,
    onPlayAll: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavourite: (TrackEntity) -> Unit,
    onPickSafFolder: () -> Unit = {}
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val slideMs = motionConfig.scaleDuration(300)
    val slideFadeInMs = motionConfig.scaleDuration(180)
    val slideFadeOutMs = motionConfig.scaleDuration(160)
    val isCompactLandscape = rememberIsCompactLandscape()
    val context = LocalContext.current
    val current = playback.currentTrack
    val nextTrack = remember(playback.queue, playback.currentIndex) {
        if (playback.currentIndex >= 0) playback.queue.getOrNull(playback.currentIndex + 1) else null
    }

    // [0] = effective slide direction (-1 = next/slide left, +1 = prev/slide right)
    // [1] = explicit button tap direction (0 = none, -1 = next, +1 = prev)
    // [2] = last queue index (for inferring auto-advance / external skip direction)
    val dirState = remember {
        IntArray(3).also {
            it[0] = -1
            it[1] = 0
            it[2] = playback.currentIndex
        }
    }
    val lastTrackIdRef = remember { arrayOf<Long?>(current?.id) }
    val currentId = current?.id
    if (currentId != lastTrackIdRef[0]) {
        dirState[0] = when {
            dirState[1] != 0 -> dirState[1]
            playback.currentIndex >= 0 && dirState[2] >= 0 && playback.currentIndex < dirState[2] -> 1
            else -> -1
        }
        dirState[1] = 0
        lastTrackIdRef[0] = currentId
        dirState[2] = playback.currentIndex
    } else if (playback.currentIndex != dirState[2]) {
        dirState[2] = playback.currentIndex
    }

    val onPreviousWithDir = {
        dirState[1] = 1
        onPrevious()
    }
    val onNextWithDir = {
        dirState[1] = -1
        onNext()
    }

    if (isCompactLandscape) {
        val positionMs by positionMsFlow.collectAsState()
        val durationMs = playback.durationMs.coerceAtLeast(0L)
        val progress = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f

        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 16.dp, top = 4.dp, bottom = 6.dp)
        ) {
            if (current != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    // Left: height-matched square album art (fits single screen without scroll)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(vertical = 2.dp)
                            .aspectRatio(1f, matchHeightConstraintsFirst = true)
                            .clipToBounds()
                            .metroTilt(onClick = onOpenNowPlaying)
                            .background(colors.surfaceElevated)
                    ) {
                        AnimatedContent(
                            targetState = current,
                            contentKey = { it.id },
                            transitionSpec = {
                                if (!animationsActive || slideMs <= 0) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    val dir = dirState[0]
                                    if (dir < 0) {
                                        (slideInHorizontally(tween(slideMs, easing = MetroEaseOut)) { it } +
                                            fadeIn(tween(slideFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                            (slideOutHorizontally(tween(slideMs, easing = MetroEaseOut)) { -it } +
                                                fadeOut(tween(slideFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                                    } else {
                                        (slideInHorizontally(tween(slideMs, easing = MetroEaseOut)) { -it } +
                                            fadeIn(tween(slideFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                            (slideOutHorizontally(tween(slideMs, easing = MetroEaseOut)) { it } +
                                                fadeOut(tween(slideFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                                    }
                                } using SizeTransform(clip = true)
                            },
                            label = "panoramaNowPlayingLandscapeArtSlide",
                            modifier = Modifier.fillMaxSize()
                        ) { displayedTrack ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(colors.surfaceElevated)
                            ) {
                                if (displayedTrack.albumArtUri != null) {
                                    val heroReq = remember(displayedTrack.albumArtUri, context) {
                                        ImageRequest.Builder(context)
                                            .data(displayedTrack.albumArtUri)
                                            .size(640)
                                            .crossfade(false)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = heroReq,
                                        contentDescription = displayedTrack.album,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Album,
                                        contentDescription = null,
                                        tint = colors.onBackgroundMuted,
                                        modifier = Modifier.size(56.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Right: title/artist, progress bar + timestamps, transport + action buttons, compact Next:
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(vertical = 2.dp)
                    ) {
                        AnimatedContent(
                            targetState = current,
                            contentKey = { it.id },
                            transitionSpec = {
                                if (!animationsActive || slideMs <= 0) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    val dir = dirState[0]
                                    if (dir < 0) {
                                        (slideInHorizontally(tween(slideMs, easing = MetroEaseOut)) { it } +
                                            fadeIn(tween(slideFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                            (slideOutHorizontally(tween(slideMs, easing = MetroEaseOut)) { -it } +
                                                fadeOut(tween(slideFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                                    } else {
                                        (slideInHorizontally(tween(slideMs, easing = MetroEaseOut)) { -it } +
                                            fadeIn(tween(slideFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                            (slideOutHorizontally(tween(slideMs, easing = MetroEaseOut)) { it } +
                                                fadeOut(tween(slideFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                                    }
                                } using SizeTransform(clip = true)
                            },
                            label = "panoramaNowPlayingLandscapeTitleSlide",
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds()
                                .metroTilt(onClick = onOpenNowPlaying)
                        ) { displayedTrack ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = displayedTrack.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "By ${displayedTrack.artist}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onBackgroundMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        val currentOnSeek by rememberUpdatedState(onSeek)
                        if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(22.dp)
                                        .pointerInput(durationMs) {
                                            detectTapGestures { offset ->
                                                if (durationMs > 0L) {
                                                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                    currentOnSeek((frac * durationMs).toLong())
                                                }
                                            }
                                        }
                                ) {
                                    val trackStroke = 2.dp.toPx()
                                    val thumbRadius = 7.dp.toPx()
                                    val thumbStroke = 2.dp.toPx()
                                    val usableWidth = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
                                    val centerY = size.height / 2f
                                    val thumbX = thumbRadius + usableWidth * progress

                                    drawLine(
                                        color = colors.onBackground.copy(alpha = 0.22f),
                                        start = Offset(thumbRadius, centerY),
                                        end = Offset(size.width - thumbRadius, centerY),
                                        strokeWidth = trackStroke
                                    )
                                    drawLine(
                                        color = colors.onBackground,
                                        start = Offset(thumbRadius, centerY),
                                        end = Offset(thumbX, centerY),
                                        strokeWidth = trackStroke
                                    )
                                    drawCircle(
                                        color = colors.background,
                                        radius = thumbRadius,
                                        center = Offset(thumbX, centerY)
                                    )
                                    drawCircle(
                                        color = colors.onBackground,
                                        radius = thumbRadius,
                                        center = Offset(thumbX, centerY),
                                        style = Stroke(width = thumbStroke)
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = formatHomeDuration(positionMs),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onBackgroundMuted
                                    )
                                    Text(
                                        text = formatHomeDuration(durationMs),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onBackgroundMuted
                                    )
                                }
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                BoxWithConstraints(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(18.dp)
                                        .pointerInput(durationMs) {
                                            detectTapGestures { offset ->
                                                if (durationMs > 0L) {
                                                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                    currentOnSeek((frac * durationMs).toLong())
                                                }
                                            }
                                        }
                                ) {
                                    val density = LocalDensity.current
                                    val trackWidthPx = with(density) { maxWidth.toPx() }
                                    val thumbWidthPx = with(density) { 4.dp.toPx() }
                                    val thumbX = ((trackWidthPx - thumbWidthPx) * progress).toInt()
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .background(colors.onBackgroundMuted.copy(alpha = 0.35f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(progress)
                                                .fillMaxHeight()
                                                .background(colors.accent)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .offset { IntOffset(thumbX, 0) }
                                            .width(4.dp)
                                            .height(10.dp)
                                            .background(colors.onBackground)
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = formatHomeDuration(positionMs),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onBackgroundMuted
                                    )
                                    Text(
                                        text = formatHomeDuration(durationMs),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onBackgroundMuted
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .metroTilt(onClick = onPreviousWithDir)
                                    ) {
                                        Icon(
                                            imageVector = MetroIcons.Wp10Previous,
                                            contentDescription = "Previous",
                                            tint = colors.onBackground,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .metroTilt(onClick = onTogglePlayPause)
                                    ) {
                                        Icon(
                                            imageVector = if (playback.isPlaying) MetroIcons.Wp10Pause else MetroIcons.Wp10Play,
                                            contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                            tint = colors.onBackground,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .metroTilt(onClick = onNextWithDir)
                                    ) {
                                        Icon(
                                            imageVector = MetroIcons.Wp10Next,
                                            contentDescription = "Next",
                                            tint = colors.onBackground,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .border(1.5.dp, colors.onBackground, CircleShape)
                                            .metroTilt(onClick = onPreviousWithDir)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SkipPrevious,
                                            contentDescription = "Previous",
                                            tint = colors.onBackground,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(42.dp)
                                            .border(1.5.dp, colors.onBackground, CircleShape)
                                            .metroTilt(onClick = onTogglePlayPause)
                                    ) {
                                        Icon(
                                            imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                            tint = colors.onBackground,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .border(1.5.dp, colors.onBackground, CircleShape)
                                            .metroTilt(onClick = onNextWithDir)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SkipNext,
                                            contentDescription = "Next",
                                            tint = colors.onBackground,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.weight(1f))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = onToggleShuffle, modifier = Modifier.size(34.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.Shuffle,
                                        contentDescription = "Shuffle",
                                        tint = if (playback.shuffleEnabled) colors.accent else colors.onBackground,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(onClick = onCycleRepeat, modifier = Modifier.size(34.dp)) {
                                    Icon(
                                        imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) {
                                            Icons.Default.RepeatOne
                                        } else {
                                            Icons.Default.Repeat
                                        },
                                        contentDescription = "Repeat",
                                        tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) colors.accent else colors.onBackground,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleFavourite(current) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (current.isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = "Favourite",
                                        tint = if (current.isFavourite) colors.accent else colors.onBackground,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(onClick = onOpenQueue, modifier = Modifier.size(34.dp)) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                        contentDescription = "Queue",
                                        tint = colors.onBackground,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }

                        if (nextTrack != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Next: ",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onBackgroundMuted
                                )
                                AnimatedContent(
                                    targetState = nextTrack,
                                    contentKey = { it.id },
                                    transitionSpec = {
                                        if (!animationsActive || slideMs <= 0) {
                                            EnterTransition.None togetherWith ExitTransition.None
                                        } else {
                                            val dir = dirState[0]
                                            if (dir < 0) {
                                                (slideInHorizontally(tween(slideMs, easing = MetroEaseOut)) { it } +
                                                    fadeIn(tween(slideFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                                    (slideOutHorizontally(tween(slideMs, easing = MetroEaseOut)) { -it } +
                                                        fadeOut(tween(slideFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                                            } else {
                                                (slideInHorizontally(tween(slideMs, easing = MetroEaseOut)) { -it } +
                                                    fadeIn(tween(slideFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                                    (slideOutHorizontally(tween(slideMs, easing = MetroEaseOut)) { it } +
                                                        fadeOut(tween(slideFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                                            }
                                        } using SizeTransform(clip = true)
                                    },
                                    label = "panoramaNowPlayingLandscapeNextSlide",
                                    modifier = Modifier
                                        .weight(1f)
                                        .clipToBounds()
                                ) { displayedNext ->
                                    Text(
                                        text = "${displayedNext.title} · ${displayedNext.artist}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Spacer(Modifier.height(2.dp))
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(colors.surfaceElevated)
                        .clickable(enabled = allTracks.isNotEmpty(), onClick = onPlayAll)
                        .padding(18.dp),
                    contentAlignment = Alignment.BottomStart
                ) {
                    if (allTracks.isEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "no tracks scanned yet\npick a music folder or tap rescan",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackgroundMuted
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .background(colors.accent, androidx.compose.ui.graphics.RectangleShape)
                                    .metroTilt(onClick = onPickSafFolder)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "pick music folder",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.onAccent
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "tap to start playback\n${allTracks.size} tracks ready",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onBackgroundMuted
                        )
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 6.dp)
    ) {
        Text(
            text = "now playing",
            style = if (isCompactLandscape) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium,
            color = colors.onBackground
        )

        Spacer(Modifier.height(if (isCompactLandscape) 10.dp else 26.dp))

        if (current != null) {
            AnimatedContent(
                targetState = current,
                contentKey = { it.id },
                transitionSpec = {
                    if (!animationsActive || slideMs <= 0) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val dir = dirState[0]
                        if (dir < 0) {
                            (slideInHorizontally(tween(slideMs, easing = MetroEaseOut)) { it } +
                                fadeIn(tween(slideFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                (slideOutHorizontally(tween(slideMs, easing = MetroEaseOut)) { -it } +
                                    fadeOut(tween(slideFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                        } else {
                            (slideInHorizontally(tween(slideMs, easing = MetroEaseOut)) { -it } +
                                fadeIn(tween(slideFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                (slideOutHorizontally(tween(slideMs, easing = MetroEaseOut)) { it } +
                                    fadeOut(tween(slideFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                        }
                    } using SizeTransform(clip = true)
                },
                label = "panoramaNowPlayingTitleSlide",
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .metroTilt(onClick = onOpenNowPlaying)
            ) { displayedTrack ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = displayedTrack.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "By ${displayedTrack.artist}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onBackgroundMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Album Art + Right Action Column (Shuffle, Repeat, Favourite, Queue)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .then(
                            if (isCompactLandscape) {
                                Modifier.size(156.dp)
                            } else {
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                            }
                        )
                        .clipToBounds()
                        .metroTilt(onClick = onOpenNowPlaying)
                        .background(colors.surfaceElevated)
                ) {
                    AnimatedContent(
                        targetState = current,
                        contentKey = { it.id },
                        transitionSpec = {
                            if (!animationsActive || slideMs <= 0) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                val dir = dirState[0]
                                if (dir < 0) {
                                    (slideInHorizontally(tween(slideMs, easing = MetroEaseOut)) { it } +
                                        fadeIn(tween(slideFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                        (slideOutHorizontally(tween(slideMs, easing = MetroEaseOut)) { -it } +
                                            fadeOut(tween(slideFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                                } else {
                                    (slideInHorizontally(tween(slideMs, easing = MetroEaseOut)) { -it } +
                                        fadeIn(tween(slideFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                        (slideOutHorizontally(tween(slideMs, easing = MetroEaseOut)) { it } +
                                            fadeOut(tween(slideFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                                }
                            } using SizeTransform(clip = true)
                        },
                        label = "panoramaNowPlayingArtSlide",
                        modifier = Modifier.fillMaxSize()
                    ) { displayedTrack ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.surfaceElevated)
                        ) {
                            if (displayedTrack.albumArtUri != null) {
                                val heroReq = remember(displayedTrack.albumArtUri, context) {
                                    ImageRequest.Builder(context)
                                        .data(displayedTrack.albumArtUri)
                                        .size(640)
                                        .crossfade(false)
                                        .build()
                                }
                                AsyncImage(
                                    model = heroReq,
                                    contentDescription = displayedTrack.album,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Album,
                                    contentDescription = null,
                                    tint = colors.onBackgroundMuted,
                                    modifier = Modifier.size(64.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(44.dp)
                        .fillMaxHeight()
                ) {
                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (playback.shuffleEnabled) colors.accent else colors.onBackground,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(onClick = onCycleRepeat, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) {
                                Icons.Default.RepeatOne
                            } else {
                                Icons.Default.Repeat
                            },
                            contentDescription = "Repeat",
                            tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) colors.accent else colors.onBackground,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = { onToggleFavourite(current) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (current.isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favourite",
                            tint = if (current.isFavourite) colors.accent else colors.onBackground,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onOpenQueue, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                            contentDescription = "Queue",
                            tint = colors.onBackground,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Tap-only Progress Bar & Timestamps aligned under Album Art
            val positionMs by positionMsFlow.collectAsState()
            val durationMs = playback.durationMs.coerceAtLeast(0L)
            val progress = if (durationMs > 0L) {
                (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f

            val currentOnSeek by rememberUpdatedState(onSeek)
            if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, end = 56.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .pointerInput(durationMs) {
                                detectTapGestures { offset ->
                                    if (durationMs > 0L) {
                                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        currentOnSeek((frac * durationMs).toLong())
                                    }
                                }
                            }
                    ) {
                        val trackStroke = 2.dp.toPx()
                        val thumbRadius = 8.dp.toPx()
                        val thumbStroke = 2.dp.toPx()
                        val usableWidth = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
                        val centerY = size.height / 2f
                        val thumbX = thumbRadius + usableWidth * progress

                        drawLine(
                            color = colors.onBackground.copy(alpha = 0.22f),
                            start = Offset(thumbRadius, centerY),
                            end = Offset(size.width - thumbRadius, centerY),
                            strokeWidth = trackStroke
                        )
                        drawLine(
                            color = colors.onBackground,
                            start = Offset(thumbRadius, centerY),
                            end = Offset(thumbX, centerY),
                            strokeWidth = trackStroke
                        )
                        drawCircle(
                            color = colors.background,
                            radius = thumbRadius,
                            center = Offset(thumbX, centerY)
                        )
                        drawCircle(
                            color = colors.onBackground,
                            radius = thumbRadius,
                            center = Offset(thumbX, centerY),
                            style = Stroke(width = thumbStroke)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = formatHomeDuration(positionMs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                        Text(
                            text = formatHomeDuration(durationMs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, end = 56.dp)
                ) {
                    BoxWithConstraints(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .pointerInput(durationMs) {
                                detectTapGestures { offset ->
                                    if (durationMs > 0L) {
                                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        currentOnSeek((frac * durationMs).toLong())
                                    }
                                }
                            }
                    ) {
                        val density = LocalDensity.current
                        val trackWidthPx = with(density) { maxWidth.toPx() }
                        val thumbWidthPx = with(density) { 4.dp.toPx() }
                        val thumbX = ((trackWidthPx - thumbWidthPx) * progress).toInt()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(colors.onBackgroundMuted.copy(alpha = 0.35f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .fillMaxHeight()
                                    .background(colors.accent)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(thumbX, 0) }
                                .width(4.dp)
                                .height(10.dp)
                                .background(colors.onBackground)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = formatHomeDuration(positionMs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                        Text(
                            text = formatHomeDuration(durationMs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            if (nextTrack != null) {
                Text(
                    text = "Next:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackgroundMuted
                )
                Spacer(Modifier.height(2.dp))
                AnimatedContent(
                    targetState = nextTrack,
                    contentKey = { it.id },
                    transitionSpec = {
                        if (!animationsActive || slideMs <= 0) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            val dir = dirState[0]
                            if (dir < 0) {
                                (slideInHorizontally(tween(slideMs, easing = MetroEaseOut)) { it } +
                                    fadeIn(tween(slideFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                    (slideOutHorizontally(tween(slideMs, easing = MetroEaseOut)) { -it } +
                                        fadeOut(tween(slideFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                            } else {
                                (slideInHorizontally(tween(slideMs, easing = MetroEaseOut)) { -it } +
                                    fadeIn(tween(slideFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                    (slideOutHorizontally(tween(slideMs, easing = MetroEaseOut)) { it } +
                                        fadeOut(tween(slideFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                            }
                        } using SizeTransform(clip = true)
                    },
                    label = "panoramaNowPlayingNextTrackSlide",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds()
                ) { displayedNext ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = displayedNext.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = displayedNext.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackgroundMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            } else {
                Spacer(Modifier.height(6.dp))
            }

            // Left-aligned Transport Controls right below Next:
            if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.Start),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .metroTilt(onClick = onPreviousWithDir)
                    ) {
                        Icon(
                            imageVector = MetroIcons.Wp10Previous,
                            contentDescription = "Previous",
                            tint = colors.onBackground,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .metroTilt(onClick = onTogglePlayPause)
                    ) {
                        Icon(
                            imageVector = if (playback.isPlaying) MetroIcons.Wp10Pause else MetroIcons.Wp10Play,
                            contentDescription = if (playback.isPlaying) "Pause" else "Play",
                            tint = colors.onBackground,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .metroTilt(onClick = onNextWithDir)
                    ) {
                        Icon(
                            imageVector = MetroIcons.Wp10Next,
                            contentDescription = "Next",
                            tint = colors.onBackground,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.Start),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .border(2.dp, colors.onBackground, CircleShape)
                            .metroTilt(onClick = onPreviousWithDir)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = colors.onBackground,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(50.dp)
                            .border(2.dp, colors.onBackground, CircleShape)
                            .metroTilt(onClick = onTogglePlayPause)
                    ) {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playback.isPlaying) "Pause" else "Play",
                            tint = colors.onBackground,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .border(2.dp, colors.onBackground, CircleShape)
                            .metroTilt(onClick = onNextWithDir)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = colors.onBackground,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(colors.surfaceElevated)
                    .clickable(enabled = allTracks.isNotEmpty(), onClick = onPlayAll)
                    .padding(18.dp),
                contentAlignment = Alignment.BottomStart
            ) {
                if (allTracks.isEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "no tracks scanned yet\npick a music folder or tap rescan",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onBackgroundMuted
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .background(colors.accent, androidx.compose.ui.graphics.RectangleShape)
                                .metroTilt(onClick = onPickSafFolder)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "pick music folder",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.onAccent
                            )
                        }
                    }
                } else {
                    Text(
                        text = "tap to start playback\n${allTracks.size} tracks ready",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onBackgroundMuted
                    )
                }
            }
        }
    }
}

private fun formatHomeDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

@Composable
private fun PanoramaCollectionPane(
    animationsEnabled: Boolean,
    hiddenCollectionItems: Set<String> = emptySet(),
    onOpenHistory: () -> Unit,
    onOpenMostPlayed: () -> Unit,
    onOpenFavourites: () -> Unit,
    onOpenLibraryTab: (Int) -> Unit
) {
    val colors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    val items = remember(hiddenCollectionItems) {
        buildList {
            if (com.melody.app.ui.metro.HomeCollectionOptionalItem.RECENTLY_PLAYED.key !in hiddenCollectionItems) {
                add("recently played" to -2)
            }
            if (com.melody.app.ui.metro.HomeCollectionOptionalItem.MOST_PLAYED.key !in hiddenCollectionItems) {
                add("most played" to -3)
            }
            if (com.melody.app.ui.metro.HomeCollectionOptionalItem.FAVORITES.key !in hiddenCollectionItems) {
                add("favorites" to 0)
            }
            add("albums" to 1)
            add("artists" to 2)
            add("tracks" to 3)
            add("genres" to 4)
            add("playlists" to 5)
            if (com.melody.app.ui.metro.HomeCollectionOptionalItem.FOLDERS.key !in hiddenCollectionItems) {
                add("folders" to 6)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = if (isCompactLandscape) 4.dp else 8.dp)
    ) {
        if (!isCompactLandscape) {
            Text(
                text = "collections",
                style = MaterialTheme.typography.displayMedium,
                color = colors.onBackground,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = if (isCompactLandscape) 68.dp else 88.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 4.dp else 8.dp)
        ) {
            itemsIndexed(
                items = items,
                key = { _, item -> item.first },
                contentType = { _, _ -> "collection_item" }
            ) { idx, (label, tabIndex) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.onBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .metroListEntrance(idx, animationsEnabled)
                        .metroTilt {
                            when (tabIndex) {
                                -2 -> onOpenHistory()
                                -3 -> onOpenMostPlayed()
                                -1 -> onOpenFavourites()
                                else -> onOpenLibraryTab(tabIndex)
                            }
                        }
                        .padding(vertical = if (isCompactLandscape) 8.dp else 12.dp)
                )
            }
        }
    }
}

@Composable
private fun PanoramaRecentPane(
    recentTracks: List<TrackEntity>,
    animationsEnabled: Boolean,
    featherEnabled: Boolean,
    onPlayTrack: (Int) -> Unit
) {
    val colors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    if (isCompactLandscape) {
        val recent = remember(recentTracks) { recentTracks.take(20) }
        LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 72.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            gridItemsIndexed(
                items = recent,
                key = { _, t -> t.id },
                contentType = { _, _ -> "recent_tile" }
            ) { idx, track ->
                MetroRecentLiveTile(
                    track = track,
                    animationsEnabled = animationsEnabled,
                    onClick = { onPlayTrack(idx) },
                    modifier = Modifier.metroListEntrance(idx, featherEnabled)
                )
            }
        }
        return
    }

    val recent = remember(recentTracks) { recentTracks.take(16) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = "recently added",
            style = MaterialTheme.typography.displayMedium,
            color = colors.onBackground,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 84.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            gridItemsIndexed(
                items = recent,
                key = { _, t -> t.id },
                contentType = { _, _ -> "recent_tile" }
            ) { idx, track ->
                MetroRecentLiveTile(
                    track = track,
                    animationsEnabled = animationsEnabled,
                    onClick = { onPlayTrack(idx) },
                    modifier = Modifier.metroListEntrance(idx, featherEnabled)
                )
            }
        }
    }
}

@Composable
private fun MetroRecentLiveTile(
    track: TrackEntity,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val activeAnimations = animationsEnabled && LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val context = LocalContext.current
    val tileAccent by produceState(initialValue = colors.accent, key1 = track.albumArtUri) {
        val extracted = track.albumArtUri?.let { extractAlbumAccentColor(context, it) }
        value = (extracted ?: colors.accent).forMetroTileFace()
    }
    val slideProgress = remember(track.id, track.albumArtUri) { Animatable(0f) }

    LaunchedEffect(track.id, track.albumArtUri, activeAnimations) {
        if (!activeAnimations || track.albumArtUri == null) {
            slideProgress.snapTo(0f)
            return@LaunchedEffect
        }
        val rng = Random(System.nanoTime() xor track.id)
        slideProgress.snapTo(0f)
        delay(rng.nextLong(com.melody.app.ui.metro.LIVE_TILE_INITIAL_DELAY_MIN_MS, com.melody.app.ui.metro.LIVE_TILE_INITIAL_DELAY_MAX_MS))
        while (true) {
            val peekDurationMs = motionConfig.scaleDuration(com.melody.app.ui.metro.LIVE_TILE_SLIDE_MS)
            if (peekDurationMs > 0) {
                slideProgress.animateTo(
                    targetValue = 0.38f,
                    animationSpec = tween(durationMillis = peekDurationMs, easing = MetroTurnstileEaseOut)
                )
            } else {
                slideProgress.snapTo(0.38f)
            }
            delay(rng.nextLong(com.melody.app.ui.metro.LIVE_TILE_PEEK_HOLD_MIN_MS, com.melody.app.ui.metro.LIVE_TILE_PEEK_HOLD_MAX_MS))

            val resetDurationMs = motionConfig.scaleDuration(com.melody.app.ui.metro.LIVE_TILE_SLIDE_MS)
            if (resetDurationMs > 0) {
                slideProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = resetDurationMs, easing = MetroTurnstileEaseOut)
                )
            } else {
                slideProgress.snapTo(0f)
            }
            delay(rng.nextLong(com.melody.app.ui.metro.LIVE_TILE_REST_HOLD_MIN_MS, com.melody.app.ui.metro.LIVE_TILE_REST_HOLD_MAX_MS))
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .metroTilt(enabled = activeAnimations, onClick = onClick)
            .clipToBounds()
            .background(tileAccent)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .graphicsLayer {
                    alpha = if (track.albumArtUri == null) 1f else (slideProgress.value / 0.25f).coerceIn(0f, 1f)
                }
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onAccent.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (track.albumArtUri != null) {
            val artReq = remember(track.albumArtUri, context) {
                ImageRequest.Builder(context).data(track.albumArtUri).size(360).crossfade(false).build()
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = -slideProgress.value * size.height
                    }
                    .background(colors.surfaceElevated)
            ) {
                AsyncImage(
                    model = artReq,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun PanoramaPlaylistsPane(
    playlists: List<PlaylistEntity>,
    hasFavourites: Boolean,
    animationsEnabled: Boolean,
    onOpenFavourites: () -> Unit,
    onOpenMostPlayed: () -> Unit,
    onOpenPlaylistsTab: () -> Unit,
    onOpenPlaylist: (Long) -> Unit
) {
    val colors = LocalMetroColors.current
    val isCompactLandscape = rememberIsCompactLandscape()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 36.dp, end = 0.dp, top = if (isCompactLandscape) 4.dp else 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "playlists_header", contentType = "header") {
            Text(
                text = "playlists",
                style = if (isCompactLandscape) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium,
                color = colors.onBackground,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }

        item(key = "playlists_quick_actions", contentType = "quick_actions") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
            ) {
                MetroButton(
                    text = "FAVOURITES",
                    icon = Icons.Default.Favorite,
                    accent = hasFavourites,
                    uppercase = true,
                    onClick = onOpenFavourites,
                    modifier = Modifier.weight(1f).height(56.dp)
                )
                MetroButton(
                    text = "MOST PLAYED",
                    icon = Icons.Default.BarChart,
                    uppercase = true,
                    onClick = onOpenMostPlayed,
                    modifier = Modifier.weight(1f).height(56.dp)
                )
            }
        }

        if (playlists.isEmpty()) {
            item(key = "playlists_empty", contentType = "empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .metroTilt(onClick = onOpenPlaylistsTab)
                        .background(colors.surfaceElevated)
                        .padding(16.dp),
                    contentAlignment = Alignment.BottomStart
                ) {
                    Text(
                        text = "no playlists yet\ntap to open playlists in library",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onBackgroundMuted
                    )
                }
            }
        } else {
            itemsIndexed(
                items = playlists,
                key = { _, playlist -> playlist.id },
                contentType = { _, _ -> "playlist_row" }
            ) { idx, playlist ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .metroTilt { onOpenPlaylist(playlist.id) }
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.QueueMusic,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun HomeInstantSearchOverlay(
    allTracks: List<TrackEntity>,
    onPlayTrack: (List<TrackEntity>, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val dragOffsetY = remember { Animatable(0f) }
    var isDismissing by remember { mutableStateOf(false) }
    val overlayHeightPx = remember { IntArray(1) }
    val dismissThresholdPx = with(density) { 108.dp.toPx() }
    val flingVelocityThresholdPx = with(density) { 750.dp.toPx() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val results = remember(allTracks, query) {
        val q = query.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            allTracks.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
        }
    }

    fun isAtTop(): Boolean =
        results.isEmpty() ||
            (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0)

    fun dismissAnimated() {
        if (isDismissing) return
        isDismissing = true
        keyboardController?.hide()
        scope.launch {
            try {
                if (animationsActive) {
                    val targetY = overlayHeightPx[0].takeIf { it > 0 }?.toFloat()
                        ?: with(density) { 420.dp.toPx() }
                    dragOffsetY.animateTo(
                        targetValue = targetY,
                        animationSpec = tween(durationMillis = 180, easing = MetroEaseIn)
                    )
                }
            } finally {
                withContext(NonCancellable) {
                    onDismiss()
                }
            }
        }
    }

    fun springBack() {
        if (isDismissing) return
        scope.launch {
            if (animationsActive) {
                dragOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            } else {
                dragOffsetY.snapTo(0f)
            }
        }
    }

    val pullToDismissConnection = remember(results.size, animationsActive) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isDismissing) return available
                if (source == NestedScrollSource.UserInput && dragOffsetY.value > 0f && available.y < 0f) {
                    val next = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                    val consumedY = next - dragOffsetY.value
                    scope.launch { dragOffsetY.snapTo(next) }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (isDismissing) return available
                if (source == NestedScrollSource.UserInput && available.y > 0f && isAtTop()) {
                    val next = (dragOffsetY.value + available.y).coerceAtLeast(0f)
                    scope.launch { dragOffsetY.snapTo(next) }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetY.value > 0f) {
                    if (dragOffsetY.value >= dismissThresholdPx || available.y >= flingVelocityThresholdPx) {
                        dismissAnimated()
                    } else {
                        springBack()
                    }
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (dragOffsetY.value > 0f && !isDismissing) {
                    if (dragOffsetY.value >= dismissThresholdPx || available.y >= flingVelocityThresholdPx) {
                        dismissAnimated()
                    } else {
                        springBack()
                    }
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { overlayHeightPx[0] = it.height }
            .graphicsLayer {
                val y = dragOffsetY.value
                translationY = y
                val fadeDenom = (size.height.coerceAtLeast(1f) * 0.65f)
                val fadeFraction = (y / fadeDenom).coerceIn(0f, 1f)
                alpha = (1f - fadeFraction * 0.55f).coerceIn(0f, 1f)
            }
            .background(colors.background)
            .background(colors.ambientGradient)
            .nestedScroll(pullToDismissConnection)
            .pointerInput(animationsActive) {
                var lastDragDeltaY = 0f
                detectVerticalDragGestures(
                    onDragStart = { lastDragDeltaY = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        if (isDismissing) return@detectVerticalDragGestures
                        if (dragAmount > 0f || dragOffsetY.value > 0f) {
                            change.consume()
                            lastDragDeltaY = dragAmount
                            val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                            scope.launch { dragOffsetY.snapTo(next) }
                        }
                    },
                    onDragEnd = {
                        if (dragOffsetY.value > 0f && !isDismissing) {
                            if (dragOffsetY.value >= dismissThresholdPx || lastDragDeltaY > 18f) {
                                dismissAnimated()
                            } else {
                                springBack()
                            }
                        }
                    },
                    onDragCancel = {
                        if (dragOffsetY.value > 0f && !isDismissing) {
                            springBack()
                        }
                    }
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(
                text = "search",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onBackground,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    keyboardController?.hide()
                    onDismiss()
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close search",
                    tint = colors.onBackground
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .border(1.5.dp, colors.accent)
                .background(colors.surface)
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = colors.onBackgroundMuted,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = "search tracks, artists, albums",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onBackgroundMuted
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }
            if (query.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear",
                    tint = colors.onBackgroundMuted,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { query = "" }
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                query.isBlank() -> {
                    Text(
                        text = "type to search tracks...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onBackgroundMuted,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                results.isEmpty() -> {
                    Text(
                        text = "no matching tracks",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onBackgroundMuted,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = results,
                            key = { _, track -> track.id },
                            contentType = { _, _ -> "search_track" }
                        ) { idx, track ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .metroTilt(
                                        onClick = {
                                            keyboardController?.hide()
                                            onPlayTrack(results, idx)
                                            onDismiss()
                                        }
                                    )
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${track.artist} · ${track.album}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onBackgroundMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (track.isHiRes) {
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(colors.accent)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "HI-RES",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.onAccent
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
