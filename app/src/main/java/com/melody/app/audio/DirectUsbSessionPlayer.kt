package com.melody.app.audio

import androidx.annotation.OptIn
import androidx.media3.common.DeviceInfo
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import java.util.concurrent.CopyOnWriteArraySet

/**
 * [ForwardingPlayer] exposed by [MelodyPlaybackService]'s [MediaLibrarySession] so
 * Android's system volume rocker and volume HUD route seamlessly to [DirectUsbVolumeController]
 * when Direct USB UAC 2.0 mode is active.
 */
@OptIn(UnstableApi::class)
internal class DirectUsbSessionPlayer(
    wrappedPlayer: Player,
    private val directUsbVolumeController: DirectUsbVolumeController,
    private val isDirectUsbActiveProvider: () -> Boolean,
    private val onPlayIntercept: (() -> Boolean)? = null,
    private val onPauseIntercept: (() -> Boolean)? = null
) : ForwardingPlayer(wrappedPlayer) {

    override fun play() {
        if (onPlayIntercept?.invoke() != true) {
            super.play()
        }
    }

    override fun pause() {
        if (onPauseIntercept?.invoke() != true) {
            super.pause()
        }
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        val intercepted = if (playWhenReady) {
            onPlayIntercept?.invoke() == true
        } else {
            onPauseIntercept?.invoke() == true
        }
        if (!intercepted) {
            super.setPlayWhenReady(playWhenReady)
        }
    }

    private val listeners = CopyOnWriteArraySet<Player.Listener>()

    override fun addListener(listener: Player.Listener) {
        listeners.add(listener)
        super.addListener(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        listeners.remove(listener)
        super.removeListener(listener)
    }

    override fun getDeviceInfo(): DeviceInfo {
        return if (isDirectUsbActiveProvider()) {
            DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE)
                .setMinVolume(0)
                .setMaxVolume(100)
                .build()
        } else {
            DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_LOCAL).build()
        }
    }

    @Suppress("DEPRECATION")
    override fun getAvailableCommands(): Player.Commands {
        val base = super.getAvailableCommands()
        return if (isDirectUsbActiveProvider()) {
            val builder = base.buildUpon()
            DIRECT_USB_VOLUME_COMMANDS.forEach { builder.add(it) }
            builder.build()
        } else {
            base
        }
    }

    override fun getDeviceVolume(): Int {
        return if (isDirectUsbActiveProvider()) {
            directUsbVolumeController.state.value.percent
        } else {
            super.getDeviceVolume()
        }
    }

    override fun isDeviceMuted(): Boolean {
        return if (isDirectUsbActiveProvider()) {
            directUsbVolumeController.state.value.muted
        } else {
            super.isDeviceMuted()
        }
    }

    @Deprecated("Deprecated in Player")
    override fun setDeviceVolume(volume: Int) {
        setDeviceVolume(volume, 0)
    }

    override fun setDeviceVolume(volume: Int, flags: Int) {
        if (isDirectUsbActiveProvider()) {
            directUsbVolumeController.setVolumePercent(volume.coerceIn(0, 100))
        } else {
            super.setDeviceVolume(volume, flags)
        }
    }

    @Deprecated("Deprecated in Player")
    override fun increaseDeviceVolume() {
        increaseDeviceVolume(0)
    }

    override fun increaseDeviceVolume(flags: Int) {
        if (isDirectUsbActiveProvider()) {
            val next = (directUsbVolumeController.state.value.percent + 5).coerceIn(0, 100)
            directUsbVolumeController.setVolumePercent(next)
        } else {
            super.increaseDeviceVolume(flags)
        }
    }

    @Deprecated("Deprecated in Player")
    override fun decreaseDeviceVolume() {
        decreaseDeviceVolume(0)
    }

    override fun decreaseDeviceVolume(flags: Int) {
        if (isDirectUsbActiveProvider()) {
            val next = (directUsbVolumeController.state.value.percent - 5).coerceIn(0, 100)
            directUsbVolumeController.setVolumePercent(next)
        } else {
            super.decreaseDeviceVolume(flags)
        }
    }

    @Deprecated("Deprecated in Player")
    override fun setDeviceMuted(muted: Boolean) {
        setDeviceMuted(muted, 0)
    }

    override fun setDeviceMuted(muted: Boolean, flags: Int) {
        if (isDirectUsbActiveProvider()) {
            directUsbVolumeController.setMuted(muted)
        } else {
            super.setDeviceMuted(muted, flags)
        }
    }

    fun notifyDeviceInfoAndVolumeChanged() {
        val info = getDeviceInfo()
        val vol = getDeviceVolume()
        val muted = isDeviceMuted()
        val cmds = getAvailableCommands()
        listeners.forEach { listener ->
            listener.onDeviceInfoChanged(info)
            listener.onDeviceVolumeChanged(vol, muted)
            listener.onAvailableCommandsChanged(cmds)
        }
    }

    fun notifyDeviceVolumeChanged(volume: Int, muted: Boolean) {
        listeners.forEach { listener ->
            listener.onDeviceVolumeChanged(volume, muted)
        }
    }

    companion object {
        @Suppress("DEPRECATION")
        val DIRECT_USB_VOLUME_COMMANDS: IntArray = intArrayOf(
            Player.COMMAND_GET_DEVICE_VOLUME,
            Player.COMMAND_SET_DEVICE_VOLUME,
            Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS,
            Player.COMMAND_ADJUST_DEVICE_VOLUME,
            Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS
        )
    }
}
