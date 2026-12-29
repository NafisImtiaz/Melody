package com.melody.app.data

import com.google.common.truth.Truth.assertThat
import com.melody.app.audio.AudioDecoderPriority
import com.melody.app.audio.DspConfig
import com.melody.app.audio.EqBandConfig
import com.melody.app.audio.EqFilterType
import com.melody.app.audio.EqMode
import com.melody.app.data.parser.ParametricEqPreset
import com.melody.app.ui.metro.CollectionScrollbarPosition
import com.melody.app.ui.metro.MetroAccent
import com.melody.app.ui.metro.MetroAnimationType
import com.melody.app.ui.metro.MetroStartupTab
import com.melody.app.ui.metro.MetroThemeMode
import com.melody.app.ui.metro.NowPlayingControlStyle
import com.melody.app.ui.metro.Wp10ButtonPlacement
import com.melody.app.ui.viewmodel.DeviceDspProfile
import org.json.JSONObject
import org.junit.Test

class BackupRepositoryTest {

    @Test
    fun buildAndParseAppSettingsBackupJson_roundTripsAllFields() {
        val dsp = DspConfig(
            eqEnabled = true,
            eqMode = EqMode.PARAMETRIC,
            bands = DspConfig.defaultEqBands().mapIndexed { idx, b ->
                if (idx == 0) b.copy(gainDb = 3.5f) else b
            },
            preAmpDb = -2.0f,
            parametricBands = listOf(
                EqBandConfig(0, 80f, 4.0f, 0.71f, EqFilterType.LOW_SHELF, true),
                EqBandConfig(1, 3000f, -2.5f, 1.5f, EqFilterType.PEAKING, true)
            ),
            parametricPreAmpDb = -3.0f,
            autoPreAmpEnabled = false,
            crossfeedEnabled = true,
            crossfeedLevel = 0.45f,
            balance = 0.2f,
            monoDownmixEnabled = true,
            softLimiterEnabled = false
        )
        val userPreset = ParametricEqPreset(
            id = "user_42",
            name = "studio",
            preAmpDb = -1.5f,
            bands = dsp.parametricBands,
            isBuiltIn = false
        )
        val deviceProfiles = mapOf(
            "usb:dac" to DeviceDspProfile(
                deviceKey = "usb:dac",
                label = "Studio",
                eqEnabled = true,
                bandsSerialized = EqPresetRepository.serializeBands(dsp.bands),
                preAmpDb = -2.0f,
                crossfeedEnabled = true,
                crossfeedLevel = 0.45f,
                balance = 0.2f
            )
        )

        val snapshot = AppSettingsBackupSnapshot(
            themeMode = MetroThemeMode.DARK,
            accent = MetroAccent.CYAN,
            customAccentHex = "#12AB34",
            savedCustomAccents = listOf("#12AB34", "#FF00AA"),
            amoledPureBlack = true,
            albumGradientEnabled = false,
            artistWatermarkEnabled = false,
            animationType = MetroAnimationType.TURNSTILE,
            startupTab = MetroStartupTab.COLLECTION,
            nowPlayingControlStyle = NowPlayingControlStyle.WINDOWS_PHONE_10,
            wp10ButtonPlacement = Wp10ButtonPlacement.MIDDLE,
            showAudioQualityBadge = true,
            keepScreenOn = true,
            showRemainingTime = true,
            hiddenCollectionItems = setOf("genres", "folders"),
            scrollbarPosition = CollectionScrollbarPosition.LEFT,
            decoderPriority = AudioDecoderPriority.FFMPEG,
            dspConfig = dsp,
            activeParametricPresetName = "studio",
            userParametricPresets = listOf(userPreset),
            activePresetName = "Studio",
            deviceProfiles = deviceProfiles
        )

        val json = BackupRepository.buildAppSettingsBackupJson(snapshot)
        val parsed = BackupRepository.parseAppSettingsBackupJson(
            JSONObject(json.toString()),
            DspConfig()
        )

        assertThat(parsed.themeMode).isEqualTo(MetroThemeMode.DARK)
        assertThat(parsed.accent).isEqualTo(MetroAccent.CYAN)
        assertThat(parsed.customAccentHex).isEqualTo("#12AB34")
        assertThat(parsed.savedCustomAccents).containsExactly("#12AB34", "#FF00AA").inOrder()
        assertThat(parsed.amoledPureBlack).isTrue()
        assertThat(parsed.albumGradientEnabled).isFalse()
        assertThat(parsed.artistWatermarkEnabled).isFalse()
        assertThat(parsed.animationType).isEqualTo(MetroAnimationType.TURNSTILE)
        assertThat(parsed.startupTab).isEqualTo(MetroStartupTab.COLLECTION)
        assertThat(parsed.nowPlayingControlStyle).isEqualTo(NowPlayingControlStyle.WINDOWS_PHONE_10)
        assertThat(parsed.wp10ButtonPlacement).isEqualTo(Wp10ButtonPlacement.MIDDLE)
        assertThat(parsed.showAudioQualityBadge).isTrue()
        assertThat(parsed.keepScreenOn).isTrue()
        assertThat(parsed.showRemainingTime).isTrue()
        assertThat(parsed.hiddenCollectionItems).containsExactly("genres", "folders")
        assertThat(parsed.scrollbarPosition).isEqualTo(CollectionScrollbarPosition.LEFT)
        assertThat(parsed.decoderPriority).isEqualTo(AudioDecoderPriority.FFMPEG)
        assertThat(parsed.hasActivePresetName).isTrue()
        assertThat(parsed.activePresetName).isEqualTo("Studio")
        assertThat(parsed.hasPeqActivePreset).isTrue()
        assertThat(parsed.peqActivePreset).isEqualTo("studio")
        assertThat(parsed.peqSavedPresets).containsExactly(userPreset)
        assertThat(parsed.dspConfig.eqEnabled).isTrue()
        assertThat(parsed.dspConfig.eqMode).isEqualTo(EqMode.PARAMETRIC)
        assertThat(parsed.dspConfig.preAmpDb).isEqualTo(-2.0f)
        assertThat(parsed.dspConfig.parametricPreAmpDb).isEqualTo(-3.0f)
        assertThat(parsed.dspConfig.parametricBands).isEqualTo(dsp.parametricBands)
        assertThat(parsed.dspConfig.crossfeedEnabled).isTrue()
        assertThat(parsed.dspConfig.crossfeedLevel).isEqualTo(0.45f)
        assertThat(parsed.dspConfig.balance).isEqualTo(0.2f)
        assertThat(parsed.dspConfig.monoDownmixEnabled).isTrue()
        assertThat(parsed.dspConfig.softLimiterEnabled).isFalse()
        assertThat(parsed.deviceProfiles).isEqualTo(deviceProfiles)
    }

    @Test
    fun parseAppSettingsBackupJson_preservesExistingDecoderPriorityWhenMissingFromLegacyBackups() {
        val legacyJson = JSONObject().apply {
            put("themeMode", "LIGHT")
            put("animationType", "TURNSTILE_WHOLE_PAGE")
        }

        val parsed = BackupRepository.parseAppSettingsBackupJson(legacyJson, DspConfig())

        assertThat(parsed.themeMode).isEqualTo(MetroThemeMode.LIGHT)
        assertThat(parsed.animationType).isEqualTo(MetroAnimationType.TURNSTILE)
        assertThat(parsed.decoderPriority).isNull()
        assertThat(parsed.hasActivePresetName).isFalse()
    }
}
