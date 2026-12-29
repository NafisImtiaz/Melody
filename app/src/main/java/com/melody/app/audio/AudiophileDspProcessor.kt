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

enum class EqMode {
    GRAPHIC,
    PARAMETRIC
}

data class DspConfig(
    val bitPerfectMode: Boolean = false,
    val eqEnabled: Boolean = false,
    val eqMode: EqMode = EqMode.GRAPHIC,
    val bands: List<EqBandConfig> = defaultEqBands(),
    val preAmpDb: Float = 0f,
    val parametricBands: List<EqBandConfig> = defaultParametricBands(),
    val parametricPreAmpDb: Float = 0f,
    val parametricBypass: Boolean = false,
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
        const val MAX_EQ_BANDS = 16
        val DEFAULT_FREQUENCIES = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

        fun defaultEqBands(): List<EqBandConfig> = DEFAULT_FREQUENCIES.mapIndexed { idx, freq ->
            EqBandConfig(index = idx, frequencyHz = freq)
        }

        fun defaultParametricBands(): List<EqBandConfig> = listOf(
            EqBandConfig(index = 0, frequencyHz = 60f, gainDb = 0f, q = 0.71f, type = EqFilterType.LOW_SHELF, enabled = true),
            EqBandConfig(index = 1, frequencyHz = 250f, gainDb = 0f, q = 1.0f, type = EqFilterType.PEAKING, enabled = true),
            EqBandConfig(index = 2, frequencyHz = 1000f, gainDb = 0f, q = 1.0f, type = EqFilterType.PEAKING, enabled = true),
            EqBandConfig(index = 3, frequencyHz = 4000f, gainDb = 0f, q = 1.0f, type = EqFilterType.PEAKING, enabled = true),
            EqBandConfig(index = 4, frequencyHz = 10000f, gainDb = 0f, q = 0.71f, type = EqFilterType.HIGH_SHELF, enabled = true)
        )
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

    private val filters = Array(DspConfig.MAX_EQ_BANDS) { BiquadFilter() }
    private var extraChannelScratch = DoubleArray(14)

    // Pre-computed 96 log-spaced probe frequencies (20 Hz .. 20 kHz) for zero-allocation headroom detection
    private val headroomProbeFreqs = FloatArray(96) { i ->
        (20.0 * 1000.0.pow(i / 95.0)).toFloat()
    }

    /**
     * Immutable snapshot of filter coefficients and derived DSP parameters published atomically
     * across UI (`updateConfig`) and audio (`onConfigure` / `queueInput`) threads so `queueInput()`
     * never observes torn filter banks or mismatched headroom/sample-rate state.
     */
    private class FilterBankSnapshot(
        val config: DspConfig,
        val sampleRateHz: Int,
        val coeffs: Array<BiquadFilter.Coeffs>,
        val activeIndices: IntArray,
        val autoHeadroomDb: Double,
        val gainSmoothingCoeff: Double,
        val crossfeedLpCoeff: Double
    )

    private val snapshotLock = Any()

    @Volatile
    private var filterSnapshot: FilterBankSnapshot = buildFilterSnapshot(DspConfig(), 48000)

    @Volatile
    private var autoHeadroomDb: Double = 0.0

    private val _autoHeadroomDbFlow = MutableStateFlow(0f)
    val autoHeadroomDbFlow: StateFlow<Float> = _autoHeadroomDbFlow.asStateFlow()

    private var currentMasterGain: Double = 1.0

    // Crossfeed state (first-order 700Hz LP + circular delay ~300us).
    // Delay buffer resizing is confined to the audio thread (onConfigure/onFlush) via an
    // immutable-size holder so UI-thread updateConfig() calls can never race queueInput().
    private class CrossfeedDelayState(
        val delaySamples: Int,
        val bufferL: DoubleArray = DoubleArray(delaySamples),
        val bufferR: DoubleArray = DoubleArray(delaySamples)
    ) {
        var writeIdx: Int = 0

        fun reset() {
            bufferL.fill(0.0)
            bufferR.fill(0.0)
            writeIdx = 0
        }
    }

    @Volatile
    private var crossfeedState = CrossfeedDelayState(14)

    private var crossfeedLpStateL = 0.0
    private var crossfeedLpStateR = 0.0
    private var crossfeedWasActive = false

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

    private fun isBandEffectivelyActive(band: EqBandConfig): Boolean =
        band.enabled && (band.gainDb != 0f || !band.type.supportsGain)

    private fun effectivePreAmpDb(cfg: DspConfig): Float = when {
        cfg.eqMode == EqMode.PARAMETRIC && cfg.parametricBypass -> 0f
        cfg.eqMode == EqMode.PARAMETRIC -> cfg.parametricPreAmpDb.coerceIn(-18f, 6f)
        else -> cfg.preAmpDb.coerceIn(-12f, 12f)
    }

    private fun hasAnyActiveEqBand(cfg: DspConfig): Boolean {
        if (!cfg.eqEnabled) return false
        if (cfg.eqMode == EqMode.PARAMETRIC && cfg.parametricBypass) return false
        val bands = if (cfg.eqMode == EqMode.PARAMETRIC) cfg.parametricBands else cfg.bands
        val limit = minOf(bands.size, filters.size)
        for (i in 0 until limit) {
            if (isBandEffectivelyActive(bands[i])) return true
        }
        return false
    }

    private fun hasAnyActiveStage(cfg: DspConfig): Boolean {
        if (cfg.softLimiterEnabled || cfg.monoDownmixEnabled) return true
        if (effectivePreAmpDb(cfg) != 0f || cfg.balance != 0f) return true
        if (cfg.replayGainMode != ReplayGainMode.OFF) return true
        if (cfg.crossfeedEnabled && cfg.crossfeedLevel > 0f) return true
        if (hasAnyActiveEqBand(cfg)) return true
        return false
    }

    fun updateConfig(newConfig: DspConfig) {
        synchronized(snapshotLock) {
            config = newConfig
            publishSnapshotLocked(newConfig, activeSampleRateHz)
        }
    }

    fun getConfig(): DspConfig = config

    internal fun getAutoHeadroomDb(): Double = autoHeadroomDb

    fun getAutoHeadroomDbValue(): Float = autoHeadroomDb.toFloat()

    private fun computeTargetMasterGain(cfg: DspConfig, headroomDb: Double): Double {
        val rgDb = when (cfg.replayGainMode) {
            ReplayGainMode.OFF -> 0.0
            ReplayGainMode.TRACK -> (cfg.currentTrackReplayGainDb + cfg.replayGainPreAmpDb).toDouble()
            ReplayGainMode.ALBUM -> (cfg.currentAlbumReplayGainDb + cfg.replayGainPreAmpDb).toDouble()
        }
        val isPeqBypassed = cfg.eqMode == EqMode.PARAMETRIC && cfg.parametricBypass
        val eqHeadroom = if (cfg.eqEnabled && !isPeqBypassed && cfg.autoPreAmpEnabled) headroomDb else 0.0
        val preAmp = effectivePreAmpDb(cfg).toDouble()
        val totalGainDb = (preAmp + eqHeadroom + rgDb).coerceIn(-36.0, 18.0)
        return 10.0.pow(totalGainDb / 20.0)
    }

    private fun buildFilterSnapshot(cfg: DspConfig, sampleRateHz: Int): FilterBankSnapshot {
        val sr = sampleRateHz.takeIf { it > 0 } ?: 48000
        val isParametric = cfg.eqMode == EqMode.PARAMETRIC
        val isPeqBypassed = isParametric && cfg.parametricBypass
        val activeBands = if (isParametric) cfg.parametricBands else cfg.bands
        val maxGain = if (isParametric) 15f else 12f
        val minQ = if (isParametric) 0.1f else 0.3f
        val maxQ = if (isParametric) 18.0f else 10.0f

        val activeIdxBuf = IntArray(DspConfig.MAX_EQ_BANDS)
        var activeCount = 0
        val coeffs = Array(DspConfig.MAX_EQ_BANDS) { index ->
            val band = activeBands.getOrNull(index)
            if (band != null && cfg.eqEnabled && !isPeqBypassed && band.enabled) {
                if (isBandEffectivelyActive(band)) {
                    activeIdxBuf[activeCount++] = index
                }
                val clampedGain = if (band.type.supportsGain) band.gainDb.coerceIn(-maxGain, maxGain) else 0f
                BiquadFilter.computeCoeffs(
                    type = band.type,
                    sampleRateHz = sr,
                    freqHz = band.frequencyHz.coerceIn(20f, 20000f),
                    gainDb = clampedGain,
                    q = band.q.coerceIn(minQ, maxQ)
                )
            } else {
                BiquadFilter.Coeffs.IDENTITY
            }
        }
        val activeIndices = activeIdxBuf.copyOf(activeCount)

        // Evaluate combined EQ magnitude response across 96 log-spaced frequencies (20 Hz .. 20 kHz)
        // so overlapping boosted bands are attenuated automatically to prevent clipping.
        var maxCombinedDb = 0.0
        if (cfg.eqEnabled && !isPeqBypassed && cfg.autoPreAmpEnabled && activeIndices.isNotEmpty()) {
            for (p in headroomProbeFreqs.indices) {
                val freq = headroomProbeFreqs[p]
                var totalDb = 0.0
                for (b in activeIndices) {
                    totalDb += BiquadFilter.magnitudeDbAt(coeffs[b], freq, sr)
                }
                if (totalDb > maxCombinedDb) {
                    maxCombinedDb = totalDb
                }
            }
        }
        val peakBoostDb = max(0.0, maxCombinedDb)
        val headroom = if (peakBoostDb > 0.0) {
            if (isParametric) {
                -(peakBoostDb + 0.5).coerceAtMost(24.0)
            } else {
                -peakBoostDb
            }
        } else {
            0.0
        }
        val smoothingCoeff = 1.0 - exp(-1.0 / (0.010 * sr.toDouble()))
        val lpCoeff = 1.0 - exp(-2.0 * PI * 700.0 / sr)
        return FilterBankSnapshot(
            config = cfg,
            sampleRateHz = sr,
            coeffs = coeffs,
            activeIndices = activeIndices,
            autoHeadroomDb = headroom,
            gainSmoothingCoeff = smoothingCoeff,
            crossfeedLpCoeff = lpCoeff
        )
    }

    private fun publishSnapshotLocked(cfg: DspConfig, sampleRateHz: Int): FilterBankSnapshot {
        val sr = sampleRateHz.takeIf { it > 0 } ?: activeSampleRateHz.takeIf { it > 0 } ?: 48000
        val snap = buildFilterSnapshot(cfg, sr)
        filterSnapshot = snap
        autoHeadroomDb = snap.autoHeadroomDb
        _autoHeadroomDbFlow.value = snap.autoHeadroomDb.toFloat()
        return snap
    }

    private fun reconfigureFiltersOnAudioThread(sampleRateHz: Int): FilterBankSnapshot {
        return synchronized(snapshotLock) {
            val sr = sampleRateHz.takeIf { it > 0 } ?: activeSampleRateHz.takeIf { it > 0 } ?: 48000
            activeSampleRateHz = sr
            publishSnapshotLocked(config, sr)
        }
    }

    private fun reconfigureCrossfeedDelayOnAudioThread(sampleRateHz: Int) {
        val sr = sampleRateHz.takeIf { it > 0 } ?: activeSampleRateHz.takeIf { it > 0 } ?: 48000
        val delaySamples = ((0.00030 * sr).toInt()).coerceIn(4, 128)
        if (crossfeedState.delaySamples != delaySamples) {
            crossfeedState = CrossfeedDelayState(delaySamples)
        }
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
        val outEncoding = C.ENCODING_PCM_FLOAT
        val outFormat = AudioProcessor.AudioFormat(
            inputAudioFormat.sampleRate,
            inputAudioFormat.channelCount,
            outEncoding
        )
        reconfigureFiltersOnAudioThread(inputAudioFormat.sampleRate)
        reconfigureCrossfeedDelayOnAudioThread(inputAudioFormat.sampleRate)
        return outFormat
    }

    override fun isActive(): Boolean {
        return !config.bitPerfectMode && !dopPassthroughActive && super.isActive()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        var snap = filterSnapshot
        val inputSr = inputAudioFormat.sampleRate
        if (inputSr > 0 && snap.sampleRateHz != inputSr) {
            snap = reconfigureFiltersOnAudioThread(inputSr)
        }
        val cfg = snap.config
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

        val isFastPassThrough = snap.activeIndices.isEmpty() &&
            !cfg.softLimiterEnabled &&
            !cfg.monoDownmixEnabled &&
            effectivePreAmpDb(cfg) == 0f &&
            cfg.balance == 0f &&
            cfg.replayGainMode == ReplayGainMode.OFF &&
            !cfg.crossfeedEnabled &&
            encoding == outEncoding

        if (isFastPassThrough) {
            crossfeedWasActive = false
            val copyBytes = frameCount * channels * bytesPerSample
            val srcSlice = inputBuffer.duplicate()
            srcSlice.limit(srcSlice.position() + copyBytes)
            outBuffer.put(srcSlice)
            if (fftSubscribed &&
                System.nanoTime() - lastFftUpdateNs >= FFT_THROTTLE_NS &&
                (encoding == C.ENCODING_PCM_FLOAT || encoding == C.ENCODING_PCM_16BIT)
            ) {
                val tapSlice = inputBuffer.duplicate().order(inputBuffer.order())
                tapSlice.limit(tapSlice.position() + copyBytes)
                for (frame in 0 until frameCount) {
                    val l: Double
                    val r: Double
                    if (encoding == C.ENCODING_PCM_FLOAT) {
                        val rawL = tapSlice.float.toDouble()
                        l = if (rawL.isFinite()) rawL.coerceIn(-1.0, 1.0) else 0.0
                        r = if (channels >= 2) {
                            val rawR = tapSlice.float.toDouble()
                            if (rawR.isFinite()) rawR.coerceIn(-1.0, 1.0) else 0.0
                        } else {
                            l
                        }
                        for (extra in 2 until channels) {
                            tapSlice.float
                        }
                    } else {
                        l = tapSlice.short / 32768.0
                        r = if (channels >= 2) tapSlice.short / 32768.0 else l
                        for (extra in 2 until channels) {
                            tapSlice.short
                        }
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

        val extraChannelCount = (channels - 2).coerceAtLeast(0)
        if (extraChannelCount > extraChannelScratch.size) {
            extraChannelScratch = DoubleArray(extraChannelCount)
        }
        val extraScratch = extraChannelScratch

        fun readSample(): Double = when (encoding) {
            C.ENCODING_PCM_16BIT -> inputBuffer.short / 32768.0
            C.ENCODING_PCM_24BIT -> {
                val b0 = inputBuffer.get().toInt() and 0xFF
                val b1 = inputBuffer.get().toInt() and 0xFF
                val b2 = inputBuffer.get().toInt()
                ((b2 shl 16) or (b1 shl 8) or b0) / 8388608.0
            }
            C.ENCODING_PCM_32BIT -> inputBuffer.int / 2147483648.0
            else -> {
                // Preserve >0 dBFS float headroom so ReplayGain/preamp attenuation recovers
                // inter-sample peaks without premature clipping; sanitize NaN/Infinity to 0.0.
                val v = inputBuffer.float.toDouble()
                if (v.isFinite()) v else 0.0
            }
        }

        fun writeSample(value: Double) {
            val safe = if (value.isFinite()) value else 0.0
            if (outEncoding == C.ENCODING_PCM_16BIT) {
                val s = (safe.coerceIn(-1.0, 1.0) * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
                outBuffer.putShort(s)
            } else {
                outBuffer.putFloat(safe.toFloat().coerceIn(-1.0f, 1.0f))
            }
        }

        val targetMasterGain = computeTargetMasterGain(cfg, snap.autoHeadroomDb)
        val smoothCoeff = snap.gainSmoothingCoeff
        val lpCoeff = snap.crossfeedLpCoeff
        val leftGain = if (cfg.balance > 0f) (1f - cfg.balance).toDouble() else 1.0
        val rightGain = if (cfg.balance < 0f) (1f + cfg.balance).toDouble() else 1.0
        val cfLevel = if (cfg.crossfeedEnabled) cfg.crossfeedLevel.toDouble().coerceIn(0.0, 0.8) else 0.0
        val crossfeedActiveNow = cfLevel > 0.0 && channels >= 2
        if (crossfeedActiveNow && !crossfeedWasActive) {
            crossfeedState.reset()
            crossfeedLpStateL = 0.0
            crossfeedLpStateR = 0.0
        }
        crossfeedWasActive = crossfeedActiveNow
        val cfDirectGain = if (crossfeedActiveNow) 1.0 / (1.0 + cfLevel) else 1.0
        val cfCrossGain = if (crossfeedActiveNow) cfLevel * cfDirectGain else 0.0

        val activeIndices = snap.activeIndices
        val snapCoeffs = snap.coeffs
        val activeFilterCount = activeIndices.size

        for (frame in 0 until frameCount) {
            var l = readSample()
            var r = if (channels >= 2) readSample() else l

            for (extra in 0 until extraChannelCount) {
                extraScratch[extra] = readSample()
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
                    val idx = activeIndices[i]
                    val filter = filters[idx]
                    val c = snapCoeffs[idx]
                    l = filter.processSample(0, l, c)
                    if (channels >= 2) {
                        r = filter.processSample(1, r, c)
                    }
                }
            }

            if (crossfeedActiveNow) {
                val cfState = crossfeedState
                val writeIdx = cfState.writeIdx
                val delayedL = cfState.bufferL[writeIdx]
                val delayedR = cfState.bufferR[writeIdx]
                cfState.bufferL[writeIdx] = l
                cfState.bufferR[writeIdx] = r
                cfState.writeIdx = (writeIdx + 1) % cfState.delaySamples

                crossfeedLpStateL += lpCoeff * (delayedL - crossfeedLpStateL)
                crossfeedLpStateR += lpCoeff * (delayedR - crossfeedLpStateR)
                if (!crossfeedLpStateL.isFinite()) crossfeedLpStateL = 0.0
                if (!crossfeedLpStateR.isFinite()) crossfeedLpStateR = 0.0

                val newL = l * cfDirectGain + crossfeedLpStateR * cfCrossGain
                val newR = r * cfDirectGain + crossfeedLpStateL * cfCrossGain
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
            for (extra in 0 until extraChannelCount) {
                val scaled = extraScratch[extra] * currentMasterGain
                val outExtra = if (cfg.softLimiterEnabled) {
                    softLimit(scaled)
                } else {
                    scaled.coerceIn(-1.0, 1.0)
                }
                writeSample(outExtra)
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
        if (!x.isFinite()) return 0.0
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
        val snap = reconfigureFiltersOnAudioThread(inputAudioFormat.sampleRate)
        reconfigureCrossfeedDelayOnAudioThread(inputAudioFormat.sampleRate)
        currentMasterGain = computeTargetMasterGain(snap.config, snap.autoHeadroomDb)
        filters.forEach { it.reset() }
        crossfeedState.reset()
        crossfeedLpStateL = 0.0
        crossfeedLpStateR = 0.0
        crossfeedWasActive = false
    }

    override fun onReset() {
        onFlush()
    }
}
