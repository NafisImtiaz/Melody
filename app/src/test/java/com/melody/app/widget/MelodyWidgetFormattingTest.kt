package com.melody.app.widget

import com.google.common.truth.Truth.assertThat
import com.melody.app.ui.metro.MetroThemeMode
import org.junit.Test

class MelodyWidgetFormattingTest {

    @Test
    fun formatWidgetDuration_formatsMinutesSecondsAndHours() {
        assertThat(MelodyWidgetFormatting.formatWidgetDuration(0L)).isEmpty()
        assertThat(MelodyWidgetFormatting.formatWidgetDuration(-1000L)).isEmpty()
        assertThat(MelodyWidgetFormatting.formatWidgetDuration(5_000L)).isEqualTo("0:05")
        assertThat(MelodyWidgetFormatting.formatWidgetDuration(250_000L)).isEqualTo("4:10")
        assertThat(MelodyWidgetFormatting.formatWidgetDuration(3_661_000L)).isEqualTo("1:01:01")
    }

    @Test
    fun computeContrastOnAccentArgb_selectsBlackForLightAccentsAndWhiteForDarkAccents() {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        // Metro Cyan (#1BA1E2) and Cobalt (#0050EF) -> white text
        assertThat(MelodyWidgetFormatting.computeContrastOnAccentArgb(0xFF1BA1E2.toInt())).isEqualTo(white)
        assertThat(MelodyWidgetFormatting.computeContrastOnAccentArgb(0xFF0050EF.toInt())).isEqualTo(white)
        // Metro Yellow (#E3C800) and Peach Fuzz (#FFBE98) -> black text
        assertThat(MelodyWidgetFormatting.computeContrastOnAccentArgb(0xFFE3C800.toInt())).isEqualTo(black)
        assertThat(MelodyWidgetFormatting.computeContrastOnAccentArgb(0xFFFFBE98.toInt())).isEqualTo(black)
    }

    @Test
    fun resolveWidgetPalette_respectsAmoledDarkLightAndSystemModes() {
        val accent = 0xFF1BA1E2.toInt()

        val amoled = MelodyWidgetFormatting.resolveWidgetPalette(
            themeMode = MetroThemeMode.DARK,
            amoledPureBlack = true,
            accentArgb = accent,
            isSystemDark = false
        )
        assertThat(amoled.isDark).isTrue()
        assertThat(amoled.backgroundArgb).isEqualTo(0xFF000000.toInt())

        val elevatedDark = MelodyWidgetFormatting.resolveWidgetPalette(
            themeMode = MetroThemeMode.DARK,
            amoledPureBlack = false,
            accentArgb = accent,
            isSystemDark = false
        )
        assertThat(elevatedDark.isDark).isTrue()
        assertThat(elevatedDark.backgroundArgb).isEqualTo(0xFF121212.toInt())

        val light = MelodyWidgetFormatting.resolveWidgetPalette(
            themeMode = MetroThemeMode.LIGHT,
            amoledPureBlack = true,
            accentArgb = accent,
            isSystemDark = true
        )
        assertThat(light.isDark).isFalse()
        assertThat(light.backgroundArgb).isEqualTo(0xFFFFFFFF.toInt())

        val followSystemLight = MelodyWidgetFormatting.resolveWidgetPalette(
            themeMode = MetroThemeMode.SYSTEM,
            amoledPureBlack = true,
            accentArgb = accent,
            isSystemDark = false
        )
        assertThat(followSystemLight.isDark).isFalse()
        assertThat(followSystemLight.backgroundArgb).isEqualTo(0xFFFFFFFF.toInt())
    }
}
