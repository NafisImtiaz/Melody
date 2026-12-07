package com.melody.app.audio

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Background MediaLibraryService providing gapless ExoPlayer playback,
 * custom AudiophileDspProcessor integration, and system media notifications.
 */
@UnstableApi
@AndroidEntryPoint
class MelodyPlaybackService : MediaLibraryService() {

    @Inject
    lateinit var dspProcessor: AudiophileDspProcessor

    @Inject
    lateinit var playbackSettingsManager: PlaybackSettingsManager

    @Inject
    lateinit var usbDacManager: UsbDacManager

    private var mediaLibrarySession: MediaLibrarySession? = null
    private lateinit var player: ExoPlayer
    private lateinit var audioManager: AudioManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var currentSettings = PlaybackEngineSettings()
    private var pausedByFocusLoss = false
    private var customFocusRequest: AudioFocusRequest? = null
    private var fadeInUntilMs = 0L
    private var fadeJob: Job? = null
    private var receiverRegistered = false

    private val mediaAudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    private val customFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (player.isPlaying) {
                    pausedByFocusLoss = true
                    player.pause()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (pausedByFocusLoss) {
                    pausedByFocusLoss = false
                    player.play()
                }
            }
        }
    }

    private val deviceConnectReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!currentSettings.autoPlayOnConnect || intent == null) return
            when (intent.action) {
                Intent.ACTION_HEADSET_PLUG -> {
                    if (!isInitialStickyBroadcast && intent.getIntExtra("state", 0) == 1) {
                        if (player.mediaItemCount > 0 && !player.isPlaying) {
                            player.play()
                        }
                    }
                }
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)
                    if (state == BluetoothProfile.STATE_CONNECTED) {
                        if (player.mediaItemCount > 0 && !player.isPlaying) {
                            player.play()
                        }
                    }
                }
            }
        }
    }

    private val libraryCallback = object : MediaLibrarySession.Callback {
        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent
        ): Boolean {
            if (currentSettings.volumeButtonSkip) {
                val keyEvent = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
                }
                if (keyEvent != null && keyEvent.action == KeyEvent.ACTION_DOWN && keyEvent.isLongPress) {
                    when (keyEvent.keyCode) {
                        KeyEvent.KEYCODE_VOLUME_UP -> {
                            if (player.hasNextMediaItem()) player.seekToNextMediaItem()
                            return true
                        }
                        KeyEvent.KEYCODE_VOLUME_DOWN -> {
                            if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
                            return true
                        }
                    }
                }
            }
            return super.onMediaButtonEvent(session, controllerInfo, intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val dspOnlyChain = object : AudioProcessorChain {
                    private val processors = arrayOf<AudioProcessor>(dspProcessor)
                    override fun getAudioProcessors(): Array<AudioProcessor> = processors
                    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters = playbackParameters
                    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean = false
                    override fun getMediaDuration(playoutDuration: Long): Long = playoutDuration
                    override fun getSkippedOutputFrameCount(): Long = 0L
                }
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(true)
                    .setAudioProcessorChain(dspOnlyChain)
                    .build()
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        val defaultExtractorsFactory = DefaultExtractorsFactory()
        val qualityProvider = { currentSettings.dsdConversionQuality }
        val targetRateProvider = { currentSettings.dsdTargetPcmRate }
        val dopActivator: (Int) -> Boolean = { dopRate ->
            usbDacManager.configureBitPerfectDopMixer(dopRate)
        }
        val onDopStateChanged: (Boolean) -> Unit = { active ->
            dspProcessor.dopPassthroughActive = active
            if (active) {
                fadeInUntilMs = 0L
                serviceScope.launch { player.volume = 1f }
            } else {
                usbDacManager.clearPreferredDopMixer()
            }
        }
        val dsfExtractorsFactory = object : ExtractorsFactory {
            private fun createDsdExtractors(): Array<Extractor> = arrayOf(
                DsfExtractor(qualityProvider, targetRateProvider, dopActivator, onDopStateChanged),
                DffExtractor(qualityProvider, targetRateProvider, dopActivator, onDopStateChanged)
            )

            override fun createExtractors(): Array<Extractor> =
                createDsdExtractors() + defaultExtractorsFactory.createExtractors()

            override fun createExtractors(
                uri: Uri,
                responseHeaders: MutableMap<String, MutableList<String>>
            ): Array<Extractor> =
                createDsdExtractors() + defaultExtractorsFactory.createExtractors(uri, responseHeaders)
        }

        player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, dsfExtractorsFactory))
            .setAudioAttributes(mediaAudioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    if (!currentSettings.gaplessPlayback) {
                        serviceScope.launch {
                            player.pause()
                            delay(220L)
                            if (!pausedByFocusLoss) player.play()
                        }
                    }
                    val cfMs = if (!currentSettings.bitPerfectMode && !dspProcessor.dopPassthroughActive) {
                        currentSettings.crossfadeSec * 1000L
                    } else 0L
                    if (cfMs > 0L) {
                        fadeInUntilMs = System.currentTimeMillis() + cfMs
                        player.volume = 0f
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && currentSettings.audioFocusMode == AudioFocusMode.PAUSE) {
                    requestPauseModeAudioFocus()
                }
            }
        })

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, libraryCallback)
            .build()

        registerDeviceConnectReceiver()
        observePlaybackSettings()
        startCrossfadeLoop()
    }

    private fun registerDeviceConnectReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                deviceConnectReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
    }

    private fun observePlaybackSettings() {
        serviceScope.launch {
            playbackSettingsManager.settings.collect { settings ->
                val focusChanged = settings.audioFocusMode != currentSettings.audioFocusMode
                currentSettings = settings
                player.setHandleAudioBecomingNoisy(settings.pauseOnDisconnect)

                if (focusChanged) {
                    applyAudioFocusMode(settings.audioFocusMode)
                }

                if (settings.bitPerfectMode || settings.crossfadeSec <= 0) {
                    fadeInUntilMs = 0L
                    player.volume = 1f
                }
            }
        }
    }

    private fun applyAudioFocusMode(mode: AudioFocusMode) {
        abandonPauseModeAudioFocus()
        pausedByFocusLoss = false
        when (mode) {
            AudioFocusMode.DUCK -> player.setAudioAttributes(mediaAudioAttributes, true)
            AudioFocusMode.IGNORE -> player.setAudioAttributes(mediaAudioAttributes, false)
            AudioFocusMode.PAUSE -> {
                player.setAudioAttributes(mediaAudioAttributes, false)
                if (player.isPlaying) {
                    requestPauseModeAudioFocus()
                }
            }
        }
    }

    private fun requestPauseModeAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(customFocusListener)
                .build()
            customFocusRequest = req
            val res = audioManager.requestAudioFocus(req)
            if (res != AudioManager.AUDIOFOCUS_REQUEST_GRANTED && player.isPlaying) {
                player.pause()
            }
        } else {
            @Suppress("DEPRECATION")
            val res = audioManager.requestAudioFocus(
                customFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
            if (res != AudioManager.AUDIOFOCUS_REQUEST_GRANTED && player.isPlaying) {
                player.pause()
            }
        }
    }

    private fun abandonPauseModeAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            customFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            customFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(customFocusListener)
        }
    }

    private fun startCrossfadeLoop() {
        fadeJob = serviceScope.launch {
            while (true) {
                val cfSec = if (!currentSettings.bitPerfectMode && !dspProcessor.dopPassthroughActive) {
                    currentSettings.crossfadeSec
                } else 0
                if (cfSec > 0 && player.isPlaying) {
                    val cfMs = cfSec * 1000L
                    val now = System.currentTimeMillis()
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                    val remaining = if (dur > 0L) (dur - pos).coerceAtLeast(0L) else Long.MAX_VALUE

                    val fadeInVol = if (fadeInUntilMs > now) {
                        val elapsed = (cfMs - (fadeInUntilMs - now)).coerceIn(0L, cfMs)
                        (elapsed.toFloat() / cfMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        fadeInUntilMs = 0L
                        1f
                    }

                    val fadeOutVol = if (dur > cfMs && remaining < cfMs && player.hasNextMediaItem()) {
                        (remaining.toFloat() / cfMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        1f
                    }

                    player.volume = minOf(fadeInVol, fadeOutVol)
                } else if (player.volume != 1f) {
                    player.volume = 1f
                }
                delay(50L)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = mediaLibrarySession?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0 || p.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        fadeJob?.cancel()
        if (receiverRegistered) {
            runCatching { unregisterReceiver(deviceConnectReceiver) }
            receiverRegistered = false
        }
        abandonPauseModeAudioFocus()
        serviceScope.cancel()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        super.onDestroy()
    }
}
