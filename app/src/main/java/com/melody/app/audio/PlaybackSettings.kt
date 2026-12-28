package com.melody.app.audio

import android.media.AudioFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class AudioFocusMode(val label: String) {
    DUCK("duck volume"),
    PAUSE("pause playback"),
    IGNORE("ignore")
}

enum class HeadsetButtonBehavior(val key: String, val label: String) {
    STANDARD("standard", "standard"),
    MULTI_TAP("multi_tap", "double-tap next / triple prev"),
    DISABLED("disabled", "disabled");

    companion object {
        fun fromKey(raw: String?): HeadsetButtonBehavior =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) } ?: STANDARD
    }
}

enum class NotificationActionStyle(val key: String, val label: String) {
    STANDARD("standard", "standard"),
    INCLUDE_FAVOURITE("favourite", "include favourite"),
    INCLUDE_SHUFFLE_REPEAT("shuffle_repeat", "include shuffle & repeat");

    companion object {
        fun fromKey(raw: String?): NotificationActionStyle =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) } ?: STANDARD
    }
}

enum class DefaultSleepTimerOption(val key: String, val label: String, val minutes: Int) {
    MIN_15("15", "15 min", 15),
    MIN_30("30", "30 min", 30),
    MIN_45("45", "45 min", 45),
    MIN_60("60", "60 min", 60),
    END_OF_TRACK("end_of_track", "end of track", -1);

    companion object {
        fun fromKey(raw: String?): DefaultSleepTimerOption =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) } ?: MIN_30
    }
}

enum class TrackTapBehavior(val key: String, val label: String) {
    PLAY_ALL_FROM_HERE("play_all", "play all from here"),
    PLAY_SINGLE_TRACK("play_single", "play single track"),
    PLAY_NEXT("play_next", "play next");

    companion object {
        fun fromKey(raw: String?): TrackTapBehavior =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) } ?: PLAY_ALL_FROM_HERE
    }
}

enum class DsdOutputMode(
    val key: String,
    val label: String,
    val subtitle: String
) {
    PCM(
        key = "pcm",
        label = "pcm conversion",
        subtitle = "converts dsd to high-res pcm (works on all dacs including cx31993)"
    ),
    DOP(
        key = "dop",
        label = "dop (dsd over pcm)",
        subtitle = "sends raw dop markers at 100% digital volume (dop-capable dacs only)"
    );

    companion object {
        fun fromKey(raw: String?): DsdOutputMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: PCM
    }
}

enum class AudioDecoderPriority(
    val key: String,
    val label: String,
    val subtitle: String
) {
    MEDIA_CODEC(
        key = "media_codec",
        label = "mediacodec",
        subtitle = "uses android built-in decoders first; falls back to ffmpeg for unsupported formats"
    ),
    FFMPEG(
        key = "ffmpeg",
        label = "ffmpeg",
        subtitle = "prefers ffmpeg software decoders for consistent 24-bit/hi-res pcm across devices"
    );

    companion object {
        fun fromKey(raw: String?): AudioDecoderPriority =
            entries.firstOrNull {
                it.key.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
            } ?: MEDIA_CODEC
    }
}

enum class BitPerfectOutputMode(
    val label: String,
    val subtitle: String,
    val bitPerfectMode: Boolean,
    val directUsbDriverEnabled: Boolean
) {
    OFF(
        label = "off",
        subtitle = "standard android output with eq and dsp active",
        bitPerfectMode = false,
        directUsbDriverEnabled = false
    ),
    ANDROID_NATIVE(
        label = "android native",
        subtitle = "bypasses eq/dsp and requests android 14+ native TrueSource mixer",
        bitPerfectMode = true,
        directUsbDriverEnabled = false
    ),
    DIRECT_USB(
        label = "direct usb",
        subtitle = "exclusive uac 2.0 usb driver bypassing android resampling (android 10+)",
        bitPerfectMode = true,
        directUsbDriverEnabled = true
    );

    companion object {
        fun fromFlags(bitPerfectMode: Boolean, directUsbDriverEnabled: Boolean): BitPerfectOutputMode =
            when {
                !bitPerfectMode -> OFF
                directUsbDriverEnabled -> DIRECT_USB
                else -> ANDROID_NATIVE
            }
    }
}

