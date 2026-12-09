package com.melody.app.audio

import android.media.AudioFormat
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

@UnstableApi
class BitPerfectPcmConverterTest {

    private fun toByteArray(buf: ByteBuffer): ByteArray {
        val copy = buf.duplicate()
        val out = ByteArray(copy.remaining())
        copy.get(out)
        return out
    }

    @Test
    fun pcm24ToPcm24Packed_preservesEveryByteIncludingDopMarkers() {
        val converter = BitPerfectPcmConverter()
        val inputBytes = byteArrayOf(
            0x11, 0x22, DsdDopPacker.MARKER_05,
            0x33, 0x44, DsdDopPacker.MARKER_05,
            0x55, 0x66, DsdDopPacker.MARKER_FA,
            0x77, 0x88.toByte(), DsdDopPacker.MARKER_FA
        )
        val input = ByteBuffer.wrap(inputBytes).order(ByteOrder.LITTLE_ENDIAN)

        val out = converter.convert(
            input = input,
            inputPcmEncoding = C.ENCODING_PCM_24BIT,
            targetAudioFormatEncoding = AudioFormat.ENCODING_PCM_24BIT_PACKED,
            isDop = true
        )

        assertThat(input.remaining()).isEqualTo(0)
        assertThat(toByteArray(out)).isEqualTo(inputBytes)
    }

    @Test
    fun pcm24ToPcm32_lsbZeroPadsWhilePreservingMsbAndDopMarkers() {
        val converter = BitPerfectPcmConverter()
        val inputBytes = byteArrayOf(
            0x12, 0x34, DsdDopPacker.MARKER_05,
            0xAB.toByte(), 0xCD.toByte(), DsdDopPacker.MARKER_FA
        )
        val input = ByteBuffer.wrap(inputBytes).order(ByteOrder.LITTLE_ENDIAN)

        val out = converter.convert(
            input = input,
            inputPcmEncoding = C.ENCODING_PCM_24BIT,
            targetAudioFormatEncoding = AudioFormat.ENCODING_PCM_32BIT,
            isDop = true
        )

        val expected = byteArrayOf(
            0x00, 0x12, 0x34, DsdDopPacker.MARKER_05,
            0x00, 0xAB.toByte(), 0xCD.toByte(), DsdDopPacker.MARKER_FA
        )
        assertThat(toByteArray(out)).isEqualTo(expected)
    }

    @Test
    fun pcm16ToPcm24PackedAndPcm32_preserveExactMsbAlignment() {
        val converter = BitPerfectPcmConverter()
        val sampleBytes = byteArrayOf(0x34, 0x12, 0x00, 0x80.toByte())

        val out24 = converter.convert(
            input = ByteBuffer.wrap(sampleBytes).order(ByteOrder.LITTLE_ENDIAN),
            inputPcmEncoding = C.ENCODING_PCM_16BIT,
            targetAudioFormatEncoding = AudioFormat.ENCODING_PCM_24BIT_PACKED
        )
        assertThat(toByteArray(out24)).isEqualTo(
            byteArrayOf(
                0x00, 0x34, 0x12,
                0x00, 0x00, 0x80.toByte()
            )
        )

        val out32 = converter.convert(
            input = ByteBuffer.wrap(sampleBytes).order(ByteOrder.LITTLE_ENDIAN),
            inputPcmEncoding = C.ENCODING_PCM_16BIT,
            targetAudioFormatEncoding = AudioFormat.ENCODING_PCM_32BIT
        )
        assertThat(toByteArray(out32)).isEqualTo(
            byteArrayOf(
                0x00, 0x00, 0x34, 0x12,
                0x00, 0x00, 0x00, 0x80.toByte()
            )
        )
    }

    @Test
    fun pcmFloatToPcm24Packed_roundTrips24BitSignedIntegersBitIdentically() {
        val converter = BitPerfectPcmConverter()
        val targets = intArrayOf(-8388608, -1, 0, 1, 8388607)
        val input = ByteBuffer.allocate(targets.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in targets) {
            input.putFloat(v / 8388608.0f)
        }
        input.flip()

        val out = converter.convert(
            input = input,
            inputPcmEncoding = C.ENCODING_PCM_FLOAT,
            targetAudioFormatEncoding = AudioFormat.ENCODING_PCM_24BIT_PACKED
        )
        val outBytes = toByteArray(out)
        assertThat(outBytes.size).isEqualTo(targets.size * 3)

        for (i in targets.indices) {
            val b0 = outBytes[i * 3].toInt() and 0xFF
            val b1 = outBytes[i * 3 + 1].toInt() and 0xFF
            val b2 = outBytes[i * 3 + 2].toInt() // sign-extended
            val decoded = (b2 shl 16) or (b1 shl 8) or b0
            assertThat(decoded).isEqualTo(targets[i])
        }
    }

    @Test
    fun pcmFloatToPcm32_clampsCleanlyAtIntMinAndMaxWithoutOverflow() {
        val converter = BitPerfectPcmConverter()
        val floats = floatArrayOf(-1.5f, -1.0f, 0.0f, 1.0f, 1.5f, Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY)
        val input = ByteBuffer.allocate(floats.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (f in floats) {
            input.putFloat(f)
        }
        input.flip()

        val out = converter.convert(
            input = input,
            inputPcmEncoding = C.ENCODING_PCM_FLOAT,
            targetAudioFormatEncoding = AudioFormat.ENCODING_PCM_32BIT
        )
        val decoded = IntArray(floats.size)
        val view = out.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        for (i in floats.indices) {
            decoded[i] = view.int
        }

        assertThat(decoded[0]).isEqualTo(Int.MIN_VALUE)
        assertThat(decoded[1]).isEqualTo(Int.MIN_VALUE)
        assertThat(decoded[2]).isEqualTo(0)
        assertThat(decoded[3]).isEqualTo(Int.MAX_VALUE)
        assertThat(decoded[4]).isEqualTo(Int.MAX_VALUE)
        assertThat(decoded[5]).isEqualTo(0)
        assertThat(decoded[6]).isEqualTo(Int.MIN_VALUE)
        assertThat(decoded[7]).isEqualTo(Int.MAX_VALUE)
    }

    @Test
    fun dopSafetyRule_rejectsFloatAnd16BitConversions() {
        assertThat(
            BitPerfectPcmConverter.isConversionSupported(
                C.ENCODING_PCM_24BIT,
                AudioFormat.ENCODING_PCM_24BIT_PACKED,
                isDop = true
            )
        ).isTrue()
        assertThat(
            BitPerfectPcmConverter.isConversionSupported(
                C.ENCODING_PCM_24BIT,
                AudioFormat.ENCODING_PCM_32BIT,
                isDop = true
            )
        ).isTrue()
        assertThat(
            BitPerfectPcmConverter.isConversionSupported(
                C.ENCODING_PCM_32BIT,
                AudioFormat.ENCODING_PCM_32BIT,
                isDop = true
            )
        ).isTrue()
        assertThat(
            BitPerfectPcmConverter.isConversionSupported(
                C.ENCODING_PCM_24BIT,
                AudioFormat.ENCODING_PCM_16BIT,
                isDop = true
            )
        ).isFalse()
        assertThat(
            BitPerfectPcmConverter.isConversionSupported(
                C.ENCODING_PCM_FLOAT,
                AudioFormat.ENCODING_PCM_24BIT_PACKED,
                isDop = true
            )
        ).isFalse()
    }
}
