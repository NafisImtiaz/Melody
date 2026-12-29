package com.melody.app.audio

import android.media.AudioFormat
import android.os.Build
import java.util.Locale
import kotlin.math.roundToInt

data class UacDescriptorSummary(
    val bitResolutions: List<Int> = emptyList(),
    val sampleRatesHz: List<Int> = emptyList(),
    val subslotSizes: List<Int> = emptyList()
)

data class AudioInspectionState(
    // Connection
    val isUsbDac: Boolean = false,
    val deviceName: String = "Device Speaker",
    val deviceTypeLabel: String = "speaker",
    val audioDeviceTypeInt: Int = 0,
    val connectEvents: Int = 0,
    val disconnectEvents: Int = 0,

    // Output capabilities
    val supportedSampleRatesHz: List<Int> = emptyList(),
    val supportedBitDepths: List<Int> = emptyList(),
    val maxChannelCount: Int = 0,
    val bitPerfectSupported: Boolean = false,
    val bitPerfectSupportNote: String = "[UNKNOWN] api 34+ required for bit-perfect mixer",

    // Negotiation
    val hasActiveTrack: Boolean = false,
    val isPlaying: Boolean = false,
    val sourceSampleRateHz: Int = 0,
    val sourceBitDepth: Int = 0,
    val sourceChannelCount: Int = 0,
    val sourceCodecLabel: String = "[UNKNOWN]",
    val activeDecoderName: String = "[UNKNOWN]",
    val activeDecoderLabel: String = "[UNKNOWN]",
    val requestedBitPerfect: Boolean = false,
    val streamSampleRateHz: Int = 0,
    val streamChannelCount: Int = 0,
    val streamEncodingLabel: String = "[UNKNOWN]",
    val androidHardwareRateHz: Int = 0,

    // Resampling and bit-perfect
    val bitPerfectActive: Boolean = false,
    val isBitExact: Boolean = false,
    val bitPerfectReason: String = "[UNKNOWN] no active playback",
    val resamplingSummary: String = "[UNKNOWN] needs a playing track with a known rate",
    val processingSummary: String = "[UNKNOWN]",
    val dspTotalBlocks: Long = 0L,
    val dspModifiedBlocks: Long = 0L,

    // Buffer and underruns
    val hardwareFramesPerBuffer: Int = 0,
    val audioTrackBufferBytes: Int = 0,
    val audioTrackBufferMs: Float? = null,
    val underrunCount: Int = 0,

    // Volume
    val volumePercent: Int = 0,
    val volumeRawStep: Int = 0,
    val volumeMaxStep: Int = 0,
    val volumeDb: Float? = null,

    // Direct USB (Tier 3 UAC 2.0)
    val directUsbActive: Boolean = false,
    val directUsbVolumeMode: DirectUsbVolumeMode = DirectUsbVolumeMode.INACTIVE,
    val directUsbVolumePercent: Int = DirectUsbVolumeMath.DEFAULT_SAFE_PERCENT,
    val directUsbVolumeDb: Float? = null,

    // Hardware and logs
    val usbDescriptorsReport: String = "[UNKNOWN] tap usb descriptors to scan usb host api.",
    val events: List<String> = emptyList()
)

object AudioInspectionLogic {