data class PlaybackEngineSettings(
    val bitPerfectMode: Boolean = false,
    val directUsbDriverEnabled: Boolean = false,
    val gaplessPlayback: Boolean = true,
    val crossfadeSec: Int = 0,
    val audioFocusMode: AudioFocusMode = AudioFocusMode.DUCK,
    val decoderPriority: AudioDecoderPriority = AudioDecoderPriority.MEDIA_CODEC,
    val pauseOnDisconnect: Boolean = true,
    val autoPlayOnConnect: Boolean = false,
    val dsdConversionQuality: DsdConversionQuality = DsdConversionQuality.HIGH,
    val dsdTargetPcmRate: DsdTargetPcmRate = DsdTargetPcmRate.RATE_88200,
    val dsdOutputMode: DsdOutputMode = DsdOutputMode.PCM,
    val renegotiateOnDacConnect: Boolean = true,
    val headsetButtonBehavior: HeadsetButtonBehavior = HeadsetButtonBehavior.STANDARD,
    val notificationActionStyle: NotificationActionStyle = NotificationActionStyle.STANDARD,
    val fadeOnPauseResume: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val resetSpeedOnNextTrack: Boolean = true,
    val pauseAtEndOfCurrentTrack: Boolean = false
) {
    val bitPerfectOutputMode: BitPerfectOutputMode
        get() = BitPerfectOutputMode.fromFlags(bitPerfectMode, directUsbDriverEnabled)
}

data class AudioStreamTelemetry(
    val sourceSampleRateHz: Int = 0,
    val sourceChannelCount: Int = 0,
    val sourceBitDepth: Int = 0,
    val sourceCodecLabel: String = "[UNKNOWN]",
    val activeDecoderName: String = "[UNKNOWN]",
    val streamSampleRateHz: Int = 0,
    val streamChannelCount: Int = 0,
    val streamEncoding: Int = AudioFormat.ENCODING_INVALID,
    val streamEncodingLabel: String = "[UNKNOWN]",
    val audioTrackBufferBytes: Int = 0,
    val underrunCount: Int = 0,
    val playerVolume: Float = 1.0f,
    val directUsbActive: Boolean = false,
    val directUsbSampleRateHz: Int = 0,
    val directUsbChannelCount: Int = 0,
    val directUsbBitDepth: Int = 0,
    val isDsdPcmConverted: Boolean = false
)

data class SleepTimerCommand(
    val id: Long = 0L,
    val minutes: Int = 0,
    val finishCurrentSong: Boolean = false
)

@Singleton
class PlaybackSettingsManager @Inject constructor() {
    private val _settings = MutableStateFlow(PlaybackEngineSettings())
    val settings: StateFlow<PlaybackEngineSettings> = _settings.asStateFlow()

    private val _streamTelemetry = MutableStateFlow(AudioStreamTelemetry())
    val streamTelemetry: StateFlow<AudioStreamTelemetry> = _streamTelemetry.asStateFlow()

    private val _reprepareTrigger = MutableStateFlow(0L)
    val reprepareTrigger: StateFlow<Long> = _reprepareTrigger.asStateFlow()

    private val _directUsbReleaseNotice = MutableStateFlow<String?>(null)
    val directUsbReleaseNotice: StateFlow<String?> = _directUsbReleaseNotice.asStateFlow()

    private val _sleepTimerVolumeGain = MutableStateFlow(1.0f)
    val sleepTimerVolumeGain: StateFlow<Float> = _sleepTimerVolumeGain.asStateFlow()

    private val _sleepTimerRemainingSec = MutableStateFlow(0)
    val sleepTimerRemainingSec: StateFlow<Int> = _sleepTimerRemainingSec.asStateFlow()

    private val _fadeOutOnSleepTimer = MutableStateFlow(true)
    val fadeOutOnSleepTimer: StateFlow<Boolean> = _fadeOutOnSleepTimer.asStateFlow()

    private val _sleepTimerCommand = MutableStateFlow(SleepTimerCommand())
    val sleepTimerCommand: StateFlow<SleepTimerCommand> = _sleepTimerCommand.asStateFlow()

    fun update(transform: (PlaybackEngineSettings) -> PlaybackEngineSettings) {
        _settings.value = transform(_settings.value)
    }

    fun updateStreamTelemetry(transform: (AudioStreamTelemetry) -> AudioStreamTelemetry) {
        _streamTelemetry.value = transform(_streamTelemetry.value)
    }

    fun notifyReprepareRequested() {
        _reprepareTrigger.value = _reprepareTrigger.value + 1L
    }

    fun postDirectUsbReleaseNotice(message: String?) {
        _directUsbReleaseNotice.value = message
    }

    fun setSleepTimerVolumeGain(gain: Float) {
        _sleepTimerVolumeGain.value = gain.coerceIn(0f, 1f)
    }

    fun setSleepTimerRemainingSec(sec: Int) {
        _sleepTimerRemainingSec.value = sec.coerceAtLeast(0)
    }

    fun setFadeOutOnSleepTimer(enabled: Boolean) {
        _fadeOutOnSleepTimer.value = enabled
        if (!enabled) {
            _sleepTimerVolumeGain.value = 1.0f
        }
    }

    fun requestSleepTimer(minutes: Int, finishCurrentSong: Boolean) {
        _sleepTimerCommand.value = SleepTimerCommand(
            id = _sleepTimerCommand.value.id + 1L,
            minutes = minutes.coerceAtLeast(0),
            finishCurrentSong = finishCurrentSong
        )
    }
}
