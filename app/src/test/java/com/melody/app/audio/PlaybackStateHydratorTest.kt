package com.melody.app.audio

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.media3.common.util.UnstableApi
import com.google.common.truth.Truth.assertThat
import com.melody.app.data.MelodyPreferenceKeys as Keys
import org.junit.Test

@UnstableApi
class PlaybackStateHydratorTest {

    @Test
    fun parseFromPreferences_readsPersistedEngineDspAndDirectUsbSettings() {
        val prefs = mutablePreferencesOf(
            Keys.KEY_BIT_PERFECT_MODE to true,
            Keys.KEY_DIRECT_USB_DRIVER to true,
            Keys.KEY_DIRECT_USB_VOLUME_PERCENT to 42,
            Keys.KEY_EQ_ENABLED to true,
            Keys.KEY_EQ_MODE to EqMode.PARAMETRIC.name,
            Keys.KEY_EQ_PREAMP_DB to -4.5f,
            Keys.KEY_PEQ_PREAMP_DB to -3.0f,
            Keys.KEY_CROSSFEED_ENABLED to true,
            Keys.KEY_CROSSFEED_LEVEL to 0.5f,
            Keys.KEY_STEREO_BALANCE to -0.25f,
            Keys.KEY_MONO_DOWNMIX to true,
            Keys.KEY_SOFT_LIMITER_ENABLED to false,
            Keys.KEY_REPLAY_GAIN_MODE to ReplayGainMode.ALBUM.name,
            Keys.KEY_REPLAY_GAIN_PREAMP to 2.0f,
            Keys.KEY_GAPLESS_PLAYBACK to false,
            Keys.KEY_CROSSFADE_SEC to 6,
            Keys.KEY_AUDIO_FOCUS_MODE to AudioFocusMode.PAUSE.name,
            Keys.KEY_DECODER_PRIORITY to AudioDecoderPriority.FFMPEG.key,
            Keys.KEY_DSD_QUALITY to DsdConversionQuality.STANDARD.key,
            Keys.KEY_DSD_TARGET_RATE to DsdTargetPcmRate.RATE_176400.key,
            Keys.KEY_DSD_OUTPUT_MODE to DsdOutputMode.DOP.key,
            Keys.KEY_PAUSE_ON_DISCONNECT to false,
            Keys.KEY_AUTO_PLAY_ON_CONNECT to true,
            Keys.KEY_HEADSET_BUTTON_BEHAVIOR to HeadsetButtonBehavior.MULTI_TAP.key,
            Keys.KEY_NOTIFICATION_ACTION_STYLE to NotificationActionStyle.INCLUDE_FAVOURITE.key,
            Keys.KEY_FADE_OUT_ON_SLEEP_TIMER to false,
            Keys.KEY_FADE_ON_PAUSE_RESUME to true,
            Keys.KEY_PLAYBACK_SPEED to 1.25f,
            Keys.KEY_RESET_SPEED_ON_NEXT_TRACK to false
        )

        val state = PlaybackStateHydrator.parseFromPreferences(prefs)

        assertThat(state.directUsbVolumePercent).isEqualTo(42)
        assertThat(state.fadeOutOnSleepTimer).isFalse()
        assertThat(state.engineSettings.bitPerfectMode).isTrue()
        assertThat(state.engineSettings.directUsbDriverEnabled).isTrue()
        assertThat(state.engineSettings.decoderPriority).isEqualTo(AudioDecoderPriority.FFMPEG)
        assertThat(state.engineSettings.dsdOutputMode).isEqualTo(DsdOutputMode.DOP)
        assertThat(state.engineSettings.dsdTargetPcmRate).isEqualTo(DsdTargetPcmRate.RATE_176400)
        assertThat(state.engineSettings.audioFocusMode).isEqualTo(AudioFocusMode.PAUSE)
        assertThat(state.engineSettings.crossfadeSec).isEqualTo(6)
        assertThat(state.engineSettings.gaplessPlayback).isFalse()
        assertThat(state.engineSettings.fadeOnPauseResume).isTrue()
        assertThat(state.engineSettings.playbackSpeed).isEqualTo(1.25f)
        assertThat(state.engineSettings.headsetButtonBehavior).isEqualTo(HeadsetButtonBehavior.MULTI_TAP)
        assertThat(state.engineSettings.notificationActionStyle).isEqualTo(NotificationActionStyle.INCLUDE_FAVOURITE)

        assertThat(state.dspConfig.bitPerfectMode).isTrue()
        assertThat(state.dspConfig.eqEnabled).isTrue()
        assertThat(state.dspConfig.eqMode).isEqualTo(EqMode.PARAMETRIC)
        assertThat(state.dspConfig.preAmpDb).isEqualTo(-4.5f)
        assertThat(state.dspConfig.parametricPreAmpDb).isEqualTo(-3.0f)
        assertThat(state.dspConfig.crossfeedEnabled).isTrue()
        assertThat(state.dspConfig.crossfeedLevel).isEqualTo(0.5f)
        assertThat(state.dspConfig.balance).isEqualTo(-0.25f)
        assertThat(state.dspConfig.monoDownmixEnabled).isTrue()
        assertThat(state.dspConfig.softLimiterEnabled).isFalse()
        assertThat(state.dspConfig.replayGainMode).isEqualTo(ReplayGainMode.ALBUM)
        assertThat(state.dspConfig.replayGainPreAmpDb).isEqualTo(2.0f)
    }

