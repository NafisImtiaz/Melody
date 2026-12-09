package com.melody.app.audio

import android.media.AudioFormat
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Allocation-free (reusable staging buffer) PCM format converter for the direct
 * Android 14+ bit-perfect USB DAC AudioTrack path.
 */
@UnstableApi
class BitPerfectPcmConverter {

    private var stagingArray: ByteArray = ByteArray(0)
    private var stagingBuffer: ByteBuffer = ByteBuffer.wrap(stagingArray).order(ByteOrder.LITTLE_ENDIAN)

    /**
     * Converts [input] PCM bytes from Media3 [inputPcmEncoding] to Android [targetAudioFormatEncoding].
     * Advances [input]'s position by all consumed complete samples and returns a little-endian
     * [ByteBuffer] backed by a reusable array, positioned at 0 with limit set to bytes written.
     */
    fun convert(
        input: ByteBuffer,
        inputPcmEncoding: Int,
        targetAudioFormatEncoding: Int,
        isDop: Boolean = false
    ): ByteBuffer {
        require(isConversionSupported(inputPcmEncoding, targetAudioFormatEncoding, isDop)) {
            "Unsupported bit-perfect PCM conversion: in=$inputPcmEncoding -> out=$targetAudioFormatEncoding (isDop=$isDop)"
        }

        val inBps = bytesPerSampleForMedia3(inputPcmEncoding)
        val outBps = bytesPerSampleForAudioFormat(targetAudioFormatEncoding)
        val sampleCount = input.remaining() / inBps
        val outBytes = sampleCount * outBps

        ensureCapacity(outBytes)
        stagingBuffer.clear()
        stagingBuffer.limit(outBytes)

        if (sampleCount == 0) {
            return stagingBuffer
        }

        when {
            isPassThrough(inputPcmEncoding, targetAudioFormatEncoding) -> {
                input.get(stagingArray, 0, outBytes)
            }

            // 24-bit LE -> 32-bit LE: zero-pad LSB [0x00, b0, b1, b2] (preserves DoP markers in b2)
            inputPcmEncoding == C.ENCODING_PCM_24BIT && targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_32BIT -> {
                var outIdx = 0
                for (i in 0 until sampleCount) {
                    val b0 = input.get()
                    val b1 = input.get()
                    val b2 = input.get()
                    stagingArray[outIdx++] = 0
                    stagingArray[outIdx++] = b0
                    stagingArray[outIdx++] = b1
                    stagingArray[outIdx++] = b2
                }
            }

            // 16-bit LE -> 24-bit packed LE: zero-pad LSB [0x00, b0, b1]
            inputPcmEncoding == C.ENCODING_PCM_16BIT && targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                var outIdx = 0
                for (i in 0 until sampleCount) {
                    val b0 = input.get()
                    val b1 = input.get()
                    stagingArray[outIdx++] = 0
                    stagingArray[outIdx++] = b0
                    stagingArray[outIdx++] = b1
                }
            }

            // 16-bit LE -> 32-bit LE: zero-pad LSBs [0x00, 0x00, b0, b1]
            inputPcmEncoding == C.ENCODING_PCM_16BIT && targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_32BIT -> {
                var outIdx = 0
                for (i in 0 until sampleCount) {
                    val b0 = input.get()
                    val b1 = input.get()
                    stagingArray[outIdx++] = 0
                    stagingArray[outIdx++] = 0
                    stagingArray[outIdx++] = b0
                    stagingArray[outIdx++] = b1
                }
            }

            // 32-bit LE -> 24-bit packed LE (non-DoP only): keep top 24 bits [b1, b2, b3]
            inputPcmEncoding == C.ENCODING_PCM_32BIT && targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                var outIdx = 0
                for (i in 0 until sampleCount) {
                    input.get() // discard LSB
                    stagingArray[outIdx++] = input.get()
                    stagingArray[outIdx++] = input.get()
                    stagingArray[outIdx++] = input.get()
                }
            }

