package com.melody.app.ui.metro

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.melody.app.ui.viewmodel.PlaybackUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Persistent Windows Phone / Metro-styled minimized Now Playing bar docked flush
 * above the bottom MetroAppBar, with interactive finger-tracked horizontal swipe-to-skip.
 */
@Composable
fun MetroMiniPlayer(
    visible: Boolean,
    playback: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    showAudioQualityBadge: Boolean = true,
    swipeToSkipEnabled: Boolean = true,
    controlStyle: NowPlayingControlStyle = NowPlayingControlStyle.WINDOWS_PHONE_8_1,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    trailingAppBarDocked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val haptics = rememberMetroHaptics()
    val isCompactLandscape = rememberIsCompactLandscape()
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val visEnterMs = motionConfig.scaleDuration(240)
    val visEnterFadeMs = motionConfig.scaleDuration(200)
    val visExitMs = motionConfig.scaleDuration(200)
    val visExitFadeMs = motionConfig.scaleDuration(160)
    val swipeInMs = motionConfig.scaleDuration(300)
    val swipeFadeInMs = motionConfig.scaleDuration(180)
    val swipeOutMs = motionConfig.scaleDuration(300)
    val swipeFadeOutMs = motionConfig.scaleDuration(160)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    AnimatedVisibility(
        visible = visible && playback.currentTrack != null,
        enter = if (!animationsActive || visEnterMs <= 0) {
            EnterTransition.None
        } else {
            expandVertically(tween(visEnterMs, easing = MetroEaseOut)) +
                slideInVertically(tween(visEnterMs, easing = MetroEaseOut)) { it / 2 } +
                fadeIn(tween(visEnterFadeMs))
        },
        exit = if (!animationsActive || visExitMs <= 0) {
            ExitTransition.None
        } else {
            shrinkVertically(tween(visExitMs, easing = MetroEaseIn)) +
                slideOutVertically(tween(visExitMs, easing = MetroEaseIn)) { it / 2 } +
                fadeOut(tween(visExitFadeMs))
        },
        modifier = modifier.fillMaxWidth()
    ) {
        val track = playback.currentTrack ?: return@AnimatedVisibility
        val positionMs by positionMsFlow.collectAsState()
        val durationMs = playback.durationMs.coerceAtLeast(track.durationMs).coerceAtLeast(1L)
        val progress = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

        val dragOffsetX = remember { Animatable(0f) }
        // [0] = effective slide direction (-1 = next/left, +1 = prev/right)
        // [1] = explicit swipe/button direction (0 = none, -1 = next, +1 = prev)
        // [2] = last queue index (for inferring auto-advance / external skip direction)
        val dirState = remember {
            IntArray(3).also {
                it[0] = -1
                it[1] = 0
                it[2] = playback.currentIndex
            }
        }
        val lastTrackIdRef = remember { arrayOf<Long?>(track.id) }
        if (track.id != lastTrackIdRef[0]) {
            dirState[0] = when {
                dirState[1] != 0 -> dirState[1]
                playback.currentIndex >= 0 && dirState[2] >= 0 && playback.currentIndex < dirState[2] -> 1
                else -> -1
            }
            dirState[1] = 0
            lastTrackIdRef[0] = track.id
            dirState[2] = playback.currentIndex
        } else if (playback.currentIndex != dirState[2]) {
            dirState[2] = playback.currentIndex
        }

        // Reset drag offset on the exact frame the new track arrives so AnimatedContent hands off seamlessly.
        LaunchedEffect(track.id) {
            if (dragOffsetX.value != 0f) {
                dragOffsetX.snapTo(0f)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.miniPlayerSurface)
                .then(if (trailingAppBarDocked) Modifier.navigationBarsPadding() else Modifier)
        ) {
            // 2dp full-width top playback progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(colors.miniPlayerProgressTrack)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(colors.accent)
                )
            }

            // Main content row (compact 42dp in landscape, 58dp in portrait)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            if (trailingAppBarDocked) WindowInsetsSides.Start else WindowInsetsSides.Horizontal
                        )
                    )
                    .height(if (isCompactLandscape) 42.dp else 58.dp)
                    .padding(start = 10.dp, end = 12.dp)
            ) {
                // Interactive finger-tracked swipeable track info + thumbnail
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds()
                        .pointerInput(track.id, swipeToSkipEnabled) {
                            if (!swipeToSkipEnabled) return@pointerInput
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    scope.launch {
                                        val next = (dragOffsetX.value + dragAmount).coerceIn(-220f, 220f)
                                        dragOffsetX.snapTo(next)
                                    }
                                },
                                onDragEnd = {
                                    val dx = dragOffsetX.value
                                    val startTrackId = track.id
                                    scope.launch {
                                        when {
                                            dx < -80f -> {
                                                haptics.confirm()
                                                dirState[1] = -1
                                                onNext()
                                                // Fallback if queue has 1 track and track.id doesn't change
                                                delay(180L)
                                                if (lastTrackIdRef[0] == startTrackId && dragOffsetX.value != 0f) {
                                                    if (animationsActive) {
                                                        dragOffsetX.animateTo(
                                                            targetValue = 0f,
                                                            animationSpec = spring(
                                                                dampingRatio = 0.72f,
                                                                stiffness = Spring.StiffnessMedium
                                                            )
                                                        )
                                                    } else {
                                                        dragOffsetX.snapTo(0f)
                                                    }
                                                }
                                            }
                                            dx > 80f -> {
                                                haptics.confirm()
                                                dirState[1] = 1
                                                onPrevious()
                                                delay(180L)
                                                if (lastTrackIdRef[0] == startTrackId && dragOffsetX.value != 0f) {
                                                    if (animationsActive) {
                                                        dragOffsetX.animateTo(
                                                            targetValue = 0f,
                                                            animationSpec = spring(
                                                                dampingRatio = 0.72f,
                                                                stiffness = Spring.StiffnessMedium
                                                            )
                                                        )
                                                    } else {
                                                        dragOffsetX.snapTo(0f)
                                                    }
                                                }
                                            }
                                            else -> {
                                                if (animationsActive) {
                                                    dragOffsetX.animateTo(
                                                        targetValue = 0f,
                                                        animationSpec = spring(
                                                            dampingRatio = 0.72f,
                                                            stiffness = Spring.StiffnessMedium
                                                        )
                                                    )
                                                } else {
                                                    dragOffsetX.snapTo(0f)
                                                }
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        if (animationsActive) {
                                            dragOffsetX.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = 0.72f,
                                                    stiffness = Spring.StiffnessMedium
                                                )
                                            )
                                        } else {
                                            dragOffsetX.snapTo(0f)
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    AnimatedContent(
                        targetState = track,
                        contentKey = { it.id },
                        transitionSpec = {
                            if (!animationsActive || (swipeInMs <= 0 && swipeOutMs <= 0)) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                val dir = dirState[0]
                                if (dir < 0) {
                                    // Next: full-width slide in from right, slide out to left
                                    (slideInHorizontally(tween(swipeInMs, easing = MetroEaseOut)) { it } +
                                        fadeIn(tween(swipeFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                        (slideOutHorizontally(tween(swipeOutMs, easing = MetroEaseOut)) { -it } +
                                            fadeOut(tween(swipeFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                                } else {
                                    // Previous: full-width slide in from left, slide out to right
                                    (slideInHorizontally(tween(swipeInMs, easing = MetroEaseOut)) { -it } +
                                        fadeIn(tween(swipeFadeInMs, easing = MetroEaseOut), initialAlpha = 0.25f)) togetherWith
                                        (slideOutHorizontally(tween(swipeOutMs, easing = MetroEaseOut)) { it } +
                                            fadeOut(tween(swipeFadeOutMs, easing = MetroEaseOut), targetAlpha = 0.15f))
                                }
                            } using SizeTransform(clip = true)
                        },
                        label = "miniPlayerTrackSwipe",
                        modifier = Modifier.graphicsLayer {
                            translationX = dragOffsetX.value
                            alpha = 1f - (abs(dragOffsetX.value) / 260f).coerceIn(0f, 0.55f)
                        }
                    ) { currentTrack ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenNowPlaying)
                                .padding(vertical = if (isCompactLandscape) 2.dp else 6.dp)
                        ) {
                            val artReq = remember(currentTrack.albumArtUri, context) {
                                ImageRequest.Builder(context).data(currentTrack.albumArtUri).size(128).crossfade(false).build()
                            }
                            val thumbSize = if (isCompactLandscape) 32.dp else 42.dp
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(thumbSize)
                                    .background(colors.surfaceElevated)
                            ) {
                                if (currentTrack.albumArtUri != null) {
                                    AsyncImage(
                                        model = artReq,
                                        contentDescription = currentTrack.album,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(thumbSize)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = colors.miniPlayerSubtitle,
                                        modifier = Modifier.size(if (isCompactLandscape) 16.dp else 20.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.width(10.dp))

                            if (isCompactLandscape) {
                                Text(
                                    text = "${currentTrack.title} · ${currentTrack.artist}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.miniPlayerTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentTrack.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.miniPlayerTitle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subtitleText = if (showAudioQualityBadge) {
                                        "${currentTrack.artist} · ${currentTrack.format} ${currentTrack.bitDepth}b/${currentTrack.sampleRateHz / 1000f}k"
                                    } else {
                                        currentTrack.artist
                                    }
                                    Text(
                                        text = subtitleText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.miniPlayerSubtitle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Metro transport controls (WP10 flat glyphs vs WP8.1 circular bordered)
                Spacer(Modifier.width(8.dp))
                if (controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .metroTilt(
                                    enabled = animationsActive,
                                    onClick = {
                                        dirState[1] = 1
                                        onPrevious()
                                    }
                                )
                        ) {
                            Icon(
                                imageVector = MetroIcons.Wp10Previous,
                                contentDescription = "Previous",
                                tint = colors.miniPlayerTitle,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .metroTilt(
                                    enabled = animationsActive,
                                    onClick = onTogglePlayPause
                                )
                        ) {
                            Icon(
                                imageVector = if (playback.isPlaying) MetroIcons.Wp10Pause else MetroIcons.Wp10Play,
                                contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                tint = colors.miniPlayerTitle,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .metroTilt(
                                    enabled = animationsActive,
                                    onClick = {
                                        dirState[1] = -1
                                        onNext()
                                    }
                                )
                        ) {
                            Icon(
                                imageVector = MetroIcons.Wp10Next,
                                contentDescription = "Next",
                                tint = colors.miniPlayerTitle,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .border(1.5.dp, colors.miniPlayerTitle, CircleShape)
                                .metroTilt(
                                    enabled = animationsActive,
                                    onClick = {
                                        dirState[1] = 1
                                        onPrevious()
                                    }
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = "Previous",
                                tint = colors.miniPlayerTitle,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .border(1.5.dp, colors.miniPlayerTitle, CircleShape)
                                .metroTilt(
                                    enabled = animationsActive,
                                    onClick = onTogglePlayPause
                                )
                        ) {
                            Icon(
                                imageVector = if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                tint = colors.miniPlayerTitle,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .border(1.5.dp, colors.miniPlayerTitle, CircleShape)
                                .metroTilt(
                                    enabled = animationsActive,
                                    onClick = {
                                        dirState[1] = -1
                                        onNext()
                                    }
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Next",
                                tint = colors.miniPlayerTitle,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // 1dp bottom hairline for crisp separation from bottom AppBar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.miniPlayerHairline)
            )
        }
    }
}
