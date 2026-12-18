package com.melody.app.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

enum class ReplayGainMode(val label: String) {
    OFF("off"),
    TRACK("track"),
    ALBUM("album")
}

data class DspConfig(
    val bitPerfectMode: Boolean = false,
    val eqEnabled: Boolean = true,
    val bands: List<EqBandConfig> = defaultEqBands(),
    val preAmpDb: Float = 0f,
    val autoPreAmpEnabled: Boolean = true,
    val crossfeedEnabled: Boolean = false,
    val crossfeedLevel: Float = 0.35f, // 0..1
    val balance: Float = 0f, // -1f (Left) .. +1f (Right)
    val monoDownmixEnabled: Boolean = false,
    val replayGainMode: ReplayGainMode = ReplayGainMode.OFF,
    val replayGainPreAmpDb: Float = 0f,
    val currentTrackReplayGainDb: Float = 0f,
    val currentAlbumReplayGainDb: Float = 0f,
    val softLimiterEnabled: Boolean = true
) {
    companion object {
        val DEFAULT_FREQUENCIES = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

        fun defaultEqBands(): List<EqBandConfig> = DEFAULT_FREQUENCIES.mapIndexed { idx, freq ->
            EqBandConfig(index = idx, frequencyHz = freq)
        }
    }
}

/**
 * Real-time audiophile PCM DSP pipeline injected into ExoPlayer's AudioSink:
 * ReplayGain + PreAmp -> 10-band Parametric/Graphic EQ -> Crossfeed -> Stereo Balance -> Soft Limiter -> FFT Tap.
 * When [DspConfig.bitPerfectMode] is true, acts as a zero-modification pass-through.
 */
@UnstableApi
@Singleton
class AudiophileDspProcessor @Inject constructor() : BaseAudioProcessor() {

    @Volatile
    private var config: DspConfig = DspConfig()

    @Volatile
    private var activeSampleRateHz: Int = 48000

    @Volatile
    var dopPassthroughActive: Boolean = false

    @Volatile
    var visualizerActive: Boolean = false

    private val filters = Array(10) { BiquadFilter() }
    private val activeFilterScratch = arrayOfNulls<BiquadFilter>(10)

    // Pre-computed 96 log-spaced probe frequencies (20 Hz .. 20 kHz) for zero-allocation headroom detection
    private val headroomProbeFreqs = FloatArray(96) { i ->
        (20.0 * 1000.0.pow(i / 95.0)).toFloat()
    }

    @Volatile
    private var autoHeadroomDb: Double = 0.0

    @Volatile
    private var gainSmoothingCoeff: Double = 1.0 - exp(-1.0 / (0.010 * 48000.0))

    private var currentMasterGain: Double = 1.0

    // Crossfeed state (first-order 700Hz LP + circular delay ~300us)
    private var crossfeedDelayBufferL = DoubleArray(64)
    private var crossfeedDelayBufferR = DoubleArray(64)
    private var crossfeedWriteIdx = 0
    private var crossfeedDelaySamples = 14
    private var crossfeedLpCoeff = 0.1
    private var crossfeedLpStateL = 0.0
    private var crossfeedLpStateR = 0.0

    // FFT Spectrum analyzer state (256-point real FFT -> 32 display bins)
    private val fftSize = 256
    private val fftBuffer = FloatArray(fftSize)
    private val fftReal = FloatArray(fftSize)
    private val fftImag = FloatArray(fftSize)
    private val hannWindow = FloatArray(fftSize) { i ->
        0.5f * (1f - cos(2.0 * PI * i / (fftSize - 1)).toFloat())
    }
    private var fftWritePos = 0
    private var lastFftUpdateNs = 0L
    private val _spectrumFlow = MutableStateFlow(FloatArray(32))
    val spectrumFlow: StateFlow<FloatArray> = _spectrumFlow.asStateFlow()

