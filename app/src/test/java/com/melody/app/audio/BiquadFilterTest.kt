package com.melody.app.audio

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BiquadFilterTest {

    @Test
    fun peakingFilter_zeroGain_isFlatAcrossSpectrum() {
        val filter = BiquadFilter()
        filter.configure(EqFilterType.PEAKING, 48000, 1000f, 0f, 1.41f)
        assertThat(filter.magnitudeDbAt(100f, 48000)).isWithin(0.01).of(0.0)
        assertThat(filter.magnitudeDbAt(1000f, 48000)).isWithin(0.01).of(0.0)
        assertThat(filter.magnitudeDbAt(10000f, 48000)).isWithin(0.01).of(0.0)
    }

    @Test
    fun peakingFilter_boostsCenterFrequency() {
        val filter = BiquadFilter()
        filter.configure(EqFilterType.PEAKING, 48000, 1000f, 6.0f, 1.41f)
        assertThat(filter.magnitudeDbAt(1000f, 48000)).isWithin(0.15).of(6.0)
        assertThat(filter.magnitudeDbAt(50f, 48000)).isWithin(0.1).of(0.0)
    }

    @Test
    fun lowCutFilter_attenuatesSubBass() {
        val filter = BiquadFilter()
        filter.configure(EqFilterType.LOW_CUT, 48000, 200f, 0f, 0.707f)
        assertThat(filter.magnitudeDbAt(20f, 48000)).isLessThan(-20.0)
        assertThat(filter.magnitudeDbAt(4000f, 48000)).isWithin(0.1).of(0.0)
    }

    @Test
    fun bandPassFilter_hasUnityPeakAtCenterAndAttenuatesAwayFromCenter() {
        val filter = BiquadFilter()
        filter.configure(EqFilterType.BAND_PASS, 48000, 1000f, 0f, 2.0f)
        assertThat(filter.magnitudeDbAt(1000f, 48000)).isWithin(0.05).of(0.0)
        assertThat(filter.magnitudeDbAt(100f, 48000)).isLessThan(-18.0)
        assertThat(filter.magnitudeDbAt(10000f, 48000)).isLessThan(-18.0)
    }
}