    fun stepToPercent(step: Int, maxStep: Int): Int {
        if (maxStep <= 0) return 0
        val clampedStep = step.coerceIn(0, maxStep)
        return ((clampedStep.toFloat() / maxStep.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }

    fun percentToStep(percent: Int, maxStep: Int): Int {
        if (maxStep <= 0) return 0
        val clampedPercent = percent.coerceIn(0, 100)
        return ((clampedPercent / 100f) * maxStep.toFloat()).roundToInt().coerceIn(0, maxStep)
    }

    fun formatVolumeDb(db: Float?): String {
        if (db == null || db.isNaN()) return "dB unavailable"
        if (db.isInfinite() && db < 0f) return "muted"
        if (!db.isFinite()) return "dB unavailable"
        return String.format(Locale.US, "%.1f dB", db)
    }

    fun formatAudioEncoding(encoding: Int): String = when (encoding) {
        AudioFormat.ENCODING_PCM_16BIT -> "pcm16"
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> "pcm24"
        AudioFormat.ENCODING_PCM_32BIT -> "pcm32"
        AudioFormat.ENCODING_PCM_FLOAT -> "float32"
        AudioFormat.ENCODING_INVALID -> "invalid"
        else -> "enc($encoding)"
    }

    fun formatDecoderLabel(
        rawName: String?,
        isRawPcmPassthrough: Boolean = false
    ): String {
        val trimmed = rawName?.trim()
        if (trimmed.isNullOrEmpty() || trimmed == "[UNKNOWN]") {
            return if (isRawPcmPassthrough) "raw pcm (no decoder)" else "[UNKNOWN]"
        }
        return if (trimmed.contains("ffmpeg", ignoreCase = true)) {
            "ffmpeg ($trimmed)"
        } else {
            "mediacodec ($trimmed)"
        }
    }

    fun formatResamplingSummary(
        directUsbActive: Boolean,
        hasActiveTrack: Boolean,
        isBitExact: Boolean,
        streamSampleRateHz: Int,
        androidHardwareRateHz: Int
    ): String = when {
        directUsbActive && streamSampleRateHz > 0 ->
            "[VERIFIED] bypassed — direct usb uac 2.0 at ${streamSampleRateHz}Hz"
        directUsbActive ->
            "[VERIFIED] bypassed — direct usb uac 2.0"
        !hasActiveTrack || streamSampleRateHz <= 0 || androidHardwareRateHz <= 0 ->
            "[UNKNOWN] needs a playing track with a known rate"
        isBitExact ->
            "[VERIFIED] bit-exact usb passthrough at ${streamSampleRateHz}Hz (mixer bypassed)"
        streamSampleRateHz == androidHardwareRateHz ->
            "[VERIFIED] stream ${streamSampleRateHz}Hz matches hardware ${androidHardwareRateHz}Hz via os mixer"
        else ->
            "[VERIFIED] resampled ${streamSampleRateHz}Hz → ${androidHardwareRateHz}Hz by android mixer"
    }

    fun evaluateBitExact(
        sdkInt: Int,
        isUsbDac: Boolean,
        bitPerfectMode: Boolean,
        bitPerfectMixerGranted: Boolean,
        dspBypassed: Boolean,
        playerVolume: Float,
        sourceSampleRateHz: Int,
        streamSampleRateHz: Int,
        grantedMixerRateHz: Int,
        streamEncoding: Int,
        grantedMixerEncoding: Int,
        streamChannelCount: Int,
        grantedMixerChannelCount: Int,
        directUsbActive: Boolean = false,
        directUsbVolumeMode: DirectUsbVolumeMode = DirectUsbVolumeMode.INACTIVE,
        directUsbVolumePercent: Int = 100,
        directUsbMuted: Boolean = false,
        isDsdPcmConverted: Boolean = false
    ): Boolean {
        if (directUsbActive) {
            if (sdkInt < Build.VERSION_CODES.Q) return false
            if (!bitPerfectMode || !dspBypassed) return false
            if (isDsdPcmConverted) return false
            if (sourceSampleRateHz <= 0 || streamSampleRateHz != sourceSampleRateHz) return false
            if (directUsbMuted) return false
            return directUsbVolumeMode == DirectUsbVolumeMode.HARDWARE_UAC2 ||
                (directUsbVolumeMode == DirectUsbVolumeMode.DIGITAL_32BIT && directUsbVolumePercent == 100)
        }
        if (sdkInt < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        if (!isUsbDac) return false
        if (!bitPerfectMode) return false
        if (!bitPerfectMixerGranted) return false
        if (!dspBypassed || playerVolume != 1.0f) return false
        if (sourceSampleRateHz <= 0 || streamSampleRateHz <= 0 || grantedMixerRateHz <= 0) return false
        if (streamSampleRateHz != sourceSampleRateHz || streamSampleRateHz != grantedMixerRateHz) return false
        if (streamEncoding == AudioFormat.ENCODING_INVALID || streamEncoding != grantedMixerEncoding) return false
        if (streamChannelCount <= 0 || streamChannelCount != grantedMixerChannelCount) return false
        return true
    }

    fun computeBufferMs(
        bufferBytes: Int,
        streamSampleRateHz: Int,
        streamChannelCount: Int,
        streamEncodingLabel: String
    ): Float? {
        if (bufferBytes <= 0 || streamSampleRateHz <= 0 || streamChannelCount <= 0) return null
        val bytesPerSample = when (streamEncodingLabel) {
            "float32", "pcm32" -> 4
            "pcm24" -> 3
            "pcm16" -> 2
            else -> return null
        }
        val bytesPerSecond = streamSampleRateHz.toDouble() * streamChannelCount * bytesPerSample
        if (bytesPerSecond <= 0.0) return null
        return ((bufferBytes.toDouble() / bytesPerSecond) * 1000.0).toFloat()
    }

    fun describeActiveDspStages(dspCfg: DspConfig): List<String> = buildList {
        val usingParametric = dspCfg.eqMode == EqMode.PARAMETRIC
        val effectivePreAmpDb = if (usingParametric) {
            if (dspCfg.parametricBypass) 0f else dspCfg.parametricPreAmpDb
        } else {
            dspCfg.preAmpDb
        }
        if (effectivePreAmpDb != 0f) add("pre-amp")
        if (dspCfg.replayGainMode != ReplayGainMode.OFF) add("replaygain")
        if (dspCfg.eqEnabled) {
            if (usingParametric) {
                if (!dspCfg.parametricBypass &&
                    dspCfg.parametricBands.any { it.enabled && (it.gainDb != 0f || it.type != EqFilterType.PEAKING) }
                ) {
                    add("parametric eq")
                }
            } else if (dspCfg.bands.any { it.enabled && (it.gainDb != 0f || it.type != EqFilterType.PEAKING) }) {
                add("eq")
            }
        }
        if (dspCfg.crossfeedEnabled && dspCfg.crossfeedLevel > 0f) add("crossfeed")
        if (dspCfg.balance != 0f) add("balance")
        if (dspCfg.monoDownmixEnabled) add("mono")
        if (dspCfg.softLimiterEnabled) add("soft limiter")
    }

    fun parseUacRawDescriptors(raw: ByteArray): UacDescriptorSummary {
        if (raw.size < 2) return UacDescriptorSummary()
        val bitResolutions = linkedSetOf<Int>()
        val sampleRates = linkedSetOf<Int>()
        val subslotSizes = linkedSetOf<Int>()

        var offset = 0
        while (offset + 2 <= raw.size) {
            val length = raw[offset].toInt() and 0xFF
            val type = raw[offset + 1].toInt() and 0xFF
            if (length < 2 || offset + length > raw.size) break

            // CS_INTERFACE (0x24), FORMAT_TYPE subtype (0x02)
            if (type == 0x24 && length >= 6) {
                val subtype = raw[offset + 2].toInt() and 0xFF
                val formatType = raw[offset + 3].toInt() and 0xFF
                if (subtype == 0x02 && formatType == 1) {
                    if (length == 6) {
                        // UAC2 Format Type I: bSubslotSize (4), bBitResolution (5)
                        val subslot = raw[offset + 4].toInt() and 0xFF
                        val bitRes = raw[offset + 5].toInt() and 0xFF
                        if (subslot in 1..4) subslotSizes.add(subslot)
                        if (bitRes in 8..32) bitResolutions.add(bitRes)
                    } else if (length >= 11) {
                        // UAC1 Format Type I: bSubframeSize (5), bBitResolution (6), bSamFreqType (7)
                        val subslot = raw[offset + 5].toInt() and 0xFF
                        val bitRes = raw[offset + 6].toInt() and 0xFF
                        val samFreqType = raw[offset + 7].toInt() and 0xFF
                        if (subslot in 1..4) subslotSizes.add(subslot)
                        if (bitRes in 8..32) bitResolutions.add(bitRes)

                        if (samFreqType == 0) {
                            // Continuous range: tLowerSamFreq (3 bytes) + tUpperSamFreq (3 bytes)
                            if (offset + 14 <= offset + length) {
                                val minRate = read24BitLe(raw, offset + 8)
                                val maxRate = read24BitLe(raw, offset + 11)
                                if (minRate in 8000..768000) sampleRates.add(minRate)
                                if (maxRate in 8000..768000) sampleRates.add(maxRate)
                            }
                        } else {
                            for (i in 0 until samFreqType) {
                                val rateOffset = offset + 8 + i * 3
                                if (rateOffset + 3 > offset + length) break
                                val rate = read24BitLe(raw, rateOffset)
                                if (rate in 8000..768000) sampleRates.add(rate)
                            }
                        }
                    }
                }
            }
            offset += length
        }

        return UacDescriptorSummary(
            bitResolutions = bitResolutions.sorted(),
            sampleRatesHz = sampleRates.sorted(),
            subslotSizes = subslotSizes.sorted()
        )
    }

    private fun read24BitLe(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16)
}