    private val totalBlocksProcessed = AtomicLong(0L)
    private val modifiedBlocksCount = AtomicLong(0L)

    fun getTotalBlocksProcessed(): Long = totalBlocksProcessed.get()

    fun getModifiedBlocksCount(): Long = modifiedBlocksCount.get()

    fun resetBlockCounters() {
        totalBlocksProcessed.set(0L)
        modifiedBlocksCount.set(0L)
    }

    fun isDspBypassed(): Boolean {
        val cfg = config
        if (cfg.bitPerfectMode || dopPassthroughActive) return true
        return !hasAnyActiveStage(cfg)
    }

    private fun hasAnyActiveStage(cfg: DspConfig): Boolean {
        if (cfg.softLimiterEnabled || cfg.monoDownmixEnabled) return true
        if (cfg.preAmpDb != 0f || cfg.balance != 0f) return true
        if (cfg.replayGainMode != ReplayGainMode.OFF) return true
        if (cfg.crossfeedEnabled && cfg.crossfeedLevel > 0f) return true
        if (cfg.eqEnabled && cfg.bands.any {
                it.enabled && (
                    it.gainDb != 0f ||
                        it.type == EqFilterType.LOW_CUT ||
                        it.type == EqFilterType.HIGH_CUT ||
                        it.type == EqFilterType.NOTCH
                    )
            }
        ) return true
        return false
    }

    fun updateConfig(newConfig: DspConfig) {
        config = newConfig
        reconfigureFilters()
    }

    fun getConfig(): DspConfig = config

    internal fun getAutoHeadroomDb(): Double = autoHeadroomDb

    private fun computeTargetMasterGain(cfg: DspConfig): Double {
        val rgDb = when (cfg.replayGainMode) {
            ReplayGainMode.OFF -> 0.0
            ReplayGainMode.TRACK -> (cfg.currentTrackReplayGainDb + cfg.replayGainPreAmpDb).toDouble()
            ReplayGainMode.ALBUM -> (cfg.currentAlbumReplayGainDb + cfg.replayGainPreAmpDb).toDouble()
        }
        val eqHeadroom = if (cfg.eqEnabled && cfg.autoPreAmpEnabled) autoHeadroomDb else 0.0
        val preAmp = cfg.preAmpDb.coerceIn(-12f, 12f).toDouble()
        val totalGainDb = (preAmp + eqHeadroom + rgDb).coerceIn(-36.0, 18.0)
        return 10.0.pow(totalGainDb / 20.0)
    }

