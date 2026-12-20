package com.decent.usbaudio

import android.util.Log
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

/**
 * Native FLAC decode → USB audio engine.
 *
 * Bypasses the entire ExoPlayer audio pipeline for FLAC files.
 * A single native C++ thread handles: FLAC decode → bit-depth conversion → USB
 * isochronous transfers. Zero JNI in the hot path.
 *
 * Usage:
 * ```kotlin
 * val engine = NativeAudioEngine()
 * engine.createFromFd(flacFd, usbStreamHandle)
 * engine.start()
 * // ... engine runs autonomously, reports position via getPositionUs()
 * engine.stop()
 * engine.destroy()
 * ```
 *
 * @see UsbAudioStream for USB stream lifecycle management
 */
class NativeAudioEngine {

    @Volatile
    private var handle: Long = 0L

    private val handleLock = ReentrantReadWriteLock()
    private val stopLock = Any()

    /** True when the engine has been created and not yet destroyed. */
    val isCreated: Boolean get() = handle != 0L

    /** True when the decode thread is actively running. */
    val isRunning: Boolean
        get() = handleLock.read {
            val h = handle
            h != 0L && nativeIsRunning(h)
        }

    /**
     * Create the engine from a file descriptor pointing to a FLAC file.
     *
     * @param flacFd      File descriptor for the FLAC file (will be dup'd internally).
     * @param usbHandle   Native handle from [UsbAudioStream] (the USB output context).
     * @return true if creation succeeded (FLAC metadata parsed, buffers allocated).
     */
    fun createFromFd(flacFd: Int, usbHandle: Long): Boolean = handleLock.write {
        if (handle != 0L) {
            Log.w(TAG, "Engine already created, destroying first")
            destroy()
        }
        val created = nativeCreateFromFd(flacFd, usbHandle)
        handle = created
        if (created == 0L) {
            Log.e(TAG, "Failed to create native engine")
            return@write false
        }
        Log.i(TAG, "Created: ${nativeGetSampleRate(created)}Hz ${nativeGetBitsPerSample(created)}-bit ${nativeGetChannels(created)}ch")
        true
    }

    /** Start the decode thread. Audio flows immediately to USB. */
    fun start(): Boolean = handleLock.read {
        val h = handle
        if (h == 0L) false else nativeStart(h)
    }

    /** Pause the decode loop (thread stays alive, USB pipeline drains). */
    fun pause() {
        handleLock.read {
            val h = handle
            if (h != 0L) nativePause(h)
        }
    }

    /** Resume the decode loop after pause. */
    fun resume() {
        handleLock.read {
            val h = handle
            if (h != 0L) nativeResume(h)
        }
    }

    /**
     * Seek to a position in the FLAC stream.
     * Uses the FLAC seek table for sample-accurate seeking.
     *
     * @param positionUs Target position in microseconds.
     * @return true if seek was accepted (async — actual seek happens in decode thread).
     */
    fun seek(positionUs: Long): Boolean = handleLock.read {
        val h = handle
        if (h == 0L) false else nativeSeek(h, positionUs)
    }

    /** Stop the decode thread (blocks until thread exits). Thread-safe. */
    fun stop() {
        synchronized(stopLock) {
            handleLock.read {
                val h = handle
                if (h != 0L) nativeStop(h)
            }
        }
    }

    /** Destroy the engine and free all native resources. Thread-safe / idempotent. */
    fun destroy() {
        handleLock.write {
            val h = handle
            if (h != 0L) {
                handle = 0L
                nativeDestroy(h)
            }
        }
    }

    /** Current playback position in microseconds (from decoded frames). */
    fun getPositionUs(): Long = handleLock.read {
        val h = handle
        if (h != 0L) nativeGetPositionUs(h) else 0L
    }

    /** FLAC file sample rate (e.g., 96000). */
    fun getSampleRate(): Int = handleLock.read {
        val h = handle
        if (h != 0L) nativeGetSampleRate(h) else 0
    }

    /** FLAC file channel count (e.g., 2). */
    fun getChannels(): Int = handleLock.read {
        val h = handle
        if (h != 0L) nativeGetChannels(h) else 0
    }

    /** FLAC file bits per sample (e.g., 24). */
    fun getBitsPerSample(): Int = handleLock.read {
        val h = handle
        if (h != 0L) nativeGetBitsPerSample(h) else 0
    }

    // ── JNI declarations ───────────────────────────────────────────

    private external fun nativeCreateFromFd(fd: Int, usbHandle: Long): Long
    private external fun nativeStart(handle: Long): Boolean
    private external fun nativePause(handle: Long)
    private external fun nativeResume(handle: Long)
    private external fun nativeSeek(handle: Long, positionUs: Long): Boolean
    private external fun nativeStop(handle: Long)
    private external fun nativeDestroy(handle: Long)
    private external fun nativeGetPositionUs(handle: Long): Long
    private external fun nativeGetSampleRate(handle: Long): Int
    private external fun nativeGetChannels(handle: Long): Int
    private external fun nativeGetBitsPerSample(handle: Long): Int
    private external fun nativeIsRunning(handle: Long): Boolean

    companion object {
        private const val TAG = "NativeAudioEngine"

        init {
            System.loadLibrary("decent_usb_audio")
        }
    }
}
