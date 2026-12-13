package com.melody.app.audio

import androidx.media3.common.C
import com.decent.usbaudio.Uac2ClockRangeParser
import com.decent.usbaudio.media3.DirectUsbPcmConverter
import com.decent.usbaudio.media3.DirectUsbRateSelector
import com.decent.usbaudio.media3.SincPcmResampler
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class DirectUsbDsdPcmTest {

    @Test
    fun float32ToInt32_convertsBoundaryAndClampedValuesAccurately() {
        assertThat(DirectUsbPcmConverter.float32ToInt32(0.0f)).isEqualTo(0)
        assertThat(DirectUsbPcmConverter.float32ToInt32(1.0f)).isEqualTo(Int.MAX_VALUE)
        assertThat(DirectUsbPcmConverter.float32ToInt32(-1.0f)).isEqualTo(-Int.MAX_VALUE)
        assertThat(DirectUsbPcmConverter.float32ToInt32(1.75f)).isEqualTo(Int.MAX_VALUE)
        assertThat(DirectUsbPcmConverter.float32ToInt32(-2.5f)).isEqualTo(-Int.MAX_VALUE)
        assertThat(DirectUsbPcmConverter.float32ToInt32(Float.NaN)).isEqualTo(0)

        // Verify little-endian S32_LE byte serialization for ByteBuffer path
        val samples = floatArrayOf(0.0f, 1.0f, -1.0f, 1.5f)
        val input = ByteBuffer.allocate(samples.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { input.putFloat(it) }
        input.flip()

        val s32Bytes = DirectUsbPcmConverter.float32BufferToInt32Le(input)
        assertThat(s32Bytes.size).isEqualTo(16)
        val outInts = ByteBuffer.wrap(s32Bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertThat(outInts.int).isEqualTo(0)
        assertThat(outInts.int).isEqualTo(Int.MAX_VALUE)
        assertThat(outInts.int).isEqualTo(-Int.MAX_VALUE)
        assertThat(outInts.int).isEqualTo(Int.MAX_VALUE)
    }

    @Test
    fun selectTargetRate_matchesCx31993And44kFamilyDacsAndPreservesStandardFlac() {
        val cx31993Rates = listOf(16_000, 32_000, 44_100, 48_000, 96_000, 192_000, 384_000)

        // CX31993 does not support 88.2k / 176.4k / 352.8k -> picks 192000 Hz
        assertThat(DirectUsbRateSelector.selectTargetRate(352_800, cx31993Rates)).isEqualTo(192_000)
        assertThat(DirectUsbRateSelector.selectTargetRate(176_400, cx31993Rates)).isEqualTo(192_000)
        assertThat(DirectUsbRateSelector.selectTargetRate(88_200, cx31993Rates)).isEqualTo(192_000)

        // Standard FLAC rates supported by CX31993 stay 100% untouched
        assertThat(DirectUsbRateSelector.selectTargetRate(44_100, cx31993Rates)).isEqualTo(44_100)
        assertThat(DirectUsbRateSelector.selectTargetRate(48_000, cx31993Rates)).isEqualTo(48_000)
        assertThat(DirectUsbRateSelector.selectTargetRate(96_000, cx31993Rates)).isEqualTo(96_000)
        assertThat(DirectUsbRateSelector.selectTargetRate(192_000, cx31993Rates)).isEqualTo(192_000)
        assertThat(DirectUsbRateSelector.selectTargetRate(384_000, cx31993Rates)).isEqualTo(384_000)

        // DAC supporting 176.4k picks 176400 Hz for 352.8k input
        val dacWith176k = listOf(44_100, 48_000, 88_200, 96_000, 176_400, 192_000)
        assertThat(DirectUsbRateSelector.selectTargetRate(352_800, dacWith176k)).isEqualTo(176_400)

        // DAC supporting 352.8k picks exact 352800 Hz
        val dacWith352k = listOf(44_100, 48_000, 88_200, 96_000, 176_400, 192_000, 352_800, 384_000)
        assertThat(DirectUsbRateSelector.selectTargetRate(352_800, dacWith352k)).isEqualTo(352_800)
    }

    @Test
    fun uac2ClockRangeParser_parsesDiscreteSampleRatesAndIgnoresTruncatedTail() {
        val expectedRates = listOf(44_100, 48_000, 96_000, 192_000, 384_000)
        val payload = ByteBuffer.allocate(2 + expectedRates.size * 12).order(ByteOrder.LITTLE_ENDIAN)
        payload.putShort(expectedRates.size.toShort())
        for (rate in expectedRates) {
            payload.putInt(rate) // dMIN
            payload.putInt(rate) // dMAX
            payload.putInt(0)    // dRES
        }
        val parsed = Uac2ClockRangeParser.parseSampleRateRange(payload.array())
        assertThat(parsed).containsExactlyElementsIn(expectedRates).inOrder()

        // Truncated payload does not throw
        assertThat(Uac2ClockRangeParser.parseSampleRateRange(byteArrayOf(0x05, 0x00, 0x44))).isEmpty()
    }

    @Test
    fun sincPcmResampler_upsamples88kTo192kAndDownsamples352kTo192kCleanly() {
        // Upsample 88.2 kHz -> 192 kHz with a 1 kHz stereo sine wave across two chunks
        val up = SincPcmResampler(inputRateHz = 88_200, outputRateHz = 192_000, channelCount = 2)
        val inFrames = 882 // 10 ms
        val totalOut = ByteBuffer.allocate(20_000).order(ByteOrder.LITTLE_ENDIAN)
        var sampleIndex = 0
        repeat(2) {
            val buf = ByteBuffer.allocate(inFrames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until inFrames) {
                val v = (0.5 * sin(2.0 * PI * 1000.0 * sampleIndex / 88_200.0)).toFloat()
                buf.putFloat(v)
                buf.putFloat(v)
                sampleIndex++
            }
            buf.flip()
            val out = up.processToInt32Le(buf, C.ENCODING_PCM_FLOAT)
            totalOut.put(out)
        }
        totalOut.flip()
        val outFrames = totalOut.remaining() / 8
        // 20 ms at 192 kHz = ~3840 frames (minus 16-sample FIR lookahead latency)
        assertThat(outFrames).isAtLeast(3700)
        assertThat(outFrames).isAtMost(3900)

        // Verify steady-state peak amplitude stays close to 0.5 full scale (no static/clipping)
        var peak = 0.0
        for (f in 0 until outFrames) {
            val l = totalOut.int.toDouble() / 2147483647.0
            val r = totalOut.int.toDouble() / 2147483647.0
            assertThat(abs(l - r)).isLessThan(1e-5)
            if (f > 100) {
                peak = maxOf(peak, abs(l))
            }
        }
        assertThat(peak).isWithin(0.03).of(0.5)

        // Downsample 352.8 kHz -> 192 kHz with DC 0.25f
        val down = SincPcmResampler(inputRateHz = 352_800, outputRateHz = 192_000, channelCount = 2)
        val dcFrames = 3528 // 10 ms
        val dcBuf = ByteBuffer.allocate(dcFrames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(dcFrames * 2) { dcBuf.putFloat(0.25f) }
        dcBuf.flip()
        val dcOut = down.processToInt32Le(dcBuf, C.ENCODING_PCM_FLOAT)
        val dcOutFrames = dcOut.size / 8
        assertThat(dcOutFrames).isAtLeast(1850)
        val dcView = ByteBuffer.wrap(dcOut).order(ByteOrder.LITTLE_ENDIAN)
        // Skip initial 32 frames of filter warm-up, then verify exact DC gain
        dcView.position(64 * 8)
        val midSample = dcView.int.toDouble() / 2147483647.0
        assertThat(midSample).isWithin(0.005).of(0.25)
    }
}
