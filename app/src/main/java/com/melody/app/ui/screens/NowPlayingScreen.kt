package com.melody.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.melody.app.audio.ActiveOutputDevice
import com.melody.app.audio.DefaultSleepTimerOption
import com.melody.app.audio.DspConfig
import com.melody.app.data.db.TrackEntity
import com.melody.app.data.parser.LrcLine
import com.melody.app.data.parser.LrcParser
import com.melody.app.ui.metro.LocalMetroAnimationsEnabled
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.MetroAnimationType
import com.melody.app.ui.metro.MetroAppBar
import com.melody.app.ui.metro.MetroAppBarAction
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroIcons
import com.melody.app.ui.metro.MetroLyricsStaticStyle
import com.melody.app.ui.metro.MetroLyricsSyncedStyle
import com.melody.app.ui.metro.MetroSlider
import com.melody.app.ui.metro.MetroSleepTimerSheet
import com.melody.app.ui.metro.MetroTurnstileEaseOut
import com.melody.app.ui.metro.NowPlayingControlStyle
import com.melody.app.ui.metro.Wp10ButtonPlacement
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.viewmodel.PlaybackUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun NowPlayingScreen(
    playback: PlaybackUiState,
    positionMsFlow: StateFlow<Long> = remember { MutableStateFlow(playback.positionMs) },
    sleepTimerRemainingSecFlow: StateFlow<Int> = remember { MutableStateFlow(playback.sleepTimerRemainingSec) },
    outputDevice: ActiveOutputDevice,
    dspConfig: DspConfig,
    showAudioQualityBadge: Boolean = true,
    controlStyle: NowPlayingControlStyle = NowPlayingControlStyle.WINDOWS_PHONE_8_1,
    wp10ButtonPlacement: Wp10ButtonPlacement = Wp10ButtonPlacement.MIDDLE,
    artworkGesturesEnabled: Boolean = true,
    showRemainingTime: Boolean = false,
    showUpNextPreview: Boolean = true,
    defaultSleepTimerOption: DefaultSleepTimerOption = DefaultSleepTimerOption.MIN_30,
    fadeOutOnSleepTimer: Boolean = true,
    sleepTimerFinishCurrentSong: Boolean = false,
    onToggleFadeOutOnSleepTimer: (Boolean) -> Unit = {},
    onToggleSleepTimerFinishCurrentSong: (Boolean) -> Unit = {},
    onStartSleepTimer: ((Int, Boolean) -> Unit)? = null,
    onCancelSleepTimer: (() -> Unit)? = null,
    onOpenSleepTimer: (() -> Unit)? = null,
    onBack: () -> Unit,
    onSwipeDownDismiss: (() -> Unit)? = null,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavourite: (TrackEntity) -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenLyrics: () -> Unit = {},
    onImportLrc: () -> Unit = {},
    onSetSleepTimer: (Int) -> Unit,
    onSelectQueueIndex: ((Int) -> Unit)? = null
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val context = LocalContext.current
    val track = playback.currentTrack
    val queue = playback.queue
    val pageCount = queue.size.coerceAtLeast(1)
    val safeIndex = if (queue.isNotEmpty()) playback.currentIndex.coerceIn(0, queue.lastIndex) else 0
    val nextTrack = remember(queue, safeIndex, playback.repeatMode) {
        when {
            queue.size <= 1 -> null
            safeIndex + 1 < queue.size -> queue[safeIndex + 1]
            playback.repeatMode == Player.REPEAT_MODE_ALL -> queue.firstOrNull()
            else -> null
        }
    }
    val pagerState = rememberPagerState(initialPage = safeIndex, pageCount = { pageCount })

    var showLyrics by remember { mutableStateOf(false) }
    var isLyricsImmersive by remember { mutableStateOf(false) }
    var showMetadataDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    val dismissOffsetY = remember { Animatable(0f) }
    val dismissScope = rememberCoroutineScope()

    LaunchedEffect(showLyrics, playback.isPlaying, playback.lrcLines.isEmpty()) {
        if (!showLyrics || !playback.isPlaying || playback.lrcLines.isEmpty()) {
            isLyricsImmersive = false
        }
    }

    val lyricsAnimMs = if (animationsActive) motionConfig.scaleDuration(440, isPage = false) else 0
    val immersiveAnimMs = if (animationsActive) motionConfig.scaleDuration(400, isPage = false) else 0
    val fadeOnly = motionConfig.animationType == MetroAnimationType.FADE

    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnSwipeDownDismiss by rememberUpdatedState(onSwipeDownDismiss ?: onBack)
    val currentAnimationsActive by rememberUpdatedState(animationsActive)
    val currentSafeIndex by rememberUpdatedState(safeIndex)
    val currentQueueSize by rememberUpdatedState(queue.size)
    val currentOnSelectQueueIndex by rememberUpdatedState(onSelectQueueIndex)
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val currentShowLyrics by rememberUpdatedState(showLyrics)
    val currentOnSeek by rememberUpdatedState(onSeek)

    var lastSyncedQueueIndex by remember { mutableIntStateOf(safeIndex) }
    var lastSyncedTrackId by remember { mutableStateOf(track?.id) }
    var programmaticTargetPage by remember { mutableIntStateOf(-1) }
    var prevShowLyrics by remember { mutableStateOf(showLyrics) }

    LaunchedEffect(safeIndex, queue.size, track?.id, showLyrics) {
        val returningFromLyrics = prevShowLyrics && !showLyrics
        prevShowLyrics = showLyrics
        if (queue.isEmpty()) {
            lastSyncedQueueIndex = 0
            lastSyncedTrackId = null
            programmaticTargetPage = -1
            return@LaunchedEffect
        }
        val currentTrackId = track?.id
        if (showLyrics) {
            // HorizontalPager is detached while lyrics are visible; avoid syncing against a stale page.
            lastSyncedQueueIndex = safeIndex
            lastSyncedTrackId = currentTrackId
            programmaticTargetPage = -1
            return@LaunchedEffect
        }
        val sameTrackShifted = currentTrackId != null && currentTrackId == lastSyncedTrackId
        if (!pagerState.isScrollInProgress && pagerState.currentPage != safeIndex) {
            programmaticTargetPage = safeIndex
            try {
                val animMs = motionConfig.scaleDuration(360, isPage = false)
                if (!returningFromLyrics && !sameTrackShifted && animationsActive && animMs > 0) {
                    pagerState.animateScrollToPage(
                        page = safeIndex,
                        animationSpec = tween(durationMillis = animMs, easing = MetroTurnstileEaseOut)
                    )
                } else {
                    pagerState.scrollToPage(safeIndex)
                }
            } finally {
                lastSyncedQueueIndex = safeIndex
                lastSyncedTrackId = currentTrackId
                if (kotlin.coroutines.coroutineContext.isActive) {
                    programmaticTargetPage = -1
                }
            }
        } else {
            lastSyncedQueueIndex = safeIndex
            lastSyncedTrackId = currentTrackId
            programmaticTargetPage = -1
        }
    }

    LaunchedEffect(pagerState) {
        var userScrolledSinceSettle = false
        snapshotFlow { pagerState.settledPage to pagerState.isScrollInProgress }
            .collect { (settledPage, scrolling) ->
                if (currentShowLyrics) {
                    userScrolledSinceSettle = false
                    return@collect
                }
                if (scrolling) {
                    if (programmaticTargetPage == -1) {
                        userScrolledSinceSettle = true
                    }
                    return@collect
                }
                if (userScrolledSinceSettle && programmaticTargetPage == -1 && currentQueueSize > 0) {
                    userScrolledSinceSettle = false
                    val prevIdx = lastSyncedQueueIndex
                    if (settledPage != prevIdx && settledPage != currentSafeIndex) {
                        lastSyncedQueueIndex = settledPage
                        val selectCb = currentOnSelectQueueIndex
                        if (selectCb != null && settledPage in 0 until currentQueueSize) {
                            selectCb(settledPage)
                        } else if (settledPage > prevIdx) {
                            currentOnNext()
                        } else if (settledPage < prevIdx) {
                            currentOnPrevious()
                        }
                    }
                }
            }
    }

    val sleepSec by sleepTimerRemainingSecFlow.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .metroScreenBackground()
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    translationY = dismissOffsetY.value.coerceAtLeast(0f) * 0.45f
                }
                .pointerInput(Unit) {
                    var dragAccumY = 0f
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragAccumY = dismissOffsetY.value
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (currentShowLyrics) return@detectVerticalDragGestures
                            change.consume()
                            dragAccumY = (dragAccumY + dragAmount).coerceAtLeast(0f)
                            dismissScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                dismissOffsetY.snapTo(dragAccumY)
                            }
                        },
                        onDragEnd = {
                            if (currentShowLyrics) {
                                dragAccumY = 0f
                                return@detectVerticalDragGestures
                            }
                            if (dragAccumY > 120f) {
                                currentOnSwipeDownDismiss()
                            } else {
                                dismissScope.launch {
                                    if (currentAnimationsActive) {
                                        dismissOffsetY.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.78f,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                    } else {
                                        dismissOffsetY.snapTo(0f)
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            dismissScope.launch {
                                if (currentAnimationsActive) {
                                    dismissOffsetY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = 0.78f,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                } else {
                                    dismissOffsetY.snapTo(0f)
                                }
                            }
                        }
                    )
                }
                .padding(horizontal = 20.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isCompactLandscape = maxWidth > maxHeight && maxHeight < 520.dp
                if (isCompactLandscape) {
                    val landArtSize = (maxHeight - 16.dp).coerceIn(150.dp, (maxWidth * 0.42f).coerceAtLeast(150.dp))
                    val landLyricsLeftWidth = (maxWidth * 0.36f).coerceIn(160.dp, 240.dp)
                    val landLyricsArtSize = (maxHeight - 96.dp).coerceIn(96.dp, 172.dp)
                    AnimatedContent(
                        targetState = showLyrics,
                        transitionSpec = {
                            if (!animationsActive || lyricsAnimMs <= 0) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else if (fadeOnly) {
                                fadeIn(tween(lyricsAnimMs)) togetherWith fadeOut(tween((lyricsAnimMs * 0.75f).toInt()))
                            } else if (targetState) {
                                (slideInVertically(
                                    animationSpec = tween(lyricsAnimMs, easing = MetroTurnstileEaseOut)
                                ) { it / 10 } + fadeIn(tween(lyricsAnimMs, easing = MetroTurnstileEaseOut))) togetherWith
                                    (scaleOut(
                                        animationSpec = tween(lyricsAnimMs, easing = MetroTurnstileEaseOut),
                                        targetScale = 0.94f
                                    ) + fadeOut(tween((lyricsAnimMs * 0.85f).toInt(), easing = MetroTurnstileEaseOut)))
                            } else {
                                (scaleIn(
                                    animationSpec = tween(lyricsAnimMs, easing = MetroTurnstileEaseOut),
                                    initialScale = 0.94f
                                ) + fadeIn(tween(lyricsAnimMs, easing = MetroTurnstileEaseOut))) togetherWith
                                    (slideOutVertically(
                                        animationSpec = tween(lyricsAnimMs, easing = MetroTurnstileEaseOut)
                                    ) { it / 10 } + fadeOut(tween((lyricsAnimMs * 0.85f).toInt(), easing = MetroTurnstileEaseOut)))
                            }
                        },
                        label = "LandscapeLyricsTransition",
                        modifier = Modifier.fillMaxSize()
                    ) { lyricsVisible ->
                        if (lyricsVisible) {
                            // Dual-pane landscape lyrics: album art + title + artist on left, lyrics on right
                            val landArtReq = remember(track?.albumArtUri, context) {
                                ImageRequest.Builder(context)
                                    .data(track?.albumArtUri)
                                    .size(600)
                                    .crossfade(false)
                                    .build()
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                                    horizontalAlignment = Alignment.Start,
                                    modifier = Modifier
                                        .width(landLyricsLeftWidth)
                                        .fillMaxHeight()
                                ) {
                                    AsyncImage(
                                        model = landArtReq,
                                        contentDescription = track?.album,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(landLyricsArtSize)
                                            .background(colors.surfaceElevated)
                                            .let { mod ->
                                                if (artworkGesturesEnabled) {
                                                    mod.clickable { showLyrics = false }
                                                } else mod
                                            }
                                    )
                                    Text(
                                        text = track?.title ?: "No track selected",
                                        style = if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                                            MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                        } else {
                                            MaterialTheme.typography.titleMedium
                                        },
                                        color = colors.onBackground,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track?.artist ?: "",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onBackgroundMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    InlineLyricsView(
                                        lrcLines = playback.lrcLines,
                                        staticLyrics = playback.staticLyrics,
                                        positionMsFlow = positionMsFlow,
                                        isPlaying = playback.isPlaying,
                                        onSeek = onSeek,
                                        onImportLrc = onImportLrc
                                    )
                                }
                            }
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 4.dp)
                            ) {
                                // Left Column: Artwork HorizontalPager
                                Box(
                                    modifier = Modifier.size(landArtSize),
                                    contentAlignment = Alignment.Center
                                ) {
                                    HorizontalPager(
                                        state = pagerState,
                                        beyondViewportPageCount = 1,
                                        pageSpacing = 12.dp,
                                        userScrollEnabled = artworkGesturesEnabled && queue.size > 1,
                                        modifier = Modifier.fillMaxSize()
                                    ) { page ->
                                        val pageTrack = queue.getOrNull(page) ?: if (page == 0) track else null
                                        val artReq = remember(pageTrack?.albumArtUri, context) {
                                            ImageRequest.Builder(context)
                                                .data(pageTrack?.albumArtUri)
                                                .size(800)
                                                .crossfade(false)
                                                .build()
                                        }
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            AsyncImage(
                                                model = artReq,
                                                contentDescription = pageTrack?.album,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(landArtSize)
                                                    .background(colors.surfaceElevated)
                                                    .let { mod ->
                                                        if (artworkGesturesEnabled) {
                                                            mod.pointerInput(playback.durationMs) {
                                                                detectTapGestures(
                                                                    onTap = { showLyrics = true },
                                                                    onDoubleTap = { offset ->
                                                                        val delta = if (offset.x < size.width / 2f) -10_000L else 10_000L
                                                                        val target = (positionMsFlow.value + delta).coerceIn(0L, playback.durationMs.coerceAtLeast(0L))
                                                                        currentOnSeek(target)
                                                                    }
                                                                )
                                                            }
                                                        } else mod
                                                    }
                                            )
                                        }
                                    }
                                }

                                // Right Column: Kicker, error/badge, title/artist/fav, seek bar, transport controls
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    Text(
                                        text = "now playing",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onBackgroundMuted
                                    )

                                    if (playback.playbackError != null) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color(0xFFA20025))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "Playback error: ${playback.playbackError}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.onAccent,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    if (track != null && showAudioQualityBadge) {
                                        val driverLabel = when {
                                            outputDevice.isUsbDac && dspConfig.bitPerfectMode -> "USB DAC · TrueSource"
                                            outputDevice.isUsbDac -> "USB DAC · DSP"
                                            dspConfig.bitPerfectMode -> "DIRECT · TrueSource"
                                            else -> outputDevice.name.uppercase()
                                        }
                                        Box(
                                            modifier = Modifier
                                                .background(colors.surfaceElevated)
                                                .clickable(onClick = onOpenEqualizer)
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = "${track.format} · ${track.bitDepth}-bit / ${track.sampleRateHz / 1000f} kHz  →  $driverLabel",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.accent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track?.title ?: "No track selected",
                                                style = if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                                                    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                                                } else {
                                                    MaterialTheme.typography.titleLarge
                                                },
                                                color = colors.onBackground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = track?.let {
                                                    if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                                                        "${it.artist} • ${it.album}"
                                                    } else {
                                                        "${it.artist} — ${it.album}"
                                                    }
                                                } ?: "",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.onBackgroundMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (track != null) {
                                            IconButton(
                                                onClick = { onToggleFavourite(track) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (track.isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                    contentDescription = "Favourite",
                                                    tint = if (track.isFavourite) colors.accent else colors.onBackground
                                                )
                                            }
                                        }
                                    }

                                    if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                                        Wp10NowPlayingSeekBar(
                                            positionMsFlow = positionMsFlow,
                                            durationMs = playback.durationMs,
                                            sleepTimerRemainingSecFlow = sleepTimerRemainingSecFlow,
                                            showRemainingTime = showRemainingTime,
                                            onSeek = onSeek
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            if (wp10ButtonPlacement == Wp10ButtonPlacement.MIDDLE) {
                                                IconButton(onClick = onToggleShuffle, modifier = Modifier.size(38.dp)) {
                                                    Icon(
                                                        imageVector = Icons.Default.Shuffle,
                                                        contentDescription = "Shuffle",
                                                        tint = if (playback.shuffleEnabled) {
                                                            colors.accent
                                                        } else {
                                                            colors.onBackground.copy(alpha = 0.78f)
                                                        },
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                            IconButton(onClick = onPrevious, modifier = Modifier.size(38.dp)) {
                                                Icon(
                                                    imageVector = MetroIcons.Wp10Previous,
                                                    contentDescription = "Previous",
                                                    tint = colors.onBackground,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(40.dp)) {
                                                Icon(
                                                    imageVector = if (playback.isPlaying) MetroIcons.Wp10Pause else MetroIcons.Wp10Play,
                                                    contentDescription = "Play/Pause",
                                                    tint = colors.onBackground,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                            IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                                                Icon(
                                                    imageVector = MetroIcons.Wp10Next,
                                                    contentDescription = "Next",
                                                    tint = colors.onBackground,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            IconButton(onClick = onCycleRepeat, modifier = Modifier.size(38.dp)) {
                                                Icon(
                                                    imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) {
                                                        Icons.Default.RepeatOne
                                                    } else {
                                                        Icons.Default.Repeat
                                                    },
                                                    contentDescription = "Repeat",
                                                    tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) {
                                                        colors.accent
                                                    } else {
                                                        colors.onBackground.copy(alpha = 0.78f)
                                                    },
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            if (wp10ButtonPlacement == Wp10ButtonPlacement.ORIGINAL) {
                                                IconButton(onClick = onToggleShuffle, modifier = Modifier.size(38.dp)) {
                                                    Icon(
                                                        imageVector = Icons.Default.Shuffle,
                                                        contentDescription = "Shuffle",
                                                        tint = if (playback.shuffleEnabled) {
                                                            colors.accent
                                                        } else {
                                                            colors.onBackground.copy(alpha = 0.78f)
                                                        },
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        NowPlayingSeekBar(
                                            positionMsFlow = positionMsFlow,
                                            durationMs = playback.durationMs,
                                            sleepTimerRemainingSecFlow = sleepTimerRemainingSecFlow,
                                            showRemainingTime = showRemainingTime,
                                            onSeek = onSeek
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            IconButton(onClick = onToggleShuffle, modifier = Modifier.size(38.dp)) {
                                                Icon(
                                                    Icons.Default.Shuffle,
                                                    "Shuffle",
                                                    tint = if (playback.shuffleEnabled) colors.accent else colors.onBackgroundMuted
                                                )
                                            }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .border(1.5.dp, colors.onBackground, CircleShape)
                                                    .clickable(onClick = onPrevious)
                                            ) {
                                                Icon(Icons.Default.SkipPrevious, "Previous", tint = colors.onBackground, modifier = Modifier.size(22.dp))
                                            }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(50.dp)
                                                    .border(2.dp, colors.onBackground, CircleShape)
                                                    .clickable(onClick = onTogglePlayPause)
                                            ) {
                                                Icon(
                                                    imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                    contentDescription = "Play/Pause",
                                                    tint = colors.onBackground,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .border(1.5.dp, colors.onBackground, CircleShape)
                                                    .clickable(onClick = onNext)
                                            ) {
                                                Icon(Icons.Default.SkipNext, "Next", tint = colors.onBackground, modifier = Modifier.size(22.dp))
                                            }
                                            IconButton(onClick = onCycleRepeat, modifier = Modifier.size(38.dp)) {
                                                Icon(
                                                    imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                                    contentDescription = "Repeat",
                                                    tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) colors.accent else colors.onBackgroundMuted
                                                )
                                            }
                                        }
                                    }
                                    if (showUpNextPreview && nextTrack != null) {
                                        Text(
                                            text = "up next: ${nextTrack.title} — ${nextTrack.artist}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onBackgroundMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(onClick = onOpenQueue)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                val artworkSize = minOf(maxWidth, (maxHeight - 280.dp).coerceAtLeast(180.dp))
                val isImmersivePortrait = showLyrics && isLyricsImmersive && playback.isPlaying && playback.lrcLines.isNotEmpty()
                Column(modifier = Modifier.fillMaxSize()) {
                    // Top header: swaps smoothly between "now playing" and compact album art + title + artist + fav bar
                    AnimatedContent(
                        targetState = isImmersivePortrait,
                        transitionSpec = {
                            if (!animationsActive || immersiveAnimMs <= 0) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else if (fadeOnly) {
                                fadeIn(tween(immersiveAnimMs)) togetherWith fadeOut(tween((immersiveAnimMs * 0.75f).toInt()))
                            } else if (targetState) {
                                (slideInVertically(
                                    animationSpec = tween(immersiveAnimMs, easing = MetroTurnstileEaseOut)
                                ) { it / 2 } + fadeIn(tween(immersiveAnimMs))) togetherWith
                                    (slideOutVertically(
                                        animationSpec = tween(immersiveAnimMs, easing = MetroTurnstileEaseOut)
                                    ) { -it } + fadeOut(tween((immersiveAnimMs * 0.75f).toInt())))
                            } else {
                                (slideInVertically(
                                    animationSpec = tween(immersiveAnimMs, easing = MetroTurnstileEaseOut)
                                ) { -it } + fadeIn(tween(immersiveAnimMs))) togetherWith
                                    (slideOutVertically(
                                        animationSpec = tween(immersiveAnimMs, easing = MetroTurnstileEaseOut)
                                    ) { it / 2 } + fadeOut(tween((immersiveAnimMs * 0.75f).toInt())))
                            }
                        },
                        label = "PortraitHeaderTransition",
                        modifier = Modifier.fillMaxWidth()
                    ) { immersiveHeader ->
                        if (immersiveHeader) {
                            ImmersiveLyricsTopBar(
                                track = track,
                                controlStyle = controlStyle,
                                animationsActive = animationsActive,
                                dismissOffsetY = dismissOffsetY,
                                dismissScope = dismissScope,
                                onToggleFavourite = onToggleFavourite,
                                onSwipeDownDismiss = currentOnSwipeDownDismiss
                            )
                        } else {
                            // Simple left-aligned WP8.1 title header
                            Text(
                                text = "now playing",
                                style = MaterialTheme.typography.headlineLarge,
                                color = colors.onBackground,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }
                    }

                    // Artwork Carousel OR Synced LRC Lyrics (smooth Metro glide + fade)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = showLyrics,
                            transitionSpec = {
                                if (!animationsActive || lyricsAnimMs <= 0) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else if (fadeOnly) {
                                    fadeIn(tween(lyricsAnimMs)) togetherWith fadeOut(tween((lyricsAnimMs * 0.75f).toInt()))
                                } else if (targetState) {
                                    (slideInVertically(
                                        animationSpec = tween(lyricsAnimMs, easing = MetroTurnstileEaseOut)
                                    ) { it / 10 } + fadeIn(tween(lyricsAnimMs, easing = MetroTurnstileEaseOut))) togetherWith
                                        (scaleOut(
                                            animationSpec = tween(lyricsAnimMs, easing = MetroTurnstileEaseOut),
                                            targetScale = 0.94f
                                        ) + fadeOut(tween((lyricsAnimMs * 0.85f).toInt(), easing = MetroTurnstileEaseOut)))
                                } else {
                                    (scaleIn(
                                        animationSpec = tween(lyricsAnimMs, easing = MetroTurnstileEaseOut),
                                        initialScale = 0.94f
                                    ) + fadeIn(tween(lyricsAnimMs, easing = MetroTurnstileEaseOut))) togetherWith
                                        (slideOutVertically(
                                            animationSpec = tween(lyricsAnimMs, easing = MetroTurnstileEaseOut)
                                        ) { it / 10 } + fadeOut(tween((lyricsAnimMs * 0.85f).toInt(), easing = MetroTurnstileEaseOut)))
                                }
                            },
                            label = "PortraitLyricsTransition",
                            modifier = Modifier.fillMaxSize()
                        ) { lyricsVisible ->
                            if (lyricsVisible) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    InlineLyricsView(
                                        lrcLines = playback.lrcLines,
                                        staticLyrics = playback.staticLyrics,
                                        positionMsFlow = positionMsFlow,
                                        isPlaying = playback.isPlaying,
                                        onSeek = onSeek,
                                        onImportLrc = onImportLrc,
                                        onUserManualScroll = { isLyricsImmersive = false },
                                        onActiveLineAdvanced = {
                                            if (showLyrics && playback.isPlaying && playback.lrcLines.isNotEmpty()) {
                                                isLyricsImmersive = true
                                            }
                                        }
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(artworkSize),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        HorizontalPager(
                                            state = pagerState,
                                            beyondViewportPageCount = 1,
                                            pageSpacing = 12.dp,
                                            userScrollEnabled = artworkGesturesEnabled && queue.size > 1,
                                            modifier = Modifier.fillMaxSize()
                                        ) { page ->
                                            val pageTrack = queue.getOrNull(page) ?: if (page == 0) track else null
                                            val artReq = remember(pageTrack?.albumArtUri, context) {
                                                ImageRequest.Builder(context)
                                                    .data(pageTrack?.albumArtUri)
                                                    .size(800)
                                                    .crossfade(false)
                                                    .build()
                                            }
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                AsyncImage(
                                                    model = artReq,
                                                    contentDescription = pageTrack?.album,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(artworkSize)
                                                        .background(colors.surfaceElevated)
                                                        .let { mod ->
                                                            if (artworkGesturesEnabled) {
                                                                mod.pointerInput(playback.durationMs) {
                                                                    detectTapGestures(
                                                                        onTap = { showLyrics = true },
                                                                        onDoubleTap = { offset ->
                                                                            val delta = if (offset.x < size.width / 2f) -10_000L else 10_000L
                                                                            val target = (positionMsFlow.value + delta).coerceIn(0L, playback.durationMs.coerceAtLeast(0L))
                                                                            currentOnSeek(target)
                                                                        }
                                                                    )
                                                                }
                                                            } else mod
                                                        }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom controls: push down smoothly in portrait immersive lyrics mode
                    AnimatedVisibility(
                        visible = !isImmersivePortrait,
                        enter = if (!animationsActive || immersiveAnimMs <= 0) {
                            EnterTransition.None
                        } else if (fadeOnly) {
                            expandVertically(tween(immersiveAnimMs)) + fadeIn(tween(immersiveAnimMs))
                        } else {
                            expandVertically(
                                expandFrom = Alignment.Top,
                                animationSpec = tween(immersiveAnimMs, easing = MetroTurnstileEaseOut)
                            ) + slideInVertically(
                                animationSpec = tween(immersiveAnimMs, easing = MetroTurnstileEaseOut)
                            ) { it / 2 } + fadeIn(tween(immersiveAnimMs))
                        },
                        exit = if (!animationsActive || immersiveAnimMs <= 0) {
                            ExitTransition.None
                        } else if (fadeOnly) {
                            shrinkVertically(tween(immersiveAnimMs)) + fadeOut(tween((immersiveAnimMs * 0.75f).toInt()))
                        } else {
                            shrinkVertically(
                                shrinkTowards = Alignment.Top,
                                animationSpec = tween(immersiveAnimMs, easing = MetroTurnstileEaseOut)
                            ) + slideOutVertically(
                                animationSpec = tween(immersiveAnimMs, easing = MetroTurnstileEaseOut)
                            ) { it / 2 } + fadeOut(tween((immersiveAnimMs * 0.75f).toInt()))
                        }
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(Modifier.height(10.dp))

                            // Technical Audio Signal Path Badge (UAPP-inspired)
                            if (playback.playbackError != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFFA20025))
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "Playback error: ${playback.playbackError}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.onAccent
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                            if (track != null && showAudioQualityBadge) {
                                val driverLabel = when {
                                    outputDevice.isUsbDac && dspConfig.bitPerfectMode -> "USB DAC · TrueSource"
                                    outputDevice.isUsbDac -> "USB DAC · DSP"
                                    dspConfig.bitPerfectMode -> "DIRECT · TrueSource"
                                    else -> outputDevice.name.uppercase()
                                }
                                Box(
                                    modifier = Modifier
                                        .background(colors.surfaceElevated)
                                        .clickable(onClick = onOpenEqualizer)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${track.format} · ${track.bitDepth}-bit / ${track.sampleRateHz / 1000f} kHz  →  $driverLabel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.accent
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                            }

                            // Title, Artist & Favourite
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track?.title ?: "No track selected",
                                        style = if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                                            MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)
                                        } else {
                                            MaterialTheme.typography.headlineSmall
                                        },
                                        color = colors.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track?.let {
                                            if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                                                "${it.artist} • ${it.album}"
                                            } else {
                                                "${it.artist} — ${it.album}"
                                            }
                                        } ?: "",
                                        style = if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                                            MaterialTheme.typography.bodyMedium
                                        } else {
                                            MaterialTheme.typography.bodyLarge
                                        },
                                        color = colors.onBackgroundMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (track != null) {
                                    IconButton(onClick = { onToggleFavourite(track) }) {
                                        Icon(
                                            imageVector = if (track.isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            contentDescription = "Favourite",
                                            tint = if (track.isFavourite) colors.accent else colors.onBackground
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(6.dp))

                            if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                                Wp10NowPlayingSeekBar(
                                    positionMsFlow = positionMsFlow,
                                    durationMs = playback.durationMs,
                                    sleepTimerRemainingSecFlow = sleepTimerRemainingSecFlow,
                                    showRemainingTime = showRemainingTime,
                                    onSeek = onSeek
                                )

                                Spacer(Modifier.height(if (showLyrics) 8.dp else 10.dp))

                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (wp10ButtonPlacement == Wp10ButtonPlacement.MIDDLE) {
                                        IconButton(onClick = onToggleShuffle, modifier = Modifier.size(44.dp)) {
                                            Icon(
                                                imageVector = Icons.Default.Shuffle,
                                                contentDescription = "Shuffle",
                                                tint = if (playback.shuffleEnabled) {
                                                    colors.accent
                                                } else {
                                                    colors.onBackground.copy(alpha = 0.78f)
                                                },
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                    IconButton(onClick = onPrevious, modifier = Modifier.size(44.dp)) {
                                        Icon(
                                            imageVector = MetroIcons.Wp10Previous,
                                            contentDescription = "Previous",
                                            tint = colors.onBackground,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(44.dp)) {
                                        Icon(
                                            imageVector = if (playback.isPlaying) MetroIcons.Wp10Pause else MetroIcons.Wp10Play,
                                            contentDescription = "Play/Pause",
                                            tint = colors.onBackground,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    IconButton(onClick = onNext, modifier = Modifier.size(44.dp)) {
                                        Icon(
                                            imageVector = MetroIcons.Wp10Next,
                                            contentDescription = "Next",
                                            tint = colors.onBackground,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    IconButton(onClick = onCycleRepeat, modifier = Modifier.size(44.dp)) {
                                        Icon(
                                            imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) {
                                                Icons.Default.RepeatOne
                                            } else {
                                                Icons.Default.Repeat
                                            },
                                            contentDescription = "Repeat",
                                            tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) {
                                                colors.accent
                                            } else {
                                                colors.onBackground.copy(alpha = 0.78f)
                                            },
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    if (wp10ButtonPlacement == Wp10ButtonPlacement.ORIGINAL) {
                                        IconButton(onClick = onToggleShuffle, modifier = Modifier.size(44.dp)) {
                                            Icon(
                                                imageVector = Icons.Default.Shuffle,
                                                contentDescription = "Shuffle",
                                                tint = if (playback.shuffleEnabled) {
                                                    colors.accent
                                                } else {
                                                    colors.onBackground.copy(alpha = 0.78f)
                                                },
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                // Seekbar + Time (isolated leaf composable so 4Hz position ticks only recompose here)
                                NowPlayingSeekBar(
                                    positionMsFlow = positionMsFlow,
                                    durationMs = playback.durationMs,
                                    sleepTimerRemainingSecFlow = sleepTimerRemainingSecFlow,
                                    showRemainingTime = showRemainingTime,
                                    onSeek = onSeek
                                )

                                Spacer(Modifier.height(if (showLyrics) 8.dp else 10.dp))

                                // Transport controls (WP8.1 circular outline style matching reference video)
                                Row(
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    IconButton(onClick = onToggleShuffle) {
                                        Icon(Icons.Default.Shuffle, "Shuffle", tint = if (playback.shuffleEnabled) colors.accent else colors.onBackgroundMuted)
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .border(1.5.dp, colors.onBackground, CircleShape)
                                            .clickable(onClick = onPrevious)
                                    ) {
                                        Icon(Icons.Default.SkipPrevious, "Previous", tint = colors.onBackground, modifier = Modifier.size(26.dp))
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(60.dp)
                                            .border(2.dp, colors.onBackground, CircleShape)
                                            .clickable(onClick = onTogglePlayPause)
                                    ) {
                                        Icon(
                                            imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = "Play/Pause",
                                            tint = colors.onBackground,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .border(1.5.dp, colors.onBackground, CircleShape)
                                            .clickable(onClick = onNext)
                                    ) {
                                        Icon(Icons.Default.SkipNext, "Next", tint = colors.onBackground, modifier = Modifier.size(26.dp))
                                    }
                                    IconButton(onClick = onCycleRepeat) {
                                        Icon(
                                            imageVector = if (playback.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                            contentDescription = "Repeat",
                                            tint = if (playback.repeatMode != Player.REPEAT_MODE_OFF) colors.accent else colors.onBackgroundMuted
                                        )
                                    }
                                }
                            }

                            if (showUpNextPreview && nextTrack != null && !showLyrics) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "up next: ${nextTrack.title} — ${nextTrack.artist}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onBackgroundMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onOpenQueue)
                                )
                            }

                            Spacer(Modifier.height(14.dp))
                        }
                    }
                }
                }
            }
        }

        val primaryActions = remember(sleepSec, showLyrics, onOpenQueue) {
            listOf(
                MetroAppBarAction(
                    icon = MetroIcons.Lyrics,
                    label = "lyrics",
                    active = showLyrics,
                    onClick = {
                        if (showLyrics) {
                            showLyrics = false
                            isLyricsImmersive = false
                        } else {
                            showLyrics = true
                        }
                    }
                ),
                MetroAppBarAction(
                    icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                    label = "queue",
                    onClick = onOpenQueue
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Timer,
                    label = "sleep timer",
                    active = sleepSec > 0,
                    onClick = { if (onOpenSleepTimer != null) onOpenSleepTimer() else showSleepDialog = true }
                )
            )
        }
        val secondaryActions = remember(onOpenEqualizer) {
            listOf(
                MetroAppBarAction(
                    icon = MetroIcons.TrackInfo,
                    label = "track info",
                    onClick = { showMetadataDialog = true }
                ),
                MetroAppBarAction(
                    icon = Icons.Default.Equalizer,
                    label = "DSP + EQ",
                    onClick = onOpenEqualizer
                )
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
        } else {
            MetroAppBar(
                primaryActions = primaryActions,
                secondaryActions = secondaryActions
            )
        }
    }

    if (showMetadataDialog && track != null) {
        AlertDialog(
            onDismissRequest = { showMetadataDialog = false },
            shape = RectangleShape,
            title = { Text("track metadata") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text("Title: ${track.title}")
                    Text("Artist: ${track.artist}")
                    Text("Album: ${track.album}")
                    Text("Format: ${track.format} (${track.bitDepth}-bit / ${track.sampleRateHz} Hz)")
                    Text("Bitrate: ${track.bitrateKbps} kbps")
                    Text("Folder: ${track.folderPath}")
                    Text("ReplayGain: Track ${track.replayGainTrackDb} dB / Album ${track.replayGainAlbumDb} dB")
                }
            },
            confirmButton = {
                MetroButton(
                    text = "close",
                    onClick = { showMetadataDialog = false }
                )
            }
        )
    }

    if (showSleepDialog) {
        MetroSleepTimerSheet(
            sleepTimerRemainingSec = sleepSec,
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
            onDismissRequest = { showSleepDialog = false }
        )
    }
}

@Composable
private fun NowPlayingSeekBar(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    sleepTimerRemainingSecFlow: StateFlow<Int>,
    showRemainingTime: Boolean = false,
    onSeek: (Long) -> Unit
) {
    val colors = LocalMetroColors.current
    val positionMs by positionMsFlow.collectAsState()
    val sleepSec by sleepTimerRemainingSecFlow.collectAsState()
    val duration = durationMs.coerceAtLeast(1L)
    val rightTimeText = if (showRemainingTime) {
        "-${formatTime((durationMs - positionMs).coerceAtLeast(0L))}"
    } else {
        formatTime(durationMs)
    }

    MetroSlider(
        value = (positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f),
        onValueChange = { frac -> onSeek((frac * duration).toLong()) }
    )
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(formatTime(positionMs), style = MaterialTheme.typography.bodyMedium, color = colors.onBackgroundMuted)
        if (sleepSec > 0) {
            Text("sleep ${sleepSec / 60}m", style = MaterialTheme.typography.labelMedium, color = colors.accent)
        }
        Text(rightTimeText, style = MaterialTheme.typography.bodyMedium, color = colors.onBackgroundMuted)
    }
}

@Composable
private fun Wp10NowPlayingSeekBar(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    sleepTimerRemainingSecFlow: StateFlow<Int>,
    showRemainingTime: Boolean = false,
    onSeek: (Long) -> Unit
) {
    val colors = LocalMetroColors.current
    val positionMs by positionMsFlow.collectAsState()
    val sleepSec by sleepTimerRemainingSecFlow.collectAsState()
    val duration = durationMs.coerceAtLeast(1L)
    val fraction = (positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val rightTimeText = if (showRemainingTime) {
        "-${formatTime((durationMs - positionMs).coerceAtLeast(0L))}"
    } else {
        formatTime(durationMs)
    }
    val currentOnSeek by rememberUpdatedState(onSeek)

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(duration) {
                    detectTapGestures { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val frac = (offset.x / w).coerceIn(0f, 1f)
                        currentOnSeek((frac * duration).toLong())
                    }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val frac = (change.position.x / w).coerceIn(0f, 1f)
                        currentOnSeek((frac * duration).toLong())
                    }
                }
        ) {
            val trackStroke = 2.dp.toPx()
            val thumbRadius = 9.dp.toPx()
            val thumbStroke = 2.dp.toPx()
            val usableWidth = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
            val centerY = size.height / 2f
            val thumbX = thumbRadius + usableWidth * fraction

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
                text = formatTime(positionMs),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackgroundMuted
            )
            if (sleepSec > 0) {
                Text(
                    text = "sleep ${sleepSec / 60}m",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent
                )
            }
            Text(
                text = rightTimeText,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackgroundMuted
            )
        }
    }
}

@Composable
private fun ImmersiveLyricsTopBar(
    track: TrackEntity?,
    controlStyle: NowPlayingControlStyle,
    animationsActive: Boolean,
    dismissOffsetY: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    dismissScope: CoroutineScope,
    onToggleFavourite: (TrackEntity) -> Unit,
    onSwipeDownDismiss: () -> Unit
) {
    val colors = LocalMetroColors.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 48.dp.toPx() } }
    val currentOnSwipeDownDismiss by rememberUpdatedState(onSwipeDownDismiss)
    val currentAnimationsActive by rememberUpdatedState(animationsActive)

    val artReq = remember(track?.albumArtUri, context) {
        ImageRequest.Builder(context)
            .data(track?.albumArtUri)
            .size(200)
            .crossfade(false)
            .build()
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(swipeThresholdPx) {
                var accumY = 0f
                detectVerticalDragGestures(
                    onDragStart = { accumY = dismissOffsetY.value },
                    onVerticalDrag = { change, dragAmount ->
                        if (dragAmount > 0f || accumY > 0f) {
                            change.consume()
                            accumY = (accumY + dragAmount).coerceAtLeast(0f)
                            dismissScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                dismissOffsetY.snapTo(accumY)
                            }
                        }
                    },
                    onDragEnd = {
                        if (accumY >= swipeThresholdPx) {
                            currentOnSwipeDownDismiss()
                        } else {
                            dismissScope.launch {
                                if (currentAnimationsActive) {
                                    dismissOffsetY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = 0.78f,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                } else {
                                    dismissOffsetY.snapTo(0f)
                                }
                            }
                        }
                    },
                    onDragCancel = {
                        dismissScope.launch {
                            if (currentAnimationsActive) {
                                dismissOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = 0.78f,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            } else {
                                dismissOffsetY.snapTo(0f)
                            }
                        }
                    }
                )
            }
            .padding(top = 8.dp, bottom = 8.dp)
    ) {
        AsyncImage(
            model = artReq,
            contentDescription = track?.album,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(44.dp)
                .background(colors.surfaceElevated)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track?.title ?: "No track selected",
                style = if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                } else {
                    MaterialTheme.typography.titleMedium
                },
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track?.artist ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackgroundMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (track != null) {
            IconButton(onClick = { onToggleFavourite(track) }) {
                Icon(
                    imageVector = if (track.isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Favourite",
                    tint = if (track.isFavourite) colors.accent else colors.onBackground
                )
            }
        }
    }
}

@Composable
private fun InlineLyricsView(
    lrcLines: List<LrcLine>,
    staticLyrics: List<String>,
    positionMsFlow: StateFlow<Long>,
    isPlaying: Boolean = true,
    onSeek: (Long) -> Unit,
    onImportLrc: () -> Unit,
    onUserManualScroll: () -> Unit = {},
    onActiveLineAdvanced: () -> Unit = {}
) {
    val colors = LocalMetroColors.current
    val currentIsPlaying by rememberUpdatedState(isPlaying)
    val currentOnUserManualScroll by rememberUpdatedState(onUserManualScroll)
    val currentOnActiveLineAdvanced by rememberUpdatedState(onActiveLineAdvanced)
    when {
        lrcLines.isNotEmpty() -> {
            val positionMs by positionMsFlow.collectAsState()
            val activeIdx = remember(lrcLines, positionMs) { LrcParser.activeLineIndex(lrcLines, positionMs) }
            val listState = rememberLazyListState()
            val motionConfig = LocalMetroMotionConfig.current
            val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
            var manualScrollPauseUntilMs by remember { mutableLongStateOf(0L) }
            var isUserDragging by remember { mutableStateOf(false) }
            var userScrollActive by remember { mutableStateOf(false) }
            var previousActiveIdx by remember(lrcLines) {
                mutableIntStateOf(LrcParser.activeLineIndex(lrcLines, positionMsFlow.value))
            }

            LaunchedEffect(listState) {
                listState.interactionSource.interactions.collect { interaction ->
                    when (interaction) {
                        is DragInteraction.Start -> {
                            isUserDragging = true
                            userScrollActive = true
                            manualScrollPauseUntilMs = System.currentTimeMillis() + 4000L
                            currentOnUserManualScroll()
                        }
                        is DragInteraction.Stop, is DragInteraction.Cancel -> {
                            isUserDragging = false
                            if (!listState.isScrollInProgress) {
                                userScrollActive = false
                            }
                        }
                    }
                }
            }

            LaunchedEffect(listState) {
                snapshotFlow { listState.isScrollInProgress }
                    .collect { scrolling ->
                        if (!scrolling && !isUserDragging) {
                            userScrollActive = false
                        }
                    }
            }

            LaunchedEffect(activeIdx) {
                val prev = previousActiveIdx
                previousActiveIdx = activeIdx
                if (prev != activeIdx && activeIdx >= 0) {
                    if (currentIsPlaying && !userScrollActive) {
                        manualScrollPauseUntilMs = 0L
                        currentOnActiveLineAdvanced()
                    }
                }
            }

            LaunchedEffect(activeIdx, animationsActive) {
                if (activeIdx >= 0 && !userScrollActive && System.currentTimeMillis() >= manualScrollPauseUntilMs) {
                    val viewportHeight = listState.layoutInfo.viewportSize.height
                    val itemHeight = listState.layoutInfo.visibleItemsInfo
                        .firstOrNull { it.index == activeIdx }?.size ?: 68
                    val centerOffset = ((viewportHeight - itemHeight) / 2).coerceAtLeast(0)
                    if (animationsActive) {
                        listState.animateScrollToItem(activeIdx, scrollOffset = -centerOffset)
                    } else {
                        listState.scrollToItem(activeIdx, scrollOffset = -centerOffset)
                    }
                }
            }

            val syncedStyle = MetroLyricsSyncedStyle

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 64.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    items = lrcLines,
                    key = { idx, line -> "${idx}_${line.timeMs}" },
                    contentType = { _, _ -> "lrc_line" }
                ) { idx, line ->
                    val isActive = idx == activeIdx
                    Text(
                        text = line.text.ifBlank { "···" },
                        style = syncedStyle,
                        color = if (isActive) colors.accent else colors.onBackgroundDisabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSeek(line.timeMs) }
                            .padding(vertical = 2.dp)
                    )
                }
            }
        }

        staticLyrics.isNotEmpty() -> {
            val staticStyle = MetroLyricsStaticStyle
            LazyColumn(
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    items = staticLyrics,
                    key = { idx, _ -> idx },
                    contentType = { _, _ -> "static_lyric" }
                ) { _, line ->
                    Text(
                        text = line.ifBlank { " " },
                        style = staticStyle,
                        color = colors.onBackground
                    )
                }
            }
        }

        else -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "no lyrics found",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onBackgroundMuted
                    )
                    MetroButton(
                        text = "import .lrc",
                        accent = true,
                        onClick = onImportLrc
                    )
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
