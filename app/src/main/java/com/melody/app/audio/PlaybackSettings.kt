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
    val renegotiateOnDacConnect: Boolean = true
)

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
    val directUsbBitDepth: Int = 0
)

@Singleton
class PlaybackSettingsManager @Inject constructor() {
    private val _settings = MutableStateFlow(PlaybackEngineSettings())
    val settings: StateFlow<PlaybackEngineSettings> = _settings.asStateFlow()

    private val _streamTelemetry = MutableStateFlow(AudioStreamTelemetry())
    val streamTelemetry: StateFlow<AudioStreamTelemetry> = _streamTelemetry.asStateFlow()

    private val _reprepareTrigger = MutableStateFlow(0L)
    val reprepareTrigger: StateFlow<Long> = _reprepareTrigger.asStateFlow()

    fun update(transform: (PlaybackEngineSettings) -> PlaybackEngineSettings) {
        _settings.value = transform(_settings.value)
    }

    fun updateStreamTelemetry(transform: (AudioStreamTelemetry) -> AudioStreamTelemetry) {
        _streamTelemetry.value = transform(_streamTelemetry.value)
    }

    fun notifyReprepareRequested() {
        _reprepareTrigger.value = _reprepareTrigger.value + 1L
    }
}
