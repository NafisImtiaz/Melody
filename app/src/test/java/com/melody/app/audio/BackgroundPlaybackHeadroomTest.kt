package com.melody.app.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.decent.usbaudio.media3.UsbPcmWriter
import com.decent.usbaudio.media3.UsbStreamingThread
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class BackgroundPlaybackHeadroomTest {

    private fun buildStereo16BitSine(sampleRateHz: Int, frames: Int, freqHz: Double = 1000.0): ByteBuffer {
        val buf = ByteBuffer.allocate(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * i / sampleRateHz) * 16000.0).toInt().toShort()
            buf.putShort(s)
            buf.putShort(s)
        }
        buf.flip()
        return buf
    }

    @Test
    fun dspProcessor_skipsFftWhenVisualizerInactive_withIdenticalAudioOutput() = runBlocking {
        val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        val cfg = DspConfig(
            bitPerfectMode = false,
            eqEnabled = true,
            bands = DspConfig.defaultEqBands().mapIndexed { idx, b ->
                if (idx == 5) b.copy(gainDb = 4.0f) else b
            },
            softLimiterEnabled = true
        )

        val inactiveDsp = AudiophileDspProcessor().apply {
            updateConfig(cfg)
            visualizerActive = false
            configure(format)
            flush()
        }
        val activeDsp = AudiophileDspProcessor().apply {
            updateConfig(cfg)
            visualizerActive = true
            configure(format)
            flush()
        }

        // Attach active collectors synchronously via Dispatchers.Unconfined
        val job1: Job = launch(Dispatchers.Unconfined) { inactiveDsp.spectrumFlow.collect {} }
        val job2: Job = launch(Dispatchers.Unconfined) { activeDsp.spectrumFlow.collect {} }
        try {
            val inputA = buildStereo16BitSine(48_000, 512)
            val inputB = buildStereo16BitSine(48_000, 512)

            inactiveDsp.queueInput(inputA)
            activeDsp.queueInput(inputB)

            val outA = inactiveDsp.getOutput()
            val outB = activeDsp.getOutput()
            assertThat(outA.remaining()).isEqualTo(outB.remaining())
            val bytesA = ByteArray(outA.remaining()).also { outA.get(it) }
            val bytesB = ByteArray(outB.remaining()).also { outB.get(it) }
            assertThat(bytesA).isEqualTo(bytesB)

            // Inactive visualizer must have skipped FFT (all zeros); active visualizer must emit energy
            assertThat(inactiveDsp.spectrumFlow.value.maxOrNull() ?: 0f).isEqualTo(0f)
            assertThat(activeDsp.spectrumFlow.value.maxOrNull() ?: 0f).isGreaterThan(0.1f)
        } finally {
            job1.cancel()
            job2.cancel()
        }
    }

    @Test
    fun bufferSizing_meets750msAudioTrackAnd700msPowerOfTwoUsbRingTargets() {
        assertThat(MelodyPlaybackService.MIN_PCM_BUFFER_DURATION_US).isAtLeast(750_000)
        assertThat(MelodyPlaybackService.MAX_PCM_BUFFER_DURATION_US).isAtLeast(1_500_000)
        assertThat(MelodyPlaybackService.PCM_BUFFER_MULTIPLICATION_FACTOR).isAtLeast(4)

        // 44.1 kHz 16-bit stereo = 176,400 B/s -> 700 ms = 123,480 B -> power-of-two = 131,072 B (~743 ms)
        val cap44k = UsbStreamingThread.computeTargetRingBufferBytes(44_100L * 2L * 2L)
        assertThat(cap44k).isEqualTo(131_072L)
        assertThat(cap44k and (cap44k - 1L)).isEqualTo(0L) // power of two

        // 96 kHz 32-bit stereo = 768,000 B/s -> 700 ms = 537,600 B -> power-of-two = 1,048,576 B
        val cap96k32 = UsbStreamingThread.computeTargetRingBufferBytes(96_000L * 2L * 4L)
        assertThat(cap96k32).isEqualTo(1_048_576L)
        assertThat(cap96k32 and (cap96k32 - 1L)).isEqualTo(0L)

        // Very low byte rate clamps to MIN_BUFFER_BYTES (64 KB)
        assertThat(UsbStreamingThread.computeTargetRingBufferBytes(16_000L))
            .isEqualTo(UsbStreamingThread.MIN_BUFFER_BYTES)

        // Verify hasPendingData() tracks queued bytes accurately until drained
        val written = mutableListOf<Int>()
        val writer = object : UsbPcmWriter {
            override fun writeFloat(pcmBuffer: FloatArray) {}
            override fun writeRaw(pcmBuffer: ByteArray, encoding: Int) {
                written.add(pcmBuffer.size)
            }
        }
        val thread = UsbStreamingThread(
            writer = writer,
            sampleRateHz = 48_000,
            channelCount = 2,
            startPaused = true
        )
        thread.start()
        try {
            thread.enqueueRaw(ByteArray(4096), C.ENCODING_PCM_16BIT)
            assertThat(thread.hasPendingData()).isTrue()
            thread.resumeStreaming()
            var waited = 0
            while (thread.hasPendingData() && waited < 100) {
                Thread.sleep(10)
                waited++
            }
            assertThat(thread.hasPendingData()).isFalse()
            assertThat(written.sum()).isEqualTo(4096)
        } finally {
            thread.stop()
        }
    }
}
