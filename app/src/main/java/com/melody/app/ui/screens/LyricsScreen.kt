package com.melody.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.melody.app.ui.metro.metroScreenBackground
import com.melody.app.ui.viewmodel.PlaybackUiState
import kotlinx.coroutines.flow.StateFlow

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

                LaunchedEffect(listState.isScrollInProgress) {
                    if (listState.isScrollInProgress) {
                        manualScrollPauseUntilMs = System.currentTimeMillis() + 4000L
                    }
                }

                LaunchedEffect(activeIdx, animationsActive) {
                    if (activeIdx >= 0 && System.currentTimeMillis() >= manualScrollPauseUntilMs) {
                        val viewportHeight = listState.layoutInfo.viewportSize.height
                        val itemHeight = listState.layoutInfo.visibleItemsInfo
                            .firstOrNull { it.index == activeIdx }?.size ?: 80
                        val centerOffset = ((viewportHeight - itemHeight) / 2).coerceAtLeast(0)
                        if (animationsActive) {
                            listState.animateScrollToItem(activeIdx, scrollOffset = -centerOffset)
                        } else {
                            listState.scrollToItem(activeIdx, scrollOffset = -centerOffset)
                        }
                    }
                }

                val syncedStyle = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Light,
                    lineHeight = 34.sp
                )

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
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
                            color = if (isActive) {
                                colors.accent
                            } else {
                                colors.onBackground.copy(alpha = 0.35f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSeek(line.timeMs) }
                                .padding(vertical = 2.dp)
                        )
                    }
                }
            }

            staticLyrics.isNotEmpty() -> {
                val staticStyle = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Light,
                    lineHeight = 32.sp
                )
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
