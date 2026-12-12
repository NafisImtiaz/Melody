package com.melody.app.audio

import androidx.media3.common.DeviceInfo
import androidx.media3.common.Player
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.lang.reflect.Proxy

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

    @Test
    fun dsdOutputMode_defaultsToPcm_andRoundTripsCleanly() {
        assertThat(PlaybackEngineSettings().dsdOutputMode).isEqualTo(DsdOutputMode.PCM)
        assertThat(DsdOutputMode.fromKey(null)).isEqualTo(DsdOutputMode.PCM)
        assertThat(DsdOutputMode.fromKey("unknown")).isEqualTo(DsdOutputMode.PCM)
        for (mode in DsdOutputMode.entries) {
            assertThat(DsdOutputMode.fromKey(mode.key)).isEqualTo(mode)
        }
    }

    @Test
    fun directUsbVolumeController_forcesUnityGainWhenDopActive_andResetsInactiveOnDetach() {
        val controller = DirectUsbVolumeController()
        controller.initializePersistedPercent(35)
        controller.setMuted(true)
        assertThat(controller.getDigitalLinearGain(isDopActive = true)).isEqualTo(1.0)

        controller.onDeviceDetached()
        assertThat(controller.state.value.mode).isEqualTo(DirectUsbVolumeMode.INACTIVE)

        val stubPlayer = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java)
        ) { _, method, _ ->
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                java.lang.Float.TYPE -> 0f
                java.lang.Double.TYPE -> 0.0
                else -> null
            }
        } as Player

        var directActive = true
        val sessionPlayer = DirectUsbSessionPlayer(
            wrappedPlayer = stubPlayer,
            directUsbVolumeController = controller,
            isDirectUsbActiveProvider = { directActive }
        )
        assertThat(sessionPlayer.deviceInfo.playbackType).isEqualTo(DeviceInfo.PLAYBACK_TYPE_REMOTE)

        directActive = false
        assertThat(sessionPlayer.deviceInfo.playbackType).isEqualTo(DeviceInfo.PLAYBACK_TYPE_LOCAL)
    }
}
