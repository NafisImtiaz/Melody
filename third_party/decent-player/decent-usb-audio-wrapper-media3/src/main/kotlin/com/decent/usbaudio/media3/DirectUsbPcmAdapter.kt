package com.decent.usbaudio.media3

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Selects the cleanest DAC-supported sample rate for Direct USB UAC 2.0 playback.
 *
 * Priority:
 * 1. Exact match if the DAC supports [inputRateHz] (regular PCM/FLAC stays 100% untouched).
 * 2. Highest supported 44.1 kHz-family high-res rate (352800, 176400, 88200) if supported.
 * 3. Highest supported rate <= 192000 Hz (preferring 192000 Hz on DACs like CX31993 for low CPU
 *    and clean ultrasonic filtering), or the lowest supported rate above 192000 Hz if none <= 192000 Hz.
 */
object DirectUsbRateSelector {

    private val HIGH_RES_44K_FAMILY = intArrayOf(352_800, 176_400, 88_200)

    fun selectTargetRate(inputRateHz: Int, dacSupportedRates: List<Int>): Int {
        if (inputRateHz <= 0 || dacSupportedRates.isEmpty()) return inputRateHz
        val supported = dacSupportedRates.filter { it > 0 }.distinct().sorted()
        if (supported.isEmpty()) return inputRateHz

        // 1. Exact match — never resample supported PCM/FLAC or supported DSD-PCM rates
        if (inputRateHz in supported) return inputRateHz

        // 2. Highest supported 44.1 kHz-family high-res rate (352.8k, 176.4k, 88.2k)
        if (inputRateHz % 44_100 == 0) {
            for (candidate in HIGH_RES_44K_FAMILY) {
                if (candidate in supported) return candidate
            }
        }

        // 3. Highest supported rate <= 192 kHz (e.g., 192 kHz on CX31993), else lowest supported > 192 kHz
        val bestUpTo192k = supported.lastOrNull { it <= 192_000 }
        return bestUpTo192k ?: supported.first()
    }
}

/**
 * Pure-Kotlin IEEE float32 -> signed 32-bit little-endian integer PCM (`S32_LE`) converter
 * for UAC 2.0 Format Type I USB endpoints.
 */
object DirectUsbPcmConverter {

    private const val INT32_FULL_SCALE = 2147483647.0

    fun float32ToInt32(sample: Float): Int {
        if (sample.isNaN()) return 0
        return (sample.toDouble().coerceIn(-1.0, 1.0) * INT32_FULL_SCALE).toInt()
    }

    /**
     * Converts all complete 32-bit IEEE float samples in [input] into signed 32-bit little-endian
     * integer PCM bytes (`S32_LE`), advancing [input] by the bytes consumed.
     */
    fun float32BufferToInt32Le(input: ByteBuffer): ByteArray {
        val src = input.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val sampleCount = src.remaining() / 4
        if (sampleCount <= 0) return ByteArray(0)
        val out = ByteArray(sampleCount * 4)
        var outIdx = 0
        for (i in 0 until sampleCount) {
            val v = float32ToInt32(src.float)
            out[outIdx++] = (v and 0xFF).toByte()
            out[outIdx++] = ((v ushr 8) and 0xFF).toByte()
            out[outIdx++] = ((v ushr 16) and 0xFF).toByte()
            out[outIdx++] = ((v ushr 24) and 0xFF).toByte()
        }
        return out
    }
}

/**
 * High-precision polyphase Blackman-Harris windowed-sinc PCM resampler outputting `S32_LE`.
 *
 * Uses a 32-tap linear-phase FIR kernel precomputed across 256 fractional phases with linear
 * phase interpolation and anti-aliasing cutoff at `0.45 * min(1.0, outRate / inRate)`, with
 * per-channel sliding history buffers for click-free streaming across arbitrary chunk sizes.
 */
