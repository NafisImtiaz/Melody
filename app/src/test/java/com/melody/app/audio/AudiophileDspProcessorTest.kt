package com.melody.app.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

@UnstableApi
class AudiophileDspProcessorTest {

    private fun generateStereoFloatSine(freqHz: Double, sampleRateHz: Int, frames: Int, amplitude: Float = 0.15f): ByteBuffer {
        val buf = ByteBuffer.allocate(frames * 2 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * i / sampleRateHz) * amplitude).toFloat()
            buf.putFloat(s)
            buf.putFloat(s)
        }
        buf.flip()
        return buf
    }

    private fun measurePcmFloatRms(buf: ByteBuffer, skipFrames: Int = 256): Double {
        val copy = buf.duplicate().order(ByteOrder.nativeOrder())
        val totalFloats = copy.remaining() / 4
        val startIdx = (skipFrames * 2).coerceAtMost(totalFloats)
        var sumSq = 0.0
        var count = 0
        for (i in 0 until totalFloats) {
            val v = copy.float.toDouble()
            assertThat(v.isFinite()).isTrue()
            if (i >= startIdx) {
                sumSq += v * v
                count++
            }
        }
        return if (count > 0) sqrt(sumSq / count) else 0.0
    }

    @Test
    fun configure_outputsPcmFloatForAllSupportedPcmInputs() {
        val proc = AudiophileDspProcessor()
        proc.updateConfig(DspConfig(bitPerfectMode = false, eqEnabled = true))
        val supportedEncodings = listOf(
            C.ENCODING_PCM_16BIT,
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_FLOAT
        )
        for (encoding in supportedEncodings) {
            val outFmt = proc.configure(AudioProcessor.AudioFormat(48000, 2, encoding))
            assertThat(outFmt.encoding).isEqualTo(C.ENCODING_PCM_FLOAT)
            assertThat(outFmt.sampleRate).isEqualTo(48000)
            assertThat(outFmt.channelCount).isEqualTo(2)
        }
    }

    @Test
    fun peakingBoostAndCut_measurablyAlter1kHzSineRms() {
        val sr = 48000
        val frames = 2048

        // Flat baseline
        val flatProc = AudiophileDspProcessor()
        flatProc.updateConfig(DspConfig(eqEnabled = true, softLimiterEnabled = false))
        val flatOutFmt = flatProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        assertThat(flatOutFmt.encoding).isEqualTo(C.ENCODING_PCM_FLOAT)
        flatProc.flush()
        flatProc.queueInput(generateStereoFloatSine(1000.0, sr, frames))
        val flatRms = measurePcmFloatRms(flatProc.output)

        // +12 dB at 1000 Hz (band index 5): always-on auto-headroom attenuates overall gain by ~12 dB
        // so 1 kHz stays near unity (~flat) while unboosted 125 Hz drops by ~12 dB (relative +12 dB boost).
        val boostProc = AudiophileDspProcessor()
        val boostBands = DspConfig.defaultEqBands().map {
            if (it.index == 5) it.copy(gainDb = 12f) else it
        }
        boostProc.updateConfig(DspConfig(eqEnabled = true, bands = boostBands, softLimiterEnabled = false))
        val boostOutFmt = boostProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        assertThat(boostOutFmt.encoding).isEqualTo(C.ENCODING_PCM_FLOAT)
        boostProc.flush()
        boostProc.queueInput(generateStereoFloatSine(1000.0, sr, frames))
        val boost1kRms = measurePcmFloatRms(boostProc.output)

        boostProc.flush()
        boostProc.queueInput(generateStereoFloatSine(125.0, sr, frames))
        val boost125Rms = measurePcmFloatRms(boostProc.output)

        // -12 dB at 1000 Hz (band index 5)
        val cutProc = AudiophileDspProcessor()
        val cutBands = DspConfig.defaultEqBands().map {
            if (it.index == 5) it.copy(gainDb = -12f) else it
        }
        cutProc.updateConfig(DspConfig(eqEnabled = true, bands = cutBands, softLimiterEnabled = false))
        val cutOutFmt = cutProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        assertThat(cutOutFmt.encoding).isEqualTo(C.ENCODING_PCM_FLOAT)
        cutProc.flush()
        cutProc.queueInput(generateStereoFloatSine(1000.0, sr, frames))
        val cutRms = measurePcmFloatRms(cutProc.output)

        // +12 dB relative boost (1 kHz vs unboosted 125 Hz is ~3.98x); -12 dB cut is ~0.25x
        assertThat(boost1kRms / boost125Rms).isGreaterThan(3.5)
        assertThat(boost1kRms).isWithin(0.03).of(flatRms)
        assertThat(cutRms / flatRms).isLessThan(0.30)
        assertThat(boostProc.getModifiedBlocksCount()).isEqualTo(2L)
    }

    @Test
    fun notchFilter_attenuatesTargetFrequencyEvenAtZeroGainDb() {
        val sr = 48000
        val frames = 2048

        val flatProc = AudiophileDspProcessor()
        flatProc.updateConfig(DspConfig(eqEnabled = false, softLimiterEnabled = false))
        val flatOutFmt = flatProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        assertThat(flatOutFmt.encoding).isEqualTo(C.ENCODING_PCM_FLOAT)
        flatProc.flush()
        flatProc.queueInput(generateStereoFloatSine(1000.0, sr, frames))
        val flatRms = measurePcmFloatRms(flatProc.output)

        val notchProc = AudiophileDspProcessor()
        val notchBands = DspConfig.defaultEqBands().map {
            if (it.index == 5) it.copy(type = EqFilterType.NOTCH, gainDb = 0f, q = 2.0f) else it
        }
        notchProc.updateConfig(DspConfig(eqEnabled = true, bands = notchBands, softLimiterEnabled = false))
        val notchOutFmt = notchProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        assertThat(notchOutFmt.encoding).isEqualTo(C.ENCODING_PCM_FLOAT)
        notchProc.flush()
        notchProc.queueInput(generateStereoFloatSine(1000.0, sr, frames))
        val notchRms = measurePcmFloatRms(notchProc.output)

        assertThat(notchRms / flatRms).isLessThan(0.15)
    }

    @Test
    fun bitPerfectMode_bypassesProcessorInConfigure() {
        val proc = AudiophileDspProcessor()
        proc.updateConfig(DspConfig(bitPerfectMode = true, eqEnabled = true))
        val outFmt = proc.configure(AudioProcessor.AudioFormat(96000, 2, C.ENCODING_PCM_FLOAT))
        assertThat(outFmt).isEqualTo(AudioProcessor.AudioFormat.NOT_SET)
        assertThat(proc.isActive()).isFalse()
    }

    @Test
    fun dopPassthroughActive_bypassesProcessorInConfigure() {
        val proc = AudiophileDspProcessor()
        proc.updateConfig(DspConfig(bitPerfectMode = false, eqEnabled = true))
        proc.dopPassthroughActive = true
        val outFmt = proc.configure(AudioProcessor.AudioFormat(176400, 2, C.ENCODING_PCM_24BIT))
        assertThat(outFmt).isEqualTo(AudioProcessor.AudioFormat.NOT_SET)
        assertThat(proc.isActive()).isFalse()
    }

    @Test
    fun pcm24Sub16BitSignal_preservedInFloatOutputWithout16BitQuantization() {
        val sr = 48000
        val frames = 1024
        val proc = AudiophileDspProcessor()
        proc.updateConfig(DspConfig(bitPerfectMode = false, eqEnabled = false, softLimiterEnabled = false))
        val outFmt = proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_24BIT))
        assertThat(outFmt.encoding).isEqualTo(C.ENCODING_PCM_FLOAT)
        proc.flush()

        // 24-bit integer amplitude of ±64 (out of 8,388,608 ≈ 7.63e-6) is strictly below
        // 16-bit PCM's 1 LSB (1/32768 ≈ 3.05e-5), so 16-bit output would quantize it to 0.
        val peak24 = 64
        val input = ByteBuffer.allocate(frames * 2 * 3).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val sample24 = (sin(2.0 * PI * 1000.0 * i / sr) * peak24).toInt()
            repeat(2) {
                input.put((sample24 and 0xFF).toByte())
                input.put(((sample24 ushr 8) and 0xFF).toByte())
                input.put(((sample24 ushr 16) and 0xFF).toByte())
            }
        }
        input.flip()

        proc.queueInput(input)
        val expectedRms = (peak24 / 8388608.0) / sqrt(2.0)
        val actualRms = measurePcmFloatRms(proc.output, skipFrames = 0)
        assertThat(actualRms).isGreaterThan(0.0)
        assertThat(actualRms).isWithin(expectedRms * 0.05).of(expectedRms)
    }

    @Test
    fun sonicAudioProcessor_supportsPcmFloatAtUnityAndNonUnitySpeed() {
        val sr = 48000
        val frames = 4096
        val floatFormat = AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT)

        // At 1.0x speed, SonicAudioProcessor accepts float and remains inactive (zero-copy bypass)
        val unitySonic = SonicAudioProcessor()
        unitySonic.setSpeed(1.0f)
        unitySonic.setPitch(1.0f)
        val unityOutFmt = unitySonic.configure(floatFormat)
        assertThat(unityOutFmt.encoding).isEqualTo(C.ENCODING_PCM_FLOAT)
        assertThat(unitySonic.isActive).isFalse()

        // At 1.25x speed, SonicAudioProcessor processes C.ENCODING_PCM_FLOAT natively without throwing
        val fastSonic = SonicAudioProcessor()
        fastSonic.setSpeed(1.25f)
        fastSonic.setPitch(1.0f)
        val fastOutFmt = fastSonic.configure(floatFormat)
        assertThat(fastOutFmt.encoding).isEqualTo(C.ENCODING_PCM_FLOAT)
        assertThat(fastSonic.isActive).isTrue()
        fastSonic.flush(AudioProcessor.StreamMetadata.DEFAULT)

        val input = generateStereoFloatSine(440.0, sr, frames, amplitude = 0.25f)
        fastSonic.queueInput(input)
        fastSonic.queueEndOfStream()

        val collected = mutableListOf<Float>()
        while (!fastSonic.isEnded) {
            val chunk = fastSonic.output
            if (!chunk.hasRemaining()) break
            val view = chunk.order(ByteOrder.nativeOrder())
            while (view.remaining() >= 4) {
                val sample = view.float
                assertThat(sample.isFinite()).isTrue()
                collected += sample
            }
        }
        assertThat(collected).isNotEmpty()
        val rms = sqrt(collected.sumOf { it.toDouble() * it.toDouble() } / collected.size)
        assertThat(rms).isGreaterThan(0.1)
    }

    @Test
    fun autoPreAmp_preventsBoostedSignalFromExceedingUnity() {
        val sr = 48000
        val frames = 2048
        val proc = AudiophileDspProcessor()
        val boostBands = DspConfig.defaultEqBands().map {
            if (it.index == 5) it.copy(gainDb = 12f) else it
        }
        proc.updateConfig(
            DspConfig(
                eqEnabled = true,
                bands = boostBands,
                autoPreAmpEnabled = true,
                softLimiterEnabled = false
            )
        )
        val outFmt = proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        assertThat(outFmt.encoding).isEqualTo(C.ENCODING_PCM_FLOAT)
        proc.flush()
        proc.queueInput(generateStereoFloatSine(1000.0, sr, frames, amplitude = 0.5f))
        val rms = measurePcmFloatRms(proc.output)
        // 0.5 sine RMS is ~0.353; with +12 dB boost and automatic -12 dB headroom, RMS stays near ~0.353
        assertThat(rms).isWithin(0.06).of(0.353)
    }

    @Test
    fun dspConfig_autoPreAmpEnabledDefaultsToTrue_andDisablingStopsHeadroomAttenuation() {
        assertThat(DspConfig().autoPreAmpEnabled).isTrue()

        val sr = 48000
        val frames = 2048
        val boostBands = DspConfig.defaultEqBands().map {
            if (it.index == 5) it.copy(gainDb = 12f) else it
        }

        val flatProc = AudiophileDspProcessor()
        flatProc.updateConfig(DspConfig(eqEnabled = true, softLimiterEnabled = false))
        flatProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        flatProc.flush()
        flatProc.queueInput(generateStereoFloatSine(1000.0, sr, frames, amplitude = 0.1f))
        val flatRms = measurePcmFloatRms(flatProc.output)

        val unattenuatedProc = AudiophileDspProcessor()
        unattenuatedProc.updateConfig(
            DspConfig(
                eqEnabled = true,
                bands = boostBands,
                autoPreAmpEnabled = false,
                softLimiterEnabled = false
            )
        )
        unattenuatedProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        unattenuatedProc.flush()
        assertThat(unattenuatedProc.getAutoHeadroomDb()).isEqualTo(0.0)
        unattenuatedProc.queueInput(generateStereoFloatSine(1000.0, sr, frames, amplitude = 0.1f))
        val unattenuatedRms = measurePcmFloatRms(unattenuatedProc.output)

        assertThat(unattenuatedRms / flatRms).isGreaterThan(3.5)
    }

    @Test
    fun overlappingBoostedBands_autoHeadroomPreventsClipping() {
        val sr = 48000
        val frames = 4096
        val proc = AudiophileDspProcessor()
        val overlappingBands = DspConfig.defaultEqBands().map {
            if (it.index == 0 || it.index == 1) it.copy(gainDb = 12f) else it
        }
        proc.updateConfig(
            DspConfig(
                eqEnabled = true,
                bands = overlappingBands,
                autoPreAmpEnabled = true,
                softLimiterEnabled = false
            )
        )
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        proc.flush()

        // Combined 31 Hz + 62 Hz at +12 dB overlaps > +12 dB, so headroom must be strictly below -12 dB
        assertThat(proc.getAutoHeadroomDb()).isLessThan(-12.0)

        proc.queueInput(generateStereoFloatSine(45.0, sr, frames, amplitude = 0.9f))
        val copy = proc.output.duplicate().order(ByteOrder.nativeOrder())
        val totalFloats = copy.remaining() / 4
        val skipSamples = 1024 * 2
        var maxAbs = 0.0
        for (i in 0 until totalFloats) {
            val v = kotlin.math.abs(copy.float.toDouble())
            if (i >= skipSamples && v > maxAbs) {
                maxAbs = v
            }
        }
        assertThat(maxAbs).isGreaterThan(0.5)
        assertThat(maxAbs).isLessThan(0.98)
    }

    @Test
    fun softLimit_isContinuousMonotonicAndBoundedAcrossThreshold() {
        val proc = AudiophileDspProcessor()
        val yBelow = proc.softLimit(0.943)
        val yAt = proc.softLimit(0.944)
        val yAbove = proc.softLimit(0.945)
        val yHot = proc.softLimit(1.5)

        // Below and at threshold are exact identity
        assertThat(yBelow).isWithin(1e-9).of(0.943)
        assertThat(yAt).isWithin(1e-9).of(0.944)
        // Continuous across 0.944 (no sudden drop like old tanh(0.944) ≈ 0.737)
        assertThat(yAbove).isGreaterThan(yAt)
        assertThat(yAbove - yAt).isLessThan(0.002)
        // Monotonically increasing and bounded within [-1.0, 1.0]
        assertThat(yHot).isGreaterThan(yAbove)
        assertThat(yHot).isAtMost(1.0)

        // Symmetric for negative samples
        assertThat(proc.softLimit(-0.943)).isWithin(1e-9).of(-0.943)
        assertThat(proc.softLimit(-0.944)).isWithin(1e-9).of(-0.944)
        assertThat(proc.softLimit(-0.945)).isLessThan(-0.944)
        assertThat(proc.softLimit(-1.5)).isAtLeast(-1.0)
        assertThat(proc.softLimit(-1.5)).isLessThan(proc.softLimit(-0.945))
    }

    @Test
    fun monoDownmix_outputsIdenticalMidSignalOnBothChannels() {
        val sr = 48000
        val frames = 128
        val proc = AudiophileDspProcessor()
        proc.updateConfig(
            DspConfig(
                eqEnabled = false,
                softLimiterEnabled = false,
                monoDownmixEnabled = true
            )
        )
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        proc.flush()

        val input = ByteBuffer.allocate(frames * 2 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            input.putFloat(0.6f)
            input.putFloat(-0.2f)
        }
        input.flip()
        proc.queueInput(input)

        val out = proc.output.duplicate().order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val l = out.float.toDouble()
            val r = out.float.toDouble()
            assertThat(l).isEqualTo(r)
            assertThat(l).isWithin(0.005).of(0.2)
        }
    }

    @Test
    fun parametricEq_sixteenBandsAndBandPassProcessAudio() {
        val sr = 48000
        val frames = 2048
        val sixteenBands = (0 until 16).map { idx ->
            val freq = when (idx) {
                15 -> 1000f
                else -> (40f + idx * 50f)
            }
            EqBandConfig(
                index = idx,
                frequencyHz = freq,
                gainDb = if (idx == 15) -12f else 0f,
                q = 1.41f,
                type = EqFilterType.PEAKING,
                enabled = true
            )
        }

        val flatProc = AudiophileDspProcessor()
        flatProc.updateConfig(
            DspConfig(
                eqEnabled = true,
                eqMode = EqMode.PARAMETRIC,
                parametricBands = DspConfig.defaultParametricBands(),
                softLimiterEnabled = false
            )
        )
        flatProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        flatProc.flush()
        flatProc.queueInput(generateStereoFloatSine(1000.0, sr, frames))
        val flatRms = measurePcmFloatRms(flatProc.output)

        val peqProc = AudiophileDspProcessor()
        peqProc.updateConfig(
            DspConfig(
                eqEnabled = true,
                eqMode = EqMode.PARAMETRIC,
                parametricBands = sixteenBands,
                softLimiterEnabled = false
            )
        )
        peqProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        peqProc.flush()
        peqProc.queueInput(generateStereoFloatSine(1000.0, sr, frames))
        val cut16thRms = measurePcmFloatRms(peqProc.output)

        // Band 16 (index 15) at -12 dB cuts 1 kHz RMS to ~0.25x
        assertThat(cut16thRms / flatRms).isLessThan(0.30)

        // Band-Pass at 1 kHz passes 1 kHz near unity and strongly attenuates 100 Hz even at gainDb = 0f
        val bpProc = AudiophileDspProcessor()
        bpProc.updateConfig(
            DspConfig(
                eqEnabled = true,
                eqMode = EqMode.PARAMETRIC,
                parametricBands = listOf(
                    EqBandConfig(0, 1000f, 0f, 2.0f, EqFilterType.BAND_PASS, true)
                ),
                softLimiterEnabled = false
            )
        )
        bpProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        bpProc.flush()
        bpProc.queueInput(generateStereoFloatSine(1000.0, sr, frames))
        val bp1kRms = measurePcmFloatRms(bpProc.output)

        bpProc.flush()
        bpProc.queueInput(generateStereoFloatSine(100.0, sr, frames))
        val bp100Rms = measurePcmFloatRms(bpProc.output)

        assertThat(bp1kRms / flatRms).isWithin(0.08).of(1.0)
        assertThat(bp100Rms / bp1kRms).isLessThan(0.15)
    }

    @Test
    fun parametricEq_bypassProducesExactDryPassThrough_andBitPerfectIsInactive() {
        val sr = 48000
        val frames = 1024
        val heavyBands = listOf(
            EqBandConfig(0, 1000f, -15f, 1.0f, EqFilterType.PEAKING, true),
            EqBandConfig(1, 1000f, 0f, 2.0f, EqFilterType.NOTCH, true)
        )

        val dryInput = generateStereoFloatSine(1000.0, sr, frames, amplitude = 0.4f)

        val bypassedProc = AudiophileDspProcessor()
        bypassedProc.updateConfig(
            DspConfig(
                eqEnabled = true,
                eqMode = EqMode.PARAMETRIC,
                parametricBands = heavyBands,
                parametricPreAmpDb = -12f,
                parametricBypass = true,
                softLimiterEnabled = false
            )
        )
        assertThat(bypassedProc.isDspBypassed()).isTrue()
        bypassedProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        bypassedProc.flush()
        bypassedProc.queueInput(dryInput.duplicate())
        val out = bypassedProc.output.duplicate().order(ByteOrder.nativeOrder())
        val expected = dryInput.duplicate().order(ByteOrder.nativeOrder())
        assertThat(out.remaining()).isEqualTo(expected.remaining())
        while (expected.hasRemaining()) {
            assertThat(out.float).isEqualTo(expected.float)
        }

        // Bit-Perfect mode completely bypasses processor even with active PEQ bands
        val bpModeProc = AudiophileDspProcessor()
        bpModeProc.updateConfig(
            DspConfig(
                bitPerfectMode = true,
                eqEnabled = true,
                eqMode = EqMode.PARAMETRIC,
                parametricBands = heavyBands,
                parametricBypass = false
            )
        )
        assertThat(bpModeProc.isDspBypassed()).isTrue()
        assertThat(bpModeProc.configure(AudioProcessor.AudioFormat(96000, 2, C.ENCODING_PCM_FLOAT)))
            .isEqualTo(AudioProcessor.AudioFormat.NOT_SET)
        assertThat(bpModeProc.isActive()).isFalse()
    }

    @Test
    fun parametricEq_autoHeadroomIncludesHalfDbSafetyMargin() {
        val sr = 48000
        val proc = AudiophileDspProcessor()
        proc.updateConfig(
            DspConfig(
                eqEnabled = true,
                eqMode = EqMode.PARAMETRIC,
                parametricBands = listOf(
                    EqBandConfig(0, 1000f, 6.0f, 1.41f, EqFilterType.PEAKING, true)
                ),
                autoPreAmpEnabled = true,
                softLimiterEnabled = false
            )
        )
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        proc.flush()

        // +6.0 dB peak + 0.5 dB safety margin => ~ -6.5 dB headroom
        assertThat(proc.getAutoHeadroomDbValue().toDouble()).isWithin(0.15).of(-6.5)
    }

    @Test
    fun crossfeed_blendsLowPassedOppositeChannelIntoSilentChannel() {
        val sr = 48000
        val frames = 4096
        val proc = AudiophileDspProcessor()
        proc.updateConfig(
            DspConfig(
                eqEnabled = false,
                softLimiterEnabled = false,
                crossfeedEnabled = true,
                crossfeedLevel = 0.5f
            )
        )
        assertThat(proc.isDspBypassed()).isFalse()
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))

        fun generateLeftOnlySine(freqHz: Double, amplitude: Float): ByteBuffer {
            val buf = ByteBuffer.allocate(frames * 2 * 4).order(ByteOrder.nativeOrder())
            for (i in 0 until frames) {
                val s = (sin(2.0 * PI * freqHz * i / sr) * amplitude).toFloat()
                buf.putFloat(s)
                buf.putFloat(0f)
            }
            buf.flip()
            return buf
        }

        fun measureChannelRms(buf: ByteBuffer, skipFrames: Int = 512): Pair<Double, Double> {
            val copy = buf.duplicate().order(ByteOrder.nativeOrder())
            val totalFrames = copy.remaining() / 8
            var sumSqL = 0.0
            var sumSqR = 0.0
            var count = 0
            for (f in 0 until totalFrames) {
                val l = copy.float.toDouble()
                val r = copy.float.toDouble()
                if (f >= skipFrames) {
                    sumSqL += l * l
                    sumSqR += r * r
                    count++
                }
            }
            return sqrt(sumSqL / count) to sqrt(sumSqR / count)
        }

        // Low-frequency (200 Hz < 700 Hz LPF cutoff) bleeds strongly into silent right channel
        proc.flush()
        proc.queueInput(generateLeftOnlySine(200.0, 0.6f))
        val (lowL, lowR) = measureChannelRms(proc.output)
        assertThat(lowL).isGreaterThan(0.20)
        assertThat(lowR).isGreaterThan(0.08)
        assertThat(lowR / lowL).isWithin(0.08).of(0.48)

        // High-frequency (8 kHz >> 700 Hz LPF cutoff) is heavily attenuated in crossfeed bleed
        proc.flush()
        proc.queueInput(generateLeftOnlySine(8000.0, 0.6f))
        val (highL, highR) = measureChannelRms(proc.output)
        assertThat(highR / highL).isLessThan(0.08)
        assertThat(highR / highL).isLessThan(lowR / lowL)
    }

    @Test
    fun crossfeed_monoLowFrequencyNeverExceedsUnity_andToggleOffOnClearsStaleState() {
        val sr = 48000
        val frames = 4096
        val proc = AudiophileDspProcessor()
        proc.updateConfig(
            DspConfig(
                eqEnabled = false,
                softLimiterEnabled = false,
                crossfeedEnabled = true,
                crossfeedLevel = 0.75f
            )
        )
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        proc.flush()

        // Centered/mono 100 Hz sine at 0.95 amplitude: even at max 75% crossfeed, gain must stay <= 1.0
        proc.queueInput(generateStereoFloatSine(100.0, sr, frames, amplitude = 0.95f))
        val out = proc.output.duplicate().order(ByteOrder.nativeOrder())
        val totalFloats = out.remaining() / 4
        val skipSamples = 512 * 2
        var maxAbs = 0.0
        for (i in 0 until totalFloats) {
            val v = kotlin.math.abs(out.float.toDouble())
            if (i >= skipSamples && v > maxAbs) {
                maxAbs = v
            }
        }
        assertThat(maxAbs).isGreaterThan(0.85)
        assertThat(maxAbs).isAtMost(0.96)

        // Fill delay buffer & LPF state with non-zero DC, toggle crossfeed off -> silence -> on -> silence
        val hotDc = ByteBuffer.allocate(256 * 2 * 4).order(ByteOrder.nativeOrder())
        repeat(256) {
            hotDc.putFloat(0.8f)
            hotDc.putFloat(0f)
        }
        hotDc.flip()
        proc.queueInput(hotDc)

        val silence1 = ByteBuffer.allocate(256 * 2 * 4).order(ByteOrder.nativeOrder())
        repeat(256 * 2) { silence1.putFloat(0f) }
        silence1.flip()
        proc.updateConfig(
            DspConfig(
                eqEnabled = false,
                softLimiterEnabled = false,
                crossfeedEnabled = false,
                crossfeedLevel = 0.75f
            )
        )
        proc.queueInput(silence1)

        val silence2 = ByteBuffer.allocate(256 * 2 * 4).order(ByteOrder.nativeOrder())
        repeat(256 * 2) { silence2.putFloat(0f) }
        silence2.flip()
        proc.updateConfig(
            DspConfig(
                eqEnabled = false,
                softLimiterEnabled = false,
                crossfeedEnabled = true,
                crossfeedLevel = 0.75f
            )
        )
        proc.queueInput(silence2)

        val afterToggleOut = proc.output.duplicate().order(ByteOrder.nativeOrder())
        while (afterToggleOut.hasRemaining()) {
            assertThat(afterToggleOut.float).isEqualTo(0f)
        }
    }

    @Test
    fun softLimiter_queueInput_roundsHotPeaksBelowHardClipAndPassesQuietSignalsThrough() {
        val sr = 48000
        val frames = 2048

        // +6 dB preamp (~1.995x) pushes a 0.51 amplitude sine to ~1.018 (above 0.944 threshold and 1.0 hard clip)
        val limitedProc = AudiophileDspProcessor()
        limitedProc.updateConfig(
            DspConfig(
                eqEnabled = false,
                preAmpDb = 6f,
                softLimiterEnabled = true
            )
        )
        assertThat(limitedProc.isDspBypassed()).isFalse()
        limitedProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        limitedProc.flush()
        limitedProc.queueInput(generateStereoFloatSine(1000.0, sr, frames, amplitude = 0.51f))

        val hardClipProc = AudiophileDspProcessor()
        hardClipProc.updateConfig(
            DspConfig(
                eqEnabled = false,
                preAmpDb = 6f,
                softLimiterEnabled = false
            )
        )
        hardClipProc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        hardClipProc.flush()
        hardClipProc.queueInput(generateStereoFloatSine(1000.0, sr, frames, amplitude = 0.51f))

        fun inspectPeaks(buf: ByteBuffer, skipFrames: Int = 256): Pair<Double, Int> {
            val copy = buf.duplicate().order(ByteOrder.nativeOrder())
            val totalFloats = copy.remaining() / 4
            val startIdx = skipFrames * 2
            var maxAbs = 0.0
            var fullScaleCount = 0
            for (i in 0 until totalFloats) {
                val absNorm = kotlin.math.abs(copy.float.toDouble())
                if (i >= startIdx) {
                    if (absNorm > maxAbs) maxAbs = absNorm
                    if (absNorm >= 0.99999) fullScaleCount++
                }
            }
            return maxAbs to fullScaleCount
        }

        val (limitedPeak, limitedFullScale) = inspectPeaks(limitedProc.output)
        val (hardClipPeak, hardClipFullScale) = inspectPeaks(hardClipProc.output)

        // Hard-clipped path saturates at full scale; soft limiter smoothly compresses below full scale
        assertThat(hardClipPeak).isAtLeast(0.999)
        assertThat(hardClipFullScale).isGreaterThan(100)
        assertThat(limitedPeak).isGreaterThan(0.944)
        assertThat(limitedPeak).isLessThan(0.999)
        assertThat(limitedFullScale).isEqualTo(0)

        // Quiet signal (0.2 * ~2x ≈ 0.4 < 0.944) is unaffected by soft limiter
        limitedProc.flush()
        limitedProc.queueInput(generateStereoFloatSine(1000.0, sr, frames, amplitude = 0.2f))
        val limitedQuietRms = measurePcmFloatRms(limitedProc.output)

        hardClipProc.flush()
        hardClipProc.queueInput(generateStereoFloatSine(1000.0, sr, frames, amplitude = 0.2f))
        val hardClipQuietRms = measurePcmFloatRms(hardClipProc.output)

        assertThat(limitedQuietRms).isWithin(1e-4).of(hardClipQuietRms)
    }

    @Test
    fun float32HeadroomAboveUnity_recoversCleanlyWithNegativePreAmp() {
        val sr = 48000
        val frames = 2048
        val proc = AudiophileDspProcessor()
        proc.updateConfig(
            DspConfig(
                eqEnabled = false,
                preAmpDb = -6.0206f, // ~0.5x linear attenuation
                softLimiterEnabled = false
            )
        )
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        proc.flush()

        // +3 dBFS float sine (~1.414f peak). Without premature clamping to [-1, 1],
        // -6 dB preamp attenuates peaks cleanly to ~0.707f (RMS ~0.5).
        // If premature clamping happened, peaks would be flattened to 1.0 * 0.5 = 0.5!
        val input = generateStereoFloatSine(1000.0, sr, frames, amplitude = 1.4142135f)
        proc.queueInput(input)

        val out = proc.output.duplicate().order(ByteOrder.nativeOrder())
        val skipFloats = 256 * 2
        var maxAbs = 0.0
        val total = out.remaining() / 4
        for (i in 0 until total) {
            val v = kotlin.math.abs(out.float.toDouble())
            assertThat(v.isFinite()).isTrue()
            if (i >= skipFloats && v > maxAbs) {
                maxAbs = v
            }
        }
        assertThat(maxAbs).isWithin(0.03).of(0.707)
    }

    @Test
    fun nonFiniteFloatInput_sanitizedWithoutPoisoningCrossfeedOrOutput() {
        val sr = 48000
        val frames = 512
        val proc = AudiophileDspProcessor()
        val bands = DspConfig.defaultEqBands().map {
            if (it.index == 5) it.copy(gainDb = 3f) else it
        }
        proc.updateConfig(
            DspConfig(
                eqEnabled = true,
                bands = bands,
                crossfeedEnabled = true,
                crossfeedLevel = 0.4f,
                softLimiterEnabled = true
            )
        )
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        proc.flush()

        val poison = ByteBuffer.allocate(frames * 2 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            if (i < 16) {
                poison.putFloat(Float.NaN)
                poison.putFloat(Float.POSITIVE_INFINITY)
            } else {
                val s = (sin(2.0 * PI * 1000.0 * i / sr) * 0.3).toFloat()
                poison.putFloat(s)
                poison.putFloat(s)
            }
        }
        poison.flip()

        proc.queueInput(poison)
        val out = proc.output.duplicate().order(ByteOrder.nativeOrder())
        var sumSqTail = 0.0
        var countTail = 0
        val total = out.remaining() / 4
        for (i in 0 until total) {
            val sample = out.float
            assertThat(sample.isFinite()).isTrue()
            assertThat(sample).isAtLeast(-1.0f)
            assertThat(sample).isAtMost(1.0f)
            if (i >= 256 * 2) {
                sumSqTail += sample.toDouble() * sample.toDouble()
                countTail++
            }
        }
        val tailRms = sqrt(sumSqTail / countTail)
        assertThat(tailRms).isGreaterThan(0.1)
    }

    @Test
    fun multichannelSixChannelAudio_preservesExtraChannelsWithMasterGain() {
        val sr = 48000
        val channels = 6
        val frames = 256
        val proc = AudiophileDspProcessor()
        proc.updateConfig(
            DspConfig(
                eqEnabled = false,
                preAmpDb = -6.0206f, // ~0.5x linear gain
                softLimiterEnabled = false
            )
        )
        proc.configure(AudioProcessor.AudioFormat(sr, channels, C.ENCODING_PCM_FLOAT))
        proc.flush()

        val input = ByteBuffer.allocate(frames * channels * 4).order(ByteOrder.nativeOrder())
        val channelLevels = floatArrayOf(0.8f, 0.6f, 0.5f, 0.4f, 0.3f, 0.2f)
        for (f in 0 until frames) {
            for (ch in 0 until channels) {
                input.putFloat(channelLevels[ch])
            }
        }
        input.flip()

        proc.queueInput(input)
        val out = proc.output.duplicate().order(ByteOrder.nativeOrder())
        // Check last frame (after gain smoothing settled)
        out.position((frames - 1) * channels * 4)
        for (ch in 0 until channels) {
            val actual = out.float
            assertThat(actual.toDouble()).isWithin(0.02).of(channelLevels[ch] * 0.5)
        }
    }

    @Test
    fun concurrentUpdateConfigAndQueueInput_producesFiniteOutputWithoutExceptions() {
        val sr = 48000
        val frames = 256
        val proc = AudiophileDspProcessor()
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        proc.flush()

        val stop = java.util.concurrent.atomic.AtomicBoolean(false)
        val failure = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
        val uiThread = Thread {
            var toggle = false
            while (!stop.get()) {
                try {
                    toggle = !toggle
                    val bands = DspConfig.defaultEqBands().mapIndexed { idx, b ->
                        b.copy(gainDb = if (toggle && idx % 2 == 0) 6f else -4f)
                    }
                    proc.updateConfig(
                        DspConfig(
                            eqEnabled = true,
                            eqMode = if (toggle) EqMode.GRAPHIC else EqMode.PARAMETRIC,
                            bands = bands,
                            parametricBands = DspConfig.defaultParametricBands().map {
                                it.copy(gainDb = if (toggle) 4f else -3f)
                            },
                            crossfeedEnabled = toggle,
                            crossfeedLevel = 0.35f,
                            softLimiterEnabled = true
                        )
                    )
                } catch (t: Throwable) {
                    failure.compareAndSet(null, t)
                    break
                }
            }
        }
        uiThread.start()
        try {
            repeat(200) {
                proc.queueInput(generateStereoFloatSine(1000.0, sr, frames, amplitude = 0.4f))
                val out = proc.output.duplicate().order(ByteOrder.nativeOrder())
                while (out.remaining() >= 4) {
                    val v = out.float
                    assertThat(v.isFinite()).isTrue()
                    assertThat(v).isAtLeast(-1.0f)
                    assertThat(v).isAtMost(1.0f)
                }
            }
        } finally {
            stop.set(true)
            uiThread.join(3000L)
        }
        assertThat(failure.get()).isNull()
    }
}
