package com.melody.app.audio

import android.media.AudioDeviceInfo
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.audio.AudioSink
import com.decent.usbaudio.media3.UsbPcmWriter
import com.decent.usbaudio.media3.UsbStreamingThread
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList

class DirectUsbRegressionTest {

    private class RecordingWriter : UsbPcmWriter {
        val rawChunks = CopyOnWriteArrayList<ByteArray>()
        val floatChunks = CopyOnWriteArrayList<FloatArray>()

        override fun writeFloat(pcmBuffer: FloatArray) {
            floatChunks.add(pcmBuffer.copyOf())
        }

        override fun writeRaw(pcmBuffer: ByteArray, encoding: Int) {
            rawChunks.add(pcmBuffer.copyOf())
        }
    }

    private class RecordingAudioSink : AudioSink {
        val handledBuffers = mutableListOf<ByteArray>()
        override fun setListener(listener: AudioSink.Listener) = Unit
        override fun supportsFormat(format: Format): Boolean = true
        override fun getFormatSupport(format: Format): Int = AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
        override fun getCurrentPositionUs(sourceEnded: Boolean): Long = 0L
        override fun getAudioTrackBufferSizeUs(): Long = C.TIME_UNSET
        override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) = Unit
        override fun play() = Unit
        override fun handleDiscontinuity() = Unit
        override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            handledBuffers += bytes
            return true
        }
        override fun playToEndOfStream() = Unit
        override fun isEnded(): Boolean = false
        override fun hasPendingData(): Boolean = false
        override fun setPlaybackParameters(playbackParameters: PlaybackParameters) = Unit
        override fun getPlaybackParameters(): PlaybackParameters = PlaybackParameters.DEFAULT
        override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) = Unit
        override fun getSkipSilenceEnabled(): Boolean = false
        override fun setAudioAttributes(audioAttributes: AudioAttributes) = Unit
        override fun getAudioAttributes(): AudioAttributes? = null
        override fun setAudioSessionId(audioSessionId: Int) = Unit
        override fun setAuxEffectInfo(auxEffectInfo: AuxEffectInfo) = Unit
        override fun setPreferredDevice(audioDeviceInfo: AudioDeviceInfo?) = Unit
        override fun enableTunnelingV21() = Unit
        override fun disableTunneling() = Unit
        override fun setVolume(volume: Float) = Unit
        override fun pause() = Unit
        override fun flush() = Unit
        override fun reset() = Unit
    }

    @Test
    fun usbStreamingThread_startPaused_holdsBuffersUntilResumed_thenDrainsCompletely() {
        val writer = RecordingWriter()
        val thread = UsbStreamingThread(
            writer = writer,
            sampleRateHz = 48000,
            channelCount = 2,
            startPaused = true,
            digitalGainProvider = { 1.0 },
            isDopActiveProvider = { false }
        )

        thread.start()
        try {
            val sampleBytes = ByteArray(1920) { 0x11 }
            thread.enqueueRaw(sampleBytes, C.ENCODING_PCM_16BIT)

            Thread.sleep(60)
            assertThat(writer.rawChunks).isEmpty()
            assertThat(thread.bufferedBytes()).isEqualTo(1920L)
            assertThat(thread.hasPendingData()).isTrue()

            thread.resumeStreaming()

            val deadline = System.currentTimeMillis() + 1500
            while (thread.hasPendingData() && System.currentTimeMillis() < deadline) {
                Thread.sleep(10)
            }

            assertThat(thread.hasPendingData()).isFalse()
            assertThat(thread.bufferedBytes()).isEqualTo(0L)
            assertThat(writer.rawChunks.sumOf { it.size }).isEqualTo(1920)
        } finally {
            thread.stop()
        }
    }

    @Test
    fun directUsbVolumeAudioSink_withUpstreamGainDisabled_forwardsUntouched() {
        val delegate = RecordingAudioSink()
        val controller = DirectUsbVolumeController().apply {
            initializePersistedPercent(20)
        }
        val sink = DirectUsbVolumeAudioSink(
            delegate = delegate,
            volumeController = controller,
            isDirectUsbActiveProvider = { true },
            isDopActive = { false },
            applyUpstreamDigitalGain = false
        )

        val format = Format.Builder()
            .setSampleRate(48000)
            .setChannelCount(2)
            .setPcmEncoding(C.ENCODING_PCM_16BIT)
            .build()
        sink.configure(format, 0, null)

        val input = ByteBuffer.allocateDirect(4).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(12345)
            putShort(-12345)
            flip()
        }
        assertThat(sink.handleBuffer(input, 0L, 1)).isTrue()
        assertThat(delegate.handledBuffers).hasSize(1)
        val outBuf = ByteBuffer.wrap(delegate.handledBuffers[0]).order(ByteOrder.LITTLE_ENDIAN)
        assertThat(outBuf.short).isEqualTo(12345.toShort())
        assertThat(outBuf.short).isEqualTo((-12345).toShort())
    }
}
