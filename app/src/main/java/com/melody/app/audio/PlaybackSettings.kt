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
        subtitle = "bypasses eq/dsp and requests android 14+ native bit-perfect mixer",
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
    val pauseOnDisconnect: Boolean = true,
    val autoPlayOnConnect: Boolean = false,
    val volumeButtonSkip: Boolean = false,
    val dsdConversionQuality: DsdConversionQuality = DsdConversionQuality.HIGH,
    val dsdTargetPcmRate: DsdTargetPcmRate = DsdTargetPcmRate.RATE_88200,
    val dsdOutputMode: DsdOutputMode = DsdOutputMode.PCM,
    val renegotiateOnDacConnect: Boolean = true
) {
    val bitPerfectOutputMode: BitPerfectOutputMode
        get() = BitPerfectOutputMode.fromFlags(bitPerfectMode, directUsbDriverEnabled)
}

data class AudioStreamTelemetry(
    val sourceSampleRateHz: Int = 0,
    val sourceChannelCount: Int = 0,
    val sourceBitDepth: Int = 0,
    val sourceCodecLabel: String = "[UNKNOWN]",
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
}