@OptIn(UnstableApi::class)
class SincPcmResampler(
    val inputRateHz: Int,
    val outputRateHz: Int,
    val channelCount: Int
) {
    init {
        require(inputRateHz > 0) { "inputRateHz must be > 0" }
        require(outputRateHz > 0) { "outputRateHz must be > 0" }
        require(channelCount in 1..8) { "channelCount must be in 1..8" }
    }

    private val ratio: Double = inputRateHz.toDouble() / outputRateHz.toDouble()
    private val phaseTable: Array<DoubleArray> = buildPhaseTable(inputRateHz, outputRateHz)

    private var channelBuffers: Array<DoubleArray> = Array(channelCount) { DoubleArray(INITIAL_CAPACITY) }
    private var bufferedFrames: Int = HALF_TAPS - 1
    private var readPos: Double = (HALF_TAPS - 1).toDouble()

    fun reset() {
        for (ch in 0 until channelCount) {
            channelBuffers[ch].fill(0.0, 0, min(channelBuffers[ch].size, HALF_TAPS))
        }
        bufferedFrames = HALF_TAPS - 1
        readPos = (HALF_TAPS - 1).toDouble()
    }

    /**
     * Resamples all complete frames in [input] (encoded as [encoding]) and returns interleaved
     * signed 32-bit little-endian integer PCM bytes (`S32_LE`) at [outputRateHz].
     */
    fun processToInt32Le(input: ByteBuffer, encoding: Int): ByteArray {
        val bps = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> return ByteArray(0)
        }
        val frameBytes = bps * channelCount
        val src = input.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val inFrames = src.remaining() / frameBytes
        if (inFrames <= 0) return ByteArray(0)

        ensureCapacity(bufferedFrames + inFrames)
        decodeIntoChannelBuffers(src, encoding, inFrames)
        bufferedFrames += inFrames

        val maxOutFrames = (((bufferedFrames - HALF_TAPS) - readPos) / ratio).toInt() + 2
        if (maxOutFrames <= 0) return ByteArray(0)

        val outBytes = ByteArray(maxOutFrames * channelCount * 4)
        var outIdx = 0
        val limitPos = (bufferedFrames - HALF_TAPS).toDouble()

        while (readPos < limitPos) {
            val n = readPos.toInt()
            val frac = readPos - n
            val phaseFloat = frac * PHASES
            val p0 = phaseFloat.toInt().coerceIn(0, PHASES - 1)
            val p1 = p0 + 1
            val w1 = phaseFloat - p0
            val w0 = 1.0 - w1
            val t0 = phaseTable[p0]
            val t1 = phaseTable[p1]
            val base = n - (HALF_TAPS - 1)

            for (ch in 0 until channelCount) {
                val buf = channelBuffers[ch]
                var acc = 0.0
                for (k in 0 until TAPS) {
                    acc += buf[base + k] * (t0[k] * w0 + t1[k] * w1)
                }
                val v = (acc.coerceIn(-1.0, 1.0) * 2147483647.0).toInt()
                outBytes[outIdx++] = (v and 0xFF).toByte()
                outBytes[outIdx++] = ((v ushr 8) and 0xFF).toByte()
                outBytes[outIdx++] = ((v ushr 16) and 0xFF).toByte()
                outBytes[outIdx++] = ((v ushr 24) and 0xFF).toByte()
            }
            readPos += ratio
        }

        // Retain HALF_TAPS - 1 history samples before current readPos
        val keepStart = (readPos.toInt() - (HALF_TAPS - 1)).coerceAtLeast(0)
        if (keepStart > 0) {
            val keepCount = (bufferedFrames - keepStart).coerceAtLeast(0)
            for (ch in 0 until channelCount) {
                System.arraycopy(channelBuffers[ch], keepStart, channelBuffers[ch], 0, keepCount)
            }
            bufferedFrames = keepCount
            readPos -= keepStart
        }

        return if (outIdx == outBytes.size) outBytes else outBytes.copyOf(outIdx)
    }

    private fun decodeIntoChannelBuffers(src: ByteBuffer, encoding: Int, inFrames: Int) {
        val dstOffset = bufferedFrames
        when (encoding) {
            C.ENCODING_PCM_FLOAT -> {
                for (i in 0 until inFrames) {
                    val idx = dstOffset + i
                    for (ch in 0 until channelCount) {
                        val s = src.float
                        channelBuffers[ch][idx] = if (s.isNaN()) 0.0 else s.toDouble()
                    }
                }
            }
            C.ENCODING_PCM_16BIT -> {
                for (i in 0 until inFrames) {
                    val idx = dstOffset + i
                    for (ch in 0 until channelCount) {
                        channelBuffers[ch][idx] = src.short.toDouble() / 32768.0
                    }
                }
            }
            C.ENCODING_PCM_24BIT -> {
                for (i in 0 until inFrames) {
                    val idx = dstOffset + i
                    for (ch in 0 until channelCount) {
                        val b0 = src.get().toInt() and 0xFF
                        val b1 = src.get().toInt() and 0xFF
                        val b2 = src.get().toInt() // signed MSB
                        val sample = b0 or (b1 shl 8) or (b2 shl 16)
                        channelBuffers[ch][idx] = sample.toDouble() / 8388608.0
                    }
                }
            }
            C.ENCODING_PCM_32BIT -> {
                for (i in 0 until inFrames) {
                    val idx = dstOffset + i
                    for (ch in 0 until channelCount) {
                        channelBuffers[ch][idx] = src.int.toDouble() / 2147483648.0
                    }
                }
            }
        }
    }

    private fun ensureCapacity(requiredFrames: Int) {
        if (channelBuffers[0].size >= requiredFrames) return
        val newCap = maxOf(requiredFrames, channelBuffers[0].size * 2)
        for (ch in 0 until channelCount) {
            channelBuffers[ch] = channelBuffers[ch].copyOf(newCap)
        }
    }

    companion object {
        private const val HALF_TAPS = 16
        private const val TAPS = HALF_TAPS * 2 // 32
        private const val PHASES = 256
        private const val INITIAL_CAPACITY = 4096

        private fun buildPhaseTable(inputRateHz: Int, outputRateHz: Int): Array<DoubleArray> {
            val fc = 0.45 * min(1.0, outputRateHz.toDouble() / inputRateHz.toDouble())
            return Array(PHASES + 1) { p ->
                val frac = p.toDouble() / PHASES.toDouble()
                val taps = DoubleArray(TAPS)
                var sum = 0.0
                for (k in 0 until TAPS) {
                    val j = k - (HALF_TAPS - 1)
                    val d = frac - j
                    val x = 2.0 * fc * d
                    val sinc = if (abs(x) < 1e-12) 1.0 else sin(PI * x) / (PI * x)
                    val u = ((d + HALF_TAPS) / TAPS.toDouble()).coerceIn(0.0, 1.0)
                    val wArg = 2.0 * PI * u
                    val window = 0.35875 -
                        0.48829 * cos(wArg) +
                        0.14128 * cos(2.0 * wArg) -
                        0.01168 * cos(3.0 * wArg)
                    val v = sinc * window
                    taps[k] = v
                    sum += v
                }
                if (sum != 0.0) {
                    val inv = 1.0 / sum
                    for (k in 0 until TAPS) taps[k] *= inv
                }
                taps
            }
        }
    }
}
