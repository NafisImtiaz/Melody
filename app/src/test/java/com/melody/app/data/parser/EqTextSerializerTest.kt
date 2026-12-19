package com.melody.app.data.parser

import com.google.common.truth.Truth.assertThat
import com.melody.app.audio.DspConfig
import com.melody.app.audio.EqBandConfig
import com.melody.app.audio.EqFilterType
import org.junit.Test

class EqTextSerializerTest {

    @Test
    fun exportAndParseRoundTrip_preservesPreAmpAndAllTenBandGains() {
        val gains = floatArrayOf(6.0f, 4.5f, 2.0f, -1.5f, -3.0f, 0.0f, 1.5f, 3.5f, 5.0f, -2.5f)
        val bands = DspConfig.defaultEqBands().mapIndexed { idx, b -> b.copy(gainDb = gains[idx]) }

        val exported = EqTextSerializer.exportToText(
            presetName = "My IEM",
            preAmpDb = -2.5f,
            bands = bands
        )
        assertThat(exported).contains("# Melody 10-Band EQ")
        assertThat(exported).contains("# Preset: My IEM")
        assertThat(exported).contains("Preamp: -2.5 dB")
        assertThat(exported).contains("1000 Hz: +0.0 dB")

        val parsed = EqTextSerializer.parseFromText(exported).getOrThrow()
        assertThat(parsed.preAmpDb).isWithin(0.01f).of(-2.5f)
        for (i in gains.indices) {
            assertThat(parsed.bandGains[i]).isWithin(0.01f).of(gains[i])
        }
    }

    @Test
    fun parseFromText_supportsAutoEqSpaceSeparatedFormat() {
        val raw = """
            # AutoEQ FixedBandEQ
            Preamp: -4.2 dB
            32 3.1
            64 -0.6
            125 1.2
            250 -2.0
            500 0.5
            1000 1.8
            2000 -1.1
            4000 2.4
            8000 -0.8
            16000 3.0
        """.trimIndent()

        val parsed = EqTextSerializer.parseFromText(raw).getOrThrow()
        assertThat(parsed.preAmpDb).isWithin(0.01f).of(-4.2f)
        assertThat(parsed.bandGains[0]).isWithin(0.01f).of(3.1f)
        assertThat(parsed.bandGains[1]).isWithin(0.01f).of(-0.6f)
        assertThat(parsed.bandGains[5]).isWithin(0.01f).of(1.8f)
        assertThat(parsed.bandGains[9]).isWithin(0.01f).of(3.0f)
    }

    @Test
    fun parseFromText_supportsGraphicEqInlineFormat() {
        val raw = "GraphicEQ: 31 3.0; 62 2.0; 1kHz -1.5; 16kHz 4.5"

        val parsed = EqTextSerializer.parseFromText(raw).getOrThrow()
        assertThat(parsed.preAmpDb).isWithin(0.01f).of(0f)
        assertThat(parsed.bandGains[0]).isWithin(0.01f).of(3.0f)
        assertThat(parsed.bandGains[1]).isWithin(0.01f).of(2.0f)
        assertThat(parsed.bandGains[5]).isWithin(0.01f).of(-1.5f)
        assertThat(parsed.bandGains[9]).isWithin(0.01f).of(4.5f)
    }

    @Test
    fun parseFromText_supportsEqualizerApoFilterLines() {
        val raw = """
            Preamp: -3.0 dB
            Filter 1: ON PK Fc 62 Hz Gain 3.0 dB Q 1.41
            Filter 2: OFF PK Fc 250 Hz Gain 8.0 dB Q 1.41
            Filter 3: ON PK Fc 4 kHz Gain -2.5 dB Q 1.41
        """.trimIndent()

        val parsed = EqTextSerializer.parseFromText(raw).getOrThrow()
        assertThat(parsed.preAmpDb).isWithin(0.01f).of(-3.0f)
        assertThat(parsed.bandGains[1]).isWithin(0.01f).of(3.0f)
        assertThat(parsed.bandGains[3]).isWithin(0.01f).of(0.0f) // OFF filter ignored
        assertThat(parsed.bandGains[7]).isWithin(0.01f).of(-2.5f)
    }

    @Test
    fun parseFromText_clampsOutOfRangeGainsStrictlyToPlusMinus12Db() {
        val raw = """
            Preamp: +18.0 dB
            31 Hz: +18.0 dB
            62 Hz: -20.0 dB
            1000: 15.5
        """.trimIndent()

        val parsed = EqTextSerializer.parseFromText(raw).getOrThrow()
        assertThat(parsed.preAmpDb).isEqualTo(12f)
        assertThat(parsed.bandGains[0]).isEqualTo(12f)
        assertThat(parsed.bandGains[1]).isEqualTo(-12f)
        assertThat(parsed.bandGains[5]).isEqualTo(12f)
    }

