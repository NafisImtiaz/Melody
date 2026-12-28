package com.melody.app.data

import com.google.common.truth.Truth.assertThat
import com.melody.app.audio.DspConfig
import com.melody.app.audio.EqBandConfig
import com.melody.app.audio.EqFilterType
import com.melody.app.data.parser.ParametricEqPreset
import com.melody.app.ui.viewmodel.DeviceDspProfile
import org.junit.Test

class EqPresetRepositoryTest {

    @Test
    fun serializeAndDeserializeBands_roundTripPreservesFieldsAndClampsGain() {
        val input = listOf(
            EqBandConfig(0, 31f, 6.5f, 1.41f, EqFilterType.LOW_SHELF, enabled = true),
            EqBandConfig(1, 250f, -15f, 1.2f, EqFilterType.PEAKING, enabled = false),
            EqBandConfig(2, 8000f, 18f, 0.71f, EqFilterType.HIGH_SHELF, enabled = true)
        )

        val serialized = EqPresetRepository.serializeBands(input)
        val restored = EqPresetRepository.deserializeBands(serialized)

        assertThat(restored).hasSize(3)
        assertThat(restored[0]).isEqualTo(input[0])
        assertThat(restored[1]).isEqualTo(
            EqBandConfig(1, 250f, -12f, 1.2f, EqFilterType.PEAKING, enabled = false)
        )
        assertThat(restored[2]).isEqualTo(
            EqBandConfig(2, 8000f, 12f, 0.71f, EqFilterType.HIGH_SHELF, enabled = true)
        )
    }

    @Test
    fun deserializeBands_skipsMalformedTokensAndFallsBackForUnknownFilter() {
        val raw = "100,3.5,1.0,UNKNOWN_TYPE,1;bad_token;2000,-2.0,0.8,HIGH_SHELF"
        val restored = EqPresetRepository.deserializeBands(raw)

        assertThat(restored).hasSize(2)
        assertThat(restored[0].type).isEqualTo(EqFilterType.PEAKING)
        assertThat(restored[0].enabled).isTrue()
        assertThat(restored[1].frequencyHz).isEqualTo(2000f)
        assertThat(restored[1].gainDb).isEqualTo(-2.0f)
        assertThat(restored[1].type).isEqualTo(EqFilterType.HIGH_SHELF)
        assertThat(restored[1].enabled).isTrue()
    }

    @Test
    fun serializeAndDeserializeParametricBandsJson_roundTripAndClamping() {
        val bands = listOf(
            EqBandConfig(0, 60f, 4.5f, 0.71f, EqFilterType.LOW_SHELF, enabled = true),
            EqBandConfig(1, 80f, 6.0f, 0.71f, EqFilterType.LOW_CUT, enabled = true),
            EqBandConfig(2, 3200f, -4.25f, 2.4f, EqFilterType.PEAKING, enabled = false),
            EqBandConfig(3, 12000f, 2.0f, 0.71f, EqFilterType.HIGH_SHELF, enabled = true)
        )

        val json = EqPresetRepository.serializeParametricBandsJson(bands)
        val restored = EqPresetRepository.deserializeParametricBandsJson(json)

        assertThat(restored).hasSize(4)
        assertThat(restored[0]).isEqualTo(bands[0])
        // LOW_CUT does not support gain so deserialized gainDb must be 0f
        assertThat(restored[1]).isEqualTo(bands[1].copy(gainDb = 0f))
        assertThat(restored[2]).isEqualTo(bands[2])
        assertThat(restored[3]).isEqualTo(bands[3])
    }

    @Test
    fun deserializeParametricBandsJson_malformedReturnsEmptyAndCapsAtMaxBands() {
        assertThat(EqPresetRepository.deserializeParametricBandsJson("not-json")).isEmpty()

        val tooMany = (0 until DspConfig.MAX_EQ_BANDS + 5).map { idx ->
            EqBandConfig(idx, 100f + idx * 50f, 1.0f, 1.0f, EqFilterType.PEAKING, true)
        }
        val json = EqPresetRepository.serializeParametricBandsJson(tooMany)
        val restored = EqPresetRepository.deserializeParametricBandsJson(json)
        assertThat(restored).hasSize(DspConfig.MAX_EQ_BANDS)
    }

    @Test
    fun serializeAndDeserializeParametricPresetsJson_roundTripFiltersBuiltIns() {
        val builtIn = ParametricEqPreset(
            id = "builtin_flat",
            name = "flat",
            preAmpDb = 0f,
            bands = DspConfig.defaultParametricBands(),
            isBuiltIn = true
        )
        val userPreset = ParametricEqPreset(
            id = "user_1",
            name = "hd600 target",
            preAmpDb = -3.5f,
            bands = listOf(
                EqBandConfig(0, 105f, 3.5f, 0.71f, EqFilterType.LOW_SHELF, true),
                EqBandConfig(1, 3000f, -2.0f, 1.8f, EqFilterType.PEAKING, true)
            ),
            isBuiltIn = false
        )

        val json = EqPresetRepository.serializeParametricPresetsJson(listOf(builtIn, userPreset))
        val restored = EqPresetRepository.deserializeParametricPresetsJson(json)

        assertThat(restored).containsExactly(userPreset)
        assertThat(EqPresetRepository.deserializeParametricPresetsJson("invalid")).isEmpty()
    }

    @Test
    fun serializeAndParseDeviceProfilesJson_roundTripAndBlankHandling() {
        val serializedBands = EqPresetRepository.serializeBands(DspConfig.defaultEqBands())
        val profiles = linkedMapOf(
            "usb:fiio-ka13" to DeviceDspProfile(
                deviceKey = "usb:fiio-ka13",
                label = "Warm Bass",
                eqEnabled = true,
                bandsSerialized = serializedBands,
                preAmpDb = -2.5f,
                crossfeedEnabled = true,
                crossfeedLevel = 0.4f,
                balance = -0.1f
            ),
            "bt:sony-xm5" to DeviceDspProfile(
                deviceKey = "bt:sony-xm5",
                label = "Vocal",
                eqEnabled = false,
                bandsSerialized = "",
                preAmpDb = 0f,
                crossfeedEnabled = false,
                crossfeedLevel = 0.35f,
                balance = 0.25f
            )
        )

        val json = EqPresetRepository.serializeDeviceProfilesJson(profiles)
        val restored = EqPresetRepository.parseDeviceProfilesJson(json)

        assertThat(restored).isEqualTo(profiles)
        assertThat(EqPresetRepository.parseDeviceProfilesJson("")).isEmpty()
        assertThat(EqPresetRepository.parseDeviceProfilesJson("not-json")).isEmpty()
    }
}
