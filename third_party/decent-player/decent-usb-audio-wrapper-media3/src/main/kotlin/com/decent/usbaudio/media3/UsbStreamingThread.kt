package com.decent.usbaudio.media3

import android.os.Process
import android.util.Log
import androidx.media3.common.C
import com.decent.usbaudio.UsbAudioStream
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Minimal PCM output target for [UsbStreamingThread], enabling JVM unit tests
 * without native JNI loading.
 */
interface UsbPcmWriter {
    fun writeFloat(pcmBuffer: FloatArray)
    fun writeRaw(pcmBuffer: ByteArray, encoding: Int)
}

internal class UsbAudioStreamWriter(private val usbStream: UsbAudioStream) : UsbPcmWriter {
    override fun writeFloat(pcmBuffer: FloatArray) = usbStream.write(pcmBuffer)
    override fun writeRaw(pcmBuffer: ByteArray, encoding: Int) = usbStream.writeRaw(pcmBuffer, encoding)
}

/**
 * Dedicated thread for USB audio streaming, decoupled from ExoPlayer's
 * render thread.
 *
 * Slices buffers into ~10ms chunks right before writing to [UsbAudioStream] so
 * digital volume changes take effect within ~10-20ms without upstream ring-buffer lag.
 */
class UsbStreamingThread(
    private val writer: UsbPcmWriter,
    private val sampleRateHz: Int = 48000,
    private val channelCount: Int = 2,
    startPaused: Boolean = false,
    private val digitalGainProvider: () -> Double = { 1.0 },
    private val isDopActiveProvider: () -> Boolean = { false }
) {
    constructor(
        usbStream: UsbAudioStream,
        sampleRateHz: Int = 48000,
        channelCount: Int = 2,
        startPaused: Boolean = false,
        digitalGainProvider: () -> Double = { 1.0 },
        isDopActiveProvider: () -> Boolean = { false }
    ) : this(
        writer = UsbAudioStreamWriter(usbStream),
        sampleRateHz = sampleRateHz,
        channelCount = channelCount,
        startPaused = startPaused,
        digitalGainProvider = digitalGainProvider,
        isDopActiveProvider = isDopActiveProvider
    )

    companion object {
        private const val TAG = "UsbStreamingThread"
        private const val QUEUE_CAPACITY = 512
        private const val POLL_TIMEOUT_MS = 50L
        const val TARGET_BUFFER_MS = 700L
        const val MIN_BUFFER_BYTES = 65_536L
        const val MAX_BUFFER_BYTES = 1_048_576L

        /**
         * Computes a power-of-two userspace ring buffer cap covering ~[TARGET_BUFFER_MS]
         * of audio at [bytesPerSecond], clamped to [[MIN_BUFFER_BYTES], [MAX_BUFFER_BYTES]].
         * Because digital volume scaling runs right before each ~10 ms USB write, enlarging
         * this buffer absorbs background multitasking preemption while keeping volume instant.
         */
        fun computeTargetRingBufferBytes(bytesPerSecond: Long): Long {
            if (bytesPerSecond <= 0L) return MAX_BUFFER_BYTES
            val target = (bytesPerSecond * TARGET_BUFFER_MS / 1000L)
                .coerceIn(MIN_BUFFER_BYTES, MAX_BUFFER_BYTES)
            var pow2 = MIN_BUFFER_BYTES
            while (pow2 < target && pow2 < MAX_BUFFER_BYTES) {
                pow2 = pow2 shl 1
            }
            return pow2.coerceIn(MIN_BUFFER_BYTES, MAX_BUFFER_BYTES)
        }
    }

    private sealed class AudioBuffer(val byteCount: Long) {
        class FloatBuffer(val data: FloatArray) : AudioBuffer(data.size.toLong() * 4L)
        class RawBuffer(val data: ByteArray, val encoding: Int) : AudioBuffer(data.size.toLong())
    }

    private val queueLock = ReentrantLock()
    private val notEmpty = queueLock.newCondition()
    private val audioQueue = ArrayDeque<AudioBuffer>(QUEUE_CAPACITY)
    private var queuedBytesCount: Long = 0L
    private val writingInFlight = AtomicBoolean(false)

    @Volatile
    private var running = false

    @Volatile
    private var paused = startPaused

    @Volatile
    private var currentSmoothedGain = if (isDopActiveProvider()) 1.0 else digitalGainProvider()

    private var thread: Thread? = null
    private var dropCount = 0

    fun start() {
        running = true
        thread = Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
            runCatching { Log.i(TAG, "USB streaming thread started (startPaused=$paused)") }
            while (running) {
                if (paused) {
                    Thread.sleep(10)
                    continue
                }
                val buf = pollNextBuffer() ?: continue
                writingInFlight.set(true)
                try {
                    when (buf) {
                        is AudioBuffer.FloatBuffer -> writeFloatChunked(buf.data)
                        is AudioBuffer.RawBuffer -> writeRawChunked(buf.data, buf.encoding)
                    }
                } finally {
                    writingInFlight.set(false)
                }
            }
            runCatching { Log.i(TAG, "USB streaming thread exited") }
        }, "UsbStreamingThread").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    private fun pollNextBuffer(): AudioBuffer? = queueLock.withLock {
        if (audioQueue.isEmpty() && running && !paused) {
            try {
                notEmpty.await(POLL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return@withLock null
            }
        }
        if (!running || paused) return@withLock null
        val buf = audioQueue.pollFirst() ?: return@withLock null
        queuedBytesCount = (queuedBytesCount - buf.byteCount).coerceAtLeast(0L)
        buf
    }

    private fun writeFloatChunked(data: FloatArray) {
        val ch = channelCount.coerceAtLeast(1)
        val chunkFrames = (sampleRateHz / 100).coerceAtLeast(64)
        val chunkSamples = chunkFrames * ch
        var offset = 0
        while (offset < data.size && running) {
            val len = minOf(chunkSamples, data.size - offset)
            if (isDopActiveProvider()) {
                currentSmoothedGain = 1.0
                val chunk = if (offset == 0 && len == data.size) data else data.copyOfRange(offset, offset + len)
                writer.writeFloat(chunk)
            } else {
                val targetGain = digitalGainProvider()
                if (targetGain == 1.0 && abs(currentSmoothedGain - 1.0) < 1e-6) {
                    currentSmoothedGain = 1.0
                    val chunk = if (offset == 0 && len == data.size) data else data.copyOfRange(offset, offset + len)
                    writer.writeFloat(chunk)
                } else {
                    val alpha = 1.0 - exp(-1.0 / (sampleRateHz.coerceAtLeast(8000) * 0.005 * ch))
                    var gain = currentSmoothedGain
                    val scaled = FloatArray(len)
                    for (i in 0 until len) {
                        gain += (targetGain - gain) * alpha
                        scaled[i] = (data[offset + i].toDouble() * gain).coerceIn(-1.0, 1.0).toFloat()
                    }
                    currentSmoothedGain = gain
                    writer.writeFloat(scaled)
                }
            }
            offset += len
        }
    }

    private fun writeRawChunked(data: ByteArray, encoding: Int) {
        val ch = channelCount.coerceAtLeast(1)
        val bps = PcmUtils.bytesPerSample(encoding).coerceAtLeast(2)
        val frameBytes = bps * ch
        val chunkFrames = (sampleRateHz / 100).coerceAtLeast(64)
        val chunkBytes = chunkFrames * frameBytes
        var offset = 0
        while (offset < data.size && running) {
            val len = minOf(chunkBytes, data.size - offset)
            if (isDopActiveProvider()) {
                currentSmoothedGain = 1.0
                val chunk = if (offset == 0 && len == data.size) data else data.copyOfRange(offset, offset + len)
                writer.writeRaw(chunk, encoding)
            } else {
                val targetGain = digitalGainProvider()
                if (targetGain == 1.0 && abs(currentSmoothedGain - 1.0) < 1e-6) {
                    currentSmoothedGain = 1.0
                    val chunk = if (offset == 0 && len == data.size) data else data.copyOfRange(offset, offset + len)
                    writer.writeRaw(chunk, encoding)
                } else {
                    val alpha = 1.0 - exp(-1.0 / (sampleRateHz.coerceAtLeast(8000) * 0.005 * ch))
                    val scaled = scaleRawChunk(data, offset, len, encoding, targetGain, alpha)
                    writer.writeRaw(scaled, encoding)
                }
            }
            offset += len
        }
    }

    private fun scaleRawChunk(
        src: ByteArray,
        offset: Int,
        len: Int,
        encoding: Int,
        targetGain: Double,
        alpha: Double
    ): ByteArray {
        val out = ByteArray(len)
        var gain = currentSmoothedGain
        var i = 0
        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                while (i + 2 <= len) {
                    gain += (targetGain - gain) * alpha
                    val pos = offset + i
                    val sample = ((src[pos].toInt() and 0xFF) or (src[pos + 1].toInt() shl 8)).toDouble()
                    val scaled = (sample * gain).roundToInt().coerceIn(-32768, 32767)
                    out[i] = (scaled and 0xFF).toByte()
                    out[i + 1] = ((scaled ushr 8) and 0xFF).toByte()
                    i += 2
                }
            }
            C.ENCODING_PCM_24BIT -> {
                while (i + 3 <= len) {
                    gain += (targetGain - gain) * alpha
                    val pos = offset + i
                    val b0 = src[pos].toInt() and 0xFF
                    val b1 = src[pos + 1].toInt() and 0xFF
                    val b2 = src[pos + 2].toInt()
                    val sample = (b0 or (b1 shl 8) or (b2 shl 16)).toDouble()
                    val scaled = (sample * gain).roundToInt().coerceIn(-8388608, 8388607)
                    out[i] = (scaled and 0xFF).toByte()
                    out[i + 1] = ((scaled ushr 8) and 0xFF).toByte()
                    out[i + 2] = ((scaled ushr 16) and 0xFF).toByte()
                    i += 3
                }
            }
            C.ENCODING_PCM_32BIT -> {
                while (i + 4 <= len) {
                    gain += (targetGain - gain) * alpha
                    val pos = offset + i
                    val sample = ((src[pos].toInt() and 0xFF) or
                        ((src[pos + 1].toInt() and 0xFF) shl 8) or
                        ((src[pos + 2].toInt() and 0xFF) shl 16) or
                        (src[pos + 3].toInt() shl 24)).toDouble()
                    val scaled = (sample * gain).coerceIn(Int.MIN_VALUE.toDouble(), Int.MAX_VALUE.toDouble()).toInt()
                    out[i] = (scaled and 0xFF).toByte()
                    out[i + 1] = ((scaled ushr 8) and 0xFF).toByte()
                    out[i + 2] = ((scaled ushr 16) and 0xFF).toByte()
                    out[i + 3] = ((scaled ushr 24) and 0xFF).toByte()
                    i += 4
                }
            }
            else -> {
                System.arraycopy(src, offset, out, 0, len)
            }
        }
        while (i < len) {
            out[i] = src[offset + i]
            i++
        }
        currentSmoothedGain = gain
        return out
    }

    private fun enqueueBuffer(buf: AudioBuffer, label: String) {
        var droppedNumber = 0
        queueLock.withLock {
            if (audioQueue.size >= QUEUE_CAPACITY) {
                val evicted = audioQueue.pollFirst()
                if (evicted != null) {
                    queuedBytesCount = (queuedBytesCount - evicted.byteCount).coerceAtLeast(0L)
                }
                dropCount++
                droppedNumber = dropCount
            }
            audioQueue.addLast(buf)
            queuedBytesCount += buf.byteCount
            notEmpty.signal()
        }
        if (droppedNumber > 0 && (droppedNumber <= 3 || droppedNumber % 100 == 0)) {
            runCatching { Log.w(TAG, "Queue full, dropped $label #$droppedNumber") }
        }
    }

    /** Enqueue float PCM (FFmpeg path). Non-blocking, drop-oldest on full. */
    fun enqueue(floatBuf: FloatArray) {
        enqueueBuffer(AudioBuffer.FloatBuffer(floatBuf), "buffer")
    }

    /** Enqueue raw integer PCM (libFLAC path). Non-blocking, drop-oldest on full. */
    fun enqueueRaw(rawBytes: ByteArray, encoding: Int) {
        enqueueBuffer(AudioBuffer.RawBuffer(rawBytes, encoding), "raw buffer")
    }

    fun pauseStreaming() { paused = true }
    fun resumeStreaming() {
        paused = false
        queueLock.withLock { notEmpty.signal() }
    }

    fun bufferedBytes(): Long = queueLock.withLock { queuedBytesCount.coerceAtLeast(0L) }

    fun isQueueFull(bytesPerSecond: Long): Boolean {
        val capBytes = computeTargetRingBufferBytes(bytesPerSecond)
        return queueLock.withLock {
            queuedBytesCount >= capBytes || (QUEUE_CAPACITY - audioQueue.size) <= 1
        }
    }

    fun hasPendingData(): Boolean = queueLock.withLock { audioQueue.isNotEmpty() } || writingInFlight.get()

    fun queueSize(): Int = queueLock.withLock { audioQueue.size }

    fun flush() {
        queueLock.withLock {
            audioQueue.clear()
            queuedBytesCount = 0L
        }
        currentSmoothedGain = if (isDopActiveProvider()) 1.0 else digitalGainProvider()
    }

    fun stop() {
        running = false
        queueLock.withLock {
            audioQueue.clear()
            queuedBytesCount = 0L
            notEmpty.signalAll()
        }
        thread?.join(2000)
        thread = null
    }
}
