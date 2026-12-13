package com.melody.app.audio

/**
 * Minimal wake-lock abstraction for [DirectUsbWakeLockController], enabling pure-JVM
 * unit tests without Android [android.os.PowerManager] mocks.
 */
interface WakeLockHandle {
    val isHeld: Boolean
    fun acquire()
    fun release()
}

/**
 * Manages the lifecycle of Melody's explicit [android.os.PowerManager.PARTIAL_WAKE_LOCK]
 * during Direct USB (UAC 2.0) playback.
 *
 * Acquires the wake lock ONLY when both [directUsbActive] and [isPlaying] are true,
 * and releases it immediately on pause, stop, playback end, Direct USB disable,
 * DAC disconnect, or service teardown.
 */
class DirectUsbWakeLockController(
    private val wakeLock: WakeLockHandle
) {
    @Volatile
    private var directUsbActive: Boolean = false

    @Volatile
    private var isPlaying: Boolean = false

    val isHeld: Boolean
        get() = wakeLock.isHeld

    @Synchronized
    fun update(
        directUsbActive: Boolean = this.directUsbActive,
        isPlaying: Boolean = this.isPlaying
    ) {
        this.directUsbActive = directUsbActive
        this.isPlaying = isPlaying
        if (this.directUsbActive && this.isPlaying) {
            if (!wakeLock.isHeld) {
                wakeLock.acquire()
            }
        } else {
            if (wakeLock.isHeld) {
                wakeLock.release()
            }
        }
    }

    @Synchronized
    fun release() {
        directUsbActive = false
        isPlaying = false
        if (wakeLock.isHeld) {
            wakeLock.release()
        }
    }
}
