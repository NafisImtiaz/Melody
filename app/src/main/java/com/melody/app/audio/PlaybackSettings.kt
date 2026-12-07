package com.melody.app.audio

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
    val gaplessPlayback: Boolean = true,
    val crossfadeSec: Int = 0,
    val audioFocusMode: AudioFocusMode = AudioFocusMode.DUCK,
    val pauseOnDisconnect: Boolean = true,
    val autoPlayOnConnect: Boolean = false,
    val volumeButtonSkip: Boolean = false,
    val dsdConversionQuality: DsdConversionQuality = DsdConversionQuality.HIGH,
    val dsdTargetPcmRate: DsdTargetPcmRate = DsdTargetPcmRate.RATE_88200
)

@Singleton
class PlaybackSettingsManager @Inject constructor() {
    private val _settings = MutableStateFlow(PlaybackEngineSettings())
    val settings: StateFlow<PlaybackEngineSettings> = _settings.asStateFlow()

    fun update(transform: (PlaybackEngineSettings) -> PlaybackEngineSettings) {
        _settings.value = transform(_settings.value)
    }
}
