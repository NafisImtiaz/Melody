package com.melody.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.media3.common.Player
import com.melody.app.audio.ActiveOutputDevice
import com.melody.app.audio.DspConfig
import com.melody.app.data.db.AlbumSummary
import com.melody.app.data.db.TrackEntity
import com.melody.app.ui.metro.MetroAccent
import com.melody.app.ui.metro.MetroTheme
import com.melody.app.ui.metro.MetroThemeMode
import com.melody.app.ui.metro.NowPlayingControlStyle
import com.melody.app.ui.screens.EqualizerDspScreen
import com.melody.app.ui.screens.HomePanoramaScreen
import com.melody.app.ui.screens.NowPlayingScreen
import com.melody.app.ui.viewmodel.PlaybackUiState

private val sampleTracks = listOf(
    TrackEntity(
        id = 1L,
        uri = "file:///music/01.flac",
        title = "Midnight City",
        artist = "M83",
        albumArtist = "M83",
        album = "Hurry Up, We're Dreaming",
        genre = "Electronic",
        year = 2011,
        trackNumber = 1,
        discNumber = 1,
        durationMs = 243000L,
        sampleRateHz = 96000,
        bitDepth = 24,
        bitrateKbps = 2800,
        format = "FLAC",
        folderPath = "/Music/M83",
        albumArtUri = null,
        isFavourite = true
    ),
    TrackEntity(
        id = 2L,
        uri = "file:///music/02.flac",
        title = "Intro",
        artist = "M83",
        albumArtist = "M83",
        album = "Hurry Up, We're Dreaming",
        genre = "Electronic",
        year = 2011,
        trackNumber = 2,
        discNumber = 1,
        durationMs = 322000L,
        sampleRateHz = 44100,
        bitDepth = 16,
        bitrateKbps = 920,
        format = "FLAC",
        folderPath = "/Music/M83",
        albumArtUri = null
    )
)

private val sampleAlbums = listOf(
    AlbumSummary(
        album = "Hurry Up, We're Dreaming",
        albumArtist = "M83",
        year = 2011,
        trackCount = 22,
        albumArtUri = null
    )
)

private val samplePlayback = PlaybackUiState(
    isPlaying = true,
    currentTrack = sampleTracks.first(),
    queue = sampleTracks,
    currentIndex = 0,
    positionMs = 84000L,
    durationMs = 243000L,
    shuffleEnabled = false,
    repeatMode = Player.REPEAT_MODE_OFF
)

@Preview(name = "Home Panorama", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun HomePanoramaPreview() {
    MetroTheme(themeMode = MetroThemeMode.DARK, accent = MetroAccent.CYAN) {
        HomePanoramaScreen(
            playback = samplePlayback,
            albums = sampleAlbums,
            allTracks = sampleTracks,
            recentlyAdded = sampleTracks,
            animationsEnabled = false,
            onOpenNowPlaying = {},
            onOpenLibraryTab = {},
            onOpenEqualizer = {},
            onOpenQueue = {},
            onOpenSettings = {},
            onPlayTracks = { _, _ -> },
            onTogglePlayPause = {},
            onRescan = {}
        )
    }
}

@Preview(name = "Now Playing WP8.1", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun NowPlayingPreview() {
    MetroTheme(themeMode = MetroThemeMode.DARK, accent = MetroAccent.CYAN) {
        NowPlayingScreen(
            playback = samplePlayback,
            outputDevice = ActiveOutputDevice(
                name = "USB-C Hi-Fi DAC",
                isUsbDac = true,
                supportedSampleRates = listOf(44100, 48000, 96000, 192000),
                bitPerfectCapable = true
            ),
            dspConfig = DspConfig(),
            showAudioQualityBadge = false,
            controlStyle = NowPlayingControlStyle.WINDOWS_PHONE_8_1,
            onBack = {},
            onTogglePlayPause = {},
            onNext = {},
            onPrevious = {},
            onSeek = {},
            onToggleShuffle = {},
            onCycleRepeat = {},
            onToggleFavourite = {},
            onOpenQueue = {},
            onOpenEqualizer = {},
            onSetSleepTimer = {}
        )
    }
}

@Preview(name = "Now Playing WP10", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun NowPlayingWp10Preview() {
    MetroTheme(themeMode = MetroThemeMode.LIGHT, accent = MetroAccent.CRIMSON) {
        NowPlayingScreen(
            playback = samplePlayback,
            outputDevice = ActiveOutputDevice(
                name = "Speaker",
                isUsbDac = false,
                supportedSampleRates = listOf(48000),
                bitPerfectCapable = false
            ),
            dspConfig = DspConfig(),
            showAudioQualityBadge = false,
            controlStyle = NowPlayingControlStyle.WINDOWS_PHONE_10,
            onBack = {},
            onTogglePlayPause = {},
            onNext = {},
            onPrevious = {},
            onSeek = {},
            onToggleShuffle = {},
            onCycleRepeat = {},
            onToggleFavourite = {},
            onOpenQueue = {},
            onOpenEqualizer = {},
            onSetSleepTimer = {}
        )
    }
}

@Preview(name = "Equalizer DSP", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
fun EqualizerDspPreview() {
    MetroTheme(themeMode = MetroThemeMode.DARK, accent = MetroAccent.CYAN) {
        EqualizerDspScreen(
            dspConfig = DspConfig(),
            spectrumBarsFlow = androidx.compose.runtime.remember {
                kotlinx.coroutines.flow.MutableStateFlow(
                    FloatArray(32) { i -> 0.2f + 0.6f * kotlin.math.abs(kotlin.math.sin(i * 0.4f)) }
                )
            },
            presets = emptyList(),
            onBack = {},
            onToggleEqEnabled = {},
            onBandGainChange = { _, _ -> },
            onPreAmpChange = {},
            onResetEq = {},
            onSavePreset = {},
            onApplyPreset = {},
            onApplyBuiltInPreset = { _, _ -> },
            onDeletePreset = {}
        )
    }
}
