package com.melody.app.ui.metro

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
    val visEnterMs = motionConfig.scaleDuration(240)
    val visEnterFadeMs = motionConfig.scaleDuration(200)
    val visExitMs = motionConfig.scaleDuration(200)
    val visExitFadeMs = motionConfig.scaleDuration(160)
    val swipeInMs = motionConfig.scaleDuration(260)
    val swipeFadeInMs = motionConfig.scaleDuration(220)
    val swipeOutMs = motionConfig.scaleDuration(200)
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
        // -1 = swiped left (next), +1 = swiped right (previous)
        var swipeDirection by remember { mutableIntStateOf(-1) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.miniPlayerSurface)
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

            // 58dp main content row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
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
                                    scope.launch {
                                        when {
                                            dx < -80f -> {
                                                swipeDirection = -1
                                                dragOffsetX.snapTo(0f)
                                                onNext()
                                            }
                                            dx > 80f -> {
                                                swipeDirection = 1
                                                dragOffsetX.snapTo(0f)
                                                onPrevious()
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
                                val dir = swipeDirection
                                if (dir < 0) {
                                    // Next: slide in from right, slide out to left
                                    (slideInHorizontally(tween(swipeInMs, easing = MetroEaseOut)) { it / 2 } + fadeIn(tween(swipeFadeInMs))) togetherWith
                                        (slideOutHorizontally(tween(swipeOutMs, easing = MetroEaseIn)) { -it / 2 } + fadeOut(tween(swipeFadeOutMs)))
                                } else {
                                    // Previous: slide in from left, slide out to right
                                    (slideInHorizontally(tween(swipeInMs, easing = MetroEaseOut)) { -it / 2 } + fadeIn(tween(swipeFadeInMs))) togetherWith
                                        (slideOutHorizontally(tween(swipeOutMs, easing = MetroEaseIn)) { it / 2 } + fadeOut(tween(swipeFadeOutMs)))
                                }
                            }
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
                                .padding(vertical = 6.dp)
                        ) {
                            val artReq = remember(currentTrack.albumArtUri, context) {
                                ImageRequest.Builder(context).data(currentTrack.albumArtUri).size(128).crossfade(false).build()
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(42.dp)
                                    .background(colors.surfaceElevated)
                            ) {
                                if (currentTrack.albumArtUri != null) {
                                    AsyncImage(
                                        model = artReq,
                                        contentDescription = currentTrack.album,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(42.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = colors.miniPlayerSubtitle,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.width(10.dp))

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
                                        swipeDirection = 1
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
                                        swipeDirection = -1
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
                                        swipeDirection = 1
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
                                        swipeDirection = -1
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
