package com.melody.app.audio

import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Custom Media3 [ForwardingAudioSink] that routes between:
 * - Direct Android 14+ (API 34+) bit-perfect USB DAC [AudioTrack] path (16/24/32-bit PCM & DoP)
 *   when Bit-Perfect Mode or DoP is active and a USB DAC is connected.
 * - Stock [DefaultAudioSink] (with [AudiophileDspProcessor] 10-band EQ/DSP) whenever Bit-Perfect
 *   Mode is off, no USB DAC is active, or direct bit-perfect setup is unsupported/refused.
 */
@UnstableApi
class BitPerfectRoutingAudioSink(
    delegateSink: DefaultAudioSink,
    private val usbDacManager: UsbDacManager,
    private val isBitPerfectEnabled: () -> Boolean,
    private val isDopActive: () -> Boolean,
    private val sourceBitDepthProvider: () -> Int,
    private val isDirectUsbActive: () -> Boolean = { false }
) : ForwardingAudioSink(delegateSink) {

    private var sinkListener: AudioSink.Listener? = null
    private val converter = BitPerfectPcmConverter()

    private var useDirectMode = false
    private var directTrack: AudioTrack? = null
    private var directTrackConfig: AudioSink.AudioTrackConfig? = null
    private var directInputFormat: Format? = null
    private var directInputEncoding = C.ENCODING_INVALID
    private var directOutputEncoding = AudioFormat.ENCODING_INVALID
    private var directSampleRateHz = 0
    private var directChannelCount = 0
    private var directOutputFrameSizeBytes = 0
    private var directIsDop = false
    private var directPlaying = false

    private var startMediaTimeUs = C.TIME_UNSET
    private var startMediaTimeFramesBaseline = 0L
    private var submittedPcmFrames = 0L
    private var lastRawPlaybackHeadPosition = 0L
    private var rawPlaybackHeadWrapCount = 0L
    private var lastUnderrunCount = 0
    private var lastUnderrunTimestampMs = 0L
    private var directHandledEndOfStream = false
    private var pendingBuffer: ByteBuffer? = null
    @Volatile
    private var directVolume = 1.0f
    private var directSmoothedGain = 1.0
    private var directScaledBuffer: ByteBuffer =
        ByteBuffer.allocateDirect(0).order(ByteOrder.LITTLE_ENDIAN)

    override fun setListener(listener: AudioSink.Listener) {
        sinkListener = listener
        super.setListener(listener)
    }

    private fun isDirectCandidateFormat(format: Format): Boolean {
        if (isDirectUsbActive()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        if (!isBitPerfectEnabled() && !isDopActive()) return false
        if (!usbDacManager.outputDevice.value.isUsbDac) return false
        if (format.sampleMimeType != MimeTypes.AUDIO_RAW) return false
        return format.pcmEncoding == C.ENCODING_PCM_16BIT ||
            format.pcmEncoding == C.ENCODING_PCM_24BIT ||
            format.pcmEncoding == C.ENCODING_PCM_32BIT ||
            format.pcmEncoding == C.ENCODING_PCM_FLOAT
    }

    override fun supportsFormat(format: Format): Boolean {
        if (isDirectCandidateFormat(format)) return true
        return super.supportsFormat(format)
    }

    override fun getFormatSupport(format: Format): Int {
        if (isDirectCandidateFormat(format)) return AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
        return super.getFormatSupport(format)
    }

    override fun configure(
        inputFormat: Format,
        specifiedBufferSize: Int,
        outputChannels: IntArray?
    ) {
        releaseDirectTrack()
        useDirectMode = false

        val dop = isDopActive()
        val shouldAttemptDirect = !isDirectUsbActive() &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            (isBitPerfectEnabled() || dop) &&
            usbDacManager.outputDevice.value.isUsbDac &&
            inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW &&
            inputFormat.sampleRate > 0 &&
            inputFormat.channelCount in 1..8

        if (shouldAttemptDirect) {
            val sampleRate = inputFormat.sampleRate
            val channelCount = inputFormat.channelCount
            val preferredEncodings = buildPreferredEncodings(
                inputPcmEncoding = inputFormat.pcmEncoding,
                isDop = dop,
                sourceBitDepth = sourceBitDepthProvider()
            )
            val grantedEncoding = if (preferredEncodings.isNotEmpty()) {
                usbDacManager.findAndApplyBestBitPerfectMixer(sampleRate, channelCount, preferredEncodings)
            } else {
                null
            }

            if (grantedEncoding != null &&
                BitPerfectPcmConverter.isConversionSupported(inputFormat.pcmEncoding, grantedEncoding, dop)
            ) {
                val created = runCatching {
                    createDirectAudioTrack(
                        inputFormat = inputFormat,
                        sampleRate = sampleRate,
                        channelCount = channelCount,
                        grantedEncoding = grantedEncoding,
                        specifiedBufferSize = specifiedBufferSize,
                        isDop = dop
                    )
                }.getOrDefault(false)

                if (created) {
                    return
                }
            }

            // Safe fallback to DefaultAudioSink when direct bit-perfect setup is refused or fails
            releaseDirectTrack()
            usbDacManager.resetBitPerfectRoute()
            useDirectMode = false
        }

        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    private fun buildPreferredEncodings(
        inputPcmEncoding: Int,
        isDop: Boolean,
        sourceBitDepth: Int
    ): List<Int> {
        if (isDop) {
            return when (inputPcmEncoding) {
                C.ENCODING_PCM_24BIT -> listOf(
                    AudioFormat.ENCODING_PCM_24BIT_PACKED,
                    AudioFormat.ENCODING_PCM_32BIT
                )
                C.ENCODING_PCM_32BIT -> listOf(AudioFormat.ENCODING_PCM_32BIT)
                else -> emptyList()
            }
        }
        return when (inputPcmEncoding) {
            C.ENCODING_PCM_16BIT -> listOf(
                AudioFormat.ENCODING_PCM_16BIT,
                AudioFormat.ENCODING_PCM_24BIT_PACKED,
                AudioFormat.ENCODING_PCM_32BIT
            )
            C.ENCODING_PCM_24BIT -> listOf(
                AudioFormat.ENCODING_PCM_24BIT_PACKED,
                AudioFormat.ENCODING_PCM_32BIT
            )
            C.ENCODING_PCM_32BIT -> listOf(
                AudioFormat.ENCODING_PCM_32BIT,
                AudioFormat.ENCODING_PCM_24BIT_PACKED
            )
            C.ENCODING_PCM_FLOAT -> when {
                sourceBitDepth == 16 -> listOf(
                    AudioFormat.ENCODING_PCM_16BIT,
                    AudioFormat.ENCODING_PCM_24BIT_PACKED,
                    AudioFormat.ENCODING_PCM_32BIT,
                    AudioFormat.ENCODING_PCM_FLOAT
                )
                sourceBitDepth >= 32 -> listOf(
                    AudioFormat.ENCODING_PCM_32BIT,
                    AudioFormat.ENCODING_PCM_24BIT_PACKED,
                    AudioFormat.ENCODING_PCM_FLOAT
                )
                else -> listOf(
                    AudioFormat.ENCODING_PCM_24BIT_PACKED,
                    AudioFormat.ENCODING_PCM_32BIT,
                    AudioFormat.ENCODING_PCM_FLOAT,
                    AudioFormat.ENCODING_PCM_16BIT
                )
            }
            else -> emptyList()
        }
    }

    private fun createDirectAudioTrack(
        inputFormat: Format,
        sampleRate: Int,
        channelCount: Int,
        grantedEncoding: Int,
        specifiedBufferSize: Int,
        isDop: Boolean
    ): Boolean {
        val channelMask = Util.getAudioTrackChannelConfig(channelCount)
        if (channelMask == AudioFormat.CHANNEL_INVALID) return false

        val outBps = BitPerfectPcmConverter.bytesPerSampleForAudioFormat(grantedEncoding)
        if (outBps <= 0) return false
        val frameSize = outBps * channelCount

        val minBuf = AudioTrack.getMinBufferSize(sampleRate, channelMask, grantedEncoding)
        if (minBuf <= 0) return false

        val rawBufSize = maxOf(minBuf * 4, specifiedBufferSize)
        val bufferSize = ((rawBufSize + frameSize - 1) / frameSize) * frameSize

        val attrs = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val audioFormat = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setChannelMask(channelMask)
            .setEncoding(grantedEncoding)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(audioFormat)
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_NONE)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            return false
        }

        usbDacManager.getActiveUsbAudioDeviceInfo()?.let { usbDevice ->
            track.setPreferredDevice(usbDevice)
        }
        val initialVol = if (isDop) 1.0f else directVolume
        track.setVolume(initialVol)
        directSmoothedGain = initialVol.toDouble()

        val media3Encoding = when (grantedEncoding) {
            AudioFormat.ENCODING_PCM_16BIT -> C.ENCODING_PCM_16BIT
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> C.ENCODING_PCM_24BIT
            AudioFormat.ENCODING_PCM_32BIT -> C.ENCODING_PCM_32BIT
            AudioFormat.ENCODING_PCM_FLOAT -> C.ENCODING_PCM_FLOAT
            else -> C.ENCODING_INVALID
        }
        val trackConfig = AudioSink.AudioTrackConfig(
            media3Encoding,
            sampleRate,
            channelMask,
            false,
            false,
            bufferSize
        )

        directTrack = track
        directTrackConfig = trackConfig
        directInputFormat = inputFormat
        directInputEncoding = inputFormat.pcmEncoding
        directOutputEncoding = grantedEncoding
        directSampleRateHz = sampleRate
        directChannelCount = channelCount
        directOutputFrameSizeBytes = frameSize
        directIsDop = isDop
        startMediaTimeUs = C.TIME_UNSET
        startMediaTimeFramesBaseline = 0L
        submittedPcmFrames = 0L
        lastRawPlaybackHeadPosition = 0L
        rawPlaybackHeadWrapCount = 0L
        lastUnderrunCount = track.underrunCount
        lastUnderrunTimestampMs = 0L
        directHandledEndOfStream = false
        pendingBuffer = null
        useDirectMode = true

        sinkListener?.onAudioTrackInitialized(trackConfig)

        if (directPlaying) {
            track.play()
        }
        return true
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int
    ): Boolean {
        if (!useDirectMode) {
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }
        val track = directTrack ?: return false
        if (startMediaTimeUs == C.TIME_UNSET) {
            startMediaTimeUs = presentationTimeUs
            startMediaTimeFramesBaseline = submittedPcmFrames
        }
        if (directPlaying && track.playState != AudioTrack.PLAYSTATE_PLAYING) {
            track.play()
        }

        val toWrite = pendingBuffer ?: run {
            if (!buffer.hasRemaining()) return true
            val converted = converter.convert(
                input = buffer,
                inputPcmEncoding = directInputEncoding,
                targetAudioFormatEncoding = directOutputEncoding,
                isDop = directIsDop
            )
            val scaled = applyDirectFadeGainIfNeeded(converted)
            pendingBuffer = scaled
            scaled
        }

        if (!toWrite.hasRemaining()) {
            pendingBuffer = null
            return true
        }

        val bytesToWrite = toWrite.remaining()
        val written = track.write(toWrite, bytesToWrite, AudioTrack.WRITE_NON_BLOCKING)
        if (written < 0) {
            throw AudioSink.WriteException(
                written,
                directInputFormat ?: Format.Builder().build(),
                /* isRecoverable= */ false
            )
        }
        if (written > 0 && directOutputFrameSizeBytes > 0) {
            submittedPcmFrames += written.toLong() / directOutputFrameSizeBytes.toLong()
        }

        checkUnderrun(track)

        return if (!toWrite.hasRemaining()) {
            pendingBuffer = null
            if (directHandledEndOfStream &&
                track.state == AudioTrack.STATE_INITIALIZED &&
                track.playState == AudioTrack.PLAYSTATE_PLAYING
            ) {
                track.stop()
            }
            true
        } else {
            false
        }
    }

    private fun checkUnderrun(track: AudioTrack) {
        val currentUnderruns = track.underrunCount
        if (currentUnderruns > lastUnderrunCount) {
            lastUnderrunCount = currentUnderruns
            val nowMs = SystemClock.elapsedRealtime()
            val elapsedMs = if (lastUnderrunTimestampMs > 0L) nowMs - lastUnderrunTimestampMs else 0L
            lastUnderrunTimestampMs = nowMs
            val bufBytes = directTrackConfig?.bufferSize ?: 0
            val bufMs = if (directSampleRateHz > 0 && directOutputFrameSizeBytes > 0) {
                (bufBytes.toLong() * 1000L) / (directSampleRateHz.toLong() * directOutputFrameSizeBytes.toLong())
            } else {
                0L
            }
            sinkListener?.onUnderrun(bufBytes, bufMs, elapsedMs)
        }
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        if (!useDirectMode) return super.getCurrentPositionUs(sourceEnded)
        val track = directTrack ?: return AudioSink.CURRENT_POSITION_NOT_SET
        if (startMediaTimeUs == C.TIME_UNSET || directSampleRateHz <= 0) {
            return AudioSink.CURRENT_POSITION_NOT_SET
        }
        val playedFrames = getPlayedFrames(track)
        val deltaFrames = playedFrames - startMediaTimeFramesBaseline
        val playedUs = (deltaFrames * C.MICROS_PER_SECOND) / directSampleRateHz.toLong()
        return (startMediaTimeUs + playedUs).coerceAtLeast(0L)
    }

    private fun getPlayedFrames(track: AudioTrack): Long {
        val rawHead = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
        if (lastRawPlaybackHeadPosition > rawHead) {
            rawPlaybackHeadWrapCount++
        }
        lastRawPlaybackHeadPosition = rawHead
        return rawHead + (rawPlaybackHeadWrapCount shl 32)
    }

    override fun play() {
        directPlaying = true
        if (useDirectMode) {
            directTrack?.takeIf { it.state == AudioTrack.STATE_INITIALIZED }?.play()
        } else {
            super.play()
        }
    }

    override fun pause() {
        directPlaying = false
        if (useDirectMode) {
            directTrack?.takeIf {
                it.state == AudioTrack.STATE_INITIALIZED && it.playState == AudioTrack.PLAYSTATE_PLAYING
            }?.pause()
        } else {
            super.pause()
        }
    }

    override fun handleDiscontinuity() {
        if (useDirectMode) {
            startMediaTimeUs = C.TIME_UNSET
        } else {
            super.handleDiscontinuity()
        }
    }

    override fun playToEndOfStream() {
        if (useDirectMode) {
            if (!directHandledEndOfStream) {
                directHandledEndOfStream = true
                if (pendingBuffer == null) {
                    directTrack?.takeIf {
                        it.state == AudioTrack.STATE_INITIALIZED && it.playState == AudioTrack.PLAYSTATE_PLAYING
                    }?.stop()
                }
            }
        } else {
            super.playToEndOfStream()
        }
    }

    override fun isEnded(): Boolean {
        if (!useDirectMode) return super.isEnded()
        val track = directTrack ?: return true
        return directHandledEndOfStream && pendingBuffer == null && getPlayedFrames(track) >= submittedPcmFrames
    }

    override fun hasPendingData(): Boolean {
        if (!useDirectMode) return super.hasPendingData()
        val track = directTrack ?: return false
        return pendingBuffer != null || submittedPcmFrames > getPlayedFrames(track)
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        directVolume = clamped
        if (useDirectMode) {
            val trackVol = if (directIsDop) 1.0f else clamped
            directTrack?.takeIf { it.state == AudioTrack.STATE_INITIALIZED }?.setVolume(trackVol)
        } else {
            super.setVolume(clamped)
        }
    }

    /**
     * Applies smooth 64-bit software attenuation in Android Native bit-perfect mode
     * ONLY when [directVolume] < 1.0 (e.g. 10-second sleep timer fade-out), since
     * Android 14+'s MIXER_BEHAVIOR_BIT_PERFECT bypasses AudioTrack.setVolume().
     * When [directVolume] == 1.0 (or DoP is active), returns [input] untouched (zero-copy, bit-exact).
     */
    private fun applyDirectFadeGainIfNeeded(input: ByteBuffer): ByteBuffer {
        if (directIsDop) {
            directSmoothedGain = 1.0
            return input
        }
        val targetGain = directVolume.toDouble().coerceIn(0.0, 1.0)
        if (targetGain >= 0.999 && abs(directSmoothedGain - 1.0) <= 1e-5) {
            directSmoothedGain = 1.0
            return input
        }
        val remaining = input.remaining()
        if (remaining <= 0) return input

        if (directScaledBuffer.capacity() < remaining) {
            directScaledBuffer = ByteBuffer.allocateDirect(remaining).order(ByteOrder.LITTLE_ENDIAN)
        } else {
            directScaledBuffer.clear()
        }

        val src = input.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val channels = (directInputFormat?.channelCount ?: 2).coerceAtLeast(1)
        val sampleRate = directSampleRateHz.coerceAtLeast(8000)
        val alpha = 1.0 - exp(-1.0 / (sampleRate * 0.005 * channels))
        var gain = directSmoothedGain

        when (directOutputEncoding) {
            AudioFormat.ENCODING_PCM_16BIT -> {
                while (src.remaining() >= 2) {
                    gain += (targetGain - gain) * alpha
                    val sample = src.short.toDouble()
                    val scaled = (sample * gain).roundToInt().coerceIn(-32768, 32767)
                    directScaledBuffer.putShort(scaled.toShort())
                }
            }

            AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                while (src.remaining() >= 3) {
                    gain += (targetGain - gain) * alpha
                    val b0 = src.get().toInt() and 0xFF
                    val b1 = src.get().toInt() and 0xFF
                    val b2 = src.get().toInt()
                    val sample = (b0 or (b1 shl 8) or (b2 shl 16)).toDouble()
                    val scaled = (sample * gain).roundToInt().coerceIn(-8388608, 8388607)
                    directScaledBuffer.put((scaled and 0xFF).toByte())
                    directScaledBuffer.put(((scaled ushr 8) and 0xFF).toByte())
                    directScaledBuffer.put(((scaled ushr 16) and 0xFF).toByte())
                }
            }

            AudioFormat.ENCODING_PCM_32BIT -> {
                while (src.remaining() >= 4) {
                    gain += (targetGain - gain) * alpha
                    val sample = src.int.toDouble()
                    val scaled = (sample * gain)
                        .coerceIn(Int.MIN_VALUE.toDouble(), Int.MAX_VALUE.toDouble())
                        .toInt()
                    directScaledBuffer.putInt(scaled)
                }
            }

            AudioFormat.ENCODING_PCM_FLOAT -> {
                while (src.remaining() >= 4) {
                    gain += (targetGain - gain) * alpha
                    val sample = src.float.toDouble()
                    val scaled = (sample * gain).coerceIn(-1.0, 1.0).toFloat()
                    directScaledBuffer.putFloat(scaled)
                }
            }

            else -> return input
        }

        while (src.hasRemaining()) {
            directScaledBuffer.put(src.get())
        }
        directScaledBuffer.flip()
        directSmoothedGain = gain
        input.position(input.limit())
        return directScaledBuffer
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        if (!useDirectMode) {
            super.setPlaybackParameters(playbackParameters)
        }
    }

    override fun getPlaybackParameters(): PlaybackParameters {
        return if (useDirectMode) PlaybackParameters.DEFAULT else super.getPlaybackParameters()
    }

    override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) {
        if (!useDirectMode) {
            super.setSkipSilenceEnabled(skipSilenceEnabled)
        }
    }

    override fun getSkipSilenceEnabled(): Boolean {
        return if (useDirectMode) false else super.getSkipSilenceEnabled()
    }

    override fun flush() {
        if (useDirectMode) {
            pendingBuffer = null
            startMediaTimeUs = C.TIME_UNSET
            startMediaTimeFramesBaseline = 0L
            submittedPcmFrames = 0L
            lastRawPlaybackHeadPosition = 0L
            rawPlaybackHeadWrapCount = 0L
            directHandledEndOfStream = false
            directTrack?.let { track ->
                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause()
                    }
                    track.flush()
                    if (directPlaying) {
                        track.play()
                    }
                }
            }
        } else {
            super.flush()
        }
    }

    override fun reset() {
        releaseDirectTrack()
        useDirectMode = false
        directPlaying = false
        super.reset()
    }

    override fun release() {
        releaseDirectTrack()
        useDirectMode = false
        directPlaying = false
        super.release()
    }

    private fun releaseDirectTrack() {
        pendingBuffer = null
        val track = directTrack
        val cfg = directTrackConfig
        directTrack = null
        directTrackConfig = null
        directInputFormat = null
        directInputEncoding = C.ENCODING_INVALID
        directOutputEncoding = AudioFormat.ENCODING_INVALID
        directSampleRateHz = 0
        directChannelCount = 0
        directOutputFrameSizeBytes = 0
        directIsDop = false
        startMediaTimeUs = C.TIME_UNSET
        startMediaTimeFramesBaseline = 0L
        submittedPcmFrames = 0L
        lastRawPlaybackHeadPosition = 0L
        rawPlaybackHeadWrapCount = 0L
        lastUnderrunCount = 0
        lastUnderrunTimestampMs = 0L
        directHandledEndOfStream = false

        if (track != null) {
            runCatching {
                if (track.state == AudioTrack.STATE_INITIALIZED && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                }
                track.flush()
            }
            runCatching { track.release() }
            if (cfg != null) {
                sinkListener?.onAudioTrackReleased(cfg)
            }
        }
    }
}
