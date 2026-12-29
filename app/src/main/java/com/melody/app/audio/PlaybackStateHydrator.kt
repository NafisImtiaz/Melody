package com.melody.app.audio

import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.util.UnstableApi
import com.melody.app.data.EqPresetRepository
import com.melody.app.data.MelodyPreferenceKeys as Keys
import com.melody.app.data.PreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class HydratedPlaybackState(
    val engineSettings: PlaybackEngineSettings,
    val dspConfig: DspConfig,
    val directUsbVolumePercent: Int,
    val fadeOutOnSleepTimer: Boolean
)

/**
 * Hydrates persisted playback engine settings, DSP configuration, and Direct USB volume
 * directly from [PreferencesRepository] so [MelodyPlaybackService] applies the user's real
 * settings even on cold starts (widget Play, Bluetooth auto-resume, QuickPlayer) where
 * `MelodyViewModel` has never been instantiated.
 */
@UnstableApi
@Singleton
class PlaybackStateHydrator @Inject constructor(
    private val preferencesRepository: PreferencesRepository,
    private val playbackSettingsManager: PlaybackSettingsManager,
    private val dspProcessor: AudiophileDspProcessor,
    private val directUsbVolumeController: DirectUsbVolumeController
) {
    private val hydrationMutex = Mutex()

    @Volatile
    private var hydrated = false

    fun markHydrated() {
        hydrated = true
    }

    suspend fun ensureHydrated() {
        if (hydrated) return
        hydrationMutex.withLock {
            if (hydrated) return
            val prefs = withContext(Dispatchers.IO) {
                runCatching { preferencesRepository.snapshot() }.getOrNull()
            } ?: return
            val state = parseFromPreferences(prefs, currentDspConfig = dspProcessor.getConfig())
            directUsbVolumeController.initializePersistedPercent(state.directUsbVolumePercent)
            playbackSettingsManager.setFadeOutOnSleepTimer(state.fadeOutOnSleepTimer)
            dspProcessor.updateConfig(state.dspConfig)
            playbackSettingsManager.update { state.engineSettings }
            hydrated = true
        }
    }

    companion object {
        internal fun parseFromPreferences(
            prefs: Preferences,
            currentDspConfig: DspConfig = DspConfig()
        ): HydratedPlaybackState {
            val bitPerfect = prefs[Keys.KEY_BIT_PERFECT_MODE] ?: false
            val directUsbDriver = prefs[Keys.KEY_DIRECT_USB_DRIVER] ?: false
            val directUsbVolPercent = (prefs[Keys.KEY_DIRECT_USB_VOLUME_PERCENT]
                ?: DirectUsbVolumeMath.DEFAULT_SAFE_PERCENT).coerceIn(0, 100)
            val eqEnabled = prefs[Keys.KEY_EQ_ENABLED] ?: false
            val eqMode = prefs[Keys.KEY_EQ_MODE]?.let { raw ->
                runCatching { EqMode.valueOf(raw) }.getOrNull()
            } ?: EqMode.GRAPHIC
            val savedBands = prefs[Keys.KEY_EQ_BANDS_JSON]
                ?.let { EqPresetRepository.deserializeBands(it) }
                ?.takeIf { it.size == 10 }
                ?: DspConfig.defaultEqBands()
            val preAmpDb = (prefs[Keys.KEY_EQ_PREAMP_DB] ?: 0f).coerceIn(-12f, 12f)
            val savedPeqBands = prefs[Keys.KEY_PEQ_BANDS_JSON]
                ?.let { EqPresetRepository.deserializeParametricBandsJson(it) }
                ?.takeIf { it.isNotEmpty() }
                ?: DspConfig.defaultParametricBands()
            val peqPreAmpDb = (prefs[Keys.KEY_PEQ_PREAMP_DB] ?: 0f).coerceIn(-18f, 6f)
            val autoPreAmp = prefs[Keys.KEY_EQ_AUTO_PREAMP] ?: true
            val monoDownmix = prefs[Keys.KEY_MONO_DOWNMIX] ?: false
            val crossfeedEnabled = prefs[Keys.KEY_CROSSFEED_ENABLED] ?: false
            val crossfeedLevel = (prefs[Keys.KEY_CROSSFEED_LEVEL] ?: 0.35f).coerceIn(0f, 0.75f)
            val stereoBalance = (prefs[Keys.KEY_STEREO_BALANCE] ?: 0f).coerceIn(-1f, 1f)
            val softLimiter = prefs[Keys.KEY_SOFT_LIMITER_ENABLED] ?: true
            val renegotiateDac = prefs[Keys.KEY_RENEGOTIATE_ON_DAC_CONNECT] ?: true
            val gapless = prefs[Keys.KEY_GAPLESS_PLAYBACK] ?: true
            val rgMode = prefs[Keys.KEY_REPLAY_GAIN_MODE]?.let { raw ->
                runCatching { ReplayGainMode.valueOf(raw) }.getOrNull()
            } ?: ReplayGainMode.OFF
            val rgPreAmp = (prefs[Keys.KEY_REPLAY_GAIN_PREAMP] ?: 0f).coerceIn(-6f, 6f)
            val crossfade = (prefs[Keys.KEY_CROSSFADE_SEC] ?: 0).coerceIn(0, 12)
            val focusMode = prefs[Keys.KEY_AUDIO_FOCUS_MODE]?.let { raw ->
                runCatching { AudioFocusMode.valueOf(raw) }.getOrNull()
            } ?: AudioFocusMode.DUCK
            val decoderPriority = AudioDecoderPriority.fromKey(prefs[Keys.KEY_DECODER_PRIORITY])
            val dsdQuality = DsdConversionQuality.fromKey(prefs[Keys.KEY_DSD_QUALITY])
            val dsdTargetRate = DsdTargetPcmRate.fromKey(prefs[Keys.KEY_DSD_TARGET_RATE])
            val dsdOutMode = DsdOutputMode.fromKey(prefs[Keys.KEY_DSD_OUTPUT_MODE])
            val pauseDisconnect = prefs[Keys.KEY_PAUSE_ON_DISCONNECT] ?: true
            val autoPlayConnect = prefs[Keys.KEY_AUTO_PLAY_ON_CONNECT] ?: false
            val headsetBehavior = HeadsetButtonBehavior.fromKey(prefs[Keys.KEY_HEADSET_BUTTON_BEHAVIOR])
            val notifStyle = NotificationActionStyle.fromKey(prefs[Keys.KEY_NOTIFICATION_ACTION_STYLE])
            val fadeSleep = prefs[Keys.KEY_FADE_OUT_ON_SLEEP_TIMER] ?: true
            val fadePauseResume = prefs[Keys.KEY_FADE_ON_PAUSE_RESUME] ?: false
            val speed = (prefs[Keys.KEY_PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f)
            val resetSpeedNext = prefs[Keys.KEY_RESET_SPEED_ON_NEXT_TRACK] ?: true

            val dspConfig = currentDspConfig.copy(
                bitPerfectMode = bitPerfect,
                eqEnabled = eqEnabled,
                eqMode = eqMode,
                bands = savedBands,
                preAmpDb = preAmpDb,
                parametricBands = savedPeqBands,
                parametricPreAmpDb = peqPreAmpDb,
                parametricBypass = false,
                autoPreAmpEnabled = autoPreAmp,
                crossfeedEnabled = crossfeedEnabled,
                crossfeedLevel = crossfeedLevel,
                balance = stereoBalance,
                monoDownmixEnabled = monoDownmix,
                softLimiterEnabled = softLimiter,
                replayGainMode = rgMode,
                replayGainPreAmpDb = rgPreAmp
            )
            val engineSettings = PlaybackEngineSettings(
                bitPerfectMode = bitPerfect,
                directUsbDriverEnabled = directUsbDriver,
                gaplessPlayback = gapless,
                crossfadeSec = crossfade,
                audioFocusMode = focusMode,
                decoderPriority = decoderPriority,
                pauseOnDisconnect = pauseDisconnect,
                autoPlayOnConnect = autoPlayConnect,
                dsdConversionQuality = dsdQuality,
                dsdTargetPcmRate = dsdTargetRate,
                dsdOutputMode = dsdOutMode,
                renegotiateOnDacConnect = renegotiateDac,
                headsetButtonBehavior = headsetBehavior,
                notificationActionStyle = notifStyle,
                fadeOnPauseResume = fadePauseResume,
                playbackSpeed = speed,
                resetSpeedOnNextTrack = resetSpeedNext
            )
            return HydratedPlaybackState(
                engineSettings = engineSettings,
                dspConfig = dspConfig,
                directUsbVolumePercent = directUsbVolPercent,
                fadeOutOnSleepTimer = fadeSleep
            )
        }
    }
}

internal object PlaybackVolumeFadeMath {
    fun fadeResumeStepVolume(startVolume: Float, targetVolume: Float, step: Int, totalSteps: Int): Float {
        if (totalSteps <= 0) return targetVolume.coerceIn(0f, 1f)
        val frac = (step.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
        val s = startVolume.coerceIn(0f, 1f)
        val t = targetVolume.coerceIn(0f, 1f)
        return (s + (t - s) * frac).coerceIn(0f, 1f)
    }

    fun fadePauseStepVolume(startVolume: Float, step: Int, totalSteps: Int): Float {
        if (totalSteps <= 0) return 0f
        val frac = (1f - step.toFloat() / totalSteps.toFloat()).coerceIn(0f, 1f)
        return (startVolume.coerceIn(0f, 1f) * frac).coerceIn(0f, 1f)
    }
}