    private fun reconfigureFilters(sampleRateHz: Int = activeSampleRateHz) {
        val sr = sampleRateHz.takeIf { it > 0 } ?: activeSampleRateHz.takeIf { it > 0 } ?: 48000
        activeSampleRateHz = sr
        val cfg = config
        cfg.bands.forEachIndexed { index, band ->
            if (index < filters.size) {
                val clampedGain = band.gainDb.coerceIn(-12f, 12f)
                filters[index].configure(
                    type = band.type,
                    sampleRateHz = sr,
                    freqHz = band.frequencyHz,
                    gainDb = if (cfg.eqEnabled && band.enabled) clampedGain else 0f,
                    q = band.q
                )
            }
        }

        // Evaluate combined EQ magnitude response across 96 log-spaced frequencies (20 Hz .. 20 kHz)
        // so overlapping boosted bands are attenuated automatically to prevent clipping.
        var maxCombinedDb = 0.0
        if (cfg.eqEnabled && cfg.autoPreAmpEnabled) {
            val bands = cfg.bands
            for (p in headroomProbeFreqs.indices) {
                val freq = headroomProbeFreqs[p]
                var totalDb = 0.0
                for (b in filters.indices) {
                    val band = bands.getOrNull(b)
                    if (band != null && band.enabled && (
                            band.gainDb != 0f ||
                                band.type == EqFilterType.LOW_CUT ||
                                band.type == EqFilterType.HIGH_CUT ||
                                band.type == EqFilterType.NOTCH
                            )
                    ) {
                        totalDb += filters[b].magnitudeDbAt(freq, sr)
                    }
                }
                if (totalDb > maxCombinedDb) {
                    maxCombinedDb = totalDb
                }
            }
        }
        val peakBoostDb = max(0.0, maxCombinedDb)
        autoHeadroomDb = if (peakBoostDb > 0.0) -peakBoostDb else 0.0
        gainSmoothingCoeff = 1.0 - exp(-1.0 / (0.010 * sr.toDouble()))

        // Crossfeed: ~300 microseconds delay, 700Hz low-pass
        crossfeedDelaySamples = ((0.00030 * sr).toInt()).coerceIn(4, 128)
        if (crossfeedDelayBufferL.size != crossfeedDelaySamples) {
            crossfeedDelayBufferL = DoubleArray(crossfeedDelaySamples)
            crossfeedDelayBufferR = DoubleArray(crossfeedDelaySamples)
            crossfeedWriteIdx = 0
        }
        crossfeedLpCoeff = 1.0 - exp(-2.0 * PI * 700.0 / sr)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (config.bitPerfectMode || dopPassthroughActive) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_24BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_32BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supported) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val outEncoding = C.ENCODING_PCM_16BIT
        val outFormat = AudioProcessor.AudioFormat(
            inputAudioFormat.sampleRate,
            inputAudioFormat.channelCount,
            outEncoding
        )
        reconfigureFilters(inputAudioFormat.sampleRate)
        return outFormat
    }

    override fun isActive(): Boolean {
        return !config.bitPerfectMode && !dopPassthroughActive && super.isActive()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val cfg = config
        totalBlocksProcessed.incrementAndGet()
        if (!cfg.bitPerfectMode && !dopPassthroughActive && hasAnyActiveStage(cfg)) {
            modifiedBlocksCount.incrementAndGet()
        }
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val encoding = inputAudioFormat.encoding
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            else -> 4
        }
        val outEncoding = outputAudioFormat.encoding
        val outBytesPerSample = if (outEncoding == C.ENCODING_PCM_16BIT) 2 else 4
        val frameCount = remaining / (bytesPerSample * channels)

        val outBuffer = replaceOutputBuffer(frameCount * channels * outBytesPerSample)
        val fftSubscribed = visualizerActive && _spectrumFlow.subscriptionCount.value > 0

        val isFastPassThrough = !cfg.eqEnabled &&
            !cfg.softLimiterEnabled &&
            !cfg.monoDownmixEnabled &&
            cfg.preAmpDb == 0f &&
            cfg.balance == 0f &&
            cfg.replayGainMode == ReplayGainMode.OFF &&
            !cfg.crossfeedEnabled &&
            encoding == outEncoding

        if (isFastPassThrough) {
            val copyBytes = frameCount * channels * bytesPerSample
            val srcSlice = inputBuffer.duplicate()
            srcSlice.limit(srcSlice.position() + copyBytes)
            outBuffer.put(srcSlice)
            if (fftSubscribed && System.nanoTime() - lastFftUpdateNs >= FFT_THROTTLE_NS && encoding == C.ENCODING_PCM_16BIT) {
                val tapSlice = inputBuffer.duplicate().order(inputBuffer.order())
                tapSlice.limit(tapSlice.position() + copyBytes)
                for (frame in 0 until frameCount) {
                    val l = tapSlice.short / 32768.0
                    val r = if (channels >= 2) tapSlice.short / 32768.0 else l
                    for (extra in 2 until channels) {
                        tapSlice.short
                    }
                    fftBuffer[fftWritePos++] = ((l + r) * 0.5).toFloat()
                    if (fftWritePos >= fftSize) {
                        fftWritePos = 0
                        computeSpectrumBars()
                        break
                    }
                }
            }
            inputBuffer.position(inputBuffer.position() + copyBytes)
            outBuffer.flip()
            return
        }

        fun readSample(): Double = when (encoding) {
            C.ENCODING_PCM_16BIT -> inputBuffer.short / 32768.0
            C.ENCODING_PCM_24BIT -> {
                val b0 = inputBuffer.get().toInt() and 0xFF
                val b1 = inputBuffer.get().toInt() and 0xFF
                val b2 = inputBuffer.get().toInt()
                ((b2 shl 16) or (b1 shl 8) or b0) / 8388608.0
            }
            C.ENCODING_PCM_32BIT -> inputBuffer.int / 2147483648.0
            else -> inputBuffer.float.toDouble().coerceIn(-1.0, 1.0)
        }

        fun writeSample(value: Double) {
            if (outEncoding == C.ENCODING_PCM_16BIT) {
                val s = (value.coerceIn(-1.0, 1.0) * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
                outBuffer.putShort(s)
            } else {
                outBuffer.putFloat(value.toFloat().coerceIn(-1.0f, 1.0f))
            }
        }

        val targetMasterGain = computeTargetMasterGain(cfg)
        val smoothCoeff = gainSmoothingCoeff
        val leftGain = if (cfg.balance > 0f) (1f - cfg.balance).toDouble() else 1.0
        val rightGain = if (cfg.balance < 0f) (1f + cfg.balance).toDouble() else 1.0
        val cfLevel = if (cfg.crossfeedEnabled) cfg.crossfeedLevel.toDouble().coerceIn(0.0, 0.8) else 0.0

        var activeFilterCount = 0
        if (cfg.eqEnabled) {
            val bands = cfg.bands
            for (b in filters.indices) {
                val band = bands.getOrNull(b)
                if (band != null && band.enabled && (
                        band.gainDb != 0f ||
                            band.type == EqFilterType.LOW_CUT ||
                            band.type == EqFilterType.HIGH_CUT ||
                            band.type == EqFilterType.NOTCH
                        )
                ) {
                    activeFilterScratch[activeFilterCount++] = filters[b]
                }
            }
        }

        for (frame in 0 until frameCount) {
            var l = readSample()
            var r = if (channels >= 2) readSample() else l

            // Skip extra channels if > 2
            for (extra in 2 until channels) {
                readSample()
            }

            val gainDiff = targetMasterGain - currentMasterGain
            currentMasterGain = if (abs(gainDiff) < 1e-5) {
                targetMasterGain
            } else {
                currentMasterGain + smoothCoeff * gainDiff
            }
            l *= currentMasterGain
            r *= currentMasterGain

            if (activeFilterCount > 0) {
                for (i in 0 until activeFilterCount) {
                    val filter = activeFilterScratch[i]!!
                    l = filter.processSample(0, l)
                    if (channels >= 2) {
                        r = filter.processSample(1, r)
                    }
                }
            }

            if (cfLevel > 0.0 && channels >= 2) {
                val delayedL = crossfeedDelayBufferL[crossfeedWriteIdx]
                val delayedR = crossfeedDelayBufferR[crossfeedWriteIdx]
                crossfeedDelayBufferL[crossfeedWriteIdx] = l
                crossfeedDelayBufferR[crossfeedWriteIdx] = r
                crossfeedWriteIdx = (crossfeedWriteIdx + 1) % crossfeedDelaySamples

                crossfeedLpStateL += crossfeedLpCoeff * (delayedL - crossfeedLpStateL)
                crossfeedLpStateR += crossfeedLpCoeff * (delayedR - crossfeedLpStateR)

                val direct = 1.0 - (cfLevel * 0.25)
                val newL = l * direct + crossfeedLpStateR * cfLevel
                val newR = r * direct + crossfeedLpStateL * cfLevel
                l = newL
                r = newR
            }

            if (cfg.monoDownmixEnabled && channels >= 2) {
                val mono = (l + r) * 0.5
                l = mono
                r = mono
            }

            if (cfg.softLimiterEnabled) {
                l = softLimit(l * leftGain)
                r = softLimit(r * rightGain)
            } else {
                l = (l * leftGain).coerceIn(-1.0, 1.0)
                r = (r * rightGain).coerceIn(-1.0, 1.0)
            }

            writeSample(l)
            if (channels >= 2) {
                writeSample(r)
            }
            for (extra in 2 until channels) {
                writeSample(0.0)
            }

            // Feed mono sum to FFT ring buffer only when a collector is subscribed
            if (fftSubscribed) {
                fftBuffer[fftWritePos++] = ((l + r) * 0.5).toFloat()
                if (fftWritePos >= fftSize) {
                    fftWritePos = 0
                    val nowNs = System.nanoTime()
                    if (nowNs - lastFftUpdateNs >= FFT_THROTTLE_NS) {
                        lastFftUpdateNs = nowNs
                        computeSpectrumBars()
                    }
                }
            }
        }

        outBuffer.flip()
    }

    internal fun softLimit(x: Double): Double {
        val threshold = 0.944
        val headroom = 1.0 - threshold
        return when {
            x > threshold -> threshold + headroom * tanh((x - threshold) / headroom)
            x < -threshold -> -threshold - headroom * tanh((-x - threshold) / headroom)
            else -> x
        }
    }

    private fun computeSpectrumBars() {
        lastFftUpdateNs = System.nanoTime()
        val real = fftReal
        val imag = fftImag
        for (i in 0 until fftSize) {
            real[i] = fftBuffer[i] * hannWindow[i]
            imag[i] = 0f
        }

        // Bit-reversal permutation
        var j = 0
        for (i in 1 until fftSize) {
            var bit = fftSize shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
            }
        }

        // Iterative Cooley-Tukey FFT
        var len = 2
        while (len <= fftSize) {
            val ang = -2.0 * PI / len
            val wLenRe = cos(ang).toFloat()
            val wLenIm = sin(ang).toFloat()
            var i = 0
            while (i < fftSize) {
                var wRe = 1f
                var wIm = 0f
                for (k in 0 until len / 2) {
                    val uRe = real[i + k]
                    val uIm = imag[i + k]
                    val vRe = real[i + k + len / 2] * wRe - imag[i + k + len / 2] * wIm
                    val vIm = real[i + k + len / 2] * wIm + imag[i + k + len / 2] * wRe
                    real[i + k] = uRe + vRe
                    imag[i + k] = uIm + vIm
                    real[i + k + len / 2] = uRe - vRe
                    imag[i + k + len / 2] = uIm - vIm
                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }

        // Group 128 positive bins into 32 logarithmic-ish bars (0..1)
        val bars = FloatArray(32)
        val half = fftSize / 2
        for (b in 0 until 32) {
            val start = (b * half) / 32
            val end = (((b + 1) * half) / 32).coerceAtLeast(start + 1)
            var peak = 0f
            for (k in start until end) {
                val mag = sqrt(real[k] * real[k] + imag[k] * imag[k]) / (fftSize / 2f)
                if (mag > peak) peak = mag
            }
            val db = (20f * (ln(peak.coerceAtLeast(1e-5f)) / ln(10f)))
            bars[b] = ((db + 60f) / 60f).coerceIn(0f, 1f)
        }
        _spectrumFlow.value = bars
    }

    companion object {
        private const val FFT_THROTTLE_NS = 33_000_000L
    }

    override fun onFlush() {
        reconfigureFilters(inputAudioFormat.sampleRate)
        currentMasterGain = computeTargetMasterGain(config)
        filters.forEach { it.reset() }
        crossfeedDelayBufferL.fill(0.0)
        crossfeedDelayBufferR.fill(0.0)
        crossfeedLpStateL = 0.0
        crossfeedLpStateR = 0.0
    }

    override fun onReset() {
        onFlush()
    }
}
