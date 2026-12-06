package com.melody.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.BarChart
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.melody.app.data.db.AlbumSummary
import com.melody.app.data.db.PlaylistEntity
import com.melody.app.data.db.TrackEntity
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.MetroAnimationType
import com.melody.app.ui.metro.MetroAppBar
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroMiniPlayer
import com.melody.app.ui.metro.MetroPanoramaScaffold
import com.melody.app.ui.metro.MetroWp8PanoramaEaseOut
import com.melody.app.ui.metro.WP8_ENTRANCE_BAR_DELAY_MS
import com.melody.app.ui.metro.WP8_ENTRANCE_BAR_MS
import com.melody.app.ui.metro.WP8_ENTRANCE_GLIDE_MS
import com.melody.app.ui.metro.WP8_ENTRANCE_SCALE_ALPHA_MS
import com.melody.app.ui.metro.metroListEntrance
import com.melody.app.ui.metro.metroSwivelEntrance
import com.melody.app.ui.metro.metroTilt
import com.melody.app.ui.metro.wrapPanoramaPageIndex
import com.melody.app.ui.viewmodel.PlaybackUiState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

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
    sleepTimerRemainingSec: Int = 0,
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
    onSetSleepTimer: (Int) -> Unit = {},
    initialPage: Int = 0,
    onPageChanged: (Int) -> Unit = {},
    uiReady: Boolean = true,
    launchTrigger: Int = 0,
    playLaunchEntrance: Boolean = false,
    onLaunchEntranceConsumed: () -> Unit = {},
    onEntranceComplete: () -> Unit = {}
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val effectiveAnimationsEnabled = animationsEnabled && motionConfig.enabled
    val featherEnabled = effectiveAnimationsEnabled &&
        motionConfig.animationType != MetroAnimationType.TURNSTILE_WHOLE_PAGE
    val initialLogicalPage = initialPage.coerceIn(0, HOME_PANORAMA_PAGE_COUNT - 1)
    val pagerState = rememberPagerState(
        initialPage = HOME_PANORAMA_START_CYCLE * HOME_PANORAMA_PAGE_COUNT + initialLogicalPage,
        pageCount = { HOME_PANORAMA_VIRTUAL_PAGE_COUNT }
    )
    val currentLogicalPage = wrapPanoramaPageIndex(pagerState.currentPage, HOME_PANORAMA_PAGE_COUNT)
    LaunchedEffect(initialPage) {
        val targetLogical = initialPage.coerceIn(0, HOME_PANORAMA_PAGE_COUNT - 1)
        val currentLogical = wrapPanoramaPageIndex(pagerState.currentPage, HOME_PANORAMA_PAGE_COUNT)
        if (currentLogical != targetLogical) {
            val rawDelta = targetLogical - currentLogical
            val shortestDelta = when {
                rawDelta > HOME_PANORAMA_PAGE_COUNT / 2 -> rawDelta - HOME_PANORAMA_PAGE_COUNT
                rawDelta < -(HOME_PANORAMA_PAGE_COUNT / 2) -> rawDelta + HOME_PANORAMA_PAGE_COUNT
                else -> rawDelta
            }
            pagerState.scrollToPage(
                (pagerState.currentPage + shortestDelta).coerceIn(0, HOME_PANORAMA_VIRTUAL_PAGE_COUNT - 1)
            )
        }
    }
    LaunchedEffect(currentLogicalPage) {
        onPageChanged(currentLogicalPage)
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
    }

    LaunchedEffect(effectiveAnimationsEnabled) {
        if (!effectiveAnimationsEnabled) {
            entranceScaleAlpha.snapTo(1f)
            entranceGlide.snapTo(1f)
            entranceBottomBar.snapTo(1f)
        }
    }

    val hasTrack = playback.currentTrack != null
    var appBarExpanded by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }

    val primaryActions = remember(allTracks, onOpenSearch, onOpenQueue, onOpenEqualizer) {
        listOf(
            MetroAppBarAction(
                icon = Icons.Default.Search,
                label = "search",
                onClick = onOpenSearch
            ),
            MetroAppBarAction(
                icon = Icons.Default.Shuffle,
                label = "shuffle",
                onClick = {
                    if (allTracks.isNotEmpty()) onPlayTracks(allTracks.shuffled(), 0)
                }
            ),
            MetroAppBarAction(
                icon = Icons.Default.QueueMusic,
                label = "queue",
                onClick = onOpenQueue
            ),
            MetroAppBarAction(
                icon = Icons.Default.Equalizer,
                label = "dsp",
                onClick = onOpenEqualizer
            )
        )
    }
    val secondaryActions = remember(onRescan, onOpenSettings) {
        listOf(
            MetroAppBarAction(
                icon = Icons.Default.Timer,
                label = "sleep timer",
                onClick = { showSleepTimerDialog = true }
            ),
            MetroAppBarAction(Icons.Default.Refresh, "rescan library", onRescan),
            MetroAppBarAction(Icons.Default.Settings, "settings", onOpenSettings)
        )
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
                            visible = hasTrack && currentLogicalPage != 0 && !appBarExpanded,
                            playback = playback,
                            positionMsFlow = positionMsFlow,
                            onOpenNowPlaying = onOpenNowPlaying,
                            onTogglePlayPause = onTogglePlayPause,
                            onPrevious = onPrevious,
                            onNext = onNext
                        )

                        MetroAppBar(
                            primaryActions = primaryActions,
                            secondaryActions = secondaryActions,
                            onExpandedChange = { appBarExpanded = it }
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
                    onOpenNowPlaying = onOpenNowPlaying,
                    onOpenQueue = onOpenQueue,
                    onPlayAll = { onPlayTracks(allTracks, 0) },
                    onTogglePlayPause = onTogglePlayPause,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onSeek = onSeek,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onToggleFavourite = onToggleFavourite
                )
                // Pane 1: Collection List Hub (WP8.1 Music style)
                1 -> PanoramaCollectionPane(
                    animationsEnabled = featherEnabled,
                    onOpenFavourites = onOpenFavourites,
                    onOpenLibraryTab = onOpenLibraryTab
                )
                // Pane 2: Recently Added / History
                2 -> PanoramaRecentPane(
                    recentTracks = recentlyAdded,
                    animationsEnabled = featherEnabled,
                    onPlayTrack = { idx -> onPlayTracks(recentlyAdded, idx) }
                )
            }
        }

        if (showSleepTimerDialog) {
            val options = remember { listOf(0, 15, 30, 45, 60, 90) }
            Dialog(
                onDismissRequest = { showSleepTimerDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .metroSwivelEntrance(enabled = effectiveAnimationsEnabled)
                        .border(2.dp, colors.accent)
                        .background(colors.background)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "sleep timer",
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.onBackground
                    )
                    if (sleepTimerRemainingSec > 0) {
                        val mins = sleepTimerRemainingSec / 60
                        val secs = sleepTimerRemainingSec % 60
                        Text(
                            text = String.format("remaining: %d:%02d", mins, secs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.accent
                        )
                    }
                    options.forEach { mins ->
                        val label = if (mins == 0) "off" else "$mins minutes"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceElevated)
                                .clickable {
                                    onSetSleepTimer(mins)
                                    showSleepTimerDialog = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackground
                            )
                        }
                    }
                    MetroButton(
                        text = "close",
                        onClick = { showSleepTimerDialog = false },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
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
    onOpenNowPlaying: () -> Unit,
    onOpenQueue: () -> Unit,
    onPlayAll: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavourite: (TrackEntity) -> Unit
) {
    val colors = LocalMetroColors.current
    val context = LocalContext.current
    val current = playback.currentTrack
    val nextTrack = remember(playback.queue, playback.currentIndex) {
        if (playback.currentIndex >= 0) playback.queue.getOrNull(playback.currentIndex + 1) else null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 6.dp)
    ) {
        Text(
            text = "now playing",
            style = MaterialTheme.typography.displayMedium,
            color = colors.onBackground
        )

        Spacer(Modifier.height(26.dp))

        if (current != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .metroTilt(onClick = onOpenNowPlaying)
            ) {
                Text(
                    text = current.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "By ${current.artist}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackgroundMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
                        .weight(1f)
                        .aspectRatio(1f)
                        .metroTilt(onClick = onOpenNowPlaying)
                        .background(colors.surfaceElevated)
                ) {
                    if (current.albumArtUri != null) {
                        val heroReq = remember(current.albumArtUri, context) {
                            ImageRequest.Builder(context)
                                .data(current.albumArtUri)
                                .size(640)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = heroReq,
                            contentDescription = current.album,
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
                                    onSeek((frac * durationMs).toLong())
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

            Spacer(Modifier.height(14.dp))

            if (nextTrack != null) {
                Text(
                    text = "Next:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackgroundMuted
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = nextTrack.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = nextTrack.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackgroundMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(18.dp))
            } else {
                Spacer(Modifier.height(6.dp))
            }

            // Left-aligned WP8 / Zune Circular Transport Controls right below Next:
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
                        .metroTilt(onClick = onPrevious)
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
                        .metroTilt(onClick = onNext)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next",
                        tint = colors.onBackground,
                        modifier = Modifier.size(24.dp)
                    )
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
                Text(
                    text = if (allTracks.isEmpty()) "no tracks scanned yet\ntap rescan in ... menu" else "tap to start playback\n${allTracks.size} tracks ready",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackgroundMuted
                )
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
    onOpenFavourites: () -> Unit,
    onOpenLibraryTab: (Int) -> Unit
) {
    val colors = LocalMetroColors.current
    val items = remember {
        listOf(
            "favorites" to -1,
            "albums" to 0,
            "artists" to 1,
            "tracks" to 2,
            "genres" to 3,
            "playlists" to 4,
            "folders" to 5
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                text = "collection",
                style = MaterialTheme.typography.displayMedium,
                color = colors.onBackground,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }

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
                        if (tabIndex < 0) onOpenFavourites() else onOpenLibraryTab(tabIndex)
                    }
                    .padding(vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun PanoramaRecentPane(
    recentTracks: List<TrackEntity>,
    animationsEnabled: Boolean,
    onPlayTrack: (Int) -> Unit
) {
    val colors = LocalMetroColors.current
    val context = LocalContext.current
    val recent = remember(recentTracks) { recentTracks.take(12) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = "recently added",
            style = MaterialTheme.typography.displayMedium,
            color = colors.onBackground,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(
                items = recent,
                key = { _, t -> t.id },
                contentType = { _, _ -> "recent_track" }
            ) { idx, track ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .metroListEntrance(idx, animationsEnabled)
                        .metroTilt { onPlayTrack(idx) }
                        .padding(vertical = 4.dp)
                ) {
                    val thumbReq = remember(track.albumArtUri, context) {
                        ImageRequest.Builder(context).data(track.albumArtUri).size(160).crossfade(false).build()
                    }
                    AsyncImage(
                        model = thumbReq,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .background(colors.surfaceElevated)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${track.artist} · ${track.format}",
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
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 36.dp, end = 0.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "playlists_header", contentType = "header") {
            Text(
                text = "playlists",
                style = MaterialTheme.typography.displayMedium,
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
