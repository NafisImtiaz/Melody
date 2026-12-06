package com.melody.app.ui.metro

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.melody.app.data.db.PlaylistEntity
import com.melody.app.data.db.TrackEntity

data class MetroMenuOption(
    val label: String,
    val onClick: () -> Unit
)

@Composable
fun MetroContextActionMenu(
    title: String,
    subtitle: String? = null,
    options: List<MetroMenuOption>,
    onDismiss: () -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val itemStyle = MaterialTheme.typography.titleLarge.copy(
        fontSize = 20.sp,
        fontWeight = FontWeight.Light
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .metroSwivelEntrance(enabled = motionConfig.enabled)
                .border(2.dp, colors.accent)
                .background(colors.background)
                .padding(20.dp)
        ) {
            Text(
                text = title.lowercase(),
                style = MaterialTheme.typography.titleMedium,
                color = colors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackgroundMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))
            options.forEach { option ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            option.onClick()
                        }
                        .padding(vertical = 13.dp)
                ) {
                    Text(
                        text = option.label.lowercase(),
                        style = itemStyle,
                        color = colors.onBackground
                    )
                }
            }
        }
    }
}

@Composable
fun MetroAddToPlaylistDialog(
    playlists: List<PlaylistEntity>,
    trackCountLabel: String,
    onSelectPlaylist: (PlaylistEntity) -> Unit,
    onCreateNewPlaylist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    var newName by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .metroSwivelEntrance(enabled = motionConfig.enabled)
                .border(2.dp, colors.accent)
                .background(colors.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "add $trackCountLabel to playlist",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground
            )

            if (playlists.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(playlists, key = { it.id }) { pl ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceElevated)
                                .clickable {
                                    onSelectPlaylist(pl)
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                placeholder = { Text("or create new playlist") },
                singleLine = true,
                shape = RectangleShape,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MetroButton(
                    text = "cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                MetroButton(
                    text = "create & add",
                    accent = true,
                    enabled = newName.isNotBlank(),
                    onClick = {
                        onCreateNewPlaylist(newName.trim())
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun MetroTrackInfoDialog(
    track: TrackEntity,
    onDismiss: () -> Unit
) {
    val colors = LocalMetroColors.current
    val motionConfig = LocalMetroMotionConfig.current
    val totalSec = (track.durationMs / 1000L).coerceAtLeast(0L)
    val durText = "%d:%02d".format(totalSec / 60L, totalSec % 60L)
    val rows = remember(track) {
        listOf(
            "Title" to track.title,
            "Artist" to track.artist,
            "Album" to track.album,
            "Format" to "${track.format} · ${track.bitDepth}-bit / ${track.sampleRateHz / 1000f} kHz",
            "Bitrate" to if (track.bitrateKbps > 0) "${track.bitrateKbps} kbps" else "Lossless / VBR",
            "Duration" to durText,
            "Folder" to track.folderPath
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .metroSwivelEntrance(enabled = motionConfig.enabled)
                .border(2.dp, colors.accent)
                .background(colors.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "track info",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground
            )
            rows.forEach { (k, v) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(k.uppercase(), style = MaterialTheme.typography.labelMedium, color = colors.accent)
                    Text(v, style = MaterialTheme.typography.bodyMedium, color = colors.onBackground)
                }
            }
            MetroButton(
                text = "close",
                accent = true,
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