    @Test
    fun parseFromText_returnsFailureOnEmptyOrInvalidInput() {
        assertThat(EqTextSerializer.parseFromText("").isFailure).isTrue()
        assertThat(EqTextSerializer.parseFromText("   \n# comment only\n").isFailure).isTrue()
        assertThat(EqTextSerializer.parseFromText("not an eq file\nhello world").isFailure).isTrue()
    }

    @Test
    fun parametricExportAndParseRoundTrip_preservesAllSevenFilterTypesAndUpTo16Bands() {
        val bands = listOf(
            EqBandConfig(0, 60f, 4.5f, 0.71f, EqFilterType.LOW_SHELF, true),
            EqBandConfig(1, 80f, 0f, 0.71f, EqFilterType.LOW_CUT, true),
            EqBandConfig(2, 250f, -2.5f, 1.25f, EqFilterType.PEAKING, true),
            EqBandConfig(3, 1000f, 0f, 3.00f, EqFilterType.NOTCH, true),
            EqBandConfig(4, 2400f, 0f, 1.50f, EqFilterType.BAND_PASS, false),
            EqBandConfig(5, 8000f, 3.2f, 0.85f, EqFilterType.HIGH_SHELF, true),
            EqBandConfig(6, 16000f, 0f, 0.71f, EqFilterType.HIGH_CUT, true)
        )

        val exported = EqTextSerializer.exportParametricToText(
            presetName = "Studio Ref",
            preAmpDb = -6.8f,
            bands = bands
        )
        assertThat(exported).contains("# Melody Parametric EQ")
        assertThat(exported).contains("Preamp: -6.8 dB")
        assertThat(exported).contains("Filter 1: ON LS Fc 60 Hz Gain +4.5 dB Q 0.71")
        assertThat(exported).contains("Filter 5: OFF BP Fc 2400 Hz Q 1.50")

        val parsed = EqTextSerializer.parseParametricFromText(exported).getOrThrow()
        assertThat(parsed.preAmpDb).isWithin(0.01f).of(-6.8f)
        assertThat(parsed.bands).hasSize(7)
        bands.forEachIndexed { idx, expected ->
            val actual = parsed.bands[idx]
            assertThat(actual.type).isEqualTo(expected.type)
            assertThat(actual.enabled).isEqualTo(expected.enabled)
            assertThat(actual.frequencyHz).isWithin(0.1f).of(expected.frequencyHz)
            assertThat(actual.gainDb).isWithin(0.05f).of(expected.gainDb)
            assertThat(actual.q).isWithin(0.02f).of(expected.q)
        }
    }

    @Test
    fun parseParametricFromText_handlesAutoEqAliasesKhzAndCapsAt16Bands() {
        val raw = buildString {
            appendLine("Preamp: -5.4 dB")
            appendLine("Filter 1: ON LSC Fc 105 Hz Gain +4.2 dB Q 0.70")
            appendLine("Filter 2: ON HSC Fc 10 kHz Gain -2.1 dB Q 0.71")
            appendLine("Filter 3: ON HPQ Fc 30 Hz Q 0.71")
            appendLine("Filter 4: ON LPF Fc 18 kHz Q 0.71")
            appendLine("Filter 5: ON NOTCH Fc 6.5 kHz Q 4.00")
            appendLine("Filter 6: ON BPF Fc 1.5 kHz Q 2.00")
            for (i in 7..20) {
                appendLine("Filter $i: ON PK Fc ${100 * i} Hz Gain +1.0 dB Q 1.00")
            }
        }

        val parsed = EqTextSerializer.parseParametricFromText(raw).getOrThrow()
        assertThat(parsed.preAmpDb).isWithin(0.01f).of(-5.4f)
        assertThat(parsed.bands).hasSize(16)
        assertThat(parsed.bands[0].type).isEqualTo(EqFilterType.LOW_SHELF)
        assertThat(parsed.bands[1].type).isEqualTo(EqFilterType.HIGH_SHELF)
        assertThat(parsed.bands[1].frequencyHz).isWithin(0.1f).of(10000f)
        assertThat(parsed.bands[2].type).isEqualTo(EqFilterType.LOW_CUT)
        assertThat(parsed.bands[3].type).isEqualTo(EqFilterType.HIGH_CUT)
        assertThat(parsed.bands[4].type).isEqualTo(EqFilterType.NOTCH)
        assertThat(parsed.bands[5].type).isEqualTo(EqFilterType.BAND_PASS)
        assertThat(parsed.bands[5].frequencyHz).isWithin(0.1f).of(1500f)
    }
}
