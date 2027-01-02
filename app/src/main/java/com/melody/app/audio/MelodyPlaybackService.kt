package com.melody.app.audio

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.Format
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.decent.usbaudio.UsbAudioDevice
import com.decent.usbaudio.media3.UsbAudioSink
import com.decent.usbaudio.media3.UsbAudioSinkConfig
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.melody.app.data.LibraryRepository
import com.melody.app.data.db.TrackEntity
import com.melody.app.data.scanner.TrackArtworkFetcher
import com.melody.app.widget.MelodyWidgetRenderer
import com.melody.app.widget.MelodyWidgetStateStore
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.CopyOnWriteArraySet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    @Inject
    lateinit var directUsbVolumeController: DirectUsbVolumeController

    @Inject
    lateinit var libraryRepository: LibraryRepository

    @Inject
    lateinit var playbackStateHydrator: PlaybackStateHydrator

    private var mediaLibrarySession: MediaLibrarySession? = null
    private var artworkBitmapLoader: MelodyArtworkBitmapLoader? = null
    private lateinit var player: ExoPlayer
    private lateinit var sessionPlayer: DirectUsbSessionPlayer
    private var usbAudioSink: UsbAudioSink? = null
    private val shuffleCoordinator = QueueShuffleCoordinator()
    private var activeDecoderPriority: AudioDecoderPriority = AudioDecoderPriority.MEDIA_CODEC
    private var isSwappingPlayer = false
    private lateinit var audioManager: AudioManager
    private lateinit var usbManager: UsbManager
    private lateinit var directUsbWakeLock: DirectUsbWakeLockController
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private data class PlayerStack(
        val player: ExoPlayer,
        val sessionPlayer: DirectUsbSessionPlayer,
        val usbAudioSink: UsbAudioSink?
    )

    @Volatile
    private var currentSettings = PlaybackEngineSettings()
    private var pausedByFocusLoss = false
    private var customFocusRequest: AudioFocusRequest? = null
    private var fadeInUntilMs = 0L
    private var fadeJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var sleepTimerSeq = 0L
    private var lastHandledSleepTimerCmdId = 0L
    private var pauseResumeFadeJob: Job? = null
    private var pauseResumeFadeSeq = 0L
    private var isPauseResumeFading = false
    private var isFadingToPause = false
    private var isGaplessPauseActive = false
    private val dsdStateLock = Any()
    private val activeDopExtractors = HashSet<Any>()
    private val activeDsdPcmExtractors = HashSet<Any>()
    private var headsetClickCount = 0
    private var headsetClickJob: Job? = null
    @Volatile
    private var currentTrackIsFavourite = false
    private var favouriteLookupSeq = 0L
    private var receiverRegistered = false
    private var usbDetachedReceiverRegistered = false
    private var currentWidgetTrack: TrackEntity? = null
    private var widgetTrackLookupSeq = 0L

    private val mediaAudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    private val customFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                pausedByFocusLoss = false
                if (player.isPlaying) {
                    player.pause()
                }
                abandonPauseModeAudioFocus()
            }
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

    private val usbDetachedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != UsbManager.ACTION_USB_DEVICE_DETACHED) return
            val detachedDevice = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            }
            val activeUsbId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                usbAudioSink?.activeUsbDeviceId()
            } else {
                null
            }
            val matchesActiveDirectUsb = activeUsbId != null && detachedDevice?.deviceId == activeUsbId
            val isDetachedAudioOut = detachedDevice != null && isUsbAudioOutputDevice(detachedDevice)
            val wasBitPerfectOrDirectUsb = matchesActiveDirectUsb ||
                isDirectUsbSessionActive() ||
                (isDetachedAudioOut && (
                    currentSettings.bitPerfectMode ||
                        dspProcessor.dopPassthroughActive ||
                        usbDacManager.telemetry.value.bitPerfectMixerGranted
                    ))
            if (!wasBitPerfectOrDirectUsb) return

            serviceScope.launch {
                if (::player.isInitialized && (player.isPlaying || player.playWhenReady)) {
                    player.pause()
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { usbAudioSink?.disconnectAndReleaseToKernel() }
                }
                directUsbVolumeController.onDeviceDetached()
                if (::directUsbWakeLock.isInitialized) {
                    directUsbWakeLock.release()
                }
                usbDacManager.resetBitPerfectRoute()
                if (::sessionPlayer.isInitialized) {
                    sessionPlayer.notifyDeviceInfoAndVolumeChanged()
                }
                usbDacManager.logEvent("usb dac unplugged — playback paused")
            }
        }
    }

    private val libraryCallback = object : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val base = super.onConnect(session, controller)
            val sessionCommands = base.availableSessionCommands.buildUpon()
                .add(SessionCommand(COMMAND_TOGGLE_FAVOURITE, android.os.Bundle.EMPTY))
                .add(SessionCommand(COMMAND_TOGGLE_SHUFFLE, android.os.Bundle.EMPTY))
                .add(SessionCommand(COMMAND_CYCLE_REPEAT, android.os.Bundle.EMPTY))
                .add(SessionCommand(COMMAND_WIDGET_PLAY_PAUSE, android.os.Bundle.EMPTY))
                .add(SessionCommand(COMMAND_WIDGET_PREV, android.os.Bundle.EMPTY))
                .add(SessionCommand(COMMAND_WIDGET_NEXT, android.os.Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(base.availablePlayerCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: android.os.Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                COMMAND_TOGGLE_FAVOURITE -> {
                    val uri = player.currentMediaItem?.localConfiguration?.uri?.toString()
                    if (!uri.isNullOrBlank()) {
                        val toggleSeq = ++favouriteLookupSeq
                        serviceScope.launch(Dispatchers.IO) {
                            val track = libraryRepository.getTrackByUri(uri)
                            if (track != null) {
                                libraryRepository.toggleFavourite(track)
                                withContext(Dispatchers.Main.immediate) {
                                    if (toggleSeq == favouriteLookupSeq) {
                                        currentTrackIsFavourite = !track.isFavourite
                                        refreshNotificationCustomLayout()
                                    }
                                }
                            }
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                COMMAND_TOGGLE_SHUFFLE -> {
                    sessionPlayer.shuffleModeEnabled = !sessionPlayer.shuffleModeEnabled
                    refreshNotificationCustomLayout()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                COMMAND_CYCLE_REPEAT -> {
                    player.repeatMode = when (player.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    refreshNotificationCustomLayout()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                COMMAND_WIDGET_PLAY_PAUSE ->
                    return handleWidgetTransportCommand(ACTION_WIDGET_PLAY_PAUSE)
                COMMAND_WIDGET_PREV ->
                    return handleWidgetTransportCommand(ACTION_WIDGET_PREV)
                COMMAND_WIDGET_NEXT ->
                    return handleWidgetTransportCommand(ACTION_WIDGET_NEXT)
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent
        ): Boolean {
            val keyEvent = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
            }
            if (keyEvent != null) {
                val isHeadsetToggleKey = keyEvent.keyCode == KeyEvent.KEYCODE_HEADSETHOOK ||
                    keyEvent.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                if (isHeadsetToggleKey) {
                    when (currentSettings.headsetButtonBehavior) {
                        HeadsetButtonBehavior.DISABLED -> return true
                        HeadsetButtonBehavior.MULTI_TAP -> {
                            if (keyEvent.action == KeyEvent.ACTION_DOWN && keyEvent.repeatCount == 0) {
                                headsetClickCount++
                                headsetClickJob?.cancel()
                                headsetClickJob = serviceScope.launch {
                                    delay(380L)
                                    val clicks = headsetClickCount
                                    headsetClickCount = 0
                                    when {
                                        clicks >= 3 -> {
                                            if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
                                            else player.seekTo(0L)
                                        }
                                        clicks == 2 -> {
                                            if (player.hasNextMediaItem()) player.seekToNextMediaItem()
                                        }
                                        else -> {
                                            if (player.isPlaying && !isFadingToPause) sessionPlayer.pause() else sessionPlayer.play()
                                        }
                                    }
                                }
                            }
                            return true
                        }
                        HeadsetButtonBehavior.STANDARD -> Unit
                    }
                }
            }
            return super.onMediaButtonEvent(session, controllerInfo, intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        val rawWakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Melody:DirectUsbPlayback"
        ).apply {
            setReferenceCounted(false)
        }
        directUsbWakeLock = DirectUsbWakeLockController(object : WakeLockHandle {
            override val isHeld: Boolean
                get() = rawWakeLock.isHeld

            override fun acquire() {
                runCatching { rawWakeLock.acquire() }
            }

            override fun release() {
                runCatching {
                    if (rawWakeLock.isHeld) rawWakeLock.release()
                }
            }
        })

        currentSettings = playbackSettingsManager.settings.value
        val initialStack = buildPlayerStack(currentSettings.decoderPriority)
        player = initialStack.player
        sessionPlayer = initialStack.sessionPlayer
        usbAudioSink = initialStack.usbAudioSink
        activeDecoderPriority = currentSettings.decoderPriority

        val loader = MelodyArtworkBitmapLoader(this).also { artworkBitmapLoader = it }
        mediaLibrarySession = MediaLibrarySession.Builder(this, sessionPlayer, libraryCallback)
            .setBitmapLoader(CacheBitmapLoader(loader))
            .build()
        refreshNotificationCustomLayout()

        registerDeviceConnectReceiver()
        observePlaybackSettings()
        observeSleepTimerCommands()
        observeReprepareTrigger()
        observeDirectUsbVolumeChanges()
        observeUsbRouteChanges()
        startCrossfadeLoop()
        serviceScope.launch {
            playbackStateHydrator.ensureHydrated()
        }
    }

    private fun buildPlayerStack(decoderPriority: AudioDecoderPriority): PlayerStack {
        var builtUsbAudioSink: UsbAudioSink? = null
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val sonicProcessor = SonicAudioProcessor()
                val dspOnlyChain = object : AudioProcessorChain {
                    private val processors = arrayOf<AudioProcessor>(dspProcessor, sonicProcessor)
                    override fun getAudioProcessors(): Array<AudioProcessor> = processors
                    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters {
                        return if (currentSettings.bitPerfectMode || dspProcessor.dopPassthroughActive) {
                            sonicProcessor.setSpeed(1.0f)
                            sonicProcessor.setPitch(1.0f)
                            PlaybackParameters.DEFAULT
                        } else {
                            sonicProcessor.setSpeed(playbackParameters.speed)
                            sonicProcessor.setPitch(playbackParameters.pitch)
                            playbackParameters
                        }
                    }
                    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean = false
                    override fun getMediaDuration(playoutDuration: Long): Long =
                        if (sonicProcessor.isActive) sonicProcessor.getMediaDuration(playoutDuration) else playoutDuration
                    override fun getSkippedOutputFrameCount(): Long = 0L
                }
                val audioTrackBufferSizeProvider = DefaultAudioTrackBufferSizeProvider.Builder()
                    .setMinPcmBufferDurationUs(MIN_PCM_BUFFER_DURATION_US)
                    .setMaxPcmBufferDurationUs(MAX_PCM_BUFFER_DURATION_US)
                    .setPcmBufferMultiplicationFactor(PCM_BUFFER_MULTIPLICATION_FACTOR)
                    .build()
                val baseSink = DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(true)
                    .setAudioProcessorChain(dspOnlyChain)
                    .setAudioTrackBufferSizeProvider(audioTrackBufferSizeProvider)
                    .build()
                val bitPerfectSink = BitPerfectRoutingAudioSink(
                    delegateSink = baseSink,
                    usbDacManager = usbDacManager,
                    isBitPerfectEnabled = { currentSettings.bitPerfectMode },
                    isDopActive = { dspProcessor.dopPassthroughActive },
                    sourceBitDepthProvider = { playbackSettingsManager.streamTelemetry.value.sourceBitDepth },
                    isDirectUsbActive = {
                        currentSettings.bitPerfectMode &&
                            currentSettings.directUsbDriverEnabled &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    }
                )
                val tier3Sink: AudioSink = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    UsbAudioSink(
                        delegate = bitPerfectSink,
                        context = context,
                        config = UsbAudioSinkConfig(
                            bitPerfectEnabled = true,
                            forceRouteToSpeaker = true
                        ),
                        isDirectUsbEnabled = {
                            currentSettings.bitPerfectMode && currentSettings.directUsbDriverEnabled
                        },
                        allowNativeEngine = {
                            directUsbVolumeController.state.value.mode == DirectUsbVolumeMode.HARDWARE_UAC2
                        },
                        onDirectUsbStateChanged = { active, rateHz, channels, bitDepth ->
                            if (usbAudioSink === builtUsbAudioSink) {
                                handleDirectUsbStateChanged(active, rateHz, channels, bitDepth)
                            }
                        },
                        digitalGainProvider = {
                            directUsbVolumeController.getDigitalLinearGain(dspProcessor.dopPassthroughActive)
                        },
                        isDopActiveProvider = {
                            dspProcessor.dopPassthroughActive
                        }
                    ).also { builtUsbAudioSink = it }
                } else {
                    bitPerfectSink
                }
                return DirectUsbVolumeAudioSink(
                    delegate = tier3Sink,
                    volumeController = directUsbVolumeController,
                    isDirectUsbActiveProvider = {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                            builtUsbAudioSink?.isDirectUsbActive == true
                    },
                    isDopActive = { dspProcessor.dopPassthroughActive },
                    applyUpstreamDigitalGain = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                )
            }
        }.setExtensionRendererMode(extensionRendererModeFor(decoderPriority))

        val defaultExtractorsFactory = DefaultExtractorsFactory()
        val qualityProvider = { currentSettings.dsdConversionQuality }
        val targetRateProvider = { currentSettings.dsdTargetPcmRate }
        val dopActivator: (Int) -> Boolean = { dopRate ->
            when {
                currentSettings.dsdOutputMode != DsdOutputMode.DOP -> false
                currentSettings.bitPerfectMode &&
                    currentSettings.directUsbDriverEnabled &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                    val info = builtUsbAudioSink?.queryAttachedDeviceInfo()
                    val allowed = info != null && DirectUsbDopPolicy.canUseDirectUsbDop(
                        dopRateHz = dopRate,
                        supportedRatesHz = info.supportedSampleRatesHz,
                        bestBitDepth = info.bestBitDepth
                    )
                    if (!allowed) {
                        usbDacManager.logEvent("direct usb dop ${dopRate}Hz unsupported by dac — using dsd->pcm")
                    }
                    allowed
                }
                else -> usbDacManager.configureBitPerfectDopMixer(dopRate)
            }
        }
        val dsfExtractorsFactory = object : ExtractorsFactory {
            private fun createDsdExtractors(): Array<Extractor> {
                val dsfOwner = Any()
                val dffOwner = Any()
                return arrayOf(
                    DsfExtractor(
                        qualityProvider = qualityProvider,
                        targetRateProvider = targetRateProvider,
                        dopActivator = dopActivator,
                        onDopStateChanged = { active -> updateDopExtractorState(dsfOwner, active) },
                        onDsdPcmConversionChanged = { active -> updateDsdPcmExtractorState(dsfOwner, active) }
                    ),
                    DffExtractor(
                        qualityProvider = qualityProvider,
                        targetRateProvider = targetRateProvider,
                        dopActivator = dopActivator,
                        onDopStateChanged = { active -> updateDopExtractorState(dffOwner, active) },
                        onDsdPcmConversionChanged = { active -> updateDsdPcmExtractorState(dffOwner, active) }
                    )
                )
            }

            override fun createExtractors(): Array<Extractor> =
                createDsdExtractors() + defaultExtractorsFactory.createExtractors()

            override fun createExtractors(
                uri: Uri,
                responseHeaders: MutableMap<String, MutableList<String>>
            ): Array<Extractor> =
                createDsdExtractors() + defaultExtractorsFactory.createExtractors(uri, responseHeaders)
        }

        val baseLoadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000,
                50_000,
                1_000,
                2_000
            )
            .build()
        val loadControl: LoadControl = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            UsbAudioSink.wrapLoadControl(baseLoadControl) {
                builtUsbAudioSink?.isNativeEngineActive == true
            }
        } else {
            baseLoadControl
        }

        val builtPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, dsfExtractorsFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(mediaAudioAttributes, currentSettings.audioFocusMode == AudioFocusMode.DUCK)
            .setHandleAudioBecomingNoisy(currentSettings.pauseOnDisconnect)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        builtPlayer.pauseAtEndOfMediaItems = currentSettings.pauseAtEndOfCurrentTrack
        if (!currentSettings.bitPerfectMode && !dspProcessor.dopPassthroughActive) {
            val targetSpeed = currentSettings.playbackSpeed.coerceIn(0.5f, 2.0f)
            if (targetSpeed != 1.0f) {
                builtPlayer.playbackParameters = PlaybackParameters(targetSpeed)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builtUsbAudioSink?.attachToPlayer(builtPlayer)
        }

        builtPlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (!::player.isInitialized || player !== builtPlayer) return
                dspProcessor.resetBlockCounters()
                playbackSettingsManager.updateStreamTelemetry {
                    it.copy(
                        underrunCount = 0,
                        playerVolume = builtPlayer.volume,
                        activeDecoderName = if (mediaItem == null) "[UNKNOWN]" else it.activeDecoderName
                    )
                }
                if (!isSwappingPlayer &&
                    currentSettings.resetSpeedOnNextTrack &&
                    !currentSettings.bitPerfectMode &&
                    !dspProcessor.dopPassthroughActive &&
                    currentSettings.playbackSpeed != 1.0f
                ) {
                    builtPlayer.playbackParameters = PlaybackParameters(1.0f)
                    playbackSettingsManager.update { it.copy(playbackSpeed = 1.0f) }
                }
                syncCurrentTrackFavouriteForNotification(mediaItem)
                pushWidgetStateForMediaItem(mediaItem)
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    val gaplessPauseMs = if (!currentSettings.gaplessPlayback) 220L else 0L
                    if (gaplessPauseMs > 0L) {
                        serviceScope.launch {
                            if (player !== builtPlayer) return@launch
                            isGaplessPauseActive = true
                            try {
                                builtPlayer.pause()
                                delay(gaplessPauseMs)
                                if (player === builtPlayer && !pausedByFocusLoss) builtPlayer.play()
                            } finally {
                                isGaplessPauseActive = false
                            }
                        }
                    }
                    val cfMs = if (!currentSettings.bitPerfectMode && !dspProcessor.dopPassthroughActive) {
                        currentSettings.crossfadeSec * 1000L
                    } else 0L
                    if (cfMs > 0L) {
                        fadeInUntilMs = System.currentTimeMillis() + cfMs + gaplessPauseMs
                        builtPlayer.volume = 0f
                    }
                }
            }

            override fun onVolumeChanged(volume: Float) {
                if (!::player.isInitialized || player !== builtPlayer) return
                playbackSettingsManager.updateStreamTelemetry { it.copy(playerVolume = volume) }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!::player.isInitialized || player !== builtPlayer || isSwappingPlayer) return
                updateDirectUsbWakeLock(
                    isPlaying = isPlaying,
                    playWhenReady = builtPlayer.playWhenReady,
                    playbackState = builtPlayer.playbackState
                )
                if (isDirectUsbSessionActive() &&
                    BackgroundPowerPolicy.shouldHoldDirectUsbWakeLock(
                        directUsbActive = true,
                        isPlaying = isPlaying,
                        playWhenReady = builtPlayer.playWhenReady,
                        playbackState = builtPlayer.playbackState
                    )
                ) {
                    mediaLibrarySession?.let { session ->
                        runCatching { onUpdateNotification(session, true) }
                    }
                }
                if (isPlaying && currentSettings.audioFocusMode == AudioFocusMode.PAUSE) {
                    requestPauseModeAudioFocus()
                }
                pushWidgetPlayingState(isPlaying)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!::player.isInitialized || player !== builtPlayer || isSwappingPlayer) return
                updateDirectUsbWakeLock(
                    isPlaying = builtPlayer.isPlaying,
                    playWhenReady = playWhenReady,
                    playbackState = builtPlayer.playbackState
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (!::player.isInitialized || player !== builtPlayer || isSwappingPlayer) return
                updateDirectUsbWakeLock(
                    isPlaying = builtPlayer.isPlaying,
                    playWhenReady = builtPlayer.playWhenReady,
                    playbackState = playbackState
                )
                if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                    if (playbackState == Player.STATE_IDLE && builtPlayer.mediaItemCount == 0) {
                        clearWidgetPlaybackState()
                    } else if (playbackState == Player.STATE_ENDED) {
                        pushWidgetPlayingState(false)
                    }
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (!::player.isInitialized || player !== builtPlayer) return
                refreshNotificationCustomLayout()
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                if (!::player.isInitialized || player !== builtPlayer) return
                refreshNotificationCustomLayout()
            }
        })

        builtPlayer.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                if (!::player.isInitialized || player !== builtPlayer) return
                playbackSettingsManager.updateStreamTelemetry {
                    it.copy(activeDecoderName = decoderName.takeIf { n -> n.isNotBlank() } ?: "[UNKNOWN]")
                }
            }

            override fun onAudioDecoderReleased(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String
            ) {
                if (!::player.isInitialized || player !== builtPlayer) return
                if (builtPlayer.playbackState == Player.STATE_IDLE || builtPlayer.mediaItemCount == 0) {
                    playbackSettingsManager.updateStreamTelemetry {
                        it.copy(activeDecoderName = "[UNKNOWN]")
                    }
                }
            }

            override fun onAudioInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: DecoderReuseEvaluation?
            ) {
                if (!::player.isInitialized || player !== builtPlayer) return
                val bitDepth = when (format.pcmEncoding) {
                    C.ENCODING_PCM_8BIT -> 8
                    C.ENCODING_PCM_16BIT -> 16
                    C.ENCODING_PCM_24BIT -> 24
                    C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 32
                    else -> 0
                }
                val codec = format.sampleMimeType
                    ?.removePrefix("audio/")
                    ?.takeIf { it.isNotBlank() }
                    ?: format.codecs?.takeIf { it.isNotBlank() }
                    ?: "[UNKNOWN]"
                val isRawAudio = format.sampleMimeType == androidx.media3.common.MimeTypes.AUDIO_RAW
                playbackSettingsManager.updateStreamTelemetry {
                    it.copy(
                        sourceSampleRateHz = format.sampleRate.coerceAtLeast(0),
                        sourceChannelCount = format.channelCount.coerceAtLeast(0),
                        sourceBitDepth = bitDepth,
                        sourceCodecLabel = codec,
                        activeDecoderName = if (isRawAudio) "[UNKNOWN]" else it.activeDecoderName,
                        isDsdPcmConverted = if (isRawAudio) it.isDsdPcmConverted else false
                    )
                }
            }

            override fun onAudioTrackInitialized(
                eventTime: AnalyticsListener.EventTime,
                audioTrackConfig: AudioSink.AudioTrackConfig
            ) {
                if (!::player.isInitialized || player !== builtPlayer) return
                val encLabel = when (audioTrackConfig.encoding) {
                    C.ENCODING_PCM_FLOAT -> "float32"
                    C.ENCODING_PCM_24BIT -> "pcm24"
                    C.ENCODING_PCM_32BIT -> "pcm32"
                    C.ENCODING_PCM_16BIT -> "pcm16"
                    else -> "enc(${audioTrackConfig.encoding})"
                }
                val androidEncoding = when (audioTrackConfig.encoding) {
                    C.ENCODING_PCM_16BIT -> AudioFormat.ENCODING_PCM_16BIT
                    C.ENCODING_PCM_24BIT -> AudioFormat.ENCODING_PCM_24BIT_PACKED
                    C.ENCODING_PCM_32BIT -> AudioFormat.ENCODING_PCM_32BIT
                    C.ENCODING_PCM_FLOAT -> AudioFormat.ENCODING_PCM_FLOAT
                    else -> AudioFormat.ENCODING_INVALID
                }
                val chCount = Integer.bitCount(audioTrackConfig.channelConfig).coerceAtLeast(1)
                playbackSettingsManager.updateStreamTelemetry {
                    it.copy(
                        streamSampleRateHz = audioTrackConfig.sampleRate.coerceAtLeast(0),
                        streamChannelCount = chCount,
                        streamEncoding = androidEncoding,
                        streamEncodingLabel = encLabel,
                        audioTrackBufferBytes = audioTrackConfig.bufferSize.coerceAtLeast(0),
                        playerVolume = builtPlayer.volume
                    )
                }
            }

            override fun onAudioUnderrun(
                eventTime: AnalyticsListener.EventTime,
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long
            ) {
                if (!::player.isInitialized || player !== builtPlayer) return
                playbackSettingsManager.updateStreamTelemetry {
                    it.copy(underrunCount = it.underrunCount + 1)
                }
                usbDacManager.logEvent("audio underrun detected")
            }
        })

        val builtSessionPlayer = DirectUsbSessionPlayer(
            wrappedPlayer = builtPlayer,
            directUsbVolumeController = directUsbVolumeController,
            isDirectUsbActiveProvider = { isDirectUsbSessionActive() },
            onPlayIntercept = {
                if (currentSettings.fadeOnPauseResume &&
                    !currentSettings.bitPerfectMode &&
                    !dspProcessor.dopPassthroughActive
                ) {
                    performFadeResume()
                    true
                } else if (isFadingToPause) {
                    pauseResumeFadeSeq++
                    pauseResumeFadeJob?.cancel()
                    isPauseResumeFading = false
                    isFadingToPause = false
                    builtPlayer.volume = computeTargetPlayerVolume()
                    false
                } else {
                    false
                }
            },
            onPauseIntercept = {
                if (isFadingToPause) {
                    true
                } else if (currentSettings.fadeOnPauseResume &&
                    !currentSettings.bitPerfectMode &&
                    !dspProcessor.dopPassthroughActive &&
                    playbackSettingsManager.sleepTimerVolumeGain.value > 0.01f &&
                    builtPlayer.isPlaying
                ) {
                    performFadePause()
                    true
                } else {
                    false
                }
            },
            onShuffleModeChanged = {
                refreshNotificationCustomLayout()
            },
            shuffleCoordinator = shuffleCoordinator
        )

        return PlayerStack(
            player = builtPlayer,
            sessionPlayer = builtSessionPlayer,
            usbAudioSink = builtUsbAudioSink
        )
    }

    private fun updateDopExtractorState(owner: Any, active: Boolean) {
        val wasActive: Boolean
        val isNowActive: Boolean
        synchronized(dsdStateLock) {
            wasActive = activeDopExtractors.isNotEmpty()
            if (active) {
                activeDopExtractors.add(owner)
            } else {
                activeDopExtractors.remove(owner)
            }
            isNowActive = activeDopExtractors.isNotEmpty()
        }
        dspProcessor.dopPassthroughActive = isNowActive
        if (isNowActive) {
            fadeInUntilMs = 0L
            serviceScope.launch { player.volume = 1f }
        } else if (wasActive) {
            usbDacManager.clearPreferredDopMixer()
        }
    }

    private fun updateDsdPcmExtractorState(owner: Any, active: Boolean) {
        val isNowActive = synchronized(dsdStateLock) {
            if (active) {
                activeDsdPcmExtractors.add(owner)
            } else {
                activeDsdPcmExtractors.remove(owner)
            }
            activeDsdPcmExtractors.isNotEmpty()
        }
        playbackSettingsManager.updateStreamTelemetry { it.copy(isDsdPcmConverted = isNowActive) }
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
        val usbDetachFilter = IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED)
        runCatching {
            ContextCompat.registerReceiver(
                this,
                usbDetachedReceiver,
                usbDetachFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            usbDetachedReceiverRegistered = true
        }
    }

    private var directUsbReleaseJob: Job? = null

    private fun observePlaybackSettings() {
        serviceScope.launch {
            playbackSettingsManager.settings.collect { settings ->
                val prevSettings = currentSettings
                val bitPerfectChanged = settings.bitPerfectMode != prevSettings.bitPerfectMode
                val directUsbChanged = settings.directUsbDriverEnabled != prevSettings.directUsbDriverEnabled
                val dsdOutputModeChanged = settings.dsdOutputMode != prevSettings.dsdOutputMode
                val decoderPriorityChanged = settings.decoderPriority != activeDecoderPriority
                val focusChanged = settings.audioFocusMode != prevSettings.audioFocusMode
                val notifStyleChanged = settings.notificationActionStyle != prevSettings.notificationActionStyle
                val speedChanged = settings.playbackSpeed != prevSettings.playbackSpeed
                val pauseAtEndChanged = settings.pauseAtEndOfCurrentTrack != prevSettings.pauseAtEndOfCurrentTrack
                currentSettings = settings

                val wasDirectUsbActive = prevSettings.bitPerfectMode && prevSettings.directUsbDriverEnabled
                val directUsbActiveNow = settings.bitPerfectMode && settings.directUsbDriverEnabled

                if (wasDirectUsbActive && !directUsbActiveNow) {
                    directUsbReleaseJob?.cancel()
                    val hasMedia = player.mediaItemCount > 0
                    val idx = if (hasMedia) player.currentMediaItemIndex else 0
                    val pos = if (hasMedia) player.currentPosition.coerceAtLeast(0L) else 0L
                    val wasPlaying = player.playWhenReady

                    if (hasMedia) {
                        player.stop()
                    }
                    directUsbVolumeController.onDeviceDetached()
                    directUsbWakeLock.update(directUsbActive = false)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        usbAudioSink?.disconnectAndReleaseToKernel()
                    }
                    if (decoderPriorityChanged) {
                        swapPlayerForDecoderPriority(settings, prepareImmediately = false)
                    }
                    sessionPlayer.notifyDeviceInfoAndVolumeChanged()
                    if (!settings.bitPerfectMode && !dspProcessor.dopPassthroughActive) {
                        usbDacManager.resetBitPerfectRoute()
                    }

                    directUsbReleaseJob = serviceScope.launch {
                        val usbReattached = waitForAndroidUsbAudioReattach()
                        if (!usbReattached && hasPhysicalUsbAudioDevice()) {
                            usbDacManager.logEvent("replug usb dac to restore android audio")
                            playbackSettingsManager.postDirectUsbReleaseNotice("replug usb dac to restore android audio")
                        }
                        if (hasMedia && player.mediaItemCount > 0) {
                            player.prepare()
                            player.seekTo(idx.coerceIn(0, player.mediaItemCount - 1), pos)
                            player.playWhenReady = wasPlaying
                        }
                    }
                } else if (decoderPriorityChanged) {
                    directUsbReleaseJob?.cancel()
                    if ((bitPerfectChanged || directUsbChanged || dsdOutputModeChanged) &&
                        !settings.bitPerfectMode &&
                        !dspProcessor.dopPassthroughActive
                    ) {
                        usbDacManager.resetBitPerfectRoute()
                    }
                    swapPlayerForDecoderPriority(settings, prepareImmediately = true)
                } else if (bitPerfectChanged || directUsbChanged || dsdOutputModeChanged) {
                    if (!settings.bitPerfectMode && !dspProcessor.dopPassthroughActive) {
                        usbDacManager.resetBitPerfectRoute()
                    }
                    reprepareActivePlayer()
                }

                player.setHandleAudioBecomingNoisy(settings.pauseOnDisconnect)
                if (pauseAtEndChanged) {
                    player.pauseAtEndOfMediaItems = settings.pauseAtEndOfCurrentTrack
                }

                if (focusChanged && !decoderPriorityChanged) {
                    applyAudioFocusMode(settings.audioFocusMode)
                }

                if (settings.bitPerfectMode || settings.crossfadeSec <= 0) {
                    fadeInUntilMs = 0L
                    if (!isPauseResumeFading) {
                        player.volume = effectiveSleepTimerGain()
                    }
                }
                if (settings.bitPerfectMode || dspProcessor.dopPassthroughActive) {
                    if (player.playbackParameters.speed != 1.0f) {
                        player.playbackParameters = PlaybackParameters(1.0f)
                    }
                } else if (speedChanged || bitPerfectChanged) {
                    val targetSpeed = settings.playbackSpeed.coerceIn(0.5f, 2.0f)
                    if (player.playbackParameters.speed != targetSpeed) {
                        player.playbackParameters = PlaybackParameters(targetSpeed)
                    }
                }
                if (notifStyleChanged) {
                    refreshNotificationCustomLayout()
                }
            }
        }
    }

    private fun swapPlayerForDecoderPriority(
        settings: PlaybackEngineSettings,
        prepareImmediately: Boolean
    ) {
        val oldPlayer = player
        val oldSessionPlayer = sessionPlayer
        val oldUsbAudioSink = usbAudioSink

        pauseResumeFadeSeq++
        pauseResumeFadeJob?.cancel()
        isPauseResumeFading = false
        isFadingToPause = false
        isGaplessPauseActive = false
        fadeInUntilMs = 0L

        val savedItemCount = oldPlayer.mediaItemCount
        val savedItems = if (savedItemCount > 0) {
            List(savedItemCount) { idx -> oldPlayer.getMediaItemAt(idx) }
        } else {
            emptyList()
        }
        val savedIndex = if (savedItems.isNotEmpty()) {
            oldPlayer.currentMediaItemIndex.coerceIn(0, savedItems.lastIndex)
        } else {
            0
        }
        val savedPosition = if (savedItems.isNotEmpty()) {
            oldPlayer.currentPosition.coerceAtLeast(0L)
        } else {
            0L
        }
        val savedPlayWhenReady = oldPlayer.playWhenReady
        val savedRepeatMode = oldPlayer.repeatMode
        val savedShuffleModeEnabled = oldSessionPlayer.shuffleModeEnabled
        val savedPlaybackParameters = oldPlayer.playbackParameters
        val savedPauseAtEnd = oldPlayer.pauseAtEndOfMediaItems

        isSwappingPlayer = true
        try {
            oldPlayer.playWhenReady = false
            oldPlayer.stop()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                oldUsbAudioSink?.detachFromPlayer()
                oldUsbAudioSink?.shutdownUsbStream()
            }

            val newStack = buildPlayerStack(settings.decoderPriority)
            player = newStack.player
            sessionPlayer = newStack.sessionPlayer
            usbAudioSink = newStack.usbAudioSink
            activeDecoderPriority = settings.decoderPriority

            player.setHandleAudioBecomingNoisy(settings.pauseOnDisconnect)
            player.pauseAtEndOfMediaItems = savedPauseAtEnd || settings.pauseAtEndOfCurrentTrack
            player.repeatMode = savedRepeatMode
            player.playbackParameters = if (settings.bitPerfectMode || dspProcessor.dopPassthroughActive) {
                PlaybackParameters.DEFAULT
            } else {
                savedPlaybackParameters
            }
            player.volume = effectiveSleepTimerGain()
            applyAudioFocusMode(settings.audioFocusMode)

            if (savedItems.isNotEmpty()) {
                player.setMediaItems(savedItems, savedIndex, savedPosition)
                if (prepareImmediately) {
                    player.prepare()
                    player.playWhenReady = savedPlayWhenReady
                }
            }

            if (sessionPlayer.shuffleModeEnabled != savedShuffleModeEnabled) {
                sessionPlayer.shuffleModeEnabled = savedShuffleModeEnabled
            }

            mediaLibrarySession?.player = sessionPlayer
            refreshNotificationCustomLayout()
        } finally {
            isSwappingPlayer = false
            runCatching { oldPlayer.release() }
            updateDirectUsbWakeLock()
        }
    }

    private fun performFadeResume() {
        val wasFadingToPause = isFadingToPause
        val fadeToken = ++pauseResumeFadeSeq
        pauseResumeFadeJob?.cancel()
        isFadingToPause = false
        isPauseResumeFading = true
        val startVol = if (wasFadingToPause) player.volume.coerceIn(0f, 1f) else 0f
        player.volume = startVol
        if (!player.playWhenReady) {
            player.play()
        }
        pauseResumeFadeJob = serviceScope.launch {
            try {
                val steps = 10
                val stepMs = 20L
                for (i in 1..steps) {
                    delay(stepMs)
                    if (!player.playWhenReady) break
                    val target = computeTargetPlayerVolume()
                    player.volume = PlaybackVolumeFadeMath.fadeResumeStepVolume(startVol, target, i, steps)
                }
            } finally {
                if (pauseResumeFadeSeq == fadeToken) {
                    player.volume = computeTargetPlayerVolume()
                    isPauseResumeFading = false
                }
            }
        }
    }

    private fun performFadePause() {
        val fadeToken = ++pauseResumeFadeSeq
        pauseResumeFadeJob?.cancel()
        isPauseResumeFading = true
        isFadingToPause = true
        val startVol = player.volume.coerceIn(0f, 1f)
        pauseResumeFadeJob = serviceScope.launch {
            try {
                val steps = 10
                val stepMs = 20L
                for (i in 1..steps) {
                    delay(stepMs)
                    player.volume = PlaybackVolumeFadeMath.fadePauseStepVolume(startVol, i, steps)
                }
                player.pause()
            } finally {
                if (pauseResumeFadeSeq == fadeToken) {
                    player.volume = computeTargetPlayerVolume()
                    isPauseResumeFading = false
                    isFadingToPause = false
                }
            }
        }
    }

    private fun syncCurrentTrackFavouriteForNotification(mediaItem: MediaItem?) {
        val seq = ++favouriteLookupSeq
        val uri = mediaItem?.localConfiguration?.uri?.toString()
        if (uri.isNullOrBlank()) {
            currentTrackIsFavourite = false
            refreshNotificationCustomLayout()
            return
        }
        serviceScope.launch(Dispatchers.IO) {
            val fav = libraryRepository.getTrackByUri(uri)?.isFavourite == true
            withContext(Dispatchers.Main.immediate) {
                if (seq != favouriteLookupSeq) return@withContext
                currentTrackIsFavourite = fav
                refreshNotificationCustomLayout()
            }
        }
    }

    private fun refreshNotificationCustomLayout() {
        val session = mediaLibrarySession ?: return
        val buttons = when (currentSettings.notificationActionStyle) {
            NotificationActionStyle.STANDARD -> emptyList()
            NotificationActionStyle.INCLUDE_FAVOURITE -> listOf(
                CommandButton.Builder(
                    if (currentTrackIsFavourite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
                )
                    .setDisplayName(if (currentTrackIsFavourite) "Remove favourite" else "Favourite")
                    .setSessionCommand(SessionCommand(COMMAND_TOGGLE_FAVOURITE, android.os.Bundle.EMPTY))
                    .build()
            )
            NotificationActionStyle.INCLUDE_SHUFFLE_REPEAT -> listOf(
                CommandButton.Builder(
                    if (::sessionPlayer.isInitialized && sessionPlayer.shuffleModeEnabled) {
                        CommandButton.ICON_SHUFFLE_ON
                    } else {
                        CommandButton.ICON_SHUFFLE_OFF
                    }
                )
                    .setDisplayName("Shuffle")
                    .setSessionCommand(SessionCommand(COMMAND_TOGGLE_SHUFFLE, android.os.Bundle.EMPTY))
                    .build(),
                CommandButton.Builder(
                    when (player.repeatMode) {
                        Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                        Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                        else -> CommandButton.ICON_REPEAT_OFF
                    }
                )
                    .setDisplayName("Repeat")
                    .setSessionCommand(SessionCommand(COMMAND_CYCLE_REPEAT, android.os.Bundle.EMPTY))
                    .build()
            )
        }
        session.setCustomLayout(buttons)
    }

    private fun isUsbAudioOutputDevice(dev: UsbDevice): Boolean {
        for (idx in 0 until dev.interfaceCount) {
            val iface = dev.getInterface(idx)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO && iface.interfaceSubclass == 2) {
                for (e in 0 until iface.endpointCount) {
                    val ep = iface.getEndpoint(e)
                    if (ep.type == UsbConstants.USB_ENDPOINT_XFER_ISOC &&
                        ep.direction == UsbConstants.USB_DIR_OUT
                    ) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun hasPhysicalUsbAudioDevice(): Boolean {
        return usbManager.deviceList.values.any { dev -> isUsbAudioOutputDevice(dev) }
    }

    private fun hasAndroidUsbAudioOutput(): Boolean {
        return audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { dev ->
            dev.type == AudioDeviceInfo.TYPE_USB_DEVICE || dev.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
    }

    private suspend fun waitForAndroidUsbAudioReattach(): Boolean = withContext(Dispatchers.IO) {
        if (!hasPhysicalUsbAudioDevice()) return@withContext true
        repeat(12) {
            if (hasAndroidUsbAudioOutput()) return@withContext true
            delay(100L)
        }
        hasAndroidUsbAudioOutput()
    }

    private fun observeReprepareTrigger() {
        serviceScope.launch {
            var initialized = false
            playbackSettingsManager.reprepareTrigger.collect {
                if (!initialized) {
                    initialized = true
                    return@collect
                }
                reprepareActivePlayer()
            }
        }
    }

    private fun observeDirectUsbVolumeChanges() {
        serviceScope.launch {
            var initialized = false
            directUsbVolumeController.state.collect { volState ->
                if (!initialized) {
                    initialized = true
                    return@collect
                }
                if (isDirectUsbSessionActive()) {
                    sessionPlayer.notifyDeviceVolumeChanged(volState.percent, volState.muted)
                }
            }
        }
    }

    private fun handleDirectUsbStateChanged(
        active: Boolean,
        rateHz: Int,
        channels: Int,
        bitDepth: Int
    ) {
        if (active) {
            val activeId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                usbAudioSink?.activeUsbDeviceId()
            } else {
                null
            }
            val audioUsbDevice = (if (activeId != null) {
                usbManager.deviceList.values.firstOrNull { it.deviceId == activeId }
            } else {
                null
            }) ?: usbManager.deviceList.values.firstOrNull { dev -> isUsbAudioOutputDevice(dev) }
            if (audioUsbDevice != null) {
                directUsbVolumeController.onDeviceAttached(
                    device = audioUsbDevice,
                    usbManager = usbManager,
                    sharedUsbAudioDevice = UsbAudioDevice.getInstance(this)
                )
            }
        } else {
            directUsbVolumeController.onDeviceDetached()
        }
        playbackSettingsManager.updateStreamTelemetry {
            it.copy(
                directUsbActive = active,
                directUsbSampleRateHz = rateHz,
                directUsbChannelCount = channels,
                directUsbBitDepth = bitDepth
            )
        }
        serviceScope.launch {
            updateDirectUsbWakeLock(directUsbActive = active)
            sessionPlayer.notifyDeviceInfoAndVolumeChanged()
            if (active && player.isPlaying) {
                mediaLibrarySession?.let { session ->
                    runCatching { onUpdateNotification(session, true) }
                }
            }
        }
    }

    private fun updateDirectUsbWakeLock(
        directUsbActive: Boolean = isDirectUsbSessionActive(),
        isPlaying: Boolean = if (::player.isInitialized) player.isPlaying else false,
        playWhenReady: Boolean = if (::player.isInitialized) player.playWhenReady else false,
        playbackState: Int = if (::player.isInitialized) player.playbackState else Player.STATE_IDLE
    ) {
        if (::directUsbWakeLock.isInitialized) {
            val shouldHold = BackgroundPowerPolicy.shouldHoldDirectUsbWakeLock(
                directUsbActive = directUsbActive,
                isPlaying = isPlaying,
                playWhenReady = playWhenReady,
                playbackState = playbackState
            )
            directUsbWakeLock.update(directUsbActive = directUsbActive, isPlaying = shouldHold)
        }
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        val keepForegroundForDirectUsb = ::player.isInitialized &&
            BackgroundPowerPolicy.shouldHoldDirectUsbWakeLock(
                directUsbActive = isDirectUsbSessionActive(),
                isPlaying = player.isPlaying,
                playWhenReady = player.playWhenReady,
                playbackState = player.playbackState
            )
        val forceForeground = startInForegroundRequired || keepForegroundForDirectUsb
        super.onUpdateNotification(session, forceForeground)
    }

    private fun isDirectUsbSessionActive(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            usbAudioSink?.isDirectUsbActive == true
    }

    private fun isDirectUsbClaimedOrActive(): Boolean {
        if (isDirectUsbSessionActive()) return true
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            currentSettings.bitPerfectMode &&
            currentSettings.directUsbDriverEnabled &&
            usbAudioSink?.hasActiveUsbConnection() == true
    }

    private fun reprepareActivePlayer() {
        if (player.mediaItemCount > 0) {
            val idx = player.currentMediaItemIndex
            val pos = player.currentPosition.coerceAtLeast(0L)
            val wasPlaying = player.playWhenReady
            player.stop()
            player.prepare()
            player.seekTo(idx, pos)
            player.playWhenReady = wasPlaying
        }
    }

    private fun observeUsbRouteChanges() {
        serviceScope.launch {
            var initialized = false
            var wasUsbDac = false
            usbDacManager.outputDevice.collect { device ->
                if (!initialized) {
                    initialized = true
                    wasUsbDac = device.isUsbDac
                    return@collect
                }
                if (!wasUsbDac && device.isUsbDac) {
                    if (currentSettings.renegotiateOnDacConnect && player.mediaItemCount > 0) {
                        if (currentSettings.bitPerfectMode) {
                            val idx = player.currentMediaItemIndex
                            val pos = player.currentPosition.coerceAtLeast(0L)
                            val wasPlaying = player.playWhenReady
                            player.stop()
                            player.prepare()
                            player.seekTo(idx, pos)
                            player.playWhenReady = wasPlaying
                        } else {
                            val tel = playbackSettingsManager.streamTelemetry.value
                            val targetEncoding = tel.streamEncoding.takeIf { it != AudioFormat.ENCODING_INVALID }
                                ?: AudioFormat.ENCODING_PCM_16BIT
                            usbDacManager.renegotiateOutput(
                                bitPerfectEnabled = false,
                                sampleRateHz = tel.sourceSampleRateHz,
                                channelCount = tel.streamChannelCount.takeIf { it > 0 }
                                    ?: tel.sourceChannelCount.coerceAtLeast(1),
                                bitDepth = 16,
                                audioFormatEncoding = targetEncoding
                            )
                        }
                    }
                } else if (
                    UsbRouteDisconnectPolicy.shouldTreatAudioRouteDropAsUnplug(
                        wasUsbDac = wasUsbDac,
                        isUsbDacNow = device.isUsbDac,
                        isDirectUsbClaimedOrActive = isDirectUsbClaimedOrActive(),
                        hasPhysicalUsbAudioOutDevice = hasPhysicalUsbAudioDevice()
                    )
                ) {
                    val wasBitPerfectActive = currentSettings.bitPerfectMode ||
                        dspProcessor.dopPassthroughActive ||
                        usbDacManager.telemetry.value.bitPerfectMixerGranted
                    if (wasBitPerfectActive) {
                        if (player.isPlaying) {
                            player.pause()
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            usbAudioSink?.shutdownUsbStream()
                        }
                        directUsbVolumeController.onDeviceDetached()
                        directUsbWakeLock.release()
                        usbDacManager.resetBitPerfectRoute()
                        usbDacManager.logEvent("usb dac unplugged — playback paused")
                    }
                }
                wasUsbDac = device.isUsbDac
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
                .setWillPauseWhenDucked(true)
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

    private fun effectiveSleepTimerGain(): Float {
        if (dspProcessor.dopPassthroughActive || isDirectUsbSessionActive()) return 1f
        return playbackSettingsManager.sleepTimerVolumeGain.value.coerceIn(0f, 1f)
    }

    private fun computeTargetPlayerVolume(): Float {
        val cfSec = if (!currentSettings.bitPerfectMode && !dspProcessor.dopPassthroughActive) {
            currentSettings.crossfadeSec
        } else 0
        val sleepGain = effectiveSleepTimerGain()
        val crossfadeGain = if (cfSec > 0 && player.isPlaying) {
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

            minOf(fadeInVol, fadeOutVol)
        } else {
            1f
        }
        return (crossfadeGain * sleepGain).coerceIn(0f, 1f)
    }

    private fun syncPlayerVolumeNow() {
        if (!::player.isInitialized || isPauseResumeFading || isGaplessPauseActive) return
        val targetVol = computeTargetPlayerVolume()
        if (player.volume != targetVol) {
            player.volume = targetVol
        }
    }

    private fun observeSleepTimerCommands() {
        serviceScope.launch {
            playbackSettingsManager.sleepTimerCommand.collect { cmd ->
                if (cmd.id <= lastHandledSleepTimerCmdId) return@collect
                lastHandledSleepTimerCmdId = cmd.id
                handleSleepTimerCommand(cmd)
            }
        }
        serviceScope.launch {
            playbackSettingsManager.fadeOutOnSleepTimer.collect { enabled ->
                if (!enabled) {
                    playbackSettingsManager.setSleepTimerVolumeGain(1f)
                    syncPlayerVolumeNow()
                }
            }
        }
    }

    private fun handleSleepTimerCommand(cmd: SleepTimerCommand) {
        val timerToken = ++sleepTimerSeq
        sleepTimerJob?.cancel()
        if (cmd.minutes <= 0 && !cmd.finishCurrentSong) {
            playbackSettingsManager.setSleepTimerRemainingSec(0)
            if (::player.isInitialized) {
                player.pauseAtEndOfMediaItems = false
            }
            playbackSettingsManager.update { it.copy(pauseAtEndOfCurrentTrack = false) }
            playbackSettingsManager.setSleepTimerVolumeGain(1f)
            syncPlayerVolumeNow()
            return
        }

        val fadeDurationMs = 10_000L

        fun canFadeNow(): Boolean =
            playbackSettingsManager.fadeOutOnSleepTimer.value &&
                !isDirectUsbSessionActive() &&
                !dspProcessor.dopPassthroughActive

        suspend fun awaitPauseBeforeRestore() {
            if (playbackSettingsManager.sleepTimerVolumeGain.value >= 0.99f) return
            repeat(6) {
                delay(50L)
                if (!::player.isInitialized || !player.isPlaying) return
            }
        }

        suspend fun runFinishCurrentTrackLoop() {
            player.pauseAtEndOfMediaItems = true
            playbackSettingsManager.update { it.copy(pauseAtEndOfCurrentTrack = true) }
            val activeMediaId = player.currentMediaItem?.mediaId
            var lockedFadeWindowMs: Long? = null

            while (true) {
                val curMediaId = player.currentMediaItem?.mediaId
                if (activeMediaId == null || curMediaId != activeMediaId) {
                    player.pause()
                    playbackSettingsManager.setSleepTimerRemainingSec(0)
                    awaitPauseBeforeRestore()
                    return
                }
                if (!player.playWhenReady || player.playbackState == Player.STATE_ENDED) {
                    playbackSettingsManager.setSleepTimerRemainingSec(0)
                    awaitPauseBeforeRestore()
                    return
                }
                val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                val pos = player.currentPosition.coerceAtLeast(0L)
                val remMs = if (dur > 0L) (dur - pos).coerceAtLeast(0L) else 0L
                playbackSettingsManager.setSleepTimerRemainingSec(
                    ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
                )

                if (canFadeNow() && dur > 0L && remMs <= fadeDurationMs) {
                    val windowMs = lockedFadeWindowMs
                        ?: minOf(fadeDurationMs, remMs.coerceAtLeast(1L), dur).also { lockedFadeWindowMs = it }
                    val t = (remMs.toFloat() / windowMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    playbackSettingsManager.setSleepTimerVolumeGain(t * t)
                } else {
                    lockedFadeWindowMs = null
                    playbackSettingsManager.setSleepTimerVolumeGain(1f)
                }
                syncPlayerVolumeNow()
                delay(50L)
            }
        }

        sleepTimerJob = serviceScope.launch {
            try {
                if (cmd.minutes <= 0) {
                    runFinishCurrentTrackLoop()
                    return@launch
                }

                val endAtMs = SystemClock.elapsedRealtime() + cmd.minutes * 60_000L
                while (true) {
                    val remainingMs = (endAtMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                    playbackSettingsManager.setSleepTimerRemainingSec(((remainingMs + 999L) / 1000L).toInt())
                    if (remainingMs <= 0L) break

                    if (!cmd.finishCurrentSong && canFadeNow() && remainingMs <= fadeDurationMs) {
                        val t = (remainingMs.toFloat() / fadeDurationMs.toFloat()).coerceIn(0f, 1f)
                        playbackSettingsManager.setSleepTimerVolumeGain(t * t)
                    } else {
                        playbackSettingsManager.setSleepTimerVolumeGain(1f)
                    }
                    syncPlayerVolumeNow()
                    val step = if (!cmd.finishCurrentSong && remainingMs <= fadeDurationMs) 50L else 250L
                    delay(step)
                }

                if (cmd.finishCurrentSong) {
                    runFinishCurrentTrackLoop()
                } else {
                    if (canFadeNow()) {
                        playbackSettingsManager.setSleepTimerVolumeGain(0f)
                        syncPlayerVolumeNow()
                        delay(80L)
                    }
                    player.pause()
                    playbackSettingsManager.setSleepTimerRemainingSec(0)
                    awaitPauseBeforeRestore()
                }
            } finally {
                if (sleepTimerSeq == timerToken) {
                    if (::player.isInitialized) {
                        player.pauseAtEndOfMediaItems = false
                    }
                    playbackSettingsManager.update { it.copy(pauseAtEndOfCurrentTrack = false) }
                    playbackSettingsManager.setSleepTimerVolumeGain(1f)
                    playbackSettingsManager.setSleepTimerRemainingSec(0)
                    syncPlayerVolumeNow()
                }
            }
        }
    }

    private fun startCrossfadeLoop() {
        fadeJob = serviceScope.launch {
            while (true) {
                syncPlayerVolumeNow()
                delay(50L)
            }
        }
    }

    private fun pushWidgetStateForMediaItem(mediaItem: MediaItem?) {
        val seq = ++widgetTrackLookupSeq
        if (mediaItem == null) {
            clearWidgetPlaybackState()
            return
        }
        val uri = mediaItem.localConfiguration?.uri?.toString()
        val meta = mediaItem.mediaMetadata
        val fallbackTitle = meta.title?.toString().orEmpty()
        val fallbackArtist = meta.artist?.toString().orEmpty()
        val fallbackAlbum = meta.albumTitle?.toString().orEmpty()
        val fallbackArtUri = meta.artworkUri?.toString()
        val fallbackTrackId = mediaItem.mediaId.toLongOrNull() ?: 0L
        val fallbackDurationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        val playingNow = player.isPlaying

        if (uri.isNullOrBlank()) {
            currentWidgetTrack = null
            MelodyWidgetStateStore.savePlayback(
                context = this,
                hasTrack = true,
                isPlaying = playingNow,
                trackId = fallbackTrackId,
                trackUri = "",
                title = fallbackTitle,
                artist = fallbackArtist,
                album = fallbackAlbum,
                durationMs = fallbackDurationMs,
                albumArtUri = fallbackArtUri
            )
            MelodyWidgetRenderer.updateAllWidgetsAsync(this)
            return
        }

        serviceScope.launch(Dispatchers.IO) {
            val track = runCatching { libraryRepository.getTrackByUri(uri) }.getOrNull()
            withContext(Dispatchers.Main.immediate) {
                if (seq != widgetTrackLookupSeq) return@withContext
                currentWidgetTrack = track
                val resolvedDuration = track?.durationMs?.takeIf { it > 0L }
                    ?: player.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                    ?: fallbackDurationMs
                MelodyWidgetStateStore.savePlayback(
                    context = this@MelodyPlaybackService,
                    hasTrack = true,
                    isPlaying = player.isPlaying,
                    trackId = track?.id ?: fallbackTrackId,
                    trackUri = track?.uri ?: uri,
                    title = track?.title?.ifBlank { fallbackTitle } ?: fallbackTitle,
                    artist = track?.artist?.ifBlank { fallbackArtist } ?: fallbackArtist,
                    album = track?.album?.ifBlank { fallbackAlbum } ?: fallbackAlbum,
                    durationMs = resolvedDuration,
                    albumArtUri = track?.albumArtUri ?: fallbackArtUri
                )
                MelodyWidgetRenderer.updateAllWidgetsAsync(this@MelodyPlaybackService)
            }
        }
    }

    private fun pushWidgetPlayingState(isPlaying: Boolean) {
        if (!::player.isInitialized || player.mediaItemCount == 0) {
            clearWidgetPlaybackState()
            return
        }
        val state = MelodyWidgetStateStore.load(this)
        if (!state.hasTrack) {
            pushWidgetStateForMediaItem(player.currentMediaItem)
            return
        }
        MelodyWidgetStateStore.updateIsPlaying(this, isPlaying)
        MelodyWidgetRenderer.updateAllWidgetsAsync(this)
    }

    private fun clearWidgetPlaybackState() {
        widgetTrackLookupSeq++
        currentWidgetTrack = null
        MelodyWidgetStateStore.clearPlayback(this)
        MelodyWidgetRenderer.updateAllWidgetsAsync(this)
    }

    private fun buildWidgetMediaItem(track: TrackEntity): MediaItem {
        val mediaArtUri = if (!track.albumArtUri.isNullOrBlank()) {
            TrackArtworkFetcher.registerTrackArtUri(track.id, track.albumArtUri)
            TrackArtworkFetcher.buildContentUri(packageName, track.id)
        } else {
            null
        }
        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(Uri.parse(track.uri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(mediaArtUri)
                    .build()
            )
            .build()
    }

    private fun handleWidgetTransportCommand(action: String): ListenableFuture<SessionResult> {
        if (!::player.isInitialized || !::sessionPlayer.isInitialized) {
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_INVALID_STATE))
        }

        if (player.mediaItemCount > 0) {
            executeWidgetActionOnLoadedPlayer(action)
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        // Cold-start resume: ensure persisted audio/DSP/USB settings are hydrated before
        // restoring the last widget/history track right inside the service.
        val resultFuture = SettableFuture.create<SessionResult>()
        serviceScope.launch {
            playbackStateHydrator.ensureHydrated()
            val restored = withContext(Dispatchers.IO) {
                val state = MelodyWidgetStateStore.load(this@MelodyPlaybackService)
                val targetTrack = state.trackUri.takeIf { it.isNotBlank() }
                    ?.let { uri -> runCatching { libraryRepository.getTrackByUri(uri) }.getOrNull() }
                    ?: runCatching { libraryRepository.playHistory.first().firstOrNull() }.getOrNull()
                    ?: runCatching { libraryRepository.allTracks.first().firstOrNull() }.getOrNull()
                    ?: return@withContext null

                val albumTracks = runCatching {
                    libraryRepository.tracksByAlbum(targetTrack.album).first()
                        .sortedWith(
                            compareBy<TrackEntity> { it.discNumber }
                                .thenBy { it.trackNumber }
                                .thenBy { it.title.lowercase() }
                        )
                }.getOrDefault(emptyList())

                val queue = if (albumTracks.any { it.id == targetTrack.id }) {
                    albumTracks
                } else {
                    listOf(targetTrack)
                }
                val startIndex = queue.indexOfFirst { it.id == targetTrack.id }.coerceAtLeast(0)
                val items = queue.map { buildWidgetMediaItem(it) }
                Triple(items, startIndex, targetTrack)
            }

            if (restored == null) {
                clearWidgetPlaybackState()
                resultFuture.set(SessionResult(SessionResult.RESULT_ERROR_UNKNOWN))
                return@launch
            }

            if (player.mediaItemCount == 0) {
                val (items, startIndex, _) = restored
                sessionPlayer.setMediaItems(items.toMutableList(), startIndex, 0L)
                player.prepare()
                when (action) {
                    ACTION_WIDGET_NEXT -> {
                        if (player.hasNextMediaItem()) sessionPlayer.seekToNextMediaItem()
                        sessionPlayer.play()
                    }
                    ACTION_WIDGET_PREV -> {
                        if (player.hasPreviousMediaItem()) sessionPlayer.seekToPreviousMediaItem()
                        sessionPlayer.play()
                    }
                    else -> {
                        sessionPlayer.play()
                    }
                }
                mediaLibrarySession?.let { session ->
                    runCatching { onUpdateNotification(session, true) }
                }
            } else {
                executeWidgetActionOnLoadedPlayer(action)
            }
            resultFuture.set(SessionResult(SessionResult.RESULT_SUCCESS))
        }
        return resultFuture
    }

    private fun executeWidgetActionOnLoadedPlayer(action: String) {
        when (action) {
            ACTION_WIDGET_PLAY_PAUSE -> {
                if ((player.isPlaying || player.playWhenReady) && !isFadingToPause) {
                    sessionPlayer.pause()
                } else {
                    if (player.playbackState == Player.STATE_IDLE) {
                        player.prepare()
                    } else if (player.playbackState == Player.STATE_ENDED) {
                        player.seekToDefaultPosition()
                    }
                    sessionPlayer.play()
                    mediaLibrarySession?.let { session ->
                        runCatching { onUpdateNotification(session, true) }
                    }
                }
            }
            ACTION_WIDGET_PREV -> {
                if (player.hasPreviousMediaItem()) {
                    sessionPlayer.seekToPreviousMediaItem()
                } else {
                    player.seekTo(0L)
                }
            }
            ACTION_WIDGET_NEXT -> {
                if (player.hasNextMediaItem()) {
                    sessionPlayer.seekToNextMediaItem()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_AND_EXIT -> {
                sleepTimerSeq++
                sleepTimerJob?.cancel()
                fadeJob?.cancel()
                playbackSettingsManager.setSleepTimerRemainingSec(0)
                playbackSettingsManager.setSleepTimerVolumeGain(1f)
                abandonPauseModeAudioFocus()
                runCatching {
                    mediaLibrarySession?.player?.let { p ->
                        p.playWhenReady = false
                        p.stop()
                        p.clearMediaItems()
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { usbAudioSink?.disconnectAndReleaseToKernel() }
                }
                directUsbVolumeController.onDeviceDetached()
                if (::directUsbWakeLock.isInitialized) {
                    directUsbWakeLock.release()
                }
                clearWidgetPlaybackState()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_WIDGET_PLAY_PAUSE,
            ACTION_WIDGET_PREV,
            ACTION_WIDGET_NEXT -> {
                handleWidgetTransportCommand(intent.action!!)
                return START_STICKY
            }
        }
        return super.onStartCommand(intent, flags, startId)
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
        sleepTimerSeq++
        sleepTimerJob?.cancel()
        fadeJob?.cancel()
        playbackSettingsManager.setSleepTimerRemainingSec(0)
        playbackSettingsManager.setSleepTimerVolumeGain(1f)
        if (receiverRegistered) {
            runCatching { unregisterReceiver(deviceConnectReceiver) }
            receiverRegistered = false
        }
        if (usbDetachedReceiverRegistered) {
            runCatching { unregisterReceiver(usbDetachedReceiver) }
            usbDetachedReceiverRegistered = false
        }
        abandonPauseModeAudioFocus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { usbAudioSink?.detachFromPlayer() }
            runCatching { usbAudioSink?.disconnectAndReleaseToKernel() }
        }
        directUsbVolumeController.onDeviceDetached()
        if (::directUsbWakeLock.isInitialized) {
            directUsbWakeLock.release()
        }
        artworkBitmapLoader?.close()
        artworkBitmapLoader = null
        serviceScope.cancel()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP_AND_EXIT = "com.melody.app.action.STOP_AND_EXIT"
        const val ACTION_WIDGET_PLAY_PAUSE = "com.melody.app.action.WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_PREV = "com.melody.app.action.WIDGET_PREV"
        const val ACTION_WIDGET_NEXT = "com.melody.app.action.WIDGET_NEXT"
        const val COMMAND_TOGGLE_FAVOURITE = "com.melody.app.cmd.TOGGLE_FAVOURITE"
        const val COMMAND_TOGGLE_SHUFFLE = "com.melody.app.cmd.TOGGLE_SHUFFLE"
        const val COMMAND_CYCLE_REPEAT = "com.melody.app.cmd.CYCLE_REPEAT"
        const val COMMAND_WIDGET_PLAY_PAUSE = "com.melody.app.cmd.WIDGET_PLAY_PAUSE"
        const val COMMAND_WIDGET_PREV = "com.melody.app.cmd.WIDGET_PREV"
        const val COMMAND_WIDGET_NEXT = "com.melody.app.cmd.WIDGET_NEXT"
        const val MIN_PCM_BUFFER_DURATION_US = 750_000
        const val MAX_PCM_BUFFER_DURATION_US = 1_500_000
        const val PCM_BUFFER_MULTIPLICATION_FACTOR = 4

        internal fun extensionRendererModeFor(priority: AudioDecoderPriority): Int = when (priority) {
            AudioDecoderPriority.MEDIA_CODEC -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            AudioDecoderPriority.FFMPEG -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        }
    }
}
