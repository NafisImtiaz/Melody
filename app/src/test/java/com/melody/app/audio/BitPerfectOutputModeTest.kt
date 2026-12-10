package com.melody.app.audio

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BitPerfectOutputModeTest {

    @Test
    fun fromFlags_mapsAllCombinationsCorrectly() {
        assertThat(BitPerfectOutputMode.fromFlags(bitPerfectMode = false, directUsbDriverEnabled = false))
            .isEqualTo(BitPerfectOutputMode.OFF)
        assertThat(BitPerfectOutputMode.fromFlags(bitPerfectMode = false, directUsbDriverEnabled = true))
            .isEqualTo(BitPerfectOutputMode.OFF)
        assertThat(BitPerfectOutputMode.fromFlags(bitPerfectMode = true, directUsbDriverEnabled = false))
            .isEqualTo(BitPerfectOutputMode.ANDROID_NATIVE)
        assertThat(BitPerfectOutputMode.fromFlags(bitPerfectMode = true, directUsbDriverEnabled = true))
            .isEqualTo(BitPerfectOutputMode.DIRECT_USB)
    }

    @Test
    fun enumEntries_roundTripCleanlyThroughFromFlagsAndPlaybackEngineSettings() {
        for (mode in BitPerfectOutputMode.entries) {
            assertThat(BitPerfectOutputMode.fromFlags(mode.bitPerfectMode, mode.directUsbDriverEnabled))
                .isEqualTo(mode)
            val settings = PlaybackEngineSettings(
                bitPerfectMode = mode.bitPerfectMode,
                directUsbDriverEnabled = mode.directUsbDriverEnabled
            )
            assertThat(settings.bitPerfectOutputMode).isEqualTo(mode)
        }
    }
}
