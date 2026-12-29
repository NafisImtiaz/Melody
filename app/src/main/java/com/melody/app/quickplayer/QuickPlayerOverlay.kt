package com.melody.app.quickplayer

import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.melody.app.ui.metro.LocalMetroAnimationsEnabled
import com.melody.app.ui.metro.LocalMetroColors
import com.melody.app.ui.metro.LocalMetroMotionConfig
import com.melody.app.ui.metro.MetroEaseOut
import com.melody.app.ui.metro.MetroEyebrowStyle
import com.melody.app.ui.metro.MetroSlider
import com.melody.app.ui.metro.NowPlayingControlStyle
import com.melody.app.ui.metro.metroTilt
import com.melody.app.ui.metro.rememberIsCompactLandscape

@Composable
fun QuickPlayerOverlay(
    uiState: QuickPlayerUiState,
    controlStyle: NowPlayingControlStyle,
    onToggleExpand: () -> Unit,
    onClose: () -> Unit,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBack10: () -> Unit,
    onSeekForward10: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenInMelody: () -> Unit
) {
    val colors = LocalMetroColors.current
    val animationsEnabled = LocalMetroAnimationsEnabled.current
    val motionConfig = LocalMetroMotionConfig.current
    val isCompactLandscape = rememberIsCompactLandscape()
    val expandAnimMs = motionConfig.scaleDuration(220)

    val scrimInteractionSource = remember { MutableInteractionSource() }
    val cardInteractionSource = remember { MutableInteractionSource() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = scrimInteractionSource,
                indication = null,
                onClick = onDismiss
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        val cardSizeModifier = if (animationsEnabled && expandAnimMs > 0) {
            Modifier.animateContentSize(
                animationSpec = tween(durationMillis = expandAnimMs, easing = MetroEaseOut)
            )
        } else {
            Modifier
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (isCompactLandscape) 560.dp else 420.dp)
                .background(colors.background, RectangleShape)
                .border(1.dp, colors.border, RectangleShape)
                .clickable(
                    interactionSource = cardInteractionSource,
                    indication = null,
                    onClick = {}
                )
        ) {
            // 3dp solid accent top bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(colors.accent, RectangleShape)
            )

            // Header row
            QuickPlayerHeader(
                isExpanded = uiState.isExpanded,
                onToggleExpand = onToggleExpand,
                onClose = onClose
            )

            // 1dp hairline divider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.border, RectangleShape)
            )

            // Body (scrollable in landscape or constrained heights so nothing clips)
            val bodyScrollState = rememberScrollState()
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(bodyScrollState)
                    .then(cardSizeModifier)
                    .padding(16.dp)
            ) {
                val meta = uiState.metadata
                if (uiState.errorMessage != null && meta == null) {
                    Text(
                        text = uiState.errorMessage,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onBackgroundMuted
                    )
                } else if (isCompactLandscape) {
                    QuickPlayerLandscapeBody(
                        uiState = uiState,
                        controlStyle = controlStyle,
                        onTogglePlayPause = onTogglePlayPause,
                        onSeekBack10 = onSeekBack10,
                        onSeekForward10 = onSeekForward10,
                        onSeekTo = onSeekTo
                    )
                } else {
                    if (uiState.isExpanded) {
                        QuickPlayerExpandedMetadata(uiState = uiState)
                    } else {
                        QuickPlayerCompactMetadata(uiState = uiState)
                    }

                    QuickPlayerScrubberSection(
                        positionMs = uiState.positionMs,
                        durationMs = uiState.durationMs,
                        enabled = uiState.errorMessage == null && uiState.durationMs > 0L,
                        onSeekTo = onSeekTo
                    )

                    QuickPlayerTransportRow(
                        isPlaying = uiState.isPlaying,
                        controlStyle = controlStyle,
                        enabled = uiState.errorMessage == null && !uiState.isLoading,
                        onSeekBack10 = onSeekBack10,
                        onTogglePlayPause = onTogglePlayPause,
                        onSeekForward10 = onSeekForward10
                    )

                    if (uiState.errorMessage != null) {
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.accent
                        )
                    }
                }
            }

            // Bottom 1dp hairline + Full-width "OPEN IN MELODY" action bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.border, RectangleShape)
            )
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface, RectangleShape)
                    .metroTilt(
                        enabled = uiState.errorMessage == null,
                        maxTiltDegrees = 4f,
                        onClick = onOpenInMelody
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "OPEN IN MELODY",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (uiState.errorMessage == null) colors.onBackground else colors.onBackgroundDisabled
                )
                Icon(
                    imageVector = Icons.Filled.NorthEast,
                    contentDescription = "Open in Melody",
                    tint = if (uiState.errorMessage == null) colors.accent else colors.onBackgroundDisabled,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickPlayerHeader(
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalMetroColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(colors.accent, RectangleShape)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "PLAYING FROM FILES",
                style = MetroEyebrowStyle,
                color = colors.onBackgroundMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .border(1.dp, colors.border, RectangleShape)
                    .metroTilt(maxTiltDegrees = 8f, onClick = onToggleExpand)
            ) {
                Icon(
                    imageVector = if (isExpanded) {
                        Icons.Filled.KeyboardArrowDown
                    } else {
                        Icons.Filled.KeyboardArrowUp
                    },
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                    tint = colors.onBackground,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .border(1.dp, colors.border, RectangleShape)
                    .metroTilt(maxTiltDegrees = 8f, onClick = onClose)
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close",
                    tint = colors.onBackground,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickPlayerCompactMetadata(uiState: QuickPlayerUiState) {
    val colors = LocalMetroColors.current
    val meta = uiState.metadata
    val title = meta?.title ?: if (uiState.isLoading) "loading..." else "Unknown Track"
    val artist = meta?.artist ?: if (uiState.isLoading) "" else "Unknown Artist"
    val specLine = meta?.compactSpecLine

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        QuickPlayerArtwork(
            bitmap = meta?.displayArtworkBitmap,
            albumArtUri = meta?.albumArtUri,
            size = 68.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (artist.isNotBlank()) {
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackgroundMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!specLine.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = specLine.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuickPlayerExpandedMetadata(uiState: QuickPlayerUiState) {
    val colors = LocalMetroColors.current
    val meta = uiState.metadata
    val title = meta?.title ?: if (uiState.isLoading) "loading..." else "Unknown Track"
    val artist = meta?.artist ?: if (uiState.isLoading) "" else "Unknown Artist"
    val cells = meta?.techSpecCells.orEmpty()

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            QuickPlayerArtwork(
                bitmap = meta?.displayArtworkBitmap,
                albumArtUri = meta?.albumArtUri,
                size = 196.dp
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (artist.isNotBlank()) {
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onBackgroundMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (cells.isNotEmpty()) {
            QuickPlayerTechSpecRow(cells = cells)
        }
    }
}

@Composable
private fun QuickPlayerLandscapeBody(
    uiState: QuickPlayerUiState,
    controlStyle: NowPlayingControlStyle,
    onTogglePlayPause: () -> Unit,
    onSeekBack10: () -> Unit,
    onSeekForward10: () -> Unit,
    onSeekTo: (Long) -> Unit
) {
    val colors = LocalMetroColors.current
    val meta = uiState.metadata
    val title = meta?.title ?: if (uiState.isLoading) "loading..." else "Unknown Track"
    val artist = meta?.artist ?: if (uiState.isLoading) "" else "Unknown Artist"
    val cells = meta?.techSpecCells.orEmpty()
    val specLine = meta?.compactSpecLine

    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        QuickPlayerArtwork(
            bitmap = meta?.displayArtworkBitmap,
            albumArtUri = meta?.albumArtUri,
            size = if (uiState.isExpanded) 144.dp else 108.dp
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onBackground,
                    maxLines = if (uiState.isExpanded) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (artist.isNotBlank()) {
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onBackgroundMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (uiState.isExpanded && cells.isNotEmpty()) {
                QuickPlayerTechSpecRow(cells = cells)
            } else if (!specLine.isNullOrBlank()) {
                Text(
                    text = specLine.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            QuickPlayerScrubberSection(
                positionMs = uiState.positionMs,
                durationMs = uiState.durationMs,
                enabled = uiState.errorMessage == null && uiState.durationMs > 0L,
                onSeekTo = onSeekTo
            )

            QuickPlayerTransportRow(
                isPlaying = uiState.isPlaying,
                controlStyle = controlStyle,
                enabled = uiState.errorMessage == null && !uiState.isLoading,
                onSeekBack10 = onSeekBack10,
                onTogglePlayPause = onTogglePlayPause,
                onSeekForward10 = onSeekForward10
            )

            if (uiState.errorMessage != null) {
                Text(
                    text = uiState.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.accent
                )
            }
        }
    }
}

@Composable
private fun QuickPlayerTechSpecRow(cells: List<TechSpecCell>) {
    val colors = LocalMetroColors.current
    val accentTint = colors.accent.copy(alpha = if (colors.isDark) 0.14f else 0.10f)

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        cells.forEach { cell ->
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .weight(1f)
                    .background(
                        color = if (cell.isAccent) accentTint else colors.surface,
                        shape = RectangleShape
                    )
                    .border(
                        width = 1.dp,
                        color = if (cell.isAccent) colors.accent else colors.border,
                        shape = RectangleShape
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = cell.label.lowercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onBackgroundMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = cell.value.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (cell.isAccent) colors.accent else colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuickPlayerArtwork(
    bitmap: Bitmap?,
    albumArtUri: String?,
    size: Dp
) {
    val colors = LocalMetroColors.current
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .background(colors.surface, RectangleShape)
            .border(1.dp, colors.border, RectangleShape)
    ) {
        Icon(
            imageVector = Icons.Filled.MusicNote,
            contentDescription = null,
            tint = colors.onBackgroundMuted,
            modifier = Modifier.size((size.value * 0.42f).dp.coerceIn(24.dp, 64.dp))
        )
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "Album artwork",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (!albumArtUri.isNullOrBlank()) {
            AsyncImage(
                model = albumArtUri,
                contentDescription = "Album artwork",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun QuickPlayerScrubberSection(
    positionMs: Long,
    durationMs: Long,
    enabled: Boolean,
    onSeekTo: (Long) -> Unit
) {
    val colors = LocalMetroColors.current
    val safeDuration = durationMs.coerceAtLeast(1L)
    val safePosition = positionMs.coerceIn(0L, safeDuration)

    Column(modifier = Modifier.fillMaxWidth()) {
        MetroSlider(
            value = if (durationMs > 0L) safePosition.toFloat() else 0f,
            onValueChange = { target ->
                if (enabled) {
                    onSeekTo(target.toLong())
                }
            },
            valueRange = 0f..safeDuration.toFloat(),
            enabled = enabled
        )
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = ExternalAudioFormatting.formatElapsedTime(positionMs),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onBackgroundMuted
            )
            Text(
                text = ExternalAudioFormatting.formatRemainingTime(positionMs, durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onBackgroundMuted
            )
        }
    }
}

@Composable
private fun QuickPlayerTransportRow(
    isPlaying: Boolean,
    controlStyle: NowPlayingControlStyle,
    enabled: Boolean,
    onSeekBack10: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekForward10: () -> Unit
) {
    val colors = LocalMetroColors.current
    val isWp10 = controlStyle == NowPlayingControlStyle.WINDOWS_PHONE_10
    val secondaryTint = if (enabled) colors.onBackground else colors.onBackgroundDisabled
    val primaryBg = if (enabled) colors.accent else colors.surfaceElevated
    val primaryTint = if (enabled) colors.onAccent else colors.onBackgroundDisabled

    Row(
        horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isWp10) {
            // WP10 sharp flat buttons
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 48.dp, height = 44.dp)
                    .background(colors.surface, RectangleShape)
                    .border(1.dp, colors.border, RectangleShape)
                    .metroTilt(enabled = enabled, maxTiltDegrees = 8f, onClick = onSeekBack10)
            ) {
                Icon(
                    imageVector = Icons.Filled.Replay10,
                    contentDescription = "Back 10 seconds",
                    tint = secondaryTint,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 64.dp, height = 48.dp)
                    .background(primaryBg, RectangleShape)
                    .metroTilt(enabled = enabled, maxTiltDegrees = 8f, onClick = onTogglePlayPause)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = primaryTint,
                    modifier = Modifier.size(28.dp)
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 48.dp, height = 44.dp)
                    .background(colors.surface, RectangleShape)
                    .border(1.dp, colors.border, RectangleShape)
                    .metroTilt(enabled = enabled, maxTiltDegrees = 8f, onClick = onSeekForward10)
            ) {
                Icon(
                    imageVector = Icons.Filled.Forward10,
                    contentDescription = "Forward 10 seconds",
                    tint = secondaryTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            // WP8.1 outlined secondary circles + solid accent Play/Pause circle
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .border(
                        width = 2.dp,
                        color = if (enabled) colors.onBackgroundMuted else colors.onBackgroundDisabled,
                        shape = CircleShape
                    )
                    .metroTilt(enabled = enabled, maxTiltDegrees = 8f, onClick = onSeekBack10)
            ) {
                Icon(
                    imageVector = Icons.Filled.Replay10,
                    contentDescription = "Back 10 seconds",
                    tint = secondaryTint,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .background(primaryBg, CircleShape)
                    .metroTilt(enabled = enabled, maxTiltDegrees = 8f, onClick = onTogglePlayPause)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = primaryTint,
                    modifier = Modifier.size(28.dp)
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .border(
                        width = 2.dp,
                        color = if (enabled) colors.onBackgroundMuted else colors.onBackgroundDisabled,
                        shape = CircleShape
                    )
                    .metroTilt(enabled = enabled, maxTiltDegrees = 8f, onClick = onSeekForward10)
            ) {
                Icon(
                    imageVector = Icons.Filled.Forward10,
                    contentDescription = "Forward 10 seconds",
                    tint = secondaryTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
