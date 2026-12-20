package com.melody.app.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import java.util.concurrent.CopyOnWriteArraySet

/**
 * [ForwardingPlayer] exposed by [MelodyPlaybackService]'s [MediaLibrarySession] so
 * Android's system volume rocker and volume HUD route seamlessly to [DirectUsbVolumeController]
 * when Direct USB UAC 2.0 mode is active, and shuffle mode physically reorders the active queue
 * so Queue, Now Playing swipes, "up next", and transport buttons stay in exact agreement.
 */
@OptIn(UnstableApi::class)
internal class DirectUsbSessionPlayer(
    wrappedPlayer: Player,
    private val directUsbVolumeController: DirectUsbVolumeController,
    private val isDirectUsbActiveProvider: () -> Boolean,
    private val onPlayIntercept: (() -> Boolean)? = null,
    private val onPauseIntercept: (() -> Boolean)? = null,
    private val onShuffleModeChanged: ((Boolean) -> Unit)? = null,
    private val shuffleCoordinator: QueueShuffleCoordinator = QueueShuffleCoordinator()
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

    override fun getShuffleModeEnabled(): Boolean = shuffleCoordinator.isShuffleEnabled

    override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
        val prevEnabled = shuffleCoordinator.isShuffleEnabled
        val count = super.getMediaItemCount()
        val currentIdx = super.getCurrentMediaItemIndex()
        val plan = shuffleCoordinator.onToggleShuffle(
            enable = shuffleModeEnabled,
            currentIndex = currentIdx,
            actualCount = count
        )
        // Keep the underlying ExoPlayer timeline linear so displayed queue indices and swipes match playback order.
        if (super.getShuffleModeEnabled()) {
            super.setShuffleModeEnabled(false)
        }
        if (plan != null && count > 1) {
            val snapshot = List(count) { super.getMediaItemAt(it) }
            val beforeItems = plan.insertBeforeIndices.map { snapshot[it] }
            val afterItems = plan.insertAfterIndices.map { snapshot[it] }
            if (plan.removeAfterFrom < plan.removeAfterTo) {
                super.removeMediaItems(plan.removeAfterFrom, plan.removeAfterTo)
            }
            if (plan.removeBeforeCount > 0) {
                super.removeMediaItems(0, plan.removeBeforeCount)
            }
            if (beforeItems.isNotEmpty()) {
                super.addMediaItems(0, beforeItems)
            }
            if (afterItems.isNotEmpty()) {
                super.addMediaItems(beforeItems.size + 1, afterItems)
            }
        }
        if (prevEnabled != shuffleModeEnabled) {
            listeners.forEach { listener ->
                listener.onShuffleModeEnabledChanged(shuffleModeEnabled)
            }
            onShuffleModeChanged?.invoke(shuffleModeEnabled)
        }
    }

    override fun setMediaItem(mediaItem: MediaItem) {
        shuffleCoordinator.onSetItems(1, 0)
        super.setMediaItem(mediaItem)
    }

    override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
        shuffleCoordinator.onSetItems(1, 0)
        super.setMediaItem(mediaItem, startPositionMs)
    }

    override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
        shuffleCoordinator.onSetItems(1, 0)
        super.setMediaItem(mediaItem, resetPosition)
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>) {
        val order = shuffleCoordinator.onSetItems(mediaItems.size, 0)
        if (order != null) {
            super.setMediaItems(order.map { mediaItems[it] }.toMutableList())
        } else {
            super.setMediaItems(mediaItems)
        }
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
        val startIdx = if (resetPosition) 0 else super.getCurrentMediaItemIndex()
        val order = shuffleCoordinator.onSetItems(mediaItems.size, startIdx)
        if (order != null) {
            val startPositionMs = if (resetPosition) C.TIME_UNSET else super.getCurrentPosition()
            super.setMediaItems(order.map { mediaItems[it] }.toMutableList(), 0, startPositionMs)
        } else {
            super.setMediaItems(mediaItems, resetPosition)
        }
    }

    override fun setMediaItems(
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ) {
        val order = shuffleCoordinator.onSetItems(mediaItems.size, startIndex)
        if (order != null) {
            super.setMediaItems(order.map { mediaItems[it] }.toMutableList(), 0, startPositionMs)
        } else {
            super.setMediaItems(mediaItems, startIndex, startPositionMs)
        }
    }

    override fun addMediaItem(mediaItem: MediaItem) {
        shuffleCoordinator.resyncIfNeeded(super.getMediaItemCount())
        shuffleCoordinator.onAddItems(super.getMediaItemCount(), 1)
        super.addMediaItem(mediaItem)
    }

    override fun addMediaItem(index: Int, mediaItem: MediaItem) {
        shuffleCoordinator.resyncIfNeeded(super.getMediaItemCount())
        shuffleCoordinator.onAddItems(index, 1)
        super.addMediaItem(index, mediaItem)
    }

    override fun addMediaItems(mediaItems: MutableList<MediaItem>) {
        shuffleCoordinator.resyncIfNeeded(super.getMediaItemCount())
        shuffleCoordinator.onAddItems(super.getMediaItemCount(), mediaItems.size)
        super.addMediaItems(mediaItems)
    }

    override fun addMediaItems(index: Int, mediaItems: MutableList<MediaItem>) {
        shuffleCoordinator.resyncIfNeeded(super.getMediaItemCount())
        shuffleCoordinator.onAddItems(index, mediaItems.size)
        super.addMediaItems(index, mediaItems)
    }

    override fun removeMediaItem(index: Int) {
        shuffleCoordinator.resyncIfNeeded(super.getMediaItemCount())
        shuffleCoordinator.onRemoveRange(index, index + 1)
        super.removeMediaItem(index)
    }

    override fun removeMediaItems(fromIndex: Int, toIndex: Int) {
        shuffleCoordinator.resyncIfNeeded(super.getMediaItemCount())
        shuffleCoordinator.onRemoveRange(fromIndex, toIndex)
        super.removeMediaItems(fromIndex, toIndex)
    }

    override fun moveMediaItem(currentIndex: Int, newIndex: Int) {
        shuffleCoordinator.resyncIfNeeded(super.getMediaItemCount())
        shuffleCoordinator.onMoveItem(currentIndex, newIndex)
        super.moveMediaItem(currentIndex, newIndex)
    }

    override fun moveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int) {
        shuffleCoordinator.resyncIfNeeded(super.getMediaItemCount())
        shuffleCoordinator.onMoveItems(fromIndex, toIndex, newIndex)
        super.moveMediaItems(fromIndex, toIndex, newIndex)
    }

    override fun clearMediaItems() {
        shuffleCoordinator.onClear()
        super.clearMediaItems()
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
