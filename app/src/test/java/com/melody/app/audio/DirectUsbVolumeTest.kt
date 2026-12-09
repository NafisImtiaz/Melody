package com.melody.app.audio

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DirectUsbVolumeTest {

    @Test
    fun percent100_unmuted_returnsExactUnityGain() {
        val gain = DirectUsbVolumeMath.percentToDigitalLinearGain(percent = 100, muted = false)
        assertThat(gain).isEqualTo(1.0)
    }

    @Test
    fun percent0_or_muted_returnsZeroGain() {
        assertThat(DirectUsbVolumeMath.percentToDigitalLinearGain(percent = 0, muted = false)).isEqualTo(0.0)
        assertThat(DirectUsbVolumeMath.percentToDigitalLinearGain(percent = 75, muted = true)).isEqualTo(0.0)
        assertThat(DirectUsbVolumeMath.percentToDigitalLinearGain(percent = 100, muted = true)).isEqualTo(0.0)
    }

    @Test
    fun logarithmicCurve_isStrictlyMonotonic_andClampsAboveZeroDb() {
        var prevGain = -1.0
        var prevDb = -100f
        for (p in 0..100) {
            val db = DirectUsbVolumeMath.percentToDb(p, minDb = -60f, maxDb = 6f)
            assertThat(db).isAtMost(0.0f)
            assertThat(db).isAtLeast(prevDb)
            prevDb = db

            val gain = DirectUsbVolumeMath.percentToDigitalLinearGain(p, muted = false)
            assertThat(gain).isAtMost(1.0)
            assertThat(gain).isAtLeast(0.0)
            if (p > 0) {
                assertThat(gain).isGreaterThan(prevGain)
            }
            prevGain = gain
        }
    }
}
