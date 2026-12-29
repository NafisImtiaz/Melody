package com.melody.app.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class EqFilterType(val label: String, val shortCode: String) {
    PEAKING("Bell", "PK"),
    LOW_SHELF("Low Shelf", "LS"),
    HIGH_SHELF("High Shelf", "HS"),
    LOW_CUT("Low Cut", "HP"),
    HIGH_CUT("High Cut", "LP"),
    NOTCH("Notch", "NO"),
    BAND_PASS("Band Pass", "BP");

    val supportsGain: Boolean
        get() = this == PEAKING || this == LOW_SHELF || this == HIGH_SHELF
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
 * Processes stereo channels independently in 64-bit double precision and publishes
 * filter coefficients atomically via a `@Volatile` immutable snapshot so UI-thread
 * slider drags are immediately visible to the ExoPlayer audio thread without torn reads.
 */
class BiquadFilter {

    internal data class Coeffs(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double
    ) {
        companion object {
            val IDENTITY = Coeffs(1.0, 0.0, 0.0, 0.0, 0.0)
        }
    }

    @Volatile
    private var coeffs: Coeffs = Coeffs.IDENTITY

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
        coeffs = computeCoeffs(type, sampleRateHz, freqHz, gainDb, q)
    }

    fun processSample(channel: Int, input: Double): Double =
        processSample(channel, input, coeffs)

    internal fun processSample(channel: Int, input: Double, c: Coeffs): Double {
        val out = c.b0 * input + z1[channel]
        val nextZ1 = c.b1 * input - c.a1 * out + z2[channel]
        val nextZ2 = c.b2 * input - c.a2 * out
        if (!out.isFinite() || !nextZ1.isFinite() || !nextZ2.isFinite()) {
            z1[channel] = 0.0
            z2[channel] = 0.0
            return if (input.isFinite()) input else 0.0
        }
        z1[channel] = nextZ1
        z2[channel] = nextZ2
        return out
    }

    fun reset() {
        z1.fill(0.0)
        z2.fill(0.0)
    }

    /**
     * Computes magnitude response in dB at [freqHz] for plotting the EQ curve.
     */
    fun magnitudeDbAt(freqHz: Float, sampleRateHz: Int): Double =
        magnitudeDbAt(coeffs, freqHz, sampleRateHz)

    companion object {
        internal fun computeCoeffs(
            type: EqFilterType,
            sampleRateHz: Int,
            freqHz: Float,
            gainDb: Float,
            q: Float
        ): Coeffs {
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
                EqFilterType.BAND_PASS -> {
                    rawB0 = alpha
                    rawB1 = 0.0
                    rawB2 = -alpha
                    rawA0 = 1.0 + alpha
                    rawA1 = -2.0 * cosW0
                    rawA2 = 1.0 - alpha
                }
            }

            if (rawA0 == 0.0 || !rawA0.isFinite()) {
                return Coeffs.IDENTITY
            }

            val nb0 = rawB0 / rawA0
            val nb1 = rawB1 / rawA0
            val nb2 = rawB2 / rawA0
            val na1 = rawA1 / rawA0
            val na2 = rawA2 / rawA0
            return if (nb0.isFinite() && nb1.isFinite() && nb2.isFinite() && na1.isFinite() && na2.isFinite()) {
                Coeffs(nb0, nb1, nb2, na1, na2)
            } else {
                Coeffs.IDENTITY
            }
        }

        internal fun magnitudeDbAt(c: Coeffs, freqHz: Float, sampleRateHz: Int): Double {
            val w = 2.0 * PI * freqHz / sampleRateHz.coerceAtLeast(8000)
            val cosW = cos(w)
            val cos2W = cos(2.0 * w)
            val sinW = sin(w)
            val sin2W = sin(2.0 * w)

            val numRe = c.b0 + c.b1 * cosW + c.b2 * cos2W
            val numIm = -(c.b1 * sinW + c.b2 * sin2W)
            val denRe = 1.0 + c.a1 * cosW + c.a2 * cos2W
            val denIm = -(c.a1 * sinW + c.a2 * sin2W)

            val magSq = (numRe * numRe + numIm * numIm) / (denRe * denRe + denIm * denIm).coerceAtLeast(1e-18)
            return 10.0 * kotlin.math.log10(magSq.coerceAtLeast(1e-18))
        }
    }
}
