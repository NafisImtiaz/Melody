package com.melody.app.audio

import android.media.AudioFormat
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AudioInspectionLogicTest {

    @Test
    fun stepToPercent_and_percentToStep_clampStrictly0To100() {
        for (maxStep in listOf(15, 25, 150, 160)) {
            assertThat(AudioInspectionLogic.stepToPercent(0, maxStep)).isEqualTo(0)
            assertThat(AudioInspectionLogic.stepToPercent(maxStep, maxStep)).isEqualTo(100)
            assertThat(AudioInspectionLogic.stepToPercent(maxStep + 50, maxStep)).isEqualTo(100)
            assertThat(AudioInspectionLogic.stepToPercent(-10, maxStep)).isEqualTo(0)

            assertThat(AudioInspectionLogic.percentToStep(0, maxStep)).isEqualTo(0)
            assertThat(AudioInspectionLogic.percentToStep(100, maxStep)).isEqualTo(maxStep)
            assertThat(AudioInspectionLogic.percentToStep(140, maxStep)).isEqualTo(maxStep)
            assertThat(AudioInspectionLogic.percentToStep(-20, maxStep)).isEqualTo(0)
        }

        // maxStep <= 0 returns 0 safely
        assertThat(AudioInspectionLogic.stepToPercent(10, 0)).isEqualTo(0)
        assertThat(AudioInspectionLogic.percentToStep(50, 0)).isEqualTo(0)
        assertThat(AudioInspectionLogic.stepToPercent(10, -5)).isEqualTo(0)
        assertThat(AudioInspectionLogic.percentToStep(50, -5)).isEqualTo(0)
    }

    @Test
    fun formatVolumeDb_handlesFiniteMutedAndNull() {
        assertThat(AudioInspectionLogic.formatVolumeDb(null)).isEqualTo("dB unavailable")
        assertThat(AudioInspectionLogic.formatVolumeDb(Float.NaN)).isEqualTo("dB unavailable")
        assertThat(AudioInspectionLogic.formatVolumeDb(Float.NEGATIVE_INFINITY)).isEqualTo("muted")
        assertThat(AudioInspectionLogic.formatVolumeDb(Float.POSITIVE_INFINITY)).isEqualTo("dB unavailable")
        assertThat(AudioInspectionLogic.formatVolumeDb(-12.5f)).isEqualTo("-12.5 dB")
        assertThat(AudioInspectionLogic.formatVolumeDb(0.0f)).isEqualTo("0.0 dB")
    }

    @Test
    fun evaluateBitExact_requiresAllConditionsSimultaneously() {
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 34,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = true,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 96000,
                grantedMixerRateHz = 96000,
                streamEncoding = AudioFormat.ENCODING_PCM_16BIT,
                grantedMixerEncoding = AudioFormat.ENCODING_PCM_16BIT,
                streamChannelCount = 2,
                grantedMixerChannelCount = 2
            )
        ).isTrue()

        // 1. API < 34
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 33,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = true,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 96000,
                grantedMixerRateHz = 96000,
                streamEncoding = AudioFormat.ENCODING_PCM_16BIT,
                grantedMixerEncoding = AudioFormat.ENCODING_PCM_16BIT,
                streamChannelCount = 2,
                grantedMixerChannelCount = 2
            )
        ).isFalse()

        // 2. Speaker (not USB DAC)
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 34,
                isUsbDac = false,
                bitPerfectMode = true,
                bitPerfectMixerGranted = true,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 96000,
                grantedMixerRateHz = 96000,
                streamEncoding = AudioFormat.ENCODING_PCM_16BIT,
                grantedMixerEncoding = AudioFormat.ENCODING_PCM_16BIT,
                streamChannelCount = 2,
                grantedMixerChannelCount = 2
            )
        ).isFalse()

        // 3. bitPerfectMode off
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 34,
                isUsbDac = true,
                bitPerfectMode = false,
                bitPerfectMixerGranted = true,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 96000,
                grantedMixerRateHz = 96000,
                streamEncoding = AudioFormat.ENCODING_PCM_16BIT,
                grantedMixerEncoding = AudioFormat.ENCODING_PCM_16BIT,
                streamChannelCount = 2,
                grantedMixerChannelCount = 2
            )
        ).isFalse()

        // 4. Mixer not granted
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 34,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = false,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 96000,
                grantedMixerRateHz = 96000,
                streamEncoding = AudioFormat.ENCODING_PCM_16BIT,
                grantedMixerEncoding = AudioFormat.ENCODING_PCM_16BIT,
                streamChannelCount = 2,
                grantedMixerChannelCount = 2
            )
        ).isFalse()

        // 5a. DSP active
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 34,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = true,
                dspBypassed = false,
                playerVolume = 1.0f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 96000,
                grantedMixerRateHz = 96000,
                streamEncoding = AudioFormat.ENCODING_PCM_16BIT,
                grantedMixerEncoding = AudioFormat.ENCODING_PCM_16BIT,
                streamChannelCount = 2,
                grantedMixerChannelCount = 2
            )
        ).isFalse()

        // 5b. player.volume != 1.0f
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 34,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = true,
                dspBypassed = true,
                playerVolume = 0.85f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 96000,
                grantedMixerRateHz = 96000,
                streamEncoding = AudioFormat.ENCODING_PCM_16BIT,
                grantedMixerEncoding = AudioFormat.ENCODING_PCM_16BIT,
                streamChannelCount = 2,
                grantedMixerChannelCount = 2
            )
        ).isFalse()

        // 6. Rate mismatch
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 34,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = true,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 48000,
                grantedMixerRateHz = 96000,
                streamEncoding = AudioFormat.ENCODING_PCM_16BIT,
                grantedMixerEncoding = AudioFormat.ENCODING_PCM_16BIT,
                streamChannelCount = 2,
                grantedMixerChannelCount = 2
            )
        ).isFalse()

        // 7. Encoding mismatch (PCM 16-bit stream vs 24-bit packed mixer)
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 34,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = true,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 96000,
                grantedMixerRateHz = 96000,
                streamEncoding = AudioFormat.ENCODING_PCM_16BIT,
                grantedMixerEncoding = AudioFormat.ENCODING_PCM_24BIT_PACKED,
                streamChannelCount = 2,
                grantedMixerChannelCount = 2
            )
        ).isFalse()

        // 8. Channel count mismatch
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 34,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = true,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 96000,
                grantedMixerRateHz = 96000,
                streamEncoding = AudioFormat.ENCODING_PCM_16BIT,
                grantedMixerEncoding = AudioFormat.ENCODING_PCM_16BIT,
                streamChannelCount = 2,
                grantedMixerChannelCount = 1
            )
        ).isFalse()

        // 9a. Stream encoding invalid
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 34,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = true,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 96000,
                grantedMixerRateHz = 96000,
                streamEncoding = AudioFormat.ENCODING_INVALID,
                grantedMixerEncoding = AudioFormat.ENCODING_PCM_16BIT,
                streamChannelCount = 2,
                grantedMixerChannelCount = 2
            )
        ).isFalse()

        // 9b. Granted mixer encoding invalid (even if both are invalid)
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 34,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = true,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 96000,
                grantedMixerRateHz = 96000,
                streamEncoding = AudioFormat.ENCODING_INVALID,
                grantedMixerEncoding = AudioFormat.ENCODING_INVALID,
                streamChannelCount = 2,
                grantedMixerChannelCount = 2
            )
        ).isFalse()
    }

    @Test
    fun parseUacRawDescriptors_parsesUac1Uac2AndHandlesTruncatedOrMalformedBytes() {
        // UAC1 Format Type I descriptor (14 bytes): 2 discrete rates (44100 Hz, 96000 Hz), 24-bit, 3-byte subslot
        val uac1 = byteArrayOf(
            0x0E, 0x24, 0x02, 0x01, 0x02, 0x03, 0x18, 0x02,
            0x44, 0xAC.toByte(), 0x00, // 44100
            0x00, 0x77, 0x01             // 96000
        )
        // UAC2 Format Type I descriptor (6 bytes): 32-bit, 4-byte subslot
        val uac2 = byteArrayOf(
            0x06, 0x24, 0x02, 0x01, 0x04, 0x20
        )
        val combined = uac1 + uac2
        val parsed = AudioInspectionLogic.parseUacRawDescriptors(combined)
        assertThat(parsed.bitResolutions).containsExactly(24, 32).inOrder()
        assertThat(parsed.subslotSizes).containsExactly(3, 4).inOrder()
        assertThat(parsed.sampleRatesHz).containsExactly(44100, 96000).inOrder()

        // Truncated descriptor does not throw and extracts nothing from the incomplete block
        val truncated = byteArrayOf(0x0E, 0x24, 0x02, 0x01, 0x02)
        val parsedTruncated = AudioInspectionLogic.parseUacRawDescriptors(truncated)
        assertThat(parsedTruncated.bitResolutions).isEmpty()
        assertThat(parsedTruncated.sampleRatesHz).isEmpty()

        // Zero-length malformed descriptor terminates safely
        val zeroLen = byteArrayOf(0x00, 0x24, 0x02, 0x01)
        val parsedZero = AudioInspectionLogic.parseUacRawDescriptors(zeroLen)
        assertThat(parsedZero.bitResolutions).isEmpty()
    }

    @Test
    fun evaluateBitExact_directUsbHardwareAndDigitalModes() {
        // Direct USB + HARDWARE_UAC2 is bit-exact on API 29..33 even without Android 14 mixer
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 29,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = false,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 96000,
                streamSampleRateHz = 96000,
                grantedMixerRateHz = 0,
                streamEncoding = AudioFormat.ENCODING_INVALID,
                grantedMixerEncoding = AudioFormat.ENCODING_INVALID,
                streamChannelCount = 2,
                grantedMixerChannelCount = 0,
                directUsbActive = true,
                directUsbVolumeMode = DirectUsbVolumeMode.HARDWARE_UAC2,
                directUsbVolumePercent = 35,
                directUsbMuted = false
            )
        ).isTrue()

        // Direct USB + DIGITAL_32BIT is bit-exact at 100%, false at 50%, false when muted
        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 31,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = false,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 44100,
                streamSampleRateHz = 44100,
                grantedMixerRateHz = 0,
                streamEncoding = AudioFormat.ENCODING_INVALID,
                grantedMixerEncoding = AudioFormat.ENCODING_INVALID,
                streamChannelCount = 2,
                grantedMixerChannelCount = 0,
                directUsbActive = true,
                directUsbVolumeMode = DirectUsbVolumeMode.DIGITAL_32BIT,
                directUsbVolumePercent = 100,
                directUsbMuted = false
            )
        ).isTrue()

        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 31,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = false,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 44100,
                streamSampleRateHz = 44100,
                grantedMixerRateHz = 0,
                streamEncoding = AudioFormat.ENCODING_INVALID,
                grantedMixerEncoding = AudioFormat.ENCODING_INVALID,
                streamChannelCount = 2,
                grantedMixerChannelCount = 0,
                directUsbActive = true,
                directUsbVolumeMode = DirectUsbVolumeMode.DIGITAL_32BIT,
                directUsbVolumePercent = 50,
                directUsbMuted = false
            )
        ).isFalse()

        assertThat(
            AudioInspectionLogic.evaluateBitExact(
                sdkInt = 31,
                isUsbDac = true,
                bitPerfectMode = true,
                bitPerfectMixerGranted = false,
                dspBypassed = true,
                playerVolume = 1.0f,
                sourceSampleRateHz = 44100,
                streamSampleRateHz = 44100,
                grantedMixerRateHz = 0,
                streamEncoding = AudioFormat.ENCODING_INVALID,
                grantedMixerEncoding = AudioFormat.ENCODING_INVALID,
                streamChannelCount = 2,
                grantedMixerChannelCount = 0,
                directUsbActive = true,
                directUsbVolumeMode = DirectUsbVolumeMode.HARDWARE_UAC2,
                directUsbVolumePercent = 35,
                directUsbMuted = true
            )
        ).isFalse()
    }

    @Test
    fun formatResamplingSummary_directUsbWithAttenuatedDigitalVolume_reportsBypassedWhileNotBitExact() {
        val isBitExact = AudioInspectionLogic.evaluateBitExact(
            sdkInt = 34,
            isUsbDac = true,
            bitPerfectMode = true,
            bitPerfectMixerGranted = false,
            dspBypassed = true,
            playerVolume = 1.0f,
            sourceSampleRateHz = 96000,
            streamSampleRateHz = 96000,
            grantedMixerRateHz = 0,
            streamEncoding = AudioFormat.ENCODING_INVALID,
            grantedMixerEncoding = AudioFormat.ENCODING_INVALID,
            streamChannelCount = 2,
            grantedMixerChannelCount = 0,
            directUsbActive = true,
            directUsbVolumeMode = DirectUsbVolumeMode.DIGITAL_32BIT,
            directUsbVolumePercent = 50,
            directUsbMuted = false
        )
        assertThat(isBitExact).isFalse()

        val summary = AudioInspectionLogic.formatResamplingSummary(
            directUsbActive = true,
            hasActiveTrack = true,
            isBitExact = isBitExact,
            streamSampleRateHz = 96000,
            androidHardwareRateHz = 48000
        )
        assertThat(summary).isEqualTo("[VERIFIED] bypassed — direct usb uac 2.0 at 96000Hz")
        assertThat(summary).doesNotContain("os mixer")
        assertThat(summary).doesNotContain("resampled")
    }

    @Test
    fun evaluateBitExact_dsdConvertedToPcmOnDirectUsb_isNotBitExactButBypassesAndroidMixer() {
        val isBitExact = AudioInspectionLogic.evaluateBitExact(
            sdkInt = 34,
            isUsbDac = true,
            bitPerfectMode = true,
            bitPerfectMixerGranted = false,
            dspBypassed = true,
            playerVolume = 1.0f,
            sourceSampleRateHz = 88200,
            streamSampleRateHz = 192000,
            grantedMixerRateHz = 0,
            streamEncoding = AudioFormat.ENCODING_INVALID,
            grantedMixerEncoding = AudioFormat.ENCODING_INVALID,
            streamChannelCount = 2,
            grantedMixerChannelCount = 0,
            directUsbActive = true,
            directUsbVolumeMode = DirectUsbVolumeMode.HARDWARE_UAC2,
            directUsbVolumePercent = 100,
            directUsbMuted = false,
            isDsdPcmConverted = true
        )
        assertThat(isBitExact).isFalse()

        val summary = AudioInspectionLogic.formatResamplingSummary(
            directUsbActive = true,
            hasActiveTrack = true,
            isBitExact = isBitExact,
            streamSampleRateHz = 192000,
            androidHardwareRateHz = 48000
        )
        assertThat(summary).isEqualTo("[VERIFIED] bypassed — direct usb uac 2.0 at 192000Hz")
    }

    @Test
    fun formatDecoderLabel_formatsFfmpegMediaCodecRawPcmAndUnknownInputs() {
        assertThat(AudioInspectionLogic.formatDecoderLabel("FfmpegAudioDecoder"))
            .isEqualTo("ffmpeg (FfmpegAudioDecoder)")
        assertThat(AudioInspectionLogic.formatDecoderLabel("libffmpeg"))
            .isEqualTo("ffmpeg (libffmpeg)")
        assertThat(AudioInspectionLogic.formatDecoderLabel("c2.android.flac.decoder"))
            .isEqualTo("mediacodec (c2.android.flac.decoder)")
        assertThat(AudioInspectionLogic.formatDecoderLabel("OMX.google.aac.decoder"))
            .isEqualTo("mediacodec (OMX.google.aac.decoder)")

        // Raw PCM / DSD-to-PCM passthrough with unknown or missing decoder name
        assertThat(AudioInspectionLogic.formatDecoderLabel("[UNKNOWN]", isRawPcmPassthrough = true))
            .isEqualTo("raw pcm (no decoder)")
        assertThat(AudioInspectionLogic.formatDecoderLabel(null, isRawPcmPassthrough = true))
            .isEqualTo("raw pcm (no decoder)")
        assertThat(AudioInspectionLogic.formatDecoderLabel("   ", isRawPcmPassthrough = true))
            .isEqualTo("raw pcm (no decoder)")

        // Blank, null, or [UNKNOWN] without raw PCM passthrough
        assertThat(AudioInspectionLogic.formatDecoderLabel(null)).isEqualTo("[UNKNOWN]")
        assertThat(AudioInspectionLogic.formatDecoderLabel("")).isEqualTo("[UNKNOWN]")
        assertThat(AudioInspectionLogic.formatDecoderLabel("   ")).isEqualTo("[UNKNOWN]")
        assertThat(AudioInspectionLogic.formatDecoderLabel("[UNKNOWN]")).isEqualTo("[UNKNOWN]")
    }

    @Test
    fun describeActiveDspStages_reportsParametricEqAndMonoDownmixAccurately() {
        val peqConfig = DspConfig(
            eqEnabled = true,
            eqMode = EqMode.PARAMETRIC,
            parametricPreAmpDb = -2.5f,
            parametricBands = listOf(
                EqBandConfig(0, 100f, 3.0f, 0.71f, EqFilterType.LOW_SHELF, enabled = true)
            ),
            parametricBypass = false,
            monoDownmixEnabled = true,
            softLimiterEnabled = false
        )
        assertThat(AudioInspectionLogic.describeActiveDspStages(peqConfig))
            .containsExactly("pre-amp", "parametric eq", "mono").inOrder()

        val bypassedPeq = peqConfig.copy(parametricBypass = true, monoDownmixEnabled = false)
        assertThat(AudioInspectionLogic.describeActiveDspStages(bypassedPeq)).isEmpty()
    }
}
