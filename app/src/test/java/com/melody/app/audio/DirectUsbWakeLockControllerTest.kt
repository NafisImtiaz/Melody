package com.melody.app.audio

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DirectUsbWakeLockControllerTest {

    private class FakeWakeLockHandle : WakeLockHandle {
        override var isHeld: Boolean = false
            private set
        var acquireCount: Int = 0
            private set
        var releaseCount: Int = 0
            private set

        override fun acquire() {
            isHeld = true
            acquireCount++
        }

        override fun release() {
            isHeld = false
            releaseCount++
        }
    }

    @Test
    fun acquiresOnlyWhenDirectUsbActiveAndPlaying() {
        val handle = FakeWakeLockHandle()
        val controller = DirectUsbWakeLockController(handle)

        assertThat(controller.isHeld).isFalse()

        // Playing without Direct USB -> must not acquire
        controller.update(directUsbActive = false, isPlaying = true)
        assertThat(controller.isHeld).isFalse()
        assertThat(handle.acquireCount).isEqualTo(0)

        // Direct USB active while paused -> must not acquire
        controller.update(directUsbActive = true, isPlaying = false)
        assertThat(controller.isHeld).isFalse()
        assertThat(handle.acquireCount).isEqualTo(0)

        // Both Direct USB active and playing -> acquires once
        controller.update(directUsbActive = true, isPlaying = true)
        assertThat(controller.isHeld).isTrue()
        assertThat(handle.acquireCount).isEqualTo(1)

        // Repeated update while already held -> idempotent, no double acquire
        controller.update(directUsbActive = true, isPlaying = true)
        assertThat(controller.isHeld).isTrue()
        assertThat(handle.acquireCount).isEqualTo(1)
    }

    @Test
    fun releasesImmediatelyOnPauseDisableOrTeardown() {
        val handle = FakeWakeLockHandle()
        val controller = DirectUsbWakeLockController(handle)

        // Acquire then pause
        controller.update(directUsbActive = true, isPlaying = true)
        assertThat(controller.isHeld).isTrue()
        controller.update(isPlaying = false)
        assertThat(controller.isHeld).isFalse()
        assertThat(handle.releaseCount).isEqualTo(1)

        // Resume then disable Direct USB
        controller.update(isPlaying = true)
        assertThat(controller.isHeld).isTrue()
        controller.update(directUsbActive = false)
        assertThat(controller.isHeld).isFalse()
        assertThat(handle.releaseCount).isEqualTo(2)

        // Re-acquire then teardown via release()
        controller.update(directUsbActive = true, isPlaying = true)
        assertThat(controller.isHeld).isTrue()
        controller.release()
        assertThat(controller.isHeld).isFalse()
        assertThat(handle.releaseCount).isEqualTo(3)

        // Extra release() when already released is a safe no-op
        controller.release()
        assertThat(handle.releaseCount).isEqualTo(3)
    }
}
