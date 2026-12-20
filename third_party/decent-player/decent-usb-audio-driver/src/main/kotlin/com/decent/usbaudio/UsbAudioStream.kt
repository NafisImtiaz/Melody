package com.decent.usbaudio

import android.util.Log
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read

/**
 * JNI handle for a direct USB audio output stream.
 *
 * This class is the Kotlin counterpart of the native [UsbAudioContext] defined
 * in [usb-audio-output.cpp]. It sends PCM data directly to a USB Audio Class 2.0
 * DAC via Linux usbdevfs isochronous transfers, bypassing the entire Android
 * audio stack (AudioFlinger, AudioTrack, AAudio).
 *
 * Pipeline: 80 URBs in flight, each carrying 8 ISO packets (1 ms of audio).
 * Total pipeline buffer: ~80 ms.
 *
 * Rate transition lifecycle (per USB Audio Class 2.0 spec, verified via xHCI ftrace):
 * ```
 * stream.stop()           // stop accepting writes
 * stream.drainUrbs()      // block until ALL in-flight URBs complete
 * stream.release()        // free native context
 * // Kotlin layer does: setAlt(0) -> SET_CUR rate -> setAlt(N)
 * newStream = UsbAudioStream(fd, ...)
 * newStream.start()
 * newStream.write(pcm)    // pipeline fills naturally
 * ```
 *
 * @param fd               File descriptor from [android.hardware.usb.UsbDeviceConnection.getFileDescriptor]
 * @param interfaceId      Audio streaming interface number (typically 1)
 * @param endpointOut      Isochronous OUT endpoint address (e.g. 0x01)
 * @param endpointFeedback Feedback IN endpoint address (e.g. 0x81), or 0 if unused
 * @param sampleRate       Initial sample rate in Hz
 * @param channelCount     Number of channels (1=mono, 2=stereo)
 * @param bitDepth         Bits per sample (16, 24, or 32)
 * @param maxPacketSize    Max packet size from endpoint descriptor
 */
