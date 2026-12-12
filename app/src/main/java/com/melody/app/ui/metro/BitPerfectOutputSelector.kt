package com.melody.app.ui.metro

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.melody.app.audio.BitPerfectOutputMode

@Composable
fun BitPerfectOutputSelector(
    selectedMode: BitPerfectOutputMode,
    onSelectMode: (BitPerfectOutputMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMetroColors.current
    var expanded by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = "bit-perfect output",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onBackgroundMuted
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        2.dp,
                        if (expanded) colors.accent else colors.border,
                        RectangleShape
                    )
                    .background(colors.surfaceElevated)
                    .clickable { expanded = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(
                    text = selectedMode.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "Expand bit-perfect output",
                    tint = colors.onBackgroundMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                shape = RectangleShape,
                containerColor = colors.surfaceElevated,
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .border(1.dp, colors.border, RectangleShape)
            ) {
                BitPerfectOutputMode.entries.forEach { mode ->
                    val isDirectUsbUnsupported = mode == BitPerfectOutputMode.DIRECT_USB &&
                        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                    val isSelected = selectedMode == mode
                    val optionSubtitle = if (isDirectUsbUnsupported) {
                        "requires android 10+"
                    } else {
                        mode.subtitle
                    }
                    DropdownMenuItem(
                        enabled = !isDirectUsbUnsupported,
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = when {
                                        isDirectUsbUnsupported -> colors.onBackgroundMuted.copy(alpha = 0.5f)
                                        isSelected -> colors.accent
                                        else -> colors.onBackground
                                    }
                                )
                                Text(
                                    text = optionSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onBackgroundMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        onClick = {
                            expanded = false
                            if (!isDirectUsbUnsupported) {
                                onSelectMode(mode)
                            }
                        }
                    )
                }
            }
        }

        Text(
            text = selectedMode.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onBackgroundMuted
        )
    }
}