            // 32-bit float -> 24-bit packed LE (lossless for 24-bit FLAC/ALAC decoded to float)
            inputPcmEncoding == C.ENCODING_PCM_FLOAT && targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                var outIdx = 0
                for (i in 0 until sampleCount) {
                    val sample = input.float
                    val v = when {
                        sample.isNaN() -> 0
                        sample >= 1.0f -> 8388607
                        sample <= -1.0f -> -8388608
                        else -> (sample.toDouble() * 8388608.0).roundToInt().coerceIn(-8388608, 8388607)
                    }
                    stagingArray[outIdx++] = (v and 0xFF).toByte()
                    stagingArray[outIdx++] = ((v shr 8) and 0xFF).toByte()
                    stagingArray[outIdx++] = ((v shr 16) and 0xFF).toByte()
                }
            }

            // 32-bit float -> 32-bit LE integer
            inputPcmEncoding == C.ENCODING_PCM_FLOAT && targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_32BIT -> {
                var outIdx = 0
                for (i in 0 until sampleCount) {
                    val sample = input.float
                    val v = when {
                        sample.isNaN() -> 0
                        sample >= 1.0f -> Int.MAX_VALUE
                        sample <= -1.0f -> Int.MIN_VALUE
                        else -> (sample.toDouble() * 2147483648.0).roundToLong()
                            .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                            .toInt()
                    }
                    stagingArray[outIdx++] = (v and 0xFF).toByte()
                    stagingArray[outIdx++] = ((v shr 8) and 0xFF).toByte()
                    stagingArray[outIdx++] = ((v shr 16) and 0xFF).toByte()
                    stagingArray[outIdx++] = ((v shr 24) and 0xFF).toByte()
                }
            }

            // 32-bit float -> 16-bit LE integer
            inputPcmEncoding == C.ENCODING_PCM_FLOAT && targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_16BIT -> {
                var outIdx = 0
                for (i in 0 until sampleCount) {
                    val sample = input.float
                    val v = when {
                        sample.isNaN() -> 0
                        sample >= 1.0f -> 32767
                        sample <= -1.0f -> -32768
                        else -> (sample.toDouble() * 32768.0).roundToInt().coerceIn(-32768, 32767)
                    }
                    stagingArray[outIdx++] = (v and 0xFF).toByte()
                    stagingArray[outIdx++] = ((v shr 8) and 0xFF).toByte()
                }
            }
        }

        return stagingBuffer
    }

    private fun ensureCapacity(requiredBytes: Int) {
        if (stagingArray.size < requiredBytes) {
            stagingArray = ByteArray(requiredBytes)
            stagingBuffer = ByteBuffer.wrap(stagingArray).order(ByteOrder.LITTLE_ENDIAN)
        }
    }

    companion object {
        fun isPassThrough(inputPcmEncoding: Int, targetAudioFormatEncoding: Int): Boolean =
            (inputPcmEncoding == C.ENCODING_PCM_16BIT && targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_16BIT) ||
                (inputPcmEncoding == C.ENCODING_PCM_24BIT && targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_24BIT_PACKED) ||
                (inputPcmEncoding == C.ENCODING_PCM_32BIT && targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_32BIT) ||
                (inputPcmEncoding == C.ENCODING_PCM_FLOAT && targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_FLOAT)

        fun isConversionSupported(
            inputPcmEncoding: Int,
            targetAudioFormatEncoding: Int,
            isDop: Boolean = false
        ): Boolean {
            if (isDop) {
                return (inputPcmEncoding == C.ENCODING_PCM_24BIT &&
                    (targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_24BIT_PACKED ||
                        targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_32BIT)) ||
                    (inputPcmEncoding == C.ENCODING_PCM_32BIT &&
                        targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_32BIT)
            }
            if (isPassThrough(inputPcmEncoding, targetAudioFormatEncoding)) return true
            return when (inputPcmEncoding) {
                C.ENCODING_PCM_24BIT -> targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_32BIT
                C.ENCODING_PCM_16BIT ->
                    targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_24BIT_PACKED ||
                        targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_32BIT
                C.ENCODING_PCM_32BIT -> targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_24BIT_PACKED
                C.ENCODING_PCM_FLOAT ->
                    targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_24BIT_PACKED ||
                        targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_32BIT ||
                        targetAudioFormatEncoding == AudioFormat.ENCODING_PCM_16BIT
                else -> false
            }
        }

        fun bytesPerSampleForMedia3(pcmEncoding: Int): Int = when (pcmEncoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> 0
        }

        fun bytesPerSampleForAudioFormat(audioFormatEncoding: Int): Int = when (audioFormatEncoding) {
            AudioFormat.ENCODING_PCM_16BIT -> 2
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
            AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 4
            else -> 0
        }
    }
}