class UsbAudioStream(
        fd: Int,
        interfaceId: Int,
        endpointOut: Int,
        endpointFeedback: Int,
        sampleRate: Int,
        channelCount: Int,
        bitDepth: Int,
        maxPacketSize: Int
) {

    /** Native UsbAudioContext pointer. Exposed for NativeAudioEngine which
     *  shares the same USB context for direct submitPcmToUrbs calls. */
    @Volatile
    var nativeHandle: Long = 0L
        private set

    @Volatile
    private var stopped: Boolean = false

    private val handleLock = ReentrantReadWriteLock()

    init {
        nativeHandle = nativeUsbAudioCreate(
                fd, interfaceId, endpointOut, endpointFeedback,
                sampleRate, channelCount, bitDepth, maxPacketSize
        )
        if (nativeHandle == 0L) {
            Log.e(TAG, "nativeUsbAudioCreate returned 0 — check logcat for native errors")
        }
    }

    /** True when the native context was created successfully. */
    val isReady: Boolean
        get() = nativeHandle != 0L

    /** True when the stream is actively running (after start, before stop/error). */
    val isAlive: Boolean
        get() = handleLock.read {
            val h = nativeHandle
            !stopped && h != 0L && nativeIsRunning(h)
        }

    /** Total frames written to USB since last start(). Used for position tracking. */
    val framesWritten: Long
        get() = handleLock.read {
            val h = nativeHandle
            if (h != 0L) nativeGetFramesWritten(h) else 0L
        }

    /**
     * Select alternate setting on the USB streaming interface.
     * This determines the active format (bit depth) of the endpoint.
     *
     * @param altSetting Alternate setting number (1-4 typically)
     * @return True on success
     */
    fun setAltSetting(altSetting: Int): Boolean = handleLock.read {
        val h = nativeHandle
        if (h == 0L) false else nativeUsbAudioSetAltSetting(h, altSetting)
    }

    /**
     * Configure the DAC's sample rate via UAC2 SET_CUR control request.
     *
     * @param sampleRateHz  Target sample rate (e.g. 44100, 96000)
     * @param clockSourceId UAC2 Clock Source entity ID. Pass 0 to skip
     *                      (some DACs auto-detect from the data stream).
     * @return True on success
     */
    fun setSampleRate(sampleRateHz: Int, clockSourceId: Int = 0): Boolean = handleLock.read {
        val h = nativeHandle
        if (h == 0L) false else nativeUsbAudioSetSampleRate(h, sampleRateHz, clockSourceId)
    }

    /**
     * Start the USB audio stream. The pipeline fills naturally with
     * data from subsequent [write] calls.
     */
    fun start(): Boolean = handleLock.read {
        val h = nativeHandle
        if (h == 0L) {
            false
        } else {
            stopped = false
            nativeUsbAudioStart(h)
        }
    }

    /**
     * Write interleaved float32 PCM to the USB DAC.
     *
     * The native layer converts to the target bit depth, splits into
     * 1ms URBs (8 ISO packets each), and manages the 64-URB pipeline.
     * This call blocks when the pipeline is full (natural backpressure
     * matching the DAC's clock rate).
     *
     * @param pcmBuffer Interleaved float PCM; length = frameCount * channelCount
     */
    fun write(pcmBuffer: FloatArray) {
        if (stopped) return
        handleLock.read {
            val h = nativeHandle
            if (stopped || h == 0L) return
            nativeUsbAudioWrite(h, pcmBuffer)
        }
    }

    /**
     * Write raw integer PCM bytes directly to the USB DAC (no float conversion).
     *
     * The native layer pads the input bit depth to the DAC's bit depth using
     * lossless integer operations (shift left, zero-fill LSBs). This is the
     * true bit-perfect path — zero float math in the entire pipeline.
     *
     * @param pcmBuffer Raw PCM bytes (interleaved, little-endian)
     * @param encoding  Media3 PCM encoding constant (C.ENCODING_PCM_16BIT, etc.)
     */
    fun writeRaw(pcmBuffer: ByteArray, encoding: Int) {
        if (stopped) return
        val inputBitDepth = when (encoding) {
            2 -> 16   // C.ENCODING_PCM_16BIT
            0x15 -> 24 // C.ENCODING_PCM_24BIT
            0x16 -> 32 // C.ENCODING_PCM_32BIT
            else -> return
        }
        handleLock.read {
            val h = nativeHandle
            if (stopped || h == 0L) return
            nativeUsbAudioWriteRaw(h, pcmBuffer, inputBitDepth)
        }
    }

    /**
     * Stop accepting new writes. Does NOT drain the pipeline.
     * Call [drainUrbs] after this to wait for all in-flight URBs to complete.
     * Deliberately lock-free against blocked [write]/[writeRaw] calls so it unblocks them immediately.
     */
    fun stop() {
        stopped = true
        val h = nativeHandle
        if (h == 0L) return
        nativeUsbAudioStop(h)
    }

    /**
     * Reset the frame accumulator and residual buffer. Called on seek/flush
     * to prevent packet size jitter and boundary pops after a discontinuity.
     */
    fun flush() {
        handleLock.read {
            val h = nativeHandle
            if (h != 0L) nativeFlush(h)
        }
    }

    /**
     * Drain all in-flight URBs. Blocks until every URB is reaped.
     *
     * This MUST be called after [stop] and BEFORE the Kotlin layer calls
     * setAlt(0) on the USB device. The xHCI Configure Endpoint Command
     * triggered by setAlt(0) frees the isochronous ring — if any URBs
     * are still in the ring, the host controller state becomes corrupted.
     *
     * @return Number of URBs successfully drained
     */
    fun drainUrbs(): Int = handleLock.read {
        val h = nativeHandle
        if (h == 0L) 0 else nativeDrainUrbs(h)
    }

    /**
     * Release all native resources. The instance must not be used after this.
     * Signals [stop] first and uses a bounded write-lock wait so a wedged USB ioctl
     * cannot deadlock or ANR the caller while still preventing native Use-After-Free.
     */
    fun release() {
        stop()
        val writeLock = handleLock.writeLock()
        val acquired = try {
            writeLock.tryLock(RELEASE_LOCK_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
        if (acquired) {
            try {
                val h = nativeHandle
                if (h == 0L) return
                nativeHandle = 0L
                nativeUsbAudioDestroy(h)
                Log.i(TAG, "UsbAudioStream released")
            } finally {
                writeLock.unlock()
            }
        } else {
            // A native write is still wedged inside USB ioctl; zero handle so no new calls enter,
            // and skip nativeUsbAudioDestroy to avoid both a deadlock and a Use-After-Free crash.
            nativeHandle = 0L
            Log.w(TAG, "UsbAudioStream release timed out waiting for active JNI call; skipping native destroy")
        }
    }

    // JNI declarations

    private external fun nativeUsbAudioCreate(
            fd: Int, interfaceId: Int, endpointOut: Int, endpointFeedback: Int,
            sampleRate: Int, channelCount: Int, bitDepth: Int, maxPacketSize: Int
    ): Long

    private external fun nativeUsbAudioSetAltSetting(handle: Long, altSetting: Int): Boolean
    private external fun nativeUsbAudioSetSampleRate(handle: Long, sampleRateHz: Int, clockSourceId: Int): Boolean
    private external fun nativeUsbAudioStart(handle: Long): Boolean
    private external fun nativeUsbAudioWrite(handle: Long, pcmBuffer: FloatArray)
    private external fun nativeUsbAudioWriteRaw(handle: Long, pcmBuffer: ByteArray, inputBitDepth: Int)
    private external fun nativeUsbAudioStop(handle: Long)
    private external fun nativeFlush(handle: Long)
    private external fun nativeDrainUrbs(handle: Long): Int
    private external fun nativeUsbAudioDestroy(handle: Long)
    private external fun nativeIsRunning(handle: Long): Boolean
    private external fun nativeGetFramesWritten(handle: Long): Long

    companion object {
        private const val TAG = "UsbAudioStream"
        private const val RELEASE_LOCK_TIMEOUT_MS = 500L

        init {
            System.loadLibrary("decent_usb_audio")
        }

        /**
         * Perform a USB port reset on the device. Resets the DAC's clock state.
         * The fd remains valid but all interface claims are released.
         * @return 0 on success, negative on error
         */
        @JvmStatic
        external fun nativeUsbReset(fd: Int): Int
    }
}
