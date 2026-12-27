package com.melody.app.ui.screens

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.melody.app.ui.metro.MetroEaseOut
import com.melody.app.ui.metro.MetroIcons
import com.melody.app.ui.metro.MetroLyricsStaticStyle
import com.melody.app.ui.metro.MetroLyricsSyncedActiveStyle
import com.melody.app.ui.metro.MetroLyricsSyncedStyle
import com.melody.app.ui.metro.MetroPlayPauseButton
import com.melody.app.ui.metro.MetroSlider
import com.melody.app.ui.metro.MetroSleepTimerSheet
import com.melody.app.ui.metro.MetroToggleActionButton
import com.melody.app.ui.metro.MetroTransportButton
import com.melody.app.ui.metro.MetroTurnstileEaseOut
import com.melody.app.ui.metro.NowPlayingControlStyle
import com.melody.app.ui.metro.SliderHapticTracker
import com.melody.app.ui.metro.Wp10ButtonPlacement
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.metro.rememberMetroHaptics
import com.melody.app.ui.viewmodel.PlaybackUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun NowPlayingScreen(
    playback: PlaybackUiState,
    positionMsFlow: StateFlow<Long> = remember { MutableStateFlow(playback.positionMs) },
    sleepTimerRemainingSecFlow: StateFlow<Int> = remember { MutableStateFlow(playback.sleepTimerRemainingSec) },
    outputDevice: ActiveOutputDevice,
    dspConfig: DspConfig,
    showAudioQualityBadge: Boolean = false,
    controlStyle: NowPlayingControlStyle = NowPlayingControlStyle.WINDOWS_PHONE_8_1,
    wp10ButtonPlacement: Wp10ButtonPlacement = Wp10ButtonPlacement.MIDDLE,
    artworkGesturesEnabled: Boolean = true,
    showRemainingTime: Boolean = false,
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
    val haptics = rememberMetroHaptics()
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val context = LocalContext.current
    val track = playback.currentTrack
    val queue = playback.queue
    val pageCount = queue.size.coerceAtLeast(1)
    val safeIndex = if (queue.isNotEmpty()) playback.currentIndex.coerceIn(0, queue.lastIndex) else 0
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

    val artSettleMs = if (animationsActive) motionConfig.scaleDuration(240) else 0
    val artworkPlayScaleState = animateFloatAsState(
        targetValue = if (!animationsActive || playback.isPlaying) 1f else 0.96f,
        animationSpec = if (artSettleMs <= 0) snap() else tween(artSettleMs, easing = MetroTurnstileEaseOut),
        label = "nowPlayingArtworkPlaySettle"
    )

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
                                                    .graphicsLayer {
                                                        val s = artworkPlayScaleState.value
                                                        scaleX = s
                                                        scaleY = s
                                                    }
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
                                            MetroToggleActionButton(
                                                icon = if (track.isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                contentDescription = "Favourite",
                                                active = track.isFavourite,
                                                pulseKey = track.isFavourite,
                                                onClick = { onToggleFavourite(track) },
                                                size = 36.dp,
                                                iconSize = 22.dp,
                                                inactiveTint = colors.onBackground
                                            )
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
                                                MetroToggleActionButton(
                                                    icon = Icons.Default.Shuffle,
                                                    contentDescription = "Shuffle",
                                                    active = playback.shuffleEnabled,
                                                    pulseKey = playback.shuffleEnabled,
                                                    onClick = onToggleShuffle,
                                                    size = 38.dp,
                                                    iconSize = 22.dp,
                                                    inactiveTint = colors.onBackground.copy(alpha = 0.78f)
                                                )
                                            }
                                            MetroTransportButton(
                                                icon = MetroIcons.Wp10Previous,
                                                contentDescription = "Previous",
                                                onClick = onPrevious,
                                                size = 38.dp,
                                                iconSize = 22.dp,
                                                nudgeDirection = -1
                                            )
                                            MetroPlayPauseButton(
                                                isPlaying = playback.isPlaying,
                                                playIcon = MetroIcons.Wp10Play,
                                                pauseIcon = MetroIcons.Wp10Pause,
                                                onClick = onTogglePlayPause,
                                                size = 40.dp,
                                                iconSize = 24.dp
                                            )
                                            MetroTransportButton(
                                                icon = MetroIcons.Wp10Next,
                                                contentDescription = "Next",
                                                onClick = onNext,
                                                size = 38.dp,
                                                iconSize = 22.dp,
                                                nudgeDirection = 1
                                            )
                                            MetroToggleActionButton(
                                                icon = if (playback.repeatMode == Player.REPEAT_MODE_ONE) {
                                                    Icons.Default.RepeatOne
                                                } else {
                                                    Icons.Default.Repeat
                                                },
                                                contentDescription = "Repeat",
                                                active = playback.repeatMode != Player.REPEAT_MODE_OFF,
                                                pulseKey = playback.repeatMode,
                                                onClick = onCycleRepeat,
                                                size = 38.dp,
                                                iconSize = 22.dp,
                                                inactiveTint = colors.onBackground.copy(alpha = 0.78f),
                                                hapticOnActive = playback.repeatMode == Player.REPEAT_MODE_OFF
                                            )
                                            if (wp10ButtonPlacement == Wp10ButtonPlacement.ORIGINAL) {
                                                MetroToggleActionButton(
                                                    icon = Icons.Default.Shuffle,
                                                    contentDescription = "Shuffle",
                                                    active = playback.shuffleEnabled,
                                                    pulseKey = playback.shuffleEnabled,
                                                    onClick = onToggleShuffle,
                                                    size = 38.dp,
                                                    iconSize = 22.dp,
                                                    inactiveTint = colors.onBackground.copy(alpha = 0.78f)
                                                )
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
                                            MetroToggleActionButton(
                                                icon = Icons.Default.Shuffle,
                                                contentDescription = "Shuffle",
                                                active = playback.shuffleEnabled,
                                                pulseKey = playback.shuffleEnabled,
                                                onClick = onToggleShuffle,
                                                size = 38.dp,
                                                iconSize = 22.dp
                                            )
                                            MetroTransportButton(
                                                icon = Icons.Default.SkipPrevious,
                                                contentDescription = "Previous",
                                                onClick = onPrevious,
                                                size = 40.dp,
                                                iconSize = 22.dp,
                                                circularBorder = true,
                                                borderWidth = 1.5.dp,
                                                nudgeDirection = -1
                                            )
                                            MetroPlayPauseButton(
                                                isPlaying = playback.isPlaying,
                                                playIcon = Icons.Default.PlayArrow,
                                                pauseIcon = Icons.Default.Pause,
                                                onClick = onTogglePlayPause,
                                                size = 50.dp,
                                                iconSize = 28.dp,
                                                circularBorder = true,
                                                borderWidth = 2.dp
                                            )
                                            MetroTransportButton(
                                                icon = Icons.Default.SkipNext,
                                                contentDescription = "Next",
                                                onClick = onNext,
                                                size = 40.dp,
                                                iconSize = 22.dp,
                                                circularBorder = true,
                                                borderWidth = 1.5.dp,
                                                nudgeDirection = 1
                                            )
                                            MetroToggleActionButton(
                                                icon = if (playback.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                                contentDescription = "Repeat",
                                                active = playback.repeatMode != Player.REPEAT_MODE_OFF,
                                                pulseKey = playback.repeatMode,
                                                onClick = onCycleRepeat,
                                                size = 38.dp,
                                                iconSize = 22.dp,
                                                hapticOnActive = playback.repeatMode == Player.REPEAT_MODE_OFF
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                val reservedHeight = 290.dp +
                    (if (showAudioQualityBadge && track != null) 32.dp else 0.dp) +
                    (if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_8_1) 16.dp else 0.dp)
                val artworkSize = minOf(maxWidth, 365.dp, (maxHeight - reservedHeight).coerceAtLeast(180.dp))
                val isImmersivePortrait = showLyrics && isLyricsImmersive && playback.isPlaying && playback.lrcLines.isNotEmpty()
                val lyricsExpandProgressState = animateFloatAsState(
                    targetValue = if (showLyrics) 1f else 0f,
                    animationSpec = if (!animationsActive || lyricsAnimMs <= 0) {
                        snap()
                    } else {
                        tween(durationMillis = lyricsAnimMs, easing = MetroTurnstileEaseOut)
                    },
                    label = "PortraitLyricsExpandProgress"
                )
                val immersiveProgressState = animateFloatAsState(
                    targetValue = if (isImmersivePortrait) 1f else 0f,
                    animationSpec = if (!animationsActive || immersiveAnimMs <= 0) {
                        snap()
                    } else {
                        tween(durationMillis = immersiveAnimMs, easing = MetroTurnstileEaseOut)
                    },
                    label = "PortraitImmersiveProgress"
                )
                val showControlsOverlay by remember(isImmersivePortrait) {
                    androidx.compose.runtime.derivedStateOf {
                        !isImmersivePortrait || immersiveProgressState.value < 0.99f
                    }
                }
                val controlsHeightHolder = remember { IntArray(1) }
                Layout(
                    content = {
                        // Slot 0: Top header ("now playing" or ImmersiveLyricsTopBar)
                        // Fixed 56.dp min height while lyrics are open so swapping headers never shifts the lyrics list
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (showLyrics) Modifier.heightIn(min = 56.dp) else Modifier)
                        ) {
                            AnimatedContent(
                                targetState = isImmersivePortrait,
                                transitionSpec = {
                                    val contentTransform = if (!animationsActive || immersiveAnimMs <= 0) {
                                        EnterTransition.None togetherWith ExitTransition.None
                                    } else if (fadeOnly) {
                                        fadeIn(tween(immersiveAnimMs)) togetherWith fadeOut(tween((immersiveAnimMs * 0.75f).toInt()))
                                    } else if (targetState) {
                                        (slideInVertically(
                                            animationSpec = tween(immersiveAnimMs, easing = MetroTurnstileEaseOut)
                                        ) { it / 4 } + fadeIn(tween(immersiveAnimMs, easing = MetroTurnstileEaseOut))) togetherWith
                                            (slideOutVertically(
                                                animationSpec = tween(immersiveAnimMs, easing = MetroTurnstileEaseOut)
                                            ) { -it / 3 } + fadeOut(tween((immersiveAnimMs * 0.7f).toInt(), easing = MetroTurnstileEaseOut)))
                                    } else {
                                        (slideInVertically(
                                            animationSpec = tween(immersiveAnimMs, easing = MetroTurnstileEaseOut)
                                        ) { -it / 4 } + fadeIn(tween(immersiveAnimMs, easing = MetroTurnstileEaseOut))) togetherWith
                                            (slideOutVertically(
                                                animationSpec = tween(immersiveAnimMs, easing = MetroTurnstileEaseOut)
                                            ) { it / 3 } + fadeOut(tween((immersiveAnimMs * 0.7f).toInt(), easing = MetroTurnstileEaseOut)))
                                    }
                                    contentTransform using SizeTransform(clip = false)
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
                                        modifier = Modifier.padding(top = if (showLyrics) 6.dp else 12.dp, bottom = 0.dp)
                                    )
                                }
                            }
                        }

                        // Slot 1: Artwork Carousel OR Synced LRC Lyrics (smooth Metro glide + fade)
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter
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
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                compositingStrategy = CompositingStrategy.Offscreen
                                            }
                                            .drawWithContent {
                                                drawContent()
                                                val visibleOverlayFrac = (1f - immersiveProgressState.value) * lyricsExpandProgressState.value
                                                val coveredH = controlsHeightHolder[0] * visibleOverlayFrac
                                                if (coveredH > 1f && size.height > 1f) {
                                                    val fadeBandPx = 28.dp.toPx()
                                                    val fadeTop = ((size.height - coveredH - fadeBandPx) / size.height).coerceIn(0f, 1f)
                                                    val fadeBottom = ((size.height - coveredH + 4.dp.toPx()) / size.height).coerceIn(fadeTop, 1f)
                                                    drawRect(
                                                        brush = Brush.verticalGradient(
                                                            0f to Color.Black,
                                                            fadeTop to Color.Black,
                                                            fadeBottom to Color.Transparent,
                                                            1f to Color.Transparent
                                                        ),
                                                        blendMode = BlendMode.DstIn
                                                    )
                                                }
                                            },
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
                                    BoxWithConstraints(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.TopCenter
                                    ) {
                                        val fittedArtworkSize = minOf(artworkSize, this.maxHeight.coerceAtLeast(0.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(fittedArtworkSize),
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
                                                            .size(fittedArtworkSize)
                                                            .graphicsLayer {
                                                                val s = artworkPlayScaleState.value
                                                                scaleX = s
                                                                scaleY = s
                                                            }
                                                            .background(colors.surfaceElevated)
                                                            .let { mod ->
                                                                if (artworkGesturesEnabled) {
                                                                    mod.pointerInput(playback.durationMs) {
                                                                        detectTapGestures(
                                                                            onTap = { showLyrics = true },
                                                                            onDoubleTap = { offset ->
                                                                                haptics.tick()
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

                        // Slot 2: Bottom controls — pure GPU slide/fade during portrait immersive lyrics (zero LazyColumn resize, seamless album gradient)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val p = immersiveProgressState.value
                                    alpha = (1f - p * 1.15f).coerceIn(0f, 1f)
                                    translationY = if (fadeOnly) 0f else size.height * p
                                }
                        ) {
                            if (showControlsOverlay) {
                                Layout(
                                    content = {
                                        // Child 0: Error banner + Audio Quality Badge + Title / Artist / Favourite
                                        Column(modifier = Modifier.fillMaxWidth()) {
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
                                                    MetroToggleActionButton(
                                                        icon = if (track.isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                        contentDescription = "Favourite",
                                                        active = track.isFavourite,
                                                        pulseKey = track.isFavourite,
                                                        onClick = { onToggleFavourite(track) },
                                                        size = 42.dp,
                                                        iconSize = 24.dp,
                                                        inactiveTint = colors.onBackground
                                                    )
                                                }
                                            }
                                        }

                                        // Child 1: Seekbar + Timers
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                                                Wp10NowPlayingSeekBar(
                                                    positionMsFlow = positionMsFlow,
                                                    durationMs = playback.durationMs,
                                                    sleepTimerRemainingSecFlow = sleepTimerRemainingSecFlow,
                                                    showRemainingTime = showRemainingTime,
                                                    onSeek = onSeek
                                                )
                                            } else {
                                                NowPlayingSeekBar(
                                                    positionMsFlow = positionMsFlow,
                                                    durationMs = playback.durationMs,
                                                    sleepTimerRemainingSecFlow = sleepTimerRemainingSecFlow,
                                                    showRemainingTime = showRemainingTime,
                                                    onSeek = onSeek
                                                )
                                            }
                                        }

                                        // Child 2: Playback Transport Controls
                                        Box(modifier = Modifier.fillMaxWidth()) {
                                            if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                                                Row(
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    if (wp10ButtonPlacement == Wp10ButtonPlacement.MIDDLE) {
                                                        MetroToggleActionButton(
                                                            icon = Icons.Default.Shuffle,
                                                            contentDescription = "Shuffle",
                                                            active = playback.shuffleEnabled,
                                                            pulseKey = playback.shuffleEnabled,
                                                            onClick = onToggleShuffle,
                                                            size = 44.dp,
                                                            iconSize = 24.dp,
                                                            inactiveTint = colors.onBackground.copy(alpha = 0.78f)
                                                        )
                                                    }
                                                    MetroTransportButton(
                                                        icon = MetroIcons.Wp10Previous,
                                                        contentDescription = "Previous",
                                                        onClick = onPrevious,
                                                        size = 44.dp,
                                                        iconSize = 24.dp,
                                                        nudgeDirection = -1
                                                    )
                                                    MetroPlayPauseButton(
                                                        isPlaying = playback.isPlaying,
                                                        playIcon = MetroIcons.Wp10Play,
                                                        pauseIcon = MetroIcons.Wp10Pause,
                                                        onClick = onTogglePlayPause,
                                                        size = 44.dp,
                                                        iconSize = 26.dp
                                                    )
                                                    MetroTransportButton(
                                                        icon = MetroIcons.Wp10Next,
                                                        contentDescription = "Next",
                                                        onClick = onNext,
                                                        size = 44.dp,
                                                        iconSize = 24.dp,
                                                        nudgeDirection = 1
                                                    )
                                                    MetroToggleActionButton(
                                                        icon = if (playback.repeatMode == Player.REPEAT_MODE_ONE) {
                                                            Icons.Default.RepeatOne
                                                        } else {
                                                            Icons.Default.Repeat
                                                        },
                                                        contentDescription = "Repeat",
                                                        active = playback.repeatMode != Player.REPEAT_MODE_OFF,
                                                        pulseKey = playback.repeatMode,
                                                        onClick = onCycleRepeat,
                                                        size = 44.dp,
                                                        iconSize = 24.dp,
                                                        inactiveTint = colors.onBackground.copy(alpha = 0.78f),
                                                        hapticOnActive = playback.repeatMode == Player.REPEAT_MODE_OFF
                                                    )
                                                    if (wp10ButtonPlacement == Wp10ButtonPlacement.ORIGINAL) {
                                                        MetroToggleActionButton(
                                                            icon = Icons.Default.Shuffle,
                                                            contentDescription = "Shuffle",
                                                            active = playback.shuffleEnabled,
                                                            pulseKey = playback.shuffleEnabled,
                                                            onClick = onToggleShuffle,
                                                            size = 44.dp,
                                                            iconSize = 24.dp,
                                                            inactiveTint = colors.onBackground.copy(alpha = 0.78f)
                                                        )
                                                    }
                                                }
                                            } else {
                                                // Transport controls (WP8.1 circular outline style matching reference video)
                                                Row(
                                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    MetroToggleActionButton(
                                                        icon = Icons.Default.Shuffle,
                                                        contentDescription = "Shuffle",
                                                        active = playback.shuffleEnabled,
                                                        pulseKey = playback.shuffleEnabled,
                                                        onClick = onToggleShuffle,
                                                        size = 42.dp,
                                                        iconSize = 24.dp
                                                    )
                                                    MetroTransportButton(
                                                        icon = Icons.Default.SkipPrevious,
                                                        contentDescription = "Previous",
                                                        onClick = onPrevious,
                                                        size = 46.dp,
                                                        iconSize = 26.dp,
                                                        circularBorder = true,
                                                        borderWidth = 1.5.dp,
                                                        nudgeDirection = -1
                                                    )
                                                    MetroPlayPauseButton(
                                                        isPlaying = playback.isPlaying,
                                                        playIcon = Icons.Default.PlayArrow,
                                                        pauseIcon = Icons.Default.Pause,
                                                        onClick = onTogglePlayPause,
                                                        size = 60.dp,
                                                        iconSize = 32.dp,
                                                        circularBorder = true,
                                                        borderWidth = 2.dp
                                                    )
                                                    MetroTransportButton(
                                                        icon = Icons.Default.SkipNext,
                                                        contentDescription = "Next",
                                                        onClick = onNext,
                                                        size = 46.dp,
                                                        iconSize = 26.dp,
                                                        circularBorder = true,
                                                        borderWidth = 1.5.dp,
                                                        nudgeDirection = 1
                                                    )
                                                    MetroToggleActionButton(
                                                        icon = if (playback.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                                        contentDescription = "Repeat",
                                                        active = playback.repeatMode != Player.REPEAT_MODE_OFF,
                                                        pulseKey = playback.repeatMode,
                                                        onClick = onCycleRepeat,
                                                        size = 42.dp,
                                                        iconSize = 24.dp,
                                                        hapticOnActive = playback.repeatMode == Player.REPEAT_MODE_OFF
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { ctrlMeasurables, ctrlConstraints ->
                                    val childLoose = ctrlConstraints.copy(
                                        minHeight = 0,
                                        maxHeight = androidx.compose.ui.unit.Constraints.Infinity
                                    )
                                    val titlePlaceable = ctrlMeasurables[0].measure(childLoose)
                                    val seekPlaceable = ctrlMeasurables[1].measure(childLoose)
                                    val buttonsPlaceable = ctrlMeasurables[2].measure(childLoose)

                                    val expandFactor = (1f - lyricsExpandProgressState.value).coerceIn(0f, 1f)
                                    val compactTopPx = 10.dp.roundToPx()
                                    val compactAfterTitlePx = 8.dp.roundToPx()
                                    val compactAfterSeekPx = 8.dp.roundToPx()
                                    val compactBottomPx = 14.dp.roundToPx()

                                    val contentHeight = titlePlaceable.height + seekPlaceable.height + buttonsPlaceable.height
                                    val freeBelowArt = if (ctrlConstraints.hasBoundedHeight) {
                                        (ctrlConstraints.maxHeight - contentHeight).coerceAtLeast(0)
                                    } else {
                                        173.dp.roundToPx()
                                    }

                                    // User-tuned proportional layout (73 : 26 : 17 : 57 dp on 412x915dp)
                                    val artGapTop = (freeBelowArt * (73f / 173f)).roundToInt().coerceAtLeast(16.dp.roundToPx())
                                    val artGapAfterTitle = (freeBelowArt * (26f / 173f)).roundToInt().coerceAtLeast(10.dp.roundToPx())
                                    val artGapAfterSeek = (freeBelowArt * (17f / 173f)).roundToInt().coerceAtLeast(10.dp.roundToPx())
                                    val artGapBottom = (freeBelowArt - artGapTop - artGapAfterTitle - artGapAfterSeek)
                                        .coerceAtLeast(14.dp.roundToPx())

                                    val gapTop = (compactTopPx + (artGapTop - compactTopPx) * expandFactor).roundToInt()
                                    val gapAfterTitle = (compactAfterTitlePx + (artGapAfterTitle - compactAfterTitlePx) * expandFactor).roundToInt()
                                    val gapAfterSeek = (compactAfterSeekPx + (artGapAfterSeek - compactAfterSeekPx) * expandFactor).roundToInt()
                                    val gapBottom = (compactBottomPx + (artGapBottom - compactBottomPx) * expandFactor).roundToInt()

                                    val totalHeight = (contentHeight + gapTop + gapAfterTitle + gapAfterSeek + gapBottom)
                                        .coerceIn(ctrlConstraints.minHeight, ctrlConstraints.maxHeight)

                                    layout(ctrlConstraints.maxWidth, totalHeight) {
                                        var y = gapTop
                                        titlePlaceable.placeRelative(0, y)
                                        y += titlePlaceable.height + gapAfterTitle
                                        seekPlaceable.placeRelative(0, y)
                                        y += seekPlaceable.height + gapAfterSeek
                                        buttonsPlaceable.placeRelative(0, y)
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                ) { measurables, constraints ->
                    val looseConstraints = constraints.copy(minHeight = 0)
                    val headerPlaceable = measurables[0].measure(looseConstraints)
                    val expandFactor = (1f - lyricsExpandProgressState.value).coerceIn(0f, 1f)
                    val remainingAfterHeader = (constraints.maxHeight - headerPlaceable.height).coerceAtLeast(0)
                    val artworkPx = artworkSize.roundToPx()
                    val estimatedContentPx = 144.dp.roundToPx() +
                        (if (showAudioQualityBadge && track != null) 32.dp.roundToPx() else 0) +
                        (if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_8_1) 16.dp.roundToPx() else 0)
                    val totalFreePx = (remainingAfterHeader - artworkPx - estimatedContentPx).coerceAtLeast(0)
                    val headerToArtPx = ((totalFreePx * (45f / 218f)).coerceIn(12.dp.toPx(), 56.dp.toPx()) * expandFactor).roundToInt()
                    val targetControlsMaxH = (remainingAfterHeader - headerToArtPx - artworkPx).coerceAtLeast(0)
                    val minControlsReservePx = 240.dp.roundToPx()
                    val controlsMaxH = maxOf(targetControlsMaxH, minControlsReservePx).coerceAtMost(remainingAfterHeader)
                    val controlsPlaceable = measurables[2].measure(
                        constraints.copy(minHeight = 0, maxHeight = controlsMaxH)
                    )
                    if (controlsPlaceable.height > 0) {
                        controlsHeightHolder[0] = controlsPlaceable.height
                    }
                    val availableArtMiddle = (remainingAfterHeader - headerToArtPx - controlsPlaceable.height).coerceAtLeast(0)
                    val collapsedMiddle = minOf(availableArtMiddle, artworkPx)
                    // In lyrics mode, middle always spans full remainingAfterHeader so GPU sliding controls never resize LazyColumn
                    val targetMiddleHeight = (collapsedMiddle + (remainingAfterHeader - collapsedMiddle) * lyricsExpandProgressState.value)
                        .roundToInt()
                        .coerceIn(0, remainingAfterHeader)
                    val middlePlaceable = measurables[1].measure(
                        constraints.copy(minHeight = targetMiddleHeight, maxHeight = targetMiddleHeight)
                    )
                    val controlsTopY = (constraints.maxHeight - controlsPlaceable.height)
                        .coerceAtLeast(headerPlaceable.height)
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        headerPlaceable.placeRelative(0, 0)
                        middlePlaceable.placeRelative(0, headerPlaceable.height + headerToArtPx)
                        controlsPlaceable.placeRelative(0, controlsTopY)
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
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val haptics = rememberMetroHaptics()
    val scope = rememberCoroutineScope()
    val dragProgress = remember { Animatable(0f) }
    val positionMs by positionMsFlow.collectAsState()
    val sleepSec by sleepTimerRemainingSecFlow.collectAsState()
    val duration = durationMs.coerceAtLeast(1L)
    val fraction = (positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val currentFraction by rememberUpdatedState(fraction)
    val hapticTracker = remember { SliderHapticTracker() }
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
                        haptics.tap()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val frac = (offset.x / w).coerceIn(0f, 1f)
                        currentOnSeek((frac * duration).toLong())
                    }
                }
                .pointerInput(duration, animationsActive) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            hapticTracker.reset(currentFraction, steps = 32)
                            scope.launch {
                                val d = if (animationsActive) motionConfig.scaleDuration(110) else 0
                                if (d <= 0) dragProgress.snapTo(1f)
                                else dragProgress.animateTo(1f, tween(d, easing = MetroEaseOut))
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val frac = (change.position.x / w).coerceIn(0f, 1f)
                            hapticTracker.onDragFraction(frac, steps = 32, haptics = haptics)
                            currentOnSeek((frac * duration).toLong())
                        },
                        onDragEnd = {
                            scope.launch {
                                val d = if (animationsActive) motionConfig.scaleDuration(140) else 0
                                if (d <= 0) dragProgress.snapTo(0f)
                                else dragProgress.animateTo(0f, tween(d, easing = MetroTurnstileEaseOut))
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                val d = if (animationsActive) motionConfig.scaleDuration(140) else 0
                                if (d <= 0) dragProgress.snapTo(0f)
                                else dragProgress.animateTo(0f, tween(d, easing = MetroTurnstileEaseOut))
                            }
                        }
                    )
                }
        ) {
            val dragP = dragProgress.value
            val trackStroke = 2.dp.toPx()
            val baseRadius = 9.dp.toPx()
            val thumbRadius = baseRadius * (1f + 0.24f * dragP)
            val thumbStroke = 2.dp.toPx()
            val usableWidth = (size.width - baseRadius * 2f).coerceAtLeast(1f)
            val centerY = size.height / 2f
            val thumbX = baseRadius + usableWidth * fraction

            drawLine(
                color = colors.onBackground.copy(alpha = 0.22f),
                start = Offset(baseRadius, centerY),
                end = Offset(size.width - baseRadius, centerY),
                strokeWidth = trackStroke
            )
            drawLine(
                color = lerp(colors.onBackground, colors.accent, dragP * 0.7f),
                start = Offset(baseRadius, centerY),
                end = Offset(thumbX, centerY),
                strokeWidth = trackStroke
            )
            if (dragP > 0.005f) {
                drawCircle(
                    color = colors.accent.copy(alpha = 0.22f * dragP),
                    radius = thumbRadius + 4.dp.toPx() * dragP,
                    center = Offset(thumbX, centerY)
                )
            }
            drawCircle(
                color = lerp(colors.background, colors.accent, dragP * 0.25f),
                radius = thumbRadius,
                center = Offset(thumbX, centerY)
            )
            drawCircle(
                color = lerp(colors.onBackground, colors.accent, dragP),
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
            .padding(top = 6.dp, bottom = 6.dp)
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
            MetroToggleActionButton(
                icon = if (track.isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = "Favourite",
                active = track.isFavourite,
                pulseKey = track.isFavourite,
                onClick = { onToggleFavourite(track) },
                size = 42.dp,
                iconSize = 24.dp,
                inactiveTint = colors.onBackground
            )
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
                    // Anchor focused lyric at ~3 to 3.5 lines below the top for comfortable reading
                    val targetTopOffset = (viewportHeight * 0.27f).roundToInt().coerceAtLeast(0)
                    val visibleItem = listState.layoutInfo.visibleItemsInfo
                        .firstOrNull { it.index == activeIdx }
                    if (animationsActive) {
                        if (visibleItem != null) {
                            val deltaPx = visibleItem.offset - targetTopOffset
                            if (abs(deltaPx) > 2) {
                                listState.animateScrollBy(
                                    value = deltaPx.toFloat(),
                                    animationSpec = tween(
                                        durationMillis = motionConfig.scaleDuration(500, isPage = false).coerceAtLeast(180),
                                        easing = MetroTurnstileEaseOut
                                    )
                                )
                            }
                        } else {
                            listState.animateScrollToItem(activeIdx, scrollOffset = -targetTopOffset)
                        }
                    } else {
                        listState.scrollToItem(activeIdx, scrollOffset = -targetTopOffset)
                    }
                }
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 24.dp, bottom = 260.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    items = lrcLines,
                    key = { idx, line -> "${idx}_${line.timeMs}" },
                    contentType = { _, _ -> "lrc_line" }
                ) { idx, line ->
                    SyncedLyricLineItem(
                        text = line.text.ifBlank { "···" },
                        distanceFromActive = if (activeIdx >= 0) abs(idx - activeIdx) else 1,
                        isUserScrolling = userScrollActive,
                        animationsActive = animationsActive,
                        onClick = { onSeek(line.timeMs) }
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

private class BlurEffectCache {
    var lastStep: Int = -1
    var effect: RenderEffect? = null
}

@Composable
internal fun SyncedLyricLineItem(
    text: String,
    distanceFromActive: Int,
    isUserScrolling: Boolean,
    animationsActive: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val haptics = rememberMetroHaptics()
    val density = LocalDensity.current
    val isActive = distanceFromActive == 0
    val animDurationMs = if (animationsActive) motionConfig.scaleDuration(360, isPage = false).coerceAtLeast(120) else 0

    val targetScale = if (isActive) 1.0f else 0.78f
    val targetAlpha = when {
        isActive -> 1.0f
        isUserScrolling -> 0.80f
        distanceFromActive == 1 -> 0.72f
        distanceFromActive == 2 -> 0.52f
        else -> 0.38f
    }
    val targetBlurDp = when {
        isActive || isUserScrolling -> 0f
        distanceFromActive == 1 -> 0.55f
        distanceFromActive == 2 -> 1.2f
        else -> 1.9f
    }
    val targetColor = if (isActive) colors.accent else colors.onBackground

    val scaleState = animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (animDurationMs <= 0) snap() else tween(animDurationMs, easing = MetroTurnstileEaseOut),
        label = "LyricScale"
    )
    val itemAlphaState = animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = if (animDurationMs <= 0) snap() else tween(animDurationMs, easing = MetroTurnstileEaseOut),
        label = "LyricAlpha"
    )
    val blurDpState = animateFloatAsState(
        targetValue = targetBlurDp,
        animationSpec = if (animDurationMs <= 0) snap() else tween(animDurationMs, easing = MetroTurnstileEaseOut),
        label = "LyricBlur"
    )
    val textColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = if (animDurationMs <= 0) snap() else tween(animDurationMs, easing = MetroTurnstileEaseOut),
        label = "LyricColor"
    )
    val blurCache = remember { BlurEffectCache() }

    Text(
        text = text,
        style = if (isActive) MetroLyricsSyncedActiveStyle else MetroLyricsSyncedStyle,
        color = textColor,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val scale = scaleState.value
                val itemAlpha = itemAlphaState.value
                val blurDp = blurDpState.value
                clip = false
                transformOrigin = TransformOrigin(0f, 0.5f)
                scaleX = scale
                scaleY = scale
                alpha = itemAlpha
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val blurPx = blurDp * density.density
                    val step = (blurPx * 2f).roundToInt()
                    if (step <= 0) {
                        blurCache.lastStep = 0
                        blurCache.effect = null
                        renderEffect = null
                    } else {
                        if (blurCache.lastStep != step) {
                            val quantizedPx = step / 2f
                            blurCache.lastStep = step
                            blurCache.effect = AndroidRenderEffect
                                .createBlurEffect(quantizedPx, quantizedPx, Shader.TileMode.DECAL)
                                .asComposeRenderEffect()
                        }
                        renderEffect = blurCache.effect
                    }
                }
            }
            .clickable(onClick = {
                haptics.tick()
                onClick()
            })
            .padding(vertical = 2.dp)
    )
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
