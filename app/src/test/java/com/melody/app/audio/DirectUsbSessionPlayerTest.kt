package com.melody.app.audio

import android.media.AudioDeviceInfo
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.audio.AudioSink
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DirectUsbSessionPlayerTest {

    private fun createStubPlayer(): Player {
        return Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "getAvailableCommands" -> Player.Commands.EMPTY
                "getDeviceVolume" -> 0
                "isDeviceMuted" -> false
                else -> when (method.returnType) {
                    java.lang.Boolean.TYPE -> false
                    java.lang.Integer.TYPE -> 0
                    java.lang.Long.TYPE -> 0L
                    java.lang.Float.TYPE -> 0f
                    java.lang.Double.TYPE -> 0.0
                    else -> null
                }
            }
        } as Player
    }

    private class RecordingAudioSink : AudioSink {
        val handledBuffers = mutableListOf<ByteArray>()
        var flushCount = 0
        var discontinuityCount = 0

        override fun setListener(listener: AudioSink.Listener) = Unit
        override fun supportsFormat(format: Format): Boolean = true
        override fun getFormatSupport(format: Format): Int = AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
        override fun getCurrentPositionUs(sourceEnded: Boolean): Long = 0L
        override fun getAudioTrackBufferSizeUs(): Long = C.TIME_UNSET
        override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) = Unit
        override fun play() = Unit
        override fun handleDiscontinuity() {
            discontinuityCount++
        }

        override fun handleBuffer(
            buffer: ByteBuffer,
            presentationTimeUs: Long,
            encodedAccessUnitCount: Int
        ): Boolean {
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
        override fun flush() {
            flushCount++
        }

        override fun reset() = Unit
    }

    @Suppress("DEPRECATION")
    @Test
    fun directUsbSessionPlayer_exposesRemoteVolumeCommands_andRoutesAllOverloads() {
        val controller = DirectUsbVolumeController().apply {
            initializePersistedPercent(40)
        }
        val sessionPlayer = DirectUsbSessionPlayer(
            wrappedPlayer = createStubPlayer(),
            directUsbVolumeController = controller,
            isDirectUsbActiveProvider = { true }
        )

        val info = sessionPlayer.deviceInfo
        assertThat(info.playbackType).isEqualTo(DeviceInfo.PLAYBACK_TYPE_REMOTE)
        assertThat(info.minVolume).isEqualTo(0)
        assertThat(info.maxVolume).isEqualTo(100)

        val cmds = DirectUsbSessionPlayer.DIRECT_USB_VOLUME_COMMANDS.toList()
        assertThat(cmds).containsAtLeast(
            Player.COMMAND_GET_DEVICE_VOLUME,
            Player.COMMAND_SET_DEVICE_VOLUME,
            Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS,
            Player.COMMAND_ADJUST_DEVICE_VOLUME,
            Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS
        )

        assertThat(sessionPlayer.deviceVolume).isEqualTo(40)

        sessionPlayer.increaseDeviceVolume()
        assertThat(sessionPlayer.deviceVolume).isEqualTo(45)

        sessionPlayer.increaseDeviceVolume(0)
        assertThat(sessionPlayer.deviceVolume).isEqualTo(50)

        sessionPlayer.decreaseDeviceVolume()
        assertThat(sessionPlayer.deviceVolume).isEqualTo(45)

        sessionPlayer.decreaseDeviceVolume(0)
        assertThat(sessionPlayer.deviceVolume).isEqualTo(40)

        sessionPlayer.setDeviceVolume(80)
        assertThat(sessionPlayer.deviceVolume).isEqualTo(80)

        sessionPlayer.setDeviceVolume(25, 0)
        assertThat(sessionPlayer.deviceVolume).isEqualTo(25)

        sessionPlayer.setDeviceMuted(true)
        assertThat(sessionPlayer.isDeviceMuted).isTrue()

        sessionPlayer.setDeviceMuted(false, 0)
        assertThat(sessionPlayer.isDeviceMuted).isFalse()
    }

    @Test
    fun directUsbVolumeAudioSink_flushAndDiscontinuity_forwardSubsequentFramesCleanly() {
        val delegate = RecordingAudioSink()
        val controller = DirectUsbVolumeController().apply {
            initializePersistedPercent(100)
        }
        val sink = DirectUsbVolumeAudioSink(
            delegate = delegate,
            volumeController = controller,
            isDirectUsbActiveProvider = { true },
            isDopActive = { false }
        )

        val format = Format.Builder()
            .setSampleRate(48000)
            .setChannelCount(2)
            .setPcmEncoding(C.ENCODING_PCM_16BIT)
            .build()
        sink.configure(format, 0, null)

        val frame1 = ByteBuffer.allocateDirect(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(1000)
            putShort(-1000)
            putShort(2000)
            putShort(-2000)
            flip()
        }
        assertThat(sink.handleBuffer(frame1, 0L, 1)).isTrue()

        sink.flush()
        sink.handleDiscontinuity()
        assertThat(delegate.flushCount).isEqualTo(1)
        assertThat(delegate.discontinuityCount).isEqualTo(1)

        val frame2 = ByteBuffer.allocateDirect(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(3000)
            putShort(-3000)
            putShort(4000)
            putShort(-4000)
            flip()
        }
        assertThat(sink.handleBuffer(frame2, 1000L, 1)).isTrue()
        assertThat(delegate.handledBuffers).hasSize(2)
        assertThat(delegate.handledBuffers[1].size).isEqualTo(8)
    }

    @Test
    fun directUsbSessionPlayer_shuffleReordersQueueAndRestoresOrder() {
        val items = mutableListOf<MediaItem>()
        var currentIndex = 0
        var underlyingShuffle = false

        val fakePlayer = Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getAvailableCommands" -> Player.Commands.EMPTY
                "getShuffleModeEnabled" -> underlyingShuffle
                "setShuffleModeEnabled" -> {
                    underlyingShuffle = args[0] as Boolean
                    Unit
                }
                "getMediaItemCount" -> items.size
                "getCurrentMediaItemIndex" -> currentIndex
                "getMediaItemAt" -> items[args[0] as Int]
                "setMediaItems" -> {
                    @Suppress("UNCHECKED_CAST")
                    val newItems = args[0] as List<MediaItem>
                    items.clear()
                    items.addAll(newItems)
                    currentIndex = when (args.size) {
                        3 -> (args[1] as Int).coerceIn(0, (items.size - 1).coerceAtLeast(0))
                        else -> 0
                    }
                    Unit
                }
                "removeMediaItems" -> {
                    val from = args[0] as Int
                    val to = args[1] as Int
                    val currentItem = items.getOrNull(currentIndex)
                    items.subList(from, to).clear()
                    currentIndex = when {
                        currentIndex in from until to -> currentIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
                        currentIndex >= to -> currentIndex - (to - from)
                        else -> currentIndex
                    }
                    if (currentItem != null && items.getOrNull(currentIndex) !== currentItem) {
                        val found = items.indexOfFirst { it === currentItem }
                        if (found >= 0) currentIndex = found
                    }
                    Unit
                }
                "addMediaItems" -> {
                    @Suppress("UNCHECKED_CAST")
                    val added = args[1] as List<MediaItem>
                    val idx = args[0] as Int
                    items.addAll(idx, added)
                    if (idx <= currentIndex) {
                        currentIndex += added.size
                    }
                    Unit
                }
                "addListener", "removeListener" -> Unit
                else -> when (method.returnType) {
                    java.lang.Boolean.TYPE -> false
                    java.lang.Integer.TYPE -> 0
                    java.lang.Long.TYPE -> 0L
                    java.lang.Float.TYPE -> 0f
                    java.lang.Double.TYPE -> 0.0
                    else -> null
                }
            }
        } as Player

        val notifiedStates = mutableListOf<Boolean>()
        val callbackStates = mutableListOf<Boolean>()
        val sessionPlayer = DirectUsbSessionPlayer(
            wrappedPlayer = fakePlayer,
            directUsbVolumeController = DirectUsbVolumeController(),
            isDirectUsbActiveProvider = { false },
            onShuffleModeChanged = { callbackStates += it },
            shuffleCoordinator = QueueShuffleCoordinator(random = kotlin.random.Random(42))
        )
        sessionPlayer.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                notifiedStates += shuffleModeEnabled
            }
        })

        val original = (1..5).map { MediaItem.Builder().setMediaId(it.toString()).build() }
        sessionPlayer.setMediaItems(original.toMutableList(), 2, 0L)
        assertThat(items.map { it.mediaId }).containsExactly("1", "2", "3", "4", "5").inOrder()
        assertThat(currentIndex).isEqualTo(2)

        sessionPlayer.shuffleModeEnabled = true
        assertThat(sessionPlayer.shuffleModeEnabled).isTrue()
        assertThat(underlyingShuffle).isFalse()
        assertThat(items.map { it.mediaId }.first()).isEqualTo("3")
        assertThat(items.map { it.mediaId }).containsExactly("1", "2", "3", "4", "5")
        assertThat(currentIndex).isEqualTo(0)
        assertThat(notifiedStates).containsExactly(true)
        assertThat(callbackStates).containsExactly(true)

        // Setting a new queue while shuffle is active puts the chosen start item first and shuffles the rest.
        val nextAlbum = (10..14).map { MediaItem.Builder().setMediaId(it.toString()).build() }
        sessionPlayer.setMediaItems(nextAlbum.toMutableList(), 3, 0L)
        assertThat(items.map { it.mediaId }.first()).isEqualTo("13")
        assertThat(items.map { it.mediaId }).containsExactly("10", "11", "12", "13", "14")
        assertThat(currentIndex).isEqualTo(0)

        // Turning shuffle off restores the original order while keeping "13" playing at its original index.
        sessionPlayer.shuffleModeEnabled = false
        assertThat(sessionPlayer.shuffleModeEnabled).isFalse()
        assertThat(items.map { it.mediaId }).containsExactly("10", "11", "12", "13", "14").inOrder()
        assertThat(currentIndex).isEqualTo(3)
        assertThat(notifiedStates).containsExactly(true, false).inOrder()
        assertThat(callbackStates).containsExactly(true, false).inOrder()
    }
}
