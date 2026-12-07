package com.melody.app.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

enum class DsdConversionQuality(val key: String, val label: String, val filterBytes: Int) {
    STANDARD("standard", "standard (64-tap)", 8),
    HIGH("high", "high quality (128-tap)", 16);

    companion object {
        fun fromKey(key: String?): DsdConversionQuality =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: HIGH
    }
}

enum class DsdTargetPcmRate(val key: String, val label: String, val rateHz: Int) {
    RATE_88200("88200", "88.2 kHz", 88_200),
    RATE_176400("176400", "176.4 kHz", 176_400);

    companion object {
        fun fromKey(key: String?): DsdTargetPcmRate =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: RATE_88200
    }
}

/**
 * Real-time byte-level Lookup Table (LUT) linear-phase low-pass FIR decimator
 * converting 1-bit DSD streams (.dsf LSB-first or .dff MSB-first) to 32-bit float PCM.
 *
 * Supports 64-tap (8 DSD bytes) and 128-tap (16 DSD bytes) symmetric Blackman-Harris
 * windowed-sinc low-pass filters with ~26 kHz cutoff to attenuate ultrasonic DSD noise
 * shaping (>50 kHz), plus +5.0 dB SACD level compensation clamped to [-1.0f, 1.0f].
 */
class DsdToPcmDecimator(
    val dsdSampleRateHz: Int,
    val channelCount: Int,
    val lsbFirst: Boolean,
    val quality: DsdConversionQuality = DsdConversionQuality.HIGH,
    val targetPcmRate: DsdTargetPcmRate = DsdTargetPcmRate.RATE_88200
) {
    init {
        require(dsdSampleRateHz > 0) { "dsdSampleRateHz must be > 0" }
        require(channelCount in 1..8) { "channelCount must be in 1..8" }
    }

    private val filterBytes: Int = quality.filterBytes
    private val filterMask: Int = filterBytes - 1

    val decimationRatio: Int = selectDecimationRatio(dsdSampleRateHz, targetPcmRate.rateHz)
    val bytesPerOutputSample: Int = decimationRatio / 8
    val outputSampleRateHz: Int = (dsdSampleRateHz / decimationRatio).coerceAtLeast(1)

    // lut[bytePos (0 until filterBytes)][byteVal (0..255)] -> weighted sum of the 8 DSD bits
    private val lut: Array<FloatArray> = buildLut(dsdSampleRateHz, lsbFirst, filterBytes)

    // Per-channel circular history buffers initialized to DSD silence (0x69)
    private val history: Array<ByteArray> = Array(channelCount) {
        ByteArray(filterBytes) { DSD_SILENCE_BYTE }
    }
    private val historyPos: IntArray = IntArray(channelCount)

    fun reset() {
        for (ch in 0 until channelCount) {
            history[ch].fill(DSD_SILENCE_BYTE)
            historyPos[ch] = 0
        }
    }

    /**
     * Decimates [byteCount] DSD bytes for [channelIndex] into [outPcm] starting at [outOffset].
     * Returns the number of 32-bit float PCM samples written (`byteCount / bytesPerOutputSample`).
     */
    fun decimateChannel(
        channelIndex: Int,
        dsdBytes: ByteArray,
        offset: Int,
        byteCount: Int,
        outPcm: FloatArray,
        outOffset: Int = 0
    ): Int {
        val outputSamples = byteCount / bytesPerOutputSample
        if (outputSamples <= 0) return 0

        val ring = history[channelIndex]
        var pos = historyPos[channelIndex]
        var inIdx = offset
        val step = bytesPerOutputSample
        val fb = filterBytes
        val mask = filterMask

        for (i in 0 until outputSamples) {
            for (b in 0 until step) {
                ring[pos] = dsdBytes[inIdx++]
                pos = (pos + 1) and mask
            }

            // Oldest byte is at `pos`, newest is at `(pos - 1) and mask`
            var sum = 0f
            for (k in 0 until fb) {
                val byteVal = ring[(pos + k) and mask].toInt() and 0xFF
                sum += lut[k][byteVal]
            }
            outPcm[outOffset + i] = sum.coerceIn(-1.0f, 1.0f)
        }

        historyPos[channelIndex] = pos
        return outputSamples
    }

    companion object {
        private const val CUTOFF_HZ = 26_000.0
        private const val SACD_GAIN_DB = 5.0
        const val DSD_SILENCE_BYTE: Byte = 0x69

        fun selectDecimationRatio(dsdSampleRateHz: Int): Int {
            return when (dsdSampleRateHz) {
                2_822_400 -> 32   // DSD64  -> 88,200 Hz
                5_644_800 -> 64   // DSD128 -> 88,200 Hz
                11_289_600 -> 64  // DSD256 -> 176,400 Hz
                22_579_200 -> 128 // DSD512 -> 176,400 Hz
                else -> {
                    var ratio = 8
                    while (dsdSampleRateHz / ratio > 176_400 && ratio < 512) {
                        ratio *= 2
                    }
                    ratio
                }
            }
        }

        fun selectDecimationRatio(dsdSampleRateHz: Int, targetPcmRateHz: Int): Int {
            val cappedTarget = targetPcmRateHz.coerceIn(44_100, 176_400)
            var ratio = 8
            while (dsdSampleRateHz / ratio > cappedTarget && ratio < 512) {
                ratio *= 2
            }
            return ratio
        }

        private fun buildLut(
            dsdSampleRateHz: Int,
            lsbFirst: Boolean,
            filterBytes: Int
        ): Array<FloatArray> {
            val filterTaps = filterBytes * 8
            val fcNorm = (CUTOFF_HZ / dsdSampleRateHz.toDouble()).coerceIn(0.0005, 0.45)
            val mid = (filterTaps - 1) / 2.0
            val taps = DoubleArray(filterTaps)
            var tapSum = 0.0

            for (n in 0 until filterTaps) {
                val x = n - mid
                val sinc = if (x == 0.0) {
                    2.0 * fcNorm
                } else {
                    sin(2.0 * PI * fcNorm * x) / (PI * x)
                }
                // 4-term Blackman-Harris window
                val wArg = (2.0 * PI * n) / (filterTaps - 1)
                val window = 0.35875 -
                    0.48829 * cos(wArg) +
                    0.14128 * cos(2.0 * wArg) -
                    0.01168 * cos(3.0 * wArg)
                val v = sinc * window
                taps[n] = v
                tapSum += v
            }

            val gain = 10.0.pow(SACD_GAIN_DB / 20.0)
            val scale = if (tapSum > 0.0) gain / tapSum else gain
            for (n in 0 until filterTaps) {
                taps[n] *= scale
            }

            return Array(filterBytes) { bytePos ->
                FloatArray(256) { byteVal ->
                    var acc = 0.0
                    val baseTap = bytePos * 8
                    for (bit in 0 until 8) {
                        val bitIsOne = if (lsbFirst) {
                            ((byteVal ushr bit) and 1) != 0
                        } else {
                            ((byteVal ushr (7 - bit)) and 1) != 0
                        }
                        val sample = if (bitIsOne) 1.0 else -1.0
                        acc += sample * taps[baseTap + bit]
                    }
                    acc.toFloat()
                }
            }
        }
    }
}
