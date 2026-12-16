package com.melody.app.ui.metro

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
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
    val motionConfig = LocalMetroMotionConfig.current
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(motionConfig.scaleDuration(220), easing = MetroTurnstileEaseOut),
        label = "trueSourceDropdownArrow"
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = "TrueSource output",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
            color = colors.onBackground
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        2.dp,
                        if (expanded) colors.accent else colors.onBackground,
                        RectangleShape
                    )
                    .clickable { expanded = !expanded }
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
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Expand TrueSource output",
                    tint = colors.onBackground,
                    modifier = Modifier.graphicsLayer { rotationZ = arrowRotation }
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(
                    tween(motionConfig.scaleDuration(220), easing = MetroTurnstileEaseOut)
                ) + fadeIn(tween(motionConfig.scaleDuration(180))),
                exit = shrinkVertically(tween(motionConfig.scaleDuration(180))) +
                    fadeOut(tween(motionConfig.scaleDuration(140)))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(2.dp, colors.accent, RectangleShape)
                        .background(colors.surface)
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
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSelected) colors.accent else Color.Transparent)
                                .clickable(enabled = !isDirectUsbUnsupported) {
                                    expanded = false
                                    if (!isDirectUsbUnsupported) {
                                        onSelectMode(mode)
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = when {
                                    isDirectUsbUnsupported -> colors.onBackgroundMuted.copy(alpha = 0.5f)
                                    isSelected -> colors.onAccent
                                    else -> colors.onBackground
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = optionSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    isDirectUsbUnsupported -> colors.onBackgroundMuted.copy(alpha = 0.45f)
                                    isSelected -> colors.onAccent.copy(alpha = 0.85f)
                                    else -> colors.onBackgroundMuted
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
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