    @Test
    fun parseFromPreferences_usesSafeDefaultsWhenEmpty() {
        val state = PlaybackStateHydrator.parseFromPreferences(mutablePreferencesOf())
        assertThat(state.engineSettings.decoderPriority).isEqualTo(AudioDecoderPriority.MEDIA_CODEC)
        assertThat(state.engineSettings.bitPerfectMode).isFalse()
        assertThat(state.engineSettings.directUsbDriverEnabled).isFalse()
        assertThat(state.directUsbVolumePercent).isEqualTo(DirectUsbVolumeMath.DEFAULT_SAFE_PERCENT)
        assertThat(state.fadeOutOnSleepTimer).isTrue()
    }

    @Test
    fun fadeResumeMath_rampsToTargetSleepOrCrossfadeVolumeAndReversesSmoothlyFromMidFade() {
        // When sleep timer limits target volume to 0.35f, fade-resume must never overshoot 0.35f
        val midStep = PlaybackVolumeFadeMath.fadeResumeStepVolume(0f, 0.35f, 5, 10)
        val endStep = PlaybackVolumeFadeMath.fadeResumeStepVolume(0f, 0.35f, 10, 10)
        assertThat(midStep).isWithin(1e-5f).of(0.175f)
        assertThat(endStep).isWithin(1e-5f).of(0.35f)

        // When reversing mid-fade-pause from 0.4f back to 0.8f, step 0 starts at 0.4f and ends at 0.8f
        val reverseStart = PlaybackVolumeFadeMath.fadeResumeStepVolume(0.4f, 0.8f, 0, 10)
        val reverseMid = PlaybackVolumeFadeMath.fadeResumeStepVolume(0.4f, 0.8f, 5, 10)
        val reverseEnd = PlaybackVolumeFadeMath.fadeResumeStepVolume(0.4f, 0.8f, 10, 10)
        assertThat(reverseStart).isWithin(1e-5f).of(0.4f)
        assertThat(reverseMid).isWithin(1e-5f).of(0.6f)
        assertThat(reverseEnd).isWithin(1e-5f).of(0.8f)
    }

    @Test
    fun fadePauseMath_rampsMonotonicallyToZero() {
        val start = PlaybackVolumeFadeMath.fadePauseStepVolume(0.6f, 0, 10)
        val mid = PlaybackVolumeFadeMath.fadePauseStepVolume(0.6f, 5, 10)
        val end = PlaybackVolumeFadeMath.fadePauseStepVolume(0.6f, 10, 10)
        assertThat(start).isWithin(1e-5f).of(0.6f)
        assertThat(mid).isWithin(1e-5f).of(0.3f)
        assertThat(end).isWithin(1e-5f).of(0.0f)
    }
}
