package com.melody.app.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class EqFilterType(val label: String) {
    PEAKING("Bell"),
    LOW_SHELF("Low Shelf"),
    HIGH_SHELF("High Shelf"),
    LOW_CUT("Low Cut"),
    HIGH_CUT("High Cut"),
    NOTCH("Notch")
}

data class EqBandConfig(
    val index: Int,
    val frequencyHz: Float,
    val gainDb: Float = 0f,
    val q: Float = 1.41f,
    val type: EqFilterType = EqFilterType.PEAKING,
    val enabled: Boolean = true
)

/**
 * Direct Form II Transposed Biquad IIR filter (RBJ Audio EQ Cookbook).
 * Processes stereo channels independently in 64-bit double precision to avoid quantization noise.
 */
class BiquadFilter {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    // State per channel (left = 0, right = 1)
    private val z1 = DoubleArray(2)
    private val z2 = DoubleArray(2)

    fun configure(
        type: EqFilterType,
        sampleRateHz: Int,
        freqHz: Float,
        gainDb: Float,
        q: Float
    ) {
        val sr = sampleRateHz.coerceAtLeast(8000).toDouble()
        val f0 = freqHz.toDouble().coerceIn(10.0, sr * 0.48)
        val qVal = q.toDouble().coerceIn(0.1, 20.0)
        val w0 = 2.0 * PI * f0 / sr
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * qVal)
        val a = 10.0.pow(gainDb.toDouble() / 40.0)

        var rawB0 = 1.0
        var rawB1 = 0.0
        var rawB2 = 0.0
        var rawA0 = 1.0
        var rawA1 = 0.0
        var rawA2 = 0.0

        when (type) {
            EqFilterType.PEAKING -> {
                rawB0 = 1.0 + alpha * a
                rawB1 = -2.0 * cosW0
                rawB2 = 1.0 - alpha * a
                rawA0 = 1.0 + alpha / a
                rawA1 = -2.0 * cosW0
                rawA2 = 1.0 - alpha / a
            }
            EqFilterType.LOW_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                rawB0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                rawB1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                rawB2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                rawA0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                rawA1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                rawA2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
            }
            EqFilterType.HIGH_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
                rawB0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                rawB1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                rawB2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                rawA0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                rawA1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                rawA2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
            }
            EqFilterType.LOW_CUT -> {
                rawB0 = (1.0 + cosW0) / 2.0
                rawB1 = -(1.0 + cosW0)
                rawB2 = (1.0 + cosW0) / 2.0
                rawA0 = 1.0 + alpha
                rawA1 = -2.0 * cosW0
                rawA2 = 1.0 - alpha
            }
            EqFilterType.HIGH_CUT -> {
                rawB0 = (1.0 - cosW0) / 2.0
                rawB1 = 1.0 - cosW0
                rawB2 = (1.0 - cosW0) / 2.0
                rawA0 = 1.0 + alpha
                rawA1 = -2.0 * cosW0
                rawA2 = 1.0 - alpha
            }
            EqFilterType.NOTCH -> {
                rawB0 = 1.0
                rawB1 = -2.0 * cosW0
                rawB2 = 1.0
                rawA0 = 1.0 + alpha
                rawA1 = -2.0 * cosW0
                rawA2 = 1.0 - alpha
            }
        }

        b0 = rawB0 / rawA0
        b1 = rawB1 / rawA0
        b2 = rawB2 / rawA0
        a1 = rawA1 / rawA0
        a2 = rawA2 / rawA0
    }

    fun processSample(channel: Int, input: Double): Double {
        val out = b0 * input + z1[channel]
        z1[channel] = b1 * input - a1 * out + z2[channel]
        z2[channel] = b2 * input - a2 * out
        return out
    }

    fun reset() {
        z1.fill(0.0)
        z2.fill(0.0)
    }

    /**
     * Computes magnitude response in dB at [freqHz] for plotting the EQ curve.
     */
    fun magnitudeDbAt(freqHz: Float, sampleRateHz: Int): Double {
        val w = 2.0 * PI * freqHz / sampleRateHz.coerceAtLeast(8000)
        val cosW = cos(w)
        val cos2W = cos(2.0 * w)
        val sinW = sin(w)
        val sin2W = sin(2.0 * w)

        val numRe = b0 + b1 * cosW + b2 * cos2W
        val numIm = -(b1 * sinW + b2 * sin2W)
        val denRe = 1.0 + a1 * cosW + a2 * cos2W
        val denIm = -(a1 * sinW + a2 * sin2W)

        val magSq = (numRe * numRe + numIm * numIm) / (denRe * denRe + denIm * denIm).coerceAtLeast(1e-18)
        return 10.0 * kotlin.math.log10(magSq.coerceAtLeast(1e-18))
    }
}
