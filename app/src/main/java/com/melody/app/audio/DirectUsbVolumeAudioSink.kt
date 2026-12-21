package com.melody.app.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Outermost AudioSink in Melody's 3-tier chain.
 *
 * When Direct USB is active in [DirectUsbVolumeMode.DIGITAL_32BIT] at < 100% (or muted),
 * scales PCM buffers in 64-bit floating point with a ~5ms exponential ramp to eliminate
 * zipper noise. When Direct USB is inactive, in [DirectUsbVolumeMode.HARDWARE_UAC2],
 * at 100% unmuted, or passing DoP, forwards the input ByteBuffer untouched (zero-copy,
 * 100% bit-exact).
 */
@OptIn(UnstableApi::class)
class DirectUsbVolumeAudioSink(
    delegate: AudioSink,
    private val volumeController: DirectUsbVolumeController,
    private val isDirectUsbActiveProvider: () -> Boolean,
    private val isDopActive: () -> Boolean,
    private val applyUpstreamDigitalGain: Boolean = true
) : ForwardingAudioSink(delegate) {

    private var configuredSampleRate = 48000
    private var configuredChannels = 2
    private var configuredEncoding = C.ENCODING_PCM_16BIT
    private var currentSmoothedGain = 1.0
    private var scaledBuffer: ByteBuffer =
        ByteBuffer.allocateDirect(0).order(ByteOrder.LITTLE_ENDIAN)
    private var pendingScaledBuffer: ByteBuffer? = null
    private var pendingEndGain: Double = 1.0

    override fun configure(
        inputFormat: Format,
        specifiedBufferSize: Int,
        outputChannels: IntArray?
    ) {
        pendingScaledBuffer = null
        configuredSampleRate = inputFormat.sampleRate.coerceAtLeast(8000)
        configuredChannels = inputFormat.channelCount.coerceAtLeast(1)
        configuredEncoding = inputFormat.pcmEncoding
        currentSmoothedGain = volumeController.getDigitalLinearGain()
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    override fun flush() {
        pendingScaledBuffer = null
        scaledBuffer.clear()
        currentSmoothedGain = volumeController.getDigitalLinearGain()
        super.flush()
    }

    override fun handleDiscontinuity() {
        pendingScaledBuffer = null
        scaledBuffer.clear()
        currentSmoothedGain = volumeController.getDigitalLinearGain()
        super.handleDiscontinuity()
    }

    override fun reset() {
        pendingScaledBuffer = null
        scaledBuffer.clear()
        super.reset()
    }

    override fun release() {
        pendingScaledBuffer = null
        scaledBuffer.clear()
        super.release()
    }

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int
    ): Boolean {
        val pending = pendingScaledBuffer
        if (pending != null) {
            val consumed = super.handleBuffer(pending, presentationTimeUs, encodedAccessUnitCount)
            if (consumed) {
                currentSmoothedGain = pendingEndGain
                pendingScaledBuffer = null
                buffer.position(buffer.limit())
            }
            return consumed
        }

        if (!applyUpstreamDigitalGain ||
            !isDirectUsbActiveProvider() ||
            volumeController.state.value.mode != DirectUsbVolumeMode.DIGITAL_32BIT ||
            isDopActive()
        ) {
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }

        val targetGain = volumeController.getDigitalLinearGain()
        if (targetGain == 1.0 && kotlin.math.abs(currentSmoothedGain - 1.0) < 1e-6) {
            currentSmoothedGain = 1.0
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }

        val remaining = buffer.remaining()
        if (remaining <= 0) {
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }

        if (scaledBuffer.capacity() < remaining) {
            scaledBuffer = ByteBuffer.allocateDirect(remaining).order(ByteOrder.LITTLE_ENDIAN)
        } else {
            scaledBuffer.clear()
        }

        val src = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val alpha = 1.0 - exp(-1.0 / (configuredSampleRate * 0.005 * configuredChannels))
        var gain = currentSmoothedGain

        when (configuredEncoding) {
            C.ENCODING_PCM_16BIT -> {
                while (src.remaining() >= 2) {
                    gain += (targetGain - gain) * alpha
                    val sample = src.short.toDouble()
                    val scaled = (sample * gain).roundToInt().coerceIn(-32768, 32767)
                    scaledBuffer.putShort(scaled.toShort())
                }
            }

            C.ENCODING_PCM_24BIT -> {
                while (src.remaining() >= 3) {
                    gain += (targetGain - gain) * alpha
                    val b0 = src.get().toInt() and 0xFF
                    val b1 = src.get().toInt() and 0xFF
                    val b2 = src.get().toInt() // signed MSB
                    val sample = (b0 or (b1 shl 8) or (b2 shl 16)).toDouble()
                    val scaled = (sample * gain).roundToInt().coerceIn(-8388608, 8388607)
                    scaledBuffer.put((scaled and 0xFF).toByte())
                    scaledBuffer.put(((scaled ushr 8) and 0xFF).toByte())
                    scaledBuffer.put(((scaled ushr 16) and 0xFF).toByte())
                }
            }

            C.ENCODING_PCM_32BIT -> {
                while (src.remaining() >= 4) {
                    gain += (targetGain - gain) * alpha
                    val sample = src.int.toDouble()
                    val scaled = (sample * gain).coerceIn(
                        Int.MIN_VALUE.toDouble(),
                        Int.MAX_VALUE.toDouble()
                    ).toInt()
                    scaledBuffer.putInt(scaled)
                }
            }

            C.ENCODING_PCM_FLOAT -> {
                while (src.remaining() >= 4) {
                    gain += (targetGain - gain) * alpha
                    val sample = src.float.toDouble()
                    val scaled = (sample * gain).coerceIn(-1.0, 1.0).toFloat()
                    scaledBuffer.putFloat(scaled)
                }
            }

            else -> {
                return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
            }
        }

        // Copy any trailing partial bytes unmodified if present
        while (src.hasRemaining()) {
            scaledBuffer.put(src.get())
        }
        scaledBuffer.flip()

        val consumed = super.handleBuffer(scaledBuffer, presentationTimeUs, encodedAccessUnitCount)
        if (consumed) {
            currentSmoothedGain = gain
            pendingScaledBuffer = null
            buffer.position(buffer.limit())
        } else {
            pendingScaledBuffer = scaledBuffer
            pendingEndGain = gain
        }
        return consumed
    }
}
