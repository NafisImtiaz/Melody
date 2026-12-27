package com.melody.app.widget

import com.melody.app.ui.metro.MetroThemeMode
import java.util.Locale
import kotlin.math.pow

data class WidgetPalette(
    val isDark: Boolean,
    val backgroundArgb: Int,
    val surfaceElevatedArgb: Int,
    val onBackgroundArgb: Int,
    val onBackgroundMutedArgb: Int,
    val dividerArgb: Int,
    val accentArgb: Int,
    val onAccentArgb: Int,
    val onAccentMutedArgb: Int
)

object MelodyWidgetFormatting {

    const val WIDGET_BACKGROUND_ALPHA_MASK = 0xBF000000.toInt() // 75% opacity (191/255)

    private const val COLOR_BLACK = 0xFF000000.toInt()
    private const val COLOR_WHITE = 0xFFFFFFFF.toInt()
    private const val COLOR_DARK_BG = 0xFF121212.toInt()
    private const val COLOR_AMOLED_ELEVATED = 0xFF1A1A1A.toInt()
    private const val COLOR_DARK_ELEVATED = 0xFF1E1E1E.toInt()
    private const val COLOR_LIGHT_ELEVATED = 0xFFEAEAEA.toInt()
    private const val COLOR_LIGHT_TEXT = 0xFF111111.toInt()
    private const val COLOR_DARK_MUTED = 0xA6FFFFFF.toInt()
    private const val COLOR_LIGHT_MUTED = 0xA6111111.toInt()
    private const val COLOR_DARK_DIVIDER = 0x26FFFFFF
    private const val COLOR_LIGHT_DIVIDER = 0x1F111111

    fun formatWidgetDuration(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    /**
     * Matches Compose [com.melody.app.ui.metro.contrastOnColor] (`luminance() > 0.52f`)
     * using WCAG sRGB relative luminance so widget tiles match in-app accent contrast.
     */
    fun computeContrastOnAccentArgb(accentArgb: Int): Int {
        val r = linearizeSrgb(((accentArgb ushr 16) and 0xFF) / 255.0)
        val g = linearizeSrgb(((accentArgb ushr 8) and 0xFF) / 255.0)
        val b = linearizeSrgb((accentArgb and 0xFF) / 255.0)
        val luminance = (0.2126 * r + 0.7152 * g + 0.0722 * b).toFloat()
        return if (luminance > 0.52f) COLOR_BLACK else COLOR_WHITE
    }

    fun applyBackgroundOpacity(argb: Int): Int =
        WIDGET_BACKGROUND_ALPHA_MASK or (argb and 0x00FFFFFF)

    fun resolveWidgetPalette(
        themeMode: MetroThemeMode,
        amoledPureBlack: Boolean,
        accentArgb: Int,
        isSystemDark: Boolean
    ): WidgetPalette {
        val isDark = when (themeMode) {
            MetroThemeMode.DARK -> true
            MetroThemeMode.LIGHT -> false
            MetroThemeMode.SYSTEM -> isSystemDark
        }
        val bg = applyBackgroundOpacity(
            when {
                !isDark -> COLOR_WHITE
                amoledPureBlack -> COLOR_BLACK
                else -> COLOR_DARK_BG
            }
        )
        val elevated = when {
            !isDark -> COLOR_LIGHT_ELEVATED
            amoledPureBlack -> COLOR_AMOLED_ELEVATED
            else -> COLOR_DARK_ELEVATED
        }
        val opaqueAccent = (0xFF000000.toInt()) or (accentArgb and 0x00FFFFFF)
        val onAccent = computeContrastOnAccentArgb(opaqueAccent)
        val onAccentMuted = (0xCC000000.toInt()) or (onAccent and 0x00FFFFFF)

        return WidgetPalette(
            isDark = isDark,
            backgroundArgb = bg,
            surfaceElevatedArgb = elevated,
            onBackgroundArgb = if (isDark) COLOR_WHITE else COLOR_LIGHT_TEXT,
            onBackgroundMutedArgb = if (isDark) COLOR_DARK_MUTED else COLOR_LIGHT_MUTED,
            dividerArgb = if (isDark) COLOR_DARK_DIVIDER else COLOR_LIGHT_DIVIDER,
            accentArgb = opaqueAccent,
            onAccentArgb = onAccent,
            onAccentMutedArgb = onAccentMuted
        )
    }

    private fun linearizeSrgb(channel: Double): Double =
        if (channel <= 0.04045) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
}
