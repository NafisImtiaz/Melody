package com.melody.app.ui.screens

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melody.app.data.parser.LrcParser
import com.melody.app.ui.metro.LocalMetroAnimationsEnabled
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.MetroButton
import com.melody.app.ui.metro.MetroLyricsStaticStyle
import com.melody.app.ui.metro.MetroLyricsSyncedStyle
import com.melody.app.ui.metro.MetroTurnstileEaseOut
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.viewmodel.PlaybackUiState
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun LyricsScreen(
    playback: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    onBack: () -> Unit,
    onSeek: (Long) -> Unit,
    onImportLrc: () -> Unit
) {
    val colors = LocalMetroColors.current
    val track = playback.currentTrack
    val lrcLines = playback.lrcLines
    val staticLyrics = playback.staticLyrics

    Column(
        modifier = Modifier
            .fillMaxSize()
            .metroScreenBackground()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Subtle top header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.onBackground
                )
            }
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = track?.title ?: "lyrics",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!track?.artist.isNullOrBlank()) {
                    Text(
                        text = track?.artist.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onBackgroundMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        when {
            lrcLines.isNotEmpty() -> {
                val positionMs by positionMsFlow.collectAsState()
                val activeIdx = remember(lrcLines, positionMs) {
                    LrcParser.activeLineIndex(lrcLines, positionMs)
                }
                val listState = rememberLazyListState()
                val motionConfig = LocalMetroMotionConfig.current
                val animationsActive = LocalMetroAnimationsEnabled.current && motionConfig.enabled
                var manualScrollPauseUntilMs by remember { mutableLongStateOf(0L) }
                var isUserDragging by remember { mutableStateOf(false) }
                var userScrollActive by remember { mutableStateOf(false) }

                LaunchedEffect(listState) {
                    listState.interactionSource.interactions.collect { interaction ->
                        when (interaction) {
                            is DragInteraction.Start -> {
                                isUserDragging = true
                                userScrollActive = true
                                manualScrollPauseUntilMs = System.currentTimeMillis() + 4000L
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

                LaunchedEffect(activeIdx, animationsActive) {
                    if (activeIdx >= 0 && !userScrollActive && System.currentTimeMillis() >= manualScrollPauseUntilMs) {
                        val viewportHeight = listState.layoutInfo.viewportSize.height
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
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 240.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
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
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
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
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "no lyrics found",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.onBackgroundMuted
                        )
                        if (track != null) {
                            MetroButton(
                                text = "import .lrc",
                                onClick = onImportLrc
                            )
                        }
                    }
                }
            }
        }
    }
}
