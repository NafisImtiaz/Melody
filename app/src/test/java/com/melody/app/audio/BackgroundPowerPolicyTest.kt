package com.melody.app.audio

import androidx.media3.common.Player
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BackgroundPowerPolicyTest {

    @Test
    fun detectOemProfile_matchesMajorOemsCaseInsensitively() {
        val onePlus = BackgroundPowerPolicy.detectOemProfile(manufacturer = "OnePlus", brand = "OnePlus")
        assertThat(onePlus.family).isEqualTo(OemPowerFamily.OPLUS)
        assertThat(onePlus.hasSeparateBackgroundControl).isTrue()
        assertThat(onePlus.displayName).isEqualTo("OnePlus / ColorOS")
        assertThat(onePlus.instructions).contains("Allow background activity")

        val oppo = BackgroundPowerPolicy.detectOemProfile(manufacturer = "OPPO", brand = "OPPO")
        assertThat(oppo.family).isEqualTo(OemPowerFamily.OPLUS)
        assertThat(oppo.displayName).isEqualTo("OPPO / ColorOS")

        val realme = BackgroundPowerPolicy.detectOemProfile(manufacturer = "realme", brand = "realme")
        assertThat(realme.family).isEqualTo(OemPowerFamily.OPLUS)
        assertThat(realme.displayName).isEqualTo("Realme UI")

        val poco = BackgroundPowerPolicy.detectOemProfile(manufacturer = "Xiaomi", brand = "POCO")
        assertThat(poco.family).isEqualTo(OemPowerFamily.XIAOMI)
        assertThat(poco.hasSeparateBackgroundControl).isTrue()

        val samsung = BackgroundPowerPolicy.detectOemProfile(manufacturer = "samsung", brand = "samsung")
        assertThat(samsung.family).isEqualTo(OemPowerFamily.SAMSUNG)
        assertThat(samsung.hasSeparateBackgroundControl).isTrue()

        val iqoo = BackgroundPowerPolicy.detectOemProfile(manufacturer = "vivo", brand = "iQOO")
        assertThat(iqoo.family).isEqualTo(OemPowerFamily.VIVO)
        assertThat(iqoo.hasSeparateBackgroundControl).isTrue()

        val honor = BackgroundPowerPolicy.detectOemProfile(manufacturer = "HONOR", brand = "HONOR")
        assertThat(honor.family).isEqualTo(OemPowerFamily.HUAWEI_HONOR)
        assertThat(honor.hasSeparateBackgroundControl).isTrue()

        val pixel = BackgroundPowerPolicy.detectOemProfile(manufacturer = "Google", brand = "google")
        assertThat(pixel.family).isEqualTo(OemPowerFamily.STANDARD)
        assertThat(pixel.hasSeparateBackgroundControl).isFalse()
    }

    @Test
    fun resolveAospBatteryState_givesRestrictedPrecedence() {
        assertThat(
            BackgroundPowerPolicy.resolveAospBatteryState(
                isIgnoringBatteryOptimizations = true,
                isBackgroundRestricted = true
            )
        ).isEqualTo(AospBatteryState.RESTRICTED)

        assertThat(
            BackgroundPowerPolicy.resolveAospBatteryState(
                isIgnoringBatteryOptimizations = false,
                isBackgroundRestricted = true
            )
        ).isEqualTo(AospBatteryState.RESTRICTED)

        assertThat(
            BackgroundPowerPolicy.resolveAospBatteryState(
                isIgnoringBatteryOptimizations = true,
                isBackgroundRestricted = false
            )
        ).isEqualTo(AospBatteryState.UNRESTRICTED)

        assertThat(
            BackgroundPowerPolicy.resolveAospBatteryState(
                isIgnoringBatteryOptimizations = false,
                isBackgroundRestricted = false
            )
        ).isEqualTo(AospBatteryState.OPTIMIZED)
    }

    @Test
    fun shouldShowTrueSourceNotice_staysVisibleOnOplusEvenWhenDozeExemptUntilConfirmed() {
        val oplus = BackgroundPowerPolicy.detectOemProfile("OnePlus", "OnePlus")
        val unconfirmed = BackgroundPowerSnapshot(
            aospState = AospBatteryState.UNRESTRICTED,
            oemProfile = oplus,
            oemBackgroundActivityConfirmed = false
        )
        assertThat(unconfirmed.needsAospExemption).isFalse()
        assertThat(unconfirmed.needsOemBackgroundActivity).isTrue()
        assertThat(unconfirmed.shouldShowTrueSourceNotice(bitPerfectMode = true, directUsbActive = false)).isTrue()
        assertThat(unconfirmed.shouldShowTrueSourceNotice(bitPerfectMode = false, directUsbActive = true)).isTrue()
        assertThat(unconfirmed.shouldShowTrueSourceNotice(bitPerfectMode = false, directUsbActive = false)).isFalse()

        val confirmed = unconfirmed.copy(oemBackgroundActivityConfirmed = true)
        assertThat(confirmed.needsOemBackgroundActivity).isFalse()
        assertThat(confirmed.shouldShowTrueSourceNotice(bitPerfectMode = true, directUsbActive = true)).isFalse()

        val pixel = BackgroundPowerPolicy.detectOemProfile("Google", "google")
        val pixelExempt = BackgroundPowerSnapshot(
            aospState = AospBatteryState.UNRESTRICTED,
            oemProfile = pixel,
            oemBackgroundActivityConfirmed = false
        )
        assertThat(pixelExempt.shouldShowTrueSourceNotice(bitPerfectMode = true, directUsbActive = true)).isFalse()
        assertThat(
            pixelExempt.copy(aospState = AospBatteryState.OPTIMIZED)
                .shouldShowTrueSourceNotice(bitPerfectMode = true, directUsbActive = false)
        ).isTrue()
    }

    @Test
    fun shouldShowFirstTimeDirectUsbOemPrompt_gatesOnModeOemConfirmedAndShown() {
        val oplus = BackgroundPowerPolicy.detectOemProfile("OnePlus", "OnePlus")
        val pixel = BackgroundPowerPolicy.detectOemProfile("Google", "google")

        assertThat(
            BackgroundPowerPolicy.shouldShowFirstTimeDirectUsbOemPrompt(
                targetMode = BitPerfectOutputMode.DIRECT_USB,
                oemProfile = oplus,
                oemBackgroundActivityConfirmed = false,
                promptShown = false
            )
        ).isTrue()

        assertThat(
            BackgroundPowerPolicy.shouldShowFirstTimeDirectUsbOemPrompt(
                targetMode = BitPerfectOutputMode.ANDROID_NATIVE,
                oemProfile = oplus,
                oemBackgroundActivityConfirmed = false,
                promptShown = false
            )
        ).isFalse()

        assertThat(
            BackgroundPowerPolicy.shouldShowFirstTimeDirectUsbOemPrompt(
                targetMode = BitPerfectOutputMode.DIRECT_USB,
                oemProfile = pixel,
                oemBackgroundActivityConfirmed = false,
                promptShown = false
            )
        ).isFalse()

        assertThat(
            BackgroundPowerPolicy.shouldShowFirstTimeDirectUsbOemPrompt(
                targetMode = BitPerfectOutputMode.DIRECT_USB,
                oemProfile = oplus,
                oemBackgroundActivityConfirmed = true,
                promptShown = false
            )
        ).isFalse()

        assertThat(
            BackgroundPowerPolicy.shouldShowFirstTimeDirectUsbOemPrompt(
                targetMode = BitPerfectOutputMode.DIRECT_USB,
                oemProfile = oplus,
                oemBackgroundActivityConfirmed = false,
                promptShown = true
            )
        ).isFalse()
    }

    @Test
    fun shouldHoldDirectUsbWakeLock_bridgesBufferingWhenPlayWhenReady() {
        assertThat(
            BackgroundPowerPolicy.shouldHoldDirectUsbWakeLock(
                directUsbActive = true,
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_BUFFERING
            )
        ).isTrue()

        assertThat(
            BackgroundPowerPolicy.shouldHoldDirectUsbWakeLock(
                directUsbActive = true,
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_BUFFERING
            )
        ).isFalse()

        assertThat(
            BackgroundPowerPolicy.shouldHoldDirectUsbWakeLock(
                directUsbActive = true,
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_ENDED
            )
        ).isFalse()

        assertThat(
            BackgroundPowerPolicy.shouldHoldDirectUsbWakeLock(
                directUsbActive = true,
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_IDLE
            )
        ).isFalse()

        assertThat(
            BackgroundPowerPolicy.shouldHoldDirectUsbWakeLock(
                directUsbActive = false,
                isPlaying = true,
                playWhenReady = true,
                playbackState = Player.STATE_READY
            )
        ).isFalse()
    }
}
